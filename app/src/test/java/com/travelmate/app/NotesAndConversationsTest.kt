package com.travelmate.app

import com.travelmate.app.data.ConvKind
import com.travelmate.app.data.ConvLine
import com.travelmate.app.data.ConversationStore
import com.travelmate.app.data.NoteKind
import com.travelmate.app.data.NotesLogic
import com.travelmate.app.data.NotesStore
import com.travelmate.app.logic.ConvSummary
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesAndConversationsTest {
    private fun tmp(name: String) = File.createTempFile(name, ".json").also { it.delete(); it.deleteOnExit() }

    @Test fun notesAreNewestFirstAndSurviveReopening() {
        val f = tmp("notes"); val s = NotesStore(f)
        s.add("First", "one", NoteKind.MANUAL, now = 100)
        s.add("Second", "two", NoteKind.SPEAK, now = 300)
        s.add("Third", "three", NoteKind.CAMERA, now = 200)
        assertEquals(listOf("Second", "Third", "First"), NotesStore(f).list().map { it.title })
        assertEquals(NoteKind.CAMERA, NotesStore(f).list()[1].kind)
    }

    @Test fun deleteAndGetWork() {
        val s = NotesStore(tmp("notes")); val a = s.add("A", "a", NoteKind.TALK, 1); s.add("B", "b", NoteKind.TALK, 2)
        assertEquals("A", s.get(a.id)?.title)
        s.delete(a.id)
        assertNull(s.get(a.id)); assertEquals(1, s.list().size)
    }

    @Test fun idsAreNeverReusedAndBlankTitleUsesFirstLine() {
        val s = NotesStore(tmp("notes")); val a = s.add("", "Hello there\nsecond line", NoteKind.MANUAL, 1)
        assertEquals("Hello there", a.title)
        s.delete(a.id)
        val b = s.add("   ", "", NoteKind.MANUAL, 2)
        assertEquals("Note", b.title)
    }

    @Test fun searchNeedsEveryWordAndIgnoresCase() {
        val s = NotesStore(tmp("notes"))
        s.add("Taxi talk", "Airport 40 euros", NoteKind.TALK, 1); s.add("Menu", "Grilled fish", NoteKind.CAMERA, 2)
        assertEquals(listOf("Taxi talk"), s.search("AIRPORT euros").map { it.title })
        assertEquals(2, s.search("  ").size)
        assertEquals(0, s.search("airport fish").size)
    }

    @Test fun damagedFileGivesAnEmptyListNotACrash() {
        val f = tmp("notes"); f.writeText("{not json")
        assertEquals(0, NotesStore(f).list().size)
    }

    @Test fun backupJsonRoundTrips() {
        val a = NotesStore(tmp("notesa")); a.add("T", "body", NoteKind.CAMERA, 5)
        val b = NotesStore(tmp("notesb")); b.replaceFromJson(a.toJson())
        assertEquals(a.list(), b.list())
    }

    @Test fun unknownKindBecomesManual() {
        val arr = org.json.JSONArray("""[{"id":3,"title":"x","body":"y","kind":"FUTURE","at":9}]""")
        assertEquals(NoteKind.MANUAL, NotesLogic.fromJson(arr).single().kind)
    }

    private fun line(mine: Boolean, spoken: String, translated: String, t: Long) = ConvLine(mine, spoken, translated, t)

    @Test fun speakAndTalkKeepSeparateConversations() {
        val s = ConversationStore(tmp("conv"))
        s.add(ConvKind.SPEAK, "es", listOf(line(false, "hola", "hello", 10)), now = 20)
        s.add(ConvKind.TALK, "hi", listOf(line(false, "namaste", "hello", 30), line(true, "thanks", "dhanyavaad", 40)), now = 50)
        assertEquals(1, s.list(ConvKind.SPEAK).size); assertEquals(2, s.list(ConvKind.TALK).single().lines.size)
        s.clear(ConvKind.SPEAK)
        assertEquals(0, s.list(ConvKind.SPEAK).size); assertEquals(1, s.list(ConvKind.TALK).size)
    }

    @Test fun emptyConversationIsNotSaved() {
        val s = ConversationStore(tmp("conv"))
        assertNull(s.add(ConvKind.SPEAK, "es", emptyList(), 1)); assertEquals(0, s.list(ConvKind.SPEAK).size)
    }

    @Test fun retentionPurgeRemovesOnlyOldConversations() {
        val s = ConversationStore(tmp("conv"))
        s.add(ConvKind.TALK, "es", listOf(line(false, "a", "b", 1)), now = 1_000)
        s.add(ConvKind.TALK, "es", listOf(line(false, "c", "d", 2)), now = 9_000)
        s.purgeOlderThan(5_000)
        assertEquals(listOf(9_000L), s.list(ConvKind.TALK).map { it.endedAt })
    }

    @Test fun conversationLinesSurviveReopeningInTimeOrder() {
        val f = tmp("conv"); ConversationStore(f).add(ConvKind.TALK, "fr", listOf(line(true, "b", "B", 9), line(false, "a", "A", 3)), now = 99)
        val c = ConversationStore(f).list(ConvKind.TALK).single()
        assertEquals(listOf(3L, 9L), c.lines.map { it.timeMillis }); assertEquals(3L, c.startedAt); assertEquals("fr", c.lang)
    }

    @Test fun offlineSummaryHasDateLanguagesCountAndTranslatedLines() {
        val s = ConversationStore(tmp("conv"))
        val c = s.add(ConvKind.TALK, "es", listOf(line(false, "¿Cuánto cuesta?", "How much is it?", 1), line(true, "Ten euros?", "¿Diez euros?", 2)), now = 3)!!
        val text = ConvSummary.offline(c, "Spanish") { "T$it" }
        assertTrue(text.contains("When: T1 to T3")); assertTrue(text.contains("Languages: Spanish and English"))
        assertTrue(text.contains("Lines: 2 (them 1, you 1)"))
        assertTrue(text.contains("Them: How much is it?  (original: ¿Cuánto cuesta?)"))
        assertTrue(text.contains("You: Ten euros?  (said in Spanish: ¿Diez euros?)"))
        assertEquals("Talk conversation, Spanish, T3", ConvSummary.title(ConvKind.TALK, "Spanish", c.endedAt) { "T$it" })
    }

    @Test fun aiTextSendsOnlyEnglishAndIsCapped() {
        val lines = (1..2000).map { line(false, "original $it", "English sentence number $it", it.toLong()) }
        val c = ConversationStore(tmp("conv")).add(ConvKind.SPEAK, "es", lines, 1)!!
        val t = ConvSummary.aiText(c)
        assertTrue(t.length <= ConvSummary.MAX_AI_CHARS + 40); assertTrue(!t.contains("original 1")); assertTrue(t.contains("not sent"))
    }

    @Test fun cameraNoteHasOriginalTranslationDateAndOptionalPlace() {
        val (title, body) = ConvSummary.cameraNote("Menú del día", "Menu of the day", "Spanish", "28 Nov 2026", "Cafe Sol")
        assertTrue(title.startsWith("Camera: Menu of the day"))
        assertTrue(body.contains("Menú del día")); assertTrue(body.contains("Menu of the day")); assertTrue(body.contains("Date: 28 Nov 2026")); assertTrue(body.contains("Place: Cafe Sol"))
        assertTrue(!ConvSummary.cameraNote("a", "b", "X", "d", null).second.contains("Place:"))
        assertNotNull(title)
    }
}
