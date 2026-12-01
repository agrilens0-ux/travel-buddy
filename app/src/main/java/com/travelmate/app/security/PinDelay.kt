package com.travelmate.app.security

/**
 * Brute-force delay for the app PIN (pure, no Android). After [FREE_TRIES] wrong tries in a row, PIN input is locked for an escalating
 * time: 30 s, 1 min, 5 min, 15 min, then 30 min for every further wrong try. A correct PIN resets it.
 *
 * It is separate from the optional "erase after N wrong tries" counter: that one keeps counting wrong tries as before and erases when
 * its limit is reached (even before or during a delay); a delay never counts as a wrong try.
 *
 * Limits (documented in docs/KNOWN-LIMITS.md): the state is kept in app settings, so someone who can wipe the app's data or the phone
 * is not slowed (but then the encrypted data is gone as well). The wait is measured with the phone's uptime clock; after a restart,
 * which resets that clock, the wall clock is used instead, and a wall clock set backwards never shortens the wait.
 */
object PinDelay {
    const val FREE_TRIES = 5
    val SCHEDULE_MS = longArrayOf(30_000L, 60_000L, 300_000L, 900_000L, 1_800_000L)

    /** The wait that starts after the [attempts]-th wrong try in a row (0 = none). */
    fun delayFor(attempts: Int): Long =
        if (attempts < FREE_TRIES) 0L else SCHEDULE_MS[minOf(attempts - FREE_TRIES, SCHEDULE_MS.size - 1)]

    /** What is saved: the wrong tries so far, how long the current wait is and the two clocks when it began. */
    data class State(val attempts: Int = 0, val durationMs: Long = 0L, val wallAt: Long = 0L, val elapsedAt: Long = 0L)

    fun afterWrong(s: State, wallNow: Long, elapsedNow: Long): State {
        val n = s.attempts + 1
        return State(n, delayFor(n), wallNow, elapsedNow)
    }

    fun afterCorrect(): State = State()

    /** Milliseconds still to wait (0 = input is open). */
    fun remainingMs(s: State, wallNow: Long, elapsedNow: Long): Long {
        if (s.durationMs <= 0L) return 0L
        val passed = if (elapsedNow >= s.elapsedAt) elapsedNow - s.elapsedAt           // same boot: the uptime clock cannot be changed by the user
        else if (wallNow >= s.wallAt) wallNow - s.wallAt                                // restarted: fall back to the wall clock
        else 0L                                                                         // restarted and the clock moved back: wait in full
        return (s.durationMs - passed).coerceIn(0L, s.durationMs)
    }

    /** "30 seconds", "4 minutes 10 seconds" for the lock screen. */
    fun describe(ms: Long): String {
        val total = (ms + 999) / 1000
        if (total <= 0) return "0 seconds"
        val m = total / 60; val sec = total % 60
        fun u(n: Long, w: String) = "$n $w" + if (n == 1L) "" else "s"
        return when { m == 0L -> u(sec, "second"); sec == 0L -> u(m, "minute"); else -> u(m, "minute") + " " + u(sec, "second") }
    }
}
