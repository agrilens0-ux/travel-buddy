package com.travelmate.app.logic

import java.util.Locale

/**
 * "Keep my trail": a visible, time-limited background trail for emergencies or long walks, started ONLY by the user's tap.
 * It records positions on the phone (the same encrypted trail as Take me back) and keeps a ready-to-send position update.
 * Nothing is sent by the app on its own: a text message is opened with the words ready and the user presses send. (Sending text
 * messages silently is not allowed for apps on Google Play, and the app has no server by design.)
 */
object LiveShare {
    /** How long the trail runs, in minutes. It always ends by itself. */
    val CHOICES_MIN = listOf(60, 120, 240, 480)
    const val DEFAULT_MIN = 120
    const val INTERVAL_MS = 30_000L          // one GPS reading about every 30 seconds
    const val MIN_DISTANCE_M = 10f

    fun clampMinutes(m: Int): Int = if (m in CHOICES_MIN) m else DEFAULT_MIN

    fun label(min: Int): String = if (min % 60 == 0) "${min / 60} h" else "$min min"

    fun active(untilMs: Long, nowMs: Long): Boolean = untilMs > nowMs

    /** The time left, in words. */
    fun remaining(untilMs: Long, nowMs: Long): String {
        val left = ((untilMs - nowMs) / 60_000L).coerceAtLeast(0)
        return when {
            left >= 120 -> "${left / 60} h ${left % 60} min left"
            left >= 1 -> "$left min left"
            else -> "less than a minute left"
        }
    }

    /** The text for a trusted contact. [emergency] adds "I need help". Uses an OpenStreetMap link that opens in any browser. */
    fun updateBody(lat: Double, lon: Double, accuracyM: Float?, ageMinutes: Long, name: String, trailPoints: Int, emergency: Boolean): String {
        val l = String.format(Locale.US, "%.5f", lat); val o = String.format(Locale.US, "%.5f", lon)
        val who = if (name.isBlank()) "" else " This is $name."
        val acc = accuracyM?.let { ", accurate to about ${it.toInt()} m" } ?: ""
        val old = if (ageMinutes >= 5) " (position from $ageMinutes minutes ago)" else ""
        val trail = if (trailPoints >= 2) " My phone has been keeping my trail ($trailPoints points)." else ""
        val head = if (emergency) "I need help." else "Location update."
        return "$head$who My location: https://www.openstreetmap.org/?mlat=$l&mlon=$o#map=17/$l/$o ($l, $o$acc)$old.$trail Sent from Travel Buddy."
    }
}
