package com.travelmate.app.logic

import java.util.Locale

/** One saved place as written in or read from a GPX or KML file. */
data class PlacePoint(val name: String, val lat: Double, val lon: Double, val note: String = "")

/**
 * Saved places as GPX (waypoints) and KML (placemarks): the two files Organic Maps, Google Earth and most map apps import and export.
 * Reading is forgiving (any tag order, entities, CDATA) and skips anything without a valid position.
 */
object PlaceFile {
    const val MAX_POINTS = 2000
    const val MAX_BYTES = 2_000_000

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun unesc(s: String): String {
        val t = s.trim().let { if (it.startsWith("<![CDATA[") && it.endsWith("]]>")) it.substring(9, it.length - 3) else it }
        return t.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&").trim()
    }
    private fun num(d: Double) = String.format(Locale.US, "%.6f", d)
    private fun valid(p: PlacePoint) = Geo.validLat(p.lat) && Geo.validLon(p.lon) && !(p.lat == 0.0 && p.lon == 0.0 && p.name.isBlank())

    fun gpx(points: List<PlacePoint>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"TravelMate\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        points.filter(::valid).forEach {
            append("  <wpt lat=\"${num(it.lat)}\" lon=\"${num(it.lon)}\"><name>${esc(it.name)}</name>")
            if (it.note.isNotBlank()) append("<desc>${esc(it.note)}</desc>")
            append("</wpt>\n")
        }
        append("</gpx>\n")
    }

    fun kml(points: List<PlacePoint>, title: String = "Travel Buddy places"): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document><name>${esc(title)}</name>\n")
        points.filter(::valid).forEach {
            append("  <Placemark><name>${esc(it.name)}</name>")
            if (it.note.isNotBlank()) append("<description>${esc(it.note)}</description>")
            append("<Point><coordinates>${num(it.lon)},${num(it.lat)},0</coordinates></Point></Placemark>\n")
        }
        append("</Document></kml>\n")
    }

    /**
     * Elements named [name] as (attributes, body). Linear time: a hostile file with thousands of unclosed tags
     * cannot make the lazy regexes rescan the whole text each time. Bodies are capped at 20 000 characters.
     */
    internal fun elements(xml: String, name: String): Sequence<Pair<String, String>> = sequence {
        var i = 0
        var noClose = false
        val open = "<$name"; val close = "</$name>"
        while (true) {
            val s = xml.indexOf(open, i, ignoreCase = true)
            if (s < 0) return@sequence
            val after = s + open.length
            val c = xml.getOrNull(after)
            if (c == null || !(c.isWhitespace() || c == '>' || c == '/')) { i = after; continue }
            val gt = xml.indexOf('>', after)
            if (gt < 0) return@sequence
            val attrs = xml.substring(after, gt)
            if (attrs.endsWith("/")) { yield(attrs to ""); i = gt + 1; continue }
            val e = if (noClose) -1 else xml.indexOf(close, gt + 1, ignoreCase = true)
            if (e < 0) { noClose = true; i = gt + 1; continue }
            yield(attrs to xml.substring(gt + 1, minOf(e, gt + 1 + 20_000)))
            i = e + close.length
        }
    }

    private val attr = { n: String -> Regex("\\b$n\\s*=\\s*[\"']([^\"']*)[\"']") }
    private val latRe = attr("lat"); private val lonRe = attr("lon")
    private fun tag(body: String, t: String) = elements(body, t).firstOrNull { it.second.isNotEmpty() || !it.first.endsWith("/") }?.second?.let(::unesc).orEmpty()

    /** Waypoints of a GPX file. Tracks and routes are ignored. */
    fun parseGpx(xml: String): List<PlacePoint> {
        if (xml.length > MAX_BYTES) return emptyList()
        val out = ArrayList<PlacePoint>()
        for ((attrs, body) in elements(xml, "wpt")) {
            val lat = latRe.find(attrs)?.groupValues?.get(1)?.trim()?.toDoubleOrNull() ?: continue
            val lon = lonRe.find(attrs)?.groupValues?.get(1)?.trim()?.toDoubleOrNull() ?: continue
            val p = PlacePoint(tag(body, "name").take(80).ifBlank { "Imported place" }, lat, lon, tag(body, "desc").take(240))
            if (valid(p)) out += p
            if (out.size >= MAX_POINTS) break
        }
        return out
    }

    /** Point placemarks of a KML file (lines and areas are ignored). KML writes longitude first. */
    fun parseKml(xml: String): List<PlacePoint> {
        if (xml.length > MAX_BYTES) return emptyList()
        val out = ArrayList<PlacePoint>()
        for ((_, body) in elements(xml, "Placemark")) {
            val point = elements(body, "Point").firstOrNull()?.second ?: continue
            val c = tag(point, "coordinates").split(',', ' ', '\n', '\t').filter { it.isNotBlank() }.mapNotNull { it.toDoubleOrNull() }
            if (c.size < 2) continue
            val p = PlacePoint(tag(body, "name").take(80).ifBlank { "Imported place" }, c[1], c[0], tag(body, "description").take(240))
            if (valid(p)) out += p
            if (out.size >= MAX_POINTS) break
        }
        return out
    }

    /** Reads either format, decided by what the file contains. Empty list if it is neither. */
    fun parseAny(text: String): List<PlacePoint> = when {
        "<kml" in text.take(2000).lowercase() || "<Placemark" in text -> parseKml(text)
        "<gpx" in text.take(2000).lowercase() -> parseGpx(text)
        else -> emptyList()
    }

    /** Drops points already saved (same name within 30 m) so importing the same file twice adds nothing. */
    fun newOnly(incoming: List<PlacePoint>, existing: List<PlacePoint>): List<PlacePoint> = incoming.filter { n ->
        existing.none { e -> e.name.equals(n.name, true) && Geo.distanceKm(e.lat, e.lon, n.lat, n.lon) < 0.03 }
    }.distinctBy { it.name.lowercase() + "|" + num(it.lat) + "|" + num(it.lon) }
}

/** Finds saved places by name for the search box on the Maps page. Works with no internet. */
object PlaceSearch {
    /** Places whose name contains every word of [query] (ignoring case), best first: names that start with the query come before the rest. */
    fun filter(points: List<PlacePoint>, query: String, limit: Int = 6): List<PlacePoint> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return points.filter { p -> val n = p.name.lowercase(); words.all { it in n } }
            .sortedBy { if (it.name.lowercase().startsWith(words[0])) 0 else 1 }.take(limit)
    }
}
