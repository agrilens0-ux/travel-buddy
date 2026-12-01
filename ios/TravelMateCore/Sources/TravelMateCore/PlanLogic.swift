import Foundation

// Swift port of logic/PlanLogic.kt: the smart Plan (types, end time, custom reminders, time zones, repeat, status, leave-by, the side record `tm_plan`).
// The Plan item itself stays a PlanEvent; everything new lives in a PlanExtra keyed by the event id, the same JSON as Android (short keys).

public enum PlanType: String, CaseIterable {
    case flight, hotel, meeting, sight, food, transport, other
    public var key: String { rawValue }
    public var label: String {
        switch self { case .flight: return "Flight"; case .hotel: return "Hotel"; case .meeting: return "Meeting"; case .sight: return "Sightseeing"; case .food: return "Restaurant"; case .transport: return "Transport"; case .other: return "Other" }
    }
    public static func of(_ key: String?) -> PlanType? { allCases.first { $0.rawValue == key } }

    /// A type for an older item that has none, guessed from its title ("Dinner with Raj" is a restaurant). Other when unsure.
    public static func guess(_ title: String) -> PlanType {
        let t = title.lowercased()
        func has(_ words: [String]) -> Bool { words.contains { w in t.range(of: "\\b" + NSRegularExpression.escapedPattern(for: w) + "\\b", options: .regularExpression) != nil } }
        if has(["flight", "fly", "airport", "boarding"]) { return .flight }
        if has(["hotel", "check-in", "check in", "checkout", "check-out", "hostel", "resort"]) { return .hotel }
        if t.hasPrefix("meeting") || has(["meeting", "meet", "interview", "conference"]) { return .meeting }
        if has(["dinner", "lunch", "breakfast", "restaurant", "brunch", "cafe", "coffee"]) { return .food }
        if has(["taxi", "train", "bus", "ferry", "transfer", "pickup", "pick-up", "metro", "car"]) { return .transport }
        if has(["visit", "tour", "temple", "museum", "trip to", "day trip", "hike", "beach", "market", "palace"]) { return .sight }
        return .other
    }
}

public enum PlanStatus: String { case upcoming = "UPCOMING", completed = "COMPLETED", cancelled = "CANCELLED"
    public var label: String { switch self { case .upcoming: return "Upcoming"; case .completed: return "Completed"; case .cancelled: return "Cancelled" } }
}

public enum RepeatKind: String, CaseIterable { case none, daily, weekly
    public var key: String { rawValue }
    public var label: String { switch self { case .none: return "Does not repeat"; case .daily: return "Every day"; case .weekly: return "Every week" } }
    public var days: Int { switch self { case .none: return 0; case .daily: return 1; case .weekly: return 7 } }
}

public struct Repeat: Equatable {
    public var kind = RepeatKind.none, untilDay: Int64 = 0
    public init(kind: RepeatKind = .none, untilDay: Int64 = 0) { self.kind = kind; self.untilDay = untilDay }
    public var active: Bool { kind != .none }
}

public struct PlanFile: Equatable { public var uri: String, name: String
    public init(uri: String, name: String) { self.uri = uri; self.name = name } }

public struct PlanExtra: Equatable {
    public var type: PlanType? = nil
    public var endMillis: Int64 = 0
    public var leads: [Int]? = nil
    public var confirmation = ""
    public var docIds: [Int64] = []
    public var files: [PlanFile] = []
    public var status: PlanStatus? = nil
    public var repeatRule = Repeat()
    public var skipDays: Set<Int64> = []
    public var tz = ""
    public var leaveAlert = false
    public var leaveAtMillis: Int64 = 0
    public init() {}

    public var zone: TimeZone { tz.trimmingCharacters(in: .whitespaces).isEmpty ? .current : (TimeZone(identifier: tz) ?? .current) }
    public var effectiveLeads: [Int] { leads ?? [PlanLogic.defaultLead] }
    public func typeFor(_ e: PlanEvent) -> PlanType { type ?? PlanType.guess(e.title) }
    /// True when nothing differs from a plain old item (so it need not be stored).
    public var isPlain: Bool { self == PlanExtra() }
}

public struct PlanOcc: Equatable {
    public let event: PlanEvent, extra: PlanExtra; public let startMillis: Int64, endMillis: Int64; public let index: Int
    public var id: Int64 { event.id }
    public var key: String { "\(event.id)@\(startMillis)" }
    public var repeats: Bool { extra.repeatRule.active }
}

public enum PlanLogic {
    public static let defaultLead = 15, maxLeads = 5, maxOccurrences = 400
    public static let defaultLengthMin: Int64 = 60
    public static let durations = [30, 60, 90, 120, 180]
    public static let leadChoices = [0, 15, 30, 45, 60, 180, 1440, 2880]

    // MARK: times
    static func cal(_ zone: TimeZone) -> Calendar { var c = Calendar(identifier: .gregorian); c.timeZone = zone; return c }

    /// The moment a calendar day and a local time of day happen in a zone.
    static func moment(day: Int64, hour: Int, minute: Int, second: Int, subMillis: Int64, zone: TimeZone) -> Int64 {
        let c = ExpiryLogic.civil(fromEpochDay: day)
        let d = cal(zone).date(from: DateComponents(timeZone: zone, year: c.year, month: c.month, day: c.day, hour: hour, minute: minute, second: second)) ?? Date(timeIntervalSince1970: Double(day) * 86400)
        return Int64((d.timeIntervalSince1970 * 1000).rounded()) + subMillis
    }

    public static func lengthMillis(_ startMillis: Int64, _ x: PlanExtra) -> Int64 { x.endMillis > startMillis ? x.endMillis - startMillis : 0 }

    /// The starts of an item that fall in [from, to). A repeating one keeps its LOCAL time of day in the item's own zone and gives at most 400 starts.
    public static func starts(_ firstMillis: Int64, _ x: PlanExtra, from: Int64, to: Int64) -> [Int64] {
        let r = x.repeatRule
        if !r.active { return firstMillis >= from && firstMillis < to ? [firstMillis] : [] }
        let zone = x.zone
        let date0 = TripMath.dayOf(firstMillis, zone: zone)
        let t = cal(zone).dateComponents([.hour, .minute, .second], from: Date(timeIntervalSince1970: Double(firstMillis) / 1000))
        let sub = ((firstMillis % 1000) + 1000) % 1000
        let step = Int64(r.kind.days)
        let lastDay = max(r.untilDay, date0)
        let capDay = date0 + step * Int64(maxOccurrences - 1)
        let end = capDay < lastDay ? capDay : lastDay
        let fromDate = TripMath.dayOf(from, zone: zone)
        var k: Int64 = fromDate > date0 ? max(0, (fromDate - date0) / step - 1) : 0
        var out: [Int64] = []
        while true {
            let d = date0 + k * step
            if d > end { break }
            let ms = moment(day: d, hour: t.hour ?? 0, minute: t.minute ?? 0, second: t.second ?? 0, subMillis: sub, zone: zone)
            if ms >= to { break }
            if ms >= from && !x.skipDays.contains(d) { out.append(ms) }
            k += 1
        }
        return out
    }

    public static func isOccurrence(_ firstMillis: Int64, _ x: PlanExtra, occMillis: Int64) -> Bool {
        !starts(firstMillis, x, from: occMillis, to: occMillis + 1).isEmpty || occMillis == firstMillis
    }

    public static func expand(_ events: [PlanEvent], extraOf: (Int64) -> PlanExtra, from: Int64, to: Int64) -> [PlanOcc] {
        var out: [PlanOcc] = []
        for e in events {
            let x = extraOf(e.id); let len = lengthMillis(e.timeMillis, x)
            for (i, s) in starts(e.timeMillis, x, from: from, to: to).enumerated() { out.append(PlanOcc(event: e, extra: x, startMillis: s, endMillis: len > 0 ? s + len : 0, index: i)) }
        }
        return out.sorted { $0.startMillis != $1.startMillis ? $0.startMillis < $1.startMillis : $0.event.id < $1.event.id }
    }

    public static func nextStarts(_ firstMillis: Int64, _ x: PlanExtra, now: Int64, count: Int = 4) -> [Int64] {
        if !x.repeatRule.active { return firstMillis > now ? [firstMillis] : [] }
        return Array(starts(firstMillis, x, from: now, to: now + 800 * 86_400_000).prefix(count))
    }

    // MARK: status
    public static func statusOf(_ o: PlanOcc, now: Int64) -> PlanStatus {
        let x = o.extra
        if x.status == .cancelled { return .cancelled }
        if !o.repeats && x.status == .completed { return .completed }
        let end = o.endMillis > 0 ? o.endMillis : o.startMillis + defaultLengthMin * 60_000
        return end < now ? .completed : .upcoming
    }

    public static func isNow(_ o: PlanOcc, now: Int64) -> Bool { statusOf(o, now: now) == .upcoming && o.startMillis <= now }

    // MARK: reminders
    /// The moments reminders should fire for one start, one per lead, in time order. A lead already past is dropped, but when every lead is past and the item
    /// has not begun, the shortest one fires after `minDelayMillis`. Each is the START minus the lead in absolute milliseconds.
    public static func reminderTimes(_ start: Int64, leads: [Int], now: Int64, minDelayMillis: Int64 = 5_000) -> [(lead: Int, at: Int64)] {
        if start <= now { return [] }
        var seen = Set<Int>()
        let all = leads.filter { $0 >= 0 && seen.insert($0).inserted }.sorted(by: >).map { (lead: $0, at: start - Int64($0) * 60_000) }
        let future = all.filter { $0.at > now }
        if !future.isEmpty { return future.sorted { $0.at < $1.at } }
        guard let shortest = all.last else { return [] }
        return [(shortest.lead, now + minDelayMillis)]
    }

    public static func leadLabel(_ m: Int) -> String {
        if m <= 0 { return "At start" }
        if m % 1440 == 0 { return "\(m / 1440) day\(m / 1440 == 1 ? "" : "s") before" }
        if m % 60 == 0 { return "\(m / 60) hr\(m / 60 == 1 ? "" : "s") before" }
        if m > 60 { return "\(m / 60) h \(m % 60) min before" }
        return "\(m) min before"
    }

    public static func leadShort(_ m: Int) -> String {
        if m <= 0 { return "at start" }
        if m % 1440 == 0 { return "\(m / 1440) day\(m / 1440 == 1 ? "" : "s") before" }
        if m % 60 == 0 { return "\(m / 60) hr\(m / 60 == 1 ? "" : "s") before" }
        return "\(m) min before"
    }

    public static func leadsSummary(_ leads: [Int]) -> String { leads.isEmpty ? "No reminder" : leads.count == 1 ? leadShort(leads[0]) : "\(leads.count) reminders" }

    public static func customLead(amount: String, unit: String) -> Int? {
        guard let n = Int(amount.trimmingCharacters(in: .whitespaces)) else { return nil }
        let m = unit == "days" ? Int64(n) * 1440 : unit == "hours" ? Int64(n) * 60 : Int64(n)
        return m >= 1 && m <= 30 * 1440 ? Int(m) : nil
    }

    public static func toggleLead(_ leads: [Int], _ lead: Int) -> [Int] {
        if leads.contains(lead) { return leads.filter { $0 != lead } }
        if leads.count >= maxLeads { return leads }
        return (leads + [lead]).sorted(by: >)
    }

    public static func durationLabel(_ minutes: Int64) -> String {
        if minutes <= 0 { return "" }
        if minutes < 60 { return "\(minutes) min" }
        if minutes % 60 == 0 { return "\(minutes / 60) h" }
        return "\(minutes / 60) h \(minutes % 60) min"
    }

    // MARK: days and weeks
    public static func groupByDay(_ occs: [PlanOcc], zone: TimeZone) -> [(day: Int64, items: [PlanOcc])] {
        var by: [Int64: [PlanOcc]] = [:]
        for o in occs { by[TripMath.dayOf(o.startMillis, zone: zone), default: []].append(o) }
        return by.keys.sorted().map { ($0, by[$0]!) }
    }

    /// 0 = Monday ... 6 = Sunday.
    static func weekdayIndex(_ day: Int64) -> Int { Int(((day % 7) + 7 + 3) % 7) }      // 1970-01-01 was a Thursday (index 3)

    /// The seven days (Monday first) of the week that holds `day`.
    public static func weekDays(_ day: Int64) -> [Int64] {
        let start = day - Int64(weekdayIndex(day))
        return (0..<7).map { start + Int64($0) }
    }

    public static func chipDays(tripDays: [Int64], itemDays: [Int64], today: Int64, window: Int = 14) -> [Int64] {
        if !tripDays.isEmpty { return tripDays }
        return Array(Set((0..<window).map { today + Int64($0) } + itemDays)).sorted()
    }

    /// The start and end of one calendar day in a zone (DST days are 23 or 25 hours long).
    public static func dayBounds(_ day: Int64, zone: TimeZone) -> (Int64, Int64) { (TripMath.startOfDay(day, zone), TripMath.startOfDay(day + 1, zone)) }

    // MARK: time zone
    public static func destinationZone(tripTz: String, countryZones: [String], phone: TimeZone) -> TimeZone {
        if !tripTz.trimmingCharacters(in: .whitespaces).isEmpty, let z = TimeZone(identifier: tripTz) { return z }
        if countryZones.count == 1, let z = TimeZone(identifier: countryZones[0]) { return z }
        return phone
    }

    /// "UTC+7" or "UTC+5:30" for a zone at an instant.
    public static func offsetText(_ zone: TimeZone, at: Date) -> String {
        let s = zone.secondsFromGMT(for: at); let a = abs(s); let h = a / 3600, m = a % 3600 / 60
        return "UTC" + (s < 0 ? "-" : "+") + String(h) + (m != 0 ? ":" + String(format: "%02d", m) : "")
    }

    public static func sameClock(_ a: TimeZone, _ b: TimeZone, at: Date) -> Bool { a.secondsFromGMT(for: at) == b.secondsFromGMT(for: at) }

    // MARK: the side record on disk (settings tm_plan, key `extras`)
    public static func toJson(_ x: PlanExtra) -> [String: Any] {
        var o: [String: Any] = [:]
        if let t = x.type { o["ty"] = t.key }
        if x.endMillis > 0 { o["end"] = x.endMillis }
        if let l = x.leads { o["ld"] = l }
        if !x.confirmation.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { o["cf"] = x.confirmation }
        if !x.docIds.isEmpty { o["dc"] = x.docIds }
        if !x.files.isEmpty { o["fl"] = x.files.map { ["u": $0.uri, "n": $0.name] } }
        if let s = x.status { o["st"] = s.rawValue }
        if x.repeatRule.active { o["rp"] = ["k": x.repeatRule.kind.key, "u": x.repeatRule.untilDay] as [String: Any] }
        if !x.skipDays.isEmpty { o["sk"] = x.skipDays.sorted() }
        if !x.tz.trimmingCharacters(in: .whitespaces).isEmpty { o["tz"] = x.tz }
        if x.leaveAlert { o["la"] = true }
        if x.leaveAtMillis > 0 { o["lt"] = x.leaveAtMillis }
        return o
    }

    public static func fromJson(_ o: [String: Any]) -> PlanExtra {
        func longs(_ v: Any?) -> [Int64] { (v as? [Any])?.compactMap { ($0 as? NSNumber)?.int64Value } ?? [] }
        var x = PlanExtra()
        x.type = PlanType.of((o["ty"] as? String).flatMap { $0.isEmpty ? nil : $0 })
        x.endMillis = (o["end"] as? NSNumber)?.int64Value ?? 0
        if let a = o["ld"] as? [Any] {
            var seen = Set<Int>()
            x.leads = Array(a.map { ($0 as? NSNumber)?.intValue ?? 15 }.filter { $0 >= 0 && seen.insert($0).inserted }.prefix(maxLeads))
        }
        x.confirmation = o["cf"] as? String ?? ""
        x.docIds = longs(o["dc"])
        x.files = ((o["fl"] as? [Any]) ?? []).compactMap { f in
            guard let d = f as? [String: Any], let u = d["u"] as? String, !u.isEmpty else { return nil }
            return PlanFile(uri: u, name: d["n"] as? String ?? "File")
        }
        if let s = o["st"] as? String, let st = PlanStatus(rawValue: s), st != .upcoming { x.status = st }
        if let r = o["rp"] as? [String: Any] { x.repeatRule = Repeat(kind: RepeatKind(rawValue: (r["k"] as? String) ?? "") ?? .none, untilDay: (r["u"] as? NSNumber)?.int64Value ?? 0) }
        x.skipDays = Set(longs(o["sk"]))
        x.tz = o["tz"] as? String ?? ""
        x.leaveAlert = (o["la"] as? NSNumber)?.boolValue ?? false
        x.leaveAtMillis = (o["lt"] as? NSNumber)?.int64Value ?? 0
        return x
    }

    public static func mapToJson(_ m: [Int64: PlanExtra]) -> String {
        var o: [String: Any] = [:]
        for (id, x) in m where !x.isPlain { o[String(id)] = toJson(x) }
        let d = try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys]); return d.flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
    }

    public static func mapFromJson(_ s: String?) -> [Int64: PlanExtra] {
        guard let s = s, let d = s.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] else { return [:] }
        var out: [Int64: PlanExtra] = [:]
        for (k, v) in o { if let id = Int64(k), let j = v as? [String: Any] { out[id] = fromJson(j) } }
        return out
    }

    // MARK: checking the form
    public static func problem(title: String, startMillis: Int64?, endMillis: Int64?, repeatRule: Repeat, now: Int64, firstDay: Int64?) -> String? {
        if title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return "Say what the plan is." }
        guard let s = startMillis else { return "Use a time like 14:30 or 2:30 pm." }
        if let e = endMillis, e <= s { return "The end must be after the start." }
        if repeatRule.active, let f = firstDay {
            if repeatRule.untilDay < f { return "The repeat must end on or after the first day." }
            if repeatRule.untilDay - f > 366 { return "A repeat can run for at most one year." }
        }
        return nil
    }
}

extension Ics {
    /// The smart Plan as a calendar file: end times, location, one VALARM per reminder, the type as category, and a repeating item as one entry per day it falls on.
    /// Cancelled items are left out. Booking numbers and attachments are never written. Times are in UTC. Same text as Android's Ics.buildPlan.
    public static func buildPlan(_ occs: [PlanOcc], now: Int64, defaultMinutes: Int64 = 60) -> String {
        var s = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//TravelMate//Plan//EN\r\nCALSCALE:GREGORIAN\r\n"
        let list = occs.enumerated().filter { $0.element.extra.status != .cancelled }
            .sorted { a, b in a.element.startMillis != b.element.startMillis ? a.element.startMillis < b.element.startMillis : (a.element.id != b.element.id ? a.element.id < b.element.id : a.offset < b.offset) }.map { $0.element }
        for o in list {
            let e = o.event
            let end = o.endMillis > o.startMillis ? o.endMillis : o.startMillis + defaultMinutes * 60_000
            s += "BEGIN:VEVENT\r\n"
            s += "UID:travelmate-\(e.id)-\(o.startMillis)@travelmate.local\r\n"
            s += "DTSTAMP:\(stamp(now))\r\nDTSTART:\(stamp(o.startMillis))\r\nDTEND:\(stamp(end))\r\n"
            s += fold("SUMMARY:" + esc(e.title)) + "\r\n"
            if !e.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += fold("DESCRIPTION:" + esc(e.notes)) + "\r\n" }
            if let p = e.placeName, !p.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += fold("LOCATION:" + esc(p)) + "\r\n" }
            if let la = e.lat, let lo = e.lon { s += "GEO:" + JFormat.fixed(la, 6) + ";" + JFormat.fixed(lo, 6) + "\r\n" }
            s += "CATEGORIES:" + esc(o.extra.typeFor(e).label) + "\r\n"
            for m in o.extra.effectiveLeads { s += "BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:Reminder\r\nTRIGGER:-PT\(m)M\r\nEND:VALARM\r\n" }
            s += "END:VEVENT\r\n"
        }
        return s + "END:VCALENDAR\r\n"
    }
}

/// The store of extras: one text under `extras` in the settings file `tm_plan`, shared with the Android backup.
public final class PlanExtraStore {
    public static let key = "extras"
    private let kv: KeyValue
    public init(_ kv: KeyValue) { self.kv = kv }
    public func all() -> [Int64: PlanExtra] { PlanLogic.mapFromJson(kv.get(Self.key)) }
    public func get(_ id: Int64) -> PlanExtra { all()[id] ?? PlanExtra() }
    public func put(_ id: Int64, _ x: PlanExtra) {
        var m = all(); if x.isPlain { m.removeValue(forKey: id) } else { m[id] = x }
        kv.put(Self.key, PlanLogic.mapToJson(m))
    }
    public func remove(_ id: Int64) { var m = all(); if m.removeValue(forKey: id) != nil { kv.put(Self.key, PlanLogic.mapToJson(m)) } }
    /// Drops records whose event no longer exists.
    public func prune(_ live: Set<Int64>) { let m = all(); let keep = m.filter { live.contains($0.key) }; if keep.count != m.count { kv.put(Self.key, PlanLogic.mapToJson(keep)) } }
}
