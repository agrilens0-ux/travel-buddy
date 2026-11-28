package com.travelmate.app.logic

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class LatLon(val lat: Double, val lon: Double)

/** Direction and position maths used by Take Me Back, the compass and the breadcrumb trail. All of it works with GPS alone, no internet. */
object Nav {
    /** The compass bearing from one point to another, 0 to 360 degrees clockwise from north. */
    fun bearing(from: LatLon, to: LatLon): Double {
        val p1 = Math.toRadians(from.lat); val p2 = Math.toRadians(to.lat); val dl = Math.toRadians(to.lon - from.lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun distanceM(a: LatLon, b: LatLon): Double = Geo.distanceKm(a.lat, a.lon, b.lat, b.lon) * 1000.0

    /** How far to turn to face the target: -180 to 180, positive means turn right. */
    fun turnAngle(heading: Double, bearingToTarget: Double): Double {
        var d = (bearingToTarget - heading) % 360.0
        if (d > 180) d -= 360; if (d < -180) d += 360
        return d
    }

    private val points = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    fun cardinal(bearing: Double): String = points[(((bearing % 360 + 360) % 360 + 22.5) / 45).toInt() % 8]

    /** "turn right a little", "keep going straight", "turn around"... */
    fun hint(turn: Double): String = when {
        abs(turn) < 15 -> "Keep going straight"
        abs(turn) > 150 -> "Turn around"
        turn > 0 -> if (turn < 60) "Bear right" else "Turn right"
        else -> if (turn > -60) "Bear left" else "Turn left"
    }

    /** 21.028500, 105.854200 */
    fun decimal(p: LatLon): String = "%.6f, %.6f".format(java.util.Locale.US, p.lat, p.lon)

    /** 21° 01' 42.6" N, 105° 51' 15.1" E */
    fun dms(p: LatLon): String {
        fun part(v: Double, pos: String, neg: String): String {
            // count in tenths of a second first, so rounding can never print 60.0 seconds or 60 minutes
            val tenths = Math.round(abs(v) * 3600.0 * 10.0); val d = tenths / 36000; val m = (tenths % 36000) / 600; val s = (tenths % 600) / 10.0
            return "%d° %02d' %04.1f\" %s".format(java.util.Locale.US, d, m, s, if (v >= 0) pos else neg)
        }
        return part(p.lat, "N", "S") + ", " + part(p.lon, "E", "W")
    }

    /** A link anyone can open in any maps app or browser. */
    fun shareText(name: String, p: LatLon): String = "$name: ${decimal(p)}\nhttps://www.openstreetmap.org/?mlat=${"%.6f".format(java.util.Locale.US, p.lat)}&mlon=${"%.6f".format(java.util.Locale.US, p.lon)}#map=17/${"%.5f".format(java.util.Locale.US, p.lat)}/${"%.5f".format(java.util.Locale.US, p.lon)}"
}

/** Safe places a traveller can ask to be taken back to. */
data class SafePlace(val name: String, val kind: String, val at: LatLon, val primary: Boolean = false)

object SafePlaces {
    val KINDS = listOf("hotel", "airport", "safe", "parking", "other")
    fun kindLabel(k: String) = when (k) { "hotel" -> "Hotel"; "airport" -> "Airport"; "safe" -> "Safe place"; "parking" -> "Parking"; else -> "Place" }

    /** The place "Take me back" should aim for: your main hotel, otherwise the nearest hotel, airport or safe place, otherwise the nearest of anything saved. */
    fun choose(places: List<SafePlace>, here: LatLon?): SafePlace? {
        places.firstOrNull { it.primary }?.let { return it }
        val safe = places.filter { it.kind in setOf("hotel", "airport", "safe") }.ifEmpty { places }
        if (safe.isEmpty()) return null
        return if (here == null) safe.first() else safe.minByOrNull { Nav.distanceM(here, it.at) }
    }
}

/** The trail of breadcrumbs left while walking, used to retrace your steps when there is no map and no signal. */
object Trail {
    const val MAX_POINTS = 3000
    const val MIN_STEP_M = 10.0

    /** Whether a new GPS fix is far enough from the last crumb to be worth keeping (and good enough to trust). */
    fun shouldRecord(last: LatLon?, now: LatLon, accuracyM: Float?): Boolean {
        if (accuracyM != null && accuracyM > 40f) return false
        return last == null || Nav.distanceM(last, now) >= MIN_STEP_M
    }

    /**
     * The next point to walk to when retracing your steps. [crumbs] are oldest first. It finds the crumb nearest to you, then
     * walks back along the trail to the first one at least [minStepM] away, so you always get a clear direction to follow.
     * Returns null when there is no trail. When you reach the start it returns the very first crumb.
     */
    fun retraceTarget(crumbs: List<LatLon>, here: LatLon, minStepM: Double = 25.0): LatLon? {
        if (crumbs.isEmpty()) return null
        val nearest = crumbs.indices.minByOrNull { Nav.distanceM(here, crumbs[it]) }!!
        var i = nearest
        while (i > 0 && Nav.distanceM(here, crumbs[i]) < minStepM) i--
        return crumbs[i]
    }

    /** Total distance along the trail, in metres. */
    fun length(crumbs: List<LatLon>): Double = crumbs.zipWithNext().sumOf { (a, b) -> Nav.distanceM(a, b) }
}
