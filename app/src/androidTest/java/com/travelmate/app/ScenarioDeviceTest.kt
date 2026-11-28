package com.travelmate.app

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Event
import com.travelmate.app.data.Expense
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.logic.Routing
import com.travelmate.app.ui.RouteStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Situations that need a real database, settings file and scheduler (scenarios D76 onwards, see docs/QA_SCENARIOS.md). */
@RunWith(AndroidJUnit4::class)
class ScenarioDeviceTest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun exp(title: String, n: Long = 0L) = Expense(title = title, amountMinor = 1234, currency = "USD", category = "", paidBy = "Me", participants = "Me", dateMillis = 1_000L + n, business = false)

    @Test fun d76_hugeAndStrangeTextIsStoredIntact() = runBlocking {
        val db = AppDb.get(ctx, decoy = true)
        val strange = "😀 مرحبا שלום Xin chào 你好 ‮evil‬ \n\t\"quoted\" 'single' ; DROP TABLE expense; -- " + "x".repeat(20_000)
        db.expenses().deleteAll()
        try {
            db.expenses().insert(exp(strange))
            val back = db.expenses().all().first().single()
            assertEquals(strange, back.title); assertEquals(1, db.expenses().all().first().size)
        } finally { db.expenses().deleteAll() }
    }

    @Test fun d77_twoThousandExpensesStayQuick() = runBlocking {
        val db = AppDb.get(ctx, decoy = true)
        db.expenses().deleteAll()
        try {
            val t0 = System.nanoTime()
            for (i in 0 until 2_000) db.expenses().insert(exp("Item $i", i.toLong()))
            val list = db.expenses().all().first()
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertEquals(2_000, list.size); assertEquals("newest first", "Item 1999", list.first().title)
            assertTrue("2000 inserts + read took $ms ms", ms < 20_000)
        } finally { db.expenses().deleteAll() }
    }

    @Test fun d78_aVeryLongRouteIsSavedSmallAndLoadsFast() {
        val coords = (0 until 60_000).joinToString(",") { i -> val a = i * 0.00002; "[${2.0 + a},${48.0 + Math.sin(a * 800) * 0.002 + a}]" }
        val json = """{"code":"Ok","routes":[{"distance":90000,"duration":4000,"geometry":{"type":"LineString","coordinates":[$coords]},"legs":[{"steps":[
            {"distance":10,"name":"A","maneuver":{"type":"depart","location":[2.0,48.0],"bearing_after":10}},{"distance":0,"name":"","maneuver":{"type":"arrive","location":[3.2,49.2]}}]}]}]}"""
        val route = Routing.parse(json, "Far away", Routing.DRIVE, 1L)
        assertTrue("points=${route.points.size}", route.points.size <= Routing.MAX_POINTS)
        val t0 = System.nanoTime()
        RouteStore.save(ctx, route)
        val back = RouteStore.load(ctx)
        val ms = (System.nanoTime() - t0) / 1_000_000
        try {
            assertNotNull(back); assertEquals(route.points.size, back!!.points.size); assertEquals("Far away", back.name)
            assertTrue("save+load took $ms ms", ms < 1_000)
            assertTrue("saved text is ${Routing.encode(route).length} characters", Routing.encode(route).length < 200_000)
        } finally { RouteStore.save(ctx, null) }
    }

    @Test fun d79_threeHundredRemindersAreScheduledInOneGo() = runBlocking {
        val db = AppDb.get(ctx, decoy = true)
        db.events().deleteAll()
        val now = System.currentTimeMillis()
        try {
            for (i in 0 until 300) db.events().insert(Event(title = "Plan $i", timeMillis = now + 3_600_000L + i * 60_000L))
            val all = db.events().all().first()
            val t0 = System.nanoTime(); EventReminders.rescheduleAll(ctx, db.events(), all); val ms = (System.nanoTime() - t0) / 1_000_000
            assertEquals(300, all.size); assertTrue("rescheduling 300 took $ms ms", ms < 15_000)
        } finally { db.events().all().first().forEach { EventReminders.cancel(ctx, it.id) }; db.events().deleteAll() }
    }

    @Test fun d80_theDecoyNeverShowsRealExpenses() = runBlocking {
        val real = AppDb.get(ctx); val decoy = AppDb.get(ctx, decoy = true)
        val title = "REAL-SECRET-" + System.nanoTime()
        real.expenses().insert(exp(title))
        try {
            assertTrue(real.expenses().all().first().any { it.title == title })
            assertFalse("decoy must not see real data", decoy.expenses().all().first().any { it.title == title })
        } finally { real.expenses().all().first().filter { it.title == title }.forEach { real.expenses().delete(it) } }
    }
}
