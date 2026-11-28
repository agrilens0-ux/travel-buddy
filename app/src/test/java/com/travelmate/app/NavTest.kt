package com.travelmate.app

import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Nav
import com.travelmate.app.logic.SafePlace
import com.travelmate.app.logic.SafePlaces
import com.travelmate.app.logic.Trail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavTest {
    private val hanoi = LatLon(21.0285, 105.8542)

    @Test fun bearingsToTheFourDirections() {
        val o = LatLon(10.0, 10.0)
        assertEquals(0.0, Nav.bearing(o, LatLon(11.0, 10.0)), 0.01)      // north
        assertEquals(90.0, Nav.bearing(o, LatLon(10.0, 11.0)), 0.5)      // east
        assertEquals(180.0, Nav.bearing(o, LatLon(9.0, 10.0)), 0.01)     // south
        assertEquals(270.0, Nav.bearing(o, LatLon(10.0, 9.0)), 0.5)      // west
        val hcmc = LatLon(10.8231, 106.6297)
        assertTrue("Hanoi to Ho Chi Minh City is roughly south-south-east", Nav.bearing(hanoi, hcmc) in 160.0..180.0)
    }

    @Test fun turningAngleChoosesTheShortWay() {
        assertEquals(90.0, Nav.turnAngle(0.0, 90.0), 1e-9); assertEquals(-90.0, Nav.turnAngle(0.0, 270.0), 1e-9)
        assertEquals("wrapping past north", 20.0, Nav.turnAngle(350.0, 10.0), 1e-9); assertEquals(-20.0, Nav.turnAngle(10.0, 350.0), 1e-9)
        assertEquals(180.0, Math.abs(Nav.turnAngle(0.0, 180.0)), 1e-9)
    }

    @Test fun plainSpokenHints() {
        assertEquals("Keep going straight", Nav.hint(5.0)); assertEquals("Bear right", Nav.hint(30.0)); assertEquals("Turn left", Nav.hint(-100.0))
        assertEquals("Turn around", Nav.hint(170.0)); assertEquals("Turn around", Nav.hint(-170.0)); assertEquals("Bear left", Nav.hint(-30.0))
    }

    @Test fun compassPoints() {
        assertEquals("N", Nav.cardinal(0.0)); assertEquals("N", Nav.cardinal(359.0)); assertEquals("NE", Nav.cardinal(45.0)); assertEquals("E", Nav.cardinal(90.0))
        assertEquals("SW", Nav.cardinal(225.0)); assertEquals("W", Nav.cardinal(271.0)); assertEquals("N", Nav.cardinal(-1.0))
    }

    @Test fun coordinatesInBothStyles() {
        assertEquals("21.028500, 105.854200", Nav.decimal(hanoi))
        assertEquals("21° 01' 42.6\" N, 105° 51' 15.1\" E", Nav.dms(hanoi))
        assertTrue(Nav.dms(LatLon(-33.8688, -151.2093)).let { "S" in it && "W" in it })
        val share = Nav.shareText("My hotel", hanoi)
        assertTrue(share.contains("21.028500, 105.854200") && share.contains("openstreetmap.org") && share.contains("mlat=21.028500"))
    }

    // ---------------- Take Me Back ----------------
    private val hotel = SafePlace("Lotus Hotel", "hotel", LatLon(21.03, 105.85))
    private val airport = SafePlace("Noi Bai Airport", "airport", LatLon(21.2212, 105.8072))
    private val parking = SafePlace("My car", "parking", LatLon(21.0286, 105.8543))

    @Test fun theMainHotelAlwaysWins() {
        val main = hotel.copy(primary = true)
        assertEquals("Lotus Hotel", SafePlaces.choose(listOf(airport, main, parking), LatLon(21.2212, 105.8072))!!.name)
    }

    @Test fun otherwiseTheNearestSafePlaceNotTheCar() {
        assertEquals("Lotus Hotel", SafePlaces.choose(listOf(airport, hotel, parking), hanoi)!!.name)
        assertEquals("near the airport it picks the airport", "Noi Bai Airport", SafePlaces.choose(listOf(airport, hotel), LatLon(21.22, 105.81))!!.name)
        assertEquals("parking is a fallback only", "My car", SafePlaces.choose(listOf(parking), hanoi)!!.name)
        assertNull(SafePlaces.choose(emptyList(), hanoi))
        assertEquals("with no position it still returns something", "Lotus Hotel", SafePlaces.choose(listOf(hotel, airport), null)!!.name)
    }

    // ---------------- breadcrumbs ----------------
    @Test fun onlyUsefulFixesBecomeCrumbs() {
        assertTrue(Trail.shouldRecord(null, hanoi, 8f))
        assertTrue("moved 12 m", Trail.shouldRecord(hanoi, LatLon(hanoi.lat + 0.00011, hanoi.lon), 8f))
        assertTrue("moved 3 m", !Trail.shouldRecord(hanoi, LatLon(hanoi.lat + 0.00003, hanoi.lon), 8f))
        assertTrue("a poor fix is ignored", !Trail.shouldRecord(null, hanoi, 120f))
        assertTrue(Trail.shouldRecord(null, hanoi, null))
    }

    /** A straight walk north in 20 m steps. */
    private fun walk(n: Int) = (0 until n).map { LatLon(21.0 + it * 0.00018, 105.0) }

    @Test fun retracingHeadsBackAlongTheTrail() {
        val trail = walk(20)                                  // about 380 m
        val here = trail.last()
        val t = Trail.retraceTarget(trail, here, 25.0)!!
        assertTrue("target is behind (south of) you", t.lat < here.lat)
        val d = Nav.distanceM(here, t)
        assertTrue("target is the first crumb at least 25 m back, got $d m", d >= 25.0 && d < 60.0)
        assertEquals("walking back it points south", 180.0, Nav.bearing(here, t), 1.0)
    }

    @Test fun nearTheStartItPointsAtTheStart() {
        val trail = walk(20)
        assertEquals(trail.first(), Trail.retraceTarget(trail, LatLon(trail[1].lat, trail[1].lon), 25.0))
        assertEquals(trail.first(), Trail.retraceTarget(trail, trail.first(), 25.0))
    }

    @Test fun noTrailMeansNoTarget() = assertNull(Trail.retraceTarget(emptyList(), hanoi))

    @Test fun trailLength() {
        assertEquals(19 * 20.0, Trail.length(walk(20)), 2.0); assertEquals(0.0, Trail.length(listOf(hanoi)), 0.0)
    }
}
