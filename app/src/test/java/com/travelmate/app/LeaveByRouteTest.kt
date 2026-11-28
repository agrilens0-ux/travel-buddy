package com.travelmate.app

import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.LeaveBy
import com.travelmate.app.logic.Route
import com.travelmate.app.logic.Routing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaveByRouteTest {
    private val at = 10_000_000_000L
    private val route = Route("Office", Routing.WALK, 1500.0, 1080.0, listOf(LatLon(48.8500, 2.3500), LatLon(48.8550, 2.3550)), emptyList(), 0)

    @Test fun routeTimeSetsTheLeaveTime() {
        val r = LeaveBy.fromRoute(1080.0, true, at)                     // 18 min walk + 10 min spare
        assertEquals(18, r.travelMinutes); assertEquals(at - 28 * 60_000L, r.leaveAtMillis); assertTrue(r.walking)
        assertEquals("a short route is at least a minute", 1, LeaveBy.fromRoute(5.0, false, at).travelMinutes)
        assertEquals("seconds round up", 19, LeaveBy.fromRoute(1081.0, true, at).travelMinutes)
    }

    @Test fun aSavedRouteOnlyCountsWhenItStartsAtTheHotelAndEndsAtThePlace() {
        assertTrue(LeaveBy.routeFits(route, 48.8501, 2.3501, 48.8550, 2.3551))
        assertFalse("starts elsewhere", LeaveBy.routeFits(route, 48.9, 2.4, 48.8550, 2.3550))
        assertFalse("ends at another place", LeaveBy.routeFits(route, 48.8500, 2.3500, 48.87, 2.37))
        assertFalse("empty route", LeaveBy.routeFits(route.copy(points = emptyList()), 0.0, 0.0, 0.0, 0.0))
    }
}
