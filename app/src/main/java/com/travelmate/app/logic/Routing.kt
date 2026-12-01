package com.travelmate.app.logic

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

class RoutingException(message: String) : Exception(message)

data class RouteStep(val text: String, val distanceM: Double, val at: LatLon)

/** A route kept on the phone: the line to draw, the turn-by-turn steps, and the totals. Once saved it works with no internet. */
data class Route(
    val name: String, val mode: String, val distanceM: Double, val durationS: Double,
    val points: List<LatLon>, val steps: List<RouteStep>, val savedAt: Long,
)

/**
 * Directions inside the app. A route is asked for once, while online, from the free OpenStreetMap routing service (it receives only the start
 * and end points). The answer is saved, drawn on the map, and followed with the phone's GPS, which needs no internet. It cannot work out a NEW
 * route offline: if you leave the saved route, ask again when you have a connection.
 */
object Routing {
    const val WALK = "walk"
    const val DRIVE = "drive"

    fun url(mode: String, from: LatLon, to: LatLon): String {
        val base = if (mode == WALK) "https://routing.openstreetmap.de/routed-foot/route/v1/foot/" else "https://routing.openstreetmap.de/routed-car/route/v1/driving/"
        return base + String.format(Locale.US, "%.6f,%.6f;%.6f,%.6f", from.lon, from.lat, to.lon, to.lat) + "?overview=full&geometries=geojson&steps=true"
    }

    /** Short trips are walked, longer ones driven, unless the traveller chooses. */
    fun defaultMode(straightLineM: Double): String = if (straightLineM <= 2500.0) WALK else DRIVE

    private fun turn(modifier: String?): String = when (modifier) {
        "left" -> "Turn left"; "right" -> "Turn right"; "slight left" -> "Bear left"; "slight right" -> "Bear right"
        "sharp left" -> "Turn sharp left"; "sharp right" -> "Turn sharp right"; "straight" -> "Continue straight"; "uturn" -> "Make a U-turn"
        else -> "Continue"
    }

    private fun compass(bearing: Double?): String? {
        if (bearing == null) return null
        val names = listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")
        return names[(((bearing % 360) + 360) % 360 / 45.0 + 0.5).toInt() % 8]
    }

    /** One plain sentence for a step, from the maneuver the routing service describes. */
    fun instruction(type: String, modifier: String?, street: String, exit: Int?, bearing: Double? = null): String {
        val name = street.trim()
        val onto = if (name.isEmpty()) "" else " onto $name"
        val on = if (name.isEmpty()) "" else " on $name"
        return when (type) {
            "depart" -> (compass(bearing)?.let { "Head $it" } ?: "Start") + on
            "arrive" -> when (modifier) { "left" -> "Your destination is on the left"; "right" -> "Your destination is on the right"; else -> "You have arrived" }
            "roundabout", "rotary", "roundabout turn" -> if (exit != null) "At the roundabout, take exit $exit$onto" else "Go around the roundabout and leave it$onto"
            "continue" -> if (modifier == null || modifier == "straight") "Continue straight$on" else turn(modifier) + onto
            "new name" -> "Continue$on"
            "merge" -> "Merge$onto"
            "on ramp" -> "Take the ramp$onto"
            "off ramp" -> "Take the exit$onto"
            "fork" -> (if (modifier?.contains("left") == true) "Keep left" else if (modifier?.contains("right") == true) "Keep right" else "Keep straight") + onto
            "end of road" -> turn(modifier) + " at the end of the road" + onto
            else -> turn(modifier) + onto
        }
    }

    /** Reads the routing answer. Throws [RoutingException] with a plain message when there is no route. */
    fun parse(json: String, name: String, mode: String, now: Long): Route {
        val root = try { JSONObject(json) } catch (e: JSONException) { throw RoutingException("The routing service sent a reply the app could not read.") }
        if (root.optString("code") != "Ok") throw RoutingException(if (root.optString("code") == "NoRoute") "No route was found between these two places." else "The routing service could not find a route.")
        val r = root.optJSONArray("routes")?.optJSONObject(0) ?: throw RoutingException("No route was found between these two places.")
        val coords = r.optJSONObject("geometry")?.optJSONArray("coordinates") ?: throw RoutingException("The route had no line to draw.")
        val points = ArrayList<LatLon>(coords.length())
        for (i in 0 until coords.length()) { val c = coords.optJSONArray(i) ?: continue; if (c.length() >= 2) { val la = c.optDouble(1, Double.NaN); val lo = c.optDouble(0, Double.NaN); if (Geo.validLat(la) && Geo.validLon(lo)) points += LatLon(la, lo) } }
        if (points.size < 2) throw RoutingException("The route was too short to follow.")
        val line = simplify(points)
        val steps = ArrayList<RouteStep>()
        val legs = r.optJSONArray("legs") ?: JSONArray()
        for (l in 0 until legs.length()) {
            val ss = legs.optJSONObject(l)?.optJSONArray("steps") ?: continue
            for (i in 0 until ss.length()) {
                val s = ss.optJSONObject(i) ?: continue
                val m = s.optJSONObject("maneuver") ?: continue
                val loc = m.optJSONArray("location") ?: continue
                val sla = loc.optDouble(1, Double.NaN); val slo = loc.optDouble(0, Double.NaN)
                if (!Geo.validLat(sla) || !Geo.validLon(slo)) continue
                val exit = if (m.has("exit")) m.optInt("exit") else null
                val bearing = if (m.has("bearing_after")) m.optDouble("bearing_after") else null
                steps += RouteStep(
                    instruction(m.optString("type"), m.optString("modifier").ifEmpty { null }, s.optString("name"), exit, bearing),
                    s.optDouble("distance", 0.0), LatLon(sla, slo),
                )
            }
        }
        return Route(name, mode, r.optDouble("distance", 0.0), r.optDouble("duration", 0.0), line, steps, now)
    }

    fun distanceText(m: Double): String {
        val rounded = Math.round(m / 10.0) * 10          // 118 m -> "120 m"; 999.6 m must not read "1000 m"
        return if (m < 1000 && rounded < 1000) "${rounded.coerceAtLeast(0)} m" else String.format(Locale.US, "%.1f km", m / 1000.0)
    }

    fun durationText(s: Double): String {
        val min = Math.round(s / 60.0).toInt().coerceAtLeast(1)
        return if (min < 60) "$min min" else if (min % 60 == 0) "${min / 60} h" else "${min / 60} h ${min % 60} min"
    }

    /** The most points a saved route keeps. A 500 km drive has tens of thousands; the phone only needs the shape of the road. */
    const val MAX_POINTS = 1500

    /**
     * Fewer points, same road: Douglas-Peucker with a growing tolerance (2 m, 4 m, 8 m...) until at most [maxPoints] remain. The first and last points
     * are always kept. Short routes are returned unchanged. A long route keeps the phone quick (saving, drawing and following all scale with it).
     */
    fun simplify(points: List<LatLon>, maxPoints: Int = MAX_POINTS): List<LatLon> {
        val n = points.size
        if (n <= maxPoints || n < 3) return points
        val kx = Math.cos(Math.toRadians(points[0].lat)) * 111_320.0; val ky = 110_540.0
        val xs = DoubleArray(n) { (points[it].lon - points[0].lon) * kx }; val ys = DoubleArray(n) { (points[it].lat - points[0].lat) * ky }
        var tolerance = 2.0
        while (true) {
            val keep = BooleanArray(n); keep[0] = true; keep[n - 1] = true
            val stack = ArrayList<IntArray>(); stack.add(intArrayOf(0, n - 1))
            while (stack.isNotEmpty()) {
                val seg = stack.removeAt(stack.size - 1); val a = seg[0]; val b = seg[1]
                if (b - a < 2) continue
                val dx = xs[b] - xs[a]; val dy = ys[b] - ys[a]; val len2 = dx * dx + dy * dy
                var far = -1; var farD = tolerance
                for (i in a + 1 until b) {
                    val t = if (len2 == 0.0) 0.0 else (((xs[i] - xs[a]) * dx + (ys[i] - ys[a]) * dy) / len2).coerceIn(0.0, 1.0)
                    val d = Math.hypot(xs[i] - (xs[a] + t * dx), ys[i] - (ys[a] + t * dy))
                    if (d > farD) { farD = d; far = i }
                }
                if (far >= 0) { keep[far] = true; stack.add(intArrayOf(a, far)); stack.add(intArrayOf(far, b)) }
            }
            if (keep.count { it } <= maxPoints || tolerance > 10_000.0) return points.filterIndexed { i, _ -> keep[i] }
            tolerance *= 2
        }
    }

    // ---------------- saving ----------------
    fun encode(r: Route): String = JSONObject()
        .put("name", r.name).put("mode", r.mode).put("d", r.distanceM).put("t", r.durationS).put("at", r.savedAt)
        .put("p", JSONArray().also { a -> r.points.forEach { a.put(JSONArray().put(it.lat).put(it.lon)) } })
        .put("s", JSONArray().also { a -> r.steps.forEach { a.put(JSONObject().put("x", it.text).put("d", it.distanceM).put("la", it.at.lat).put("lo", it.at.lon)) } })
        .toString()

    fun decode(raw: String?): Route? = runCatching {
        val j = JSONObject(raw ?: return null)
        val p = j.getJSONArray("p"); val s = j.getJSONArray("s")
        if (p.length() < 2) return null                 // a line needs two points; anything less is damage and must never reach the map
        Route(
            j.getString("name"), j.getString("mode"), j.getDouble("d"), j.getDouble("t"),
            (0 until p.length()).map { p.getJSONArray(it).let { c -> LatLon(c.getDouble(0), c.getDouble(1)) } },
            (0 until s.length()).map { s.getJSONObject(it).let { o -> RouteStep(o.getString("x"), o.getDouble("d"), LatLon(o.getDouble("la"), o.getDouble("lo"))) } },
            j.getLong("at"),
        )
    }.getOrNull()
}

/** Where you are on a saved route: the next turn, how far to it, and how much is left. Uses only the saved route and a GPS position. */
object Guidance {
    data class Progress(val stepIndex: Int, val toNextM: Double, val remainingM: Double, val offRouteM: Double, val arrived: Boolean) {
        /** More than this far from the line: you have left the route and a new one is needed. */
        val offRoute get() = offRouteM > OFF_ROUTE_M
    }

    const val OFF_ROUTE_M = 60.0

    private fun dist(a: LatLon, b: LatLon) = Geo.distanceKm(a.lat, a.lon, b.lat, b.lon) * 1000.0

    private fun nearest(points: List<LatLon>, p: LatLon): Int {
        var best = 0; var bestD = Double.MAX_VALUE
        points.forEachIndexed { i, q -> val d = dist(p, q); if (d < bestD) { bestD = d; best = i } }
        return best
    }

    /** Distance along the route of the point on the line closest to [p], and how far [p] is from the line (metres). */
    private fun snap(pts: List<LatLon>, cum: DoubleArray, p: LatLon): Pair<Double, Double> {
        var bestAlong = 0.0; var bestOff = Double.MAX_VALUE
        val kx = Math.cos(Math.toRadians(p.lat)) * 111_320.0; val ky = 110_540.0
        for (i in 0 until pts.size - 1) {
            val ax = (pts[i].lon - p.lon) * kx; val ay = (pts[i].lat - p.lat) * ky
            val bx = (pts[i + 1].lon - p.lon) * kx; val by = (pts[i + 1].lat - p.lat) * ky
            val dx = bx - ax; val dy = by - ay; val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else ((-ax * dx - ay * dy) / len2).coerceIn(0.0, 1.0)
            val off = Math.hypot(ax + t * dx, ay + t * dy)
            if (off < bestOff) { bestOff = off; bestAlong = cum[i] + t * (cum[i + 1] - cum[i]) }
        }
        return bestAlong to bestOff
    }

    fun progress(route: Route, here: LatLon): Progress {
        val pts = route.points
        if (pts.size < 2 || route.steps.isEmpty()) return Progress(0, 0.0, 0.0, 0.0, false)
        val cum = DoubleArray(pts.size)
        for (i in 1 until pts.size) cum[i] = cum[i - 1] + dist(pts[i - 1], pts[i])
        val (along, off) = snap(pts, cum, here)
        val total = cum.last()
        val stepAlong = route.steps.map { snap(pts, cum, it.at).first }
        var next = stepAlong.indexOfFirst { it > along + 8.0 }
        if (next == -1) next = route.steps.lastIndex
        val remaining = (total - along).coerceAtLeast(0.0)
        return Progress(next, (stepAlong[next] - along).coerceAtLeast(0.0), remaining, off, remaining < 25.0)
    }
}
