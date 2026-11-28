package com.travelmate.app

import com.travelmate.app.data.DocumentItem
import com.travelmate.app.data.EmergencyContact
import com.travelmate.app.data.Event
import com.travelmate.app.logic.EmergencyNumber
import com.travelmate.app.logic.TripSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class TripSheetTest {
    private val h = 3_600_000L
    private val now = 1_795_685_400_000L          // 2026-11-26 09:30 UTC

    private fun build(hotel: TripSheet.Hotel = TripSheet.Hotel("Hotel Rex", "141 Nguyen Hue", "+84 28 1"), events: List<Event> = emptyList(), docs: List<DocumentItem> = emptyList(), contacts: List<EmergencyContact> = emptyList()) =
        TripSheet.sections("Vietnam", hotel, events, docs, contacts, listOf(EmergencyNumber("Police", "113")), now, ZoneOffset.UTC, 3)

    @Test fun hotelAndEmergencyAndNotesAlwaysThere() {
        val s = build()
        assertEquals(listOf("Where I am staying", "Emergency numbers (Vietnam)", "Notes"), s.map { it.title })
        assertEquals(listOf("Hotel Rex", "141 Nguyen Hue", "Phone: +84 28 1"), s[0].lines); assertEquals(listOf("Police: 113"), s[1].lines); assertEquals(3, s[2].lines.size)
        assertEquals(listOf("Emergency numbers (Vietnam)", "Notes"), build(hotel = TripSheet.Hotel("", "", "")).map { it.title })
    }

    @Test fun plansAreGroupedByDayAndPastOnesDropped() {
        val e = listOf(Event(1, "Meeting: Lee", now + h, "bring samples"), Event(2, "Lunch", now + 2 * h), Event(3, "Old", now - 5 * h), Event(4, "Flight", now + 30 * h))
        val plans = build(events = e).first { it.title == "My plans" }.lines
        assertEquals(listOf("Thu 26 Nov", "  10:30  Meeting: Lee (bring samples)", "  11:30  Lunch", "Fri 27 Nov", "  15:30  Flight"), plans)
    }

    @Test fun documentNumbersAreNeverPrinted() {
        val d = DocumentItem(1, "Passport", "India passport", "J1234567", "Me", 20_000, "", "")
        val s = build(docs = listOf(d)).joinToString { it.lines.joinToString() }
        assertFalse(s.contains("J1234567")); assertTrue(s.contains("India passport")); assertTrue(s.contains("expires 2024-10-04")); assertTrue(s.contains("EXPIRED"))
    }

    @Test fun contactsListed() {
        val s = build(contacts = listOf(EmergencyContact(1, "Asha", "+91 1", "Sister"))).first { it.title == "My emergency contacts" }
        assertEquals(listOf("Asha: +91 1 (Sister)"), s.lines)
    }

    @Test fun wrapBreaksAtSpacesAndCutsLongWords() {
        assertEquals(listOf("aaa bbb", "ccc"), TripSheet.wrap("aaa bbb ccc", 7))
        assertEquals(listOf("abcd", "efgh", "ij"), TripSheet.wrap("abcdefghij", 4))
        assertEquals(listOf("one", "two"), TripSheet.wrap("one\ntwo", 10)); assertEquals(listOf(""), TripSheet.wrap("", 10))
        assertTrue(TripSheet.wrap("word ".repeat(100), 30).all { it.length <= 30 })
    }
}
