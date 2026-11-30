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

    // ---------------------------------------------------------------- filter tags
    private val tagMap = Destinations.parseTags(File(assets, "destination-tags.json").readText())
    private val tagged = Destinations.withTags(all, tagMap)
    private fun place(id: String) = tagged.first { it.id == id }

    @Test fun tagFileOnlyNamesRealPlacesAndKnownTags() {
        val ids = all.map { it.id }.toSet()
        assertTrue(tagMap.size > 30)
        tagMap.forEach { (id, t) -> assertTrue("unknown place $id", id in ids); assertTrue(id, t.isNotEmpty() && t.all { it in setOf("adventure", "nature", "beaches", "shopping") }) }
        Destinations.Experience.values().forEach { e -> assertTrue(e.name, tagged.any { e in Destinations.experiences(it) }) }
    }

    @Test fun travelTypeAndExperienceRules() {
        assertEquals(setOf(Destinations.TravelType.FAMILY, Destinations.TravelType.COUPLE), Destinations.travelTypes(place("algarve")))
        assertEquals(setOf(Destinations.TravelType.COUPLE), Destinations.travelTypes(place("paris")))
        assertTrue(Destinations.Experience.CULTURE in Destinations.experiences(place("paris")))          // mood culture
        assertTrue(Destinations.Experience.NATURE in Destinations.experiences(place("borneo")))           // mood wild
        assertTrue(Destinations.Experience.BEACHES in Destinations.experiences(place("maldives-private-atolls")))
        assertTrue(Destinations.Experience.SHOPPING in Destinations.experiences(place("jaipur")))
        assertTrue(Destinations.Experience.ADVENTURE in Destinations.experiences(place("annapurna")))
        assertTrue(Destinations.Experience.BEACHES !in Destinations.experiences(place("paris")))
        assertTrue(Destinations.experiences(all.first { it.id == "maldives-private-atolls" }).none { it == Destinations.Experience.BEACHES })   // tags only come from withTags
    }

    @Test fun budgetBandRules() {
        val b = Destinations.BudgetBand.values().toList()
        assertEquals(setOf(b[0]), Destinations.budgetBands("Budget-friendly. Street food is very cheap (check before you go)."))
        assertEquals(setOf(b[0], b[1]), Destinations.budgetBands("Budget to mid-range. Hotels are good value."))
        assertEquals(setOf(b[1], b[2]), Destinations.budgetBands("Mid-range to high in summer, especially Dubrovnik and Hvar; cheaper in spring."))
        assertEquals(setOf(b[0], b[1], b[2]), Destinations.budgetBands("Budget to high. Self-drive stays are cheap."))
        assertEquals(setOf(b[2]), Destinations.budgetBands("Very high. Switzerland is among the most expensive."))
        assertEquals(setOf(b[2]), Destinations.budgetBands("High for hotels, mid-range for food."))      // only the words before the first comma
        assertEquals(setOf(b[1]), Destinations.budgetBands("Mid-range. Beach resorts range widely."))
        assertTrue(Destinations.budgetBands("").isEmpty())
        assertEquals("Budget to Mid-range", Destinations.budgetLabel(setOf(b[1], b[0]))); assertEquals("Luxury", Destinations.budgetLabel(setOf(b[2])))
        tagged.filter { it.guide.budget.isNotBlank() }.forEach { assertTrue("budget band for ${it.id}: ${it.guide.budget}", Destinations.budgetBands(it.guide.budget).isNotEmpty()) }
    }

    @Test fun durationRules() {
        assertEquals(4..5, Destinations.stayDays("4 to 5 days for the main sights, a week if you like museums."))
        assertEquals(3..3, Destinations.stayDays("3 days at the temples, plus a spare half day."))
        assertEquals(1..2, Destinations.stayDays("1 to 2 days in Petra; 5 to 7 days for the Jordan circuit."))   // the first figure is the headline
        assertNull(Destinations.stayDays("A week or so")); assertNull(Destinations.stayDays(""))
        assertEquals("4 to 5 days", Destinations.stayLabel("4 to 5 days; a week with day trips.")); assertEquals("3 days", Destinations.stayLabel("3 days in Munich plus 1 to 2."))
        assertEquals(setOf(Destinations.Stay.WEEKEND), Destinations.stays("1 to 2 days."))
        assertEquals(setOf(Destinations.Stay.WEEKEND, Destinations.Stay.SHORT), Destinations.stays("2 to 3 days."))     // 3 days is in both buckets
        assertEquals(setOf(Destinations.Stay.WEEKEND, Destinations.Stay.SHORT), Destinations.stays("3 days."))
        assertEquals(setOf(Destinations.Stay.SHORT, Destinations.Stay.LONG), Destinations.stays("5 to 8 days."))
        assertEquals(setOf(Destinations.Stay.LONG), Destinations.stays("7 to 10 days, with the first 2 to 3 for rest."))
        assertEquals(setOf(Destinations.Stay.SHORT), Destinations.stays("4 to 5 days in Tokyo; 7 or more."))
        assertTrue(Destinations.stays("6 days").isEmpty())
        tagged.filter { it.guide.bestDays.isNotBlank() }.forEach { assertNotNull("days for ${it.id}: ${it.guide.bestDays}", Destinations.stayDays(it.guide.bestDays)) }
    }

    @Test fun placeFilterCombines() {
        val now = 4
        val d = Destinations.PlaceFilter()
        assertEquals(tagged, Destinations.browse(tagged, d, now))
        assertEquals(0, d.activeCount)
        val beachesIn = Destinations.browse(tagged, d.copy(experience = setOf(Destinations.Experience.BEACHES), month = 7), now)
        assertTrue(beachesIn.isNotEmpty() && beachesIn.all { 7 in it.months && Destinations.Experience.BEACHES in Destinations.experiences(it) })
        val indiaFamily = Destinations.browse(tagged, d.copy(quick = Destinations.Filter.INDIA, travel = setOf(Destinations.TravelType.FAMILY)), now)
        assertTrue(indiaFamily.isNotEmpty() && indiaFamily.all { it.isIndia && "family" in it.moods })
        // groups are AND, choices inside a group are OR
        val either = Destinations.browse(tagged, d.copy(experience = setOf(Destinations.Experience.BEACHES, Destinations.Experience.SHOPPING)), now)
        val onlyBeach = Destinations.browse(tagged, d.copy(experience = setOf(Destinations.Experience.BEACHES)), now)
        assertTrue(either.size > onlyBeach.size)
        // budget and duration need a guide
        val cheap = Destinations.browse(tagged, d.copy(budget = setOf(Destinations.BudgetBand.BUDGET)), now)
        assertTrue(cheap.isNotEmpty() && cheap.all { !it.guide.isEmpty })
        val weekend = Destinations.browse(tagged, d.copy(duration = setOf(Destinations.Stay.WEEKEND)), now)
        assertTrue(weekend.isNotEmpty() && weekend.all { Destinations.Stay.WEEKEND in Destinations.stays(it.guide.bestDays) })
        // country, region, this month, wishlist and search
        assertTrue(Destinations.browse(tagged, d.copy(countries = setOf("IT")), now).all { it.countryCode == "IT" })
        assertTrue(Destinations.browse(tagged, d.copy(area = "Africa"), now).all { Destinations.continent(it.countryCode) == "Africa" })
        assertTrue(Destinations.browse(tagged, d.copy(quick = Destinations.Filter.THIS_MONTH), 4).all { 4 in it.months })
        assertEquals(listOf("paris"), Destinations.browse(tagged, d.copy(wishlistOnly = true), now, "seine", listOf("paris", "jaipur")).map { it.id })
        assertTrue(Destinations.browse(tagged, d.copy(wishlistOnly = true), now).isEmpty())
        assertEquals(3, d.copy(month = 4, budget = setOf(Destinations.BudgetBand.LUXURY), wishlistOnly = true).activeCount)
        assertEquals(2, d.copy(month = 4, budget = setOf(Destinations.BudgetBand.LUXURY), wishlistOnly = true).sheetCount)
    }

    @Test fun placeFilterIsRemembered() {
        val f = Destinations.PlaceFilter(
            Destinations.Filter.INTERNATIONAL, true, "Asia", setOf("JP", "TH"), setOf(Destinations.TravelType.COUPLE), setOf(Destinations.BudgetBand.MID_RANGE, Destinations.BudgetBand.LUXURY),
            setOf(Destinations.Stay.LONG), setOf(Destinations.Experience.CULTURE), 11, setOf("romance"),
        )
        assertEquals(f, Destinations.PlaceFilter.fromJson(f.toJson()))
        assertEquals(Destinations.PlaceFilter(), Destinations.PlaceFilter.fromJson("garbage")); assertEquals(Destinations.PlaceFilter(), Destinations.PlaceFilter.fromJson(null))
        assertEquals(Destinations.PlaceFilter(), Destinations.PlaceFilter.fromJson("""{"quick":"NOPE","month":99,"area":"Mars","budget":["X"]}"""))
        assertTrue(Destinations.countries(tagged).contains("JP" to "Japan"))
        assertEquals(Destinations.countries(tagged).map { it.second }.sortedBy { Destinations.fold(it) }, Destinations.countries(tagged).map { it.second })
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
        o.put("filterTags", JSONArray().also { a -> tagged.forEach { s -> a.put(JSONObject().put("id", s.id)
            .put("travel", JSONArray(Destinations.travelTypes(s).map { it.name }.sorted()))
            .put("experience", JSONArray(Destinations.experiences(s).map { it.name }.sorted()))
            .put("budget", JSONArray(Destinations.budgetBands(s.guide.budget).map { it.name }.sorted()))
            .put("stay", JSONArray(Destinations.stays(s.guide.bestDays).map { it.name }.sorted()))
            .put("stayLabel", Destinations.stayLabel(s.guide.bestDays))) } })
        fun combo(note: String, f: Destinations.PlaceFilter, month: Int) = JSONObject().put("note", note).put("nowMonth", month).put("filter", JSONObject(f.toJson())).put("ids", ids(Destinations.browse(tagged, f, month)))
        o.put("filterCombos", JSONArray().also { a ->
            a.put(combo("beaches in July", Destinations.PlaceFilter(experience = setOf(Destinations.Experience.BEACHES), month = 7), 1))
            a.put(combo("India family", Destinations.PlaceFilter(quick = Destinations.Filter.INDIA, travel = setOf(Destinations.TravelType.FAMILY)), 1))
            a.put(combo("budget or mid-range, 3-5 days", Destinations.PlaceFilter(budget = setOf(Destinations.BudgetBand.BUDGET, Destinations.BudgetBand.MID_RANGE), duration = setOf(Destinations.Stay.SHORT)), 1))
            a.put(combo("this month in April, adventure", Destinations.PlaceFilter(quick = Destinations.Filter.THIS_MONTH, experience = setOf(Destinations.Experience.ADVENTURE)), 4))
            a.put(combo("Italy", Destinations.PlaceFilter(countries = setOf("IT")), 1))
        })
        return o
    }

    @Test fun goldenExamplesStayTrue() {
        if (!file.exists()) { file.parentFile.mkdirs(); file.writeText(generate().toString(2)) }
        val saved = JSONObject(file.readText()); val fresh = generate()
        for (k in fresh.keys()) assertTrue("$k changed", fresh.get(k).let { f -> val s = saved.get(k); if (f is JSONObject) f.similar(s) else if (f is JSONArray) f.similar(s) else f == s })
    }
}
