package com.travelmate.app.logic

import org.json.JSONArray
import org.json.JSONException

/**
 * One fact about a destination, always with where it came from. [lastVerified] is null when nobody has checked it against an
 * official source (shown as "Not verified"). [live] is true only for data fetched from the internet; [fetchedAtMillis] says when.
 */
data class IntelRecord(
    val category: String, val title: String, val body: String, val source: String,
    val lastVerified: String?, val validity: String, val live: Boolean = false, val fetchedAtMillis: Long? = null,
)

object Intel {
    const val EMERGENCY = "Emergency"; const val POWER = "Power and plugs"; const val TRANSPORT = "Transport"; const val MONEY = "Money and tipping"
    const val CONNECT = "Phone and connectivity"; const val LANGUAGE = "Language"; const val HOLIDAYS = "Public holidays"; const val ADVISORY = "Official travel advice"
    const val HEALTH = "Health"; const val ENTRY = "Entry and visa"; const val SAFETY = "Safe and unsafe areas"; const val SCAMS = "Common scams"
    const val ETIQUETTE = "Etiquette and culture"; const val BUSINESS = "Business customs"; const val FOOD = "Food and water"; const val WEATHER = "Weather and seasons"

    /** The categories we plan to cover. Those with no data yet are listed as such, never filled with guesses. */
    val all = listOf(EMERGENCY, ADVISORY, ENTRY, HEALTH, SAFETY, SCAMS, MONEY, TRANSPORT, CONNECT, POWER, LANGUAGE, ETIQUETTE, BUSINESS, FOOD, WEATHER, HOLIDAYS)

    private const val BUNDLED = "Bundled in the app (compiled from public information); not checked against any source"
    /** Date the bundled lists were cross-checked, and against what. Wikipedia is a secondary source, not an official one. */
    const val CHECKED_ON = "2026-11-25"
    private const val CROSS_CHECKED = "Bundled in the app; cross-checked on $CHECKED_ON against Wikipedia (a secondary source, not an official one)"
    private const val NOT_CHECKED = "Check with your hotel or an official source; can change"

    /** Facts the app already carries, as records. Nothing here is claimed as verified. */
    fun bundled(country: String?, languages: List<String>, currency: String?): List<IntelRecord> {
        val out = ArrayList<IntelRecord>()
        if (country.isNullOrBlank()) return out
        val nums = EmergencyData.forCountry(country)
        if (nums.isNotEmpty()) out += IntelRecord(EMERGENCY, "Emergency numbers", nums.joinToString("\n") { "${it.label}: ${it.number}" }, CROSS_CHECKED, CHECKED_ON, NOT_CHECKED)
        Essentials.forCountry(country)?.let { e ->
            val hz = if (country.equals("jp", true)) "50 Hz in eastern Japan, 60 Hz in western Japan" else "${e.hz}Hz"
            out += IntelRecord(POWER, "Plugs and voltage", "Plug types ${e.plugs} (the list may be incomplete). ${e.volts}V, $hz.", CROSS_CHECKED, CHECKED_ON, NOT_CHECKED)
            out += IntelRecord(TRANSPORT, "Driving side", "They drive on the ${e.drive.lowercase()}.", CROSS_CHECKED, CHECKED_ON, "Rarely changes")
            val tipOk = country.trim().lowercase() in Essentials.tippingChecked
            out += IntelRecord(
                MONEY, "Tipping", e.tipping + (currency?.let { "\nCurrency: $it." } ?: ""),
                if (tipOk) "Bundled in the app; cross-checked on ${Essentials.TIPPING_CHECKED_ON} against Wikipedia's list of tipping customs (a secondary source, not an official one)" else BUNDLED,
                if (tipOk) Essentials.TIPPING_CHECKED_ON else null, NOT_CHECKED,
            )
            out += IntelRecord(CONNECT, "Calling code", "Dial code ${e.dial}.", CROSS_CHECKED, CHECKED_ON, "Rarely changes")
        }
        if (languages.isNotEmpty()) out += IntelRecord(LANGUAGE, "Languages to prepare", languages.joinToString(", "), BUNDLED, null, "Rarely changes")
        return out
    }

    /** Official sources for what we cannot promise ourselves. These are links, not data we vouch for. */
    val officialLinks = listOf(
        "UK government: foreign travel advice" to "https://www.gov.uk/foreign-travel-advice",
        "US State Department: travel advisories" to "https://travel.state.gov/content/travel/en/traveladvisories/traveladvisories.html",
        "World Health Organization: travel and health" to "https://www.who.int/travel-advice",
    )

    data class Holiday(val date: String, val name: String)

    /** Reads the Nager.Date reply: [{"date":"2027-01-01","localName":"...","name":"New Year's Day",...}]. Skips malformed entries. */
    fun parseHolidays(json: String): List<Holiday> {
        val arr = try { JSONArray(json) } catch (e: JSONException) { return emptyList() }
        val out = ArrayList<Holiday>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            // the service marks holidays that only some states or regions keep with "global": false; those are not national holidays
            if (o.has("global") && !o.optBoolean("global", true)) continue
            val d = o.optString("date"); val n = o.optString("name").ifBlank { o.optString("localName") }
            if (Regex("""\d{4}-\d{2}-\d{2}""").matches(d) && n.isNotBlank()) out += Holiday(d, n)
        }
        // one line per holiday (the service can list the same day more than once)
        return out.distinct().sortedBy { it.date }
    }

    /** Holidays on or after [today] (ISO date), at most [limit]. */
    fun upcoming(h: List<Holiday>, today: String, limit: Int = 8) = h.filter { it.date >= today }.take(limit)
}
