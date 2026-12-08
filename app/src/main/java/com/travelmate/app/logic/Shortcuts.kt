package com.travelmate.app.logic

/**
 * One tile of the "Do it now" grid on Home. [group] and [sub] are the page it opens (see docs/NAVIGATION.md); [arg] is an optional
 * detail for that page (a Nearby category, or "add" to open Expenses on the Add form). [icon] is a key the screen maps to a picture.
 */
data class Shortcut(val key: String, val label: String, val group: String, val sub: String, val arg: String? = null, val icon: String = key)

/** Where the trip is now, for the suggested Home tiles. */
enum class TripPhase {
    BEFORE, ON, AFTER;
    companion object {
        /** No trip, no dates, or a start more than one day away is [BEFORE]; from the day before the start to the last day is [ON]; later is [AFTER]. */
        fun of(t: Trip?, today: java.time.LocalDate): TripPhase {
            val s = t?.startDay; val e = t?.endDay
            if (t == null || s == null || e == null) return BEFORE
            return when {
                today.isAfter(e) -> AFTER
                today.isBefore(s.minusDays(1)) -> BEFORE
                else -> ON
            }
        }
    }
}

/**
 * The shortcuts a traveller can put on Home: the catalogue, the suggested set for each kind of trip, and the pure rules for editing
 * (add, remove, move, at most [MAX]) and for "most used first". Saved as one comma separated text, so it is easy to back up.
 */
object Shortcuts {
    const val MAX = 8

    val all: List<Shortcut> = listOf(
        Shortcut("speak", "Translate speech", "Translate", "Speak", icon = "speak"),
        Shortcut("talk", "Talk", "Translate", "Talk", icon = "talk"),
        Shortcut("chat", "Type", "Translate", "Type", icon = "chat"),
        Shortcut("camera", "Camera translate", "Translate", "Camera", icon = "camera"),
        Shortcut("phrases", "Phrases", "Translate", "Phrases", icon = "phrases"),
        Shortcut("taxi", "Show address", "Trip", "Taxi", icon = "taxi"),
        Shortcut("back", "Take me back", "Trip", "Back", icon = "back"),
        Shortcut("expense", "Add expense", "Money", "Expenses", arg = "add", icon = "expense"),
        Shortcut("currency", "Currency", "Money", "Currency", icon = "currency"),
        Shortcut("group", "Split a bill", "Money", "Group", icon = "group"),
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
        Shortcut("compare", "Flights and hotels", "Trip", "Compare", icon = "compare"),
        // opens the page that holds the forecast (the Weather card sits on "Ready to go?"); no new screen
        Shortcut("weather", "Weather", "Trip", "Ready", icon = "weather"),
        Shortcut("trips", "My trips", "Trip", "Trips", icon = "trips"),
        Shortcut("newtrip", "Start a trip", "Trip", "Trips", icon = "trips"),
        Shortcut("languages", "Language packs", "More", "Languages", icon = "languages"),
        Shortcut("backup", "Backup", "More", "Safety", icon = "backup"),
        Shortcut("expenses", "Expenses and report", "Money", "Expenses", icon = "expenses"),
    )

    // the same text the Nearby page uses for its categories, kept here as plain text so this file has no Android or UI imports
    private const val Nearby_FOOD = "FOOD"; private const val Nearby_ATM = "ATM"; private const val Nearby_PHARMACY = "PHARMACY"
    private const val Nearby_HOSPITAL = "HOSPITAL"; private const val Nearby_TRANSPORT = "TRANSPORT"

    private val byKey = all.associateBy { it.key }
    fun find(key: String): Shortcut? = byKey[key]

    /**
     * The suggestion by kind of trip only (eight tiles), used when no phase is known. Camera translate and Documents are in every set.
     * Home uses [defaults] with a phase.
     */
    fun defaults(mode: TravelMode): List<String> = when (mode) {
        TravelMode.HOLIDAY -> listOf("speak", "camera", "taxi", "back", "expense", "currency", "docs", "maps")
        TravelMode.BUSINESS -> listOf("talk", "camera", "meetings", "clients", "taxi", "back", "expense", "docs")
        TravelMode.FAMILY -> listOf("back", "taxi", "camera", "pharmacy", "sos", "expense", "docs", "maps")
        TravelMode.SOLO -> listOf("back", "sos", "speak", "camera", "docs", "atm", "expense", "maps")
        TravelMode.SENIOR -> listOf("back", "sos", "speak", "camera", "taxi", "docs", "pharmacy", "expense")
    }

    /**
     * The suggested set for the situation of the trip, at most [MAX] tiles, most important first (see docs/qa/SIMPLICITY-AUDIT-2026-12.md 4.3).
     * Before: get ready. On the trip: translate, find the way, pay. After: expenses, split, keep the papers.
     * Business swaps "Food near me" for Documents and the plan tile for Meetings; Senior keeps its own set on the trip.
     * [hasPlan] false puts Maps where "My plan" would be. Sets the traveller edited are never touched (see [current]).
     */
    fun defaults(mode: TravelMode, phase: TripPhase, hasPlan: Boolean = true, hasTrip: Boolean = true): List<String> = when {
        // no trip yet: the first thing people want is to translate; the hero above already holds "Start a trip", so no second tile for it
        !hasTrip -> listOf("speak", "camera", "phrases", "currency", "maps", "docs", "compare", "languages")
        else -> byPhase(mode, phase, hasPlan)
    }.filter { it in byKey }

    private fun byPhase(mode: TravelMode, phase: TripPhase, hasPlan: Boolean): List<String> = when (phase) {
        // a trip exists but is far away: get ready (the hero holds "Start a trip" only when there is none)
        TripPhase.BEFORE -> listOf("ready", "languages", "packing", "docs", "compare", "currency", "maps", "speak")
        TripPhase.AFTER -> listOf("expenses", "group", "docs", "trips", "notes", "backup", "currency", "compare")
        TripPhase.ON -> when (mode) {
            TravelMode.SENIOR -> defaults(mode)
            TravelMode.BUSINESS -> listOf("speak", "camera", "back", "taxi", "expense", "weather", "docs", "meetings")
            // Weather is on the tiles on the trip (it took the place of Food near me; Food is still in Edit shortcuts)
            else -> listOf("speak", "camera", "back", "taxi", "expense", "currency", "weather", if (hasPlan) "plan" else "maps")
        }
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
    fun current(saved: String?, mode: TravelMode, phase: TripPhase = TripPhase.ON, hasPlan: Boolean = true, hasTrip: Boolean = true): List<String> =
        parse(saved) ?: defaults(mode, phase, hasPlan, hasTrip)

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
    fun shown(saved: String?, mode: TravelMode, mostUsedFirst: Boolean, counts: Map<String, Int>, phase: TripPhase = TripPhase.ON, hasPlan: Boolean = true, hasTrip: Boolean = true): List<Shortcut> {
        val keys = current(saved, mode, phase, hasPlan, hasTrip)
        return (if (mostUsedFirst) byUse(keys, counts) else keys).mapNotNull { byKey[it] }
    }
}
