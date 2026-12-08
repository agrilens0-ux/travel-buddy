import Foundation

// Tiles, extra kinds and big radii: port of the Android additions in nearby/Nearby.kt (proven by docs/ios/nearby-vectors.json).

extension Nearby {
    public static let HOTEL = "HOTEL", ATTRACTION = "ATTRACTION", SUPERMARKET = "SUPERMARKET", EXCHANGE = "EXCHANGE", SHOPPING = "SHOPPING", FIRE = "FIRE", AIRPORT = "AIRPORT", TOILET = "TOILET", TAXI = "TAXI"
    public static let INDIAN = "INDIAN", BANK = "BANK", EMERGENCY = "EMERGENCY", NIGHTLIFE = "NIGHTLIFE", MORE = "MORE"

    /// Saved kinds that come from `queryMore`, not from `query`.
    public static let moreLabels: [(String, String)] = [(HOTEL, "Hotels"), (ATTRACTION, "Attractions"), (SUPERMARKET, "Supermarkets"), (EXCHANGE, "Currency exchange"), (SHOPPING, "Shopping"), (FIRE, "Fire stations"), (AIRPORT, "Airports"), (TOILET, "Toilets")]
    /// The tiles of the Nearby page, in order. The key is what Home and the Assistant send.
    public static let tiles: [(String, String)] = [(FOOD, "Food"), (VEG, "Veg food"), (INDIAN, "Indian food"), (SUPERMARKET, "Supermarkets"), (HOTEL, "Hotels"), (ATTRACTION, "Attractions"),
        (ATM, "ATM"), (EXCHANGE, "Currency exchange"), (BANK, "Bank"), (HOSPITAL, "Hospital"), (PHARMACY, "Pharmacy"), (POLICE, "Police"),
        (EMERGENCY, "Emergency services"), (TRANSPORT, "Transport"), (SHOPPING, "Shopping"), (NIGHTLIFE, "Nightlife"), (TOILET, "Toilet"), (TAXI, "Taxi"), (MORE, "More")]
    public static let moreTiles: [(String, String)] = [(CLUB, "Clubs"), (BAR, "Bars and pubs"), (FIRE, "Fire stations")]
    public static var allKeys: Set<String> { Set(labels.map { $0.0 } + tiles.map { $0.0 } + moreTiles.map { $0.0 }) }
    /// The distance chips.
    public static let radii = [500, 1000, 2000, 5000, 10000]
    /// The transport filter chips: key (a place kind) to label. An empty key means all.
    public static let transportKinds: [(String, String)] = [("", "All"), ("airport", "Airports"), ("rail", "Railway"), ("bus", "Bus stops"), ("taxi", "Taxis")]

    /// Which extra kinds must be downloaded for this tile (empty when the base list holds it already).
    public static func moreNeeded(_ key: String) -> [String] {
        switch key { case HOTEL, ATTRACTION, SUPERMARKET, EXCHANGE, SHOPPING, FIRE, TOILET: return [key]; case EMERGENCY: return [FIRE]; case TRANSPORT: return [AIRPORT]; default: return [] }
    }

    /// The saved places a tile shows. `transportKind` narrows Transport to one kind.
    public static func select(_ key: String, _ places: [Place], transportKind: String = "") -> [Place] {
        switch key {
        case INDIAN: return places.filter { $0.category == FOOD && info($0.extra).cuisine.lowercased().contains("indian") }
        case BANK: return places.filter { $0.category == ATM && info($0.extra).kind == "bank" }
        case ATM: return places.filter { $0.category == ATM && info($0.extra).kind != "bank" }
        case EMERGENCY: return places.filter { ($0.category == HOSPITAL && info($0.extra).kind == "emergency") || $0.category == POLICE || $0.category == FIRE }
        case NIGHTLIFE: return places.filter { $0.category == CLUB || $0.category == BAR }
        case TAXI: return places.filter { $0.category == TRANSPORT && info($0.extra).kind == "taxi" }
        case TRANSPORT: return places.filter { ($0.category == TRANSPORT || $0.category == AIRPORT) && (transportKind.isEmpty || info($0.extra).kind == transportKind) }
        default: return places.filter { $0.category == key }
        }
    }

    /// A message other apps can show: the name and a link that opens the spot in any maps app.
    public static func shareText(_ name: String, lat: Double, lon: Double) -> String {
        "\(name)\nhttps://www.openstreetmap.org/?mlat=\(JFormat.fixed(lat, 5))&mlon=\(JFormat.fixed(lon, 5))#map=18/\(JFormat.fixed(lat, 5))/\(JFormat.fixed(lon, 5))"
    }

    public static let SMALL_RADIUS_M = 2000
    public static func queryTimeoutSec(_ r: Int) -> Int { r <= SMALL_RADIUS_M ? 25 : (r <= 5000 ? 60 : 90) }
    public static func outLimit(_ r: Int) -> Int { r <= SMALL_RADIUS_M ? 300 : (r <= 5000 ? 1500 : 3000) }
    public static func readTimeoutMs(_ r: Int) -> Int { r <= 1000 ? 15_000 : (r <= SMALL_RADIUS_M ? 25_000 : (r <= 5000 ? 45_000 : 70_000)) }

    public static let caps: [String: Int] = [FOOD: 250, BAR: 120, CLUB: 80, HOSPITAL: 100, PHARMACY: 100, ATM: 120, TRANSPORT: 150, POLICE: 60,
        HOTEL: 150, ATTRACTION: 150, SUPERMARKET: 100, EXCHANGE: 60, SHOPPING: 150, FIRE: 60, AIRPORT: 20, TOILET: 100]

    static let moreFilters: [String: [String]] = [
        HOTEL: ["[tourism~\"^(hotel|hostel|guest_house|motel|apartment)$\"]"],
        ATTRACTION: ["[tourism~\"^(attraction|museum|viewpoint|gallery|zoo|theme_park)$\"]"],
        SUPERMARKET: ["[shop=supermarket]"],
        EXCHANGE: ["[amenity=bureau_de_change]"],
        SHOPPING: ["[shop~\"^(mall|department_store|clothes|shoes|jewelry|gift|electronics|bag|books|variety_store)$\"]", "[amenity=marketplace]"],
        FIRE: ["[amenity=fire_station]"],
        AIRPORT: ["[aeroway=aerodrome]"],
        TOILET: ["[amenity=toilets]"],
    ]

    /// The Overpass question for ONE extra kind (hotels, attractions...). Same time and size rules as `query`.
    public static func queryMore(_ category: String, lat: Double, lon: Double, radiusM: Int = 1000) -> String {
        let a = "(around:\(radiusM),\(JFormat.fixed(lat, 5)),\(JFormat.fixed(lon, 5)))"
        let parts = (moreFilters[category] ?? []).map { "node\(a)\($0);way\(a)\($0);" }.joined()
        let big = radiusM > SMALL_RADIUS_M ? "[maxsize:268435456]" : ""
        return "[out:json][timeout:\(queryTimeoutSec(radiusM))]\(big);(\(parts));out center body \(outLimit(radiusM));"
    }

    /// Keeps the nearest `caps` places of each kind, and returns everything sorted by distance from the point.
    public static func capNearest(_ places: [Place], lat: Double, lon: Double) -> [Place] {
        func d(_ p: Place) -> Double { Geo.distanceKm(lat, lon, p.lat, p.lon) }
        var seen = Set<Int64>()
        let unique = places.filter { seen.insert($0.id).inserted }
        let sorted = unique.enumerated().sorted { let a = d($0.element), b = d($1.element); return a != b ? a < b : $0.offset < $1.offset }.map { $0.element }
        var count: [String: Int] = [:], kept: [Place] = []
        for p in sorted { let n = count[p.category, default: 0]; if n < (caps[p.category] ?? 100) { kept.append(p) }; count[p.category] = n + 1 }
        return kept
    }

    /// Joins two lists of the same area. A place in both counts once; `newer` wins.
    public static func merge(_ older: [Place], _ newer: [Place]) -> [Place] { var seen = Set<Int64>(); return (newer + older).filter { seen.insert($0.id).inserted } }

    /// "500 m", "1 km", "2.5 km".
    public static func radiusText(_ m: Int) -> String { m < 1000 ? "\(m) m" : (m % 1000 == 0 ? "\(m / 1000) km" : "\(JFormat.fixed(Double(m) / 1000.0, 1)) km") }

    /// "Food 40, Bars and pubs 12 ..." for the kinds that have places.
    public static func countsText(_ places: [Place]) -> String {
        var n: [String: Int] = [:]; for p in places { n[p.category, default: 0] += 1 }
        return labels.filter { $0.0 != VEG && (n[$0.0] ?? 0) > 0 }.map { "\($0.1) \(n[$0.0]!)" }.joined(separator: ", ")
    }

    /// Overpass sometimes answers 200 but says in a "remark" that it ran out of time or memory, with no rows. Then the next server should be asked.
    public static func isBusyReply(_ json: String) -> Bool {
        guard let o = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any] else { return false }
        let remark = (o["remark"] as? String ?? "").lowercased()
        if remark.isEmpty { return false }
        let failed = ["timed out", "out of memory", "too busy", "runtime error"].contains { remark.contains($0) }
        return failed && ((o["elements"] as? [Any])?.count ?? 0) == 0
    }
}
