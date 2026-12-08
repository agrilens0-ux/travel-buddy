import SwiftUI
import PhotosUI
import LocalAuthentication
import TravelMateCore

/// The extra lock on the document wallet (Android security/DocLock.kt): Face ID, Touch ID or the phone passcode, with two switches ("Lock wallet", "Ask again before showing numbers"),
/// both on by default. The unlock is remembered for a short time only. If the phone has no passcode the switches do nothing (nobody is locked out). Nothing leaves the phone.
enum DocLock {
    static var lockWallet: Bool { get { UserDefaults.standard.object(forKey: "tm_doclock_wallet") == nil ? true : UserDefaults.standard.bool(forKey: "tm_doclock_wallet") } set { UserDefaults.standard.set(newValue, forKey: "tm_doclock_wallet") } }
    static var lockReveal: Bool { get { UserDefaults.standard.object(forKey: "tm_doclock_reveal") == nil ? true : UserDefaults.standard.bool(forKey: "tm_doclock_reveal") } set { UserDefaults.standard.set(newValue, forKey: "tm_doclock_reveal") } }
    private static var unlockedAt: Int64 = -1
    private static func now() -> Int64 { Int64(ProcessInfo.processInfo.systemUptime * 1000) }
    static func markUnlocked() { unlockedAt = now() }
    static func relock() { unlockedAt = -1 }

    static func canAuthenticate() -> Bool { LAContext().canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) }
    static func needsWallet() -> Bool { DocLockLogic.needsAuth(switchOn: lockWallet, canAuth: canAuthenticate(), unlockedAt: unlockedAt, now: now(), windowMs: DocLockLogic.walletMs) }
    static func needsReveal() -> Bool { DocLockLogic.needsAuth(switchOn: lockReveal, canAuth: canAuthenticate(), unlockedAt: unlockedAt, now: now(), windowMs: DocLockLogic.revealMs) }

    /// Shows the system prompt. True only after a successful Face ID, Touch ID or passcode (or when the phone cannot authenticate at all).
    static func prompt(_ reason: String) async -> Bool {
        let c = LAContext()
        guard c.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) else { return true }
        let ok = (try? await c.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: reason)) ?? false
        if ok { markUnlocked() }
        return ok
    }
}

/// The wallet (Android DocumentsScreen.kt). When the lock is on and the phone can authenticate, only "Your wallet is locked" shows until unlocked.
struct DocumentsView: View {
    @Environment(AppModel.self) private var model
    @State private var unlocked = false
    @State private var checked = false

    var body: some View {
        Group {
            if unlocked || model.mode == .decoy { WalletBody(onLock: { DocLock.relock(); unlocked = false }) }
            else {
                VStack(spacing: Space.l) {
                    Image(systemName: "lock.fill").font(.system(size: 44)).foregroundStyle(Brand.gold)
                    Text("Your wallet is locked").font(Brand.display(24, weight: .bold)).foregroundStyle(Brand.goldBright)
                    Text("Use Face ID, Touch ID or your passcode. Your documents stay on this phone.").font(.subheadline).foregroundStyle(Brand.muted).multilineTextAlignment(.center)
                    Button("Unlock") { Task { unlocked = await DocLock.prompt("Open your document wallet") } }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("wallet-unlock")
                }.padding(Space.xl).frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .task {
            guard !checked else { return }
            checked = true
            if model.mode == .decoy || !DocLock.needsWallet() { unlocked = true } else { unlocked = await DocLock.prompt("Open your document wallet") }
        }
    }
}

private struct WalletBody: View {
    let onLock: () -> Void
    @Environment(DocumentStore.self) private var store
    @Environment(TripsModel.self) private var trips
    @Environment(AppModel.self) private var model
    @State private var adding = false
    @State private var query = ""
    @State private var traveller: String?
    @State private var thisTripOnly = false
    @State private var lockWallet = DocLock.lockWallet
    @State private var lockReveal = DocLock.lockReveal

    private var trip: Trip? { trips.active(today: tripToday()) }

    var body: some View {
        let today = DocumentReminders.localToday()
        let base = thisTripOnly ? DocFields.forTrip(trip, store.live, trips.links) : store.live
        let list = DocFields.search(DocFields.byTraveller(base, traveller), query)
        let names = DocFields.travellerNames(store.live, trip)
        List {
            Section {
                if store.live.contains(where: { $0.type.caseInsensitiveCompare("Passport") == .orderedSame && $0.expiryDay == nil }) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Passport needs its expiry date").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                        Text("Open the passport below, tap Edit and add the date. Ready to go? uses it.").font(.footnote).foregroundStyle(Brand.ivory)
                    }
                }
                if let t = trip { ForEach(store.live.compactMap { DocFields.passportTripAlert($0, t, today: today) }, id: \.self) { Text($0).font(.footnote).foregroundStyle(Brand.gold) } }
                if names.count > 0 {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: Space.s) {
                            chip("Everyone", on: traveller == nil) { traveller = nil }
                            ForEach(names, id: \.self) { n in chip(n, on: traveller?.lowercased() == n.lowercased()) { traveller = n } }
                        }
                    }
                }
                if trip != nil { Picker("Show", selection: $thisTripOnly) { Text("All documents").tag(false); Text("This trip and every-trip ones").tag(true) }.pickerStyle(.segmented) }
            }
            Section("Documents") {
                if list.isEmpty { Text(store.live.isEmpty ? "No documents yet. Add your passport, visa, tickets and insurance." : "Nothing matches.").foregroundStyle(Brand.muted) }
                ForEach(list) { d in
                    NavigationLink { DocumentDetailView(doc: d) } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            HStack { Text(d.title).font(.headline); Spacer(); Text(DocFields.label(DocFields.normalType(d.type))).font(.caption).foregroundStyle(Brand.muted) }
                            if !d.holder.isEmpty { Text(d.holder).font(.footnote).foregroundStyle(Brand.muted) }
                            let when = DocFields.whenText(d); if !when.isEmpty { Text(when).font(.footnote).foregroundStyle(Brand.ivory) }
                            if d.expiryDay != nil { Text(ExpiryLogic.describe(d.expiryDay, today: today)).font(.footnote).foregroundStyle(color(ExpiryLogic.status(d.expiryDay, today: today))) }
                            if let w = ExpiryLogic.passportWarning(type: d.type, expiryDay: d.expiryDay, today: today) { Text(w).font(.footnote).foregroundStyle(.orange) }
                            Text(DocFields.isThisTripOnly(d, trips.links) ? "For this trip" : "For every trip").font(.caption2).foregroundStyle(Brand.gold)
                        }
                    }.swipeActions { Button("Delete", role: .destructive) { store.trash(d.id) } }
                }
            }
            if !store.trashed.isEmpty {
                Section("Trash (emptied after 30 days)") {
                    ForEach(store.trashed) { d in
                        HStack { Text(d.title); Spacer(); Button("Restore") { store.restore(d.id) }.buttonStyle(.borderless); Button("Delete forever", role: .destructive) { store.deleteForever(d.id) }.buttonStyle(.borderless) }.font(.footnote)
                    }
                }
            }
            if model.mode != .decoy {
                Section("Lock") {
                    Toggle("Lock wallet", isOn: $lockWallet).tint(Brand.gold).onChange(of: lockWallet) { _, v in DocLock.lockWallet = v }
                    Toggle("Ask again before showing numbers", isOn: $lockReveal).tint(Brand.gold).onChange(of: lockReveal) { _, v in DocLock.lockReveal = v }
                    if !DocLock.canAuthenticate() { Text("This phone has no passcode, so the lock does nothing. Set a passcode in iPhone Settings to use it.").font(.footnote).foregroundStyle(Brand.muted) }
                    Button("Lock now") { onLock() }
                }
            }
            Section { Text("Details are saved only on this phone and never uploaded. Photos are encrypted with a key kept in the iPhone Keychain.").font(.footnote).foregroundStyle(Brand.muted) }
        }
        .scrollContentBackground(.hidden).background(Brand.obsidian)
        .searchable(text: $query, prompt: "Search documents")
        .navigationTitle("Documents")
        .toolbar { Button { adding = true } label: { Image(systemName: "plus") }.accessibilityLabel("Add document").accessibilityIdentifier("doc-add") }
        .sheet(isPresented: $adding) { AddDocumentSheet(editing: nil) }
    }

    private func chip(_ t: String, on: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(t).font(.footnote.weight(on ? .bold : .medium)).foregroundStyle(on ? Brand.ink : Brand.ivory).padding(.horizontal, Space.m).frame(minHeight: 36)
                .background(on ? Brand.gold : Color.clear, in: Capsule()).overlay(Capsule().stroke(Brand.gold.opacity(on ? 1 : 0.4), lineWidth: 1))
        }.buttonStyle(.plain)
    }

    private func color(_ s: ExpiryLogic.Status) -> Color {
        switch s { case .expired: return .red; case .urgent: return .orange; case .soon: return .yellow; default: return Brand.muted }
    }
}

struct DocumentDetailView: View {
    let doc: DocumentItem
    @Environment(DocumentStore.self) private var store
    @Environment(TripsModel.self) private var trips
    @State private var reveal = false
    @State private var editing = false
    @State private var copied = false

    var body: some View {
        // the stored document may have been edited: show the current one
        let d = store.docs.first { $0.id == doc.id } ?? doc
        let spec = DocFields.spec(DocFields.normalType(d.type))
        let fields = DocFields.fieldsOf(d)
        Form {
            Section {
                LabeledContent("Type", value: spec.label); LabeledContent("Traveller", value: d.holder.isEmpty ? "\u{2014}" : d.holder)
                if let l = spec.expiryLabel { LabeledContent(l, value: d.expiryDay.map { ExpiryLogic.format($0) } ?? "no date") }
                LabeledContent("Used for", value: DocFields.isThisTripOnly(d, trips.links) ? "This trip" : "Every trip")
            }
            if let nl = spec.numberLabel, !d.number.isEmpty {
                Section(nl) {
                    Text(reveal ? d.number : DocFields.mask(d.number)).font(.system(.body, design: .monospaced)).accessibilityIdentifier("doc-number")
                    Button(reveal ? "Hide" : "Show") { toggle() }
                    if reveal { Button(copied ? "Copied (cleared in 30 s)" : "Copy") { copyNumber(d.number) } }
                }
            }
            let shown = spec.fields.filter { !(fields[$0.key] ?? "").isEmpty }
            if !shown.isEmpty { Section("Details") { ForEach(shown, id: \.key) { f in LabeledContent(f.label, value: fields[f.key] ?? "") } } }
            let notes = DocFields.notesOf(d)
            if !notes.isEmpty { Section("Notes") { Text(notes) } }
            if let data = store.photo(of: d), let img = UIImage(data: data) { Section("Photo") { Image(uiImage: img).resizable().scaledToFit() } }
        }
        .scrollContentBackground(.hidden).background(Brand.obsidian)
        .navigationTitle(d.title)
        .toolbar { Button("Edit") { editing = true } }
        .sheet(isPresented: $editing) { AddDocumentSheet(editing: d) }
        .task(id: reveal) { if reveal { try? await Task.sleep(nanoseconds: UInt64(DocFields.revealMs) * 1_000_000); reveal = false } }
    }

    private func toggle() {
        if reveal { reveal = false; return }
        if DocLock.needsReveal() { Task { if await DocLock.prompt("Show the document number") { reveal = true } } } else { reveal = true }
    }

    /// Copies the number and clears it from the clipboard after 30 seconds (only if it is still there).
    private func copyNumber(_ n: String) {
        UIPasteboard.general.string = n; copied = true
        DispatchQueue.main.asyncAfter(deadline: .now() + Double(DocFields.clipboardMs) / 1000) { if UIPasteboard.general.string == n { UIPasteboard.general.string = "" }; copied = false }
    }
}

/// Add or edit a document: a type with its own labelled fields, the main number, the traveller, the expiry date, a photo, "For this trip" or "For every trip".
struct AddDocumentSheet: View {
    let editing: DocumentItem?
    @Environment(\.dismiss) private var dismiss
    @Environment(DocumentStore.self) private var store
    @Environment(TripsModel.self) private var trips
    @State private var type = "Passport"
    @State private var title = ""
    @State private var number = ""
    @State private var holder = ""
    @State private var expiry = ""
    @State private var notes = ""
    @State private var fields: [String: String] = [:]
    @State private var everyTrip = true
    @State private var picked: PhotosPickerItem?
    @State private var photo: Data?
    @State private var errors: [String] = []
    @State private var loaded = false

    private var trip: Trip? { trips.active(today: tripToday()) }

    var body: some View {
        let spec = DocFields.spec(type)
        NavigationStack {
            Form {
                Picker("Type", selection: $type) { ForEach(DocFields.specs, id: \.type) { Text($0.label).tag($0.type) } }
                    .onChange(of: type) { _, t in if editing == nil { everyTrip = DocFields.defaultEveryTrip(t) } }
                TextField("Title (for example Ninad's passport)", text: $title)
                TextField("Traveller name", text: $holder)
                if let nl = spec.numberLabel { TextField(nl, text: $number) }
                if let el = spec.expiryLabel { TextField("\(el), year-month-day, e.g. 2029-03-15", text: $expiry).keyboardType(.numbersAndPunctuation)
                    Text("You get a reminder before it runs out. Leave it empty if there is no date.").font(.footnote).foregroundStyle(Brand.muted) }
                if !spec.fields.isEmpty {
                    Section("Details") {
                        ForEach(spec.fields, id: \.key) { f in
                            TextField(f.hint.isEmpty ? f.label : "\(f.label) (\(f.hint))", text: Binding(get: { fields[f.key] ?? "" }, set: { fields[f.key] = $0 }))
                                .keyboardType(f.kind == .phone ? .phonePad : f.kind == .days ? .numberPad : .default)
                        }
                    }
                }
                if trip != nil {
                    Picker("Used for", selection: $everyTrip) { Text("Every trip").tag(true); Text("This trip only").tag(false) }.pickerStyle(.segmented)
                }
                TextField("Notes", text: $notes, axis: .vertical).lineLimit(1...5)
                PhotosPicker(selection: $picked, matching: .images) { Label(photo == nil ? "Add a photo (optional)" : "Photo added", systemImage: "photo") }
                ForEach(errors, id: \.self) { Text($0).foregroundStyle(Brand.danger) }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian)
            .navigationTitle(editing == nil ? "Add document" : "Edit document").navigationBarTitleDisplayMode(.inline)
            .onChange(of: picked) { _, item in Task { photo = try? await item?.loadTransferable(type: Data.self) } }
            .onAppear { load() }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { save() }.accessibilityIdentifier("doc-save") }
            }
        }.preferredColorScheme(.dark)
    }

    private func load() {
        guard !loaded else { return }; loaded = true
        guard let d = editing else { everyTrip = DocFields.defaultEveryTrip(type); return }
        type = DocFields.normalType(d.type); title = d.title; number = d.number; holder = d.holder; expiry = d.expiryDay.map { ExpiryLogic.format($0) } ?? ""
        fields = DocFields.fieldsOf(d); notes = DocFields.notesOf(d); everyTrip = !DocFields.isThisTripOnly(d, trips.links)
    }

    private func save() {
        errors = DocFields.validate(type: type, title: title, fields: fields, expiryText: expiry)
        guard errors.isEmpty else { return }
        let day = expiry.trimmingCharacters(in: .whitespaces).isEmpty ? nil : ExpiryLogic.parseDate(expiry)
        let stored = DocFields.encode(fields.filter { k, _ in DocFields.spec(type).fields.contains { $0.key == k } }, notes: notes)
        if let d = editing {
            guard store.update(d.id, type: type, title: title, number: number, holder: holder, expiryDay: day, notes: stored, photo: photo) else { errors = ["The document could not be saved."]; return }
            relink(d.id)
        } else {
            guard let id = store.addDoc(type: type, title: title, number: number, holder: holder, expiryDay: day, notes: stored, photo: photo) else { errors = ["The document could not be saved."]; return }
            relink(id)
        }
        dismiss()
    }

    /// "This trip only" links the document to the active trip; "Every trip" removes the link.
    private func relink(_ id: Int64) {
        if let t = trip, !everyTrip { trips.link(.doc, id, t.id) } else { trips.unlink(.doc, id) }
    }
}
