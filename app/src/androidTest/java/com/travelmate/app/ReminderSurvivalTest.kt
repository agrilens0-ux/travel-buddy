package com.travelmate.app

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Event
import com.travelmate.app.docs.EventReminders
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Two halves of a manual survival check (run by hand around a reboot or Doze): schedule, then check later. Not part of the normal suite. */
@RunWith(AndroidJUnit4::class)
class ReminderSurvivalTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val title = "SURVIVAL TEST reminder"

    @Test fun zzScheduleAndLeave() = runBlocking {
        val dao = AppDb.get(ctx).events()
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()
        // a reminder is sent 15 minutes before the event: an event 17 minutes away reminds in about 2 minutes
        val id = EventReminders.add(ctx, dao, Event(title = title, timeMillis = System.currentTimeMillis() + 17 * 60_000L))
        println("SURVIVAL scheduled id=$id at ${System.currentTimeMillis()}")
    }

    @Test fun zzCheckItAppeared() {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shown = nm.activeNotifications.any { it.notification.extras.getString("android.title") == title }
        println("SURVIVAL shown=$shown at ${System.currentTimeMillis()}")
        assertTrue("the reminder did not appear", shown)
    }
}
