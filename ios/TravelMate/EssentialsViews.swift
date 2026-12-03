import SwiftUI
import TravelMateCore

struct TimeView: View {
    @Environment(TripSettings.self) private var settings
    @State private var adding = false

    var body: some View {
        TimelineView(.periodic(from: .now, by: 20)) { ctx in
            let now = ctx.date; let here = TimeZone.current; let home = settings.homeZone; let h24 = false
            List {
                Section("Here") { clock(HomeClock.time(now, zone: here, twentyFourHour: h24), HomeClock.day(now, zone: here), HomeClock.city(here.identifier)) }
                Section("Home") {
                    clock(HomeClock.time(now, zone: home, twentyFourHour: h24), HomeClock.day(now, zone: home), HomeClock.city(home.identifier))
                    Text("\(HomeClock.dayNote(now, here: here, home: home)) at home · you are \(HomeClock.difference(now, here: here, home: home))").font(.footnote).foregroundStyle(.secondary)
                    Picker("Home time zone", selection: Binding(get: { settings.homeZoneId }, set: { settings.homeZoneId = $0 })) {
                        ForEach(zoneChoices(including: settings.homeZoneId), id: \.self) { Text(HomeClock.city($0)).tag($0) }
                    }
                }
                Section("Other cities") {
                    ForEach(settings.worldZones, id: \.self) { id in
                        let z = HomeClock.parse(id) ?? here
                        HStack { VStack(alignment: .leading) { Text(WorldClock.city(id)); Text("\(WorldClock.dayNote(here: here, zone: z, at: now)) · \(WorldClock.isWorking(z, at: now) ? "working hours" : "outside working hours")").font(.footnote).foregroundStyle(WorldClock.isWorking(z, at: now) ? .green : .secondary) }
                            Spacer(); Text(HomeClock.time(now, zone: z, twentyFourHour: h24)).font(.title3.monospacedDigit()) }
                            .swipeActions { Button("Remove", role: .destructive) { settings.removeWorld(id) } }
                    }
                    if settings.worldZones.count < WorldClock.max { Button("Add a city") { adding = true } }
                }
            }
        }
        .navigationTitle("Time")
        .sheet(isPresented: $adding) { AddCitySheet() }
    }

    private func clock(_ time: String, _ day: String, _ city: String) -> some View {
        HStack { VStack(alignment: .leading) { Text(city).font(.headline); Text(day).font(.footnote).foregroundStyle(.secondary) }; Spacer(); Text(time).font(.largeTitle.monospacedDigit()) }
    }
    private func zoneChoices(including id: String) -> [String] {
        let all = TimeZone.knownTimeZoneIdentifiers.filter { $0.contains("/") && !$0.hasPrefix("Etc/") }
        return all.contains(id) ? all : [id] + all
    }
}

struct AddCitySheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(TripSettings.self) private var settings
    @State private var query = ""
    var body: some View {
        NavigationStack {
            List(TimeZone.knownTimeZoneIdentifiers.filter { $0.contains("/") && !$0.hasPrefix("Etc/") && (query.isEmpty || WorldClock.city($0).localizedCaseInsensitiveContains(query)) }, id: \.self) { id in
                Button(WorldClock.city(id) + "  ·  " + id.split(separator: "/").first!) { settings.addWorld(id); dismiss() }
            }.searchable(text: $query).navigationTitle("Add a city").toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }
    }
}

struct LegacyPackingView: View {
    @Environment(PackingStore.self) private var store
    @Environment(TripSettings.self) private var settings
    @State private var kind = Packing.pack
    @State private var custom = ""
    @State private var note = ""

    var body: some View {
        let items = store.list(kind); let p = Packing.progress(items)
        List {
            Section {
                Picker("List", selection: $kind) { Text("Packing").tag(Packing.pack); Text("Before I leave").tag(Packing.home) }.pickerStyle(.segmented)
                Picker("Trip type", selection: Binding(get: { settings.mode }, set: { settings.mode = $0 })) { ForEach(TravelMode.allCases, id: \.self) { Text($0.label).tag($0) } }
                Button("Add the \(settings.mode.label) list") { let n = store.addTemplate(kind: kind, mode: settings.mode); note = n == 0 ? "Everything is already on your list." : "Added \(n) things." }
                if !note.isEmpty { Text(note).font(.footnote) }
                if !items.isEmpty { ProgressView(value: Double(p.done), total: Double(max(p.total, 1))) { Text("\(p.done) of \(p.total) done") } }
            }
            ForEach(Dictionary(grouping: items, by: { $0.category }).keys.sorted(), id: \.self) { cat in
                Section(cat) {
                    ForEach(items.filter { $0.category == cat }) { it in
                        Button { store.toggle(it.id) } label: { HStack { Image(systemName: it.done ? "checkmark.circle.fill" : "circle"); Text(it.text).strikethrough(it.done).foregroundStyle(.primary) } }
                            .swipeActions { Button("Delete", role: .destructive) { store.delete(it.id) } }
                    }
                }
            }
            Section("Add your own") { HStack { TextField("Something to remember", text: $custom); Button("Add") { store.addCustom(kind: kind, category: "My items", text: custom); custom = "" } } }
        }.navigationTitle("Packing")
    }
}

struct MedicalCardView: View {
    @Environment(MedicalStore.self) private var store
    @State private var c = MedicalCard()
    @State private var saved = false
    var body: some View {
        Form {
            Section("Medical card (encrypted on this phone)") {
                TextField("Full name", text: $c.fullName); TextField("Blood group", text: $c.bloodGroup)
                TextField("Allergies", text: $c.allergies); TextField("Conditions", text: $c.conditions); TextField("Medication", text: $c.medications)
                TextField("Insurance", text: $c.insurance); TextField("Embassy", text: $c.embassy)
            }
            Button("Save") { store.save(c); c = store.card; saved = true }
            if saved { Text("Saved.").foregroundStyle(.secondary) }
            let lines = SosLogic.cardLines(store.card)
            if !lines.isEmpty { Section("What a doctor sees") { ForEach(Array(lines.enumerated()), id: \.offset) { _, l in LabeledContent(l.0, value: l.1) }; ShareLink("Share as text", item: lines.map { "\($0.0): \($0.1)" }.joined(separator: "\n")) } }
            Section("If I lose my passport") { ForEach(Array(SosLogic.lostPassportSteps.enumerated()), id: \.offset) { i, s in Text("\(i + 1). \(s)").font(.footnote) } }
        }.navigationTitle("Medical card").onAppear { c = store.card }
    }
}
