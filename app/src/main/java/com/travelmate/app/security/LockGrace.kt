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

    /** How long the app may be away before it locks. The person chooses it in Settings (see [CHOICES]); 30 seconds until they do. */
    @Volatile var normalMs: Long = NORMAL_MS
    val CHOICES = listOf(NORMAL_MS, 2 * 60_000L, 5 * 60_000L, 15 * 60_000L)
    fun label(ms: Long): String = if (ms < 60_000L) "${ms / 1000} seconds" else "${ms / 60_000} minutes"

    private const val PREFS = "tm_lock"
    fun load(ctx: android.content.Context) {
        val v = ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getLong("grace_ms", NORMAL_MS)
        normalMs = if (v in CHOICES) v else NORMAL_MS          // anything unexpected falls back to the safe default
    }
    fun save(ctx: android.content.Context, ms: Long) {
        ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putLong("grace_ms", ms).apply()
        normalMs = ms
    }

    @Volatile private var externalUntil = 0L

    /** Call just before opening the camera, a picker, a settings page or another app on the traveller's behalf. */
    fun expectExternal(now: Long = SystemClock.elapsedRealtime()) { externalUntil = now + EXTERNAL_MS }

    fun externalActive(now: Long = SystemClock.elapsedRealtime()) = now < externalUntil

    /** True when the app was away long enough that it must ask for your fingerprint or PIN again. */
    fun shouldLock(awayMs: Long, externalActive: Boolean): Boolean = awayMs > (if (externalActive) EXTERNAL_MS else maxOf(normalMs, 0L))
}
