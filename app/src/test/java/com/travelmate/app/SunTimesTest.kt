package com.travelmate.app

import com.travelmate.app.logic.SunTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SunTimesTest {
    private fun utcMinutes(millis: Long): Int {
        val t = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC)
        return t.hour * 60 + t.minute
    }

    // London, 21 June 2024: sunrise 04:43 and sunset 21:21 (BST), that is 03:43 and 20:21 UTC
    @Test fun londonSummerSolstice() {
        val d = SunTimes.compute(51.5074, -0.1278, LocalDate.of(2024, 6, 21))
        assertEquals((3 * 60 + 43).toDouble(), utcMinutes(d.sunriseUtcMillis!!).toDouble(), 2.0)
        assertEquals((20 * 60 + 21).toDouble(), utcMinutes(d.sunsetUtcMillis!!).toDouble(), 2.0)
    }

    // New York, 21 December 2024: sunrise 07:17 and sunset 16:32 (EST), that is 12:17 and 21:32 UTC
    @Test fun newYorkWinterSolstice() {
        val d = SunTimes.compute(40.7128, -74.0060, LocalDate.of(2024, 12, 21))
        assertEquals((12 * 60 + 17).toDouble(), utcMinutes(d.sunriseUtcMillis!!).toDouble(), 2.0)
        assertEquals((21 * 60 + 32).toDouble(), utcMinutes(d.sunsetUtcMillis!!).toDouble(), 2.0)
    }

    @Test fun polarDayAndNight() {
        val summer = SunTimes.compute(78.22, 15.65, LocalDate.of(2024, 6, 21))
        assertNull(summer.sunriseUtcMillis)
        assertNotNull(summer.note)
        val winter = SunTimes.compute(78.22, 15.65, LocalDate.of(2024, 12, 21))
        assertNull(winter.sunsetUtcMillis)
        assertNotNull(winter.note)
    }
}
