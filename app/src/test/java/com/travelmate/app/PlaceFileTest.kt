package com.travelmate.app

import com.travelmate.app.logic.PlaceFile
import com.travelmate.app.logic.PlacePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceFileTest {
    private val pts = listOf(PlacePoint("Hotel & Spa", 21.0285, 105.8542, "Room <12>"), PlacePoint("Airport", 21.2212, 105.8072))

    @Test fun gpxRoundTrip() {
        val back = PlaceFile.parseGpx(PlaceFile.gpx(pts))
        assertEquals(2, back.size)
        assertEquals("Hotel & Spa", back[0].name); assertEquals("Room <12>", back[0].note)
        assertEquals(21.0285, back[0].lat, 1e-6); assertEquals(105.8542, back[0].lon, 1e-6)
    }

    @Test fun kmlRoundTripKeepsLongitudeFirst() {
        val kml = PlaceFile.kml(pts)
        assertTrue("105.854200,21.028500,0" in kml)
        val back = PlaceFile.parseKml(kml)
        assertEquals(2, back.size); assertEquals(21.0285, back[0].lat, 1e-6); assertEquals(105.8542, back[0].lon, 1e-6)
    }

    @Test fun readsOtherAppsFiles() {
        val gpx = "<gpx><wpt lon='10.5' lat='-3.25'><name><![CDATA[Cafe A&B]]></name></wpt><wpt lat='1' lon='2'/><trk><trkpt lat='9' lon='9'/></trk></gpx>"
        val r = PlaceFile.parseAny(gpx)
        assertEquals(2, r.size); assertEquals("Cafe A&B", r[0].name); assertEquals(-3.25, r[0].lat, 1e-9); assertEquals("Imported place", r[1].name)
    }

    @Test fun skipsBadAndUnknown() {
        assertTrue(PlaceFile.parseGpx("<gpx><wpt lat='95' lon='2'><name>x</name></wpt><wpt lat='a' lon='2'/></gpx>").isEmpty())
        assertTrue(PlaceFile.parseKml("<kml><Placemark><name>Line</name><LineString><coordinates>1,2 3,4</coordinates></LineString></Placemark></kml>").isEmpty())
        assertTrue(PlaceFile.parseAny("hello").isEmpty())
        assertTrue(PlaceFile.parseAny("").isEmpty())
    }

    @Test fun importTwiceAddsNothing() {
        assertTrue(PlaceFile.newOnly(pts, pts).isEmpty())
        assertEquals(1, PlaceFile.newOnly(pts + PlacePoint("New", 1.0, 1.0), pts).size)
        assertEquals(1, PlaceFile.newOnly(listOf(pts[0], pts[0]), emptyList()).size)
    }

    @Test fun exportSkipsInvalidPositions() {
        assertEquals(0, PlaceFile.parseGpx(PlaceFile.gpx(listOf(PlacePoint("bad", 200.0, 0.0)))).size)
    }

    @Test fun hostileUnclosedTagsParseQuickly() {
        val t0 = System.nanoTime()
        PlaceFile.parseGpx("<gpx>" + "<wpt lat=\"1\" lon=\"2\"><name>x".repeat(60_000) + "</gpx>")
        PlaceFile.parseKml("<kml>" + "<Placemark><name>a<Point>".repeat(60_000))
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 3000)
    }

    @Test fun selfClosingWaypointAndSimilarTagNames() {
        val r = PlaceFile.parseGpx("<gpx><wptx lat=\"1\" lon=\"1\"></wptx><wpt lat=\"5\" lon=\"6\"/><wpt lat=\"7\" lon=\"8\"><name>N</name></wpt></gpx>")
        assertEquals(2, r.size); assertEquals("N", r[1].name)
    }

    @Test fun searchFindsSavedPlacesByNameParts() {
        val pts = listOf(PlacePoint("Grand Hotel Hanoi", 1.0, 1.0), PlacePoint("Hanoi Airport", 2.0, 2.0), PlacePoint("Car park", 3.0, 3.0))
        assertEquals(listOf("Hanoi Airport", "Grand Hotel Hanoi"), com.travelmate.app.logic.PlaceSearch.filter(pts, "hanoi").map { it.name })
        assertEquals(listOf("Grand Hotel Hanoi"), com.travelmate.app.logic.PlaceSearch.filter(pts, "hotel  HANOI").map { it.name })
        assertTrue(com.travelmate.app.logic.PlaceSearch.filter(pts, "  ").isEmpty())
        assertTrue(com.travelmate.app.logic.PlaceSearch.filter(pts, "zzz").isEmpty())
    }
}
