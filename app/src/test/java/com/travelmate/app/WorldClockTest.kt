package com.travelmate.app

import com.travelmate.app.logic.WorldClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class WorldClockTest {
    @Test fun parseDropsBadAndRepeatedAndCaps() {
        assertEquals(listOf("Asia/Kolkata", "Europe/London"), WorldClock.parse("Asia/Kolkata, nope, Europe/London,Asia/Kolkata,UTC,Mars/Base"))
        assertEquals(WorldClock.MAX, WorldClock.parse(listOf("Asia/Tokyo", "Asia/Seoul", "Asia/Dubai", "Asia/Karachi", "Asia/Dhaka", "Asia/Manila", "Asia/Bangkok").joinToString(",")).size)
    }

    @Test fun addMovesToEndAndRejectsNonsense() {
        assertEquals(listOf("Europe/Paris", "Asia/Tokyo"), WorldClock.add(listOf("Asia/Tokyo", "Europe/Paris"), "Asia/Tokyo"))
        assertEquals(listOf("Asia/Tokyo"), WorldClock.add(listOf("Asia/Tokyo"), "Nonsense/Place")); assertEquals(listOf("Asia/Tokyo"), WorldClock.add(listOf("Asia/Tokyo"), "UTC"))
        assertEquals("Ho Chi Minh", WorldClock.city("Asia/Ho_Chi_Minh"))
    }

    @Test fun dayNotesAndWorkingHours() {
        val t = Instant.parse("2026-11-26T20:00:00Z")      // 01:30 next day in Kolkata, 15:00 in New York
        assertEquals("tomorrow", WorldClock.dayNote(ZoneId.of("UTC"), ZoneId.of("Asia/Kolkata"), t))
        assertEquals("same day", WorldClock.dayNote(ZoneId.of("UTC"), ZoneId.of("America/New_York"), t))
        assertEquals("yesterday", WorldClock.dayNote(ZoneId.of("Asia/Kolkata"), ZoneId.of("UTC"), t))
        assertTrue(WorldClock.isWorking(ZoneId.of("America/New_York"), t)); assertFalse(WorldClock.isWorking(ZoneId.of("Asia/Kolkata"), t))
    }
}
