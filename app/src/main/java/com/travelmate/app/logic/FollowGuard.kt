package com.travelmate.app.logic

/**
 * "Follow me" keeps the screen on and the GPS busy, which drains the battery. Two guards stop it from running for nothing:
 * [StillWatch] notices you have stopped (a coffee, a shop, a taxi that never came) and [FollowGuard.battery] looks at the charge.
 */
class StillWatch(private val radiusM: Double = RADIUS_M, private val stillAfterMs: Long = STILL_AFTER_MS) {
    private var anchor: LatLon? = null
    private var since = 0L

    /** Call with every new position. A move of more than the radius from the resting spot starts the clock again. */
    fun update(p: LatLon, nowMs: Long) {
        val a = anchor
        if (a == null || Nav.distanceM(a, p) > radiusM) { anchor = p; since = nowMs }
    }

    /**
     * True once you have stayed within the radius for the whole waiting time. Asked on a timer, not only when a position arrives, because
     * a phone that is not moving often sends no new positions at all. Before the first position nothing is known, so the answer is false.
     */
    fun isStill(nowMs: Long): Boolean = anchor != null && nowMs - since >= stillAfterMs

    fun reset() { anchor = null; since = 0L }

    companion object {
        const val RADIUS_M = 25.0
        const val STILL_AFTER_MS = 10 * 60_000L
    }
}

/**
 * The on/off switch of "Take me back". When it is off nothing runs: no GPS, no compass, no breadcrumbs, no screen-awake lock.
 * (This feature has no background service: it only runs while its screen is open. The switch is remembered, so it stays off next time.)
 */
data class BackState(val enabled: Boolean = true, val recording: Boolean = false, val retrace: Boolean = false) {
    /** Whether the live position and compass should be listened to. */
    val liveGps: Boolean get() = enabled
    /** Whether a new breadcrumb may be saved. Needs the feature on AND the user's own breadcrumb switch on. */
    val mayRecord: Boolean get() = enabled && recording
    /** Everything stops: guidance, breadcrumbs and retracing. */
    fun turnedOff() = BackState(enabled = false, recording = false, retrace = false)
    fun turnedOn() = copy(enabled = true)
}

object FollowGuard {
    enum class Battery { OK, SAVE, STOP }

    const val SAVE_AT = 15
    const val STOP_AT = 5

    /**
     * OK: nothing to do. SAVE: let the screen turn off (the phone still guides by GPS and voice). STOP: stop following to keep the phone alive
     * for a call or a taxi. Charging, or an unknown level, is always OK.
     */
    fun battery(percent: Int?, charging: Boolean): Battery = when {
        charging || percent == null || percent < 0 -> Battery.OK
        percent <= STOP_AT -> Battery.STOP
        percent <= SAVE_AT -> Battery.SAVE
        else -> Battery.OK
    }
}
