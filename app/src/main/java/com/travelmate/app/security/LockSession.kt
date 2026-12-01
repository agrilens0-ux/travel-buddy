package com.travelmate.app.security

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

/** LOCKED = nothing shown. REAL = your data. DECOY = harmless look-alike opened by the duress PIN. */
enum class LockMode { LOCKED, REAL, DECOY }

/**
 * Whether the app is unlocked, kept in a ViewModel so that turning the phone, switching dark mode or changing the text size (which
 * re-create the screen) does not ask for the PIN again, while a process restart or the screen being closed still starts locked.
 * It also remembers WHEN the app left the screen: a re-creation in the background (automatic dark mode at sunset, a language change)
 * must not restart the grace period.
 */
class LockSession : ViewModel() {
    var mode by mutableStateOf(LockMode.LOCKED)

    /** elapsedRealtime when the app left the screen, 0 = it is on screen. */
    var stoppedAt = 0L
        private set
    private var externalAtStop = false

    /** The screen stopped. The first stop wins, so a re-creation while away keeps the original time. */
    fun onStop(now: Long, externalActive: Boolean) {
        if (stoppedAt == 0L) { stoppedAt = now; externalAtStop = externalActive }
    }

    /** The screen starts. Locks when the app was away longer than the grace period. Returns true when it just locked. */
    fun onStart(now: Long): Boolean {
        if (mode != LockMode.LOCKED && stoppedAt > 0 && LockGrace.shouldLock(now - stoppedAt, externalAtStop)) {
            mode = LockMode.LOCKED
            return true
        }
        return false
    }

    /** The traveller is looking at the app again. */
    fun onResume() { stoppedAt = 0L; externalAtStop = false }
}
