package com.travelmate.app

import com.travelmate.app.data.ConvKind
import com.travelmate.app.data.ConversationStore
import com.travelmate.app.data.NoteKind
import com.travelmate.app.data.NotesStore
import com.travelmate.app.data.TextVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TextVaultTest {
    @get:Rule val tmp = TemporaryFolder()
    private val key = ByteArray(32) { (it * 7 + 1).toByte() }
    private val otherKey = ByteArray(32) { (it * 11 + 3).toByte() }

    @Test fun sealedTextIsNotReadableAsTextAndOpensWithTheRightKeyOnly() {
        val sealed = TextVault.seal(key, "Passport AB1234567, hotel code 9981")
        assertTrue(TextVault.isSealed(sealed))
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("Passport"))
        assertEquals("Passport AB1234567, hotel code 9981", TextVault.open(key, sealed))
        assertNull(TextVault.open(otherKey, sealed))                       // wrong key
        val damaged = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertNull(TextVault.open(key, damaged))                           // tampering is detected
    }

    @Test fun twoSealsOfTheSameTextDiffer() {
        assertFalse(TextVault.seal(key, "same").contentEquals(TextVault.seal(key, "same")))          // a fresh nonce every time
    }

    @Test fun anOlderPlainFileIsReadAndSealedOnTheNextSave() {
        val f = tmp.newFile("notes.json")
        f.writeText("""[{"id":1,"title":"Old note","body":"plain text from an earlier version","kind":"MANUAL","at":5}]""")
        val store = NotesStore(f, { file, t -> file.writeText(t) }, { key })
        val list = store.list()
        assertEquals(1, list.size); assertEquals("Old note", list[0].title)         // nothing lost
        assertTrue(TextVault.isSealed(f.readBytes()))                              // converted when first read
        assertEquals("Old note", NotesStore(f, { file, t -> file.writeText(t) }, { key }).list()[0].title)
    }

    @Test fun notesAreStoredSealedAndRoundTrip() {
        val f = tmp.newFile("n2.json")
        val store = NotesStore(f, { file, t -> file.writeText(t) }, { key })
        store.add("Hotel", "Room 412, door code 7788", NoteKind.MANUAL)
        assertFalse(String(f.readBytes(), Charsets.ISO_8859_1).contains("door code"))
        assertEquals("Room 412, door code 7788", store.list()[0].body)
        assertTrue(NotesStore(f, { file, t -> file.writeText(t) }, { otherKey }).list().isEmpty())     // wrong key: nothing readable, no crash
    }

    @Test fun conversationsAreStoredSealed() {
        val f = tmp.newFile("c.json")
        val store = ConversationStore(f, { file, t -> file.writeText(t) }, { key })
        store.add(ConvKind.SPEAK, "ja", listOf(com.travelmate.app.data.ConvLine(true, "I am allergic to peanuts", "ピーナッツアレルギーです", 1000L)), 1000L)
        assertFalse(String(f.readBytes(), Charsets.ISO_8859_1).contains("allergic"))
        assertEquals(1, store.list(ConvKind.SPEAK).size)
    }
}
