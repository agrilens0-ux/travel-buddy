import SwiftUI
import Translation
import MapLibre
import CoreLocation
import TravelMateCore

// Get ready for this trip (Android GetReadyScreen): one button downloads what the active trip is missing. Rules are in Core GetReady.
// iPhone differences, said plainly on the page: Apple's translator downloads each language through its own system window and gives no progress;
// maps use the map library's offline packs (real bytes); nothing runs in the background (iOS pauses the app), so the screen must stay open.

extension OfflineMaps {
    /// Starts (or resumes) the saved area for one Get ready map part. Returns the pack, or nil with a plain reason.
    func begin(_ part: GetReady.MapPart) async -> (MLNOfflinePack?, String) {
        refresh()
        if let a = areas.first(where: { $0.name == part.name }) {
            if !a.complete { a.pack.resume() }
            return (a.pack, "")
        }
        let b = part.box      // west, south, east, north
        let bounds = MLNCoordinateBounds(sw: CLLocationCoordinate2D(latitude: b[1], longitude: b[0]), ne: CLLocationCoordinate2D(latitude: b[3], longitude: b[2]))
        let region = MLNTilePyramidOfflineRegion(styleURL: mapStyleURL, bounds: bounds, fromZoomLevel: Double(part.minZoom), toZoomLevel: Double(part.maxZoom))
        let ctx = (try? JSONSerialization.data(withJSONObject: ["name": part.name, "box": b])) ?? Data()
        return await withCheckedContinuation { (cont: CheckedContinuation<(MLNOfflinePack?, String), Never>) in
            MLNOfflineStorage.shared.addPack(for: region, withContext: ctx) { pack, error in
                if let pack = pack { pack.resume(); cont.resume(returning: (pack, "")) }
                else { cont.resume(returning: (nil, "The map area could not be saved: \(error?.localizedDescription ?? "unknown problem").")) }
            }
        }
    }
}

@MainActor @Observable
final class GetReadyRun {
    var items: [GetReady.Item] = []
    var states: [GetReady.ItemState] = []
    var running = false
    var done = false
    var note = ""
    var notOnIphone: [String] = []
    /// Set by the language host (iOS 18): asks Apple's translator to download one language, then calls back.
    var prepare: ((String, @escaping (Bool) -> Void) -> Void)?
    private var task: Task<Void, Never>?
    private var langCont: CheckedContinuation<Bool, Never>?

    /// Works out what is missing for the trip. Languages Apple's translator does not have are listed as "not on iPhone", never offered.
    func plan(trip: Trip, hotel: LatLon?, airport: LatLon?, wayBackKm: Int, maps: OfflineMaps) async {
        maps.refresh()
        var have = Set<String>(), skipped: [String] = []
        for code in LangData.suggest(trip.country) {
            if !AppleLang.supported(code) { have.insert(code); skipped.append(LangData.name(code)); continue }
            if #available(iOS 18.0, *) {
                let s = await LanguageAvailability().status(from: Locale.Language(identifier: "en"), to: Locale.Language(identifier: AppleLang.code(code)))
                if s == .installed { have.insert(code) }
            }
        }
        notOnIphone = skipped
        let names = Set(maps.areas.filter { $0.complete }.map { $0.name })
        items = GetReady.plan(tripName: trip.name, country: trip.country, havePacks: have, haveAreaNames: names, hotel: hotel, airport: airport, wayBackKm: wayBackKm)
        if !running { states = items.map { GetReady.ItemState($0) }; done = false }
    }

    func cancel() { task?.cancel(); langCont?.resume(returning: false); langCont = nil; note = "Stopped. What was saved stays on the phone; press the button again to continue." }

    func start(trip: Trip, maps: OfflineMaps, packages: PackageModel, wifiOnly: Bool) {
        guard !running else { return }
        let free = DiskUsage.freeBytes()
        if let why = GetReady.blocked(wifiOnly: wifiOnly, online: NetworkGate.shared.online, unmetered: NetworkGate.shared.unmetered, freeBytes: free, needBytes: GetReady.totalBytes(items)) { note = why; return }
        note = ""; running = true; done = false
        states = items.map { GetReady.ItemState($0) }
        task = Task { [weak self] in
            guard let self else { return }
            var pkg = TripPackage(tripId: trip.id, country: trip.country, at: Int64(Date().timeIntervalSince1970 * 1000))
            for i in self.states.indices {
                if Task.isCancelled { break }
                self.states[i].status = .running
                let item = self.states[i].item
                switch item.kind {
                case .language:
                    let ok = await self.downloadLanguage(item.code)
                    self.states[i].status = ok ? .done : .failed
                    if ok { pkg.langs.append(item.code) } else { self.states[i].reason = "Apple's download window was closed or failed" }
                case .mapCore, .mapWide, .mapWorld:
                    guard let part = item.map else { self.states[i].status = .skipped; continue }
                    let (pack, why) = await maps.begin(part)
                    guard let pack = pack else { self.states[i].status = .failed; self.states[i].reason = why; continue }
                    let ok = await self.wait(pack, index: i)
                    self.states[i].status = ok ? .done : .failed
                    if ok {
                        pkg.areas.append(PackArea(name: part.name, bytes: Int64(pack.progress.countOfBytesCompleted), box: [part.box[1], part.box[0], part.box[3], part.box[2]]))
                        if item.kind == .mapCore, pkg.anchorLat == nil { pkg.anchorLat = (part.box[1] + part.box[3]) / 2; pkg.anchorLon = (part.box[0] + part.box[2]) / 2 }
                    } else if self.states[i].reason.isEmpty { self.states[i].reason = Task.isCancelled ? "Stopped" : "Download did not finish" }
                case .speech:
                    self.states[i].status = .skipped      // the iPhone uses Apple's own speech service: nothing to download
                }
            }
            if !pkg.langs.isEmpty || !pkg.areas.isEmpty { packages.record(pkg) }
            maps.refresh()
            self.running = false
            self.done = GetReady.allGood(self.states)
            if self.done { self.note = "Ready for your trip." }
            else if !Task.isCancelled { self.note = "Some items did not finish. Press Try again; what was saved stays." }
        }
    }

    private func downloadLanguage(_ code: String) async -> Bool {
        guard let prepare = prepare else { return false }
        return await withCheckedContinuation { (cont: CheckedContinuation<Bool, Never>) in
            langCont = cont
            prepare(code) { [weak self] ok in self?.langCont?.resume(returning: ok); self?.langCont = nil }
        }
    }

    /// Polls the map library once a second (real bytes) until the pack is complete, gone, or the job is cancelled.
    private func wait(_ pack: MLNOfflinePack, index i: Int) async -> Bool {
        for _ in 0..<(60 * 40) {
            if Task.isCancelled { pack.suspend(); return false }
            let p = pack.progress
            states[i].doneBytes = Int64(p.countOfBytesCompleted)
            if pack.state == .complete || (p.countOfResourcesExpected > 0 && p.countOfResourcesCompleted >= p.countOfResourcesExpected) { return true }
            if pack.state == .invalid { return false }
            try? await Task.sleep(nanoseconds: 1_000_000_000)
        }
        pack.suspend()
        return false
    }
}

/// Holds Apple's translator session for the language downloads (iOS 18). Invisible.
@available(iOS 18.0, *)
private struct LangHost: View {
    let run: GetReadyRun
    @State private var bridge = TranslateBridge()
    var body: some View {
        Color.clear.frame(width: 0, height: 0)
            .translationTask(bridge.configuration) { session in await bridge.run(session) }
            .onAppear { run.prepare = { code, done in bridge.translate(["Hello"], from: "en", to: code, done: { _ in done(true) }, failed: { _ in done(false) }) } }
    }
}

struct GetReadyView: View {
    @Environment(TripsModel.self) private var trips
    @Environment(PlacesStore.self) private var places
    @Environment(TripSettings.self) private var settings
    @Environment(PackageModel.self) private var packages
    @Environment(AppNav.self) private var nav
    @State private var run = GetReadyRun()
    @MainActor private var maps: OfflineMaps { SharedMaps.instance }

    private var trip: Trip? { trips.active() }
    private var hotelPin: Pin? {
        if let id = trip?.hotelPinId, let p = places.pins.first(where: { $0.id == id }) { return p }
        return places.pins.first(where: { $0.home })
    }
    private var subtitleText: String { if let t = trip { return "Downloads what " + t.name + " is missing, in one go" } else { return "Start a trip first" } }
    @ViewBuilder private var langHost: some View { if #available(iOS 18.0, *) { LangHost(run: run) } }
    private var planKey: String {
        let id: String = trip?.id ?? ""
        let n: Int = places.pins.count
        return "\(id)|\(n)|\(settings.wayBackKm)"
    }
    private var airportPin: Pin? { places.pins.first { $0.kind == "airport" } }

    var body: some View {
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "Get ready for this trip", subtitle: subtitleText, icon: "arrow.down.circle.fill")
                if let t = trip { content(t) }
                else {
                    BrandCard { Text("Get ready works on your active trip. Start a trip with a country and a hotel, then come back.").font(.subheadline).foregroundStyle(Brand.ivory)
                        Button("Start a trip") { TripUi.shared.startForm = true; nav.open("Trip", "Trips") }.buttonStyle(GoldButtonStyle()) }
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .background(langHost)
        .task(id: planKey) { await refreshPlan() }
        .onDisappear { if run.running { run.cancel() } }      // iOS pauses the app when it is not on screen, so a download cannot go on without it
    }

    private func refreshPlan() async {
        guard let t = trip else { return }
        await run.plan(trip: t, hotel: hotelPin.map { LatLon($0.lat, $0.lon) }, airport: airportPin.map { LatLon($0.lat, $0.lon) }, wayBackKm: settings.wayBackKm, maps: maps)
    }

    @ViewBuilder private func content(_ t: Trip) -> some View {
        BrandCard(title: t.name) {
            if run.items.isEmpty && !run.running {
                Label(run.done ? "Ready for your trip." : "Nothing to download. The language, the maps and the way back are all on this phone.", systemImage: "checkmark.circle.fill").foregroundStyle(Brand.gold).font(.subheadline)
            } else {
                ForEach(Array(run.states.enumerated()), id: \.offset) { _, s in row(s) }
                Text(GetReady.sizeLine(run.items)).font(.footnote).foregroundStyle(Brand.muted).accessibilityIdentifier("getready-size")
                if run.running || run.done || run.states.contains(where: { $0.status != .waiting }) {
                    ProgressView(value: GetReady.overall(run.states)).tint(Brand.gold)
                    Text("\(GetReady.percent(run.states))%").font(.footnote.weight(.semibold)).foregroundStyle(Brand.ivory).accessibilityIdentifier("getready-percent")
                }
                if run.running {
                    Button("Cancel") { run.cancel() }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("getready-cancel")
                } else {
                    Button(run.states.contains(where: { $0.status == .failed }) ? "Try again" : "Get ready") { run.start(trip: t, maps: maps, packages: packages, wifiOnly: settings.wifiOnly) }
                        .buttonStyle(GoldButtonStyle()).accessibilityIdentifier("getready-go")
                }
            }
            if !run.note.isEmpty { Text(run.note).font(.footnote).foregroundStyle(run.done ? Brand.gold : Brand.danger).accessibilityIdentifier("getready-note") }
            Toggle("Wi-Fi only", isOn: Binding(get: { settings.wifiOnly }, set: { settings.wifiOnly = $0 })).tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch)
        }
        if hotelPin == nil {
            BrandCard(title: "No hotel saved") {
                Text("The maps around your hotel need a saved hotel. Save it once and Get ready adds the street map and the wider map for the way back.").font(.footnote).foregroundStyle(Brand.muted)
                Button("Save my hotel") { nav.open("Trip", "Back") }.buttonStyle(SoftButtonStyle())
            }
        }
        BrandCard(title: "On iPhone") {
            Text("Keep this screen open while it downloads. iPhone pauses an app that is not on screen, so a download stops if you leave. Press the button again to continue; what was saved stays.").font(.footnote).foregroundStyle(Brand.muted)
            Text("A language is downloaded by Apple's translator in its own window. iOS gives no progress for it, so that row shows a dot until it finishes. You can also manage languages in Settings > Apps > Translate.").font(.footnote).foregroundStyle(Brand.muted)
            if !run.notOnIphone.isEmpty { Text("Not available in Apple's translator, so not offered: \(run.notOnIphone.joined(separator: ", ")).").font(.footnote).foregroundStyle(Brand.muted) }
            Text("Each map download stays within 3,000 map tiles and 50 MB, the free map provider's rules. The world overview is not saved.").font(.footnote).foregroundStyle(Brand.muted)
        }
    }

    private func row(_ s: GetReady.ItemState) -> some View {
        HStack(alignment: .top, spacing: Space.s) {
            Text(s.mark).font(.headline).foregroundStyle(s.status == .failed ? Brand.danger : Brand.gold).frame(width: 22)
            VStack(alignment: .leading, spacing: 2) {
                Text(s.item.title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                Text(s.status == .failed ? s.reason : s.status == .running && s.item.kind != .language ? "\(MapMath.mb(s.doneBytes)) of about \(MapMath.mb(s.item.estBytes))" : "\(s.item.detail), about \(OfflineLogic.size(s.item.estBytes))").font(.footnote).foregroundStyle(s.status == .failed ? Brand.danger : Brand.muted)
            }
        }
    }
}
