package com.travelmate.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.travelmate.app.backup.BackupInfo
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Expense
import com.travelmate.app.docs.BackupNudger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** The backup reminder on a real (emulated) phone: when it appears, what it says, and when it stays quiet. */
@RunWith(AndroidJUnit4::class)
class BackupNudgeDeviceTest {
    @get:Rule val perms: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun waitUntil(cond: () -> Boolean): Boolean { var t = 0; while (!cond() && t++ < 20) Thread.sleep(100); return cond() }

    @Test fun reminderComesOnlyWhenDueAndHidesDetails() = runBlocking {
        val prefs = ctx.getSharedPreferences("tm_backup", Context.MODE_PRIVATE); prefs.edit().clear().commit()
        val nm = ctx.getSystemService(NotificationManager::class.java); nm.cancelAll()
        val db = AppDb.get(ctx)
        val title = "NUDGE-TEST-" + System.nanoTime()
        val e = Expense(title = title, amountMinor = 100, currency = "USD", category = "", paidBy = "Me", participants = "Me", dateMillis = 1L, business = false)
        try {
            val day0 = LocalDate.of(2027, 1, 1)
            db.expenses().insert(e)
            assertFalse("first look only starts the clock", BackupNudger.run(ctx, day0))
            assertEquals(day0.toEpochDay(), BackupInfo.installDay(ctx))
            assertFalse("day 6: still too early", BackupNudger.run(ctx, day0.plusDays(6)))
            assertTrue("day 7 with data and no backup: remind", BackupNudger.run(ctx, day0.plusDays(7)))
            assertTrue(waitUntil { nm.activeNotifications.any { it.id == BackupNudger.NOTIF_ID } })
            val n = nm.activeNotifications.first { it.id == BackupNudger.NOTIF_ID }.notification
            val text = n.extras.getCharSequence("android.text").toString()
            assertTrue(text.contains("not made a backup")); assertFalse("must not mention what is stored", text.contains(title))
            assertNotNull(n.publicVersion); assertEquals(com.travelmate.app.docs.PrivateNotif.PUBLIC_TITLE, n.publicVersion.extras.getString("android.title")); assertEquals(com.travelmate.app.docs.PrivateNotif.TEXT_BACKUP, n.publicVersion.extras.getString("android.text")); assertNotNull(n.contentIntent)

            assertFalse("not again the same week", BackupNudger.run(ctx, day0.plusDays(10)))
            assertTrue("a week later, again", BackupNudger.run(ctx, day0.plusDays(14)))

            // a fresh backup silences it; an old one brings it back
            BackupInfo.mark(ctx, day0.plusDays(20).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
            assertFalse("backed up on day 20", BackupNudger.run(ctx, day0.plusDays(30)))
            assertTrue("stale after two weeks", BackupNudger.run(ctx, day0.plusDays(40)))

            // switched off: never
            BackupInfo.setRemindersOn(ctx, false); assertFalse(BackupNudger.run(ctx, day0.plusDays(100)))
        } finally {
            db.expenses().all().first().filter { it.title == title }.forEach { db.expenses().delete(it) }
            prefs.edit().clear().commit(); nm.cancelAll()
        }
    }

    @Test fun noDataNoReminder() = runBlocking {
        val prefs = ctx.getSharedPreferences("tm_backup", Context.MODE_PRIVATE); prefs.edit().clear().commit()
        val db = AppDb.get(ctx)
        val hasReal = db.expenses().all().first().isNotEmpty() || db.documents().all().first().isNotEmpty() || db.events().all().first().isNotEmpty() ||
            db.vault().all().first().isNotEmpty() || db.contacts().all().first().isNotEmpty()
        try {
            val day0 = LocalDate.of(2027, 1, 1)
            BackupNudger.run(ctx, day0)
            // only meaningful on a phone with no data of its own (the test phone): then even a very late day stays quiet
            if (!hasReal) assertFalse(BackupNudger.run(ctx, day0.plusDays(60)))
        } finally { prefs.edit().clear().commit() }
    }
}

/** A restore on a new phone brings the trip settings back too (home, trip kind, allowance, clocks, currency pairs, check-in choices). */
@RunWith(AndroidJUnit4::class)
class BackupSettingsDeviceTest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun settingsTravelInsideTheEncryptedBackup() = runBlocking {
        val db = AppDb.get(ctx, decoy = true)
        val trip = ctx.getSharedPreferences("tm_trip", Context.MODE_PRIVATE); val rates = ctx.getSharedPreferences("tm_rates", Context.MODE_PRIVATE); val ci = ctx.getSharedPreferences("tm_checkin", Context.MODE_PRIVATE)
        val before = listOf(trip, rates, ci).map { it.all.toMap() }
        try {
            trip.edit().putString("home_country", "in").putString("home_zone", "Asia/Kolkata").putString("mode", "BUSINESS").putString("allowance", "daily=60.00").putBoolean("home_saved", true).putString("last_country", "vn").commit()
            rates.edit().putString("home", "INR").putString("favs", "USD>VND").commit()
            ci.edit().putBoolean("enabled", false).putBoolean("repeat", true).putInt("minutes", 90).putLong("deadline", 123L).commit()
            val pass = "correct horse".toCharArray()
            val file = com.travelmate.app.backup.Backup.export(db, pass, null, ctx)

            // a "new phone": settings wiped
            trip.edit().clear().commit(); rates.edit().clear().commit(); ci.edit().clear().commit()
            com.travelmate.app.backup.Backup.restore(db, file, pass, null, ctx)

            assertEquals("in", trip.getString("home_country", "")); assertEquals("Asia/Kolkata", trip.getString("home_zone", "")); assertEquals("BUSINESS", trip.getString("mode", ""))
            assertEquals("daily=60.00", trip.getString("allowance", "")); assertTrue(trip.getBoolean("home_saved", false))
            assertEquals("INR", rates.getString("home", "")); assertEquals("USD>VND", rates.getString("favs", ""))
            assertFalse(ci.getBoolean("enabled", true)); assertTrue(ci.getBoolean("repeat", false)); assertEquals(90, ci.getInt("minutes", 0))
            assertFalse("where you were is never carried over", trip.contains("last_country")); assertFalse("a running check-in is never carried over", ci.contains("deadline"))

            // an older backup (no settings inside) must leave today's settings alone
            trip.edit().putString("home_country", "th").commit()
            val old = org.json.JSONObject(String(com.travelmate.app.backup.BackupCrypto.decrypt(file, pass))).apply { remove("settings"); put("version", 5) }
            com.travelmate.app.backup.Backup.restore(db, com.travelmate.app.backup.BackupCrypto.encrypt(old.toString().toByteArray(), pass), pass, null, ctx)
            assertEquals("th", trip.getString("home_country", ""))
        } finally {
            listOf(trip, rates, ci).forEachIndexed { i, p -> p.edit().clear().commit(); val e = p.edit(); before[i].forEach { (k, v) -> when (v) { is String -> e.putString(k, v); is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is Long -> e.putLong(k, v) } }; e.commit() }
        }
    }
}
