package com.travelmate.app

import com.travelmate.app.backup.BackupSettings
import com.travelmate.app.data.Place
import com.travelmate.app.logic.HomePlan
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
        assertEquals(Shortcuts.defaults(TravelMode.HOLIDAY), Shortcuts.current("", TravelMode.HOLIDAY))
        assertEquals(Shortcuts.defaults(TravelMode.HOLIDAY), Shortcuts.current(null, TravelMode.HOLIDAY))
        assertEquals(Shortcuts.defaults(TravelMode.SOLO), Shortcuts.current("nonsense,,xx", TravelMode.SOLO))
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
        val full = Shortcuts.defaults(TravelMode.HOLIDAY)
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
