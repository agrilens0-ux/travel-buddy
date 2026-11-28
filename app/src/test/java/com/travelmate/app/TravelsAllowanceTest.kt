package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.data.Stay
import com.travelmate.app.logic.Allowance
import com.travelmate.app.logic.AllowanceSettings
import com.travelmate.app.logic.Cat
import com.travelmate.app.logic.Insights
import com.travelmate.app.logic.Travels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class TravelsAllowanceTest {
    private fun stay(c: String, a: Long, b: Long) = Stay(country = c, startDay = a, endDay = b)

    @Test fun planRules() {
        assertTrue(Travels.plan(null, null, 100) is Travels.Move.Nothing)
        assertTrue(Travels.plan(null, "zz9", 100) is Travels.Move.Nothing)
        assertTrue(Travels.plan(null, "VN", 100) is Travels.Move.Create)
        assertTrue(Travels.plan(stay("vn", 90, 100), "vn", 100) is Travels.Move.Nothing)
        assertEquals(105L, (Travels.plan(stay("vn", 90, 100), "vn", 105) as Travels.Move.Extend).toDay)
        assertTrue(Travels.plan(stay("vn", 90, 100), "vn", 200) is Travels.Move.Create)   // long gap: a new visit
        assertTrue(Travels.plan(stay("vn", 90, 100), "th", 101) is Travels.Move.Create)
    }

    @Test fun daysAbroadCountsDistinctDaysOutsideHome() {
        val s = listOf(stay("in", 0, 9), stay("vn", 10, 14), stay("th", 14, 16))
        assertEquals(7, Travels.daysAbroad(s, "in", 0, 100))     // days 10..16
        assertEquals(17, Travels.daysAbroad(s, null, 0, 100))
        assertEquals(2, Travels.daysAbroad(s, "in", 15, 16))
    }

    @Test fun schengenWindow() {
        val today = 1000L
        val s = listOf(stay("fr", 800, 809), stay("de", 990, 1000), stay("vn", 900, 950))
        assertEquals(10, Travels.schengenUsed(listOf(stay("fr", 800, 809)), 900) )   // still inside the 180 days
        assertEquals(11, Travels.schengenUsed(s, today))   // the France days (800..809) are out of the window (821..1000)
        assertEquals(79, Travels.schengenLeft(s, today))
        assertEquals(990L + 180, Travels.schengenNextRelief(s, today))
        assertNull(Travels.schengenNextRelief(listOf(stay("vn", 1, 5)), today))
        assertEquals(0, Travels.schengenLeft(listOf(stay("it", 900, 1000)), today))
    }

    @Test fun historyIsNewestFirst() {
        val h = Travels.history(listOf(stay("vn", 1, 5), stay("th", 10, 12), stay("vn", 20, 21)))
        assertEquals(listOf("vn", "th"), h.map { it.country })
        assertEquals(7, h[0].days); assertEquals(2, h[0].visits)
    }

    private fun exp(title: String, minor: Long, cur: String, day: LocalDate, cat: String = "", frozen: Long? = null, home: String = "", by: String = "Me", people: String = "") =
        Expense(title = title, amountMinor = minor, currency = cur, dateMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() + 3_600_000,
            category = cat, business = false, paidBy = by, participants = people, homeMinor = frozen, homeCurrency = home)

    @Test fun frozenRateWinsOverToday() {
        val d = LocalDate.of(2026, 11, 1)
        val rates = mapOf("USD" to 1.0, "EUR" to 0.5)         // today: 1 EUR = 2 USD
        val e = exp("Dinner", 1000, "EUR", d, frozen = 1500, home = "USD")   // at entry: 10 EUR was 15 USD
        assertEquals(15.0, Insights.homeValue(e, "USD", rates)!!, 0.001)
        assertEquals(20.0, Insights.homeValue(e.copy(homeMinor = null, homeCurrency = ""), "USD", rates)!!, 0.001)
        assertEquals(10.0, Insights.homeValue(e.copy(currency = "USD"), "USD", rates)!!, 0.001)
        assertEquals(2000L, Insights.freeze(1000, "EUR", "USD", rates))
        assertNull(Insights.freeze(1000, "XYZ", "USD", rates))
    }

    @Test fun perPersonAndPerDay() {
        val d = LocalDate.of(2026, 11, 1)
        val l = listOf(exp("Taxi", 3000, "USD", d, by = "Me", people = "Me, Ann"), exp("Tea", 1000, "USD", d.plusDays(1), by = "Ann"),
            exp("Paid back", 500, "USD", d, cat = Insights.SETTLEMENT))
        val p = Insights.perPerson(l, "USD", emptyMap()).toMap()
        assertEquals(15.0, p.getValue("Me"), 0.001); assertEquals(25.0, p.getValue("Ann"), 0.001)
        val days = Insights.byDay(l, "USD", emptyMap(), ZoneOffset.UTC)
        assertEquals(listOf(d.plusDays(1), d), days.map { it.first }); assertEquals(30.0, days[1].second, 0.001)
    }

    @Test fun allowanceStatusAndRoundTrip() {
        val d = LocalDate.of(2026, 11, 1)
        val s = AllowanceSettings(50.0, mapOf(Cat.FOOD to 20.0))
        val l = listOf(exp("Lunch", 3000, "USD", d), exp("Taxi", 1000, "USD", d), exp("Tea", 500, "USD", d.plusDays(1)))
        val st = Allowance.status(s, l, d, "USD", emptyMap(), ZoneOffset.UTC)
        assertEquals(40.0, st.spent, 0.001); assertEquals(10.0, st.left, 0.001)
        assertTrue(!st.overDaily && st.overCaps.single().first == Cat.FOOD && st.over)
        assertEquals(listOf(d), Allowance.overDays(s, l, "USD", emptyMap(), ZoneOffset.UTC))
        assertTrue(Allowance.overDays(AllowanceSettings(), l, "USD", emptyMap()).isEmpty())
        assertEquals(s, Allowance.decode(Allowance.encode(s)))
        assertEquals(AllowanceSettings(), Allowance.decode("junk;daily=-3;Food=abc"))
    }
}
