package com.travelmate.app

import com.travelmate.app.logic.LeaveBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.DateFormat
import java.util.Locale
import java.util.TimeZone

class LeaveByTest {
    private val at = 10_000_000_000L

    @Test fun shortTripsAreWalked() {
        val r = LeaveBy.estimate(500.0, at)          // 650 m of streets: 8 minutes on foot
        assertTrue(r.walking); assertEquals(8, r.travelMinutes); assertEquals(at - 18 * 60_000L, r.leaveAtMillis)
    }

    @Test fun longerTripsUseTaxiWithWaiting() {
        val r = LeaveBy.estimate(5000.0, at)         // 6.5 km: 20 min + 8 min wait
        assertFalse(r.walking); assertEquals(28, r.travelMinutes); assertEquals(at - 38 * 60_000L, r.leaveAtMillis)
    }

    @Test fun walkingLimitAndTinyDistances() {
        assertTrue(LeaveBy.estimate(1150.0, at).walking)         // 1,495 m
        assertFalse(LeaveBy.estimate(1200.0, at).walking)        // 1,560 m
        assertEquals(1, LeaveBy.estimate(0.0, at).travelMinutes); assertEquals(1, LeaveBy.estimate(-5.0, at).travelMinutes)
    }

    @Test fun textMentionsModeAndIsHonest() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val f = DateFormat.getTimeInstance(DateFormat.SHORT, Locale.US)
        val t = LeaveBy.describe(LeaveBy.estimate(500.0, 3_600_000L * 12), f)
        assertTrue(t.startsWith("Leave by 11:42")); assertTrue(t.contains("on foot")); assertTrue(t.contains("no live traffic"))
        assertTrue(LeaveBy.describe(LeaveBy.estimate(9000.0, at), f).contains("taxi or local transport"))
    }
}
