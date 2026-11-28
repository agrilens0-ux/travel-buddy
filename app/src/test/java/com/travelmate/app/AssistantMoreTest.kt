package com.travelmate.app

import com.travelmate.app.logic.Assistant
import com.travelmate.app.logic.AssistantContext
import com.travelmate.app.logic.Intent
import com.travelmate.app.logic.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantMoreTest {
    private fun intent(s: String) = Assistant.classify(s)

    @Test fun newRequestsAreRecognised() {
        assertEquals(Intent.MEETING, intent("Schedule a meeting with the supplier tomorrow"))
        assertEquals(Intent.CLIENT, intent("I want to scan a business card"))
        assertEquals(Intent.REMINDER, intent("remind me to call the hotel at 6"))
        assertEquals(Intent.HOLIDAY, intent("Is tomorrow a public holiday here?"))
        assertEquals(Intent.BACKUP, intent("please back up my data"))
        assertEquals(Intent.BATTERY, intent("my battery is low"))
        assertEquals(Intent.DOCUMENTS, intent("when does my passport expire"))
        assertEquals(Intent.DOCUMENTS, intent("scan my ticket"))
    }

    @Test fun existingIntentsAreNotStolen() {
        assertEquals(Intent.LOST_PASSPORT, intent("I lost my passport"))
        assertEquals(Intent.BUSINESS, intent("help me with my supplier"))
        assertEquals(Intent.NO_INTERNET, intent("I have no internet"))
        assertEquals(Intent.HOTEL, intent("take me to my hotel"))
        assertEquals(Intent.UNKNOWN, intent("what is the meaning of life"))
        assertEquals("a bare cry for help is still an emergency", Intent.EMERGENCY, intent("help me"))
        assertEquals(Intent.EMERGENCY, intent("Help!"))
        assertEquals(Intent.EMERGENCY, intent("there has been an accident"))
        assertTrue("asking for help with a task is not an emergency", intent("help me find a restaurant") != Intent.EMERGENCY)
    }

    @Test fun everyNewReplyOffersARealAction() {
        val c = AssistantContext(country = "Vietnam")
        listOf("schedule a meeting", "business card", "remind me to pay", "public holiday", "back up my data", "my battery is low", "my documents").forEach {
            val r = Assistant.reply(Assistant.classify(it), it, c)!!
            assertTrue("$it should offer an action", r.actions.isNotEmpty())
            assertTrue(r.local)
        }
    }

    @Test fun offlineAnswerReflectsWhatIsReallySaved() {
        val nothing = Assistant.reply(Intent.NO_INTERNET, "no internet", AssistantContext(online = false, languageName = "Vietnamese", languageReady = false, mapAreas = 0))!!.text
        assertTrue(nothing.contains("no language downloaded"))
        assertTrue(nothing.contains("nothing saved yet"))
        val ready = Assistant.reply(Intent.NO_INTERNET, "no internet", AssistantContext(online = false, languageName = "Vietnamese", languageReady = true, mapAreas = 2, savedAnswers = 3))!!.text
        assertTrue(ready.contains("Vietnamese is downloaded"))
        assertTrue(ready.contains("2 saved areas"))
        assertTrue(ready.contains("3 saved answers"))
        assertFalse(ready.contains("no language downloaded"))
    }

    @Test fun reminderWarnsWhenNotificationsAreOff() {
        val r = Assistant.reply(Intent.REMINDER, "remind me", AssistantContext(notificationsOn = false))!!
        assertTrue(r.text.contains("Notifications are switched off"))
        assertTrue(r.actions.any { it.target == Target.BACKUP })
    }

    @Test fun backupAnswerSaysWhenThereWasNone() {
        assertTrue(Assistant.reply(Intent.BACKUP, "backup", AssistantContext(backupDaysAgo = null))!!.text.contains("not made a backup"))
        assertTrue(Assistant.reply(Intent.BACKUP, "backup", AssistantContext(backupDaysAgo = 9))!!.text.contains("9 days ago"))
    }
}
