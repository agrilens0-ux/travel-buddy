package com.travelmate.app

import com.travelmate.app.data.ConvKind
import com.travelmate.app.data.ConvLine
import com.travelmate.app.data.ConversationStore
import com.travelmate.app.data.NoteKind
import com.travelmate.app.data.NotesStore
import com.travelmate.app.data.SafeFile
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiskFullTest {
    private fun tmp(name: String) = File.createTempFile(name, ".json").also { it.delete(); it.deleteOnExit() }
    private val full: (File, String) -> Unit = { f, t -> f.writeText(t.take(3)); throw IOException("ENOSPC") }

    @Test fun failedWriteKeepsTheOldFileAndReportsFalse() {
        val f = tmp("safe"); f.writeText("old")
        assertFalse(SafeFile.writeTextAtomic(f, "new content", full))
        assertEquals("old", f.readText())
        assertFalse(File(f.path + ".tmp").exists())
        assertTrue(SafeFile.writeTextAtomic(f, "new content"))
        assertEquals("new content", f.readText())
    }

    @Test fun notesSurviveAFullPhone() {
        val f = tmp("notes")
        NotesStore(f).add("Kept", "body", NoteKind.MANUAL, 1)
        val bad = NotesStore(f, full)
        bad.add("Lost", "body", NoteKind.MANUAL, 2)
        assertFalse(bad.lastWriteOk)
        assertEquals(listOf("Kept"), NotesStore(f).list().map { it.title })
        assertFalse(bad.delete(1))
        assertEquals(1, NotesStore(f).list().size)
    }

    @Test fun conversationsSurviveAFullPhone() {
        val f = tmp("conv")
        val line = ConvLine(true, "a", "b", 5)
        ConversationStore(f).add(ConvKind.TALK, "fr", listOf(line), 10)
        val bad = ConversationStore(f, full)
        bad.add(ConvKind.TALK, "de", listOf(line), 20)
        assertFalse(bad.lastWriteOk)
        assertEquals(1, ConversationStore(f).list(ConvKind.TALK).size)
        assertFalse(bad.clear(ConvKind.TALK))
        assertEquals(1, ConversationStore(f).list(ConvKind.TALK).size)
    }
}
