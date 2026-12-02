package com.travelmate.app.logic.compare

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * The "Flights and hotels" page, Layer 1 (links) data and model. Pure Kotlin, no Android, so it is unit-tested on the JVM.
 *
 * Layers: (1) links that open a site with the search filled in (this package), (2) live prices read inside the app (a later engine,
 * plugs in through [CompareFlags.LIVE_PRICES] and `CompareLiveSlot`), (3) optional official cached prices. Every layer starts from the
 * same [CompareQuery].
 */
object CompareFlags {
    /** The "Live prices" card on the Flights and hotels page is hidden unless this is true. Layer 2 turns it on. */
    const val LIVE_PRICES = false
}

enum class CompareKind { FLIGHTS, HOTELS }

/** One airport of assets/compare/airports.json. [rank] is the size class 0..4 (4 = large). [aliases] are other names for the city. */
data class Airport(val iata: String, val name: String, val city: String, val country: String, val cc: String, val rank: Int, val aliases: String = "") {
    val isIndia: Boolean get() = cc == "IN"
    /** "Mumbai (BOM)" */
    val label: String get() = if (city.contains('(')) "$city, $iata" else "$city ($iata)"
}

/** One hotel destination of assets/compare/cities.json (a city, town or one of the Places). [popK] is the population in thousands. */
data class City(val name: String, val area: String, val country: String, val cc: String, val aliases: String = "", val popK: Int = 0) {
    val isIndia: Boolean get() = cc == "IN"
    /** "Goa, India": the text sent to a hotel site. */
    val full: String get() = if (country.isBlank()) name else "$name, $country"
    /** "Kerala, India" or just the country: the grey line under the name in the picker. */
    val where: String get() = listOf(area, country).filter { it.isNotBlank() && !it.equals(name, true) }.joinToString(", ")
}

/** A Place (Destinations page) mapped to a hotel search text and the nearest airport ("" when none). */
data class PlaceLink(val id: String, val hotelText: String, val iata: String)

/** Everything the pickers need, loaded once from assets/compare. */
class CompareData(val airports: List<Airport>, val cities: List<City>, val places: Map<String, PlaceLink>) {
    private val byIata = airports.associateBy { it.iata }
    fun airport(iata: String): Airport? = byIata[iata.trim().uppercase()]
    fun place(id: String): PlaceLink? = places[id]

    companion object {
        fun fromJson(airportsJson: String, citiesJson: String, placesJson: String): CompareData {
            val a = JSONObject(airportsJson).getJSONArray("a")
            val airports = (0 until a.length()).map { i ->
                val r = a.getJSONArray(i)
                Airport(r.getString(0), r.getString(1), r.getString(2), r.getString(3), r.getString(4), r.optInt(5), r.optString(6))
            }
            val c = JSONObject(citiesJson).getJSONArray("c")
            val cities = (0 until c.length()).map { i ->
                val r = c.getJSONArray(i)
                City(r.getString(0), r.optString(1), r.getString(2), r.getString(3), r.optString(4), r.optInt(5))
            }
            val p = JSONObject(placesJson).getJSONObject("p")
            val places = p.keys().asSequence().associateWith { id -> val r = p.getJSONArray(id); PlaceLink(id, r.getString(0), r.optString(1)) }
            return CompareData(airports, cities, places)
        }
    }
}

/**
 * What the traveller wants to search. Flights use [from], [to] (IATA codes), [depart], [ret] (null = one way) and [adults]. Hotels use
 * [destination] (short text such as "Goa"), [destinationFull] ("Goa, India", optional), [checkIn], [checkOut] and [adults] (guests).
 * This is the one query every layer reads.
 */
data class CompareQuery(
    val kind: CompareKind,
    val from: String = "",
    val to: String = "",
    val fromCc: String = "",
    val toCc: String = "",
    val depart: LocalDate? = null,
    val ret: LocalDate? = null,
    val adults: Int = 1,
    val destination: String = "",
    val destinationFull: String = "",
    val checkIn: LocalDate? = null,
    val checkOut: LocalDate? = null,
) {
    /** A one-line summary for the recent-searches list, e.g. "BOM to DEL, 12 Jan" or "Goa, 12 to 16 Jan". */
    fun summary(): String = when (kind) {
        CompareKind.FLIGHTS -> "${from.ifBlank { "?" }} to ${to.ifBlank { "?" }}" + (depart?.let { ", " + shortDate(it) } ?: "") + (ret?.let { " - " + shortDate(it) } ?: "")
        CompareKind.HOTELS -> destination.ifBlank { "?" } + (checkIn?.let { ", " + shortDate(it) } ?: "") + (checkOut?.let { " - " + shortDate(it) } ?: "")
    }

    companion object {
        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        fun shortDate(d: LocalDate) = "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}"
        fun toJson(q: CompareQuery): JSONObject = JSONObject().apply {
            put("k", q.kind.name); put("from", q.from); put("to", q.to); put("fcc", q.fromCc); put("tcc", q.toCc)
            q.depart?.let { put("dep", it.toString()) }; q.ret?.let { put("ret", it.toString()) }; put("ad", q.adults)
            put("dest", q.destination); put("destf", q.destinationFull)
            q.checkIn?.let { put("in", it.toString()) }; q.checkOut?.let { put("out", it.toString()) }
        }
        fun fromJson(o: JSONObject): CompareQuery? {
            val kind = runCatching { CompareKind.valueOf(o.optString("k")) }.getOrNull() ?: return null
            fun d(k: String) = o.optString(k).takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            return CompareQuery(kind, o.optString("from"), o.optString("to"), o.optString("fcc"), o.optString("tcc"), d("dep"), d("ret"), o.optInt("ad", 1).coerceIn(1, 9),
                o.optString("dest"), o.optString("destf"), d("in"), d("out"))
        }
        fun listToJson(l: List<CompareQuery>): String = JSONArray().also { a -> l.forEach { a.put(toJson(it)) } }.toString()
        fun listFromJson(s: String?): List<CompareQuery> {
            val a = runCatching { JSONArray(s ?: "[]") }.getOrNull() ?: return emptyList()
            return (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { fromJson(it) } }
        }
    }
}
