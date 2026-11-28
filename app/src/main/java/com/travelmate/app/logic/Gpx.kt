package com.travelmate.app.logic

import com.travelmate.app.data.Crumb
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Turns the walking trail into a GPX file, which Organic Maps, Google Earth and most hiking apps can open. */
object Gpx {
    private val iso = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** A single track with all points in time order, plus an optional start waypoint (e.g. the hotel). Needs at least one point. */
    fun build(crumbs: List<Crumb>, name: String = "Travel Buddy walk", waypoint: Pair<String, LatLon>? = null): String? {
        val pts = crumbs.filter { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 }.sortedBy { it.timeMillis }
        if (pts.isEmpty()) return null
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<gpx version=\"1.1\" creator=\"TravelMate\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
            waypoint?.let { (n, p) -> append("  <wpt lat=\"${num(p.lat)}\" lon=\"${num(p.lon)}\"><name>${esc(n)}</name></wpt>\n") }
            append("  <trk><name>${esc(name)}</name><trkseg>\n")
            pts.forEach { append("    <trkpt lat=\"${num(it.lat)}\" lon=\"${num(it.lon)}\"><time>${iso.format(Instant.ofEpochMilli(it.timeMillis))}</time></trkpt>\n") }
            append("  </trkseg></trk>\n</gpx>\n")
        }
    }

    private fun num(d: Double) = String.format(Locale.US, "%.6f", d)
}
