package com.travelmate.app

import com.travelmate.app.logic.HomeClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class HomeClockTest {
    private val t = Instant.parse("2026-11-26T20:00:00Z")      // 01:30 next day in Kolkata, 15:00 in New York, 21:00 in Paris

    @Test fun timeFollowsTheTwelveOrTwentyFourHourSetting() {
        assertEquals("1:30 AM", HomeClock.time(t, ZoneId.of("Asia/Kolkata"), false, Locale.US))
        assertEquals("01:30", HomeClock.time(t, ZoneId.of("Asia/Kolkata"), true, Locale.US))
        assertEquals("3:00 PM", HomeClock.time(t, ZoneId.of("America/New_York"), false, Locale.US))
        assertEquals("Fri 27 Nov", HomeClock.day(t, ZoneId.of("Asia/Kolkata"), Locale.US))
    }

    @Test fun dayNoteAndDifference() {
        val paris = ZoneId.of("Europe/Paris"); val kolkata = ZoneId.of("Asia/Kolkata"); val ny = ZoneId.of("America/New_York")
        assertEquals("tomorrow", HomeClock.dayNote(t, paris, kolkata)); assertEquals("yesterday", HomeClock.dayNote(t, kolkata, ny))
        assertEquals("same day", HomeClock.dayNote(t, paris, ny))
        assertEquals("4.5 h behind home", HomeClock.difference(t, paris, kolkata)); assertEquals("same time as home", HomeClock.difference(t, paris, paris))
        assertEquals("6 h ahead of home", HomeClock.difference(t, paris, ny))
    }

    @Test fun hereClockFollowsASingleZoneCountryWhenThePhoneIsOff() {
        val phone = ZoneId.of("Asia/Kolkata")
        assertEquals(ZoneId.of("Asia/Tokyo"), HomeClock.hereZone(phone, listOf("Asia/Tokyo"), t))           // one-zone country, phone disagrees
        assertEquals(phone, HomeClock.hereZone(phone, listOf("America/New_York", "America/Chicago"), t))      // several zones: keep the phone
        assertEquals(phone, HomeClock.hereZone(phone, listOf("Asia/Kolkata"), t))                             // already right
        assertEquals(phone, HomeClock.hereZone(phone, emptyList(), t))                                         // unknown country
    }

    @Test fun zonesAndNames() {
        assertEquals("Ho Chi Minh", HomeClock.city("Asia/Ho_Chi_Minh")); assertEquals("Kolkata", HomeClock.city("Asia/Calcutta")); assertEquals("Saigon".let { "Ho Chi Minh" }, HomeClock.city("Asia/Saigon")); assertNull(HomeClock.parse("UTC")); assertNull(HomeClock.parse("Nope/Zone")); assertNull(HomeClock.parse(null))
        assertTrue(HomeClock.parse("Asia/Tokyo") != null)
        // old and new names of one place collapse to the current name
        assertEquals(listOf("Asia/Kolkata"), HomeClock.cleanZones(listOf("Asia/Calcutta", "Asia/Kolkata", "Etc/GMT+5", "Bad/Zone")))
        assertEquals(listOf("America/New_York", "America/Chicago"), HomeClock.cleanZones(listOf("America/New_York", "America/Detroit", "America/Chicago")))
    }
}
