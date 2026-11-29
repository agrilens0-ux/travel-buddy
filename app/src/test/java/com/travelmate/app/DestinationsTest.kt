package com.travelmate.app

import com.travelmate.app.logic.Destinations
import com.travelmate.app.logic.Destination
import com.travelmate.app.logic.TripPlanner
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Tests for the Destinations logic, read from the real bundled JSON. Golden examples are saved in docs/ios/destinations-vectors.json. */
class DestinationsTest {
    private val assets = File("src/main/assets/destinations")
    private val webpPhotos = File("src/androidAssets/destinations/img")      // the Android copies (WebP); the JPEGs in assets/ are shared with iOS
    private val text = File(assets, "destinations.json").readText()
    private val all: List<Destination> = Destinations.parse(text)
    private val file = File("../docs/ios/destinations-vectors.json")

    @Test fun loadsEveryDestination() {
        assertTrue("at least the first 63 places, now ${all.size}", all.size >= 63)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        all.forEach {
            assertTrue(it.id, it.name.isNotBlank() && it.country.isNotBlank())
            assertTrue(it.id, it.months.isNotEmpty())
            assertTrue(it.id, it.months.all { m -> m in 1..12 } && it.months == it.months.sorted())
            assertTrue(it.id, Regex("[A-Z]{2}").matches(it.countryCode))
            assertTrue(it.id, it.tagline.isNotBlank() && it.description.isNotBlank())
            assertNotEquals("Continent for ${it.countryCode}", "Other", Destinations.continent(it.countryCode))
        }
        assertTrue(all.count { it.isIndia } >= 5)
        assertTrue(all.filter { it.isIndia }.all { it.countryCode == "IN" })
    }

    private fun assertNotEquals(msg: String, a: Any, b: Any) = assertTrue(msg, a != b)

    @Test fun everyPhotoIsBundledAndSmall() {
        var total = 0L
        all.forEach { s ->
            val f = File(webpPhotos, "${s.id}.webp")
            assertEquals("JPEG kept for iOS: ${s.id}", s.image.isNotEmpty(), File(assets, "img/${s.id}.jpg").exists())
            if (s.image.isEmpty()) {
                assertFalse("no bundled photo expected for ${s.id}", f.exists())      // these use the gradient card with the compass symbol
            } else {
                assertTrue("photo for ${s.id}", f.exists() && f.length() > 5_000)
                val unsplash = s.image.startsWith("https://images.unsplash.com/")
                val commons = s.image.startsWith("https://commons.wikimedia.org/wiki/File:") && s.photoCredit.isNotBlank()
                assertTrue("photo source for ${s.id} must be Unsplash, or a Wikimedia Commons file page with a credit line", unsplash || commons)
                total += f.length()
            }
        }
        assertEquals(13, all.count { it.image.isEmpty() })
        assertTrue("photos total $total bytes", total < 14_000_000)
        assertEquals("destinations/img/paris.webp", Destinations.imageAsset(all.first { it.id == "paris" }))
    }

    @Test fun guidesAreComplete() {
        val withGuide = all.filter { !it.guide.isEmpty }
        assertTrue("guides: ${withGuide.size}", withGuide.size >= 8)
        withGuide.forEach { s ->
            val g = s.guide
            assertTrue(s.id, g.bestDays.isNotBlank() && g.highlights.size >= 3 && g.routes.isNotEmpty() && g.bookAhead.isNotEmpty())
            assertTrue(s.id, g.budget.isNotBlank() && g.gettingAround.isNotBlank() && g.food.size >= 3)
            assertTrue(s.id, g.itinerary.size >= 3 && g.itinerary.all { it.text.length > 30 })
            // no invented-looking exact prices: dollar, euro or pound amounts must not appear in guide text
            val all = (g.highlights + g.routes + g.bookAhead + g.food + listOf(g.budget, g.gettingAround) + g.itinerary.map { it.text }).joinToString(" ")
            assertFalse("price in ${s.id}", Regex("[\\$€£]\\s?\\d").containsMatchIn(all))
        }
    }

    @Test fun orderIsStable() {
        assertTrue(all.take(5).all { it.isIndia })
        val intl = all.filter { !it.isIndia }.map { Destinations.fold(it.name) }
        assertEquals(intl.sorted(), intl)
        assertEquals(all.map { it.id }, Destinations.parse(text).map { it.id })
        assertEquals(all.map { it.id }, Destinations.ordered(all.reversed()).map { it.id })
    }

    @Test fun monthNames() {
        assertEquals("January", Destinations.monthName(1)); assertEquals("December", Destinations.monthName(12))
        assertEquals("", Destinations.monthName(0)); assertEquals("", Destinations.monthName(13))
        assertEquals(12, Destinations.monthNumber("December")); assertEquals(1, Destinations.monthNumber(" january "))
        assertEquals(9, Destinations.monthNumber("sep")); assertNull(Destinations.monthNumber("Smarch")); assertNull(Destinations.monthNumber(""))
        val paris = all.first { it.id == "paris" }
        assertEquals(listOf(4, 5, 6, 9, 10, 11), paris.months)
        (1..12).forEach { assertTrue(Destinations.monthNote(it).isNotBlank()) }
        assertEquals("", Destinations.monthNote(0))
    }

    @Test fun bestLabels() {
        fun s(vararg m: Int) = all[0].copy(months = m.toList())
        assertEquals("Dec to Apr", Destinations.bestLabel(s(1, 2, 3, 4, 12)))
        assertEquals("Apr, Jun to Aug", Destinations.bestLabel(s(4, 6, 7, 8)))
        assertEquals("Apr to Jun, Sep to Nov", Destinations.bestLabel(all.first { it.id == "paris" }))
        assertEquals("May", Destinations.bestLabel(s(5)))
        assertEquals("All year", Destinations.bestLabel(s(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)))
        assertEquals("", Destinations.bestLabel(s()))
    }

    @Test fun searchIgnoresAccentsAndCase() {
        assertEquals(all, Destinations.search(all, "  "))
        val paris = Destinations.search(all, "PARIS"); assertTrue(paris.any { it.id == "paris" })
        assertTrue(Destinations.search(all, "ile de france").any { it.id == "paris" })      // region has an accent
        assertTrue(Destinations.search(all, "Île").any { it.id == "paris" })
        assertTrue(Destinations.search(all, "switzerland").any { it.id == "swiss-alps" })   // country
        assertTrue(Destinations.search(all, "positano").any { it.id == "amalfi-coast" })    // city
        assertTrue(Destinations.search(all, "food seine").any { it.id == "paris" })    // tagline words, any order
        assertTrue(Destinations.search(all, "zzzqqq").isEmpty())
        assertTrue(Destinations.search(all, "paris zzzqqq").isEmpty())
    }

    @Test fun searchFindsAccentedNamesWithPlainLetters() {
        assertTrue(Destinations.search(all, "kitzbuhel").any { it.id == "austrian-alps" })
        assertTrue(Destinations.search(all, "Kitzbühel").any { it.id == "austrian-alps" })
        assertTrue(Destinations.search(all, "hillerod").any { it.id == "denmark-frederiksborg-castle" })   // ø
        assertTrue(Destinations.search(all, "Hillerød").any { it.id == "denmark-frederiksborg-castle" })
        assertTrue(Destinations.search(all, "bessastadir").any { it.id == "iceland-retreat-bessastadir" })  // ð
        assertTrue(Destinations.search(all, "reykjavik").any { it.id == "iceland-retreat-bessastadir" })
        assertTrue(Destinations.search(all, "krakow wilanow").any { it.id == "poland-wawel-royal-castle" })
        assertTrue(Destinations.search(all, "hue").any { it.id == "imperial-city-hue" })
        assertEquals("hillerod", Destinations.fold("Hillerød")); assertEquals("topkapi", Destinations.fold("Topkapı"))
    }

    @Test fun filtersAndSeasons() {
        assertEquals(all.size, Destinations.filter(all, Destinations.Filter.ALL, 1).size)
        val india = Destinations.filter(all, Destinations.Filter.INDIA, 1)
        val intl = Destinations.filter(all, Destinations.Filter.INTERNATIONAL, 1)
        assertTrue(india.size >= 5); assertEquals(all.size, india.size + intl.size)
        for (m in 1..12) {
            val b = Destinations.bestIn(all, m)
            assertEquals(b, Destinations.filter(all, Destinations.Filter.THIS_MONTH, m))
            assertTrue(b.all { m in it.months })
        }
        assertTrue((1..12).all { Destinations.bestIn(all, it).isNotEmpty() })
        assertTrue(Destinations.bestIn(all, 0).isEmpty())
        assertTrue(Destinations.bestIn(all, 4).any { it.id == "paris" }); assertFalse(Destinations.bestIn(all, 1).any { it.id == "paris" })
    }

    @Test fun continents() {
        assertEquals("Europe", Destinations.continent("fr")); assertEquals("Asia", Destinations.continent("IN"))
        assertEquals("Oceania", Destinations.continent("NZ")); assertEquals("Middle East", Destinations.continent("AE"))
        assertEquals("Africa", Destinations.continent("ZA")); assertEquals("Americas", Destinations.continent("BR"))
        assertEquals("Other", Destinations.continent("ZZ"))
        assertEquals(all.size, Destinations.CONTINENTS.sumOf { Destinations.inContinent(all, it).size })
    }

    @Test fun plannerIsoOnlyWhenAPlanExists() {
        assertEquals("fr", Destinations.plannerIso(all.first { it.id == "paris" }))
        assertEquals("ch", Destinations.plannerIso(all.first { it.id == "swiss-alps" }))
        assertEquals("at", Destinations.plannerIso(all.first { it.id == "hallstatt" }))
        assertEquals("in", Destinations.plannerIso(all.first { it.isIndia }))
        assertNull(Destinations.plannerIso(all.first { it.countryCode == "BT" }))
        all.forEach { s -> Destinations.plannerIso(s)?.let { assertNotNull(TripPlanner.forCountry(it, 3)) } }
        listOf("ch", "lk", "mv", "au", "nz", "at", "cz", "gr").forEach { assertTrue(it, TripPlanner.has(it)) }
        assertTrue("many places have a plan", all.count { Destinations.plannerIso(it) != null } >= 35)
    }

    @Test fun loaderSurvivesGarbage() {
        assertTrue(Destinations.parse("not json").isEmpty()); assertTrue(Destinations.parse("").isEmpty()); assertTrue(Destinations.parse("{}").isEmpty())
        val l = Destinations.parse("""[{"id":"a"},{"id":"b","name":"B","country":"Fr","countryCode":"fr","months":["March","bogus","December"]},5]""")
        assertEquals(1, l.size); assertEquals(listOf(3, 12), l[0].months); assertEquals("FR", l[0].countryCode)
    }

    @Test fun shareTextIsPlain() {
        val t = Destinations.shareText(all.first { it.id == "paris" })
        assertTrue(t.startsWith("Paris, France") && t.contains("Best time to go: Apr to Jun, Sep to Nov"))
    }

    // ---------------------------------------------------------------- moods and browsing
    private val moods = Destinations.parseMoods(File(assets, "moods.json").readText())

    @Test fun moodList() {
        assertEquals(listOf("explorer", "escape", "indulgence", "romance", "family", "culture", "wild"), moods.map { it.id })
        assertTrue(moods.all { it.label.isNotBlank() && it.description.isNotBlank() })
        assertEquals(listOf("Adventure", "Relax", "Treat yourself", "Romance", "Family", "Culture", "Wildlife"), moods.map { it.label })
    }

    @Test fun everyPlaceHasKnownMoods() {
        val known = moods.map { it.id }.toSet()
        all.forEach { assertTrue(it.id, it.moods.isNotEmpty() && it.moods.all { m -> m in known } && it.moods.size == it.moods.toSet().size) }
        known.forEach { m -> assertTrue(m, Destinations.byMood(all, m).isNotEmpty()) }
        assertEquals(listOf("romance", "indulgence", "culture"), all.first { it.id == "paris" }.moods.let { listOf("romance", "indulgence", "culture").filter { m -> m in it } })
        assertTrue("wild" in all.first { it.id == "borneo" }.moods && "family" in all.first { it.id == "costa-rica" }.moods)
        // featured places for each mood are included
        assertTrue(all.first { it.id == "swiss-alps" }.moods.containsAll(listOf("explorer", "family")))
        assertTrue("family" in all.first { it.id == "algarve" }.moods)
    }

    @Test fun moodParsingSurvivesGarbage() {
        assertTrue(Destinations.parseMoods("nope").isEmpty()); assertTrue(Destinations.parseMoods("{}").isEmpty())
        val l = Destinations.parseMoods("""[{"id":"a","label":"A"},{"id":"a","label":"Dup"},{"label":"x"},{"id":"b"},3,{"id":"c","label":"C","description":"d"}]""")
        assertEquals(listOf("a", "c"), l.map { it.id }); assertEquals("d", l[1].description)
        val p = Destinations.parse("""[{"id":"a","name":"A","country":"X","moods":["romance"," ","romance","wild"]},{"id":"b","name":"B","country":"X"}]""")
        assertEquals(listOf("romance", "wild"), p.first { it.id == "a" }.moods); assertTrue(p.first { it.id == "b" }.moods.isEmpty())
    }

    @Test fun filtersCombine() {
        val f = object { val ALL = Destinations.Filter.ALL; val INDIA = Destinations.Filter.INDIA; val THIS_MONTH = Destinations.Filter.THIS_MONTH }
        assertEquals(all, Destinations.browse(all, f.ALL, 1))
        val romance = Destinations.browse(all, f.ALL, 1, mood = "romance")
        assertTrue(romance.isNotEmpty() && romance.all { "romance" in it.moods } && romance.size < all.size)
        val indiaCulture = Destinations.browse(all, f.INDIA, 1, mood = "culture")
        assertTrue(indiaCulture.isNotEmpty() && indiaCulture.all { it.isIndia && "culture" in it.moods })
        val dec = Destinations.browse(all, f.INDIA, 12, mood = "culture")
        assertTrue(dec.all { it.isIndia && "culture" in it.moods })
        val julyIndia = Destinations.browse(all, f.THIS_MONTH, 12, area = "Asia", mood = "culture")
        assertTrue(julyIndia.all { 12 in it.months && Destinations.continent(it.countryCode) == "Asia" && "culture" in it.moods })
        val wish = listOf("paris", "udaipur", "borneo", "nope")
        assertEquals(listOf("udaipur"), Destinations.browse(all, f.INDIA, 1, onlyIds = wish).map { it.id })
        assertEquals(setOf("paris", "udaipur"), Destinations.browse(all, f.ALL, 1, mood = "culture", onlyIds = wish).map { it.id }.toSet())
        assertEquals(listOf("paris"), Destinations.browse(all, f.ALL, 1, mood = "romance", query = "seine", onlyIds = wish).map { it.id })
        assertTrue(Destinations.browse(all, f.ALL, 1, onlyIds = emptyList()).isEmpty())
        assertTrue(Destinations.browse(all, f.THIS_MONTH, 1, mood = "romance", onlyIds = wish).none { it.id == "paris" })
        assertTrue(Destinations.browse(all, f.ALL, 1, mood = "nosuchmood").isEmpty())
    }

    @Test fun wishlistShareText() {
        assertEquals("", Destinations.wishlistShareText(emptyList()))
        assertEquals("My travel wishlist:\n- Paris\n- Udaipur", Destinations.wishlistShareText(listOf("Paris", "Udaipur")).replace("\r\n", "\n"))
    }

    // ---------------------------------------------------------------- golden examples for the iPhone app
    private fun ids(l: List<Destination>) = JSONArray().also { a -> l.forEach { a.put(it.id) } }

    private fun generate(): JSONObject {
        val o = JSONObject().put("about", "Golden examples for Destinations. Generated by DestinationsTest from assets/destinations/destinations.json; do not edit by hand.")
        o.put("order", ids(all))
        o.put("search", JSONArray().also { a -> listOf("paris", "ile de france", "SWITZERLAND", "positano", "yacht seine", "beach", "alps", "zzzqqq", "  ").forEach { q ->
            a.put(JSONObject().put("query", q).put("ids", ids(Destinations.search(all, q)))) } })
        o.put("bestIn", JSONArray().also { a -> (0..13).forEach { m -> a.put(JSONObject().put("month", m).put("name", Destinations.monthName(m)).put("ids", ids(Destinations.bestIn(all, m)))) } })
        o.put("months", JSONArray().also { a -> listOf("December", "january", "Sep", "Smarch", "").forEach { n ->
            a.put(JSONObject().put("text", n).put("month", Destinations.monthNumber(n) ?: JSONObject.NULL)) } })
        o.put("labels", JSONArray().also { a -> all.forEach { s -> a.put(JSONObject().put("id", s.id).put("months", JSONArray(s.months)).put("label", Destinations.bestLabel(s))
            .put("continent", Destinations.continent(s.countryCode)).put("plannerIso", Destinations.plannerIso(s) ?: JSONObject.NULL)) } })
        o.put("india", ids(all.filter { it.isIndia }))
        o.put("moodList", JSONArray().also { a -> moods.forEach { m -> a.put(JSONObject().put("id", m.id).put("label", m.label).put("description", m.description)) } })
        o.put("moods", JSONArray().also { a -> moods.forEach { m -> a.put(JSONObject().put("mood", m.id).put("ids", ids(Destinations.byMood(all, m.id)))) } })
        o.put("combined", JSONArray().also { a -> a.put(JSONObject().put("note", "India + culture + best in December").put("ids", ids(Destinations.browse(all, Destinations.Filter.INDIA, 12, mood = "culture")))) })
        return o
    }

    @Test fun goldenExamplesStayTrue() {
        if (!file.exists()) { file.parentFile.mkdirs(); file.writeText(generate().toString(2)) }
        val saved = JSONObject(file.readText()); val fresh = generate()
        for (k in fresh.keys()) assertTrue("$k changed", fresh.get(k).let { f -> val s = saved.get(k); if (f is JSONObject) f.similar(s) else if (f is JSONArray) f.similar(s) else f == s })
    }
}
