import SwiftUI
import UIKit
import TravelMateCore

/// "Ready to go?" (Android ReadyToGoScreen.kt): the trip's checklist in four groups. It runs the same 16 checks as the Trip dashboard, so the percentage here is
/// the number on the dashboard. What the phone can see is checked by itself; only what it cannot see (visa, insurance, forex or cash, roaming or eSIM) is a tick
/// you set, kept per trip in `tm_tready`. Honest iPhone differences: speech uses the phone's own service (nothing to download), and an offline map counts when any area is saved.
struct ReadinessView: View {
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
    @State private var checks: [ReadyCheck]?
    @State private var manual: Set<String> = []
    @State private var tick = 0

    private var ready: TripReadyStore? { model.stores?.readyKV.map { TripReadyStore($0) } }
    @MainActor private var env: ReadyEnv { ReadyEnv(rates: rates, docs: docs, plan: plan, places: places, checkIn: checkIn, medical: medical, trips: trips, ready: ready, country: country, maps: maps) }

    var body: some View {
        let today = tripToday()
        let active = trips.active(today: today)
        // with a trip, the trip is the destination; without one the same checklist runs for the country the phone is in
        let trip = active ?? Trip(id: "none", name: "", country: country.current ?? "")
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "Ready to go?", subtitle: active?.name ?? "Check that everything works even with no signal", icon: "checkmark.circle.fill")
                if let list = checks {
                    summaryCard(list, trip: trip)
                    // the Get ready part: shown only when something is missing (there is no separate Get ready page any more)
                    if TripReadiness.summary(list).percent < 100 && active != nil { GetReadyPanel() }
                    ForEach(ReadyGo.groups, id: \.self) { g in
                        let inGroup = list.filter { $0.group == g }
                        if !inGroup.isEmpty { groupCard(g, inGroup, list: list, trip: trip) }
                    }
                    Button { tick += 1 } label: { Text("Check again") }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("ready-check-again")
                } else {
                    Text("Checking...").foregroundStyle(Brand.muted).padding(.top, Space.xl)
                }
                BrandCard(title: "Trip sheet (PDF)") {
                    Text("One printable page with where you stay, your plans, emergency numbers and your document list (numbers are not printed). Handy if your phone dies.").font(.footnote).foregroundStyle(Brand.ivory)
                    Button("Make trip sheet") { nav.push(IosPages.tripSheet) }.buttonStyle(SoftButtonStyle())
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .task(id: "\(trip.id)|\(trip.country)|\(tick)|\(plan.events.count)|\(docs.live.count)") {
            manual = ready?.manual(trip.id) ?? []
            checks = await ReadyGather.checks(trip, today: today, env: env)
        }
    }

    private func summaryCard(_ list: [ReadyCheck], trip: Trip) -> some View {
        let s = TripReadiness.summary(list)
        let where_ = trip.country.isEmpty ? "your trip" : (Locale(identifier: "en").localizedString(forRegionCode: trip.country.uppercased()) ?? "your trip")
        return BrandCard(title: "Ready for \(where_)") {
            HStack(alignment: .bottom) {
                Text("\(s.percent)%").font(Brand.display(36, weight: .bold)).foregroundStyle(Brand.gold).accessibilityIdentifier("ready-percent")
                Spacer()
                Text(ReadyGo.checksText(s) + " done").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
            }
            ProgressView(value: Double(s.percent), total: 100).tint(Brand.gold)
            Text("The same number is on the Trip page. Checks marked Automatic are read from this phone. The others are ticks you set yourself.").font(.footnote).foregroundStyle(Brand.muted)
        }
    }

    private func groupCard(_ g: String, _ inGroup: [ReadyCheck], list: [ReadyCheck], trip: Trip) -> some View {
        let gs = ReadyGo.groupSummary(list, g)
        return BrandCard(title: g) {
            Text(ReadyGo.checksText(gs)).font(.footnote.weight(.semibold)).foregroundStyle(Brand.muted)
            ProgressView(value: Double(gs.done), total: Double(max(gs.total, 1))).tint(Brand.gold)
            ForEach(inGroup, id: \.key) { c in row(c, trip: trip) }
        }
    }

    private func row(_ c: ReadyCheck, trip: Trip) -> some View {
        let isManual = ReadyGo.isManual(c.key)
        let ticked = manual.contains(c.key)
        let byDocument = isManual && c.ok && !ticked           // a saved visa or insurance document passes the check by itself
        return HStack(alignment: .top, spacing: 10) {
            Image(systemName: c.ok ? "checkmark.circle.fill" : "exclamationmark.circle.fill").font(.title3).foregroundStyle(c.ok ? Brand.gold : Brand.danger).accessibilityLabel(c.ok ? "Done" : "Not done")
            VStack(alignment: .leading, spacing: 2) {
                Text(c.title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                Text(c.detail).font(.footnote).foregroundStyle(Brand.muted)
                Text(isManual && !byDocument ? "You tick this" : "Automatic").font(.caption2).foregroundStyle(Brand.gold)
                if !c.ok, ReadyGo.fixFor(c.key) != nil {
                    Button(isManual ? "Open Documents" : "Fix this") { fix(c.key) }.buttonStyle(SoftButtonStyle()).padding(.top, 4)
                }
            }
            Spacer(minLength: 0)
            if isManual && !byDocument {
                Toggle("Tick: \(c.title)", isOn: Binding(get: { ticked }, set: { on in ready?.setTick(trip.id, c.key, on); manual = ready?.manual(trip.id) ?? []; tick += 1 }))
                    .labelsHidden().tint(Brand.gold).accessibilityIdentifier("tick-" + c.key)
            }
        }.padding(.top, Space.s)
    }

    private func fix(_ key: String) {
        guard let f = ReadyGo.fixFor(key) else { return }
        if f.0 == "System" {
            model.expectExternal()
            if let u = URL(string: UIApplication.openNotificationSettingsURLString) { UIApplication.shared.open(u) }
        } else { nav.open(f.0, f.1) }
    }
}
