package com.travelmate.app

import com.travelmate.app.diag.CrashLog
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {
    @Test fun reportHasVersionPhoneAndTrace() {
        val s = CrashLog.format("0.2 (code 2)", "main", IllegalStateException("boom"), 1_700_000_000_000L)
        assertTrue(s.contains("Travel Buddy crash report")); assertTrue(s.contains("App: 0.2 (code 2)")); assertTrue(s.contains("Thread: main"))
        assertTrue(s.contains("IllegalStateException: boom"))
    }
    @Test fun hugeTracesAreCut() {
        var e: Throwable = RuntimeException("x".repeat(20_000))
        assertTrue(CrashLog.format("v", "t", e).length <= 9000)
    }
}
