package com.travelmate.app

import com.travelmate.app.data.Place
import com.travelmate.app.logic.Destination
import com.travelmate.app.logic.Destinations
import com.travelmate.app.logic.OfflineCoverage
import com.travelmate.app.nearby.Nearby
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules added in the Explore tab pass: where Maps opens, the Nearby quick buttons (Toilet, Taxi) and the Places order. */
class ExploreTabTest {
    private val box = doubleArrayOf(10.0, 100.0, 12.0, 102.0)

    @Test fun mapsOpensOnTheHotelFirst() {
        val v = OfflineCoverage.startView(1.0 to 2.0, 3.0 to 4.0, listOf(box))!!
        assertEquals(1.0, v.first, 0.0); assertEquals(2.0, v.second, 0.0); assertEquals(12.0, v.third, 0.0)
    }

    @Test fun mapsOpensWherePhoneWasNextThenSavedMap() {
        val v = OfflineCoverage.startView(null, 3.0 to 4.0, listOf(box))!!
        assertEquals(3.0, v.first, 0.0)
        val s = OfflineCoverage.startView(null, null, listOf(box))!!
        assertEquals(11.0, s.first, 0.0); assertEquals(101.0, s.second, 0.0); assertEquals(11.0, s.third, 0.0)
    }

    @Test fun mapsFallsBackToWorldViewWithNothingKnown() {
        assertNull(OfflineCoverage.startView(null, null, emptyList()))
    }

    private fun dest(id: String, cc: String) = Destination(id, id, id, "", cc, cc, cc == "IN", "", "", "", "", listOf(1), "")

    @Test fun placesOfTheTripCountryComeFirstInOrder() {
        val l = listOf(dest("a", "IN"), dest("b", "JP"), dest("c", "IN"), dest("d", "JP"))
        assertEquals(listOf("b", "d", "a", "c"), Destinations.countryFirst(l, "jp").map { it.id })
        assertEquals(listOf("a", "b", "c", "d"), Destinations.countryFirst(l, null).map { it.id })
        assertEquals(listOf("a", "b", "c", "d"), Destinations.countryFirst(l, "").map { it.id })
        assertEquals(listOf("a", "b", "c", "d"), Destinations.countryFirst(l, "xx").map { it.id })
    }

    private fun place(id: Long, cat: String, extra: String = "") = Place(id, "p$id", cat, 0.0, 0.0, extra, 0L)

    @Test fun quickKeysExistAndAreKnownToHomeAndAssistant() {
        listOf(Nearby.FOOD, Nearby.PHARMACY, Nearby.ATM, Nearby.HOSPITAL, Nearby.TOILET, Nearby.TAXI).forEach {
            assertTrue(it, it in Nearby.tiles.keys); assertTrue(it, it in Nearby.allKeys)
        }
    }

    @Test fun toiletsAreAskedForOnTheirOwnAndKept() {
        assertEquals(listOf(Nearby.TOILET), Nearby.moreNeeded(Nearby.TOILET))
        assertTrue(Nearby.queryMore(Nearby.TOILET, 1.0, 2.0, 1000).contains("amenity=toilets"))
        assertEquals("Toilets", Nearby.moreLabels[Nearby.TOILET])
        assertEquals(Nearby.TOILET to "toilets", Nearby.classify(JSONObject("""{"amenity":"toilets"}""")))
    }

    @Test fun taxiViewShowsOnlyTaxiStands() {
        val taxi = place(1, Nearby.TRANSPORT, """{"k":"taxi"}""")
        val bus = place(2, Nearby.TRANSPORT, """{"k":"bus"}""")
        val toilet = place(3, Nearby.TOILET, """{"k":"toilets"}""")
        assertEquals(listOf(taxi), Nearby.select(Nearby.TAXI, listOf(taxi, bus, toilet)))
        assertEquals(listOf(toilet), Nearby.select(Nearby.TOILET, listOf(taxi, bus, toilet)))
        assertEquals(listOf(taxi, bus), Nearby.select(Nearby.TRANSPORT, listOf(taxi, bus, toilet)))
    }
}
