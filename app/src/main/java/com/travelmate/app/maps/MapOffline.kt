package com.travelmate.app.maps

import android.content.Context
import com.travelmate.app.logic.MapMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/** The free OpenFreeMap looks offered on the layers button. Offline areas always save the first one (Standard). */
data class MapLayer(val label: String, val url: String)
val MAP_LAYERS = listOf(
    MapLayer("Standard", STYLE_URL),
    MapLayer("Bright", "https://tiles.openfreemap.org/styles/bright"),
    MapLayer("Light", "https://tiles.openfreemap.org/styles/positron"),
)

data class SavedArea(
    val region: OfflineRegion,
    val name: String,
    val country: String,
    val bytes: Long,
    val complete: Boolean,
    val percent: Int,
) {
    /** The saved box as [south, west, north, east], or null if the phone cannot tell. */
    fun box(): DoubleArray? = runCatching {
        (region.definition as OfflineTilePyramidRegionDefinition).bounds?.let { b -> doubleArrayOf(b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast) }
    }.getOrNull()
}

/**
 * Offline map areas stored on the phone. Follows the map provider's rules for offline use:
 * each download is started by the user, stays under 3,000 tiles and 50 MB, uses at most
 * 4 parallel requests, and identifies this app in the User-Agent.
 */
class MapOffline(context: Context) {
    private val app = context.applicationContext
    private val manager: OfflineManager

    /** Live progress text for a download in progress (empty when idle). */
    val progress = MutableStateFlow("")

    /** Percent done of the download in progress, or -1 when nothing is downloading. */
    val percent = MutableStateFlow(-1)

    init {
        // MapLibre must be initialised first, then the network settings, both before any map request.
        MapLibre.getInstance(app)
        HttpRequestUtil.setOkHttpClient(
            OkHttpClient.Builder()
                .dispatcher(Dispatcher().apply { maxRequests = 4; maxRequestsPerHost = 4 })
                .addInterceptor { chain ->
                    chain.proceed(chain.request().newBuilder().header("User-Agent", "TravelMate/0.1 (Android offline maps)").build())
                }
                .build()
        )
        manager = OfflineManager.getInstance(app)
        manager.setOfflineMapboxTileCountLimit(MapMath.PROVIDER_TILE_LIMIT)
        // Places you look at while online are remembered (up to this much space) and still show with no signal.
        manager.setMaximumAmbientCacheSize(AMBIENT_BYTES, object : OfflineManager.FileSourceCallback {
            override fun onSuccess() {}
            override fun onError(message: String) {}
        })
    }

    companion object {
        /** Space for maps remembered automatically while browsing. Small on purpose, to keep storage low. */
        const val AMBIENT_BYTES = 30L * 1024 * 1024
    }

    private fun meta(name: String, country: String) =
        JSONObject().put("name", name).put("country", country).toString().toByteArray()

    private fun parse(bytes: ByteArray): Pair<String, String> = runCatching {
        val j = JSONObject(String(bytes)); j.optString("name", "Area") to j.optString("country", "")
    }.getOrDefault("Area" to "")

    private suspend fun statusOf(r: OfflineRegion): OfflineRegionStatus =
        suspendCancellableCoroutine { c ->
            r.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                override fun onStatus(status: OfflineRegionStatus?) { if (status != null) c.resume(status) else c.resumeWithException(IllegalStateException("no status")) }
                override fun onError(error: String?) { c.resumeWithException(IllegalStateException(error)) }
            })
        }

    suspend fun list(): List<SavedArea> {
        val regions: Array<OfflineRegion> = suspendCancellableCoroutine { c ->
            manager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) { c.resume(offlineRegions ?: emptyArray()) }
                override fun onError(error: String) { c.resumeWithException(IllegalStateException(error)) }
            })
        }
        return regions.map { r ->
            val st = runCatching { statusOf(r) }.getOrNull()
            val (name, country) = parse(r.metadata)
            val pct = if (st == null || st.requiredResourceCount == 0L) 0
                else (st.completedResourceCount * 100 / st.requiredResourceCount).toInt()
            // older maps were tagged with the phone's country; read the country of the saved box's centre instead (cheap, nothing rewritten)
            val box = runCatching { (r.definition as OfflineTilePyramidRegionDefinition).bounds?.let { b -> doubleArrayOf(b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast) } }.getOrNull()
            SavedArea(r, name, com.travelmate.app.logic.CountryAt.forSavedMap(box, country), st?.completedResourceSize ?: 0L, st?.isComplete == true, pct)
        }
    }

    suspend fun delete(area: SavedArea) {
        suspendCancellableCoroutine { c ->
            area.region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                override fun onDelete() { c.resume(Unit) }
                override fun onError(error: String) { c.resumeWithException(IllegalStateException(error)) }
            })
        }
    }

    /**
     * Saves one area and waits until it is complete, reporting real progress ([onProgress] gets bytes so far and percent). Used by "Get ready for this trip".
     * Call it on the main thread (MapLibre needs it). Same provider rules as [save]: user-started, at most the tile rule and 50 MB (a bigger one is
     * stopped and thrown away). An unfinished area of the same name from an earlier try is continued, not started again. Cancelling the coroutine
     * pauses the download and keeps what was saved, so the next run resumes. Returns the real size in bytes.
     */
    suspend fun saveAndWait(name: String, country: String, box: List<Double>, minZoom: Int, maxZoom: Int, onProgress: (Long, Int) -> Unit): Long {
        val (w, s, e, n) = box
        val bounds = LatLngBounds.Builder().include(org.maplibre.android.geometry.LatLng(s, w)).include(org.maplibre.android.geometry.LatLng(n, e)).build()
        val earlier = runCatching { list() }.getOrDefault(emptyList()).firstOrNull { it.name == name }
        if (earlier?.complete == true) return earlier.bytes
        val region: OfflineRegion = earlier?.region ?: suspendCancellableCoroutine { c ->
            val def = OfflineTilePyramidRegionDefinition(STYLE_URL, bounds, minZoom.toDouble(), maxZoom.toDouble(), app.resources.displayMetrics.density)
            manager.createOfflineRegion(def, meta(name, com.travelmate.app.logic.CountryAt.forSavedMap(doubleArrayOf(s, w, n, e), country)), object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) { c.resume(offlineRegion) }
                override fun onError(error: String) { c.resumeWithException(IllegalStateException(error)) }
            })
        }
        return suspendCancellableCoroutine { c ->
            var lastChange = android.os.SystemClock.elapsedRealtime()
            var lastError = ""
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            var finished = false
            fun finish(block: () -> Unit) { if (!finished) { finished = true; handler.removeCallbacksAndMessages(null); block() } }
            val watchdog = object : Runnable {
                override fun run() {
                    if (finished) return
                    if (android.os.SystemClock.elapsedRealtime() - lastChange > 120_000L) {
                        region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                        finish { c.resumeWithException(IllegalStateException(if (lastError.isNotBlank()) lastError else "The connection stopped for two minutes")) }
                    } else handler.postDelayed(this, 5_000L)
                }
            }
            region.setObserver(object : OfflineRegion.OfflineRegionObserver {
                override fun onStatusChanged(status: OfflineRegionStatus) {
                    lastChange = android.os.SystemClock.elapsedRealtime()
                    val pct = if (status.requiredResourceCount > 0) (status.completedResourceCount * 100 / status.requiredResourceCount).toInt() else 0
                    onProgress(status.completedResourceSize, pct)
                    if (status.completedResourceSize > MapMath.MAX_BYTES) {
                        region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                        region.delete(object : OfflineRegion.OfflineRegionDeleteCallback { override fun onDelete() {}; override fun onError(error: String) {} })
                        finish { c.resumeWithException(IllegalStateException("The area went over the 50 MB map rule and was stopped. Nothing was kept.")) }
                    } else if (status.isComplete) {
                        region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                        finish { c.resume(status.completedResourceSize) }
                    }
                }
                override fun onError(error: OfflineRegionError) { lastError = "Map download problem: ${error.message}" }
                override fun mapboxTileCountLimitExceeded(limit: Long) {
                    region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    finish { c.resumeWithException(IllegalStateException("Area too large for one download (limit $limit tiles).")) }
                }
            })
            c.invokeOnCancellation { handler.post { finished = true; handler.removeCallbacksAndMessages(null); region.setDownloadState(OfflineRegion.STATE_INACTIVE) } }
            region.setDownloadState(OfflineRegion.STATE_ACTIVE)
            handler.postDelayed(watchdog, 5_000L)
        }
    }

    /**
     * Starts saving [bounds] at the most detailed zoom that stays within the limits.
     * Returns a message for the user. [onFinished] is called when the download ends.
     */
    suspend fun save(name: String, country: String, bounds: LatLngBounds, onFinished: () -> Unit): String {
        val w = bounds.longitudeWest; val e = bounds.longitudeEast
        val s = bounds.latitudeSouth; val n = bounds.latitudeNorth
        val maxZ = MapMath.bestMaxZoom(w, s, e, n)
            ?: return "That area is too large. Zoom in on one city or district and try again."
        val tiles = MapMath.tileCount(w, s, e, n, MapMath.MIN_ZOOM, maxZ)
        if (!com.travelmate.app.logic.FreeSpace.enough(app.filesDir.usableSpace, 50L * 1024 * 1024))
            return "Not enough free storage to save a map area (it can use up to 50 MB plus room to work). Free some space and try again."

        val definition = OfflineTilePyramidRegionDefinition(
            STYLE_URL, bounds, MapMath.MIN_ZOOM.toDouble(), maxZ.toDouble(), app.resources.displayMetrics.density
        )
        val region: OfflineRegion = suspendCancellableCoroutine { c ->
            manager.createOfflineRegion(definition, meta(name, com.travelmate.app.logic.CountryAt.forSavedMap(doubleArrayOf(s, w, n, e), country)), object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) { c.resume(offlineRegion) }
                override fun onError(error: String) { c.resumeWithException(IllegalStateException(error)) }
            })
        }

        region.setObserver(object : OfflineRegion.OfflineRegionObserver {
            override fun onStatusChanged(status: OfflineRegionStatus) {
                if (status.completedResourceSize > MapMath.MAX_BYTES) {
                    // Over the 50 MB per-download rule: stop and throw the partial download away.
                    region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                        override fun onDelete() {}
                        override fun onError(error: String) {}
                    })
                    progress.value = "Stopped: area exceeded 50 MB. Choose a smaller area."
                    percent.value = -1
                    onFinished()
                    return
                }
                val pct = if (status.requiredResourceCount > 0) status.completedResourceCount * 100 / status.requiredResourceCount else 0
                if (status.isComplete) {
                    region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    progress.value = "Saved \"$name\" (${MapMath.mb(status.completedResourceSize)})."
                    percent.value = -1
                    onFinished()
                } else { percent.value = pct.toInt(); progress.value = "Downloading \"$name\": $pct%  (${MapMath.mb(status.completedResourceSize)})" }
            }

            override fun onError(error: OfflineRegionError) {
                progress.value = "Download problem: ${error.message}"
                percent.value = -1
            }

            override fun mapboxTileCountLimitExceeded(limit: Long) {
                progress.value = "Area too large for one download (limit $limit tiles)."
                percent.value = -1
                region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                onFinished()
            }
        })
        region.setDownloadState(OfflineRegion.STATE_ACTIVE)
        return "Saving \"$name\" up to detail level $maxZ (about $tiles map tiles)…"
    }
}
