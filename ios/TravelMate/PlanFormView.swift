import SwiftUI
import UIKit
import TravelMateCore

/// Everything the Plan form edits (Android PlanForm.kt). `editId` is nil for a new item.
struct PlanFormState: Identifiable {
    var id = UUID()
    var editId: Int64?
    var type = PlanType.other
    var title = "", startText = "", endText = "", place = "", confirmation = "", notes = ""
    var day: Date
    var lengthMin: Int?
    var tz = ""
    var repeatKind = RepeatKind.none
    var until: Date
    var leads: [Int] = [PlanLogic.defaultLead]
    var customAmount = "", customUnit = "min"
    var lat: Double?, lon: Double?
    var leaveAlert = false
    var docIds: [Int64] = []
    var status: PlanStatus?
    var skipDays: Set<Int64> = []
    var files: [PlanFile] = []
    var clientId: Int64?
    var leaveAt: Int64 = 0
    var tripTz = ""

    init(day: Int64, zone: TimeZone, tripTz: String) {
        let st = PlanLogic.defaultStart(now: Date(), zone: zone, wantedDay: day)         // the next full hour on the clock the form shows
        self.day = TripDays.date(st.day); until = TripDays.date(st.day + 7); self.tripTz = tripTz
        tz = tripTz.isEmpty || zone.identifier == TimeZone.current.identifier ? "" : zone.identifier
        startText = String(format: "%02d:%02d", st.minutes / 60, st.minutes % 60)
    }

    init(editing o: PlanOcc, zone: TimeZone) {
        let e = o.event, x = o.extra
        editId = e.id; type = x.typeFor(e); title = e.title; place = e.placeName ?? ""; lat = e.lat; lon = e.lon; notes = e.notes; confirmation = x.confirmation
        tz = x.tz; let z = x.zone
        day = TripDays.date(TripMath.dayOf(e.timeMillis, zone: z)); startText = TripExport.clock(e.timeMillis, z)
        if x.endMillis > e.timeMillis { lengthMin = Int((x.endMillis - e.timeMillis) / 60_000) }
        repeatKind = x.repeatRule.kind; until = TripDays.date(x.repeatRule.active ? x.repeatRule.untilDay : TripMath.dayOf(e.timeMillis, zone: z) + 7)
        leads = x.leads ?? [PlanLogic.defaultLead]; leaveAlert = x.leaveAlert; leaveAt = x.leaveAtMillis; docIds = x.docIds; status = x.status; skipDays = x.skipDays; files = x.files; clientId = e.clientId
    }

    var zoneValue: TimeZone { tz.isEmpty ? .current : (TimeZone(identifier: tz) ?? .current) }
    var dayNumber: Int64 { TripDays.day(day) }

    func startMillis() -> Int64? { PlanTime.toMillis(epochDay: dayNumber, time: startText, zone: zoneValue) }
    func endMillis() -> Int64? {
        guard let s = startMillis() else { return nil }
        if let l = lengthMin { return s + Int64(l) * 60_000 }
        if endText.trimmingCharacters(in: .whitespaces).isEmpty { return nil }
        return PlanTime.toMillis(epochDay: dayNumber, time: endText, zone: zoneValue)
    }
    var repeatValue: Repeat { Repeat(kind: repeatKind, untilDay: TripDays.day(until)) }

    func problem(now: Int64) -> String? {
        if !endText.trimmingCharacters(in: .whitespaces).isEmpty && lengthMin == nil && PlanTime.parse(endText) == nil { return "Use an end time like 15:30 or 3:30 pm." }
        return PlanLogic.problem(title: title, startMillis: startMillis(), endMillis: endMillis(), repeatRule: repeatValue, now: now, firstDay: dayNumber)
    }

    func event() -> PlanEvent {
        PlanEvent(id: editId ?? 0, title: GroupSanitize.text(title, 100), timeMillis: startMillis() ?? 0, notes: notes, placeName: place.trimmingCharacters(in: .whitespaces).isEmpty ? nil : place.trimmingCharacters(in: .whitespaces), lat: lat, lon: lon, clientId: clientId)
    }

    func extra() -> PlanExtra {
        var x = PlanExtra()
        x.type = type; x.endMillis = endMillis() ?? 0; x.leads = leads == [PlanLogic.defaultLead] ? nil : leads
        x.confirmation = confirmation.trimmingCharacters(in: .whitespacesAndNewlines); x.docIds = docIds; x.files = files; x.status = status
        x.repeatRule = repeatValue; x.skipDays = skipDays; x.tz = tz; x.leaveAlert = leaveAlert; x.leaveAtMillis = leaveAlert ? leaveAt : 0
        return x
    }
}

/// The form to add or change a Plan item: type, what, day, start, length or end, time zone, repeat, reminders, place, leave-by, booking number, documents, notes.
struct PlanFormView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(PlacesStore.self) private var places
    @Environment(DocumentStore.self) private var docs
    @Environment(TripsModel.self) private var trips
    @State private var s: PlanFormState
    let onSave: (PlanFormState) -> Void
    @State private var problem: String?
    /// The "More options" fold: closed for a new activity, open by itself when something in it is already set.
    @State private var more: Bool
    private enum Field { case start, end }
    @FocusState private var focus: Field?
    @State private var fresh: Field?

    init(state: PlanFormState, onSave: @escaping (PlanFormState) -> Void) {
        _s = State(initialValue: state); self.onSave = onSave
        _more = State(initialValue: state.editId != nil && PlanLogic.hasMoreOptions(repeats: state.repeatKind != .none, leads: state.leads, confirmation: state.confirmation, hasDocsOrFiles: !state.docIds.isEmpty || !state.files.isEmpty, notes: state.notes, leaveAlert: state.leaveAlert))
    }

    /// "Set in More options: repeats, reminders, ..." for what is set while the fold is closed.
    private var moreSummary: String {
        var p: [String] = []
        if s.repeatKind != .none { p.append("repeats") }
        if s.leads != [PlanLogic.defaultLead] { p.append("reminders") }
        if s.leaveAlert { p.append("leave alert") }
        if !s.confirmation.trimmingCharacters(in: .whitespaces).isEmpty || !s.docIds.isEmpty || !s.files.isEmpty { p.append("booking") }
        if !s.notes.trimmingCharacters(in: .whitespaces).isEmpty { p.append("notes") }
        return p.isEmpty ? "" : "Set in More options: " + p.joined(separator: ", ")
    }

    private func cityOf(_ z: TimeZone) -> String { (z.identifier.split(separator: "/").last.map(String.init) ?? z.identifier).replacingOccurrences(of: "_", with: " ") }

    /// Typing replaces the suggested time (the box is "fresh" on the first edit after it gets the cursor); four digits become a time.
    private func typed(_ field: Field, old: String, new: String) -> String {
        let fixed = PlanLogic.typedOverSuggestion(old: old, new: new, fresh: fresh == field)
        if fresh == field { fresh = nil }
        return PlanLogic.autoColon(fixed)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("What") {
                    Picker("Type", selection: $s.type) { ForEach(PlanType.allCases, id: \.self) { Text($0.label).tag($0) } }
                    TextField("What is it?", text: $s.title).accessibilityIdentifier("plan-title")
                }
                Section("When") {
                    DatePicker("Day", selection: $s.day, displayedComponents: .date)
                    TextField("Start (for example 14:30 or 2:30pm)", text: $s.startText).keyboardType(.numbersAndPunctuation).focused($focus, equals: .start).accessibilityIdentifier("plan-start")
                        .onChange(of: s.startText) { o, n in let v = typed(.start, old: o, new: n); if v != n { s.startText = v } }
                    Picker("Length", selection: Binding(get: { s.lengthMin ?? 0 }, set: { s.lengthMin = $0 == 0 ? nil : $0; if $0 != 0 { s.endText = "" } })) {
                        Text("Set an end time instead").tag(0)
                        ForEach(PlanLogic.durations, id: \.self) { Text(PlanLogic.durationLabel(Int64($0))).tag($0) }
                    }
                    if s.lengthMin == nil { TextField("End (optional)", text: $s.endText).keyboardType(.numbersAndPunctuation).focused($focus, equals: .end)
                        .onChange(of: s.endText) { o, n in let v = typed(.end, old: o, new: n); if v != n { s.endText = v } } }
                    if !s.tripTz.isEmpty || !s.tz.isEmpty {
                        Picker("Time zone", selection: $s.tz) {
                            Text("Phone time").tag("")
                            if !s.tripTz.isEmpty { Text("Destination time").tag(s.tripTz) }
                            if !s.tz.isEmpty && s.tz != s.tripTz { Text(s.tz).tag(s.tz) }
                        }
                    }
                    Text(s.tz.isEmpty ? "Times are on the clock of your phone (\(cityOf(.current)))." : "Times are on the clock of your destination (\(cityOf(s.zoneValue))).").font(.footnote).foregroundStyle(Brand.muted)
                }
                Section("Place") {
                    TextField("Where (optional)", text: $s.place)
                    Menu("Choose from my saved places") {
                        ForEach(places.pins.sorted { $0.home && !$1.home }) { p in Button(p.name) { s.place = p.name; s.lat = p.lat; s.lon = p.lon } }
                    }
                    if s.lat != nil { Button("Forget the pinned spot", role: .destructive) { s.lat = nil; s.lon = nil } }
                }
                Section {
                    Button { more.toggle() } label: { Text(more ? "Hide more options" : "More options: repeat, reminders, booking, notes").frame(maxWidth: .infinity) }
                        .accessibilityIdentifier("plan-more")
                    if !more && !moreSummary.isEmpty { Text(moreSummary).font(.footnote).foregroundStyle(Brand.muted) }
                }
                if more {
                    Section("Leave") {
                        Toggle("Remind me when to leave (an estimate)", isOn: $s.leaveAlert).tint(Brand.gold).disabled(s.lat == nil)
                        Text(s.lat == nil ? "Pick a saved place to get a leave-by estimate." : "A rough guide from the distance to where you stay, with no live traffic.").font(.footnote).foregroundStyle(Brand.muted)
                    }
                    Section("Repeat") {
                        Picker("Repeat", selection: $s.repeatKind) { ForEach(RepeatKind.allCases, id: \.self) { Text($0.label).tag($0) } }
                        if s.repeatKind != .none { DatePicker("Until", selection: $s.until, in: s.day..., displayedComponents: .date) }
                    }
                    remindersSection
                    Section("Booking") {
                        TextField("Confirmation number (kept on this phone only)", text: $s.confirmation)
                        if !docs.live.isEmpty {
                            DisclosureGroup("Link documents (\(s.docIds.count))") {
                                ForEach(docs.live) { d in
                                    Toggle(d.title, isOn: Binding(get: { s.docIds.contains(d.id) }, set: { on in if on { s.docIds.append(d.id) } else { s.docIds.removeAll { $0 == d.id } } })).tint(Brand.gold)
                                }
                            }
                        }
                    }
                    Section("Notes") { TextField("Notes (optional)", text: $s.notes, axis: .vertical).lineLimit(2...6) }
                }
                if let problem { Section { Text(problem).foregroundStyle(Brand.danger) } }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian)
            .onChange(of: focus) { _, f in fresh = f }          // the first typing after the cursor lands replaces the suggested time
            .navigationTitle(s.editId == nil ? "Add activity" : "Edit activity").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { save() }.accessibilityIdentifier("plan-save") }
            }
        }.preferredColorScheme(.dark)
    }

    @ViewBuilder private var remindersSection: some View {
                Section("Reminders") {
                    ForEach(PlanLogic.leadChoices, id: \.self) { m in
                        Toggle(PlanLogic.leadLabel(m), isOn: Binding(get: { s.leads.contains(m) }, set: { _ in s.leads = PlanLogic.toggleLead(s.leads, m) })).tint(Brand.gold)
                    }
                    ForEach(s.leads.filter { !PlanLogic.leadChoices.contains($0) }, id: \.self) { m in
                        Toggle(PlanLogic.leadLabel(m), isOn: Binding(get: { true }, set: { _ in s.leads = PlanLogic.toggleLead(s.leads, m) })).tint(Brand.gold)
                    }
                    HStack {
                        TextField("Custom", text: $s.customAmount).keyboardType(.numberPad)
                        Picker("", selection: $s.customUnit) { Text("min").tag("min"); Text("hours").tag("hours"); Text("days").tag("days") }.pickerStyle(.segmented).frame(maxWidth: 190)
                        Button("Add") { if let m = PlanLogic.customLead(amount: s.customAmount, unit: s.customUnit) { s.leads = s.leads.contains(m) ? s.leads : PlanLogic.toggleLead(s.leads, m); s.customAmount = "" } }
                    }
                    Text(s.leads.count >= PlanLogic.maxLeads ? "That is the most (\(PlanLogic.maxLeads) reminders)." : "Up to \(PlanLogic.maxLeads) reminders. Alerts reach you on this phone, with no internet.").font(.footnote).foregroundStyle(Brand.muted)
                }
    }

    private func save() {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        problem = s.problem(now: now)
        guard problem == nil, let start = s.startMillis() else { return }
        var out = s
        // the leave-by moment: from the hotel to the pinned place (an estimate), kept so a notification can be set
        if s.leaveAlert, let la = s.lat, let lo = s.lon, let h = hotel() {
            out.leaveAt = LeaveBy.estimate(straightLineM: Nav.distanceM(LatLon(h.lat, h.lon), LatLon(la, lo)), eventAtMillis: start).leaveAtMillis
        } else { out.leaveAlert = false; out.leaveAt = 0 }
        onSave(out); dismiss()
    }

    private func hotel() -> Pin? {
        if let id = trips.active(today: tripToday())?.hotelPinId, let p = places.pins.first(where: { $0.id == id }) { return p }
        return places.pins.first { $0.home }
    }
}

/// One item opened from the list: its details, a leave-by estimate, and the actions Edit, Mark done, Cancel, Skip this day, Delete.
struct PlanDetailView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(PlanStore.self) private var store
    @Environment(DocumentStore.self) private var docs
    @Environment(PlacesStore.self) private var places
    @Environment(TripsModel.self) private var trips
    let occ: PlanOcc
    let zone: TimeZone
    let onEdit: () -> Void
    let onChange: () -> Void

    private func clock(_ ms: Int64) -> String { TripExport.clock(ms, zone) }

    var body: some View {
        let e = occ.event, x = store.extra(e.id), now = Int64(Date().timeIntervalSince1970 * 1000)
        let st = PlanLogic.statusOf(occ, now: now)
        NavigationStack {
            List {
                Section {
                    Text(e.title).font(.title3.weight(.semibold)).foregroundStyle(Brand.goldBright)
                    Text("\(x.typeFor(e).label)  \u{00B7}  \(TripExport.dateText(TripMath.dayOf(occ.startMillis, zone: zone)))  \u{00B7}  \(clock(occ.startMillis))" + (occ.endMillis > 0 ? " - \(clock(occ.endMillis))" : "")).font(.subheadline)
                    Text("Status: \(st.label)" + (occ.repeats ? "  \u{00B7}  Repeats \(x.repeatRule.kind == .daily ? "every day" : "every week")" : "")).font(.footnote).foregroundStyle(Brand.muted)
                    if let p = e.placeName, !p.isEmpty { Label(p, systemImage: "mappin.and.ellipse") }
                    if !x.confirmation.isEmpty { Button { UIPasteboard.general.string = x.confirmation } label: { Label("Booking: \(x.confirmation) (tap to copy)", systemImage: "number") } }
                    if !e.notes.isEmpty { Text(e.notes).font(.footnote) }
                    Text("Reminder: " + (x.effectiveLeads.isEmpty ? "none" : x.effectiveLeads.sorted(by: >).map { PlanLogic.leadLabel($0) }.joined(separator: ", "))).font(.footnote).foregroundStyle(Brand.muted)
                    if let line = leaveBy(e) { Text(line).font(.footnote).foregroundStyle(Brand.gold) }
                }
                let linked = docs.live.filter { x.docIds.contains($0.id) }
                if !linked.isEmpty { Section("Linked documents") { ForEach(linked) { Label($0.title, systemImage: "doc.text") } } }
                Section {
                    Button("Edit") { dismiss(); onEdit() }
                    if st == .upcoming && !occ.repeats { Button("Mark done") { setStatus(.completed) } }
                    if st != .cancelled { Button("Cancel this activity") { setStatus(.cancelled) } } else { Button("Bring it back") { setStatus(nil) } }
                    if occ.repeats { Button("Skip this day") { var y = x; y.skipDays.insert(TripMath.dayOf(occ.startMillis, zone: x.zone)); store.setExtra(e.id, y); dismiss(); onChange() } }
                    Button("Delete", role: .destructive) { store.delete(e.id); trips.unlink(.event, e.id); dismiss(); onChange() }
                }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian)
            .navigationTitle("Activity").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }.preferredColorScheme(.dark)
    }

    private func setStatus(_ s: PlanStatus?) {
        var y = store.extra(occ.event.id); y.status = s; store.setExtra(occ.event.id, y); dismiss(); onChange()
    }

    /// An estimate from where you stay to the place (a straight line, no live traffic), only for something that has not started.
    private func leaveBy(_ e: PlanEvent) -> String? {
        guard let la = e.lat, let lo = e.lon, occ.startMillis > Int64(Date().timeIntervalSince1970 * 1000) else { return nil }
        let hotel = trips.active(today: tripToday())?.hotelPinId.flatMap { id in places.pins.first { $0.id == id } } ?? places.pins.first { $0.home }
        guard let h = hotel else { return nil }
        let r = LeaveBy.estimate(straightLineM: Nav.distanceM(LatLon(h.lat, h.lon), LatLon(la, lo)), eventAtMillis: occ.startMillis)
        return LeaveBy.describe(r) { TripExport.clock($0, zone) }
    }
}
