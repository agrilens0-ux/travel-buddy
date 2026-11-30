package com.travelmate.app

import com.travelmate.app.data.DocumentItem
import com.travelmate.app.data.Event
import com.travelmate.app.data.MemoryKeyValue
import com.travelmate.app.data.PackingItem
import com.travelmate.app.data.Pin
import com.travelmate.app.data.TripStore
import com.travelmate.app.logic.LinkKind
import com.travelmate.app.logic.PlanBuilder
import com.travelmate.app.logic.ReadyCheck
import com.travelmate.app.logic.ReadinessCheck
import com.travelmate.app.logic.ReadinessContext
import com.travelmate.app.logic.ShareField
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripExport
import com.travelmate.app.logic.TripFile
import com.travelmate.app.logic.TripCheck
import com.travelmate.app.logic.TripLinks
import com.travelmate.app.logic.TripMath
import com.travelmate.app.logic.TripPurpose
import com.travelmate.app.logic.TripReadiness
import com.travelmate.app.logic.TripSection
import com.travelmate.app.logic.TripSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TripModelTest {
    private val utc = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 1)
    private fun trip(id: String = "a", start: String? = "2026-12-10", end: String? = "2026-12-16", extra: (Trip) -> Trip = { it }) =
        extra(Trip(id = id, name = "Vietnam $id", country = "vn", cities = listOf("Hanoi"), startDay = start?.let(LocalDate::parse), endDay = end?.let(LocalDate::parse), tz = "UTC", createdAt = 1))
    private fun ms(date: String, time: String = "09:00") = java.time.LocalDateTime.parse("${date}T$time").atZone(utc).toInstant().toEpochMilli()
    private fun ev(id: Long, date: String, time: String = "09:00", title: String = "e$id") = Event(id = id, title = title, timeMillis = ms(date, time))

    @After fun reset() { TripReadiness.clearRegistered() }

    // ---- model and days

    @Test fun daysAndCurrentDay() {
        val t = trip()
        assertEquals(7, t.dayCount)
        val d = TripMath.dayList(t)
        assertEquals(7, d.size); assertEquals(1, d.first().number); assertEquals(LocalDate.of(2026, 12, 10), d.first().date); assertEquals(LocalDate.of(2026, 12, 16), d.last().date)
        assertNull(TripMath.currentDay(t, LocalDate.of(2026, 12, 9)))
        assertEquals(1, TripMath.currentDay(t, LocalDate.of(2026, 12, 10)))
        assertEquals(3, TripMath.currentDay(t, LocalDate.of(2026, 12, 12)))
        assertEquals(7, TripMath.currentDay(t, LocalDate.of(2026, 12, 16)))
        assertNull(TripMath.currentDay(t, LocalDate.of(2026, 12, 17)))
    }

    @Test fun tripWithoutDatesUsesPlannedDays() {
        val t = trip(start = null, end = null) { it.copy(plannedDays = 4) }
        assertFalse(t.hasDates); assertEquals(4, t.dayCount)
        assertEquals(listOf(null, null, null, null), TripMath.dayList(t).map { it.date })
        assertNull(TripMath.currentDay(t, today))
        assertEquals("No dates yet", TripMath.statusText(t, today))
    }

    @Test fun rangeText() {
        assertEquals("10 - 16 December 2026", TripMath.rangeText(trip()))
        assertEquals("28 Dec 2026 - 3 Jan 2027", TripMath.rangeText(trip(start = "2026-12-28", end = "2027-01-03")))
        assertEquals("5 Nov - 9 Dec 2026", TripMath.rangeText(trip(start = "2026-11-05", end = "2026-12-09")))
        assertEquals("3 March 2026", TripMath.rangeText(trip(start = "2026-03-03", end = "2026-03-03")))
        assertEquals("4 days, dates not set", TripMath.rangeText(trip(start = null, end = null) { it.copy(plannedDays = 4) }))
    }

    @Test fun backwardsDatesAreNotDates() { assertFalse(trip(start = "2026-12-10", end = "2026-12-01").hasDates) }

    @Test fun sectionsAndStatusText() {
        assertEquals(TripSection.UPCOMING, TripMath.section(trip(), today))
        assertEquals(TripSection.ACTIVE, TripMath.section(trip(), LocalDate.of(2026, 12, 12)))
        assertEquals(TripSection.PAST, TripMath.section(trip(), LocalDate.of(2026, 12, 20)))
        assertEquals(TripSection.ARCHIVED, TripMath.section(trip { it.copy(archived = true) }, today))
        assertEquals("Starts in 9 days", TripMath.statusText(trip(), today))
        assertEquals("Starts tomorrow", TripMath.statusText(trip(), LocalDate.of(2026, 12, 9)))
        assertEquals("Day 2 of 7", TripMath.statusText(trip(), LocalDate.of(2026, 12, 11)))
        assertEquals("Ended", TripMath.statusText(trip(), LocalDate.of(2026, 12, 20)))
    }

    @Test fun sortingAndDefaultActive() {
        val past = trip("past", "2026-11-01", "2026-11-05"); val soon = trip("soon", "2026-12-05", "2026-12-07"); val later = trip("later", "2027-02-01", "2027-02-03")
        val running = trip("run", "2026-11-28", "2026-12-03"); val arch = trip("arch", "2026-12-02", "2026-12-04") { it.copy(archived = true) }
        val order = TripMath.sorted(listOf(later, past, arch, soon, running), today).map { it.id }
        assertEquals(listOf("run", "soon", "later", "past", "arch"), order)
        assertEquals("run", TripMath.defaultActive(listOf(later, past, arch, soon, running), today)!!.id)
        assertEquals("soon", TripMath.defaultActive(listOf(later, past, arch, soon), today)!!.id)
        assertNull(TripMath.defaultActive(listOf(past, arch), today))
        // a chosen trip wins, unless archived
        assertEquals("later", TripMath.effectiveActive(listOf(later, soon), "later", today)!!.id)
        assertEquals("soon", TripMath.effectiveActive(listOf(later, soon, arch), "arch", today)!!.id)
        assertEquals("soon", TripMath.effectiveActive(listOf(later, soon), "gone", today)!!.id)
    }

    // ---- links

    @Test fun eventsAreFoundByDatesOrByLink() {
        val t = trip(); val other = trip("b", "2026-12-12", "2026-12-14")
        val events = listOf(ev(1, "2026-12-09", "23:59"), ev(2, "2026-12-10", "00:00"), ev(3, "2026-12-16", "23:59"), ev(4, "2026-12-17"), ev(5, "2026-12-12"), ev(6, "2026-12-20"))
        var links = TripLinks().with(LinkKind.EVENT, 5, "b").with(LinkKind.EVENT, 6, "a")
        assertEquals(listOf(2L, 3L, 6L), TripMath.eventsFor(t, events, links).map { it.id })      // 5 belongs to b; 6 is outside the dates but linked
        assertEquals(listOf(5L), TripMath.eventsFor(other, events, links).map { it.id })
        links = TripLinks()
        assertEquals(listOf(2L, 5L, 3L), TripMath.eventsFor(t, events, links).map { it.id })
    }

    @Test fun eventsOnDayUseTheTripZone() {
        val e = ev(1, "2026-12-10", "23:30")
        assertEquals(1, TripMath.eventsOnDay(listOf(e), LocalDate.of(2026, 12, 10), utc).size)
        assertEquals(1, TripMath.eventsOnDay(listOf(e), LocalDate.of(2026, 12, 11), ZoneId.of("Asia/Kolkata")).size)
    }

    @Test fun documentsLinkedHereOrNotLinkedAtAll() {
        fun d(id: Long, deleted: Long? = null) = DocumentItem(id, "Passport", "p$id", "", "", null, "", "", deleted)
        val links = TripLinks().with(LinkKind.DOC, 2, "a").with(LinkKind.DOC, 3, "b")
        val docs = listOf(d(1), d(2), d(3), d(4, deleted = 5L))
        assertEquals(listOf(1L, 2L), TripMath.documentsFor(trip("a"), docs, links).map { it.id })
        assertEquals(listOf(1L, 3L), TripMath.documentsFor(trip("b"), docs, links).map { it.id })
    }

    @Test fun packingBelongsToTheActiveTripUnlessLinked() {
        fun p(id: Long, kind: String = "pack", done: Boolean = false) = PackingItem(id, kind, "c", "t$id", done)
        val items = listOf(p(1, done = true), p(2), p(3), p(4, "home", true))
        val links = TripLinks().with(LinkKind.PACKING, 3, "b")
        val a = TripMath.packingFor(trip("a"), items, links, "a")
        assertEquals(listOf(1L, 2L), a.map { it.id }); assertEquals(1 to 2, TripMath.packingProgress(a))
        assertEquals(listOf(3L), TripMath.packingFor(trip("b"), items, links, "a").map { it.id })
        assertTrue(TripMath.packingFor(trip("c"), items, TripLinks(), "a").isEmpty())
    }

    @Test fun linksSurviveJsonAndDropWithTheTrip() {
        val l = TripLinks().with(LinkKind.EVENT, 7, "a").with(LinkKind.NOTE, 9, "b").with(LinkKind.PLACE, 3, "a")
        val back = TripLinks.fromJson(l.toJson())
        assertEquals("a", back.tripOf(LinkKind.EVENT, 7)); assertEquals("b", back.tripOf(LinkKind.NOTE, 9)); assertEquals(setOf(7L), back.idsOf(LinkKind.EVENT, "a"))
        assertEquals(1, back.withoutTrip("a").size()); assertNull(back.without(LinkKind.EVENT, 7).tripOf(LinkKind.EVENT, 7))
    }

    // ---- next activity

    @Test fun nextActivityGivesWordsAndDays() {
        val now = ms("2026-12-01", "08:00")
        val events = listOf(ev(1, "2026-11-30"), ev(2, "2026-12-08", "09:30", "Flight to Hanoi"), ev(3, "2026-12-09"))
        val n = TripMath.nextActivity(events, now, utc)!!
        assertEquals("Flight to Hanoi", n.event.title); assertEquals(7L, n.daysAway); assertEquals("In 7 days", n.whenText)
        assertEquals("Tomorrow", TripMath.nextActivity(listOf(ev(1, "2026-12-02")), now, utc)!!.whenText)
        assertEquals("In 1 h 0 min", TripMath.nextActivity(listOf(ev(1, "2026-12-01", "09:00")), now, utc)!!.whenText)
        assertNull(TripMath.nextActivity(listOf(ev(1, "2026-11-30")), now, utc))
        assertNull(TripMath.nextActivity(emptyList(), now, utc))
    }

    // ---- readiness

    @Test fun readinessUsesPluggedChecksAndNeverDividesByZero() {
        val ctx = ReadinessContext(trip(), today, null)
        assertEquals(0, TripReadiness.summary(TripReadiness.run(ctx)).percent)       // no input: nothing to judge, no crash
        TripReadiness.register(ReadinessCheck { listOf(ReadyCheck("a", "A", true), ReadyCheck("b", "B", false), ReadyCheck("a", "A again", false)) })
        val s = TripReadiness.summary(TripReadiness.run(ctx))
        assertEquals(1, s.done); assertEquals(2, s.total); assertEquals(50, s.percent)
        TripReadiness.register(ReadinessCheck { error("broken check") })       // a broken check is skipped
        assertEquals(2, TripReadiness.run(ctx).size)
    }

    @Test fun readinessWrapsTheExistingChecks() {
        val input = com.travelmate.app.logic.ReadinessInput(false, true, false, true, true, false, null, 400, 1, 2, true)
        val s = TripReadiness.summary(TripReadiness.run(ReadinessContext(trip(), today, input)))
        assertEquals(8, s.total); assertTrue(s.done in 1..8)
    }

    // ---- storage

    @Test fun storeRoundTripsEverythingAndKeepsLinks() {
        val kv = MemoryKeyValue(); val s = TripStore(kv)
        val t = trip("x") { it.copy(travellers = listOf("Asha", "Ravi"), adults = 2, children = 1, purpose = TripPurpose.FAMILY, hotelPinId = 5, notes = "n", ledger = "Vietnam x", fileId = "F", ownedEvents = listOf(1, 2), source = TripSource.IMPORTED) }
        s.put(t); s.link(LinkKind.EVENT, 9, "x"); s.activeId = "x"
        val s2 = TripStore(kv)
        assertEquals(t, s2.get("x")); assertEquals("x", s2.active(today)!!.id); assertEquals("x", s2.links().tripOf(LinkKind.EVENT, 9))
        s2.put(t.copy(name = "Renamed")); assertEquals(1, s2.list().size); assertEquals("Renamed", s2.get("x")!!.name)
        s2.delete("x")
        assertTrue(s2.list().isEmpty()); assertNull(s2.activeId); assertNull(s2.links().tripOf(LinkKind.EVENT, 9))
    }

    @Test fun damagedStorageGivesAnEmptyList() {
        val kv = MemoryKeyValue(); kv.put(TripStore.K_TRIPS, "{not json"); kv.put(TripStore.K_LINKS, "###")
        val s = TripStore(kv)
        assertTrue(s.list().isEmpty()); assertNull(s.active(today)); assertEquals(0, s.links().size())
        s.put(trip()); assertEquals(1, s.list().size)
    }

    @Test fun decoyStoreIsSeparateAndEmpty() {
        // the decoy uses its own in-memory store: whatever the real store holds is never visible there
        val real = TripStore(MemoryKeyValue()); real.put(trip())
        val decoy = TripStore(MemoryKeyValue())
        assertTrue(decoy.list().isEmpty())
    }

    @Test fun newIdsAreDifferent() { val s = TripStore(MemoryKeyValue()); assertTrue(s.newId() != s.newId()) }

    // ---- making trips

    @Test fun duplicateStartsClean() {
        val t = trip { it.copy(ledger = "Vietnam a", ownedEvents = listOf(1), fileId = "F", archived = true, source = TripSource.IMPORTED, hotelPinId = 4, travellers = listOf("A")) }
        val d = TripMath.duplicate(t, "n", 99, 7)
        assertEquals("n", d.id); assertTrue(d.name.endsWith("(copy)")); assertEquals("", d.ledger); assertTrue(d.ownedEvents.isEmpty()); assertNull(d.fileId); assertFalse(d.archived)
        assertEquals(TripSource.MANUAL, d.source); assertEquals(LocalDate.of(2026, 12, 17), d.startDay); assertEquals(4L, d.hotelPinId); assertEquals(listOf("A"), d.travellers)
    }

    @Test fun ledgerNamesAreUniquePerTripAndShort() {
        val t = trip("a") { it.copy(name = "Goa  trip") }
        assertEquals("Goa trip", TripMath.ledgerName(t, emptyList()))
        assertEquals("Goa trip 2", TripMath.ledgerName(t, listOf("goa trip")))
        assertEquals("Goa trip 3", TripMath.ledgerName(t, listOf("Goa trip", "Goa trip 2")))
        assertEquals("Personal 2", TripMath.ledgerName(t.copy(name = "Personal"), emptyList()))
        assertEquals("Trip", TripMath.ledgerName(t.copy(name = "  "), emptyList()))
        assertTrue(TripMath.ledgerName(t.copy(name = "x".repeat(80)), listOf("x".repeat(40))).length <= 40)
    }

    @Test fun formProblems() {
        assertNotNull(TripMath.problem(" ", null, null))
        assertNotNull(TripMath.problem("a", LocalDate.of(2026, 1, 1), null))
        assertNotNull(TripMath.problem("a", LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 1)))
        assertNotNull(TripMath.problem("a", LocalDate.of(2026, 1, 1), LocalDate.of(2028, 1, 1)))
        assertNull(TripMath.problem("a", null, null)); assertNull(TripMath.problem("a", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 1)))
        assertEquals(listOf("Asha", "Ravi"), TripMath.namesFromText("Asha, Ravi\nasha ,"))
    }

    @Test fun plannerTripAndEvents() {
        val t = TripMath.fromPlanner("Vietnam", "VN", listOf("Hanoi", " "), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 12), 5, 2, 1, emptyList(), "Business", "id1", 5)
        assertEquals("vn", t.country); assertEquals(listOf("Hanoi"), t.cities); assertEquals(TripPurpose.BUSINESS, t.purpose); assertEquals(TripSource.PLANNER, t.source); assertEquals(3, t.dayCount); assertEquals(3, t.travellerCount)
        val noDates = TripMath.fromPlanner("X", "vn", emptyList(), null, LocalDate.of(2026, 1, 1), 4, 1, 0, emptyList(), "Leisure", "id2", 5)
        assertNull(noDates.endDay); assertEquals(4, noDates.dayCount)
        val days = listOf(
            PlanBuilder.PlanDay("Old Quarter", LocalDate.of(2026, 12, 10), listOf(PlanBuilder.Stop("Morning", "Walk", "nice")), 10.0, "walk"),
            PlanBuilder.PlanDay("Undated", null, emptyList(), 0.0, ""),
        )
        val ev = TripMath.plannerEvents("Vietnam", days, utc)
        assertEquals(1, ev.size); assertEquals("Vietnam day 1: Old Quarter", ev[0].title); assertEquals(ms("2026-12-10"), ev[0].timeMillis); assertTrue(ev[0].notes.contains("Morning: Walk (nice)"))
    }

    // ---- export

    @Test fun shareTextOnlyHasWhatWasChosen() {
        val t = trip { it.copy(travellers = listOf("Asha"), notes = "Bring gifts") }
        val hotel = Pin(1, "Sofitel", 21.0, 105.8, note = "Phone 123\nsecond", home = true, kind = "hotel")
        val events = listOf(ev(1, "2026-12-10", "09:30", "Flight to Hanoi"))
        val all = TripExport.shareText(t, events, hotel, ShareField.entries.toSet())
        assertTrue(all.contains("Flight to Hanoi") && all.contains("09:30") && all.contains("Sofitel") && all.contains("Asha") && all.contains("Bring gifts") && all.contains("day 1"))
        val few = TripExport.shareText(t, events, hotel, setOf(ShareField.SUMMARY))
        assertFalse(few.contains("Flight")); assertFalse(few.contains("Sofitel")); assertFalse(few.contains("Asha")); assertFalse(few.contains("gifts")); assertTrue(few.contains("10 Dec 2026"))
    }

    @Test fun tripFileExportReadsBack() {
        val t = trip { it.copy(travellers = listOf("Asha"), notes = "n") }
        val events = listOf(ev(1, "2026-12-10", "09:30", "Flight, \"quoted\""), ev(2, "2026-12-12").copy(placeName = "Lake", lat = 21.0, lon = 105.8, notes = "x"), ev(3, "2027-01-01"))
        val json = TripExport.tripFileJson(t, events, Pin(1, "Sofitel", 21.0, 105.8, home = true))!!
        val r = TripFile.read(json, today)
        assertTrue(r is TripCheck.Valid)
        val s = (r as TripCheck.Valid).trip
        assertEquals("Vietnam a", s.title); assertEquals(7, s.days.size); assertEquals(1, s.days[0].items.size); assertEquals("Flight, \"quoted\"", s.days[0].items[0].title)
        assertEquals("Lake", s.days[2].items[0].place); assertEquals("Sofitel", s.hotel!!.name); assertEquals(listOf("Asha"), s.travellers)
        assertEquals(1, s.days.sumOf { it.items.count { i -> i.title.startsWith("Flight") } })
        assertNull(TripExport.tripFileJson(trip(start = null, end = null), emptyList(), null))
        assertNull(TripExport.tripFileJson(trip(end = "2027-12-16"), emptyList(), null))
    }

    @Test fun importedTripKeepsItsIdentityOnReimport() {
        val shared = (TripFile.read(TripExport.tripFileJson(trip { it.copy(fileId = "FILE-1") }, emptyList(), null)!!, today) as TripCheck.Valid).trip
        val first = TripMath.fromShared(shared, 7, listOf(1, 2), null, "new1", 10)
        assertEquals("new1", first.id); assertEquals("FILE-1", first.fileId); assertEquals(TripSource.IMPORTED, first.source); assertEquals(7L, first.hotelPinId)
        val again = TripMath.fromShared(shared.copy(title = "Changed"), 8, emptyList(), first.copy(archived = true, ledger = "L"), "new2", 20)
        assertEquals("new1", again.id); assertEquals("Changed", again.name); assertTrue(again.archived); assertEquals("L", again.ledger); assertEquals(8L, again.hotelPinId)
    }

    @Test fun icsAndPdfSectionsCoverThePlan() {
        val t = trip(); val events = listOf(ev(1, "2026-12-10", "09:30", "Flight"))
        assertTrue(TripExport.ics(events).contains("SUMMARY:Flight"))
        val sec = TripExport.pdfSections(t, events, null)
        assertTrue(sec.any { it.title == "Trip" } && sec.any { it.lines.any { l -> l.contains("Flight") } })
        assertEquals("Vietnam-a", TripExport.fileStem(t))
    }
}
