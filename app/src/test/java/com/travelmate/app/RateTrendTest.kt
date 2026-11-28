package com.travelmate.app

import com.travelmate.app.logic.RateTrend
import com.travelmate.app.logic.RateTrend.Freshness
import com.travelmate.app.logic.RateTrend.Pair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RateTrendTest {
    @Test fun favouritesAreCleanedAndCapped() {
        assertEquals(listOf(Pair("VND", "USD")), RateTrend.parseFavourites("vnd>usd, VND>USD, USD>USD, x>y, junk,"))
        val many = (1..9).joinToString(",") { "AA${'A' + it}>USD" }
        assertEquals(RateTrend.MAX_FAVOURITES, RateTrend.parseFavourites(many).size)
        val l = RateTrend.add(listOf(Pair("VND", "USD"), Pair("EUR", "USD")), Pair("EUR", "USD"))
        assertEquals(listOf(Pair("EUR", "USD"), Pair("VND", "USD")), l)
        assertEquals(l, RateTrend.add(l, Pair("EUR", "EUR")))
        assertEquals(l, RateTrend.parseFavourites(RateTrend.encodeFavourites(l)))
    }

    @Test fun historyRoundTripsAndTrimsOldDays() {
        var h: Map<Long, Map<String, Double>> = emptyMap()
        for (d in 100L..140L) h = RateTrend.record(h, d, mapOf("USD" to 1.0, "VND" to 25_000.0 + d, "EUR" to 0.9), setOf("VND", "EUR"))
        assertEquals(RateTrend.MAX_DAYS, h.size); assertTrue(h.keys.min() == 111L)
        assertEquals(h, RateTrend.decodeHistory(RateTrend.encodeHistory(h)))
        assertEquals(h, RateTrend.record(h, 140, mapOf("USD" to 1.0), setOf("ZZZ")))   // nothing tracked is known: unchanged
        assertTrue(RateTrend.decodeHistory("not json").isEmpty()); assertTrue(RateTrend.decodeHistory(null).isEmpty())
    }

    @Test fun seriesAndChange() {
        val h = mapOf(1L to mapOf("VND" to 25_000.0, "USD" to 1.0), 2L to mapOf("VND" to 26_000.0, "USD" to 1.0), 3L to mapOf("VND" to 25_000.0))
        val s = RateTrend.series(h, "USD", "VND")
        assertEquals(listOf(25_000.0, 26_000.0), s)          // day 3 lacks USD, so it is skipped
        assertEquals(4.0, RateTrend.changePercent(s)!!, 0.001)
        assertNull(RateTrend.changePercent(listOf(1.0)))
        assertEquals("Up 4.0% over the saved days.", RateTrend.describeChange(4.0)); assertEquals("Down 2.5% over the saved days.", RateTrend.describeChange(-2.5))
        assertEquals("Steady over the saved days.", RateTrend.describeChange(0.05)); assertTrue(RateTrend.describeChange(null).contains("few days"))
    }

    @Test fun widgetTextsAndReadableUnits() {
        val r = mapOf("USD" to 1.0, "VND" to 25_000.0, "EUR" to 0.9)
        assertEquals(1.0, RateTrend.unitFor(0.5), 0.0); assertEquals(10_000.0, RateTrend.unitFor(0.00004), 0.0); assertEquals(100.0, RateTrend.unitFor(0.002), 0.0); assertEquals(1.0, RateTrend.unitFor(null), 0.0)
        assertEquals("10,000 VND = 0.40 USD", RateTrend.widgetLines("VND", "USD", r, 0).first); assertEquals("Rates up to date", RateTrend.widgetLines("VND", "USD", r, 0).second)
        assertEquals("1.00 EUR = 1.11 USD", RateTrend.widgetLines("EUR", "USD", r, 3).first); assertTrue(RateTrend.widgetLines("EUR", "USD", r, 3).second.contains("3 days"))
        assertEquals("No rates yet", RateTrend.widgetLines("A", "B", emptyMap(), null).first); assertEquals("Save a pair", RateTrend.widgetLines(null, null, r, 0).first)
        assertEquals("Rate not found", RateTrend.widgetLines("XXX", "USD", r, 0).second)
    }

    @Test fun freshnessBadges() {
        assertEquals(Freshness.NONE, RateTrend.freshness(null, false)); assertEquals(Freshness.NONE, RateTrend.freshness(3, false))
        assertEquals(Freshness.FRESH, RateTrend.freshness(1, true)); assertEquals(Freshness.OKAY, RateTrend.freshness(5, true)); assertEquals(Freshness.OLD, RateTrend.freshness(9, true))
        assertEquals("Rates 5 days old", RateTrend.badge(Freshness.OKAY, 5)); assertTrue(RateTrend.badge(Freshness.OLD, 9).contains("update"))
    }
}
