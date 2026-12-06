package com.travelmate.app.logic

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/**
 * Keeps every offline download inside the map provider's rules:
 * at most 3,000 tiles and 50 MB per download, each started by the user.
 */
object MapMath {
    /** OpenFreeMap limits per user-started download. We stay safely under the tile cap. */
    const val PROVIDER_TILE_LIMIT = 3000L
    const val SAFE_TILE_LIMIT = 2400L
    const val MAX_BYTES = 50L * 1024 * 1024

    /** Most detailed zoom we ever save. Beyond this the tiles add storage but little for travel use. */
    const val MAX_ZOOM = 15
    const val MIN_ZOOM = 0

    private fun tileX(lon: Double, z: Int): Int =
        floor((lon + 180.0) / 360.0 * (1 shl z)).toInt().coerceIn(0, (1 shl z) - 1)

    private fun tileY(lat: Double, z: Int): Int {
        val l = lat.coerceIn(-85.0511, 85.0511) * PI / 180.0
        val y = (1.0 - ln(tan(l) + 1.0 / kotlin.math.cos(l)) / PI) / 2.0 * (1 shl z)
        return floor(y).toInt().coerceIn(0, (1 shl z) - 1)
    }

    /** Number of map tiles needed to cover a box from minZoom to maxZoom (web-mercator tiles). */
    fun tileCount(west: Double, south: Double, east: Double, north: Double, minZoom: Int, maxZoom: Int): Long {
        // a box that crosses the antimeridian (west is east of "east") is two boxes: counting it as one would claim almost no tiles
        if (west > east) return tileCount(west, south, 180.0, north, minZoom, maxZoom) + tileCount(-180.0, south, east, north, minZoom, maxZoom)
        var total = 0L
        for (z in minZoom..maxZoom) {
            val x0 = tileX(west, z); val x1 = tileX(east, z)
            val y0 = tileY(north, z); val y1 = tileY(south, z)
            total += (abs(x1 - x0) + 1L) * (abs(y1 - y0) + 1L)
        }
        return total
    }

    private fun abs(v: Int) = if (v < 0) -v else v

    /**
     * Highest zoom level (up to MAX_ZOOM) whose tile count fits the safe limit, or null if even
     * the lowest useful zoom is too big (the user must pick a smaller area).
     */
    fun bestMaxZoom(west: Double, south: Double, east: Double, north: Double, floorZoom: Int = 8): Int? {
        var best: Int? = null
        for (z in max(MIN_ZOOM, floorZoom)..MAX_ZOOM) {
            if (tileCount(west, south, east, north, MIN_ZOOM, z) <= SAFE_TILE_LIMIT) best = z else break
        }
        return best
    }

    /** Whole degrees box -> true if the area is small enough to be a "city-sized" download at all. */
    fun fitsAtAll(west: Double, south: Double, east: Double, north: Double): Boolean =
        bestMaxZoom(west, south, east, north) != null

    /** A box of roughly [radiusKm] around a point: west, south, east, north. Used to save "the area around my hotel". */
    fun boxAround(lat: Double, lon: Double, radiusKm: Double): List<Double> {
        val la = lat.coerceIn(-85.0, 85.0)              // the map ends at 85 degrees; a box must never end up upside down
        val dLat = radiusKm / 111.32
        val dLon = radiusKm / (111.32 * kotlin.math.cos(Math.toRadians(la.coerceIn(-80.0, 80.0))))
        return listOf((lon - dLon).coerceAtLeast(-180.0), (la - dLat).coerceIn(-85.0, 85.0), (lon + dLon).coerceAtMost(180.0), (la + dLat).coerceIn(-85.0, 85.0))
    }

    fun mb(bytes: Long): String = "%.1f MB".format(bytes / 1048576.0)

    /** Keep the most recent minZoom in range for the value the map camera is showing. */
    fun clampZoom(z: Double): Int = min(MAX_ZOOM, max(MIN_ZOOM, floor(z).toInt()))

    /**
     * Rough size of one saved tile in a dense city, plus the fixed part of every saved area (map style, symbols and fonts).
     * Measured once: a city-centre area of about 76 estimated tiles really took 22.7 MB, so 20 KB per tile was far too low.
     * An estimate only: the real size is shown after the download.
     */
    // Measured again on 2026-12-06 (Hanoi, Get ready): 47 tiles of a 4 km street area took 22.8 MB (about 420 KB per tile after the 3 MB base);
    // the QA area of 2026-12-03 took 19.7 MB for about 29 tiles. Dense city tiles are heavy, so 450 KB is a slightly high, safe figure.
    const val EST_TILE_BYTES = 450L * 1024
    /** A wide, coarse area (zoom up to 13, mostly open land): 479 tiles over 80 km took 25.1 MB, about 46 KB per tile after the base. */
    const val EST_WIDE_TILE_BYTES = 46L * 1024
    fun estimateWideBytes(tiles: Long): Long = min(MAX_BYTES, EST_BASE_BYTES + tiles * EST_WIDE_TILE_BYTES)
    const val EST_BASE_BYTES = 3L * 1024 * 1024

    /** Estimated download size for [tiles] map tiles, never above the 50 MB rule. */
    fun estimateBytes(tiles: Long): Long = min(MAX_BYTES, EST_BASE_BYTES + tiles * EST_TILE_BYTES)

    /** World overview (zoom 0-5): the tiles are small and mostly sea, so a smaller size per tile than a city. Measured, see docs/OFFLINE-MAPS.md. */
    const val EST_WORLD_TILE_BYTES = 20L * 1024
    fun estimateWorldBytes(tiles: Long): Long = min(MAX_BYTES, EST_BASE_BYTES + tiles * EST_WORLD_TILE_BYTES)

    /** Metres on the ground for one screen pixel at [zoom] and [lat] (512 px map tiles, as MapLibre uses). */
    fun metersPerPixel(lat: Double, zoom: Double): Double =
        78271.517 * kotlin.math.cos(Math.toRadians(lat.coerceIn(-85.0, 85.0))) / Math.pow(2.0, zoom)

    /** A round scale-bar length (1, 2, 5 x 10^n metres) that fits in [maxMeters], and its label ("500 m", "2 km"). */
    fun niceScale(maxMeters: Double): Pair<Double, String> {
        if (maxMeters <= 0.0 || maxMeters.isNaN() || maxMeters.isInfinite()) return 0.0 to ""
        val p = Math.pow(10.0, floor(kotlin.math.log10(maxMeters)))
        val m = listOf(5.0, 2.0, 1.0).map { it * p }.first { it <= maxMeters }
        return m to if (m >= 1000.0) "${(m / 1000.0).toLong()} km" else "${m.toLong()} m"
    }
}
