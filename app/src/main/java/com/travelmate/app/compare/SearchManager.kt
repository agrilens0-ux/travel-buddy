package com.travelmate.app.compare

import android.app.Application
import android.content.Context
import android.net.TrafficStats
import android.os.Process
import android.util.Log
import com.travelmate.app.compare.parsers.Guards
import com.travelmate.app.data.PrefsKeyValue
import com.travelmate.app.logic.compare.CompareData
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareLinks
import com.travelmate.app.logic.compare.CompareQuery
import com.travelmate.app.ui.Net
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate

/**
 * Owner of the live price search for the whole app process. It lives in the Application context (created the first time it is needed), owns the
 * WebViews through [SiteReader], runs on its own coroutine scope and publishes a StateFlow. Screens only observe it, so turning the phone,
 * changing tabs or leaving the page never touches a search; only the user's Cancel does. Results stay for 30 minutes and are saved after every
 * site. No UI types in here.
 */
object SearchManager {
    private const val TAG = "CompareLive"
    /** Time for the light sites. Heavy or best-effort sites ([LiveSource.late]) run after them and get [LATE_EXTRA_MS] more. */
    const val SEARCH_BUDGET_MS = 60_000L
    const val LATE_EXTRA_MS = 30_000L
    private const val PARALLEL = 2          // 3 at once was tried on the emulator (2026-12-03): Booking.com Flights came back empty 2 of 2 times, so it stays 2

    private lateinit var app: Application
    private var scope: CoroutineScope? = null
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()
    private var runJob: Job? = null
    private val memory = LinkedHashMap<String, LiveState>()
    private var loaded = false
    private var previous: LiveState? = null

    private val reader by lazy { SiteReader(app) }
    private val startGate = StartGate()
    lateinit var polite: Politeness; private set
    lateinit var settings: LiveSettings; private set

    /** Creates the manager the first time (from any context). Cheap: nothing is started and no WebView is made. */
    fun ensure(ctx: Context): SearchManager {
        if (!loaded) synchronized(this) {
            if (!loaded) {
                app = ctx.applicationContext as Application
                polite = Politeness(PrefsKeyValue(app, Politeness.PREFS))
                settings = LiveSettings(app)
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                loaded = true
                lastFile().takeIf { it.isFile }?.let { f -> LiveCache.fromJson(runCatching { f.readText() }.getOrNull())?.let { _state.value = it; memory[it.key] = it } }
            }
        }
        return this
    }

    private const val DIR = "compare_live"
    private const val LAST = "last.json"
    private fun dir(): File = File(app.filesDir, DIR).also { it.mkdirs() }
    private fun lastFile(): File = File(dir(), LAST)
    private fun file() = lastFile()

    sealed interface Start {
        object Started : Start
        object Cached : Start
        data class Refused(val reason: String) : Start
    }

    /** Why a search cannot start now (null = it may). Pure rules first, then the connection. */
    fun refusal(ctx: Context, q: CompareQuery, decoy: Boolean, today: LocalDate = LocalDate.now()): String? {
        ensure(ctx)
        if (decoy) return "Not available here."
        if (UnlockStore.sessionOpen) return "Finish unlocking the site first (tap Done or Cancel)."
        if (!settings.consented()) return "Please read and accept the first-use note."
        CompareLinks.validate(q, today).firstOrNull()?.let { return it.message }
        if (_state.value.running) return "A search is already running."
        if (!Net.online(app)) return "No internet connection. Connect to Wi-Fi or mobile data and try again."
        if (!settings.mobileDataAllowed() && !Net.unmetered(app)) return "Wi-Fi only is on and this phone is not on Wi-Fi. Connect to Wi-Fi, or allow mobile data below."
        return null
    }

    /** The sources that will run for [q] (switched on and allowed for this search), and those skipped with a reason. */
    fun plan(q: CompareQuery): Pair<List<LiveSource>, List<Pair<LiveSource, String>>> {
        val on = LiveSources.of(q.kind).filter { settings.enabled(it) }
        val run = ArrayList<LiveSource>(); val skip = ArrayList<Pair<LiveSource, String>>()
        for (s in on) { val k = LiveSources.skip(s, q); if (k == null) run += s else skip += s to k.reason }
        return run to skip
    }

    /** Starts a search for [q] from the screen (so the app is visible: a foreground service may be started). [force] ignores the 30 minute results. */
    fun start(ctx: Context, q: CompareQuery, decoy: Boolean, force: Boolean = false, cities: CompareData? = null): Start {
        ensure(ctx)
        if (decoy) return Start.Refused("Not available here.")
        val (run, skip) = plan(q)
        val key = LiveSources.cacheKey(q, run.map { it.id })
        if (!force) {
            val saved = memory[key] ?: _state.value.takeIf { it.key == key }
            if (LiveCache.fresh(saved, key, System.currentTimeMillis()) && !_state.value.running) { _state.value = saved!!.copy(fromCache = true); return Start.Cached }
        }
        refusal(ctx, q, false)?.let { return Start.Refused(it) }
        if (run.isEmpty()) return Start.Refused("Every source for this search is switched off or does not apply. Open Sources to switch some on.")
        val now = System.currentTimeMillis()
        val sites = (run.map { SiteState(it.id, it.name, it.linkName, SiteStatus.QUEUED) } + skip.map { (s, why) -> SiteState(s.id, s.name, s.linkName, SiteStatus.SKIPPED, note = why) })
            .sortedBy { LiveSources.ALL.indexOf(LiveSources.byId(it.id)) }
        previous = (memory[key] ?: _state.value.takeIf { it.key == key })?.takeIf { it.hasResults }
        _state.value = LiveState(Phase.RUNNING, q, key, sites, message = "Reading prices from ${run.size} sites", startedAtMs = now)
        KeepAliveService.start(app)
        val fromTerms = terms(q.from, cities); val toTerms = terms(q.to, cities)
        runJob = scope!!.launch { runSearch(q, run, fromTerms, toTerms) }
        return Start.Started
    }

    private fun terms(code: String, data: CompareData?): List<String> = listOf(code) + (data?.airport(code)?.let { listOf(it.city.substringBefore('(').trim(), it.city.substringBefore(',').trim()) } ?: emptyList())

    /** The user pressed Cancel: stops every site; what was already read stays. */
    fun cancel() {
        if (!_state.value.running) return
        runJob?.cancel()
        finish(cancelled = true)
        // cancelled before anything new was read: the earlier results of the same search are still the best there is, so they come back
        val p = previous
        if (p != null && !_state.value.hasResults) { _state.value = p.copy(fromCache = true); save() }
    }

    private fun setSite(id: String, f: (SiteState) -> SiteState) = _state.update { s -> s.copy(sites = s.sites.map { if (it.id == id) f(it) else it }) }

    private suspend fun runSearch(q: CompareQuery, run: List<LiveSource>, fromTerms: List<String>, toTerms: List<String>) {
        val rx0 = TrafficStats.getUidRxBytes(Process.myUid())
        try {
            val queue = Channel<LiveSource>(Channel.UNLIMITED)
            run.sortedBy { it.late }.forEach { queue.trySend(it) }          // light sites first (stable sort keeps the list order), heavy ones last
            queue.close()
            kotlinx.coroutines.coroutineScope {
                // the workers are children of this job: the user's Cancel (which cancels the job) stops every site and destroys every WebView
                val workers = (1..PARALLEL).map { launch { for (src in queue) runOne(src, q, fromTerms, toTerms) } }
                val done = withTimeoutOrNull(SEARCH_BUDGET_MS + if (run.any { it.late }) LATE_EXTRA_MS else 0L) { workers.joinAll(); true }
                if (done == null) {
                    workers.forEach { it.cancel() }
                    _state.update { s -> s.copy(sites = s.sites.map { if (it.status == SiteStatus.RUNNING) it.copy(status = SiteStatus.STOPPED, note = "took longer than the time limit") else if (it.status == SiteStatus.QUEUED) it.copy(status = SiteStatus.STOPPED, note = "no time left") else it }) }
                }
            }
        } catch (e: CancellationException) { throw e
        } catch (e: Throwable) { Log.w(TAG, "search failed", e) }
        val rx1 = TrafficStats.getUidRxBytes(Process.myUid())
        if (rx0 >= 0 && rx1 >= 0) _state.update { it.copy(megabytes = (rx1 - rx0) / 1_000_000.0) }
        finish(cancelled = false)
    }

    private suspend fun runOne(src: LiveSource, q: CompareQuery, fromTerms: List<String>, toTerms: List<String>) {
        // politeness: a site left alone after a block, or already asked 3 times this hour, is not asked again
        when (val g = polite.gate(src.name)) {
            is Politeness.Gate.Blocked -> { setSite(src.id) { it.copy(status = SiteStatus.PAUSED, note = "blocked earlier: left alone for ${polite.minutesUntilOpen(src.name)} min. Open the link instead.") }; carryOver(src); progress(); return }
            is Politeness.Gate.RateLimited -> { setSite(src.id) { it.copy(status = SiteStatus.PAUSED, note = "cooling down for about ${polite.minutesUntilOpen(src.name)} min (3 searches an hour per site)") }; carryOver(src); progress(); return }
            Politeness.Gate.Open -> {}
        }
        val wait = startGate.reserve(System.currentTimeMillis())
        if (wait > 0) delay(wait)
        polite.noteRequest(src.name)
        setSite(src.id) { it.copy(status = SiteStatus.RUNNING, note = "") }
        val url = LiveSources.url(src, q)
        var attempt = 0
        while (true) {
            attempt++
            val out = reader.read(url, src, LiveSources.nights(q))
            val res = evaluate(src, q, out, fromTerms, toTerms)
            val emptyPage = res.status == SiteStatus.EMPTY && res.verdict in setOf(Guards.Verdict.BLANK, Guards.Verdict.TOO_FEW, Guards.Verdict.FORMAT_CHANGED)
            if (emptyPage && src.retryOnEmpty && attempt == 1 && polite.gate(src.name) is Politeness.Gate.Open) {
                setSite(src.id) { it.copy(note = "empty page, trying once more") }
                delay(3_000); polite.noteRequest(src.name); continue            // the ONE retry allowed (Booking.com gives an empty page about 1 time in 3)
            }
            apply(src, res, out.seconds)
            break
        }
    }

    /** A paused site is not asked again, but what it gave in the earlier search of the same trip (under 30 minutes ago) stays in the list. */
    private fun carryOver(src: LiveSource) {
        val p = previous ?: return
        if (System.currentTimeMillis() - p.readAtMs > LiveCache.MAX_AGE_MS) return
        val f = p.rawFlights[src.name]; val h = p.rawHotels[src.name]
        if (f == null && h == null) return
        _state.update { s ->
            s.copy(rawFlights = if (f != null) s.rawFlights + (src.name to f) else s.rawFlights, rawHotels = if (h != null) s.rawHotels + (src.name to h) else s.rawHotels,
                readAtMs = maxOf(s.readAtMs, p.readAtMs), sites = s.sites.map { if (it.id == src.id) it.copy(note = it.note + ". Its prices from the earlier search are still listed.") else it }).remerged()
        }
    }

    private class Result(val status: SiteStatus, val note: String, val verdict: Guards.Verdict, val flights: List<com.travelmate.app.compare.parsers.FlightRow> = emptyList(), val hotels: List<com.travelmate.app.compare.parsers.HotelRow> = emptyList())

    private fun evaluate(src: LiveSource, q: CompareQuery, out: SiteReader.Outcome, fromTerms: List<String>, toTerms: List<String>): Result {
        val text = out.snapshots.maxByOrNull { it.length } ?: ""
        // debug builds keep the page text of every read (to record a fixture when a parser breaks); release builds never write it
        if (com.travelmate.app.BuildConfig.DEBUG) runCatching { File(dir(), "debug_${src.id}.txt").writeText(text) }
        if (out.end == SiteReader.End.NO_LOAD) {
            val net = if (!Net.online(app)) "no internet connection" else "the page did not load" + (out.note.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
            return Result(SiteStatus.FAILED, net, Guards.Verdict.BLANK)
        }
        if (out.end == SiteReader.End.BLOCKED) return Result(SiteStatus.BLOCKED, "the site refused (${out.note.ifBlank { "robot check" }}). Open the link instead.", Guards.Verdict.BLOCKED)
        return if (src.kind == CompareKind.FLIGHTS) {
            val c = LiveSources.readFlights(src, out.snapshots, fromTerms, toTerms)
            when (c.verdict) {
                Guards.Verdict.OK -> Result(SiteStatus.OK, c.note, c.verdict, flights = c.rows)
                Guards.Verdict.BLOCKED -> Result(SiteStatus.BLOCKED, "the site refused (robot check). Open the link instead.", c.verdict)
                else -> Result(SiteStatus.EMPTY, c.note + (hiddenNote(src)), c.verdict)
            }
        } else {
            val c = LiveSources.readHotels(src, out.snapshots, listOfNotNull(q.destination, q.destinationFull.substringBefore(',').takeIf { it.isNotBlank() }).distinct(), LiveSources.nights(q))
            when (c.verdict) {
                Guards.Verdict.OK -> Result(SiteStatus.OK, c.note, c.verdict, hotels = c.rows)
                Guards.Verdict.BLOCKED -> Result(SiteStatus.BLOCKED, "the site refused (robot check). Open the link instead.", c.verdict)
                else -> Result(SiteStatus.EMPTY, c.note, c.verdict)
            }
        }.also { if (text.isEmpty()) Log.i(TAG, "empty text for ${src.name}") }
    }

    private fun hiddenNote(src: LiveSource): String = if (src.id == "sk" && (com.travelmate.app.compare.parsers.FlightParsers.hiddenCityLeftOut.get() ?: 0) > 0) " (only hidden-city tickets: left out)" else ""

    private fun apply(src: LiveSource, r: Result, seconds: Double) {
        if (r.status == SiteStatus.BLOCKED) { polite.noteBlocked(src.name); UnlockStore.get(app).markRefused(src.id) }          // no retry, left alone for 30 minutes; an unlocked site now says "Unlock again"
        _state.update { s ->
            var n = s.copy(sites = s.sites.map { if (it.id == src.id) it.copy(status = r.status, rows = r.flights.size + r.hotels.size, note = r.note, seconds = seconds) else it })
            if (r.status == SiteStatus.OK) {
                n = n.copy(rawFlights = if (r.flights.isNotEmpty()) n.rawFlights + (src.name to r.flights) else n.rawFlights,
                    rawHotels = if (r.hotels.isNotEmpty()) n.rawHotels + (src.name to r.hotels) else n.rawHotels, readAtMs = System.currentTimeMillis()).remerged()
            }
            n
        }
        progress(); save()
    }

    private fun progress() {
        val s = _state.value
        KeepAliveService.update(app, s.finishedCount, s.total)
    }

    private fun finish(cancelled: Boolean) {
        _state.update { s ->
            s.copy(phase = Phase.DONE, cancelled = cancelled, finishedAtMs = System.currentTimeMillis(), message = if (cancelled) "Cancelled. What was read before is kept." else "Done",
                sites = s.sites.map { if (cancelled && !it.status.finished) it.copy(status = SiteStatus.STOPPED, note = "cancelled") else it })
        }
        reader.endSearch()          // nothing of any site stays in the shared cookie jar
        val s = _state.value
        if (s.key.isNotEmpty() && s.hasResults) { memory[s.key] = s; while (memory.size > 6) memory.remove(memory.keys.first()) }
        save()
        KeepAliveService.stop(app)
        if (!cancelled && !AppVisibility.visible && settings.notifyWhenDone()) KeepAliveService.notifyDone(app)
    }

    private fun save() {
        val s = _state.value
        if (s.key.isEmpty()) return
        runCatching { file().writeText(LiveCache.toJson(s)) }.onFailure { Log.w(TAG, "save failed", it) }
    }

    /**
     * A person just unlocked [siteId] in the visible browser: the site is switched on, its block pause is lifted (3 requests per hour still apply)
     * and ONLY that site is read again for the search on screen (the other rows stay as they are). Does nothing to a search that is running.
     */
    fun afterUnlock(ctx: Context, siteId: String, cities: CompareData? = null) {
        ensure(ctx)
        val src = LiveSources.byId(siteId) ?: return
        settings.setEnabled(src, true)
        polite.liftBlock(src.name)
        val cur = _state.value
        val q = cur.query ?: return
        if (cur.running || src.kind != q.kind || LiveSources.skip(src, q) != null || refusal(ctx, q, false) != null) return
        previous = null
        _state.update { s ->
            val row = SiteState(src.id, src.name, src.linkName, SiteStatus.QUEUED)
            val sites = (if (s.sites.any { it.id == src.id }) s.sites.map { if (it.id == src.id) row else it } else s.sites + row).sortedBy { LiveSources.ALL.indexOf(LiveSources.byId(it.id)) }
            s.copy(phase = Phase.RUNNING, cancelled = false, sites = sites, key = LiveSources.cacheKey(q, plan(q).first.map { it.id }), message = "Reading ${src.name}", startedAtMs = System.currentTimeMillis(), fromCache = false)
        }
        KeepAliveService.start(app)
        val fromTerms = terms(q.from, cities); val toTerms = terms(q.to, cities)
        runJob = scope!!.launch {
            try { runOne(src, q, fromTerms, toTerms) } catch (e: CancellationException) { throw e } catch (e: Throwable) { Log.w(TAG, "unlock read failed", e) }
            finish(cancelled = false)
        }
    }

    /** Test and diagnostics helper: forget the saved results (the file). */
    fun forgetResults(ctx: Context) {
        ensure(ctx)
        runCatching { lastFile().delete() }
        memory.clear()
        if (!_state.value.running) _state.value = LiveState()
    }
}
