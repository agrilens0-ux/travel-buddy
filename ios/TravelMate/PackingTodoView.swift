import SwiftUI
import UserNotifications
import TravelMateCore

/// Task reminders for "Before you leave": a local notification N days before the trip starts, at 09:00 (Android docs/TaskReminders.kt). Nothing leaves the phone.
enum TaskReminders {
    static let prefix = "tm.task."
    static func id(_ metaKey: String) -> String { prefix + String(metaKey.unicodeScalars.reduce(UInt64(5381)) { ($0 &* 33) &+ UInt64($1.value) }, radix: 16) }

    static func schedule(key: String, text: String, at millis: Int64) async -> Bool {
        let c = UNUserNotificationCenter.current()
        guard (try? await c.requestAuthorization(options: [.alert, .sound])) == true else { return false }
        let delay = Double(millis - Int64(Date().timeIntervalSince1970 * 1000)) / 1000
        guard delay > 1 else { return false }
        let content = UNMutableNotificationContent(); content.title = "Before you leave"; content.body = text
        try? await c.add(UNNotificationRequest(identifier: id(key), content: content, trigger: UNTimeIntervalNotificationTrigger(timeInterval: delay, repeats: false)))
        return true
    }
    static func cancel(key: String) { UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [id(key)]) }
}

/// Packing and to-do (Android PackingTodoScreen.kt). Two tabs on one list tied to the active trip. "Packing list": suggested from the country, the trip length,
/// the kind of trip, children and the saved forecast; each item has a quantity, the weight of one piece and a bag (Cabin or Checked); a weight card compares the
/// totals with limits you type (the app assumes no allowance); templates save and load a list. "Before you leave": standard tasks with "Remind me" (needs trip dates).
struct PackingView: View {
    @Environment(AppModel.self) private var model
    @Environment(PackingStore.self) private var store
    @Environment(TripsModel.self) private var trips
    @Environment(TripSettings.self) private var settings
    @Environment(FactsStore.self) private var facts
    @Environment(CountryService.self) private var country
    @State private var kind = Packing.pack
    @State private var custom = ""
    @State private var note = ""
    @State private var metas: [String: PackMeta] = [:]
    @State private var editing: PackingItem?
    @State private var templates: [PackTemplate] = []
    @State private var templateName = ""
    @State private var cabinLimit = ""
    @State private var checkedLimit = ""

    private var ready: TripReadyStore? { model.stores?.readyKV.map { TripReadyStore($0) } }
    private var trip: Trip? { trips.active(today: tripToday()) }
    private var tripId: String { trip?.id ?? "none" }

    var body: some View {
        let items: [PackingItem] = { if let t = trip, kind == Packing.pack { return TripMath.packingFor(t, store.list(kind), trips.links, activeId: t.id) }; return store.list(kind) }()
        let p = Packing.progress(items)
        List {
            Section {
                Picker("List", selection: $kind) { Text("Packing list").tag(Packing.pack); Text("Before you leave").tag(Packing.home) }.pickerStyle(.segmented).accessibilityIdentifier("packing-tabs")
                if !items.isEmpty { ProgressView(value: Double(p.done), total: Double(max(p.total, 1))) { Text("\(p.done) of \(p.total) done") } }
                if !note.isEmpty { Text(note).font(.footnote).foregroundStyle(Brand.gold) }
            }
            if kind == Packing.pack { packingHeader(items) } else { tasksHeader }
            ForEach(Dictionary(grouping: items, by: { $0.category }).keys.sorted(), id: \.self) { cat in
                Section(cat) {
                    ForEach(items.filter { $0.category == cat }) { it in row(it) }
                }
            }
            Section("Add your own") {
                HStack {
                    TextField("Something to remember", text: $custom)
                    Button("Add") { add(custom, category: PackPlan.gMine); custom = "" }.disabled(custom.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            if kind == Packing.pack { weightSection(items); templateSection(items) }
        }
        .scrollContentBackground(.hidden).background(Brand.obsidian)
        .navigationTitle("Packing and to-do")
        .onAppear { load() }
        .sheet(item: $editing) { it in PackItemEditor(item: it, meta: metas[key(it)] ?? PackMeta(), isTask: kind == Packing.home, trip: trip, canRemind: trip.map { PackPlan.canRemind($0, today: tripToday()) } ?? false) { m in setMeta(it, m) } }
    }

    private func key(_ it: PackingItem) -> String { PackPlan.metaKey(tripId, it.kind, it.text) }

    private func load() {
        metas = PackPlan.decodeMeta(ready?.text(TripReadyStore.kMeta))
        templates = PackPlan.decodeTemplates(ready?.text(TripReadyStore.kTemplates))
        let lim = limits(); cabinLimit = lim.0.map { JFormat.fixed($0, 1) } ?? ""; checkedLimit = lim.1.map { JFormat.fixed($0, 1) } ?? ""
    }

    private func limits() -> (Double?, Double?) {
        guard let s = ready?.text(TripReadyStore.kLimits), let d = s.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any], let t = o[tripId] as? [String: Any] else { return (nil, nil) }
        let c = (t["c"] as? NSNumber)?.doubleValue ?? 0, k = (t["k"] as? NSNumber)?.doubleValue ?? 0
        return (c > 0 ? c : nil, k > 0 ? k : nil)
    }

    private func saveLimits() {
        guard let r = ready else { return }
        var all = (r.text(TripReadyStore.kLimits)?.data(using: .utf8)).flatMap { (try? JSONSerialization.jsonObject(with: $0)) as? [String: Any] } ?? [:]
        all[tripId] = ["c": Double(cabinLimit.replacingOccurrences(of: ",", with: ".")) ?? 0.0, "k": Double(checkedLimit.replacingOccurrences(of: ",", with: ".")) ?? 0.0]
        if let d = try? JSONSerialization.data(withJSONObject: all, options: [.sortedKeys]) { r.setText(TripReadyStore.kLimits, String(data: d, encoding: .utf8)) }
    }

    private func saveMetas() { ready?.setText(TripReadyStore.kMeta, PackPlan.encodeMeta(metas)) }

    private func setMeta(_ it: PackingItem, _ m: PackMeta) {
        let k = key(it)
        metas[k] = m; saveMetas()
        if it.kind == Packing.home {
            TaskReminders.cancel(key: k)
            if let at = m.remindAt, !it.done { Task { if await TaskReminders.schedule(key: k, text: it.text, at: at) == false { note = "Reminders are off. Turn notifications on in phone Settings." } } }
        }
    }

    /// Adds an item (once per text) and links it to the active trip.
    @discardableResult
    private func add(_ text: String, category: String, meta: PackMeta? = nil) -> PackingItem? {
        store.addCustom(kind: kind, category: category, text: text)
        guard let it = store.list(kind).first(where: { $0.text.caseInsensitiveCompare(GroupSanitize.text(text, 100)) == .orderedSame }) else { return nil }
        if let t = trip { trips.link(.pack, it.id, t.id) }
        if let m = meta { metas[key(it)] = m; saveMetas() }
        return it
    }

    // MARK: packing

    @ViewBuilder
    private func packingHeader(_ items: [PackingItem]) -> some View {
        Section("Suggested for this trip") {
            Button("Add suggested items") {
                let t = trip
                let sug = PackPlan.suggest(country: t?.country ?? country.current ?? "", days: t?.dayCount ?? 0, purpose: t?.purpose ?? .leisure, adults: t?.adults ?? 1, children: t?.children ?? 0, forecast: facts.forecast)
                let new = PackPlan.missing(sug, haveTexts: store.list(Packing.pack).map { $0.text })
                for s in new { add(s.text, category: s.group, meta: PackMeta(qty: s.qty, weightG: s.weightG, bag: s.bag)) }
                note = new.isEmpty ? "Everything suggested is already on your list." : "Added \(new.count) things."
            }.accessibilityIdentifier("packing-suggest")
            Text("Based on the country, how long the trip is, the kind of trip, children and the weather forecast you saved. Weights are typical figures: change them.").font(.footnote).foregroundStyle(Brand.muted)
            Picker("Trip type", selection: Binding(get: { settings.mode }, set: { settings.mode = $0 })) { ForEach(TravelMode.allCases, id: \.self) { Text($0.label).tag($0) } }
            Button("Add the \(settings.mode.label) list") { let n = store.addTemplate(kind: kind, mode: settings.mode); note = n == 0 ? "Everything is already on your list." : "Added \(n) things." }
        }
    }

    private func weightSection(_ items: [PackingItem]) -> some View {
        let t = PackPlan.totals(items.map { metas[key($0)] ?? PackMeta() })
        return Section("Luggage weight") {
            Text("Cabin \(PackPlan.kg(t.cabinG))   Checked \(PackPlan.kg(t.checkedG))   Total \(PackPlan.kg(t.totalG))").font(.subheadline.weight(.semibold))
            if t.unweighed > 0 { Text("\(t.unweighed) item\(t.unweighed == 1 ? " has" : "s have") no weight yet, so the totals are a minimum.").font(.footnote).foregroundStyle(Brand.muted) }
            HStack { Text("Cabin limit (kg)"); TextField("none", text: $cabinLimit).keyboardType(.decimalPad).multilineTextAlignment(.trailing).onChange(of: cabinLimit) { _, _ in saveLimits() } }
            if let s = PackPlan.limitText(totalG: t.cabinG, limitKg: Double(cabinLimit.replacingOccurrences(of: ",", with: "."))) { Text(s).font(.footnote).foregroundStyle(Brand.gold) }
            HStack { Text("Checked limit (kg)"); TextField("none", text: $checkedLimit).keyboardType(.decimalPad).multilineTextAlignment(.trailing).onChange(of: checkedLimit) { _, _ in saveLimits() } }
            if let s = PackPlan.limitText(totalG: t.checkedG, limitKg: Double(checkedLimit.replacingOccurrences(of: ",", with: "."))) { Text(s).font(.footnote).foregroundStyle(Brand.gold) }
            Text("Every ticket has its own allowance, so this app never assumes one: type yours.").font(.footnote).foregroundStyle(Brand.muted)
        }
    }

    private func templateSection(_ items: [PackingItem]) -> some View {
        Section("Templates") {
            HStack {
                TextField("Name for this list", text: $templateName)
                Button("Save") {
                    let ti = items.map { it -> TemplateItem in let m = metas[key(it)] ?? PackMeta(); return TemplateItem(group: it.category, text: it.text, qty: m.qty, weightG: m.weightG, bag: m.bag) }
                    if let l = PackPlan.saveTemplate(templates, PackTemplate(name: templateName, items: ti)) {
                        templates = l; ready?.setText(TripReadyStore.kTemplates, PackPlan.encodeTemplates(l)); note = "Template saved."; templateName = ""
                    } else { note = "Give the template a name and add some items first." }
                }
            }
            ForEach(templates, id: \.name) { t in
                HStack {
                    Button("Load \(t.name)") {
                        let add = PackPlan.templateAdds(t, haveTexts: store.list(Packing.pack).map { $0.text })
                        for i in add { self.add(i.text, category: i.group, meta: PackMeta(qty: i.qty, weightG: i.weightG, bag: i.bag)) }
                        note = add.isEmpty ? "Everything in it is already on your list." : "Added \(add.count) things."
                    }
                    Spacer()
                    Button(role: .destructive) { templates.removeAll { $0.name == t.name }; ready?.setText(TripReadyStore.kTemplates, PackPlan.encodeTemplates(templates)) } label: { Image(systemName: "trash") }.buttonStyle(.borderless)
                }
            }
        }
    }

    // MARK: before you leave

    @ViewBuilder
    private var tasksHeader: some View {
        Section("Standard tasks") {
            Button("Add the standard tasks") {
                let t = trip, now = Int64(Date().timeIntervalSince1970 * 1000)
                var n = 0
                for s in PackPlan.beforeYouLeave(t?.purpose ?? .leisure) where !store.list(Packing.home).contains(where: { $0.text.caseInsensitiveCompare(s.text) == .orderedSame }) {
                    let remind = t.flatMap { PackPlan.reminderAt($0, daysBefore: s.daysBefore, nowMillis: now) }
                    if let it = add(s.text, category: s.group, meta: PackMeta(remindAt: remind)), let r = remind { Task { _ = await TaskReminders.schedule(key: key(it), text: s.text, at: r) } }
                    n += 1
                }
                note = n == 0 ? "The standard tasks are already on your list." : (t.map { PackPlan.canRemind($0, today: tripToday()) } == true ? "Added \(n) tasks, each with a reminder before you leave." : "Added \(n) tasks. Set the trip dates to get reminders.")
            }.accessibilityIdentifier("tasks-add")
            if let t = trip, !PackPlan.canRemind(t, today: tripToday()) { Text("Reminders need a trip with a first day in the future.").font(.footnote).foregroundStyle(Brand.muted) }
            else if trip == nil { Text("Start a trip with dates to get reminders.").font(.footnote).foregroundStyle(Brand.muted) }
        }
    }

    private func row(_ it: PackingItem) -> some View {
        let m = metas[key(it)] ?? PackMeta()
        let detail: [String] = [
            kind == Packing.pack && m.qty > 1 ? "x\(m.qty)" : "", kind == Packing.pack && m.weightG > 0 ? PackPlan.kg(Int64(m.weightG)) : "", kind == Packing.pack ? m.bag.label : "",
            kind == Packing.home && m.remindAt != nil && !it.done ? "Reminder set" : "",
        ].filter { !$0.isEmpty }
        return HStack {
            Button {
                store.toggle(it.id)
                if it.kind == Packing.home, !it.done { TaskReminders.cancel(key: key(it)) }     // a ticked task stays silent
            } label: {
                HStack(spacing: 10) {
                    Image(systemName: it.done ? "checkmark.circle.fill" : "circle").foregroundStyle(Brand.gold)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(it.text).strikethrough(it.done).foregroundStyle(Brand.ivory)
                        if !detail.isEmpty { Text(detail.joined(separator: " \u{00B7} ")).font(.caption).foregroundStyle(Brand.muted) }
                    }
                }
            }.buttonStyle(.plain)
            Spacer(minLength: 0)
            Button { editing = it } label: { Image(systemName: "slider.horizontal.3").foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch) }.buttonStyle(.plain).accessibilityLabel("Edit \(it.text)")
        }
        .swipeActions { Button("Delete", role: .destructive) { TaskReminders.cancel(key: key(it)); metas.removeValue(forKey: key(it)); saveMetas(); store.delete(it.id); trips.unlink(.pack, it.id) } }
    }
}

/// Quantity, weight of one piece and bag for a packing item; the reminder for a task.
private struct PackItemEditor: View {
    @Environment(\.dismiss) private var dismiss
    let item: PackingItem
    @State var meta: PackMeta
    let isTask: Bool, trip: Trip?, canRemind: Bool
    let onSave: (PackMeta) -> Void
    @State private var grams: String
    @State private var remind: Bool
    @State private var days = 1

    init(item: PackingItem, meta: PackMeta, isTask: Bool, trip: Trip?, canRemind: Bool, onSave: @escaping (PackMeta) -> Void) {
        self.item = item; _meta = State(initialValue: meta); self.isTask = isTask; self.trip = trip; self.canRemind = canRemind; self.onSave = onSave
        _grams = State(initialValue: meta.weightG > 0 ? String(meta.weightG) : ""); _remind = State(initialValue: meta.remindAt != nil)
    }

    var body: some View {
        NavigationStack {
            Form {
                if isTask {
                    Section { Toggle("Remind me", isOn: $remind).disabled(!canRemind)
                        if remind { Stepper("\(days) day\(days == 1 ? "" : "s") before the trip, at 09:00", value: $days, in: 0...60) }
                        if !canRemind { Text("Reminders need a trip with a first day in the future.").font(.footnote).foregroundStyle(Brand.muted) } }
                } else {
                    Section(item.text) {
                        Stepper("Quantity: \(meta.qty)", value: $meta.qty, in: 1...99)
                        HStack { Text("Weight of one (grams)"); TextField("0", text: $grams).keyboardType(.numberPad).multilineTextAlignment(.trailing) }
                        Picker("Bag", selection: $meta.bag) { Text("Cabin").tag(Bag.cabin); Text("Checked").tag(Bag.checked) }.pickerStyle(.segmented)
                    }
                }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian)
            .navigationTitle(isTask ? "Task" : "Item").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        var m = meta; m.weightG = min(max(Int(grams) ?? 0, 0), 50_000)
                        if isTask { m.remindAt = nil; if remind, canRemind, let t = trip { m.remindAt = PackPlan.reminderAt(t, daysBefore: days, nowMillis: Int64(Date().timeIntervalSince1970 * 1000)) } }
                        onSave(m); dismiss()
                    }
                }
            }
        }.preferredColorScheme(.dark)
    }
}
