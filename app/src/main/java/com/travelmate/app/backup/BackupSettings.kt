package com.travelmate.app.backup

import android.content.Context
import org.json.JSONObject

/**
 * The few settings that make the app "yours" and live outside the database: your saved home, kind of trip, daily allowance, extra world clocks,
 * home currency and saved currency pairs, and the choices for the check-in and the backup reminder. They travel inside the encrypted backup, so a
 * restore on a new phone brings them back too. Only the keys listed here are ever saved or restored (nothing about where you are or have been,
 * no keys for the AI, no saved route), and each one must have the right type to be accepted.
 */
object BackupSettings {
    private enum class T { STRING, BOOL, INT, FLOAT }

    private val allowed: Map<String, Map<String, T>> = mapOf(
        "tm_trip" to mapOf("home_country" to T.STRING, "home_zone" to T.STRING, "mode" to T.STRING, "low_power" to T.STRING, "world_zones" to T.STRING, "allowance" to T.STRING, "home_saved" to T.BOOL, "budget" to T.FLOAT, "shortcuts" to T.STRING, "shortcuts_use" to T.BOOL, "home_cards" to T.STRING),
        "tm_rates" to mapOf("home" to T.STRING, "favs" to T.STRING),
        "tm_ledgers" to mapOf("names" to T.STRING, "last" to T.STRING, "budgets" to T.STRING),
        "tm_people" to mapOf("names" to T.STRING),
        "tm_trips" to mapOf("trips" to T.STRING, "active" to T.STRING, "links" to T.STRING),
        "tm_tready" to mapOf("manual" to T.STRING, "packmeta" to T.STRING, "templates" to T.STRING, "limits" to T.STRING, "pickup" to T.STRING, "hotellocal" to T.STRING),
        "tm_plan" to mapOf("extras" to T.STRING),
        "tm_compare" to mapOf("recent" to T.STRING),
        "tm_compare_live" to mapOf("mobile" to T.STRING, "notify" to T.STRING, "srcs" to T.STRING),      // not "consent": every phone asks once
        "tm_gxlinks" to mapOf("links" to T.STRING),
        "tm_checkin" to mapOf("enabled" to T.BOOL, "repeat" to T.BOOL, "minutes" to T.INT),
        "tm_lostphone" to mapOf("show" to T.BOOL),
        "tm_backup" to mapOf("remind" to T.BOOL),
        "tm_offline" to mapOf("wifi_only" to T.BOOL),
        "tm_wayback" to mapOf("km" to T.INT),
    )

    /**
     * The longest text accepted for a key of [file]. Files that hold the traveller's own lists (trips, plans, ledgers and budgets, people,
     * links) get a generous limit: a limit below what a real user can save would silently lose that list on restore.
     */
    internal fun maxChars(file: String): Int = when (file) {
        "tm_trips", "tm_plan", "tm_ledgers", "tm_people", "tm_gxlinks" -> 400_000
        "tm_tready" -> 200_000
        else -> 4000
    }

    /** The settings files that travel in the backup (for the test that checks the wipe covers them). */
    val files: Set<String> get() = allowed.keys

    /** The current values of the listed settings, for the backup file. Settings that were never changed are simply left out. */
    fun snapshot(ctx: Context): JSONObject {
        val out = JSONObject()
        for ((file, keys) in allowed) {
            val p = ctx.applicationContext.getSharedPreferences(file, Context.MODE_PRIVATE)
            val part = JSONObject()
            for ((k, t) in keys) if (p.contains(k)) runCatching { when (t) { T.STRING -> part.put(k, p.getString(k, "")); T.BOOL -> part.put(k, p.getBoolean(k, false)); T.INT -> part.put(k, p.getInt(k, 0)); T.FLOAT -> part.put(k, p.getFloat(k, 0f).toDouble()) } }
            if (part.length() > 0) out.put(file, part)
        }
        return out
    }

    /** Which values of [raw] may be restored: only listed files and keys, and only values of the right type (a number where text is expected is refused). */
    fun accepted(raw: JSONObject): Map<String, Map<String, Any>> {
        val out = LinkedHashMap<String, Map<String, Any>>()
        for ((file, keys) in allowed) {
            val part = raw.optJSONObject(file) ?: continue
            val ok = LinkedHashMap<String, Any>()
            for ((k, t) in keys) {
                if (!part.has(k) || part.isNull(k)) continue
                val v = part.get(k)
                when (t) {
                    T.STRING -> if (v is String && v.length <= maxChars(file)) ok[k] = v
                    T.BOOL -> if (v is Boolean) ok[k] = v
                    T.INT -> if (v is Int && v in 1..100_000) ok[k] = v
                    T.FLOAT -> if (v is Number && v !is Boolean) { val d = v.toDouble(); if (d.isFinite() && d >= 0 && d <= 1e12) ok[k] = d.toFloat() }
                }
            }
            if (ok.isNotEmpty()) out[file] = ok
        }
        return out
    }

    /**
     * Settings files that hold facts keyed by the id of a plan item, document or trip. A restore replaces those rows, so a file the backup
     * does not carry must be emptied first: otherwise the phone's old facts (a cancelled mark, a repeat, a trip link) would land on the
     * restored rows that happen to have the same number. A backup with no settings part at all (an old one) only empties the plan facts.
     */
    fun filesToClear(raw: JSONObject?): List<String> =
        if (raw == null) listOf("tm_plan") else listOf("tm_plan", "tm_trips", "tm_tready")

    /** Writes the accepted values into the app's settings. */
    fun apply(ctx: Context, raw: JSONObject?) {
        for (file in filesToClear(raw)) ctx.applicationContext.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear().apply()
        for ((file, values) in accepted(raw ?: JSONObject())) {
            val e = ctx.applicationContext.getSharedPreferences(file, Context.MODE_PRIVATE).edit()
            for ((k, v) in values) when (v) { is String -> e.putString(k, v); is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is Float -> e.putFloat(k, v) }
            e.apply()
        }
    }
}
