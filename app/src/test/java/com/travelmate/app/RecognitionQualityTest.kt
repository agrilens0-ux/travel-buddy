package com.travelmate.app

import com.travelmate.app.logic.CardParser
import com.travelmate.app.logic.DocParser
import com.travelmate.app.logic.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Realistic text as a phone's text reader returns it: split oddly, noisy, in different layouts and countries. */
class RecognitionQualityTest {
    // ---------- business cards ----------
    @Test fun japaneseStyleCardWithRomanText() {
        val p = CardParser.parse(listOf("Sakura Trading Co., Ltd.", "Hiroshi Tanaka", "General Manager, Overseas Sales", "TEL +81-3-1234-5678", "FAX +81-3-1234-5679", "h.tanaka@sakura-trading.co.jp"))
        assertEquals("Hiroshi Tanaka", p.name); assertEquals("General Manager, Overseas Sales", p.role)
        assertEquals("h.tanaka@sakura-trading.co.jp", p.email); assertTrue(p.phone.contains("1234-5678"))
        assertTrue(p.company.contains("Sakura Trading"))
    }

    @Test fun germanCardWithGmbH() {
        val p = CardParser.parse(listOf("Müller & Söhne GmbH", "Dr. Anna Müller", "Geschäftsführerin / CEO", "Mobil: +49 170 1234567", "anna.mueller@mueller-soehne.de", "www.mueller-soehne.de"))
        assertTrue(p.company.contains("GmbH")); assertEquals("anna.mueller@mueller-soehne.de", p.email)
        assertTrue(p.phone.startsWith("+49"))
        assertTrue("name should be found: '${p.name}'", p.name.contains("Müller"))
    }

    @Test fun cardWithNoiseAndTwoPhones() {
        val p = CardParser.parse(listOf("ACME", "John A. Smith", "Director of Sales", "Office: 020 7946 0958", "Mobile: +44 7700 900123", "john.smith@acme.com", "123 High Street, London EC1A 1BB"))
        assertEquals("john.smith@acme.com", p.email)
        assertTrue("a phone is found", p.phone.isNotEmpty())
        assertEquals("Director of Sales", p.role)
        assertTrue(p.name.contains("Smith"))
    }

    @Test fun emailOnlyCardStillGivesTheEmail() {
        assertEquals("a@b.co", CardParser.parse(listOf("a@b.co")).email)
    }

    // ---------- receipts ----------
    @Test fun vietnameseReceiptDotThousands() {
        val r = ReceiptParser.parse(listOf("QUÁN PHỞ 24", "Phở bò      65.000", "Cà phê      35.000", "Tổng cộng      100.000 VND"))
        assertEquals("100000", r.total?.replace(",", "")?.replace(".00", ""))
        assertEquals("VND", r.currency)
    }

    @Test fun europeanReceiptCommaDecimal() {
        val r = ReceiptParser.parse(listOf("Ristorante Da Mario", "Pasta  12,50", "Vino  18,00", "Totale  EUR 30,50"))
        assertEquals("30.50", r.total); assertEquals("EUR", r.currency)
    }

    @Test fun usReceiptSubtotalTaxTotal() {
        val r = ReceiptParser.parse(listOf("DINER 51", "Burger 11.00", "Fries 4.00", "Subtotal 15.00", "Tax 1.20", "Total $16.20", "Tip ____"))
        assertEquals("16.20", r.total); assertEquals("USD", r.currency)
    }

    @Test fun receiptWithoutTotalGivesNothingInsteadOfAGuess() {
        val r = ReceiptParser.parse(listOf("Thank you for visiting", "See you again"))
        assertEquals(null, r.total)
    }

    @Test fun garbledJunkNeverCrashes() {
        ReceiptParser.parse(listOf("", "   ", "@@@@", "1", "99999999999999999999 total")); CardParser.parse(listOf("", "@@", "1234567890123456789012345")); DocParser.parse(listOf("", "\u0000"))
    }

    // ---------- bookings ----------
    @Test fun hotelBookingConfirmation() {
        val r = DocParser.parse(listOf("Hotel Sunrise Hanoi", "Booking confirmation", "Confirmation number: AB12CD34", "Check-in: 12 Mar 2027", "Check-out: 15 Mar 2027", "3 nights, 1 room"))
        assertEquals("Hotel", r.type); assertEquals("AB12CD34", r.reference); assertEquals("2027-03-15", r.dateIso)
    }

    @Test fun flightEticket() {
        val r = DocParser.parse(listOf("E-TICKET", "Flight VN 301", "Departure: 2027-04-02 08:15", "Booking reference: K7PQ9X", "Seat 14A"))
        assertEquals("Ticket", r.type); assertEquals("K7PQ9X", r.reference); assertEquals("2027-04-02", r.dateIso)
    }
}
