package com.travelmate.app.logic

import org.json.JSONObject

/** Where the local-language address came from: the traveller typed or imported it, or the offline translator made it (and says so). */
enum class LocalSource(val label: String) { TYPED("Typed or imported by you"), TRANSLATED("Machine translation: check it with the hotel") }

data class HotelLocal(val text: String = "", val source: LocalSource = LocalSource.TYPED)

/** Pure text for "Take me back to my hotel": honest map and navigation status, the distance estimate, the taxi card lines. */
object HotelBack {
    /** What the offline MAP status is: tiles saved, or only the places list, or nothing. */
    fun mapStatus(areaSaved: Boolean, placesOnly: Boolean): String = when {
        areaSaved -> "Offline MAP: available. A map area is saved on this phone, so the map picture shows with no signal."
        placesOnly -> "Offline MAP: only the list of places is saved, not the map pictures. Save the area on the map first."
        else -> "Offline MAP: not saved. Save the area around your hotel on the map while you have signal."
    }

    /** The app has no turn-by-turn engine. This text is always shown, whatever the map status is. */
    const val NAV_STATUS = "Offline TURN-BY-TURN: not available in this app. Use the compass arrow and the straight-line distance at the top of this page, or open Organic Maps (free) which can navigate with no signal once its map is downloaded."

    /** "About 1.2 km in a straight line", with how old the position is. Always an estimate: roads are longer than the straight line. */
    fun distanceText(meters: Double, ageMinutes: Long?): String {
        val d = if (meters < 1000) "${(Math.round(meters / 10.0) * 10).coerceAtLeast(10)} m" else "%.1f km".format(java.util.Locale.US, meters / 1000)
        val age = when {
            ageMinutes == null -> ""
            ageMinutes < 1 -> ", from your position just now"
            ageMinutes < 120 -> ", from your last known position ($ageMinutes min old)"
            else -> ", from your last known position (${ageMinutes / 60} h old)"
        }
        return if (meters < 25) "You are at the hotel." else "About $d in a straight line$age. This is an estimate: the walking or driving route is longer."
    }

    /** The lines of the full-screen card for a taxi driver, top to bottom. Empty parts are left out. */
    data class TaxiLines(val request: String, val name: String, val local: String, val english: String, val phone: String)

    fun taxiLines(request: String, name: String, localAddress: String, englishAddress: String, phone: String) =
        TaxiLines(request.trim(), name.trim(), localAddress.trim(), englishAddress.trim(), phone.trim())

    /** The text to copy or share: name, both addresses, phone, coordinates. */
    fun shareText(name: String, local: String, english: String, phone: String, at: LatLon?): String = buildList {
        if (name.isNotBlank()) add(name.trim())
        if (local.isNotBlank()) add(local.trim())
        if (english.isNotBlank()) add(english.trim())
        if (phone.isNotBlank()) add("Phone: " + phone.trim())
        if (at != null) add(Nav.shareText(name.ifBlank { "My hotel" }, at))
    }.joinToString("\n")

    /** A phone number cleaned for dialling: digits and a leading plus only. */
    fun dialable(phone: String): String = phone.trim().let { p -> (if (p.startsWith("+")) "+" else "") + p.filter { it.isDigit() } }

    /** The language to offer for translating the address: the first language of the trip's country that is not English, or null. */
    fun localLanguage(country: String): String? = com.travelmate.app.lang.LangData.suggest(country).firstOrNull()?.takeIf { it != "en" }

    // ----- storage of the local-language address, per trip -----
    fun encodeLocal(m: Map<String, HotelLocal>): String = JSONObject().also { o -> m.filterValues { it.text.isNotBlank() }.forEach { (k, v) -> o.put(k, JSONObject().put("t", v.text).put("s", v.source.name)) } }.toString()

    fun decodeLocal(json: String?): Map<String, HotelLocal> = runCatching {
        val o = JSONObject(json ?: return emptyMap())
        o.keys().asSequence().mapNotNull { k -> o.optJSONObject(k)?.let { k to HotelLocal(it.optString("t").take(400), LocalSource.entries.firstOrNull { s -> s.name == it.optString("s") } ?: LocalSource.TYPED) } }.toMap()
    }.getOrDefault(emptyMap())
}
