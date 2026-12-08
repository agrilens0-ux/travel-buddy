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
    /** Extra filter tags (adventure, nature, beaches, shopping) from destination-tags.json, see [Destinations.withTags]. */
    val tags: Set<String> = emptySet(),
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
        list.map { it to fold(it.name) }.sortedWith(compareBy<Pair<Destination, String>>({ !it.first.isIndia }, { it.second }, { it.first.id })).map { it.first }

    // ------------------------------------------------------------------ search
    /** Lower case, with accents removed: "Île" and "ile" match. Letters that do not split into base + accent are mapped by hand (ø, ð, đ, ı, ł, æ, ß). */
    private val MARKS = Regex("\\p{Mn}+")          // built once: fold runs for every destination on every keystroke of the search
    private val SPACES = Regex("\\s+")
    fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase().trim()
            .replace("ø", "o").replace("ð", "d").replace("đ", "d").replace("ı", "i").replace("ł", "l")
            .replace("æ", "ae").replace("ß", "ss")

    /** Every word you type must appear in the name, city, region, country or tagline. An empty search gives everything. */
    fun search(list: List<Destination>, query: String): List<Destination> {
        val words = fold(query).split(SPACES).filter { it.isNotEmpty() }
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

    // ------------------------------------------------------------------ filter tags (Travel type, Budget, Duration, Experience)
    /*
     * Tag rules, kept here so the iPhone app can port them one to one:
     *  Travel type  Family = mood "family"; Couple = mood "romance". Solo and Business are NOT offered: no data supports them.
     *  Budget       the words at the start of guide.budget (up to the first "." or ","): "Budget" -> BUDGET, "Mid-range" -> MID_RANGE,
     *               "High" or "Very high" -> LUXURY. A phrase such as "Budget to high" covers every band between its two ends.
     *               Places without a guide have no budget data and never match a Budget filter.
     *  Duration     the first "N days" or "N to M days" in guide.bestDays is the headline stay. WEEKEND overlaps 1 to 3 days,
     *               SHORT overlaps 3 to 5 days, LONG overlaps 7 to 10 days. No guide means no match.
     *  Experience   Culture = mood "culture"; Nature = mood "wild" or the "nature" tag; Adventure, Beaches, Shopping = tags from
     *               assets/destinations/destination-tags.json (a short hand-checked list, each from the place's own text).
     *  Season       the chosen month is one of Destination.months.
     */
    const val TAGS_ASSET = "destinations/destination-tags.json"

    enum class TravelType(val label: String) { FAMILY("Family"), COUPLE("Couple") }
    enum class BudgetBand(val label: String) { BUDGET("Budget"), MID_RANGE("Mid-range"), LUXURY("Luxury") }
    enum class Stay(val label: String) { WEEKEND("Weekend"), SHORT("3-5 days"), LONG("7-10 days") }
    enum class Experience(val label: String) { ADVENTURE("Adventure"), BEACHES("Beaches"), NATURE("Nature"), SHOPPING("Shopping"), CULTURE("Culture") }

    /** Reads destination-tags.json: {"tags": {"place-id": ["adventure", "beaches", ...]}}. Never throws. */
    fun parseTags(json: String): Map<String, Set<String>> {
        val tags = runCatching { JSONObject(json).optJSONObject("tags") }.getOrNull() ?: return emptyMap()
        val out = HashMap<String, Set<String>>()
        for (id in tags.keys()) out[id] = strings(tags.optJSONArray(id)).map { it.lowercase() }.toSet()
        return out
    }

    /** The places with their extra tags set (places not in the map keep none). */
    fun withTags(list: List<Destination>, tags: Map<String, Set<String>>): List<Destination> = list.map { d -> tags[d.id]?.let { d.copy(tags = it) } ?: d }

    fun travelTypes(d: Destination): Set<TravelType> = buildSet {
        if ("family" in d.moods) add(TravelType.FAMILY)
        if ("romance" in d.moods) add(TravelType.COUPLE)
    }

    fun experiences(d: Destination): Set<Experience> = buildSet {
        if ("culture" in d.moods) add(Experience.CULTURE)
        if ("wild" in d.moods || "nature" in d.tags) add(Experience.NATURE)
        if ("adventure" in d.tags) add(Experience.ADVENTURE)
        if ("beaches" in d.tags) add(Experience.BEACHES)
        if ("shopping" in d.tags) add(Experience.SHOPPING)
    }

    /** The bands named at the start of the budget text, as a range: "Budget to mid-range" gives BUDGET and MID_RANGE. Empty when there is no budget text. */
    fun budgetBands(budgetText: String): Set<BudgetBand> {
        val head = budgetText.substringBefore('.').substringBefore(',').lowercase()
        val hits = Regex("budget|mid-range|high").findAll(head).map { when (it.value) { "budget" -> 0; "mid-range" -> 1; else -> 2 } }.toList()
        if (hits.isEmpty()) return emptySet()
        return BudgetBand.values().filter { it.ordinal in hits.min()..hits.max() }.toSet()
    }

    /** "Budget", "Mid-range" or "Budget to Mid-range": the plain label of a band set, empty for none. */
    fun budgetLabel(bands: Set<BudgetBand>): String {
        val s = bands.sortedBy { it.ordinal }
        return if (s.isEmpty()) "" else if (s.size == 1) s[0].label else "${s.first().label} to ${s.last().label}"
    }

    /** The headline stay in days from guide.bestDays, such as 4..5, or null. */
    fun stayDays(bestDays: String): IntRange? {
        val m = Regex("(\\d+)(?:\\s+to\\s+(\\d+))?\\s+days?").find(bestDays) ?: return null
        val lo = m.groupValues[1].toInt(); val hi = m.groupValues[2].toIntOrNull() ?: lo
        return if (lo in 1..60 && hi >= lo) lo..hi else null
    }

    /** "4 to 5 days", "3 days", or empty when the guide has no number. */
    fun stayLabel(bestDays: String): String = stayDays(bestDays)?.let { if (it.first == it.last) "${it.first} days" else "${it.first} to ${it.last} days" } ?: ""

    fun stays(bestDays: String): Set<Stay> {
        val r = stayDays(bestDays) ?: return emptySet()
        fun overlaps(a: Int, b: Int) = r.first <= b && r.last >= a
        return buildSet { if (overlaps(1, 3)) add(Stay.WEEKEND); if (overlaps(3, 5)) add(Stay.SHORT); if (overlaps(7, 10)) add(Stay.LONG) }
    }

    /** Everything the Filter sheet can set. An empty set or "" means "any". Selections inside one group are OR, groups are AND. */
    data class PlaceFilter(
        val quick: Filter = Filter.ALL,
        val wishlistOnly: Boolean = false,
        val area: String = "",
        val countries: Set<String> = emptySet(),       // country codes
        val travel: Set<TravelType> = emptySet(),
        val budget: Set<BudgetBand> = emptySet(),
        val duration: Set<Stay> = emptySet(),
        val experience: Set<Experience> = emptySet(),
        val month: Int = 0,                             // best month, 0 = any
        val moods: Set<String> = emptySet(),
    ) {
        /** How many separate filters are on (the quick chip All counts as none). */
        val activeCount: Int get() = listOf(
            quick != Filter.ALL, wishlistOnly, area.isNotEmpty(), countries.isNotEmpty(), travel.isNotEmpty(), budget.isNotEmpty(),
            duration.isNotEmpty(), experience.isNotEmpty(), month != 0, moods.isNotEmpty(),
        ).count { it }
        /** How many of those are set in the Filter sheet (everything but the quick chips and wishlist). */
        val sheetCount: Int get() = activeCount - (if (quick != Filter.ALL) 1 else 0) - (if (wishlistOnly) 1 else 0)

        fun toJson(): String = JSONObject().put("quick", quick.name).put("wishlistOnly", wishlistOnly).put("area", area)
            .put("countries", JSONArray(countries.sorted())).put("travel", JSONArray(travel.map { it.name }.sorted()))
            .put("budget", JSONArray(budget.map { it.name }.sorted())).put("duration", JSONArray(duration.map { it.name }.sorted()))
            .put("experience", JSONArray(experience.map { it.name }.sorted())).put("month", month).put("moods", JSONArray(moods.sorted())).toString()

        companion object {
            private inline fun <reified E : Enum<E>> enums(a: JSONArray?): Set<E> = strings(a).mapNotNull { n -> enumValues<E>().firstOrNull { it.name == n } }.toSet()
            /** Reads what [toJson] wrote. Anything unreadable gives the default (no filters). */
            fun fromJson(text: String?): PlaceFilter {
                val o = runCatching { JSONObject(text ?: "") }.getOrNull() ?: return PlaceFilter()
                return PlaceFilter(
                    quick = Filter.values().firstOrNull { it.name == o.optString("quick") } ?: Filter.ALL,
                    wishlistOnly = o.optBoolean("wishlistOnly"), area = o.optString("area").takeIf { it in CONTINENTS } ?: "",
                    countries = strings(o.optJSONArray("countries")).map { it.uppercase() }.toSet(),
                    travel = enums<TravelType>(o.optJSONArray("travel")), budget = enums<BudgetBand>(o.optJSONArray("budget")),
                    duration = enums<Stay>(o.optJSONArray("duration")), experience = enums<Experience>(o.optJSONArray("experience")),
                    month = o.optInt("month").takeIf { it in 1..12 } ?: 0, moods = strings(o.optJSONArray("moods")).toSet(),
                )
            }
        }
    }

    /** True when the place passes every filter. [nowMonth] is only used by the quick chip "Best this month". [wishIds] only when wishlistOnly. */
    fun matches(d: Destination, f: PlaceFilter, nowMonth: Int, wishIds: Collection<String> = emptyList()): Boolean {
        if (f.quick == Filter.INDIA && !d.isIndia) return false
        if (f.quick == Filter.INTERNATIONAL && d.isIndia) return false
        if (f.quick == Filter.THIS_MONTH && nowMonth !in d.months) return false
        if (f.wishlistOnly && d.id !in wishIds) return false
        if (f.area.isNotEmpty() && continent(d.countryCode) != f.area) return false
        if (f.countries.isNotEmpty() && d.countryCode !in f.countries) return false
        if (f.travel.isNotEmpty() && travelTypes(d).none { it in f.travel }) return false
        if (f.budget.isNotEmpty() && budgetBands(d.guide.budget).none { it in f.budget }) return false
        if (f.duration.isNotEmpty() && stays(d.guide.bestDays).none { it in f.duration }) return false
        if (f.experience.isNotEmpty() && experiences(d).none { it in f.experience }) return false
        if (f.month != 0 && f.month !in d.months) return false
        if (f.moods.isNotEmpty() && d.moods.none { it in f.moods }) return false
        return true
    }

    /** The full browse used by the Places page: the filter sheet, the quick chips, the wishlist and the typed words. Order of [list] is kept. */
    fun browse(list: List<Destination>, f: PlaceFilter, nowMonth: Int, query: String = "", wishIds: Collection<String> = emptyList()): List<Destination> {
        val ids = wishIds.toSet()
        return search(list.filter { matches(it, f, nowMonth, ids) }, query)
    }

    /** Puts the places of the trip's own country first (a Japan trip must not open on India). The order inside each group is kept. No country: unchanged. */
    fun countryFirst(list: List<Destination>, countryCode: String?): List<Destination> {
        val cc = countryCode?.trim().orEmpty()
        if (cc.length != 2) return list
        val (mine, rest) = list.partition { it.countryCode.equals(cc, ignoreCase = true) }
        return mine + rest
    }

    /** Countries that have at least one place, as code to name, sorted by name (accents ignored). */
    fun countries(list: List<Destination>): List<Pair<String, String>> =
        list.map { it.countryCode to it.country }.distinct().sortedBy { fold(it.second) }

    /** Why there is no visa filter. Shown instead of invented rules. */
    const val VISA_NOTE = "Visa rules: check the official embassy site"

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
