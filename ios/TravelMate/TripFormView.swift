import SwiftUI
import UIKit
import TravelMateCore

/// Day numbers (days since 1970-01-01) from and to the phone's calendar dates, so the trip logic never sees a time zone.
enum TripDays {
    static func day(_ date: Date) -> Int64 { tripToday(date) }
    static func date(_ day: Int64) -> Date {
        let c = ExpiryLogic.civil(fromEpochDay: day)
        return Calendar.current.date(from: DateComponents(year: c.year, month: c.month, day: c.day, hour: 12)) ?? Date()
    }
}

/// Everything the "Start a trip" / "Edit trip" form edits. A new trip has `id == nil`.
struct TripFormState: Identifiable {
    var id = UUID()
    var tripId: String?
    var name = "", country = "", cities = "", travellers = ""
    var hasDates = true
    var start = Date(), end = Date().addingTimeInterval(6 * 86_400)
    var plannedDays = 7
    var adults = 1, children = 0
    var purpose: TripPurpose = .leisure
    var hotelPinId: Int64?
    var notes = ""
    var makeActive = true

    init() {}
    init(_ t: Trip) {
        tripId = t.id; name = t.name; country = t.country; cities = t.cities.joined(separator: ", "); travellers = t.travellers.joined(separator: ", ")
        hasDates = t.hasDates
        if t.hasDates { start = TripDays.date(t.startDay!); end = TripDays.date(t.endDay!) }
        plannedDays = max(t.plannedDays, 1); adults = t.adults; children = t.children; purpose = t.purpose; hotelPinId = t.hotelPinId; notes = t.notes; makeActive = false
    }

    /// Applies the form to a trip (a new one, or the one being edited).
    func applied(to base: Trip) -> Trip {
        var t = base
        t.name = String(name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80)); t.country = country.lowercased()
        t.cities = cities.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        t.startDay = hasDates ? TripDays.day(start) : nil; t.endDay = hasDates ? TripDays.day(end) : nil
        t.plannedDays = hasDates ? 0 : plannedDays
        t.travellers = TripMath.namesFromText(travellers); t.adults = adults; t.children = children; t.purpose = purpose; t.hotelPinId = hotelPinId; t.notes = notes
        return t
    }
}

/// The new-trip and edit-trip form (Android TripForm): name, country, cities, dates or a day count, travellers, adults, children, kind of trip, hotel from saved places, notes.
struct TripFormView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(PlacesStore.self) private var places
    @State private var state: TripFormState
    let onSave: (TripFormState) -> Void
    @State private var problem: String?

    init(state: TripFormState, onSave: @escaping (TripFormState) -> Void) { _state = State(initialValue: state); self.onSave = onSave }

    private static let regions: [(code: String, name: String)] = {
        let en = Locale(identifier: "en")
        return Locale.Region.isoRegions.map { $0.identifier }.filter { $0.count == 2 }.compactMap { c in en.localizedString(forRegionCode: c).map { (c.lowercased(), $0) } }.sorted { $0.name < $1.name }
    }()

    var body: some View {
        NavigationStack {
            Form {
                Section("Trip") {
                    TextField("Trip name", text: $state.name).accessibilityIdentifier("trip-name")
                    Picker("Country", selection: $state.country) {
                        Text("Not set").tag("")
                        ForEach(Self.regions, id: \.code) { r in Text("\(ArrivalLogic.flag(r.code)) \(r.name)").tag(r.code) }
                    }
                    TextField("Cities (comma between)", text: $state.cities)
                    Picker("Kind of trip", selection: $state.purpose) { ForEach(TripPurpose.allCases, id: \.self) { Text($0.label).tag($0) } }
                }
                Section("When") {
                    Toggle("I know the dates", isOn: $state.hasDates)
                    if state.hasDates {
                        DatePicker("First day", selection: $state.start, displayedComponents: .date)
                        DatePicker("Last day", selection: $state.end, in: state.start..., displayedComponents: .date)
                    } else {
                        Stepper("\(state.plannedDays) day\(state.plannedDays == 1 ? "" : "s")", value: $state.plannedDays, in: 1...365)
                    }
                }
                Section("Who") {
                    TextField("Traveller names (comma between)", text: $state.travellers)
                    Stepper("Adults: \(state.adults)", value: $state.adults, in: 0...99)
                    Stepper("Children: \(state.children)", value: $state.children, in: 0...99)
                }
                Section("Hotel") {
                    Picker("Hotel from my saved places", selection: Binding(get: { state.hotelPinId ?? -1 }, set: { state.hotelPinId = $0 < 0 ? nil : $0 })) {
                        Text("None").tag(Int64(-1))
                        ForEach(places.pins) { p in Text(p.name).tag(p.id) }
                    }
                }
                Section("Notes") { TextField("Notes", text: $state.notes, axis: .vertical).lineLimit(2...6) }
                Section { Toggle("Make this my active trip", isOn: $state.makeActive) }
                if let problem { Section { Text(problem).foregroundStyle(Brand.danger) } }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian)
            .navigationTitle(state.tripId == nil ? "Start a trip" : "Edit trip").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        problem = TripMath.problem(name: state.name, start: state.hasDates ? TripDays.day(state.start) : nil, end: state.hasDates ? TripDays.day(state.end) : nil)
                        if problem == nil { onSave(state); dismiss() }
                    }.accessibilityIdentifier("trip-save")
                }
            }
        }
        .preferredColorScheme(.dark)
    }
}

/// The system share sheet for a file or text (nothing is sent by the app itself).
struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController { UIActivityViewController(activityItems: items, applicationActivities: nil) }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}

/// Makes a simple A4 PDF from sections (a heading, then lines), the same look as the trip sheet.
enum TripPdf {
    static func write(title: String, sections: [TripSheet.Section], to url: URL) -> Bool {
        let page = CGRect(x: 0, y: 0, width: 595, height: 842)
        let data = UIGraphicsPDFRenderer(bounds: page).pdfData { ctx in
            var y: CGFloat = 50; ctx.beginPage()
            func draw(_ s: String, _ font: UIFont) { let h = font.lineHeight + 2; if y + h > page.height - 50 { ctx.beginPage(); y = 50 }; (s as NSString).draw(at: CGPoint(x: 50, y: y), withAttributes: [.font: font]); y += h }
            draw(title, .boldSystemFont(ofSize: 20)); y += 6
            for s in sections { y += 8; draw(s.title, .boldSystemFont(ofSize: 14)); for l in s.lines { for w in TripSheet.wrap(l, width: 85) { draw(w, .systemFont(ofSize: 11)) } } }
        }
        return (try? data.write(to: url)) != nil
    }
}
