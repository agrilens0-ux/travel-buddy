import SwiftUI
import TravelMateCore

private func inr(_ n: Int) -> String { CTxt.rupees(n) }
private func linkFor(_ links: [CompareLink], _ site: String) -> CompareLink? {
    links.first { $0.name == site } ?? links.first { site.hasPrefix($0.name) || $0.name.hasPrefix(site) }
}
private func timeText(_ ms: Int64) -> String { let f = DateFormatter(); f.timeStyle = .short; f.dateStyle = .none; return f.string(from: Date(timeIntervalSince1970: Double(ms) / 1000)) }
private func compareAgeText(_ ms: Int64) -> String {
    let m = max(0, (nowMs() - ms) / 60_000)
    return m < 1 ? "a moment ago" : m == 1 ? "1 minute ago" : "\(m) minutes ago"
}

func statusText(_ site: SiteState) -> String {
    switch site.status {
    case .queued: return "waiting"
    case .running: return "reading..." + (site.note.isEmpty ? "" : " (\(site.note))")
    case .ok: return "ok, \(site.rows) \(site.rows == 1 ? "row" : "rows")" + (site.note.isEmpty ? "" : " (\(site.note))")
    case .empty: return "no prices: \(site.note.isEmpty ? "nothing read" : site.note)"
    case .blocked: return "blocked: \(site.note.isEmpty ? "open the link instead" : site.note)"
    case .skipped: return "skipped (\(site.note))"
    case .paused: return "paused: \(site.note)"
    case .failed: return "failed: \(site.note)"
    case .stopped: return "stopped: \(site.note)"
    }
}

/// Layer 2 of the Flights and hotels page: the app reads prices from a few websites on this phone. Never shown in the decoy.
struct CompareLiveCard: View {
    let q: CompareQuery
    let data: CompareData?
    let links: [CompareLink]
    let problems: [CompareProblem]
    @Environment(CompareStores.self) private var cs
    @Environment(AppModel.self) private var model
    @Environment(AppNav.self) private var nav
    @State private var consent = false
    @State private var sources = false
    @State private var unlocking: String?
    @State private var refused: String?
    @State private var autoTried = false
    private var mgr: SearchManager { SearchManager.shared }

    var body: some View {
        let state = mgr.state
        let planIds = mgr.plan(q).run.map { $0.id }
        let same = !state.key.isEmpty && state.key == LiveSources.cacheKey(q, planIds)
        let runningOther = state.running && !same
        BrandCard(title: q.kind == .flights ? "Flight prices" : "Hotel prices") {
            VStack(alignment: .leading, spacing: Space.s) {
                if !problems.isEmpty {
                    Text("Fill in the boxes above and the app reads the prices for you.").font(.footnote).foregroundStyle(Brand.muted)
                } else if runningOther {
                    Text("A search for \(state.query?.summary() ?? "") is still running.").foregroundStyle(Brand.ivory)
                    Button("Show it") { if let s = state.query { cs.form.set(s) } }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("compare-show-running")
                } else if state.running {
                    running(state)
                } else if !same {
                    if state.query != nil && state.hasResults { Text("Your last results were for \(state.query!.summary()).").font(.footnote).foregroundStyle(Brand.muted) }
                    Button("Check prices now") { go(force: false) }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("compare-check-now")
                }
                if let r = refused { Text(r).font(.subheadline).foregroundStyle(Brand.danger).accessibilityIdentifier("compare-refused") }
                if problems.isEmpty && (!same || state.running) { Button("Sites and Wi-Fi") { sources = true }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("compare-sources") }
                if problems.isEmpty && same && !state.running { result(state) }
                else if problems.isEmpty && same && state.running { sitesBlock(state); if state.hasResults { bestLine(state); ResultList(state: state, q: q, links: links) } }
            }
        }
        // The app starts the check by itself as soon as the search is filled in (never disturbs a search that is already running).
        .task(id: q) {
            guard problems.isEmpty, data != nil, !state.running, !same, !autoTried else { return }
            try? await Task.sleep(nanoseconds: 900_000_000)
            if Task.isCancelled { return }
            autoTried = true
            go(force: false)
        }
        .sheet(isPresented: $consent) { ConsentSheet(settings: cs.settings) { consent = false; go(force: false) } }
        .sheet(isPresented: $sources) { SourcesSheet(q: q, links: links, onUnlock: { sources = false; unlocking = $0 }) }
        .sheet(item: Binding(get: { unlocking.map { UnlockTarget(id: $0) } }, set: { unlocking = $0?.id })) { t in
            UnlockSheet(siteId: t.id, q: q, links: links) { captured in
                unlocking = nil
                if captured { mgr.afterUnlock(t.id) }
            }
        }
    }

    private struct UnlockTarget: Identifiable { let id: String }

    private func go(force: Bool) {
        refused = nil
        if !cs.settings.consented() { consent = true; return }
        if case .refused(let r) = mgr.start(q, force: force) { refused = r }
    }

    private func running(_ s: LiveState) -> some View {
        VStack(alignment: .leading, spacing: Space.s) {
            TimelineView(.periodic(from: Date(), by: 1)) { tl in
                Text("Reading prices, \(s.finishedCount) of \(s.total) sites, \(max(0, Int(tl.date.timeIntervalSince1970 * 1000) - Int(s.startedAtMs)) / 1000) s").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
            }
            ProgressView(value: Double(s.percent) / 100).tint(Brand.gold)
            Text("You can leave this page: the search keeps going while the app is open. If you leave the app, iOS pauses it after a few seconds and it carries on when you come back.").font(.footnote).foregroundStyle(Brand.muted)
            Button("Cancel") { mgr.cancel() }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("compare-cancel")
        }
    }

    private func bestLine(_ s: LiveState) -> some View {
        let f = s.flights.min { $0.priceNum < $1.priceNum }, h = s.hotels.min { $0.priceNum < $1.priceNum }
        let line: String? = f.map { "Cheapest found: \(inr($0.priceNum)) (\($0.airline))" } ?? h.map { "Cheapest found: \(inr($0.priceNum)) per night (\($0.name))" }
        return Group {
            if let line {
                Text(line).font(.headline).foregroundStyle(Brand.ink).padding(Space.m).frame(maxWidth: .infinity, alignment: .leading)
                    .background(Brand.goldGradient, in: RoundedRectangle(cornerRadius: 16)).accessibilityIdentifier("compare-cheapest")
            }
        }
    }

    private func sitesBlock(_ s: LiveState) -> some View {
        VStack(alignment: .leading, spacing: Space.xs) {
            ForEach(s.sites, id: \.id) { site in
                HStack(spacing: Space.s) {
                    let glyph: (String, Color) = {
                        switch site.status {
                        case .ok: return ("checkmark", Color(brandHex: 0x4CAF50)); case .running: return ("ellipsis", Brand.gold); case .queued: return ("circle", Brand.muted)
                        case .blocked, .failed: return ("xmark", Brand.danger); default: return ("minus", Color(brandHex: 0xB0893A))
                        }
                    }()
                    Image(systemName: glyph.0).font(.subheadline.weight(.bold)).foregroundStyle(glyph.1).frame(width: 22).accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(site.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                        Text(statusText(site)).font(.footnote).foregroundStyle(Brand.muted)
                    }
                    Spacer(minLength: 0)
                    let bad: Set<SiteStatus> = [.blocked, .paused, .empty, .failed]
                    if UnlockSites.byId(site.id) != nil && bad.contains(site.status) {
                        Button(cs.unlock.needsUnlockAgain(site.id) ? "Unlock again" : "Unlock") { unlocking = site.id }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("compare-unlock-" + site.id)
                    }
                    if bad.union([.stopped]).contains(site.status), let l = linkFor(links, site.linkName) {
                        Button("Open link") { openCompareLink(model, l.url) }.buttonStyle(SoftButtonStyle())
                    }
                }.frame(minHeight: 40).accessibilityElement(children: .contain)
            }
            if s.sites.contains(where: { UnlockSites.byId($0.id) != nil && $0.status == .blocked && !cs.unlock.hasPass($0.id) }) {
                Text("A site shows a robot check? Tap Unlock, pass the check yourself once, tap Done. The app then reads that site by itself.").font(.footnote).foregroundStyle(Brand.muted)
            }
        }
    }

    @ViewBuilder private func result(_ s: LiveState) -> some View {
        if s.hasResults || !s.sites.isEmpty {
            Text(s.readAtMs > 0 ? "Prices read at \(timeText(s.readAtMs)) (\(compareAgeText(s.readAtMs)))\(s.fromCache ? ", saved from the last search" : "")" : "No prices could be read.")
                .font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
            Text("Prices may differ at checkout.").font(.footnote).foregroundStyle(Brand.muted)
            if s.cancelled { Text("The search was cancelled. What was read before is shown.").font(.footnote).foregroundStyle(Brand.muted) }
        }
        if s.incomplete {
            Text("Incomplete results: only \(s.answered) \(s.answered == 1 ? "site" : "sites") answered. Some sites refused or showed nothing, so other prices may exist. Use the links below to check.")
                .font(.subheadline).foregroundStyle(Brand.ivory).padding(Space.m).frame(maxWidth: .infinity, alignment: .leading).background(Brand.softCard, in: RoundedRectangle(cornerRadius: 16))
        }
        sitesBlock(s)
        if s.hasResults { bestLine(s) }
        HStack(spacing: Space.s) {
            Button("Check again") { go(force: true) }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("compare-check-again")
            Button("Sites and Wi-Fi") { sources = true }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("compare-sources")
        }
        if !s.hasResults && s.phase == .done { Text("No prices could be read this time. Open the sites below with your search filled in.").foregroundStyle(Brand.ivory) }
        if s.hasResults { ResultList(state: s, q: q, links: links) }
    }
}

// ---- first-use note ----

private struct ConsentSheet: View {
    let settings: LiveSettings
    let accept: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var mobile = false
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: Space.m) {
                    Text("The app opens these websites inside the app on this phone and reads the prices you would see. Nothing is sent to us.").foregroundStyle(Brand.ivory)
                    Text("Some sites may refuse; then open their link.").foregroundStyle(Brand.ivory)
                    Text("Uses about 15 to 30 MB: Wi-Fi recommended.").foregroundStyle(Brand.ivory)
                    Toggle("Use mobile data", isOn: $mobile).tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch).accessibilityIdentifier("compare-consent-mobile")
                    Text(mobile ? "Mobile data is allowed." : "Wi-Fi only (default). A search waits for Wi-Fi.").font(.footnote).foregroundStyle(Brand.muted)
                    Button("OK, compare") { settings.setMobileDataAllowed(mobile); settings.setConsented(true); dismiss(); accept() }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("compare-consent-ok")
                    Button("Not now") { dismiss() }.foregroundStyle(Brand.gold).frame(maxWidth: .infinity, minHeight: Space.minTouch).accessibilityIdentifier("compare-consent-no")
                }.padding(Space.screen)
            }
            .navigationTitle("Compare prices here").navigationBarTitleDisplayMode(.inline).brandPage()
        }
        .onAppear { mobile = settings.mobileDataAllowed() }
        .presentationDetents([.medium, .large])
    }
}

// ---- sources ----

private struct SourcesSheet: View {
    let q: CompareQuery
    let links: [CompareLink]
    let onUnlock: (String) -> Void
    @Environment(CompareStores.self) private var cs
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var tick = 0
    @State private var mobile = false
    @State private var notify = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: Space.m) {
                    Toggle(isOn: Binding(get: { mobile }, set: { mobile = $0; cs.settings.setMobileDataAllowed($0) })) {
                        VStack(alignment: .leading) { Text("Use mobile data"); Text(mobile ? "Allowed. A search uses about 15 to 30 MB." : "Off: searches wait for Wi-Fi.").font(.footnote).foregroundStyle(Brand.muted) }
                    }.tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch).accessibilityIdentifier("compare-mobile")
                    Toggle(isOn: Binding(get: { notify }, set: { notify = $0; cs.settings.setNotifyWhenDone($0); if $0 { Task { _ = await LocalNotify.authorized() } } })) {
                        VStack(alignment: .leading) { Text("Tell me when a search is done"); Text("A plain note, only when the app is in the background. No route or price in it.").font(.footnote).foregroundStyle(Brand.muted) }
                    }.tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch).accessibilityIdentifier("compare-notify")
                    Text(q.kind == .flights ? "Flight sites" : "Hotel sites").font(.headline).foregroundStyle(Brand.ivory)
                    ForEach(LiveSources.of(q.kind), id: \.id) { src in row(src).id("\(tick)-\(src.id)") }
                    Text("Switching a site off only stops the app from reading it; its link stays. Every site is asked at most 3 times an hour and left alone for 30 minutes if it refuses.").font(.footnote).foregroundStyle(Brand.muted)
                }.padding(Space.screen)
            }
            .navigationTitle("Sources").navigationBarTitleDisplayMode(.inline).brandPage()
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() }.accessibilityIdentifier("compare-sources-done") } }
        }
        .onAppear { mobile = cs.settings.mobileDataAllowed(); notify = cs.settings.notifyWhenDone() }
    }

    private func row(_ src: LiveSource) -> some View {
        let on = cs.settings.enabled(src)
        let skip = LiveSources.skip(src, q)
        let mins = cs.polite.minutesUntilOpen(src.name)
        let used = cs.polite.requestsInLastHour(src.name)
        let state = skip != nil ? "does not apply: \(skip!.reason)" : mins > 0 ? "paused for about \(mins) min (blocked, or 3 searches an hour reached)" : "ready, asked \(used) of 3 times this hour"
        return HStack(alignment: .top, spacing: Space.s) {
            VStack(alignment: .leading, spacing: 2) {
                Text(src.name).font(.body.weight(.semibold)).foregroundStyle(Brand.ivory)
                Text(src.about + ", about " + String(format: "%.1f", src.mb) + " MB").font(.footnote).foregroundStyle(Brand.muted)
                Text(state).font(.footnote).foregroundStyle(mins > 0 ? Brand.danger : Brand.muted)
                if mins > 0, let l = linkFor(links, src.linkName) { Button("Open the link instead") { openCompareLink(model, l.url) }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
                if let u = UnlockSites.byId(src.id) {
                    Text(cs.unlock.label(u.id)).font(.footnote.weight(.semibold)).foregroundStyle(cs.unlock.isUnlocked(u.id) ? Color(brandHex: 0x4CAF50) : Brand.muted)
                    HStack(spacing: Space.s) {
                        Button(cs.unlock.isUnlocked(u.id) || cs.unlock.needsUnlockAgain(u.id) ? "Unlock again" : "Unlock") { onUnlock(u.id) }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("compare-unlock-" + u.id)
                        if cs.unlock.hasPass(u.id) || cs.unlock.needsUnlockAgain(u.id) {
                            Button("Forget unlock") { cs.unlock.forget(u.id); cs.settings.setEnabled(src, false); tick += 1 }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("compare-forget-" + u.id)
                        }
                    }
                }
            }
            Spacer(minLength: 0)
            Toggle("", isOn: Binding(get: { on }, set: { cs.settings.setEnabled(src, $0); tick += 1 })).labelsHidden().tint(Brand.gold).accessibilityLabel(src.name).accessibilityIdentifier("compare-src-" + src.id).frame(minHeight: Space.minTouch)
        }.padding(.vertical, Space.xs)
    }
}

// ---- results ----

private struct ResultList: View {
    let state: LiveState
    let q: CompareQuery
    let links: [CompareLink]
    @Environment(AppModel.self) private var model
    private let page = 12
    @State private var shown = 12
    @State private var fSort = Merge.FlightSort.cheapest
    @State private var nonStop = false
    @State private var noSelf = false
    @State private var band: Merge.Band?
    @State private var airline = ""
    @State private var hSort = Merge.HotelSort.cheapest
    @State private var only = false
    @State private var two = false
    @State private var stars = 0

    var body: some View {
        VStack(alignment: .leading, spacing: Space.s) {
            if q.kind == .flights { flights } else { hotels }
        }
    }

    private func chip(_ t: String, _ on: Bool, _ id: String, _ a: @escaping () -> Void) -> some View { BrandChip(text: t, selected: on, action: a).accessibilityIdentifier(id) }

    @ViewBuilder private var flights: some View {
        let all = state.flights
        let rows = Merge.sortFlights(Merge.filterFlights(all, Merge.FlightFilter(nonStop: nonStop, hideSelfTransfer: noSelf, band: band, airline: airline)), fSort)
        Text(LiveSources.flightNote(q)).font(.footnote).foregroundStyle(Brand.muted)
        FlowLayout(spacing: Space.s) {
            chip("Cheapest", fSort == .cheapest, "compare-sort-cheapest") { fSort = .cheapest }
            chip("Fastest", fSort == .fastest, "compare-sort-fastest") { fSort = .fastest }
            chip("Best mix", fSort == .best, "compare-sort-best") { fSort = .best }
            chip("Non-stop", nonStop, "compare-nonstop") { nonStop.toggle() }
            chip("Hide separate tickets", noSelf, "compare-noself") { noSelf.toggle() }
            ForEach(Merge.Band.allCases, id: \.label) { b in chip(b.label, band == b, "compare-band") { band = band == b ? nil : b } }
            ForEach(Array(Set(all.map { $0.airline })).sorted().prefix(8), id: \.self) { a in chip(a, airline == a, "compare-airline") { airline = airline == a ? "" : a } }
        }
        if rows.isEmpty { Text("No flight matches these filters.").foregroundStyle(Brand.ivory) }
        ForEach(Array(rows.prefix(shown).enumerated()), id: \.offset) { _, f in flightCard(f) }
        if rows.count > shown { Button("Show more (\(rows.count - shown) more)") { shown += page }.buttonStyle(SoftButtonStyle()) }
    }

    @ViewBuilder private var hotels: some View {
        let all = state.hotels
        let rows = Merge.sortHotels(Merge.filterHotels(all, Merge.HotelFilter(hotelsOnly: only, minStars: stars, onTwoSites: two)), hSort)
        Text("Prices are per night for the room, taxes included where the site shows them.").font(.footnote).foregroundStyle(Brand.muted)
        FlowLayout(spacing: Space.s) {
            chip("Cheapest", hSort == .cheapest, "compare-sort-cheapest") { hSort = .cheapest }
            chip("Top rated", hSort == .topRated, "compare-sort-top") { hSort = .topRated }
            chip("Hotels only", only, "compare-hotels-only") { only.toggle() }
            chip("Found on 2+ sites", two, "compare-two-sites") { two.toggle() }
            if all.contains(where: { $0.stars > 0 }) { ForEach([3, 4, 5], id: \.self) { n in chip("\(n)+ stars", stars == n, "compare-stars") { stars = stars == n ? 0 : n } } }
        }
        if rows.isEmpty { Text("No stay matches these filters.").foregroundStyle(Brand.ivory) }
        ForEach(Array(rows.prefix(shown).enumerated()), id: \.offset) { _, h in hotelCard(h) }
        if rows.count > shown { Button("Show more (\(rows.count - shown) more)") { shown += page }.buttonStyle(SoftButtonStyle()) }
    }

    private func openButtons(_ sites: [String]) -> some View {
        FlowLayout(spacing: Space.s) {
            ForEach(Array(NSOrderedSet(array: sites).array as? [String] ?? sites), id: \.self) { name in
                if let l = linkFor(links, name) { Button("Open \(name)") { openCompareLink(model, l.url) }.buttonStyle(SoftButtonStyle()).lineLimit(1) }
            }
        }
    }

    private func flightCard(_ f: FlightMerged) -> some View {
        VStack(alignment: .leading, spacing: Space.xs) {
            HStack { Text(f.airline).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory); Spacer(); Text(inr(f.priceNum)).font(.headline).foregroundStyle(Brand.gold) }
            let times = [f.depart, f.arrive].filter { !$0.isEmpty }.joined(separator: " to ")
            let line = [times, f.duration, f.stops].filter { !$0.isEmpty }.joined(separator: ", ")
            Text(line.isEmpty ? "times not shown by the site" : line).font(.subheadline).foregroundStyle(Brand.ivory)
            Text("Cheapest on: " + f.sites.prefix(4).map { "\($0.site) \(inr($0.priceNum))" }.joined(separator: ", ")).font(.footnote).foregroundStyle(Brand.muted)
            if f.selfTransfer { Text("Several airlines on one trip: usually separate tickets.").font(.footnote).foregroundStyle(Brand.danger) }
            if f.check.level == "low" { Text(f.check.note).font(.footnote).foregroundStyle(Brand.danger) }
            openButtons(f.sites.map { $0.site })
        }
        .padding(Space.m).frame(maxWidth: .infinity, alignment: .leading).overlay(RoundedRectangle(cornerRadius: 16).stroke(Brand.gold.opacity(0.25), lineWidth: 1))
        .accessibilityElement(children: .contain).accessibilityIdentifier("compare-flight-card")
    }

    private func hotelCard(_ h: HotelMerged) -> some View {
        VStack(alignment: .leading, spacing: Space.xs) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(h.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                    let sub = [h.area, h.type == "home" ? "Home, not a hotel" : "", h.rating.isEmpty ? "" : "Rating \(h.rating) of 10", h.stars > 0 ? "\(h.stars) stars" : ""].filter { !$0.isEmpty }.joined(separator: " - ")
                    if !sub.isEmpty { Text(sub).font(.footnote).foregroundStyle(Brand.muted) }
                }
                Spacer()
                VStack(alignment: .trailing) { Text(inr(h.priceNum)).font(.headline).foregroundStyle(Brand.gold); Text("per night").font(.caption2).foregroundStyle(Brand.muted) }
            }
            Text("On: " + h.sites.map { "\($0.site) \(inr($0.priceNum))" }.joined(separator: ", ")).font(.footnote).foregroundStyle(Brand.muted)
            if h.pricesDiffer { Text("Prices differ a lot between sites: check the room type.").font(.footnote).foregroundStyle(Brand.danger) }
            openButtons(h.sites.map { $0.site })
        }
        .padding(Space.m).frame(maxWidth: .infinity, alignment: .leading).overlay(RoundedRectangle(cornerRadius: 16).stroke(Brand.gold.opacity(0.25), lineWidth: 1))
        .accessibilityElement(children: .contain).accessibilityIdentifier("compare-hotel-card")
    }
}

// ---- "Comparing prices, 3 of 5": a small gold-edged chip on Home and the Trip page while a search runs ----

struct LiveProgressChip: View {
    @Environment(AppNav.self) private var nav
    var body: some View {
        let s = SearchManager.shared.state
        if s.running {
            Button { nav.open("Trip", "Compare") } label: {
                HStack(spacing: Space.m) {
                    ProgressView().tint(Brand.gold)
                    Text("Comparing prices, \(s.finishedCount) of \(s.total)").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                    Spacer(minLength: 0)
                    Text("Open").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                }
                .padding(.horizontal, Space.l).padding(.vertical, Space.s).frame(maxWidth: .infinity, minHeight: Space.minTouch)
                .overlay(Capsule().stroke(Brand.gold.opacity(0.6), lineWidth: 1)).contentShape(Capsule())
            }.buttonStyle(.plain).accessibilityIdentifier("compare-chip").accessibilityLabel("Comparing prices, \(s.finishedCount) of \(s.total). Open")
        }
    }
}
