package com.travelmate.app.logic

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * "Way back": when the phone is OFFLINE and far from the saved hotel, it offers the offline map with a line to the hotel, the distance, a compass
 * arrow and the trail of where you came from. Pure rules here (no Android classes, unit-tested). GPS needs no internet; the position never leaves the phone.
 */
object WayBack {
    /** The choices in Settings, in km. 0 = off. */
    val CHOICES = listOf(0, 2, 5, 10, 30)
    const val DEFAULT_KM = 5
    /** Back within this distance of the hotel = arrived, the watching stops. */
    const val ARRIVED_M = 300.0
    /** A position older than this is not trusted to say "you are far away". */
    const val MAX_FIX_AGE_MS = 30 * 60_000L
    /** An alert dismissed with "Later" stays quiet this long. */
    const val QUIET_MS = 60 * 60_000L

    fun label(km: Int) = if (km <= 0) "Off" else "$km km"
    fun valid(km: Int) = km in CHOICES

    data class Check(val distanceM: Double, val alert: Boolean, val arrived: Boolean, val reason: String)

    /**
     * Should the calm "way back" offer show now? Only when the phone is offline, the switch is on, a hotel with a position is saved, the
     * position is recent and clearly beyond the chosen distance (the position error is added to the distance so a rough fix cannot cause a false alarm).
     */
    fun check(online: Boolean, thresholdKm: Int, hotel: LatLon?, here: LatLon?, accuracyM: Float?, fixAgeMs: Long, quietUntilMs: Long = 0L, nowMs: Long = 0L): Check {
        if (thresholdKm <= 0) return Check(0.0, false, false, "off")
        if (hotel == null) return Check(0.0, false, false, "no hotel")
        if (here == null) return Check(0.0, false, false, "no position")
        val d = Nav.distanceM(here, hotel)
        val arrived = d <= ARRIVED_M
        if (fixAgeMs > MAX_FIX_AGE_MS) return Check(d, false, arrived, "old position")
        if (online) return Check(d, false, arrived, "online")
        if (nowMs < quietUntilMs) return Check(d, false, arrived, "later")
        val margin = (accuracyM ?: 0f).coerceAtMost(500f).toDouble()
        return Check(d, d - margin > thresholdKm * 1000.0, arrived, if (d - margin > thresholdKm * 1000.0) "far and offline" else "near")
    }

    /** Generic words for the lock screen are in PrivateNotif; this is the line shown once the phone is unlocked. */
    fun bannerText(distanceM: Double) = "You are ${distanceText(distanceM)} from your hotel. Open the way back"

    fun distanceText(m: Double): String = if (m < 1000) "${(Math.round(m / 10.0) * 10).toInt()} m" else if (m < 10_000) "%.1f km".format(java.util.Locale.US, m / 1000.0) else "${Math.round(m / 1000.0)} km"

    /** The sentence on the Way back screen about the map, honest about what is saved. */
    fun coverageText(hereCovered: Boolean, hotelCovered: Boolean, online: Boolean): String = when {
        hereCovered && hotelCovered -> "Map saved on this phone."
        online -> "Part of this map is not saved, so it loads from the internet while you are online."
        hotelCovered -> "No map is saved where you are now, so the map around you is blank. The arrow, distance and your trail still work."
        else -> "No map is saved for this area. Get ready for this trip saves one while you have Wi-Fi. The arrow, distance and your trail still work."
    }

    /**
     * The camera box [south, west, north, east] that shows both points with a margin, or just the hotel when the position is unknown.
     * A box of zero size is widened so the map never zooms to infinity.
     */
    fun fitBox(hotel: LatLon, here: LatLon?, marginFraction: Double = 0.25): DoubleArray {
        if (here == null) return doubleArrayOf(hotel.lat - 0.01, hotel.lon - 0.01, hotel.lat + 0.01, hotel.lon + 0.01)
        var s = min(hotel.lat, here.lat); var n = max(hotel.lat, here.lat)
        var w = min(hotel.lon, here.lon); var e = max(hotel.lon, here.lon)
        val minSpan = 0.004
        if (n - s < minSpan) { val c = (n + s) / 2; s = c - minSpan / 2; n = c + minSpan / 2 }
        if (e - w < minSpan) { val c = (e + w) / 2; w = c - minSpan / 2; e = c + minSpan / 2 }
        val dLat = (n - s) * marginFraction; val dLon = (e - w) * marginFraction
        return doubleArrayOf(s - dLat, w - dLon, n + dLat, e + dLon)
    }

    /** True when a box [south, west, north, east] covers the point. */
    fun covers(boxes: List<DoubleArray>, p: LatLon): Boolean = boxes.any { OfflineCoverage.inside(it, p.lat, p.lon) }

    /**
     * Drawing without a map: projects points around [hotel] and [here] into a square of [size] units (x right, y down, north up), so the
     * plain screen can draw the trail, the hotel and the position. Returns pairs of (x, y). Uses a flat local scale, fine for a few tens of km.
     */
    fun project(points: List<LatLon>, centre: LatLon, metersPerUnit: Double, size: Double): List<Pair<Double, Double>> {
        val kLat = 111_320.0
        val kLon = 111_320.0 * cos(Math.toRadians(centre.lat.coerceIn(-80.0, 80.0)))
        return points.map { p -> (size / 2 + (p.lon - centre.lon) * kLon / metersPerUnit) to (size / 2 - (p.lat - centre.lat) * kLat / metersPerUnit) }
    }

    /** Metres per drawing unit that fits every point inside the square with a margin. */
    fun scaleFor(points: List<LatLon>, centre: LatLon, size: Double): Double {
        val kLat = 111_320.0
        val kLon = 111_320.0 * cos(Math.toRadians(centre.lat.coerceIn(-80.0, 80.0)))
        val far = points.maxOfOrNull { max(abs(it.lat - centre.lat) * kLat, abs(it.lon - centre.lon) * kLon) } ?: 100.0
        return max(far, 50.0) * 2 * 1.2 / size
    }

    /** Thins a long trail to at most [max] points (keeps first and last) so drawing stays fast. */
    fun thin(trail: List<LatLon>, max: Int = 300): List<LatLon> {
        if (trail.size <= max || max < 2) return trail
        val step = (trail.size - 1).toDouble() / (max - 1)
        return (0 until max).map { trail[Math.round(it * step).toInt().coerceAtMost(trail.size - 1)] }
    }

    /**
     * Rough walking time is NOT shown: there is no road data in this version. The straight line is "as the crow flies".
     * (See docs/OFFLINE-ROUTING-SPIKE.md for the road-routing upgrade path.)
     */
    const val STRAIGHT_LINE_NOTE = "The line is straight, as the crow flies. Roads may differ, so follow real roads and your trail."

    /** The setting for how often the background watcher asks the GPS: calm on battery. */
    const val WATCH_INTERVAL_MS = 3 * 60_000L
    const val WATCH_MIN_DISTANCE_M = 250f

    /** The watcher keeps running only while a trip is on (or has no dates) and the switch is on. */
    fun shouldWatch(thresholdKm: Int, watchWhenClosed: Boolean, hasHotelCoords: Boolean, tripStillOn: Boolean): Boolean =
        thresholdKm > 0 && watchWhenClosed && hasHotelCoords && tripStillOn
}
