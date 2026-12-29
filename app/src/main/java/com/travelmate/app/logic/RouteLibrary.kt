package com.travelmate.app.logic

import org.json.JSONArray
import org.json.JSONObject

/**
 * Routes asked for ahead of time, while there is internet, and kept on the phone for the moment there is not. A route can only be worked out
 * online; once saved it is followed with GPS alone. The library holds many (hotel to each saved place and back) so that "Directions" still
 * answers when the signal is gone. Pure rules here; the screen does the asking and the saving.
 */
object RouteLibrary {
    /** A saved route and the exact spot it starts from. */
    data class Entry(val route: Route, val from: LatLon)

    const val MAX_ENTRIES = 30
    /** You can set off from this near the saved start and still use the route (a hotel door versus the street in front of it). */
    const val START_NEAR_M = 400.0
    /** The destination is the same place when it is this close to where the saved route ends. */
    const val DEST_NEAR_M = 80.0

    data class Job(val fromName: String, val from: LatLon, val toName: String, val to: LatLon)

    /**
     * What to ask for: from the hotel to each other saved place and back again. Without a hotel, one way from [here] to each place.
     * Places on top of each other (the same spot saved twice) are skipped, and at most [maxPlaces] places are used so a long list never means
     * dozens of requests to the free routing service.
     */
    fun plan(places: List<Pair<String, LatLon>>, hotel: Pair<String, LatLon>?, here: LatLon?, maxPlaces: Int = 10): List<Job> {
        val jobs = ArrayList<Job>()
        val others = places.filter { p -> hotel == null || Nav.distanceM(p.second, hotel.second) > DEST_NEAR_M }
            .distinctBy { (it.second.lat * 1000).toLong() to (it.second.lon * 1000).toLong() }.take(maxPlaces)
        if (hotel != null) {
            others.forEach { p ->
                jobs += Job(hotel.first, hotel.second, p.first, p.second)
                jobs += Job(p.first, p.second, hotel.first, hotel.second)
            }
        } else if (here != null) {
            others.forEach { p -> jobs += Job("Where I am", here, p.first, p.second) }
        }
        return jobs
    }

    /**
     * The saved route for this trip, if there is one: starts near [here] and ends at [dest]. The traveller should not have to guess whether it was
     * saved for walking or driving (it was saved by distance), so a route in the other mode is used when [mode] has none; the same mode is preferred,
     * then the one that starts closest.
     */
    fun find(entries: List<Entry>, here: LatLon, dest: LatLon, mode: String): Route? =
        entries.filter { Nav.distanceM(it.route.points.last(), dest) <= DEST_NEAR_M && Nav.distanceM(it.from, here) <= START_NEAR_M }
            .minWithOrNull(compareBy({ it.route.mode != mode }, { Nav.distanceM(it.from, here) }))?.route

    /** Adds a route; an older one for the same start, end and mode is replaced. Newest first, at most [MAX_ENTRIES]. */
    fun add(entries: List<Entry>, e: Entry): List<Entry> {
        val rest = entries.filterNot { it.route.mode == e.route.mode && Nav.distanceM(it.from, e.from) <= 30.0 && Nav.distanceM(it.route.points.last(), e.route.points.last()) <= 30.0 }
        return (listOf(e) + rest).take(MAX_ENTRIES)
    }

    fun encode(entries: List<Entry>): String = JSONArray().also { a ->
        entries.forEach { a.put(JSONObject().put("r", Routing.encode(it.route)).put("la", it.from.lat).put("lo", it.from.lon)) }
    }.toString()

    fun decode(raw: String?): List<Entry> = runCatching {
        val a = JSONArray(raw ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val r = Routing.decode(o.optString("r")) ?: return@mapNotNull null
            Entry(r, LatLon(o.getDouble("la"), o.getDouble("lo")))
        }
    }.getOrDefault(emptyList())

    /** "Saved 7 of 20 routes" while asking, and what to tell the traveller when it is over. */
    fun progressText(done: Int, total: Int) = "Saving routes for offline use: $done of $total"
    fun doneText(saved: Int, total: Int): String = when {
        total == 0 -> "Save at least one place first (and mark your hotel) so there is somewhere to go."
        saved == total -> "Saved $saved route${if (saved == 1) "" else "s"}. They work with no internet."
        saved == 0 -> "No route could be saved. Check your internet and try again."
        else -> "Saved $saved of $total routes. The rest could not be found; try again later."
    }
}
