package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.logic.CurrencyPairs
import com.travelmate.app.logic.ExpenseReport
import com.travelmate.app.logic.ExpenseSummary
import com.travelmate.app.logic.Insights
import com.travelmate.app.logic.Ledgers
import com.travelmate.app.logic.RateTrend
import com.travelmate.app.money.LedgerStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class LedgersAndPairsTest {
    private val utc = ZoneOffset.UTC
    private val t0 = 1_700_000_000_000L
    private fun ex(title: String, minor: Long, ledger: String = "", business: Boolean = false, cur: String = "USD", payment: String = "", cat: String = "", at: Long = t0) =
        Expense(title = title, amountMinor = minor, currency = cur, category = cat, paidBy = "Me", participants = "Me", dateMillis = at, business = business, payment = payment, ledger = ledger)

    // ---------- headings ----------
    @Test fun emptyHeadingMeansPersonalAndNamesAreKeptTidy() {
        assertEquals("Personal", Ledgers.of(ex("a", 1)))
        assertEquals("Goa trip", Ledgers.of(ex("a", 1, ledger = "Goa trip")))
        assertEquals("Group: Goa trip", Ledgers.clean("  Group:   Goa\n trip  "))
        assertNull(Ledgers.clean("   "))
        assertEquals(Ledgers.MAX_LEN, Ledgers.clean("x".repeat(100))!!.length)
        assertEquals("", Ledgers.stored("personal"))          // the default is stored as empty, whatever the case
        assertEquals("Business", Ledgers.stored("Business"))
    }

    @Test fun headingListHasPersonalFirstIsCaseInsensitiveAndKeepsEmptyOnes() {
        val list = listOf(ex("a", 1, "Business"), ex("b", 1, "business"), ex("c", 1), ex("d", 1, "Goa trip"))
        assertEquals(listOf("Personal", "Business", "Goa trip"), Ledgers.names(list))
        assertEquals(listOf("Personal", "Business", "Goa trip", "Spain"), Ledgers.names(list, listOf("goa TRIP", "Spain")))
        assertEquals("Goa trip", Ledgers.canonical("goa TRIP", Ledgers.names(list)))
        assertEquals("New one", Ledgers.canonical(" New   one ", Ledgers.names(list)))
    }

    @Test fun eachHeadingHasItsOwnTotalAndGroupSplitsNeverMixIn() {
        val rates = mapOf("USD" to 1.0)
        val list = listOf(ex("lunch", 1_000), ex("dinner", 2_000, "Goa trip"), ex("hotel", 5_000, "Goa trip"), ex("flight", 40_000, "Business", business = true),
            ex("Raj paid me back", 2_000, "Goa trip", cat = Insights.SETTLEMENT))
        val t = Ledgers.totals(list, "USD", rates).associate { it.name to it.total }
        assertEquals(10.0, t["Personal"]!!, 0.001); assertEquals(70.0, t["Goa trip"]!!, 0.001); assertEquals(400.0, t["Business"]!!, 0.001)
        assertEquals(2, Ledgers.filter(list, "Goa trip").count { it.category != Insights.SETTLEMENT })
        assertEquals(list.size, Ledgers.filter(list, null).size)
        // the headings add up to the whole, so nothing is counted twice or lost
        assertEquals(Insights.summarize(list, "USD", rates, zone = utc).total, t.values.sum(), 0.001)
    }

    @Test fun summaryCutsTheSameMoneyFourWaysAndTheCutsAddUp() {
        val rates = mapOf("USD" to 1.0, "VND" to 25_000.0)
        val day = 86_400_000L
        val list = listOf(ex("lunch", 1_000, payment = "Cash"), ex("taxi", 500, "Goa trip", payment = "Card", at = t0 + day), ex("hotel", 25_000_00, "Business", business = true, cur = "VND", at = t0 + day),
            ex("mystery", 700, cur = "XYZ"))
        val s = ExpenseSummary.build(list, "USD", rates, utc)
        assertEquals(4, s.count)
        assertEquals(1_000 / 100.0 + 5.0 + 1_000.0 * 0 + (25_000_00 / 100.0 / 25_000.0), s.total, 0.001)
        listOf(s.byCategory.map { it.second }, s.byDay.map { it.second }, s.byPayment.map { it.second }, s.byLedger.map { it.second }).forEach { assertEquals(s.total, it.sum(), 0.001) }
        assertEquals(mapOf("XYZ" to 700L), s.notConverted)           // never added to the total
        assertEquals(s.total, s.business + s.personal, 0.001)
        assertEquals(2, s.byDay.size); assertTrue(s.byPayment.any { it.first == "Not said" })
    }

    @Test fun reportCanBeForOneHeadingAndShowsBusinessAndPersonalSplit() {
        val list = listOf(ex("lunch", 1_000), ex("dinner", 2_000, "Goa trip"), ex("flight", 40_000, "Business", business = true), ex("hotel", 9_000, "Goa trip", business = true))
        val all = ExpenseReport.build(list, Long.MIN_VALUE, Long.MAX_VALUE, false, "USD")
        assertEquals(4, all.lines.size); assertEquals(49_000L, all.businessHomeMinor); assertNull(all.ledger)
        val goa = ExpenseReport.build(list, Long.MIN_VALUE, Long.MAX_VALUE, false, "USD", "goa TRIP")
        assertEquals(2, goa.lines.size); assertEquals(11_000L, goa.totalHomeMinor); assertEquals(9_000L, goa.businessHomeMinor)
        val text = ExpenseReport.sections(goa, "Everything", false, utc).first().lines.joinToString("\n")
        assertTrue(text.contains("Heading: goa TRIP")); assertTrue(text.contains("Business: 90.00 USD")); assertTrue(text.contains("Personal: 20.00 USD"))
        // the default spreadsheet keeps its old columns; the new one adds the heading
        assertEquals("date,description,category,business,paid with,amount,currency,amount in USD", ExpenseReport.csv(goa, utc).lines().first())
        val withH = ExpenseReport.csv(goa, utc, withHeading = true).trim().split("\r\n")
        assertTrue(withH[0].endsWith(",heading")); assertTrue(withH[1].endsWith(",Goa trip")); assertTrue(withH.last().startsWith("TOTAL"))
        assertEquals(withH[0].count { it == ',' }, withH.last().count { it == ',' })
    }

    @Test fun savedHeadingNamesRoundTripThroughTheSettingsText() {
        val raw = LedgerStore.encode(listOf("Goa trip", "goa TRIP", "  Spain  ", ""))
        assertEquals(listOf("Goa trip", "Spain"), LedgerStore.decode(raw))
        assertEquals(emptyList<String>(), LedgerStore.decode(null))
    }

    // ---------- currency pairs ----------
    @Test fun savingAPairWorksAndSaysWhyWhenItCannot() {
        var list = emptyList<RateTrend.Pair>()
        CurrencyPairs.save(list, "USD", "VND").also { assertTrue(it.saved); list = it.list; assertEquals("Saved USD to VND.", it.message) }
        assertEquals(listOf(RateTrend.Pair("USD", "VND")), list)
        assertEquals("USD to VND is already saved.", CurrencyPairs.save(list, "usd", "vnd").message)
        assertFalse(CurrencyPairs.save(list, "USD", "USD").saved)
        assertFalse(CurrencyPairs.save(list, "US", "VND").saved)
        assertFalse(CurrencyPairs.save(list, "", "").saved)
        // it survives being written to the settings and read back
        assertEquals(list, RateTrend.parseFavourites(RateTrend.encodeFavourites(list)))
    }

    @Test fun aFullListIsRefusedWithAMessageInsteadOfSilentlyDroppingAPair() {
        val codes = listOf("AUD", "BRL", "CAD", "CHF", "CNY", "EUR", "GBP", "HKD", "IDR", "INR", "JPY", "KRW")
        var list = codes.fold(emptyList<RateTrend.Pair>()) { l, c -> CurrencyPairs.save(l, "USD", c).list }
        assertEquals(RateTrend.MAX_FAVOURITES, list.size)
        val r = CurrencyPairs.save(list, "USD", "THB")
        assertFalse(r.saved); assertEquals(list, r.list); assertTrue(r.message.contains("Remove one"))
        assertEquals(RateTrend.MAX_FAVOURITES, RateTrend.parseFavourites(RateTrend.encodeFavourites(list)).size)
    }

    @Test fun searchFindsCurrenciesByCodeOrName() {
        val all = CurrencyPairs.codes(mapOf("USD" to 1.0, "VND" to 25_000.0, "INR" to 83.0, "EUR" to 0.9, "THB" to 35.0, "bad" to 1.0))
        assertEquals(listOf("EUR", "INR", "THB", "USD", "VND"), all)
        assertEquals("Vietnamese Dong", CurrencyPairs.name("VND"))
        assertEquals("VND", CurrencyPairs.search(all, "dong").first())
        assertEquals("INR", CurrencyPairs.search(all, "ind").first())
        assertEquals("THB", CurrencyPairs.search(all, "thb").first())
        assertEquals(emptyList<String>(), CurrencyPairs.search(all, "zzzz"))
        assertEquals(listOf("VND", "EUR", "INR", "THB", "USD"), CurrencyPairs.search(all, "", prefer = listOf("VND")))
        assertEquals("XYZ", CurrencyPairs.name("XYZ"))
        // before any download there is still a list to choose from
        assertTrue("USD" in CurrencyPairs.codes(emptyMap()) && "VND" in CurrencyPairs.codes(emptyMap()))
    }
}
