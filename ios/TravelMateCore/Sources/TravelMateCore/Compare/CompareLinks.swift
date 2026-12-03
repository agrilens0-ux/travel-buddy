import Foundation

// Swift port of logic/compare/CompareLinks.kt and ComparePrefill.kt.

public struct CompareSite: Equatable {
    public let name, group: String
    public let prefilled: Bool
    public let url: String
    public let urlRet: String?
    public let note: String?
    public let backup: Bool
}

/// A link ready to open. `note` is the small grey line under the name. Shows no price and makes no claim about prices.
public struct CompareLink: Equatable {
    public let name, group: String
    public let prefilled: Bool
    public let url, note: String
    public let backup: Bool
    /// Which list on the page it belongs to: "Travel sites", "Airlines" or "Hotel chains".
    public var section: String { group == "airline" ? "Airlines" : group == "chain" ? "Hotel chains" : "Travel sites" }
}

public struct CompareProblem: Equatable { public let field, message: String }

public enum CompareLinks {
    public static let flightPlaceholders: Set<String> = [
        "FROM", "TO", "FROM_L", "TO_L", "FROM_CC", "TO_CC", "INTL", "INTL_YN", "DEP", "DEP_DDMMYYYY", "DEP_YYMMDD", "DEP_DDMM", "DEP_DMY", "DEP_DMY_DASH",
        "DEP_YYYYMMDD", "DEP_MDY", "ADULTS", "RET", "RET_YYMMDD", "RET_DDMM", "RET_DMY", "RET_DMY_DASH", "RET_YYYYMMDD", "RET_MDY", "RET_DDMMYYYY",
    ]
    public static let hotelPlaceholders: Set<String> = ["DEST", "DEST_SHORT", "DEST_KAYAK", "DEST_SLUG", "IN", "OUT", "IN_LONG", "OUT_LONG", "NIGHTS", "ADULTS"]
    public static let maxNights = 30
    public static let maxAdults = 9
    private static let months = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"]
    private static let unreserved = Set("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.!~*'()".utf8)

    /// Like JavaScript's encodeURIComponent: a space becomes %20 (never a plus).
    public static func enc(_ s: String) -> String {
        var out = ""
        for b in s.utf8 { if unreserved.contains(b) { out.unicodeScalars.append(Unicode.Scalar(b)) } else { out += String(format: "%%%02X", b) } }
        return out
    }
    private static func pad(_ n: Int) -> String { n < 10 ? "0\(n)" : "\(n)" }
    private static func yyyy(_ y: Int) -> String { String(format: "%04d", y) }

    public static func nights(_ q: CompareQuery) -> Int { if let i = q.checkIn, let o = q.checkOut { return max(Int(o - i), 1) }; return 1 }

    public static func flightVars(_ q: CompareQuery) -> [String: String] {
        guard let dd = q.depart else { return [:] }
        let d = CDate.ymd(dd)
        let fromCc = (q.fromCc.isEmpty ? "IN" : q.fromCc).uppercased(), toCc = (q.toCc.isEmpty ? "IN" : q.toCc).uppercased()
        let intl = fromCc != toCc
        var v: [String: String] = [
            "FROM": q.from, "TO": q.to, "FROM_L": q.from.lowercased(), "TO_L": q.to.lowercased(), "FROM_CC": fromCc, "TO_CC": toCc,
            "INTL": intl ? "true" : "false", "INTL_YN": intl ? "y" : "n",
            "DEP": CDate.iso(dd), "DEP_DDMMYYYY": pad(d.day) + pad(d.month) + yyyy(d.year), "DEP_YYMMDD": pad(d.year % 100) + pad(d.month) + pad(d.day),
            "DEP_DDMM": pad(d.day) + pad(d.month), "DEP_DMY": "\(pad(d.day))/\(pad(d.month))/\(yyyy(d.year))",
            "DEP_DMY_DASH": "\(pad(d.day))-\(pad(d.month))-\(yyyy(d.year))", "DEP_YYYYMMDD": yyyy(d.year) + pad(d.month) + pad(d.day),
            "DEP_MDY": "\(pad(d.month))/\(pad(d.day))/\(yyyy(d.year))", "ADULTS": String(q.adults),
        ]
        if let rr = q.ret {
            let r = CDate.ymd(rr)
            v["RET"] = CDate.iso(rr); v["RET_YYMMDD"] = pad(r.year % 100) + pad(r.month) + pad(r.day); v["RET_DDMM"] = pad(r.day) + pad(r.month)
            v["RET_DMY"] = "\(pad(r.day))/\(pad(r.month))/\(yyyy(r.year))"; v["RET_DMY_DASH"] = "\(pad(r.day))-\(pad(r.month))-\(yyyy(r.year))"
            v["RET_YYYYMMDD"] = yyyy(r.year) + pad(r.month) + pad(r.day); v["RET_MDY"] = "\(pad(r.month))/\(pad(r.day))/\(yyyy(r.year))"
            v["RET_DDMMYYYY"] = pad(r.day) + pad(r.month) + yyyy(r.year)
        }
        return v
    }

    public static func longDate(_ day: Int64) -> String { let d = CDate.ymd(day); return "\(d.day) \(months[d.month - 1]) \(d.year)" }
    private static let slugRx = CRx(#"[^a-z0-9]+"#)
    private static let commaRx = CRx(#",\s*"#)
    public static func slug(_ s: String) -> String { slugRx.replace(CompareSearch.fold(s), with: "-").trimmingCharacters(in: CharacterSet(charactersIn: "-")) }

    public static func hotelVars(_ q: CompareQuery) -> [String: String] {
        guard let inD = q.checkIn, let outD = q.checkOut else { return [:] }
        let short = q.destination.trimmed
        let fullT = q.destinationFull.trimmed
        let full = fullT.isEmpty ? short : fullT
        return [
            "DEST": enc(full), "DEST_SHORT": enc(short), "DEST_KAYAK": enc(commaRx.replace(full, with: ",")).replacingOccurrences(of: "%2C", with: ","),
            "DEST_SLUG": slug(short), "IN": CDate.iso(inD), "OUT": CDate.iso(outD), "IN_LONG": enc(longDate(inD)), "OUT_LONG": enc(longDate(outD)),
            "NIGHTS": String(nights(q)), "ADULTS": String(q.adults),
        ]
    }

    private static let placeholder = CRx(#"\{([A-Z_]+)\}"#)
    public static func fill(_ template: String, _ vars: [String: String]) -> String { placeholder.replace(template) { vars[$0[1]] ?? "" } }
    public static func placeholdersOf(_ template: String) -> Set<String> { Set(placeholder.findAll(template).map { $0.groups[1] }) }

    /// Parses assets/compare/sites.json into the two lists (sites, then backup sites; flights then hotels).
    public static func parseSites(_ json: String) -> [CompareKind: [CompareSite]] {
        guard let o = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any] else { return [:] }
        func list(_ key: String, _ backup: Bool) -> [CompareSite] {
            ((o[key] as? [[String: Any]]) ?? []).compactMap { s in
                guard let name = s["name"] as? String, let url = s["url"] as? String else { return nil }
                let ur = (s["urlRet"] as? String).flatMap { $0.trimmed.isEmpty ? nil : $0 }
                let note = (s["note"] as? String).flatMap { $0.trimmed.isEmpty ? nil : $0 }
                return CompareSite(name: name, group: (s["group"] as? String) ?? "agency", prefilled: (s["prefilled"] as? Bool) ?? false, url: url, urlRet: ur, note: note, backup: backup)
            }
        }
        return [.flights: list("flights", false) + list("flightsBackup", true), .hotels: list("hotels", false) + list("hotelsBackup", true)]
    }

    /// The links for a valid search, in the order of the file. An invalid query gives an empty list instead of half-filled links.
    public static func buildLinks(_ kind: CompareKind, _ query: CompareQuery, _ sites: [CompareSite], today: Int64? = nil) -> [CompareLink] {
        if query.kind != kind || !validate(query, today: today).isEmpty { return [] }
        let vars = kind == .flights ? flightVars(query) : hotelVars(query)
        return sites.map { s in
            let withReturn = kind == .flights && query.ret != nil && s.urlRet != nil
            let tpl = withReturn ? s.urlRet! : s.url
            let outboundOnly = kind == .flights && query.ret != nil && s.prefilled && s.urlRet == nil
            let note: String
            if outboundOnly { note = "opens the outbound flight; add the return on the site" }
            else if s.prefilled { note = "opens the search for you" }
            else if let n = s.note { note = n }
            else if kind == .flights { note = "opens the home page: type your trip" }
            else { note = "opens the home page: type your stay" }
            return CompareLink(name: s.name, group: s.group, prefilled: s.prefilled, url: fill(tpl, vars), note: note, backup: s.backup)
        }
    }

    /// True when `url` is a plain https address with no leftover placeholder and no raw space. Used before opening anything.
    public static func isSafeUrl(_ url: String) -> Bool {
        if url.contains(" ") || url.contains("{") || url.contains("}") { return false }
        guard let u = URL(string: url) else { return false }
        return u.scheme == "https" && !(u.host ?? "").isEmpty
    }

    private static let iata = CRx(#"[A-Z]{3}"#)

    /// Checks the form: airport codes, dates not in the past, return not before departure, 1 to 9 adults, a hotel stay of 1 to 30 nights.
    public static func validate(_ q: CompareQuery, today: Int64? = nil) -> [CompareProblem] {
        var out: [CompareProblem] = []
        func add(_ f: String, _ m: String) { out.append(CompareProblem(field: f, message: m)) }
        if !(1...maxAdults).contains(q.adults) { add("adults", "Choose 1 to \(maxAdults) \(q.kind == .flights ? "adults" : "guests").") }
        if q.kind == .flights {
            if !iata.matches(q.from) { add("from", "Choose where you fly from.") }
            if !iata.matches(q.to) { add("to", "Choose where you fly to.") }
            if iata.matches(q.from) && q.from == q.to { add("to", "From and To are the same airport.") }
            if let d = q.depart { if let t = today, d < t { add("depart", "The departure date has passed.") } } else { add("depart", "Choose a departure date.") }
            if let r = q.ret {
                if let d = q.depart, r < d { add("ret", "The return is before the departure.") }
                else if let t = today, r < t { add("ret", "The return date has passed.") }
            }
        } else {
            if q.destination.trimmed.isEmpty { add("destination", "Choose where you stay.") }
            if let i = q.checkIn { if let t = today, i < t { add("checkIn", "The check-in date has passed.") } } else { add("checkIn", "Choose a check-in date.") }
            if q.checkOut == nil { add("checkOut", "Choose a check-out date.") }
            if let i = q.checkIn, let o = q.checkOut {
                let n = o - i
                if n < 1 { add("checkOut", "Check-out must be after check-in.") }
                else if n > Int64(maxNights) { add("checkOut", "Stays of up to \(maxNights) nights can be searched.") }
            }
        }
        return out
    }
}

/// A Flight-type Plan item, reduced to what the prefill needs.
public struct FlightHint: Equatable {
    public let title: String, place: String?, date: Int64
    public init(title: String, place: String?, date: Int64) { self.title = title; self.place = place; self.date = date }
}

/// Where the form's starting values come from. The traveller can change every box afterwards.
public enum ComparePrefill {
    public static let historyMax = 5
    private static func future(_ d: Int64?, _ today: Int64) -> Int64? { d.flatMap { $0 >= today ? $0 : nil } }

    public static func flights(trip: Trip?, flights: [FlightHint], last: CompareQuery?, data: CompareData, today: Int64) -> CompareQuery {
        var q = CompareQuery(.flights, adults: min(max(trip?.adults ?? 1, 1), CompareLinks.maxAdults))
        if let l = last, l.kind == .flights, !l.from.trimmed.isEmpty { q.from = l.from; q.fromCc = l.fromCc }
        if let t = trip {
            let cc = t.country.uppercased()
            if let dest = t.cities.lazy.compactMap({ CompareSearch.airportForCity($0, data.airports, cc: cc) }).first { q.to = dest.iata; q.toCc = dest.cc }
            let start = future(t.startDay, today), end = future(t.endDay, today)
            if let s = start { q.depart = s; q.ret = end.flatMap { $0 > s ? $0 : nil } }
            else if t.startDay != nil && end != nil { q.depart = today }
        }
        if let next = flights.filter({ $0.date >= today }).min(by: { $0.date < $1.date }) {
            let found = CompareSearch.airportsInText(next.title + " | " + (next.place ?? ""), data.airports)
            q.depart = next.date
            if found.count >= 2 { q.from = found[0].iata; q.fromCc = found[0].cc; q.to = found[1].iata; q.toCc = found[1].cc }
            else if found.count == 1 {
                let a = found[0]
                if !q.from.isEmpty && q.from != a.iata { q.to = a.iata; q.toCc = a.cc }
                else if !q.to.isEmpty && q.to != a.iata { q.from = a.iata; q.fromCc = a.cc }
                else if q.to.isEmpty { q.to = a.iata; q.toCc = a.cc }
            }
            if let r = q.ret, r <= next.date { q.ret = nil }
        }
        return q
    }

    public static func hotels(trip: Trip?, last: CompareQuery?, data: CompareData, today: Int64) -> CompareQuery {
        var q = CompareQuery(.hotels, adults: min(max(trip?.adults ?? last?.adults ?? 2, 1), CompareLinks.maxAdults))
        if let t = trip {
            let cc = t.country.uppercased()
            if let name = t.cities.first(where: { !$0.trimmed.isEmpty }) {
                let l = CompareSearch.cities(name, data.cities, limit: 5)
                let city = l.first(where: { $0.cc == cc && CompareSearch.fold($0.name) == CompareSearch.fold(name) }) ?? l.first(where: { $0.cc == cc })
                if let c = city { q.destination = c.name; q.destinationFull = c.full } else { q.destination = name.trimmed; q.destinationFull = name.trimmed }
            }
            let start = future(t.startDay, today), end = future(t.endDay, today)
            if let s = start { q.checkIn = s; q.checkOut = end.flatMap { $0 > s && $0 - s <= Int64(CompareLinks.maxNights) ? $0 : nil } }
            else if t.startDay != nil, let e = end, e > today { q.checkIn = today; q.checkOut = e - today <= Int64(CompareLinks.maxNights) ? e : nil }
        }
        return q
    }

    public static func flightsToPlace(_ placeId: String, data: CompareData, last: CompareQuery?) -> CompareQuery {
        var q = CompareQuery(.flights)
        if let l = last, l.kind == .flights, !l.from.isEmpty { q.from = l.from; q.fromCc = l.fromCc; q.adults = l.adults }
        if let i = data.place(placeId)?.iata, !i.isEmpty, let a = data.airport(i) { q.to = a.iata; q.toCc = a.cc }
        return q
    }

    public static func hotelsInPlace(_ placeId: String, fallbackName: String, data: CompareData, last: CompareQuery?) -> CompareQuery {
        let text = data.place(placeId)?.hotelText ?? fallbackName
        let city = CompareSearch.cities(text, data.cities, limit: 3).first { CompareSearch.fold($0.name) == CompareSearch.fold(text) }
        return CompareQuery(.hotels, adults: last.flatMap { $0.kind == .hotels ? $0.adults : nil } ?? 2, destination: text, destinationFull: city?.full ?? text)
    }

    public static func flightsToCity(_ cityName: String, cc: String, data: CompareData, last: CompareQuery?) -> CompareQuery {
        var q = CompareQuery(.flights)
        if let l = last, l.kind == .flights, !l.from.isEmpty { q.from = l.from; q.fromCc = l.fromCc; q.adults = l.adults }
        if let a = CompareSearch.airportForCity(cityName, data.airports, cc: cc) { q.to = a.iata; q.toCc = a.cc }
        return q
    }

    public static func addHistory(_ history: [CompareQuery], _ q: CompareQuery) -> [CompareQuery] { Array(([q] + history.filter { $0 != q }).prefix(historyMax)) }
}

/// The last 5 searches, newest first (Android CompareStore). Kept in a settings file; the decoy gets an empty in-memory copy.
public final class CompareHistory {
    public static let key = "recent"
    private let kv: KeyValue
    public init(_ kv: KeyValue) { self.kv = kv }
    public func recent() -> [CompareQuery] { Array(CompareQuery.listFromJson(kv.get(Self.key)).prefix(ComparePrefill.historyMax)) }
    public func add(_ q: CompareQuery) { kv.put(Self.key, CompareQuery.listToJson(ComparePrefill.addHistory(CompareQuery.listFromJson(kv.get(Self.key)), q))) }
    public func last(_ kind: CompareKind) -> CompareQuery? { recent().first { $0.kind == kind } }
    public func clear() { kv.put(Self.key, nil) }
}
