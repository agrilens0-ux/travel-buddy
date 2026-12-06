package com.travelmate.app.logic

import com.travelmate.app.lang.LangData
import kotlin.math.max
import kotlin.math.min

/**
 * "Get ready for this trip": one button that downloads everything the active trip is missing. This file is the pure part (no Android classes,
 * unit-tested): what to download, the honest size shown before, and the one overall progress number.
 * Map rules (3,000 tiles and 50 MB per user-started download) come from [MapMath]; each map item here is its own download under those rules.
 */
object GetReady {
    /** Measured: the Hindi pack was 45 MB (QA 2026-12-03). ML Kit does not say a pack's size beforehand, so every pack is shown as this "about" value. */
    const val LANG_PACK_BYTES = 45L * 1024 * 1024
    /** Offline speech model (Vosk small model). The real size comes from [com.travelmate.app.speech.VoskModels] when known. */
    const val SPEECH_DEFAULT_BYTES = 50L * 1024 * 1024

    const val CORE_RADIUS_KM = 2.0
    const val WIDE_MIN_RADIUS_KM = 40.0
    /** The wide area stays coarse on purpose: detail beyond this adds megabytes but little when you only need to find the way back. */
    const val WIDE_MAX_ZOOM = 13
    const val WIDE_BYTES_BUDGET = 30L * 1024 * 1024

    /** The wide area reaches 10 km further than the alert distance (never less than 40 km), so you still see map around you when the alert fires. */
    fun wideRadiusKm(wayBackKm: Int): Double = max(WIDE_MIN_RADIUS_KM, wayBackKm + 10.0)

    enum class Kind { LANGUAGE, MAP_CORE, MAP_WIDE, MAP_WORLD, SPEECH }

    /** A map box [west, south, east, north] with the zoom range to save. */
    data class MapPart(val name: String, val box: List<Double>, val minZoom: Int, val maxZoom: Int, val tiles: Long, val estBytes: Long)

    data class Item(val key: String, val kind: Kind, val title: String, val detail: String, val estBytes: Long, val code: String = "", val map: MapPart? = null)

    fun coreArea(name: String, lat: Double, lon: Double): MapPart {
        val b = MapMath.boxAround(lat, lon, CORE_RADIUS_KM)
        val z = MapMath.bestMaxZoom(b[0], b[1], b[2], b[3]) ?: 12
        val tiles = MapMath.tileCount(b[0], b[1], b[2], b[3], MapMath.MIN_ZOOM, z)
        return MapPart(name, b, MapMath.MIN_ZOOM, z, tiles, MapMath.estimateBytes(tiles))
    }

    /** The widest zoom (up to [WIDE_MAX_ZOOM]) whose estimated size fits the budget and the tile rule. */
    fun wideArea(name: String, lat: Double, lon: Double, radiusKm: Double): MapPart {
        val b = MapMath.boxAround(lat, lon, radiusKm)
        var best = 8
        for (z in 8..WIDE_MAX_ZOOM) {
            val t = MapMath.tileCount(b[0], b[1], b[2], b[3], MapMath.MIN_ZOOM, z)
            if (t <= MapMath.SAFE_TILE_LIMIT && MapMath.estimateWideBytes(t) <= WIDE_BYTES_BUDGET) best = z else break
        }
        val tiles = MapMath.tileCount(b[0], b[1], b[2], b[3], MapMath.MIN_ZOOM, best)
        return MapPart(name, b, MapMath.MIN_ZOOM, best, tiles, MapMath.estimateWideBytes(tiles))
    }

    /** The whole world at the lowest zooms, so the map is never completely blank. One shared download for every trip. */
    const val WORLD_NAME = "World overview"
    /** Measured: zoom 0-5 of the whole world went over the 50 MB rule (so it can never be saved), see docs/OFFLINE-MAPS.md for the lower zooms. A debug build can change it with tm_debug world_z. */
    @Volatile var worldMaxZoom = 3
    /** Off: zoom 0-5 measured over 50 MB and the lower zooms were not measured in time, so Get ready does not save a world map. */
    @Volatile var includeWorld = false
    fun worldArea(): MapPart {
        val tiles = MapMath.tileCount(-180.0, -85.0, 180.0, 85.0, 0, worldMaxZoom)
        return MapPart(WORLD_NAME, listOf(-180.0, -85.0, 180.0, 85.0), 0, worldMaxZoom, tiles, MapMath.estimateWorldBytes(tiles))
    }

    /** Names the saved map areas get, so Get ready can tell what it already saved and the free-up step can find it again. */
    fun coreName(tripName: String) = "$tripName: hotel streets"
    fun wideName(tripName: String) = "$tripName: wide area"

    /**
     * Everything the trip is missing. [havePacks] are the language packs on the phone, [haveAreaNames] the complete saved map areas (by name).
     * [hotel] and [airport] are saved places with coordinates (either may be null). [speech] are the optional speech packs the user ticked
     * (code to size in bytes); packs already installed are left out by the caller. Items already on the phone are not listed.
     */
    fun plan(
        tripName: String, country: String, havePacks: Set<String>, haveAreaNames: Set<String>,
        hotel: LatLon?, airport: LatLon?, wayBackKm: Int, speech: Map<String, Long> = emptyMap(), haveWorld: Boolean = false,
    ): List<Item> {
        val out = mutableListOf<Item>()
        LangData.suggest(country).filter { it !in havePacks }.forEach { code ->
            out += Item("lang-$code", Kind.LANGUAGE, "${LangData.name(code)} language pack", "Translation with no internet", LANG_PACK_BYTES, code)
        }
        speech.forEach { (code, bytes) ->
            out += Item("speech-$code", Kind.SPEECH, "${LangData.name(code)} speech pack", "Listening with no internet", bytes, code)
        }
        if (hotel != null) {
            val core = coreName(tripName)
            if (core !in haveAreaNames) coreArea(core, hotel.lat, hotel.lon).let {
                out += Item("map-core", Kind.MAP_CORE, "Map: streets around your hotel", "Street detail, about 2 km around", it.estBytes, map = it)
            }
            val wide = wideName(tripName)
            if (wide !in haveAreaNames) wideArea(wide, hotel.lat, hotel.lon, wideRadiusKm(wayBackKm)).let {
                out += Item("map-wide", Kind.MAP_WIDE, "Map: wider area around your hotel", "About ${wideRadiusKm(wayBackKm).toInt()} km, simple detail, for the way back", it.estBytes, map = it)
            }
        }
        if (airport != null && (hotel == null || Nav.distanceM(airport, hotel) > 4_000.0)) {
            val name = "$tripName: airport"
            if (name !in haveAreaNames) coreArea(name, airport.lat, airport.lon).let {
                out += Item("map-airport", Kind.MAP_CORE, "Map: streets around the airport", "Street detail, about 2 km around", it.estBytes, map = it)
            }
        }
        if (includeWorld && !haveWorld) worldArea().let { out += Item("map-world", Kind.MAP_WORLD, "Map: world overview", "Very simple, so the map is never blank", it.estBytes, map = it) }
        return out
    }

    fun totalBytes(items: List<Item>): Long = items.sumOf { it.estBytes }

    /** Number of separate map downloads in the plan (each is its own user-started download under the 3,000 tile / 50 MB rule). */
    fun mapDownloads(items: List<Item>): Int = items.count { it.map != null }

    /** "About 120 MB (language pack 45 MB, 3 map downloads...)" - the line shown before pressing the button. */
    fun sizeLine(items: List<Item>): String {
        if (items.isEmpty()) return "Nothing to download."
        val maps = mapDownloads(items)
        return "About ${OfflineLogic.size(totalBytes(items))} in total" + if (maps > 1) " ($maps map downloads, each within the free map provider's limits)" else ""
    }

    enum class Status { WAITING, RUNNING, DONE, FAILED, SKIPPED }

    data class ItemState(val item: Item, val status: Status = Status.WAITING, val doneBytes: Long = 0L, val reason: String = "", val packsDone: Int = 0, val totalBytes: Long = 0L) {
        /** Share of this item done, 0..1. A finished item counts as 1 whatever its real size turned out to be. */
        val fraction: Float get() = when (status) {
            Status.DONE, Status.SKIPPED -> 1f
            Status.RUNNING -> { val whole = if (totalBytes > 0) totalBytes else item.estBytes; if (whole <= 0) 0f else min(0.99f, doneBytes.toFloat() / whole) }
            else -> 0f
        }
        /** The symbol shown in the row. */
        val mark: String get() = when (status) { Status.DONE -> "✓"; Status.FAILED -> "✗"; Status.RUNNING -> "…"; Status.SKIPPED -> "✓"; Status.WAITING -> "·" }
    }

    /** One overall number from the rows, weighted by each row's estimated size. Rows that failed count as not done, so the bar never lies. */
    fun overall(states: List<ItemState>): Float {
        val total = states.sumOf { it.item.estBytes.coerceAtLeast(1L) }.toDouble()
        if (total <= 0) return 0f
        return (states.sumOf { it.fraction * it.item.estBytes.coerceAtLeast(1L).toDouble() } / total).toFloat().coerceIn(0f, 1f)
    }

    fun percent(states: List<ItemState>): Int = (overall(states) * 100).toInt()

    fun finished(states: List<ItemState>) = states.none { it.status == Status.WAITING || it.status == Status.RUNNING }
    fun allGood(states: List<ItemState>) = states.isNotEmpty() && states.all { it.status == Status.DONE || it.status == Status.SKIPPED }

    /** Plain reasons for a failed row. */
    fun reasonFor(e: Throwable): String {
        val m = (e.message ?: "").lowercase()
        return when {
            e is com.travelmate.app.logic.DownloadException -> e.message ?: "Download problem"
            "space" in m || "enospc" in m -> "Not enough free space"
            "timeout" in m || "timed out" in m -> "The connection was too slow"
            "unable to resolve" in m || "network" in m || "connect" in m || "internet" in m -> "No internet connection"
            else -> "Download did not finish" + if (m.isNotBlank()) " (${m.take(60)})" else ""
        }
    }

    /** What the Ready check needs to be green again (used by the Home card and the button label). */
    fun needsWork(items: List<Item>): Boolean = items.any { it.kind != Kind.MAP_WORLD && it.kind != Kind.SPEECH }

    /** Wi-Fi only: a metered connection is refused for the whole job. */
    fun blocked(wifiOnly: Boolean, online: Boolean, unmetered: Boolean, freeBytes: Long, needBytes: Long): String? =
        OfflineLogic.blockedReason(wifiOnly, online, unmetered)
            ?: if (freeBytes < needBytes + 100L * 1024 * 1024) "Not enough free space: about ${OfflineLogic.size(needBytes)} is needed plus room to work, and ${OfflineLogic.size(freeBytes)} is free." else null
}
