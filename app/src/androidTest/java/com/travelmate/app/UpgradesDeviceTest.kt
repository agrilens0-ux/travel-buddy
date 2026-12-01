package com.travelmate.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.travelmate.app.backup.BackupInfo
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Event
import com.travelmate.app.data.Expense
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.lang.LangManager
import com.travelmate.app.money.RateStore
import com.travelmate.app.ui.TripState
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpgradesDeviceTest {
    @get:Rule val perms: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)

    @Test fun reminderShowsTheTitleButHidesItOnTheLockScreen() = runBlocking {
        // a freshly installed phone has not granted notifications yet; the app asks for it, so the test grants it the same way
        if (android.os.Build.VERSION.SDK_INT >= 33) androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(ctx.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        val dao = AppDb.get(ctx).events()
        nm.cancelAll()
        val id = dao.insert(Event(title = "Meeting with Nguyen Co.", timeMillis = System.currentTimeMillis() + 10 * 60_000L, notes = "Bring brochures"))
        try {
            assertTrue(EventReminders.fire(ctx, id))
            val n = nm.activeNotifications.firstOrNull { it.notification.extras.getCharSequence("android.title")?.toString() == "Meeting with Nguyen Co." }
                ?: throw AssertionError("reminder not found. Enabled=${nm.areNotificationsEnabled()} active=" + nm.activeNotifications.map { "${it.id}:${it.notification.extras.getCharSequence("android.title")}" })
            println("REMINDER text='${n.notification.extras.getString("android.text")}'")
            assertTrue(n.notification.extras.getString("android.text")!!.contains("Bring brochures"))
            assertEquals(com.travelmate.app.docs.PrivateNotif.PUBLIC_TITLE, n.notification.publicVersion.extras.getString("android.title")); assertEquals(com.travelmate.app.docs.PrivateNotif.TEXT_REMINDER, n.notification.publicVersion.extras.getString("android.text"))   // lock screen shows no details
        } finally { dao.byId(id)?.let { dao.delete(it) }; nm.cancelAll() }
        assertFalse("a deleted plan must not trigger a reminder", EventReminders.fire(ctx, id))
    }

    @Test fun staleOrMissingEventsStaySilent() = runBlocking {
        val dao = AppDb.get(ctx).events()
        val old = dao.insert(Event(title = "Long gone", timeMillis = System.currentTimeMillis() - 3 * 3_600_000L))
        try { assertFalse(EventReminders.fire(ctx, old)) } finally { dao.byId(old)?.let { dao.delete(it) } }
        assertFalse(EventReminders.fire(ctx, -1))
    }

    @Test fun remindersAreScheduledAndCancelled() = runBlocking {
        val dao = AppDb.get(ctx).events()
        val wm = WorkManager.getInstance(ctx)
        val id = EventReminders.add(ctx, dao, Event(title = "Dinner", timeMillis = System.currentTimeMillis() + 3 * 3_600_000L))
        try {
            val state = wm.getWorkInfosForUniqueWork("ev_$id").get().single().state
            assertEquals(WorkInfo.State.ENQUEUED, state)
            EventReminders.cancel(ctx, id)
            assertEquals(WorkInfo.State.CANCELLED, wm.getWorkInfosForUniqueWork("ev_$id").get().single().state)
        } finally { dao.byId(id)?.let { dao.delete(it) } }
        // an event that already started is never scheduled (a number no other test uses, so old work records cannot interfere)
        EventReminders.schedule(ctx, 987_654_321L, System.currentTimeMillis() - 1000)
        assertTrue(wm.getWorkInfosForUniqueWork("ev_987654321").get().isEmpty())
    }

    @Test fun backupAgeIsRemembered() {
        ctx.getSharedPreferences("tm_backup", Context.MODE_PRIVATE).edit().clear().commit()
        assertNull(BackupInfo.daysAgo(ctx))
        val now = System.currentTimeMillis()
        BackupInfo.mark(ctx, now - 5 * 86_400_000L)
        assertEquals(5L, BackupInfo.daysAgo(ctx, now))
        ctx.getSharedPreferences("tm_backup", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** Leaves realistic content on the phone so the new screens can be looked at. Run by hand, not in the suite. */
    @Test fun zzSeedRichContentForScreenshots() = runBlocking {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("seed") == "1")
        val lang = LangManager(ctx)
        if ("es" !in lang.downloaded()) withTimeout(300_000) { lang.download("es", allowMobileData = false) }
        runCatching { RateStore(ctx).refresh() }
        val rs = RateStore(ctx); rs.homeCurrency = "USD"
        TripState(ctx).budget = 300.0; TripState(ctx).lastCountry = "us"

        val db = AppDb.get(ctx)
        val zone = ZoneId.systemDefault(); val today = LocalDate.now(zone)
        fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        db.expenses().deleteAll(); db.events().deleteAll()
        listOf(
            Triple("Hotel 3 nights", 2_400_000_00L to "VND", today.minusDays(5)), Triple("Airport taxi", 1800_00L to "USD", today.minusDays(5)),
            Triple("Dinner pho", 180_000_00L to "VND", today.minusDays(4)), Triple("Museum tickets", 1500L to "USD", today.minusDays(3)),
            Triple("Souvenirs", 350_000_00L to "VND", today.minusDays(2)), Triple("Grab ride", 90_000_00L to "VND", today.minusDays(1)),
            Triple("Coffee", 60_000_00L to "VND", today), Triple("Lunch", 95_000_00L to "VND", today),
        ).forEach { (title, amt, day) ->
            db.expenses().insert(Expense(title = title, amountMinor = amt.first, currency = amt.second, category = "General", paidBy = "Me",
                participants = "Me,Raj", dateMillis = at(day, 13), business = title == "Airport taxi"))
        }
        EventReminders.add(ctx, db.events(), Event(title = "Meeting with Nguyen Co.", timeMillis = System.currentTimeMillis() + 90 * 60_000L, notes = "Bring brochures"))
        EventReminders.add(ctx, db.events(), Event(title = "Dinner with Raj", timeMillis = System.currentTimeMillis() + 5 * 3_600_000L, notes = "Old Quarter"))
        EventReminders.add(ctx, db.events(), Event(title = "Temple of Literature", timeMillis = at(today.plusDays(1), 9), notes = "Check opening hours"))
        EventReminders.add(ctx, db.events(), Event(title = "Day trip to Ha Long Bay", timeMillis = at(today.plusDays(2), 7, 30)))
        // a couple of saved AI answers, so the "Saved answers" list can be seen
        val ai = db.aiCache()
        ai.deleteAll()
        ai.put(com.travelmate.app.data.AiCacheEntry("h1", "GUIDE", "I am in Hanoi, Vietnam. Today is ${LocalDate.now()}.\n\nQuestion: How much should I tip in a restaurant?",
            "Tipping is not expected in Vietnam. Rounding up or leaving 5-10% in tourist restaurants is appreciated. Check whether a service charge is already on the bill.", System.currentTimeMillis() - 3_600_000))
        ai.put(com.travelmate.app.data.AiCacheEntry("h2", "GUIDE", "I am in Hanoi, Vietnam. Today is ${LocalDate.now()}.\n\nQuestion: Is it safe to take a Grab motorbike taxi at night?",
            "Generally yes, with care: confirm the plate and driver in the app, share your trip, wear the helmet provided, and prefer a car for long rides at night.", System.currentTimeMillis() - 7_200_000))
        assertNotNull(db.expenses().all().first().firstOrNull())
    }
}
