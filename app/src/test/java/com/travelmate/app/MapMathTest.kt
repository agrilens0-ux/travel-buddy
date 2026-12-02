package com.travelmate.app

import com.travelmate.app.logic.MapMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapMathTest {
    @Test fun boxAcrossTheAntimeridianCountsBothSides() {
        // Fiji-style box 179.5E .. 179.5W: two thin slivers, never "almost nothing" and never a whole-world box
        val across = MapMath.tileCount(179.5, -17.0, -179.5, -16.0, 6, 6)
        val east = MapMath.tileCount(179.5, -17.0, 180.0, -16.0, 6, 6)
        val west = MapMath.tileCount(-180.0, -17.0, -179.5, -16.0, 6, 6)
        assertEquals(east + west, across)
        assertTrue(across in 2L..8L)
    }

    @Test fun wholeWorldTileCounts() {
        assertEquals(1L, MapMath.tileCount(-180.0, -85.0, 179.99, 85.0, 0, 0))
        assertEquals(4L, MapMath.tileCount(-180.0, -85.0, 179.99, 85.0, 1, 1))
        assertEquals(21L, MapMath.tileCount(-180.0, -85.0, 179.99, 85.0, 0, 2))   // 1 + 4 + 16
    }

    @Test fun cityAreaGetsDetailedZoomAndStaysUnderLimit() {
        // roughly central Hanoi, about 10 km across
        val (w, s, e, n) = listOf(105.78, 20.98, 105.88, 21.07)
        val z = MapMath.bestMaxZoom(w, s, e, n)
        assertNotNull(z)
        assertTrue("zoom $z too low for a city", z!! >= 12)
        assertTrue(MapMath.tileCount(w, s, e, n, 0, z) <= MapMath.SAFE_TILE_LIMIT)
        assertTrue(MapMath.SAFE_TILE_LIMIT < MapMath.PROVIDER_TILE_LIMIT)
    }

    @Test fun wholeCountryOnlyGetsOverviewDetail() {
        // all of Vietnam fits under the tile limit, but only at a coarse zoom (no street detail)
        val z = MapMath.bestMaxZoom(102.0, 8.5, 109.5, 23.4)
        assertNotNull(z)
        assertTrue("country should be overview only, got zoom $z", z!! in 8..10)
        assertTrue(MapMath.tileCount(102.0, 8.5, 109.5, 23.4, 0, z) <= MapMath.SAFE_TILE_LIMIT)
    }

    @Test fun areaAroundAHotelIsSmallEnoughToSave() {
        val (w, s, e, n) = MapMath.boxAround(21.0285, 105.8542, 2.0)
        assertEquals(2.0, com.travelmate.app.logic.Geo.distanceKm(21.0285, 105.8542, n, 105.8542), 0.05)
        assertEquals(2.0, com.travelmate.app.logic.Geo.distanceKm(21.0285, 105.8542, 21.0285, e), 0.05)
        assertTrue(w < 105.8542 && e > 105.8542 && s < 21.0285 && n > 21.0285)
        val z = MapMath.bestMaxZoom(w, s, e, n)
        assertNotNull(z); assertTrue("hotel area should be street-level detail, got $z", z!! >= 13)
        // near the poles and the date line it stays valid
        val (w2, s2, e2, n2) = MapMath.boxAround(84.0, 179.9, 5.0)
        assertTrue(e2 <= 180.0 && n2 <= 85.0 && w2 >= -180.0 && s2 >= -85.0)
    }

    @Test fun wholeWorldIsRefused() {
        assertNull(MapMath.bestMaxZoom(-180.0, -85.0, 179.0, 85.0))
        assertEquals(false, MapMath.fitsAtAll(-180.0, -85.0, 179.0, 85.0))
    }

    @Test fun neverExceedsLimitAtChosenZoom() {
        for (size in listOf(0.01, 0.05, 0.1, 0.3, 0.8, 2.0)) {
            val z = MapMath.bestMaxZoom(10.0, 50.0, 10.0 + size, 50.0 + size) ?: continue
            assertTrue(MapMath.tileCount(10.0, 50.0, 10.0 + size, 50.0 + size, 0, z) <= MapMath.SAFE_TILE_LIMIT)
        }
    }

    @Test fun sizeEstimateNeverAboveTheRule() {
        assertEquals(MapMath.EST_BASE_BYTES + MapMath.EST_TILE_BYTES * 100, MapMath.estimateBytes(100))
        assertEquals(MapMath.MAX_BYTES, MapMath.estimateBytes(1_000_000))
    }

    @Test fun scaleBarUsesRoundNumbers() {
        assertEquals(500.0, MapMath.niceScale(730.0).first, 0.0); assertEquals("500 m", MapMath.niceScale(730.0).second)
        assertEquals(2000.0, MapMath.niceScale(2400.0).first, 0.0); assertEquals("2 km", MapMath.niceScale(2400.0).second)
        assertEquals(100.0, MapMath.niceScale(100.0).first, 0.0)
        assertEquals(0.0, MapMath.niceScale(0.0).first, 0.0)
        assertTrue(MapMath.metersPerPixel(0.0, 0.0) > MapMath.metersPerPixel(60.0, 0.0))
    }
}
