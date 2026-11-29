package com.travelmate.app.nearby

import android.content.Context
import com.travelmate.app.data.Place
import com.travelmate.app.logic.Geo
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/** The places (food, hospitals, ATMs...) saved together with one offline map area, so Nearby works there with no signal. */
data class AreaPlaceSet(val name: String, val south: Double, val west: Double, val north: Double, val east: Double, val savedAt: Long, val places: List<Place>) {
    fun contains(lat: Double, lon: Double) = lat in south..north && lon in west..east
}

/** Pure logic for [AreaPlaceSet]: choosing what to ask for, reading and writing the saved file, finding the sets that cover a spot. */
object AreaPlaces {
    /** Biggest circle asked of the free places service for one area. Same limit as the Nearby screen's widest choice. */
    const val MAX_RADIUS_M = 5000

    /** Centre and radius (metres) of a circle that covers the box, capped at [MAX_RADIUS_M]. */
    fun circleFor(south: Double, west: Double, north: Double, east: Double): Triple<Double, Double, Int> {
        val lat = (south + north) / 2; val lon = (west + east) / 2
        val half = Geo.distanceKm(south, west, north, east) * 1000.0 / 2
        return Triple(lat, lon, half.toInt().coerceIn(500, MAX_RADIUS_M))
    }

    /** Only the places that lie inside the saved box: the circle is wider than the box in the corners. */
    fun inside(places: List<Place>, south: Double, west: Double, north: Double, east: Double): List<Place> =
        places.filter { it.lat in south..north && it.lon in west..east }

    fun encode(s: AreaPlaceSet): String {
        val arr = JSONArray()
        s.places.forEach { arr.put(JSONArray().put(it.id).put(it.name).put(it.category).put(it.lat).put(it.lon).put(it.extra)) }
        return JSONObject().put("v", 1).put("name", s.name).put("s", s.south).put("w", s.west).put("n", s.north).put("e", s.east).put("at", s.savedAt).put("p", arr).toString()
    }

    /** Null when the text is damaged, so a bad file is simply ignored. */
    fun decode(text: String): AreaPlaceSet? = try {
        val o = JSONObject(text); val arr = o.getJSONArray("p")
        val at = o.optLong("at")
        val list = (0 until arr.length()).mapNotNull { i ->
            val a = arr.optJSONArray(i) ?: return@mapNotNull null
            if (a.length() < 5) null else Place(a.getLong(0), a.getString(1), a.getString(2), a.getDouble(3), a.getDouble(4), a.optString(5, ""), at)
        }
        AreaPlaceSet(o.getString("name"), o.getDouble("s"), o.getDouble("w"), o.getDouble("n"), o.getDouble("e"), at, list)
    } catch (e: JSONException) { null }

    /** All places of every set whose box holds this spot, newest set first, each place once. */
    fun placesAt(sets: List<AreaPlaceSet>, lat: Double, lon: Double): List<Place> =
        sets.filter { it.contains(lat, lon) }.sortedByDescending { it.savedAt }.flatMap { it.places }.distinctBy { it.id }

    fun fileName(name: String) = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(40).ifEmpty { "area" } + "_" + (name.hashCode().toLong() and 0xffffffffL).toString(16) + ".json"
}

/** Keeps the place sets as small files in the app's private storage (never shared, never backed up by the app). */
class AreaPlacesStore(ctx: Context) {
    private val dir = File(ctx.applicationContext.filesDir, "area_places").apply { mkdirs() }

    fun save(s: AreaPlaceSet) { runCatching { File(dir, AreaPlaces.fileName(s.name)).writeText(AreaPlaces.encode(s)) } }
    fun delete(name: String) { runCatching { File(dir, AreaPlaces.fileName(name)).delete() } }
    fun all(): List<AreaPlaceSet> = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { runCatching { AreaPlaces.decode(it.readText()) }.getOrNull() }
}
