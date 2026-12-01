package com.travelmate.app

import com.travelmate.app.logic.Budgets
import com.travelmate.app.logic.GExpense
import com.travelmate.app.logic.GMember
import com.travelmate.app.logic.GNotice
import com.travelmate.app.logic.GroupSanitize
import com.travelmate.app.logic.GroupSplit
import com.travelmate.app.logic.GroupState
import com.travelmate.app.logic.Splitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Regression tests for the Money-area audit (Android). One test per real bug found. */
class MoneyAuditTest {

    // ---- budget alerts must be exact at 80% and 100%, whatever the floating-point sums look like ----
    @Test fun budgetLevelIsExactAtEightyAndHundredPercent() {
        assertEquals(Budgets.Level.WARN, Budgets.level(80.0, 100.0))
        assertEquals(Budgets.Level.OK, Budgets.level(79.99, 100.0))
        assertEquals(Budgets.Level.OVER, Budgets.level(100.0, 100.0))
        assertEquals(Budgets.Level.WARN, Budgets.level(99.99, 100.0))
        // the sum 0.1 + 0.2 + ... is not exactly 80: it must still count as 80.00
        val spent = (1..800).sumOf { 0.1 }                       // 80.00000000000x in doubles
        assertEquals(Budgets.Level.WARN, Budgets.level(spent, 100.0))
        val almost = (1..1000).sumOf { 0.1 }                      // 100.0000000000x or 99.99999999999x
        assertEquals(Budgets.Level.OVER, Budgets.level(almost, 100.0))
        // a budget whose 80% is not representable: 35 * 0.8 and 150 * 0.8 style values
        assertEquals(Budgets.Level.WARN, Budgets.level(28.0, 35.0))
        assertEquals(Budgets.Level.WARN, Budgets.level(120.0, 150.0))
        assertEquals(Budgets.Level.NONE, Budgets.level(5.0, 0.0))
    }

    @Test fun budgetPercentAgreesWithTheAlert() {
        val spent = (1..800).sumOf { 0.1 }
        assertEquals(80, Budgets.percent(spent, 100.0))
        assertEquals(0, Budgets.percent(10.0, 0.0))
        assertEquals(99, Budgets.percent(99.99, 100.0))
        assertTrue(Budgets.message(Budgets.Level.WARN, spent, 100.0, "USD")!!.contains("80%"))
        assertEquals("You have used all of your budget.", Budgets.message(Budgets.Level.OVER, 100.0, 100.0, "USD"))
        assertTrue(Budgets.message(Budgets.Level.OVER, 100.5, 100.0, "USD")!!.startsWith("Over budget by"))
    }

    // ---- a typed budget that is not a number must never silently delete the budget ----
    @Test fun typedBudgetIsNeverSilentlyDropped() {
        assertEquals(Budgets.Typed.Empty, Budgets.parseTyped("  "))
        assertEquals(Budgets.Typed.Amount(1500.0), Budgets.parseTyped("1500"))
        assertEquals(Budgets.Typed.Amount(1500.5), Budgets.parseTyped("1500,5"))
        assertEquals(Budgets.Typed.Invalid, Budgets.parseTyped("1.2.3"))
        assertEquals(Budgets.Typed.Invalid, Budgets.parseTyped("0"))
        assertEquals(Budgets.Typed.Invalid, Budgets.parseTyped("."))
        assertEquals(Budgets.Typed.Invalid, Budgets.parseTyped("1234567890123"))
    }

    @Test fun budgetBoxKeepsDecimals() {
        assertEquals("100", Budgets.editText(100.0))
        assertEquals("99.50", Budgets.editText(99.5))
        assertEquals("0.40", Budgets.editText(0.4))        // used to be rounded to "0", and saving that removed the budget
    }

    // ---- Splitter.format ----
    @Test fun formatHandlesNegativeAmounts() {
        assertEquals("-0.05", Splitter.format(-5))
        assertEquals("-12.30", Splitter.format(-1230))
        assertEquals("0.00", Splitter.format(0))
        assertEquals("12.50", Splitter.format(1250))
    }

    @Test fun formatNeverUsesLocalDigits() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("12.50", Splitter.format(1250))
            // and what it prints can be read back
            assertEquals(1250L, Splitter.parseMinor(Splitter.format(1250)))
        } finally { Locale.setDefault(old) }
    }

    // ---- group: a damaged row with nobody sharing must not crash the balances (division by zero) ----
    private val u1 = "TM-0000-0000-0001"
    private val u2 = "TM-0000-0000-0002"
    private fun gx(id: String, shared: List<String>, amount: Long = 1000, updated: Long = 5L) =
        GExpense(id, u1, "x", amount, "USD", "", u1, shared, 1_700_000_000_000L, updated)

    @Test fun emptySharedListDoesNotDivideByZero() {
        val e = listOf(gx("$u1/1", emptyList()), gx("$u1/2", listOf(u1, u2), 1001))
        val net = GroupSplit.personBalances(e, "USD")
        assertEquals(0L, net.values.sum())
        assertEquals(1001L - 501L, net[u1])
        val state = GroupState(expenses = e.associateBy { it.id })
        assertEquals(1, GroupSplit.settle(state).size)
    }

    @Test fun anEntryDatedFarInTheFutureIsRefused() {
        assertNull(GroupSanitize.expense(gx("$u1/3", listOf(u1), 1000, Long.MAX_VALUE)))
        assertNull(GroupSanitize.expense(gx("$u1/3", listOf(u1), 1000, 4_200_000_000_000L)))
        assertTrue(GroupSanitize.expense(gx("$u1/3", listOf(u1), 1000, 1_700_000_000_000L)) != null)
        val m = GMember(u2, "Raj", "", null, 1L, Long.MAX_VALUE)
        assertNull(GroupSanitize.member(m))
        val n = GNotice("$u1/4", GNotice.NOTICE, "hi", null, null, u1, 1_700_000_000_000L, Long.MAX_VALUE)
        assertNull(GroupSanitize.notice(n))
    }

    // ---- renaming or deleting a heading must keep the trip that points at it in step ----
    @Test fun tripsFollowARenamedOrDeletedHeading() {
        val a = com.travelmate.app.logic.Trip("t1", "Goa", ledger = "Goa trip")
        val b = com.travelmate.app.logic.Trip("t2", "Other", ledger = "Vietnam")
        val c = com.travelmate.app.logic.Trip("t3", "None")
        val renamed = com.travelmate.app.logic.Ledgers.retargetTrips(listOf(a, b, c), "goa TRIP", "Goa 2026")
        assertEquals(listOf("Goa 2026"), renamed.map { it.ledger })
        val deleted = com.travelmate.app.logic.Ledgers.retargetTrips(listOf(a, b, c), "Vietnam", "")
        assertEquals(listOf("t2"), deleted.map { it.id }); assertEquals("", deleted[0].ledger)
        assertTrue(com.travelmate.app.logic.Ledgers.retargetTrips(listOf(c), "", "x").isEmpty())
    }

    // ---- wipe-everything must cover every settings file that holds the traveller's data ----
    @Test fun wipeCoversEverySettingsFileThatTravelsInTheBackup() {
        val wiped = com.travelmate.app.data.AppDb.WIPED_PREFS.toSet()
        val missing = com.travelmate.app.backup.BackupSettings.files - wiped
        assertEquals("settings files kept after a wipe: $missing", emptySet<String>(), missing)
        assertTrue("tm_people" in wiped && "tm_gxlinks" in wiped && "tm_ledgers" in wiped)
    }

    // ---- the "all headings" budget is a setting of the backup too, and survives the round trip ----
    @Test fun allHeadingsBudgetIsBackedUpAsANumber() {
        val bs = com.travelmate.app.backup.BackupSettings
        fun acc(v: String) = bs.accepted(org.json.JSONObject("{\"tm_trip\":{\"budget\":$v}}"))
        assertEquals(1500.5f, acc("1500.5")["tm_trip"]!!["budget"])
        assertEquals(2000f, acc("2000")["tm_trip"]!!["budget"])
        assertTrue(acc("\"lots\"").isEmpty())
        assertTrue(acc("-5").isEmpty())
        assertTrue(acc("1e30").isEmpty())
        assertTrue(acc("true").isEmpty())
    }
}
