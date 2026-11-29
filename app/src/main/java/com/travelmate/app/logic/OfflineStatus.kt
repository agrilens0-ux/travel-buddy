package com.travelmate.app.logic

/** Plain, honest lines about what works with no signal right now. Shown on the Maps screen. */
object OfflineStatus {
    fun lines(online: Boolean, readyAreas: Int, areasWithPlaces: Int, savedPlaces: Int): List<String> = buildList {
        add(if (readyAreas > 0) "Map: works offline in your $readyAreas saved ${if (readyAreas == 1) "area" else "areas"}. Elsewhere it needs internet."
            else "Map: needs internet. Save an area under More options to use it offline.")
        add(if (areasWithPlaces > 0) "Nearby places: work offline in saved areas."
            else "Nearby places: only the last list you updated works offline.")
        add("Your saved places: always work offline ($savedPlaces saved).")
        add("Directions: need internet. For turn-by-turn with no signal, open the spot in an offline maps app such as Organic Maps.")
        if (!online) add("You are offline now.")
    }
}
