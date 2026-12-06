import Foundation

// Swift port of logic/FreeUp.kt: "Free up storage" after a trip. Only ever a suggestion; deleting needs a tap and a confirm.

/// A saved map area a trip's Get ready downloaded. `box` is [south, west, north, east].
public struct PackArea: Equatable, Codable {
    public var name: String; public var bytes: Int64; public var box: [Double]
    public init(name: String, bytes: Int64, box: [Double] = []) { self.name = name; self.bytes = bytes; self.box = box }
    enum CodingKeys: String, CodingKey { case name = "n", bytes = "b", box }
    public init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        name = try c.decode(String.self, forKey: .name); bytes = (try? c.decode(Int64.self, forKey: .bytes)) ?? 0; box = (try? c.decode([Double].self, forKey: .box)) ?? []
    }
}

/// What one trip's Get ready downloaded (only what it downloaded itself, never what was already on the phone). Same JSON as Android's `tm_packages`.
/// It lives in its own file, is erased by "Erase all data", and is not carried in the backup.
public struct TripPackage: Equatable, Codable {
    public var tripId: String, country: String
    public var langs: [String], speech: [String]
    public var areas: [PackArea]
    public var routeBytes: Int64
    public var anchorLat: Double?, anchorLon: Double?
    public var at: Int64
    public init(tripId: String, country: String, langs: [String] = [], speech: [String] = [], areas: [PackArea] = [], routeBytes: Int64 = 0, anchorLat: Double? = nil, anchorLon: Double? = nil, at: Int64 = 0) {
        self.tripId = tripId; self.country = country; self.langs = langs; self.speech = speech; self.areas = areas; self.routeBytes = routeBytes; self.anchorLat = anchorLat; self.anchorLon = anchorLon; self.at = at
    }
    enum CodingKeys: String, CodingKey { case tripId = "trip", country, langs, speech, areas, routeBytes = "route", anchorLat = "lat", anchorLon = "lon", at }
    public init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        tripId = try c.decode(String.self, forKey: .tripId); country = (try? c.decode(String.self, forKey: .country)) ?? ""
        langs = (try? c.decode([String].self, forKey: .langs)) ?? []; speech = (try? c.decode([String].self, forKey: .speech)) ?? []
        areas = (try? c.decode([PackArea].self, forKey: .areas)) ?? []; routeBytes = (try? c.decode(Int64.self, forKey: .routeBytes)) ?? 0
        anchorLat = try? c.decode(Double.self, forKey: .anchorLat); anchorLon = try? c.decode(Double.self, forKey: .anchorLon); at = (try? c.decode(Int64.self, forKey: .at)) ?? 0
    }
    public func encode(to e: Encoder) throws {
        var c = e.container(keyedBy: CodingKeys.self)
        try c.encode(tripId, forKey: .tripId); try c.encode(country, forKey: .country); try c.encode(langs, forKey: .langs); try c.encode(speech, forKey: .speech)
        try c.encode(areas, forKey: .areas); try c.encode(routeBytes, forKey: .routeBytes); try c.encode(anchorLat, forKey: .anchorLat); try c.encode(anchorLon, forKey: .anchorLon); try c.encode(at, forKey: .at)
    }

    public func merge(_ o: TripPackage) -> TripPackage {
        var m = self
        m.langs = FreeUp.distinct(langs + o.langs)
        m.speech = FreeUp.distinct(speech + o.speech)
        m.areas = areas.filter { a in !o.areas.contains { $0.name == a.name } } + o.areas
        m.routeBytes = o.routeBytes > 0 ? o.routeBytes : routeBytes
        m.anchorLat = o.anchorLat ?? anchorLat; m.anchorLon = o.anchorLon ?? anchorLon; m.at = max(at, o.at)
        return m
    }

    public static func listFromJson(_ s: String?) -> [TripPackage] {
        guard let d = (s ?? "[]").data(using: .utf8), let l = try? JSONDecoder().decode([TripPackage].self, from: d) else { return [] }
        return l
    }
    public static func listToJson(_ l: [TripPackage]) -> String {
        let e = JSONEncoder(); e.outputFormatting = [.sortedKeys]
        return (try? e.encode(l)).flatMap { String(data: $0, encoding: .utf8) } ?? "[]"
    }
}

public enum FreeUp {
    public static let laterDays: Int64 = 7
    static func distinct(_ l: [String]) -> [String] { var s = Set<String>(); return l.filter { s.insert($0).inserted } }

    public enum Kind: Equatable { case language, speech, map, route }
    public struct Item: Equatable { public let kind: Kind; public let key, title: String; public let bytes: Int64 }
    public struct Plan: Equatable {
        public let trip: Trip; public let countryName: String; public let items: [Item]; public let kept: [String]
        public var bytes: Int64 { items.reduce(0) { $0 + $1.bytes } }
        public var isEmpty: Bool { items.isEmpty }
    }

    /// The trip is over (end date passed or archived), or you are back home: the phone's mobile network says the home country and the trip abroad has started or has no dates.
    /// `today` is an epoch day.
    public static func tripFinished(_ t: Trip, today: Int64, homeCountry: String, networkSaysHome: Bool) -> Bool {
        if t.country.trimmingCharacters(in: .whitespaces).isEmpty { return false }
        if !homeCountry.isEmpty && t.country.caseInsensitiveCompare(homeCountry) == .orderedSame { return false }     // a trip at home: nothing foreign to free
        if t.archived { return true }
        if t.hasDates, let e = t.endDay, today > e { return true }
        let started = !t.hasDates || (t.startDay.map { today >= $0 } ?? true)
        return networkSaysHome && !homeCountry.isEmpty && started
    }

    /// A trip whose downloads must stay: not finished, not archived, and not at home.
    static func protects(_ t: Trip, today: Int64, homeCountry: String, networkSaysHome: Bool) -> Bool {
        !t.archived && !tripFinished(t, today: today, homeCountry: homeCountry, networkSaysHome: networkSaysHome)
    }

    static func inside(_ box: [Double], _ lat: Double, _ lon: Double) -> Bool { box.count == 4 && lat >= box[0] && lat <= box[2] && lon >= box[1] && lon <= box[3] }

    /// What may be deleted for `trip`. `packages` is every trip's record, `trips` every trip, `homeLanguages` the languages the traveller lives with.
    public static func plan(_ trip: Trip, packages: [TripPackage], trips: [Trip], today: Int64, homeCountry: String, networkSaysHome: Bool,
                            homeLanguages: Set<String> = ["en"], sizeOfLang: (String) -> Int64 = { _ in 0 }, sizeOfSpeech: (String) -> Int64 = { _ in 0 },
                            langOnPhone: (String) -> Bool = { _ in true }, speechOnPhone: (String) -> Bool = { _ in true }, areaOnPhone: (String) -> Bool = { _ in true }) -> Plan {
        let countryName = trip.country.trimmingCharacters(in: .whitespaces).isEmpty ? "this trip" : OfflineLogic.countryName(trip.country)
        guard let mine = packages.first(where: { $0.tripId == trip.id }) else { return Plan(trip: trip, countryName: countryName, items: [], kept: []) }
        let others = trips.filter { $0.id != trip.id && protects($0, today: today, homeCountry: homeCountry, networkSaysHome: networkSaysHome) }
        let otherPacks = packages.filter { p in others.contains { $0.id == p.tripId } }
        var kept: [String] = []
        let homeLangs = homeLanguages.union([LangData.base]).union(homeCountry.isEmpty ? [] : Set(LangData.suggest(homeCountry)))

        let keepLangs = homeLangs.union(others.flatMap { LangData.suggest($0.country) }).union(otherPacks.flatMap { $0.langs })
        let keepSpeech = homeLangs.union(others.flatMap { LangData.suggest($0.country) }).union(otherPacks.flatMap { $0.speech })
        var items: [Item] = []
        var seen = Set<String>()
        for code in mine.langs where seen.insert(code).inserted && langOnPhone(code) {
            if keepLangs.contains(code) { kept.append("\(LangData.name(code)) language pack (\(homeLangs.contains(code) ? "your own language" : "another trip uses it"))") }
            else { items.append(Item(kind: .language, key: code, title: "\(LangData.name(code)) language pack", bytes: sizeOfLang(code))) }
        }
        seen = []
        for code in mine.speech where seen.insert(code).inserted && speechOnPhone(code) {
            if keepSpeech.contains(code) { kept.append("\(LangData.name(code)) speech pack (still needed)") }
            else { items.append(Item(kind: .speech, key: code, title: "\(LangData.name(code)) speech pack", bytes: sizeOfSpeech(code))) }
        }
        for a in mine.areas where areaOnPhone(a.name) {
            let sharedByName = otherPacks.contains { p in p.areas.contains { $0.name == a.name } }
            // another upcoming trip whose hotel sits inside this saved box keeps it
            let coversOther = otherPacks.contains { p in if let la = p.anchorLat, let lo = p.anchorLon { return inside(a.box, la, lo) } else { return false } }
            let atHome = !homeCountry.isEmpty && trip.country.caseInsensitiveCompare(homeCountry) == .orderedSame
            if sharedByName || coversOther || atHome { kept.append("\(a.name) (another trip needs this map)") }
            else { items.append(Item(kind: .map, key: a.name, title: "Offline map: \(a.name)", bytes: a.bytes)) }
        }
        if mine.routeBytes > 0 { items.append(Item(kind: .route, key: "route", title: "Route data", bytes: mine.routeBytes)) }
        return Plan(trip: trip, countryName: countryName, items: items, kept: kept)
    }

    /// One plan per finished trip that still has something to delete, newest ended first.
    public static func plans(packages: [TripPackage], trips: [Trip], today: Int64, homeCountry: String, networkSaysHome: Bool,
                             homeLanguages: Set<String> = ["en"], sizeOfLang: (String) -> Int64 = { _ in 0 }, sizeOfSpeech: (String) -> Int64 = { _ in 0 },
                             langOnPhone: (String) -> Bool = { _ in true }, speechOnPhone: (String) -> Bool = { _ in true }, areaOnPhone: (String) -> Bool = { _ in true }) -> [Plan] {
        trips.filter { tripFinished($0, today: today, homeCountry: homeCountry, networkSaysHome: networkSaysHome) }
            .map { plan($0, packages: packages, trips: trips, today: today, homeCountry: homeCountry, networkSaysHome: networkSaysHome, homeLanguages: homeLanguages, sizeOfLang: sizeOfLang, sizeOfSpeech: sizeOfSpeech, langOnPhone: langOnPhone, speechOnPhone: speechOnPhone, areaOnPhone: areaOnPhone) }
            .filter { !$0.isEmpty }.sorted { ($0.trip.endDay ?? 0) > ($1.trip.endDay ?? 0) }
    }

    /// The state of the suggestion for one trip.
    public struct State: Equatable {
        public var laterUntilDay: Int64 = 0, dismissed = false, notified = false
        public init(laterUntilDay: Int64 = 0, dismissed: Bool = false, notified: Bool = false) { self.laterUntilDay = laterUntilDay; self.dismissed = dismissed; self.notified = notified }
    }
    /// Show the Home card now? Not when dismissed for good, or "Later" was pressed less than 7 days ago.
    public static func due(_ s: State, today: Int64) -> Bool { !s.dismissed && today >= s.laterUntilDay }
    public static func laterUntil(_ today: Int64) -> Int64 { today + laterDays }
    /// The generic notification is sent once per trip, only while the card is due.
    public static func shouldNotify(_ s: State, today: Int64) -> Bool { due(s, today: today) && !s.notified }

    public static func title(_ p: Plan) -> String { "Welcome home. Free up \(OfflineLogic.size(p.bytes))" }
    public static func question(_ p: Plan) -> String {
        var parts: [String] = []
        if p.items.contains(where: { $0.kind == .language || $0.kind == .speech }) { parts.append("language packs") }
        if p.items.contains(where: { $0.kind == .map }) { parts.append("offline maps") }
        if p.items.contains(where: { $0.kind == .route }) { parts.append("route data") }
        return "Delete the \(p.countryName) package (\(parts.joined(separator: ", ")))?"
    }
}
