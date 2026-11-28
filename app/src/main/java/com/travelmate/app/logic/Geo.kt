package com.travelmate.app.logic

import java.net.URLEncoder
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {
    /** Straight-line distance over the earth's surface (haversine), in kilometres. */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0088
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dLat = p2 - p1; val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(p1) * cos(p2) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }

    fun format(km: Double): String = when {
        km < 1.0 && Math.round(km * 100) < 100 -> String.format(Locale.US, "%d m", (Math.round(km * 100) * 10).toInt().coerceAtLeast(10))
        km < 1.0 -> "1.0 km"                       // 0.9996 km must not read "1000 m"
        km < 10.0 -> String.format(Locale.US, "%.1f km", km)
        else -> String.format(Locale.US, "%d km", km.toInt())
    }

    fun validLat(v: Double) = v in -90.0..90.0
    fun validLon(v: Double) = v in -180.0..180.0

    /** Opens in any installed maps app (including offline ones) with a labelled pin. */
    fun geoUri(lat: Double, lon: Double, name: String): String =
        "geo:${"%.6f".format(Locale.US, lat)},${"%.6f".format(Locale.US, lon)}?q=" +
            "${"%.6f".format(Locale.US, lat)},${"%.6f".format(Locale.US, lon)}(${URLEncoder.encode(name, "UTF-8").replace("+", "%20")})"
}
