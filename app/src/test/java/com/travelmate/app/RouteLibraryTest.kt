package com.travelmate.app

import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Route
import com.travelmate.app.logic.RouteLibrary
import com.travelmate.app.logic.RouteLibrary.Entry
import com.travelmate.app.logic.RouteStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteLibraryTest {
    private val hotel = LatLon(35.6895, 139.6917)
    private val museum = LatLon(35.7148, 139.7967)
    private val temple = LatLon(35.7100, 139.7966)

    private fun route(name: String, from: LatLon, to: LatLon, mode: String = "walk") = Route(
        name, mode, 1000.0, 600.0, listOf(from, to), listOf(RouteStep("Head east", 1000.0, from), RouteStep("You have arrived", 0.0, to)), 0L,
    )

    @Test fun plansHotelToEachPlaceAndBack() {
        val jobs = RouteLibrary.plan(listOf("Museum" to museum, "Temple" to temple), "Hotel" to hotel, null)
        assertEquals(4, jobs.size)
        assertEquals(listOf("Hotel" to "Museum", "Museum" to "Hotel", "Hotel" to "Temple", "Temple" to "Hotel"), jobs.map { it.fromName to it.toName })
    }

    @Test fun placesOnTopOfTheHotelOrEachOtherAreSkippedAndTheListIsCapped() {
        val dup = listOf("Hotel again" to LatLon(35.68951, 139.69171), "Museum" to museum, "Museum copy" to LatLon(35.71481, 139.79671))
        assertEquals(2, RouteLibrary.plan(dup, "Hotel" to hotel, null).size)          // only the Museum, there and back
        val many = (1..30).map { "P$it" to LatLon(35.0 + it * 0.01, 139.0) }
        assertEquals(20, RouteLibrary.plan(many, "Hotel" to hotel, null).size)        // ten places, there and back
    }

    @Test fun withoutAHotelItAsksOneWayFromWhereYouAre() {
        val jobs = RouteLibrary.plan(listOf("Museum" to museum), null, hotel)
        assertEquals(1, jobs.size); assertEquals("Where I am", jobs[0].fromName)
        assertTrue(RouteLibrary.plan(listOf("Museum" to museum), null, null).isEmpty())
    }

    @Test fun findsTheRouteThatStartsNearYouAndEndsAtThePlace() {
        val lib = listOf(Entry(route("Museum", hotel, museum), hotel), Entry(route("Hotel", museum, hotel), museum))
        assertNotNull(RouteLibrary.find(lib, LatLon(35.6897, 139.6919), museum, "walk"))        // a few metres from the hotel door
        assertEquals("walk", RouteLibrary.find(lib, LatLon(35.6895, 139.6917), museum, "drive")!!.mode)   // only a walking route is saved: use it
        assertNull(RouteLibrary.find(lib, LatLon(35.6, 139.6), museum, "walk"))                 // far from every saved start
        assertNull(RouteLibrary.find(lib, hotel, temple, "walk"))                               // not a saved destination
        assertEquals("Hotel", RouteLibrary.find(lib, museum, hotel, "walk")!!.name)
    }

    @Test fun theSameModeIsPreferredWhenBothAreSaved() {
        val lib = listOf(Entry(route("Museum", hotel, museum, "drive"), hotel), Entry(route("Museum", hotel, museum, "walk"), hotel))
        assertEquals("walk", RouteLibrary.find(lib, hotel, museum, "walk")!!.mode)
        assertEquals("drive", RouteLibrary.find(lib, hotel, museum, "drive")!!.mode)
    }

    @Test fun addingReplacesTheSameRouteAndKeepsTheNewest() {
        val a = Entry(route("Museum", hotel, museum), hotel)
        val newer = Entry(route("Museum", hotel, museum).copy(savedAt = 5L), hotel)
        val lib = RouteLibrary.add(RouteLibrary.add(emptyList(), a), newer)
        assertEquals(1, lib.size); assertEquals(5L, lib[0].route.savedAt)
        var big = emptyList<Entry>()
        for (i in 0 until 40) big = RouteLibrary.add(big, Entry(route("P$i", hotel, LatLon(35.0 + i * 0.01, 139.0)), hotel))
        assertEquals(RouteLibrary.MAX_ENTRIES, big.size)
    }

    @Test fun savesAndReadsBackAndIgnoresDamage() {
        val lib = listOf(Entry(route("Museum", hotel, museum), hotel))
        val back = RouteLibrary.decode(RouteLibrary.encode(lib))
        assertEquals(1, back.size); assertEquals("Museum", back[0].route.name); assertEquals(hotel.lat, back[0].from.lat, 1e-9)
        assertTrue(RouteLibrary.decode("not json").isEmpty())
        assertTrue(RouteLibrary.decode(null).isEmpty())
    }

    @Test fun wordsForTheTraveller() {
        assertTrue(RouteLibrary.doneText(0, 0).contains("Save at least one place"))
        assertTrue(RouteLibrary.doneText(4, 4).contains("work with no internet"))
        assertTrue(RouteLibrary.doneText(0, 4).contains("No route could be saved"))
        assertTrue(RouteLibrary.doneText(2, 4).contains("2 of 4"))
        assertEquals("Saving routes for offline use: 3 of 8", RouteLibrary.progressText(3, 8))
    }
}
