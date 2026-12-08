import SwiftUI
import Network
import TravelMateCore

// MARK: the bundled plans and the saved plans

/// The bundled trip plans. The data is docs/ios/planner-plans.json (written by the Android tests), added to the app as a resource by project.yml.
enum BundledPlanner {
    private final class Token {}
    static let shared: TripPlanner = {
        guard let url = Bundle(for: Token.self).url(forResource: "planner-plans", withExtension: "json") ?? Bundle.main.url(forResource: "planner-plans", withExtension: "json"),
              let data = try? Data(contentsOf: url) else { return TripPlanner() }
        return TripPlanner(json: data)
    }()
}

/// The plans the user saved, in a private file on the phone (file protection on, so it is unreadable while the phone is locked).
@Observable
final class SavedPlansStore {
    private(set) var plans: [SavedPlan] = []
    private(set) var saveFailed = false
    private let url: URL

    init(directory: URL) {
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        url = directory.appendingPathComponent("trip_plans.json")
        if let d = try? Data(contentsOf: url) { plans = PlannerStore.decode(String(decoding: d, as: UTF8.self)) }
    }

    private func save() {
        do { try Data(PlannerStore.encode(plans).utf8).write(to: url, options: [.atomic, .completeFileProtection]); saveFailed = false } catch { saveFailed = true }
    }

    func add(_ p: SavedPlan) { plans = PlannerStore.add(plans, p); save() }
    func delete(_ id: Int64) { plans = PlannerStore.delete(plans, id); save() }
    func replaceAll(_ l: [SavedPlan]) { plans = l; save() }
}

/// Whether there is a network right now (used only to word a message, never to block the offline plans).
@Observable
final class PlannerOnline {
    private(set) var online = true
    private let monitor = NWPathMonitor()
    init() {
        monitor.pathUpdateHandler = { [weak self] p in DispatchQueue.main.async { self?.online = p.status == .satisfied } }
        monitor.start(queue: DispatchQueue(label: "tm.planner.net"))
    }
    deinit { monitor.cancel() }
}

// MARK: screen

private struct AiPending { let system: String; let text: String; let removed: [String]; let effMax: Int64; let worstUsd: Double; let saved: Bool }

private struct PlannerChip: View {
    let text: String; let on: Bool; let action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(text).font(.subheadline.weight(.medium))
                .padding(.horizontal, 14).padding(.vertical, 8)
                .foregroundStyle(on ? Brand.ink : Brand.ivory)
                .background(on ? AnyShapeStyle(Brand.goldGradient) : AnyShapeStyle(Brand.cardRaised), in: Capsule())
        }.buttonStyle(.plain)
    }
}

private struct PlannerStepper: View {
    let label: String; let value: Int; let minValue: Int; let maxValue: Int; let onChange: (Int) -> Void
    var body: some View {
        HStack(spacing: 10) {
            Text("\(label): \(value)").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
            Spacer()
            Button("-") { onChange(value - 1) }.disabled(value <= minValue).buttonStyle(.bordered).tint(Brand.gold)
            Button("+") { onChange(value + 1) }.disabled(value >= maxValue).buttonStyle(.bordered).tint(Brand.gold)
        }
    }
}

/// The Trip Planner page of the AI tab: a ready day-by-day plan, things to do and rough costs, all offline; optional AI to fit it to you.
struct TripPlannerView: View {
    /// A country code to start on (from a Destinations page: "See a sample itinerary").
    var initialCountry: String? = nil
    @Environment(AiSettingsStore.self) private var ai
    @Environment(AiGatewayBox.self) private var box
    @Environment(PlanStore.self) private var planStore
    @Environment(StayStore.self) private var stays
    @Environment(CountryService.self) private var countryService
    @Environment(RateStore.self) private var rates
    @Environment(SavedPlansStore.self) private var saved
    @Environment(AppNav.self) private var nav

    @State private var net = PlannerOnline()
    @State private var country = ""
    @State private var days = 5
    @State private var travellers = 1
    @State private var tripType = "Culture"
    @State private var budget = "Medium"
    @State private var open: [Int: Bool] = [:]
    @State private var status = ""
    @State private var viewing: SavedPlan?
    @State private var deleting: SavedPlan?
    @State private var addDayFor: Int?
    @State private var aiPending: AiPending?
    @State private var working = false

    private var planner: TripPlanner { BundledPlanner.shared }
    private func countryName(_ iso: String) -> String { Locale(identifier: "en").localizedString(forRegionCode: iso.uppercased()) ?? iso.uppercased() }

    private var visited: [String] {
        var out: [String] = []
        for c in ([countryService.current] + stays.stays.map { Optional($0.country) }).compactMap({ $0?.lowercased() }) where c.count == 2 && !out.contains(c) { out.append(c) }
        return out
    }
    private var selected: String { country.isEmpty ? (visited.first(where: { planner.has($0) }) ?? visited.first ?? "vn") : country }

    private var home: String? { let h = rates.homeCurrency.uppercased(); return h != "USD" && CurrencyLogic.isCode(h) ? h : nil }
    private func usd(_ v: Double) -> String { TripPlanner.usdText(v) }
    private func both(_ v: Double) -> String {
        guard let h = home, let conv = TripPlanner.convert(v, to: h, rates: rates.rates) else { return usd(v) }
        return usd(v) + " (about \(CurrencyLogic.format(conv, code: h)) \(h))"
    }
    private func plural(_ n: Int) -> String { n > 1 ? "s" : "" }

    private var aiReady: Bool { ai.enabled && ai.hasKey(ai.provider) }

    var body: some View {
        let iso = selected; let name = countryName(iso)
        let plan = planner.forCountry(iso, days: days)
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 12) {
                header
                Text("Works offline. The AI plan note is the only part that needs internet.").font(.footnote).foregroundStyle(Brand.muted)
                Text(planner.honestNote).font(.footnote).foregroundStyle(Brand.muted)
                chooser(iso: iso, name: name)
                if let plan {
                    BrandCard(title: plan.title) {
                        Text("Best for: \(plan.bestFor)").foregroundStyle(Brand.ivory)
                        Text(plan.source + " Last checked \(plan.lastChecked).").font(.footnote).foregroundStyle(Brand.muted)
                    }
                    sectionTitle("Day by day")
                    ForEach(Array(plan.days.enumerated()), id: \.offset) { i, d in dayCard(i, d) }
                    sectionTitle("Things to do here")
                    BrandCard {
                        ForEach(Array(planner.thingsToDo(iso).enumerated()), id: \.offset) { _, t in
                            VStack(alignment: .leading, spacing: 2) {
                                Text(t.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                                Text("\(t.category) · " + (t.costUsd <= 0 ? "free or very cheap" : "about \(usd(t.costUsd))") + " · \(t.note)").font(.footnote).foregroundStyle(Brand.muted)
                            }.padding(.vertical, 2)
                        }
                    }
                    spending(plan)
                    Button("Save this plan") {
                        let text = PlanText.render(plan, travellers: travellers) { both($0) }
                        saved.add(SavedPlan(id: 0, country: iso, title: "\(name), \(plan.days.count) days", days: plan.days.count, travellers: travellers, ai: false, text: text, savedAt: nowMs()))
                        status = saved.saveFailed ? "Could not save on this phone." : "Saved. Find it under Saved plans below."
                    }.buttonStyle(GoldButtonStyle())
                    Button("Compare flights and hotels") { nav.compareRequest = .fromPlanner(kind: .flights, cc: iso, cities: [], start: nil, end: nil, adults: travellers); nav.push("Compare") }      // opened on top of the Planner: Back returns to the Planner, not to the Trip tab
                        .buttonStyle(SoftButtonStyle()).accessibilityIdentifier("planner-compare")
                } else {
                    BrandCard(title: "No built-in plan for \(name) yet") {
                        Text("There is no ready plan for this country in the app yet. \(aiReady ? "You can ask the AI below to make one." : "Pick another country, or turn on AI in Settings to make one.")").foregroundStyle(Brand.ivory)
                    }
                }
                aiCard(iso: iso, name: name)
                if let p = aiPending { pendingCard(p, iso: iso, name: name) }
                if !status.isEmpty { Text(status).font(.footnote).foregroundStyle(Brand.muted) }
                sectionTitle("Saved plans (\(saved.plans.count))")
                if saved.plans.isEmpty { Text("Nothing saved yet. Saved plans work offline.").font(.footnote).foregroundStyle(Brand.muted) }
                ForEach(saved.plans) { s in savedCard(s) }
            }.padding(16)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .navigationTitle("Trip Planner").navigationBarTitleDisplayMode(.inline)
        .onAppear { if let c = initialCountry, !c.isEmpty { country = c.lowercased() } }
        .sheet(item: $viewing) { s in viewer(s) }
        .confirmationDialog("Delete this plan?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }), titleVisibility: .visible) {
            Button("Delete it", role: .destructive) { if let d = deleting { saved.delete(d.id) }; deleting = nil }
            Button("Keep it", role: .cancel) { deleting = nil }
        } message: { Text(deleting?.title ?? "") }
        .sheet(isPresented: Binding(get: { addDayFor != nil }, set: { if !$0 { addDayFor = nil } })) {
            if let idx = addDayFor, let d = planner.forCountry(iso, days: days)?.days[safe: idx] {
                AddDaySheet(dayNumber: idx + 1, defaultDate: Calendar.current.date(byAdding: .day, value: idx, to: Date()) ?? Date()) { dateText in
                    addDay(index: idx, day: d, name: name, dateText: dateText)
                }
            }
        }
    }

    // MARK: pieces

    private var header: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("Trip Planner").font(Brand.display(30)).foregroundStyle(Brand.goldBright)
            Text("A ready day-by-day plan, things to do and rough costs").font(.subheadline).foregroundStyle(Brand.muted)
        }
        .padding(18).frame(maxWidth: .infinity, alignment: .leading)
        .background(Brand.heroGradient, in: RoundedRectangle(cornerRadius: 22))
        .overlay(RoundedRectangle(cornerRadius: 22).stroke(Brand.gold.opacity(0.2), lineWidth: 1))
    }

    private func sectionTitle(_ t: String) -> some View { Text(t).font(Brand.display(22)).foregroundStyle(Brand.gold).padding(.top, 4) }

    private func chooser(iso: String, name: String) -> some View {
        BrandCard(title: "Where to?") {
            if !visited.isEmpty {
                Text("Places you have been or are in now").font(.footnote).foregroundStyle(Brand.muted)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) { ForEach(visited, id: \.self) { c in PlannerChip(text: countryName(c), on: c == iso) { country = c; open = [:] } } }
                }
            }
            Menu {
                ForEach(planner.countries().sorted { countryName($0) < countryName($1) }, id: \.self) { c in Button(countryName(c)) { country = c; open = [:] } }
            } label: { Text("Choose another country").font(.subheadline.weight(.medium)).foregroundStyle(Brand.gold).padding(.horizontal, 14).padding(.vertical, 8).overlay(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1)) }
            Text("Selected: \(name)").font(.headline).foregroundStyle(Brand.ivory)
            PlannerStepper(label: "Days", value: days, minValue: TripPlanner.minDays, maxValue: TripPlanner.maxDays) { days = $0 }
            HStack(spacing: 8) { ForEach([3, 5, 7], id: \.self) { n in PlannerChip(text: "\(n) days", on: days == n) { days = n } } }
            PlannerStepper(label: "Travellers", value: travellers, minValue: 1, maxValue: 20) { travellers = $0 }
        }
    }

    private func dayCard(_ i: Int, _ d: TripPlanner.Day) -> some View {
        let isOpen = open[i] ?? (i == 0)
        return BrandCard {
            Text("Day \(i + 1): \(d.title)").font(.headline).foregroundStyle(Brand.ivory)
            Text("About \(usd(d.cost.total)) per person").font(.footnote).foregroundStyle(Brand.muted)
            if isOpen {
                Text("Morning: \(d.morning)").foregroundStyle(Brand.ivory); Text("Afternoon: \(d.afternoon)").foregroundStyle(Brand.ivory); Text("Evening: \(d.evening)").foregroundStyle(Brand.ivory)
                Text("Stay \(usd(d.cost.stay)), food \(usd(d.cost.food)), transport \(usd(d.cost.transport)), activities \(usd(d.cost.activities))").font(.footnote).foregroundStyle(Brand.muted)
                Button("Add this day to my Plan") { addDayFor = i }.foregroundStyle(Brand.gold)
            } else { Text("Tap to open").font(.caption).foregroundStyle(Brand.gold) }
        }
        .contentShape(Rectangle())
        .onTapGesture { open[i] = !isOpen }
    }

    private func spending(_ plan: TripPlanner.Itinerary) -> some View {
        let e = TripPlanner.totalEstimate(plan, travellers: travellers)
        return BrandCard(title: "Estimated spending") {
            Text("\(plan.days.count) days, \(travellers) traveller\(plural(travellers))").font(.footnote).foregroundStyle(Brand.muted)
            Text("Per day: \(both(e.perDayUsd))").foregroundStyle(Brand.ivory)
            Text("Total: \(both(e.totalUsd))").font(.headline).foregroundStyle(Brand.goldBright)
            Text("Stay \(usd(e.byGroup.stay)) · Food \(usd(e.byGroup.food)) · Transport \(usd(e.byGroup.transport)) · Activities \(usd(e.byGroup.activities))").font(.footnote).foregroundStyle(Brand.ivory)
            if let h = home, TripPlanner.convert(1.0, to: h, rates: rates.rates) == nil {
                Text("No exchange rate for \(h) yet, so only US dollars are shown. Open Currency while online to load rates.").font(.footnote).foregroundStyle(Brand.ivory)
            }
            Text("Mid-range prices. Two or more people share rooms. Flights are not included. These are rough estimates.").font(.footnote).foregroundStyle(Brand.muted)
        }
    }

    private func aiCard(iso: String, name: String) -> some View {
        BrandCard(title: "Make it fit me with AI") {
            if !aiReady {
                Text("Optional. With your own AI key, the AI can make a plan for your trip type and budget. The built-in plan works without it.").font(.footnote).foregroundStyle(Brand.ivory)
                NavigationLink { AiSettingsView() } label: { Text("Open Settings") }.buttonStyle(GoldButtonStyle())
            } else {
                Text("Trip type").font(.footnote).foregroundStyle(Brand.muted)
                ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 8) { ForEach(planner.tripTypes, id: \.self) { t in PlannerChip(text: t, on: tripType == t) { tripType = t } } } }
                Text("Budget").font(.footnote).foregroundStyle(Brand.muted)
                HStack(spacing: 8) { ForEach(planner.budgets, id: \.self) { b in PlannerChip(text: b, on: budget == b) { budget = b } } }
                Text("Only the country, days, travellers, trip type and budget are sent. No personal data.").font(.footnote).foregroundStyle(Brand.ivory)
                Button("Review before sending") { prepareAi(iso: iso, name: name) }.buttonStyle(GoldButtonStyle()).disabled(working || aiPending != nil)
            }
        }
    }

    private func pendingCard(_ p: AiPending, iso: String, name: String) -> some View {
        let s = ai
        return BrandCard(title: p.saved ? "Saved answer found" : "This will be sent to \(s.provider.label)") {
            Text(p.text).foregroundStyle(Brand.ivory)
            if p.saved { Text("You asked this before. Showing it uses no tokens and no internet.").font(.footnote).foregroundStyle(Brand.gold) }
            else {
                if !p.removed.isEmpty { Text("Removed automatically: " + p.removed.joined(separator: ", ")).foregroundStyle(Brand.danger) }
                Text("Not sent: your passwords, documents, expenses, plans, recordings, exact location.").font(.footnote).foregroundStyle(Brand.ivory)
                Text("Up to \(p.effMax) tokens of answer" + (s.pricesKnown(s.provider) ? ", highest cost about $" + JFormat.fixed(p.worstUsd, 3) : "") + ".").font(.footnote).foregroundStyle(Brand.ivory)
            }
            HStack(spacing: 12) {
                Button(p.saved ? "Show saved answer" : "Send") { sendAi(p, iso: iso, name: name) }.buttonStyle(GoldButtonStyle())
                Button("Cancel") { aiPending = nil }.foregroundStyle(Brand.gold)
            }
        }
    }

    private func savedCard(_ s: SavedPlan) -> some View {
        BrandCard {
            Text(s.title).font(.headline).foregroundStyle(Brand.ivory)
            Text((s.ai ? "AI plan note" : "Built-in plan") + " · \(s.travellers) traveller\(plural(s.travellers)) · saved " + dateText(Date(timeIntervalSince1970: Double(s.savedAt) / 1000))).font(.footnote).foregroundStyle(Brand.muted)
            HStack(spacing: 18) {
                Button("Open") { viewing = s }.foregroundStyle(Brand.gold)
                Button("Delete") { deleting = s }.foregroundStyle(Brand.gold)
            }
        }
    }

    private func viewer(_ s: SavedPlan) -> some View {
        NavigationStack {
            ScrollView { Text(s.text).foregroundStyle(Brand.ivory).frame(maxWidth: .infinity, alignment: .leading).padding(16).textSelection(.enabled) }
                .background(Brand.obsidian.ignoresSafeArea())
                .navigationTitle(s.title).navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Close") { viewing = nil } } }
        }
    }

    // MARK: actions

    private func nowMs() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
    private func dateText(_ d: Date) -> String { let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"; return f.string(from: d) }

    /// Returns an error text for the sheet, or nil when the day was added.
    private func addDay(index: Int, day d: TripPlanner.Day, name: String, dateText text: String) -> String? {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let parts = t.split(separator: "-", omittingEmptySubsequences: false).map { Int($0) }
        guard parts.count == 3, t.count == 10, let y = parts[0], let m = parts[1], let dd = parts[2], let epoch = ExpiryLogic.epochDay(year: y, month: m, day: dd),
              let ms = PlanTime.toMillis(epochDay: epoch, time: "09:00") else { return "Use a date like \(dateText(Date()))." }
        planStore.add(title: "\(name) day \(index + 1): \(d.title)", timeMillis: ms, notes: "Morning: \(d.morning)\nAfternoon: \(d.afternoon)\nEvening: \(d.evening)")
        status = "Added to your Plan for \(t)."
        return nil
    }

    private func prepareAi(iso: String, name: String) {
        status = ""
        let text = TripPlanner.aiRequest(iso: iso, countryName: name, days: days, travellers: travellers, tripType: tripType, budget: budget)
        let scrubbed = Scrubber.scrub(text)
        let service = box.service; let s = service.settings; let provider = s.provider
        let isSaved = service.cachedAnswer(.plan, system: TripPlanner.aiSystem, user: scrubbed.text) != nil
        let eff = AiGateway.effectiveMax(.plan, requested: 3000, economy: s.economy)
        let worst = isSaved ? 0.0 : s.cost(provider, Pricing.estimateTokens(TripPlanner.aiSystem + scrubbed.text), eff)
        if !isSaved && !net.online { status = "You are offline. The built-in plan above still works. Try the AI again when you have a connection." }
        else if !isSaved && s.pricesKnown(provider) && !Budget.allowed(used: s.usedUsd(), cap: s.capUsd, worstCase: worst) { status = "This could take this month past your limit. Raise it in Settings." }
        else { aiPending = AiPending(system: TripPlanner.aiSystem, text: scrubbed.text, removed: scrubbed.removed, effMax: eff, worstUsd: worst, saved: isSaved) }
    }

    private func sendAi(_ p: AiPending, iso: String, name: String) {
        aiPending = nil; working = true; status = "Asking \(ai.provider.label)…"
        let d = days, n = travellers, type = tripType
        Task { @MainActor in
            defer { working = false }
            do {
                let r = try await box.service.ask(.plan, system: p.system, user: p.text, maxTokens: 3000, effort: .medium)
                if r.refused { status = "The service declined to answer that." }
                else if r.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { status = "The service sent an empty answer. Try again." }
                else {
                    let text = r.text.trimmingCharacters(in: .whitespacesAndNewlines) + "\n\nMade by AI. Prices are estimates and can be wrong. Confirm before you pay."
                    saved.add(SavedPlan(id: 0, country: iso, title: "\(name), \(d) days (AI, \(type))", days: d, travellers: n, ai: true, text: text, savedAt: nowMs()))
                    viewing = saved.plans.first
                    status = "Saved as a plan note. You can open it any time, even offline."
                }
            } catch let e as AiError { status = e.message } catch { status = "Something went wrong." }
        }
    }
}

private extension Array {
    subscript(safe i: Int) -> Element? { indices.contains(i) ? self[i] : nil }
}

/// Asks for the date, then adds one Plan item at 09:00 with the day's morning, afternoon and evening in the notes.
private struct AddDaySheet: View {
    let dayNumber: Int
    let onAdd: (String) -> String?
    @Environment(\.dismiss) private var dismiss
    @State private var text: String
    @State private var problem = ""

    init(dayNumber: Int, defaultDate: Date, onAdd: @escaping (String) -> String?) {
        self.dayNumber = dayNumber; self.onAdd = onAdd
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"
        _text = State(initialValue: f.string(from: defaultDate))
    }

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 12) {
                Text("This adds one Plan item at 09:00 with the day's morning, afternoon and evening in the notes.").font(.footnote).foregroundStyle(Brand.muted)
                TextField("Date (year-month-day)", text: $text).textFieldStyle(.roundedBorder).keyboardType(.numbersAndPunctuation).autocorrectionDisabled()
                if !problem.isEmpty { Text(problem).font(.footnote).foregroundStyle(Brand.danger) }
                Spacer()
            }
            .padding(16).background(Brand.obsidian.ignoresSafeArea())
            .navigationTitle("Add day \(dayNumber) to my Plan").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Add") { if let e = onAdd(text) { problem = e } else { dismiss() } } }
            }
        }.presentationDetents([.medium])
    }
}
