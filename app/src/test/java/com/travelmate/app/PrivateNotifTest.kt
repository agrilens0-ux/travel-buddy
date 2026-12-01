package com.travelmate.app

import com.travelmate.app.docs.PrivateNotif
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every notification must go through PrivateNotif so nothing personal shows on a locked screen. */
class PrivateNotifTest {
    private val src = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
    private val sources get() = src.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    @Test fun genericTextsAreGenericAndShort() {
        assertEquals("Travel Buddy", PrivateNotif.PUBLIC_TITLE)
        listOf(PrivateNotif.TEXT_REMINDER, PrivateNotif.TEXT_DOCUMENT, PrivateNotif.TEXT_SAFETY, PrivateNotif.TEXT_BACKUP, PrivateNotif.TEXT_CONVERSATION)
            .forEach { assertTrue(it.isNotBlank() && it.length < 40 && !it.any(Char::isDigit)) }
        assertEquals("A reminder", PrivateNotif.TEXT_REMINDER)
        assertEquals("A document alert", PrivateNotif.TEXT_DOCUMENT)
    }

    @Test fun newChannelIdsDifferFromTheOldOnes() {
        PrivateNotif.LEGACY_IDS.forEach { assertTrue(PrivateNotif.newId(it) != it && PrivateNotif.newId(it).endsWith("_p")) }
    }

    @Test fun noNotificationBuilderSkipsTheHelper() {
        val offenders = sources.filter { it.name != "PrivateNotif.kt" }.filter {
            val t = it.readText()
            t.contains("NotificationCompat.Builder(") || t.contains("NotificationChannel(")
        }.map { it.name }
        assertTrue("build notifications with PrivateNotif: $offenders", offenders.isEmpty())
    }

    @Test fun everyChannelConstantIsAPrivateId() {
        val rx = Regex("CHANNEL\\s*=\\s*\"([a-z_]+)\"")
        val ids = sources.flatMap { f -> rx.findAll(f.readText()).map { it.groupValues[1] }.toList() }
        assertTrue(ids.isNotEmpty())
        ids.forEach { assertTrue(it, it.endsWith("_p")) }
        assertFalse(ids.any { it in PrivateNotif.LEGACY_IDS })
    }
}
