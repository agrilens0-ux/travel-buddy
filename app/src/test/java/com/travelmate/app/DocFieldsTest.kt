package com.travelmate.app

import com.travelmate.app.data.DocumentItem
import com.travelmate.app.logic.DocFields
import com.travelmate.app.logic.LinkKind
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripLinks
import com.travelmate.app.security.DocLock
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocFieldsTest {
    private fun doc(id: Long, type: String = "Passport", title: String = "T", number: String = "", holder: String = "", expiry: LocalDate? = null, notes: String = "", deleted: Long? = null) =
        DocumentItem(id, type, title, number, holder, expiry?.toEpochDay(), notes, "", deleted)

    @Test fun maskShowsLastFourOnly() {
        assertEquals("•••• 5678", DocFields.mask("A12345678"))
        assertEquals("••••", DocFields.mask("1234"))
        assertEquals("••••", DocFields.mask("12"))
        assertEquals("", DocFields.mask("  "))
        assertFalse(DocFields.mask("X9876543").contains("987"))
    }

    @Test fun fieldsRoundTripAndOldNotesStayNotes() {
        val s = DocFields.encode(mapOf("airline" to "Air India", "blank" to " ", "flight" to "AI 302"), "window seat\nsecond line")
        val p = DocFields.decode(s)
        assertEquals(mapOf("airline" to "Air India", "flight" to "AI 302"), p.fields)
        assertEquals("window seat\nsecond line", p.notes)
        assertEquals("just notes", DocFields.encode(emptyMap(), "just notes"))
        val old = DocFields.decode("plain old note {\"a\":1}")
        assertTrue(old.fields.isEmpty()); assertEquals("plain old note {\"a\":1}", old.notes)
        assertEquals("", DocFields.decode(DocFields.encode(mapOf("a" to "b"), "")).notes)
    }

    @Test fun typesAndNormalising() {
        assertEquals(8, DocFields.TYPES.size)
        assertEquals("Hotel booking", DocFields.normalType("Hotel"))
        assertEquals("Other", DocFields.normalType("Ferry"))
        assertEquals("Other", DocFields.normalType(null))
        assertEquals("Flight ticket", DocFields.label("Ticket"))
        assertTrue(DocFields.defaultEveryTrip("Passport")); assertTrue(DocFields.defaultEveryTrip("ID card")); assertTrue(DocFields.defaultEveryTrip("Visa"))
        assertFalse(DocFields.defaultEveryTrip("Ticket")); assertFalse(DocFields.defaultEveryTrip("Hotel booking"))
    }

    @Test fun validation() {
        assertTrue(DocFields.validate("Passport", "India passport", mapOf("issued" to "2019-03-15"), "2029-03-14").isEmpty())
        assertTrue(DocFields.validate("Passport", " ", emptyMap(), "").isNotEmpty())
        assertTrue(DocFields.validate("Passport", "p", emptyMap(), "31/02/2029").isNotEmpty())
        assertTrue(DocFields.validate("Passport", "p", mapOf("issued" to "2030-01-01"), "2029-01-01").isNotEmpty())
        assertTrue(DocFields.validate("Visa", "v", mapOf("stay" to "ninety"), "").isNotEmpty())
        assertTrue(DocFields.validate("Visa", "v", mapOf("stay" to "90", "from" to "2026-12-01"), "2027-03-01").isEmpty())
        assertTrue(DocFields.validate("Ticket", "t", mapOf("depTime" to "25:00"), "").isNotEmpty())
        assertTrue(DocFields.validate("Ticket", "t", mapOf("depTime" to "9:05", "arrTime" to "18:20"), "").isEmpty())
        assertTrue(DocFields.validate("Hotel booking", "h", mapOf("checkIn" to "2026-12-10", "checkOut" to "2026-12-09"), "").isNotEmpty())
        assertTrue(DocFields.validate("Insurance", "i", mapOf("phone" to "abc"), "").isNotEmpty())
        assertTrue(DocFields.validate("Insurance", "i", mapOf("phone" to "+44 20 7946 0000"), "").isEmpty())
    }

    @Test fun passportAgainstTripUsesDatesAndNoUniversalRule() {
        val s = LocalDate.of(2026, 12, 10); val e = LocalDate.of(2026, 12, 16)
        val expired = DocFields.passportVsTrip(LocalDate.of(2026, 12, 14).toEpochDay(), s, e)
        assertEquals(DocFields.Level.EXPIRES_IN_TRIP, expired.level)
        val close = DocFields.passportVsTrip(LocalDate.of(2027, 3, 1).toEpochDay(), s, e)
        assertEquals(DocFields.Level.CHECK, close.level)
        assertTrue(close.text.contains("check the destination's rule"))
        assertTrue(close.text.contains("3-6 months"))
        val fine = DocFields.passportVsTrip(LocalDate.of(2030, 1, 1).toEpochDay(), s, e)
        assertEquals(DocFields.Level.OK, fine.level)
        assertEquals(DocFields.Level.NONE, DocFields.passportVsTrip(LocalDate.of(2030, 1, 1).toEpochDay(), null, null).level)
        assertEquals(DocFields.Level.NONE, DocFields.passportVsTrip(null, s, e).level)
        assertFalse(fine.text.contains("six", true))
    }

    @Test fun tripAlertOnlyForUpcomingTripsAndPassports() {
        val today = LocalDate.of(2026, 12, 1)
        val trip = Trip(id = "t1", name = "Vietnam", startDay = LocalDate.of(2026, 12, 10), endDay = LocalDate.of(2026, 12, 16))
        val soon = doc(1, expiry = LocalDate.of(2027, 2, 1))
        assertNotNull(DocFields.passportTripAlert(soon, trip, today))
        assertNull(DocFields.passportTripAlert(doc(2, expiry = LocalDate.of(2032, 2, 1)), trip, today))
        assertNull(DocFields.passportTripAlert(doc(3, type = "Visa", expiry = LocalDate.of(2027, 2, 1)), trip, today))
        assertNull(DocFields.passportTripAlert(soon, trip.copy(archived = true), today))
        assertNull(DocFields.passportTripAlert(soon, trip, LocalDate.of(2027, 1, 1)))
        assertNull(DocFields.passportTripAlert(soon, trip.copy(startDay = null, endDay = null), today))
    }

    @Test fun searchFindsTitleTravellerTypeFieldsAndLastDigitsOnly() {
        val p = doc(1, title = "India passport", number = "Z1234567", holder = "Asha")
        val t = doc(2, type = "Ticket", title = "Hanoi flight", number = "QWERTY", holder = "Ravi", notes = DocFields.encode(mapOf("airline" to "Vietjet"), "aisle"))
        val all = listOf(p, t)
        assertEquals(listOf(p), DocFields.search(all, "india"))
        assertEquals(listOf(p), DocFields.search(all, "asha"))
        assertEquals(listOf(t), DocFields.search(all, "flight ticket"))
        assertEquals(listOf(t), DocFields.search(all, "vietjet"))
        assertEquals(listOf(t), DocFields.search(all, "aisle"))
        assertEquals(listOf(p), DocFields.search(all, "4567"))
        assertEquals(listOf(p), DocFields.search(all, "45 67"))
        assertTrue(DocFields.search(all, "2345").isEmpty())          // the middle of a number never matches
        assertTrue(DocFields.search(all, "z1234567").isEmpty())      // nor a full number (only what you see masked)
        assertEquals(2, DocFields.search(all, "  ").size)
    }

    @Test fun travellersAndFilters() {
        val trip = Trip(id = "t1", name = "X", travellers = listOf("Asha", "Ravi"))
        val docs = listOf(doc(1, holder = "asha"), doc(2, holder = "Meera"), doc(3, holder = ""))
        assertEquals(listOf("Asha", "Ravi", "Meera"), DocFields.travellerNames(docs, trip))
        assertEquals(listOf("Meera"), DocFields.travellerNames(docs, null).filter { it == "Meera" })
        assertEquals(listOf(1L), DocFields.byTraveller(docs, "Asha").map { it.id })
        assertEquals(3, DocFields.byTraveller(docs, null).size)
    }

    @Test fun perTripFilterUsesLinks() {
        val trip = Trip(id = "t1", name = "A"); val other = Trip(id = "t2", name = "B")
        val every = doc(1); val mine = doc(2, type = "Ticket"); val theirs = doc(3, type = "Ticket"); val gone = doc(4, deleted = 5L)
        val links = TripLinks().with(LinkKind.DOC, 2, "t1").with(LinkKind.DOC, 3, "t2")
        val docs = listOf(every, mine, theirs, gone)
        assertEquals(listOf(1L, 2L), DocFields.forTrip(trip, docs, links).map { it.id })
        assertEquals(listOf(1L, 3L), DocFields.forTrip(other, docs, links).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), DocFields.forTrip(null, docs, links).map { it.id })
        assertTrue(DocFields.isThisTripOnly(mine, links)); assertFalse(DocFields.isThisTripOnly(every, links))
    }

    @Test fun whenTextForTicketAndHotel() {
        assertEquals("2026-12-10 14:35", DocFields.whenText(doc(1, type = "Ticket", notes = DocFields.encode(mapOf("depDate" to "2026-12-10", "depTime" to "14:35"), ""))))
        assertEquals("2026-12-10 to 2026-12-16", DocFields.whenText(doc(2, type = "Hotel booking", notes = DocFields.encode(mapOf("checkIn" to "2026-12-10", "checkOut" to "2026-12-16"), ""))))
        assertEquals("", DocFields.whenText(doc(3)))
    }

    @Test fun lockDecision() {
        val w = DocLock.WALLET_MS
        assertTrue(DocLock.needsAuth(true, true, -1, 1000, w))
        assertFalse(DocLock.needsAuth(false, true, -1, 1000, w))             // switch off
        assertFalse(DocLock.needsAuth(true, false, -1, 1000, w))             // phone cannot authenticate
        assertFalse(DocLock.needsAuth(true, true, 1000, 1000 + w, w))        // still inside the window
        assertTrue(DocLock.needsAuth(true, true, 1000, 1001 + w, w))
        assertTrue(DocLock.REVEAL_MS < DocLock.WALLET_MS)
    }
}
