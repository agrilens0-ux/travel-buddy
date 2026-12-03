package com.travelmate.app

import com.travelmate.app.compare.LiveSources
import com.travelmate.app.compare.UnlockSources
import com.travelmate.app.compare.parsers.Guards
import com.travelmate.app.compare.parsers.Txt
import com.travelmate.app.compare.parsers.UnlockParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kayak and Momondo page text recorded on 2026-12-03 on the emulator (a page read by the hidden reader after the one-time unlock, and one without it). */
class UnlockParsersTest {
    private fun text(n: String) = javaClass.classLoader!!.getResourceAsStream("compare/pages/$n.txt")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }

    @Test fun kayakCards() {
        val r = UnlockParsers.kayakFamily("Kayak", Txt.lines(text("kayak-bom-del")))
        assertEquals(50, r.size)                                          // "215 results" on the site, the first 50 cards are in the page text
        r[0].let { assertEquals("SpiceJet", it.airline); assertEquals("22:30", it.depart); assertEquals("00:50+1", it.arrive); assertEquals("2h 20m", it.duration); assertEquals("Nonstop", it.stops); assertEquals(6489, it.priceNum) }
        assertTrue("the sponsored card (no times, 116,515) is not a flight", r.none { it.priceNum == 116515 })
        assertTrue(r.any { it.stops == "1 stop" && it.airline == "IndiGo" && it.depart == "21:45" && it.priceNum == 7109 })
        assertEquals(6489, r.minOf { it.priceNum })
    }

    @Test fun momondoIsTheSameEngine() {
        val r = UnlockParsers.flights("momondo", Txt.lines(text("momondo-bom-del")))
        assertEquals(50, r.size)
        assertEquals("Momondo", r[0].site)
        assertEquals(6489, r.minOf { it.priceNum })
    }

    @Test fun passesTheGuardsThroughLiveSources() {
        val c = LiveSources.readFlights(UnlockSources.KAYAK, listOf(text("kayak-bom-del")), listOf("BOM", "Mumbai"), listOf("DEL", "Delhi"))
        assertEquals(Guards.Verdict.OK, c.verdict)
        assertEquals(50, c.rows.size)
    }

    @Test fun aRobotPageGivesNoRows() {
        assertTrue(UnlockParsers.flights("kayak", Txt.lines("Are you a person or a robot?\nPRESS & HOLD")).isEmpty())
        assertTrue(Guards.looksBlocked("Are you a person or a robot?", 0))
    }

    @Test fun unknownSiteGivesNothing() { assertTrue(UnlockParsers.flights("nope", listOf("a")).isEmpty()) }

    @Test fun unlockedSourcesAreOnByDefaultAndListed() {
        assertTrue(UnlockSources.KAYAK.defaultOn && !UnlockSources.MOMONDO.defaultOn)
        assertTrue(LiveSources.ALL.containsAll(UnlockSources.ALL))
    }
}
