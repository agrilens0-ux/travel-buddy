import SwiftUI
import UIKit
import TravelMateCore

/// My plan (Android PlanScreen.kt): meetings, flights, dinners as Day | Week | Agenda, with a type, an end time, custom reminders, a time zone, repeat, status and a
/// leave-by estimate. "All my plan" switch (off = only the active trip). Everything extra about an item is kept in `tm_plan`. Nothing leaves the phone.
/// iPhone difference: linked FILES are not offered (an iPhone file link would stop working after a restart); linked Documents are.
struct PlanView: View {
    @Environment(PlanStore.self) private var store
    @Environment(TripsModel.self) private var trips
    @Environment(DocumentStore.self) private var docs
    @Environment(PlacesStore.self) private var places
    private enum Tab: String, CaseIterable { case day = "Day", week = "Week", agenda = "Agenda" }
    @State private var tab = Tab.day
    @State private var showAll = false
    @State private var destClock = true
    @State private var selectedDay: Int64?
    @State private var weekAnchor: Int64?
    @State private var earlier = false
    @State private var form: PlanFormState?
    @State private var detail: PlanOccItem?
    @State private var shareURL: ShareItems?
    @State private var note: String?

    private var trip: Trip? { trips.active(today: tripToday()) }
    private var phone: TimeZone { .current }
    private var zone: TimeZone { destClock && trip != nil ? PlanLogic.destinationZone(tripTz: trip!.tz, countryZones: [], phone: phone) : phone }
    private var events: [PlanEvent] { showAll || trip == nil ? store.events : TripMath.eventsFor(trip!, store.events, trips.links) }
    private func nowMs() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    private var occs: [PlanOcc] {
        let n = nowMs()
        return PlanLogic.expand(events, extraOf: { store.extra($0) }, from: n - 400 * 86_400_000, to: n + 800 * 86_400_000)
    }

    var body: some View {
        let today = TripMath.dayOf(nowMs(), zone: zone)
        let all = occs
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "My plan", subtitle: showAll || trip == nil ? "All your plans" : trip!.name, icon: "calendar")
                Toggle("All my plan", isOn: $showAll).tint(Brand.gold).foregroundStyle(Brand.ivory).disabled(trip == nil).padding(.horizontal, Space.xs).accessibilityIdentifier("plan-all")
                zoneNote
                SegmentedTabs(labels: Tab.allCases.map { $0.rawValue }, selected: tab.rawValue) { tab = Tab(rawValue: $0) ?? .day }
                switch tab {
                case .day: dayTab(all, today: today)
                case .week: weekTab(all, today: today)
                case .agenda: agendaTab(all, today: today)
                }
                Button { form = PlanFormState(day: selectedDay ?? today, zone: zone, tripTz: trip?.tz ?? "") } label: { Label("Add activity", systemImage: "plus") }
                    .buttonStyle(GoldButtonStyle()).accessibilityIdentifier("plan-add")
                HStack(spacing: Space.s) {
                    Button("Export to calendar (.ics)") { exportIcs(all) }.buttonStyle(SoftButtonStyle()).disabled(all.isEmpty)
                    Button("Clear past items") { clearPast() }.buttonStyle(SoftButtonStyle()).disabled(all.isEmpty)
                }
                if let note { Text(note).font(.footnote).foregroundStyle(Brand.gold) }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .sheet(item: $form) { f in PlanFormView(state: f) { saved in save(saved) } }
        .sheet(item: $detail) { w in PlanDetailView(occ: w.occ, zone: zone, onEdit: { detail = nil; DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { form = PlanFormState(editing: w.occ, zone: zone) } }, onChange: { detail = nil }) }
        .sheet(item: $shareURL) { s in ShareSheet(items: s.items) }
    }

    // MARK: zone note

    @ViewBuilder private var zoneNote: some View {
        if let t = trip, !t.tz.isEmpty, !PlanLogic.sameClock(t.zone, phone, at: Date()) {
            VStack(alignment: .leading, spacing: Space.xs) {
                Text("Destination time is \(PlanLogic.offsetText(t.zone, at: Date())), your phone shows \(PlanLogic.offsetText(phone, at: Date())).").font(.footnote).foregroundStyle(Brand.muted)
                HStack(spacing: Space.s) {
                    chip("Destination time", on: destClock) { destClock = true }
                    chip("Phone time", on: !destClock) { destClock = false }
                }
            }.frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func chip(_ t: String, on: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(t).font(.footnote.weight(on ? .bold : .medium)).foregroundStyle(on ? Brand.ink : Brand.ivory).padding(.horizontal, Space.m).frame(minHeight: 36)
                .background(on ? Brand.gold : Color.clear, in: Capsule()).overlay(Capsule().stroke(Brand.gold.opacity(on ? 1 : 0.4), lineWidth: 1))
        }.buttonStyle(.plain)
    }

    // MARK: Day

    private func dayChips(_ all: [PlanOcc], today: Int64) -> [Int64] {
        let tripDays: [Int64] = (trip.map { t in t.hasDates && !showAll ? TripMath.dayList(t).compactMap { $0.date } : [] }) ?? []
        return PlanLogic.chipDays(tripDays: tripDays, itemDays: all.map { TripMath.dayOf($0.startMillis, zone: zone) }.filter { $0 >= today - 2 && $0 <= today + 60 }, today: today)
    }

    private func dayTab(_ all: [PlanOcc], today: Int64) -> some View {
        let chips = dayChips(all, today: today)
        let sel = selectedDay.flatMap { chips.contains($0) ? $0 : nil } ?? (chips.contains(today) ? today : chips.first ?? today)
        let list = all.filter { TripMath.dayOf($0.startMillis, zone: zone) == sel }
        let tripDays = trip.map { t in t.hasDates && !showAll ? TripMath.dayList(t) : [] } ?? []
        return VStack(alignment: .leading, spacing: Space.s) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: Space.s) {
                    ForEach(chips, id: \.self) { d in
                        let on = d == sel
                        let n = tripDays.first { $0.date == d }?.number
                        Button { selectedDay = d } label: {
                            VStack(spacing: 2) {
                                Text(n.map { "Day \($0)" } ?? (d == today ? "Today" : dayFmt(d, "EEE"))).font(.subheadline.weight(.bold)).foregroundStyle(on ? Brand.ink : Brand.goldBright)
                                Text(dayFmt(d, "d MMM")).font(.caption).foregroundStyle(on ? Brand.ink : Brand.muted)
                            }.padding(.horizontal, Space.m).frame(minWidth: 64, minHeight: Space.minTouch)
                                .background(on ? Brand.gold : Color.clear, in: RoundedRectangle(cornerRadius: 18)).overlay(RoundedRectangle(cornerRadius: 18).stroke(on ? Brand.gold : Brand.gold.opacity(0.4), lineWidth: 1))
                        }.buttonStyle(.plain).accessibilityIdentifier("plan-day-\(d)")
                    }
                }
            }
            Text((tripDays.first { $0.date == sel }.map { "Day \($0.number) - " } ?? "") + dayFmt(sel, "d MMMM yyyy (EEE)")).font(Brand.display(20, weight: .semibold)).foregroundStyle(Brand.goldBright)
            if list.isEmpty {
                BrandCard { Text("Nothing planned for this day. Tap Add activity.").font(.subheadline).foregroundStyle(Brand.muted) }
            } else {
                ForEach(Array(list.enumerated()), id: \.element.key) { i, o in occCard(o, number: i + 1) }
            }
        }
    }

    // MARK: Week

    private func weekTab(_ all: [PlanOcc], today: Int64) -> some View {
        let anchor = weekAnchor ?? selectedDay ?? today
        let days = PlanLogic.weekDays(anchor)
        return VStack(alignment: .leading, spacing: Space.s) {
            HStack {
                Button { weekAnchor = anchor - 7 } label: { Image(systemName: "chevron.left").frame(width: Space.minTouch, height: Space.minTouch) }.accessibilityLabel("Previous week")
                Spacer()
                Text("\(dayFmt(days[0], "d MMM")) - \(dayFmt(days[6], "d MMM yyyy"))").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                Spacer()
                Button { weekAnchor = anchor + 7 } label: { Image(systemName: "chevron.right").frame(width: Space.minTouch, height: Space.minTouch) }.accessibilityLabel("Next week")
            }.foregroundStyle(Brand.gold)
            ForEach(days, id: \.self) { d in
                let list = all.filter { TripMath.dayOf($0.startMillis, zone: zone) == d }
                BrandCard(title: dayFmt(d, "EEEE d MMM") + (d == today ? "  \u{00B7}  Today" : "")) {
                    if list.isEmpty { Text("Nothing planned").font(.footnote).foregroundStyle(Brand.muted) }
                    ForEach(Array(list.enumerated()), id: \.element.key) { i, o in occCard(o, number: i + 1) }
                }
            }
        }
    }

    // MARK: Agenda

    private func agendaTab(_ all: [PlanOcc], today: Int64) -> some View {
        let n = nowMs()
        let shown = all.filter { earlier || PlanLogic.statusOf($0, now: n) != .completed || TripMath.dayOf($0.startMillis, zone: zone) >= today }
        let groups = PlanLogic.groupByDay(shown, zone: zone)
        return VStack(alignment: .leading, spacing: Space.s) {
            Button(earlier ? "Hide earlier items" : "Show earlier items") { earlier.toggle() }.buttonStyle(SoftButtonStyle())
            if groups.isEmpty { BrandCard { Text("Nothing planned. Tap Add activity.").font(.subheadline).foregroundStyle(Brand.muted) } }
            ForEach(Array(groups.enumerated()), id: \.offset) { _, g in
                BrandCard(title: dayFmt(g.day, "EEEE d MMMM yyyy") + (g.day == today ? "  \u{00B7}  Today" : "")) {
                    ForEach(Array(g.items.enumerated()), id: \.element.key) { i, o in occCard(o, number: i + 1) }
                }
            }
        }
    }

    // MARK: card

    private func icon(_ t: PlanType) -> String {
        switch t { case .flight: return "airplane"; case .hotel: return "bed.double.fill"; case .meeting: return "person.2.fill"; case .sight: return "camera.fill"; case .food: return "fork.knife"; case .transport: return "car.fill"; case .other: return "calendar" }
    }

    private func occCard(_ o: PlanOcc, number: Int) -> some View {
        let e = o.event, x = o.extra, now = nowMs()
        let st = PlanLogic.statusOf(o, now: now)
        let end = o.endMillis > 0 ? o.endMillis : 0
        let len = end > 0 ? PlanLogic.durationLabel((end - o.startMillis) / 60_000) : ""
        return Button { detail = PlanOccItem(occ: o) } label: {
            HStack(alignment: .top, spacing: Space.m) {
                Image(systemName: icon(x.typeFor(e))).foregroundStyle(Brand.gold).frame(width: 28, height: 28).overlay(Circle().stroke(Brand.gold.opacity(0.6), lineWidth: 1))
                VStack(alignment: .leading, spacing: 3) {
                    Text(clock(o.startMillis) + (end > 0 ? " - " + clock(end) : "")).font(.subheadline.weight(.semibold)).foregroundStyle(st == .cancelled ? Brand.muted : Brand.gold)
                    Text(e.title).font(.body.weight(.medium)).foregroundStyle(st == .cancelled ? Brand.muted : Brand.ivory).strikethrough(st == .cancelled)
                    if let p = e.placeName, !p.isEmpty { Text(p).font(.footnote).foregroundStyle(Brand.muted) }
                    HStack(spacing: 6) {
                        if !len.isEmpty { tag(len) }
                        if st != .upcoming { tag(st.label) } else if PlanLogic.isNow(o, now: now) { tag("On now") }
                        tag("Reminder " + PlanLogic.leadsSummary(x.effectiveLeads))
                        if o.repeats { tag("Repeats") }
                        if !x.confirmation.isEmpty { tag("Booking") }
                    }
                }
                Spacer(minLength: 0)
            }.padding(.vertical, Space.xs).frame(minHeight: Space.minTouch).contentShape(Rectangle())
        }.buttonStyle(.plain).accessibilityIdentifier("plan-card")
    }

    private func tag(_ t: String) -> some View {
        Text(t).font(.caption2).foregroundStyle(Brand.goldBright).padding(.horizontal, 8).padding(.vertical, 3).background(Brand.gold.opacity(0.18), in: Capsule())
    }

    private func clock(_ ms: Int64) -> String { TripExport.clock(ms, zone) }

    private func dayFmt(_ d: Int64, _ p: String) -> String {
        let f = DateFormatter(); f.dateFormat = p; f.timeZone = TimeZone(secondsFromGMT: 0); f.locale = Locale(identifier: "en")
        return f.string(from: Date(timeIntervalSince1970: Double(d) * 86_400 + 43_200))
    }

    // MARK: actions

    private func save(_ s: PlanFormState) {
        let e = s.event(), x = s.extra()
        if let id = s.editId {
            var u = e; u.id = id; u.clientId = store.events.first { $0.id == id }?.clientId
            store.update(u); store.setExtra(id, x)
        } else {
            let id = store.insert(e, extra: x)
            if let t = trip { trips.link(.event, id, t.id) }
        }
        selectedDay = TripMath.dayOf(e.timeMillis, zone: x.zone)
        note = s.editId == nil ? "Added to your plan." : "Saved."
    }

    private func exportIcs(_ all: [PlanOcc]) {
        let f = FileManager.default.temporaryDirectory.appendingPathComponent("Travel Buddy plan.ics")
        do { try Ics.buildPlan(all, now: nowMs()).write(to: f, atomically: true, encoding: .utf8); shareURL = ShareItems(items: [f]) } catch { note = "The calendar file could not be made." }
    }

    /// Removes finished one-time items. A repeating item is never deleted.
    private func clearPast() {
        let n = nowMs(); var removed = 0
        for o in occs where !o.repeats && PlanLogic.statusOf(o, now: n) == .completed && o.startMillis < n - 86_400_000 { store.delete(o.event.id); removed += 1 }
        note = removed == 0 ? "No past items to clear." : "Cleared \(removed) past item\(removed == 1 ? "" : "s")."
    }
}

struct PlanOccItem: Identifiable { let occ: PlanOcc; var id: String { occ.key } }
