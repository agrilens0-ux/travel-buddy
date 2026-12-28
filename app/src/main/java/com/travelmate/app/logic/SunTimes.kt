package com.travelmate.app.logic

import java.time.LocalDate
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Sunrise and sunset for a place and a day. Standard NOAA solar calculator maths, no internet. */
object SunTimes {
    /** The times are null when the sun does not rise or set that day; [note] then says why. */
    data class Day(val sunriseUtcMillis: Long?, val sunsetUtcMillis: Long?, val note: String? = null)

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun centuries(jd: Double) = (jd - 2451545.0) / 36525.0

    private fun meanLongSun(t: Double) = ((280.46646 + t * (36000.76983 + 0.0003032 * t)) % 360.0 + 360.0) % 360.0
    private fun meanAnomalySun(t: Double) = 357.52911 + t * (35999.05029 - 0.0001537 * t)
    private fun eccentricity(t: Double) = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)

    private fun obliquity(t: Double): Double {
        val mean = 23.0 + (26.0 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0
        return mean + 0.00256 * cos(rad(125.04 - 1934.136 * t))
    }

    private fun equationOfTime(t: Double): Double {
        val e = obliquity(t)
        val l0 = rad(meanLongSun(t))
        val ecc = eccentricity(t)
        val m = rad(meanAnomalySun(t))
        val y = tan(rad(e) / 2).let { it * it }
        val eq = y * sin(2 * l0) - 2 * ecc * sin(m) + 4 * ecc * y * sin(m) * cos(2 * l0) - 0.5 * y * y * sin(4 * l0) - 1.25 * ecc * ecc * sin(2 * m)
        return 4.0 * deg(eq)
    }

    private fun declination(t: Double): Double {
        val m = rad(meanAnomalySun(t))
        val c = sin(m) * (1.914602 - t * (0.004817 + 0.000014 * t)) + sin(2 * m) * (0.019993 - 0.000101 * t) + sin(3 * m) * 0.000289
        val apparent = meanLongSun(t) + c - 0.00569 - 0.00478 * sin(rad(125.04 - 1934.136 * t))
        return deg(asin(sin(rad(obliquity(t))) * sin(rad(apparent))))
    }

    /** Minutes after 00:00 UTC of the day starting at [jd0]. Null when there is no event; [polar][0] is then 1 (sun never sets) or -1 (never rises). */
    private fun eventMinutes(jd0: Double, lat: Double, lon: Double, rising: Boolean, polar: IntArray): Double? {
        var minutes = 720.0
        repeat(2) {
            val t = centuries(jd0 + minutes / 1440.0)
            val dec = rad(declination(t))
            val la = rad(lat)
            val cosH = cos(rad(90.833)) / (cos(la) * cos(dec)) - tan(la) * tan(dec)
            if (cosH > 1.0) { polar[0] = -1; return null }
            if (cosH < -1.0) { polar[0] = 1; return null }
            var h = acos(cosH)
            if (!rising) h = -h
            minutes = 720.0 - 4.0 * (lon + deg(h)) - equationOfTime(t)
        }
        return minutes
    }

    /** Sunrise and sunset for [lat], [lon] (east is positive) on [date], the calendar day at that place. */
    fun compute(lat: Double, lon: Double, date: LocalDate): Day {
        val jd0 = date.toEpochDay() + 2440587.5     // Julian day at 00:00 UTC
        val dayStart = date.toEpochDay() * 86_400_000L
        val polar = IntArray(1)
        val rise = eventMinutes(jd0, lat, lon, true, polar)
        val set = eventMinutes(jd0, lat, lon, false, polar)
        if (rise == null || set == null) {
            return Day(null, null, if (polar[0] > 0) "The sun does not set today." else "The sun does not rise today.")
        }
        return Day(dayStart + Math.round(rise * 60_000.0), dayStart + Math.round(set * 60_000.0))
    }
}
