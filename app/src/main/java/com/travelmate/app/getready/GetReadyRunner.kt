package com.travelmate.app.getready

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.*
import com.travelmate.app.MainActivity
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.PackageStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.docs.PrivateNotif
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.*
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.speech.VoskModels
import com.travelmate.app.ui.Net
import com.travelmate.app.ui.OfflinePrefs
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.io.File

/** What the screens show while (and after) "Get ready for this trip" runs. In memory; the worker fills it, the screens only read it. */
data class GetReadyUi(val tripId: String, val tripName: String, val states: List<GetReady.ItemState>, val running: Boolean, val message: String = "", val doneAtMs: Long = 0L) {
    val percent: Int get() = GetReady.percent(states)
    val finished: Boolean get() = !running && GetReady.finished(states)
    val allGood: Boolean get() = GetReady.allGood(states)
}

object GetReadyState {
    val ui = MutableStateFlow<GetReadyUi?>(null)
}

/** The inputs of a run, read once off the main thread: the trip, its hotel and airport, and what is already on the phone. */
class GetReadyInputs(
    val trip: Trip, val hotel: LatLon?, val airport: LatLon?, val havePacks: Set<String>, val haveAreas: Set<String>, val wayBackKm: Int,
    val speechOffered: Map<String, Long>,
) {
    /** Every item the plan could contain (so the screen keeps the same rows from start to finish) and which of them are already there. */
    fun all(speechTicked: Set<String>): List<GetReady.Item> =
        GetReady.plan(trip.name.ifBlank { "My trip" }, trip.country, emptySet(), emptySet(), hotel, airport, wayBackKm, speechOffered.filterKeys { it in speechTicked }, haveWorld = false)

    fun missing(speechTicked: Set<String>, haveSpeech: Set<String>): List<GetReady.Item> =
        GetReady.plan(trip.name.ifBlank { "My trip" }, trip.country, havePacks, haveAreas, hotel, airport, wayBackKm, speechOffered.filterKeys { it in speechTicked && it !in haveSpeech }, haveWorld = GetReady.WORLD_NAME in haveAreas)
}

object GetReadyPlanner {
    suspend fun load(ctx: Context, tripId: String?, maps: MapOffline? = null): GetReadyInputs? = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        if (com.travelmate.app.BuildConfig.DEBUG) app.getSharedPreferences("tm_debug", Context.MODE_PRIVATE).getInt("world_z", -1).takeIf { it in 0..6 }?.let { GetReady.worldMaxZoom = it }
        val store = TripStore(app)
        val trip = (tripId?.let { store.get(it) } ?: store.active()) ?: return@withContext null
        val pins = runCatching { AppDb.get(app).pins().all().first() }.getOrDefault(emptyList())
        val hotelPin = trip.hotelPinId?.let { id -> pins.firstOrNull { it.id == id } } ?: pins.firstOrNull { it.home }
        val airportPin = pins.firstOrNull { it.kind == "airport" }
        val packs = runCatching { LangManager(app).downloaded() }.getOrDefault(emptySet())
        val areas = runCatching { withContext(Dispatchers.Main) { (maps ?: MapOffline(app)).list() } }.getOrDefault(emptyList()).filter { it.complete }.map { it.name }.toSet()
        val speech = LangData.suggest(trip.country).mapNotNull { c -> VoskModels.entry(c)?.let { c to it.zipMb * 1024L * 1024L } }.toMap()
        GetReadyInputs(
            trip, hotelPin?.let { LatLon(it.lat, it.lon) }, airportPin?.let { LatLon(it.lat, it.lon) }, packs, areas,
            com.travelmate.app.data.WayBackPrefs.km(app), speech,
        )
    }
}

/**
 * Runs the download in the background as one foreground job (WorkManager, like the app's other jobs), so it survives the screen turning off and
 * leaving the app. It does the items one after another; one failing never stops the rest. Cancel pauses it and keeps what is saved; starting again continues.
 */
class GetReadyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun getForegroundInfo(): ForegroundInfo = info(applicationContext, "Getting your trip ready", -1)

    override suspend fun doWork(): Result = try { run() } catch (e: CancellationException) { throw e } catch (e: Exception) {
        GetReadyState.ui.value = GetReadyUi(inputData.getString("trip") ?: "", "", emptyList(), false, "Could not start: ${GetReady.reasonFor(e)}")
        Result.failure()
    }

    private suspend fun run(): Result {
        val app = applicationContext
        val tripId = inputData.getString("trip") ?: return Result.failure()
        val ticked = inputData.getStringArray("speech")?.toSet() ?: emptySet()
        val wifiOnly = inputData.getBoolean("wifi", true)
        val maps = withContext(Dispatchers.Main) { MapOffline(app) }
        val inputs = GetReadyPlanner.load(app, tripId, maps) ?: return Result.failure()
        val haveSpeech = VoskModels.installed(app)
        val missingKeys = inputs.missing(ticked, haveSpeech).map { it.key }.toSet()
        val rows = inputs.all(ticked).map { GetReady.ItemState(it, if (it.key in missingKeys) GetReady.Status.WAITING else GetReady.Status.SKIPPED) }.toMutableList()
        fun publish(msg: String = "", running: Boolean = true) {
            GetReadyState.ui.value = GetReadyUi(inputs.trip.id, inputs.trip.name, rows.toList(), running, msg)
        }
        publish()
        val owned = mutableListOf<String>(); val ownedSpeech = mutableListOf<String>(); val ownedAreas = mutableListOf<PackArea>()
        try {
            setForegroundSafe(info(app, "Getting your trip ready", 0))
            // already-saved Get ready areas count as this trip's too
            rows.filter { it.item.map != null && it.status == GetReady.Status.SKIPPED && it.item.kind != GetReady.Kind.MAP_WORLD }.forEach { r ->
                val m = r.item.map!!; ownedAreas += PackArea(m.name, 0L, boxSwap(m.box))
            }
            for (i in rows.indices) {
                if (rows[i].status != GetReady.Status.WAITING) continue
                val item = rows[i].item
                rows[i] = rows[i].copy(status = GetReady.Status.RUNNING, reason = ""); publish()
                try {
                    when (item.kind) {
                        GetReady.Kind.LANGUAGE -> downloadPack(app, item, wifiOnly) { done, total ->
                            rows[i] = rows[i].copy(doneBytes = done, totalBytes = total); publish(); notify(app, rows)
                        }.also { owned += item.code }
                        GetReady.Kind.SPEECH -> {
                            VoskModels.download(app, item.code, wifiOnly)
                            ownedSpeech += item.code
                        }
                        else -> {
                            if (wifiOnly && !Net.unmetered(app)) throw DownloadException("Wi-Fi only is on and this phone is not on Wi-Fi.")
                            if (!Net.online(app)) throw DownloadException("No internet connection.")
                            val m = item.map!!
                            val bytes = withContext(Dispatchers.Main) {
                                maps.saveAndWait(m.name, inputs.trip.country, m.box, m.minZoom, m.maxZoom) { b, _ ->
                                    rows[i] = rows[i].copy(doneBytes = b); publish(); notify(app, rows)
                                }
                            }
                            if (item.kind == GetReady.Kind.MAP_WORLD) PackageStore(app).worldSaved = true
                            else ownedAreas.removeAll { it.name == m.name }.also { ownedAreas += PackArea(m.name, bytes, boxSwap(m.box)) }
                            rows[i] = rows[i].copy(doneBytes = bytes)
                        }
                    }
                    rows[i] = rows[i].copy(status = GetReady.Status.DONE)
                } catch (e: CancellationException) {
                    rows[i] = rows[i].copy(status = GetReady.Status.WAITING, reason = "Paused")
                    throw e
                } catch (e: Exception) {
                    rows[i] = rows[i].copy(status = GetReady.Status.FAILED, reason = GetReady.reasonFor(e))
                }
                publish(); notify(app, rows)
            }
        } catch (e: CancellationException) {
            publish("Stopped. What was downloaded is kept; tap Get ready again to continue.", running = false)
            throw e
        } finally {
            // record what this trip's run downloaded, so "free up storage" can find it later (areas by their real size)
            withContext(NonCancellable) {
                val realAreas = runCatching { withContext(Dispatchers.Main) { maps.list() } }.getOrDefault(emptyList()).filter { it.complete }.associate { it.name to it.bytes }
                val anchor = inputs.hotel
                if (owned.isNotEmpty() || ownedSpeech.isNotEmpty() || ownedAreas.isNotEmpty()) PackageStore(app).record(
                    TripPackage(inputs.trip.id, inputs.trip.country, owned, ownedSpeech, ownedAreas.map { a -> a.copy(bytes = realAreas[a.name] ?: a.bytes) },
                        0L, anchor?.lat, anchor?.lon, System.currentTimeMillis()),
                )
            }
        }
        val good = GetReady.allGood(rows)
        val failed = rows.count { it.status == GetReady.Status.FAILED }
        GetReadyState.ui.value = GetReadyUi(inputs.trip.id, inputs.trip.name, rows.toList(), false,
            if (good) "Your trip is ready to use with no internet." else "$failed ${if (failed == 1) "item" else "items"} did not finish. Everything else is saved. Tap Try again.", System.currentTimeMillis())
        finishedNotification(app, good)
        return if (good) Result.success() else Result.failure()
    }

    private suspend fun setForegroundSafe(i: ForegroundInfo) { try { setForeground(i) } catch (e: Exception) { /* not allowed right now: the job still runs while the app is open */ } }

    private fun boxSwap(b: List<Double>) = if (b.size == 4) listOf(b[1], b[0], b[3], b[2]) else b      // [w,s,e,n] -> [s,w,n,e]

    /**
     * Real progress where the phone's downloader allows it: Google's translation downloader does not report bytes, so the growth of its files on disk is
     * watched. If no growth can be seen the row says "downloading, N of M" instead of a percent (the screen decides from [packsDone]).
     */
    private suspend fun downloadPack(app: Context, item: GetReady.Item, wifiOnly: Boolean, onProgress: (Long, Long) -> Unit) = coroutineScope {
        val before = LangProgress.bytes(app)
        val watcher = launch { while (true) { delay(1500); val (sb, st) = LangProgress.system(app); onProgress(maxOf(sb, (LangProgress.bytes(app) - before).coerceAtLeast(0L)), st) } }
        try { LangManager(app).download(item.code, !wifiOnly) } finally { watcher.cancel() }
        onProgress((LangProgress.bytes(app) - before).coerceAtLeast(0L), 0L)
    }

    companion object {
        const val CHANNEL = "getready_p"; const val DONE_CHANNEL = "getready_done_p"
        const val NOTE_ID = 4420; const val DONE_ID = 4421
        const val UNIQUE = "get_ready"
        private var lastNote = 0L

        private fun open(ctx: Context) = PendingIntent.getActivity(ctx, 0,
            Intent(ctx, MainActivity::class.java).setAction("com.travelmate.app.OPEN").putExtra("tm_group", "Trip").putExtra("tm_sub", "GetReady").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun info(ctx: Context, text: String, percent: Int): ForegroundInfo {
            PrivateNotif.ensureChannel(ctx, CHANNEL, "Getting a trip ready", NotificationManager.IMPORTANCE_LOW)
            val b = PrivateNotif.builder(ctx, CHANNEL, android.R.drawable.stat_sys_download, PrivateNotif.TEXT_GETREADY)
                .setContentTitle("Getting ready").setContentText(text).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open(ctx))
            if (percent >= 0) b.setProgress(100, percent, false) else b.setProgress(0, 0, true)
            val n = b.build()
            return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(NOTE_ID, n)
        }

        private fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        /** Updates the ongoing notification at most twice a second. Generic words only on the lock screen. */
        fun notify(ctx: Context, rows: List<GetReady.ItemState>) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastNote < 1000 || !canNotify(ctx)) return
            lastNote = now
            runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTE_ID, info(ctx, "${GetReady.percent(rows)}% done", GetReady.percent(rows)).notification) }
        }

        fun finishedNotification(ctx: Context, good: Boolean) {
            if (!canNotify(ctx)) return
            PrivateNotif.ensureChannel(ctx, DONE_CHANNEL, "Trip downloads finished", NotificationManager.IMPORTANCE_DEFAULT)
            runCatching {
                val n = PrivateNotif.builder(ctx, DONE_CHANNEL, android.R.drawable.stat_sys_download_done, PrivateNotif.TEXT_GETREADY_DONE)
                    .setContentTitle(if (good) "Ready for your trip" else "Downloads need a look")
                    .setContentText(if (good) "Everything is saved on this phone." else "Open Travel Buddy to continue.").setAutoCancel(true).setContentIntent(open(ctx)).build()
                ctx.getSystemService(NotificationManager::class.java).notify(DONE_ID, n)
            }
        }

        /** Starts (or continues) the download of the active trip's missing items. Wi-Fi only waits for Wi-Fi; otherwise any connection. */
        fun start(ctx: Context, tripId: String, speech: Set<String>, wifiOnly: Boolean) {
            val data = Data.Builder().putString("trip", tripId).putStringArray("speech", speech.toTypedArray()).putBoolean("wifi", wifiOnly).build()
            val req = OneTimeWorkRequestBuilder<GetReadyWorker>()
                .setInputData(data)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .addTag(UNIQUE).build()
            WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(UNIQUE, ExistingWorkPolicy.REPLACE, req)
        }

        fun cancel(ctx: Context) { WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork(UNIQUE) }
    }
}

/** Bytes of translation-pack files on disk (what Google's downloader has written so far), used to show real progress for a language pack. */
object LangProgress {
    /**
     * Real bytes of a language pack: Google's translation downloader uses the phone's download service, and an app may ask about its own downloads.
     * Returns (bytes so far, total bytes) of the running ones, (0, 0) when none can be seen.
     */
    fun system(ctx: Context): Pair<Long, Long> {
        var soFar = 0L; var total = 0L
        runCatching {
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
            val q = android.app.DownloadManager.Query().setFilterByStatus(android.app.DownloadManager.STATUS_RUNNING or android.app.DownloadManager.STATUS_PENDING or android.app.DownloadManager.STATUS_PAUSED)
            dm.query(q)?.use { c ->
                val a = c.getColumnIndex(android.app.DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR); val b = c.getColumnIndex(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                while (c.moveToNext()) { soFar += c.getLong(a).coerceAtLeast(0L); val t = c.getLong(b); if (t > 0) total += t }
            }
        }
        return soFar to total
    }

    fun bytes(ctx: Context): Long {
        var total = 0L
        val roots = listOfNotNull(ctx.filesDir, ctx.noBackupFilesDir, ctx.cacheDir, ctx.getExternalFilesDir(null))
        for (r in roots) runCatching {
            r.walkTopDown().filter { it.isFile }.forEach { f ->
                if (StorageLogic.classify(f.absolutePath) == StorageLogic.Bucket.TRANSLATION) total += f.length()
            }
        }
        return total
    }
}
