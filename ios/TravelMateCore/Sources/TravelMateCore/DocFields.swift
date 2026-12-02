import Foundation

// Swift port of logic/DocFields.kt: the wallet's pure rules. Which extra fields each kind of document has, how they are stored (one JSON line with an invisible
// tag at the start of the existing `notes` text, so Android and iPhone backups read each other), masking, checks, search, the per-trip filter.
// Days are day numbers (ExpiryLogic.epochDay).

public enum DocFields {
    public enum Kind { case text, date, time, phone, days }

    public struct Field: Equatable {
        public let key, label: String; public let kind: Kind; public let hint: String
        init(_ key: String, _ label: String, _ kind: Kind = .text, _ hint: String = "") { self.key = key; self.label = label; self.kind = kind; self.hint = hint }
    }

    /// One kind of document. `type` is what is stored. `numberLabel` names the main number (masked on screen); nil = no number. `expiryLabel` names the date in the expiry
    /// field (it drives reminders); nil = none. `everyTrip` = the default for "For every trip" (a passport); false = "For this trip" (a ticket).
    public struct Spec: Equatable {
        public let type, label: String; public let numberLabel: String?; public let fields: [Field]; public let expiryLabel: String?; public let everyTrip: Bool
    }

    public static let specs: [Spec] = [
        Spec(type: "Passport", label: "Passport", numberLabel: "Passport number", fields: [Field("nationality", "Nationality"), Field("issuedBy", "Issuing country"), Field("issued", "Issue date", .date, "2019-03-15")], expiryLabel: "Expiry date", everyTrip: true),
        Spec(type: "Visa", label: "Visa", numberLabel: "Visa number", fields: [Field("country", "Country"), Field("entry", "Entry type", .text, "Single, double or multiple"), Field("from", "Valid from", .date, "2026-12-01"), Field("stay", "Permitted stay (days)", .days)], expiryLabel: "Valid to", everyTrip: true),
        Spec(type: "Ticket", label: "Flight ticket", numberLabel: "Booking reference (PNR)", fields: [Field("airline", "Airline"), Field("flight", "Flight number", .text, "AI 302"), Field("terminal", "Terminal"), Field("depDate", "Departure date", .date, "2026-12-10"), Field("depTime", "Departure time", .time, "14:35"), Field("arrDate", "Arrival date", .date, "2026-12-10"), Field("arrTime", "Arrival time", .time, "18:20")], expiryLabel: nil, everyTrip: false),
        Spec(type: "Hotel booking", label: "Hotel booking", numberLabel: "Confirmation number", fields: [Field("hotel", "Hotel"), Field("address", "Address"), Field("checkIn", "Check-in", .date, "2026-12-10"), Field("checkOut", "Check-out", .date, "2026-12-16")], expiryLabel: nil, everyTrip: false),
        Spec(type: "Insurance", label: "Insurance", numberLabel: "Policy number", fields: [Field("insurer", "Insurer"), Field("from", "Coverage from", .date, "2026-12-01"), Field("phone", "Emergency phone", .phone)], expiryLabel: "Coverage ends", everyTrip: true),
        Spec(type: "ID card", label: "ID card", numberLabel: "ID number", fields: [], expiryLabel: "Expiry date", everyTrip: true),
        Spec(type: "Loyalty card", label: "Loyalty card", numberLabel: "Membership number", fields: [Field("programme", "Programme")], expiryLabel: "Expiry date", everyTrip: true),
        Spec(type: "Other", label: "Other", numberLabel: "Reference (optional)", fields: [], expiryLabel: "Expiry date (optional)", everyTrip: false),
    ]

    public static let types: [String] = specs.map { $0.type }

    /// Older versions saved hotel scans as "Hotel"; any unknown name becomes "Other".
    public static func normalType(_ t: String?) -> String {
        guard let t = t else { return "Other" }
        if t == "Hotel" { return "Hotel booking" }
        return types.contains(t) ? t : "Other"
    }

    public static func spec(_ type: String) -> Spec { specs.first { $0.type == type } ?? specs[specs.count - 1] }
    public static func label(_ type: String) -> String { spec(type).label }
    public static func defaultEveryTrip(_ type: String) -> Bool { spec(type).everyTrip }

    // MARK: storage
    static let mark = "\u{2063}tm1"          // an invisible separator plus a version tag, never typed by a person

    public struct Parsed: Equatable { public let fields: [String: String]; public let notes: String }

    public static func encode(_ fields: [String: String], notes: String) -> String {
        var clean: [String: String] = [:]
        for (k, v) in fields where !v.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { clean[k] = v.trimmingCharacters(in: .whitespacesAndNewlines) }
        if clean.isEmpty { return notes }
        guard let d = try? JSONSerialization.data(withJSONObject: clean, options: [.sortedKeys]), let j = String(data: d, encoding: .utf8) else { return notes }
        return mark + j + "\n" + notes
    }

    public static func decode(_ stored: String) -> Parsed {
        guard stored.hasPrefix(mark) else { return Parsed(fields: [:], notes: stored) }
        let rest = String(stored.dropFirst(mark.count))
        let json: String, notes: String
        if let nl = rest.firstIndex(of: "\n") { json = String(rest[..<nl]); notes = String(rest[rest.index(after: nl)...]) } else { json = rest; notes = "" }
        guard let d = json.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] else { return Parsed(fields: [:], notes: notes) }
        var f: [String: String] = [:]
        for (k, v) in o { f[k] = (v as? String) ?? "\(v)" }
        return Parsed(fields: f, notes: notes)
    }

    public static func fieldsOf(_ d: DocumentItem) -> [String: String] { decode(d.notes).fields }
    public static func notesOf(_ d: DocumentItem) -> String { decode(d.notes).notes }

    // MARK: masking
    /// Shows only the last 4 characters. A number of 4 or fewer is hidden completely so nothing leaks.
    public static func mask(_ number: String) -> String {
        let n = number.trimmingCharacters(in: .whitespacesAndNewlines)
        if n.isEmpty { return "" }
        let u = Array(n.utf16)
        return u.count <= 4 ? "\u{2022}\u{2022}\u{2022}\u{2022}" : "\u{2022}\u{2022}\u{2022}\u{2022} " + String(decoding: u.suffix(4), as: UTF16.self)
    }

    public static let revealMs: Int64 = 8_000, clipboardMs: Int64 = 30_000

    // MARK: checks
    private static func full(_ s: String, _ p: String) -> Bool { s.range(of: "^(?:\(p))$", options: .regularExpression) != nil }

    public static func validate(type: String, title: String, fields: [String: String], expiryText: String) -> [String] {
        var out: [String] = []
        let sp = spec(type)
        if title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { out.append("Give the document a name.") }
        let ex = expiryText.trimmingCharacters(in: .whitespacesAndNewlines)
        if !ex.isEmpty && ExpiryLogic.parseDate(ex) == nil { out.append("\(sp.expiryLabel ?? "Date"): not understood. Use 2029-03-15 or 15/03/2029.") }
        for f in sp.fields {
            let v = (fields[f.key] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if v.isEmpty { continue }
            switch f.kind {
            case .date: if ExpiryLogic.parseDate(v) == nil { out.append("\(f.label): not understood. Use 2029-03-15 or 15/03/2029.") }
            case .time: if !full(v, "([01]?[0-9]|2[0-3]):[0-5][0-9]") { out.append("\(f.label): use 24-hour time like 14:35.") }
            case .days: if let n = Int(v), (1...3650).contains(n) {} else { out.append("\(f.label): use a whole number of days.") }
            case .phone: if !full(v, "\\+?[0-9 ()\\-]{5,20}") { out.append("\(f.label): use digits, spaces and + only.") }
            case .text: break
            }
        }
        func d(_ k: String) -> Int64? { fields[k].flatMap { ExpiryLogic.parseDate($0) } }
        let exp = ExpiryLogic.parseDate(ex)
        if type == "Passport", let i = d("issued"), let e = exp, i >= e { out.append("The issue date must be before the expiry date.") }
        if type == "Visa", let f = d("from"), let e = exp, f > e { out.append("Valid from must not be after valid to.") }
        if type == "Insurance", let f = d("from"), let e = exp, f > e { out.append("Coverage must start before it ends.") }
        if type == "Hotel booking", let a = d("checkIn"), let b = d("checkOut"), b < a { out.append("Check-out must not be before check-in.") }
        if type == "Ticket", let a = d("depDate"), let b = d("arrDate"), b < a { out.append("Arrival must not be before departure.") }
        return out
    }

    // MARK: passport against the trip
    public enum Level { case none, ok, check, expiresInTrip }
    public struct PassportCheck: Equatable { public let level: Level; public let text: String }
    /// The flag margin in months. This is NOT a legal rule: it only decides when the app says "check the destination's rule".
    public static let marginMonths = 6

    static func monthsBetween(_ a: Int64, _ b: Int64) -> Int {
        let x = ExpiryLogic.civil(fromEpochDay: a), y = ExpiryLogic.civil(fromEpochDay: b)
        var m = (y.year - x.year) * 12 + (y.month - x.month)
        if m > 0 && y.day < x.day { m -= 1 } else if m < 0 && y.day > x.day { m += 1 }
        return m
    }

    public static func passportVsTrip(expiryDay: Int64?, tripStart: Int64?, tripEnd: Int64?, margin: Int = marginMonths) -> PassportCheck {
        guard let exp = expiryDay else { return PassportCheck(level: .none, text: "No expiry date saved.") }
        let rule = "Many countries require 3-6 months of validity: check the destination's rule."
        guard let end = tripEnd else { return PassportCheck(level: .none, text: "Expires \(ExpiryLogic.format(exp)). \(rule)") }
        if exp <= end { return PassportCheck(level: .expiresInTrip, text: "Expires \(ExpiryLogic.format(exp)), before your trip ends on \(ExpiryLogic.format(end)). You cannot travel home on it.") }
        let gap = monthsBetween(end, exp)
        let within = ReadyGo.plusMonths(end, margin) > exp
        let rel = gap <= 0 ? "less than a month after your trip ends" : "about \(gap) month\(gap == 1 ? "" : "s") after your trip ends"
        return PassportCheck(level: within ? .check : .ok, text: "Expires \(ExpiryLogic.format(exp)), \(rel). \(rule)")
    }

    public static func passportTripAlert(_ d: DocumentItem, _ trip: Trip, today: Int64) -> String? {
        guard d.type == "Passport", d.deletedAt == nil, !trip.archived, let end = trip.endDay, end >= today else { return nil }
        let c = passportVsTrip(expiryDay: d.expiryDay, tripStart: trip.startDay, tripEnd: end)
        return c.level == .check || c.level == .expiresInTrip ? "\(d.title): \(c.text)" : nil
    }

    // MARK: search, filter
    public static func matches(_ d: DocumentItem, _ query: String) -> Bool {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return true }
        let p = decode(d.notes)
        let hay = [d.title, d.holder, d.type, label(d.type), p.notes] + Array(p.fields.values)
        if hay.contains(where: { $0.lowercased().contains(q) }) { return true }
        let digits = d.number.replacingOccurrences(of: " ", with: "").lowercased(), qq = q.replacingOccurrences(of: " ", with: "")
        return (2...4).contains(qq.utf16.count) && !digits.isEmpty && digits.hasSuffix(qq)
    }

    public static func search(_ docs: [DocumentItem], _ query: String) -> [DocumentItem] { docs.filter { matches($0, query) } }

    public static func travellerNames(_ docs: [DocumentItem], _ trip: Trip?) -> [String] {
        var seen = Set<String>(); var out: [String] = []
        for n in ((trip?.travellers ?? []) + docs.map { $0.holder }).map({ $0.trimmingCharacters(in: .whitespacesAndNewlines) }) where !n.isEmpty && seen.insert(n.lowercased()).inserted { out.append(n) }
        return out
    }

    public static func byTraveller(_ docs: [DocumentItem], _ name: String?) -> [DocumentItem] {
        guard let n = name else { return docs }
        return docs.filter { $0.holder.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(n) == .orderedSame }
    }

    public static func forTrip(_ trip: Trip?, _ docs: [DocumentItem], _ links: TripLinks) -> [DocumentItem] {
        guard let t = trip else { return docs.filter { $0.deletedAt == nil } }
        return TripMath.documentsFor(t, docs, links)
    }

    public static func isThisTripOnly(_ d: DocumentItem, _ links: TripLinks) -> Bool { links.tripOf(.doc, d.id) != nil }

    public static func whenText(_ d: DocumentItem) -> String {
        let f = fieldsOf(d)
        switch d.type {
        case "Ticket": return [f["depDate"], f["depTime"]].compactMap { $0 }.joined(separator: " ")
        case "Hotel booking": return f["checkIn"] != nil || f["checkOut"] != nil ? "\(f["checkIn"] ?? "?") to \(f["checkOut"] ?? "?")" : ""
        default: return ""
        }
    }
}

/// The wallet's lock timing (Android security/DocLock.kt, pure part). The wallet stays open for 2 minutes after an unlock; a fresh unlock also covers revealing
/// a number for 30 seconds.
public enum DocLockLogic {
    public static let walletMs: Int64 = 2 * 60_000, revealMs: Int64 = 30_000
    /// Must the traveller authenticate now? False when the switch is off, the phone cannot authenticate, or a recent unlock still counts.
    public static func needsAuth(switchOn: Bool, canAuth: Bool, unlockedAt: Int64, now: Int64, windowMs: Int64) -> Bool {
        switchOn && canAuth && (unlockedAt < 0 || now - unlockedAt > windowMs)
    }
}
