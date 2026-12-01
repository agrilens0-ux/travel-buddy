package com.travelmate.app

import com.travelmate.app.data.Event
import com.travelmate.app.data.MemoryKeyValue
import com.travelmate.app.data.PlanExtraStore
import com.travelmate.app.logic.Ics
import com.travelmate.app.logic.LeaveBy
import com.travelmate.app.logic.PlanExtra
import com.travelmate.app.logic.PlanLogic
import com.travelmate.app.logic.PlanOcc
import com.travelmate.app.logic.PlanStatus
import com.travelmate.app.logic.PlanType
import com.travelmate.app.logic.Repeat
import com.travelmate.app.logic.RepeatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class PlanLogicTest {
    private val hanoi = ZoneId.of("Asia/Ho_Chi_Minh")
    private val paris = ZoneId.of("Europe/Paris")
    private fun ms(z: ZoneId, y: Int, m: Int, d: Int, h: Int, min: Int = 0) = LocalDateTime.of(y, m, d, h, min).atZone(z).toInstant().toEpochMilli()
    private fun ev(id: Long, t: Long, title: String = "x") = Event(id = id, title = title, timeMillis = t)
    private fun occ(e: Event, x: PlanExtra, s: Long, end: Long = 0) = PlanOcc(e, x, s, end, 0)

    @Test fun typeGuessKeepsOldItemsLookingRight() {
        assertEquals(PlanType.FLIGHT, PlanType.guess("Flight to Hanoi"))
        assertEquals(PlanType.HOTEL, PlanType.guess("Hotel check-in"))
        assertEquals(PlanType.MEETING, PlanType.guess("Meeting: Nguyen Co."))
        assertEquals(PlanType.RESTAURANT, PlanType.guess("Dinner with Raj"))
        assertEquals(PlanType.SIGHTSEEING, PlanType.guess("Temple of Literature"))
        assertEquals(PlanType.OTHER, PlanType.guess("Buy gifts"))
        assertEquals("a chosen type wins", PlanType.HOTEL, PlanExtra(type = PlanType.HOTEL).typeFor(ev(1, 0, "Dinner")))
    }

    @Test fun reminderTimesAreAbsoluteAndDropPastLeads() {
        val start = ms(hanoi, 2026, 12, 10, 9, 30)
        val now = start - 100 * 60_000L                        // 100 minutes before
        val r = PlanLogic.reminderTimes(start, listOf(180, 45, 30, 1440), now)
        assertEquals("3 hours and 1 day are already past, 45 and 30 min remain", listOf(45, 30), r.map { it.first })
        assertEquals(start - 45 * 60_000L, r[0].second)
        assertEquals(start - 30 * 60_000L, r[1].second)
    }

    @Test fun whenEveryLeadIsPastTheShortestStillFiresSoonIfNotStarted() {
        val start = 10_000_000L
        val r = PlanLogic.reminderTimes(start, listOf(180, 15), start - 5 * 60_000L)
        assertEquals(listOf(15), r.map { it.first }); assertEquals(start - 5 * 60_000L + 5_000L, r[0].second)
        assertTrue("already begun: nothing", PlanLogic.reminderTimes(start, listOf(15), start + 1).isEmpty())
    }

    @Test fun reminderIsTheSameInstantInAnyZone() {
        // 09:30 in Hanoi is 02:30 UTC; "3 hours before" is 23:30 UTC the day before, whatever zone the phone is in
        val start = ms(hanoi, 2026, 12, 10, 9, 30)
        val at = PlanLogic.reminderTimes(start, listOf(180), start - 86_400_000L)[0].second
        assertEquals(java.time.Instant.parse("2026-12-09T23:30:00Z").toEpochMilli(), at)
        assertEquals(start, ms(hanoi, 2026, 12, 10, 9, 30))
    }

    @Test fun dailyRepeatKeepsLocalTimeAcrossClockChange() {
        // Paris leaves summer time on 2026-10-25: 09:00 local stays 09:00 local, so the instant moves by an hour
        val first = ms(paris, 2026, 10, 23, 9)
        val x = PlanExtra(tz = paris.id, repeat = Repeat(RepeatKind.DAILY, LocalDate.of(2026, 10, 27).toEpochDay()))
        val s = PlanLogic.starts(first, x, 0, Long.MAX_VALUE / 2)
        assertEquals(5, s.size)
        s.forEach { assertEquals(9, java.time.Instant.ofEpochMilli(it).atZone(paris).hour) }
        assertEquals(24 * 3_600_000L, s[1] - s[0])
        assertEquals("the day with the change is 25 hours long", 25 * 3_600_000L, s[2] - s[1])
    }

    @Test fun weeklyRepeatAndEndDate() {
        val first = ms(hanoi, 2026, 12, 7, 14)
        val x = PlanExtra(tz = hanoi.id, repeat = Repeat(RepeatKind.WEEKLY, LocalDate.of(2026, 12, 31).toEpochDay()))
        val s = PlanLogic.starts(first, x, 0, Long.MAX_VALUE / 2)
        assertEquals(listOf(7, 14, 21, 28), s.map { java.time.Instant.ofEpochMilli(it).atZone(hanoi).dayOfMonth })
        // a window in the middle
        val mid = PlanLogic.starts(first, x, ms(hanoi, 2026, 12, 15, 0), ms(hanoi, 2026, 12, 22, 0))
        assertEquals(listOf(21), mid.map { java.time.Instant.ofEpochMilli(it).atZone(hanoi).dayOfMonth })
    }

    @Test fun repeatIsBoundedAndSkipsDays() {
        val first = ms(hanoi, 2026, 1, 1, 8)
        val x = PlanExtra(tz = hanoi.id, repeat = Repeat(RepeatKind.DAILY, LocalDate.of(2040, 1, 1).toEpochDay()))
        assertEquals(PlanLogic.MAX_OCCURRENCES, PlanLogic.starts(first, x, 0, Long.MAX_VALUE / 2).size)
        val skip = x.copy(repeat = Repeat(RepeatKind.DAILY, LocalDate.of(2026, 1, 5).toEpochDay()), skipDays = setOf(LocalDate.of(2026, 1, 3).toEpochDay()))
        assertEquals(listOf(1, 2, 4, 5), PlanLogic.starts(first, skip, 0, Long.MAX_VALUE / 2).map { java.time.Instant.ofEpochMilli(it).atZone(hanoi).dayOfMonth })
        assertEquals(listOf(5), PlanLogic.nextStarts(first, skip, ms(hanoi, 2026, 1, 4, 12)).map { java.time.Instant.ofEpochMilli(it).atZone(hanoi).dayOfMonth })
    }

    @Test fun singleItemIsOneOccurrence() {
        val t = ms(hanoi, 2026, 12, 10, 9, 30)
        assertEquals(listOf(t), PlanLogic.starts(t, PlanExtra(), 0, Long.MAX_VALUE))
        assertTrue(PlanLogic.starts(t, PlanExtra(), t + 1, Long.MAX_VALUE).isEmpty())
        assertTrue(PlanLogic.nextStarts(t, PlanExtra(), t + 1).isEmpty())
        assertTrue(PlanLogic.isOccurrence(t, PlanExtra(), t)); assertFalse(PlanLogic.isOccurrence(t, PlanExtra(), t + 60_000))
    }

    @Test fun expandKeepsLengthAndOrder() {
        val a = ev(1, ms(hanoi, 2026, 12, 7, 9)); val b = ev(2, ms(hanoi, 2026, 12, 7, 8))
        val xa = PlanExtra(tz = hanoi.id, endMillis = ms(hanoi, 2026, 12, 7, 10), repeat = Repeat(RepeatKind.DAILY, LocalDate.of(2026, 12, 8).toEpochDay()))
        val list = PlanLogic.expand(listOf(a, b), { if (it == 1L) xa else PlanExtra() }, 0, Long.MAX_VALUE / 2)
        assertEquals(listOf(2L, 1L, 1L), list.map { it.id })
        assertEquals(3_600_000L, list[2].endMillis - list[2].startMillis)
    }

    @Test fun statusFromChoiceAndClock() {
        val t = 1_000_000_000L
        val e = ev(1, t)
        assertEquals(PlanStatus.UPCOMING, PlanLogic.statusOf(occ(e, PlanExtra(), t), t - 1))
        assertEquals("no end: over an hour after start", PlanStatus.COMPLETED, PlanLogic.statusOf(occ(e, PlanExtra(), t), t + 61 * 60_000L))
        assertEquals(PlanStatus.UPCOMING, PlanLogic.statusOf(occ(e, PlanExtra(), t, t + 3 * 3_600_000L), t + 2 * 3_600_000L))
        assertEquals(PlanStatus.COMPLETED, PlanLogic.statusOf(occ(e, PlanExtra(status = PlanStatus.COMPLETED), t), t - 1))
        assertEquals(PlanStatus.CANCELLED, PlanLogic.statusOf(occ(e, PlanExtra(status = PlanStatus.CANCELLED), t), t + 10 * 3_600_000L))
        assertTrue(PlanLogic.isNow(occ(e, PlanExtra(), t, t + 3_600_000L), t + 10))
    }

    @Test fun leadLabelsAndCustomLeads() {
        assertEquals("At start", PlanLogic.leadLabel(0)); assertEquals("15 min before", PlanLogic.leadLabel(15))
        assertEquals("3 hrs before", PlanLogic.leadLabel(180)); assertEquals("1 hr before", PlanLogic.leadLabel(60))
        assertEquals("1 day before", PlanLogic.leadLabel(1440)); assertEquals("2 days before", PlanLogic.leadLabel(2880))
        assertEquals("1 h 30 min before", PlanLogic.leadLabel(90))
        assertEquals(45, PlanLogic.customLead("45", "min")); assertEquals(180, PlanLogic.customLead("3", "hours")); assertEquals(2880, PlanLogic.customLead("2", "days"))
        assertNull(PlanLogic.customLead("0", "min")); assertNull(PlanLogic.customLead("abc", "min")); assertNull(PlanLogic.customLead("31", "days"))
        assertEquals(listOf(180, 30), PlanLogic.toggleLead(listOf(30), 180)); assertEquals(listOf(30), PlanLogic.toggleLead(listOf(180, 30), 180))
        assertEquals("a sixth is refused", 5, PlanLogic.toggleLead(listOf(1, 2, 3, 4, 5), 6).size)
        assertEquals("1 h 30 min", PlanLogic.durationLabel(90)); assertEquals("45 min", PlanLogic.durationLabel(45)); assertEquals("", PlanLogic.durationLabel(0))
    }

    @Test fun weekGrouping() {
        // Thu 10 Dec 2026: the Monday-first week is 7..13 Dec
        val w = PlanLogic.weekDays(LocalDate.of(2026, 12, 10))
        assertEquals(LocalDate.of(2026, 12, 7), w.first()); assertEquals(LocalDate.of(2026, 12, 13), w.last()); assertEquals(7, w.size)
        assertEquals(LocalDate.of(2026, 12, 6), PlanLogic.weekDays(LocalDate.of(2026, 12, 10), DayOfWeek.SUNDAY).first())
        val a = ev(1, ms(hanoi, 2026, 12, 10, 9)); val b = ev(2, ms(hanoi, 2026, 12, 10, 20)); val c = ev(3, ms(hanoi, 2026, 12, 11, 8))
        val g = PlanLogic.groupByDay(listOf(a, b, c).map { occ(it, PlanExtra(), it.timeMillis) }, hanoi)
        assertEquals(2, g.size); assertEquals(2, g[LocalDate.of(2026, 12, 10)]!!.size)
        // the same instant is another day in another zone
        assertEquals(LocalDate.of(2026, 12, 9), PlanLogic.groupByDay(listOf(occ(a, PlanExtra(), a.timeMillis)), ZoneId.of("America/New_York")).keys.first())
        val (s, e) = PlanLogic.dayBounds(LocalDate.of(2026, 10, 25), paris); assertEquals(25 * 3_600_000L, e - s)
    }

    @Test fun chipDays() {
        val today = LocalDate.of(2026, 12, 1)
        val trip = (10..16).map { LocalDate.of(2026, 12, it) }
        assertEquals(trip, PlanLogic.chipDays(trip, emptyList(), today))
        val free = PlanLogic.chipDays(emptyList(), listOf(LocalDate.of(2027, 1, 5)), today)
        assertEquals(15, free.size); assertEquals(today, free.first()); assertEquals(LocalDate.of(2027, 1, 5), free.last())
    }

    @Test fun destinationZone() {
        val phone = ZoneId.of("Asia/Kolkata")
        assertEquals(hanoi, PlanLogic.destinationZone("Asia/Ho_Chi_Minh", emptyList(), phone))
        assertEquals("one-zone country is automatic", hanoi, PlanLogic.destinationZone("", listOf("Asia/Ho_Chi_Minh"), phone))
        assertEquals("several zones: cannot guess", phone, PlanLogic.destinationZone("", listOf("America/New_York", "America/Chicago"), phone))
        assertEquals("a broken id falls back", phone, PlanLogic.destinationZone("Nowhere/City", emptyList(), phone))
        assertEquals("UTC+7", PlanLogic.offsetText(hanoi, java.time.Instant.parse("2026-12-10T00:00:00Z")))
        assertEquals("UTC+5:30", PlanLogic.offsetText(phone, java.time.Instant.parse("2026-12-10T00:00:00Z")))
        assertEquals("UTC-5", PlanLogic.offsetText(ZoneId.of("America/New_York"), java.time.Instant.parse("2026-12-10T00:00:00Z")))
    }

    @Test fun sideRecordRoundTripAndOldItemsStayPlain() {
        val x = PlanExtra(
            type = PlanType.FLIGHT, endMillis = 99, leads = listOf(180, 30), confirmation = "AB12CD", docIds = listOf(4, 5),
            files = listOf(com.travelmate.app.logic.PlanFile("content://x/1", "Ticket.pdf")), status = PlanStatus.CANCELLED,
            repeat = Repeat(RepeatKind.WEEKLY, 20_000), skipDays = setOf(20_001), tz = "Asia/Ho_Chi_Minh", leaveAlert = true, leaveAtMillis = 77,
        )
        val back = PlanLogic.fromJson(PlanLogic.toJson(x)); assertEquals(x, back)
        assertTrue(PlanExtra().isPlain); assertFalse(x.isPlain)
        assertEquals("a plain item is not stored", "{}", PlanLogic.mapToJson(mapOf(1L to PlanExtra())))
        assertEquals(emptyMap<Long, PlanExtra>(), PlanLogic.mapFromJson(null)); assertEquals(emptyMap<Long, PlanExtra>(), PlanLogic.mapFromJson("not json"))
        assertEquals(listOf(15), PlanExtra().effectiveLeads)
        assertEquals("no reminder at all stays empty", emptyList<Int>(), PlanLogic.fromJson(PlanLogic.toJson(PlanExtra(leads = emptyList()))).leads)
    }

    @Test fun storeIsolatedAndPrunes() {
        val s = PlanExtraStore(MemoryKeyValue())
        s.put(1, PlanExtra(confirmation = "A")); s.put(2, PlanExtra(type = PlanType.HOTEL)); s.put(3, PlanExtra())
        assertEquals(setOf(1L, 2L), s.all().keys)
        s.prune(setOf(2L)); assertEquals(setOf(2L), s.all().keys)
        s.put(2, PlanExtra()); assertTrue(s.all().isEmpty())
        assertEquals(PlanExtra(), s.get(77))
    }

    @Test fun problemChecks() {
        val none = Repeat()
        val d = LocalDate.of(2026, 12, 10)
        assertEquals("Say what the plan is.", PlanLogic.problem(" ", 1, null, none, 0, d))
        assertEquals("Use a time like 14:30 or 2:30 pm.", PlanLogic.problem("x", null, null, none, 0, d))
        assertEquals("The end must be after the start.", PlanLogic.problem("x", 10, 10, none, 0, d))
        assertEquals("The repeat must end on or after the first day.", PlanLogic.problem("x", 10, null, Repeat(RepeatKind.DAILY, d.toEpochDay() - 1), 0, d))
        assertEquals("A repeat can run for at most one year.", PlanLogic.problem("x", 10, null, Repeat(RepeatKind.DAILY, d.toEpochDay() + 400), 0, d))
        assertNull(PlanLogic.problem("x", 10, 20, Repeat(RepeatKind.WEEKLY, d.toEpochDay() + 30), 0, d))
    }

    @Test fun leaveByPrefersASavedRoute() {
        val at = 1_800_000_000_000L
        val straight = LeaveBy.best(48.8500, 2.3500, 48.8550, 2.3550, at, null)
        assertFalse(straight.fromRoute); assertTrue(straight.result.leaveAtMillis < at)
        val route = com.travelmate.app.logic.Route("r", com.travelmate.app.logic.Routing.WALK, 800.0, 600.0,
            listOf(com.travelmate.app.logic.LatLon(48.8501, 2.3501), com.travelmate.app.logic.LatLon(48.8550, 2.3551)), emptyList(), 0L)
        val real = LeaveBy.best(48.8500, 2.3500, 48.8550, 2.3550, at, route)
        assertTrue(real.fromRoute); assertEquals(10, real.result.travelMinutes)
        assertFalse("a route for somewhere else is not used", LeaveBy.best(10.0, 10.0, 10.01, 10.0, at, route).fromRoute)
    }

    @Test fun icsHasEndLocationAlarmsAndExpandsRepeats() {
        val first = ms(hanoi, 2026, 12, 7, 9)
        val e = Event(id = 5, title = "Standup", timeMillis = first, placeName = "Buyer Office, Hanoi", lat = 21.03, lon = 105.85)
        val x = PlanExtra(type = PlanType.MEETING, tz = hanoi.id, endMillis = first + 30 * 60_000L, leads = listOf(180, 45),
            repeat = Repeat(RepeatKind.DAILY, LocalDate.of(2026, 12, 8).toEpochDay()), confirmation = "SECRET123")
        val occs = PlanLogic.expand(listOf(e), { x }, 0, Long.MAX_VALUE / 2)
        val s = Ics.buildPlan(occs, now = first)
        assertEquals(2, Regex("BEGIN:VEVENT").findAll(s).count())
        assertEquals(4, Regex("BEGIN:VALARM").findAll(s).count())
        assertTrue(s.contains("TRIGGER:-PT180M")); assertTrue(s.contains("TRIGGER:-PT45M"))
        assertTrue(s.contains("DTSTART:20261207T020000Z")); assertTrue(s.contains("DTEND:20261207T023000Z"))
        assertTrue(s.contains("LOCATION:Buyer Office\\, Hanoi")); assertTrue(s.contains("CATEGORIES:Meeting"))
        assertFalse("booking numbers are never exported", s.contains("SECRET123"))
        val cancelled = Ics.buildPlan(PlanLogic.expand(listOf(e), { x.copy(status = PlanStatus.CANCELLED) }, 0, Long.MAX_VALUE / 2), now = first)
        assertEquals(0, Regex("BEGIN:VEVENT").findAll(cancelled).count())
        // the old build() is unchanged for plain items
        assertTrue(Ics.build(listOf(e), now = first).contains("TRIGGER:-PT15M"))
    }
}
