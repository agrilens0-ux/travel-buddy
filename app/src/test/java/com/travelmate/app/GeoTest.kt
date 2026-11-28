package com.travelmate.app

import com.travelmate.app.logic.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoTest {
    @Test fun knownDistances() {
        // Hanoi to Ho Chi Minh City is about 1,140 km in a straight line
        val d = Geo.distanceKm(21.0285, 105.8542, 10.8231, 106.6297)
        assertTrue("got $d", d in 1100.0..1180.0)
        assertEquals(0.0, Geo.distanceKm(10.0, 20.0, 10.0, 20.0), 1e-9)
        // one degree of latitude is about 111 km
        assertEquals(111.2, Geo.distanceKm(0.0, 0.0, 1.0, 0.0), 0.3)
        // symmetric
        assertEquals(Geo.distanceKm(1.0, 2.0, 30.0, 40.0), Geo.distanceKm(30.0, 40.0, 1.0, 2.0), 1e-9)
    }

    @Test fun formatting() {
        assertEquals("120 m", Geo.format(0.12))
        assertEquals("10 m", Geo.format(0.004))
        assertEquals("2.4 km", Geo.format(2.43))
        assertEquals("120 km", Geo.format(120.7))
    }

    @Test fun coordinateValidation() {
        assertTrue(Geo.validLat(90.0)); assertFalse(Geo.validLat(90.1))
        assertTrue(Geo.validLon(-180.0)); assertFalse(Geo.validLon(181.0))
    }

    @Test fun geoLinkEncodesTheName() {
        val u = Geo.geoUri(21.0285, 105.8542, "Hotel & Spa #1")
        assertEquals("geo:21.028500,105.854200?q=21.028500,105.854200(Hotel%20%26%20Spa%20%231)", u)
    }
}
