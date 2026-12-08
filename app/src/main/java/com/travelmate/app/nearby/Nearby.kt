package com.travelmate.app.nearby

import com.travelmate.app.ai.Http
import com.travelmate.app.data.Place
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

class NearbyException(message: String) : Exception(message)

/**
 * Finds restaurants, clubs, bars, hospitals, pharmacies, ATMs, transport and police near a point, using OpenStreetMap data from the
 * free Overpass service. Only the coordinates are sent. The results are saved on the phone, so the list works offline.
 */
object Nearby {
    const val FOOD = "FOOD"; const val HOSPITAL = "HOSPITAL"; const val PHARMACY = "PHARMACY"
    const val ATM = "ATM"; const val TRANSPORT = "TRANSPORT"; const val POLICE = "POLICE"
    const val CLUB = "CLUB"; const val BAR = "BAR"
    /** Not a saved category: a view of the FOOD places that the map marks as vegetarian or vegan. See [vegetarianView]. */
    const val VEG = "VEG"

    val labels = linkedMapOf(FOOD to "Food", VEG to "Vegetarian (marked on map)", CLUB to "Clubs", BAR to "Bars and pubs", HOSPITAL to "Hospitals", PHARMACY to "Pharmacies", ATM to "ATMs and banks", TRANSPORT to "Transport", POLICE to "Police")

    // Kinds that need their own small question (fetched when the user opens that tile, saved on the phone like the rest).
    const val HOTEL = "HOTEL"; const val ATTRACTION = "ATTRACTION"; const val SUPERMARKET = "SUPERMARKET"
    const val EXCHANGE = "EXCHANGE"; const val SHOPPING = "SHOPPING"; const val FIRE = "FIRE"; const val AIRPORT = "AIRPORT"; const val TOILET = "TOILET"
    /** A view of the saved TRANSPORT places that are taxi stands (nothing extra is stored). */
    const val TAXI = "TAXI"
    // Views over the saved places (nothing extra is stored for these).
    const val INDIAN = "INDIAN"; const val BANK = "BANK"; const val EMERGENCY = "EMERGENCY"; const val NIGHTLIFE = "NIGHTLIFE"; const val MORE = "MORE"

    /** Saved kinds that come from [queryMore], not from [query]. */
    val moreLabels = linkedMapOf(HOTEL to "Hotels", ATTRACTION to "Attractions", SUPERMARKET to "Supermarkets", EXCHANGE to "Currency exchange", SHOPPING to "Shopping", FIRE to "Fire stations", AIRPORT to "Airports", TOILET to "Toilets")

    /** The tiles of the Nearby page, in order. The key is what Home and the Assistant send (see NearbyBus); More opens the extra row [moreTiles]. */
    val tiles = linkedMapOf(FOOD to "Food", VEG to "Veg food", INDIAN to "Indian food", SUPERMARKET to "Supermarkets", HOTEL to "Hotels", ATTRACTION to "Attractions",
        ATM to "ATM", EXCHANGE to "Currency exchange", BANK to "Bank", HOSPITAL to "Hospital", PHARMACY to "Pharmacy", POLICE to "Police",
        EMERGENCY to "Emergency services", TRANSPORT to "Transport", SHOPPING to "Shopping", NIGHTLIFE to "Nightlife", TOILET to "Toilet", TAXI to "Taxi", MORE to "More")
    val moreTiles = linkedMapOf(CLUB to "Clubs", BAR to "Bars and pubs", FIRE to "Fire stations")
    /** Every key NearbyBus may carry. */
    val allKeys: Set<String> get() = labels.keys + tiles.keys + moreTiles.keys
    /** The distance chips. Up to 2 km the saved question is the same as on iPhone; 5 and 10 km use the big-circle handling. */
    val radii = listOf(500, 1000, 2000, 5000, 10000)

    /** The transport filter chips: key (a place kind) to label. Null key means all. */
    val transportKinds = linkedMapOf("" to "All", "airport" to "Airports", "rail" to "Railway", "bus" to "Bus stops", "taxi" to "Taxis")

    /** Which extra kinds must be downloaded for this tile (empty when the base list holds it already). */
    fun moreNeeded(key: String): List<String> = when (key) {
        HOTEL, ATTRACTION, SUPERMARKET, EXCHANGE, SHOPPING, FIRE, TOILET -> listOf(key)
        EMERGENCY -> listOf(FIRE)
        TRANSPORT -> listOf(AIRPORT)
        else -> emptyList()
    }

    /** The saved places a tile shows, nearest first is the caller's job. [transportKind] narrows Transport to one kind. */
    fun select(key: String, places: List<Place>, transportKind: String = ""): List<Place> = when (key) {
        INDIAN -> places.filter { it.category == FOOD && info(it.extra).cuisine.lowercase().contains("indian") }
        BANK -> places.filter { it.category == ATM && info(it.extra).kind == "bank" }
        ATM -> places.filter { it.category == ATM && info(it.extra).kind != "bank" }
        EMERGENCY -> places.filter { (it.category == HOSPITAL && info(it.extra).kind == "emergency") || it.category == POLICE || it.category == FIRE }
        NIGHTLIFE -> places.filter { it.category == CLUB || it.category == BAR }
        TAXI -> places.filter { it.category == TRANSPORT && info(it.extra).kind == "taxi" }
        TRANSPORT -> places.filter { (it.category == TRANSPORT || it.category == AIRPORT) && (transportKind.isEmpty() || info(it.extra).kind == transportKind) }
        else -> places.filter { it.category == key }
    }

    /** A message other apps can show: the name and a link that opens the spot in any maps app. */
    fun shareText(name: String, lat: Double, lon: Double): String =
        "$name\nhttps://www.openstreetmap.org/?mlat=${"%.5f".format(java.util.Locale.US, lat)}&mlon=${"%.5f".format(java.util.Locale.US, lon)}#map=18/${"%.5f".format(java.util.Locale.US, lat)}/${"%.5f".format(java.util.Locale.US, lon)}"

    /** Public Overpass servers, tried in order. Any one of them can be busy or down. Tests point this at a local fake. */
    internal var servers = listOf(
        "https://overpass.openstreetmap.fr/api/interpreter", "https://overpass.private.coffee/api/interpreter",
        "https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter",
    )
    private var lastFetchAt = 0L
    /** Tests set this to force a short wait. Normally null: the wait depends on the radius, see [readTimeoutFor]. */
    internal var readTimeoutMs: Int? = null
    internal fun resetThrottle() { lastFetchAt = 0L }

    /** True when the saved list already covers this spot: same area (within 150 m), the radius is big enough and it is under 6 hours old. */
    fun isFresh(savedLat: Double, savedLon: Double, savedAtMillis: Long, savedRadiusM: Int, lat: Double, lon: Double, radiusM: Int, now: Long = System.currentTimeMillis()): Boolean =
        savedAtMillis > 0 && now - savedAtMillis < 6 * 3_600_000L && savedRadiusM >= radiusM &&
            com.travelmate.app.logic.Geo.distanceKm(savedLat, savedLon, lat, lon) * 1000.0 < 150.0

    /**
     * The Overpass question for everything useful within [radiusM] metres. Kept small on purpose.
     * Places drawn as a building outline ("way") are included for food, clubs and bars: many are mapped that way, and "out center" gives their middle point.
     */
    fun query(lat: Double, lon: Double, radiusM: Int = 1000): String {
        val a = "(around:$radiusM,${"%.5f".format(java.util.Locale.US, lat)},${"%.5f".format(java.util.Locale.US, lon)})"
        return "[out:json][timeout:${queryTimeoutSec(radiusM)}]${if (radiusM > SMALL_RADIUS_M) "[maxsize:268435456]" else ""};(" +
            "node$a[amenity~\"^(restaurant|cafe|fast_food|nightclub|bar|pub|hospital|clinic|pharmacy|atm|bank|police|taxi)$\"];" +
            "way$a[amenity~\"^(restaurant|cafe|fast_food|nightclub|bar|pub)$\"];" +
            "node$a[highway=bus_stop];node$a[railway~\"^(station|subway_entrance|tram_stop)$\"];" +
            ");out center body ${outLimit(radiusM)};"
    }

    /** Radii up to this use the original small query (kept identical to the iOS app). Bigger ones get more time, more room and more rows. */
    const val SMALL_RADIUS_M = 2000
    /** How long the server may work on the question. A 5 km circle in a big city is a lot of data. */
    fun queryTimeoutSec(radiusM: Int): Int = if (radiusM <= SMALL_RADIUS_M) 25 else if (radiusM <= 5000) 60 else 90
    /** The most rows asked for. Overpass cuts the list at this number in no particular order, so it is set high for big circles. */
    fun outLimit(radiusM: Int): Int = if (radiusM <= SMALL_RADIUS_M) 300 else if (radiusM <= 5000) 1500 else 3000
    /** How long the phone waits for one server before trying the next. Bigger circles take the server longer. */
    fun readTimeoutFor(radiusM: Int): Int = readTimeoutMs ?: when { radiusM <= 1000 -> 15_000; radiusM <= SMALL_RADIUS_M -> 25_000; radiusM <= 5000 -> 45_000; else -> 70_000 }

    /** The most places kept per kind, nearest first, so one busy kind (food) cannot crowd out the others and the saved list stays small. */
    val caps = mapOf(FOOD to 250, BAR to 120, CLUB to 80, HOSPITAL to 100, PHARMACY to 100, ATM to 120, TRANSPORT to 150, POLICE to 60,
        HOTEL to 150, ATTRACTION to 150, SUPERMARKET to 100, EXCHANGE to 60, SHOPPING to 150, FIRE to 60, AIRPORT to 20, TOILET to 100)

    private val moreFilters = mapOf(
        HOTEL to listOf("[tourism~\"^(hotel|hostel|guest_house|motel|apartment)$\"]"),
        ATTRACTION to listOf("[tourism~\"^(attraction|museum|viewpoint|gallery|zoo|theme_park)$\"]"),
        SUPERMARKET to listOf("[shop=supermarket]"),
        EXCHANGE to listOf("[amenity=bureau_de_change]"),
        SHOPPING to listOf("[shop~\"^(mall|department_store|clothes|shoes|jewelry|gift|electronics|bag|books|variety_store)$\"]", "[amenity=marketplace]"),
        FIRE to listOf("[amenity=fire_station]"),
        AIRPORT to listOf("[aeroway=aerodrome]"),
        TOILET to listOf("[amenity=toilets]"),
    )

    /** The Overpass question for ONE extra kind (hotels, attractions...). Small, because it asks for a single kind. Same time/size rules as [query]. */
    fun queryMore(category: String, lat: Double, lon: Double, radiusM: Int = 1000): String {
        val a = "(around:$radiusM,${"%.5f".format(java.util.Locale.US, lat)},${"%.5f".format(java.util.Locale.US, lon)})"
        val parts = (moreFilters[category] ?: emptyList()).flatMap { f -> listOf("node$a$f;", "way$a$f;") }.joinToString("")
        return "[out:json][timeout:${queryTimeoutSec(radiusM)}]${if (radiusM > SMALL_RADIUS_M) "[maxsize:268435456]" else ""};($parts);out center body ${outLimit(radiusM)};"
    }

    /** Keeps the nearest [caps] places of each kind, and returns everything sorted by distance from the point. */
    fun capNearest(places: List<Place>, lat: Double, lon: Double): List<Place> =
        places.distinctBy { it.id }.sortedBy { com.travelmate.app.logic.Geo.distanceKm(lat, lon, it.lat, it.lon) }
            .groupBy { it.category }.flatMap { (c, l) -> l.take(caps[c] ?: 100) }
            .sortedBy { com.travelmate.app.logic.Geo.distanceKm(lat, lon, it.lat, it.lon) }

    /** Joins two lists of the same area (for example the quick small search and the wide one). A place in both counts once; [newer] wins. */
    fun merge(older: List<Place>, newer: List<Place>): List<Place> = (newer + older).distinctBy { it.id }

    /** "250 m", "1 km", "2.5 km". */
    fun radiusText(m: Int): String = if (m < 1000) "$m m" else if (m % 1000 == 0) "${m / 1000} km" else "${"%.1f".format(java.util.Locale.US, m / 1000.0)} km"

    /** "Food 40, Bars and pubs 12 ..." for the kinds that have places. */
    fun countsText(places: List<Place>): String {
        val n = places.groupingBy { it.category }.eachCount()
        return labels.filterKeys { it != VEG && (n[it] ?: 0) > 0 }.entries.joinToString(", ") { "${it.value} ${n[it.key]}" }
    }

    /**
     * Overpass sometimes answers 200 but says in a "remark" that it ran out of time or memory, with nothing or a cut-off list.
     * Then the next server should be asked instead of trusting it.
     */
    fun isBusyReply(json: String): Boolean {
        val o = try { JSONObject(json) } catch (e: JSONException) { return false }
        val remark = o.optString("remark").lowercase()
        if (remark.isEmpty()) return false
        val failed = "timed out" in remark || "out of memory" in remark || "too busy" in remark || "runtime error" in remark
        return failed && (o.optJSONArray("elements")?.length() ?: 0) == 0
    }

    /** What the map says about vegetarian food at a place. Only what is written on the map; [UNKNOWN] means nobody has written anything. */
    enum class Veg(val label: String) {
        ONLY("Vegetarian only"), VEGAN_ONLY("Vegan only"), OPTIONS("Has vegetarian options"), VEGAN_OPTIONS("Has vegan options"),
        NO("Marked: no vegetarian food"), UNKNOWN("Vegetarian food: not marked on the map");
        val marked get() = this == ONLY || this == VEGAN_ONLY || this == OPTIONS || this == VEGAN_OPTIONS
    }

    /** Reads the diet tags. "cuisine=vegetarian/vegan" counts as only. A positive mark beats a "no" if the map contradicts itself. */
    fun vegStatus(tags: JSONObject): Veg {
        val cuisine = tags.optString("cuisine").lowercase().split(';', ',').map { it.trim() }
        val vegT = tags.optString("diet:vegetarian").trim().lowercase(); val veganT = tags.optString("diet:vegan").trim().lowercase()
        return when {
            vegT == "only" || "vegetarian" in cuisine -> Veg.ONLY
            veganT == "only" || "vegan" in cuisine -> Veg.VEGAN_ONLY
            vegT == "yes" -> Veg.OPTIONS
            veganT == "yes" -> Veg.VEGAN_OPTIONS
            vegT == "no" -> Veg.NO
            else -> Veg.UNKNOWN
        }
    }

    /** The category and the kind of place (for example "bus", "bank", "pub"), or null if it is not one we show. */
    internal fun classify(tags: JSONObject): Pair<String, String>? {
        val amenity = tags.optString("amenity")
        return when {
            amenity in setOf("restaurant", "cafe", "fast_food") -> FOOD to amenity
            amenity == "nightclub" -> CLUB to "nightclub"
            amenity == "bar" || amenity == "pub" -> BAR to amenity
            amenity in setOf("hospital", "clinic") -> HOSPITAL to (if (tags.optString("emergency") == "yes") "emergency" else "")
            amenity == "pharmacy" -> PHARMACY to ""
            amenity == "atm" -> ATM to "atm"
            amenity == "bank" -> ATM to "bank"
            amenity == "police" -> POLICE to ""
            amenity == "taxi" -> TRANSPORT to "taxi"
            tags.optString("highway") == "bus_stop" -> TRANSPORT to "bus"
            tags.optString("railway") in setOf("station", "subway_entrance", "tram_stop") -> TRANSPORT to "rail"
            amenity == "fire_station" -> FIRE to ""
            amenity == "bureau_de_change" -> EXCHANGE to ""
            tags.optString("tourism") in setOf("hotel", "hostel", "guest_house", "motel", "apartment") -> HOTEL to tags.optString("tourism")
            tags.optString("tourism") in setOf("attraction", "museum", "viewpoint", "gallery", "zoo", "theme_park") -> ATTRACTION to tags.optString("tourism")
            tags.optString("shop") == "supermarket" -> SUPERMARKET to ""
            tags.optString("shop").isNotEmpty() && tags.optString("shop") in setOf("mall", "department_store", "clothes", "shoes", "jewelry", "gift", "electronics", "bag", "books", "variety_store") -> SHOPPING to tags.optString("shop")
            amenity == "marketplace" -> SHOPPING to "market"
            tags.optString("aeroway") == "aerodrome" -> AIRPORT to "airport"
            amenity == "toilets" -> TOILET to "toilets"
            else -> null
        }
    }

    private fun fallbackName(category: String, kind: String) = when {
        category == TRANSPORT && kind == "bus" -> "Bus stop"
        category == TRANSPORT && kind == "rail" -> "Station"
        category == TRANSPORT -> "Taxi stand"
        category == HOTEL -> "Hotel"
        category == SUPERMARKET -> "Supermarket"
        category == EXCHANGE -> "Currency exchange"
        category == FIRE -> "Fire station"
        category == AIRPORT -> "Airport"
        category == TOILET -> "Public toilet"
        category == SHOPPING -> "Shop"
        category == ATTRACTION -> "Attraction"
        category == ATM && kind == "bank" -> "Bank"
        category == ATM -> "ATM"
        category == BAR && kind == "pub" -> "Pub"
        category == BAR -> "Bar"
        category == CLUB -> "Club"
        category == FOOD && kind == "cafe" -> "Cafe"
        category == FOOD && kind == "fast_food" -> "Fast food"
        category == FOOD -> "Restaurant"
        else -> labels[category]?.removeSuffix("s") ?: "Place"
    }

    /** Everything free that OpenStreetMap says about a place, read back from [Place.extra]. Blank fields mean the map has nothing. */
    data class PlaceInfo(
        val kind: String = "", val veg: Veg = Veg.UNKNOWN, val cuisine: String = "", val openingHours: String = "", val phone: String = "",
        val website: String = "", val address: String = "", val wheelchair: String = "", val takeaway: String = "", val outdoorSeating: String = "",
        val brand: String = "", val wikipedia: String = "", val description: String = "",
    )

    private val spaces = Regex("\\s+")
    private fun clean(v: String, max: Int) = v.trim().replace(spaces, " ").take(max)

    /** Packs the useful tags into the short text saved in [Place.extra] (JSON; blank fields are left out). */
    internal fun packExtra(kind: String, tags: JSONObject): String {
        val o = JSONObject()
        fun put(k: String, v: String, max: Int = 120) { val c = clean(v, max); if (c.isNotEmpty()) o.put(k, c) }
        put("k", kind)
        val veg = vegStatus(tags); if (veg != Veg.UNKNOWN) o.put("veg", veg.name)
        put("cu", tags.optString("cuisine").replace(";", ", ").replace("_", " "))
        put("oh", tags.optString("opening_hours"), 300)
        put("ph", tags.optString("phone").ifBlank { tags.optString("contact:phone") }, 40)
        put("web", tags.optString("website").ifBlank { tags.optString("contact:website") }, 200)
        val street = listOf(tags.optString("addr:housenumber"), tags.optString("addr:street")).filter { it.isNotBlank() }.joinToString(" ")
        put("addr", listOf(street, tags.optString("addr:city")).filter { it.isNotBlank() }.joinToString(", "), 160)
        put("wc", tags.optString("wheelchair"), 10)
        put("tk", tags.optString("takeaway"), 10)
        put("os", tags.optString("outdoor_seating"), 10)
        put("br", tags.optString("brand"), 60)
        put("wp", tags.optString("wikipedia"), 160)
        put("des", tags.optString("description:en").ifBlank { tags.optString("description") }, 240)
        return o.toString()
    }

    /** Reads [Place.extra]. Old saved lists held a plain word such as "veg" or "bank"; those still work. */
    fun info(extra: String): PlaceInfo {
        if (!extra.startsWith("{")) return PlaceInfo(kind = if (extra == "veg") "" else extra, veg = if (extra == "veg") Veg.OPTIONS else Veg.UNKNOWN)
        val o = try { JSONObject(extra) } catch (e: JSONException) { return PlaceInfo() }
        return PlaceInfo(o.optString("k"), runCatching { Veg.valueOf(o.optString("veg", "UNKNOWN")) }.getOrDefault(Veg.UNKNOWN), o.optString("cu"), o.optString("oh"), o.optString("ph"),
            o.optString("web"), o.optString("addr"), o.optString("wc"), o.optString("tk"), o.optString("os"), o.optString("br"), o.optString("wp"), o.optString("des"))
    }

    /**
     * What the "Vegetarian" chip shows. First: food places the map marks as vegetarian or vegan (vegetarian-only first).
     * Second: food places with nothing marked, so the user can still ask there. Places marked "no vegetarian food" are left out.
     */
    fun vegetarianView(places: List<Place>): Pair<List<Place>, List<Place>> {
        val food = places.filter { it.category == FOOD }
        val marked = food.filter { info(it.extra).veg.marked }.sortedBy { info(it.extra).veg.ordinal }
        return marked to food.filter { info(it.extra).veg == Veg.UNKNOWN }
    }

    /** Walking time in whole minutes for a straight-line distance: streets are about 30% longer than the crow flies, walking at 5 km/h. At least 1. */
    fun walkMinutes(straightMetres: Double): Int = maxOf(1, Math.ceil(straightMetres * 1.3 / 5000.0 * 60.0).toInt())

    private fun yesNo(v: String, yes: String, no: String) = when (v) { "yes" -> yes; "no" -> no; else -> null }

    /** One plain-English line built only from what the map says. Never invents anything. */
    fun describe(name: String, category: String, i: PlaceInfo): String {
        val noun = when (category) {
            FOOD -> when (i.kind) { "cafe" -> "cafe"; "fast_food" -> "fast food place"; else -> "restaurant" }
            CLUB -> "night club"
            BAR -> if (i.kind == "pub") "pub" else "bar"
            HOSPITAL -> if (i.kind == "emergency") "hospital with an emergency department" else "hospital or clinic"
            PHARMACY -> "pharmacy"
            ATM -> if (i.kind == "bank") "bank" else "cash machine"
            POLICE -> "police station"
            TRANSPORT -> when (i.kind) { "bus" -> "bus stop"; "rail" -> "train or metro stop"; else -> "taxi stand" }
            HOTEL -> when (i.kind) { "hostel" -> "hostel"; "guest_house" -> "guest house"; "motel" -> "motel"; "apartment" -> "apartment stay"; else -> "hotel" }
            ATTRACTION -> when (i.kind) { "museum" -> "museum"; "viewpoint" -> "viewpoint"; "gallery" -> "gallery"; "zoo" -> "zoo"; "theme_park" -> "theme park"; else -> "attraction" }
            SUPERMARKET -> "supermarket"
            EXCHANGE -> "currency exchange"
            SHOPPING -> if (i.kind == "market") "market" else if (i.kind == "mall") "shopping mall" else "shop"
            FIRE -> "fire station"
            AIRPORT -> "airport"
            TOILET -> "public toilet"
            else -> "place"
        }
        val cuisine = i.cuisine.takeIf { it.isNotBlank() && category == FOOD }
        val article = if ((cuisine ?: noun).first().lowercaseChar() in "aeiou") "An" else "A"
        val head = article + " " + (if (cuisine != null) "$cuisine " else "") + noun + (if (i.brand.isNotBlank() && !name.contains(i.brand, true)) " (${i.brand})" else "")
        val bits = ArrayList<String>()
        if (category == FOOD || category == BAR) when (i.veg) {
            Veg.ONLY -> bits += "vegetarian food only"; Veg.VEGAN_ONLY -> bits += "vegan food only"
            Veg.OPTIONS -> bits += "has vegetarian options"; Veg.VEGAN_OPTIONS -> bits += "has vegan options"; else -> {}
        }
        yesNo(i.takeaway, "takeaway available", "no takeaway")?.let { bits += it }
        yesNo(i.outdoorSeating, "outdoor seating", "no outdoor seating")?.let { bits += it }
        when (i.wheelchair) { "yes" -> bits += "wheelchair accessible"; "limited" -> bits += "limited wheelchair access"; "no" -> bits += "not wheelchair accessible" }
        val s = head + (if (bits.isNotEmpty()) ": " + bits.joinToString(", ") else "") + "."
        return if (i.description.isNotBlank()) s + " " + i.description.trim().let { if (it.last() in ".!?") it else "$it." } else s
    }

    /** Where Google Maps shows this place with its reviews. Opening it in the browser or the Maps app is the user's own choice: only then does Google see the name and spot. */
    fun googleMapsUrl(name: String, lat: Double, lon: Double): String =
        "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode("$name ${String.format(java.util.Locale.US, "%.5f,%.5f", lat, lon)}", "UTF-8")

    private val wikiTag = Regex("^([a-z]{2,3}):(.{1,150})$")

    /** Splits a "wikipedia" tag such as "en:Hoan Kiem Lake" into language and title. Null if it is not that form. */
    fun wikipediaRef(tag: String): Pair<String, String>? {
        val m = wikiTag.find(tag.trim()) ?: return null
        return m.groupValues[1] to m.groupValues[2].trim()
    }

    private val dayNames = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    private val ruleRe = Regex("^((?:Mo|Tu|We|Th|Fr|Sa|Su)(?:-(?:Mo|Tu|We|Th|Fr|Sa|Su))?(?:,(?:Mo|Tu|We|Th|Fr|Sa|Su)(?:-(?:Mo|Tu|We|Th|Fr|Sa|Su))?)*)?\\s*((?:\\d{1,2}:\\d{2}-\\d{1,2}:\\d{2})(?:,\\s*\\d{1,2}:\\d{2}-\\d{1,2}:\\d{2})*|off|closed)$")
    private val timeRe = Regex("(\\d{1,2}):(\\d{2})")

    /**
     * Reads simple opening hours like "Mo-Fr 09:00-18:00; Sa 10:00-14:00; Su off" and says if it is open at [at], by the phone's clock.
     * Null when the text is empty or too complicated to be sure (holidays, sunrise, months...).
     */
    fun openNow(openingHours: String, at: java.time.LocalDateTime): Boolean? {
        val text = openingHours.trim()
        if (text.isEmpty()) return null
        if (text == "24/7") return true
        val perDay = arrayOfNulls<List<IntRange>>(7)
        for (rule in text.split(';').map { it.trim() }.filter { it.isNotEmpty() }) {
            val m = ruleRe.find(rule) ?: return null
            val daySet = HashSet<Int>()
            val dayText = m.groupValues[1]
            if (dayText.isEmpty()) daySet.addAll(0..6) else for (part in dayText.split(',')) {
                val ends = part.split('-'); val to = dayNames.indexOf(ends.last())
                var d = dayNames.indexOf(ends[0]); daySet += d
                while (d != to) { d = (d + 1) % 7; daySet += d }
            }
            val times = m.groupValues[2]
            val ranges: List<IntRange> = if (times == "off" || times == "closed") emptyList() else times.split(',').map { r ->
                val t = timeRe.findAll(r).map { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }.toList()
                if (t.size != 2 || t.any { it > 24 * 60 }) return null
                t[0]..t[1]
            }
            for (d in daySet) perDay[d] = ranges        // a later rule overrides an earlier one for the same day, as in OpenStreetMap
        }
        val today = at.dayOfWeek.value - 1; val yesterday = (today + 6) % 7
        val minute = at.hour * 60 + at.minute
        val now = perDay[today].orEmpty().any { r -> if (r.last > r.first) minute >= r.first && minute < r.last else minute >= r.first }
        val late = perDay[yesterday].orEmpty().any { r -> r.last <= r.first && minute < r.last }      // a range that runs past midnight, e.g. 18:00-02:00
        return now || late
    }

    /** Reads the Overpass reply. Skips anything incomplete. Buildings (ways) use their middle point and get a negative id so they never clash with a node. */
    fun parse(json: String, now: Long = System.currentTimeMillis()): List<Place> {
        val root = try { JSONObject(json) } catch (e: JSONException) { throw NearbyException("The places service sent a reply the app could not read.") }
        val arr = root.optJSONArray("elements") ?: return emptyList()
        val out = ArrayList<Place>()
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val tags = e.optJSONObject("tags") ?: continue
            val c = e.optJSONObject("center") ?: e
            // a truncated or odd element (text where a number belongs, a position off the globe) is skipped, never thrown on
            val la = c.optDouble("lat", Double.NaN); val lo = c.optDouble("lon", Double.NaN)
            if (!c.has("lat") || !c.has("lon") || !e.has("id") || !com.travelmate.app.logic.Geo.validLat(la) || !com.travelmate.app.logic.Geo.validLon(lo)) continue
            val rawId = e.optLong("id", Long.MIN_VALUE); if (rawId == Long.MIN_VALUE) continue
            val (cat, kind) = classify(tags) ?: continue
            val rawName = tags.optString("name:en").ifBlank { tags.optString("name") }
            if (rawName.isBlank() && (cat == ATTRACTION || cat == SHOPPING)) continue      // an unnamed viewpoint or shop is no use in a list
            val name = rawName.ifBlank { fallbackName(cat, kind) }
            val id = if (e.optString("type") == "way") -rawId else rawId
            out += Place(id, name.take(80), cat, la, lo, packExtra(kind, tags), now)
        }
        return out
    }

    /** Downloads places near a point. At most one request a minute, to be fair to the free service. */
    suspend fun fetch(lat: Double, lon: Double, radiusM: Int = 1000): List<Place> = withContext(Dispatchers.IO) {
        val wait = 60_000L - (System.currentTimeMillis() - lastFetchAt)
        if (wait > 0) throw NearbyException("Please wait ${wait / 1000 + 1} seconds before updating again.")
        val places = post(query(lat, lon, radiusM), lat, lon, radiusM)
        lastFetchAt = System.currentTimeMillis(); places
    }

    private var lastMoreAt = 0L
    /** Downloads ONE extra kind (see [moreLabels]) near a point. A short 8 second pause between these, because each is a small question. */
    suspend fun fetchMore(category: String, lat: Double, lon: Double, radiusM: Int = 1000): List<Place> = withContext(Dispatchers.IO) {
        val wait = 8_000L - (System.currentTimeMillis() - lastMoreAt)
        if (wait > 0) throw NearbyException("Please wait ${wait / 1000 + 1} seconds before asking again.")
        val places = post(queryMore(category, lat, lon, radiusM), lat, lon, radiusM)
        lastMoreAt = System.currentTimeMillis(); places
    }

    /** Asks the servers in turn and returns the nearest places of each kind. Throws [NearbyException] when none answered well. */
    private fun post(question: String, lat: Double, lon: Double, radiusM: Int): List<Place> {
        val body = "data=" + URLEncoder.encode(question, "UTF-8")
        var last: NearbyException? = null
        for (server in servers) {
            try {
                val r = Http.call("POST", server, mapOf("Content-Type" to "application/x-www-form-urlencoded", "User-Agent" to "TravelMate/0.1 (Android; nearby places)"), body, readTimeoutFor(radiusM))
                if (r.status in 200..299) {
                    if (isBusyReply(r.body)) { last = NearbyException("The places service is busy. Try again in a minute."); continue }      // it ran out of time: try the next server
                    val places = try { parse(r.body) } catch (e: NearbyException) { last = e; continue }      // a damaged reply: try the next server
                    return capNearest(places, lat, lon)
                }
                last = NearbyException(if (r.status == 429 || r.status == 504 || r.status == 503 || r.status == 502) "The places service is busy. Try again in a minute." else "The places service answered ${r.status}.")
            } catch (e: com.travelmate.app.ai.AiException) { last = NearbyException("The places service did not answer: there is no internet, or the free service is busy. Try again in a minute.") }
        }
        throw last ?: NearbyException("The places service is not available.")
    }
}
