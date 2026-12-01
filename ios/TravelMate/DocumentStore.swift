import Foundation
import Observation
import Security
import UserNotifications
import TravelMateCore

/// A random key kept in the iPhone Keychain, only readable while the phone is unlocked and never copied to other devices or backups.
enum VaultKey {
    static func load(service: String = "com.travelbuddy.app.vault") -> Data {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecReturnData as String: true]
        var out: CFTypeRef?
        if SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess, let d = out as? Data, d.count == 32 { return d }
        let key = CryptoBox.newKey()
        let add: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecValueData as String: key,
                                  kSecAttrAccessible as String: kSecAttrAccessibleWhenUnlockedThisDeviceOnly]
        SecItemDelete(q as CFDictionary); SecItemAdd(add as CFDictionary, nil)
        return key
    }
}

/// Documents (passport, visa, tickets...). Details are saved in the private folder; photos are encrypted with the Keychain key.
@Observable
final class DocumentStore {
    private(set) var docs: [DocumentItem] = []
    private let dir: URL
    private let key: Data
    private var nextId: Int64 = 1
    private let remind: Bool

    init(directory: URL? = nil, key: Data? = nil, remind: Bool = true) {
        self.remind = remind
        dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("vault")
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        self.key = key ?? VaultKey.load()
        if let d = try? Data(contentsOf: dir.appendingPathComponent("documents.json")), let v = try? JSONDecoder().decode([DocumentItem].self, from: d) { docs = v; nextId = (v.map { $0.id }.max() ?? 0) + 1 }
        emptyOldTrash()
    }

    private func save() {
        if let d = try? JSONEncoder().encode(docs) { try? d.write(to: dir.appendingPathComponent("documents.json"), options: [.atomic, .completeFileProtection]) }
        if remind { Task { await DocumentReminders.reschedule(docs) } }
    }

    /// Restoring a backup: new photo files are written first, the old ones are removed only afterwards, so a failure never loses the photos already here.
    @discardableResult
    func replaceAll(_ list: [BackupFile.Doc]) -> Bool {
        var made: [String] = []; var newDocs: [DocumentItem] = []
        for d in list {
            var item = d.item; item.photoFile = ""
            if !d.photoBase64.isEmpty {
                guard let raw = Data(base64Encoded: d.photoBase64), let blob = try? Vault.seal(raw, key: key) else { made.forEach { try? FileManager.default.removeItem(at: dir.appendingPathComponent($0)) }; return false }
                let name = "photo_\(item.id)_\(UUID().uuidString.prefix(6)).bin"
                guard (try? blob.write(to: dir.appendingPathComponent(name), options: [.atomic, .completeFileProtection])) != nil else { made.forEach { try? FileManager.default.removeItem(at: dir.appendingPathComponent($0)) }; return false }
                made.append(name); item.photoFile = name
            }
            newDocs.append(item)
        }
        let old = docs.map { $0.photoFile }.filter { !$0.isEmpty }
        docs = newDocs; nextId = (newDocs.map { $0.id }.max() ?? 0) + 1; save()
        old.forEach { try? FileManager.default.removeItem(at: dir.appendingPathComponent($0)) }
        return true
    }

    var live: [DocumentItem] {
        docs.filter { $0.deletedAt == nil }.sorted {
            switch ($0.expiryDay, $1.expiryDay) {
            case let (a?, b?): return a != b ? a < b : $0.title.lowercased() < $1.title.lowercased()
            case (nil, nil): return $0.title.lowercased() < $1.title.lowercased()
            case (nil, _): return false
            default: return true
            }
        }
    }
    var trashed: [DocumentItem] { docs.filter { $0.deletedAt != nil }.sorted { ($0.deletedAt ?? 0) > ($1.deletedAt ?? 0) } }

    @discardableResult
    func add(type: String, title: String, number: String, holder: String, expiryDay: Int64?, notes: String, photo: Data?) -> Bool {
        let t = GroupSanitize.text(title, 80); guard !t.isEmpty else { return false }
        var file = ""
        if let p = photo {
            file = "photo_\(nextId).bin"
            guard let blob = try? Vault.seal(p, key: key), (try? blob.write(to: dir.appendingPathComponent(file), options: [.atomic, .completeFileProtection])) != nil else { return false }
        }
        docs.append(DocumentItem(id: nextId, type: type, title: t, number: number, holder: holder, expiryDay: expiryDay, notes: notes, photoFile: file))
        nextId += 1; save(); return true
    }

    /// Like `add`, but returns the new id (so the document can be linked to a trip). `notes` is the stored text (DocFields.encode puts the category fields in it).
    func addDoc(type: String, title: String, number: String, holder: String, expiryDay: Int64?, notes: String, photo: Data?) -> Int64? {
        let id = nextId
        guard add(type: type, title: title, number: number, holder: holder, expiryDay: expiryDay, notes: notes, photo: photo) else { return nil }
        return id
    }

    /// Changes a document's own details. A new photo replaces the old one; nil keeps it.
    @discardableResult
    func update(_ id: Int64, type: String, title: String, number: String, holder: String, expiryDay: Int64?, notes: String, photo: Data?) -> Bool {
        guard let i = docs.firstIndex(where: { $0.id == id }) else { return false }
        let t = GroupSanitize.text(title, 80); guard !t.isEmpty else { return false }
        var file = docs[i].photoFile
        if let p = photo {
            let name = "photo_\(id)_\(UUID().uuidString.prefix(6)).bin"
            guard let blob = try? Vault.seal(p, key: key), (try? blob.write(to: dir.appendingPathComponent(name), options: [.atomic, .completeFileProtection])) != nil else { return false }
            if !file.isEmpty { try? FileManager.default.removeItem(at: dir.appendingPathComponent(file)) }
            file = name
        }
        docs[i].type = type; docs[i].title = t; docs[i].number = number; docs[i].holder = holder; docs[i].expiryDay = expiryDay; docs[i].notes = notes; docs[i].photoFile = file
        save(); return true
    }

    func photo(of d: DocumentItem) -> Data? {
        guard !d.photoFile.isEmpty, let blob = try? Data(contentsOf: dir.appendingPathComponent(d.photoFile)) else { return nil }
        return try? Vault.open(blob, key: key)
    }

    func trash(_ id: Int64, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) { if let i = docs.firstIndex(where: { $0.id == id }) { docs[i].deletedAt = now; save() } }
    func restore(_ id: Int64) { if let i = docs.firstIndex(where: { $0.id == id }) { docs[i].deletedAt = nil; save() } }

    func deleteForever(_ id: Int64) {
        if let d = docs.first(where: { $0.id == id }), !d.photoFile.isEmpty { try? FileManager.default.removeItem(at: dir.appendingPathComponent(d.photoFile)) }
        docs.removeAll { $0.id == id }; save()
    }

    func emptyOldTrash(now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) { for d in Vault.expiredTrash(docs, now: now) { deleteForever(d.id) } }
}

/// Local reminders as a document gets close to expiry. The lock screen only says "Document reminder", never the document.
enum DocumentReminders {
    static let prefix = "tm.doc."

    static func reschedule(_ docs: [DocumentItem], today: Int64 = Int64(Date().timeIntervalSince1970 / 86_400)) async {
        let c = UNUserNotificationCenter.current()
        let cat = UNNotificationCategory(identifier: "docs", actions: [], intentIdentifiers: [], hiddenPreviewsBodyPlaceholder: "Open Travel Buddy to see it", options: [])
        c.setNotificationCategories([cat])
        let old = await c.pendingNotificationRequests().map { $0.identifier }.filter { $0.hasPrefix(prefix) }
        c.removePendingNotificationRequests(withIdentifiers: old)
        let plan = ExpiryReminders.plan(docs, today: localToday())
        guard !plan.isEmpty else { return }
        guard (try? await c.requestAuthorization(options: [.alert, .sound])) == true else { return }
        for it in plan {
            let content = UNMutableNotificationContent()
            content.title = "Document reminder"; content.body = it.text; content.categoryIdentifier = "docs"
            let ymd = ExpiryLogic.civil(fromEpochDay: it.day)
            var comps = DateComponents(); comps.year = ymd.year; comps.month = ymd.month; comps.day = ymd.day; comps.hour = 9
            try? await c.add(UNNotificationRequest(identifier: "\(prefix)\(it.docId).\(it.threshold)", content: content, trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)))
        }
    }

    /// Today's date as the person sees it (their time zone), as a day number.
    static func localToday(_ now: Date = Date(), _ tz: TimeZone = .current) -> Int64 {
        var cal = Calendar(identifier: .gregorian); cal.timeZone = tz
        let c = cal.dateComponents([.year, .month, .day], from: now)
        return ExpiryLogic.epochDay(year: c.year!, month: c.month!, day: c.day!)!
    }
}
