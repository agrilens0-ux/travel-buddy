import SwiftUI
import TravelMateCore

// Home round 2 cards (docs/NAVIGATION.md "Home round 2"): My trip, Today, Money today, "Works without signal?", and the Edit home sheet.
// The order and visibility come from HomeCards (saved in TripSettings.homeCards). Nothing here starts a network request.

private func tzTitle(_ id: String, now: Date) -> String {
    guard let z = TimeZone(identifier: id) else { return "" }
    let s = z.secondsFromGMT(for: now), h = abs(s) / 3600, m = abs(s) % 3600 / 60
    return "\(HomeClock.city(id)) time (UTC\(s < 0 ? "-" : "+")\(h)\(m == 0 ? "" : ":" + String(format: "%02d", m)))"
}

/// My trip: the hero for the active trip, or "NO TRIP YET / Where to next?" with one gold button.
struct HomeTripCard: View {
    @Environment(AppNav.self) private var nav
    @Environment(AppModel.self) private var model
    @Environment(TripsModel.self) private var trips
    @Environment(PlanStore.self) private var plan
    @Environment(DocumentStore.self) private var docs
    @Environment(PlacesStore.self) private var places
    @Environment(RateStore.self) private var rates
    @Environment(CheckInStore.self) private var checkIn
    @Environment(MedicalStore.self) private var medical
    @Environment(CountryService.self) private var country
    @MainActor private var maps: OfflineMaps { SharedMaps.instance }
    @State private var tick = 0

    var body: some View {
        let _ = tick
        card.task(id: (trips.active(today: tripToday())?.id ?? "") + "|" + String(plan.events.count) + "|" + String(docs.live.count)) {
            let today = tripToday()
            guard let t = trips.active(today: today) else { return }
            let env = ReadyEnv(rates: rates, docs: docs, plan: plan, places: places, checkIn: checkIn, medical: medical, trips: trips, ready: model.stores?.readyKV.map { TripReadyStore($0) }, country: country, maps: maps)
            let checks = await ReadyGather.checks(t, today: today, env: env)       // off the first frame, the same checks as the Trip page
            ReadinessCache.value[t.id] = TripReadiness.summary(checks); tick += 1
        }
    }

    @ViewBuilder private var card: some View {
        let today = DocumentReminders.localToday()
        if let t = ActiveTripBridge.source.active(today: today) {
            let phase = TripPhase.of(startDay: t.startDay, endDay: t.endDay, today: today)
            let summary: ReadySummary? = t.readyTotal > 0 ? ReadySummary(done: t.readyPercent, total: 100) : nil
            VStack(spacing: Space.s) {
            Button { nav.open("Trip", "TripHub") } label: {
                VStack(alignment: .leading, spacing: Space.s) {
                    HStack(spacing: Space.m) {
                        Text(ArrivalLogic.flag(t.countryIso.isEmpty ? nil : t.countryIso)).font(.system(size: 34))
                        VStack(alignment: .leading, spacing: 2) {
                            Text("MY TRIP").font(.caption2.weight(.semibold)).foregroundStyle(.white.opacity(0.8))
                            Text(t.name).font(Brand.display(26, weight: .bold)).foregroundStyle(.white).lineLimit(2)
                        }
                        Spacer(minLength: 0)
                        Image(systemName: "chevron.right").foregroundStyle(.white.opacity(0.8))
                    }
                    Text(HomeCards.tripLine(startDay: t.startDay, endDay: t.endDay, plannedDays: t.plannedDays, today: today)).font(.title3.weight(.semibold)).foregroundStyle(.white).accessibilityIdentifier("trip-line")
                    if phase == .after { EmptyView() }          // no readiness bar after the trip
                    else if t.readyTotal > 0 {
                        ProgressView(value: Double(t.readyPercent) / 100).tint(.white)
                        Text(HomeCards.readinessText(percent: t.readyPercent, total: t.readyTotal)).font(.footnote.weight(.semibold)).foregroundStyle(.white.opacity(0.9))
                    } else { Text("Checking…").font(.footnote).foregroundStyle(.white.opacity(0.8)) }
                }
                .padding(Space.l).frame(maxWidth: .infinity, alignment: .leading).frame(minHeight: Space.minTouch)
                .background(Brand.heroGradient, in: RoundedRectangle(cornerRadius: Space.corner))
                .overlay(RoundedRectangle(cornerRadius: Space.corner).stroke(Brand.gold.opacity(0.35), lineWidth: 1))
            }.buttonStyle(.plain).accessibilityIdentifier("home-trip-hero")
            // ONE gold button by phase: before = get ready (not shown at 100%), on the trip = take me back, after = start a new trip
            if let label = HomeCards.primaryLabel(phase, summary) {
                Button(label) {
                    switch phase {
                    case .before: nav.open("Trip", "Ready")
                    case .on: nav.open("Trip", "Back")
                    case .after: TripUi.shared.startForm = true; nav.open("Trip", "Trips")
                    }
                }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("home-primary")
            }
            }
        } else {
            VStack(alignment: .leading, spacing: Space.s) {
                Text("NO TRIP YET").font(.caption.weight(.semibold)).foregroundStyle(Brand.gold)
                Text("Where to next?").font(Brand.display(26, weight: .bold)).foregroundStyle(Brand.ivory)
                Text("Add where you are going and when. Home then shows your day and your plan.").font(.footnote).foregroundStyle(Brand.muted)
                Button("Start a trip") { TripUi.shared.startForm = true; nav.open("Trip", "Trips") }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("start-trip")
            }
            .padding(Space.l).frame(maxWidth: .infinity, alignment: .leading)
            .background(Brand.card, in: RoundedRectangle(cornerRadius: Space.corner))
            .overlay(RoundedRectangle(cornerRadius: Space.corner).stroke(Brand.gold.opacity(0.3), lineWidth: 1))
            .accessibilityIdentifier("home-no-trip")
        }
    }
}

/// Today: the saved weather line (cache only, never fetched here) and the next three Plan items.
struct HomeTodayCard: View {
    @Environment(TripsModel.self) private var trips
    @Environment(AppNav.self) private var nav
    @Environment(PlanStore.self) private var plan
    @Environment(FactsStore.self) private var facts
    var body: some View {
        let now = Date(), nowMs = Int64(now.timeIntervalSince1970 * 1000)
        let today = DocumentReminders.localToday()
        let trip = ActiveTripBridge.source.active(today: today)
        let zone = trip.flatMap { TimeZone(identifier: $0.zoneId) } ?? TimeZone.current
        let h24 = !(DateFormatter.dateFormat(fromTemplate: "j", options: 0, locale: .current) ?? "").contains("a")
        // the active trip's own Plan items (all items without a trip); repeats expanded, finished and cancelled left out, today first, then the next days
        let mine = (trips.active(today: tripToday())).map { TripMath.eventsFor($0, plan.sorted, trips.links) } ?? plan.sorted
        let startOfToday = Int64(Calendar(identifier: .gregorian).startOfDay(for: now).timeIntervalSince1970 * 1000)
        let occ = PlanLogic.expand(mine, extraOf: { plan.extra($0) }, from: min(startOfToday, nowMs), to: nowMs + 60 * 86_400_000).filter { PlanLogic.statusOf($0, now: nowMs) == .upcoming }
        let upcoming = occ.prefix(3).map { (id: $0.key, title: $0.event.title, ms: $0.startMillis, place: $0.event.placeName) }
        let zToday = DocumentReminders.localToday(now, zone)
        let iso: String = { let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = zone; f.dateFormat = "yyyy-MM-dd"; return f.string(from: now) }()
        let ageH = max(0, nowMs - facts.saved.forecastAt) / 3_600_000
        let weather = HomeCards.weatherLine(facts.forecast, todayIso: iso, ageHours: facts.saved.forecastAt > 0 ? ageH : 0)
        VStack(spacing: Space.s) {
            HomeSection(title: "Today")
            BrandCard {
                if !weather.isEmpty { Text(weather).font(.subheadline).foregroundStyle(Brand.ivory).accessibilityIdentifier("today-weather") }
                if upcoming.isEmpty {
                    if trip == nil && plan.sorted.isEmpty {
                        Text("Start a trip and your day shows here").font(.subheadline).foregroundStyle(Brand.ivory)
                        Button("Start a trip") { TripUi.shared.startForm = true; nav.open("Trip", "Trips") }.buttonStyle(SoftButtonStyle()).frame(minHeight: Space.minTouch)
                    } else {
                        Text("Nothing planned yet").font(.subheadline).foregroundStyle(Brand.ivory)
                        Button("Add to my plan") { nav.open("Trip", "Plan") }.buttonStyle(SoftButtonStyle()).frame(minHeight: Space.minTouch)
                    }
                } else {
                    ForEach(Array(upcoming), id: \.id) { e in
                        HStack(alignment: .firstTextBaseline, spacing: Space.m) {
                            Text(HomeCards.timeText(e.ms, zone: zone, h24: h24)).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(width: 74, alignment: .leading)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(e.title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).lineLimit(2)
                                Text(HomeCards.dayText(e.ms, today: zToday, zone: zone) + ((e.place?.isEmpty == false) ? " · \(e.place!)" : "")).font(.footnote).foregroundStyle(Brand.muted).lineLimit(1)
                            }
                            Spacer(minLength: 0)
                        }.frame(minHeight: Space.minTouch)
                    }
                    if zone.identifier != TimeZone.current.identifier { Text("Times are in \(tzTitle(zone.identifier, now: now))").font(.footnote).foregroundStyle(Brand.muted) }
                    Button("Open my plan") { nav.open("Trip", "Plan") }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                }
            }
        }.accessibilityIdentifier("home-today")
    }
}

/// Money today: read only, in the home currency, for the active trip's heading (all expenses without a trip).
struct HomeMoneyCard: View {
    @Environment(AppNav.self) private var nav
    @Environment(ExpenseStore.self) private var store
    @Environment(RateStore.self) private var rates
    @Environment(TripSettings.self) private var settings
    var body: some View {
        let today = DocumentReminders.localToday()
        let trip = ActiveTripBridge.source.active(today: today)
        let ledger = trip.flatMap { $0.ledger.isEmpty ? nil : $0.ledger }
        let home = rates.homeCurrency
        let budget = MoneyOverviewCard.budgetHome(heading: ledger, ledgers: store.ledgers, settings: settings, home: home, rates: rates.rates) ?? 0
        let o = MoneyOverview.build(store.expenses, heading: ledger, home: home, rates: rates.rates, budgetHome: nil, today: today)
        VStack(spacing: Space.s) {
            HomeSection(title: "Money today")
            BrandCard {
                if o.count == 0 {
                    Text("Nothing spent yet").font(.subheadline).foregroundStyle(Brand.ivory)
                    Button("Add an expense") { nav.open("Money", "Expenses", arg: "add") }.buttonStyle(SoftButtonStyle()).frame(minHeight: Space.minTouch)
                } else {
                    Text(HomeCards.moneyLine(spentToday: o.today, spentTrip: o.spent, budget: budget, home: home)).font(.subheadline).foregroundStyle(Brand.ivory).accessibilityIdentifier("money-line")
                    if let f = HomeCards.budgetFraction(spentTrip: o.spent, budget: budget) { ProgressView(value: Double(f)).tint(f >= 1 ? Brand.danger : Brand.gold) }
                    Button("Open Money") { nav.open("Money", "Expenses") }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                }
            }
        }
    }
}

/// "Works without signal?": offline map, language pack and emergency contact, each a tick or a warning with a one-tap fix.
struct HomeOfflineCard: View {
    let mapAreas: Int
    @Environment(AppNav.self) private var nav
    @Environment(CheckInStore.self) private var checkIn
    var body: some View {
        let contact = !checkIn.state.contactPhone.isEmpty
        VStack(spacing: Space.s) {
            HomeSection(title: "Works without signal?")
            BrandCard {
                HStack(spacing: Space.s) {
                    chip("Offline map", ok: mapAreas > 0) { nav.open("Explore", "Maps") }
                    chip("Languages", ok: true) { nav.open("More", "Languages") }
                    chip("Emergency contact", ok: contact) { nav.open("More", "Safety") }
                }
                Text("Language packs are managed by iOS (Settings > Apps > Translate), so this chip only opens the page.").font(.caption).foregroundStyle(Brand.muted)
            }
        }.accessibilityIdentifier("home-offline")
    }

    private func chip(_ text: String, ok: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Image(systemName: ok ? "checkmark.circle.fill" : "exclamationmark.triangle.fill").foregroundStyle(ok ? Brand.gold : Brand.danger)
                Text(text).font(.caption.weight(.semibold)).foregroundStyle(Brand.ivory).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.8)
            }.frame(maxWidth: .infinity, minHeight: Space.minTouch + 12).padding(.vertical, Space.xs)
                .background(Brand.softCard, in: RoundedRectangle(cornerRadius: 16)).contentShape(RoundedRectangle(cornerRadius: 16))
        }.buttonStyle(.plain).accessibilityLabel(text + (ok ? ", ready" : ", needs attention")).accessibilityIdentifier("offline-chip-" + text)
    }
}

/// Edit home: every card with up and down arrows and an on/off switch. Shortcuts and Safety are always shown.
struct EditHomeSheet: View {
    let onSave: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var entries: [HomeCards.Entry]

    init(saved: String, onSave: @escaping (String) -> Void) { _entries = State(initialValue: HomeCards.decode(saved)); self.onSave = onSave }

    var body: some View {
        NavigationStack {
            List {
                Section("Cards, top to bottom") {
                    ForEach(Array(entries.enumerated()), id: \.element.card) { i, e in
                        HStack(spacing: Space.xs) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(e.card.title).foregroundStyle(Brand.ivory).lineLimit(2)
                                if e.card.locked { Text("Always shown").font(.caption).foregroundStyle(Brand.muted) }
                            }
                            Spacer(minLength: 0)
                            arrow("arrow.up", "Move \(e.card.title) up", i > 0) { entries = HomeCards.move(entries, index: i, delta: -1) }
                            arrow("arrow.down", "Move \(e.card.title) down", i < entries.count - 1) { entries = HomeCards.move(entries, index: i, delta: 1) }
                            Toggle("", isOn: Binding(get: { e.visible || e.card.locked }, set: { entries = HomeCards.setVisible(entries, card: e.card, visible: $0) }))
                                .labelsHidden().tint(Brand.gold).disabled(e.card.locked).accessibilityLabel("Show \(e.card.title)")
                        }.frame(minHeight: Space.minTouch)
                    }
                }
                Section { Button("Reset to the default order") { entries = HomeCards.decode("") }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian.ignoresSafeArea())
            .navigationTitle("Edit home").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { onSave(HomeCards.encode(entries)); dismiss() } }
            }
        }
    }

    private func arrow(_ symbol: String, _ label: String, _ enabled: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { Image(systemName: symbol).foregroundStyle(enabled ? Brand.ivory : Brand.muted.opacity(0.4)).frame(width: Space.minTouch, height: Space.minTouch).contentShape(Rectangle()) }
            .buttonStyle(.plain).disabled(!enabled).accessibilityLabel(label)
    }
}
