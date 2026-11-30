package com.travelmate.app.logic

/** Plain, honest lines about what works with no signal right now. Shown when the status chip on the Maps screen is opened. */
object OfflineStatus {
    /** The short text of the chip: "Online" or "Offline", then whether a saved map exists. */
    fun chip(online: Boolean, readyAreas: Int): String =
        (if (online) "Online" else "Offline") + when {
            readyAreas > 0 -> " · $readyAreas saved ${if (readyAreas == 1) "map" else "maps"}"
            online -> " · no saved map yet"
            else -> " · no saved map"
        }

    fun lines(online: Boolean, readyAreas: Int, areasWithPlaces: Int, savedPlaces: Int): List<String> = buildList {
        add(if (readyAreas > 0) "Map: works offline in your $readyAreas saved ${if (readyAreas == 1) "area" else "areas"}. Elsewhere it needs internet."
            else "Map: needs internet. Save an area with Offline Map to use it offline.")
        add(if (areasWithPlaces > 0) "Nearby places: work offline in saved areas."
            else "Nearby places: only the last list you updated works offline.")
        add("Your saved places: always work offline ($savedPlaces saved).")
        add("Search: finds your saved places offline. Searching other places needs internet and is not built in yet.")
        add("Directions: need internet. For turn-by-turn with no signal, open the spot in an offline maps app such as Organic Maps.")
        if (!online) add("You are offline now.")
    }
}
