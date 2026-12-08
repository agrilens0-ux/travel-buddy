package com.travelmate.app

import com.travelmate.app.backup.BackupSettings
import com.travelmate.app.data.Place
import com.travelmate.app.logic.FixPolicy
import com.travelmate.app.logic.HomeCards
import com.travelmate.app.logic.HomePlan
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripPhase
import com.travelmate.app.logic.Shortcuts
import com.travelmate.app.logic.TravelMode
import com.travelmate.app.ui.Dest
import com.travelmate.app.ui.NavData
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDashboardTest {
    // ---------- shortcuts ----------
    @Test fun everyModeHasEightValidDefaults() {
        TravelMode.entries.forEach { m ->
            val d = Shortcuts.defaults(m)
            assertEquals("${m.name} has 8", 8, d.size)
            assertEquals("no repeats", d.size, d.toSet().size)
            d.forEach { assertTrue("$it exists", Shortcuts.find(it) != null) }
        }
    }

    @Test fun defaultsFitTheKindOfTrip() {
        assertTrue("business has meetings", "meetings" in Shortcuts.defaults(TravelMode.BUSINESS))
        assertTrue("family has SOS and pharmacy", "sos" in Shortcuts.defaults(TravelMode.FAMILY) && "pharmacy" in Shortcuts.defaults(TravelMode.FAMILY))
        assertTrue("solo has Take me back first", Shortcuts.defaults(TravelMode.SOLO).first() == "back")
        assertTrue("every mode can add an expense or reach it", TravelMode.entries.all { "expense" in Shortcuts.defaults(it) })
        assertTrue("camera translate is in every default set", TravelMode.entries.all { "camera" in Shortcuts.defaults(it) })
        assertTrue("documents are in the holiday, solo and family sets", listOf(TravelMode.HOLIDAY, TravelMode.SOLO, TravelMode.FAMILY).all { "docs" in Shortcuts.defaults(it) })
    }

    @Test fun newCataloguePagesExist() {
        listOf("compare", "weather", "docs").forEach { assertTrue("$it is in the catalogue", Shortcuts.find(it) != null) }
        assertEquals("Compare", Shortcuts.find("compare")!!.sub); assertEquals("Ready", Shortcuts.find("weather")!!.sub)
    }

    @Test fun everyPhaseSetHasEightRealDistinctTiles() {
        TravelMode.entries.forEach { m -> TripPhase.entries.forEach { ph ->
            val d = Shortcuts.defaults(m, ph)
            assertEquals("$m $ph has 8", 8, d.size); assertEquals(d.size, d.toSet().size)
            assertTrue("$m $ph all known", d.all { Shortcuts.find(it) != null })
        } }
    }

    @Test fun phaseSetsFollowTheAudit() {
        assertEquals(listOf("ready", "languages", "packing", "docs", "compare", "currency", "maps", "speak"), Shortcuts.defaults(TravelMode.HOLIDAY, TripPhase.BEFORE))
        assertEquals("no trip yet: translate first, then start a trip", listOf("speak", "camera", "phrases", "currency", "maps", "docs", "compare", "languages"), Shortcuts.defaults(TravelMode.HOLIDAY, TripPhase.BEFORE, hasTrip = false))
        TravelMode.entries.forEach { m -> assertEquals(8, Shortcuts.defaults(m, TripPhase.BEFORE, hasTrip = false).size) }
        assertEquals("a saved choice is never touched", listOf("maps"), Shortcuts.current("maps", TravelMode.HOLIDAY, TripPhase.BEFORE, hasTrip = false))
        assertTrue("every set with a trip but not started keeps translate within reach", TravelMode.entries.all { "speak" in Shortcuts.defaults(it, TripPhase.BEFORE) })
        assertEquals(listOf("speak", "camera", "back", "taxi", "expense", "currency", "weather", "plan"), Shortcuts.defaults(TravelMode.HOLIDAY, TripPhase.ON))
        assertTrue("weather is on the trip tiles (not senior, not before/after)", listOf(TravelMode.HOLIDAY, TravelMode.BUSINESS, TravelMode.FAMILY, TravelMode.SOLO).all { "weather" in Shortcuts.defaults(it, TripPhase.ON) })
        assertEquals("a saved tile choice is never touched", listOf("food", "sos"), Shortcuts.current("food,sos", TravelMode.HOLIDAY, TripPhase.ON))
        assertEquals(8, Shortcuts.defaults(TravelMode.HOLIDAY, TripPhase.ON).size)
        assertEquals("maps stands in for the plan without one", "maps", Shortcuts.defaults(TravelMode.SOLO, TripPhase.ON, hasPlan = false).last())
        val biz = Shortcuts.defaults(TravelMode.BUSINESS, TripPhase.ON)
        assertTrue("docs" in biz && "meetings" in biz && "food" !in biz)
        assertEquals("senior keeps its own set", Shortcuts.defaults(TravelMode.SENIOR), Shortcuts.defaults(TravelMode.SENIOR, TripPhase.ON))
        assertEquals(listOf("expenses", "group", "docs", "trips", "notes", "backup", "currency", "compare"), Shortcuts.defaults(TravelMode.FAMILY, TripPhase.AFTER))
        assertTrue("camera on the trip for everyone", TravelMode.entries.all { "camera" in Shortcuts.defaults(it, TripPhase.ON) })
    }

    @Test fun phaseFollowsTheTripDates() {
        fun t(s: String?, e: String?) = Trip(id = "a", name = "x", startDay = s?.let(java.time.LocalDate::parse), endDay = e?.let(java.time.LocalDate::parse), tz = "UTC", createdAt = 1)
        fun d(x: String) = java.time.LocalDate.parse(x)
        assertEquals(TripPhase.BEFORE, TripPhase.of(null, d("2026-12-10")))
        assertEquals(TripPhase.BEFORE, TripPhase.of(t(null, null), d("2026-12-10")))
        assertEquals(TripPhase.BEFORE, TripPhase.of(t("2026-12-20", "2026-12-25"), d("2026-12-10")))
        assertEquals("the day before the start counts as on the trip", TripPhase.ON, TripPhase.of(t("2026-12-11", "2026-12-25"), d("2026-12-10")))
        assertEquals(TripPhase.ON, TripPhase.of(t("2026-12-01", "2026-12-25"), d("2026-12-10")))
        assertEquals(TripPhase.ON, TripPhase.of(t("2026-12-01", "2026-12-10"), d("2026-12-10")))
        assertEquals(TripPhase.AFTER, TripPhase.of(t("2026-12-01", "2026-12-09"), d("2026-12-10")))
    }

    @Test fun customisedTilesAreKeptInEveryPhase() {
        TripPhase.entries.forEach { ph -> assertEquals(listOf("maps", "sos"), Shortcuts.current("maps,sos", TravelMode.HOLIDAY, ph)) }
        assertEquals(Shortcuts.defaults(TravelMode.HOLIDAY, TripPhase.AFTER), Shortcuts.current("", TravelMode.HOLIDAY, TripPhase.AFTER))
        assertEquals(Shortcuts.defaults(TravelMode.SOLO, TripPhase.BEFORE), Shortcuts.shown(null, TravelMode.SOLO, false, emptyMap(), TripPhase.BEFORE).map { it.key })
    }

    @Test fun oneGoodFixIsEnoughForSosAndNearby() {
        assertTrue(FixPolicy.settled(10f)); assertTrue(FixPolicy.settled(150f))
        assertFalse(FixPolicy.settled(null)); assertFalse(FixPolicy.settled(800f)); assertFalse(FixPolicy.settled(-1f))
    }

    @Test fun plainWordingReplacesTheJargon() {
        assertEquals("Near me", HomeCards.Card.AROUND.title); assertEquals("Trip style", HomeCards.Card.MODE.title)
        val src = java.io.File("src/main/java/com/travelmate/app/ui")
        val text = src.walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        listOf("\"Breadcrumb trail\"", "Two-Way Conversation", "\"SOS translation\"", "(Other Person)", "Tell them I use a translator", "\"Kind of trip\"", "\"Which heading?\"")
            .forEach { assertFalse("$it is gone", text.contains(it)) }
    }

    @Test fun everyShortcutOpensARealPage() {
        Shortcuts.all.forEach { s ->
            assertEquals("keys are unique", 1, Shortcuts.all.count { it.key == s.key })
            assertFalse("${s.key} must not fall back to Home", NavData.resolve(s.group, s.sub) == Dest.Tab("Home", "Home"))
        }
        assertEquals("add expense opens the Add form", "add", Shortcuts.find("expense")!!.arg)
        assertEquals("food near me is a pre-filtered Nearby", "FOOD", Shortcuts.find("food")!!.arg)
        assertEquals(setOf("ATM", "PHARMACY", "HOSPITAL"), setOf("atm", "pharmacy", "hospital").map { Shortcuts.find(it)!!.arg }.toSet())
    }

    @Test fun savedChoiceBeatsTheSuggestionAndBadTextFallsBack() {
        assertEquals(Shortcuts.defaults(TravelMode.HOLIDAY, TripPhase.ON), Shortcuts.current("", TravelMode.HOLIDAY))
        assertEquals(Shortcuts.defaults(TravelMode.HOLIDAY, TripPhase.ON), Shortcuts.current(null, TravelMode.HOLIDAY))
        assertEquals(Shortcuts.defaults(TravelMode.SOLO, TripPhase.ON), Shortcuts.current("nonsense,,xx", TravelMode.SOLO))
        assertEquals(listOf("maps", "sos"), Shortcuts.current("maps, sos, maps, nope", TravelMode.HOLIDAY))
        assertEquals(8, Shortcuts.parse(Shortcuts.all.joinToString(",") { it.key })!!.size)
    }

    @Test fun editingAddsRemovesAndMovesWithinTheLimit() {
        var k = listOf("speak", "camera")
        k = Shortcuts.add(k, "maps"); assertEquals(listOf("speak", "camera", "maps"), k)
        k = Shortcuts.add(k, "maps"); assertEquals("no duplicates", 3, k.size)
        k = Shortcuts.add(k, "nonsense"); assertEquals("unknown ignored", 3, k.size)
        k = Shortcuts.move(k, 2, -1); assertEquals(listOf("speak", "maps", "camera"), k)
        k = Shortcuts.move(k, 0, -1); assertEquals("cannot move past the start", listOf("speak", "maps", "camera"), k)
        k = Shortcuts.move(k, 2, 1); assertEquals("cannot move past the end", listOf("speak", "maps", "camera"), k)
        k = Shortcuts.remove(k, "maps"); assertEquals(listOf("speak", "camera"), k)
        val full = Shortcuts.defaults(TravelMode.HOLIDAY, TripPhase.ON)
        assertEquals("a full grid takes no more", full, Shortcuts.add(full, "docs"))
    }

    @Test fun savedTextRoundTrips() {
        val keys = listOf("sos", "taxi", "food", "expense")
        assertEquals(keys, Shortcuts.parse(Shortcuts.encode(keys)))
        assertEquals("never more than eight", 8, Shortcuts.encode(Shortcuts.all.map { it.key }).split(',').size)
    }

    @Test fun mostUsedFirstKeepsTheChosenOrderForTies() {
        val keys = listOf("speak", "camera", "maps", "sos")
        assertEquals(listOf("maps", "speak", "camera", "sos"), Shortcuts.byUse(keys, mapOf("maps" to 5)))
        assertEquals(listOf("sos", "maps", "speak", "camera"), Shortcuts.byUse(keys, mapOf("maps" to 5, "sos" to 9)))
        assertEquals("no taps keeps the order", keys, Shortcuts.byUse(keys, emptyMap()))
        val saved = "camera,maps,sos"
        assertEquals(listOf("maps", "camera", "sos"), Shortcuts.shown(saved, TravelMode.HOLIDAY, true, mapOf("maps" to 2)).map { it.key })
        assertEquals(listOf("camera", "maps", "sos"), Shortcuts.shown(saved, TravelMode.HOLIDAY, false, mapOf("maps" to 2)).map { it.key })
    }

    @Test fun tapCountsSurviveSavingAndIgnoreJunk() {
        var c = emptyMap<String, Int>()
        c = Shortcuts.bump(c, "maps"); c = Shortcuts.bump(c, "maps"); c = Shortcuts.bump(c, "sos"); c = Shortcuts.bump(c, "nope")
        assertEquals(mapOf("maps" to 2, "sos" to 1), c)
        assertEquals(c, Shortcuts.parseCounts(Shortcuts.encodeCounts(c)))
        assertEquals(mapOf("maps" to 3), Shortcuts.parseCounts("maps=3,bad,sos=x,zzz=4,docs=-1"))
    }

    @Test fun shortcutChoiceTravelsInTheBackup() {
        // the keys are accepted by the backup, with the right type, and a wrong type is refused
        val ok = JSONObject().put("tm_trip", JSONObject().put("shortcuts", "maps,sos").put("shortcuts_use", true))
        val acc = BackupSettings.accepted(ok)["tm_trip"]!!
        assertEquals("maps,sos", acc["shortcuts"]); assertEquals(true, acc["shortcuts_use"])
        val bad = JSONObject().put("tm_trip", JSONObject().put("shortcuts", 5).put("shortcuts_use", "yes"))
        assertNull(BackupSettings.accepted(bad)["tm_trip"])
    }

    // ---------- Next up ----------
    @Test fun countdownWordsAreShortAndPlain() {
        assertEquals("Starting now", HomePlan.countdown(2, 0))
        assertEquals("Starting now", HomePlan.countdown(-10, 0))
        assertEquals("Started", HomePlan.countdown(-45, 0))
        assertEquals("In 25 min", HomePlan.countdown(25, 0))
        assertEquals("In 3 h 10 min", HomePlan.countdown(190, 0))
        assertEquals("Tomorrow", HomePlan.countdown(30 * 60, 1))
        assertEquals("In 5 days", HomePlan.countdown(5 * 24 * 60L + 5, 5))
    }

    @Test fun distanceText() {
        assertEquals("10 m", HomePlan.distance(3.0)); assertEquals("240 m", HomePlan.distance(247.0)); assertEquals("1.2 km", HomePlan.distance(1240.0)); assertEquals("12 km", HomePlan.distance(12_300.0))
    }

    // ---------- Around you now ----------
    private fun p(id: Long, cat: String, lat: Double) = Place(id, "P$id", cat, lat, 0.0, "", 0L)

    @Test fun aroundPicksTheNearestOfEachKindNearestFirstAndNeverMoreThanFive() {
        val places = listOf(p(1, "FOOD", 0.010), p(2, "FOOD", 0.001), p(3, "ATM", 0.004), p(4, "PHARMACY", 0.002), p(5, "TRANSPORT", 0.020), p(6, "HOSPITAL", 0.030), p(7, "POLICE", 0.040))
        val dist = { x: Place -> x.lat * 111_000.0 }
        val r = HomePlan.around(places, dist)
        assertEquals(5, r.size)
        assertEquals(listOf(2L, 4L, 3L, 5L, 6L), r.map { it.place.id })
        assertTrue(r.zipWithNext().all { (a, b) -> a.meters <= b.meters })
        assertEquals("only what exists", 1, HomePlan.around(listOf(p(9, "FOOD", 0.1)), dist).size)
        assertTrue(HomePlan.around(emptyList(), dist).isEmpty())
    }

    // ---------- Ready to go ----------
    private fun input(maps: Int = 1, hotel: Boolean = true, lang: String? = null, contacts: Int = 1, doc: String? = null, days: Long? = null, today: Double = 0.0, daily: Double = 0.0, budget: Double = 0.0, total: Double = 0.0) =
        HomePlan.ReadyInput(maps, hotel, lang, contacts, doc, days, today, daily, budget, total, "USD")

    @Test fun readyListShowsOneTapFixesForWhatIsMissing() {
        val all = HomePlan.ready(input(maps = 0, lang = "Hindi", contacts = 0, doc = "Passport", days = 30))
        assertEquals("Save this area for offline", all.first { it.key == "maps" }.fixLabel)
        assertEquals("Download Hindi pack", all.first { it.key == "lang" }.fixLabel)
        assertEquals(listOf("More", "Languages"), all.first { it.key == "lang" }.let { listOf(it.fixGroup, it.fixSub) })
        assertEquals("More" to "Safety", all.first { it.key == "contact" }.let { it.fixGroup to it.fixSub })
        assertEquals("Trip" to "Docs", all.first { it.key == "docs" }.let { it.fixGroup to it.fixSub })
        assertTrue(all.first { it.key == "docs" }.text.contains("30 days"))
    }

    @Test fun readyListIsQuietWhenAllIsWell() {
        val all = HomePlan.ready(input(doc = "Passport", days = 400))
        assertTrue(all.all { it.ok })
        assertTrue(all.none { it.fixLabel != null })
    }

    @Test fun problemsSortFirst() {
        val s = HomePlan.sorted(HomePlan.ready(input(maps = 0, hotel = false)))
        assertFalse(s.first().ok)
        assertTrue(s.dropWhile { !it.ok }.all { it.ok })
    }

    @Test fun spendingComparesWithTheDailyLimitThenTheBudget() {
        assertTrue(HomePlan.spending(input(today = 80.0, daily = 60.0)).let { !it.ok && it.text.contains("over") })
        assertTrue(HomePlan.spending(input(today = 40.0, daily = 60.0)).ok)
        assertTrue(HomePlan.spending(input(total = 1200.0, budget = 1000.0)).let { !it.ok && it.fixSub == "Expenses" })
        assertTrue(HomePlan.spending(input(total = 300.0, budget = 1000.0, today = 20.0)).let { it.ok && it.text.contains("budget") })
        assertEquals("Nothing spent today", HomePlan.spending(input()).text)
        assertEquals("a limit beats a budget", true, HomePlan.spending(input(today = 10.0, daily = 60.0, budget = 1.0, total = 500.0)).ok)
    }

    @Test fun expiredAndSoonDocumentsAreFlagged() {
        assertTrue(HomePlan.ready(input(doc = "Visa", days = -3)).first { it.key == "docs" }.let { !it.ok && it.text.contains("expired") })
        assertTrue(HomePlan.ready(input(doc = "Visa", days = 91)).first { it.key == "docs" }.ok)
        assertFalse(HomePlan.ready(input(doc = "Visa", days = 90)).first { it.key == "docs" }.ok)
    }
}
