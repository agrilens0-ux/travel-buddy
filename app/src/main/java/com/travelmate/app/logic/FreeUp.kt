package com.travelmate.app.logic

import com.travelmate.app.lang.LangData
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** A saved map area a trip's Get ready downloaded. [box] is [south, west, north, east]. */
data class PackArea(val name: String, val bytes: Long, val box: List<Double> = emptyList())

/**
 * What one trip's Get ready downloaded (only what it downloaded itself, never what was already on the phone). Small, plain, no personal data
 * beyond a trip id and a place: it lives in its own settings file, is erased by "Erase all data", and is not carried in the backup (downloads are not).
 */
data class TripPackage(
    val tripId: String, val country: String,
    val langs: List<String> = emptyList(), val speech: List<String> = emptyList(),
    val areas: List<PackArea> = emptyList(), val routeBytes: Long = 0L,
    val anchorLat: Double? = null, val anchorLon: Double? = null, val at: Long = 0L,
) {
    fun toJson(): JSONObject = JSONObject().put("trip", tripId).put("country", country).put("langs", JSONArray(langs)).put("speech", JSONArray(speech))
        .put("areas", JSONArray().also { a -> areas.forEach { a.put(JSONObject().put("n", it.name).put("b", it.bytes).put("box", JSONArray(it.box))) } })
        .put("route", routeBytes).put("lat", anchorLat ?: JSONObject.NULL).put("lon", anchorLon ?: JSONObject.NULL).put("at", at)

    fun merge(o: TripPackage) = copy(
        langs = (langs + o.langs).distinct(), speech = (speech + o.speech).distinct(),
        areas = (areas.filter { a -> o.areas.none { it.name == a.name } } + o.areas), routeBytes = o.routeBytes.takeIf { it > 0 } ?: routeBytes,
        anchorLat = o.anchorLat ?: anchorLat, anchorLon = o.anchorLon ?: anchorLon, at = maxOf(at, o.at),
    )

    companion object {
        fun fromJson(o: JSONObject): TripPackage? = try {
            fun strs(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            TripPackage(
                o.getString("trip"), o.optString("country", ""), strs("langs"), strs("speech"),
                o.optJSONArray("areas")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { x ->
                    PackArea(x.getString("n"), x.optLong("b", 0), x.optJSONArray("box")?.let { b -> (0 until b.length()).map { b.getDouble(it) } } ?: emptyList()) } } } ?: emptyList(),
                o.optLong("route", 0), if (o.isNull("lat")) null else o.getDouble("lat"), if (o.isNull("lon")) null else o.getDouble("lon"), o.optLong("at", 0),
            )
        } catch (e: Exception) { null }
        fun listFromJson(s: String?): List<TripPackage> = try { JSONArray(s ?: "[]").let { a -> (0 until a.length()).mapNotNull { fromJson(a.getJSONObject(it)) } } } catch (e: Exception) { emptyList() }
        fun listToJson(l: List<TripPackage>): String = JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()
    }
}

/**
 * Free up storage after a trip. The rules, in one place, all pure:
 * - It only ever offers what that trip's Get ready downloaded (language packs, speech packs, map areas, route data).
 * - Never offered: anything another active or upcoming trip uses, the home country's own languages and maps, the home language (and English),
 *   or a shared item (the world overview). Never touched: the trip itself, notes, expenses, documents, plan, places.
 * - It is a suggestion only. Deleting needs a tap and a confirm, never automatic.
 */
object FreeUp {
    const val LATER_DAYS = 7

    enum class Kind { LANGUAGE, SPEECH, MAP, ROUTE }
    data class Item(val kind: Kind, val key: String, val title: String, val bytes: Long)
    data class Plan(val trip: Trip, val countryName: String, val items: List<Item>, val kept: List<String>) {
        val bytes: Long get() = items.sumOf { it.bytes }
        val isEmpty: Boolean get() = items.isEmpty()
    }

    /** The trip is over (end date passed or archived), or you are back home: the phone's mobile network says the home country and the trip abroad has started or has no dates. */
    fun tripFinished(t: Trip, today: LocalDate, homeCountry: String, networkSaysHome: Boolean): Boolean {
        if (t.country.isBlank()) return false
        if (homeCountry.isNotBlank() && t.country.equals(homeCountry, true)) return false          // a trip at home: nothing foreign to free
        if (t.archived) return true
        if (t.hasDates && today.isAfter(t.endDay)) return true
        val started = !t.hasDates || !today.isBefore(t.startDay)
        return networkSaysHome && homeCountry.isNotBlank() && started
    }

    /** A trip whose downloads must stay: not finished, not archived, and not at home. Active or upcoming trips protect what they use. */
    private fun protects(t: Trip, today: LocalDate, homeCountry: String, networkSaysHome: Boolean) =
        !t.archived && !tripFinished(t, today, homeCountry, networkSaysHome)

    private fun inside(box: List<Double>, lat: Double, lon: Double) = box.size == 4 && lat >= box[0] && lat <= box[2] && lon >= box[1] && lon <= box[3]

    /**
     * What may be deleted for [trip]. [packages] is every trip's record, [trips] every trip, [homeLanguages] the languages the traveller lives with
     * (the app's language), [sizeOfLang] and [sizeOfSpeech] the bytes to show per pack, [stillOnPhone] filters out what is already gone.
     */
    fun plan(
        trip: Trip, packages: List<TripPackage>, trips: List<Trip>, today: LocalDate, homeCountry: String, networkSaysHome: Boolean,
        homeLanguages: Set<String> = setOf("en"), sizeOfLang: (String) -> Long = { 0L }, sizeOfSpeech: (String) -> Long = { 0L },
        langOnPhone: (String) -> Boolean = { true }, speechOnPhone: (String) -> Boolean = { true }, areaOnPhone: (String) -> Boolean = { true },
    ): Plan {
        val countryName = if (trip.country.isBlank()) "this trip" else LangData.countryName(trip.country)
        val mine = packages.firstOrNull { it.tripId == trip.id } ?: return Plan(trip, countryName, emptyList(), emptyList())
        val others = trips.filter { it.id != trip.id && protects(it, today, homeCountry, networkSaysHome) }
        val otherPacks = packages.filter { p -> others.any { it.id == p.tripId } }
        val kept = mutableListOf<String>()
        val homeLangs = homeLanguages + LangData.BASE + (if (homeCountry.isBlank()) emptySet() else LangData.suggest(homeCountry).toSet())

        val keepLangs = homeLangs + others.flatMap { LangData.suggest(it.country) } + otherPacks.flatMap { it.langs }
        val keepSpeech = homeLangs + others.flatMap { LangData.suggest(it.country) } + otherPacks.flatMap { it.speech }
        val items = mutableListOf<Item>()
        mine.langs.distinct().filter(langOnPhone).forEach { code ->
            if (code in keepLangs) kept += "${LangData.name(code)} language pack (${if (code in homeLangs) "your own language" else "another trip uses it"})"
            else items += Item(Kind.LANGUAGE, code, "${LangData.name(code)} language pack", sizeOfLang(code))
        }
        mine.speech.distinct().filter(speechOnPhone).forEach { code ->
            if (code in keepSpeech) kept += "${LangData.name(code)} speech pack (still needed)"
            else items += Item(Kind.SPEECH, code, "${LangData.name(code)} speech pack", sizeOfSpeech(code))
        }
        mine.areas.filter { areaOnPhone(it.name) }.forEach { a ->
            val sharedByName = otherPacks.any { p -> p.areas.any { it.name == a.name } }
            // another upcoming trip whose hotel sits inside this saved box keeps it
            val coversOther = otherPacks.any { p -> p.anchorLat != null && p.anchorLon != null && inside(a.box, p.anchorLat, p.anchorLon) }
            val atHome = homeCountry.isNotBlank() && trip.country.equals(homeCountry, true)
            if (sharedByName || coversOther || atHome) kept += "${a.name} (another trip needs this map)"
            else items += Item(Kind.MAP, a.name, "Offline map: ${a.name}", a.bytes)
        }
        if (mine.routeBytes > 0) items += Item(Kind.ROUTE, "route", "Route data", mine.routeBytes)
        return Plan(trip, countryName, items, kept)
    }

    /** One plan per finished trip that still has something to delete, newest ended first. */
    fun plans(
        packages: List<TripPackage>, trips: List<Trip>, today: LocalDate, homeCountry: String, networkSaysHome: Boolean,
        homeLanguages: Set<String> = setOf("en"), sizeOfLang: (String) -> Long = { 0L }, sizeOfSpeech: (String) -> Long = { 0L },
        langOnPhone: (String) -> Boolean = { true }, speechOnPhone: (String) -> Boolean = { true }, areaOnPhone: (String) -> Boolean = { true },
    ): List<Plan> = trips.filter { tripFinished(it, today, homeCountry, networkSaysHome) }
        .map { plan(it, packages, trips, today, homeCountry, networkSaysHome, homeLanguages, sizeOfLang, sizeOfSpeech, langOnPhone, speechOnPhone, areaOnPhone) }
        .filter { !it.isEmpty }.sortedByDescending { it.trip.endDay?.toEpochDay() ?: 0L }

    /** The state of the suggestion for one trip. */
    data class State(val laterUntilDay: Long = 0L, val dismissed: Boolean = false, val notified: Boolean = false)

    /** Show the Home card now? Not when dismissed for good, or "Later" was pressed less than 7 days ago. */
    fun due(s: State, todayEpochDay: Long): Boolean = !s.dismissed && todayEpochDay >= s.laterUntilDay
    fun laterUntil(todayEpochDay: Long): Long = todayEpochDay + LATER_DAYS
    /** The generic notification is sent once per trip, only while the card is due. */
    fun shouldNotify(s: State, todayEpochDay: Long): Boolean = due(s, todayEpochDay) && !s.notified

    fun title(p: Plan) = "Welcome home. Free up ${OfflineLogic.size(p.bytes)}"
    fun question(p: Plan): String {
        val parts = buildList {
            if (p.items.any { it.kind == Kind.LANGUAGE || it.kind == Kind.SPEECH }) add("language packs")
            if (p.items.any { it.kind == Kind.MAP }) add("offline maps")
            if (p.items.any { it.kind == Kind.ROUTE }) add("route data")
        }
        return "Delete the ${p.countryName} package (${parts.joinToString(", ")})?"
    }
}
