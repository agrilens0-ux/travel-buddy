package com.travelmate.app

import com.travelmate.app.logic.CountryChoices
import com.travelmate.app.logic.PlanLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripProposalsTest {
    private val names = mapOf("vn" to "Vietnam", "us" to "United States", "gb" to "United Kingdom", "tr" to "Türkiye", "ie" to "Ireland", "jp" to "Japan", "fr" to "France")
    private val all = names.keys.sortedBy { names[it] }
    private val name = { c: String -> names.getValue(c) }

    @Test fun searchFindsByName() {
        val r = CountryChoices.shown(all, name, "viet", emptyList())
        assertEquals(listOf("vn"), r.rest); assertTrue(r.first.isEmpty())
    }

    @Test fun searchIgnoresAccentsAndCase() {
        assertEquals(listOf("tr"), CountryChoices.shown(all, name, "TURKIYE", emptyList()).rest)
    }

    @Test fun searchByCodeAndStartsWithFirst() {
        assertEquals(listOf("jp"), CountryChoices.shown(all, name, "jp", emptyList()).rest)
        val r = CountryChoices.shown(all, name, "an", emptyList()).rest   // France, Ireland, Japan all contain "an"
        assertEquals(listOf("fr", "ie", "jp"), r.sorted())
        assertEquals("ie", CountryChoices.shown(all, name, "ire", emptyList()).rest.first())
    }

    @Test fun nothingTypedPutsRecentThenCommonFirst() {
        val r = CountryChoices.shown(all, name, "", listOf("vn", "ie"))
        assertEquals(listOf("vn", "ie", "us", "gb", "fr", "jp", "tr"), r.first)
        assertTrue(r.rest.none { it in r.first })
        assertEquals(all.size, r.first.size + r.rest.size)
    }

    @Test fun recentListKeepsNewestFirstWithoutRepeats() {
        var l = emptyList<String>()
        listOf("a1", "b2", "c3", "a1", "d4", "e5", "f6").forEach { l = CountryChoices.pushRecent(l, it) }
        assertEquals(listOf("f6", "e5", "d4", "a1", "c3"), l)
        assertEquals(l, CountryChoices.parse(CountryChoices.encode(l)))
        assertTrue(CountryChoices.parse(null).isEmpty())
    }

    @Test fun moreOptionsFoldOpensOnlyWhenSomethingIsSet() {
        val d = listOf(PlanLogic.DEFAULT_LEAD)
        assertFalse(PlanLogic.hasMoreOptions(false, d, "", false, "  ", false))
        assertTrue(PlanLogic.hasMoreOptions(true, d, "", false, "", false))
        assertTrue(PlanLogic.hasMoreOptions(false, emptyList(), "", false, "", false))
        assertTrue(PlanLogic.hasMoreOptions(false, listOf(30), "", false, "", false))
        assertTrue(PlanLogic.hasMoreOptions(false, d, "ABC123", false, "", false))
        assertTrue(PlanLogic.hasMoreOptions(false, d, "", true, "", false))
        assertTrue(PlanLogic.hasMoreOptions(false, d, "", false, "bring cash", false))
        assertTrue(PlanLogic.hasMoreOptions(false, d, "", false, "", true))
    }
}
