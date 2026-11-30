package com.travelmate.app

import com.travelmate.app.logic.CountryGuide
import com.travelmate.app.logic.PlanBuilder
import com.travelmate.app.logic.TripPlanner
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CountryGuideAndPlanBuilderTest {
    private fun ids(iso: String) = CountryGuide.sections(iso, "XXX").map { it.id }

    @Test fun everyCountryHasGlanceCustomsPhrasesContactsVisa() {
        CountryGuide.countries().forEach { c ->
            val i = ids(c)
            listOf(CountryGuide.Id.GLANCE, CountryGuide.Id.CUSTOMS, CountryGuide.Id.PHRASES, CountryGuide.Id.CONTACTS, CountryGuide.Id.VISA).forEach { assertTrue("$c $it", it in i) }
        }
    }

    @Test fun sectionsWithoutVerifiedDataAreHidden() {
        // Brazil has essentials and emergency numbers but no written tips: no scams, food or transport rows
        val br = ids("br")
        assertFalse(CountryGuide.Id.SCAMS in br); assertFalse(CountryGuide.Id.FOOD in br); assertFalse(CountryGuide.Id.TRANSPORT in br)
        assertTrue(CountryGuide.Id.SAFETY in br)
        // Japan has all of them
        val jp = ids("jp")
        assertTrue(CountryGuide.Id.SCAMS in jp && CountryGuide.Id.FOOD in jp && CountryGuide.Id.TRANSPORT in jp)
        // Italy: only transport was verified
        assertTrue(CountryGuide.Id.TRANSPORT in ids("it")); assertFalse(CountryGuide.Id.FOOD in ids("it"))
    }

    @Test fun visaNeverInventsRules() {
        CountryGuide.countries().forEach { c ->
            val v = CountryGuide.sections(c, null).first { it.id == CountryGuide.Id.VISA }
            assertTrue(v.lines.single().contains("embassy"))
        }
    }

    @Test fun unknownCountryHasNoGuide() { assertTrue(CountryGuide.sections("zz", null).isEmpty()); assertTrue(CountryGuide.sections(null, null).isEmpty()) }

    @Test fun everyWrittenTipHasASource() {
        CountryGuide.countries().forEach { c -> CountryGuide.sections(c, null).forEach { s -> if (s.id in setOf(CountryGuide.Id.TRANSPORT, CountryGuide.Id.FOOD, CountryGuide.Id.SCAMS)) assertNotNull("$c ${s.id}", s.source) } }
    }

    @Test fun timeZoneOnlyForSingleZoneCountries() {
        val now = Instant.parse("2026-12-01T00:00:00Z")
        assertEquals("UTC+5:30 (Kolkata)", CountryGuide.timeZoneText("in", now))
        assertEquals("UTC+9 (Tokyo)", CountryGuide.timeZoneText("jp", now))
        assertNull(CountryGuide.timeZoneText("us", now)); assertNull(CountryGuide.timeZoneText("au", now))
    }

    // ---- planner
    private val base = PlanBuilder.Prefs("vn", days = 4)

    @Test fun datesSetTheNumberOfDays() {
        val p = base.copy(start = LocalDate.of(2027, 3, 1), end = LocalDate.of(2027, 3, 6))
        assertEquals(6, p.tripDays)
        val b = PlanBuilder.build(p)!!
        assertEquals(6, b.days.size); assertEquals(LocalDate.of(2027, 3, 3), b.days[2].date)
        assertEquals(TripPlanner.MAX_DAYS, base.copy(start = LocalDate.of(2027, 1, 1), end = LocalDate.of(2027, 6, 1)).tripDays)
        assertEquals(4, base.copy(start = LocalDate.of(2027, 3, 6), end = LocalDate.of(2027, 3, 1)).tripDays)
    }

    @Test fun paceChangesStopsPerDay() {
        assertEquals(2, PlanBuilder.build(base.copy(pace = PlanBuilder.Pace.RELAXED))!!.days[0].stops.size)
        assertEquals(3, PlanBuilder.build(base.copy(pace = PlanBuilder.Pace.BALANCED))!!.days[0].stops.size)
        assertEquals(4, PlanBuilder.build(base.copy(pace = PlanBuilder.Pace.PACKED))!!.days[0].stops.size)
    }

    @Test fun interestsOrderTheExtrasButNeverInvent() {
        val things = TripPlanner.thingsToDo("vn").map { it.name }.toSet()
        val b = PlanBuilder.build(base.copy(pace = PlanBuilder.Pace.PACKED, interests = setOf(PlanBuilder.Interest.FOOD)))!!
        val firstExtra = b.days[0].stops.last().text
        assertTrue(firstExtra.contains("Pho and banh mi"))
        b.days.forEach { d -> assertTrue(things.any { d.stops.last().text.contains(it) }) }
    }

    @Test fun costsAreTheBundledEstimatesWhateverThePreferences() {
        val plain = PlanBuilder.estimate(PlanBuilder.build(base)!!)!!
        val fancy = PlanBuilder.estimate(PlanBuilder.build(base.copy(stay = "Luxury", pace = PlanBuilder.Pace.PACKED))!!)!!
        assertEquals(plain.totalUsd, fancy.totalUsd, 0.001)
        assertEquals(TripPlanner.totalEstimate(TripPlanner.forCountry("vn", 4)!!, 1).totalUsd, plain.totalUsd, 0.001)
        assertEquals(TripPlanner.totalEstimate(TripPlanner.forCountry("vn", 4)!!, 3).totalUsd, PlanBuilder.estimate(PlanBuilder.build(base.copy(adults = 2, children = 1))!!)!!.totalUsd, 0.001)
    }

    @Test fun budgetCheck() {
        assertNull(PlanBuilder.budgetCheck(500.0, base))
        assertTrue(PlanBuilder.budgetCheck(500.0, base.copy(budgetUsd = 600.0))!!.contains("within"))
        assertTrue(PlanBuilder.budgetCheck(500.0, base.copy(budgetUsd = 400.0))!!.contains("above"))
        assertTrue(PlanBuilder.budgetCheck(500.0, base.copy(budgetUsd = 300.0, budgetPerPerson = true, adults = 2))!!.contains("within"))
    }

    @Test fun foodNotes() {
        assertTrue(PlanBuilder.foodNotes(base).isEmpty())
        val n = PlanBuilder.foodNotes(base.copy(food = setOf(PlanBuilder.Food.VEG, PlanBuilder.Food.JAIN, PlanBuilder.Food.LOCAL)))
        assertEquals(3, n.size); assertTrue(n.last().contains("Pho and banh mi"))
    }

    @Test fun editing() {
        val d = PlanBuilder.build(base)!!.days[0]
        val removed = PlanBuilder.removeStop(d, 1)
        assertEquals(2, removed.stops.size); assertEquals(d.stops[2].text, removed.stops[1].text)
        assertEquals(d.stops[1].text, PlanBuilder.moveStop(d, 1, -1).stops[0].text)
        assertEquals(d, PlanBuilder.moveStop(d, 0, -1)); assertEquals(d, PlanBuilder.removeStop(d, 9))
        assertEquals("book ahead", PlanBuilder.setNote(d, 0, " book ahead ").stops[0].note)
        val added = PlanBuilder.addStop(d, "Visit my friend")
        assertTrue(added.stops.last().own); assertEquals(d, PlanBuilder.addStop(d, "  "))
    }

    @Test fun savedTextFollowsEditsAndIsLabelledEstimate() {
        val b = PlanBuilder.build(base.copy(cities = listOf("Hanoi", "Saigon")))!!
        val days = b.days.toMutableList().also { it[0] = PlanBuilder.setNote(PlanBuilder.removeStop(it[0], 0), 0, "my note") }
        val t = PlanBuilder.text(b, days, "Vietnam") { "$" + it.toInt() }
        assertTrue(t.contains("Hanoi, Saigon")); assertTrue(t.contains("my note")); assertTrue(t.contains("ESTIMATED total")); assertTrue(t.contains("by public transport"))
        assertFalse(t.contains(b.days[0].stops[0].text))
    }

    @Test fun unknownCountryHasNoPlanAndOldApiUnchanged() {
        assertNull(PlanBuilder.build(PlanBuilder.Prefs("zz")))
        assertEquals(5, TripPlanner.forCountry("vn", 5)!!.days.size)
    }
}
