package com.travelmate.app

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Transcript
import com.travelmate.app.talk.ConversationService
import com.travelmate.app.talk.ConvState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversationTest {
    @get:Rule val perms: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun autoDeleteRemovesOnlyOldTranscripts() = runBlocking {
        val dao = AppDb.get(ctx).transcripts()
        dao.deleteAll()
        val now = System.currentTimeMillis()
        dao.insert(Transcript(english = "old", lang = "es", timeMillis = now - 10 * 86_400_000L))
        dao.insert(Transcript(english = "new", lang = "es", timeMillis = now - 1_000L))
        dao.deleteOlderThan(now - 7 * 86_400_000L)
        assertEquals(listOf("new"), dao.all().first().map { it.english })
        dao.deleteAll()
        assertEquals(0, dao.count())
    }

    @Test fun serviceStartsVisiblyAndStops() {
        ContextCompat.startForegroundService(
            ctx, Intent(ctx, ConversationService::class.java).putExtra(ConversationService.EXTRA_LANG, "es")
        )
        Thread.sleep(4000)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val visible = nm.activeNotifications.any { it.id == 42 }
        println("SERVICE running=${ConvState.running.value} notificationVisible=$visible status='${ConvState.status.value}'")

        // Whether or not this emulator has speech recognition, the app must say what happened.
        assertTrue("no status shown to user", ConvState.status.value.isNotEmpty())
        if (ConvState.running.value) assertTrue("mic is on but no notification is showing", visible)

        ctx.startService(Intent(ctx, ConversationService::class.java).setAction(ConversationService.ACTION_STOP))
        Thread.sleep(1500)
        assertFalse(ConvState.running.value)
        assertFalse("notification still showing after stop", nm.activeNotifications.any { it.id == 42 })
    }
}
