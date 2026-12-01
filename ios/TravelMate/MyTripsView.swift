import SwiftUI
import UIKit
import UniformTypeIdentifiers
import TravelMateCore

// "My trips": a trip sent by a travel agent, friend or family member, imported from a trip file, pasted text or a travelbuddy:// link.
// The same screen as Android's MyTripsScreens.kt. The trip lands in the Plan (with reminders), the hotel becomes a saved place, and the days are shown here offline.

private func dayDate(_ epochDay: Int64) -> Date { Date(timeIntervalSince1970: Double(epochDay) * 86_400) }
private func formatDay(_ epochDay: Int64, _ pattern: String) -> String {
    let f = DateFormatter(); f.dateFormat = pattern; f.timeZone = TimeZone(secondsFromGMT: 0); f.locale = Locale.current
    return f.string(from: dayDate(epochDay))
}
private func dayText(_ d: Int64) -> String { formatDay(d, "EEE d MMM") }
private func fullText(_ d: Int64) -> String { formatDay(d, "d MMM yyyy") }

private func symbol(_ k: SharedKind) -> String {
    switch k {
    case .flight: return "airplane"
    case .stay: return "bed.double"
    case .transfer: return "car"
    case .dining: return "fork.knife"
    case .activity: return "safari"
    case .note: return "note.text"
    }
}

/// Card with a thin edge; the edge turns gold for today.
private struct TripCard<Content: View>: View {
    var title: String? = nil
    var accent = false
    @ViewBuilder var content: () -> Content
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let title { Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.muted) }
            content()
        }
        .padding(16).frame(maxWidth: .infinity, alignment: .leading)
        .background(Brand.card, in: RoundedRectangle(cornerRadius: 22))
        .overlay(RoundedRectangle(cornerRadius: 22).stroke(accent ? Brand.gold : Brand.gold.opacity(0.16), lineWidth: accent ? 1.5 : 1))
    }
}

private struct OutlineButton: View {
    let title: String, icon: String?, action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) { if let icon { Image(systemName: icon) }; Text(title).lineLimit(1) }
                .font(.system(size: 14, weight: .medium)).foregroundStyle(Brand.goldBright)
                .padding(.horizontal, 14).frame(minHeight: 40).overlay(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1))
        }.buttonStyle(.plain)
    }
}

struct MyTripsView: View {
    @Environment(AppModel.self) private var model
    @Environment(PlanStore.self) private var plan
    @Environment(PlacesStore.self) private var places
    @Environment(\.openURL) private var openURL
    @Environment(TripsModel.self) private var tm
    @Environment(ExpenseStore.self) private var expenses
    @State private var trips: [TripEntry] = []
    @State private var form: TripFormState?
    @State private var confirmTrip: Trip?
    @State private var shareItems: ShareItems?
    @State private var chooseFor: Trip?
    @State private var shareFields: Set<ShareField> = [.summary, .plan]
    @State private var pasted = ""
    @State private var message: String?
    @State private var busy = false
    @State private var confirmDelete: TripEntry?
    @State private var picking = false
    @State private var copied: String?

    private var store: TripFileStore { TripFileStore(directory: (model.stores?.root ?? FileManager.default.temporaryDirectory).appendingPathComponent("trips")) }
    private var importer: TripImporter { TripImporter(plan: plan, places: places, store: store) }

    var body: some View {
        let today = tripToday()
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 12) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("My trips").font(Brand.display(32, weight: .bold)).foregroundStyle(Brand.goldBright).accessibilityAddTraits(.isHeader)
                    Text("Trips sent to you, ready offline").font(.system(size: 14)).foregroundStyle(Brand.muted)
                }
                Button { form = TripFormState() } label: { Label("Start a trip", systemImage: "plus") }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("start-trip")
                if tm.trips.isEmpty && trips.isEmpty {
                    TripCard(title: "No trip yet") {
                        Text("A travel agent, friend or family member can send your whole trip as one trip file or one piece of text. Import it here and your days, hotel, contacts and reminders appear in the app. It works offline.")
                            .font(.system(size: 14)).foregroundStyle(Brand.ivory.opacity(0.75))
                    }
                }
                importCard
                tripSections(today: today)
                BrandFooter()
            }.padding(16)
        }
        .overlay(alignment: .bottom) {
            if let copied {
                Text("Copied: \(copied)").font(.footnote).foregroundStyle(Brand.ivory).padding(.horizontal, 14).padding(.vertical, 8)
                    .background(Capsule().fill(Brand.cardRaised)).padding(.bottom, 24).transition(.opacity)
            }
        }
        .navigationTitle("").navigationBarTitleDisplayMode(.inline)
        .background(Brand.obsidian.ignoresSafeArea()).preferredColorScheme(.dark).toolbarColorScheme(.dark, for: .navigationBar)
        .onAppear { reload() }
        .onChange(of: TripLink.shared.note) { _, _ in reload() }
        .fileImporter(isPresented: $picking, allowedContentTypes: [.item]) { result in
            guard case .success(let url) = result else { return }
            model.expectExternal()
            if let t = TripLink.readText(url) { doImport(t) } else { message = "That file could not be read." }
        }
        .alert("Delete this trip?", isPresented: Binding(get: { confirmDelete != nil }, set: { if !$0 { confirmDelete = nil } }), presenting: confirmDelete) { e in
            Button("Delete", role: .destructive) { importer.delete(e.trip.id); confirmDelete = nil; reload(); message = "Trip deleted." }
            Button("Keep it", role: .cancel) { confirmDelete = nil }
        } message: { e in
            Text("This removes \"\(e.trip.title)\" and the Plan items and hotel place it added. Anything you added yourself stays.")
        }
        .alert("Delete this trip?", isPresented: Binding(get: { confirmTrip != nil }, set: { if !$0 { confirmTrip = nil } }), presenting: confirmTrip) { t in
            Button("Delete", role: .destructive) { tm.delete(t.id, plan: plan, places: places, files: store); confirmTrip = nil; reload(); message = "Trip deleted." }
            Button("Keep it", role: .cancel) { confirmTrip = nil }
        } message: { t in
            Text("This removes \"\(t.name)\" and the Plan items it added itself. Your expenses, documents and packing list stay.")
        }
        .sheet(item: $form) { f in
            TripFormView(state: f) { s in saveForm(s) }
        }
        .sheet(item: $shareItems) { s in ShareSheet(items: s.items) }
        .sheet(item: $chooseFor) { t in shareFieldsSheet(t) }
        .onAppear { if TripUi.shared.startForm { TripUi.shared.startForm = false; form = TripFormState() }
                    if let id = TripUi.shared.editId, let t = tm.get(id) { TripUi.shared.editId = nil; form = TripFormState(t) } }
    }

    private func reload() { trips = store.list(); tm.adoptImports(files: store, ledgers: expenses.ledgers, expenses: expenses.expenses) }

    private func doImport(_ text: String) {
        if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { message = "Paste your trip text first, or choose the file."; return }
        busy = true
        message = importTripText(text, importer: importer)
        busy = false
        reload()
        if message?.hasPrefix("Trip ") == true { pasted = "" }
    }

    private var importCard: some View {
        TripCard(title: trips.isEmpty ? "Import my trip" : "Import another trip") {
            ZStack(alignment: .topLeading) {
                TextEditor(text: $pasted).scrollContentBackground(.hidden).foregroundStyle(Brand.ivory).tint(Brand.goldBright)
                    .frame(minHeight: 64, maxHeight: 110).padding(6).background(Brand.obsidian, in: RoundedRectangle(cornerRadius: 12))
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Brand.gold.opacity(0.35), lineWidth: 1)).accessibilityLabel("Paste the trip text or code")
                if pasted.isEmpty { Text("Paste the trip text or code").foregroundStyle(Brand.ivory.opacity(0.45)).padding(.horizontal, 12).padding(.vertical, 14).allowsHitTesting(false) }
            }
            HStack(spacing: 8) {
                OutlineButton(title: "Paste", icon: nil) { pasted = UIPasteboard.general.string ?? "" }
                OutlineButton(title: "Choose file", icon: nil) { picking = true }
            }.padding(.top, 2)
            Button { doImport(pasted) } label: { Text(busy ? "Importing..." : "Import my trip") }.buttonStyle(GoldButtonStyle()).disabled(busy).padding(.top, 6)
            if let message { Text(message).font(.subheadline).foregroundStyle(Brand.gold).padding(.top, 4) }
        }
    }

    @ViewBuilder
    private func tripBlock(_ entry: TripEntry, today: Int64) -> some View {
        let trip = entry.trip
        let focus = TripFile.focusDay(trip, today: today)
        ForEach(Array(trip.days.enumerated()), id: \.offset) { idx, day in
            DayCard(trip: trip, index: idx, isToday: day.date == today, startOpen: idx == focus, openURL: { openURL($0) }, copy: copy)
        }
        contactsCard(trip)
        if !trip.notes.isEmpty { TripCard(title: "Trip notes") { Text(trip.notes).foregroundStyle(Brand.ivory) } }
        VStack(spacing: 8) {
            NavigationLink { PickupCardView(guestName: ((trip.travellers.first ?? trip.client).isEmpty ? nil : (trip.travellers.first ?? trip.client))) } label: {
                Text("Show Pickup name card").font(.system(size: 15, weight: .medium)).foregroundStyle(Brand.goldBright)
                    .frame(maxWidth: .infinity, minHeight: 48).background(Capsule().fill(Brand.cardRaised))
            }.buttonStyle(.plain)
            Button { if let t = tm.trips.first(where: { $0.fileId == entry.trip.id }) { confirmTrip = t } else { confirmDelete = entry } } label: { Text("Delete this trip").foregroundStyle(Brand.danger).frame(maxWidth: .infinity, minHeight: 44) }
        }
    }

    private func copy(_ text: String) {
        UIPasteboard.general.string = text
        withAnimation { copied = text }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2) { withAnimation { if copied == text { copied = nil } } }
    }

    private func header(_ trip: SharedTrip, today: Int64) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Image(systemName: "airplane").foregroundStyle(Brand.gold)
                Text("My trip").font(.system(size: 13, weight: .semibold)).tracking(0.5).foregroundStyle(Brand.gold)
            }
            Text(trip.title).font(Brand.display(24, weight: .semibold)).foregroundStyle(Brand.goldBright)
            Text("\(fullText(trip.startDay)) to \(fullText(trip.endDay))").foregroundStyle(Brand.ivory)
            if !trip.client.isEmpty { Text("Prepared for \(trip.client)").font(.footnote).foregroundStyle(Color.white.opacity(0.8)) }
            if !trip.travellers.isEmpty { Text(trip.travellers.joined(separator: ", ")).font(.footnote).foregroundStyle(Color.white.opacity(0.67)) }
            Text(TripFile.status(trip, today: today).text).font(.system(size: 18, weight: .bold)).foregroundStyle(Brand.gold)
            if let h = trip.hotel { Text("Hotel: \(h.name)\(h.address.isEmpty ? "" : ", " + h.address)").font(.footnote).foregroundStyle(Brand.ivory) }
        }
        .padding(18).frame(maxWidth: .infinity, alignment: .leading).background(Brand.heroGradient, in: RoundedRectangle(cornerRadius: 24))
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private func contactsCard(_ trip: SharedTrip) -> some View {
        let list = trip.contacts.filter { !$0.phone.isEmpty || !$0.name.isEmpty }
        let hotelPhone = trip.hotel.flatMap { $0.phone.isEmpty ? nil : $0 }
        if !list.isEmpty || hotelPhone != nil {
            TripCard(title: "Contacts") {
                if let h = hotelPhone { ContactRow(contact: SharedContact(role: "Hotel", name: h.name, phone: h.phone), openURL: { openURL($0) }) }
                ForEach(Array(list.enumerated()), id: \.offset) { _, c in ContactRow(contact: c, openURL: { openURL($0) }) }
            }
        }
    }
}

/// `tel:` link with only the characters a phone number needs.
private func telURL(_ phone: String) -> URL? {
    let kept = phone.filter { "+0123456789".contains($0) }
    return kept.isEmpty ? nil : URL(string: "tel:" + kept)
}

private struct DayCard: View {
    let trip: SharedTrip, index: Int, isToday: Bool
    let openURL: (URL) -> Void, copy: (String) -> Void
    @State private var open: Bool

    init(trip: SharedTrip, index: Int, isToday: Bool, startOpen: Bool, openURL: @escaping (URL) -> Void, copy: @escaping (String) -> Void) {
        self.trip = trip; self.index = index; self.isToday = isToday; self.openURL = openURL; self.copy = copy
        _open = State(initialValue: startOpen)
    }

    var body: some View {
        let day = trip.days[index]
        TripCard(accent: isToday) {
            Button { withAnimation(.easeInOut(duration: 0.15)) { open.toggle() } } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Day \(index + 1) \u{00B7} \(dayText(day.date))\(isToday ? " \u{00B7} Today" : "")").font(.system(size: 16, weight: .semibold)).foregroundStyle(isToday ? Brand.gold : Brand.ivory)
                        if !day.title.isEmpty { Text(day.title).font(.system(size: 15)).foregroundStyle(Brand.ivory) }
                    }
                    Spacer(minLength: 8)
                    Text(open ? "Hide" : "\(day.items.count) items").font(.footnote).foregroundStyle(Brand.muted)
                }.contentShape(Rectangle())
            }.buttonStyle(.plain)
            if open {
                if day.items.isEmpty { Text("Nothing planned. A free day.").font(.footnote).foregroundStyle(Brand.muted) }
                ForEach(Array(day.items.enumerated()), id: \.offset) { _, it in ItemRow(trip: trip, item: it, openURL: openURL, copy: copy) }
            }
        }
    }
}

private struct ItemRow: View {
    let trip: SharedTrip, item: SharedItem
    let openURL: (URL) -> Void, copy: (String) -> Void

    private func directionsURL(_ lat: Double, _ lon: Double, _ label: String) -> URL? {
        var c = URLComponents(string: "https://maps.apple.com/")
        c?.queryItems = [URLQueryItem(name: "ll", value: "\(JavaNumber.string(lat)),\(JavaNumber.string(lon))"), URLQueryItem(name: "q", value: label)]
        return c?.url
    }

    var body: some View {
        let contact = trip.contactFor(item)
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: symbol(item.kind)).foregroundStyle(Brand.gold).frame(width: 24).padding(.top, 2).accessibilityLabel(item.kind.label)
            VStack(alignment: .leading, spacing: 2) {
                Text("\(item.timeText ?? "Any time")  \(item.title)").font(.system(size: 16, weight: .medium)).foregroundStyle(Brand.ivory)
                if !item.place.isEmpty { Text(item.place).font(.footnote).foregroundStyle(Brand.muted) }
                if !item.confirmation.isEmpty {
                    Button { copy(item.confirmation) } label: { Text("Confirmation: \(item.confirmation) (tap to copy)").font(.footnote).foregroundStyle(Brand.gold).multilineTextAlignment(.leading) }.buttonStyle(.plain)
                }
                if !item.notes.isEmpty { Text(item.notes).font(.footnote).foregroundStyle(Brand.ivory) }
                HStack(spacing: 8) {
                    if let lat = item.lat, let lon = item.lon {
                        OutlineButton(title: "Directions", icon: "arrow.triangle.turn.up.right.diamond") {
                            if let u = directionsURL(lat, lon, item.place.isEmpty ? item.title : item.place) { openURL(u) }
                        }
                    }
                    if let c = contact, !c.phone.isEmpty {
                        OutlineButton(title: "Call \((c.name.isEmpty ? c.role : c.name).components(separatedBy: " ").first ?? "")", icon: "phone") { if let u = telURL(c.phone) { openURL(u) } }
                    }
                }.padding(.top, 2)
            }
        }.padding(.top, 10)
    }
}

private struct ContactRow: View {
    let contact: SharedContact
    let openURL: (URL) -> Void
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(contact.role.isEmpty ? "Contact" : contact.role).font(.caption.weight(.medium)).foregroundStyle(Brand.gold)
            Text(contact.name.isEmpty ? contact.phone : contact.name).font(.system(size: 16, weight: .medium)).foregroundStyle(Brand.ivory)
            if !contact.phone.isEmpty {
                Text(contact.phone).font(.footnote).foregroundStyle(Brand.muted)
                HStack(spacing: 8) {
                    OutlineButton(title: "Call", icon: "phone") { if let u = telURL(contact.phone) { openURL(u) } }
                    OutlineButton(title: "WhatsApp", icon: "bubble.left") { if let u = URL(string: "https://wa.me/" + TripFile.whatsAppDigits(contact.phone)) { openURL(u) } }
                }.padding(.top, 4)
            }
        }.padding(.top, 8).frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Imports a trip that arrived from outside the app (a travelbuddy:// link or an opened trip file) as soon as the app is unlocked, then says what happened.
/// Added once to the root view.
struct TripLinkHandler: ViewModifier {
    @Environment(AppModel.self) private var model
    @Environment(PlanStore.self) private var plan
    @Environment(PlacesStore.self) private var places
    private var link: TripLink { TripLink.shared }

    func body(content: Content) -> some View {
        content
            .task(id: link.pending) {
                guard let text = link.pending else { return }
                link.pending = nil
                let store = TripFileStore(directory: (model.stores?.root ?? FileManager.default.temporaryDirectory).appendingPathComponent("trips"))
                link.note = importTripText(text, importer: TripImporter(plan: plan, places: places, store: store))
            }
            .alert("My trips", isPresented: Binding(get: { link.note != nil }, set: { if !$0 { link.note = nil } })) {
                Button("OK", role: .cancel) {}
            } message: { Text(link.note ?? "") }
    }
}

// MARK: - My trips: sections, cards, form, exports (Android MyTripsScreens.kt)

struct ShareItems: Identifiable { let id = UUID(); let items: [Any] }

extension MyTripsView {
    @ViewBuilder
    fileprivate func tripSections(today: Int64) -> some View {
        let sorted = TripMath.sorted(tm.trips, today: today)
        let activeId = tm.active(today: today)?.id
        ForEach([TripSection.active, .upcoming, .past, .archived], id: \.rawValue) { sec in
            let list = sorted.filter { TripMath.section($0, today: today) == sec }
            if !list.isEmpty {
                Text(sec.label).font(Brand.display(20, weight: .bold)).foregroundStyle(Brand.ivory).padding(.top, 6)
                ForEach(list) { t in tripCard(t, today: today, isActive: t.id == activeId) }
            }
        }
    }

    fileprivate func tripCard(_ t: Trip, today: Int64, isActive: Bool) -> some View {
        TripCard(accent: isActive) {
            HStack(spacing: 8) {
                let flag = ArrivalLogic.flag(t.country)
                if !flag.isEmpty { Text(flag).font(.title2) }
                Text(t.name).font(Brand.display(20, weight: .semibold)).foregroundStyle(Brand.goldBright)
                Spacer(minLength: 0)
                if isActive { Text("Active").font(.caption.weight(.semibold)).foregroundStyle(Brand.ink).padding(.horizontal, 10).padding(.vertical, 4).background(Brand.gold, in: Capsule()) }
            }
            Text(TripMath.rangeText(t)).font(.subheadline).foregroundStyle(Brand.ivory)
            Text(TripMath.statusText(t, today: today)).font(.subheadline.weight(.bold)).foregroundStyle(Brand.gold)
            if !t.cities.isEmpty { Text(TripMath.citiesLine(t)).font(.footnote).foregroundStyle(Brand.muted) }
            if !t.travellers.isEmpty { Text(t.travellers.joined(separator: ", ")).font(.footnote).foregroundStyle(Brand.muted) }
            HStack(spacing: 8) {
                if !isActive && !t.archived { OutlineButton(title: "Make active", icon: "checkmark.circle") { tm.setActive(t.id); tm.applyHotel(t, places: places) } }
                OutlineButton(title: "Edit", icon: "pencil") { form = TripFormState(t) }
                Menu {
                    Button("Share details...") { chooseFor = t }
                    Button("Export PDF") { exportPdf(t) }
                    Button("Export calendar (.ics)") { exportIcs(t) }
                    Button("Export trip file") { exportTripFile(t) }
                    Button("Duplicate") { duplicate(t) }
                    Button(t.archived ? "Bring back" : "Archive") { tm.archive(t.id, !t.archived) }
                    Button("Delete", role: .destructive) { confirmTrip = t }
                } label: {
                    HStack(spacing: 6) { Image(systemName: "ellipsis.circle"); Text("More") }
                        .font(.system(size: 14, weight: .medium)).foregroundStyle(Brand.goldBright)
                        .padding(.horizontal, 14).frame(minHeight: 40).overlay(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1))
                }.accessibilityIdentifier("trip-more")
            }.padding(.top, 2)
            if let entry = trips.first(where: { $0.trip.id == t.fileId }) {
                DisclosureGroup("Show days and contacts") { VStack(alignment: .leading, spacing: 12) { tripBlock(entry, today: today) } }
                    .foregroundStyle(Brand.goldBright).tint(Brand.gold)
            }
        }
    }

    fileprivate func eventsOf(_ t: Trip) -> [PlanEvent] { TripMath.eventsFor(t, plan.events, tm.links) }
    fileprivate func hotelOf(_ t: Trip) -> Pin? { t.hotelPinId.flatMap { id in places.pins.first { $0.id == id } } }
    fileprivate func nowMillis() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    fileprivate func saveForm(_ s: TripFormState) {
        var base = s.tripId.flatMap { tm.get($0) } ?? Trip(id: tm.store.newId(), name: "")
        base = s.applied(to: base)
        let saved = tm.save(base, makeActive: s.makeActive, plan: plan, ledgers: expenses.ledgers, expenses: expenses.expenses)
        tm.applyHotel(saved, places: places)
        message = s.tripId == nil ? "Trip added." : "Trip saved."
    }

    fileprivate func duplicate(_ t: Trip) {
        let c = TripMath.duplicate(t, newId: tm.store.newId(), now: nowMillis())
        tm.save(c, plan: plan, ledgers: expenses.ledgers, expenses: expenses.expenses)
        message = "Trip duplicated."
    }

    private func tempFile(_ name: String) -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(name) }

    fileprivate func exportPdf(_ t: Trip) {
        let f = tempFile("\(TripExport.fileStem(t)).pdf")
        if TripPdf.write(title: t.name, sections: TripExport.pdfSections(t, eventsOf(t), hotel: hotelOf(t)), to: f) { shareItems = ShareItems(items: [f]) } else { message = "The PDF could not be made." }
    }

    fileprivate func exportIcs(_ t: Trip) {
        let ev = eventsOf(t)
        guard !ev.isEmpty else { message = "This trip has no Plan items yet, so there is nothing to put in a calendar."; return }
        let f = tempFile("\(TripExport.fileStem(t)).ics")
        do { try TripExport.ics(ev, now: nowMillis()).write(to: f, atomically: true, encoding: .utf8); shareItems = ShareItems(items: [f]) } catch { message = "The calendar file could not be made." }
    }

    fileprivate func exportTripFile(_ t: Trip) {
        guard let json = TripExport.tripFileJson(t, eventsOf(t), hotel: hotelOf(t)) else { message = "A trip file needs first and last days, and at most \(TripFile.maxDays) days."; return }
        let f = tempFile("\(TripExport.fileStem(t)).travelbuddy.json")
        do { try json.write(to: f, atomically: true, encoding: .utf8); shareItems = ShareItems(items: [f]) } catch { message = "The trip file could not be made." }
    }

    fileprivate func shareFieldsSheet(_ t: Trip) -> some View {
        NavigationStack {
            Form {
                Section("Choose what to share") {
                    ForEach(ShareField.allCases, id: \.self) { fld in
                        Toggle(fld.label, isOn: Binding(get: { shareFields.contains(fld) }, set: { on in if on { shareFields.insert(fld) } else { shareFields.remove(fld) } }))
                    }
                }
                Section { Text("Passport and document numbers and expenses are never included.").font(.footnote).foregroundStyle(Brand.muted) }
                Section {
                    Button("Share") {
                        let text = TripExport.shareText(t, eventsOf(t), hotel: hotelOf(t), fields: shareFields)
                        chooseFor = nil
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { shareItems = ShareItems(items: [text]) }
                    }
                }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian)
            .navigationTitle("Share details").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { chooseFor = nil } } }
        }.preferredColorScheme(.dark)
    }
}
