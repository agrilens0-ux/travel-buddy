import Foundation

/// The contents of a backup (version 7, same JSON as Android). Sections the iPhone app does not have yet (places, passwords, contacts, clients, stays, settings)
/// are kept exactly as they were and written back, so restoring an Android backup on an iPhone and backing up again never loses them.
public struct BackupFile {
    public struct Doc: Equatable { public var item: DocumentItem; public var photoBase64: String; public init(item: DocumentItem, photoBase64: String) { self.item = item; self.photoBase64 = photoBase64 } }
    public struct Profile: Equatable { public var userId: String; public var name: String; public var phone: String; public var email: String; public init(userId: String, name: String, phone: String, email: String) { self.userId = userId; self.name = name; self.phone = phone; self.email = email } }

    public static let version = 7
    public var exportedAt: Int64 = 0
    public var expenses: [Expense] = []
    public var events: [PlanEvent] = []
    public var documents: [Doc] = []
    public var packing: [PackingItem] = []
    public var pins: [Pin] = []
    public var clients: [Client] = []
    public var stays: [Stay] = []
    public var medical: MedicalCard? = nil
    public var profile: Profile? = nil
    /// nil = the backup has no group section at all (an older backup): current groups are left alone on restore.
    public var groups: [StoredGroup]? = nil
    /// Notes (notes package). nil = the backup has no notes key (an older backup): current notes are left alone on restore, like Android.
    public var notes: [Note]? = nil
    /// Sections kept as they were: pins, vault, contacts, clients, stays, settings.
    public var passthrough: [String: Any] = [:]
    static let passthroughKeys = ["vault", "contacts", "settings"]

    public init() {}

    // MARK: reading
    private static func str(_ o: [String: Any], _ k: String) throws -> String { guard let s = o[k] as? String else { throw BackupError("Backup content is damaged.") }; return s }
    private static func i64(_ o: [String: Any], _ k: String) throws -> Int64 { guard let n = o[k] as? NSNumber else { throw BackupError("Backup content is damaged.") }; return n.int64Value }
    private static func i64o(_ o: [String: Any], _ k: String, _ d: Int64 = 0) -> Int64 { (o[k] as? NSNumber)?.int64Value ?? d }
    private static func bool(_ o: [String: Any], _ k: String) -> Bool { (o[k] as? NSNumber)?.boolValue ?? false }
    private static func nstr(_ o: [String: Any], _ k: String) -> String? { o[k] as? String }
    private static func nnum(_ o: [String: Any], _ k: String) -> Int64? { (o[k] as? NSNumber)?.int64Value }
    private static func ndbl(_ o: [String: Any], _ k: String) -> Double? { (o[k] as? NSNumber)?.doubleValue }
    private static func rows(_ j: [String: Any], _ k: String) -> [[String: Any]] { (j[k] as? [Any])?.compactMap { $0 as? [String: Any] } ?? [] }

    public static func parse(_ plain: Data) throws -> BackupFile {
        guard let j = (try? JSONSerialization.jsonObject(with: plain)) as? [String: Any] else { throw BackupError("Backup content is damaged.") }
        let v = (j["version"] as? NSNumber)?.intValue ?? 0
        guard (1...version).contains(v) else { throw BackupError("This backup is from a newer version of the app.") }
        var f = BackupFile(); f.exportedAt = i64o(j, "exportedAt")
        f.expenses = try rows(j, "expenses").map { o in
            Expense(id: try i64(o, "id"), title: try str(o, "title"), amountMinor: try i64(o, "amountMinor"), currency: try str(o, "currency"), category: try str(o, "category"), paidBy: try str(o, "paidBy"),
                    participants: try str(o, "participants"), dateMillis: try i64(o, "dateMillis"), business: bool(o, "business"), payment: nstr(o, "payment") ?? "", homeMinor: nnum(o, "homeMinor"), homeCurrency: nstr(o, "homeCurrency") ?? "",
                    ledger: nstr(o, "ledger") ?? (bool(o, "business") ? "Business" : "")) }   // an older backup has no heading: business ones go under "Business", like the Android migration
        f.events = try rows(j, "events").map { o in
            PlanEvent(id: try i64(o, "id"), title: try str(o, "title"), timeMillis: try i64(o, "timeMillis"), notes: nstr(o, "notes") ?? "", placeName: nstr(o, "placeName"), lat: ndbl(o, "lat"), lon: ndbl(o, "lon"), clientId: nnum(o, "clientId")) }
        f.documents = try rows(j, "documents").map { o in
            Doc(item: DocumentItem(id: try i64(o, "id"), type: try str(o, "type"), title: try str(o, "title"), number: try str(o, "number"), holder: try str(o, "holder"), expiryDay: nnum(o, "expiryDay"), notes: try str(o, "notes")), photoBase64: nstr(o, "photo") ?? "") }
        f.pins = try rows(j, "pins").map { o in Pin(id: try i64(o, "id"), name: try str(o, "name"), lat: ndbl(o, "lat") ?? 0, lon: ndbl(o, "lon") ?? 0, note: nstr(o, "note") ?? "", home: bool(o, "home"), kind: nstr(o, "kind") ?? (bool(o, "home") ? "hotel" : "other")) }
        f.packing = try rows(j, "packing").map { o in PackingItem(id: try i64(o, "id"), kind: try str(o, "kind"), category: try str(o, "category"), text: try str(o, "text"), done: bool(o, "done")) }
        f.clients = try rows(j, "clients").map { o in Client(id: try i64(o, "id"), name: try str(o, "name"), company: nstr(o, "company") ?? "", role: nstr(o, "role") ?? "", phone: nstr(o, "phone") ?? "", email: nstr(o, "email") ?? "", notes: nstr(o, "notes") ?? "", metMillis: i64o(o, "metMillis"), tags: nstr(o, "tags") ?? "") }
        f.stays = try rows(j, "stays").map { o in Stay(id: try i64(o, "id"), country: try str(o, "country"), startDay: try i64(o, "startDay"), endDay: try i64(o, "endDay"), note: nstr(o, "note") ?? "", auto: bool(o, "auto")) }
        if let m = j["medical"] as? [String: Any] {
            f.medical = MedicalCard(fullName: nstr(m, "fullName") ?? "", bloodGroup: nstr(m, "bloodGroup") ?? "", allergies: nstr(m, "allergies") ?? "", conditions: nstr(m, "conditions") ?? "",
                                    medications: nstr(m, "medications") ?? "", insurance: nstr(m, "insurance") ?? "", embassy: nstr(m, "embassy") ?? "")
        }
        if let p = j["profile"] as? [String: Any] { f.profile = Profile(userId: try str(p, "userId"), name: try str(p, "name"), phone: nstr(p, "phone") ?? "", email: nstr(p, "email") ?? "") }
        if j["groups"] != nil {
            let myId = f.profile?.userId ?? ""
            var out: [StoredGroup] = []
            for g in rows(j, "groups") {
                let gid = try str(g, "groupId")
                var members: [String: GMember] = [:]
                for o in rows(j, "gmembers") where nstr(o, "g") == gid {
                    members[try str(o, "u")] = GMember(userId: try str(o, "u"), name: try str(o, "n"), family: nstr(o, "f") ?? "", phone: nstr(o, "p"), joinedAt: try i64(o, "j"), updatedAt: try i64(o, "t"), removed: bool(o, "r"), removedBy: nstr(o, "rb"))
                }
                var exps: [String: GExpense] = [:]
                for o in rows(j, "gexpenses") where nstr(o, "g") == gid {
                    let e = GExpense(id: try str(o, "i"), ownerId: try str(o, "o"), title: try str(o, "ti"), amountMinor: try i64(o, "a"), currency: try str(o, "c"), category: nstr(o, "ca") ?? "", payerId: try str(o, "p"),
                                     sharedWith: (try str(o, "s")).split(separator: ",").map(String.init).filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }, dateMillis: try i64(o, "d"), updatedAt: try i64(o, "t"), deleted: bool(o, "x"))
                    exps[e.id] = e
                }
                var nots: [String: GNotice] = [:]
                for o in rows(j, "gnotices") where nstr(o, "g") == gid {
                    let n = GNotice(id: try str(o, "i"), kind: try str(o, "k"), text: nstr(o, "tx") ?? "", lat: ndbl(o, "la"), lon: ndbl(o, "lo"), authorId: try str(o, "au"), atMillis: try i64(o, "at"), updatedAt: try i64(o, "t"), deleted: bool(o, "x"))
                    nots[n.id] = n
                }
                let leader = try str(g, "leaderId")
                let meta = GroupMeta(groupId: gid, name: try str(g, "name"), leaderId: leader, maxMembers: Int(try i64(g, "max")))
                out.append(StoredGroup(meta: meta, key: try str(g, "key"), leaderName: members[leader]?.name ?? "", state: GroupState(members: members, expenses: exps, notices: nots), nextSeq: try i64(g, "nextSeq"), myId: myId,
                                       createdAt: nnum(g, "createdAt"), sharePhone: (g["sharePhone"] as? NSNumber)?.boolValue, lastImportAt: nnum(g, "lastImportAt"), lastExportAt: nnum(g, "lastExportAt")))
            }
            f.groups = out
        }
        if j["notes"] != nil { f.notes = NotesLogic.fromJSON(j["notes"]) }                   // notes package: same "notes" key as Android
        for k in passthroughKeys { if let v = j[k] { f.passthrough[k] = v } }
        return f
    }

    // MARK: expense headings in the settings (file tm_ledgers: "names" = created headings, "last" = the one used last)
    public static let ledgerSettingsFile = "tm_ledgers"

    /// The heading settings of this backup. Like Android, only text values up to 4000 characters are accepted.
    public func ledgerSettings() -> (names: String?, last: String?) {
        guard let part = (passthrough["settings"] as? [String: Any])?[Self.ledgerSettingsFile] as? [String: Any] else { return (nil, nil) }
        func ok(_ k: String) -> String? { guard let s = part[k] as? String, s.count <= 4000 else { return nil }; return s }
        return (ok("names"), ok("last"))
    }

    /// Puts the heading settings into the settings section (other settings are kept). Nothing set means the part is left out.
    public mutating func setLedgerSettings(names: String?, last: String?) {
        var settings = (passthrough["settings"] as? [String: Any]) ?? [:]
        var part: [String: Any] = [:]
        if let n = names { part["names"] = n }
        if let l = last { part["last"] = l }
        if part.isEmpty { settings.removeValue(forKey: Self.ledgerSettingsFile) } else { settings[Self.ledgerSettingsFile] = part }
        if settings.isEmpty { passthrough.removeValue(forKey: "settings") } else { passthrough["settings"] = settings }
    }

    // MARK: Home shortcuts in the settings (file tm_trip: "shortcuts" = comma separated keys, "shortcuts_use" = most used first). Other tm_trip keys are kept as they were.
    public static let tripSettingsFile = "tm_trip"

    /// The shortcut settings of this backup: text up to 4000 characters and a real true/false, like Android (a wrong type is refused).
    public func tripShortcuts() -> (keys: String?, mostUsed: Bool?) {
        guard let part = (passthrough["settings"] as? [String: Any])?[Self.tripSettingsFile] as? [String: Any] else { return (nil, nil) }
        let k = (part["shortcuts"] as? String).flatMap { $0.count <= 4000 ? $0 : nil }
        var u: Bool? = nil
        if let n = part["shortcuts_use"] as? NSNumber, CFGetTypeID(n) == CFBooleanGetTypeID() { u = n.boolValue }
        return (k, u)
    }

    public mutating func setTripShortcuts(keys: String?, mostUsed: Bool?) {
        var settings = (passthrough["settings"] as? [String: Any]) ?? [:]
        var part = (settings[Self.tripSettingsFile] as? [String: Any]) ?? [:]
        if let k = keys { part["shortcuts"] = k } else { part.removeValue(forKey: "shortcuts") }
        if let u = mostUsed { part["shortcuts_use"] = u } else { part.removeValue(forKey: "shortcuts_use") }
        if part.isEmpty { settings.removeValue(forKey: Self.tripSettingsFile) } else { settings[Self.tripSettingsFile] = part }
        if settings.isEmpty { passthrough.removeValue(forKey: "settings") } else { passthrough["settings"] = settings }
    }

    // MARK: writing
    private static func nul<T>(_ v: T?) -> Any { v.map { $0 as Any } ?? NSNull() }

    public func toJSON() throws -> Data {
        var j: [String: Any] = ["version": Self.version, "exportedAt": exportedAt]
        for k in ["vault", "contacts"] { j[k] = passthrough[k] ?? [Any]() }
        j["clients"] = clients.map { c -> [String: Any] in ["id": c.id, "name": c.name, "company": c.company, "role": c.role, "phone": c.phone, "email": c.email, "notes": c.notes, "metMillis": c.metMillis, "tags": c.tags] }
        j["stays"] = stays.map { s -> [String: Any] in ["id": s.id, "country": s.country, "startDay": s.startDay, "endDay": s.endDay, "note": s.note, "auto": s.auto] }
        j["pins"] = pins.map { p -> [String: Any] in ["id": p.id, "name": p.name, "lat": p.lat, "lon": p.lon, "note": p.note, "home": p.home, "kind": p.kind] }
        if let s = passthrough["settings"] { j["settings"] = s }
        j["expenses"] = expenses.map { e -> [String: Any] in ["id": e.id, "title": e.title, "amountMinor": e.amountMinor, "currency": e.currency, "category": e.category, "paidBy": e.paidBy, "participants": e.participants,
                                                               "dateMillis": e.dateMillis, "business": e.business, "payment": e.payment, "homeMinor": Self.nul(e.homeMinor), "homeCurrency": e.homeCurrency, "ledger": e.ledger] }
        j["events"] = events.map { e -> [String: Any] in ["id": e.id, "title": e.title, "timeMillis": e.timeMillis, "notes": e.notes, "clientId": Self.nul(e.clientId), "placeName": Self.nul(e.placeName), "lat": Self.nul(e.lat), "lon": Self.nul(e.lon)] }
        j["documents"] = documents.map { d -> [String: Any] in ["id": d.item.id, "type": d.item.type, "title": d.item.title, "number": d.item.number, "holder": d.item.holder, "expiryDay": Self.nul(d.item.expiryDay), "notes": d.item.notes, "photo": d.photoBase64] }
        j["packing"] = packing.map { p -> [String: Any] in ["id": p.id, "kind": p.kind, "category": p.category, "text": p.text, "done": p.done] }
        if let m = medical, !m.isEmpty { j["medical"] = ["fullName": m.fullName, "bloodGroup": m.bloodGroup, "allergies": m.allergies, "conditions": m.conditions, "medications": m.medications, "insurance": m.insurance, "embassy": m.embassy] }
        if let p = profile { j["profile"] = ["userId": p.userId, "name": p.name, "phone": p.phone, "email": p.email] }
        if let gs = groups {
            j["groups"] = gs.map { g -> [String: Any] in ["groupId": g.meta.groupId, "name": g.meta.name, "key": g.key, "leaderId": g.meta.leaderId, "max": g.meta.maxMembers, "createdAt": g.createdAt ?? 0, "nextSeq": g.nextSeq,
                                                           "sharePhone": g.sharePhone ?? false, "lastImportAt": g.lastImportAt ?? 0, "lastExportAt": g.lastExportAt ?? 0] }
            j["gmembers"] = gs.flatMap { g in g.state.members.keys.sorted(by: kLess).map { k -> [String: Any] in let m = g.state.members[k]!
                return ["g": g.meta.groupId, "u": m.userId, "n": m.name, "f": m.family, "p": Self.nul(m.phone), "j": m.joinedAt, "t": m.updatedAt, "r": m.removed, "rb": Self.nul(m.removedBy), "ls": 0] } }
            j["gexpenses"] = gs.flatMap { g in g.state.expenses.keys.sorted(by: kLess).map { k -> [String: Any] in let e = g.state.expenses[k]!
                return ["g": g.meta.groupId, "i": e.id, "o": e.ownerId, "ti": e.title, "a": e.amountMinor, "c": e.currency, "ca": e.category, "p": e.payerId, "s": e.sharedWith.joined(separator: ","), "d": e.dateMillis, "t": e.updatedAt, "x": e.deleted] } }
            j["gnotices"] = gs.flatMap { g in g.state.notices.keys.sorted(by: kLess).map { k -> [String: Any] in let n = g.state.notices[k]!
                return ["g": g.meta.groupId, "i": n.id, "k": n.kind, "tx": n.text, "la": Self.nul(n.lat), "lo": Self.nul(n.lon), "au": n.authorId, "at": n.atMillis, "t": n.updatedAt, "x": n.deleted] } }
        }
        if let n = notes { j["notes"] = NotesLogic.toJSON(n) }                                // notes package
        return try JSONSerialization.data(withJSONObject: j, options: [.sortedKeys])
    }

    /// Counts for "check this backup" (same labels as Android).
    public func counts() -> [(String, Int)] {
        func n(_ k: String) -> Int { (passthrough[k] as? [Any])?.count ?? 0 }
        return [("Expenses", expenses.count), ("Plans", events.count), ("Passwords", n("vault")), ("Contacts", n("contacts")), ("Documents", documents.count), ("Places", pins.count),
                ("Business contacts", clients.count), ("Checklist items", packing.count), ("Stays", stays.count), ("Groups", groups?.count ?? 0), ("Group expenses", groups?.reduce(0) { $0 + $1.state.expenses.count } ?? 0)]
    }
}

// MARK: trip settings files (tm_trips, tm_plan, tm_tready), same keys as Android's BackupSettings. Text values only; other settings are kept as they were.
extension BackupFile {
    public static let tripsSettingsFile = "tm_trips", planSettingsFile = "tm_plan", readySettingsFile = "tm_tready"
    /// Android keeps these texts up to 400 000 characters (trips, plan) and 200 000 (ready); anything else must stay under 4000.
    static func settingsLimit(_ file: String) -> Int { file == "tm_trips" || file == "tm_plan" ? 400_000 : file == "tm_tready" ? 200_000 : 4000 }

    /// The text values of one settings file of this backup (empty when it has none). Values that are not text or are too long are ignored, like Android.
    public func settingsPart(_ file: String, keys: [String]) -> [String: String] {
        guard let part = (passthrough["settings"] as? [String: Any])?[file] as? [String: Any] else { return [:] }
        var out: [String: String] = [:]
        for k in keys { if let s = part[k] as? String, s.utf16.count <= Self.settingsLimit(file) { out[k] = s } }
        return out
    }

    /// Puts the texts of one settings file into the settings section. An empty set leaves the file out.
    public mutating func setSettingsPart(_ file: String, _ values: [String: String]) {
        var settings = (passthrough["settings"] as? [String: Any]) ?? [:]
        if values.isEmpty { settings.removeValue(forKey: file) } else { settings[file] = values }
        if settings.isEmpty { passthrough.removeValue(forKey: "settings") } else { passthrough["settings"] = settings }
    }

    public static let tripKeys = ["trips", "active", "links"], planKeys = ["extras"], readyKeys = ["manual", "packmeta", "templates", "limits", "pickup", "hotellocal"]
}
