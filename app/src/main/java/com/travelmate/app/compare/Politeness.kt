package com.travelmate.app.compare

import com.travelmate.app.data.KeyValue

/**
 * The politeness rules of the live comparison, as a small state machine that remembers across app restarts (no evasion, ever):
 *  - at most [MAX_PER_HOUR] requests per site per hour on this phone;
 *  - a site that showed a robot or block page is left alone for [BLOCK_PAUSE_MS] (30 minutes) and is never retried;
 *  - at least [MIN_GAP_MS] between the start of two sites (see [StartGate]).
 * Time comes from [now] so tests can move it.
 */
class Politeness(private val kv: KeyValue, private val now: () -> Long = System::currentTimeMillis) {
    companion object {
        const val MAX_PER_HOUR = 3
        const val HOUR_MS = 3_600_000L
        const val BLOCK_PAUSE_MS = 30 * 60_000L
        const val MIN_GAP_MS = 1_500L
        const val PREFS = "tm_compare_polite"
    }

    /** May the site be requested right now? */
    sealed interface Gate {
        object Open : Gate
        /** 3 requests in the last hour: the next one is allowed at [retryAtMs]. */
        data class RateLimited(val retryAtMs: Long) : Gate
        /** The site refused (robot check): left alone until [untilMs]. */
        data class Blocked(val untilMs: Long) : Gate
    }

    private val lock = Any()
    private fun reqKey(site: String) = "req_$site"
    private fun blockKey(site: String) = "block_$site"

    private fun recent(site: String, t: Long): List<Long> =
        (kv.get(reqKey(site)) ?: "").split(',').mapNotNull { it.toLongOrNull() }.filter { t - it in 0 until HOUR_MS }

    fun gate(site: String): Gate = synchronized(lock) {
        val t = now()
        val until = kv.get(blockKey(site))?.toLongOrNull() ?: 0L
        if (until > t) return Gate.Blocked(until)
        val r = recent(site, t)
        if (r.size >= MAX_PER_HOUR) return Gate.RateLimited(r.min() + HOUR_MS)
        Gate.Open
    }

    /** Records one request to [site] (call right before the page is opened). */
    fun noteRequest(site: String) = synchronized(lock) {
        val t = now()
        kv.put(reqKey(site), (recent(site, t) + t).joinToString(","))
    }

    /** The site showed a block page: leave it alone for 30 minutes. Remembered after a restart. */
    fun noteBlocked(site: String) = synchronized(lock) { kv.put(blockKey(site), (now() + BLOCK_PAUSE_MS).toString()) }

    /**
     * A person just passed the site's check in the visible browser (see UnlockStore): the 30 minute pause of the block before is lifted for that
     * site. The 3 requests per hour limit is NOT touched, and a new block starts a new pause.
     */
    fun liftBlock(site: String) = synchronized(lock) { kv.put(blockKey(site), null) }

    /** How many requests the site got in the last hour. */
    fun requestsInLastHour(site: String): Int = synchronized(lock) { recent(site, now()).size }

    /** Minutes (rounded up) until the site may be requested again, 0 when it may be now. */
    fun minutesUntilOpen(site: String): Int = when (val g = gate(site)) {
        Gate.Open -> 0
        is Gate.RateLimited -> (((g.retryAtMs - now()) + 59_999) / 60_000).toInt().coerceAtLeast(1)
        is Gate.Blocked -> (((g.untilMs - now()) + 59_999) / 60_000).toInt().coerceAtLeast(1)
    }

    fun clear(sites: Collection<String>) = synchronized(lock) { sites.forEach { kv.put(reqKey(it), null); kv.put(blockKey(it), null) } }
}

/** Spaces the start of two sites by at least [Politeness.MIN_GAP_MS]. Pure: the caller does the waiting. */
class StartGate(private val gapMs: Long = Politeness.MIN_GAP_MS) {
    private var last = Long.MIN_VALUE / 2
    /** Milliseconds to wait before a site may start at time [t]; the start is recorded as happening after that wait. */
    @Synchronized fun reserve(t: Long): Long {
        val start = maxOf(t, last + gapMs)
        last = start
        return start - t
    }
}
