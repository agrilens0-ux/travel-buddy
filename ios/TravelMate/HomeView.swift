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

/// Where a Home button goes: the Android (group, sub) pair, shown on iPhone as a screen pushed on top of Home.
struct HomeRoute: Hashable { let group: String; let sub: String }

/// The screens Home can open. A tile whose screen is not built on iPhone is simply not shown (`known`).
struct RouteView: View {
    let sub: String
    static let known: Set<String> = ["Talk", "Camera", "Phrases", "Speak", "Meetings", "Clients", "Expenses", "Docs", "Currency", "Nearby", "Maps", "Plan", "Back", "SOS", "Assistant", "Safety", "MyDetails", "Search", "Time", "Medical"]
    var body: some View {
        switch sub {
        case "Talk", "Camera", "Phrases", "Speak": translate
        case "Meetings", "Clients": ClientsView()
        case "Expenses": ExpensesView()
        case "Currency": CurrencyView()
        case "Docs": DocumentsView()
        case "Nearby": NearbyView()
        case "Maps": MapScreen()
        case "Plan": PlanView()
        case "Back": TakeMeBackView()
        case "SOS": SosView()
        case "Assistant": AssistantView()
        case "Safety": SecurityView()
        case "MyDetails": MyDetailsView()
        case "Search": SearchView()
        case "Time": TimeView()
        case "Medical": MedicalCardView()
        default: EmptyView()
        }
    }
    @ViewBuilder private var translate: some View {
        if #available(iOS 18.0, *) {
            switch sub {
            case "Talk": TalkView()
            case "Camera": CameraTranslateView()
            case "Phrases": PhrasebookView()
            default: TextTranslateView()
            }
        } else { Needs18() }
    }
}

struct HomeView: View {
    var decoy = false
    @Environment(TripSettings.self) private var settings
    @Environment(RateStore.self) private var rates
    @Environment(PlanStore.self) private var plan
    @Environment(ExpenseStore.self) private var expenses
    @Environment(DocumentStore.self) private var docs
    @Environment(AiSettingsStore.self) private var ai
    @Environment(ProfileStore.self) private var profile
    @State private var notificationsOn = true
    @State private var showAll = false

    var body: some View {
        let now = Date()
        let ctx = HomeScope.context(settings: settings, rates: rates, plan: plan, notificationsOn: notificationsOn, aiReady: ai.enabled && ai.hasKey(), now: now)
        let today = DocumentReminders.localToday(now)
        let sum = Insights.summarize(expenses.expenses, home: rates.homeCurrency, rates: rates.rates, today: today, zone: .current)
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    TimelineView(.periodic(from: now, by: 15)) { tl in hero(tl.date) }
                    if !decoy { modeRow }
                    if !decoy { rightNow(ctx) }
                    actions
                    // HOME-CARD: "Dreaming of your next trip?" (Destinations, This month) is added here by the destinations package
                    nextUp(ctx)
                    spending(sum)
                    documents(today)
                    if !decoy { tips }
                    emergency
                    BrandFooter()
                }
                .padding(.horizontal, 16).padding(.top, 4)
            }
            .brandPage().toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: HomeRoute.self) { RouteView(sub: $0.sub) }
            .task { await rates.refresh(); notificationsOn = await NotificationState.allowed() }
        }
    }

    // MARK: header

    private func hero(_ now: Date) -> some View {
        let here = TimeZone.current
        let home = settings.homeZone
        let hour = Calendar.current.component(.hour, from: now)
        let greeting = hour < 5 ? "Good night" : hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening"
        let first = Welcome.firstName(profile.profile.name)
        let region = Locale.current.region?.identifier
        let countryName = region.flatMap { Locale.current.localizedString(forRegionCode: $0) }
        let dateText: String = { let f = DateFormatter(); f.locale = .current; f.setLocalizedDateFormatFromTemplate("EEEEdMMMM"); return f.string(from: now) }()
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                if decoy {
                    Text("Your trip").font(Brand.display(26, weight: .bold)).foregroundStyle(.white)
                    Spacer()
                } else {
                    NavigationLink(value: HomeRoute(group: "More", sub: "MyDetails")) {
                        HStack(spacing: 12) {
                            ZStack {
                                Circle().fill(LinearGradient(colors: [Color.white.opacity(0.33), Color.white.opacity(0.1)], startPoint: .topLeading, endPoint: .bottomTrailing)).frame(width: 46, height: 46)
                                if first.isEmpty { Image(systemName: "person.fill").foregroundStyle(.white) }
                                else { Text(String(first.prefix(1)).uppercased()).font(Brand.display(22, weight: .bold)).foregroundStyle(.white) }
                            }
                            VStack(alignment: .leading, spacing: 2) {
                                Text(first.isEmpty ? greeting : "\(greeting), \(first)").font(Brand.display(26, weight: .bold)).foregroundStyle(.white).lineLimit(1).minimumScaleFactor(0.7)
                                Text(dateText).font(.footnote).foregroundStyle(.white.opacity(0.8))
                            }
                        }
                    }.buttonStyle(.plain).accessibilityLabel(first.isEmpty ? greeting : "\(greeting), \(first)").accessibilityHint("Opens My details")
                    Spacer()
                    NavigationLink(value: HomeRoute(group: "Home", sub: "Search")) { Image(systemName: "magnifyingglass").font(.title3).foregroundStyle(.white).frame(width: 44, height: 44) }
                        .accessibilityLabel("Search everything on this phone")
                }
            }
            if decoy {
                Text(now.formatted(date: .abbreviated, time: .shortened)).font(.body).foregroundStyle(.white.opacity(0.8))
            } else {
                HStack(spacing: 10) {
                    clock("HERE · \(HomeClock.city(here.identifier))", HomeClock.time(now, zone: here, twentyFourHour: false), HomeClock.day(now, zone: here))
                    NavigationLink(value: HomeRoute(group: "More", sub: "Time")) {
                        clock("HOME · \(HomeClock.city(home.identifier))", HomeClock.time(now, zone: home, twentyFourHour: false),
                              "\(HomeClock.dayNote(now, here: here, home: home)), \(HomeClock.difference(now, here: here, home: home))")
                    }.buttonStyle(.plain)
                }
                if let n = countryName { BrandPill(text: "\(ArrivalLogic.flag(region)) \(n)") }
            }
        }
        .padding(20).frame(maxWidth: .infinity, alignment: .leading)
        .background(Brand.heroGradient, in: RoundedRectangle(cornerRadius: 24))
        .overlay(RoundedRectangle(cornerRadius: 24).stroke(Brand.gold.opacity(0.35), lineWidth: 1))
    }

    private func clock(_ label: String, _ time: String, _ day: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.caption2.weight(.semibold)).foregroundStyle(Brand.gold).lineLimit(1)
            Text(time).font(.title2.monospacedDigit().weight(.semibold)).foregroundStyle(.white)
            Text(day).font(.caption).foregroundStyle(.white.opacity(0.8)).lineLimit(2)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(12)
        .background(Color.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 16))
    }

    // MARK: the kind of trip

    private func modeIcon(_ m: TravelMode) -> String {
        switch m { case .business: return "briefcase.fill"; case .holiday: return "beach.umbrella.fill"; case .family: return "figure.2.and.child.holdinghands"; case .solo: return "person.fill"; case .senior: return "figure.walk" }
    }
    private func shortLabel(_ m: TravelMode) -> String { m == .senior ? "Senior" : m.label }

    private var modeRow: some View {
        BrandCard {
            HStack {
                ForEach(TravelMode.allCases, id: \.self) { m in
                    let on = m == settings.mode
                    Button { settings.mode = m } label: {
                        VStack(spacing: 4) {
                            Image(systemName: modeIcon(m)).font(.title3).foregroundStyle(on ? Brand.ink : Brand.muted).frame(width: 46, height: 46)
                                .background(on ? Brand.gold : Brand.cardRaised, in: Circle())
                            Text(shortLabel(m)).font(.caption2.weight(on ? .bold : .regular)).foregroundStyle(on ? Brand.gold : Brand.muted).lineLimit(1).minimumScaleFactor(0.8)
                        }.frame(maxWidth: .infinity).contentShape(Rectangle())
                    }.buttonStyle(.plain).accessibilityLabel(shortLabel(m)).accessibilityAddTraits(on ? .isSelected : [])
                }
            }
            Text(settings.mode.blurb).font(.footnote).foregroundStyle(Brand.muted)
        }
    }

    // MARK: right now

    private func rightNow(_ ctx: TravelContext) -> some View {
        let sug = HomeScope.suggestions(ctx)
        return BrandCard(title: "Right now") {
            if sug.isEmpty { Text("Everything important is ready.").font(.subheadline).foregroundStyle(Brand.ivory) }
            ForEach(sug, id: \.text) { s in
                HStack {
                    Text(s.text).font(.subheadline).foregroundStyle(Brand.ivory)
                    Spacer(minLength: 8)
                    if RouteView.known.contains(s.sub) { NavigationLink("Open", value: HomeRoute(group: s.group, sub: s.sub)).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold) }
                }
            }
            Button(showAll ? "Hide what works now" : "What works right now?") { showAll.toggle() }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).padding(.top, 2)
            if showAll {
                ForEach(HomeScope.capabilities(ctx), id: \.name) { c in
                    let mark = c.status == .ready ? "✓" : c.status == .limited ? "~" : "✗"
                    Text("\(mark) \(c.name): \(c.detail)").font(.footnote).foregroundStyle(Brand.muted)
                }
            }
        }
    }

    // MARK: quick actions

    private func tileIcon(_ key: String) -> String {
        switch key {
        case "chat": return "bubble.left.fill"; case "camera": return "camera.fill"; case "maps": return "map.fill"; case "nearby": return "mappin.and.ellipse"
        case "expenses": return "creditcard.fill"; case "docs": return "doc.text.fill"; case "back": return "location.north.fill"; case "sos": return "phone.fill"
        case "ask": return "brain.head.profile"; case "meet": return "person.3.fill"; case "clients": return "building.2.fill"
        case "plan": return "calendar"; case "phrases": return "text.bubble.fill"; case "currency": return "dollarsign.arrow.circlepath"
        default: return "map.fill"
        }
    }

    private func tile(_ label: String, _ icon: String) -> some View {
        VStack(spacing: 8) {
            Image(systemName: icon).font(.title3).foregroundStyle(Brand.gold).frame(width: 46, height: 46)
                .background(LinearGradient(colors: [Brand.gold.opacity(0.22), Brand.gold.opacity(0.08)], startPoint: .topLeading, endPoint: .bottomTrailing), in: Circle())
            Text(label).font(.subheadline.weight(.medium)).foregroundStyle(Brand.ivory).lineLimit(1).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 14).padding(.horizontal, 6)
        .background(Brand.softCard, in: RoundedRectangle(cornerRadius: 20))
    }

    @ViewBuilder private var actions: some View {
        if decoy {
            NavigationLink(value: HomeRoute(group: "Money", sub: "Expenses")) { tile("Add expense", "mic.fill") }.buttonStyle(.plain)
        } else {
            NavigationLink(value: HomeRoute(group: "Trip", sub: "Back")) { Label("Take me back to my hotel", systemImage: "location.north.fill") }
                .buttonStyle(GoldButtonStyle()).padding(.top, 4)
            Text("\(settings.mode.label) trip").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.muted).frame(maxWidth: .infinity, alignment: .leading).padding(.top, 6)
            let tiles = settings.mode.tiles.filter { RouteView.known.contains($0.sub) }
            ForEach(Array(stride(from: 0, to: tiles.count, by: 3)), id: \.self) { i in
                HStack(spacing: 8) {
                    ForEach(Array(tiles[i..<min(i + 3, tiles.count)]), id: \.key) { t in
                        NavigationLink(value: HomeRoute(group: t.group, sub: t.sub)) { tile(t.label, tileIcon(t.key)) }.buttonStyle(.plain)
                    }
                    if tiles.count - i < 3 { ForEach(0..<(3 - (tiles.count - i)), id: \.self) { _ in Color.clear.frame(maxWidth: .infinity) } }
                }
            }
            NavigationLink(value: HomeRoute(group: "AI", sub: "Assistant")) {
                HStack(spacing: 14) {
                    Image(systemName: "brain.head.profile").font(.title).foregroundStyle(Brand.ink)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Ask Travel Buddy anything").font(.headline).foregroundStyle(Brand.ink)
                        Text("Say it or type it: it works with no internet").font(.footnote).foregroundStyle(Color(brandHex: 0x2B2108).opacity(0.8))
                    }
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 18).padding(.vertical, 16).frame(maxWidth: .infinity)
                .background(Brand.goldGradient, in: RoundedRectangle(cornerRadius: 24))
            }.buttonStyle(.plain).padding(.top, 4)
        }
    }

    // MARK: cards

    private func nextUp(_ ctx: TravelContext) -> some View {
        BrandCard(title: "Next up") {
            if let t = ctx.nextPlanTitle, let ms = ctx.nextPlanMillis {
                Text(t).font(.headline).foregroundStyle(Brand.ivory)
                Text(Date(timeIntervalSince1970: Double(ms) / 1000).formatted(date: .abbreviated, time: .shortened) + " · " + Reminders.describeLead(event: ms, now: ctx.nowMillis)).font(.footnote).foregroundStyle(Brand.muted)
            } else {
                Text("Nothing planned.").font(.subheadline).foregroundStyle(Brand.ivory)
                NavigationLink("Plan something", value: HomeRoute(group: "Trip", sub: "Plan")).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
            }
        }
    }

    private func spending(_ sum: Insights.Summary) -> some View {
        BrandCard(title: "Trip spending") {
            if expenses.expenses.isEmpty {
                Text("No expenses yet. Tap Add expense and just say what you spent.").font(.subheadline).foregroundStyle(Brand.ivory)
            } else {
                Text(money(Int64((sum.total * 100).rounded()), rates.homeCurrency)).font(Brand.display(26, weight: .bold)).foregroundStyle(Brand.ivory)
                if sum.total > 0 { Text("About \(money(Int64((sum.dailyAverage * 100).rounded()), rates.homeCurrency)) a day" + (sum.biggestTitle.map { " · biggest: \($0)" } ?? "")).font(.footnote).foregroundStyle(Brand.muted) }
                if sum.unconverted > 0 { Text("\(sum.unconverted) expense\(sum.unconverted == 1 ? "" : "s") not counted (no rate known).").font(.footnote).foregroundStyle(.orange) }
                HStack(alignment: .bottom, spacing: 6) {
                    let mx = max(sum.perDay.map { $0.amount }.max() ?? 0, 0.01)
                    ForEach(sum.perDay, id: \.day) { d in RoundedRectangle(cornerRadius: 3).fill(Brand.gold).frame(height: max(3, 50 * d.amount / mx)).frame(maxWidth: .infinity) }
                }.frame(height: 54, alignment: .bottom)
            }
            HStack(spacing: 8) {
                NavigationLink("Expenses", value: HomeRoute(group: "Money", sub: "Expenses")).buttonStyle(SoftButtonStyle())
                if !decoy { NavigationLink("Daily allowance") { AllowanceView() }.buttonStyle(SoftButtonStyle()) }
            }.padding(.top, 2)
        }
    }

    private func documents(_ today: Int64) -> some View {
        BrandCard(title: "Documents") {
            let urgent = docs.live.filter { [.expired, .urgent, .soon].contains(ExpiryLogic.status($0.expiryDay, today: today)) }
            if urgent.isEmpty { Text(docs.live.isEmpty ? "Store your passport and tickets, and get a reminder before they expire." : "All documents are fine.").font(.subheadline).foregroundStyle(Brand.ivory) }
            ForEach(urgent) { d in
                VStack(alignment: .leading) {
                    Text(d.title).font(.headline).foregroundStyle(Brand.ivory)
                    Text(ExpiryLogic.describe(d.expiryDay, today: today)).font(.footnote).foregroundStyle(Brand.danger)
                }
            }
            NavigationLink("Open documents", value: HomeRoute(group: "Trip", sub: "Docs")).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
        }
    }

    private var tips: some View {
        BrandCard(title: "Tips for a \(settings.mode.label.lowercased()) trip") {
            ForEach(settings.mode.tips, id: \.self) { Text("• \($0)").font(.footnote).foregroundStyle(Brand.ivory) }
        }
    }

    private var emergency: some View {
        let region = Locale.current.region?.identifier
        let name = region.flatMap { Locale.current.localizedString(forRegionCode: $0) }
        return BrandCard(title: "Emergency" + (name.map { " · \($0)" } ?? "")) {
            ForEach(Array(EmergencyData.forCountry(region).prefix(2)), id: \.number) { n in
                HStack {
                    Text("\(n.label): \(n.number)").font(.subheadline).foregroundStyle(Brand.ivory)
                    Spacer(minLength: 8)
                    if let u = URL(string: "tel:\(n.number)") { Link(destination: u) { Label("Call", systemImage: "phone.fill") }.buttonStyle(SoftButtonStyle()) }
                }
            }
            if !decoy {
                NavigationLink(value: HomeRoute(group: "More", sub: "SOS")) { Text("SOS: send my location, medical card") }.buttonStyle(GoldButtonStyle()).padding(.top, 4)
                NavigationLink("More numbers and help card", value: HomeRoute(group: "More", sub: "Medical")).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
            }
        }
    }
}

enum NotificationState {
    static func allowed() async -> Bool {
        let s = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        return s == .authorized || s == .provisional || s == .ephemeral || s == .notDetermined      // not asked yet is not "off"
    }
}
