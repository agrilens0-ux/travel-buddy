package com.travelmate.app

import com.travelmate.app.logic.ArrivalLogic
import com.travelmate.app.logic.VoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAndArrivalTest {
    private fun p(s: String, cur: String = "USD") = VoiceParser.parse(s, cur)!!

    @Test fun lunchSplitWithOnePerson() {
        val d = p("lunch 500 dong split with Raj")
        assertEquals("Lunch", d.title); assertEquals(50000L, d.amountMinor); assertEquals("VND", d.currency)
        assertEquals(listOf("Me", "Raj"), d.people); assertEquals("Me", d.paidBy)
    }

    @Test fun decimalAmountAndCurrencyWord() {
        val d = p("spent 12.50 dollars on taxi")
        assertEquals("Taxi", d.title); assertEquals(1250L, d.amountMinor); assertEquals("USD", d.currency)
        assertEquals(listOf("Me"), d.people)
    }

    @Test fun millionsAndTwoFriends() {
        val d = p("dinner 2 million dong with raj and anna")
        assertEquals(200_000_000L, d.amountMinor); assertEquals("VND", d.currency)
        assertEquals(listOf("Me", "Raj", "Anna"), d.people); assertEquals("Dinner", d.title)
    }

    @Test fun shorthandThousandsUsesDefaultCurrency() {
        val d = p("coffee 50k", cur = "VND")
        assertEquals(5_000_000L, d.amountMinor); assertEquals("VND", d.currency); assertEquals("Coffee", d.title)
    }

    @Test fun commasInNumbers() {
        assertEquals(125_000_000L, p("hotel 1,250,000 rupees").amountMinor)
        assertEquals("INR", p("hotel 1,250,000 rupees").currency)
    }

    @Test fun someoneElsePaid() {
        val d = p("museum tickets 40 euros paid by Anna split with Raj")
        assertEquals("Anna", d.paidBy); assertEquals("EUR", d.currency); assertEquals(4000L, d.amountMinor)
        assertTrue(d.people.containsAll(listOf("Me", "Raj", "Anna")))
    }

    @Test fun noAmountMeansNoDraft() {
        assertNull(VoiceParser.parse("had a great lunch", "USD"))
        assertNull(VoiceParser.parse("", "USD"))
        assertNull(VoiceParser.parse("   ", "USD"))
    }

    @Test fun emptyTitleFallsBackToExpense() {
        assertEquals("Expense", p("500 dong").title)
    }

    // ---- arrival ----
    @Test fun arrivalOffersSetupOnlyWhenCountryChanges() {
        assertTrue(ArrivalLogic.needsSetup(null, "vn"))          // first launch
        assertTrue(ArrivalLogic.needsSetup("in", "vn"))
        assertFalse(ArrivalLogic.needsSetup("vn", "VN"))         // same country, any case
        assertFalse(ArrivalLogic.needsSetup("vn", null))         // unknown country: stay quiet
        assertFalse(ArrivalLogic.needsSetup("vn", ""))
    }

    @Test fun flags() {
        assertEquals("🇻🇳", ArrivalLogic.flag("vn"))
        assertEquals("", ArrivalLogic.flag("v"))
        assertEquals("", ArrivalLogic.flag(null))
        assertEquals("", ArrivalLogic.flag("12"))
    }
}
