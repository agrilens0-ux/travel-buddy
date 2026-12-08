package com.travelmate.app

import com.travelmate.app.data.Event
import com.travelmate.app.logic.*
import com.travelmate.app.logic.HomeCards.Card
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HomeCardsTest {
    private val utc = ZoneId.of("UTC")
    private fun ms(s: String) = java.time.LocalDateTime.parse(s).atZone(utc).toInstant().toEpochMilli()
    private fun trip(start: String?, end: String?, planned: Int = 0) = Trip(id = "a", name = "Vietnam", startDay = start?.let(LocalDate::parse), endDay = end?.let(LocalDate::parse), plannedDays = planned, tz = "UTC", createdAt = 1)

    @Test fun defaultShowsFiveCardsAndTheRestWaitUnderMoreOnHome() {
        val d = HomeCards.decode("")
        assertEquals("every card is still known", Card.entries.toList(), d.map { it.card })
        assertEquals(listOf(Card.TRIP, Card.SHORTCUTS, Card.TODAY, Card.READY, Card.SAFETY), HomeCards.visible(""))
        assertEquals(5, HomeCards.visible(null).size)
        assertEquals(Card.entries.size - 5, HomeCards.more(null).size)
        assertTrue("nothing is deleted", (HomeCards.visible("") + HomeCards.more("")).toSet() == Card.entries.toSet())
    }

    @Test fun aSavedLayoutIsNeverChanged() {
        // an existing traveller who saved all twelve cards keeps all twelve, and gets no "More on Home" list
        val old = Card.entries.joinToString(",") { it.key }
        assertEquals(Card.entries.toList(), HomeCards.visible(old)); assertTrue(HomeCards.more(old).isEmpty())
        // a layout saved by an older version that does not mention a card: that card is shown, as before
        assertTrue(Card.MONEY in HomeCards.visible("trip,shortcuts,safety"))
        assertTrue(HomeCards.more("trip,-today").isEmpty())
        assertFalse(Card.TODAY in HomeCards.visible("trip,-today"))
    }

    @Test fun moneyLineUnderTheHeroOnlyOnTheTripAndNotTwice() {
        assertTrue(HomeCards.showMoneyLine(TripPhase.ON, hasTrip = true, moneyCardVisible = false))
        assertFalse("the full card is already shown", HomeCards.showMoneyLine(TripPhase.ON, true, true))
        assertFalse(HomeCards.showMoneyLine(TripPhase.BEFORE, true, false)); assertFalse(HomeCards.showMoneyLine(TripPhase.AFTER, true, false))
        assertFalse(HomeCards.showMoneyLine(TripPhase.ON, false, false))
        assertEquals("Nothing spent yet", HomeCards.moneyLineText(false, "x")); assertEquals("Spent today 5.00 EUR", HomeCards.moneyLineText(true, "Spent today 5.00 EUR"))
    }

    @Test fun editHomeCanBringAnyCardBack() {
        val e = HomeCards.setVisible(HomeCards.decode(null), Card.MONEY, true)
        val saved = HomeCards.encode(e)
        assertTrue(Card.MONEY in HomeCards.visible(saved)); assertEquals(Card.entries.size, HomeCards.decode(saved).size)
    }

    @Test fun saveAndReadBackKeepsOrderAndHidden() {
        var e = HomeCards.decode(null)
        e = HomeCards.move(e, 0, 2)
        e = HomeCards.setVisible(e, Card.MONTH, false)
        val back = HomeCards.decode(HomeCards.encode(e))
        assertEquals(e, back)
        assertFalse(HomeCards.visible(HomeCards.encode(e)).contains(Card.MONTH))
    }

    @Test fun lockedCardsCannotBeHidden() {
        val e = HomeCards.setVisible(HomeCards.decode(null), Card.SAFETY, false)
        assertTrue(e.first { it.card == Card.SAFETY }.visible)
        assertTrue(Card.SAFETY in HomeCards.visible("-safety,-shortcuts"))
        assertTrue(Card.SHORTCUTS in HomeCards.visible("-shortcuts"))
    }

    @Test fun unknownDuplicatesAndNewCards() {
        val d = HomeCards.decode("next,bogus,next,-today")
        assertEquals(listOf(Card.NEXT, Card.TODAY), d.take(2).map { it.card })
        assertFalse(d[1].visible)
        assertEquals(Card.entries.size, d.size)
        assertTrue(d.drop(2).all { it.visible })
    }

    @Test fun moveStaysInside() {
        val e = HomeCards.decode(null)
        assertEquals(e, HomeCards.move(e, 0, -1)); assertEquals(e, HomeCards.move(e, e.size - 1, 1))
        assertEquals(Card.SHORTCUTS, HomeCards.move(e, 1, -1)[0].card)
    }

    @Test fun tripLines() {
        val t = trip("2026-12-10", "2026-12-16")
        assertEquals("Day 3 of 7", HomeCards.tripLine(t, LocalDate.parse("2026-12-12")))
        assertEquals("Starts in 9 days", HomeCards.tripLine(t, LocalDate.parse("2026-12-01")))
        assertEquals("Starts tomorrow", HomeCards.tripLine(t, LocalDate.parse("2026-12-09")))
        assertEquals("Ended 3 days ago", HomeCards.tripLine(t, LocalDate.parse("2026-12-19")))
        assertEquals("Ended yesterday", HomeCards.tripLine(t, LocalDate.parse("2026-12-17")))
        assertEquals("5 days planned", HomeCards.tripLine(trip(null, null, 5), LocalDate.parse("2026-12-01")))
        assertEquals("No dates yet", HomeCards.tripLine(trip(null, null), LocalDate.parse("2026-12-01")))
        assertEquals("Ready 62%", HomeCards.readinessText(ReadySummary(5, 8)))
        assertEquals("", HomeCards.readinessText(ReadySummary(0, 0)))
    }

    @Test fun agendaTodayFirstThenLater() {
        val evs = listOf(
            Event(1, "Breakfast", ms("2026-12-12T08:00")), Event(2, "Museum", ms("2026-12-12T10:30"), placeName = "War Museum"),
            Event(3, "Dinner", ms("2026-12-12T19:00")), Event(4, "Flight", ms("2026-12-12T22:00")), Event(5, "Tomorrow tour", ms("2026-12-13T09:00")),
        )
        val a = HomeCards.agenda(evs, { PlanExtra() }, ms("2026-12-12T09:30"), utc, true)
        assertEquals(listOf("Museum", "Dinner", "Flight"), a.map { it.title })
        assertEquals("10:30", a[0].time); assertEquals("Today", a[0].day); assertEquals("War Museum", a[0].place)
        val b = HomeCards.agenda(evs, { PlanExtra() }, ms("2026-12-12T23:30"), utc, false)
        assertEquals(listOf("Tomorrow tour"), b.map { it.title }); assertEquals("9:00 AM", b[0].time); assertEquals("Tomorrow", b[0].day)
        assertTrue(HomeCards.agenda(emptyList(), { PlanExtra() }, 0, utc, true).isEmpty())
    }

    @Test fun agendaIgnoresCancelledAndUsesTripZone() {
        val e = Event(1, "Tour", ms("2026-12-12T10:00"))
        val cancelled = HomeCards.agenda(listOf(e), { PlanExtra(status = PlanStatus.CANCELLED) }, ms("2026-12-12T08:00"), utc, true)
        assertTrue(cancelled.isEmpty())
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertEquals("19:00", HomeCards.agenda(listOf(e), { PlanExtra() }, ms("2026-12-12T08:00"), tokyo, true)[0].time)
    }

    @Test fun weatherLineFromCache() {
        val days = listOf(WeatherDay("2026-12-11", 20.0, 15.0, 0.0, 0, 0), WeatherDay("2026-12-12", 31.4, 24.2, 5.0, 70, 63))
        assertEquals("Rain, 24 to 31 °C, rain 70%", HomeCards.weatherLine(days, LocalDate.parse("2026-12-12"), 2))
        assertEquals("Clear sky, 15 to 20 °C (saved 2 days ago)", HomeCards.weatherLine(days, LocalDate.parse("2026-12-10"), 49))
        assertEquals("", HomeCards.weatherLine(emptyList(), LocalDate.now(), 0))
    }

    @Test fun moneyLines() {
        assertEquals("Spent today 45.00 EUR", HomeCards.moneyLine(45.0, 300.0, 0.0, "EUR"))
        assertEquals("Spent today 45.00 EUR · 700.00 EUR left of 1,000.00 EUR", HomeCards.moneyLine(45.0, 300.0, 1000.0, "EUR"))
        assertTrue(HomeCards.moneyLine(0.0, 1200.0, 1000.0, "EUR").contains("200.00 EUR over"))
        assertNull(HomeCards.budgetFraction(5.0, 0.0)); assertEquals(1f, HomeCards.budgetFraction(2000.0, 1000.0)!!, 0f)
    }

    @Test fun heroPrimaryActionFollowsThePhase() {
        val part = com.travelmate.app.logic.ReadySummary(3, 10); val full = com.travelmate.app.logic.ReadySummary(10, 10)
        assertEquals("Get ready for this trip", HomeCards.primaryLabel(com.travelmate.app.logic.TripPhase.BEFORE, part))
        assertEquals("Get ready for this trip", HomeCards.primaryLabel(com.travelmate.app.logic.TripPhase.BEFORE, null))
        assertEquals("nothing left to get ready", null, HomeCards.primaryLabel(com.travelmate.app.logic.TripPhase.BEFORE, full))
        assertEquals("Take me back to my hotel", HomeCards.primaryLabel(com.travelmate.app.logic.TripPhase.ON, part))
        assertEquals("Start a new trip", HomeCards.primaryLabel(com.travelmate.app.logic.TripPhase.AFTER, full))
    }
}
