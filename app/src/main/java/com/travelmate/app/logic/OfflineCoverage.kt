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

    fun message(hasSaved: Boolean): String =
        if (hasSaved) "No map is saved for this spot, so it shows blank offline. Zoom out, or go back to a saved area."
        else "No map is saved for this spot, so it shows blank offline. Zoom out to see the world. Save an area with Offline Map while you have internet."
}
