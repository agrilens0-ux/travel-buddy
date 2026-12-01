package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.logic.Budgets
import com.travelmate.app.logic.Cat
import com.travelmate.app.logic.ChartData
import com.travelmate.app.logic.Fees
import com.travelmate.app.logic.Keypad
import com.travelmate.app.logic.MoneyOverview
import com.travelmate.app.logic.PriceCheck
import com.travelmate.app.logic.QuickAdd
import com.travelmate.app.logic.RateAge
import com.travelmate.app.logic.SettleMessage
import com.travelmate.app.logic.Splitter
import com.travelmate.app.logic.TipMath
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyPlusTest {
    private val utc = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 1)
    private fun ms(d: LocalDate) = d.atTime(12, 0).atZone(utc).toInstant().toEpochMilli()
    private val rates = mapOf("USD" to 1.0, "VND" to 25000.0, "EUR" to 0.9)
    private fun e(title: String, minor: Long, cur: String = "USD", day: LocalDate = today, pay: String = "", cat: String = "", ledger: String = "") =
        Expense(title = title, amountMinor = minor, currency = cur, category = cat, paidBy = "Me", participants = "Me", dateMillis = ms(day), business = false, payment = pay, ledger = ledger)

    @Test fun budgetAlertsAt80And100() {
        assertEquals(Budgets.Level.NONE, Budgets.level(50.0, 0.0))
        assertEquals(Budgets.Level.OK, Budgets.level(79.99, 100.0))
        assertEquals(Budgets.Level.WARN, Budgets.level(80.0, 100.0))
        assertEquals(Budgets.Level.WARN, Budgets.level(99.99, 100.0))
        assertEquals(Budgets.Level.OVER, Budgets.level(100.0, 100.0))
        assertEquals(Budgets.Level.OVER, Budgets.level(130.0, 100.0))
        assertNull(Budgets.message(Budgets.Level.OK, 10.0, 100.0, "USD"))
        assertTrue(Budgets.message(Budgets.Level.WARN, 85.0, 100.0, "USD")!!.contains("85%"))
        assertTrue(Budgets.message(Budgets.Level.OVER, 130.0, 100.0, "USD")!!.contains("30.00"))
    }

    @Test fun budgetsRoundTripAndFollowRenames() {
        var m = Budgets.with(emptyMap(), "Vietnam", "usd", 500.0)
        m = Budgets.with(m, "Goa", "INR", 20000.0)
        val back = Budgets.decode(Budgets.encode(m))
        assertEquals(500.0, Budgets.get(back, "vietnam")!!.amount, 0.0)
        assertEquals("INR", Budgets.get(back, "Goa")!!.currency)
        assertEquals(500.0, Budgets.get(Budgets.renamed(back, "Vietnam", "Hanoi"), "Hanoi")!!.amount, 0.0)
        assertNull(Budgets.get(Budgets.renamed(back, "Vietnam", "Hanoi"), "Vietnam"))
        assertNull(Budgets.get(Budgets.removed(back, "goa"), "Goa"))
        assertNull(Budgets.get(Budgets.with(back, "Vietnam", "USD", null), "Vietnam"))
        assertTrue(Budgets.decode("garbage\nx\ty\tz\nA\tUSD\t-5").isEmpty())
    }

    @Test fun budgetConvertsToHomeOnlyWithARate() {
        val b = Budgets.Budget("Trip", "VND", 2_500_000.0)
        assertEquals(100.0, Budgets.inHome(b, "USD", rates)!!, 0.001)
        assertNull(Budgets.inHome(b.copy(currency = "XYZ"), "USD", rates))
        assertEquals(2_500_000.0, Budgets.inHome(b, "VND", rates)!!, 0.0)
    }

    @Test fun overviewCashCardFeesAndToday() {
        val list = listOf(
            e("Lunch", 1000, pay = "Cash"), e("Hotel", 5000, pay = "Card", day = today.minusDays(1)),
            e("ATM fee", 300, pay = "Cash", cat = "Fees"), e("Souvenir", 2000),
            e("Paid back", 9999, cat = "Settlement"), e("Other trip", 7000, ledger = "Goa"),
        )
        val o = MoneyOverview.build(list, null, "USD", rates, 180.0, today, utc)
        assertEquals(5, o.count)   // 6 entries minus the settlement
        assertEquals(10.0 + 50.0 + 3.0 + 20.0 + 70.0, o.spent, 0.001)
        assertEquals(10.0 + 3.0 + 20.0 + 70.0, o.today, 0.001)
        assertEquals(13.0, o.cash, 0.001); assertEquals(50.0, o.card, 0.001); assertEquals(90.0, o.other, 0.001)
        assertEquals(3.0, o.fees, 0.001)
        assertEquals(o.spent, o.cash + o.card + o.other, 0.001)
        assertEquals(Budgets.Level.WARN, o.level)
        val goa = MoneyOverview.build(list, "Goa", "USD", rates, null, today, utc)
        assertEquals(70.0, goa.spent, 0.001); assertEquals(Budgets.Level.NONE, goa.level)
    }

    @Test fun overviewListsUnconvertedSeparately() {
        val o = MoneyOverview.build(listOf(e("Tea", 1000), e("Mystery", 5000, cur = "XYZ")), null, "USD", rates, null, today, utc)
        assertEquals(10.0, o.spent, 0.001)
        assertEquals(5000L, o.unconverted["XYZ"])
    }

    @Test fun savedRateAtEntryTimeWinsInOverview() {
        val frozen = e("Dinner", 2_500_000, cur = "VND").copy(homeMinor = 5000, homeCurrency = "USD")
        val o = MoneyOverview.build(listOf(frozen), null, "USD", mapOf("USD" to 1.0, "VND" to 50000.0), null, today, utc)
        assertEquals(50.0, o.spent, 0.001)
    }

    @Test fun tripLineMatchesOverviewTotal() {
        val list = listOf(e("a", 1234, ledger = "Vietnam"), e("b", 5000))
        assertEquals("12.34 USD spent", MoneyOverview.tripLine(list, "Vietnam", "USD", rates))
        assertEquals("Nothing spent yet", MoneyOverview.tripLine(list, "Nowhere", "USD", rates))
    }

    @Test fun feeIsItsOwnExpenseUnderFees() {
        val main = e("Cash out", 100_000, cur = "VND", pay = "Cash", ledger = "Vietnam")
        val fee = Fees.expenseFor(main, 500_000, "USD", rates)
        assertEquals("Fees", fee.category); assertEquals(500_000L, fee.amountMinor); assertEquals("Vietnam", fee.ledger)
        assertEquals("Cash", fee.payment); assertEquals(0L, fee.id)
        assertEquals(Cat.FEES, com.travelmate.app.logic.Insights.categoryOf(fee))
        assertEquals(20L, fee.homeMinor)   // 5,000 VND = 0.20 USD
    }

    @Test fun rateAgeWords() {
        assertEquals("No rates saved yet", RateAge.text(null))
        assertEquals("Rates updated today", RateAge.text(0))
        assertEquals("Rates updated 1 day ago", RateAge.text(1))
        assertEquals("Rates updated 5 days ago", RateAge.text(5))
        assertEquals(RateAge.Level.FRESH, RateAge.level(2)); assertEquals(RateAge.Level.OLD, RateAge.level(3)); assertEquals(RateAge.Level.STALE, RateAge.level(7))
        assertNull(RateAge.warning(1)); assertTrue(RateAge.warning(10)!!.contains("far off")); assertTrue(RateAge.warning(null)!!.contains("Update rates"))
        assertEquals("28 Nov 2026", RateAge.dateLabel(ms(LocalDate.of(2026, 11, 28)), utc))
    }

    @Test fun keypad() {
        var s = ""
        "12.50".forEach { s = Keypad.press(s, it.toString()) }
        assertEquals("12.50", s)
        assertEquals("12.50", Keypad.press(s, "7"))        // only two decimals
        assertEquals("12.50", Keypad.press(s, "."))        // one point only
        assertEquals("12.5", Keypad.press(s, "<"))
        assertEquals("0.", Keypad.press("", "."))
        assertEquals("5", Keypad.press("0", "5"))
        assertEquals("", Keypad.press("", "<"))
        assertEquals("123456789012", Keypad.press("123456789012", "3"))
        assertEquals("1", Keypad.press("", "1", maxDecimals = 0))
        assertEquals("1", Keypad.press("1", ".", maxDecimals = 0))
    }

    @Test fun tipMaths() {
        val r = TipMath.compute(86.40, 10.0, 3)!!
        assertEquals(8.64, r.tip, 0.001); assertEquals(95.04, r.total, 0.001); assertEquals(31.68, r.perPerson, 0.001); assertEquals(2.88, r.tipPerPerson, 0.001)
        val up = TipMath.compute(86.40, 10.0, 1, roundUpTotal = true)!!
        assertEquals(96.0, up.total, 0.0); assertEquals(9.6, up.tip, 0.001)
        assertNull(TipMath.compute(0.0, 10.0, 2)); assertNull(TipMath.compute(10.0, -1.0, 2)); assertNull(TipMath.compute(10.0, 10.0, 0))
        assertEquals(0.0, TipMath.compute(10.0, 0.0, 1)!!.tip, 0.0)
    }

    @Test fun priceCheck() {
        val r = PriceCheck.check(150_000.0, "VND", "USD", rates)!!
        assertEquals(6.0, r.inHome, 0.001)
        assertNull(PriceCheck.check(10.0, "XYZ", "USD", rates)); assertNull(PriceCheck.check(null, "VND", "USD", rates))
        assertEquals(150000.0, PriceCheck.fromText("Pho bo  150,000 d")!!, 0.0)
        assertNull(PriceCheck.fromText("hello"))
    }

    @Test fun chartDataFillsEmptyDays() {
        val list = listOf(e("a", 1000), e("b", 500, day = today.minusDays(2)), e("settle", 9000, cat = "Settlement"))
        val d = ChartData.perDay(list, "USD", rates, 7, today, utc)
        assertEquals(7, d.size); assertEquals(today.minusDays(6), d.first().first); assertEquals(today, d.last().first)
        assertEquals(10.0, d.last().second, 0.001); assertEquals(5.0, d[4].second, 0.001); assertEquals(0.0, d[3].second, 0.0)
    }

    @Test fun sharesAddUpTo100() {
        val s = ChartData.shares(listOf("a" to 1.0, "b" to 1.0, "c" to 1.0))
        assertEquals(100, s.sumOf { it.percent })
        assertEquals(100, ChartData.shares(listOf("a" to 33.3, "b" to 33.3, "c" to 33.4, "d" to 0.0)).sumOf { it.percent })
        assertEquals(0, ChartData.shares(emptyList()).size)
        val cats = ChartData.byCategory(listOf(e("Lunch", 3000), e("Taxi", 1000)), "USD", rates)
        assertEquals("Food", cats[0].label); assertEquals(75, cats[0].percent); assertEquals(25, cats[1].percent)
    }

    @Test fun niceMax() {
        assertEquals(1.0, ChartData.niceMax(0.0), 0.0)
        assertEquals(50.0, ChartData.niceMax(37.0), 0.0)
        assertEquals(200.0, ChartData.niceMax(120.0), 0.0)
        assertEquals(100.0, ChartData.niceMax(100.0), 0.0)
        assertEquals(0.5, ChartData.niceMax(0.3), 1e-9)
    }

    @Test fun quickAddSuggestions() {
        val list = listOf(e("Coffee", 300, day = today.minusDays(3), pay = "Cash"), e("Pho", 900, day = today.minusDays(1)), e("coffee", 350, day = today),
            e("Fee: Cash out", 100, cat = "Fees"), e("x paid y back", 10, cat = "Settlement"))
        val r = QuickAdd.recent(list)
        assertEquals(listOf("coffee", "Pho"), r.map { it.title })
        assertEquals("Food", r[0].category)
        assertEquals(listOf("Coffee"), QuickAdd.matching(listOf(e("Coffee", 300)), "cof").map { it.title })
        assertTrue(QuickAdd.matching(list, "c").isEmpty())
        assertTrue(QuickAdd.matching(listOf(e("Coffee", 300)), "coffee").isEmpty())
    }

    @Test fun settleMessageAndReminder() {
        val lines = listOf(SettleMessage.Line("Raj", "Me", 1250, "USD"), SettleMessage.Line("Ann", "Me", 500, "USD"))
        val m = SettleMessage.build("Goa trip", lines)
        assertTrue(m.contains("Raj pays Me 12.50 USD")); assertTrue(m.contains("Ann pays Me 5.00 USD")); assertTrue(m.contains("Goa trip"))
        assertTrue(SettleMessage.build("Goa", emptyList()).contains("even"))
        assertTrue(SettleMessage.reminder("Goa", lines[0]).startsWith("Hi Raj"))
    }

    @Test fun settleUsesFewestPayments() {
        // three friends, one paid for everything: two payments, never three
        val ex = listOf(Expense(title = "Villa", amountMinor = 9000, currency = "USD", category = "Stay", paidBy = "A", participants = "A, B, C", dateMillis = 0, business = false))
        val t = Splitter.settle(ex)
        assertEquals(2, t.size); assertTrue(t.all { it.to == "A" && it.amountMinor == 3000L })
        assertEquals(2, SettleMessage.lines(t).size)
    }
}
