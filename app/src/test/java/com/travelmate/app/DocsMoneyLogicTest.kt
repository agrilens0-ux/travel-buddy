package com.travelmate.app

import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.ExpiryLogic
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocsMoneyLogicTest {
    private val today = LocalDate.of(2026, 11, 24)
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()

    // ---- expiry ----
    @Test fun statusBands() {
        assertEquals(ExpiryLogic.Status.NONE, ExpiryLogic.status(null, today))
        assertEquals(ExpiryLogic.Status.EXPIRED, ExpiryLogic.status(day(2026, 11, 23), today))
        assertEquals(ExpiryLogic.Status.URGENT, ExpiryLogic.status(day(2026, 11, 24), today))
        assertEquals(ExpiryLogic.Status.URGENT, ExpiryLogic.status(day(2026, 12, 24), today))   // 30 days
        assertEquals(ExpiryLogic.Status.SOON, ExpiryLogic.status(day(2027, 1, 1), today))       // 38 days
        assertEquals(ExpiryLogic.Status.OK, ExpiryLogic.status(day(2028, 1, 1), today))
    }

    @Test fun descriptions() {
        assertEquals("Expires tomorrow", ExpiryLogic.describe(day(2026, 11, 25), today))
        assertEquals("Expires today", ExpiryLogic.describe(day(2026, 11, 24), today))
        assertEquals("Expired 3 days ago", ExpiryLogic.describe(day(2026, 11, 21), today))
        assertEquals("Expires in 20 days", ExpiryLogic.describe(day(2026, 12, 14), today))
        assertEquals("No expiry date", ExpiryLogic.describe(null, today))
    }

    @Test fun eachReminderStageIsSentOnce() {
        assertNull(ExpiryLogic.thresholdToNotify(400, null))          // far away: nothing yet
        assertEquals(180, ExpiryLogic.thresholdToNotify(170, null))
        assertNull(ExpiryLogic.thresholdToNotify(169, 180))           // same stage, no repeat
        assertEquals(90, ExpiryLogic.thresholdToNotify(89, 180))
        assertEquals(30, ExpiryLogic.thresholdToNotify(20, 90))
        assertEquals(7, ExpiryLogic.thresholdToNotify(5, 30))
        assertEquals(0, ExpiryLogic.thresholdToNotify(0, 7))
        assertEquals(-1, ExpiryLogic.thresholdToNotify(-2, 0))
        assertNull(ExpiryLogic.thresholdToNotify(-30, -1))            // already told it expired
    }

    @Test fun longGapSendsOnlyTheLatestStage() {
        // app not opened for months: jump straight to the most urgent stage, one message not four
        assertEquals(30, ExpiryLogic.thresholdToNotify(25, null))
    }

    @Test fun passportSixMonthWarning() {
        assertNotNull(ExpiryLogic.passportWarning("Passport", day(2027, 3, 1), today))
        assertNull(ExpiryLogic.passportWarning("Passport", day(2028, 3, 1), today))
        assertNull(ExpiryLogic.passportWarning("Visa", day(2027, 3, 1), today))
        assertNull(ExpiryLogic.passportWarning("Passport", null, today))
    }

    @Test fun dateParsing() {
        assertEquals(day(2027, 3, 15), ExpiryLogic.parseDate("2027-03-15"))
        assertEquals(day(2027, 3, 15), ExpiryLogic.parseDate("15/03/2027"))
        assertEquals(day(2027, 3, 5), ExpiryLogic.parseDate("5-3-2027"))
        assertNull(ExpiryLogic.parseDate("2027-02-30"))
        assertNull(ExpiryLogic.parseDate("tomorrow"))
        assertNull(ExpiryLogic.parseDate(""))
    }

    // ---- currency ----
    private val rates = mapOf("USD" to 1.0, "VND" to 25800.0, "INR" to 93.0, "EUR" to 0.9)

    @Test fun convertsThroughDollar() {
        assertEquals(1.0, CurrencyLogic.convert(25800.0, "VND", "USD", rates)!!, 1e-9)
        assertEquals(93.0 / 25800.0 * 1000, CurrencyLogic.convert(1000.0, "vnd", "inr", rates)!!, 1e-9)
        assertEquals(5.0, CurrencyLogic.convert(5.0, "EUR", "EUR", rates)!!, 1e-9)
    }

    @Test fun unknownCurrencyGivesNothingNotZero() {
        assertNull(CurrencyLogic.convert(5.0, "XXX", "USD", rates))
        assertNull(CurrencyLogic.convert(5.0, "USD", "XXX", rates))
        assertNull(CurrencyLogic.convert(5.0, "USD", "VND", mapOf("USD" to 1.0, "VND" to 0.0)))
    }

    @Test fun formatting() {
        assertEquals("1,234.50", CurrencyLogic.format(1234.5, "USD"))
        assertEquals("25,800", CurrencyLogic.format(25800.4, "VND"))
        assertEquals("0.50", CurrencyLogic.format(0.5, "VND"))
    }

    @Test fun amountParsing() {
        assertEquals(1234.5, CurrencyLogic.parseAmount("1,234.5")!!, 1e-9)
        assertNull(CurrencyLogic.parseAmount("abc"))
        assertNull(CurrencyLogic.parseAmount("-5"))
        assertNull(CurrencyLogic.parseAmount("NaN"))
    }

    @Test fun countryCurrency() {
        assertEquals("VND", CurrencyLogic.currencyOf("VN"))
        assertEquals("EUR", CurrencyLogic.currencyOf("de"))
        assertNull(CurrencyLogic.currencyOf("zz"))
        assertTrue(CurrencyLogic.isCode("USD")); assertFalse(CurrencyLogic.isCode("usd"))
    }
}
