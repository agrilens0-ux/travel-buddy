package com.travelmate.app

import com.travelmate.app.logic.Packing
import com.travelmate.app.logic.TravelMode
import com.travelmate.app.logic.WeatherDay
import com.travelmate.app.logic.WeatherLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherPackingTest {
    private val sample = """{"daily":{"time":["2026-11-26","2026-11-27","2026-11-28"],"weather_code":[0,63,95],"temperature_2m_max":[31.2,28.0,29.5],
        "temperature_2m_min":[22.1,21.0,null],"precipitation_sum":[0.0,12.4,5.0],"precipitation_probability_max":[5,90,null]}}"""

    @Test fun forecastIsParsedAndIncompleteDaysAreSkipped() {
        val d = WeatherLogic.parse(sample)
        assertEquals(2, d.size)                                    // the third day has no minimum temperature
        assertEquals("2026-11-26", d[0].date); assertEquals(31.2, d[0].maxC, 0.001); assertEquals(90, d[1].rainChance)
    }

    @Test fun nonsenseGivesNothing() {
        assertTrue(WeatherLogic.parse("<html>").isEmpty()); assertTrue(WeatherLogic.parse("").isEmpty()); assertTrue(WeatherLogic.parse("{}").isEmpty())
    }

    @Test fun urlHasRoundedPositionOnly() {
        val u = WeatherLogic.url(10.776889, 106.700806)
        assertTrue(u.contains("latitude=10.78")); assertTrue(u.contains("longitude=106.70")); assertFalse(u.contains("10.776889"))
    }

    @Test fun codesAreDescribed() {
        assertEquals("Clear sky", WeatherLogic.describe(0)); assertEquals("Thunderstorm", WeatherLogic.describe(95)); assertEquals("Unknown", WeatherLogic.describe(1234))
    }

    @Test fun summaryAndAdviceFollowTheForecast() {
        val d = WeatherLogic.parse(sample)
        assertEquals("21 to 31 °C, rain likely on 1 of 2 days.", WeatherLogic.summary(d))
        val extras = WeatherLogic.packingExtras(d)
        assertTrue("Umbrella or rain jacket" in extras); assertTrue("Sunscreen" in extras); assertFalse("Warm jacket" in extras)
        assertTrue(WeatherLogic.packingExtras(listOf(WeatherDay("2026-12-01", 8.0, -2.0, 0.0, 0, 3))).containsAll(listOf("Warm jacket", "Thermal layers")))
        assertTrue(WeatherLogic.packingExtras(emptyList()).isEmpty())
    }

    @Test fun staleness() {
        assertTrue(WeatherLogic.isStale(0, 10_000_000)); assertFalse(WeatherLogic.isStale(9_000_000, 10_000_000)); assertTrue(WeatherLogic.isStale(1_000_000, 100_000_000))
    }

    @Test fun dayLabels() { assertEquals("Fri 27 Nov", WeatherLogic.dayLabel("2026-11-27")); assertEquals("bad", WeatherLogic.dayLabel("bad")) }

    // ---------------- packing ----------------
    @Test fun everyModeHasAPackingAndHomeList() {
        TravelMode.entries.forEach {
            assertTrue(it.name, Packing.packingTemplate(it).values.sumOf { l -> l.size } >= 20)
            assertTrue(it.name, Packing.homeTemplate(it).values.sumOf { l -> l.size } >= 12)
        }
    }

    @Test fun businessAndFamilyGetTheirOwnItems() {
        assertTrue("Business cards" in Packing.packingTemplate(TravelMode.BUSINESS).getValue("Work"))
        assertTrue("Set an out-of-office reply" in Packing.homeTemplate(TravelMode.BUSINESS).getValue("Work"))
        assertFalse(Packing.homeTemplate(TravelMode.HOLIDAY).containsKey("Work"))
        assertTrue(Packing.packingTemplate(TravelMode.FAMILY).containsKey("Family"))
    }

    @Test fun addingTwiceNeverDuplicates() {
        val first = Packing.items(Packing.PACK, Packing.packingTemplate(TravelMode.HOLIDAY))
        val again = Packing.items(Packing.PACK, Packing.packingTemplate(TravelMode.HOLIDAY), existing = first.map { it.text.uppercase() })
        assertTrue(first.isNotEmpty()); assertTrue(again.isEmpty())
        assertEquals(first.size, first.map { it.text }.distinct().size)
    }

    @Test fun progressCountsTicks() {
        val l = Packing.items(Packing.HOME, mapOf("A" to listOf("x", "y", "z"))).mapIndexed { i, p -> p.copy(done = i == 0) }
        assertEquals(1 to 3, Packing.progress(l))
    }
}
