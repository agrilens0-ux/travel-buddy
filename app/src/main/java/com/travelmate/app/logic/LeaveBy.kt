package com.travelmate.app.logic

/**
 * A rough "when should I leave" from the straight-line distance between where you are staying and the place of a plan.
 * Streets are longer than a straight line (x1.3), short trips are walked (5 km/h), longer ones go by taxi or local transport
 * (20 km/h in a city plus 8 minutes of waiting). There is no live traffic, so it is a guide, not a promise.
 */
object LeaveBy {
    const val ROUTE_FACTOR = 1.3
    const val WALK_LIMIT_M = 1500.0

    data class Result(val leaveAtMillis: Long, val travelMinutes: Int, val walking: Boolean, val bufferMinutes: Int)

    fun estimate(straightLineM: Double, eventAtMillis: Long, bufferMinutes: Int = 10): Result {
        val route = straightLineM.coerceAtLeast(0.0) * ROUTE_FACTOR
        val walking = route <= WALK_LIMIT_M
        val minutes = if (walking) Math.ceil(route / 5000.0 * 60.0).toInt() else Math.ceil(route / 20_000.0 * 60.0).toInt() + 8
        val total = minutes.coerceAtLeast(1) + bufferMinutes
        return Result(eventAtMillis - total * 60_000L, minutes.coerceAtLeast(1), walking, bufferMinutes)
    }

    /** From a saved route (real streets) instead of a straight line. A route time is more trustworthy than the guess, but still has no live traffic. */
    fun fromRoute(durationSeconds: Double, walking: Boolean, eventAtMillis: Long, bufferMinutes: Int = 10): Result {
        val minutes = Math.ceil(durationSeconds.coerceAtLeast(0.0) / 60.0).toInt().coerceAtLeast(1)
        return Result(eventAtMillis - (minutes + bufferMinutes) * 60_000L, minutes, walking, bufferMinutes)
    }

    /** True when a saved route is a usable basis: it starts within [maxStartM] metres of [fromLat],[fromLon] and ends within [maxEndM] of the place. */
    fun routeFits(route: Route, fromLat: Double, fromLon: Double, toLat: Double, toLon: Double, maxStartM: Double = 300.0, maxEndM: Double = 150.0): Boolean {
        val a = route.points.firstOrNull() ?: return false; val b = route.points.lastOrNull() ?: return false
        return Geo.distanceKm(fromLat, fromLon, a.lat, a.lon) * 1000.0 <= maxStartM && Geo.distanceKm(toLat, toLon, b.lat, b.lon) * 1000.0 <= maxEndM
    }

    /**
     * The best leave-by for a place, from where you stay: a saved real route when it fits (never a guess when a route exists), else the
     * straight-line estimate. [fromRoute] tells which one it is, so the screen can label it. Always an estimate: no live traffic.
     */
    data class Best(val result: Result, val fromRoute: Boolean)

    fun best(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double, eventAtMillis: Long, route: Route?): Best {
        if (route != null && routeFits(route, fromLat, fromLon, toLat, toLon))
            return Best(fromRoute(route.durationS, route.mode == Routing.WALK, eventAtMillis), true)
        return Best(estimate(Geo.distanceKm(fromLat, fromLon, toLat, toLon) * 1000.0, eventAtMillis), false)
    }

    fun describeRoute(r: Result, timeFormat: java.text.DateFormat): String =
        "Leave by ${timeFormat.format(java.util.Date(r.leaveAtMillis))}: about ${r.travelMinutes} min ${if (r.walking) "on foot" else "by car"} on your saved route, plus ${r.bufferMinutes} min to spare. No live traffic."

    fun describe(r: Result, timeFormat: java.text.DateFormat): String =
        "Leave by ${timeFormat.format(java.util.Date(r.leaveAtMillis))}: about ${r.travelMinutes} min ${if (r.walking) "on foot" else "by taxi or local transport"}, plus ${r.bufferMinutes} min to spare. A rough guide from the distance, with no live traffic."
}
