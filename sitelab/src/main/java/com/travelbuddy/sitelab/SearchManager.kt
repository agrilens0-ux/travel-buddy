package com.travelbuddy.sitelab

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job as CoJob
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Application-scoped owner of every running search. It owns the WebViews (through SiteReader), runs the work on its own coroutine
 * scope and publishes a StateFlow. Activities only observe it, so rotating, switching tabs or leaving the screen never touches a search.
 * Designed to move into the main app: no UI types in here.
 */
object SearchManager {
    private lateinit var app: Application
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(SurveyState())
    val state: StateFlow<SurveyState> = _state.asStateFlow()
    private var runJob: CoJob? = null
    private lateinit var reader: SiteReader

    /** The settings the screens edit; they live here so that they survive Activity recreation. */
    @Volatile var config = SurveyConfig()

    fun init(application: Application) { app = application; reader = SiteReader(application) }

    private val startGate = Mutex()
    private var lastStartMs = 0L
    private const val MIN_GAP_MS = 1500L
    private const val MAX_PER_HOUR = 3

    private fun log(msg: String) {
        Log.i(SiteReader.TAG, msg)
        val line = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()) + " " + msg
        _state.update { it.copy(log = (it.log + line).takeLast(80)) }
    }

    // ---- politeness: at most 3 requests per hour per site, remembered across app restarts ------------------------------
    private fun prefs() = app.getSharedPreferences("rate", Context.MODE_PRIVATE)
    private fun recentRequests(site: String, now: Long): List<Long> =
        (prefs().getString(site, "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < 3_600_000 }
    private fun noteRequest(site: String, now: Long) { prefs().edit().putString(site, (recentRequests(site, now) + now).joinToString(",")).apply() }

    fun start(cfg: SurveyConfig = config) {
        if (_state.value.running) return
        val jobs = Catalog.buildJobs(cfg)
        val text = "kinds=${cfg.kinds} set=${cfg.setName} cycles=${cfg.cycles} gap=${cfg.cycleGapMinutes}min workers=${cfg.concurrency} keepAlive=${cfg.keepAliveService} jobs/cycle=${jobs.size}"
        _state.value = SurveyState(running = true, configText = text, cycles = cfg.cycles, message = "Starting", startedAtMs = System.currentTimeMillis())
        if (cfg.keepAliveService) {
            val i = Intent(app, KeepAliveService::class.java)
            try { ContextCompat.startForegroundService(app, i) } catch (e: Throwable) { log("could not start foreground service: ${e.message}") }
        }
        runJob = scope.launch { runSurvey(cfg) }
    }

    /** Test helper: a long, harmless probe (see SiteReader.soak). Optionally under the foreground service. */
    fun startSoak(minutes: Int, keepAlive: Boolean) {
        if (_state.value.running) return
        _state.value = SurveyState(running = true, configText = "soak ${minutes} min keepAlive=$keepAlive", message = "Soak test running", startedAtMs = System.currentTimeMillis())
        if (keepAlive) try { ContextCompat.startForegroundService(app, Intent(app, KeepAliveService::class.java)) } catch (e: Throwable) { log("fgs failed: ${e.message}") }
        runJob = scope.launch {
            try { reader.soak(minutes * 60_000L) { log(it) }; finish("Soak done") } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { finish("Soak failed: $e") }
        }
    }

    fun cancel() { runJob?.cancel(); finish("Cancelled") }

    private fun finish(msg: String) {
        _state.update { it.copy(running = false, message = msg, finishedAtMs = System.currentTimeMillis()) }
        app.stopService(Intent(app, KeepAliveService::class.java))
        save()
    }

    private suspend fun runSurvey(cfg: SurveyConfig) {
        val blocked = java.util.Collections.synchronizedSet(HashSet<String>())
        try {
            for (cycle in 1..cfg.cycles) {
                val cycleStart = SystemClock.elapsedRealtime()
                _state.update { it.copy(cycle = cycle, message = "Cycle $cycle of ${cfg.cycles} running") }
                log("cycle $cycle start")
                runCycle(cfg, cycle, blocked)
                if (cycle < cfg.cycles) {
                    val wait = cfg.cycleGapMinutes * 60_000L - (SystemClock.elapsedRealtime() - cycleStart)
                    if (wait > 0) {
                        val until = System.currentTimeMillis() + wait
                        log("cycle $cycle done, next cycle in ${wait / 60000} min")
                        while (System.currentTimeMillis() < until) {
                            _state.update { it.copy(message = "Waiting ${(until - System.currentTimeMillis()) / 60000 + 1} min for cycle ${cycle + 1} (spacing the runs out)", heartbeat = System.currentTimeMillis()) }
                            delay(15_000)
                        }
                    }
                }
            }
            finish("Done")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Throwable) { log("survey failed: $e"); finish("Failed: ${e.message}") }
    }

    private suspend fun runCycle(cfg: SurveyConfig, cycle: Int, blocked: MutableSet<String>) {
        val jobs = Catalog.buildJobs(cfg)
        val rows = jobs.map { RunResult(it.site.name, it.site.kind, it.target.label, cycle, it.pass) }
        _state.update { it.copy(rows = it.rows + rows) }
        val queue = Channel<Int>(Channel.UNLIMITED)
        jobs.indices.forEach { queue.trySend(it) }
        queue.close()
        val workers = (1..cfg.concurrency.coerceIn(1, 3)).map { w ->
            scope.launch {
                for (idx in queue) {
                    val job = jobs[idx]; val res = rows[idx]
                    runOne(job, res, blocked)
                }
            }
        }
        workers.forEach { it.join() }
    }

    private suspend fun runOne(job: Job, res: RunResult, blocked: MutableSet<String>) {
        val site = job.site.name
        if (site in blocked) { res.state = PageState.SKIPPED; res.note = "left alone after an earlier block in this survey"; push(); return }
        // polite gate: >= 1.5 s between any two site starts, and at most 3 requests per hour for one site
        startGate.withLock {
            val now = System.currentTimeMillis()
            if (recentRequests(site, now).size >= MAX_PER_HOUR) { res.state = PageState.SKIPPED; res.note = "rate limit: 3 requests/hour for this site"; push(); return }
            val wait = lastStartMs + MIN_GAP_MS - SystemClock.elapsedRealtime()
            if (wait > 0) delay(wait)
            lastStartMs = SystemClock.elapsedRealtime()
            noteRequest(site, now)
        }
        val (url, note) = Catalog.urlFor(job)
        res.note = note
        res.state = PageState.RUNNING
        push()
        reader.read(job, url, res) { _state.update { it.copy(heartbeat = System.currentTimeMillis()) } }
        if (res.state == PageState.BLOCKED) { blocked += site; log("$site BLOCKED: no retry, left alone for the rest of the survey") }
        push(); save()
    }

    private fun push() = _state.update { it.copy(rows = it.rows.toList(), blockedSites = HashSet(it.blockedSites), heartbeat = System.currentTimeMillis()) }

    // ---- export -----------------------------------------------------------------------------------------------------
    private fun filesDir() = File(app.filesDir, "results").apply { mkdirs() }

    fun toJson(): JSONObject {
        val s = _state.value
        val dev = JSONObject().put("model", Build.MODEL).put("sdk", Build.VERSION.SDK_INT)
            .put("webview", try { android.webkit.WebView.getCurrentWebViewPackage()?.versionName } catch (_: Throwable) { null })
            .put("userAgent", SiteReader.desktopUserAgent())
        val arr = JSONArray()
        for (r in s.rows) arr.put(JSONObject()
            .put("site", r.site).put("kind", r.kind.name).put("target", r.target).put("cycle", r.cycle).put("pass", r.pass)
            .put("state", r.state.name).put("seconds", Math.round(r.seconds * 10) / 10.0).put("prices", r.prices)
            .put("minPrice", r.minPrice).put("currency", r.currency).put("waitMatched", r.waitMatched).put("note", r.note)
            .put("url", r.url).put("finalUrl", r.finalUrl).put("title", r.title).put("http", r.httpStatus).put("textLength", r.textLength)
            .put("rxBytes", r.rxBytes).put("requests", r.requests).put("blockedRequests", r.blockedRequests)
            .put("maxPollGapMs", r.maxPollGapMs).put("visibility", r.visibility).put("startedAt", r.startedAtMs)
            .put("firstPricesSec", Math.round(r.firstPricesSec * 10) / 10.0)
            .put("textHead", r.textHead).put("sampleRows", JSONArray(r.sampleRows)).put("fullText", r.fullText))
        return JSONObject().put("app", "TravelBuddy SiteLab 0.1").put("device", dev).put("config", s.configText)
            .put("startedAt", s.startedAtMs).put("finishedAt", s.finishedAtMs).put("blockedSites", JSONArray(s.blockedSites.toList())).put("runs", arr)
    }

    fun toText(): String {
        val s = _state.value
        val sb = StringBuilder("Site Lab results\n${s.configText}\n${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(s.startedAtMs))} on ${Build.MODEL}, Android ${Build.VERSION.SDK_INT}\n\n")
        sb.append(String.format(Locale.US, "%-20s %-12s %-6s %5s %4s %9s %7s  %s\n", "site", "route", "state", "sec", "n", "min", "MB", "note"))
        for (r in s.rows) sb.append(String.format(Locale.US, "%-20s %-12s %-6s %5.1f %4d %9s %7s  %s\n", r.site.take(20), r.target.take(12), r.state.short, r.seconds, r.prices,
            if (r.prices > 0) "${r.currency} ${r.minPrice}" else "-", if (r.rxBytes >= 0) "%.2f".format(r.rxBytes / 1e6) else "?", r.note.take(70)))
        return sb.toString()
    }

    fun save(): Pair<File, File> {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(_state.value.startedAtMs.takeIf { it > 0 } ?: System.currentTimeMillis()))
        val j = File(filesDir(), "sitelab-$stamp.json"); val t = File(filesDir(), "sitelab-$stamp.txt")
        try { j.writeText(toJson().toString(1)); t.writeText(toText()) } catch (e: Throwable) { Log.w(SiteReader.TAG, "save failed", e) }
        return j to t
    }
}
