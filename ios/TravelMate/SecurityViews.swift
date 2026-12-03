import SwiftUI
import UniformTypeIdentifiers
import TravelMateCore

struct LockView: View {
    @Environment(AppModel.self) private var model
    @State private var pin = ""
    var body: some View {
        VStack(spacing: 20) {
            Image(systemName: "lock.fill").font(.system(size: 44))
            Text("Travel Buddy is locked").font(.title2.bold())
            SecureField("PIN", text: $pin).keyboardType(.numberPad).textContentType(.oneTimeCode).multilineTextAlignment(.center).font(.title)
                .padding().background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12)).frame(maxWidth: 240)
                .onSubmit { go() }
            // after 5 wrong tries the lock screen waits (30 s, 1, 5, 15, 30 min), counting down here, same as Android
            TimelineView(.periodic(from: .now, by: 1)) { _ in
                let wait = model.pins.delayRemainingMs()
                VStack(spacing: 12) {
                    Button("Unlock") { go() }.buttonStyle(.borderedProminent).disabled(pin.isEmpty || wait > 0)
                    if wait > 0 { Text("Too many wrong tries. Wait \(PinDelay.describe(wait)).").foregroundStyle(.red).multilineTextAlignment(.center).accessibilityIdentifier("pin-delay") }
                }
            }
            if !model.message.isEmpty { Text(model.message).foregroundStyle(.red).multilineTextAlignment(.center).padding(.horizontal) }
        }.padding()
    }
    private func go() { model.unlock(pin); pin = "" }
}

struct SecurityView: View {
    @Environment(AppModel.self) private var model
    @Environment(TripSettings.self) private var trip
    @State private var newPin = ""
    @State private var duressPin = ""
    @State private var note = ""
    @State private var wipe = 0
    @State private var passwordForBackup = ""
    @State private var backupURL: URL?
    @State private var restoring = false
    @State private var restorePassword = ""
    @State private var pickedFile: Data?
    @State private var confirmRestore = false
    @State private var backupNote = ""
    @State private var lastBackup = UserDefaults.standard.double(forKey: "tm_last_backup")
    @State private var askErase = false
    @State private var typingErase = false
    @State private var typedErase = ""

    var body: some View {
        let pins = model.pins
        ScrollViewReader { proxy in
        Form {
            Section("PIN lock") {
                Text(pins.hasMain ? "A PIN is set. Travel Buddy locks 30 seconds after you leave it." : "No PIN yet. Anyone holding your phone can open the app.").font(.footnote)
                SecureField(pins.hasMain ? "New PIN (4 to 12 digits)" : "Choose a PIN (4 to 12 digits)", text: $newPin).keyboardType(.numberPad)
                Button(pins.hasMain ? "Change PIN" : "Set PIN") { note = pins.setMain(newPin) ? "PIN saved." : "A PIN is 4 to 12 digits, and it must differ from the duress PIN."; newPin = "" }.disabled(newPin.isEmpty)
                if pins.hasMain {
                    Button("Lock now") { model.lockNow() }
                    Button("Remove the PIN (also removes the duress PIN)", role: .destructive) { pins.removeMain(); note = "PIN removed." }
                }
            }
            if pins.hasMain {
                Section("Duress PIN") {
                    Text("A second PIN that opens an empty look-alike app instead of your data, if someone forces you to unlock.").font(.footnote)
                    SecureField("Duress PIN", text: $duressPin).keyboardType(.numberPad)
                    Button(pins.hasDuress ? "Change duress PIN" : "Set duress PIN") { note = pins.setDuress(duressPin) ? "Duress PIN saved." : "It must be 4 to 12 digits and different from your PIN."; duressPin = "" }.disabled(duressPin.isEmpty)
                    if pins.hasDuress { Button("Remove duress PIN", role: .destructive) { pins.removeDuress(); note = "Duress PIN removed." } }
                }
                Section("Erase after wrong PINs") {
                    Picker("Erase real data after", selection: Binding(get: { pins.wipeLimit }, set: { pins.wipeLimit = $0; wipe = $0 })) {
                        Text("Never").tag(0); Text("5 wrong PINs").tag(5); Text("10 wrong PINs").tag(10); Text("20 wrong PINs").tag(20)
                    }
                    Text("Your encrypted backup is the only way back, so make one first.").font(.footnote).foregroundStyle(.secondary)
                }
            }
            if !note.isEmpty { Text(note).font(.footnote) }

            if let s = model.stores, !s.decoy {
                Section("Backup") {
                    Text(lastBackup > 0 ? "Last backup: \(Date(timeIntervalSince1970: lastBackup).formatted(date: .abbreviated, time: .omitted))" : "No backup yet.").font(.footnote).id("backup-section")
                    SecureField("Backup password (8 or more characters)", text: $passwordForBackup)
                    Button("Make a backup file") { makeBackup(s) }.disabled(passwordForBackup.count < BackupCrypto.minPassword)
                    if let url = backupURL { ShareLink("Save or send the backup file", item: url) }
                    Text("The file is protected by the password. Without it nobody can read it, including us. It also restores on an Android phone.").font(.footnote).foregroundStyle(.secondary)
                }
                Section("Restore") {
                    SecureField("Password of the backup", text: $restorePassword)
                    Button("Choose a backup file") { restoring = true }
                    if pickedFile != nil {
                        Button("Check the file (changes nothing)") { check() }.disabled(restorePassword.isEmpty)
                        Button("Replace everything on this phone with it", role: .destructive) { confirmRestore = true }.disabled(restorePassword.isEmpty)
                    }
                }
                if !backupNote.isEmpty { Text(backupNote).font(.footnote) }
            }
            // the decoy never shows this button, so it can never erase real data
            if let s = model.stores, EraseAll.available(decoy: s.decoy) {
                Section("Erase all data") {
                    Text("Removes everything Travel Buddy keeps on this phone: trips, plans, documents and their photos, expenses, receipts, notes, conversations, saved places, contacts, your AI key, your PIN and all settings. The app then starts again as if it was new.").font(.footnote)
                    Text("Not removed: backup files you already saved somewhere else (a backup can bring your data back), and downloaded language and map packs, which hold no personal data. This cannot be undone.").font(.footnote).foregroundStyle(.secondary)
                    Button { askErase = true } label: {
                        Text("Erase all data").frame(maxWidth: .infinity).padding(.vertical, 10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.red, lineWidth: 1.5))
                    }
                    .buttonStyle(.plain).foregroundStyle(Color.red)
                    .accessibilityIdentifier("erase-all-button")
                }
            }
        }
        .confirmationDialog("Erase everything on this phone? All your trips, documents, expenses, notes, keys and your PIN will be deleted for good. Backup files you saved elsewhere stay. This cannot be undone. Have you made a backup?", isPresented: $askErase, titleVisibility: .visible) {
            Button("Continue", role: .destructive) { typedErase = ""; typingErase = true }
            Button("Make a backup first") { withAnimation { proxy.scrollTo("backup-section", anchor: .top) } }
            Button("Cancel", role: .cancel) {}
        }
        .sheet(isPresented: $typingErase) {
            NavigationStack {
                Form {
                    Text("Type the word ERASE (capital letters) to delete everything now.")
                    TextField("ERASE", text: $typedErase).textInputAutocapitalization(.characters).autocorrectionDisabled().accessibilityIdentifier("erase-all-confirm-field")
                    Button("Erase everything", role: .destructive) { typingErase = false; model.eraseAll() }
                        .disabled(!EraseAll.confirmed(typedErase)).accessibilityIdentifier("erase-all-go")
                }
                .navigationTitle("Type ERASE to confirm")
                .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { typingErase = false } } }
            }
            .presentationDetents([.medium])
        }
        }
        .navigationTitle("Backup and security")
        .fileImporter(isPresented: $restoring, allowedContentTypes: [.data]) { r in
            guard case .success(let url) = r else { return }
            let ok = url.startAccessingSecurityScopedResource(); defer { if ok { url.stopAccessingSecurityScopedResource() } }
            pickedFile = try? Data(contentsOf: url); backupNote = pickedFile == nil ? "The file could not be read." : "File chosen. Enter its password."
            model.expectExternal()
        }
        .confirmationDialog("Everything on this phone is replaced by the backup. This cannot be undone.", isPresented: $confirmRestore, titleVisibility: .visible) {
            Button("Replace everything", role: .destructive) { restore() }
        }
    }

    private func makeBackup(_ s: Stores) {
        do {
            let data = try BackupService.export(s, password: passwordForBackup, trip: trip)
            let f = FileManager.default.temporaryDirectory.appendingPathComponent("Travel Buddy backup \(Date().formatted(.iso8601.year().month().day())).tmbackup")
            try data.write(to: f, options: .atomic); backupURL = f
            lastBackup = Date().timeIntervalSince1970; UserDefaults.standard.set(lastBackup, forKey: "tm_last_backup")
            backupNote = "Backup made. Save it somewhere safe, away from this phone."
        } catch let e as BackupError { backupNote = e.message } catch { backupNote = "The backup could not be made." }
    }

    private func check() {
        guard let d = pickedFile else { return }
        do { backupNote = "Opened. Inside: " + (try BackupService.check(d, password: restorePassword)).filter { $0.1 > 0 }.map { "\($0.1) \($0.0.lowercased())" }.joined(separator: ", ") + "." }
        catch let e as BackupError { backupNote = e.message } catch { backupNote = "The file could not be opened." }
    }

    private func restore() {
        guard let d = pickedFile, let s = model.stores else { return }
        do { let n = try BackupService.restore(d, password: restorePassword, into: s, trip: trip); backupNote = "Restored \(n) items."; pickedFile = nil; restorePassword = "" }
        catch let e as BackupError { backupNote = e.message } catch { backupNote = "The backup could not be restored. Nothing was changed." }
    }
}
