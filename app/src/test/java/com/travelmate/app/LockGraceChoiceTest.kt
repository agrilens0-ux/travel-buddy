package com.travelmate.app

import com.travelmate.app.security.LockGrace
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The person can choose how long the app may be away before it locks; the safe default (30 seconds) stays until they do. */
class LockGraceChoiceTest {
    @After fun back() { LockGrace.normalMs = LockGrace.NORMAL_MS }

    @Test fun theSharedRuleStaysThirtySecondsAndTheAndroidDefaultIsTwoMinutes() {
        assertEquals(30_000L, LockGrace.normalMs)          // what the shared iPhone test files and plain unit tests see
        assertTrue(LockGrace.shouldLock(31_000, externalActive = false))
        assertEquals(2 * 60_000L, LockGrace.DEFAULT_MS)
        assertTrue(LockGrace.DEFAULT_MS in LockGrace.CHOICES)
    }

    @Test fun aLongerChoiceKeepsTheAppOpenLonger() {
        LockGrace.normalMs = 2 * 60_000L
        assertFalse(LockGrace.shouldLock(100_000, externalActive = false))
        assertTrue(LockGrace.shouldLock(2 * 60_000L + 1, externalActive = false))
    }

    @Test fun theCameraWindowIsNeverShorterThanTheChoiceAllows() {
        // a photo still gets its five minutes whichever choice is made
        LockGrace.normalMs = 30_000L
        assertFalse(LockGrace.shouldLock(3 * 60_000L, externalActive = true))
    }

    @Test fun choicesAreOrderedAndLabelled() {
        assertEquals(LockGrace.CHOICES.sorted(), LockGrace.CHOICES)
        assertEquals("30 seconds", LockGrace.label(30_000L))
        assertEquals("2 minutes", LockGrace.label(120_000L))
    }
}
