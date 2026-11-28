import Foundation

/// Pure date rules for document expiry. Dates are whole days (days since 1970-01-01), so time zones never shift them.
/// Port of ExpiryLogic.kt and LeaveBy.kt, proven by docs/ios/docs-vectors.json.
public enum ExpiryLogic {
    /// Reminders fire when a document first gets within this many days (and once more when expired).
    public static let thresholds = [180, 90, 30, 7, 0, -1]
    public enum Status: String { case none = "NONE", ok = "OK", soon = "SOON", urgent = "URGENT", expired = "EXPIRED" }
    public static let types = ["Passport", "Visa", "Insurance", "Ticket", "ID card", "Loyalty card", "Other"]

    // calendar maths done by hand (proleptic Gregorian) so no time zone or Calendar setting can change a result
    static func isLeap(_ y: Int) -> Bool { (y % 4 == 0 && y % 100 != 0) || y % 400 == 0 }
    static func monthLength(_ y: Int, _ m: Int) -> Int { [31, isLeap(y) ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][m - 1] }

    /// Days since 1970-01-01, or nil if it is not a real date.
    public static func epochDay(year: Int, month: Int, day: Int) -> Int64? {
        guard (1...12).contains(month), day >= 1, day <= monthLength(year, month) else { return nil }
        let y = Int64(month <= 2 ? year - 1 : year); let era = (y >= 0 ? y : y - 399) / 400; let yoe = y - era * 400
        let mp = Int64((month + 9) % 12); let doy = (153 * mp + 2) / 5 + Int64(day) - 1; let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    public static func civil(fromEpochDay z0: Int64) -> (year: Int, month: Int, day: Int) {
        let z = z0 + 719468; let era = (z >= 0 ? z : z - 146096) / 146097; let doe = z - era * 146097
        let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365; let y = yoe + era * 400
        let doy = doe - (365 * yoe + yoe / 4 - yoe / 100); let mp = (5 * doy + 2) / 153
        let d = Int(doy - (153 * mp + 2) / 5 + 1); let m = Int(mp < 10 ? mp + 3 : mp - 9)
        return (Int(m <= 2 ? y + 1 : y), m, d)
    }

    public static func daysLeft(_ expiryDay: Int64, today: Int64) -> Int64 { expiryDay - today }

    public static func status(_ expiryDay: Int64?, today: Int64) -> Status {
        guard let e = expiryDay else { return .none }
        let d = daysLeft(e, today: today)
        if d < 0 { return .expired }; if d <= 30 { return .urgent }; if d <= 90 { return .soon }; return .ok
    }

    public static func describe(_ expiryDay: Int64?, today: Int64) -> String {
        guard let e = expiryDay else { return "No expiry date" }
        let d = daysLeft(e, today: today)
        if d < 0 { return "Expired \(-d) day\(-d == 1 ? "" : "s") ago" }
        if d == 0 { return "Expires today" }
        if d == 1 { return "Expires tomorrow" }
        if d < 60 { return "Expires in \(d) days" }
        return "Expires in \(d / 30) months"
    }

    /// Which reminder (if any) should be sent now: the smallest threshold already reached that has not been announced yet.
    public static func thresholdToNotify(daysLeft: Int64, lastNotified: Int?) -> Int? {
        guard let smallest = thresholds.filter({ daysLeft <= Int64($0) }).min() else { return nil }
        if let l = lastNotified { return smallest < l ? smallest : nil }
        return smallest
    }

    /// Many countries refuse entry if a passport has under about 6 months left.
    public static func passportWarning(type: String, expiryDay: Int64?, today: Int64) -> String? {
        guard type == "Passport", let e = expiryDay else { return nil }
        let d = daysLeft(e, today: today)
        return (0...183).contains(d) ? "Under 6 months left. Many countries will not let you enter." : nil
    }

    /// Accepts 2027-03-15 or 15/03/2027 or 15-03-2027. Returns the day number, or nil if not a real date.
    public static func parseDate(_ text: String) -> Int64? {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        func full(_ p: String) -> Bool { t.range(of: "^(?:\(p))$", options: .regularExpression) != nil }
        if full("[0-9]{4}-[0-9]{1,2}-[0-9]{1,2}") {
            let p = t.components(separatedBy: "-").map { Int($0)! }; return epochDay(year: p[0], month: p[1], day: p[2])
        }
        if full("[0-9]{1,2}[/-][0-9]{1,2}[/-][0-9]{4}") {
            let p = t.components(separatedBy: CharacterSet(charactersIn: "/-")).map { Int($0)! }; return epochDay(year: p[2], month: p[1], day: p[0])
        }
        return nil
    }

    public static func format(_ epochDay: Int64) -> String {
        let c = civil(fromEpochDay: epochDay); return String(format: "%04d-%02d-%02d", c.year, c.month, c.day)
    }
}

public enum LeaveBy {
    public static let routeFactor = 1.3, walkLimitM = 1500.0
    public struct Result: Equatable { public let leaveAtMillis: Int64; public let travelMinutes: Int; public let walking: Bool; public let bufferMinutes: Int }

    /// A rough "when should I leave" from the straight-line distance. No live traffic: a guide, not a promise.
    public static func estimate(straightLineM: Double, eventAtMillis: Int64, bufferMinutes: Int = 10) -> Result {
        let route = max(straightLineM, 0) * routeFactor
        let walking = route <= walkLimitM
        let minutes = walking ? Int((route / 5000.0 * 60.0).rounded(.up)) : Int((route / 20_000.0 * 60.0).rounded(.up)) + 8
        let m = max(minutes, 1); let total = m + bufferMinutes
        return Result(leaveAtMillis: eventAtMillis - Int64(total) * 60_000, travelMinutes: m, walking: walking, bufferMinutes: bufferMinutes)
    }

    public static func fromRoute(durationSeconds: Double, walking: Bool, eventAtMillis: Int64, bufferMinutes: Int = 10) -> Result {
        let m = max(Int((max(durationSeconds, 0) / 60.0).rounded(.up)), 1)
        return Result(leaveAtMillis: eventAtMillis - Int64(m + bufferMinutes) * 60_000, travelMinutes: m, walking: walking, bufferMinutes: bufferMinutes)
    }
}

/// A document: passport, visa, ticket, insurance... The photo (if any) is an encrypted file; only its file name is kept here.
public struct DocumentItem: Codable, Equatable, Identifiable {
    public var id: Int64
    public var type: String, title: String, number: String, holder: String
    public var expiryDay: Int64?
    public var notes: String, photoFile: String
    /// When it was moved to the trash (milliseconds). nil = not deleted. Trash is emptied after 30 days.
    public var deletedAt: Int64?
    public init(id: Int64 = 0, type: String, title: String, number: String = "", holder: String = "", expiryDay: Int64? = nil, notes: String = "", photoFile: String = "", deletedAt: Int64? = nil) {
        self.id = id; self.type = type; self.title = title; self.number = number; self.holder = holder; self.expiryDay = expiryDay; self.notes = notes; self.photoFile = photoFile; self.deletedAt = deletedAt
    }
}

public enum Vault {
    public static let trashDays: Int64 = 30

    /// AES-256-GCM, nonce + ciphertext + tag in one blob. A wrong key or any change to the blob fails to open.
    public static func seal(_ plain: Data, key: Data) throws -> Data {
        try CryptoBox.seal(plain, key: key)
    }
    public static func open(_ blob: Data, key: Data) throws -> Data { try CryptoBox.open(blob, key: key) }

    /// Which documents the trash should now delete for good.
    public static func expiredTrash(_ docs: [DocumentItem], now: Int64) -> [DocumentItem] {
        docs.filter { d in d.deletedAt.map { now - $0 >= trashDays * 86_400_000 } ?? false }
    }
}

public enum ExpiryReminders {
    public struct Item: Equatable { public let docId: Int64; public let threshold: Int; public let day: Int64; public let text: String }

    /// The reminders to schedule: for each live document with an expiry date, one per threshold whose day is today or later. Soonest first, at most `limit` (iPhone allows 64 waiting notifications).
    public static func plan(_ docs: [DocumentItem], today: Int64, limit: Int = 60) -> [Item] {
        var out: [Item] = []
        for d in docs where d.deletedAt == nil {
            guard let e = d.expiryDay else { continue }
            for t in ExpiryLogic.thresholds {
                let day = e - Int64(t)
                if day < today { continue }
                out.append(Item(docId: d.id, threshold: t, day: day, text: "\(d.title): \(ExpiryLogic.describe(e, today: day).lowercased())"))
            }
        }
        out.sort { $0.day != $1.day ? $0.day < $1.day : ($0.docId != $1.docId ? $0.docId < $1.docId : $0.threshold > $1.threshold) }
        return Array(out.prefix(limit))
    }
}
