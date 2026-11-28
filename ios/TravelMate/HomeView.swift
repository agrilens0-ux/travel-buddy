import SwiftUI
import UserNotifications
import TravelMateCore

/// What Home may suggest or report. Maps, translate and AI are not built on iPhone yet, so Home says nothing about them rather than claiming they work or nagging about them.
enum HomeScope {
    static let capabilityNames: Set<String> = ["Currency", "Reminders", "Emergency text", "AI guide"]
    static let suggestionSubs: Set<String> = ["Plan", "Safety"]

    static func context(settings: TripSettings, rates: RateStore, plan: PlanStore, notificationsOn: Bool, aiReady: Bool = false, now: Date = Date()) -> TravelContext {
        var c = TravelContext()
        c.mode = settings.mode; c.zoneId = TimeZone.current.identifier; c.nowMillis = Int64(now.timeIntervalSince1970 * 1000)
        c.homeCurrency = rates.homeCurrency
        c.localCurrency = CurrencyLogic.currencyOf(Locale.current.region?.identifier)
        c.offline = OfflineResources(mapAreas: 1, ratesAgeDays: rates.fetchedAt.map { Int64(max(0, now.timeIntervalSince($0)) / 86_400) }, hotelSaved: true)    // hotel/maps do not exist here yet: neutral, filtered out below
        if let next = plan.sorted.first(where: { $0.timeMillis >= c.nowMillis - 30 * 60_000 }) { c.nextPlanTitle = next.title; c.nextPlanMillis = next.timeMillis }
        c.notificationsOn = notificationsOn
        c.hasTelephony = true; c.keyForAiSaved = aiReady
        return c
    }

    static func capabilities(_ c: TravelContext) -> [Capability] { Capabilities.evaluate(c).filter { capabilityNames.contains($0.name) } }
    static func suggestions(_ c: TravelContext) -> [Suggestion] { Capabilities.suggestions(c, limit: 10).filter { suggestionSubs.contains($0.sub) }.prefix(3).map { $0 } }
}

struct HomeView: View {
    @Environment(TripSettings.self) private var settings
    @Environment(RateStore.self) private var rates
    @Environment(PlanStore.self) private var plan
    @Environment(ExpenseStore.self) private var expenses
    @Environment(DocumentStore.self) private var docs
    @Environment(AiSettingsStore.self) private var ai
    @State private var notificationsOn = true

    var body: some View {
        let now = Date()
        let ctx = HomeScope.context(settings: settings, rates: rates, plan: plan, notificationsOn: notificationsOn, aiReady: ai.enabled && ai.hasKey(), now: now)
        let today = DocumentReminders.localToday(now)
        let sum = Insights.summarize(expenses.expenses, home: rates.homeCurrency, rates: rates.rates, today: today, zone: .current)
        NavigationStack {
            List {
                Section {
                    Picker("Trip type", selection: Binding(get: { settings.mode }, set: { settings.mode = $0 })) { ForEach(TravelMode.allCases, id: \.self) { Text($0.label).tag($0) } }
                    Text(settings.mode.blurb).font(.footnote).foregroundStyle(.secondary)
                    HStack {
                        clock("Here", HomeClock.time(now, zone: .current, twentyFourHour: false), HomeClock.day(now, zone: .current))
                        Spacer()
                        clock("Home", HomeClock.time(now, zone: settings.homeZone, twentyFourHour: false), HomeClock.day(now, zone: settings.homeZone))
                    }
                    Text("\(HomeClock.dayNote(now, here: .current, home: settings.homeZone)) at home · \(HomeClock.difference(now, here: .current, home: settings.homeZone))").font(.footnote).foregroundStyle(.secondary)
                }
                let sug = HomeScope.suggestions(ctx)
                if !sug.isEmpty { Section("Worth doing now") { ForEach(sug, id: \.text) { Text($0.text) } } }
                Section("Right now") {
                    ForEach(HomeScope.capabilities(ctx), id: \.name) { cap in
                        HStack(alignment: .top) {
                            Image(systemName: cap.status == .ready ? "checkmark.circle.fill" : cap.status == .limited ? "exclamationmark.circle.fill" : "xmark.circle.fill").foregroundStyle(cap.status == .ready ? .green : cap.status == .limited ? .orange : .red)
                            VStack(alignment: .leading) { Text(cap.name).font(.subheadline.bold()); Text(cap.detail).font(.footnote).foregroundStyle(.secondary) }
                        }
                    }
                }
                Section("Next up") {
                    if let t = ctx.nextPlanTitle, let ms = ctx.nextPlanMillis {
                        VStack(alignment: .leading) { Text(t).font(.headline); Text(Date(timeIntervalSince1970: Double(ms) / 1000).formatted(date: .abbreviated, time: .shortened) + " · " + Reminders.describeLead(event: ms, now: ctx.nowMillis)).font(.footnote).foregroundStyle(.secondary) }
                    } else { Text("Nothing planned.").foregroundStyle(.secondary) }
                    NavigationLink("Plan") { PlanView() }
                }
                Section("Trip spending") {
                    Text(money(Int64((sum.total * 100).rounded()), rates.homeCurrency)).font(.title2.bold())
                    if sum.total > 0 { Text("About \(money(Int64((sum.dailyAverage * 100).rounded()), rates.homeCurrency)) a day" + (sum.biggestTitle.map { " · biggest: \($0)" } ?? "")).font(.footnote).foregroundStyle(.secondary) }
                    if sum.unconverted > 0 { Text("\(sum.unconverted) expense\(sum.unconverted == 1 ? "" : "s") not counted (no rate known).").font(.footnote).foregroundStyle(.orange) }
                    HStack(alignment: .bottom, spacing: 6) {
                        let mx = max(sum.perDay.map { $0.amount }.max() ?? 0, 0.01)
                        ForEach(sum.perDay, id: \.day) { d in RoundedRectangle(cornerRadius: 3).fill(.tint).frame(height: max(3, 50 * d.amount / mx)).frame(maxWidth: .infinity) }
                    }.frame(height: 54, alignment: .bottom)
                    NavigationLink("Expenses") { ExpensesView() }
                    NavigationLink("Daily allowance") { AllowanceView() }
                }
                Section("Documents") {
                    let urgent = docs.live.filter { [.expired, .urgent, .soon].contains(ExpiryLogic.status($0.expiryDay, today: today)) }
                    if urgent.isEmpty { Text(docs.live.isEmpty ? "No documents added yet." : "All documents are fine.").foregroundStyle(.secondary) }
                    ForEach(urgent) { d in VStack(alignment: .leading) { Text(d.title); Text(ExpiryLogic.describe(d.expiryDay, today: today)).font(.footnote).foregroundStyle(.orange) } }
                    NavigationLink("Documents") { DocumentsView() }
                }
                Section("Tips for a \(settings.mode.label.lowercased()) trip") { ForEach(settings.mode.tips, id: \.self) { Text($0).font(.footnote) } }
                Section("Emergency") {
                    let country = Locale.current.region?.identifier
                    ForEach(EmergencyData.forCountry(country), id: \.number) { n in if let u = URL(string: "tel:\(n.number)") { Link(destination: u) { HStack { Text(n.label); Spacer(); Text(n.number).bold() } } } }
                    NavigationLink("SOS and check-in") { SosView() }
                }
            }
            .navigationTitle("Home")
            .task { await rates.refresh(); notificationsOn = await NotificationState.allowed() }
        }
    }

    private func clock(_ label: String, _ time: String, _ day: String) -> some View {
        VStack(alignment: .leading) { Text(label).font(.caption).foregroundStyle(.secondary); Text(time).font(.title.monospacedDigit()); Text(day).font(.footnote) }
    }
}

enum NotificationState {
    static func allowed() async -> Bool {
        let s = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        return s == .authorized || s == .provisional || s == .ephemeral || s == .notDetermined      // not asked yet is not "off"
    }
}
