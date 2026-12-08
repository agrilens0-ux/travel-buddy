package com.travelmate.app

import com.travelmate.app.logic.PlanLogic
import com.travelmate.app.logic.ReadyFacts
import com.travelmate.app.logic.ReadyGo
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class TripTabTest {
    private val today = LocalDate.of(2026, 12, 8)
    private fun trip(s: LocalDate?, e: LocalDate?) = Trip(id = "t1", name = "Vietnam", country = "vn", startDay = s, endDay = e)

    @Test fun phases() {
        assertEquals(TripPhase.BEFORE, TripPhase.of(trip(null, null), today))
        assertEquals(TripPhase.BEFORE, TripPhase.of(trip(today.plusDays(3), today.plusDays(9)), today))
        assertEquals(TripPhase.ON, TripPhase.of(trip(today.plusDays(1), today.plusDays(9)), today))
        assertEquals(TripPhase.ON, TripPhase.of(trip(today.minusDays(2), today), today))
        assertEquals(TripPhase.AFTER, TripPhase.of(trip(today.minusDays(9), today.minusDays(1)), today))
    }

    @Test fun defaultStartUsesTheDestinationClock() {
        val now = Instant.parse("2026-12-08T10:20:00Z")
        assertEquals(LocalDate.of(2026, 12, 8) to LocalTime.of(12, 0), PlanLogic.defaultStart(now, ZoneId.of("Europe/Paris")))
        assertEquals(LocalDate.of(2026, 12, 8) to LocalTime.of(18, 0), PlanLogic.defaultStart(now, ZoneId.of("Asia/Ho_Chi_Minh")))
    }

    @Test fun defaultStartRollsOverMidnightAndFutureDays() {
        val now = Instant.parse("2026-12-08T16:40:00Z")      // 23:40 in Ho Chi Minh: the next hour is tomorrow 00:00
        assertEquals(LocalDate.of(2026, 12, 9) to LocalTime.of(0, 0), PlanLogic.defaultStart(now, ZoneId.of("Asia/Ho_Chi_Minh")))
        assertEquals(LocalDate.of(2026, 12, 12) to LocalTime.of(9, 0), PlanLogic.defaultStart(now, ZoneId.of("UTC"), LocalDate.of(2026, 12, 12)))
    }

    @Test fun typingReplacesTheSuggestedTime() {
        assertEquals("1", PlanLogic.typedOverSuggestion("21:00", "21:001", true))
        assertEquals("1530", PlanLogic.typedOverSuggestion("21:00", "21:001530", true))
        assertEquals("21:001", PlanLogic.typedOverSuggestion("21:00", "21:001", false))   // already typing: normal
        assertEquals("21:0", PlanLogic.typedOverSuggestion("21:00", "21:0", true))         // delete: normal
        assertEquals("", PlanLogic.typedOverSuggestion("", "", true))
    }

    @Test fun autoColon() {
        assertEquals("14:30", PlanLogic.autoColon("1430"))
        assertEquals("09:05", PlanLogic.autoColon("0905"))
        assertEquals("14:3", PlanLogic.autoColon("14:3"))
        assertEquals("930", PlanLogic.autoColon("930"))
    }

    @Test fun passportWithoutExpiryIsNotCalledMissing() {
        val t = trip(today.plusDays(10), today.plusDays(17))
        assertTrue(ReadyGo.passport(null, t, today).detail.startsWith("No passport saved"))
        val c = ReadyGo.passport(null, t, today, hasDoc = true)
        assertFalse(c.ok)
        assertTrue(c.detail.contains("no expiry date"))
        assertFalse(c.detail.contains("No passport saved"))
        val facts = ReadyFacts(hasPassportDoc = true)
        assertTrue(ReadyGo.evaluate(facts, t, today).first { it.key == ReadyGo.PASSPORT }.detail.contains("no expiry date"))
    }
}
