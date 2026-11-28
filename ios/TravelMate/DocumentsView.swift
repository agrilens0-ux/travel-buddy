import SwiftUI
import PhotosUI
import TravelMateCore

struct DocumentsView: View {
    @Environment(DocumentStore.self) private var store
    @State private var adding = false

    var body: some View {
        let today = DocumentReminders.localToday()
        List {
            Section("Documents") {
                if store.live.isEmpty { Text("No documents yet. Add your passport, visa, tickets and insurance.").foregroundStyle(.secondary) }
                ForEach(store.live) { d in
                    NavigationLink { DocumentDetailView(doc: d) } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            HStack { Text(d.title).font(.headline); Spacer(); Text(d.type).font(.caption).foregroundStyle(.secondary) }
                            Text(ExpiryLogic.describe(d.expiryDay, today: today)).font(.footnote).foregroundStyle(color(ExpiryLogic.status(d.expiryDay, today: today)))
                            if let w = ExpiryLogic.passportWarning(type: d.type, expiryDay: d.expiryDay, today: today) { Text(w).font(.footnote).foregroundStyle(.orange) }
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
            Section { Text("Details are saved only on this phone. Photos are encrypted with a key kept in the iPhone Keychain.").font(.footnote).foregroundStyle(.secondary) }
        }
        .navigationTitle("Documents")
        .toolbar { Button { adding = true } label: { Image(systemName: "plus") }.accessibilityLabel("Add document") }
        .sheet(isPresented: $adding) { AddDocumentSheet() }
    }

    private func color(_ s: ExpiryLogic.Status) -> Color {
        switch s { case .expired: return .red; case .urgent: return .orange; case .soon: return .yellow; default: return .secondary }
    }
}

struct DocumentDetailView: View {
    let doc: DocumentItem
    @Environment(DocumentStore.self) private var store
    @State private var reveal = false

    var body: some View {
        Form {
            Section { LabeledContent("Type", value: doc.type); LabeledContent("Holder", value: doc.holder.isEmpty ? "—" : doc.holder)
                LabeledContent("Expires", value: doc.expiryDay.map { ExpiryLogic.format($0) } ?? "no date") }
            Section("Number") {
                Text(reveal ? (doc.number.isEmpty ? "—" : doc.number) : String(repeating: "•", count: max(doc.number.count, 4))).font(.system(.body, design: .monospaced))
                Button(reveal ? "Hide" : "Show") { reveal.toggle() }
            }
            if !doc.notes.isEmpty { Section("Notes") { Text(doc.notes) } }
            if let data = store.photo(of: doc), let img = UIImage(data: data) { Section("Photo") { Image(uiImage: img).resizable().scaledToFit() } }
        }.navigationTitle(doc.title)
    }
}

struct AddDocumentSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(DocumentStore.self) private var store
    @State private var type = "Passport"
    @State private var title = ""
    @State private var number = ""
    @State private var holder = ""
    @State private var expiry = ""
    @State private var notes = ""
    @State private var picked: PhotosPickerItem?
    @State private var photo: Data?
    @State private var error = ""

    var body: some View {
        NavigationStack {
            Form {
                Picker("Type", selection: $type) { ForEach(ExpiryLogic.types, id: \.self) { Text($0) } }
                TextField("Title (for example Ninad's passport)", text: $title)
                TextField("Number", text: $number)
                TextField("Holder", text: $holder)
                TextField("Expiry date (2027-03-15 or 15/03/2027)", text: $expiry).keyboardType(.numbersAndPunctuation)
                TextField("Notes", text: $notes)
                PhotosPicker(selection: $picked, matching: .images) { Label(photo == nil ? "Add a photo (optional)" : "Photo added", systemImage: "photo") }
                if !error.isEmpty { Text(error).foregroundStyle(.red) }
            }
            .navigationTitle("Add document")
            .onChange(of: picked) { _, item in Task { photo = try? await item?.loadTransferable(type: Data.self) } }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { save() } }
            }
        }
    }

    private func save() {
        var day: Int64? = nil
        if !expiry.trimmingCharacters(in: .whitespaces).isEmpty { guard let d = ExpiryLogic.parseDate(expiry) else { error = "That is not a real date. Use 2027-03-15 or 15/03/2027."; return }; day = d }
        if store.add(type: type, title: title, number: number, holder: holder, expiryDay: day, notes: notes, photo: photo) { dismiss() } else { error = "Add a title." }
    }
}
