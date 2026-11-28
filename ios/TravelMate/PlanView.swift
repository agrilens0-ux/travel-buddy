import SwiftUI
import TravelMateCore

struct PlanView: View {
    @Environment(PlanStore.self) private var store
    @State private var adding = false

    var body: some View {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        let upcoming = store.sorted.filter { $0.timeMillis >= now }
        let past = store.sorted.filter { $0.timeMillis < now }.reversed()
        List {
            Section("Coming up") {
                if upcoming.isEmpty { Text("Nothing planned. Tap + to add a meeting, flight or dinner.").foregroundStyle(.secondary) }
                ForEach(upcoming) { row($0, now: now) }
            }
            if !past.isEmpty { Section("Past") { ForEach(Array(past)) { row($0, now: now) } } }
            if !store.events.isEmpty { Section { ShareLink("Add all to my calendar (.ics file)", item: icsFile()) } }
        }
        .navigationTitle("Plan")
        .toolbar { Button { adding = true } label: { Image(systemName: "plus") }.accessibilityLabel("Add to plan") }
        .sheet(isPresented: $adding) { AddPlanSheet() }
    }

    private func row(_ e: PlanEvent, now: Int64) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(e.title).font(.headline)
            Text(Date(timeIntervalSince1970: Double(e.timeMillis) / 1000).formatted(date: .abbreviated, time: .shortened) + (e.timeMillis >= now ? " · " + Reminders.describeLead(event: e.timeMillis, now: now) : "")).font(.footnote).foregroundStyle(.secondary)
            if let p = e.placeName { Text(p).font(.footnote) }
        }.swipeActions { Button("Delete", role: .destructive) { store.delete(e.id) } }
    }

    private func icsFile() -> URL {
        let f = FileManager.default.temporaryDirectory.appendingPathComponent("Travel Buddy plan.ics")
        try? Ics.build(store.events, now: Int64(Date().timeIntervalSince1970 * 1000)).write(to: f, atomically: true, encoding: .utf8)
        return f
    }
}

struct AddPlanSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(PlanStore.self) private var store
    @State private var title = ""
    @State private var date = Date()
    @State private var timeText = ""
    @State private var place = ""
    @State private var notes = ""
    @State private var error = ""

    var body: some View {
        NavigationStack {
            Form {
                TextField("What is it?", text: $title)
                DatePicker("Day", selection: $date, displayedComponents: .date)
                TextField("Time (for example 14:30 or 2:30pm)", text: $timeText).keyboardType(.numbersAndPunctuation)
                TextField("Where (optional)", text: $place)
                TextField("Notes (optional)", text: $notes)
                if !error.isEmpty { Text(error).foregroundStyle(.red) }
            }
            .navigationTitle("Add to plan")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { save() } }
            }
        }
    }

    private func save() {
        let day = DocumentReminders.localToday(date)
        guard let ms = PlanTime.toMillis(epochDay: day, time: timeText) else { error = "Write the time like 14:30 or 2:30pm."; return }
        if store.add(title: title, timeMillis: ms, notes: notes, placeName: place) { dismiss() } else { error = "Add a short title." }
    }
}
