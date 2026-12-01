import SwiftUI
import TravelMateCore

// Explore > Planner, the same as Android (docs/NAVIGATION.md "Planner"): one card of compact rows (each opens a small picker), a gold "Create my trip plan"
// button, then an editable day-by-day result with labelled ESTIMATES, "Save the plan offline", and a PDF. Built on PlanBuilder (a port of Android's PlanBuilder.kt).

private enum PlannerSheet: String, Identifiable { case destination, dates, travellers, budget, food, interests; var id: String { rawValue } }

struct ExplorePlannerView: View {
    var initialCountry: String? = nil
    @Environment(PlanStore.self) private var planStore
    @Environment(StayStore.self) private var stays
    @Environment(CountryService.self) private var countryService
    @Environment(RateStore.self) private var rates
    @Environment(SavedPlansStore.self) private var saved
    @Environment(TripsModel.self) private var tripsModel
    @Environment(ExpenseStore.self) private var expenseStore

    @State private var prefs = PlanBuilder.Prefs(country: "")
    @State private var citiesText = ""
    @State private var useDates = false
    @State private var budgetText = ""
    @State private var sheet: PlannerSheet?
    @State private var built: PlanBuilder.Built?
    @State private var days: [PlanBuilder.PlanDay] = []
    @State private var status = ""
    @State private var noteFor: NoteTarget?
    @State private var addText: [Int: String] = [:]
    @State private var pdfURL: URL?
    @State private var seeded = false

    struct NoteTarget: Identifiable { let day: Int; let stop: Int; var id: String { "\(day)-\(stop)" } }

    private var planner: TripPlanner { BundledPlanner.shared }
    private func countryName(_ iso: String) -> String { Locale(identifier: "en").localizedString(forRegionCode: iso.uppercased()) ?? iso.uppercased() }
    private var home: String? { let h = rates.homeCurrency.uppercased(); return h != "USD" && CurrencyLogic.isCode(h) && TripPlanner.convert(1.0, to: h, rates: rates.rates) != nil ? h : nil }
    private func usd(_ v: Double) -> String { TripPlanner.usdText(v) }
    private func both(_ v: Double) -> String {
        guard let h = home, let conv = TripPlanner.convert(v, to: h, rates: rates.rates) else { return usd(v) }
        return usd(v) + " (about \(CurrencyLogic.format(conv, code: h)) \(h))"
    }
    private func nowMs() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    private var visited: [String] {
        var out: [String] = []
        for c in ([countryService.current] + stays.stays.map { Optional($0.country) }).compactMap({ $0?.lowercased() }) where c.count == 2 && !out.contains(c) { out.append(c) }
        return out
    }

    // MARK: dates (kept as UTC midnight so a day never shifts with the time zone)

    private func utcDay(_ local: Date) -> Date {
        let c = Calendar.current.dateComponents([.year, .month, .day], from: local)
        return PlanBuilder.utc.date(from: c) ?? local
    }
    private func localDay(_ utc: Date) -> Date {
        let c = PlanBuilder.utc.dateComponents([.year, .month, .day], from: utc)
        return Calendar.current.date(from: c) ?? utc
    }
    private func shortDate(_ d: Date) -> String { let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = TimeZone(identifier: "UTC"); f.dateFormat = "d MMM yyyy"; return f.string(from: d) }

    // MARK: body

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Space.between) {
                BrandHeader(title: "Trip Planner", subtitle: "Create a day-by-day plan with cost", icon: "map")
                rowsCard
                Button("Create my trip plan") { create() }.buttonStyle(GoldButtonStyle()).disabled(prefs.country.isEmpty).accessibilityIdentifier("planner-create")
                if !status.isEmpty { Text(status).font(.footnote).foregroundStyle(Brand.ivory).accessibilityIdentifier("planner-status") }
                if let b = built { result(b) }
                NavigationLink { TripPlannerView(initialCountry: prefs.country) } label: {
                    HStack { Image(systemName: "sparkles").foregroundStyle(Brand.gold); Text("More: make it fit me with AI, saved plans (\(saved.plans.count))").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).multilineTextAlignment(.leading); Spacer(); Image(systemName: "chevron.right").foregroundStyle(Brand.muted) }
                        .padding(Space.card).frame(minHeight: Space.minTouch).background(Brand.card, in: RoundedRectangle(cornerRadius: Space.corner))
                }.buttonStyle(.plain).accessibilityIdentifier("planner-more")
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .onAppear { seed() }
        .sheet(item: $sheet) { s in sheetBody(s) }
        .sheet(item: $noteFor) { t in NoteSheet(initial: days[safe: t.day]?.stops[safe: t.stop]?.note ?? "") { text in
            if let d = days[safe: t.day] { days[t.day] = PlanBuilder.setNote(d, t.stop, text) } } }
    }

    private func seed() {
        if seeded { return }; seeded = true
        let start = initialCountry.flatMap { c in c.isEmpty ? nil : c.lowercased() } ?? visited.first(where: { planner.has($0) }) ?? "vn"
        prefs.country = planner.has(start) ? start : (planner.countries().first ?? "vn")
    }

    // MARK: input rows

    private var rowsCard: some View {
        VStack(spacing: 0) {
            row("mappin.and.ellipse", "Destination", countryName(prefs.country) + (prefs.cities.isEmpty ? "" : ": " + prefs.cities.joined(separator: ", ")), id: "dest") { sheet = .destination }
            row("calendar", "Travel dates", prefs.start != nil && prefs.end != nil ? "\(shortDate(prefs.start!)) to \(shortDate(prefs.end!)) (\(prefs.tripDays) days)" : "\(prefs.days) days", id: "dates") { useDates = prefs.start != nil; sheet = .dates }
            row("person.2", "Travellers", "\(prefs.adults) adult\(prefs.adults == 1 ? "" : "s")" + (prefs.children > 0 ? ", \(prefs.children) child\(prefs.children == 1 ? "" : "ren")" : ""), id: "travellers") { sheet = .travellers }
            menuRow("briefcase", "Purpose", prefs.purpose, PlanBuilder.PURPOSES, id: "purpose") { prefs.purpose = $0 }
            row("banknote", "Budget", budgetValue, id: "budget") { sheet = .budget }
            menuRow("bed.double", "Stay", prefs.stay, PlanBuilder.STAYS, id: "stay") { prefs.stay = $0 }
            row("fork.knife", "Food", prefs.food.isEmpty ? "No preference" : PlanBuilder.Food.allCases.filter { prefs.food.contains($0) }.map { $0.label }.joined(separator: ", "), id: "food") { sheet = .food }
            menuRow("figure.walk", "Pace", prefs.pace.label, PlanBuilder.Pace.allCases.map { $0.label }, id: "pace") { v in prefs.pace = PlanBuilder.Pace.allCases.first { $0.label == v } ?? .BALANCED }
            row("heart", "Interests", prefs.interests.isEmpty ? "Anything" : PlanBuilder.Interest.allCases.filter { prefs.interests.contains($0) }.map { $0.label }.joined(separator: ", "), id: "interests") { sheet = .interests }
            menuRow("bus", "Transport", prefs.transport.label, PlanBuilder.Transport.allCases.map { $0.label }, id: "transport", last: true) { v in prefs.transport = PlanBuilder.Transport.allCases.first { $0.label == v } ?? .PUBLIC }
        }
        .background(Brand.card, in: RoundedRectangle(cornerRadius: Space.corner)).overlay(RoundedRectangle(cornerRadius: Space.corner).stroke(Brand.gold.opacity(0.16), lineWidth: 1))
    }

    private var budgetValue: String {
        guard let b = prefs.budgetUsd else { return "Not set" }
        let amount = home.flatMap { h in TripPlanner.convert(b, to: h, rates: rates.rates).map { CurrencyLogic.format($0, code: h) + " " + h } } ?? usd(b)
        return amount + (prefs.budgetPerPerson ? " per person" : " total")
    }

    private func rowLabel(_ icon: String, _ title: String, _ value: String, last: Bool) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: Space.m) {
                Image(systemName: icon).foregroundStyle(Brand.gold).frame(width: 26)
                Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                Spacer(minLength: Space.s)
                Text(value).font(.subheadline).foregroundStyle(Brand.muted).lineLimit(1).truncationMode(.tail)
                Image(systemName: "chevron.right").font(.caption).foregroundStyle(Brand.muted)
            }.padding(.horizontal, Space.card).frame(minHeight: Space.minTouch).contentShape(Rectangle())
            if !last { Divider().overlay(Brand.gold.opacity(0.12)).padding(.leading, Space.card + 26 + Space.m) }
        }
    }
    private func row(_ icon: String, _ title: String, _ value: String, id: String, last: Bool = false, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { rowLabel(icon, title, value, last: last) }.buttonStyle(.plain).accessibilityIdentifier("planner-row-" + id)
    }
    private func menuRow(_ icon: String, _ title: String, _ value: String, _ options: [String], id: String, last: Bool = false, _ pick: @escaping (String) -> Void) -> some View {
        Menu { ForEach(options, id: \.self) { o in Button(o) { pick(o) } } } label: { rowLabel(icon, title, value, last: last) }.accessibilityIdentifier("planner-row-" + id)
    }

    // MARK: pickers

    @ViewBuilder private func sheetBody(_ s: PlannerSheet) -> some View {
        switch s {
        case .destination:
            PickerSheet(title: "Destination") {
                Menu {
                    ForEach(planner.countries().sorted { countryName($0) < countryName($1) }, id: \.self) { c in Button(countryName(c)) { prefs.country = c } }
                } label: { HStack { Text(countryName(prefs.country)).foregroundStyle(Brand.ivory); Spacer(); Image(systemName: "chevron.up.chevron.down").foregroundStyle(Brand.gold) }.padding(Space.m).frame(minHeight: Space.minTouch).background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 14)) }
                Text("Cities (optional, separated by commas)").font(.footnote).foregroundStyle(Brand.muted)
                TextField("Hanoi, Saigon", text: $citiesText).brandField().foregroundStyle(Brand.ivory).autocorrectionDisabled()
                    .onChange(of: citiesText) { _, t in prefs.cities = t.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty } }
                Text("The plan is the bundled route for the country. Cities you type are shown in your plan and PDF.").font(.footnote).foregroundStyle(Brand.muted)
            }
        case .dates:
            PickerSheet(title: "Travel dates") {
                Toggle("I know my dates", isOn: $useDates).tint(Brand.gold).foregroundStyle(Brand.ivory)
                    .onChange(of: useDates) { _, on in
                        if on { let s = prefs.start ?? utcDay(Date()); prefs.start = s; prefs.end = prefs.end ?? PlanBuilder.addDays(s, max(prefs.days - 1, 0)) } else { prefs.start = nil; prefs.end = nil }
                    }
                if useDates {
                    DatePicker("Departure", selection: Binding(get: { localDay(prefs.start ?? utcDay(Date())) }, set: { prefs.start = utcDay($0); if let e = prefs.end, e < prefs.start! { prefs.end = prefs.start } }), displayedComponents: .date).foregroundStyle(Brand.ivory)
                    DatePicker("Return", selection: Binding(get: { localDay(prefs.end ?? prefs.start ?? utcDay(Date())) }, set: { prefs.end = max(utcDay($0), prefs.start ?? utcDay($0)) }), in: localDay(prefs.start ?? utcDay(Date()))..., displayedComponents: .date).foregroundStyle(Brand.ivory)
                    Text("\(prefs.tripDays) days (the planner covers 1 to \(TripPlanner.maxDays)).").font(.footnote).foregroundStyle(Brand.muted)
                } else {
                    Stepper("Number of days: \(prefs.days)", value: $prefs.days, in: TripPlanner.minDays...TripPlanner.maxDays).foregroundStyle(Brand.ivory)
                }
            }
        case .travellers:
            PickerSheet(title: "Travellers") {
                Stepper("Adults: \(prefs.adults)", value: $prefs.adults, in: 1...15).foregroundStyle(Brand.ivory)
                Stepper("Children: \(prefs.children)", value: $prefs.children, in: 0...10).foregroundStyle(Brand.ivory)
                Text("The bundled cost tables have no child prices, so children are counted like adults in the estimate.").font(.footnote).foregroundStyle(Brand.muted)
            }
        case .budget:
            PickerSheet(title: "Budget") {
                let cur = home ?? "USD"
                Text("Amount in \(cur) (leave empty for no budget)").font(.footnote).foregroundStyle(Brand.muted)
                TextField("0", text: $budgetText).keyboardType(.decimalPad).brandField().foregroundStyle(Brand.ivory)
                    .onChange(of: budgetText) { _, t in
                        let v = Double(t.replacingOccurrences(of: ",", with: ".").trimmingCharacters(in: .whitespaces))
                        if let v, v > 0 { let r = home.flatMap { TripPlanner.convert(1.0, to: $0, rates: rates.rates) } ?? 1.0; prefs.budgetUsd = v / r } else { prefs.budgetUsd = nil }
                    }
                Picker("Budget is", selection: $prefs.budgetPerPerson) { Text("Total").tag(false); Text("Per person").tag(true) }.pickerStyle(.segmented)
                if home == nil { Text("No home-currency rate is saved, so amounts are in US dollars.").font(.footnote).foregroundStyle(Brand.muted) }
            }
        case .food:
            PickerSheet(title: "Food") {
                FlowLayout(spacing: 8) {
                    ForEach(PlanBuilder.Food.allCases, id: \.self) { f in
                        BrandChip(text: f.label, selected: prefs.food.contains(f)) { if prefs.food.contains(f) { prefs.food.remove(f) } else { prefs.food.insert(f) } }
                    }
                }
                Text("Food choices only add notes to your plan. They never change the prices.").font(.footnote).foregroundStyle(Brand.muted)
            }
        case .interests:
            PickerSheet(title: "Interests") {
                FlowLayout(spacing: 8) {
                    ForEach(PlanBuilder.Interest.allCases, id: \.self) { i in
                        BrandChip(text: i.label, selected: prefs.interests.contains(i)) { if prefs.interests.contains(i) { prefs.interests.remove(i) } else { prefs.interests.insert(i) } }
                    }
                }
                Text("Interests choose which extra things to list first.").font(.footnote).foregroundStyle(Brand.muted)
            }
        }
    }

    // MARK: result

    private func create() {
        status = ""
        var p = prefs; p.cities = prefs.cities
        guard let b = PlanBuilder.build(p, planner: planner) else { built = nil; days = []; status = "There is no built-in plan for \(countryName(p.country)) yet."; return }
        built = b; days = b.days; addText = [:]
    }

    @ViewBuilder private func result(_ b: PlanBuilder.Built) -> some View {
        let name = countryName(b.prefs.country)
        BrandCard(title: b.title) {
            Text("Best for: \(b.bestFor)").foregroundStyle(Brand.ivory)
            Text(b.source).font(.footnote).foregroundStyle(Brand.muted)
        }.accessibilityIdentifier("planner-result")
        BrandSectionTitle(text: "Day by day")
        ForEach(Array(days.enumerated()), id: \.offset) { i, d in dayCard(i, d, name: name) }
        if let e = PlanBuilder.estimate(b, planner: planner) {
            BrandCard(title: "Estimated expenses") {
                Text("ESTIMATES").font(.caption.weight(.bold)).foregroundStyle(Brand.gold)
                Text("Total for \(b.prefs.travellers): \(both(e.totalUsd))").font(.headline).foregroundStyle(Brand.goldBright)
                Text("Per day: \(both(e.perDayUsd))").foregroundStyle(Brand.ivory)
                Text("Stay \(usd(e.byGroup.stay)) · Food \(usd(e.byGroup.food)) · Transport \(usd(e.byGroup.transport)) · Activities \(usd(e.byGroup.activities))").font(.footnote).foregroundStyle(Brand.ivory)
                if let c = PlanBuilder.budgetCheck(e.totalUsd, b.prefs) { Text(c).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory) }
                Text("Rough mid-range estimates from the bundled tables. They are not changed by Stay or Pace. Flights are not included. Confirm prices before you pay.").font(.footnote).foregroundStyle(Brand.muted)
            }
        }
        if !b.foodNotes.isEmpty { BrandCard(title: "Food notes") { ForEach(b.foodNotes, id: \.self) { Text($0).font(.footnote).foregroundStyle(Brand.ivory) } } }
        if !b.extras.isEmpty { BrandCard(title: "More things to do") { ForEach(b.extras, id: \.self) { Text($0).font(.footnote).foregroundStyle(Brand.ivory).padding(.vertical, 2) } } }
        if !b.tips.isEmpty { BrandCard(title: "Tips") { ForEach(b.tips, id: \.self) { Text("\u{2022}  " + $0).font(.footnote).foregroundStyle(Brand.ivory) } } }
        VStack(spacing: Space.s) {
            Button("Save the plan offline") { saveOffline(b, name: name) }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("planner-save")
            Button("Save as my trip") { saveTrip(b, name: name) }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("planner-save-trip")
            HStack(spacing: Space.s) {
                Button("Make PDF") { pdfURL = makePdf(b, name: name); status = pdfURL == nil ? "The PDF could not be made." : "PDF ready. Use Share PDF." }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("planner-pdf")
                if let u = pdfURL { ShareLink(item: u) { Text("Share PDF").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).padding(.horizontal, 16).frame(minHeight: 40).background(Brand.softCard, in: Capsule()) }.accessibilityIdentifier("planner-share-pdf") }
            }
        }
    }

    private func dayCard(_ i: Int, _ d: PlanBuilder.PlanDay, name: String) -> some View {
        BrandCard {
            Text("Day \(i + 1): \(d.title)" + (d.date.map { " (\(shortDate($0)))" } ?? "")).font(.headline).foregroundStyle(Brand.ivory)
            ForEach(Array(d.stops.enumerated()), id: \.offset) { n, s in
                VStack(alignment: .leading, spacing: 2) {
                    Text("\(s.time): \(s.text)").foregroundStyle(Brand.ivory).font(.subheadline)
                    if !s.note.isEmpty { Text("Note: \(s.note)").font(.footnote).foregroundStyle(Brand.gold) }
                    HStack(spacing: 0) {
                        stopButton("arrow.up", "Move up") { days[i] = PlanBuilder.moveStop(days[i], n, -1) }
                        stopButton("arrow.down", "Move down") { days[i] = PlanBuilder.moveStop(days[i], n, 1) }
                        stopButton("note.text", "Note") { noteFor = NoteTarget(day: i, stop: n) }
                        stopButton("trash", "Remove") { days[i] = PlanBuilder.removeStop(days[i], n) }
                        Spacer(minLength: 0)
                    }
                }.padding(.vertical, 2)
            }
            Text(d.getAround).font(.footnote).foregroundStyle(Brand.muted)
            Text("Estimate: about \(usd(d.costPerPersonUsd)) per person").font(.footnote).foregroundStyle(Brand.muted)
            HStack {
                TextField("Add a stop", text: Binding(get: { addText[i] ?? "" }, set: { addText[i] = $0 })).brandField().foregroundStyle(Brand.ivory)
                Button("Add") { days[i] = PlanBuilder.addStop(days[i], addText[i] ?? ""); addText[i] = "" }.buttonStyle(SoftButtonStyle())
            }
            Button("Add to my Plan") { addToPlan(i, d, name: name) }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
        }
    }

    private func stopButton(_ icon: String, _ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { Image(systemName: icon).font(.subheadline).foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: 40).contentShape(Rectangle()) }.buttonStyle(.plain).accessibilityLabel(label)
    }

    // MARK: actions

    private func addToPlan(_ i: Int, _ d: PlanBuilder.PlanDay, name: String) {
        guard let date = d.date else { status = "Set your travel dates first, then each day can go into My plan."; return }
        let c = PlanBuilder.utc.dateComponents([.year, .month, .day], from: date)
        guard let y = c.year, let m = c.month, let dd = c.day, let epoch = ExpiryLogic.epochDay(year: y, month: m, day: dd), let ms = PlanTime.toMillis(epochDay: epoch, time: "09:00") else { return }
        let notes = d.stops.map { "\($0.time): \($0.text)" + ($0.note.isEmpty ? "" : " (\($0.note))") }.joined(separator: "\n")
        planStore.add(title: "\(name) day \(i + 1): \(d.title)", timeMillis: ms, notes: notes)
        status = "Added day \(i + 1) to your Plan."
    }

    private func saveOffline(_ b: PlanBuilder.Built, name: String) {
        let text = PlanBuilder.text(b, days: days, countryName: name, planner: planner) { both($0) }
        saved.add(SavedPlan(id: 0, country: b.prefs.country, title: "\(name), \(days.count) days", days: days.count, travellers: b.prefs.travellers, ai: false, text: text, savedAt: nowMs()))
        status = saved.saveFailed ? "Could not save on this phone." : "Saved. It works offline. Find it under More > Saved plans."
    }

    /// Makes a Trip from the plan's country, cities, dates and travellers (it becomes the active trip when it is the first).
    private func saveTrip(_ b: PlanBuilder.Built, name: String) {
        func epoch(_ d: Date?) -> Int64? {
            guard let d else { return nil }
            let c = PlanBuilder.utc.dateComponents([.year, .month, .day], from: d)
            guard let y = c.year, let m = c.month, let dd = c.day else { return nil }
            return ExpiryLogic.epochDay(year: y, month: m, day: dd).map { Int64($0) }
        }
        let p = b.prefs
        let t = Trip(id: tripsModel.store.newId(), name: p.cities.isEmpty ? name : "\(name): " + p.cities.joined(separator: ", "), country: p.country, cities: p.cities,
                     startDay: epoch(p.start), endDay: epoch(p.end), plannedDays: days.count, adults: p.adults, children: p.children, purpose: TripPurpose.of(p.purpose))
        tripsModel.save(t, plan: planStore, ledgers: expenseStore.ledgers, expenses: expenseStore.expenses)
        status = "Saved as a trip. Find it under Trip."
    }

    private func makePdf(_ b: PlanBuilder.Built, name: String) -> URL? {
        let secs = PlanBuilder.sections(b, days: days, countryName: name, planner: planner) { both($0) }
        let f = FileManager.default.temporaryDirectory.appendingPathComponent("Travel Buddy trip plan.pdf")
        let page = CGRect(x: 0, y: 0, width: 595, height: 842); let r = UIGraphicsPDFRenderer(bounds: page)
        let data = r.pdfData { ctx in
            var y: CGFloat = 50; ctx.beginPage()
            func draw(_ s: String, _ font: UIFont) { let h = font.lineHeight + 2; if y + h > page.height - 50 { ctx.beginPage(); y = 50 }; (s as NSString).draw(at: CGPoint(x: 50, y: y), withAttributes: [.font: font]); y += h }
            draw("Travel Buddy trip plan", .boldSystemFont(ofSize: 20)); y += 6
            for s in secs { y += 8; draw(s.title, .boldSystemFont(ofSize: 14)); for l in s.lines { for w in TripSheet.wrap(l, width: 85) { draw(w, .systemFont(ofSize: 11)) } } }
        }
        do { try data.write(to: f); return f } catch { return nil }
    }
}

/// A small sheet with a title, content and a Done button.
private struct PickerSheet<Content: View>: View {
    let title: String
    @ViewBuilder var content: () -> Content
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        NavigationStack {
            ScrollView { VStack(alignment: .leading, spacing: Space.m) { content() }.padding(Space.screen) }
                .background(Brand.obsidian.ignoresSafeArea())
                .navigationTitle(title).navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() }.foregroundStyle(Brand.gold).accessibilityIdentifier("picker-done") } }
        }.preferredColorScheme(.dark).presentationDetents([.medium, .large])
    }
}

private struct NoteSheet: View {
    @State var text: String
    let onSave: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    init(initial: String, onSave: @escaping (String) -> Void) { _text = State(initialValue: initial); self.onSave = onSave }
    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: Space.m) {
                TextField("Note for this stop", text: $text, axis: .vertical).lineLimit(2...6).brandField().foregroundStyle(Brand.ivory)
                Spacer()
            }.padding(Space.screen).background(Brand.obsidian.ignoresSafeArea())
            .navigationTitle("Note").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { onSave(text); dismiss() } }
            }
        }.preferredColorScheme(.dark).presentationDetents([.medium])
    }
}

private extension Array {
    subscript(safe i: Int) -> Element? { indices.contains(i) ? self[i] : nil }
}
