package com.travelmate.app.money

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Exchange rates saved on the phone so conversion works with no internet.
 * Rates come from Exchange Rate API (open access, no account); the only request is a plain download
 * of the public rate table, so nothing about you is sent. Refreshing is limited to once per daily
 * update, as the source asks.
 */
class RateStore(context: Context, private val decoy: Boolean = false) {
    private val appContext: Context = context.applicationContext
    private val prefs = context.applicationContext.getSharedPreferences("tm_rates", Context.MODE_PRIVATE)

    /** Units of each currency per 1 US dollar. Empty until the first download. */
    fun rates(): Map<String, Double> {
        val raw = prefs.getString("rates", null) ?: return emptyMap()
        return runCatching { parseRates(JSONObject(raw)) }.getOrDefault(emptyMap())
    }

    fun fetchedAtMillis(): Long = prefs.getLong("fetched_at", 0L)
    fun nextUpdateMillis(): Long = prefs.getLong("next_update", 0L)

    fun ageDays(now: Long = System.currentTimeMillis()): Long? =
        fetchedAtMillis().takeIf { it > 0 }?.let { (now - it) / 86_400_000L }

    /**
     * The home currency and saved pairs are personal, so the decoy (opened by the duress PIN) never reads or writes them: it keeps its own
     * in memory only (gone when the app closes). The downloaded rates are public data and are shared.
     */
    var homeCurrency: String
        get() = if (decoy) DecoyMemory.home else prefs.getString("home", "USD") ?: "USD"
        set(v) { if (decoy) DecoyMemory.home = v.uppercase() else prefs.edit().putString("home", v.uppercase()).apply() }

    var favourites: List<com.travelmate.app.logic.RateTrend.Pair>
        get() = if (decoy) DecoyMemory.favs else com.travelmate.app.logic.RateTrend.parseFavourites(prefs.getString("favs", ""))
        set(v) { if (decoy) DecoyMemory.favs = v else { prefs.edit().putString("favs", com.travelmate.app.logic.RateTrend.encodeFavourites(v)).apply(); recordHistory() } }

    /** The last few converter pairs, newest first (the decoy keeps none). */
    var recentPairs: List<com.travelmate.app.logic.RateTrend.Pair>
        get() = if (decoy) emptyList() else com.travelmate.app.logic.RateTrend.parseFavourites(prefs.getString("recent_pairs", "")).take(com.travelmate.app.logic.RecentPairs.MAX)
        set(v) { if (!decoy) prefs.edit().putString("recent_pairs", com.travelmate.app.logic.RateTrend.encodeFavourites(v.take(com.travelmate.app.logic.RecentPairs.MAX))).apply() }

    fun history(): com.travelmate.app.logic.RateHistory =
        if (decoy) com.travelmate.app.logic.RateTrend.decodeHistory(null) else com.travelmate.app.logic.RateTrend.decodeHistory(prefs.getString("history", null))

    /** Today's values of home, the saved pairs and [extra] go into the history (also done after every download). */
    fun recordHistory(extra: Collection<String> = emptyList(), now: Long = System.currentTimeMillis()) {
        if (decoy) return                      // the decoy leaves no trace of its pairs in the real history
        val r = rates(); if (r.isEmpty()) return
        val codes = (favourites.flatMap { listOf(it.from, it.to) } + homeCurrency + extra + (prefs.getString("tracked", "") ?: "").split(',')).filter { it.length == 3 }.toSet()
        val h = com.travelmate.app.logic.RateTrend.record(history(), now / 86_400_000L, r, codes)
        prefs.edit().putString("history", com.travelmate.app.logic.RateTrend.encodeHistory(h)).putString("tracked", codes.joinToString(",")).apply()
    }

    /** Downloads fresh rates unless the saved ones are still current. Returns a message for the user. */
    suspend fun refresh(now: Long = System.currentTimeMillis()): String = withContext(Dispatchers.IO) {
        if (rates().isNotEmpty() && now < nextUpdateMillis())
            return@withContext "Rates are already up to date (the source updates once a day)."
        try {
            val conn = (URL(URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 15_000
                setRequestProperty("User-Agent", "TravelMate/0.1 (Android)")
            }
            if (conn.responseCode != 200) return@withContext "Rate service unavailable (HTTP ${conn.responseCode}). Try later."
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            if (json.optString("result") != "success") return@withContext "Rate service returned an error."
            val parsed = parseRates(json)
            if (parsed.size < 50 || parsed["USD"] != 1.0) return@withContext "Rate data looked wrong, so it was not saved."
            prefs.edit()
                .putString("rates", body)
                .putLong("fetched_at", now)
                // the source's own schedule, but never sooner than an hour from now: if the source is running late, we must not ask again on every tap
                .putLong("next_update", maxOf(json.optLong("time_next_update_unix", 0L) * 1000L, now + 3_600_000L))
                .apply()
            recordHistory(now = now)
            runCatching { com.travelmate.app.widget.CurrencyWidget.refreshAll(appContext) }
            "Updated ${parsed.size} currencies."
        } catch (e: Exception) {
            failText(e)
        }
    }

    /** Process-only memory for the decoy's own currency choices. */
    internal object DecoyMemory {
        @Volatile var home: String = "USD"
        @Volatile var favs: List<com.travelmate.app.logic.RateTrend.Pair> = emptyList()
    }

    companion object {
        const val URL = "https://open.er-api.com/v6/latest/USD"
        const val CREDIT = "Rates By Exchange Rate API (exchangerate-api.com)"

        /** Plain words for a failed download: no exception class names for the traveller. */
        fun failText(e: Exception): String = when (e) {
            is java.net.UnknownHostException, is java.net.ConnectException, is java.net.SocketTimeoutException, is java.net.NoRouteToHostException ->
                "No internet right now, so the rates could not be updated. Your saved rates are kept."
            else -> "The rates could not be updated. Your saved rates are kept."
        }

        fun parseRates(json: JSONObject): Map<String, Double> {
            val r = json.getJSONObject("rates")
            val out = HashMap<String, Double>()
            r.keys().forEach { k -> val v = r.optDouble(k, Double.NaN); if (v.isFinite() && v > 0) out[k] = v }
            return out
        }
    }
}
