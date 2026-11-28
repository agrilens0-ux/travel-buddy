package com.travelmate.app

import com.travelmate.app.security.LockGrace
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockGraceTest {
    @Test fun shortAbsencesStayUnlocked() {
        assertFalse(LockGrace.shouldLock(5_000, externalActive = false))
        assertFalse(LockGrace.shouldLock(LockGrace.NORMAL_MS, externalActive = false))
    }
    @Test fun longAbsencesLock() = assertTrue(LockGrace.shouldLock(LockGrace.NORMAL_MS + 1, externalActive = false))
    @Test fun cameraTripsGetALongerGrace() {
        assertFalse("a photo can take a few minutes", LockGrace.shouldLock(3 * 60_000, externalActive = true))
        assertTrue(LockGrace.shouldLock(LockGrace.EXTERNAL_MS + 1, externalActive = true))
    }
    @Test fun neverUnlockedForever() = assertTrue(LockGrace.shouldLock(60 * 60_000, externalActive = true))
}
