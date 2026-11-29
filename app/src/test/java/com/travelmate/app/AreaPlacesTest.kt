package com.travelmate.app

import com.travelmate.app.data.Place
import com.travelmate.app.nearby.AreaPlaceSet
import com.travelmate.app.nearby.AreaPlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AreaPlacesTest {
    private fun p(id: Long, lat: Double, lon: Double) = Place(id, "P$id", "FOOD", lat, lon, "{\"k\":\"cafe\"}", 5L)
    private val set = AreaPlaceSet("Hanoi centre", 21.0, 105.8, 21.1, 105.9, 5L, listOf(p(1, 21.03, 105.85), p(2, 21.05, 105.82)))

    @Test fun encodeDecodeRoundTrip() {
        val back = AreaPlaces.decode(AreaPlaces.encode(set))!!
        assertEquals("Hanoi centre", back.name); assertEquals(2, back.places.size)
        assertEquals("{\"k\":\"cafe\"}", back.places[0].extra); assertEquals(21.03, back.places[0].lat, 1e-9)
        assertEquals(21.1, back.north, 1e-9)
    }

    @Test fun damagedFileIsIgnored() {
        assertNull(AreaPlaces.decode("not json")); assertNull(AreaPlaces.decode("{}"))
    }

    @Test fun circleIsCappedAndAtLeast500() {
        assertEquals(5000, AreaPlaces.circleFor(0.0, 0.0, 1.0, 1.0).third)
        assertEquals(500, AreaPlaces.circleFor(21.0, 105.0, 21.0001, 105.0001).third)
        val c = AreaPlaces.circleFor(21.0, 105.8, 21.04, 105.84)
        assertEquals(21.02, c.first, 1e-9); assertTrue(c.third in 2000..4000)
    }

    @Test fun insideDropsCornersOutsideTheBox() {
        val l = AreaPlaces.inside(listOf(p(1, 21.03, 105.85), p(2, 22.0, 105.85)), 21.0, 105.8, 21.1, 105.9)
        assertEquals(listOf(1L), l.map { it.id })
    }

    @Test fun findsPlacesOnlyInsideASavedArea() {
        assertEquals(2, AreaPlaces.placesAt(listOf(set), 21.05, 105.85).size)
        assertTrue(AreaPlaces.placesAt(listOf(set), 10.0, 100.0).isEmpty())
        val other = set.copy(name = "x", savedAt = 9L, places = listOf(p(2, 21.05, 105.82), p(3, 21.06, 105.86)))
        assertEquals(listOf(2L, 3L, 1L), AreaPlaces.placesAt(listOf(set, other), 21.05, 105.85).map { it.id })
    }

    @Test fun fileNamesAreSafeAndDifferByName() {
        val a = AreaPlaces.fileName("Around Hotel/../x"); assertTrue(Regex("[a-z0-9_]+_[0-9a-f]+\\.json").matches(a))
        assertNotEquals(AreaPlaces.fileName("Ha Noi"), AreaPlaces.fileName("Ha-Noi"))
        assertTrue(Regex("[a-z0-9_]+\\.json").matches(AreaPlaces.fileName("日本")) )
    }
}
