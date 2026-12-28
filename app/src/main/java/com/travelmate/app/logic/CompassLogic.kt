package com.travelmate.app.logic

/** Pure maths and wording for the Compass page. No Android needed, so it can be tested. */
object CompassLogic {
    /** Any angle turned into 0 up to (not including) 360. */
    fun normalize(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /** "N", "NE", "E"... for a heading in degrees. */
    fun word(deg: Double): String = Nav.cardinal(normalize(deg))

    /** The whole degrees shown to the user, 0 to 359 (359.6 rounds to 0, never 360). */
    fun wholeDegrees(deg: Double): Int = Math.round(normalize(deg)).toInt() % 360

    /** "NE 47°" */
    fun headingText(deg: Double): String {
        val d = wholeDegrees(deg)
        return "${word(d.toDouble())} $d°"
    }

    /** Whether to ask the user to move the phone in a figure 8. [accuracy] is Android's SensorManager.SENSOR_STATUS_* (0 unreliable, 1 low, 2 medium, 3 high). */
    fun needsCalibration(accuracy: Int): Boolean = accuracy in 0..1

    /** "21.028500, 105.854200" (same as Nav.decimal). */
    fun positionText(lat: Double, lon: Double): String = Nav.decimal(LatLon(lat, lon))

    /** "123 m" or "not known" when there is no altitude. */
    fun altitudeText(altitudeM: Double?): String = if (altitudeM == null) "not known" else "${Math.round(altitudeM)} m"

    /** The turn needed to move the dial smoothly: the shortest way round, -180 to 180. */
    fun shortestTurn(from: Double, to: Double): Double {
        var d = (to - from) % 360.0
        if (d > 180) d -= 360
        if (d < -180) d += 360
        return d
    }

    /** Smooths jittery readings: moves [fraction] of the way from [previous] to [next]. */
    fun smooth(previous: Double?, next: Double, fraction: Double = 0.2): Double =
        if (previous == null) normalize(next) else normalize(previous + fraction * shortestTurn(previous, next))
}
