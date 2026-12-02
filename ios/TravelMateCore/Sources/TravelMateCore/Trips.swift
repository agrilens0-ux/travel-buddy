import Foundation

// Swift port of logic/Trips.kt (the Trip core) and data/TripStore.kt (storage). See docs/TRIP-MODEL.md.
// Days are whole day numbers (days since 1970-01-01, ExpiryLogic.epochDay) so no time zone can shift a date.
// The JSON is the same as Android's (dates as "yyyy-MM-dd"), so a backup moves between Android and iPhone.

public enum TripPurpose: String, CaseIterable {
    case leisure = "LEISURE", business = "BUSINESS", family = "FAMILY"
    public var label: String { switch self { case .leisure: return "Leisure"; case .business: return "Business"; case .family: return "Family" } }
    public static func of(_ s: String?) -> TripPurpose { allCases.first { $0.rawValue.caseInsensitiveCompare(s ?? "") == .orderedSame || $0.label.caseInsensitiveCompare(s ?? "") == .orderedSame } ?? .leisure }
}

public enum TripSource: String { case manual = "MANUAL", imported = "IMPORTED", planner = "PLANNER"
    public static func of(_ s: String?) -> TripSource { [TripSource.manual, .imported, .planner].first { $0.rawValue.caseInsensitiveCompare(s ?? "") == .orderedSame } ?? .manual }
}

public enum TripSection: Int, Comparable { case active = 0, upcoming, past, archived
    public static func < (a: TripSection, b: TripSection) -> Bool { a.rawValue < b.rawValue }
    public var label: String { switch self { case .active: return "Active"; case .upcoming: return "Upcoming"; case .past: return "Past"; case .archived: return "Archived" } }
}

public struct Trip: Equatable, Identifiable {
    public var id: String
    public var name: String
    public var country: String = ""
    public var cities: [String] = []
    public var startDay: Int64? = nil
    public var endDay: Int64? = nil
    public var plannedDays: Int = 0
    public var travellers: [String] = []
    public var adults: Int = 1
    public var children: Int = 0
    public var purpose: TripPurpose = .leisure
    public var hotelPinId: Int64? = nil
    public var archived: Bool = false
    public var createdAt: Int64 = 0
    public var updatedAt: Int64 = 0
    public var source: TripSource = .manual
    public var notes: String = ""
    public var ledger: String = ""
    public var fileId: String? = nil
    public var tz: String = ""
    public var ownedEvents: [Int64] = []

    public init(id: String, name: String, country: String = "", cities: [String] = [], startDay: Int64? = nil, endDay: Int64? = nil, plannedDays: Int = 0, travellers: [String] = [],
                adults: Int = 1, children: Int = 0, purpose: TripPurpose = .leisure, hotelPinId: Int64? = nil, archived: Bool = false, createdAt: Int64 = 0, updatedAt: Int64 = 0,
                source: TripSource = .manual, notes: String = "", ledger: String = "", fileId: String? = nil, tz: String = "", ownedEvents: [Int64] = []) {
        self.id = id; self.name = name; self.country = country; self.cities = cities; self.startDay = startDay; self.endDay = endDay; self.plannedDays = plannedDays; self.travellers = travellers
        self.adults = adults; self.children = children; self.purpose = purpose; self.hotelPinId = hotelPinId; self.archived = archived; self.createdAt = createdAt; self.updatedAt = updatedAt
        self.source = source; self.notes = notes; self.ledger = ledger; self.fileId = fileId; self.tz = tz; self.ownedEvents = ownedEvents
    }

    public var hasDates: Bool { if let s = startDay, let e = endDay { return e >= s }; return false }
    public var dayCount: Int { hasDates ? Int(endDay! - startDay!) + 1 : max(plannedDays, 0) }
    public var zone: TimeZone { tz.trimmingCharacters(in: .whitespaces).isEmpty ? .current : (TimeZone(identifier: tz) ?? .current) }
    public var travellerCount: Int { travellers.isEmpty ? max(adults + children, 1) : max(travellers.count, adults + children) }
}

public struct TripDay: Equatable { public let number: Int; public let date: Int64?
    public init(number: Int, date: Int64?) { self.number = number; self.date = date } }

public struct ReadyCheck: Equatable {
    public var key: String, title: String, ok: Bool, group: String, detail: String
    public init(key: String, title: String, ok: Bool, group: String = "General", detail: String = "") { self.key = key; self.title = title; self.ok = ok; self.group = group; self.detail = detail }
}
public struct ReadySummary: Equatable {
    public let done: Int, total: Int
    public init(done: Int, total: Int) { self.done = done; self.total = total }
    public var percent: Int { total == 0 ? 0 : done * 100 / total }
}
public struct ReadinessContext {
    public var trip: Trip, today: Int64, input: ReadinessInput?
    public init(trip: Trip, today: Int64, input: ReadinessInput?) { self.trip = trip; self.today = today; self.input = input }
}

/// The pluggable list of checks behind "Trip readiness %". The default check wraps the existing eight (`Readiness.evaluate`).
public enum TripReadiness {
    public typealias Check = (ReadinessContext) -> [ReadyCheck]
    private final class State: @unchecked Sendable { let lock = NSLock(); var extra: [Check] = []; var useLegacy = true }
    private static let state = State()
    private static var lock: NSLock { state.lock }
    private static var extra: [Check] { get { state.extra } set { state.extra = newValue } }
    /// When true (the start value) the existing eight checks are part of the list.
    public static var useLegacy: Bool { get { state.useLegacy } set { state.useLegacy = newValue } }

    public static func register(_ c: @escaping Check) { lock.lock(); extra.append(c); lock.unlock() }
    public static func clearRegistered() { lock.lock(); extra = []; state.useLegacy = true; lock.unlock() }

    static func legacy(_ c: ReadinessContext) -> [ReadyCheck] {
        guard let i = c.input else { return [] }
        return Readiness.evaluate(i).map { ReadyCheck(key: "legacy:" + $0.title, title: $0.title, ok: $0.ok, group: "General", detail: $0.detail) }
    }

    public static func run(_ ctx: ReadinessContext) -> [ReadyCheck] {
        lock.lock(); let list = extra; let leg = useLegacy; lock.unlock()
        var seen = Set<String>(); var out: [ReadyCheck] = []
        for c in (leg ? [legacy as Check] : []) + list { for r in c(ctx) where seen.insert(r.key).inserted { out.append(r) } }
        return out
    }
    public static func summary(_ checks: [ReadyCheck]) -> ReadySummary { ReadySummary(done: checks.filter { $0.ok }.count, total: checks.count) }
}

public enum LinkKind: String { case event, doc, pack, note, place
    public var key: String { rawValue } }

/// (kind, id) to trip id. A value type: every change returns a new set.
public struct TripLinks: Equatable {
    private var map: [String: String]
    public init(_ map: [String: String] = [:]) { self.map = map }
    private func k(_ kind: LinkKind, _ id: Int64) -> String { "\(kind.key):\(id)" }
    public func tripOf(_ kind: LinkKind, _ id: Int64) -> String? { map[k(kind, id)] }
    public func with(_ kind: LinkKind, _ id: Int64, _ tripId: String) -> TripLinks { var m = map; m[k(kind, id)] = tripId; return TripLinks(m) }
    public func without(_ kind: LinkKind, _ id: Int64) -> TripLinks { var m = map; m.removeValue(forKey: k(kind, id)); return TripLinks(m) }
    public func withoutTrip(_ tripId: String) -> TripLinks { TripLinks(map.filter { $0.value != tripId }) }
    public func idsOf(_ kind: LinkKind, _ tripId: String) -> Set<Int64> {
        Set(map.filter { $0.value == tripId && $0.key.hasPrefix(kind.key + ":") }.compactMap { Int64($0.key.dropFirst(kind.key.count + 1)) })
    }
    public var size: Int { map.count }
    public func toJson() -> String {
        let d = try? JSONSerialization.data(withJSONObject: map, options: [.sortedKeys]); return d.flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
    }
    public static func fromJson(_ s: String?) -> TripLinks {
        guard let s = s, let d = s.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] else { return TripLinks() }
        var m: [String: String] = [:]
        for (k, v) in o { if let t = v as? String, !t.isEmpty { m[k] = t } }
        return TripLinks(m)
    }
}

public struct NextActivity: Equatable { public let event: PlanEvent; public let daysAway: Int64; public let whenText: String }

public enum TripMath {
    // MARK: JSON
    public static func toJson(_ t: Trip) -> [String: Any] {
        var o: [String: Any] = [:]
        o["id"] = t.id; o["name"] = t.name; o["country"] = t.country; o["cities"] = t.cities
        if let s = t.startDay { o["start"] = ExpiryLogic.format(s) } else { o["start"] = NSNull() }
        if let e = t.endDay { o["end"] = ExpiryLogic.format(e) } else { o["end"] = NSNull() }
        o["days"] = t.plannedDays; o["travellers"] = t.travellers; o["adults"] = t.adults; o["children"] = t.children; o["purpose"] = t.purpose.rawValue
        if let h = t.hotelPinId { o["hotel"] = h } else { o["hotel"] = NSNull() }
        o["archived"] = t.archived; o["created"] = t.createdAt; o["updated"] = t.updatedAt; o["source"] = t.source.rawValue; o["notes"] = t.notes; o["ledger"] = t.ledger
        if let f = t.fileId { o["file"] = f } else { o["file"] = NSNull() }
        o["tz"] = t.tz; o["owned"] = t.ownedEvents
        return o
    }

    public static func fromJson(_ o: [String: Any]) -> Trip? {
        guard let id = o["id"] as? String else { return nil }
        func strs(_ k: String) -> [String] { (o[k] as? [Any])?.compactMap { ($0 as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty } ?? [] }
        func day(_ k: String) -> Int64? { (o[k] as? String).flatMap { ExpiryLogic.parseDate($0) } }
        func int(_ k: String, _ d: Int) -> Int { (o[k] as? NSNumber)?.intValue ?? d }
        func i64(_ k: String) -> Int64 { (o[k] as? NSNumber)?.int64Value ?? 0 }
        let name = (o["name"] as? String).flatMap { $0.trimmingCharacters(in: .whitespaces).isEmpty ? nil : $0 } ?? "My trip"
        let file = (o["file"] as? String).flatMap { $0.isEmpty ? nil : $0 }
        return Trip(id: id, name: name, country: o["country"] as? String ?? "", cities: strs("cities"), startDay: day("start"), endDay: day("end"), plannedDays: int("days", 0), travellers: strs("travellers"),
                    adults: min(max(int("adults", 1), 0), 99), children: min(max(int("children", 0), 0), 99), purpose: TripPurpose.of(o["purpose"] as? String),
                    hotelPinId: (o["hotel"] as? NSNumber)?.int64Value, archived: (o["archived"] as? NSNumber)?.boolValue ?? false, createdAt: i64("created"), updatedAt: i64("updated"),
                    source: TripSource.of(o["source"] as? String), notes: o["notes"] as? String ?? "", ledger: o["ledger"] as? String ?? "", fileId: file, tz: o["tz"] as? String ?? "",
                    ownedEvents: (o["owned"] as? [Any])?.compactMap { ($0 as? NSNumber)?.int64Value } ?? [])
    }

    public static func listToJson(_ l: [Trip]) -> String {
        let d = try? JSONSerialization.data(withJSONObject: l.map { toJson($0) }); return d.flatMap { String(data: $0, encoding: .utf8) } ?? "[]"
    }
    public static func listFromJson(_ s: String?) -> [Trip] {
        guard let s = s, let d = s.data(using: .utf8), let a = (try? JSONSerialization.jsonObject(with: d)) as? [Any] else { return [] }
        return a.compactMap { ($0 as? [String: Any]).flatMap { fromJson($0) } }
    }

    // MARK: time
    public static func dayList(_ t: Trip) -> [TripDay] {
        guard t.dayCount > 0 else { return [] }
        return (1...t.dayCount).map { TripDay(number: $0, date: t.hasDates ? t.startDay! + Int64($0 - 1) : nil) }
    }

    public static func currentDay(_ t: Trip, today: Int64) -> Int? {
        guard t.hasDates, today >= t.startDay!, today <= t.endDay! else { return nil }
        return Int(today - t.startDay!) + 1
    }

    public static func section(_ t: Trip, today: Int64) -> TripSection {
        if t.archived { return .archived }
        if !t.hasDates { return .upcoming }
        if today > t.endDay! { return .past }
        if today < t.startDay! { return .upcoming }
        return .active
    }

    public static func statusText(_ t: Trip, today: Int64) -> String {
        guard t.hasDates else { return "No dates yet" }
        let d = t.startDay! - today
        if d > 1 { return "Starts in \(d) days" }
        if d == 1 { return "Starts tomorrow" }
        if today > t.endDay! { return "Ended" }
        return "Day \(currentDay(t, today: today) ?? 1) of \(t.dayCount)"
    }

    public static func sorted(_ trips: [Trip], today: Int64) -> [Trip] {
        func key(_ t: Trip) -> Int64 {
            switch section(t, today: today) { case .past, .archived: return -(t.startDay ?? 0); default: return t.startDay ?? Int64.max }
        }
        return trips.enumerated().sorted { a, b in
            let sa = section(a.element, today: today), sb = section(b.element, today: today)
            if sa != sb { return sa < sb }
            let ka = key(a.element), kb = key(b.element)
            if ka != kb { return ka < kb }
            if a.element.createdAt != b.element.createdAt { return a.element.createdAt > b.element.createdAt }
            return a.offset < b.offset
        }.map { $0.element }
    }

    public static func defaultActive(_ trips: [Trip], today: Int64) -> Trip? {
        sorted(trips.filter { !$0.archived }, today: today).first { let s = section($0, today: today); return s == .active || s == .upcoming }
    }

    public static func effectiveActive(_ trips: [Trip], activeId: String?, today: Int64) -> Trip? {
        trips.first { $0.id == activeId && !$0.archived } ?? defaultActive(trips, today: today)
    }

    // MARK: what belongs to a trip
    public static func startOfDay(_ day: Int64, _ zone: TimeZone) -> Int64 {
        let c = ExpiryLogic.civil(fromEpochDay: day)
        var cal = Calendar(identifier: .gregorian); cal.timeZone = zone
        let d = cal.date(from: DateComponents(timeZone: zone, year: c.year, month: c.month, day: c.day, hour: 0, minute: 0, second: 0)) ?? Date(timeIntervalSince1970: Double(day) * 86400)
        return Int64((d.timeIntervalSince1970 * 1000).rounded())
    }

    /// The calendar day (day number) a moment falls on in a zone.
    public static func dayOf(_ millis: Int64, zone: TimeZone) -> Int64 {
        var cal = Calendar(identifier: .gregorian); cal.timeZone = zone
        let c = cal.dateComponents([.year, .month, .day], from: Date(timeIntervalSince1970: Double(millis) / 1000))
        return ExpiryLogic.epochDay(year: c.year ?? 1970, month: c.month ?? 1, day: c.day ?? 1) ?? 0
    }

    public static func eventsFor(_ t: Trip, _ events: [PlanEvent], _ links: TripLinks) -> [PlanEvent] {
        let range: Range<Int64>? = t.hasDates ? startOfDay(t.startDay!, t.zone)..<max(startOfDay(t.endDay! + 1, t.zone), startOfDay(t.startDay!, t.zone)) : nil
        return events.filter { e in
            let owner = links.tripOf(.event, e.id)
            return owner == t.id || (owner == nil && range != nil && range!.contains(e.timeMillis))
        }.sorted { $0.timeMillis < $1.timeMillis }
    }

    public static func eventsOnDay(_ events: [PlanEvent], day: Int64, zone: TimeZone) -> [PlanEvent] {
        events.filter { dayOf($0.timeMillis, zone: zone) == day }.sorted { $0.timeMillis < $1.timeMillis }
    }

    public static func documentsFor(_ t: Trip, _ docs: [DocumentItem], _ links: TripLinks) -> [DocumentItem] {
        docs.filter { d in
            guard d.deletedAt == nil else { return false }
            let o = links.tripOf(.doc, d.id); return o == nil || o == t.id
        }
    }

    public static func packingFor(_ t: Trip, _ items: [PackingItem], _ links: TripLinks, activeId: String?) -> [PackingItem] {
        items.filter { i in
            guard i.kind == Packing.pack else { return false }
            let o = links.tripOf(.pack, i.id); return o == t.id || (o == nil && t.id == activeId)
        }
    }

    public static func packingProgress(_ items: [PackingItem]) -> (done: Int, total: Int) { Packing.progress(items) }

    public static func nextActivity(_ events: [PlanEvent], nowMillis: Int64, zone: TimeZone) -> NextActivity? {
        guard let e = events.filter({ $0.timeMillis >= nowMillis - 30 * 60_000 }).min(by: { $0.timeMillis < $1.timeMillis }) else { return nil }
        let days = dayOf(e.timeMillis, zone: zone) - dayOf(nowMillis, zone: zone)
        return NextActivity(event: e, daysAway: days, whenText: HomePlan.countdown((e.timeMillis - nowMillis) / 60_000, daysAway: days))
    }

    // MARK: the expense heading
    public static func ledgerName(_ t: Trip, otherTripLedgers: [String]) -> String {
        let base = Ledgers.clean(t.name) ?? "Trip"
        var taken = Set(otherTripLedgers.map { $0.lowercased() }); taken.insert(Ledgers.defaultName.lowercased()); taken.insert(Ledgers.business.lowercased())
        if !taken.contains(base.lowercased()) { return base }
        var n = 2
        while true {
            let suffix = " \(n)"
            let units = Array(base.utf16); let room = max(Ledgers.maxLen - suffix.count, 0)
            let cut = units.count > room ? String(decoding: units.prefix(room), as: UTF16.self) : base
            let c = cut.trimmingCharacters(in: .whitespaces) + suffix
            if !taken.contains(c.lowercased()) { return c }
            n += 1
        }
    }

    // MARK: making trips
    public static func duplicate(_ t: Trip, newId: String, now: Int64, shiftDays: Int64 = 0) -> Trip {
        var c = t
        c.id = newId; c.name = String((t.name + " (copy)").prefix(80)); c.archived = false; c.createdAt = now; c.updatedAt = now; c.source = .manual; c.fileId = nil
        c.ledger = ""; c.ownedEvents = []; c.startDay = t.startDay.map { $0 + shiftDays }; c.endDay = t.endDay.map { $0 + shiftDays }
        return c
    }

    public static func fromShared(_ s: SharedTrip, pinId: Int64?, ownedEvents: [Int64], existing: Trip?, newId: String, now: Int64) -> Trip {
        var t = existing ?? Trip(id: newId, name: s.title, createdAt: now)
        t.name = s.title; t.startDay = s.startDay; t.endDay = s.endDay; t.travellers = s.travellers; t.adults = max(s.travellers.count, 1)
        t.hotelPinId = pinId; t.notes = s.notes; t.source = .imported; t.fileId = s.id; t.tz = s.tz; t.updatedAt = now; t.ownedEvents = []
        return t
    }

    public static func fromPlanner(name: String, country: String, cities: [String], start: Int64?, end: Int64?, days: Int, adults: Int, children: Int, travellerNames: [String], purpose: String, newId: String, now: Int64) -> Trip {
        let n = String(name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80))
        return Trip(id: newId, name: n.isEmpty ? "My trip" : n, country: country.lowercased(), cities: cities.map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty },
                    startDay: start, endDay: start == nil ? nil : end, plannedDays: days, travellers: travellerNames, adults: adults, children: children,
                    purpose: TripPurpose.of(purpose), createdAt: now, updatedAt: now, source: .planner)
    }

    public static func problem(name: String, start: Int64?, end: Int64?) -> String? {
        if name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return "Give the trip a name." }
        if (start == nil) != (end == nil) { return "Set both the first and the last day, or neither." }
        if let s = start, let e = end {
            if e < s { return "The last day is before the first day." }
            if e - s > 365 { return "A trip can be at most a year long." }
        }
        return nil
    }

    public static func namesFromText(_ text: String) -> [String] {
        var seen = Set<String>(); var out: [String] = []
        for p in text.split(whereSeparator: { $0 == "," || $0 == "\n" }) {
            let n = p.trimmingCharacters(in: .whitespacesAndNewlines)
            if !n.isEmpty && seen.insert(n.lowercased()).inserted { out.append(n) }
        }
        return Array(out.prefix(20))
    }

    static let monthNames = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"]

    public static func rangeText(_ t: Trip) -> String {
        guard t.hasDates else { return t.dayCount > 0 ? "\(t.dayCount) days, dates not set" : "Dates not set" }
        let s = ExpiryLogic.civil(fromEpochDay: t.startDay!), e = ExpiryLogic.civil(fromEpochDay: t.endDay!)
        func mon(_ m: Int) -> String { String(monthNames[m - 1].prefix(3)) }
        if t.startDay == t.endDay { return "\(s.day) \(monthNames[s.month - 1]) \(s.year)" }
        if s.year == e.year && s.month == e.month { return "\(s.day) - \(e.day) \(monthNames[s.month - 1]) \(s.year)" }
        if s.year == e.year { return "\(s.day) \(mon(s.month)) - \(e.day) \(mon(e.month)) \(s.year)" }
        return "\(s.day) \(mon(s.month)) \(s.year) - \(e.day) \(mon(e.month)) \(e.year)"
    }

    public static func citiesLine(_ t: Trip) -> String { t.cities.joined(separator: ", ") }
}

// MARK: storage

/// Where the store keeps its three texts. The app uses a settings file; tests use `MemoryKeyValue`.
public protocol KeyValue: AnyObject {
    func get(_ key: String) -> String?
    func put(_ key: String, _ value: String?)
}

public final class MemoryKeyValue: KeyValue {
    private var m: [String: String] = [:]
    public init() {}
    public func get(_ key: String) -> String? { m[key] }
    public func put(_ key: String, _ value: String?) { if let v = value { m[key] = v } else { m.removeValue(forKey: key) } }
}

/// Texts kept in the app's private folder as one JSON file per settings file (like Android's `tm_trips`, `tm_plan`, `tm_tready`).
/// Backup reads and writes the whole file through `all()` / `replaceAll(_:)`.
public final class FileKeyValue: KeyValue {
    private let url: URL
    private var cache: [String: String]
    private let lock = NSLock()
    public init(url: URL) {
        self.url = url
        if let d = try? Data(contentsOf: url), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: String] { cache = o } else { cache = [:] }
    }
    public func get(_ key: String) -> String? { lock.lock(); defer { lock.unlock() }; return cache[key] }
    public func put(_ key: String, _ value: String?) {
        lock.lock(); defer { lock.unlock() }
        if let v = value { cache[key] = v } else { cache.removeValue(forKey: key) }
        write()
    }
    public func all() -> [String: String] { lock.lock(); defer { lock.unlock() }; return cache }
    public func replaceAll(_ m: [String: String]) { lock.lock(); defer { lock.unlock() }; cache = m; write() }
    public func erase() { lock.lock(); defer { lock.unlock() }; cache = [:]; try? FileManager.default.removeItem(at: url) }
    private func write() {
        try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        if let d = try? JSONSerialization.data(withJSONObject: cache, options: [.sortedKeys]) {
            #if os(iOS)
            try? d.write(to: url, options: [.atomic, .completeFileProtection])
            #else
            try? d.write(to: url, options: [.atomic])
            #endif
        }
    }
}

/// All trips, the active trip id and the links from existing data to trips.
public final class TripStore {
    public static let prefs = "tm_trips"
    public static let kTrips = "trips", kActive = "active", kLinks = "links"
    private let kv: KeyValue
    public init(_ kv: KeyValue) { self.kv = kv }

    public func list() -> [Trip] { TripMath.listFromJson(kv.get(Self.kTrips)) }
    public func get(_ id: String) -> Trip? { list().first { $0.id == id } }

    public func put(_ t: Trip) {
        let l = list()
        kv.put(Self.kTrips, TripMath.listToJson(l.contains { $0.id == t.id } ? l.map { $0.id == t.id ? t : $0 } : l + [t]))
    }

    /// Removes the trip, every link to it, and the "active" mark. It does NOT touch Plan items, documents or expenses (see `TripActions`).
    public func delete(_ id: String) {
        kv.put(Self.kTrips, TripMath.listToJson(list().filter { $0.id != id }))
        kv.put(Self.kLinks, links().withoutTrip(id).toJson())
        if activeId == id { kv.put(Self.kActive, nil) }
    }

    public var activeId: String? {
        get { kv.get(Self.kActive).flatMap { $0.isEmpty ? nil : $0 } }
        set { kv.put(Self.kActive, newValue) }
    }

    public func active(today: Int64) -> Trip? { TripMath.effectiveActive(list(), activeId: activeId, today: today) }
    public func links() -> TripLinks { TripLinks.fromJson(kv.get(Self.kLinks)) }
    public func link(_ kind: LinkKind, _ id: Int64, _ tripId: String) { kv.put(Self.kLinks, links().with(kind, id, tripId).toJson()) }
    public func unlink(_ kind: LinkKind, _ id: Int64) { kv.put(Self.kLinks, links().without(kind, id).toJson()) }
    public func newId() -> String { "t" + String(UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased().prefix(12)) }
}
