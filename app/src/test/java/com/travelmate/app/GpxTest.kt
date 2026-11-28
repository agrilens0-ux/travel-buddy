package com.travelmate.app

import com.travelmate.app.data.Crumb
import com.travelmate.app.logic.Gpx
import com.travelmate.app.logic.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxTest {
    @Test fun trackIsOrderedAndUsesDots() {
        val s = Gpx.build(listOf(Crumb(2, 10.5, 106.25, 2_000), Crumb(1, 10.0, 106.0, 1_000)))!!
        assertTrue(s.indexOf("lat=\"10.000000\"") < s.indexOf("lat=\"10.500000\""))
        assertTrue(s.contains("<time>1970-01-01T00:00:01Z</time>")); assertTrue(s.contains("xmlns=\"http://www.topografix.com/GPX/1/1\""))
        assertEquals(2, Regex("<trkpt").findAll(s).count())
    }

    @Test fun badPointsAndEmptyGiveNothing() {
        assertNull(Gpx.build(emptyList())); assertNull(Gpx.build(listOf(Crumb(1, 99.0, 0.0, 1))))
        assertEquals(1, Regex("<trkpt").findAll(Gpx.build(listOf(Crumb(1, 99.0, 0.0, 1), Crumb(2, 1.0, 2.0, 2)))!!).count())
    }

    @Test fun namesAreEscaped() {
        val s = Gpx.build(listOf(Crumb(1, 1.0, 2.0, 1)), "A & <B>", "Hotel \"X\"" to LatLon(3.0, 4.0))!!
        assertTrue(s.contains("A &amp; &lt;B&gt;")); assertTrue(s.contains("Hotel &quot;X&quot;")); assertTrue(s.contains("<wpt lat=\"3.000000\""))
    }
}
