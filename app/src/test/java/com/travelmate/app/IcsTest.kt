package com.travelmate.app

import com.travelmate.app.data.Event
import com.travelmate.app.logic.Ics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsTest {
    // 2026-11-26 09:30:00 UTC
    private val t = 1_795_685_400_000L

    @Test fun eventHasUtcTimesAlertAndEscapes() {
        val s = Ics.build(listOf(Event(id = 7, title = "Meeting: Lee, Co; review", timeMillis = t, notes = "Line1\nLine2")), now = t)
        assertTrue(s.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0")); assertTrue(s.trimEnd().endsWith("END:VCALENDAR"))
        assertTrue(s.contains("DTSTART:20261126T093000Z")); assertTrue(s.contains("DTEND:20261126T103000Z"))
        assertTrue(s.contains("SUMMARY:Meeting: Lee\\, Co\\; review")); assertTrue(s.contains("DESCRIPTION:Line1\\nLine2"))
        assertTrue(s.contains("TRIGGER:-PT15M")); assertTrue(s.contains("UID:travelmate-7-"))
    }

    @Test fun placeBecomesLocationAndGeo() {
        val s = Ics.build(listOf(Event(id = 1, title = "Dinner", timeMillis = t, placeName = "Pho 24, Hanoi", lat = 21.0285, lon = 105.8542)), now = t)
        assertTrue(s.contains("LOCATION:Pho 24\\, Hanoi")); assertTrue(s.contains("GEO:21.028500;105.854200"))
    }

    @Test fun noNotesNoDescriptionAndSortedByTime() {
        val s = Ics.build(listOf(Event(id = 2, title = "B", timeMillis = t + 1000), Event(id = 1, title = "A", timeMillis = t)), now = t)
        assertFalse(s.contains("DESCRIPTION:Line")); assertTrue(s.indexOf("SUMMARY:A") < s.indexOf("SUMMARY:B"))
        assertEquals(2, Regex("BEGIN:VEVENT").findAll(s).count())
    }

    @Test fun longLinesAreFolded() {
        val s = Ics.build(listOf(Event(id = 1, title = "x".repeat(200), timeMillis = t)), now = t)
        assertTrue(s.lines().all { it.length <= 76 })
        assertTrue(s.replace("\r\n ", "").contains("SUMMARY:" + "x".repeat(200)))
    }
}
