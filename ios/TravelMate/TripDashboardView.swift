import SwiftUI
import TravelMateCore

/// Small hand-offs from the Trip dashboard to My trips (open the new-trip form, or edit one trip). Held in memory only, like Android's TripUi.
@Observable
final class TripUi {
    static let shared = TripUi()
    var startForm = false
    var editId: String?
}

/// The Trip tab (Android ui/TripDashboard.kt): the active trip at a glance. A trip switcher, a hero card with the readiness number, the gold
/// "Take me back to my hotel" button, six tiles with real counts, the next planned activity, and the days of the trip with each day's plan (read only).
/// Every number comes from TripMath over the real data; nothing is invented.
struct TripDashboardView: View {
    @Environment(AppNav.self) private var nav
    @Environment(AppModel.self) private var model
    @Environment(TripsModel.self) private var trips
    @Environment(TripSettings.self) private var settings
    @Environment(PlanStore.self) private var plan
    @Environment(DocumentStore.self) private var docs
    @Environment(PackingStore.self) private var packing
    @Environment(PlacesStore.self) private var places
    @Environment(RateStore.self) private var rates
    @Environment(CheckInStore.self) private var checkIn
    @Environment(MedicalStore.self) private var medical
    @Environment(CountryService.self) private var country
    @Environment(ExpenseStore.self) private var expenses
    @MainActor private var maps: OfflineMaps { SharedMaps.instance }
    @State private var checks: [ReadyCheck]?
    @State private var selectedDay = 0

    private var files: TripFileStore { TripFileStore(directory: (model.stores?.root ?? FileManager.default.temporaryDirectory).appendingPathComponent("trips")) }
    @MainActor private var env: ReadyEnv { ReadyEnv(rates: rates, docs: docs, plan: plan, places: places, checkIn: checkIn, medical: medical, trips: trips, ready: model.stores?.readyKV.map { TripReadyStore($0) }, country: country, maps: maps) }

    var body: some View {
        let today = tripToday()
        let active = trips.active(today: today)
        ScrollView {
            VStack(spacing: Space.between) {
                if let t = active {
                    let myEvents = TripMath.eventsFor(t, plan.events, trips.links)
                    let myDocs = TripMath.documentsFor(t, docs.live, trips.links)
                    let myPack = TripMath.packingFor(t, packing.items, trips.links, activeId: t.id)
                    let pp = TripMath.packingProgress(myPack)
                    let summary = checks.map { TripReadiness.summary($0) }
                    let phase = TripPhase.of(t, today: today)
                    let next = TripMath.nextActivity(myEvents, nowMillis: Int64(Date().timeIntervalSince1970 * 1000), zone: t.zone)
                    switcher(t, today: today)
                    hero(t, today: today, summary: summary, phase: phase)
                    actions(t, phase: phase)          // ONE obvious next action by phase (same rule as Home)
                    if phase == .on {
                        // on the trip: what is next today and today's plan come ABOVE the tiles
                        if next != nil { nextCard(next, zone: t.zone) }
                        daysBlock(t, events: myEvents, today: today, phase: phase)
                        tiles(t, events: myEvents.count, docs: myDocs.count, pack: pp, summary: summary)
                    } else {
                        tiles(t, events: myEvents.count, docs: myDocs.count, pack: pp, summary: summary)
                        if next != nil { nextCard(next, zone: t.zone) }          // only when something is planned
                        daysBlock(t, events: myEvents, today: today, phase: phase)
                    }
                } else {
                    emptyState(hasTrips: !trips.trips.isEmpty)
                    Button { nav.open("Trip", "Back") } label: { Label("Take me back", systemImage: "location.north.fill") }
                        .buttonStyle(SoftButtonStyle()).accessibilityIdentifier("take-me-back")
                    BrandCard(title: "My trip tools") {
                        ForEach(TripHubData.items, id: \.sub) { it in NavRow(icon: it.icon, title: it.title, hint: it.hint) { nav.open("Trip", it.sub) } }
                    }
                }
                if settings.mode == .business {
                    BrandCard(title: "Business") {
                        ForEach(TripHubData.business, id: \.sub) { it in NavRow(icon: it.icon, title: it.title, hint: it.hint) { nav.open("Trip", it.sub) } }
                    }
                }
                BrandCard(title: "More for your trip") {
                    NavRow(icon: "mappin.circle.fill", title: "Saved places", hint: "Your pins on the map") { nav.push(IosPages.savedPlaces) }
                    NavRow(icon: "arrow.triangle.turn.up.right.diamond.fill", title: "Directions", hint: "A route to a saved place") { nav.push(IosPages.directions) }
                    NavRow(icon: "cross.case.fill", title: "Medical card", hint: "Allergies and conditions, for a doctor") { nav.push(IosPages.medical) }
                    NavRow(icon: "doc.richtext.fill", title: "Trip sheet (PDF)", hint: "One page to print or share") { nav.push(IosPages.tripSheet) }
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .task(id: (active?.id ?? "") + "|" + String(plan.events.count) + "|" + String(docs.live.count)) {
            trips.adoptImports(files: files, ledgers: expenses.ledgers, expenses: expenses.expenses)
            guard let t = trips.active(today: today) else { checks = nil; return }
            checks = await ReadyGather.checks(t, today: today, env: env)
        }
    }

    // MARK: parts

    private func switcher(_ t: Trip, today: Int64) -> some View {
        Menu {
            ForEach(TripMath.sorted(trips.live, today: today)) { x in
                Button {
                    trips.setActive(x.id); trips.applyHotel(x, places: places); selectedDay = 0
                } label: {
                    Label("\(x.name), \(TripMath.statusText(x, today: today))", systemImage: x.id == t.id ? "checkmark" : "suitcase")
                }
            }
            Divider()
            Button("Start a new trip") { TripUi.shared.startForm = true; nav.open("Trip", "Trips") }
            Button("All my trips") { nav.open("Trip", "Trips") }
        } label: {
            HStack(spacing: Space.s) {
                Image(systemName: "suitcase.fill").foregroundStyle(Brand.gold)
                Text(t.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).lineLimit(1)
                Image(systemName: "arrowtriangle.down.fill").font(.caption2).foregroundStyle(Brand.gold)
            }
            .padding(.horizontal, Space.l).frame(minHeight: Space.minTouch)
            .overlay(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1))
        }
        .frame(maxWidth: .infinity, alignment: .leading).accessibilityLabel("Switch trip").accessibilityIdentifier("trip-switcher")
    }

    private func hero(_ t: Trip, today: Int64, summary: ReadySummary?, phase: TripPhase) -> some View {
        let finished = phase == .after && t.hasDates
        return ZStack(alignment: .topTrailing) {
            VStack(alignment: .leading, spacing: Space.s) {
                Text(finished ? "FINISHED TRIP  \u{00B7}  \(TripMath.statusText(t, today: today).uppercased())" : t.hasDates ? "ACTIVE TRIP  \u{00B7}  \(TripMath.statusText(t, today: today).uppercased())" : "ACTIVE TRIP")
                    .font(.system(size: 13, weight: .semibold)).tracking(1.5).foregroundStyle(Brand.gold).padding(.trailing, 48)
                HStack(spacing: Space.s) {
                    let flag = ArrivalLogic.flag(t.country)
                    if !flag.isEmpty { Text(flag).font(.system(size: 28)) }
                    Text(t.name).font(Brand.display(26, weight: .semibold)).foregroundStyle(Brand.goldBright)
                }.padding(.trailing, 40)
                heroLine("calendar", TripMath.rangeText(t) + (t.hasDates ? " \u{00B7} \(t.dayCount) day\(t.dayCount == 1 ? "" : "s")" : ""))
                if !t.cities.isEmpty { heroLine("mappin.and.ellipse", TripMath.citiesLine(t)) }
                heroLine("person.2.fill", t.travellers.isEmpty ? "\(t.adults) adult\(t.adults == 1 ? "" : "s")" + (t.children > 0 ? ", \(t.children) child\(t.children == 1 ? "" : "ren")" : "") : t.travellers.joined(separator: ", "))
                if !finished { VStack(alignment: .leading, spacing: Space.s) {
                    HStack {
                        Text("Trip readiness").font(.headline).foregroundStyle(Brand.gold)
                        Spacer()
                        Text(summary.map { "\($0.percent)%" } ?? "...").font(.title3.bold()).foregroundStyle(Brand.gold).accessibilityIdentifier("trip-readiness-percent")
                    }
                    ProgressView(value: Double(summary?.percent ?? 0), total: 100).tint(Brand.gold)
                    HStack(spacing: Space.s) {
                        Text(summary.map { "\($0.done) of \($0.total) checks ready" } ?? "Checking...").font(.footnote).foregroundStyle(Brand.ivory)
                        Spacer(minLength: 0)
                        Button { nav.open("Trip", "Ready") } label: {
                            HStack(spacing: 2) { Text("View checklist").lineLimit(1); Image(systemName: "chevron.right") }
                                .font(.subheadline.weight(.medium)).foregroundStyle(Brand.goldBright)
                                .padding(.horizontal, Space.m).frame(minHeight: Space.minTouch).overlay(Capsule().stroke(Brand.gold, lineWidth: 1))
                        }.buttonStyle(.plain).accessibilityIdentifier("view-checklist")
                    }
                }
                .padding(Space.m).background(Color.black.opacity(0.4), in: RoundedRectangle(cornerRadius: 20))
                .overlay(RoundedRectangle(cornerRadius: 20).stroke(Brand.gold.opacity(0.25), lineWidth: 1)) }
            }
            Button { TripUi.shared.editId = t.id; nav.open("Trip", "Trips") } label: {
                Image(systemName: "pencil").foregroundStyle(Brand.goldBright).frame(width: Space.minTouch, height: Space.minTouch).background(Color.black.opacity(0.33), in: Circle())
            }.buttonStyle(.plain).accessibilityLabel("Edit this trip").accessibilityIdentifier("edit-trip")
        }
        .padding(Space.l).frame(maxWidth: .infinity, alignment: .leading)
        .background(Brand.heroGradient, in: RoundedRectangle(cornerRadius: Space.corner))
        .overlay(RoundedRectangle(cornerRadius: Space.corner).stroke(Brand.gold.opacity(0.5), lineWidth: 1))
    }

    private func heroLine(_ icon: String, _ text: String) -> some View {
        HStack(alignment: .top, spacing: Space.s) {
            Image(systemName: icon).foregroundStyle(Brand.gold).frame(width: 20)
            Text(text).font(.subheadline).foregroundStyle(Brand.ivory)
        }
    }

    private func backAction(_ t: Trip) { trips.applyHotel(t, places: places); nav.open("Trip", "Back") }

    /// The gold button and the two outline buttons, by phase. Before: get ready (opens the one Ready page). On the trip: take me back to the hotel.
    /// After: free up space, start a new trip.
    @ViewBuilder private func actions(_ t: Trip, phase: TripPhase) -> some View {
        switch phase {
        case .before:
            Button { nav.open("Trip", "Ready") } label: { Label("Get ready for this trip", systemImage: "checkmark.circle.fill") }
                .buttonStyle(GoldButtonStyle()).accessibilityIdentifier("get-ready")
            outlineRow(t, backTitle: "Take me back")
        case .on:
            Button { backAction(t) } label: { Label("Take me back to my hotel", systemImage: "location.north.fill") }
                .buttonStyle(GoldButtonStyle()).accessibilityIdentifier("take-me-back")
            Button { nav.push("WayBack") } label: { Label("Way back on the map", systemImage: "location.north.circle.fill") }
                .buttonStyle(SoftButtonStyle()).accessibilityIdentifier("way-back-map")
        case .after:
            FreeUpCard()
            Button { TripUi.shared.startForm = true; nav.open("Trip", "Trips") } label: { Label("Start a new trip", systemImage: "suitcase.fill") }
                .buttonStyle(GoldButtonStyle()).accessibilityIdentifier("start-trip")
            outlineRow(t, backTitle: "Take me back")
        }
    }

    private func outlineRow(_ t: Trip, backTitle: String) -> some View {
        HStack(spacing: Space.s) {
            Button { backAction(t) } label: { Text(backTitle).frame(maxWidth: .infinity) }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("take-me-back")
            Button { nav.push("WayBack") } label: { Text("Way back (map)").frame(maxWidth: .infinity) }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("way-back-map")
        }
    }

    private func count(_ n: Int, _ one: String, _ many: String, _ none: String) -> String { n == 0 ? none : n == 1 ? "1 \(one)" : "\(n) \(many)" }

    private func tiles(_ t: Trip, events: Int, docs: Int, pack: (done: Int, total: Int), summary: ReadySummary?) -> some View {
        let list: [(String, String, String, () -> Void)] = [
            ("calendar", "My plan", count(events, "activity", "activities", "Nothing yet"), { nav.open("Trip", "Plan") }),
            ("doc.text.fill", "Documents", docs == 0 ? "None saved" : "\(docs) saved", { nav.open("Trip", "Docs") }),
            ("checkmark.circle.fill", "Ready to go?", summary.map { "\($0.done) of \($0.total) ready" } ?? "Checking...", { nav.open("Trip", "Ready") }),
            ("suitcase.cart.fill", "Packing", pack.total == 0 ? "No list yet" : "\(pack.done) of \(pack.total) items", { nav.open("Trip", "Packing") }),
            ("suitcase.fill", "My trips", count(trips.live.count, "trip", "trips", "None"), { nav.open("Trip", "Trips") }),
            ("person.text.rectangle.fill", "Pickup card", t.travellers.first.map { "For \($0)" } ?? "Show your name", { nav.open("Trip", "PickupCard") }),
            ("sun.max.fill", "Weather", "Forecast, on the Ready to go? page", { nav.open("Trip", "Ready") }),
        ]
        let columns = Array(repeating: GridItem(.flexible(), spacing: Space.s, alignment: .top), count: 3)
        return LazyVGrid(columns: columns, spacing: Space.s) {
            ForEach(Array(list.enumerated()), id: \.offset) { _, x in
                Button(action: x.3) {
                    VStack(alignment: .leading, spacing: 2) {
                        Image(systemName: x.0).font(.title2).foregroundStyle(Brand.gold)
                        Text(x.1).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).lineLimit(2).minimumScaleFactor(0.85)
                        Text(x.2).font(.caption).foregroundStyle(Brand.muted).lineLimit(2)
                    }
                    .padding(Space.m).frame(maxWidth: .infinity, minHeight: 96, alignment: .topLeading)
                    .background(Brand.card, in: RoundedRectangle(cornerRadius: 20))
                    .overlay(RoundedRectangle(cornerRadius: 20).stroke(Brand.gold.opacity(0.4), lineWidth: 1))
                }.buttonStyle(.plain).accessibilityIdentifier("tile-" + x.1).accessibilityElement(children: .combine)
            }
        }
    }

    private func clock(_ ms: Int64, _ zone: TimeZone, _ pattern: String) -> String {
        let f = DateFormatter(); f.dateFormat = pattern; f.timeZone = zone; f.locale = Locale.current
        return f.string(from: Date(timeIntervalSince1970: Double(ms) / 1000))
    }

    /// "Ho Chi Minh" from "Asia/Ho_Chi_Minh".
    private func zoneCity(_ z: TimeZone) -> String { (z.identifier.split(separator: "/").last.map(String.init) ?? z.identifier).replacingOccurrences(of: "_", with: " ") }

    private func nextCard(_ next: NextActivity?, zone: TimeZone) -> some View {
        let differs = !PlanLogic.sameClock(zone, .current, at: Date())
        return BrandCard {
            HStack(spacing: Space.s) {
                Image(systemName: "calendar").foregroundStyle(Brand.gold)
                Text("Next up").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                Spacer(minLength: 0)
                if let n = next { Text(n.whenText + (differs ? " (\(zoneCity(zone)) time)" : "")).font(.footnote.weight(.semibold)).foregroundStyle(Brand.goldBright).padding(.horizontal, Space.m).padding(.vertical, Space.xs).background(Brand.gold.opacity(0.2), in: Capsule()) }
            }
            if let n = next {
                Button { nav.open("Trip", "Plan") } label: {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(n.event.title).font(.headline).foregroundStyle(Brand.ivory)
                            Text(clock(n.event.timeMillis, zone, "EEE, d MMM yyyy")).font(.subheadline).foregroundStyle(Brand.ivory)
                            Text(clock(n.event.timeMillis, zone, "HH:mm") + (n.event.placeName.flatMap { $0.isEmpty ? nil : "  \u{00B7}  " + $0 } ?? "")).font(.subheadline).foregroundStyle(Brand.muted)
                        }
                        Spacer(minLength: 0)
                        Image(systemName: "chevron.right").foregroundStyle(Brand.gold)
                    }.frame(minHeight: Space.minTouch).contentShape(Rectangle())
                }.buttonStyle(.plain)
            } else {
                Text("Nothing is planned yet. Add flights, hotel check-in and meetings to My plan and the next one shows here.").font(.footnote).foregroundStyle(Brand.muted)
                Button("Open my plan") { nav.open("Trip", "Plan") }.buttonStyle(SoftButtonStyle())
            }
        }
    }

    @ViewBuilder
    private func daysBlock(_ t: Trip, events: [PlanEvent], today: Int64, phase: TripPhase) -> some View {
        let days = TripMath.dayList(t)
        if !days.isEmpty {
            let sel = min(max(selectedDay == 0 ? (TripMath.currentDay(t, today: today) ?? 1) - 1 : selectedDay - 1, 0), days.count - 1)
            let d = days[sel]
            BrandCard(title: phase == .on ? "Today's plan" : "Day by day") {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: Space.s) {
                        ForEach(days, id: \.number) { day in
                            let on = day.number - 1 == sel
                            Button { selectedDay = day.number } label: {
                                VStack(spacing: 2) {
                                    Text("Day \(day.number)").font(.subheadline.weight(.bold)).foregroundStyle(on ? Brand.ink : Brand.goldBright)
                                    if let dt = day.date { Text(shortDay(dt) + (dt == today ? " *" : "")).font(.caption).foregroundStyle(on ? Brand.ink : Brand.muted) }
                                }
                                .padding(.horizontal, Space.m).frame(minWidth: 64, minHeight: Space.minTouch)
                                .background(on ? Brand.gold : Color.clear, in: RoundedRectangle(cornerRadius: 18))
                                .overlay(RoundedRectangle(cornerRadius: 18).stroke(on ? Brand.gold : Brand.gold.opacity(0.4), lineWidth: 1))
                            }.buttonStyle(.plain).accessibilityIdentifier("day-\(day.number)")
                        }
                    }
                }
                if let date = d.date {
                    Text(longDay(date) + (date == today ? "  \u{00B7}  Today" : "")).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                    let list = TripMath.eventsOnDay(events, day: date, zone: t.zone)
                    if list.isEmpty {
                        Text("Nothing planned for this day.").font(.footnote).foregroundStyle(Brand.muted)
                        Button("Add to my plan") { nav.open("Trip", "Plan") }.buttonStyle(SoftButtonStyle())
                    } else {
                        ForEach(Array(list.enumerated()), id: \.offset) { i, e in
                            HStack(alignment: .top, spacing: Space.m) {
                                Text("\(i + 1)").font(.footnote).foregroundStyle(Brand.gold).frame(width: 28, height: 28).overlay(Circle().stroke(Brand.gold, lineWidth: 1))
                                VStack(alignment: .leading, spacing: 2) {
                                    Label(clock(e.timeMillis, t.zone, "HH:mm"), systemImage: "clock").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                                    Text(e.title).font(.body.weight(.medium)).foregroundStyle(Brand.ivory)
                                    if let sub = (e.placeName.flatMap { $0.isEmpty ? nil : $0 }) ?? e.notes.split(separator: "\n").first(where: { !$0.trimmingCharacters(in: .whitespaces).isEmpty }).map(String.init) {
                                        Text(sub).font(.footnote).foregroundStyle(Brand.muted).lineLimit(2)
                                    }
                                }
                            }.padding(.top, Space.xs)
                        }
                    }
                } else {
                    Text("This trip has no dates yet, so Plan items cannot be placed on a day. Add the dates with the pencil on the trip card.").font(.footnote).foregroundStyle(Brand.muted)
                }
            }
        }
    }

    private func dayFormat(_ d: Int64, _ p: String) -> String {
        let f = DateFormatter(); f.dateFormat = p; f.timeZone = TimeZone(secondsFromGMT: 0); f.locale = Locale.current
        return f.string(from: Date(timeIntervalSince1970: Double(d) * 86_400))
    }
    private func shortDay(_ d: Int64) -> String { dayFormat(d, "EEE d") }
    private func longDay(_ d: Int64) -> String { dayFormat(d, "EEE, d MMM yyyy") }

    private func emptyState(hasTrips: Bool) -> some View {
        BrandCard(title: hasTrips ? "No active trip" : "Your trip, in one place") {
            Image(systemName: "suitcase.fill").font(.largeTitle).foregroundStyle(Brand.gold)
            Text(hasTrips ? "All your trips are archived. Start a new one, or open My trips and bring one back." : "Start a trip and your plan, documents, packing list, hotel and expenses all follow it. Or import a trip somebody sent you.")
                .font(.subheadline).foregroundStyle(Brand.ivory)
            Button { TripUi.shared.startForm = true; nav.open("Trip", "Trips") } label: { Text("Start a trip") }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("start-trip")
            Button(hasTrips ? "Open my trips" : "Import a trip") { nav.open("Trip", "Trips") }.buttonStyle(SoftButtonStyle())
        }
    }
}
