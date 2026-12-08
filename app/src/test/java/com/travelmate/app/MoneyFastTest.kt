package com.travelmate.app

import com.travelmate.app.logic.CurrencyPick
import com.travelmate.app.logic.RateTrend
import com.travelmate.app.logic.RecentPairs
import com.travelmate.app.logic.SplitBill
import com.travelmate.app.logic.SplitBill.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyFastTest {
    @Test fun currencyStartsInTheTripCurrency() {
        assertEquals("VND", CurrencyPick.initial("vnd", "EUR", "INR", "USD"))
        assertEquals("EUR", CurrencyPick.initial(null, "EUR", "INR", "USD"))
        assertEquals("INR", CurrencyPick.initial(null, null, "INR", "USD"))
        assertEquals("USD", CurrencyPick.initial(null, "", "", "USD"))
        assertEquals("USD", CurrencyPick.initial(null, null, null, "??"))
    }

    @Test fun recentPairsKeepThreeNewestFirstWithoutRepeats() {
        fun p(a: String, b: String) = RateTrend.Pair(a, b)
        var l = emptyList<RateTrend.Pair>()
        l = RecentPairs.push(l, p("VND", "USD"))
        l = RecentPairs.push(l, p("EUR", "USD"))
        l = RecentPairs.push(l, p("VND", "USD"))
        assertEquals(listOf(p("VND", "USD"), p("EUR", "USD")), l)
        l = RecentPairs.push(l, p("THB", "USD")); l = RecentPairs.push(l, p("JPY", "USD"))
        assertEquals(listOf(p("JPY", "USD"), p("THB", "USD"), p("VND", "USD")), l)
        assertEquals(l, RecentPairs.push(l, p("USD", "USD")))   // same currency twice is not a pair
    }

    @Test fun onePayerEqualSplit() {
        val people = listOf(Person("Me", 12000), Person("Raj", 0), Person("Mia", 0), Person("Tom", 0))
        assertEquals(3000, SplitBill.share(people))
        val t = SplitBill.transfers(people, "EUR")
        assertEquals(3, t.size)
        assertTrue(t.all { it.to == "Me" && it.amountMinor == 3000L && it.currency == "EUR" })
        assertEquals(setOf("Raj", "Mia", "Tom"), t.map { it.from }.toSet())
    }

    @Test fun twoPayersFewestPayments() {
        // Me paid 60, Raj paid 30, Mia paid 0: each share is 30, so Mia pays Me 30 and nothing else
        val t = SplitBill.transfers(listOf(Person("Me", 6000), Person("Raj", 3000), Person("Mia", 0)), "USD")
        assertEquals(1, t.size)
        assertEquals("Mia", t[0].from); assertEquals("Me", t[0].to); assertEquals(3000L, t[0].amountMinor)
    }

    @Test fun leftoverCentsAlwaysBalance() {
        val t = SplitBill.transfers(listOf(Person("A", 1000), Person("B", 0), Person("C", 0)), "USD")   // 10.00 between 3
        assertEquals(666L, t.sumOf { it.amountMinor })   // A keeps 3.34, B and C owe 3.33 each
    }

    @Test fun nothingToPayCases() {
        assertTrue(SplitBill.transfers(listOf(Person("Me", 0), Person("Raj", 0)), "USD").isEmpty())
        assertTrue(SplitBill.transfers(listOf(Person("Me", 500)), "USD").isEmpty())
        assertTrue(SplitBill.transfers(listOf(Person("Me", 500), Person("  ", 0)), "USD").isEmpty())
        assertTrue(SplitBill.transfers(listOf(Person("Me", 1000), Person("Raj", 1000)), "USD").isEmpty())
    }

    @Test fun namesWithCommasAndSpacesAreCleaned() {
        assertEquals("Raj K", SplitBill.cleanName("  Raj,   K "))
        val t = SplitBill.transfers(listOf(Person("Me", 2000), Person("Raj, Jr", 0)), "USD")
        assertEquals("Raj Jr", t.single().from)
    }

    @Test fun messageIsPlainAndComplete() {
        val m = SplitBill.message("Dinner", listOf(Person("Me", 12000), Person("Raj", 0), Person("Mia", 0), Person("Tom", 0)), "EUR")
        val lines = m.split("\n")
        assertEquals("Splitting Dinner: 120.00 EUR between 4 people, 30.00 EUR each.", lines[0])
        assertEquals(listOf("- Raj pays Me 30.00 EUR", "- Mia pays Me 30.00 EUR", "- Tom pays Me 30.00 EUR"), lines.subList(1, 4))
        assertEquals("Sent from Travel Buddy.", lines[4])
        assertTrue(SplitBill.message("", listOf(Person("Me", 0), Person("Raj", 0)), "USD").contains("Everyone is even"))
        assertTrue(SplitBill.message("", listOf(Person("Me", 0), Person("Raj", 0)), "USD").startsWith("Splitting our bill"))
    }

    @Test fun defaultNames() {
        assertEquals(listOf("Me", "Friend 2", "Friend 3"), SplitBill.defaultNames(3))
        assertEquals(2, SplitBill.defaultNames(0).size)
        assertEquals(12, SplitBill.defaultNames(99).size)
    }
}
