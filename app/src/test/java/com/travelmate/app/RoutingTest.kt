package com.travelmate.app

import com.travelmate.app.logic.Guidance
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Route
import com.travelmate.app.logic.RouteStep
import com.travelmate.app.logic.Routing
import com.travelmate.app.logic.RoutingException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutingTest {
    private val sample = """{"code":"Ok","routes":[{"distance":1500.4,"duration":1080.0,
        "geometry":{"type":"LineString","coordinates":[[2.3500,48.8500],[2.3500,48.8550],[2.3550,48.8550]]},
        "legs":[{"steps":[
          {"distance":556.0,"name":"Rue A","maneuver":{"type":"depart","location":[2.3500,48.8500],"bearing_after":2}},
          {"distance":370.0,"name":"Rue B","maneuver":{"type":"turn","modifier":"right","location":[2.3500,48.8550]}},
          {"distance":0.0,"name":"","maneuver":{"type":"arrive","modifier":"right","location":[2.3550,48.8550]}}]}]}]}"""

    @Test fun urlHasLonLatOrderAndTheRightService() {
        val u = Routing.url(Routing.WALK, LatLon(48.85, 2.35), LatLon(48.86, 2.36))
        assertTrue(u.startsWith("https://routing.openstreetmap.de/routed-foot/route/v1/foot/2.350000,48.850000;2.360000,48.860000"))
        assertTrue(u.contains("steps=true") && u.contains("geometries=geojson"))
        assertTrue(Routing.url(Routing.DRIVE, LatLon(1.0, 2.0), LatLon(3.0, 4.0)).contains("routed-car/route/v1/driving/2.000000,1.000000;4.000000,3.000000"))
        assertEquals(Routing.WALK, Routing.defaultMode(900.0)); assertEquals(Routing.DRIVE, Routing.defaultMode(5000.0))
    }

    @Test fun parseReadsLineStepsAndTotals() {
        val r = Routing.parse(sample, "Hotel", Routing.WALK, 7L)
        assertEquals(3, r.points.size); assertEquals(48.85, r.points[0].lat, 1e-9); assertEquals(2.35, r.points[0].lon, 1e-9)
        assertEquals(1500.4, r.distanceM, 0.01); assertEquals("Hotel", r.name)
        assertEquals(listOf("Head north on Rue A", "Turn right onto Rue B", "Your destination is on the right"), r.steps.map { it.text })
    }

    @Test fun badAnswersGiveAPlainMessage() {
        for (bad in listOf("<html>", """{"code":"NoRoute"}""", """{"code":"Ok","routes":[]}""", """{"code":"Ok","routes":[{"geometry":{"coordinates":[[1,2]]},"legs":[]}]}""")) {
            try { Routing.parse(bad, "x", Routing.WALK, 0); org.junit.Assert.fail(bad) } catch (e: RoutingException) { assertTrue(e.message!!.isNotBlank()) }
        }
    }

    @Test fun instructionsAreInPlainWords() {
        assertEquals("Turn left onto Main St", Routing.instruction("turn", "left", "Main St", null))
        assertEquals("Bear right", Routing.instruction("turn", "slight right", "", null))
        assertEquals("At the roundabout, take exit 2 onto Ring Rd", Routing.instruction("roundabout", null, "Ring Rd", 2))
        assertEquals("Make a U-turn", Routing.instruction("turn", "uturn", "", null))
        assertEquals("Continue straight on Hill Rd", Routing.instruction("continue", "straight", "Hill Rd", null))
        assertEquals("Keep left onto A1", Routing.instruction("fork", "slight left", "A1", null))
        assertEquals("You have arrived", Routing.instruction("arrive", null, "", null))
        assertEquals("Head south-west on X", Routing.instruction("depart", null, "X", null, 225.0))
    }

    @Test fun textsForDistanceAndTime() {
        assertEquals("120 m", Routing.distanceText(118.0)); assertEquals("1.5 km", Routing.distanceText(1500.0)); assertEquals("0 m", Routing.distanceText(0.0))
        assertEquals("1 min", Routing.durationText(10.0)); assertEquals("18 min", Routing.durationText(1080.0)); assertEquals("1 h 5 min", Routing.durationText(3900.0))
    }

    @Test fun savedRouteRoundTrips() {
        val r = Routing.parse(sample, "Hotel", Routing.DRIVE, 99L)
        val back = Routing.decode(Routing.encode(r))!!
        assertEquals(r.name, back.name); assertEquals(r.mode, back.mode); assertEquals(r.points.size, back.points.size); assertEquals(r.steps.map { it.text }, back.steps.map { it.text })
        assertEquals(99L, back.savedAt); assertNull(Routing.decode("junk")); assertNull(Routing.decode(null))
    }

    @Test fun guidanceFollowsTheRoute() {
        val r = Routing.parse(sample, "Hotel", Routing.WALK, 0)
        val start = Guidance.progress(r, LatLon(48.8500, 2.3500))
        assertEquals("the first turn ahead is the right turn", 1, start.stepIndex)
        assertTrue(start.toNextM in 540.0..570.0); assertFalse(start.offRoute); assertFalse(start.arrived)
        val mid = Guidance.progress(r, LatLon(48.8525, 2.3500))
        assertEquals(1, mid.stepIndex); assertTrue(mid.toNextM in 270.0..290.0)
        val afterTurn = Guidance.progress(r, LatLon(48.8550, 2.3525))
        assertEquals("only the arrival is left", 2, afterTurn.stepIndex)
        val end = Guidance.progress(r, LatLon(48.8550, 2.3550))
        assertTrue(end.arrived); assertTrue(end.remainingM < 25.0)
        assertTrue("far from the line", Guidance.progress(r, LatLon(48.9, 2.5)).offRoute)
    }

    @Test fun emptyRouteIsHarmless() {
        val p = Guidance.progress(Route("x", Routing.WALK, 0.0, 0.0, emptyList(), listOf(RouteStep("a", 0.0, LatLon(0.0, 0.0))), 0), LatLon(1.0, 1.0))
        assertNotNull(p); assertFalse(p.arrived)
    }

    @Test fun damagedCoordinatesAreSkippedNotThrown() {
        val json = """{"code":"Ok","routes":[{"distance":10,"duration":5,"geometry":{"coordinates":[[1,2],["x",2],[500,2],[1.1,2.1],[1.2,2.2]]},
            "legs":[{"steps":[{"name":"A","distance":1,"maneuver":{"type":"turn","modifier":"left","location":["bad",1]}}]}]}]}"""
        val r = Routing.parse(json, "x", Routing.WALK, 0)
        assertEquals(3, r.points.size); assertEquals(0, r.steps.size)
    }
}
