package com.travelmate.app.security

import android.os.SystemClock

/**
 * When the app re-locks after you leave it. Locking the instant the screen is left would throw away the screen you were on
 * whenever you take a photo, pick a receipt or open the maps app, and the photo would never reach the app. So there is a short
 * grace period: 30 seconds normally, and 5 minutes while the app has handed you to the camera, a picker or another app.
 * The screen preview in the recent-apps list stays hidden the whole time.
 */
object LockGrace {
    const val NORMAL_MS = 30_000L
    const val EXTERNAL_MS = 5 * 60_000L

    @Volatile private var externalUntil = 0L

    /** Call just before opening the camera, a picker, a settings page or another app on the traveller's behalf. */
    fun expectExternal(now: Long = SystemClock.elapsedRealtime()) { externalUntil = now + EXTERNAL_MS }

    fun externalActive(now: Long = SystemClock.elapsedRealtime()) = now < externalUntil

    /** True when the app was away long enough that it must ask for your fingerprint or PIN again. */
    fun shouldLock(awayMs: Long, externalActive: Boolean): Boolean = awayMs > (if (externalActive) EXTERNAL_MS else NORMAL_MS)
}
