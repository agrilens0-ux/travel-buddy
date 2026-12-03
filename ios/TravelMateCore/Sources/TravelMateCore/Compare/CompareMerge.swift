import Foundation

/// Swift port of compare/parsers/Guards.kt (priceCheck), Merge.kt and UnlockParsers.kt. The rules are identical on both sides and proven by the shared merge fixtures.

public struct PriceAgreement: Equatable { public let level, note: String }

/// Can the cheapest price be trusted? Looks only at what the sites said about ONE flight or stay. Advice, never a guarantee.
public func priceCheck(_ sites: [SiteEntry]) -> PriceAgreement {
    if sites.count < 2 { return PriceAgreement(level: "single", note: "only 1 site found this") }
    let low = sites[0].priceNum
    let close = sites.filter { Double($0.priceNum) <= Double(low) * 1.1 }.count
    if close >= 2 { return PriceAgreement(level: "agree", note: "\(close) sites within 10% of this price") }
    let gap = Int(((1 - Double(low) / Double(sites[1].priceNum)) * 100).rounded(.toNearestOrAwayFromZero))
    if Double(sites[1].priceNum) >= Double(low) * 1.25 { return PriceAgreement(level: "low", note: "\(gap)% below the next site (\(sites[1].site)): check it before booking") }
    return PriceAgreement(level: "spread", note: "sites differ by 10-25%")
}

public struct FlightMerged: Equatable {
    public let airline, depart, arrive, duration, stops, price: String
    public let priceNum: Int
    public let bookWith: String
    public let sites: [SiteEntry]
    public let selfTransfer: Bool
    public let airlineSite: (name: String, url: String)?
    public let check: PriceAgreement
    public static func == (a: FlightMerged, b: FlightMerged) -> Bool {
        a.airline == b.airline && a.depart == b.depart && a.priceNum == b.priceNum && a.bookWith == b.bookWith && a.sites == b.sites && a.stops == b.stops
    }
}

public struct HotelMerged: Equatable {
    public let key, name, rating, type: String
    public let stars: Int
    public let area, price: String
    public let priceNum: Int
    public let bookWith: String
    public let sites: [SiteEntry]
    public let check: PriceAgreement
    public let pricesDiffer: Bool
}

public enum Merge {
    /// Airline home pages (COMPARE airlineSites.js), keys are `CTxt.normAirline` names.
    public static let airlineSites: [String: (name: String, url: String)] = [
        "indigo": ("IndiGo", "https://www.goindigo.in/"), "airindia": ("Air India", "https://www.airindia.com/"),
        "airindiaexpress": ("Air India Express", "https://www.airindiaexpress.com/"), "spicejet": ("SpiceJet", "https://www.spicejet.com/"),
        "akasa": ("Akasa Air", "https://www.akasaair.com/"), "vietjet": ("VietJet", "https://www.vietjetair.com/"),
        "vietnam": ("Vietnam Airlines", "https://www.vietnamairlines.com/"), "thai": ("Thai Airways", "https://www.thaiairways.com/"),
        "malaysia": ("Malaysia Airlines", "https://www.malaysiaairlines.com/"), "cathaypacific": ("Cathay Pacific", "https://www.cathaypacific.com/"),
        "singapore": ("Singapore Airlines", "https://www.singaporeair.com/"), "emirates": ("Emirates", "https://www.emirates.com/"),
        "qatar": ("Qatar Airways", "https://www.qatarairways.com/"), "etihad": ("Etihad", "https://www.etihad.com/"),
        "turkish": ("Turkish Airlines", "https://www.turkishairlines.com/"), "britishairways": ("British Airways", "https://www.britishairways.com/"),
        "lufthansa": ("Lufthansa", "https://www.lufthansa.com/"), "airasia": ("AirAsia", "https://www.airasia.com/"),
        "scoot": ("Scoot", "https://www.flyscoot.com/"), "oman": ("Oman Air", "https://www.omanair.com/"), "srilankan": ("SriLankan", "https://www.srilankan.com/"),
    ]

    private static func bestPerAirline(_ rows: [FlightRow]) -> [(String, FlightRow)] {
        var order: [String] = []; var best: [String: FlightRow] = [:]
        for f in rows {
            let k = CTxt.normAirline(f.airline)
            if !k.isEmpty && (best[k] == nil || f.priceNum < best[k]!.priceNum) { if best[k] == nil { order.append(k) }; best[k] = f }
        }
        return order.map { ($0, best[$0]!) }
    }

    /// The cheapest flight of each airline, cheapest first, at most `limit`.
    public static func cheapestPerAirline(_ rows: [FlightRow], limit: Int = 8) -> [FlightRow] {
        Array(stableSorted(bestPerAirline(rows).map { $0.1 }) { $0.priceNum < $1.priceNum }.prefix(limit))
    }

    /// Kotlin `sortedBy` is stable; Swift's `sorted` is not guaranteed to be, so ties are broken by the original position.
    static func stableSorted<T>(_ a: [T], _ less: (T, T) -> Bool) -> [T] {
        a.enumerated().sorted { less($0.element, $1.element) ? true : (less($1.element, $0.element) ? false : $0.offset < $1.offset) }.map { $0.element }
    }

    private static let selfRx = CRx(#"\+|,|multiple"#, ci: true)

    private final class FRow {
        var airline, depart, arrive, duration, stops, price: String; var priceNum: Int; var bookWith: String; var sites: [SiteEntry]
        init(_ a: String, _ d: String, _ ar: String, _ du: String, _ st: String, _ p: String, _ pn: Int, _ b: String, _ s: [SiteEntry]) {
            airline = a; depart = d; arrive = ar; duration = du; stops = st; price = p; priceNum = pn; bookWith = b; sites = s
        }
    }

    /// `results` = what each source returned; `order` = source names in priority order. The FIRST one gives the base rows, the others add their cheapest
    /// flight per airline to the matching row (or a new row). If a later site is cheaper, the row's times, duration and stops are replaced by that site's.
    public static func mergeFlights(_ results: [String: [FlightRow]], order: [String]) -> [FlightMerged] {
        var rows: [FRow] = []
        for r in results[order.first ?? ""] ?? [] {
            rows.append(FRow(r.airline, r.depart, r.arrive, r.duration, r.stops, r.price, r.priceNum, r.bookWith.isEmpty ? r.site : r.bookWith, r.sites.isEmpty ? [SiteEntry(r.site, r.price, r.priceNum)] : r.sites))
        }
        for name in order.dropFirst() {
            guard let list = results[name], !list.isEmpty else { continue }
            for (k, f) in bestPerAirline(list) {
                let entry = SiteEntry(f.site, f.price, f.priceNum)
                if let row = rows.first(where: { CTxt.normAirline($0.airline) == k }) {
                    row.sites.append(entry)
                    if f.priceNum < row.priceNum {
                        row.depart = f.depart; row.arrive = f.arrive; row.duration = f.duration; row.stops = f.stops
                        row.price = f.price; row.priceNum = f.priceNum; row.bookWith = f.site
                    }
                } else { rows.append(FRow(f.airline, f.depart, f.arrive, f.duration, f.stops, f.price, f.priceNum, f.site, [entry])) }
            }
        }
        let merged = rows.map { r -> FlightMerged in
            let sites = stableSorted(r.sites) { $0.priceNum < $1.priceNum }
            return FlightMerged(airline: r.airline, depart: r.depart, arrive: r.arrive, duration: r.duration, stops: r.stops, price: r.price, priceNum: r.priceNum, bookWith: r.bookWith, sites: sites,
                                selfTransfer: selfRx.has(r.airline), airlineSite: airlineSites[CTxt.normAirline(r.airline)], check: priceCheck(sites))
        }
        return stableSorted(merged) { $0.priceNum < $1.priceNum }
    }

    private final class HRow {
        let key: String, name: String; var rating: String, type: String; var stars: Int; var area: String; var sites: [SiteEntry]
        init(_ k: String, _ n: String, _ r: String, _ t: String, _ s: Int, _ a: String) { key = k; name = n; rating = r; type = t; stars = s; area = a; sites = [] }
    }

    /// One row per hotel; one entry per site (the cheapest). Ratings go onto a 10-point scale. With 3+ sites a price below median/2.5 or above median x 2.5 is dropped.
    public static func mergeHotels(_ results: [String: [HotelRow]], order: [String]) -> [HotelMerged] {
        var rows: [HRow] = []
        for name in order {
            for h in results[name] ?? [] {
                let key = CTxt.normHotel(h.name)
                if key.count < 3 { continue }
                var row = rows.first { $0.key == key || (key.count >= 8 && $0.key.count >= 8 && ($0.key.contains(key) || key.contains($0.key))) }
                let entries = h.sites.isEmpty ? [SiteEntry(h.site, h.price, h.priceNum, taxesExcluded: h.taxesExcluded)] : h.sites
                let scale = h.ratingScale > 0 ? h.ratingScale : (h.site == "Google Hotels" ? 5 : 10)
                let rating = !h.rating.isEmpty ? (scale == 10 ? h.rating : String(format: "%.1f", (Double(h.rating) ?? 0.0) * 10 / Double(scale))) : ""
                if row == nil { let r = HRow(key, h.name, rating, h.type.isEmpty ? "hotel" : h.type, 0, h.area); rows.append(r); row = r }
                else { let r = row!; if r.rating.isEmpty && !rating.isEmpty { r.rating = rating }; if h.type != "home" { r.type = "hotel" }; if r.area.isEmpty { r.area = h.area } }
                if h.stars > row!.stars { row!.stars = h.stars }
                for e in entries {
                    if let i = row!.sites.firstIndex(where: { $0.site == e.site }) { if e.priceNum < row!.sites[i].priceNum { row!.sites[i] = e } } else { row!.sites.append(e) }
                }
            }
        }
        let merged = rows.map { r -> HotelMerged in
            var sites = stableSorted(r.sites) { $0.priceNum < $1.priceNum }
            if sites.count >= 3 {
                let mid = Double(sites[sites.count / 2].priceNum)
                let kept = sites.filter { Double($0.priceNum) >= mid / 2.5 && Double($0.priceNum) <= mid * 2.5 }
                if kept.count >= 2 { sites = kept }
            }
            let c = sites[0]
            return HotelMerged(key: r.key, name: r.name, rating: r.rating, type: r.type, stars: r.stars, area: r.area, price: c.price, priceNum: c.priceNum, bookWith: c.site, sites: sites, check: priceCheck(sites),
                               pricesDiffer: sites.count >= 2 && Double(sites.last!.priceNum) > Double(sites[0].priceNum) * 1.6)
        }
        return stableSorted(merged) { $0.priceNum < $1.priceNum }
    }

    // ---- sorting and filtering ----

    public enum FlightSort { case cheapest, fastest, best }
    public enum HotelSort { case cheapest, topRated }
    public enum Band: CaseIterable {
        case early, morning, afternoon, evening
        public var label: String { switch self { case .early: return "Early (0-6)"; case .morning: return "Morning (6-12)"; case .afternoon: return "Afternoon (12-18)"; case .evening: return "Evening (18-24)" } }
        public var from: Int { switch self { case .early: return 0; case .morning: return 6; case .afternoon: return 12; case .evening: return 18 } }
        public var to: Int { switch self { case .early: return 6; case .morning: return 12; case .afternoon: return 18; case .evening: return 24 } }
    }
    public struct FlightFilter { public var nonStop = false, hideSelfTransfer = false; public var band: Band? = nil; public var airline = ""
        public init(nonStop: Bool = false, hideSelfTransfer: Bool = false, band: Band? = nil, airline: String = "") { self.nonStop = nonStop; self.hideSelfTransfer = hideSelfTransfer; self.band = band; self.airline = airline } }
    public struct HotelFilter { public var hotelsOnly = false; public var minStars = 0; public var onTwoSites = false
        public init(hotelsOnly: Bool = false, minStars: Int = 0, onTwoSites: Bool = false) { self.hotelsOnly = hotelsOnly; self.minStars = minStars; self.onTwoSites = onTwoSites } }

    private static let nonstop = CRx("non-?stop|direct", ci: true)

    public static func filterFlights(_ rows: [FlightMerged], _ f: FlightFilter) -> [FlightMerged] {
        rows.filter { r in
            (!f.nonStop || nonstop.has(r.stops)) && (!f.hideSelfTransfer || !r.selfTransfer) &&
                (f.band == nil || (CTxt.hour24(r.depart).map { $0 >= f.band!.from && $0 < f.band!.to } ?? false)) &&
                (f.airline.trimmed.isEmpty || CTxt.normAirline(r.airline) == CTxt.normAirline(f.airline))
        }
    }

    public static func sortFlights(_ rows: [FlightMerged], _ s: FlightSort) -> [FlightMerged] {
        switch s {
        case .cheapest: return stableSorted(rows) { $0.priceNum < $1.priceNum }
        case .fastest: return stableSorted(rows) { a, b in
            let da = CTxt.minutes(a.duration) ?? Int.max, db = CTxt.minutes(b.duration) ?? Int.max
            return da != db ? da < db : a.priceNum < b.priceNum }
        case .best:
            let minP = Double(max(rows.map { $0.priceNum }.min() ?? 1, 1))
            let minD = Double(max(rows.compactMap { CTxt.minutes($0.duration) }.min() ?? 1, 1))
            func score(_ r: FlightMerged) -> Double { 0.6 * Double(r.priceNum) / minP + 0.4 * (CTxt.minutes(r.duration).map { Double($0) / minD } ?? 3.0) }
            return stableSorted(rows) { score($0) < score($1) }
        }
    }

    private static let notHotel = CRx(#"hostel|dorm|capsule|apartment|homestay|villa|guest ?house|\bPG\b|bungalow|cabin|cottage|rental|bnb|co-?living|lodge|\bhut\b|studio|bed and breakfast|\bflat\b|\btent\b|camp"#, ci: true)

    public static func filterHotels(_ rows: [HotelMerged], _ f: HotelFilter) -> [HotelMerged] {
        rows.filter { r in (!f.hotelsOnly || (r.type != "home" && !notHotel.has(r.name))) && r.stars >= f.minStars && (!f.onTwoSites || r.sites.count >= 2) }
    }

    public static func sortHotels(_ rows: [HotelMerged], _ s: HotelSort) -> [HotelMerged] {
        switch s {
        case .cheapest: return stableSorted(rows) { $0.priceNum < $1.priceNum }
        case .topRated: return stableSorted(rows) { a, b in
            let ra = Double(a.rating) ?? 0.0, rb = Double(b.rating) ?? 0.0
            return ra != rb ? ra > rb : a.priceNum < b.priceNum }
        }
    }
}

/// Parsers of the sites a person unlocks once. Page formats recorded on 2026-12-03 (kayak-bom-del.txt, momondo-bom-del.txt).
public enum UnlockParsers {
    public static let KAYAK = "Kayak", MOMONDO = "Momondo"
    private static let time = CRx(#"^\d{1,2}:\d{2}(\+\d)?$"#), dur = CRx(#"^\d+h( \d+m)?$"#), code = CRx(#"^[A-Z]{3}$"#), stops = CRx(#"^(direct|nonstop|non-stop|\d+ stops?)$"#, ci: true)

    public static func flights(_ id: String, _ lines: [String]) -> [FlightRow] {
        switch id { case "kayak": return kayakFamily(KAYAK, lines); case "momondo": return kayakFamily(MOMONDO, lines); default: return [] }
    }

    /// Kayak and Momondo (one engine). A result card is the lines `22:30 | BOM | 2h 20m | direct | 00:50+1 | DEL | SpiceJet | ₹ 6,489`.
    public static func kayakFamily(_ site: String, _ lines: [String]) -> [FlightRow] {
        var out: [FlightRow] = []
        var i = 0
        while i + 7 < lines.count {
            if time.matches(lines[i]) && code.matches(lines[i + 1]) && dur.matches(lines[i + 2]) && stops.matches(lines[i + 3]) && time.matches(lines[i + 4]) && code.matches(lines[i + 5]) {
                let airline = lines[i + 6], price = lines[i + 7]
                if CTxt.isRupee(price) && airline.contains(where: { $0.isLetter }) && !CTxt.isRupee(airline) {
                    let st = lines[i + 3].caseInsensitiveCompare("direct") == .orderedSame ? "Nonstop" : lines[i + 3]
                    out.append(FlightRow(site: site, airline: airline, depart: lines[i], arrive: lines[i + 4], duration: lines[i + 2], stops: st, price: CTxt.rupees(CTxt.num(price)), priceNum: CTxt.num(price)))
                    i += 8; continue
                }
            }
            i += 1
        }
        return CTxt.uniqueBy(out) { "\($0.airline)|\($0.depart)|\($0.arrive)|\($0.priceNum)" }
    }
}
