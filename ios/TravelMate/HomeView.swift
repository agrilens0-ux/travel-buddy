import SwiftUI
import UserNotifications
import CoreLocation
import MapLibre
import TravelMateCore

/// What Home may suggest or report. Maps, translate and AI are not built on iPhone like on Android, so Home says nothing about the things it cannot check.
enum HomeScope {
    static let capabilityNames: Set<String> = ["Currency", "Reminders", "Emergency text", "AI guide"]
    static let suggestionSubs: Set<String> = ["Plan", "Safety"]

    static func context(settings: TripSettings, rates: RateStore, plan: PlanStore, notificationsOn: Bool, aiReady: Bool = false, now: Date = Date()) -> TravelContext {
        var c = TravelContext()
        c.mode = settings.mode; c.zoneId = TimeZone.current.identifier; c.nowMillis = Int64(now.timeIntervalSince1970 * 1000)
        c.homeCurrency = rates.homeCurrency
        c.localCurrency = CurrencyLogic.currencyOf(Locale.current.region?.identifier)
        c.offline = OfflineResources(mapAreas: 1, ratesAgeDays: rates.fetchedAt.map { Int64(max(0, now.timeIntervalSince($0)) / 86_400) }, hotelSaved: true)    // hotel/maps are checked in "Ready to go" instead: neutral here
        if let next = plan.sorted.first(where: { $0.timeMillis >= c.nowMillis - 30 * 60_000 }) { c.nextPlanTitle = next.title; c.nextPlanMillis = next.timeMillis }
        c.notificationsOn = notificationsOn
        c.hasTelephony = true; c.keyForAiSaved = aiReady
        return c
    }

    static func capabilities(_ c: TravelContext) -> [Capability] { Capabilities.evaluate(c).filter { capabilityNames.contains($0.name) } }
    static func suggestions(_ c: TravelContext) -> [Suggestion] { Capabilities.suggestions(c, limit: 10).filter { suggestionSubs.contains($0.sub) }.prefix(3).map { $0 } }
}

/// The picture for a shortcut key (SF Symbols; the same meaning as the Android icons).
func shortcutIcon(_ key: String) -> String {
    switch key {
    case "speak": return "mic.fill"; case "talk": return "bubble.left.and.bubble.right.fill"; case "chat": return "bubble.left.fill"; case "camera": return "camera.fill"; case "phrases": return "text.bubble.fill"
    case "taxi": return "car.fill"; case "back": return "location.north.fill"; case "expense": return "creditcard.fill"; case "currency": return "dollarsign.arrow.circlepath"
    case "group": return "person.2.fill"; case "maps": return "map.fill"; case "food": return "fork.knife"; case "atm": return "banknote.fill"
    case "pharmacy": return "cross.case.fill"; case "hospital": return "cross.fill"; case "transport": return "bus.fill"
    case "nearby": return "mappin.and.ellipse"; case "places": return "globe.europe.africa.fill"; case "guide": return "book.fill"; case "planner": return "calendar"
    case "ask": return "brain.head.profile"; case "plan": return "calendar.badge.clock"; case "docs": return "doc.text.fill"; case "ready": return "checkmark.circle.fill"
    case "packing": return "suitcase.cart.fill"; case "pickup": return "person.text.rectangle.fill"; case "meetings": return "person.3.fill"; case "clients": return "building.2.fill"
    case "sos": return "exclamationmark.triangle.fill"; case "notes": return "note.text"; case "time": return "clock.fill"; case "essentials": return "powerplug.fill"
    case "compare": return "airplane"; case "weather": return "sun.max.fill"; case "trips", "newtrip": return "suitcase.fill"
    case "languages": return "character.book.closed.fill"; case "backup": return "externaldrive.fill"; case "expenses": return "list.bullet.rectangle.fill"
    default: return "map.fill"
    }
}

struct HomeView: View {
    @Environment(AppNav.self) private var nav
    @Environment(TripSettings.self) private var settings
    @Environment(RateStore.self) private var rates
    @Environment(PlanStore.self) private var plan
    @Environment(ExpenseStore.self) private var expenses
    @Environment(DocumentStore.self) private var docs
    @Environment(AiSettingsStore.self) private var ai
    @Environment(ProfileStore.self) private var profile
    @Environment(PlacesStore.self) private var places
    @Environment(NearbyStore.self) private var nearby
    @Environment(CheckInStore.self) private var checkIn
    @Environment(\.openURL) private var openURL
    @Environment(\.dynamicTypeSize) private var type
    @State private var notificationsOn = true
    @State private var showAll = false
    @State private var editing = false
    @State private var editingHome = false
    @State private var lastFix: LatLon?
    @State private var mapAreas = 1          // 1 until the offline map list has loaded, so Home does not claim a problem it has not checked
    @State private var mapsChecked = false
    @State private var ideas: [String] = []

    @State private var moreOpen = false
    /// Before, on or after the trip, for the suggested tiles (a saved tile set always wins).
    private var phase: TripPhase { TripPhase.of(startDay: tripDays.0, endDay: tripDays.1, today: DocumentReminders.localToday()) }
    private var hasTrip: Bool { ActiveTripBridge.source.active(today: DocumentReminders.localToday()) != nil }
    private var tripDays: (Int64?, Int64?) { let t = ActiveTripBridge.source.active(today: DocumentReminders.localToday()); return (t?.startDay, t?.endDay) }

    /// The cards most travellers do not need every day wait here, one tap away; nothing is removed.
    @ViewBuilder private func moreOnHome(_ ctx: TravelContext) -> some View {
        let more = HomeCards.more(settings.homeCards)
        if !more.isEmpty {
            Button { moreOpen.toggle() } label: { Text(moreOpen ? "Hide the extra cards" : "More on Home").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(maxWidth: .infinity, minHeight: Space.minTouch) }
                .buttonStyle(.plain).accessibilityIdentifier("more-on-home")
            if moreOpen { ForEach(more, id: \.self) { c in card(c, ctx) } }
        }
    }

    private var hotel: Pin? { places.pins.first { $0.home } }
    private var refPoint: LatLon? { lastFix ?? hotel.map { LatLon($0.lat, $0.lon) } }

    var body: some View {
        let now = Date()
        let ctx = HomeScope.context(settings: settings, rates: rates, plan: plan, notificationsOn: notificationsOn, aiReady: ai.enabled && ai.hasKey(), now: now)
        ScrollView {
            LazyVStack(spacing: Space.between) {
                TimelineView(.periodic(from: now, by: 15)) { tl in hero(tl.date) }
                LiveProgressChip()
                // the cards below the greeting, in the order the person chose (Edit home); the default order is in HomeCards
                FreeUpCard()      // after a finished trip: offers to delete the maps Get ready saved for it (hidden when there is nothing)
                ForEach(HomeCards.visible(settings.homeCards), id: \.self) { c in card(c, ctx) }
                moreOnHome(ctx)
                Button { editingHome = true } label: { Label("Edit home", systemImage: "slider.horizontal.3").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(maxWidth: .infinity, minHeight: Space.minTouch) }
                    .buttonStyle(.plain).accessibilityIdentifier("edit-home-bottom")
                BrandFooter()
            }
            .padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .task { await rates.refresh(); notificationsOn = await NotificationState.allowed() }
        .task {
            lastFix = CLLocationManager().location.map { LatLon($0.coordinate.latitude, $0.coordinate.longitude) }      // only the last position the phone already has; nothing is asked or started
            for _ in 0..<3 where !mapsChecked {
                if let packs = MLNOfflineStorage.shared.packs { mapAreas = packs.count; mapsChecked = true } else { try? await Task.sleep(nanoseconds: 700_000_000) }
            }
        }
        .sheet(isPresented: $editingHome) { EditHomeSheet(saved: settings.homeCards) { settings.homeCards = $0 } }
        .sheet(isPresented: $editing) { EditShortcutsSheet(start: Shortcuts.current(settings.shortcuts, settings.mode, phase: phase, hasTrip: hasTrip), mostUsed: settings.shortcutsUse, mode: settings.mode, suggested: Shortcuts.defaults(settings.mode, phase, hasTrip: hasTrip)) { keys, byUse in settings.shortcuts = Shortcuts.encode(keys); settings.shortcutsUse = byUse } }
    }

    /// One card of the dashboard. The order and which are shown is `HomeCards` (saved as `home_cards`).
    @ViewBuilder private func card(_ c: HomeCards.Card, _ ctx: TravelContext) -> some View {
        switch c {
        case .trip: HomeTripCard()
        case .shortcuts:
            // ---- Do it now: one-tap shortcuts (they need no database and no network) ----
            VStack(spacing: Space.s) {
                HomeSection(title: "Do it now", actionLabel: "Edit shortcuts") { editing = true }
                shortcutGrid
            }
        case .today: if hasTrip && phase != .after { HomeTodayCard() }          // only on the trip or before it, not with no trip and not after
        case .next: nextUp(ctx)
        case .money: HomeMoneyCard()
        case .offline: HomeOfflineCard(mapAreas: mapAreas)
        case .around: aroundYou
        case .ready: readyToGo
        case .safety: safety
        case .mode: modeRow
        case .month: thisMonth
        case .tips: moreOptions(ctx)
        }
    }

    // MARK: 1. greeting

    private func hero(_ now: Date) -> some View {
        let here = TimeZone.current
        let home = settings.homeZone
        let hour = Calendar.current.component(.hour, from: now)
        let greeting = hour < 5 ? "Good night" : hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening"
        let first = Welcome.firstName(profile.profile.name)
        let region = Locale.current.region?.identifier
        let countryName = region.flatMap { Locale.current.localizedString(forRegionCode: $0) }
        let dateText: String = { let f = DateFormatter(); f.locale = .current; f.setLocalizedDateFormatFromTemplate("EEEEdMMMM"); return f.string(from: now) }()
        let title = first.isEmpty ? greeting : "\(greeting), \(first)"
        return VStack(alignment: .leading, spacing: Space.s) {
            Button { nav.open("More", "MyDetails") } label: {
                HStack(spacing: Space.m) {
                    ZStack {
                        Circle().fill(LinearGradient(colors: [Color.white.opacity(0.33), Color.white.opacity(0.1)], startPoint: .topLeading, endPoint: .bottomTrailing)).frame(width: 40, height: 40)
                        if first.isEmpty { Image(systemName: "person.fill").foregroundStyle(.white) }
                        else { Text(String(first.prefix(1)).uppercased()).font(Brand.display(22, weight: .bold)).foregroundStyle(.white) }
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title).font(Brand.display(26, weight: .bold)).foregroundStyle(.white).lineLimit(2).minimumScaleFactor(0.8)
                        Text(dateText + (countryName.map { " · \(ArrivalLogic.flag(region)) \($0)" } ?? "")).font(.footnote).foregroundStyle(.white.opacity(0.8)).lineLimit(2)
                    }
                    Spacer(minLength: 0)
                }.frame(minHeight: Space.minTouch).contentShape(Rectangle())
            }.buttonStyle(.plain).accessibilityLabel(title).accessibilityHint("Opens My details").accessibilityIdentifier("home-greeting")
                .overlay(alignment: .trailing) {
                    Button { editingHome = true } label: { Image(systemName: "slider.horizontal.3").foregroundStyle(.white).frame(width: Space.minTouch, height: Space.minTouch).contentShape(Rectangle()) }
                        .buttonStyle(.plain).accessibilityLabel("Edit home").accessibilityIdentifier("edit-home")
                }
            HStack(spacing: Space.s) {
                let homeSaved = UserDefaults.standard.string(forKey: "tm_home_zone") != nil
                clock("HERE · \(HomeClock.city(here.identifier))", HomeClock.time(now, zone: here, twentyFourHour: false), homeSaved ? HomeClock.difference(now, here: here, home: home) : HomeClock.day(now, zone: here))
                Button { nav.open("More", "Time") } label: {
                    if homeSaved { clock("HOME · \(HomeClock.city(home.identifier))", HomeClock.time(now, zone: home, twentyFourHour: false), HomeClock.day(now, zone: home)) }
                    else { clock("HOME TIME", "Add", "time back home") }
                }.buttonStyle(.plain).accessibilityIdentifier("home-clock")
            }
        }
        .padding(Space.l).frame(maxWidth: .infinity, alignment: .leading)
        .background(Brand.heroGradient, in: RoundedRectangle(cornerRadius: Space.corner))
        .overlay(RoundedRectangle(cornerRadius: Space.corner).stroke(Brand.gold.opacity(0.35), lineWidth: 1))
    }

    private func clock(_ label: String, _ time: String, _ day: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.caption2.weight(.semibold)).foregroundStyle(.white.opacity(0.8)).lineLimit(1)
            Text(time).font(Brand.display(24, weight: .bold)).foregroundStyle(.white).lineLimit(1)
            Text(day).font(.caption).foregroundStyle(.white.opacity(0.8)).lineLimit(1).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, Space.m).padding(.vertical, Space.s)
        .background(Color.white.opacity(0.15), in: RoundedRectangle(cornerRadius: 16))
    }

    // MARK: 2. Do it now

    private var shortcutGrid: some View {
        let shown = Shortcuts.shown(settings.shortcuts, settings.mode, mostUsedFirst: settings.shortcutsUse, counts: settings.useCounts, phase: phase, hasTrip: hasTrip)
        let cols = type >= .xLarge ? 2 : 4
        return LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: Space.s), count: cols), spacing: Space.s) {
            ForEach(shown, id: \.key) { s in
                Button { settings.bumpShortcut(s.key); if s.key == "newtrip" { TripUi.shared.startForm = true }; nav.open(s) } label: {
                    VStack(spacing: Space.s) {
                        Image(systemName: shortcutIcon(s.icon)).font(.system(size: 18)).foregroundStyle(Brand.gold).frame(width: 40, height: 40)
                            .background(LinearGradient(colors: [Brand.gold.opacity(0.22), Brand.gold.opacity(0.08)], startPoint: .topLeading, endPoint: .bottomTrailing), in: Circle())
                        Text(s.label).font(.system(size: 12, weight: .medium)).foregroundStyle(Brand.ivory).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.85)
                            .frame(maxWidth: .infinity, minHeight: 30, alignment: .top)
                    }
                    .padding(.vertical, Space.m).padding(.horizontal, Space.xs).frame(maxWidth: .infinity, minHeight: Space.minTouch)
                    .background(Brand.softCard, in: RoundedRectangle(cornerRadius: 18)).contentShape(RoundedRectangle(cornerRadius: 18))
                }
                .buttonStyle(.plain).accessibilityLabel(s.label).accessibilityIdentifier("tile-" + s.key)
            }
        }
    }

    // MARK: 3. Next up

    private func nextUp(_ ctx: TravelContext) -> some View {
        let next = plan.sorted.first(where: { $0.timeMillis >= ctx.nowMillis - 30 * 60_000 })
        return BrandCard(title: "Next up") {
            if let e = next {
                let minutes = (e.timeMillis - ctx.nowMillis) / 60_000
                let daysTo = Int64(Calendar.current.dateComponents([.day], from: Calendar.current.startOfDay(for: Date()), to: Calendar.current.startOfDay(for: Date(timeIntervalSince1970: Double(e.timeMillis) / 1000))).day ?? 0)
                HStack(alignment: .firstTextBaseline) {
                    Text(e.title).font(.title3.weight(.semibold)).foregroundStyle(Brand.ivory).lineLimit(2)
                    Spacer(minLength: Space.s)
                    Text(HomePlan.countdown(minutes, daysAway: daysTo)).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                }
                Text(Date(timeIntervalSince1970: Double(e.timeMillis) / 1000).formatted(date: .abbreviated, time: .shortened) + ((e.placeName?.isEmpty == false) ? " · \(e.placeName!)" : "")).font(.subheadline).foregroundStyle(Brand.ivory)
                if let lat = e.lat, let lon = e.lon, let ref = refPoint, minutes > -30 {
                    let d = Geo.distanceKm(ref.lat, ref.lon, lat, lon) * 1000
                    Text(LeaveBy.describe(LeaveBy.estimate(straightLineM: d, eventAtMillis: e.timeMillis)) { Date(timeIntervalSince1970: Double($0) / 1000).formatted(date: .omitted, time: .shortened) }).font(.footnote).foregroundStyle(Brand.gold)
                }
                if let lat = e.lat, let lon = e.lon {
                    Button { directions(lat, lon, e.placeName ?? e.title) } label: { Label("Directions", systemImage: "location.north.fill") }.buttonStyle(GoldButtonStyle()).padding(.top, Space.xs)
                    Button("Open my plan") { nav.open("Trip", "Plan") }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                } else {
                    Button("Open my plan") { nav.open("Trip", "Plan") }.buttonStyle(GoldButtonStyle()).padding(.top, Space.xs)
                }
            } else {
                Text("Nothing planned yet.").font(.title3.weight(.semibold)).foregroundStyle(Brand.ivory)
                Button("Plan something") { nav.open("Trip", "Plan") }.buttonStyle(SoftButtonStyle()).frame(minHeight: Space.minTouch)
            }
        }
    }

    private func directions(_ lat: Double, _ lon: Double, _ name: String) {
        if let u = URL(string: "http://maps.apple.com/?daddr=\(JFormat.fixed(lat, 6)),\(JFormat.fixed(lon, 6))&q=\(Geo.urlEncode(name))") { openURL(u) }
    }

    // MARK: 4. Around you now (from the places already saved on the phone; nothing is fetched here)

    private var aroundYou: some View {
        let ref = refPoint
        let near: [HomePlan.Near] = ref.map { r in HomePlan.around(nearby.saved.places, distanceOf: { Nav.distanceM(r, LatLon($0.lat, $0.lon)) }) } ?? []
        let labels = Dictionary(uniqueKeysWithValues: Nearby.labels.map { ($0.0, $0.1) })
        return VStack(spacing: Space.s) {
            HomeSection(title: "Near me")
            BrandCard {
                if near.isEmpty {
                    Text(ref != nil ? "No saved places here yet." : "Allow location or save your hotel, and saved places will show here.").font(.subheadline).foregroundStyle(Brand.ivory)
                    Button("Find places near me") { nav.open("Explore", "Nearby", arg: "FOOD") }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("find-near-me")
                    Text("Opens Nearby. Nothing is looked up until you press Update there.").font(.footnote).foregroundStyle(Brand.muted)
                } else {
                    ForEach(near, id: \.place.id) { n in
                        Button { nav.open("Explore", "Nearby", arg: n.place.category, id: n.place.id) } label: {
                            HStack(spacing: Space.m) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(n.place.name.isEmpty ? (labels[n.place.category] ?? "Place") : n.place.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).lineLimit(1)
                                    Text(labels[n.place.category] ?? "").font(.footnote).foregroundStyle(Brand.muted).lineLimit(1)
                                }
                                Spacer(minLength: 0)
                                Text(HomePlan.distance(n.meters)).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                            }.frame(minHeight: Space.minTouch).contentShape(Rectangle())
                        }.buttonStyle(.plain)
                    }
                    Button("See all nearby places") { nav.open("Explore", "Nearby") }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                }
            }
        }
    }

    // MARK: 5. Ready to go

    private var readyToGo: some View {
        let today = DocumentReminders.localToday()
        let home = rates.homeCurrency, rateMap = rates.rates
        var spentTotal = 0.0, spentToday = 0.0
        for e in expenses.expenses where e.category != Insights.settlement {
            guard let v = Insights.homeValue(e, home: home, rates: rateMap) else { continue }
            spentTotal += v
            if Calendar.current.isDateInToday(Date(timeIntervalSince1970: Double(e.dateMillis) / 1000)) { spentToday += v }
        }
        let soonest = docs.live.filter { $0.expiryDay != nil }.min { $0.expiryDay! < $1.expiryDay! }
        let input = HomePlan.ReadyInput(mapAreas: mapAreas, hotelSaved: hotel != nil, missingLanguageName: nil, contacts: checkIn.state.contactPhone.isEmpty ? 0 : 1,
                                        soonestDocTitle: soonest?.title, soonestDocDaysLeft: soonest?.expiryDay.map { ExpiryLogic.daysLeft($0, today: today) },
                                        spentToday: spentToday, dailyLimit: Allowance.decode(UserDefaults.standard.string(forKey: "tm_allowance")).dailyHome, budget: settings.budget, spentTotal: spentTotal, home: home)
        // iOS keeps languages in the system (Apple's translator downloads them when first used), so the app cannot check a language pack: that line is left out
        let items = HomePlan.sorted(HomePlan.ready(input).filter { $0.key != "lang" })
        let problems = items.filter { !$0.ok }, fine = items.filter { $0.ok }
        let todo = problems.count
        return VStack(spacing: Space.s) {
            HomeSection(title: "Ready to go")
            BrandCard {
                Text(todo == 0 ? "All set. Everything important is ready." : "\(todo) thing\(todo == 1 ? "" : "s") to do").font(.subheadline.weight(.semibold)).foregroundStyle(todo == 0 ? Brand.gold : Brand.ivory)
                ForEach(Array(problems.prefix(3)), id: \.key) { it in
                    HStack(spacing: Space.s) {
                        Image(systemName: "exclamationmark.triangle.fill").font(.footnote).foregroundStyle(Brand.danger).frame(width: 20).accessibilityLabel("Needs attention")
                        Text(it.text).font(.subheadline).foregroundStyle(Brand.ivory).frame(maxWidth: .infinity, alignment: .leading)
                        if let fix = it.fixLabel {
                            Button { nav.open(it.fixGroup ?? "Home", it.fixSub ?? "Home") } label: {
                                Text(fix).font(.footnote.weight(.semibold)).multilineTextAlignment(.center).foregroundStyle(Brand.gold).padding(.horizontal, Space.m).frame(minHeight: Space.minTouch)
                                    .overlay(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1))
                            }.buttonStyle(.plain).frame(maxWidth: 150).accessibilityIdentifier("ready-fix-" + it.key)
                        }
                    }.frame(minHeight: Space.minTouch)
                }
                if problems.count > 3 {
                    Button("\(problems.count - 3) more to check") { nav.open("Trip", "Ready") }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("ready-more")
                }
                if !fine.isEmpty { Text("Fine: " + fine.map { $0.text }.joined(separator: ", ")).font(.footnote).foregroundStyle(Brand.muted) }
            }
        }
    }

    // MARK: 6. Safety

    private var safety: some View {
        let region = Locale.current.region?.identifier
        let name = region.flatMap { Locale.current.localizedString(forRegionCode: $0) }
        return VStack(spacing: Space.s) {
            HomeSection(title: "Safety" + (name.map { " · \($0)" } ?? ""))
            BrandCard {
                ForEach(Array(EmergencyData.forCountry(region).prefix(2)), id: \.number) { n in
                    HStack {
                        Text("\(n.label): \(n.number)").font(.subheadline).foregroundStyle(Brand.ivory)
                        Spacer(minLength: Space.s)
                        if let u = URL(string: "tel:\(n.number)") { Link(destination: u) { Label("Call", systemImage: "phone.fill") }.buttonStyle(SoftButtonStyle()).frame(minHeight: Space.minTouch) }
                    }
                }
                HStack(spacing: Space.s) {
                    outlined("Share my location") { shareLocation() }.accessibilityIdentifier("share-location")
                    outlined("Medical card") { nav.open("More", "SOS") }
                }
                Button("More numbers and help card") { nav.open("More", "SOS") }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
            }
        }
    }

    private func outlined(_ text: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(text).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).multilineTextAlignment(.center).frame(maxWidth: .infinity, minHeight: Space.minTouch)
                .overlay(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1))
        }.buttonStyle(.plain)
    }

    /// Opens a text to your first emergency contact with your last known position; opens SOS if there is no contact or no position.
    private func shareLocation() {
        let phone = checkIn.state.contactPhone
        guard !phone.isEmpty, let fix = CLLocationManager().location else { nav.open("More", "SOS"); return }
        let age = Int64(max(0, Date().timeIntervalSince(fix.timestamp)) / 60)
        let body = SosLogic.smsBody(lat: fix.coordinate.latitude, lon: fix.coordinate.longitude, accuracyM: Float(fix.horizontalAccuracy), ageMinutes: age, name: profile.profile.name)
        let digits = String(phone.unicodeScalars.filter { $0.properties.generalCategory == .decimalNumber || $0 == "+" })
        var c = URLComponents(); c.scheme = "sms"; c.path = digits; c.queryItems = [URLQueryItem(name: "body", value: body)]
        if let u = c.url { openURL(u) } else { nav.open("More", "SOS") }
    }

    // MARK: 7. kind of trip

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
                        VStack(spacing: Space.xs) {
                            Image(systemName: modeIcon(m)).font(.title3).foregroundStyle(on ? Brand.ink : Brand.muted).frame(width: 46, height: 46)
                                .background(on ? Brand.gold : Brand.cardRaised, in: Circle())
                            Text(shortLabel(m)).font(.caption2.weight(on ? .bold : .regular)).foregroundStyle(on ? Brand.gold : Brand.muted).lineLimit(1).minimumScaleFactor(0.8)
                        }.frame(maxWidth: .infinity, minHeight: Space.minTouch).contentShape(Rectangle())
                    }.buttonStyle(.plain).accessibilityLabel(shortLabel(m)).accessibilityAddTraits(on ? .isSelected : []).accessibilityIdentifier("mode-" + m.rawValue)
                }
            }
            Text(settings.mode.blurb).font(.footnote).foregroundStyle(Brand.muted)
        }
    }

    // MARK: 8. This month

    private var thisMonth: some View {
        let m = Calendar.current.component(.month, from: Date())
        return VStack(spacing: Space.s) {
            HomeSection(title: "This month", actionLabel: "See all") { nav.open("Explore", "Seasons") }
            BrandCard {
                Text(ideas.isEmpty ? "Ideas for \(Destinations.monthName(m))" : "Best in \(Destinations.monthName(m)): " + ideas.joined(separator: ", ")).font(.subheadline).foregroundStyle(ideas.isEmpty ? Brand.muted : Brand.ivory)
            }
        }
        .task {
            await DestinationCatalog.shared.load()
            ideas = Destinations.bestIn(DestinationCatalog.shared.all, m).prefix(3).map { $0.name }
        }
    }

    // MARK: 9. more options (closed)

    private func moreOptions(_ ctx: TravelContext) -> some View {
        BrandCard {
            Button { withAnimation { showAll.toggle() } } label: {
                HStack {
                    Text(showAll ? "Tips and what works now" : "More options: tips, what works right now").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.muted)
                    Spacer(minLength: 0)
                    Image(systemName: showAll ? "chevron.up" : "chevron.down").foregroundStyle(Brand.muted)
                }.frame(minHeight: Space.minTouch).contentShape(Rectangle())
            }.buttonStyle(.plain).accessibilityIdentifier("home-more-options")
            if showAll {
                ForEach(settings.mode.tips, id: \.self) { Text("• \($0)").font(.footnote).foregroundStyle(Brand.ivory) }
                ForEach(HomeScope.capabilities(ctx), id: \.name) { c in
                    let mark = c.status == .ready ? "✓" : c.status == .limited ? "~" : "✗"
                    Text("\(mark) \(c.name): \(c.detail)").font(.footnote).foregroundStyle(Brand.muted)
                }
            }
        }
    }
}

// MARK: - Edit shortcuts

/// Choose, remove and reorder up to eight shortcuts. Changes apply when you press Save.
struct EditShortcutsSheet: View {
    let mode: TravelMode
    let onSave: ([String], Bool) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var keys: [String]
    @State private var byUse: Bool

    let suggested: [String]

    init(start: [String], mostUsed: Bool, mode: TravelMode, suggested: [String]? = nil, onSave: @escaping ([String], Bool) -> Void) {
        _keys = State(initialValue: start); _byUse = State(initialValue: mostUsed); self.mode = mode; self.suggested = suggested ?? Shortcuts.defaults(mode); self.onSave = onSave
    }

    var body: some View {
        NavigationStack {
            List {
                Section("Your shortcuts (\(keys.count) of \(Shortcuts.MAX))") {
                    ForEach(Array(keys.enumerated()), id: \.element) { i, k in
                        if let s = Shortcuts.find(k) {
                            HStack(spacing: Space.xs) {
                                Image(systemName: shortcutIcon(s.icon)).foregroundStyle(Brand.gold).frame(width: 28)
                                Text(s.label).foregroundStyle(Brand.ivory).lineLimit(1)
                                Spacer(minLength: 0)
                                iconButton("arrow.up", "Move \(s.label) up", enabled: i > 0) { keys = Shortcuts.move(keys, i, -1) }
                                iconButton("arrow.down", "Move \(s.label) down", enabled: i < keys.count - 1) { keys = Shortcuts.move(keys, i, 1) }
                                iconButton("xmark", "Remove \(s.label)", enabled: true) { keys = Shortcuts.remove(keys, k) }
                            }.frame(minHeight: Space.minTouch)
                        }
                    }
                    Toggle("Most used first", isOn: $byUse).tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch)
                }
                Section(keys.count >= Shortcuts.MAX ? "The grid is full. Remove one to add another." : "Add more") {
                    ForEach(Shortcuts.all.filter { !keys.contains($0.key) }, id: \.key) { s in
                        Button { keys = Shortcuts.add(keys, s.key) } label: {
                            HStack {
                                Image(systemName: shortcutIcon(s.icon)).foregroundStyle(Brand.muted).frame(width: 28)
                                Text(s.label).foregroundStyle(keys.count < Shortcuts.MAX ? Brand.ivory : Brand.muted)
                                Spacer(minLength: 0)
                                Text("Add").foregroundStyle(keys.count < Shortcuts.MAX ? Brand.gold : Brand.muted)
                            }.frame(minHeight: Space.minTouch).contentShape(Rectangle())
                        }.disabled(keys.count >= Shortcuts.MAX).accessibilityIdentifier("add-" + s.key)
                    }
                    Button("Use the suggested set for \(mode.label.lowercased())") { keys = suggested }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian.ignoresSafeArea())
            .navigationTitle("Edit shortcuts").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { onSave(keys, byUse); dismiss() } }
            }
        }
    }

    private func iconButton(_ symbol: String, _ label: String, enabled: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { Image(systemName: symbol).foregroundStyle(enabled ? Brand.ivory : Brand.muted.opacity(0.4)).frame(width: Space.minTouch, height: Space.minTouch).contentShape(Rectangle()) }
            .buttonStyle(.plain).disabled(!enabled).accessibilityLabel(label)
    }
}

enum NotificationState {
    static func allowed() async -> Bool {
        let s = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        return s == .authorized || s == .provisional || s == .ephemeral || s == .notDetermined      // not asked yet is not "off"
    }
}

// MARK: - The decoy Home (its own plain cards; nothing from the real trip)

struct DecoyHomeView: View {
    @Environment(RateStore.self) private var rates
    @Environment(PlanStore.self) private var plan
    @Environment(ExpenseStore.self) private var expenses
    @Environment(DocumentStore.self) private var docs

    var body: some View {
        let now = Date()
        let today = DocumentReminders.localToday(now)
        let sum = Insights.summarize(expenses.expenses, home: rates.homeCurrency, rates: rates.rates, today: today, zone: .current)
        let next = plan.sorted.first(where: { $0.timeMillis >= Int64(now.timeIntervalSince1970 * 1000) })
        let region = Locale.current.region?.identifier
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Your trip").font(Brand.display(26, weight: .bold)).foregroundStyle(.white)
                        Text(now.formatted(date: .abbreviated, time: .shortened)).font(.body).foregroundStyle(.white.opacity(0.8))
                    }
                    .padding(20).frame(maxWidth: .infinity, alignment: .leading)
                    .background(Brand.heroGradient, in: RoundedRectangle(cornerRadius: 24)).overlay(RoundedRectangle(cornerRadius: 24).stroke(Brand.gold.opacity(0.35), lineWidth: 1))
                    BrandCard(title: "Next up") {
                        if let e = next {
                            Text(e.title).font(.headline).foregroundStyle(Brand.ivory)
                            Text(Date(timeIntervalSince1970: Double(e.timeMillis) / 1000).formatted(date: .abbreviated, time: .shortened)).font(.footnote).foregroundStyle(Brand.muted)
                        } else { Text("Nothing planned.").font(.subheadline).foregroundStyle(Brand.ivory) }
                        NavigationLink("Open my plan") { PlanView() }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                    }
                    NavigationLink { ExpensesView() } label: {
                        VStack(spacing: 8) {
                            Image(systemName: "mic.fill").font(.title3).foregroundStyle(Brand.gold).frame(width: 46, height: 46).background(Brand.gold.opacity(0.15), in: Circle())
                            Text("Add expense").font(.subheadline.weight(.medium)).foregroundStyle(Brand.ivory)
                        }.frame(maxWidth: .infinity).padding(.vertical, 14).background(Brand.softCard, in: RoundedRectangle(cornerRadius: 20))
                    }.buttonStyle(.plain)
                    BrandCard(title: "Trip spending") {
                        if expenses.expenses.isEmpty { Text("No expenses yet. Tap Add expense and just say what you spent.").font(.subheadline).foregroundStyle(Brand.ivory) }
                        else { Text(CurrencyLogic.format(sum.total, code: rates.homeCurrency) + " " + rates.homeCurrency).font(Brand.display(26, weight: .bold)).foregroundStyle(Brand.ivory) }
                    }
                    BrandCard(title: "Documents") {
                        let urgent = docs.live.filter { [.expired, .urgent, .soon].contains(ExpiryLogic.status($0.expiryDay, today: today)) }
                        if urgent.isEmpty { Text(docs.live.isEmpty ? "Store your passport and tickets, and get a reminder before they expire." : "All documents are fine.").font(.subheadline).foregroundStyle(Brand.ivory) }
                        ForEach(urgent) { d in Text(d.title + ": " + ExpiryLogic.describe(d.expiryDay, today: today)).font(.footnote).foregroundStyle(Brand.danger) }
                        NavigationLink("Open documents") { DocumentsView() }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                    }
                    BrandCard(title: "Emergency" + (region.flatMap { Locale.current.localizedString(forRegionCode: $0) }.map { " · " + $0 } ?? "")) {
                        ForEach(Array(EmergencyData.forCountry(region).prefix(2)), id: \.number) { n in
                            HStack {
                                Text("\(n.label): \(n.number)").font(.subheadline).foregroundStyle(Brand.ivory)
                                Spacer(minLength: 8)
                                if let u = URL(string: "tel:\(n.number)") { Link(destination: u) { Label("Call", systemImage: "phone.fill") }.buttonStyle(SoftButtonStyle()) }
                            }
                        }
                    }
                    BrandFooter()
                }
                .padding(.horizontal, 16).padding(.top, 4)
            }
            .brandPage().toolbar(.hidden, for: .navigationBar)
        }
    }
}
