package com.travelmate.app

import com.travelmate.app.compare.LiveSettings
import com.travelmate.app.compare.LiveSources
import com.travelmate.app.compare.Politeness
import com.travelmate.app.compare.StartGate
import com.travelmate.app.data.MemoryKeyValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The politeness state machine, the consent/source stores and the backup and wipe wiring of the live comparison. */
class CompareLiveRulesTest {
    private var clock = 1_000_000_000L
    private val kv = MemoryKeyValue()
    private fun polite(store: MemoryKeyValue = kv) = Politeness(store) { clock }

    @Test fun threeRequestsPerHourPerSite() {
        val p = polite()
        repeat(3) { assertEquals(Politeness.Gate.Open, p.gate("Google Flights")); p.noteRequest("Google Flights"); clock += 60_000 }
        val g = p.gate("Google Flights")
        assertTrue(g is Politeness.Gate.RateLimited)
        // the first request was at t0; it leaves the window one hour later
        assertEquals(1_000_000_000L + Politeness.HOUR_MS, (g as Politeness.Gate.RateLimited).retryAtMs)
        assertEquals(57, p.minutesUntilOpen("Google Flights"))
        assertEquals(Politeness.Gate.Open, p.gate("Skiplagged"))          // another site is not affected
        clock += 58 * 60_000
        assertEquals(Politeness.Gate.Open, p.gate("Google Flights"))      // one hour after the first request there is room again
        assertEquals(1, p.requestsInLastHour("Google Flights"))   // the 2nd request is exactly one hour old: out
    }

    @Test fun blockedSiteIsLeftAloneFor30MinutesAndTheyAreRemembered() {
        val p = polite()
        p.noteRequest("Skiplagged"); p.noteBlocked("Skiplagged")
        assertTrue(p.gate("Skiplagged") is Politeness.Gate.Blocked)
        assertEquals(30, p.minutesUntilOpen("Skiplagged"))
        // "after a restart": a new object over the same stored texts
        val again = polite()
        assertTrue(again.gate("Skiplagged") is Politeness.Gate.Blocked)
        clock += 29 * 60_000
        assertTrue(again.gate("Skiplagged") is Politeness.Gate.Blocked); assertEquals(1, again.minutesUntilOpen("Skiplagged"))
        clock += 61_000
        assertEquals(Politeness.Gate.Open, again.gate("Skiplagged"))
    }

    @Test fun requestsPersistAcrossRestarts() {
        repeat(3) { polite().noteRequest("OYO") }
        assertTrue(polite().gate("OYO") is Politeness.Gate.RateLimited)
        polite().clear(listOf("OYO"))
        assertEquals(Politeness.Gate.Open, polite().gate("OYO"))
    }

    @Test fun startsAreAtLeastOneAndAHalfSecondApart() {
        val g = StartGate()
        assertEquals(0L, g.reserve(10_000))
        assertEquals(1_500L, g.reserve(10_000))          // a second site asking at the same moment waits 1.5 s
        assertEquals(2_900L, g.reserve(10_100))          // the third starts 1.5 s after the second (11,500): at 13,000
        assertEquals(0L, g.reserve(20_000))
    }

    @Test fun consentSourcesAndNotifyStore() {
        val s = LiveSettings(MemoryKeyValue())
        assertFalse(s.consented()); assertFalse(s.mobileDataAllowed()); assertFalse(s.notifyWhenDone())
        s.setConsented(true); assertTrue(s.consented())
        assertTrue(s.enabled(LiveSources.GOOGLE)); assertFalse(s.enabled(LiveSources.AIRBNB))
        s.setEnabled(LiveSources.GOOGLE, false); s.setEnabled(LiveSources.AIRBNB, true)
        assertFalse(s.enabled(LiveSources.GOOGLE)); assertTrue(s.enabled(LiveSources.AIRBNB)); assertTrue(s.enabled(LiveSources.OYO))
        s.setEnabled(LiveSources.GOOGLE, true); s.setEnabled(LiveSources.AIRBNB, false)
        assertTrue(s.enabled(LiveSources.GOOGLE)); assertFalse(s.enabled(LiveSources.AIRBNB))
        s.setMobileDataAllowed(true); s.setNotifyWhenDone(true)
        assertTrue(s.mobileDataAllowed() && s.notifyWhenDone())
    }

    @Test fun backupWhitelistAndWipe() {
        val files = com.travelmate.app.backup.BackupSettings.files
        assertTrue("tm_compare_live" in files)
        assertTrue("tm_compare_live" in com.travelmate.app.data.AppDb.WIPED_PREFS)
        assertTrue("tm_compare_polite" in com.travelmate.app.data.WipeList.keptPrefs)
        assertTrue("compare_live" in com.travelmate.app.data.WipeList.files)
        // the consent is never part of a backup: every phone asks once
        val acc = com.travelmate.app.backup.BackupSettings.accepted(org.json.JSONObject("""{"tm_compare_live":{"consent":"1","mobile":"1","notify":"1","srcs":"{\"abb\":true}"}}"""))
        assertEquals(setOf("mobile", "notify", "srcs"), acc["tm_compare_live"]!!.keys)
    }

    private val q = com.travelmate.app.logic.compare.CompareQuery(com.travelmate.app.logic.compare.CompareKind.FLIGHTS, "BOM", "DEL", "IN", "IN", java.time.LocalDate.of(2026, 12, 20))

    @Test fun savedResultsRoundTripAndStaleness() {
        val g = com.travelmate.app.compare.parsers.FlightRow("Google Flights", "IndiGo", "6:00 AM", "8:10 AM", "2 hr 10 min", "Nonstop", "₹6,584", 6584)
        val s = com.travelmate.app.compare.LiveState(com.travelmate.app.compare.Phase.DONE, q, "k1",
            listOf(com.travelmate.app.compare.SiteState("gf", "Google Flights", "Google Flights", com.travelmate.app.compare.SiteStatus.OK, 1),
                com.travelmate.app.compare.SiteState("sk", "Skiplagged", "Skiplagged", com.travelmate.app.compare.SiteStatus.RUNNING)),
            startedAtMs = 1000, readAtMs = 5000, finishedAtMs = 6000, megabytes = 2.5, rawFlights = mapOf("Google Flights" to listOf(g))).remerged()
        val back = com.travelmate.app.compare.LiveCache.fromJson(com.travelmate.app.compare.LiveCache.toJson(s))!!
        assertEquals(q, back.query); assertEquals("k1", back.key); assertEquals(1, back.flights.size); assertEquals(6584, back.flights[0].priceNum)
        assertTrue(back.fromCache)
        // a site that was still reading when the app stopped comes back as "stopped", never as "reading"
        assertEquals(com.travelmate.app.compare.SiteStatus.STOPPED, back.sites.first { it.id == "sk" }.status)
        assertEquals(null, com.travelmate.app.compare.LiveCache.fromJson("not json"))
        // the 30 minute rule
        val c = com.travelmate.app.compare.LiveCache
        assertTrue(c.fresh(back, "k1", 5000 + 29 * 60_000)); assertFalse(c.fresh(back, "k1", 5000 + 31 * 60_000)); assertFalse(c.fresh(back, "other", 6000))
    }

    @Test fun incompleteWarningAndProgressCap() {
        fun site(id: String, st: com.travelmate.app.compare.SiteStatus) = com.travelmate.app.compare.SiteState(id, id, id, st)
        val ok = com.travelmate.app.compare.SiteStatus.OK; val bl = com.travelmate.app.compare.SiteStatus.BLOCKED; val sk = com.travelmate.app.compare.SiteStatus.SKIPPED
        val three = com.travelmate.app.compare.LiveState(com.travelmate.app.compare.Phase.DONE, q, "k", listOf(site("a", ok), site("b", ok), site("c", ok), site("d", bl), site("e", sk)))
        assertTrue(three.incomplete)                                       // 3 of 4 needed
        assertFalse(three.copy(sites = three.sites + site("f", ok)).incomplete)
        assertEquals(4, three.total)                                       // skipped sites do not count
        val hotels = q.copy(kind = com.travelmate.app.logic.compare.CompareKind.HOTELS)
        assertFalse(three.copy(query = hotels).incomplete)                 // 2 hotel sources are enough
        val running = com.travelmate.app.compare.LiveState(com.travelmate.app.compare.Phase.RUNNING, q, "k", listOf(site("a", ok), site("b", ok), site("c", ok), site("d", ok)))
        assertEquals(97, running.percent)                                  // never 100 until everything finished
        assertEquals(100, running.copy(phase = com.travelmate.app.compare.Phase.DONE).percent)
        assertEquals(50, running.copy(sites = listOf(site("a", ok), site("b", com.travelmate.app.compare.SiteStatus.RUNNING))).percent)
    }

    @Test fun pageClassifier() {
        val k = com.travelmate.app.compare.parsers.Guards.PageKind.values()
        val g = com.travelmate.app.compare.parsers.Guards
        assertEquals(com.travelmate.app.compare.parsers.Guards.PageKind.RESULTS, g.classify("anything at all, long enough to be a page of text for sure", 5))
        assertEquals(com.travelmate.app.compare.parsers.Guards.PageKind.BLOCKED, g.classify("Skip to main content Security Check: Please confirm that you are a real KAYAK user. Continue", 0))
        assertEquals(com.travelmate.app.compare.parsers.Guards.PageKind.BLOCKED, g.classify("Are you a person or a robot? Please don't take this personally", 0))
        assertEquals(com.travelmate.app.compare.parsers.Guards.PageKind.NO_RESULTS, g.classify("Oops! No flights found There were no flights found for this date and route. Modify search", 0))   // the spike once called this a block
        assertEquals(com.travelmate.app.compare.parsers.Guards.PageKind.BLANK, g.classify("200-OK", 0)); assertEquals(com.travelmate.app.compare.parsers.Guards.PageKind.BLOCKED, g.classify("", 0, 403))
        assertEquals(com.travelmate.app.compare.parsers.Guards.PageKind.ERROR, g.classify("Something went wrong while we were loading your page. Please try again later.", 0))
        assertEquals(com.travelmate.app.compare.parsers.Guards.PageKind.OTHER, g.classify("A page of promotional text about hotels and nothing else, no prices and no list in it", 0))
        assertEquals(6, k.size)
    }

    @Test fun imageFontAndAdBlocking() {
        val b = com.travelmate.app.compare.SiteReader.Companion::shouldBlock
        assertTrue(b("https://x.com/a/photo.jpg?w=300", "x.com", false)); assertTrue(b("https://x.com/f.woff2", "x.com", false))
        assertTrue(b("https://www.googletagmanager.com/gtm.js", "www.googletagmanager.com", false))
        assertFalse(b("https://x.com/app.js", "x.com", false))
        assertFalse(b("https://x.com/photo.jpg", "x.com", true))           // the page itself is never blocked
    }
}
