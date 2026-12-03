import Foundation

// Swift port of logic/compare/CompareModels.kt and CompareSearch.kt (Flights and hotels, Layer 1 data and the airport/city search).

public enum CompareKind: String { case flights = "FLIGHTS", hotels = "HOTELS" }

public struct Airport: Equatable {
    public let iata, name, city, country, cc: String
    public let rank: Int
    public let aliases: String
    public init(iata: String, name: String, city: String, country: String, cc: String, rank: Int, aliases: String = "") {
        self.iata = iata; self.name = name; self.city = city; self.country = country; self.cc = cc; self.rank = rank; self.aliases = aliases
    }
    public var isIndia: Bool { cc == "IN" }
    /// "Mumbai (BOM)"
    public var label: String { city.contains("(") ? "\(city), \(iata)" : "\(city) (\(iata))" }
}

public struct City: Equatable {
    public let name, area, country, cc, aliases: String
    public let popK: Int
    public init(name: String, area: String, country: String, cc: String, aliases: String = "", popK: Int = 0) {
        self.name = name; self.area = area; self.country = country; self.cc = cc; self.aliases = aliases; self.popK = popK
    }
    public var isIndia: Bool { cc == "IN" }
    /// "Goa, India": the text sent to a hotel site.
    public var full: String { country.isEmpty ? name : "\(name), \(country)" }
    /// "Kerala, India" or just the country: the grey line under the name in the picker.
    public var whereText: String { [area, country].filter { !$0.trimmed.isEmpty && $0.caseInsensitiveCompare(name) != .orderedSame }.joined(separator: ", ") }
}

public struct PlaceLink: Equatable { public let id, hotelText, iata: String }

public final class CompareData {
    public let airports: [Airport], cities: [City], places: [String: PlaceLink]
    private let byIata: [String: Airport]
    public init(airports: [Airport], cities: [City], places: [String: PlaceLink]) {
        self.airports = airports; self.cities = cities; self.places = places
        var m: [String: Airport] = [:]; for a in airports where m[a.iata] == nil { m[a.iata] = a }; byIata = m
    }
    public func airport(_ iata: String) -> Airport? { byIata[iata.trimmed.uppercased()] }
    public func place(_ id: String) -> PlaceLink? { places[id] }

    public static func fromJson(airports: String, cities: String, places: String) -> CompareData? {
        func obj(_ s: String) -> [String: Any]? { (try? JSONSerialization.jsonObject(with: Data(s.utf8))) as? [String: Any] }
        func str(_ r: [Any], _ i: Int) -> String { (r.at(i) as? String) ?? "" }
        func int(_ r: [Any], _ i: Int) -> Int { (r.at(i) as? NSNumber)?.intValue ?? 0 }
        guard let a = obj(airports)?["a"] as? [[Any]], let c = obj(cities)?["c"] as? [[Any]], let p = obj(places)?["p"] as? [String: [Any]] else { return nil }
        let ap = a.map { Airport(iata: str($0, 0), name: str($0, 1), city: str($0, 2), country: str($0, 3), cc: str($0, 4), rank: int($0, 5), aliases: str($0, 6)) }
        let ci = c.map { City(name: str($0, 0), area: str($0, 1), country: str($0, 2), cc: str($0, 3), aliases: str($0, 4), popK: int($0, 5)) }
        let pl = p.reduce(into: [String: PlaceLink]()) { $0[$1.key] = PlaceLink(id: $1.key, hotelText: str($1.value, 0), iata: str($1.value, 1)) }
        return CompareData(airports: ap, cities: ci, places: pl)
    }
}

/// What the traveller wants to search. Flights use from/to (IATA codes), depart/ret (nil = one way) and adults. Hotels use destination, destinationFull,
/// checkIn, checkOut and adults (guests). Dates are whole days since 1970-01-01. This is the one query every layer reads.
public struct CompareQuery: Equatable {
    public var kind: CompareKind
    public var from = "", to = "", fromCc = "", toCc = ""
    public var depart: Int64? = nil, ret: Int64? = nil
    public var adults = 1
    public var destination = "", destinationFull = ""
    public var checkIn: Int64? = nil, checkOut: Int64? = nil
    public init(_ kind: CompareKind, from: String = "", to: String = "", fromCc: String = "", toCc: String = "", depart: Int64? = nil, ret: Int64? = nil, adults: Int = 1,
                destination: String = "", destinationFull: String = "", checkIn: Int64? = nil, checkOut: Int64? = nil) {
        self.kind = kind; self.from = from; self.to = to; self.fromCc = fromCc; self.toCc = toCc; self.depart = depart; self.ret = ret; self.adults = adults
        self.destination = destination; self.destinationFull = destinationFull; self.checkIn = checkIn; self.checkOut = checkOut
    }

    private static let months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]
    public static func shortDate(_ d: Int64) -> String { let c = CDate.ymd(d); return "\(c.day) \(months[c.month - 1])" }

    /// "BOM to DEL, 12 Jan" or "Goa, 12 Jan - 16 Jan".
    public func summary() -> String {
        switch kind {
        case .flights: return (from.trimmed.isEmpty ? "?" : from) + " to " + (to.trimmed.isEmpty ? "?" : to) + (depart.map { ", " + Self.shortDate($0) } ?? "") + (ret.map { " - " + Self.shortDate($0) } ?? "")
        case .hotels: return (destination.trimmed.isEmpty ? "?" : destination) + (checkIn.map { ", " + Self.shortDate($0) } ?? "") + (checkOut.map { " - " + Self.shortDate($0) } ?? "")
        }
    }

    public func toJson() -> [String: Any] {
        var o: [String: Any] = ["k": kind.rawValue, "from": from, "to": to, "fcc": fromCc, "tcc": toCc, "ad": adults, "dest": destination, "destf": destinationFull]
        if let d = depart { o["dep"] = CDate.iso(d) }; if let d = ret { o["ret"] = CDate.iso(d) }
        if let d = checkIn { o["in"] = CDate.iso(d) }; if let d = checkOut { o["out"] = CDate.iso(d) }
        return o
    }
    public static func fromJson(_ o: [String: Any]) -> CompareQuery? {
        guard let k = (o["k"] as? String).flatMap({ CompareKind(rawValue: $0) }) else { return nil }
        func s(_ key: String) -> String { (o[key] as? String) ?? "" }
        func d(_ key: String) -> Int64? { let t = s(key); return t.isEmpty ? nil : CDate.parse(t) }
        let ad = (o["ad"] as? NSNumber)?.intValue ?? 1
        return CompareQuery(k, from: s("from"), to: s("to"), fromCc: s("fcc"), toCc: s("tcc"), depart: d("dep"), ret: d("ret"), adults: min(max(ad, 1), 9),
                            destination: s("dest"), destinationFull: s("destf"), checkIn: d("in"), checkOut: d("out"))
    }
    public static func listToJson(_ l: [CompareQuery]) -> String {
        guard let d = try? JSONSerialization.data(withJSONObject: l.map { $0.toJson() }, options: [.sortedKeys]) else { return "[]" }
        return String(decoding: d, as: UTF8.self)
    }
    public static func listFromJson(_ s: String?) -> [CompareQuery] {
        guard let s, let a = (try? JSONSerialization.jsonObject(with: Data(s.utf8))) as? [[String: Any]] else { return [] }
        return a.compactMap { fromJson($0) }
    }
}

/// Airport and city search for the pickers. Works offline on the bundled lists. Accents are ignored ("Zurich" finds "Zurich"), other names work
/// ("Bombay" finds Mumbai). Indian places and bigger airports come first.
public enum CompareSearch {
    private static let spaces = CRx(#"\s+"#)
    private static let splitRx = CRx(#"[\s,()/.\-]+"#)
    private static let rankBoost = [0, 2, 5, 9, 18]

    /// Lower case, accents removed, extra letters folded (o with a stroke, d with a bar, dotless i, sharp s), spaces collapsed.
    public static func fold(_ s: String) -> String {
        var n = String(String.UnicodeScalarView(s.decomposedStringWithCanonicalMapping.unicodeScalars.filter { $0.properties.generalCategory != .nonspacingMark })).lowercased()
        for (a, b) in [("ø", "o"), ("ð", "d"), ("ı", "i"), ("ß", "ss"), ("æ", "ae"), ("œ", "oe"), ("ł", "l"), ("đ", "d")] { n = n.replacingOccurrences(of: a, with: b) }
        return spaces.replace(n.trimmed, with: " ")
    }
    static func words(_ folded: String) -> [String] { splitRx.split(folded).filter { !$0.isEmpty } }
    private static func hasWord(_ w: [String], _ f: (String) -> Bool) -> Bool { w.contains(where: f) }

    private static func score(_ q: String, _ code: String?, _ primary: String, _ aliases: String, _ secondary: String, _ extra: String) -> Int {
        let p = fold(primary), al = fold(aliases), sec = fold(secondary)
        let pBase = p.substringBefore(" (").trimmed
        let alw = words(al)
        if let code, code.lowercased() == q { return 85 }
        if pBase == q || p == q { return 84 }
        if p.hasPrefix(q) { return 80 }
        if !al.isEmpty && alw.contains(q) { return 79 }
        if !al.isEmpty && alw.contains(where: { $0.hasPrefix(q) }) { return 76 }
        if sec.hasPrefix(q) { return 70 }
        if words(p).contains(where: { $0.hasPrefix(q) }) { return 55 }
        if words(sec).contains(where: { $0.hasPrefix(q) }) || words(fold(extra)).contains(where: { $0.hasPrefix(q) }) { return 40 }
        if p.contains(q) || sec.contains(q) { return 20 }
        return 0
    }

    /// Up to `limit` airports for what was typed. Needs at least 2 letters.
    public static func airports(_ text: String, _ all: [Airport], limit: Int = 8) -> [Airport] {
        let q = fold(text)
        if q.count < 2 { return [] }
        var hits: [(Airport, Int)] = []
        for a in all { let s = score(q, a.iata, a.city, a.aliases, a.name, a.country); if s != 0 { hits.append((a, s + (a.isIndia ? 15 : 0) + rankBoost[min(max(a.rank, 0), 4)])) } }
        hits.sort { $0.1 != $1.1 ? $0.1 > $1.1 : $0.0.iata.utf16.lexicographicallyPrecedes($1.0.iata.utf16) }
        return hits.prefix(limit).map { $0.0 }
    }

    private static func popBoost(_ k: Int) -> Int { k >= 5000 ? 12 : k >= 1000 ? 9 : k >= 300 ? 6 : k >= 100 ? 3 : 0 }

    public static func cities(_ text: String, _ all: [City], limit: Int = 8) -> [City] {
        let q = fold(text)
        if q.count < 2 { return [] }
        var hits: [(City, Int)] = []
        for c in all { let s = score(q, nil, c.name, c.aliases, c.area, c.country); if s != 0 { hits.append((c, s + (c.isIndia ? 15 : 0) + popBoost(c.popK))) } }
        hits.sort { $0.1 != $1.1 ? $0.1 > $1.1 : $0.0.name.utf16.lexicographicallyPrecedes($1.0.name.utf16) }
        return hits.prefix(limit).map { $0.0 }
    }

    /// The best airport for a city name ("Goa", "Delhi", "Bombay"), preferring `cc` when given; nil when none matches at all.
    public static func airportForCity(_ name: String, _ all: [Airport], cc: String = "") -> Airport? {
        let q = fold(name)
        if q.count < 2 { return nil }
        var best: (Airport, Int)? = nil
        for a in all {
            let s = score(q, a.iata, a.city, a.aliases, a.name, a.country)
            if s < 70 { continue }
            let v = s + (!cc.isEmpty && a.cc.caseInsensitiveCompare(cc) == .orderedSame ? 30 : 0) + rankBoost[min(max(a.rank, 0), 4)]
            if best == nil || v > best!.1 { best = (a, v) }       // first of equals wins, like maxByOrNull
        }
        return best?.0
    }

    private static let iataWord = CRx(#"\b[A-Z]{3}\b"#)

    /// The airports named in a free text such as "Flight BOM-DEL" or "Mumbai to Delhi", in the order they appear.
    public static func airportsInText(_ text: String, _ all: [Airport]) -> [Airport] {
        var found: [(Int, Airport)] = []
        var byCode: [String: Airport] = [:]; for a in all where byCode[a.iata] == nil { byCode[a.iata] = a }
        for m in iataWord.findAll(text) { if let a = byCode[m.groups[0]] { found.append((m.start, a)) } }
        let folded = fold(text)
        var seen = Set(found.map { $0.1.iata })
        var cityNames: [(Airport, String)] = []
        for a in all where a.rank >= 2 {
            var names = [fold(a.city).substringBefore(" (").trimmed]
            names += words(fold(a.aliases)).filter { $0.count >= 5 }
            for n in names where n.count >= 4 { cityNames.append((a, n)) }
        }
        cityNames = cityNames.enumerated().sorted { $0.element.1.count != $1.element.1.count ? $0.element.1.count > $1.element.1.count : $0.offset < $1.offset }.map { $0.element }
        for (a, c) in cityNames {
            if seen.contains(a.iata) { continue }
            guard let m = CRx("(^|[^a-z])" + NSRegularExpression.escapedPattern(for: c) + "($|[^a-z])").findAll(folded).first else { continue }
            let i = m.start
            if found.contains(where: { $0.1.city.substringBefore(" (") == a.city.substringBefore(" (") }) { continue }
            found.append((i, a)); seen.insert(a.iata)
        }
        return found.enumerated().sorted { $0.element.0 != $1.element.0 ? $0.element.0 < $1.element.0 : $0.offset < $1.offset }.map { $0.element.1 }
    }
}
