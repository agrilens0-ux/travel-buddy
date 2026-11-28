package com.travelmate.app

import com.travelmate.app.ai.Budget
import com.travelmate.app.ai.PlanTime
import com.travelmate.app.ai.Pricing
import com.travelmate.app.ai.Scrubber
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiLogicTest {
    private fun clean(s: String) = Scrubber.scrub(s)

    // ---- scrubber ----
    @Test fun normalQuestionsPassUntouched() {
        val q = "What is the tipping etiquette in Hanoi? Is a taxi from the airport 300000 dong?"
        val r = clean(q)
        assertEquals(q, r.text)
        assertTrue(r.removed.isEmpty())
    }

    @Test fun datesTimesAndPricesAreNotTreatedAsPhoneNumbers() {
        listOf("Plan my day on 2026-11-24 from 09:00 to 18:00", "Leaving on 24/11/2026", "It costs 1,250,000 VND", "Open 7-21").forEach {
            val r = clean(it)
            assertEquals(it, r.text); assertTrue("flagged: $it -> ${r.removed}", r.removed.isEmpty())
        }
    }

    @Test fun cardNumbersAreRemovedOnlyWhenTheyPassLuhn() {
        val r = clean("my visa is 4111 1111 1111 1111 please help")
        assertFalse(r.text.contains("4111")); assertTrue(r.removed.contains("card number"))
        val r2 = clean("order 1234 5678 9012 3456")                 // fails Luhn -> not a card, but still a long number
        assertFalse(r2.text.contains("1234 5678"))
    }

    @Test fun emailsPhonesPassportsAndKeysAreRemoved() {
        val r = clean("mail me at ninad@example.com or call +91 98765 43210, passport J1234567, key sk-ant-api03-abcdefghijklmnop")
        assertFalse(r.text.contains("@")); assertFalse(r.text.contains("98765")); assertFalse(r.text.contains("J1234567"))
        assertFalse(r.text.contains("abcdefghij"))
        assertTrue(r.removed.containsAll(listOf("email address", "phone number", "passport or ID number", "API key")))
    }

    @Test fun passwordsAndPinsAreMaskedKeepingTheLabel() {
        val r = clean("my password is Hunter2! and pin: 4821")
        assertFalse(r.text.contains("Hunter2")); assertFalse(r.text.contains("4821"))
        assertTrue(r.text.contains("password is [removed]")); assertTrue(r.text.contains("pin: [removed]"))
    }

    @Test fun scrubbingIsIdempotent() {
        val once = clean("call +91 98765 43210 or mail a@b.com").text
        assertEquals(once, clean(once).text)
    }

    // ---- pricing and budget ----
    @Test fun costMath() {
        assertEquals(4.0 + 20.0, Pricing.cost("claude-opus-5-5", 1_000_000, 1_000_000), 1e-9)
        assertEquals(0.10 + 0.50, Pricing.cost("claude-haiku-5-5", 1_000_000, 1_000_000), 1e-9)
        assertEquals("unknown model falls back to the default", Pricing.cost("claude-opus-5-5", 1000, 1000), Pricing.cost("nope", 1000, 1000), 1e-12)
        assertEquals(3, Pricing.MODELS.size)
        assertTrue(Pricing.find("claude-haiku-5-5").fallbacks.not())
    }

    @Test fun budgetBlocksWhenWorstCaseWouldPassTheCap() {
        assertTrue(Budget.allowed(0.0, 2.0, 0.10))
        assertTrue(Budget.allowed(1.90, 2.0, 0.10))
        assertFalse(Budget.allowed(1.95, 2.0, 0.10))
        assertFalse(Budget.allowed(5.0, 2.0, 0.0))
        assertEquals("2026-11", Budget.monthKey(LocalDate.of(2026, 11, 24)))
    }

    @Test fun worstCaseIsDominatedByOutputAllowance() {
        val w = Pricing.worstCase("claude-opus-5-5", promptChars = 600, maxOut = 8000)
        assertEquals(8000 / 1e6 * 20.0 + 201 / 1e6 * 4.0, w, 1e-9)
    }

    // ---- plan times ----
    @Test fun planTimes() {
        val utc = ZoneId.of("UTC")
        val d = LocalDate.of(2026, 11, 24)
        assertEquals(d.atTime(9, 30).atZone(utc).toInstant().toEpochMilli(), PlanTime.toMillis(d, "09:30", utc))
        assertEquals(d.atTime(7, 5).atZone(utc).toInstant().toEpochMilli(), PlanTime.toMillis(d, "7:05", utc))
        assertNull(PlanTime.toMillis(d, "25:00", utc)); assertNull(PlanTime.toMillis(d, "noon", utc)); assertNull(PlanTime.toMillis(d, "9:5", utc))
    }
}
