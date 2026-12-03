import UIKit
import Observation
import TravelMateCore

/// Owner of the live price search for the whole app run (the iPhone twin of Android's SearchManager). It is a singleton, owns the hidden web views through
/// `SiteReader`, runs on its own tasks and publishes `state`. Screens only observe it, so changing tabs or leaving the page never touches a search; only the
/// person's Cancel does. Results stay for 30 minutes and are saved after every site.
///
/// What iOS allows: iOS suspends a web view when the app is not in front. The search keeps going while the app is on screen; when the person leaves the
/// app, a short `beginBackgroundTask` grace (about 30 seconds, decided by iOS) lets a running site finish, then iOS pauses the app. The search resumes
/// when the person comes back (the sites still waiting then run, and a site that ran out of time says so). There is no Android-style foreground service.
@MainActor @Observable
final class SearchManager {
    static let shared = SearchManager()
    /// Time for the light sites. Heavy or best-effort sites run after them and get `lateExtraMs` more.
    static let budgetMs: Int64 = 90_000, lateExtraMs: Int64 = 30_000
    private static let parallel = 2          // 3 at once gave empty Booking.com Flights pages on the Android emulator, so it stays 2

    private(set) var state = LiveState()
    /// The visible unlock browser is open: no search starts meanwhile.
    var unlockSessionOpen = false

    private(set) var compare: CompareStores?
    private var runTask: Task<Void, Never>?
    private var memory: [(key: String, state: LiveState)] = []
    private var previous: LiveState?
    private var pending: [LiveSource] = []
    private let startGate = StartGate()
    private var background: UIBackgroundTaskIdentifier = .invalid
    private var loadedFrom: CompareStores?

    private init() {}

    enum Start: Equatable { case started, cached, refused(String) }

    /// Connects the manager to the stores of the side that is open. The decoy never searches; a switch of side drops what was on screen.
    func attach(_ c: CompareStores) {
        if compare === c { return }
        if state.running { cancelSilently() }
        compare = c; memory = []; previous = nil; state = LiveState()
        if !c.decoy, let f = c.resultsFile, let t = try? String(contentsOf: f, encoding: .utf8), let s = LiveCache.fromJson(t) { state = s; memory.append((s.key, s)) }
    }

    /// The app locked or the data was erased: stop and forget what is on screen (the saved file is inside the private folder).
    func detach() { if state.running { cancelSilently() }; compare = nil; memory = []; previous = nil; state = LiveState() }

    private func cancelSilently() { runTask?.cancel(); runTask = nil; endBackground() }

    /// The sources that will run for `q` (switched on and allowed for this search), and those skipped with a reason.
    func plan(_ q: CompareQuery) -> (run: [LiveSource], skip: [(LiveSource, String)]) {
        guard let c = compare else { return ([], []) }
        var run: [LiveSource] = [], skip: [(LiveSource, String)] = []
        for s in LiveSources.of(q.kind) where c.settings.enabled(s) { if let k = LiveSources.skip(s, q) { skip.append((s, k.reason)) } else { run.append(s) } }
        return (run, skip)
    }

    /// Why a search cannot start now (nil = it may). Pure rules first, then the connection.
    func refusal(_ q: CompareQuery, today: Int64 = CDate.today()) -> String? {
        guard let c = compare, !c.decoy else { return "Not available here." }
        if unlockSessionOpen { return "Finish unlocking the site first (tap Done or Cancel)." }
        if !c.settings.consented() { return "Please read and accept the first-use note." }
        if let p = CompareLinks.validate(q, today: today).first { return p.message }
        if state.running { return "A search is already running." }
        if !Net.shared.online { return "No internet connection. Connect to Wi-Fi or mobile data and try again." }
        if !c.settings.mobileDataAllowed() && !Net.shared.unmetered { return "Wi-Fi only is on and this phone is not on Wi-Fi. Connect to Wi-Fi, or allow mobile data below." }
        return nil
    }

    /// Starts a search for `q` from the screen. `force` ignores the 30 minute results.
    @discardableResult
    func start(_ q: CompareQuery, force: Bool = false) -> Start {
        guard let c = compare, !c.decoy else { return .refused("Not available here.") }
        let (run, skip) = plan(q)
        let key = LiveSources.cacheKey(q, run.map { $0.id })
        if !force {
            let saved = memory.first { $0.key == key }?.state ?? (state.key == key ? state : nil)
            if LiveCache.fresh(saved, key: key, now: nowMs()) && !state.running, var s = saved { s.fromCache = true; state = s; return .cached }
        }
        if let why = refusal(q) { return .refused(why) }
        if run.isEmpty { return .refused("Every source for this search is switched off or does not apply. Open Sources to switch some on.") }
        let sites = (run.map { SiteState(id: $0.id, name: $0.name, linkName: $0.linkName, status: .queued) } + skip.map { SiteState(id: $0.0.id, name: $0.0.name, linkName: $0.0.linkName, status: .skipped, note: $0.1) })
            .sorted { LiveSources.indexOf($0.id) < LiveSources.indexOf($1.id) }
        previous = (memory.first { $0.key == key }?.state ?? (state.key == key ? state : nil)).flatMap { $0.hasResults ? $0 : nil }
        var s = LiveState(); s.phase = .running; s.query = q; s.key = key; s.sites = sites; s.message = "Reading prices from \(run.count) sites"; s.startedAtMs = nowMs()
        state = s
        beginBackground()
        let data = CompareStores.data()
        let from = LiveSources.terms(q.from, data: data), to = LiveSources.terms(q.to, data: data)
        runTask = Task { await runSearch(q, run, from, to) }
        return .started
    }

    /// The person pressed Cancel: stops every site; what was already read stays.
    func cancel() {
        guard state.running else { return }
        runTask?.cancel(); runTask = nil
        finish(cancelled: true)
        // cancelled before anything new was read: the earlier results of the same search are still the best there is, so they come back
        if let p = previous, !state.hasResults { var s = p; s.fromCache = true; state = s; save() }
    }

    private func setSite(_ id: String, _ f: (inout SiteState) -> Void) {
        var s = state
        if let i = s.sites.firstIndex(where: { $0.id == id }) { f(&s.sites[i]) }
        state = s
    }

    private func nextSource() -> LiveSource? { pending.isEmpty ? nil : pending.removeFirst() }

    private func runSearch(_ q: CompareQuery, _ run: [LiveSource], _ from: [String], _ to: [String]) async {
        pending = run.enumerated().sorted { ($0.element.late ? 1 : 0, $0.offset) < ($1.element.late ? 1 : 0, $1.offset) }.map { $0.element }          // light sites first, heavy ones last
        let budget = Self.budgetMs + (run.contains { $0.late } ? Self.lateExtraMs : 0)
        var timedOut = false
        await withTaskGroup(of: Bool.self) { g in
            for _ in 0..<Self.parallel { g.addTask { @MainActor in while let src = self.nextSource(), !Task.isCancelled { await self.runOne(src, q, from, to) }; return false } }
            g.addTask { @MainActor in try? await Task.sleep(nanoseconds: UInt64(budget) * 1_000_000); return !Task.isCancelled }
            var workers = 0
            for await timer in g {
                if timer { timedOut = true; g.cancelAll() } else { workers += 1; if workers == Self.parallel { g.cancelAll() } }
            }
        }
        if Task.isCancelled { return }
        if timedOut {
            var s = state
            for i in s.sites.indices {
                if s.sites[i].status == .running { s.sites[i].status = .stopped; s.sites[i].note = "took longer than the time limit" }
                else if s.sites[i].status == .queued { s.sites[i].status = .stopped; s.sites[i].note = "no time left" }
            }
            state = s
        }
        finish(cancelled: false)
    }

    private func runOne(_ src: LiveSource, _ q: CompareQuery, _ from: [String], _ to: [String]) async {
        guard let c = compare else { return }
        // politeness: a site left alone after a block, or already asked 3 times this hour, is not asked again
        switch c.polite.gate(src.name) {
        case .blocked: setSite(src.id) { $0.status = .paused; $0.note = "blocked earlier: left alone for \(c.polite.minutesUntilOpen(src.name)) min. Open the link instead." }; carryOver(src); save(); return
        case .rateLimited: setSite(src.id) { $0.status = .paused; $0.note = "cooling down for about \(c.polite.minutesUntilOpen(src.name)) min (3 searches an hour per site)" }; carryOver(src); save(); return
        case .open: break
        }
        let wait = startGate.reserve(nowMs())
        if wait > 0 { try? await Task.sleep(nanoseconds: UInt64(wait) * 1_000_000) }
        if Task.isCancelled { return }
        c.polite.noteRequest(src.name)
        setSite(src.id) { $0.status = .running; $0.note = "" }
        let url = LiveSources.url(src, q)
        var attempt = 0
        while true {
            attempt += 1
            let out = await SiteReader().read(url: url, src: src, nights: LiveSources.nights(q), unlock: c.unlock)
            if Task.isCancelled { return }
            let res = evaluate(src, q, out, from, to)
            let emptyPage = res.status == .empty && [.blank, .tooFew, .formatChanged].contains(res.verdict)
            if emptyPage && src.retryOnEmpty && attempt == 1, case .open = c.polite.gate(src.name) {
                setSite(src.id) { $0.note = "empty page, trying once more" }
                try? await Task.sleep(nanoseconds: 3_000_000_000)
                if Task.isCancelled { return }
                c.polite.noteRequest(src.name); continue            // the ONE retry allowed (Booking.com gives an empty page about 1 time in 3)
            }
            apply(src, res, out.seconds)
            break
        }
    }

    /// A paused site is not asked again, but what it gave in the earlier search of the same trip (under 30 minutes ago) stays in the list.
    private func carryOver(_ src: LiveSource) {
        guard let p = previous, nowMs() - p.readAtMs <= LiveCache.maxAgeMs else { return }
        let f = p.rawFlights[src.name], h = p.rawHotels[src.name]
        if f == nil && h == nil { return }
        var s = state
        if let f { s.rawFlights[src.name] = f }; if let h { s.rawHotels[src.name] = h }
        s.readAtMs = max(s.readAtMs, p.readAtMs)
        if let i = s.sites.firstIndex(where: { $0.id == src.id }) { s.sites[i].note += ". Its prices from the earlier search are still listed." }
        state = s.remerged()
    }

    private struct Result { var status: SiteStatus; var note: String; var verdict: Guards.Verdict; var flights: [FlightRow] = []; var hotels: [HotelRow] = [] }

    private func evaluate(_ src: LiveSource, _ q: CompareQuery, _ out: SiteReader.Outcome, _ from: [String], _ to: [String]) -> Result {
        if out.end == .noLoad {
            let net = !Net.shared.online ? "no internet connection" : "the page did not load" + (out.note.isEmpty ? "" : " (\(out.note))")
            return Result(status: .failed, note: net, verdict: .blank)
        }
        if out.end == .blocked { return Result(status: .blocked, note: "the site refused (\(out.note.isEmpty ? "robot check" : out.note)). Open the link instead.", verdict: .blocked) }
        if q.kind == .flights {
            let c = LiveSources.readFlights(src, out.snapshots, fromTerms: from, toTerms: to)
            switch c.verdict {
            case .ok: return Result(status: .ok, note: c.note, verdict: c.verdict, flights: c.rows)
            case .blocked: return Result(status: .blocked, note: "the site refused (robot check). Open the link instead.", verdict: c.verdict)
            default: return Result(status: .empty, note: c.note + hiddenNote(src), verdict: c.verdict)
            }
        }
        let terms = [q.destination, String(q.destinationFull.split(separator: ",").first ?? "")].filter { !$0.trimmed.isEmpty }
        var uniq: [String] = []; for t in terms where !uniq.contains(t) { uniq.append(t) }
        let c = LiveSources.readHotels(src, out.snapshots, destTerms: uniq, nights: LiveSources.nights(q))
        switch c.verdict {
        case .ok: return Result(status: .ok, note: c.note, verdict: c.verdict, hotels: c.rows)
        case .blocked: return Result(status: .blocked, note: "the site refused (robot check). Open the link instead.", verdict: c.verdict)
        default: return Result(status: .empty, note: c.note, verdict: c.verdict)
        }
    }

    private func hiddenNote(_ src: LiveSource) -> String { src.id == "sk" && FlightParsers.hiddenCityLeftOut > 0 ? " (only hidden-city tickets: left out)" : "" }

    private func apply(_ src: LiveSource, _ r: Result, _ seconds: Double) {
        if r.status == .blocked { compare?.polite.noteBlocked(src.name); compare?.unlock.markRefused(src.id) }          // no retry, left alone for 30 minutes; an unlocked site now says "Unlock again"
        var s = state
        if let i = s.sites.firstIndex(where: { $0.id == src.id }) { s.sites[i].status = r.status; s.sites[i].rows = r.flights.count + r.hotels.count; s.sites[i].note = r.note; s.sites[i].seconds = seconds }
        if r.status == .ok {
            if !r.flights.isEmpty { s.rawFlights[src.name] = r.flights }
            if !r.hotels.isEmpty { s.rawHotels[src.name] = r.hotels }
            s.readAtMs = nowMs(); s = s.remerged()
        }
        state = s
        save()
    }

    private func finish(cancelled: Bool) {
        var s = state
        s.phase = .done; s.cancelled = cancelled; s.finishedAtMs = nowMs(); s.message = cancelled ? "Cancelled. What was read before is kept." : "Done"
        for i in s.sites.indices where cancelled && !s.sites[i].status.finished { s.sites[i].status = .stopped; s.sites[i].note = "cancelled" }
        state = s
        pending = []
        if !s.key.isEmpty && s.hasResults { memory.removeAll { $0.key == s.key }; memory.append((s.key, s)); while memory.count > 6 { memory.removeFirst() } }
        save()
        endBackground()
        if !cancelled, UIApplication.shared.applicationState != .active, compare?.settings.notifyWhenDone() == true {
            Task { await LocalNotify.add(id: "compare-done", kind: .compare, realText: "Prices are ready", trigger: LocalNotify.after(seconds: 1)) }
        }
    }

    private func save() {
        guard let f = compare?.resultsFile, !state.key.isEmpty else { return }
        try? FileManager.default.createDirectory(at: f.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? LiveCache.toJson(state).write(to: f, atomically: true, encoding: .utf8)
    }

    /// A person just unlocked `siteId` in the visible browser: the site is switched on, its block pause is lifted (3 requests per hour still apply) and ONLY
    /// that site is read again for the search on screen. Does nothing to a search that is running.
    func afterUnlock(_ siteId: String) {
        guard let c = compare, let src = LiveSources.byId(siteId) else { return }
        c.settings.setEnabled(src, true)
        c.polite.liftBlock(src.name)
        guard let q = state.query, !state.running, src.kind == q.kind, LiveSources.skip(src, q) == nil, refusal(q) == nil else { return }
        previous = nil
        var s = state
        let row = SiteState(id: src.id, name: src.name, linkName: src.linkName, status: .queued)
        if let i = s.sites.firstIndex(where: { $0.id == src.id }) { s.sites[i] = row } else { s.sites.append(row) }
        s.sites.sort { LiveSources.indexOf($0.id) < LiveSources.indexOf($1.id) }
        s.phase = .running; s.cancelled = false; s.key = LiveSources.cacheKey(q, plan(q).run.map { $0.id }); s.message = "Reading \(src.name)"; s.startedAtMs = nowMs(); s.fromCache = false
        state = s
        beginBackground()
        let data = CompareStores.data()
        let from = LiveSources.terms(q.from, data: data), to = LiveSources.terms(q.to, data: data)
        runTask = Task { [weak self] in
            guard let self else { return }
            await self.runOne(src, q, from, to)
            if !Task.isCancelled { self.finish(cancelled: false) }
        }
    }

    /// The person leaves the app while a search runs: ask iOS for a little time to finish the site that is being read (best effort; iOS decides).
    private func beginBackground() {
        endBackground()
        background = UIApplication.shared.beginBackgroundTask(withName: "compare-prices") { [weak self] in Task { @MainActor in self?.endBackground() } }
    }
    private func endBackground() { if background != .invalid { UIApplication.shared.endBackgroundTask(background); background = .invalid } }
}
