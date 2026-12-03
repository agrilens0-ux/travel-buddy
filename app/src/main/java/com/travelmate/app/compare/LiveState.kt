package com.travelmate.app.compare

import com.travelmate.app.compare.parsers.FlightMerged
import com.travelmate.app.compare.parsers.FlightRow
import com.travelmate.app.compare.parsers.HotelMerged
import com.travelmate.app.compare.parsers.HotelRow
import com.travelmate.app.compare.parsers.Merge
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareQuery
import org.json.JSONArray
import org.json.JSONObject

/** What one website of the search is doing. */
enum class SiteStatus(val label: String) {
    QUEUED("waiting"), RUNNING("reading"), OK("ok"), EMPTY("no prices"), BLOCKED("blocked"), SKIPPED("skipped"), PAUSED("paused"), FAILED("failed"), STOPPED("stopped");
    val finished: Boolean get() = this != QUEUED && this != RUNNING
}

data class SiteState(val id: String, val name: String, val linkName: String, val status: SiteStatus, val rows: Int = 0, val note: String = "", val seconds: Double = 0.0)

enum class Phase { IDLE, RUNNING, DONE }

/** Everything the screens show about the search. Immutable: a new one is published after every change. */
data class LiveState(
    val phase: Phase = Phase.IDLE,
    val query: CompareQuery? = null,
    val key: String = "",
    val sites: List<SiteState> = emptyList(),
    val flights: List<FlightMerged> = emptyList(),
    val hotels: List<HotelMerged> = emptyList(),
    val message: String = "",
    val startedAtMs: Long = 0,
    /** When the newest prices were read from the websites. */
    val readAtMs: Long = 0,
    val finishedAtMs: Long = 0,
    /** True when these results come from the 30 minute memory or the saved file, not from a search that just ran. */
    val fromCache: Boolean = false,
    val cancelled: Boolean = false,
    val megabytes: Double = 0.0,
    /** Per-site raw rows, kept so the list can be merged again and saved. */
    val rawFlights: Map<String, List<FlightRow>> = emptyMap(),
    val rawHotels: Map<String, List<HotelRow>> = emptyMap(),
) {
    val running: Boolean get() = phase == Phase.RUNNING
    val total: Int get() = sites.count { it.status != SiteStatus.SKIPPED }
    val finishedCount: Int get() = sites.count { it.status != SiteStatus.SKIPPED && it.status.finished }
    val answered: Int get() = sites.count { it.status == SiteStatus.OK }
    val hasResults: Boolean get() = flights.isNotEmpty() || hotels.isNotEmpty()
    /** Fewer than 4 flight or 2 hotel sources answered: say that the list may be incomplete. */
    val incomplete: Boolean get() = phase != Phase.RUNNING && query != null && answered < (if (query.kind == CompareKind.FLIGHTS) INCOMPLETE_FLIGHTS else INCOMPLETE_HOTELS)
    /** 0..100, capped at 97 until every site has finished (COMPARE rule). */
    val percent: Int get() = if (sites.isEmpty()) 0 else if (phase != Phase.RUNNING) 100 else minOf(97, 100 * finishedCount / maxOf(1, total))

    companion object {
        const val INCOMPLETE_FLIGHTS = 4
        const val INCOMPLETE_HOTELS = 2
        /** The merge priority of the sources (Google Flights is the base of the flight rows). */
        val FLIGHT_ORDER = listOf(FlightRowNames.GOOGLE, FlightRowNames.SKIPLAGGED, FlightRowNames.BOOKING, FlightRowNames.HAPPY, FlightRowNames.TRIP, com.travelmate.app.compare.parsers.UnlockParsers.KAYAK, com.travelmate.app.compare.parsers.UnlockParsers.MOMONDO)
        val HOTEL_ORDER = listOf("Booking.com", "OYO", "FabHotels", "Treebo", "Airbnb")
    }

    /** The merged lists for the raw rows (flights: the base source is reduced to its cheapest flight per airline first). */
    fun remerged(): LiveState {
        val f = Merge.mergeFlights(rawFlights.mapValues { (k, v) -> if (k == FLIGHT_ORDER.first()) Merge.cheapestPerAirline(v) else v }, FLIGHT_ORDER)
        val h = Merge.mergeHotels(rawHotels, HOTEL_ORDER)
        return copy(flights = f, hotels = h)
    }
}

private object FlightRowNames {
    const val GOOGLE = com.travelmate.app.compare.parsers.FlightParsers.GOOGLE
    const val SKIPLAGGED = com.travelmate.app.compare.parsers.FlightParsers.SKIPLAGGED
    const val BOOKING = com.travelmate.app.compare.parsers.FlightParsers.BOOKING
    const val HAPPY = com.travelmate.app.compare.parsers.FlightParsers.HAPPY
    const val TRIP = com.travelmate.app.compare.parsers.FlightParsers.TRIP
}

/** The saved form of a search (autosaved after every finished site, so a killed process can still show what it had). */
object LiveCache {
    fun toJson(s: LiveState): String {
        val o = JSONObject()
        o.put("v", 1).put("key", s.key).put("q", s.query?.let { CompareQuery.toJson(it) }).put("start", s.startedAtMs).put("read", s.readAtMs).put("end", s.finishedAtMs)
            .put("cancelled", s.cancelled).put("mb", s.megabytes).put("message", s.message)
        o.put("sites", JSONArray(s.sites.map { JSONObject().put("id", it.id).put("st", it.status.name).put("rows", it.rows).put("note", it.note).put("sec", it.seconds) }))
        o.put("flights", JSONObject().also { j -> s.rawFlights.forEach { (k, v) -> j.put(k, JSONArray(v.map { f ->
            JSONObject().put("s", f.site).put("a", f.airline).put("d", f.depart).put("r", f.arrive).put("u", f.duration).put("t", f.stops).put("p", f.price).put("n", f.priceNum) })) } })
        o.put("hotels", JSONObject().also { j -> s.rawHotels.forEach { (k, v) -> j.put(k, JSONArray(v.map { h ->
            JSONObject().put("s", h.site).put("n", h.name).put("r", h.rating).put("c", h.ratingScale).put("p", h.price).put("v", h.priceNum).put("t", h.total).put("g", h.nights)
                .put("y", h.type).put("a", h.area).put("k", h.stars) })) } })
        return o.toString()
    }

    /** The state saved by [toJson], or null when the text is not one. A site that was still reading when the app stopped becomes "stopped". */
    fun fromJson(text: String?): LiveState? {
        if (text.isNullOrBlank()) return null
        return runCatching {
            val o = JSONObject(text)
            val q = o.optJSONObject("q")?.let { CompareQuery.fromJson(it) } ?: return null
            val sites = o.getJSONArray("sites").let { a ->
                (0 until a.length()).mapNotNull { i ->
                    val j = a.getJSONObject(i); val src = LiveSources.byId(j.getString("id")) ?: return@mapNotNull null
                    var st = runCatching { SiteStatus.valueOf(j.getString("st")) }.getOrDefault(SiteStatus.FAILED)
                    var note = j.optString("note")
                    if (!st.finished) { st = SiteStatus.STOPPED; note = "the app was closed before this site finished" }
                    SiteState(src.id, src.name, src.linkName, st, j.optInt("rows"), note, j.optDouble("sec", 0.0))
                }
            }
            val fl = o.getJSONObject("flights"); val ho = o.getJSONObject("hotels")
            val rawF = fl.keys().asSequence().associateWith { k ->
                val a = fl.getJSONArray(k); (0 until a.length()).map { i -> a.getJSONObject(i).let { j -> FlightRow(j.getString("s"), j.getString("a"), j.optString("d"), j.optString("r"), j.optString("u"), j.optString("t"), j.optString("p"), j.optInt("n")) } }
            }
            val rawH = ho.keys().asSequence().associateWith { k ->
                val a = ho.getJSONArray(k)
                (0 until a.length()).map { i -> a.getJSONObject(i).let { j -> HotelRow(j.getString("s"), j.getString("n"), j.optString("r"), j.optInt("c"), j.optString("p"), j.optInt("v"), j.optInt("t"), j.optInt("g"), j.optString("y", "hotel"), j.optString("a"), j.optInt("k")) } }
            }
            LiveState(Phase.DONE, q, o.getString("key"), sites, message = o.optString("message"), startedAtMs = o.optLong("start"), readAtMs = o.optLong("read"), finishedAtMs = o.optLong("end"),
                fromCache = true, cancelled = o.optBoolean("cancelled"), megabytes = o.optDouble("mb", 0.0), rawFlights = rawF, rawHotels = rawH).remerged()
        }.getOrNull()
    }

    /** May a saved search stand in for a new search with [key] at [now]? Same key and read less than 30 minutes ago. */
    fun fresh(saved: LiveState?, key: String, now: Long): Boolean = saved != null && saved.key == key && saved.readAtMs > 0 && now - saved.readAtMs in 0 until MAX_AGE_MS && saved.hasResults
    const val MAX_AGE_MS = 30 * 60_000L
}
