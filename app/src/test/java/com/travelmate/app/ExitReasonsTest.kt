package com.travelmate.app

import com.travelmate.app.diag.ExitReasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExitReasonsTest {
    private val e = ExitReasons.Exit(1_700_000_000_000L, "LOW_MEMORY", "", 612)

    @Test fun nothingToReportGivesNothing() = assertEquals("", ExitReasons.format(emptyList()))

    @Test fun lowMemoryIsExplainedWithSize() {
        val s = ExitReasons.format(listOf(e))
        assertTrue(s.contains("ran low on memory")); assertTrue(s.contains("612 MB"))
    }

    @Test fun nativeCrashIsExplained() {
        assertTrue(ExitReasons.format(listOf(e.copy(reason = "CRASH_NATIVE", description = "signal 11"))).contains("built-in engine"))
        assertTrue(ExitReasons.format(listOf(e.copy(reason = "CRASH_NATIVE", description = "signal 11"))).contains("signal 11"))
    }

    @Test fun normalEndingsAreNotReported() {
        listOf("USER_REQUESTED", "OTHER", "EXIT_SELF", "USER_STOPPED").forEach { assertTrue(it, it !in ExitReasons.interesting) }
        listOf("CRASH", "CRASH_NATIVE", "ANR", "LOW_MEMORY").forEach { assertTrue(it, it in ExitReasons.interesting) }
    }
}
