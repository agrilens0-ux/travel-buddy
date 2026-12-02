package com.travelmate.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.travelmate.app.data.Expense
import com.travelmate.app.docs.CheckIn
import com.travelmate.app.logic.ExpenseReport
import com.travelmate.app.ui.TripPdf
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The safety check-in clock and notifications, and the expense report PDF, on a real (emulated) phone. */
@RunWith(AndroidJUnit4::class)
class CheckInDeviceTest {
    @get:Rule val perms: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** The system shows and removes notifications a moment after they are posted or cancelled, so tests wait up to two seconds for that. */
    private fun waitUntil(cond: () -> Boolean): Boolean { var tries = 0; while (!cond() && tries++ < 20) Thread.sleep(100); return cond() }

    @Test fun checkInNotifiesOnlyWhileActiveAndHidesDetails() {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.cancelAll(); CheckIn.cancel(ctx)
        assertNull(CheckIn.active(ctx))
        try {
            val now = System.currentTimeMillis()
            CheckIn.start(ctx, 30, 7L, now)
            val a = CheckIn.active(ctx)!!
            assertEquals(7L, a.contactId); assertTrue(a.deadlineMillis in now + 29 * 60_000L..now + 31 * 60_000L)

            assertTrue("time-is-up notification not posted", CheckIn.fire(ctx, a.deadlineMillis, 1))
            assertTrue("not showing", waitUntil { nm.activeNotifications.any { it.id == CheckIn.NOTIF_FIRST } }); val n = nm.activeNotifications.first { it.id == CheckIn.NOTIF_FIRST }.notification
            assertEquals("Safety check-in: time is up", n.extras.getString("android.title"))
            assertNotNull("lock-screen version missing", n.publicVersion)
            assertEquals(com.travelmate.app.docs.PrivateNotif.PUBLIC_TITLE, n.publicVersion.extras.getString("android.title")); assertEquals(com.travelmate.app.docs.PrivateNotif.TEXT_SAFETY, n.publicVersion.extras.getString("android.text"))
            assertNotNull("tapping must open the app", n.contentIntent)

            // a stale job (from before the deadline was changed) must stay silent
            nm.cancelAll()
            assertFalse(CheckIn.fire(ctx, a.deadlineMillis + 1, 1))
            CheckIn.extend(ctx, 60, now)
            val b = CheckIn.active(ctx)!!
            assertEquals(a.deadlineMillis + 60 * 60_000L, b.deadlineMillis)
            assertFalse("old deadline's job must not fire after an extension", CheckIn.fire(ctx, a.deadlineMillis, 1))
            assertTrue(CheckIn.fire(ctx, b.deadlineMillis, 2))
            assertTrue("follow-up not showing", waitUntil { nm.activeNotifications.any { it.id == CheckIn.NOTIF_FOLLOW } })

            // "I'm okay" ends it: nothing active, notifications gone, later jobs silent
            CheckIn.cancel(ctx)
            assertNull(CheckIn.active(ctx))
            // the system removes a cancelled notification a moment later
            var tries = 0
            while (nm.activeNotifications.any { it.id == CheckIn.NOTIF_FIRST || it.id == CheckIn.NOTIF_FOLLOW } && tries++ < 20) Thread.sleep(100)
            assertTrue("notification still showing after I'm okay", nm.activeNotifications.none { it.id == CheckIn.NOTIF_FIRST || it.id == CheckIn.NOTIF_FOLLOW })
            assertFalse(CheckIn.fire(ctx, b.deadlineMillis, 1))
        } finally { CheckIn.cancel(ctx); nm.cancelAll() }
    }

    @Test fun switchingOffEndsItAndRepeatStartsTheNextPeriod() {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.cancelAll(); CheckIn.cancel(ctx); CheckIn.setRepeat(ctx, false); CheckIn.setEnabled(ctx, true)
        try {
            assertTrue("on by default", CheckIn.enabled(ctx))
            // a custom length is kept for next time, and kept inside 15 min .. 24 h
            CheckIn.start(ctx, 90, 3L); assertEquals(90, CheckIn.lastMinutes(ctx))
            CheckIn.start(ctx, 1, 3L); assertEquals(15, CheckIn.lastMinutes(ctx))

            // without repeat, "I'm okay" ends it
            assertNull(CheckIn.confirm(ctx)); assertNull(CheckIn.active(ctx))

            // with repeat, "I'm okay" begins a fresh period of the same length, for the same contact
            CheckIn.setRepeat(ctx, true); CheckIn.start(ctx, 45, 9L)
            val before = CheckIn.active(ctx)!!
            val next = CheckIn.confirm(ctx, before.deadlineMillis - 10 * 60_000L)!!
            val a = CheckIn.active(ctx)!!
            assertEquals(next, a.deadlineMillis); assertEquals(9L, a.contactId)
            assertTrue("new period is a full 45 min from the tap", a.deadlineMillis == before.deadlineMillis - 10 * 60_000L + 45 * 60_000L)
            assertTrue("the repeat setting survives", CheckIn.repeat(ctx))

            // Stop ends it for good and keeps the settings
            CheckIn.cancel(ctx); assertNull(CheckIn.active(ctx)); assertTrue(CheckIn.repeat(ctx)); assertEquals(45, CheckIn.lastMinutes(ctx))

            // switching the feature off cancels a running check-in and its notification
            CheckIn.start(ctx, 30, 9L); val d = CheckIn.active(ctx)!!.deadlineMillis
            assertTrue(CheckIn.fire(ctx, d, 1)); assertTrue("not showing", waitUntil { nm.activeNotifications.any { it.id == CheckIn.NOTIF_FIRST } })
            CheckIn.setEnabled(ctx, false)
            assertFalse(CheckIn.enabled(ctx)); assertNull(CheckIn.active(ctx))
            // the system removes a cancelled notification a moment later
            var tries = 0
            while (nm.activeNotifications.any { it.id == CheckIn.NOTIF_FIRST } && tries++ < 20) Thread.sleep(100)
            assertTrue("notification still showing after switching off", nm.activeNotifications.none { it.id == CheckIn.NOTIF_FIRST })
            assertFalse("a leftover job must stay silent while off", CheckIn.fire(ctx, d, 1))
        } finally { CheckIn.cancel(ctx); CheckIn.setRepeat(ctx, false); CheckIn.setEnabled(ctx, true); nm.cancelAll() }
    }

    @Test fun expenseReportMakesARealPdf() {
        val t = System.currentTimeMillis()
        val list = listOf(
            Expense(title = "Taxi to airport", amountMinor = 1250, currency = "USD", category = "Transport", paidBy = "Me", participants = "Me", dateMillis = t - 3_600_000L, business = true, payment = "Card", homeMinor = 104_000, homeCurrency = "INR"),
            Expense(title = "Hotel", amountMinor = 5000, currency = "EUR", category = "Stay", paidBy = "Me", participants = "Me", dateMillis = t - 7_200_000L, business = true),
        )
        val r = ExpenseReport.build(list, t - 86_400_000L, t + 1000, true, "INR")
        val f = File(File(ctx.cacheDir, "reports").apply { mkdirs() }, "test-expense-report.pdf")
        try {
            TripPdf.write(f, "Expense report", ExpenseReport.sections(r, "Last 30 days", true))
            val head = f.inputStream().use { ByteArray(5).also { b -> it.read(b) } }
            assertEquals("%PDF-", String(head, Charsets.ISO_8859_1))
            assertTrue("PDF too small to hold a page", f.length() > 800)
            assertEquals(2, r.lines.size); assertEquals(mapOf("EUR" to 5000L), r.notConverted)
        } finally { f.delete() }
    }
}
