package com.travelmate.app

import com.travelmate.app.logic.PlanText
import com.travelmate.app.logic.PlannerFile
import com.travelmate.app.logic.PlannerStore
import com.travelmate.app.logic.SavedPlan
import com.travelmate.app.logic.TripPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripPlannerTest {
    @Test fun atLeastFifteenCountriesAndValidCodes() {
        val c = TripPlanner.countries()
        assertTrue(c.size >= 15); assertEquals(c.size, c.toSet().size)
        c.forEach { assertTrue(it, Regex("[a-z]{2}").matches(it)) }
    }

    @Test fun everyPlanIsSane() {
        TripPlanner.all().forEach { p ->
            assertTrue(p.country, p.days.size >= 3)
            assertTrue(p.source.contains("estimates")); assertTrue(p.lastChecked.isNotBlank())
            p.days.forEach { d ->
                assertTrue(d.title.isNotBlank() && d.morning.isNotBlank() && d.afternoon.isNotBlank() && d.evening.isNotBlank())
                listOf(d.cost.stay, d.cost.food, d.cost.transport, d.cost.activities).forEach { assertTrue(it >= 0.0) }
            }
            assertTrue(p.tips.isNotEmpty())
            val th = TripPlanner.thingsToDo(p.country)
            assertTrue(p.country, th.size >= 3); th.forEach { assertTrue(it.costUsd >= 0.0) }
        }
    }

    @Test fun trimAndExtend() {
        assertEquals(3, TripPlanner.forCountry("vn", 3)!!.days.size)
        assertEquals(7, TripPlanner.forCountry("VN", 7)!!.days.size)
        assertEquals(10, TripPlanner.forCountry("sg", 10)!!.days.size)
        assertEquals(1, TripPlanner.forCountry("jp", 0)!!.days.size)
        assertEquals(TripPlanner.MAX_DAYS, TripPlanner.forCountry("jp", 99)!!.days.size)
        assertNull(TripPlanner.forCountry("zz", 3)); assertFalse(TripPlanner.has("zz")); assertTrue(TripPlanner.has("FR"))
        val ext = TripPlanner.forCountry("sg", 8)!!
        assertTrue(ext.days.last().title.contains("free day"))
        assertTrue(ext.days.last().cost.total > 0.0)
    }

    @Test fun totals() {
        val p = TripPlanner.forCountry("th", 4)!!
        val one = TripPlanner.totalEstimate(p, 1)
        assertEquals(p.days.sumOf { it.cost.total }, one.totalUsd, 0.001)
        assertEquals(one.totalUsd / 4, one.perDayUsd, 0.001)
        val two = TripPlanner.totalEstimate(p, 2)
        assertTrue(two.totalUsd > one.totalUsd && two.totalUsd < one.totalUsd * 2)   // shared rooms
        assertEquals(1, TripPlanner.totalEstimate(p, 0).travellers)
    }

    @Test fun conversion() {
        val rates = mapOf("USD" to 1.0, "VND" to 25000.0, "EUR" to 0.9)
        assertEquals(25000.0, TripPlanner.convert(1.0, "VND", rates)!!, 0.001)
        assertEquals(10.0, TripPlanner.convert(10.0, "USD", emptyMap())!!, 0.0001)
        assertNull(TripPlanner.convert(1.0, "XYZ", rates))
        assertEquals(0.9, TripPlanner.convert(1.0, "EUR", mapOf("EUR" to 0.9))!!, 0.0001)
    }

    @Test fun aiRequestIsGenericOnly() {
        val s = TripPlanner.aiRequest("fr", "France", 5, 2, "Food", "Low")
        assertTrue(s.contains("France") && s.contains("5-day") && s.contains("Low"))
    }

    @Test fun planTextHasEverything() {
        val p = TripPlanner.forCountry("fr", 3)!!
        val t = PlanText.render(p, 2) { "$" + it.toInt() }
        assertTrue(t.contains("Day 3") && t.contains("Estimated total for 2") && t.contains("estimates"))
    }

    private fun sp(id: Long, text: String = "x") = SavedPlan(id, "fr", "France 3 days", 3, 2, false, text, 1000L)

    @Test fun storeRoundTripAndLimits() {
        val list = PlannerStore.add(PlannerStore.add(emptyList(), sp(0, "a \"quoted\"\nline")), sp(0, "b"))
        assertEquals(2, list.size); assertEquals(2, list.map { it.id }.toSet().size)
        assertEquals("b", list[0].text)
        assertEquals(list, PlannerStore.decode(PlannerStore.encode(list)))
        assertEquals(1, PlannerStore.delete(list, list[0].id).size)
        var big = emptyList<SavedPlan>(); repeat(60) { big = PlannerStore.add(big, sp(0)) }
        assertEquals(PlannerStore.MAX, big.size)
    }

    @Test fun storeSurvivesGarbage() {
        assertTrue(PlannerStore.decode(null).isEmpty()); assertTrue(PlannerStore.decode("not json").isEmpty())
        assertEquals(1, PlannerStore.decode("""[{"bad":1},{"id":1,"c":"fr","t":"t","d":3,"n":1,"x":"x"}]""").size)
    }

    @Test fun fileRoundTrip() {
        val f = java.io.File.createTempFile("planner", ".json"); f.delete()
        val pf = PlannerFile(f)
        assertTrue(pf.load().isEmpty())
        val l = PlannerStore.add(emptyList(), sp(0).copy(ai = true))
        pf.save(l); assertEquals(l, pf.load()); f.delete()
    }
}
