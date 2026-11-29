package com.travelmate.app.logic

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** One place to browse, read from the bundled assets/destinations/destinations.json. */
data class Destination(
    val id: String,
    val name: String,
    val city: String,
    val region: String,
    val country: String,
    val countryCode: String,
    val isIndia: Boolean,
    val tagline: String,
    val description: String,
    val longDescription: String,
    val bestSeason: String,
    /** Best months as numbers 1 to 12, in calendar order. */
    val months: List<Int>,
    /** Photo address (Unsplash). The app uses the bundled copy when there is one, see [Destinations.imageAsset]. Empty means no photo. */
    val image: String,
    /** Travel mood ids (see [Destinations.MOODS_ASSET]). */
    val moods: List<String> = emptyList(),
    /** Optional trip guide (new places have it, older ones may not). See [DestinationGuide]. */
    val guide: DestinationGuide = DestinationGuide(),
    /** Photo credit line for a photo that is not from Unsplash (author, licence, source). Empty for Unsplash photos. */
    val photoCredit: String = "",
)

/** One day of a sample itinerary: a short title and one plain paragraph. */
data class GuideDay(val title: String, val text: String)

/**
 * The trip-planning part of a place. Every field is optional, so places without a guide still work.
 * Texts are written from stable general knowledge. Prices, opening times and entry rules are never given as numbers
 * and are marked "check before you go".
 */
data class DestinationGuide(
    /** Typical number of days worth spending, e.g. "4 to 5 days". */
    val bestDays: String = "",
    val highlights: List<String> = emptyList(),
    /** Classic routes or well-known tour packages: "Name: what it covers". */
    val routes: List<String> = emptyList(),
    val bookAhead: List<String> = emptyList(),
    /** Plain-words budget band, e.g. "Mid to high". */
    val budget: String = "",
    val gettingAround: String = "",
    val food: List<String> = emptyList(),
    val itinerary: List<GuideDay> = emptyList(),
) {
    val isEmpty: Boolean get() = bestDays.isEmpty() && highlights.isEmpty() && routes.isEmpty() && bookAhead.isEmpty() && budget.isEmpty() &&
        gettingAround.isEmpty() && food.isEmpty() && itinerary.isEmpty()
}

/** One travel mood such as Romance. [description] is one plain line for the caption. */
data class DestinationMood(val id: String, val label: String, val description: String)

/** Browsing and inspiration data for the Destinations screen and the seasonal guide. Pure logic, no Android. */
object Destinations {
    const val ASSET = "destinations/destinations.json"
    fun imageAsset(s: Destination) = "destinations/img/${s.id}.webp"

    enum class Filter(val label: String) { ALL("All"), INDIA("India"), INTERNATIONAL("International"), THIS_MONTH("Best this month") }

    private val MONTH_NAMES = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    /** 1 to 12 gives the English name. Anything else gives an empty text. */
    fun monthName(month: Int): String = MONTH_NAMES.getOrElse(month - 1) { "" }
    fun shortMonth(month: Int): String = monthName(month).take(3)

    /** "December" gives 12, "dec" gives 12, unknown gives null. */
    fun monthNumber(name: String): Int? {
        val n = name.trim().lowercase()
        if (n.length < 3) return null
        val i = MONTH_NAMES.indexOfFirst { it.lowercase() == n || (n.length == 3 && it.lowercase().startsWith(n)) }
        return if (i >= 0) i + 1 else null
    }

    // ------------------------------------------------------------------ loading
    private fun strings(a: JSONArray?): List<String> = a?.let { x -> (0 until x.length()).map { x.optString(it).trim() }.filter { it.isNotEmpty() } } ?: emptyList()

    private fun parseGuide(o: JSONObject?): DestinationGuide {
        if (o == null) return DestinationGuide()
        val days = o.optJSONArray("itinerary")?.let { a ->
            (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { d -> GuideDay(d.optString("title").trim(), d.optString("text").trim()) } }.filter { it.text.isNotEmpty() }
        } ?: emptyList()
        return DestinationGuide(
            bestDays = o.optString("bestDays").trim(), highlights = strings(o.optJSONArray("highlights")), routes = strings(o.optJSONArray("routes")),
            bookAhead = strings(o.optJSONArray("bookAhead")), budget = o.optString("budget").trim(), gettingAround = o.optString("gettingAround").trim(),
            food = strings(o.optJSONArray("food")), itinerary = days,
        )
    }

    /** Reads the bundled JSON text. Entries without a name or country are skipped. Never throws. */
    fun parse(json: String): List<Destination> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val out = ArrayList<Destination>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim(); val country = o.optString("country").trim()
            val id = o.optString("id").trim()
            if (name.isEmpty() || country.isEmpty() || id.isEmpty()) continue
            val ms = o.optJSONArray("months")
            val months = (0 until (ms?.length() ?: 0)).mapNotNull { monthNumber(ms!!.optString(it)) }.distinct().sorted()
            out += Destination(
                id = id, name = name, city = o.optString("city").trim(), region = o.optString("region").trim(), country = country,
                countryCode = o.optString("countryCode").trim().uppercase(), isIndia = o.optBoolean("isIndia", false),
                tagline = o.optString("tagline").trim(), description = o.optString("description").trim(),
                longDescription = o.optString("longDescription").trim(), bestSeason = o.optString("bestSeason").trim(),
                months = months, image = o.optString("image").trim(),
                guide = parseGuide(o.optJSONObject("guide")), photoCredit = o.optString("photoCredit").trim(),
                moods = o.optJSONArray("moods")?.let { a -> (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotEmpty() }.distinct() } ?: emptyList(),
            )
        }
        return ordered(out)
    }

    /** Stable order: India first, then by name (accents ignored), then by id. */
    fun ordered(list: List<Destination>): List<Destination> =
        list.sortedWith(compareBy<Destination>({ !it.isIndia }, { fold(it.name) }, { it.id }))

    // ------------------------------------------------------------------ search
    /** Lower case, with accents removed: "Île" and "ile" match. Letters that do not split into base + accent are mapped by hand (ø, ð, đ, ı, ł, æ, ß). */
    fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().trim()
            .replace("ø", "o").replace("ð", "d").replace("đ", "d").replace("ı", "i").replace("ł", "l")
            .replace("æ", "ae").replace("ß", "ss")

    /** Every word you type must appear in the name, city, region, country or tagline. An empty search gives everything. */
    fun search(list: List<Destination>, query: String): List<Destination> {
        val words = fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return list
        return list.filter { s ->
            val hay = fold("${s.name} ${s.city} ${s.region} ${s.country} ${s.tagline}")
            words.all { hay.contains(it) }
        }
    }

    // ------------------------------------------------------------------ continents
    private val CONTINENT: Map<String, String> = buildMap {
        "AT BE CH CZ DE DK ES FR GB GR HR HU IE IS IT MC NL NO PL PT SE".split(" ").forEach { put(it, "Europe") }
        "BT CN HK IN ID JP KH KR LK MV MY NP PH SG TH TW VN".split(" ").forEach { put(it, "Asia") }
        "AE JO OM TR".split(" ").forEach { put(it, "Middle East") }
        "EG KE MA MU NA SC TZ ZA ZM".split(" ").forEach { put(it, "Africa") }
        "AR BR CA CL CO CR EC MX PE US".split(" ").forEach { put(it, "Americas") }
        "AU FJ NZ PF".split(" ").forEach { put(it, "Oceania") }
    }
    val CONTINENTS = listOf("Europe", "Asia", "Middle East", "Africa", "Americas", "Oceania")

    /** The area of the world for a country code. "Other" for a code that is not in the small table. */
    fun continent(countryCode: String): String = CONTINENT[countryCode.uppercase()] ?: "Other"

    fun inContinent(list: List<Destination>, continent: String) = list.filter { continent(it.countryCode) == continent }

    // ------------------------------------------------------------------ filters and seasons
    fun bestIn(list: List<Destination>, month: Int): List<Destination> = list.filter { month in it.months }

    fun filter(list: List<Destination>, f: Filter, month: Int): List<Destination> = when (f) {
        Filter.ALL -> list
        Filter.INDIA -> list.filter { it.isIndia }
        Filter.INTERNATIONAL -> list.filter { !it.isIndia }
        Filter.THIS_MONTH -> bestIn(list, month)
    }

    // ------------------------------------------------------------------ moods and wishlist
    /**
     * Seven travel moods (Adventure, Relax, Treat yourself, Romance, Family, Culture, Wildlife) and the moods of each place.
     */
    const val MOODS_ASSET = "destinations/moods.json"

    /** Reads moods.json. Entries without an id or label are skipped. Never throws. */
    fun parseMoods(json: String): List<DestinationMood> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val out = ArrayList<DestinationMood>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim(); val label = o.optString("label").trim()
            if (id.isEmpty() || label.isEmpty() || out.any { it.id == id }) continue
            out += DestinationMood(id, label, o.optString("description").trim())
        }
        return out
    }

    fun byMood(list: List<Destination>, moodId: String): List<Destination> = list.filter { moodId in it.moods }

    /**
     * Every browsing filter in one go: the quick filter, the area, the mood (empty means any), the words typed,
     * and "only these ids" for the wishlist (null means not limited). Order of [list] is kept.
     */
    fun browse(
        list: List<Destination>, filter: Filter, month: Int, area: String = "", mood: String = "", query: String = "", onlyIds: Collection<String>? = null,
    ): List<Destination> {
        var l = filter(list, filter, month)
        if (area.isNotEmpty()) l = inContinent(l, area)
        if (mood.isNotEmpty()) l = byMood(l, mood)
        if (onlyIds != null) { val keep = onlyIds.toSet(); l = l.filter { it.id in keep } }
        return search(l, query)
    }

    /** Plain text for sharing the wishlist. Empty list gives an empty text. */
    fun wishlistShareText(names: List<String>): String =
        if (names.isEmpty()) "" else buildString {
            appendLine("My travel wishlist:")
            names.forEach { appendLine("- $it") }
        }.trimEnd()

    /** Short text such as "Dec to Apr" or "Apr, Jun to Aug". "All year" when every month is listed. */
    fun bestLabel(s: Destination): String {
        val m = s.months
        if (m.isEmpty()) return ""
        if (m.size == 12) return "All year"
        // split the months into runs of following months, joining a run that wraps over December to January
        val runs = mutableListOf<MutableList<Int>>()
        for (x in m) { if (runs.isNotEmpty() && runs.last().last() == x - 1) runs.last().add(x) else runs.add(mutableListOf(x)) }
        if (runs.size > 1 && runs.first().first() == 1 && runs.last().last() == 12) {
            val first = runs.removeAt(0); runs.last().addAll(first)
        }
        return runs.joinToString(", ") { r -> if (r.size == 1) shortMonth(r[0]) else "${shortMonth(r.first())} to ${shortMonth(r.last())}" }
    }

    /** One quiet line for the seasonal guide. It is about planning, not about the weather. */
    fun monthNote(month: Int): String = when (month) {
        1 -> "A new year. A good time to start dreaming about the trips ahead."
        2 -> "A short month, and a good one to book spring and summer trips."
        3 -> "Spring is coming. Many people plan their summer holidays now."
        4 -> "A busy time for travel plans. Book early for the places you love."
        5 -> "The start of the summer holiday season for many families."
        6 -> "School holidays begin for many. Popular places fill up, so ask early."
        7 -> "Mid-year. Good time to plan autumn and winter trips."
        8 -> "Late summer. Start thinking about the festive season trips."
        9 -> "A calm month to plan. Many autumn journeys begin about now."
        10 -> "Festive travel is close. The best rooms and guides go early."
        11 -> "Year-end trips are being booked now. Plan before the rush."
        12 -> "The holiday season. Good to book early, and to keep some days free."
        else -> ""
    }

    /** The Trip planner country code for this place, only when a bundled plan exists. */
    fun plannerIso(s: Destination): String? = s.countryCode.lowercase().takeIf { it.length == 2 && TripPlanner.has(it) }

    fun byId(list: List<Destination>, id: String): Destination? = list.firstOrNull { it.id == id }

    /** Plain text for the Share button. */
    fun shareText(s: Destination): String = buildString {
        appendLine("${s.name}, ${s.country}")
        if (s.tagline.isNotBlank()) appendLine(s.tagline)
        if (s.months.isNotEmpty()) appendLine("Best time to go: ${bestLabel(s)}")
    }.trimEnd()
}
