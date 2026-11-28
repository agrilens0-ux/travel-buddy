package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.logic.Splitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitterTest {
    private fun exp(amount: Long, paidBy: String, who: String, cur: String = "USD") =
        Expense(title = "x", amountMinor = amount, currency = cur, category = "Food",
            paidBy = paidBy, participants = who, dateMillis = 0, business = false)

    @Test fun unevenSplitStillSumsToZero() {
        val b = Splitter.balances(listOf(exp(1000, "A", "A,B,C")), "USD")
        assertEquals(0L, b.values.sum())
        assertEquals(1000L - 334, b["A"])
    }

    @Test fun settleMakesEveryoneEven() {
        val ex = listOf(exp(9000, "A", "A,B,C"), exp(3000, "B", "A,B,C"))
        val t = Splitter.settle(ex)
        val net = Splitter.balances(ex, "USD").toMutableMap()
        for (x in t) { net[x.from] = net[x.from]!! + x.amountMinor; net[x.to] = net[x.to]!! - x.amountMinor }
        assertEquals(true, net.values.all { it == 0L })
    }

    @Test fun currenciesAreNotMixed() {
        val t = Splitter.settle(listOf(exp(1000, "A", "A,B", "USD"), exp(5000, "B", "A,B", "INR")))
        assertEquals(setOf("USD", "INR"), t.map { it.currency }.toSet())
    }

    @Test fun parseAmounts() {
        assertEquals(1250L, Splitter.parseMinor("12.5"))
        assertEquals(1250L, Splitter.parseMinor("12,50"))
        assertEquals(1200L, Splitter.parseMinor("12"))
        assertNull(Splitter.parseMinor("abc"))
        assertNull(Splitter.parseMinor("0"))
    }
}
