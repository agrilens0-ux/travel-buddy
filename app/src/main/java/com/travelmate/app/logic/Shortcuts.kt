package com.travelmate.app.logic

/**
 * One tile of the "Do it now" grid on Home. [group] and [sub] are the page it opens (see docs/NAVIGATION.md); [arg] is an optional
 * detail for that page (a Nearby category, or "add" to open Expenses on the Add form). [icon] is a key the screen maps to a picture.
 */
data class Shortcut(val key: String, val label: String, val group: String, val sub: String, val arg: String? = null, val icon: String = key)

/**
 * The shortcuts a traveller can put on Home: the catalogue, the suggested set for each kind of trip, and the pure rules for editing
 * (add, remove, move, at most [MAX]) and for "most used first". Saved as one comma separated text, so it is easy to back up.
 */
object Shortcuts {
    const val MAX = 8

    val all: List<Shortcut> = listOf(
        Shortcut("speak", "Translate speech", "Translate", "Speak", icon = "speak"),
        Shortcut("talk", "Talk", "Translate", "Talk", icon = "talk"),
        Shortcut("chat", "Chat", "Translate", "Chat", icon = "chat"),
        Shortcut("camera", "Camera translate", "Translate", "Camera", icon = "camera"),
        Shortcut("phrases", "Phrases", "Translate", "Phrases", icon = "phrases"),
        Shortcut("taxi", "Show address", "Trip", "Taxi", icon = "taxi"),
        Shortcut("back", "Take me back", "Trip", "Back", icon = "back"),
        Shortcut("expense", "Add expense", "Money", "Expenses", arg = "add", icon = "expense"),
        Shortcut("currency", "Currency", "Money", "Currency", icon = "currency"),
        Shortcut("group", "Group costs", "Money", "Group", icon = "group"),
        Shortcut("maps", "Maps", "Explore", "Maps", icon = "maps"),
        Shortcut("food", "Food near me", "Explore", "Nearby", arg = Nearby_FOOD, icon = "food"),
        Shortcut("atm", "Cash machine", "Explore", "Nearby", arg = Nearby_ATM, icon = "atm"),
        Shortcut("pharmacy", "Pharmacy", "Explore", "Nearby", arg = Nearby_PHARMACY, icon = "pharmacy"),
        Shortcut("hospital", "Hospital", "Explore", "Nearby", arg = Nearby_HOSPITAL, icon = "hospital"),
        Shortcut("transport", "Bus and taxi", "Explore", "Nearby", arg = Nearby_TRANSPORT, icon = "transport"),
        Shortcut("nearby", "Nearby", "Explore", "Nearby", icon = "nearby"),
        Shortcut("places", "Places to visit", "Explore", "Places", icon = "places"),
        Shortcut("guide", "Guide", "Explore", "Guide", icon = "guide"),
        Shortcut("planner", "Trip planner", "Explore", "Planner", icon = "planner"),
        Shortcut("ask", "Ask", "Explore", "Assistant", icon = "ask"),
        Shortcut("plan", "My plan", "Trip", "Plan", icon = "plan"),
        Shortcut("docs", "Documents", "Trip", "Docs", icon = "docs"),
        Shortcut("ready", "Ready to go?", "Trip", "Ready", icon = "ready"),
        Shortcut("packing", "Packing", "Trip", "Packing", icon = "packing"),
        Shortcut("pickup", "Pickup card", "Trip", "PickupCard", icon = "pickup"),
        Shortcut("meetings", "Meetings", "Trip", "Meetings", icon = "meetings"),
        Shortcut("clients", "Clients", "Trip", "Clients", icon = "clients"),
        Shortcut("sos", "SOS", "More", "SOS", icon = "sos"),
        Shortcut("notes", "Notes", "More", "Notes", icon = "notes"),
        Shortcut("time", "Time and calls", "More", "Time", icon = "time"),
        Shortcut("essentials", "Country essentials", "More", "Essentials", icon = "essentials"),
    )

    // the same text the Nearby page uses for its categories, kept here as plain text so this file has no Android or UI imports
    private const val Nearby_FOOD = "FOOD"; private const val Nearby_ATM = "ATM"; private const val Nearby_PHARMACY = "PHARMACY"
    private const val Nearby_HOSPITAL = "HOSPITAL"; private const val Nearby_TRANSPORT = "TRANSPORT"

    private val byKey = all.associateBy { it.key }
    fun find(key: String): Shortcut? = byKey[key]

    /** The suggested set for a kind of trip: the most useful eight, most important first. */
    fun defaults(mode: TravelMode): List<String> = when (mode) {
        TravelMode.HOLIDAY -> listOf("speak", "camera", "taxi", "back", "expense", "currency", "food", "maps")
        TravelMode.BUSINESS -> listOf("talk", "meetings", "clients", "taxi", "back", "expense", "currency", "docs")
        TravelMode.FAMILY -> listOf("back", "taxi", "food", "pharmacy", "sos", "expense", "speak", "maps")
        TravelMode.SOLO -> listOf("back", "sos", "speak", "camera", "food", "atm", "expense", "maps")
        TravelMode.SENIOR -> listOf("back", "sos", "speak", "taxi", "ask", "docs", "pharmacy", "expense")
    }

    /** Reads the saved text. Unknown or repeated names are dropped, the rest keep their order, at most [MAX]. Blank means "not changed". */
    fun parse(saved: String?): List<String>? {
        val text = saved?.trim().orEmpty()
        if (text.isEmpty()) return null
        val keys = text.split(',').map { it.trim() }.filter { it in byKey }.distinct().take(MAX)
        return keys.takeIf { it.isNotEmpty() }
    }

    fun encode(keys: List<String>): String = keys.filter { it in byKey }.distinct().take(MAX).joinToString(",")

    /** What is shown now: the saved choice, else the suggestion for the trip kind. */
    fun current(saved: String?, mode: TravelMode): List<String> = parse(saved) ?: defaults(mode)

    /** Adds [key] at the end unless it is already there or the grid is full. */
    fun add(keys: List<String>, key: String): List<String> = if (key !in byKey || key in keys || keys.size >= MAX) keys else keys + key

    fun remove(keys: List<String>, key: String): List<String> = keys.filter { it != key }

    /** Moves the tile at [index] by [delta] places (negative = earlier). Out of range does nothing. */
    fun move(keys: List<String>, index: Int, delta: Int): List<String> {
        val to = index + delta
        if (index !in keys.indices || to !in keys.indices) return keys
        val m = keys.toMutableList(); val k = m.removeAt(index); m.add(to, k); return m
    }

    /** "Most used first": the most tapped tiles move to the front; tiles with equal taps keep their chosen order. */
    fun byUse(keys: List<String>, counts: Map<String, Int>): List<String> =
        keys.withIndex().sortedWith(compareByDescending<IndexedValue<String>> { counts[it.value] ?: 0 }.thenBy { it.index }).map { it.value }

    /** The tap counts saved as "key=3,other=1". Bad pieces are ignored. */
    fun parseCounts(text: String?): Map<String, Int> = text.orEmpty().split(',').mapNotNull { p ->
        val kv = p.split('='); val n = kv.getOrNull(1)?.toIntOrNull()
        if (kv.size == 2 && kv[0] in byKey && n != null && n > 0) kv[0] to n.coerceAtMost(100_000) else null
    }.toMap()

    fun encodeCounts(c: Map<String, Int>): String = c.filter { it.key in byKey && it.value > 0 }.entries.joinToString(",") { "${it.key}=${it.value}" }

    fun bump(c: Map<String, Int>, key: String): Map<String, Int> = if (key !in byKey) c else c + (key to ((c[key] ?: 0) + 1).coerceAtMost(100_000))

    /** The tiles to draw, in order, with "most used first" applied when the traveller asked for it. */
    fun shown(saved: String?, mode: TravelMode, mostUsedFirst: Boolean, counts: Map<String, Int>): List<Shortcut> {
        val keys = current(saved, mode)
        return (if (mostUsedFirst) byUse(keys, counts) else keys).mapNotNull { byKey[it] }
    }
}
