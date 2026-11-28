package com.travelmate.app.nearby

import com.travelmate.app.ai.Http
import com.travelmate.app.logic.Geo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** A Wikipedia article about something near a point. */
data class WikiPlace(val pageId: Long, val title: String, val summary: String, val lat: Double, val lon: Double)

/**
 * "What is around here": short Wikipedia summaries of sights near a point, from the free Wikipedia API (no account, no key).
 * Only the rounded coordinates are sent. The reply is saved on the phone by the caller, so it can be read offline.
 */
object Wiki {
    /** One request: the closest articles within [radiusM] metres (Wikipedia allows up to 10,000), each with its first two sentences. */
    fun url(lat: Double, lon: Double, radiusM: Int = 1500, limit: Int = 12, lang: String = "en"): String {
        val c = URLEncoder.encode(String.format(Locale.US, "%.3f|%.3f", lat, lon), "UTF-8")
        return "https://$lang.wikipedia.org/w/api.php?action=query&generator=geosearch&ggscoord=$c&ggsradius=${radiusM.coerceIn(100, 10_000)}&ggslimit=${limit.coerceIn(1, 20)}" +
            "&prop=extracts%7Ccoordinates&exintro=1&explaintext=1&exsentences=2&exlimit=max&colimit=max&format=json&formatversion=2"
    }

    /** Reads the reply. Articles without coordinates or text are skipped. Throws [NearbyException] if it is not the expected JSON. */
    fun parse(json: String): List<WikiPlace> {
        val root = try { JSONObject(json) } catch (e: JSONException) { throw NearbyException("Wikipedia sent a reply the app could not read.") }
        val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        val out = ArrayList<WikiPlace>()
        for (i in 0 until pages.length()) {
            val p = pages.optJSONObject(i) ?: continue
            val c = p.optJSONArray("coordinates")?.optJSONObject(0) ?: continue
            val text = p.optString("extract").trim()
            val title = p.optString("title").trim()
            if (text.isEmpty() || title.isEmpty() || !c.has("lat") || !c.has("lon")) continue
            out += WikiPlace(p.optLong("pageid"), title.take(100), text.take(400), c.getDouble("lat"), c.getDouble("lon"))
        }
        return out
    }

    /** Closest first from the given point. */
    fun sortByDistance(list: List<WikiPlace>, lat: Double, lon: Double): List<Pair<WikiPlace, Double>> =
        list.map { it to Geo.distanceKm(lat, lon, it.lat, it.lon) * 1000.0 }.sortedBy { it.second }

    fun encode(list: List<WikiPlace>): String = org.json.JSONArray().also { a ->
        list.forEach { a.put(JSONObject().put("id", it.pageId).put("t", it.title).put("s", it.summary).put("la", it.lat).put("lo", it.lon)) }
    }.toString()

    fun decode(raw: String?): List<WikiPlace> = runCatching {
        val a = org.json.JSONArray(raw ?: return emptyList())
        (0 until a.length()).map { val o = a.getJSONObject(it); WikiPlace(o.getLong("id"), o.getString("t"), o.getString("s"), o.getDouble("la"), o.getDouble("lo")) }
    }.getOrDefault(emptyList())

    suspend fun fetch(lat: Double, lon: Double, radiusM: Int = 1500): List<WikiPlace> = withContext(Dispatchers.IO) {
        try {
            val r = Http.call("GET", url(lat, lon, radiusM), mapOf("User-Agent" to "TravelMate/0.7 (Android; offline travel app)", "Accept" to "application/json"), null, 15_000)
            if (r.status !in 200..299) throw NearbyException("Wikipedia answered ${r.status}. Try again later.")
            parse(r.body)
        } catch (e: com.travelmate.app.ai.AiException) { throw NearbyException("No internet connection, or Wikipedia could not be reached.") }
    }

    /** One request: the first three sentences of one named article (a place's own "wikipedia" tag). Only the article title is sent, not the user's position. */
    fun summaryUrl(lang: String, title: String): String =
        "https://$lang.wikipedia.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1&exsentences=3&redirects=1&titles=" +
            URLEncoder.encode(title, "UTF-8") + "&format=json&formatversion=2"

    /** The text of the article, or null if the article is missing or has no text. */
    fun parseSummary(json: String): String? {
        val root = try { JSONObject(json) } catch (e: JSONException) { throw NearbyException("Wikipedia sent a reply the app could not read.") }
        val p = root.optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0) ?: return null
        if (p.optBoolean("missing")) return null
        return p.optString("extract").trim().takeIf { it.isNotEmpty() }?.take(500)
    }

    /** Fetches the summary for a place's wikipedia tag such as "en:Hoan Kiem Lake". Same User-Agent as the rest; called only when the user taps. */
    suspend fun fetchSummary(lang: String, title: String): String? = withContext(Dispatchers.IO) {
        try {
            val r = Http.call("GET", summaryUrl(lang, title), mapOf("User-Agent" to "TravelMate/0.7 (Android; offline travel app)", "Accept" to "application/json"), null, 15_000)
            if (r.status !in 200..299) throw NearbyException("Wikipedia answered ${r.status}. Try again later.")
            parseSummary(r.body)
        } catch (e: com.travelmate.app.ai.AiException) { throw NearbyException("No internet connection, or Wikipedia could not be reached.") }
    }

    /** Opens the article in the browser or the Wikipedia app. */
    fun pageUrl(p: WikiPlace, lang: String = "en") = "https://$lang.wikipedia.org/?curid=${p.pageId}"

    /** Public transport directions to a point (opens in Google Maps or the browser; the destination is the only thing sent). */
    fun transitUrl(lat: Double, lon: Double) = "https://www.google.com/maps/dir/?api=1&destination=${String.format(Locale.US, "%.5f,%.5f", lat, lon)}&travelmode=transit"
}
