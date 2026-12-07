import Foundation
import TravelMateCore

/// Making and restoring the encrypted backup file (the same file format as Android, so a backup made on either phone restores on the other).
enum BackupService {
    static func collect(_ s: Stores, trip: TripSettings? = nil, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> BackupFile {
        var f = BackupFile()
        f.exportedAt = now
        f.expenses = s.expenses.expenses
        f.events = s.plan.events
        f.documents = s.documents.live.map { d in BackupFile.Doc(item: d, photoBase64: s.documents.photo(of: d)?.base64EncodedString() ?? "") }
        f.packing = s.packing.items
        f.pins = s.places.pins
        f.clients = s.clients.clients; f.stays = s.stays.stays
        f.medical = s.medical.card.isEmpty ? nil : s.medical.card
        f.profile = BackupFile.Profile(userId: s.profile.profile.userId, name: s.profile.profile.name, phone: s.profile.profile.phone, email: s.profile.profile.email)
        f.groups = s.groups.groups
        f.passthrough = s.extras.sections
        // money package: the expense headings travel in the settings as tm_ledgers (names, last), the same as Android
        f.setLedgerSettings(names: s.expenses.ledgers.saved.names, last: s.expenses.ledgers.saved.last)
        f.setLedgerBudgets(s.expenses.ledgers.budgetsText)                  // Money: budgets per heading (tm_ledgers key budgets)
        f.notes = s.notes.notes                                            // notes package: same "notes" key as Android
        if let k = s.trips.settings { f.setSettingsPart(BackupFile.tripsSettingsFile, k.all()) }      // trip package: tm_trips
        if let k = s.planKV { f.setSettingsPart(BackupFile.planSettingsFile, k.all()) }               // tm_plan
        if let k = s.readyKV { f.setSettingsPart(BackupFile.readySettingsFile, k.all()) }             // tm_tready
        if let t = trip { f.setTripShortcuts(keys: t.shortcuts.isEmpty ? nil : t.shortcuts, mostUsed: t.shortcuts.isEmpty && !t.shortcutsUse ? nil : t.shortcutsUse) }   // Home shortcuts: tm_trip shortcuts, shortcuts_use (same keys as Android)
        if let t = trip { f.setHomeCards(t.homeCards); f.setOfflineWifiOnly(t.wifiOnly); f.setWayBackKm(t.wayBackKm) }   // Home round 2 and Offline Center settings
        return f
    }

    static func export(_ s: Stores, password: String, trip: TripSettings? = nil) throws -> Data {
        guard password.count >= BackupCrypto.minPassword else { throw BackupError("Use a password of at least \(BackupCrypto.minPassword) characters.") }
        return try BackupCrypto.encrypt(try collect(s, trip: trip).toJSON(), password: password)
    }

    /// Opens a backup and counts what is inside WITHOUT changing anything: proves the file and password work.
    static func check(_ blob: Data, password: String) throws -> [(String, Int)] {
        try BackupFile.parse(try BackupCrypto.decrypt(blob, password: password)).counts()
    }

    /// Replaces everything on this phone with the backup. The file is fully read and checked first, so a bad file changes nothing.
    @discardableResult
    static func restore(_ blob: Data, password: String, into s: Stores, trip: TripSettings? = nil) throws -> Int {
        let f = try BackupFile.parse(try BackupCrypto.decrypt(blob, password: password))
        guard s.documents.replaceAll(f.documents) else { throw BackupError("The documents could not be saved. Nothing was changed.") }
        s.expenses.replaceAll(f.expenses); s.plan.replaceAll(f.events); s.packing.replaceAll(f.packing); s.places.replaceAll(f.pins); s.clients.replaceAll(f.clients); s.stays.replaceAll(f.stays)
        s.medical.save(f.medical ?? MedicalCard())
        if let p = f.profile { s.profile.restore(Profile(userId: p.userId, name: p.name, phone: p.phone, email: p.email)) }
        if let g = f.groups {                                              // an older backup without groups leaves the current groups alone
            let me = s.profile.profile.userId
            s.groups.replaceAll(g.map { var x = $0; x.myId = me; return x })
        }
        if let n = f.notes { s.notes.replaceAll(n) }                      // notes package: only a backup that has notes replaces the notes (like Android)
        s.extras.set(f.passthrough)
        s.trips.restore(f.settingsPart(BackupFile.tripsSettingsFile, keys: BackupFile.tripKeys))      // trip package: a restore replaces trips, plan extras and Ready facts
        s.planKV?.replaceAll(f.settingsPart(BackupFile.planSettingsFile, keys: BackupFile.planKeys)); s.readyKV?.replaceAll(f.settingsPart(BackupFile.readySettingsFile, keys: BackupFile.readyKeys))
        s.plan.reloadExtras()
        if let t = trip { let sc = f.tripShortcuts(); if let k = sc.keys { t.shortcuts = k }; if let u = sc.mostUsed { t.shortcutsUse = u } }      // Home shortcuts
        if let t = trip { if let h = f.homeCards() { t.homeCards = h }; if let w = f.offlineWifiOnly() { t.wifiOnly = w }; if let k = f.wayBackKm() { t.wayBackKm = k } }
        let led = f.ledgerSettings(); s.expenses.ledgers.restore(names: led.names, last: led.last, budgets: f.ledgerBudgets())   // money package: headings created by hand
        return f.expenses.count + f.events.count + f.documents.count + f.packing.count + f.pins.count + (f.passthrough.values.compactMap { $0 as? [Any] }.reduce(0) { $0 + $1.count })
    }
}
