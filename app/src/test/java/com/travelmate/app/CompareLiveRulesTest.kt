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
        assertEquals(2, p.requestsInLastHour("Google Flights"))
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
    }
}
