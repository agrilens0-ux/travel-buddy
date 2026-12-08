package com.travelmate.app.logic

/** Whether the map centre is covered by a saved offline area. A box is [south, west, north, east]. */
object OfflineCoverage {
    /** Below this zoom the built-in world map is enough, so no warning is needed. */
    const val DETAIL_ZOOM = 6.0

    fun inside(box: DoubleArray, lat: Double, lon: Double): Boolean =
        box.size == 4 && lat >= box[0] && lat <= box[2] && lon >= box[1] && lon <= box[3]

    /** True when the phone is offline, zoomed in for detail, and the centre is outside every saved area (so tiles are blank). */
    fun blankHere(online: Boolean, zoom: Double, lat: Double, lon: Double, saved: List<DoubleArray>): Boolean =
        !online && zoom >= DETAIL_ZOOM && saved.none { inside(it, lat, lon) }

    /** Centre of the first saved box, to jump back to. */
    fun centre(box: DoubleArray): Pair<Double, Double> = Pair((box[0] + box[2]) / 2, (box[1] + box[3]) / 2)

    /**
     * Where the Maps page opens when it was not left somewhere before: the hotel, else the last known position of the phone, else the
     * first saved map area (offline the saved area is the only place with a detailed map), else null (world view).
     * Returns latitude, longitude and zoom.
     */
    fun startView(hotel: Pair<Double, Double>?, lastKnown: Pair<Double, Double>?, savedBoxes: List<DoubleArray>): Triple<Double, Double, Double>? = when {
        hotel != null -> Triple(hotel.first, hotel.second, 12.0)
        lastKnown != null -> Triple(lastKnown.first, lastKnown.second, 12.0)
        savedBoxes.isNotEmpty() -> centre(savedBoxes.first()).let { Triple(it.first, it.second, 11.0) }
        else -> null
    }

    fun message(hasSaved: Boolean): String =
        if (hasSaved) "No map is saved for this spot, so it shows blank offline. Zoom out, or go back to a saved area."
        else "No map is saved for this spot, so it shows blank offline. Zoom out to see the world. Save an area with Offline Map while you have internet."
}
