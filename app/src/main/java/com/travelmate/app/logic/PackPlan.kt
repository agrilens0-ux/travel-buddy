package com.travelmate.app.logic

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.ceil

/*
 * Packing and To-do: the suggested list (from destination, length, purpose and the saved forecast), custom quantities, luggage weights
 * (cabin and checked), reusable templates and the "Before you leave" tasks. Pure and unit-tested. The items themselves stay in the existing
 * packing table; quantity, weight, bag and reminder live in a small settings text keyed by trip + list + item text, so there is no database change.
 */
enum class Bag(val label: String) { CABIN("Cabin"), CHECKED("Checked"); companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: CHECKED } }

/** Extra facts about one packing item. [weightG] is for ONE piece; 0 = not weighed. [remindAt] is for tasks (epoch ms), or null. */
data class PackMeta(val qty: Int = 1, val weightG: Int = 0, val bag: Bag = Bag.CHECKED, val remindAt: Long? = null) {
    val totalG: Long get() = qty.coerceAtLeast(1).toLong() * weightG.coerceAtLeast(0)
}

data class PackSuggestion(val group: String, val text: String, val qty: Int = 1, val weightG: Int = 0, val bag: Bag = Bag.CHECKED, val why: String = "")

data class WeightTotals(val cabinG: Long, val checkedG: Long, val unweighed: Int) {
    val totalG: Long get() = cabinG + checkedG
}

data class TemplateItem(val group: String, val text: String, val qty: Int = 1, val weightG: Int = 0, val bag: Bag = Bag.CHECKED)
data class PackTemplate(val name: String, val items: List<TemplateItem>)

data class TaskSuggestion(val group: String, val text: String, val daysBefore: Int)

object PackPlan {
    const val G_CLOTHING = "Clothing"
    const val G_BUSINESS = "Business essentials"
    const val G_ELECTRONICS = "Electronics"
    const val G_HEALTH = "Health and personal care"
    const val G_DOCS = "Documents and money"
    const val G_WEATHER = "Weather"
    const val G_KIDS = "Children"
    const val G_LEISURE = "Leisure"
    const val G_MINE = "My items"

    /** The key a pack item's extra facts are stored under. */
    fun metaKey(tripId: String, kind: String, text: String) = "$tripId|$kind|${text.trim().lowercase()}"

    // ------------------------------- suggestions -------------------------------

    /**
     * The suggested list. [days] is the length of the trip (0 = unknown, treated as a week). Quantities of clothes grow with the trip but stop
     * at 7 because most people wash once; the forecast adds what the weather asks for. Weights are typical figures to edit, not facts.
     */
    fun suggest(country: String, days: Int, purpose: TripPurpose, adults: Int, children: Int, forecast: List<WeatherDay>): List<PackSuggestion> {
        val d = if (days <= 0) 7 else days
        val wear = d.coerceAtMost(7)
        val out = ArrayList<PackSuggestion>()
        fun add(g: String, t: String, q: Int = 1, w: Int = 0, b: Bag = Bag.CHECKED, why: String = "") { out += PackSuggestion(g, t, q, w, b, why) }

        add(G_DOCS, "Passport", 1, 40, Bag.CABIN)
        add(G_DOCS, "Tickets and booking confirmations", 1, 0, Bag.CABIN)
        add(G_DOCS, "Bank cards and some cash", 1, 30, Bag.CABIN)
        add(G_DOCS, "Travel insurance details", 1, 0, Bag.CABIN)

        add(G_CLOTHING, "Tops or T-shirts", wear, 150, why = "$wear for a $d-day trip (wash once if longer)")
        add(G_CLOTHING, "Trousers or skirts", ceil(wear / 3.0).toInt().coerceAtLeast(2), 500)
        add(G_CLOTHING, "Underwear", (d + 1).coerceAtMost(8), 60)
        add(G_CLOTHING, "Socks", (d + 1).coerceAtMost(8), 50)
        add(G_CLOTHING, "Comfortable walking shoes", 1, 900)
        add(G_CLOTHING, "Sleepwear", 1, 250)

        add(G_ELECTRONICS, "Phone and charger", 1, 250, Bag.CABIN)
        add(G_ELECTRONICS, "Power bank", 1, 300, Bag.CABIN, "Keep power banks in the cabin bag, not in checked luggage")
        val plugs = Essentials.forCountry(country)
        add(G_ELECTRONICS, if (plugs != null) "Plug adapter (here: type ${plugs.plugs})" else "Travel plug adapter", 1, 120, why = plugs?.let { "${it.volts} V, ${it.hz} Hz here" }.orEmpty())
        add(G_ELECTRONICS, "Headphones", 1, 80, Bag.CABIN)

        add(G_HEALTH, "Regular medicines in their original box", 1, 200, Bag.CABIN)
        add(G_HEALTH, "Toothbrush and toothpaste", 1, 120)
        add(G_HEALTH, "Soap and shampoo (small bottles)", 1, 250)
        add(G_HEALTH, "Hand sanitiser", 1, 100)
        add(G_HEALTH, "Pain relief and stomach tablets", 1, 80)

        when (purpose) {
            TripPurpose.BUSINESS -> {
                add(G_BUSINESS, "Laptop and charger", 1, 2200, Bag.CABIN)
                add(G_BUSINESS, "Business cards", 1, 60, Bag.CABIN)
                add(G_BUSINESS, "Formal shirts or blouses", ceil(wear / 2.0).toInt().coerceAtLeast(2), 200)
                add(G_BUSINESS, "Blazer or formal jacket", 1, 800)
                add(G_BUSINESS, "Formal shoes", 1, 900)
                add(G_BUSINESS, "Presentation files, saved offline", 1, 0, Bag.CABIN)
                add(G_BUSINESS, "Notebook and pen", 1, 250, Bag.CABIN)
                add(G_BUSINESS, "Invitation letter or company ID", 1, 0, Bag.CABIN)
            }
            TripPurpose.FAMILY -> {
                add(G_DOCS, "Copies of every family member's passport", 1, 0, Bag.CABIN)
                add(G_LEISURE, "Day bag", 1, 400, Bag.CABIN)
                add(G_LEISURE, "Reusable water bottle", adults + children.coerceAtLeast(0), 150)
            }
            TripPurpose.LEISURE -> {
                add(G_LEISURE, "Day bag", 1, 400, Bag.CABIN)
                add(G_LEISURE, "Sunglasses", 1, 40, Bag.CABIN)
                add(G_LEISURE, "Camera", 1, 500, Bag.CABIN)
                add(G_LEISURE, "Reusable water bottle", 1, 150)
            }
        }
        if (children > 0) {
            add(G_KIDS, "Children's medicines", 1, 150, Bag.CABIN)
            add(G_KIDS, "Spare clothes for the children", children * 2, 200)
            add(G_KIDS, "Snacks and games for the journey", 1, 500, Bag.CABIN)
            add(G_KIDS, "Wet wipes", 1, 150, Bag.CABIN)
        }
        for (t in WeatherLogic.packingExtras(forecast)) add(G_WEATHER, t, 1, weatherWeight(t), why = "From the saved forecast")
        return out.distinctBy { it.text.lowercase() }
    }

    private fun weatherWeight(t: String) = when {
        t.startsWith("Umbrella") -> 400; t.startsWith("Warm jacket") -> 900; t.startsWith("Sunscreen") -> 150; t.startsWith("Thermal") -> 300
        t.startsWith("Waterproof shoes") -> 900; t.startsWith("Gloves") -> 150; t.startsWith("Hat and sun") -> 120; t.startsWith("Water bottle") -> 150
        else -> 0
    }

    /** Suggestions that are not already on the list (same text, any case). */
    fun missing(all: List<PackSuggestion>, haveTexts: Collection<String>): List<PackSuggestion> {
        val have = haveTexts.map { it.trim().lowercase() }.toSet()
        return all.filter { it.text.trim().lowercase() !in have }
    }

    // ------------------------------- weights -------------------------------

    /** Cabin and checked totals over (item text, meta) of the ticked-or-not items. Items with no weight are counted as "not weighed". */
    fun totals(metas: List<PackMeta>): WeightTotals =
        WeightTotals(metas.filter { it.bag == Bag.CABIN }.sumOf { it.totalG }, metas.filter { it.bag == Bag.CHECKED }.sumOf { it.totalG }, metas.count { it.weightG <= 0 })

    /** "2.4 kg", "850 g". */
    fun kg(grams: Long): String = if (grams < 1000) "$grams g" else "%.1f kg".format(java.util.Locale.US, grams / 1000.0)

    /** Plain words about a limit the traveller typed (an allowance is different for every ticket, so the app never assumes one). */
    fun limitText(totalG: Long, limitKg: Double?): String? {
        if (limitKg == null || limitKg <= 0) return null
        val limitG = (limitKg * 1000).toLong()
        return if (totalG <= limitG) "${kg(limitG - totalG)} under your ${"%.1f".format(java.util.Locale.US, limitKg).removeSuffix(".0")} kg limit" else "${kg(totalG - limitG)} OVER your ${"%.1f".format(java.util.Locale.US, limitKg).removeSuffix(".0")} kg limit"
    }

    // ------------------------------- meta storage -------------------------------

    fun encodeMeta(m: Map<String, PackMeta>): String = JSONObject().also { o ->
        m.forEach { (k, v) -> o.put(k, JSONObject().put("q", v.qty).put("w", v.weightG).put("b", v.bag.name).also { j -> v.remindAt?.let { j.put("r", it) } }) }
    }.toString()

    fun decodeMeta(json: String?): Map<String, PackMeta> = runCatching {
        val o = JSONObject(json ?: return emptyMap())
        // one damaged entry must not wipe the others (the next save would write the shortened list back)
        o.keys().asSequence().mapNotNull { k ->
            o.optJSONObject(k)?.let { j -> k to PackMeta(j.optInt("q", 1).coerceIn(1, 99), j.optInt("w", 0).coerceIn(0, 50_000), Bag.of(j.optString("b")), if (j.has("r")) j.optLong("r") else null) }
        }.toMap()
    }.getOrDefault(emptyMap())

    // ------------------------------- templates -------------------------------

    const val MAX_TEMPLATES = 20

    fun encodeTemplates(list: List<PackTemplate>): String = JSONArray().also { a ->
        list.take(MAX_TEMPLATES).forEach { t ->
            a.put(JSONObject().put("name", t.name).put("items", JSONArray().also { ia ->
                t.items.forEach { i -> ia.put(JSONObject().put("g", i.group).put("t", i.text).put("q", i.qty).put("w", i.weightG).put("b", i.bag.name)) }
            }))
        }
    }.toString()

    fun decodeTemplates(json: String?): List<PackTemplate> = runCatching {
        val a = JSONArray(json ?: return emptyList())
        (0 until a.length()).mapNotNull { n -> runCatching {
            val o = a.getJSONObject(n); val ia = o.getJSONArray("items")
            PackTemplate(o.getString("name"), (0 until ia.length()).mapNotNull { k -> runCatching {
                val i = ia.getJSONObject(k)
                TemplateItem(i.optString("g", G_MINE), i.getString("t"), i.optInt("q", 1).coerceIn(1, 99), i.optInt("w", 0).coerceIn(0, 50_000), Bag.of(i.optString("b")))
            }.getOrNull() })
        }.getOrNull() }
    }.getOrDefault(emptyList())

    /** Saves [t] (a template of the same name, any case, is replaced). Blank names and empty lists are refused (null). */
    fun saveTemplate(list: List<PackTemplate>, t: PackTemplate): List<PackTemplate>? {
        val name = t.name.trim().take(40)
        if (name.isEmpty() || t.items.isEmpty()) return null
        return (list.filter { !it.name.equals(name, true) } + t.copy(name = name)).takeLast(MAX_TEMPLATES)
    }

    /** What loading a template adds: the template's items whose text is not on the list yet. */
    fun templateAdds(t: PackTemplate, haveTexts: Collection<String>): List<TemplateItem> {
        val have = haveTexts.map { it.trim().lowercase() }.toSet()
        return t.items.filter { it.text.trim().lowercase() !in have }
    }

    // ------------------------------- Before you leave -------------------------------

    /** The standard tasks, each with how many days before departure it is best done. Airline rules differ, so the check-in wording says so. */
    fun beforeYouLeave(purpose: TripPurpose): List<TaskSuggestion> = buildList {
        add(TaskSuggestion("Travel", "Do the web check-in (it opens a day or two before; check your airline)", 1))
        add(TaskSuggestion("Money", "Exchange some currency, or order a forex card", 7))
        add(TaskSuggestion("Travel", "Confirm the hotel booking and the arrival time", 3))
        add(TaskSuggestion("Travel", "Arrange airport transport (taxi, pickup or train)", 2))
        add(TaskSuggestion("Phone", "Charge your phone, power bank and other devices", 1))
        add(TaskSuggestion("Phone", "Download the offline resources: language pack, offline map, rates", 5))
        add(TaskSuggestion("Documents", "Check your passport covers the whole trip and this country's entry rule", 14))
        add(TaskSuggestion("Documents", "Save copies of tickets and bookings", 5))
        add(TaskSuggestion("Home", "Lock windows and doors, switch off water and gas", 0))
        if (purpose == TripPurpose.BUSINESS) {
            add(TaskSuggestion("Work", "Set an out-of-office reply and hand over urgent work", 1))
            add(TaskSuggestion("Work", "Confirm meeting times and addresses", 3))
        }
    }

    /** When to remind for a task: [daysBefore] days before the trip starts, at 09:00 in the trip's zone. Null with no start date or if that moment has passed. */
    fun reminderAt(trip: Trip, daysBefore: Int, nowMillis: Long): Long? {
        val start = trip.startDay ?: return null
        val at = start.minusDays(daysBefore.toLong()).atTime(LocalTime.of(9, 0)).atZone(trip.zone).toInstant().toEpochMilli()
        return at.takeIf { it > nowMillis }
    }

    /** Whether a trip has a start day in the future, for explaining a missing reminder. */
    fun canRemind(trip: Trip, today: LocalDate) = trip.startDay?.isAfter(today) == true
}
