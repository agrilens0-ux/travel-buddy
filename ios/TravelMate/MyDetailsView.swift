import SwiftUI

struct MyDetailsView: View {
    @Environment(ProfileStore.self) private var store
    @State private var name = ""
    @State private var phone = ""
    @State private var email = ""
    @State private var saved = false

    var body: some View {
        Form {
            Section("Your unique ID") {
                Text(store.profile.userId).font(.system(.title3, design: .monospaced)).textSelection(.enabled)
                Text("Made once on this phone. Friends' phones tell you apart by this, never by name.").font(.footnote).foregroundStyle(.secondary)
            }
            Section("Your details (stay on this phone)") {
                TextField("Name", text: $name)
                TextField("Phone number", text: $phone).keyboardType(.phonePad)
                TextField("Email", text: $email).keyboardType(.emailAddress).textInputAutocapitalization(.never)
            }
            Button("Save") { store.update(name: name, phone: phone, email: email); saved = true }
                .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
            if saved { Text("Saved.").foregroundStyle(.secondary) }
        }
        .navigationTitle("My details")
        .onAppear { name = store.profile.name; phone = store.profile.phone; email = store.profile.email }
    }
}
