package com.travelmate.app.logic

/**
 * Search by what you want to DO, not only by what you saved: typing "passport", "weather", "taxi" or "split" finds the page that does it
 * (the same list as the Home tiles, so every result opens a real page). Pure text rules, no Android, so they can be tested.
 */
object PageSearch {
    /** Extra words people use for each page, besides its name. Plain words only. */
    private val words: Map<String, String> = mapOf(
        "speak" to "translate speech voice say listen microphone", "talk" to "conversation two way translate", "chat" to "type text write message translate",
        "camera" to "scan sign menu photo picture translate", "phrases" to "phrasebook phrase sentences",
        "taxi" to "address driver show hotel address", "back" to "hotel way back lost directions return",
        "expense" to "spend spent cost money pay receipt add", "currency" to "convert converter exchange rate money",
        "group" to "split bill share friends", "maps" to "map directions route navigate offline",
        "food" to "restaurant eat lunch dinner cafe", "atm" to "cash bank withdraw money", "pharmacy" to "medicine drug chemist",
        "hospital" to "doctor clinic emergency", "transport" to "bus taxi train metro station", "nearby" to "around places close",
        "places" to "attractions sights visit destinations ideas where to go", "guide" to "country guide tips customs", "planner" to "plan trip itinerary build",
        "ask" to "assistant ai question help", "plan" to "itinerary schedule booking reminder agenda day", "docs" to "passport visa ticket insurance papers documents id",
        "ready" to "checklist offline prepare readiness", "packing" to "luggage list todo to-do bag", "pickup" to "airport sign name card",
        "meetings" to "meeting notes work", "clients" to "client contacts business", "sos" to "help emergency police ambulance fire danger",
        "notes" to "note memo write", "time" to "clock timezone time zone call jet lag", "essentials" to "plug voltage tipping water rules",
        "compare" to "flight flights hotel hotels price prices cheap booking fares", "weather" to "forecast rain temperature hot cold sun",
        "trips" to "trip saved import share", "newtrip" to "new trip add create start", "languages" to "download language pack offline",
        "backup" to "restore export save copy", "expenses" to "report csv spending list total",
    )

    /** The pages that match [query] (at least two letters), best first, at most [limit]. Every word typed must match the start of a word of the page name or its extra words. */
    fun find(query: String, limit: Int = 6): List<Shortcut> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        fun tokens(s: String) = s.lowercase().split(Regex("""[^a-z0-9]+""")).filter { it.isNotEmpty() }
        val typed = tokens(q)   // punctuation such as "go?" is ignored
        if (typed.isEmpty()) return emptyList()
        return Shortcuts.all.mapNotNull { s ->
            val name = tokens(s.label)
            val extra = tokens(words[s.key].orEmpty())
            if (!typed.all { t -> name.any { it.startsWith(t) } || extra.any { it.startsWith(t) } }) return@mapNotNull null
            val score = when {
                s.label.lowercase() == q -> 100
                s.label.lowercase().startsWith(q) -> 80
                typed.all { t -> name.any { it.startsWith(t) } } -> 60
                else -> 30
            }
            s to score
        }.sortedByDescending { it.second }.map { it.first }.distinctBy { it.group + "/" + it.sub + "/" + (it.arg ?: "") }.take(limit)
    }
}
