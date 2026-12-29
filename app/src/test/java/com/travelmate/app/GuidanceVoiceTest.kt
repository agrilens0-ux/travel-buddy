package com.travelmate.app

import com.travelmate.app.logic.Guidance
import com.travelmate.app.logic.GuidanceVoice
import com.travelmate.app.logic.GuidanceVoice.Kind
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Route
import com.travelmate.app.logic.RouteStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidanceVoiceTest {
    private val a = LatLon(0.0, 0.0)
    private val route = Route("Hotel", "walk", 500.0, 400.0, listOf(a, LatLon(0.0, 0.002), LatLon(0.002, 0.002)),
        listOf(RouteStep("Head east", 220.0, a), RouteStep("Turn left onto Main Street", 220.0, LatLon(0.0, 0.002)), RouteStep("You have arrived", 0.0, LatLon(0.002, 0.002))), 0L)

    private fun p(step: Int, toNext: Double, remaining: Double = 400.0, off: Double = 0.0, arrived: Boolean = false) =
        Guidance.Progress(step, toNext, remaining, off, arrived)

    @Test fun announcesAheadThenAtTheTurnAndNeverRepeats() {
        val v = GuidanceVoice(route)
        val far = v.next(p(1, 200.0))
        assertEquals(Kind.FAR, far.kind); assertEquals("In 200 m, Turn left onto Main Street", far.text)
        assertEquals(Kind.NONE, v.next(p(1, 150.0)).kind)                       // same turn, still far: silent
        val near = v.next(p(1, 30.0))
        assertEquals(Kind.NEAR, near.kind); assertEquals("Turn left onto Main Street", near.text)
        assertEquals(Kind.NONE, v.next(p(1, 10.0)).kind)                        // already said
        assertEquals(Kind.FAR, v.next(p(2, 180.0)).kind)                        // next turn is announced afresh
    }

    @Test fun arrivalIsSaidOnce() {
        val v = GuidanceVoice(route)
        assertEquals(Kind.ARRIVED, v.next(p(2, 0.0, 10.0, arrived = true)).kind)
        assertEquals(Kind.NONE, v.next(p(2, 0.0, 5.0, arrived = true)).kind)
    }

    @Test fun offRouteIsSaidOnceAndBackOnRouteIsNoted() {
        val v = GuidanceVoice(route)
        v.next(p(1, 200.0))
        val off = v.next(p(1, 200.0, off = 120.0))
        assertEquals(Kind.OFF_ROUTE, off.kind); assertTrue(off.text.contains("off the route"))
        assertEquals(Kind.NONE, v.next(p(1, 200.0, off = 150.0)).kind)
        assertEquals(Kind.BACK_ON_ROUTE, v.next(p(1, 190.0, off = 5.0)).kind)
    }

    @Test fun notificationLineSaysWhatToDoNext() {
        assertEquals("Turn left onto Main Street" to "in 120 m · 400 m left", GuidanceVoice.notificationLine(route, p(1, 120.0)))
        assertEquals("You have arrived" to "", GuidanceVoice.notificationLine(route, p(2, 0.0, 5.0, arrived = true)))
        assertEquals("Off the route", GuidanceVoice.notificationLine(route, p(1, 100.0, off = 90.0)).first)
    }
}
