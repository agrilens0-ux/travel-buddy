package com.travelmate.app

import com.travelmate.app.security.LockGrace
import com.travelmate.app.security.LockMode
import com.travelmate.app.security.LockSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockSessionTest {
    private fun unlocked() = LockSession().also { it.mode = LockMode.REAL }

    @Test fun startsLocked() = assertEquals(LockMode.LOCKED, LockSession().mode)

    @Test fun turningThePhoneKeepsYouInside() {
        val s = unlocked()
        s.onStop(1_000, false)           // the old screen stops...
        assertFalse(s.onStart(1_050))    // ...the new one starts a moment later
        s.onResume()
        assertEquals(LockMode.REAL, s.mode)
    }

    @Test fun backAfterTheGracePeriodLocks() {
        val s = unlocked()
        s.onStop(1_000, false)
        assertFalse(s.onStart(1_000 + LockGrace.NORMAL_MS))
        assertTrue(s.onStart(1_001 + LockGrace.NORMAL_MS))
        assertEquals(LockMode.LOCKED, s.mode)
    }

    @Test fun theDecoyAlsoLocksAfterTheGracePeriod() {
        val s = LockSession().also { it.mode = LockMode.DECOY }
        s.onStop(1, false)
        assertTrue(s.onStart(10 * 60_000))
    }

    @Test fun aReCreationInTheBackgroundDoesNotRestartTheClock() {
        // the app is left at t=1s; at sunset the phone switches to dark mode and re-creates the screen (stop is called again much later)
        val s = unlocked()
        s.onStop(1_000, false)
        s.onStop(8 * 3_600_000L, false)          // must be ignored: the first stop wins
        assertTrue("coming back right after the re-creation must still ask for the PIN", s.onStart(8 * 3_600_000L + 5_000))
    }

    @Test fun cameraAndPickerGetTheLongGrace() {
        val s = unlocked()
        s.onStop(1, true)
        assertFalse(s.onStart(1 + LockGrace.EXTERNAL_MS))
        assertTrue(s.onStart(2 + LockGrace.EXTERNAL_MS))
    }

    @Test fun resumeClearsTheLeaveTime() {
        val s = unlocked()
        s.onStop(1, false); s.onStart(10); s.onResume()
        assertEquals(0L, s.stoppedAt)
        assertFalse("no stop recorded, so nothing to lock", s.onStart(99 * 3_600_000L))
    }
}
