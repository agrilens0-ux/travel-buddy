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
        // pages from the Menu (not Home tiles): found by name or by what people call them
        "showlocal" to "show local card allergy allergic medical airport immigration customs child lost translate big", "compass" to "north south east west direction heading",
        "kit" to "emergency medical card blood group allergies lost passport phone wallet lock screen", "vault" to "password passwords login pin code safe secret",
        "privacy" to "storage space protected encryption data delete wipe erase decoy lock", "offline" to "downloaded size storage free up space maps languages center",
        "allsettings" to "settings options preferences text size language lock notifications home country units", "appearance" to "theme dark light mode night day look colour color",
        "ai" to "assistant key provider gemini claude", "help" to "support how to guide about terms credits report problem", "intel" to "holidays facts local source",
        "tools" to "converter tip rounding sunrise sunset torch flashlight calculator", "travels" to "schengen days abroad countries stays visa 90 180", "mydetails" to "name phone email profile me",
    )

    /** Menu pages that are not Home tiles. They are searchable here but are never offered in the Home shortcut editor. */
    private val menuPages: List<Shortcut> = listOf(
        Shortcut("showlocal", "Show this to a local", "More", "ShowLocal"), Shortcut("compass", "Compass", "More", "Compass"),
        Shortcut("kit", "Emergency kit and medical card", "More", "Kit"), Shortcut("vault", "Passwords", "More", "Vault"),
        Shortcut("privacy", "Privacy and storage", "More", "Privacy"), Shortcut("offline", "Offline Center", "More", "Offline"),
        Shortcut("allsettings", "All settings", "More", "AllSettings"), Shortcut("appearance", "Appearance: dark or light", "More", "AllSettings"),
        Shortcut("ai", "AI settings", "More", "Settings"), Shortcut("help", "Help and support", "More", "Help"),
        Shortcut("intel", "Destination facts", "More", "Intel"), Shortcut("tools", "Travel tools", "More", "TravelTools"),
        Shortcut("travels", "My travels and Schengen days", "More", "Travels"), Shortcut("mydetails", "My details", "More", "MyDetails"),
    )
    /** Every page the search can open. */
    val searchable: List<Shortcut> get() = Shortcuts.all + menuPages

    /** The pages that match [query] (at least two letters), best first, at most [limit]. Every word typed must match the start of a word of the page name or its extra words. */
    fun find(query: String, limit: Int = 6): List<Shortcut> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        fun tokens(s: String) = s.lowercase().split(Regex("""[^a-z0-9]+""")).filter { it.isNotEmpty() }
        val typed = tokens(q)   // punctuation such as "go?" is ignored
        if (typed.isEmpty()) return emptyList()
        return searchable.mapNotNull { s ->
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
