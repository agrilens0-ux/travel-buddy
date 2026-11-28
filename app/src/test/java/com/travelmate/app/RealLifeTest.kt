package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.logic.Essentials
import com.travelmate.app.logic.Insights
import com.travelmate.app.logic.ReadinessInput
import com.travelmate.app.logic.Readiness
import com.travelmate.app.logic.ReceiptParser
import com.travelmate.app.logic.Splitter
import com.travelmate.app.logic.TimeLogic
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RealLifeTest {
    // ---------------- readiness ----------------
    private val ready = ReadinessInput(true, true, true, true, true, true, 1, 400, 1, 3, true)

    @Test fun everythingReadyScoresFull() {
        val items = Readiness.evaluate(ready)
        assertEquals(8, items.size); assertEquals(100, Readiness.percent(items)); assertTrue(items.all { it.ok })
    }

    @Test fun eachGapIsReportedWithAFix() {
        val gaps = Readiness.evaluate(ready.copy(languageReady = false, speechReady = false, mapSaved = false, ratesAgeDays = null, passportDaysLeft = 90, contacts = 0, backupDaysAgo = null, notificationsOn = false))
        assertEquals(0, Readiness.percent(gaps)); assertTrue(gaps.none { it.ok })
        assertEquals("Languages", gaps[0].fixSub); assertEquals("Maps", gaps[2].fixSub); assertEquals("Docs", gaps[4].fixSub)
        assertTrue(gaps[4].detail.contains("90 days"))
        assertEquals("notifications are fixed in the phone's own settings", "System", gaps[7].fixGroup)
    }

    @Test fun notNeededThingsCountAsReady() {
        val items = Readiness.evaluate(ready.copy(needsLanguage = false, languageReady = false, speechApplicable = false, speechReady = false, currencyNeeded = false, ratesAgeDays = null))
        assertTrue(items[0].ok && items[1].ok && items[3].ok)
    }

    @Test fun staleRatesAndOldBackupsAreFlagged() {
        val items = Readiness.evaluate(ready.copy(ratesAgeDays = 10, backupDaysAgo = 45, passportDaysLeft = 183))
        assertFalse(items[3].ok); assertFalse(items[6].ok)
        assertFalse("exactly 6 months is not enough", items[4].ok)
        assertTrue(Readiness.evaluate(ready.copy(passportDaysLeft = 184))[4].ok)
    }

    // ---------------- essentials ----------------
    @Test fun plugAdvice() {
        val india = Essentials.forCountry("IN")!!; val vn = Essentials.forCountry("vn")!!; val us = Essentials.forCountry("us")!!; val jp = Essentials.forCountry("jp")!!
        assertTrue(Essentials.powerAdvice(india, vn).startsWith("Your plugs should fit"))      // both use type C
        assertTrue(Essentials.powerAdvice(india, us).contains("plug adapter"))
        assertTrue("100-127V vs 230V needs a warning", Essentials.powerAdvice(india, us).contains("very different"))
        assertTrue(Essentials.powerAdvice(us, jp).contains("voltage is similar"))
        assertNull(Essentials.forCountry("zz"))
    }

    @Test fun essentialsDataIsSane() {
        Essentials.byCountry.forEach { (iso, e) ->
            assertTrue("$iso volts", e.volts in 100..240); assertTrue("$iso hz", e.hz == 50 || e.hz == 60)
            assertTrue("$iso plugs", e.plugs.split(",").all { it.trim().matches(Regex("[A-O]")) })
            assertTrue("$iso dial", e.dial.startsWith("+")); assertTrue("$iso drive", e.drive == "Left" || e.drive == "Right")
        }
        assertTrue(Essentials.byCountry.size >= 35)
    }

    // ---------------- receipts ----------------
    @Test fun numbersAreReadInEveryCommonStyle() {
        assertEquals("1234.56", ReceiptParser.normalize("1,234.56")); assertEquals("1234.56", ReceiptParser.normalize("1.234,56"))
        assertEquals("135000", ReceiptParser.normalize("135.000")); assertEquals("12.50", ReceiptParser.normalize("12,50"))
        assertEquals("45000", ReceiptParser.normalize("45000")); assertEquals("45000", ReceiptParser.normalize("45 000"))
        assertEquals("3.50", ReceiptParser.normalize("3.50"))
        assertNull(ReceiptParser.normalize("abc")); assertNull(ReceiptParser.normalize("0"))
    }

    @Test fun theTotalIsFoundNotTheSubtotal() {
        val r = ReceiptParser.parse(listOf("Joe's Cafe", "Latte 3.50", "Cake 4.25", "Subtotal 7.75", "Tax 0.62", "TOTAL 8.37", "Thank you"))
        assertEquals("8.37", r.total); assertEquals("Joe's Cafe", r.merchant)
    }

    @Test fun vietnameseReceiptsAndSymbolsWork() {
        val r = ReceiptParser.parse(listOf("QUÁN PHỞ HÀ NỘI", "Phở bò 65.000", "Trà đá 5.000", "TỔNG CỘNG 70.000đ"))
        assertEquals("70000", r.total); assertEquals("VND", r.currency)
        assertEquals("EUR", ReceiptParser.parse(listOf("Cafe Central", "Total € 12,40")).currency)
        assertEquals("12.40", ReceiptParser.parse(listOf("Cafe Central", "Total € 12,40")).total)
    }

    @Test fun grandTotalBeatsOtherLinesAndTheNextLineIsUsed() {
        assertEquals("55", ReceiptParser.parse(listOf("Total", "55.00", "Visa 55.00")).total)           // whole amounts drop the ".00"
        assertEquals("99", ReceiptParser.parse(listOf("Total 50.00", "Grand total 99.00")).total)
    }

    @Test fun withoutALabelTheLargestAmountIsTheGuess() {
        assertEquals("4.25", ReceiptParser.parse(listOf("Latte 3.50", "Cake 4.25")).total)
        assertNull(ReceiptParser.parse(listOf("Thank you", "Come again")).total)
        assertNull(ReceiptParser.parse(emptyList()).total)
    }

    @Test fun phoneNumbersAreNeverTakenAsTheTotal() {
        assertEquals("20", ReceiptParser.parse(listOf("Tel 0123456789012", "Item 20.00")).total)
    }

    // ---------------- time zones ----------------
    @Test fun callWindowBetweenIndiaAndVietnam() {
        val india = ZoneId.of("Asia/Kolkata"); val vn = ZoneId.of("Asia/Ho_Chi_Minh")
        assertEquals(1.5, TimeLogic.diffHours(india, vn), 1e-9)
        val o = TimeLogic.overlap(india, vn, LocalDate.of(2026, 11, 24))
        // hours are on Vietnam's clock, sampled at half past: Vietnam 10:30 is 9:00 in India, Vietnam 17:30 is 16:00 in India
        assertFalse(o[9]); assertTrue(o[10]); assertTrue(o[17]); assertFalse(o[18])
        assertEquals(8, o.count { it })
    }

    @Test fun farZonesHaveFewOrNoOverlap() {
        assertEquals(0, TimeLogic.overlap(ZoneId.of("Asia/Kolkata"), ZoneId.of("America/Los_Angeles"), LocalDate.of(2026, 11, 24)).count { it })
        assertTrue(TimeLogic.overlap(ZoneId.of("Europe/London"), ZoneId.of("Europe/Paris"), LocalDate.of(2026, 11, 24)).count { it } >= 7)
    }

    @Test fun jetLagGuide() {
        assertEquals(0, TimeLogic.jetLagDays(1.5)); assertEquals(0, TimeLogic.jetLagDays(0.0))
        assertEquals(5, TimeLogic.jetLagDays(5.0)); assertEquals(4, TimeLogic.jetLagDays(-5.0))   // east is harder than west
    }

    // ---------------- settling up ----------------
    private fun e(title: String, minor: Long, paid: String, who: String, cat: String = "Food") =
        Expense(title = title, amountMinor = minor, currency = "USD", category = cat, paidBy = paid, participants = who, dateMillis = 1L, business = false)

    @Test fun aSettlementPaymentClearsTheDebt() {
        val dinner = e("Dinner", 9000, "A", "A,B,C")
        val before = Splitter.settle(listOf(dinner))
        assertEquals(2, before.size)
        val bPays = e("Settlement", 3000, "B", "A", "Settlement")
        val after = Splitter.settle(listOf(dinner, bPays))
        assertEquals("only C still owes A", 1, after.size); assertEquals("C", after[0].from); assertEquals(3000L, after[0].amountMinor)
        val cPays = e("Settlement", 3000, "C", "A", "Settlement")
        assertTrue(Splitter.settle(listOf(dinner, bPays, cPays)).isEmpty())
    }

    @Test fun settlementsAreNotCountedAsSpending() {
        val s = Insights.summarize(listOf(e("Dinner", 9000, "A", "A,B,C"), e("Settlement", 3000, "B", "A", "Settlement")), "USD", mapOf("USD" to 1.0))
        assertEquals(90.0, s.total, 1e-9)
    }
}
