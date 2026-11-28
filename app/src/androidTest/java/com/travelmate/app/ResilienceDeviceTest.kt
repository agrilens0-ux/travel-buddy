package com.travelmate.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.DbKey
import com.travelmate.app.data.Expense
import com.travelmate.app.money.RateStore
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The app must survive damaged or unreadable stored data with a clear recovery path, never a crash on every launch. */
@RunWith(AndroidJUnit4::class)
class ResilienceDeviceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun addOne() = runBlocking { AppDb.get(ctx).expenses().insert(Expense(title = "Lunch", amountMinor = 500, currency = "USD", category = "Food", paidBy = "Me", participants = "Me", dateMillis = 1L, business = false)) }

    @Test fun healthyDatabaseProbesClean() {
        AppDb.recover(ctx); assertNull(AppDb.probe(ctx)); addOne(); assertNull(AppDb.probe(ctx))
    }

    @Test fun damagedFileIsDetectedThenRecoverable() {
        addOne(); assertNull(AppDb.probe(ctx))
        AppDb.closeForTest()
        val f = ctx.getDatabasePath("travelmate.db")
        f.writeBytes(ByteArray(8192) { (it * 31).toByte() })                 // garbage where the database was
        File(f.path + "-wal").delete(); File(f.path + "-shm").delete()
        val msg = AppDb.probe(ctx)
        assertNotNull("a damaged file must be reported, not crash", msg)
        assertTrue(msg!!.contains("could not be opened"))
        AppDb.recover(ctx)                                                    // the traveller confirmed "start fresh"
        assertNull(AppDb.probe(ctx))
        assertEquals("fresh database is empty", 0, runBlocking { AppDb.get(ctx).expenses().all().first().size })
    }

    @Test fun lostKeyIsDetectedThenRecoverable() {
        addOne(); assertNull(AppDb.probe(ctx))
        AppDb.closeForTest()
        DbKey.forget(ctx, DbKey.REAL)                                         // as if the phone's secure storage was reset
        assertNotNull("a lost key must be reported, not crash", AppDb.probe(ctx))
        AppDb.recover(ctx)
        assertNull(AppDb.probe(ctx))
    }

    @Test fun decoyIsIndependentOfTheRealDatabase() {
        assertNull(AppDb.probe(ctx, decoy = true))
        AppDb.recover(ctx, decoy = true); assertNull(AppDb.probe(ctx, decoy = true))
        assertNull(AppDb.probe(ctx))
    }

    @Test fun corruptedRatesAndHolidayCachesDoNotCrash() {
        ctx.getSharedPreferences("tm_rates", Context.MODE_PRIVATE).edit().putString("rates", "{not json").putLong("fetched_at", -5).apply()
        val rs = RateStore(ctx)
        assertTrue(rs.rates().isEmpty())
        rs.ageDays()                                                            // negative/odd timestamps must not throw
        ctx.getSharedPreferences("tm_intel", Context.MODE_PRIVATE).edit().putString("h_vn", "<<<garbage").putLong("t_vn", 1).apply()
        assertTrue(com.travelmate.app.logic.Intel.parseHolidays("<<<garbage").isEmpty())
        ctx.getSharedPreferences("tm_trip", Context.MODE_PRIVATE).edit().putString("mode", "NOT_A_MODE").apply()
        assertEquals(com.travelmate.app.logic.TravelMode.HOLIDAY, com.travelmate.app.ui.TripState(ctx).mode)
        ctx.getSharedPreferences("tm_rates", Context.MODE_PRIVATE).edit().clear().apply()
        ctx.getSharedPreferences("tm_intel", Context.MODE_PRIVATE).edit().clear().apply()
        ctx.getSharedPreferences("tm_trip", Context.MODE_PRIVATE).edit().clear().apply()
    }

    @Test fun staleReminderForAReusedEventNumberStaysSilent() = runBlocking {
        if (android.os.Build.VERSION.SDK_INT >= 33) androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(ctx.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        val dao = AppDb.get(ctx).events()
        val at = System.currentTimeMillis() + 20 * 60_000L
        val id = dao.insert(com.travelmate.app.data.Event(title = "Reused number", timeMillis = at))
        try {
            assertEquals("a job made for a different time must not fire for this event", false, com.travelmate.app.docs.EventReminders.fire(ctx, id, expectedMillis = at + 999))
            assertEquals(true, com.travelmate.app.docs.EventReminders.fire(ctx, id, expectedMillis = at))
            assertEquals("old-style jobs without a time still work", true, com.travelmate.app.docs.EventReminders.fire(ctx, id))
        } finally { dao.byId(id)?.let { dao.delete(it) }; (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).cancelAll() }
    }
}
