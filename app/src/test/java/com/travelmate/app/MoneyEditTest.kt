package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.logic.Cat
import com.travelmate.app.logic.ExpenseEdit
import com.travelmate.app.logic.Insights
import com.travelmate.app.logic.RateAge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyEditTest {
    private val rates = mapOf("USD" to 1.0, "EUR" to 0.5, "GBP" to 0.8)
    private val old = Expense(id = 7, title = "Lunch", amountMinor = 1000, currency = "EUR", category = "Food", paidBy = "Me",
        participants = "Me", dateMillis = 123L, business = false, payment = "Cash", homeMinor = 2000, homeCurrency = "USD", ledger = "")

    @Test fun keepsIdAndDate() {
        val u = ExpenseEdit.updated(old, " Dinner ", 1000, "EUR", "Food", "Anna", "Me, Anna", true, "Card", "Business", "USD", rates)
        assertEquals(7L, u.id); assertEquals(123L, u.dateMillis)
        assertEquals("Dinner", u.title); assertEquals("Anna", u.paidBy); assertEquals("Card", u.payment); assertEquals("Business", u.ledger)
        assertTrue(u.business)
    }

    @Test fun sameMoneyKeepsSavedHomeValue() {
        val u = ExpenseEdit.updated(old, "Lunch", 1000, "EUR", "Food", "Me", "Me", false, "Cash", "", "USD", rates)
        assertEquals(2000L, u.homeMinor)
    }

    @Test fun changedAmountIsConvertedAgain() {
        val u = ExpenseEdit.updated(old, "Lunch", 3000, "EUR", "Food", "Me", "Me", false, "Cash", "", "USD", rates)
        assertEquals(Insights.freeze(3000, "EUR", "USD", rates), u.homeMinor)
        assertEquals(6000L, u.homeMinor)
    }

    @Test fun changedCurrencyIsConvertedAgain() {
        val u = ExpenseEdit.updated(old, "Lunch", 1000, "GBP", "Food", "Me", "Me", false, "Cash", "", "USD", rates)
        assertEquals("GBP", u.currency)
        assertEquals(Insights.freeze(1000, "GBP", "USD", rates), u.homeMinor)
    }

    @Test fun emptyTitleBecomesExpense() {
        assertEquals("Expense", ExpenseEdit.updated(old, "  ", 1000, "EUR", "Food", " ", "Me", false, "", "", "USD", rates).title)
        assertEquals("Me", ExpenseEdit.updated(old, "x", 1000, "EUR", "Food", " ", "Me", false, "", "", "USD", rates).paidBy)
    }

    @Test fun settlementKeepsItsCategory() {
        val s = old.copy(category = Insights.SETTLEMENT)
        assertEquals(Insights.SETTLEMENT, ExpenseEdit.keepCategory(s, null))
        assertNull(ExpenseEdit.keepCategory(old, null))
        assertEquals("Transport", ExpenseEdit.keepCategory(old, Cat.TRANSPORT))
    }

    @Test fun ratesAutoUpdateRule() {
        val day = 86_400_000L
        val now = 10 * day
        assertTrue(RateAge.shouldAutoUpdate(0L, now, true))
        assertFalse(RateAge.shouldAutoUpdate(0L, now, false))
        assertTrue(RateAge.shouldAutoUpdate(now - day - 1, now, true))
        assertFalse(RateAge.shouldAutoUpdate(now - day, now, true))
        assertFalse(RateAge.shouldAutoUpdate(now - 2 * day, now, false))
    }
}
