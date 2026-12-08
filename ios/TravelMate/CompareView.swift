import SwiftUI
import TravelMateCore

/// Flights and hotels (the Android CompareScreen). Fill in a search; the app then reads prices from several sites for you (the live card, see
/// CompareLiveViews.swift) and, folded under "Open websites yourself", offers one link per site with the search already typed in. See docs/COMPARE-LINKS.md.
struct CompareView: View {
    @Environment(CompareStores.self) private var cs
    @Environment(TripsModel.self) private var trips
    @Environment(PlanStore.self) private var plan
    @Environment(AppModel.self) private var model
    @Environment(AppNav.self) private var nav

    private enum Pick: String, Identifiable { case from, to, dest; var id: String { rawValue } }
    @State private var data: CompareData?
    @State private var picker: Pick?
    @State private var moreSites = false
    @State private var recent: [CompareQuery] = []
    @State private var ready = false
    private let today = CDate.today()

    private var form: CompareForm { cs.form }
    private var decoy: Bool { cs.decoy }

    var body: some View {
        let q = form.query
        let problems = CompareLinks.validate(q, today: today)
        let sites = CompareStores.sites()
        let links = problems.isEmpty ? CompareLinks.buildLinks(q.kind, q, sites[q.kind] ?? [], today: today) : []
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "Flights and hotels", subtitle: "Open travel sites with your trip filled in", icon: "airplane")
                if !NetState.shared.up { Text("You are offline. Prices and the travel sites need internet. Your search is kept, so you can fill it in now and open the sites when you are back online.").font(.footnote).foregroundStyle(Brand.gold) }
                SegmentedTabs(labels: ["Flights", "Hotels"], selected: form.kind == .flights ? "Flights" : "Hotels") { form.kind = $0 == "Flights" ? .flights : .hotels; form.opened = [] }
                formCard(q, problems)
                if !decoy { CompareLiveCard(q: q, data: data, links: links, problems: problems) }
                if !recent.isEmpty { recentCard }
                Button { moreSites.toggle() } label: {
                    Text(moreSites || decoy ? "Hide the websites list" : "Open websites yourself").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                        .frame(maxWidth: .infinity, minHeight: Space.minTouch).overlay(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1))
                }.buttonStyle(.plain).accessibilityIdentifier("compare-open-websites")
                if moreSites || decoy { websites(q, problems, links) }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .task { await load() }
        .onChange(of: nav.compareRequest == nil) { _, _ in Task { await applyRequest() } }
        .sheet(item: $picker) { p in
            if let d = data {
                switch p {
                case .from: AirportPickerSheet(data: d, title: "From") { a in var n = form.query; n.from = a.iata; n.fromCc = a.cc; set(n) }
                case .to: AirportPickerSheet(data: d, title: "To") { a in var n = form.query; n.to = a.iata; n.toCc = a.cc; set(n) }
                case .dest: CityPickerSheet(data: d) { name, full in var n = form.query; n.destination = name; n.destinationFull = full; set(n) }
                }
            }
        }
    }

    private func set(_ n: CompareQuery) { if n != form.query { form.set(n) } }

    // ---- starting values: a request from a Place or the Planner wins, else the active trip (only the first time the page opens) ----

    private func load() async {
        if data == nil { data = await Task.detached { CompareStores.data() }.value }
        recent = cs.history.recent()
        if !decoy { SearchManager.shared.attach(cs) }
        await applyRequest()
    }

    private func lastQuery(_ k: CompareKind) -> CompareQuery? { recent.first { $0.kind == k } }

    private func applyRequest() async {
        guard let d = data else { return }
        if let r = nav.compareRequest {
            nav.compareRequest = nil
            let q: CompareQuery
            switch r {
            case .hotelsInPlace(let id, let name): q = ComparePrefill.hotelsInPlace(id, fallbackName: name, data: d, last: lastQuery(.hotels))
            case .flightsToPlace(let id, _): q = ComparePrefill.flightsToPlace(id, data: d, last: lastQuery(.flights))
            case .fromPlanner(let kind, let cc, let cities, let start, let end, let adults):
                let city = cities.first { !$0.trimmed.isEmpty }
                let s = start.flatMap { $0 >= today ? $0 : nil }
                let e: Int64? = { if let s, let e = end, e > s { return e }; return nil }()
                var base = ComparePrefill.flightsToCity(city ?? "", cc: cc.uppercased(), data: d, last: lastQuery(.flights))
                if base.to.isEmpty, let a = d.airports.filter({ $0.cc.caseInsensitiveCompare(cc) == .orderedSame }).max(by: { $0.rank < $1.rank }) { base.to = a.iata; base.toCc = a.cc }
                base.depart = s; base.ret = e; base.adults = min(max(adults, 1), 9)
                let name = city ?? (Locale(identifier: "en").localizedString(forRegionCode: cc.uppercased()) ?? cc.uppercased())
                let c = CompareSearch.cities(name, d.cities, limit: 3).first { $0.cc.caseInsensitiveCompare(cc) == .orderedSame }
                var hq = CompareQuery(.hotels, adults: base.adults, destination: c?.name ?? name, destinationFull: c?.full ?? name, checkIn: s)
                if let s, let e, e - s <= Int64(CompareLinks.maxNights) { hq.checkOut = e }
                if kind == .flights { form.hotels = hq; q = base } else { form.flights = base; q = hq }
            }
            form.set(q); form.initialised = true
        } else if !form.initialised {
            form.initialised = true
            let trip = trips.active(today: tripToday())
            var hints: [FlightHint] = []
            if !decoy {
                for e in plan.events where (plan.extra(e.id).type ?? PlanType.guess(e.title)) == .flight {
                    let c = Calendar.current.dateComponents([.year, .month, .day], from: Date(timeIntervalSince1970: Double(e.timeMillis) / 1000))
                    let day = CDate.make(c.year ?? 1970, c.month ?? 1, c.day ?? 1)
                    if let t = trip {
                        if let s = t.startDay, day < s - 1 { continue }
                        if let en = t.endDay, day > en { continue }
                    }
                    hints.append(FlightHint(title: e.title, place: e.placeName, date: day))
                }
            }
            form.flights = ComparePrefill.flights(trip: trip, flights: hints, last: lastQuery(.flights), data: d, today: today)
            form.hotels = ComparePrefill.hotels(trip: trip, last: lastQuery(.hotels), data: d, today: today)
            form.opened = []
        }
    }

    // ---- the form ----

    private func formCard(_ q: CompareQuery, _ problems: [CompareProblem]) -> some View {
        BrandCard(title: q.kind == .flights ? "Your flight" : "Your stay") {
            VStack(spacing: Space.s) {
                if q.kind == .flights {
                    fieldRow("From", data?.airport(q.from)?.label ?? (q.from.isEmpty ? nil : q.from), "Choose an airport or city", id: "compare-from") { picker = .from }
                    fieldRow("To", data?.airport(q.to)?.label ?? (q.to.isEmpty ? nil : q.to), "Choose an airport or city", id: "compare-to") { picker = .to }
                    Button { var n = q; n.from = q.to; n.to = q.from; n.fromCc = q.toCc; n.toCc = q.fromCc; set(n) } label: { Label("Swap From and To", systemImage: "arrow.up.arrow.down") }
                        .buttonStyle(.plain).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("compare-swap")
                    dateRow("Departure", q.depart, min: today, id: "compare-depart", clearable: false) { d in var n = q; n.depart = d; if let r = n.ret, d.map({ r < $0 }) == true { n.ret = nil }; set(n) }
                    dateRow("Return (optional)", q.ret, min: q.depart ?? today, id: "compare-return", clearable: true, emptyText: "One way") { d in var n = q; n.ret = d; set(n) }
                    stepper("Adults", q.adults) { var n = q; n.adults = $0; set(n) }
                } else {
                    fieldRow("Destination", q.destinationFull.trimmed.isEmpty ? (q.destination.isEmpty ? nil : q.destination) : q.destinationFull, "Choose a city or place", id: "compare-destination") { picker = .dest }
                    dateRow("Check-in", q.checkIn, min: today, id: "compare-checkin", clearable: false) { d in
                        var n = q; n.checkIn = d
                        if let d { if let o = q.checkOut, o > d {} else { n.checkOut = d + 1 } }
                        set(n)
                    }
                    dateRow("Check-out", q.checkOut, min: (q.checkIn ?? today - 1) + 1, id: "compare-checkout", clearable: false) { d in var n = q; n.checkOut = d; set(n) }
                    if let i = q.checkIn, let o = q.checkOut, o > i { Text("\(CompareLinks.nights(q)) night\(CompareLinks.nights(q) == 1 ? "" : "s")").font(.footnote).foregroundStyle(Brand.muted) }
                    stepper("Guests", q.adults) { var n = q; n.adults = $0; set(n) }
                }
                if problems.isEmpty { Text("Ready. Prices appear below, or tap Open websites yourself.").font(.footnote).foregroundStyle(Brand.muted).frame(maxWidth: .infinity, alignment: .leading) }
                else { ForEach(problems, id: \.message) { Text($0.message).font(.footnote).foregroundStyle(Brand.danger).frame(maxWidth: .infinity, alignment: .leading) } }
            }
        }
    }

    private func fieldRow(_ label: String, _ value: String?, _ placeholder: String, id: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 2) {
                Text(label).font(.caption).foregroundStyle(Brand.muted)
                Text(value ?? placeholder).font(.body.weight(value == nil ? .regular : .semibold)).foregroundStyle(value == nil ? Brand.muted : Brand.ivory).lineLimit(2).multilineTextAlignment(.leading)
            }
            .padding(.horizontal, Space.m).padding(.vertical, Space.s).frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
            .background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 16)).overlay(RoundedRectangle(cornerRadius: 16).stroke(Brand.gold.opacity(0.35), lineWidth: 1))
            .contentShape(Rectangle())
        }.buttonStyle(.plain).accessibilityIdentifier(id).accessibilityLabel(label).accessibilityValue(value ?? placeholder)
    }

    private func date(_ day: Int64) -> Date {
        let c = ExpiryLogic.civil(fromEpochDay: day)
        return Calendar.current.date(from: DateComponents(year: c.year, month: c.month, day: c.day, hour: 12)) ?? Date()
    }
    private func day(_ d: Date) -> Int64 { let c = Calendar.current.dateComponents([.year, .month, .day], from: d); return CDate.make(c.year ?? 1970, c.month ?? 1, c.day ?? 1) }

    private func dateRow(_ label: String, _ value: Int64?, min: Int64, id: String, clearable: Bool, emptyText: String = "Choose a date", onChange: @escaping (Int64?) -> Void) -> some View {
        HStack(spacing: Space.s) {
            if let v = value {
                DatePicker(label, selection: Binding(get: { date(v) }, set: { onChange(day($0)) }), in: date(min)..., displayedComponents: .date)
                    .foregroundStyle(Brand.ivory).tint(Brand.gold).accessibilityIdentifier(id)
                if clearable { Button("Clear") { onChange(nil) }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier(id + "-clear") }
            } else {
                Button { onChange(max(min, today)) } label: {
                    HStack { Text(label).foregroundStyle(Brand.ivory); Spacer(); Text(emptyText).foregroundStyle(Brand.gold).fontWeight(.semibold) }
                        .frame(maxWidth: .infinity, minHeight: Space.minTouch).contentShape(Rectangle())
                }.buttonStyle(.plain).accessibilityIdentifier(id)
            }
        }.frame(minHeight: Space.minTouch)
    }

    private func stepper(_ label: String, _ value: Int, _ onChange: @escaping (Int) -> Void) -> some View {
        HStack {
            Text("\(label): \(value)").foregroundStyle(Brand.ivory)
            Spacer()
            Button { onChange(value - 1) } label: { Text("-").font(.title3.weight(.bold)).frame(width: 48, height: 48) }.disabled(value <= 1).accessibilityLabel("Fewer \(label.lowercased())").accessibilityIdentifier("compare-fewer")
            Button { onChange(value + 1) } label: { Text("+").font(.title3.weight(.bold)).frame(width: 48, height: 48) }.disabled(value >= CompareLinks.maxAdults).accessibilityLabel("More \(label.lowercased())").accessibilityIdentifier("compare-more")
        }.buttonStyle(.bordered).tint(Brand.gold)
    }

    private var recentCard: some View {
        BrandCard(title: "Recent searches") {
            ForEach(Array(recent.enumerated()), id: \.offset) { _, r in
                Button { form.set(r) } label: {
                    Text((r.kind == .flights ? "Flights: " : "Hotels: ") + r.summary()).font(.subheadline).foregroundStyle(Brand.ivory).frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading).contentShape(Rectangle())
                }.buttonStyle(.plain)
            }
        }
    }

    // ---- "Open websites yourself": one link per site, opened one at a time, only when tapped ----

    @ViewBuilder private func websites(_ q: CompareQuery, _ problems: [CompareProblem], _ links: [CompareLink]) -> some View {
        if !problems.isEmpty || links.isEmpty {
            Text(problems.isEmpty ? "Loading the list of sites..." : "Fill in the boxes above and the sites appear here.").font(.footnote).foregroundStyle(Brand.muted)
        } else {
            let next = links.first { !form.opened.contains($0.name) }
            BrandCard {
                Text("Each site opens in your browser, one at a time, only when you tap. The price on the site is the one that counts.").font(.footnote).foregroundStyle(Brand.muted)
                if let n = next {
                    Button { open(n, q) } label: { Text("Open the next one: \(n.name)").lineLimit(2) }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("compare-open-next")
                } else { Text("You opened every site on this list.").foregroundStyle(Brand.ivory) }
                Text("\(form.opened.count) of \(links.count) opened").font(.footnote).foregroundStyle(Brand.muted)
            }
            ForEach(["Travel sites", "Airlines", "Hotel chains"], id: \.self) { section in
                let l = links.filter { $0.section == section }
                if !l.isEmpty {
                    BrandSectionTitle(text: section).frame(maxWidth: .infinity, alignment: .leading)
                    ForEach(Array(l.enumerated()), id: \.offset) { _, link in
                        BrandCard {
                            HStack(spacing: Space.m) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(link.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                                    Text(link.note + (form.opened.contains(link.name) ? " (opened)" : "")).font(.footnote).foregroundStyle(Brand.muted)
                                }
                                Spacer(minLength: 0)
                                Button(form.opened.contains(link.name) ? "Open again" : "Open") { open(link, q) }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("compare-link-" + link.name)
                            }
                        }
                    }
                }
            }
            Text("Some sites open on their home page. Type your trip there.").font(.footnote).foregroundStyle(Brand.muted)
        }
    }

    private func open(_ l: CompareLink, _ q: CompareQuery) {
        guard CompareLinks.isSafeUrl(l.url), let u = URL(string: l.url) else { return }
        model.expectExternal()
        UIApplication.shared.open(u)
        form.opened.insert(l.name)
        cs.history.add(q); recent = cs.history.recent()
    }
}

/// Opens one address in the browser, only because the traveller tapped (used by the result rows).
func openCompareLink(_ model: AppModel, _ url: String) {
    guard CompareLinks.isSafeUrl(url), let u = URL(string: url) else { return }
    model.expectExternal()
    UIApplication.shared.open(u)
}

struct AirportPickerSheet: View {
    let data: CompareData
    let title: String
    let pick: (Airport) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    var body: some View {
        NavigationStack {
            List {
                let hits = CompareSearch.airports(text, data.airports)
                if text.trimmed.count < 2 { Text("Type at least 2 letters, for example Mumbai, Bombay or DXB.").font(.footnote).foregroundStyle(Brand.muted) }
                else if hits.isEmpty { Text("No airport found. Try the city name or the 3-letter code.").font(.footnote).foregroundStyle(Brand.muted) }
                ForEach(hits, id: \.iata) { a in
                    Button { pick(a); dismiss() } label: {
                        VStack(alignment: .leading, spacing: 2) { Text(a.label).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory); Text("\(a.name), \(a.country)").font(.footnote).foregroundStyle(Brand.muted) }
                            .frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading).contentShape(Rectangle())
                    }.accessibilityIdentifier("airport-" + a.iata)
                }
            }
            .searchable(text: $text, placement: .navigationBarDrawer(displayMode: .always), prompt: "City, airport or code")
            .navigationTitle(title).navigationBarTitleDisplayMode(.inline).brandPage()
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }
    }
}

struct CityPickerSheet: View {
    let data: CompareData
    let pick: (String, String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    var body: some View {
        NavigationStack {
            List {
                let hits = CompareSearch.cities(text, data.cities)
                if text.trimmed.count < 2 { Text("Type at least 2 letters, for example Goa, Manali or Lisbon.").font(.footnote).foregroundStyle(Brand.muted) }
                ForEach(Array(hits.enumerated()), id: \.offset) { _, c in
                    Button { pick(c.name, c.full); dismiss() } label: {
                        VStack(alignment: .leading, spacing: 2) { Text(c.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory); Text(c.whereText.isEmpty ? c.country : c.whereText).font(.footnote).foregroundStyle(Brand.muted) }
                            .frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading).contentShape(Rectangle())
                    }
                }
                if text.trimmed.count >= 2 {
                    Button { pick(text.trimmed, text.trimmed); dismiss() } label: { Text("Use \"\(text.trimmed)\" as typed").foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
                }
            }
            .searchable(text: $text, placement: .navigationBarDrawer(displayMode: .always), prompt: "City or place")
            .navigationTitle("Destination").navigationBarTitleDisplayMode(.inline).brandPage()
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }
    }
}
