package com.travelmate.app

import com.travelmate.app.logic.Essentials
import com.travelmate.app.logic.Intel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelTest {
    @Test fun holidaysAreParsedSortedAndFiltered() {
        val json = """[{"date":"2027-12-25","localName":"Giáng sinh","name":"Christmas Day"},{"date":"2027-01-01","name":"New Year's Day"},{"date":"bad","name":"X"},{"date":"2027-05-01","name":""}]"""
        val h = Intel.parseHolidays(json)
        assertEquals(listOf("2027-01-01", "2027-12-25"), h.map { it.date })
        assertEquals(listOf("2027-12-25"), Intel.upcoming(h, "2027-06-01").map { it.date })
    }

    @Test fun regionalHolidaysAreSkippedAndRepeatsMerged() {
        val json = """[{"date":"2027-03-26","name":"Good Friday","global":false},{"date":"2027-05-08","name":"Truman Day","global":false},
            {"date":"2027-07-04","name":"Independence Day","global":true},{"date":"2027-07-04","name":"Independence Day","global":true}]"""
        assertEquals(listOf("Independence Day"), Intel.parseHolidays(json).map { it.name })
    }

    @Test fun tippingIsOnlyMarkedCheckedForCountriesThatWereChecked() {
        fun tip(c: String) = Intel.bundled(c, emptyList(), null).first { it.title == "Tipping" }
        assertEquals("2026-11-27", tip("jp").lastVerified)
        assertEquals("2026-11-27", tip("IN").lastVerified)               // corrected to match the source
        assertNull("not covered by the source", tip("vn").lastVerified)
        assertNull("the source differs", tip("ca").lastVerified)
        assertTrue(Essentials.tippingChecked.all { Essentials.byCountry.containsKey(it) })
        assertTrue(Essentials.forCountry("in")!!.tipping.contains("5-10%") && !Essentials.forCountry("in")!!.tipping.startsWith("10%"))
    }

    @Test fun brokenJsonGivesNothing() { assertTrue(Intel.parseHolidays("<html>").isEmpty()); assertTrue(Intel.parseHolidays("").isEmpty()) }

    @Test fun bundledRecordsNeverClaimVerification() {
        val r = Intel.bundled("vn", listOf("Vietnamese"), "VND")
        assertTrue(r.isNotEmpty())
        // only what was really cross-checked carries a date; tipping and languages were not checked against anything
        val checked = setOf(Intel.EMERGENCY, Intel.POWER, Intel.TRANSPORT, Intel.CONNECT)
        r.forEach {
            if (it.category in checked) { assertEquals(Intel.CHECKED_ON, it.lastVerified); assertTrue(it.source.contains("Wikipedia")); assertTrue(it.source.contains("not an official")) }
            else assertNull(it.category + " must not claim a verified date", it.lastVerified)
            assertTrue(it.source.isNotBlank()); assertTrue(it.validity.isNotBlank()); assertTrue(!it.live)
        }
        assertTrue(r.any { it.category == Intel.EMERGENCY })
    }

    @Test fun noCountryNoRecords() { assertTrue(Intel.bundled(null, emptyList(), null).isEmpty()) }

    @Test fun sixteenCategoriesListed() = assertEquals(16, Intel.all.distinct().size)
}
