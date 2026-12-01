package com.travelmate.app

import com.travelmate.app.diag.CrashLog
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {
    @Test fun reportHasVersionPhoneAndTrace() {
        val s = CrashLog.format("0.2 (code 2)", "main", IllegalStateException("boom"), 1_700_000_000_000L)
        assertTrue(s.contains("Travel Buddy crash report")); assertTrue(s.contains("App: 0.2 (code 2)")); assertTrue(s.contains("Thread: main"))
        assertTrue(s.contains("java.lang.IllegalStateException"))
    }
    @Test fun personalTextInAnErrorMessageNeverReachesTheReport() {
        val cause = org.json.JSONException("Value Maria Gonzalez passport X1234567 at expenses")
        val e = IllegalArgumentException("For input string: \"Hotel Adlon 4711\"", cause)
        val s = CrashLog.format("v", "t", e)
        assertTrue(!s.contains("Maria")); assertTrue(!s.contains("X1234567")); assertTrue(!s.contains("Adlon"))
        assertTrue(s.contains("IllegalArgumentException")); assertTrue(s.contains("Caused by: org.json.JSONException")); assertTrue(s.contains("CrashLogTest"))
    }
    @Test fun structuralMessagesAreKept() {
        assertTrue(CrashLog.format("v", "t", IndexOutOfBoundsException("Index: 5, Size: 2")).contains("Index: 5, Size: 2"))
    }
    @Test fun hugeTracesAreCut() {
        var e: Throwable = RuntimeException("x".repeat(20_000))
        assertTrue(CrashLog.format("v", "t", e).length <= 9000)
    }
}
