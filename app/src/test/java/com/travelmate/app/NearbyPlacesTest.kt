package com.travelmate.app

import com.travelmate.app.nearby.Nearby
import com.travelmate.app.nearby.Nearby.Veg
import com.travelmate.app.nearby.PlaceNote
import com.travelmate.app.nearby.PlaceNotes
import com.travelmate.app.nearby.Wiki
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

/** Vegetarian marks, clubs and bars, place details, opening hours, Google link and private notes. */
class NearbyPlacesTest {
    // a realistic Overpass reply (shape as returned by overpass-api.de with "out center body")
    private val sample = """{"version":0.6,"generator":"Overpass API","elements":[
      {"type":"node","id":101,"lat":21.0286,"lon":105.8543,"tags":{"amenity":"restaurant","name":"Quan Chay","cuisine":"vietnamese;vegetarian","opening_hours":"Mo-Su 08:00-22:00","phone":"+84 24 1234 5678","website":"https://quanchay.example","addr:housenumber":"12","addr:street":"Hang Bac","addr:city":"Hanoi","wheelchair":"yes","takeaway":"yes","outdoor_seating":"no"}},
      {"type":"node","id":102,"lat":21.0290,"lon":105.8550,"tags":{"amenity":"restaurant","name":"Bun Cha 34","diet:vegetarian":"yes"}},
      {"type":"node","id":103,"lat":21.0291,"lon":105.8551,"tags":{"amenity":"cafe","name":"Green Leaf","diet:vegan":"only"}},
      {"type":"node","id":104,"lat":21.0292,"lon":105.8552,"tags":{"amenity":"restaurant","name":"Indian Curry House","cuisine":"indian"}},
      {"type":"node","id":105,"lat":21.0293,"lon":105.8553,"tags":{"amenity":"restaurant","name":"Steak Palace","diet:vegetarian":"no"}},
      {"type":"node","id":106,"lat":21.0294,"lon":105.8554,"tags":{"amenity":"restaurant","name":"Vegan Corner","diet:vegan":"yes","brand":"Corner"}},
      {"type":"way","id":900,"center":{"lat":21.0300,"lon":105.8560},"tags":{"amenity":"restaurant","name":"Building Diner","diet:vegetarian":"only"}},
      {"type":"node","id":201,"lat":21.0301,"lon":105.8561,"tags":{"amenity":"nightclub","name":"Club 22","opening_hours":"Fr,Sa 22:00-04:00"}},
      {"type":"way","id":901,"center":{"lat":21.0302,"lon":105.8562},"tags":{"amenity":"nightclub"}},
      {"type":"node","id":202,"lat":21.0303,"lon":105.8563,"tags":{"amenity":"bar","name":"Beer Corner"}},
      {"type":"node","id":203,"lat":21.0304,"lon":105.8564,"tags":{"amenity":"pub","name":"The Old Pub"}},
      {"type":"node","id":300,"lat":21.0305,"lon":105.8565,"tags":{"amenity":"school","name":"School"}}]}"""

    private fun places() = Nearby.parse(sample, 1L)
    private fun byName(n: String) = places().first { it.name == n }

    @Test fun veganChipUsedToBeEmpty_nowVegetarianPlacesComeFromFoodPlaces() {
        // before the fix the "VEG" chip filtered category == "VEG", which no place ever had
        assertTrue(places().none { it.category == Nearby.VEG })
        val (marked, unknown) = Nearby.vegetarianView(places())
        assertEquals(setOf("Quan Chay", "Bun Cha 34", "Green Leaf", "Vegan Corner", "Building Diner"), marked.map { it.name }.toSet())
        assertEquals(listOf("Indian Curry House"), unknown.map { it.name })       // unknown is listed separately, never called vegetarian
        assertTrue("marked 'no' is hidden", (marked + unknown).none { it.name == "Steak Palace" })
    }

    @Test fun vegetarianStatesAreDistinguished() {
        assertEquals(Veg.ONLY, Nearby.info(byName("Quan Chay").extra).veg)            // cuisine=vegetarian
        assertEquals(Veg.OPTIONS, Nearby.info(byName("Bun Cha 34").extra).veg)
        assertEquals(Veg.VEGAN_ONLY, Nearby.info(byName("Green Leaf").extra).veg)
        assertEquals(Veg.VEGAN_OPTIONS, Nearby.info(byName("Vegan Corner").extra).veg)
        assertEquals(Veg.ONLY, Nearby.info(byName("Building Diner").extra).veg)
        assertEquals(Veg.UNKNOWN, Nearby.info(byName("Indian Curry House").extra).veg)  // indian cuisine is NOT assumed vegetarian
        assertEquals(Veg.NO, Nearby.info(byName("Steak Palace").extra).veg)
        assertFalse(Veg.UNKNOWN.marked); assertFalse(Veg.NO.marked); assertTrue(Veg.OPTIONS.marked)
    }

    @Test fun vegetarianOnlyListedBeforeOptions() {
        val order = Nearby.vegetarianView(places()).first.map { Nearby.info(it.extra).veg }
        assertEquals(order.sortedBy { it.ordinal }, order)
    }

    @Test fun wayElementsUseCenterAndNegativeId() {
        val w = byName("Building Diner")
        assertEquals(-900L, w.id); assertEquals(21.0300, w.lat, 1e-9)
        assertTrue(places().map { it.id }.toSet().size == places().size)
    }

    @Test fun clubsAndBarsAreFound() {
        assertEquals(listOf("Club 22", "Club"), places().filter { it.category == Nearby.CLUB }.map { it.name })
        assertEquals(listOf("Beer Corner", "The Old Pub"), places().filter { it.category == Nearby.BAR }.map { it.name })
        assertEquals("pub", Nearby.info(byName("The Old Pub").extra).kind)
        assertTrue(Nearby.labels.containsKey(Nearby.CLUB) && Nearby.labels.containsKey(Nearby.BAR))
        val q = Nearby.query(21.0, 105.0)
        assertTrue(q.contains("nightclub") && q.contains("bar|pub") && q.contains("way(around") && q.contains("out center"))
    }

    @Test fun detailsAreKept() {
        val i = Nearby.info(byName("Quan Chay").extra)
        assertEquals("vietnamese, vegetarian", i.cuisine); assertEquals("12 Hang Bac, Hanoi", i.address)
        assertEquals("+84 24 1234 5678", i.phone); assertEquals("https://quanchay.example", i.website)
        assertEquals("yes", i.wheelchair); assertEquals("no", i.outdoorSeating)
        assertEquals("", Nearby.info(byName("Beer Corner").extra).phone)
    }

    @Test fun descriptionUsesOnlyWhatTheMapSays() {
        val p = byName("Quan Chay")
        assertEquals("A vietnamese, vegetarian restaurant: vegetarian food only, takeaway available, no outdoor seating, wheelchair accessible.", Nearby.describe(p.name, p.category, Nearby.info(p.extra)))
        val bar = byName("Beer Corner")
        assertEquals("A bar.", Nearby.describe(bar.name, bar.category, Nearby.info(bar.extra)))
        val v = byName("Vegan Corner")
        assertTrue(Nearby.describe(v.name, v.category, Nearby.info(v.extra)).contains("has vegan options"))
    }

    @Test fun oldSavedListsStillRead() {
        assertEquals(Veg.OPTIONS, Nearby.info("veg").veg)
        assertEquals("bank", Nearby.info("bank").kind)
        assertEquals(Veg.UNKNOWN, Nearby.info("").veg)
        assertEquals(Veg.UNKNOWN, Nearby.info("{broken").veg)
    }

    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 11, 22 + day, h, m)      // 2026-11-23 is a Monday, so day 1 = Mo

    @Test fun openingHours() {
        val oh = "Mo-Fr 09:00-18:00; Sa 10:00-14:00; Su off"
        assertEquals(true, Nearby.openNow(oh, at(1, 9)))
        assertEquals(false, Nearby.openNow(oh, at(1, 18)))
        assertEquals(false, Nearby.openNow(oh, at(1, 8, 59)))
        assertEquals(true, Nearby.openNow(oh, at(6, 12)))
        assertEquals(false, Nearby.openNow(oh, at(7, 12)))
        assertEquals(true, Nearby.openNow("24/7", at(3, 3)))
        assertEquals(true, Nearby.openNow("Mo-Fr 09:00-12:00,14:00-18:00", at(2, 15)))
        assertEquals(false, Nearby.openNow("Mo-Fr 09:00-12:00,14:00-18:00", at(2, 13)))
        assertEquals(true, Nearby.openNow("08:00-20:00", at(4, 10)))
    }

    @Test fun openingHoursAfterMidnight() {
        val club = "Fr,Sa 22:00-04:00"
        assertEquals(true, Nearby.openNow(club, at(5, 23)))
        assertEquals(true, Nearby.openNow(club, at(6, 2)))           // Saturday 02:00 belongs to Friday night
        assertEquals(false, Nearby.openNow(club, at(5, 2)))          // Friday 02:00: Thursday night not listed
        assertEquals(false, Nearby.openNow(club, at(2, 23)))
    }

    @Test fun complicatedOrEmptyHoursAreNotGuessed() {
        assertNull(Nearby.openNow("", at(1, 10)))
        assertNull(Nearby.openNow("Mo-Fr sunrise-sunset", at(1, 10)))
        assertNull(Nearby.openNow("Mo-Fr 09:00-18:00; PH off", at(1, 10)))
        assertNull(Nearby.openNow("Jan-Mar Mo 09:00-12:00", at(1, 10)))
        assertNull(Nearby.openNow("by appointment", at(1, 10)))
    }

    @Test fun walkingTime() {
        assertEquals(1, Nearby.walkMinutes(0.0)); assertEquals(1, Nearby.walkMinutes(50.0))
        assertEquals(16, Nearby.walkMinutes(1000.0))          // 1.3 km at 5 km/h = 15.6 min
    }

    @Test fun googleLinkCarriesNameAndPlaceOnly() {
        val u = Nearby.googleMapsUrl("Quan Chay & Co", 21.0286, 105.8543)
        assertEquals("https://www.google.com/maps/search/?api=1&query=Quan+Chay+%26+Co+21.02860%2C105.85430", u)
    }

    @Test fun wikipediaTagAndSummary() {
        assertEquals("en" to "Hoan Kiem Lake", Nearby.wikipediaRef("en:Hoan Kiem Lake"))
        assertNull(Nearby.wikipediaRef("Hoan Kiem Lake")); assertNull(Nearby.wikipediaRef("")); assertNull(Nearby.wikipediaRef("en:"))
        val url = Wiki.summaryUrl("en", "Hoan Kiem Lake")
        assertTrue(url.startsWith("https://en.wikipedia.org/w/api.php?") && url.contains("titles=Hoan+Kiem+Lake") && !url.contains("coord"))
        assertEquals("A lake in Hanoi.", Wiki.parseSummary("""{"query":{"pages":[{"pageid":1,"title":"Hoan Kiem Lake","extract":"A lake in Hanoi.\n"}]}}"""))
        assertNull(Wiki.parseSummary("""{"query":{"pages":[{"title":"X","missing":true}]}}"""))
        assertNull(Wiki.parseSummary("""{"query":{"pages":[{"title":"X","extract":""}]}}"""))
        try { Wiki.parseSummary("junk"); fail() } catch (e: com.travelmate.app.nearby.NearbyException) { }
    }

    @Test fun ownNotesAreKeptTrimmedAndRemovable() {
        var m = PlaceNotes.put(emptyMap(), 5, " Quan Chay ", 4, "  great   tofu \n ", 100)
        assertEquals(PlaceNote(5, "Quan Chay", 4, "great tofu", 100), m[5L])
        m = PlaceNotes.put(m, 5, "Quan Chay", 9, "", 200)           // 9 stars is limited to 5
        assertEquals(5, m[5L]!!.stars)
        m = PlaceNotes.put(m, 6, "Bar", 0, "x".repeat(1000), 300)
        assertEquals(PlaceNotes.MAX_NOTE, m[6L]!!.note.length)
        m = PlaceNotes.put(m, 5, "Quan Chay", 0, "   ", 400)        // nothing left: removed
        assertNull(m[5L]); assertEquals(setOf(6L), m.keys)
    }

    @Test fun ownNotesRoundTripAndSurviveDamage() {
        val m = PlaceNotes.put(PlaceNotes.put(emptyMap(), 1, "A", 3, "ok", 1), -900, "Way place", 5, "best", 2)
        assertEquals(m, PlaceNotes.decode(PlaceNotes.encode(m)))
        assertEquals(emptyMap<Long, PlaceNote>(), PlaceNotes.decode(null))
        assertEquals(emptyMap<Long, PlaceNote>(), PlaceNotes.decode("junk"))
        assertEquals(setOf(7L), PlaceNotes.decode("""[{"id":7,"s":2},{"s":3},"x",{"id":8,"s":0,"t":""}]""").keys)
        assertEquals("★★★☆☆", PlaceNotes.stars(3))
    }

    @Test fun oddElementsAreSkippedNotThrown() {
        val json = """{"elements":[
          {"type":"node","id":"abc","lat":1.0,"lon":2.0,"tags":{"amenity":"cafe","name":"A"}},
          {"type":"node","id":2,"lat":"x","lon":2.0,"tags":{"amenity":"cafe","name":"B"}},
          {"type":"node","id":3,"lat":95.0,"lon":2.0,"tags":{"amenity":"cafe","name":"C"}},
          {"type":"node","id":4,"lat":10.0,"lon":200.0,"tags":{"amenity":"cafe","name":"D"}},
          {"type":"node","id":5,"lat":10.0,"lon":20.0,"tags":{"amenity":"cafe","name":"Ok"}}]}"""
        assertEquals(listOf("Ok"), Nearby.parse(json).map { it.name })
    }
}
