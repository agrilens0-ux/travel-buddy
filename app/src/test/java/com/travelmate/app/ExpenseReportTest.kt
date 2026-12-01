package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.logic.ExpenseReport
import com.travelmate.app.logic.Insights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ExpenseReportTest {
    private val utc = ZoneId.of("UTC")
    private val day = 86_400_000L
    private val t0 = 1_800_000_000_000L   // some day in 2027

    private fun ex(title: String, minor: Long, cur: String, atDay: Long, business: Boolean, home: Long? = null, homeCur: String = "", cat: String = "", pay: String = "") =
        Expense(title = title, amountMinor = minor, currency = cur, category = cat, paidBy = "Me", participants = "Me", dateMillis = t0 + atDay * day,
            business = business, payment = pay, homeMinor = home, homeCurrency = homeCur)

    private val all = listOf(
        ex("Taxi to airport", 1250, "USD", 0, true, 104_000, "INR", pay = "Card"),
        ex("Client lunch", 4000, "USD", 1, true, 332_000, "INR"),
        ex("Souvenirs", 2000, "USD", 1, false, 166_000, "INR"),
        ex("Hotel", 5000, "EUR", 2, true),                                         // no INR amount known
        ex("Rahul paid me back", 999, "USD", 2, true, 80_000, "INR", cat = Insights.SETTLEMENT),
        ex("Old lunch", 100, "USD", -40, true, 8_000, "INR"),
    )

    @Test fun businessOnlyInPeriodWithTotalsInHomeCurrency() {
        val r = ExpenseReport.build(all, t0 - 10 * day, t0 + 10 * day, true, "INR")
        assertEquals(listOf("Taxi to airport", "Client lunch", "Hotel"), r.lines.map { it.expense.title })   // no settlement, no personal, no old
        assertEquals(104_000L + 332_000L, r.totalHomeMinor)
        assertEquals(mapOf("EUR" to 5000L), r.notConverted)
        assertEquals("INR", r.homeCurrency)
        assertEquals(r.totalHomeMinor, r.byCategory.sumOf { it.second })
    }

    @Test fun personalExpensesJoinWhenNotBusinessOnly() {
        val r = ExpenseReport.build(all, t0 - 10 * day, t0 + 10 * day, false, "INR")
        assertTrue(r.lines.any { it.expense.title == "Souvenirs" })
        assertEquals(104_000L + 332_000L + 166_000L, r.totalHomeMinor)
    }

    @Test fun anExpenseAlreadyInHomeCurrencyNeedsNoRate() {
        val r = ExpenseReport.build(listOf(ex("Tea", 500, "INR", 0, true)), t0 - day, t0 + day, true, "inr")
        assertEquals(500L, r.totalHomeMinor); assertTrue(r.notConverted.isEmpty())
    }

    @Test fun csvQuotesAndNeutralisesFormulas() {
        val risky = ex("=SUM(A1), \"big\" deal", 100, "USD", 0, true, 8300, "INR")
        val csv = ExpenseReport.csv(ExpenseReport.build(listOf(risky), t0 - day, t0 + day, true, "INR"), utc)
        val lines = csv.trim().split("\r\n")
        assertEquals("date,description,category,business,paid with,amount,currency,amount in INR", lines[0])
        assertTrue("formula text is made plain", lines[1].contains("\"'=SUM(A1), \"\"big\"\" deal\""))
        assertTrue(lines.last().startsWith("TOTAL,") && lines.last().endsWith("83.00"))
    }

    @Test fun pdfSectionsHaveSummaryRowsAndTheReceiptNote() {
        val r = ExpenseReport.build(all, t0 - 10 * day, t0 + 10 * day, true, "INR")
        val s = ExpenseReport.sections(r, "test period", true, utc)
        assertEquals(listOf("Summary", "Expenses", "Note"), s.map { it.title })
        assertTrue(s[0].lines.any { it.startsWith("Total: 4360.00 INR") })
        assertTrue(s[0].lines.any { it.contains("Not included") && it.contains("50.00 EUR") })
        assertTrue(s[1].lines.any { it.contains("12.50 USD = 1040.00 INR") })
        assertTrue(s[2].lines.any { it.contains("Receipt photos are not included") })
        assertFalse(ExpenseReport.sections(ExpenseReport.build(emptyList(), 0, 1, true, "INR"), "x", true, utc)[1].lines.isEmpty())
    }

    @Test fun periodsStartWhereTheyShould() {
        val now = t0
        assertEquals(now - 7 * day, ExpenseReport.start(ExpenseReport.Period.WEEK, now, utc))
        assertEquals(Long.MIN_VALUE, ExpenseReport.start(ExpenseReport.Period.ALL, now, utc))
        val first = ExpenseReport.start(ExpenseReport.Period.THIS_MONTH, now, utc)
        assertTrue(first <= now && now - first < 31 * day)
    }
}
