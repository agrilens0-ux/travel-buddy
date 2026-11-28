package com.travelmate.app

import com.travelmate.app.logic.PhrasebookData
import com.travelmate.app.logic.Prices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PricesAndPhrasesTest {
    // ---------------- prices ----------------
    @Test fun vietnameseMenuPrices() {
        assertEquals(listOf(65000.0), Prices.extract("Phở bò   65.000đ"))
        assertEquals(listOf(35000.0, 45000.0), Prices.extract("Cà phê 35,000 / Trà 45.000"))
    }

    @Test fun decimalPricesAreKept() {
        assertEquals(listOf(12.5), Prices.extract("Pasta 12,50 EUR"))
        assertEquals(listOf(1250.5), Prices.extract("Rs. 1,250.50"))
    }

    @Test fun timesPercentagesAndListNumbersAreNotPrices() {
        assertTrue(Prices.extract("Open 12:30 to 22:00").isEmpty())
        assertTrue(Prices.extract("10% service charge").isEmpty())
        assertTrue(Prices.extract("1. Noodles  2. Rice").isEmpty())
        assertEquals(listOf(8500.0), Prices.extract("2 x Tea 8500"))
    }

    @Test fun phoneNumbersAreNotPrices() = assertTrue(Prices.extract("Call 0901234567 or 84901234567").isEmpty())

    @Test fun noTextNoPrices() { assertTrue(Prices.extract("").isEmpty()); assertTrue(Prices.extract("Hello").isEmpty()) }

    @Test fun conversionNeedsRatesAndDifferentCurrencies() {
        val rates = mapOf("USD" to 1.0, "VND" to 25000.0)
        val c = Prices.convertAll("Phở 50.000", "VND", "USD", rates)
        assertEquals(1, c.size); assertEquals(50000.0, c[0].original, 0.001); assertEquals(2.0, c[0].inHome, 0.001)
        assertTrue(Prices.convertAll("Phở 50.000", "VND", "VND", rates).isEmpty())
        assertTrue(Prices.convertAll("Phở 50.000", "VND", "USD", emptyMap()).isEmpty())
        assertTrue(Prices.convertAll("Phở 50.000", null, "USD", rates).isEmpty())
    }

    // ---------------- phrases ----------------
    @Test fun healthSetExists() {
        assertTrue("Health" in PhrasebookData.categories)
        assertEquals(10, PhrasebookData.categories["Health"]!!.size)
    }

    @Test fun ownPhrasesRoundTrip() {
        val (list, err) = PhrasebookData.addOwn(emptyList(), "  Please   take me to Hotel Sunrise ")
        assertNull(err); assertEquals(listOf("Please take me to Hotel Sunrise"), list)
        assertEquals(list, PhrasebookData.parseOwn(PhrasebookData.encodeOwn(list)))
    }

    @Test fun ownPhrasesAreChecked() {
        assertNotNull(PhrasebookData.addOwn(emptyList(), " ").second)
        assertNotNull(PhrasebookData.addOwn(emptyList(), "x".repeat(PhrasebookData.MAX_LEN + 1)).second)
        assertNotNull("a built-in phrase is a duplicate", PhrasebookData.addOwn(emptyList(), "thank you").second)
        val one = PhrasebookData.addOwn(emptyList(), "Meet me at the lobby").first
        assertNotNull(PhrasebookData.addOwn(one, "meet me at the LOBBY").second)
        val full = (1..PhrasebookData.MAX_OWN).map { "phrase $it" }
        assertNotNull(PhrasebookData.addOwn(full, "one more").second)
    }

    @Test fun quickPhrasesPutYoursFirst() {
        val q = PhrasebookData.quick(listOf("Take me to Hotel Sunrise"), setOf("I am vegetarian"))
        assertEquals("Take me to Hotel Sunrise", q[0]); assertEquals("I am vegetarian", q[1])
        assertEquals(q.size, q.distinct().size); assertTrue(q.size <= 12)
        assertTrue(PhrasebookData.quick(emptyList(), emptySet()).contains("I need help"))
    }
}
