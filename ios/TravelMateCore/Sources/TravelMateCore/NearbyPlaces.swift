import Foundation

// Swift port of nearby/Nearby.kt and nearby/PlaceNotes.kt: Overpass query and reply, vegetarian marks, place details, opening hours, links, private notes.
// Proven by docs/ios/nearby-vectors.json (made by the Android code) and the cases of NearbyPlacesTest.

/// Finds restaurants, clubs, bars, hospitals, pharmacies, ATMs, transport and police near a point, using OpenStreetMap data from the free Overpass service.
/// Only the coordinates are sent. The results are saved on the phone, so the list works offline.
public enum Nearby {
    public static let FOOD = "FOOD", HOSPITAL = "HOSPITAL", PHARMACY = "PHARMACY", ATM = "ATM", TRANSPORT = "TRANSPORT", POLICE = "POLICE", CLUB = "CLUB", BAR = "BAR"
    /// Not a saved category: a view of the FOOD places that the map marks as vegetarian or vegan. See `vegetarianView`.
    public static let VEG = "VEG"
    public static let labels: [(String, String)] = [(FOOD, "Food"), (VEG, "Vegetarian (marked on map)"), (CLUB, "Clubs"), (BAR, "Bars and pubs"), (HOSPITAL, "Hospitals"), (PHARMACY, "Pharmacies"), (ATM, "ATMs and banks"), (TRANSPORT, "Transport"), (POLICE, "Police")]
    /// Public Overpass servers, tried in order. Any one of them can be busy or down.
    public static let servers = ["https://overpass.openstreetmap.fr/api/interpreter", "https://overpass.private.coffee/api/interpreter", "https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter"]
    public static let userAgent = "TravelMate/0.1 (iOS; nearby places)"

    /// True when the saved list already covers this spot: same area (within 150 m), the radius is big enough and it is under 6 hours old.
    public static func isFresh(savedLat: Double, savedLon: Double, savedAtMillis: Int64, savedRadiusM: Int, lat: Double, lon: Double, radiusM: Int, now: Int64) -> Bool {
        savedAtMillis > 0 && now - savedAtMillis < 6 * 3_600_000 && savedRadiusM >= radiusM && Geo.distanceKm(savedLat, savedLon, lat, lon) * 1000.0 < 150.0
    }

    /// The Overpass question for everything useful within radiusM metres. Places drawn as a building outline ("way") are included for food, clubs and bars.
    public static func query(lat: Double, lon: Double, radiusM: Int = 1000) -> String {
        let a = "(around:\(radiusM),\(JFormat.fixed(lat, 5)),\(JFormat.fixed(lon, 5)))"
        return "[out:json][timeout:\(queryTimeoutSec(radiusM))]\(radiusM > smallRadiusM ? "[maxsize:268435456]" : "");(" +
            "node\(a)[amenity~\"^(restaurant|cafe|fast_food|nightclub|bar|pub|hospital|clinic|pharmacy|atm|bank|police|taxi)$\"];" +
            "way\(a)[amenity~\"^(restaurant|cafe|fast_food|nightclub|bar|pub)$\"];" +
            "node\(a)[highway=bus_stop];node\(a)[railway~\"^(station|subway_entrance|tram_stop)$\"];" +
            ");out center body \(outLimit(radiusM));"
    }

    /// Radii up to this use the original small query (kept identical to Android). Bigger ones get more time, more room and more rows.
    public static let smallRadiusM = 2000
    /// How long the server may work on the question. A 5 km circle in a big city is a lot of data.
    public static func queryTimeoutSec(_ radiusM: Int) -> Int { radiusM <= smallRadiusM ? 25 : 60 }
    /// The most rows asked for. Overpass cuts the list at this number in no particular order, so it is set high for big circles.
    public static func outLimit(_ radiusM: Int) -> Int { radiusM <= smallRadiusM ? 300 : 1500 }
    /// How long to wait for one server before trying the next, in milliseconds. Bigger circles take the server longer.
    public static func readTimeoutMs(_ radiusM: Int) -> Int { radiusM <= 1000 ? 15_000 : radiusM <= smallRadiusM ? 25_000 : 45_000 }

    /// The most places kept per kind, nearest first, so one busy kind (food) cannot crowd out the others and the saved list stays small.
    public static let caps: [String: Int] = [FOOD: 250, BAR: 120, CLUB: 80, HOSPITAL: 100, PHARMACY: 100, ATM: 120, TRANSPORT: 150, POLICE: 60]

    /// Keeps the nearest `caps` places of each kind, and returns everything sorted by distance from the point (ties keep their earlier order).
    public static func capNearest(_ places: [Place], lat: Double, lon: Double) -> [Place] {
        var seen = Set<Int64>()
        let unique = places.filter { seen.insert($0.id).inserted }
        func dist(_ p: Place) -> Double { Geo.distanceKm(lat, lon, p.lat, p.lon) }
        let sorted = JText.stableSorted(unique) { dist($0) < dist($1) }
        var kinds: [String] = []; var by: [String: [Place]] = [:]
        for p in sorted { if by[p.category] == nil { kinds.append(p.category) }; by[p.category, default: []].append(p) }
        let kept = kinds.flatMap { Array(by[$0]!.prefix(caps[$0] ?? 100)) }
        return JText.stableSorted(kept) { dist($0) < dist($1) }
    }

    /// Joins two lists of the same area (for example the quick small search and the wide one). A place in both counts once; `newer` wins.
    public static func merge(_ older: [Place], _ newer: [Place]) -> [Place] { var seen = Set<Int64>(); return (newer + older).filter { seen.insert($0.id).inserted } }

    /// "250 m", "1 km", "2.5 km".
    public static func radiusText(_ m: Int) -> String { m < 1000 ? "\(m) m" : m % 1000 == 0 ? "\(m / 1000) km" : "\(JFormat.fixed(Double(m) / 1000.0, 1)) km" }

    /// "Food 40, Bars and pubs 12 ..." for the kinds that have places.
    public static func countsText(_ places: [Place]) -> String {
        var n: [String: Int] = [:]; for p in places { n[p.category, default: 0] += 1 }
        return labels.filter { $0.0 != VEG && (n[$0.0] ?? 0) > 0 }.map { "\($0.1) \(n[$0.0]!)" }.joined(separator: ", ")
    }

    /// Overpass sometimes answers 200 but says in a "remark" that it ran out of time or memory, with nothing or a cut-off list. Then the next server should be asked.
    public static func isBusyReply(_ json: String) -> Bool {
        guard let o = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any] else { return false }
        let remark = ((o["remark"] as? String) ?? "").lowercased()
        if remark.isEmpty { return false }
        let failed = remark.contains("timed out") || remark.contains("out of memory") || remark.contains("too busy") || remark.contains("runtime error")
        return failed && ((o["elements"] as? [Any])?.count ?? 0) == 0
    }

    /// What the map says about vegetarian food at a place. Only what is written on the map; UNKNOWN means nobody has written anything.
    public enum Veg: String, CaseIterable {
        case ONLY, VEGAN_ONLY, OPTIONS, VEGAN_OPTIONS, NO, UNKNOWN
        public var label: String {
            switch self {
            case .ONLY: return "Vegetarian only"; case .VEGAN_ONLY: return "Vegan only"; case .OPTIONS: return "Has vegetarian options"
            case .VEGAN_OPTIONS: return "Has vegan options"; case .NO: return "Marked: no vegetarian food"; case .UNKNOWN: return "Vegetarian food: not marked on the map"
            }
        }
        public var marked: Bool { self == .ONLY || self == .VEGAN_ONLY || self == .OPTIONS || self == .VEGAN_OPTIONS }
        public var ordinal: Int { Veg.allCases.firstIndex(of: self) ?? 0 }
    }

    static func s(_ t: [String: Any], _ k: String) -> String { t[k] as? String ?? "" }
    public static func take(_ s: String, _ n: Int) -> String { var t = s; while t.utf16.count > n { t.unicodeScalars.removeLast() }; return t }
    public static func blank(_ s: String) -> Bool { s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    /// Reads the diet tags. "cuisine=vegetarian/vegan" counts as only. A positive mark beats a "no" if the map contradicts itself.
    public static func vegStatus(_ tags: [String: Any]) -> Veg {
        let cuisine = s(tags, "cuisine").lowercased().split(whereSeparator: { $0 == ";" || $0 == "," }).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
        let vegT = s(tags, "diet:vegetarian").trimmingCharacters(in: .whitespacesAndNewlines).lowercased(), veganT = s(tags, "diet:vegan").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if vegT == "only" || cuisine.contains("vegetarian") { return .ONLY }
        if veganT == "only" || cuisine.contains("vegan") { return .VEGAN_ONLY }
        if vegT == "yes" { return .OPTIONS }
        if veganT == "yes" { return .VEGAN_OPTIONS }
        if vegT == "no" { return .NO }
        return .UNKNOWN
    }

    /// The category and the kind of place (for example "bus", "bank", "pub"), or nil if it is not one we show.
    static func classify(_ tags: [String: Any]) -> (String, String)? {
        let amenity = s(tags, "amenity")
        if ["restaurant", "cafe", "fast_food"].contains(amenity) { return (FOOD, amenity) }
        if amenity == "nightclub" { return (CLUB, "nightclub") }
        if amenity == "bar" || amenity == "pub" { return (BAR, amenity) }
        if ["hospital", "clinic"].contains(amenity) { return (HOSPITAL, s(tags, "emergency") == "yes" ? "emergency" : "") }
        if amenity == "pharmacy" { return (PHARMACY, "") }
        if amenity == "atm" { return (ATM, "atm") }
        if amenity == "bank" { return (ATM, "bank") }
        if amenity == "police" { return (POLICE, "") }
        if amenity == "taxi" { return (TRANSPORT, "taxi") }
        if s(tags, "highway") == "bus_stop" { return (TRANSPORT, "bus") }
        if ["station", "subway_entrance", "tram_stop"].contains(s(tags, "railway")) { return (TRANSPORT, "rail") }
        return nil
    }

    static func fallbackName(_ category: String, _ kind: String) -> String {
        if category == TRANSPORT && kind == "bus" { return "Bus stop" }
        if category == TRANSPORT && kind == "rail" { return "Station" }
        if category == TRANSPORT { return "Taxi stand" }
        if category == ATM && kind == "bank" { return "Bank" }
        if category == ATM { return "ATM" }
        if category == BAR && kind == "pub" { return "Pub" }
        if category == BAR { return "Bar" }
        if category == CLUB { return "Club" }
        if category == FOOD && kind == "cafe" { return "Cafe" }
        if category == FOOD && kind == "fast_food" { return "Fast food" }
        if category == FOOD { return "Restaurant" }
        guard let l = labels.first(where: { $0.0 == category })?.1 else { return "Place" }
        return l.hasSuffix("s") ? String(l.dropLast()) : l
    }

    /// Everything free that OpenStreetMap says about a place, read back from Place.extra. Blank fields mean the map has nothing.
    public struct PlaceInfo: Equatable {
        public var kind = "", veg = Veg.UNKNOWN, cuisine = "", openingHours = "", phone = "", website = "", address = "", wheelchair = "", takeaway = "", outdoorSeating = "", brand = "", wikipedia = "", description = ""
        public init(kind: String = "", veg: Veg = .UNKNOWN, cuisine: String = "", openingHours: String = "", phone: String = "", website: String = "", address: String = "", wheelchair: String = "", takeaway: String = "", outdoorSeating: String = "", brand: String = "", wikipedia: String = "", description: String = "") {
            self.kind = kind; self.veg = veg; self.cuisine = cuisine; self.openingHours = openingHours; self.phone = phone; self.website = website; self.address = address
            self.wheelchair = wheelchair; self.takeaway = takeaway; self.outdoorSeating = outdoorSeating; self.brand = brand; self.wikipedia = wikipedia; self.description = description
        }
    }

    /// Trim, squeeze runs of white space into one space, cut to max (Java's \s: space, tab, line feeds).
    static func clean(_ v: String, _ max: Int) -> String {
        var out = "", lastSpace = false
        for ch in v.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars {
            if ch == " " || ch == "\t" || ch == "\n" || ch == "\r" || ch == "\u{0B}" || ch == "\u{0C}" { if !lastSpace { out.append(" ") }; lastSpace = true } else { out.unicodeScalars.append(ch); lastSpace = false }
        }
        return take(out, max)
    }
    static func firstNonBlank(_ a: String, _ b: String) -> String { blank(a) ? b : a }

    /// Packs the useful tags into the short text saved in Place.extra (JSON; blank fields are left out). Keys are sorted so the text is stable.
    static func packExtra(_ kind: String, _ tags: [String: Any]) -> String {
        var o: [String: String] = [:]
        func put(_ k: String, _ v: String, _ max: Int = 120) { let c = clean(v, max); if !c.isEmpty { o[k] = c } }
        put("k", kind)
        let veg = vegStatus(tags); if veg != .UNKNOWN { o["veg"] = veg.rawValue }
        put("cu", s(tags, "cuisine").replacingOccurrences(of: ";", with: ", ").replacingOccurrences(of: "_", with: " "))
        put("oh", s(tags, "opening_hours"), 300)
        put("ph", firstNonBlank(s(tags, "phone"), s(tags, "contact:phone")), 40)
        put("web", firstNonBlank(s(tags, "website"), s(tags, "contact:website")), 200)
        let street = [s(tags, "addr:housenumber"), s(tags, "addr:street")].filter { !blank($0) }.joined(separator: " ")
        put("addr", [street, s(tags, "addr:city")].filter { !blank($0) }.joined(separator: ", "), 160)
        put("wc", s(tags, "wheelchair"), 10)
        put("tk", s(tags, "takeaway"), 10)
        put("os", s(tags, "outdoor_seating"), 10)
        put("br", s(tags, "brand"), 60)
        put("wp", s(tags, "wikipedia"), 160)
        put("des", firstNonBlank(s(tags, "description:en"), s(tags, "description")), 240)
        guard let d = try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys, .withoutEscapingSlashes]) else { return "{}" }
        return String(decoding: d, as: UTF8.self)
    }

    /// Reads Place.extra. Old saved lists held a plain word such as "veg" or "bank"; those still work.
    public static func info(_ extra: String) -> PlaceInfo {
        if !extra.hasPrefix("{") { return PlaceInfo(kind: extra == "veg" ? "" : extra, veg: extra == "veg" ? .OPTIONS : .UNKNOWN) }
        guard let o = (try? JSONSerialization.jsonObject(with: Data(extra.utf8))) as? [String: Any] else { return PlaceInfo() }
        return PlaceInfo(kind: s(o, "k"), veg: Veg(rawValue: s(o, "veg")) ?? .UNKNOWN, cuisine: s(o, "cu"), openingHours: s(o, "oh"), phone: s(o, "ph"), website: s(o, "web"), address: s(o, "addr"),
                         wheelchair: s(o, "wc"), takeaway: s(o, "tk"), outdoorSeating: s(o, "os"), brand: s(o, "br"), wikipedia: s(o, "wp"), description: s(o, "des"))
    }

    /// What the "Vegetarian" chip shows. First: food places the map marks as vegetarian or vegan (vegetarian-only first).
    /// Second: food places with nothing marked, so the user can still ask there. Places marked "no vegetarian food" are left out.
    public static func vegetarianView(_ places: [Place]) -> (marked: [Place], unknown: [Place]) {
        let food = places.filter { $0.category == FOOD }
        let marked = food.enumerated().filter { info($0.element.extra).veg.marked }
            .sorted { let a = info($0.element.extra).veg.ordinal, b = info($1.element.extra).veg.ordinal; return a != b ? a < b : $0.offset < $1.offset }.map { $0.element }
        return (marked, food.filter { info($0.extra).veg == .UNKNOWN })
    }

    /// Walking time in whole minutes for a straight-line distance: streets are about 30% longer than the crow flies, walking at 5 km/h. At least 1.
    public static func walkMinutes(_ straightMetres: Double) -> Int { max(1, Int((straightMetres * 1.3 / 5000.0 * 60.0).rounded(.up))) }

    static func yesNo(_ v: String, _ yes: String, _ no: String) -> String? { v == "yes" ? yes : (v == "no" ? no : nil) }

    /// One plain-English line built only from what the map says. Never invents anything.
    public static func describe(_ name: String, _ category: String, _ i: PlaceInfo) -> String {
        let noun: String
        switch category {
        case FOOD: noun = i.kind == "cafe" ? "cafe" : (i.kind == "fast_food" ? "fast food place" : "restaurant")
        case CLUB: noun = "night club"
        case BAR: noun = i.kind == "pub" ? "pub" : "bar"
        case HOSPITAL: noun = i.kind == "emergency" ? "hospital with an emergency department" : "hospital or clinic"
        case PHARMACY: noun = "pharmacy"
        case ATM: noun = i.kind == "bank" ? "bank" : "cash machine"
        case POLICE: noun = "police station"
        case TRANSPORT: noun = i.kind == "bus" ? "bus stop" : (i.kind == "rail" ? "train or metro stop" : "taxi stand")
        default: noun = "place"
        }
        let cuisine: String? = (!blank(i.cuisine) && category == FOOD) ? i.cuisine : nil
        let article = "aeiou".contains((cuisine ?? noun).first!.lowercased()) ? "An" : "A"
        let brand = (!blank(i.brand) && name.range(of: i.brand, options: .caseInsensitive) == nil) ? " (\(i.brand))" : ""
        let head = article + " " + (cuisine.map { $0 + " " } ?? "") + noun + brand
        var bits: [String] = []
        if category == FOOD || category == BAR {
            switch i.veg {
            case .ONLY: bits.append("vegetarian food only"); case .VEGAN_ONLY: bits.append("vegan food only")
            case .OPTIONS: bits.append("has vegetarian options"); case .VEGAN_OPTIONS: bits.append("has vegan options"); default: break
            }
        }
        if let t = yesNo(i.takeaway, "takeaway available", "no takeaway") { bits.append(t) }
        if let t = yesNo(i.outdoorSeating, "outdoor seating", "no outdoor seating") { bits.append(t) }
        switch i.wheelchair { case "yes": bits.append("wheelchair accessible"); case "limited": bits.append("limited wheelchair access"); case "no": bits.append("not wheelchair accessible"); default: break }
        let line = head + (bits.isEmpty ? "" : ": " + bits.joined(separator: ", ")) + "."
        if blank(i.description) { return line }
        let d = i.description.trimmingCharacters(in: .whitespacesAndNewlines)
        return line + " " + (".!?".contains(d.last!) ? d : d + ".")
    }

    /// Java's URLEncoder: letters, digits and . - * _ stay, a space becomes +, every other byte becomes %XX.
    public static func formEncode(_ s: String) -> String {
        var out = ""
        for b in s.utf8 {
            let c = Character(UnicodeScalar(b))
            if (b >= 48 && b <= 57) || (b >= 65 && b <= 90) || (b >= 97 && b <= 122) || c == "." || c == "-" || c == "*" || c == "_" { out.append(c) }
            else if b == 32 { out += "+" } else { out += String(format: "%%%02X", b) }
        }
        return out
    }

    /// Where Google Maps shows this place with its reviews. Only when the user opens it does Google see the name and spot.
    public static func googleMapsUrl(_ name: String, lat: Double, lon: Double) -> String {
        "https://www.google.com/maps/search/?api=1&query=" + formEncode("\(name) \(JFormat.fixed(lat, 5)),\(JFormat.fixed(lon, 5))")
    }

    /// Splits a "wikipedia" tag such as "en:Hoan Kiem Lake" into language and title. Nil if it is not that form.
    public static func wikipediaRef(_ tag: String) -> (String, String)? {
        let t = tag.trimmingCharacters(in: .whitespacesAndNewlines), ns = t as NSString
        guard let re = try? NSRegularExpression(pattern: "^([a-z]{2,3}):(.{1,150})$"), let m = re.firstMatch(in: t, range: NSRange(location: 0, length: ns.length)) else { return nil }
        return (ns.substring(with: m.range(at: 1)), ns.substring(with: m.range(at: 2)).trimmingCharacters(in: .whitespacesAndNewlines))
    }

    static let dayNames = ["Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"]
    static let ruleRe = try! NSRegularExpression(pattern: "^((?:Mo|Tu|We|Th|Fr|Sa|Su)(?:-(?:Mo|Tu|We|Th|Fr|Sa|Su))?(?:,(?:Mo|Tu|We|Th|Fr|Sa|Su)(?:-(?:Mo|Tu|We|Th|Fr|Sa|Su))?)*)?\\s*((?:\\d{1,2}:\\d{2}-\\d{1,2}:\\d{2})(?:,\\s*\\d{1,2}:\\d{2}-\\d{1,2}:\\d{2})*|off|closed)$")
    static let timeRe = try! NSRegularExpression(pattern: "(\\d{1,2}):(\\d{2})")

    /// Reads simple opening hours like "Mo-Fr 09:00-18:00; Sa 10:00-14:00; Su off" and says if it is open on the given day (0 = Monday) and minute of the day.
    /// Nil when the text is empty or too complicated to be sure (holidays, sunrise, months...).
    public static func openNow(_ openingHours: String, weekday: Int, minuteOfDay minute: Int) -> Bool? {
        let text = openingHours.trimmingCharacters(in: .whitespacesAndNewlines)
        if text.isEmpty { return nil }
        if text == "24/7" { return true }
        var perDay = [[(Int, Int)]](repeating: [], count: 7)
        for rule in text.split(separator: ";", omittingEmptySubsequences: false).map({ $0.trimmingCharacters(in: .whitespacesAndNewlines) }).filter({ !$0.isEmpty }) {
            let ns = rule as NSString
            guard let m = ruleRe.firstMatch(in: rule, range: NSRange(location: 0, length: ns.length)) else { return nil }
            var daySet = Set<Int>()
            let g1 = m.range(at: 1), dayText = g1.location == NSNotFound ? "" : ns.substring(with: g1)
            if dayText.isEmpty { daySet.formUnion(0...6) } else {
                for part in dayText.split(separator: ",") {
                    let ends = part.split(separator: "-").map(String.init)
                    guard let last = ends.last, let to = dayNames.firstIndex(of: last), var d = dayNames.firstIndex(of: ends[0]) else { return nil }
                    daySet.insert(d)
                    while d != to { d = (d + 1) % 7; daySet.insert(d) }
                }
            }
            let times = ns.substring(with: m.range(at: 2))
            var ranges: [(Int, Int)] = []
            if times != "off" && times != "closed" {
                for r in times.split(separator: ",") {
                    let rs = String(r) as NSString
                    let t = timeRe.matches(in: rs as String, range: NSRange(location: 0, length: rs.length)).map { (Int(rs.substring(with: $0.range(at: 1))) ?? 0) * 60 + (Int(rs.substring(with: $0.range(at: 2))) ?? 0) }
                    if t.count != 2 || t.contains(where: { $0 > 24 * 60 }) { return nil }
                    ranges.append((t[0], t[1]))
                }
            }
            for d in daySet { perDay[d] = ranges }          // a later rule overrides an earlier one for the same day, as in OpenStreetMap
        }
        let today = weekday, yesterday = (today + 6) % 7
        let now = perDay[today].contains { $0.1 > $0.0 ? (minute >= $0.0 && minute < $0.1) : minute >= $0.0 }
        let late = perDay[yesterday].contains { $0.1 <= $0.0 && minute < $0.1 }      // a range that runs past midnight, e.g. 18:00-02:00
        return now || late
    }

    /// The same, for a moment in time on the phone's own calendar and clock.
    public static func openNow(_ openingHours: String, at date: Date, calendar: Calendar = .current) -> Bool? {
        let c = calendar.dateComponents([.weekday, .hour, .minute], from: date)
        return openNow(openingHours, weekday: ((c.weekday ?? 2) + 5) % 7, minuteOfDay: (c.hour ?? 0) * 60 + (c.minute ?? 0))
    }

    /// Reads the Overpass reply. Skips anything incomplete. Buildings (ways) use their middle point and get a negative id so they never clash with a node.
    public static func parse(_ json: String, now: Int64) throws -> [Place] {
        guard let root = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any] else { throw NearbyError("The places service sent a reply the app could not read.") }
        guard let arr = root["elements"] as? [Any] else { return [] }
        var out: [Place] = []
        for x in arr {
            guard let e = x as? [String: Any], let tags = e["tags"] as? [String: Any] else { continue }
            let c = (e["center"] as? [String: Any]) ?? e
            guard let la = (c["lat"] as? NSNumber)?.doubleValue, let lo = (c["lon"] as? NSNumber)?.doubleValue, let rawId = (e["id"] as? NSNumber)?.int64Value, let (cat, kind) = classify(tags) else { continue }
            var name = s(tags, "name:en"); if blank(name) { name = s(tags, "name") }; if blank(name) { name = fallbackName(cat, kind) }
            out.append(Place(id: s(e, "type") == "way" ? -rawId : rawId, name: take(name, 80), category: cat, lat: la, lon: lo, extra: packExtra(kind, tags), savedAt: now))
        }
        return out
    }
}

/// The user's own star rating (1 to 5) and short note for one place. Private: kept only on this phone.
public struct PlaceNote: Codable, Equatable { public var placeId: Int64; public var name: String; public var stars: Int; public var note: String; public var at: Int64
    public init(placeId: Int64, name: String, stars: Int, note: String, at: Int64) { self.placeId = placeId; self.name = name; self.stars = stars; self.note = note; self.at = at } }

/// The pure rules for the private notes (keyed by OpenStreetMap id).
public enum PlaceNotes {
    public static let MAX_NOTE = 300

    /// Adds, replaces or (for no stars and no text) removes the note for placeId. Stars are limited to 0...5; 0 means no rating.
    public static func put(_ all: [Int64: PlaceNote], placeId: Int64, name: String, stars: Int, note: String, now: Int64) -> [Int64: PlaceNote] {
        let text = Nearby.clean(note, MAX_NOTE), s = min(max(stars, 0), 5)
        var out = all
        if s == 0 && text.isEmpty { out[placeId] = nil } else { out[placeId] = PlaceNote(placeId: placeId, name: Nearby.take(name.trimmingCharacters(in: .whitespacesAndNewlines), 80), stars: s, note: text, at: now) }
        return out
    }

    public static func encode(_ all: [Int64: PlaceNote]) -> String {
        let a: [[String: Any]] = all.values.sorted { $0.placeId < $1.placeId }.map { ["id": $0.placeId, "n": $0.name, "s": $0.stars, "t": $0.note, "at": $0.at] }
        guard let d = try? JSONSerialization.data(withJSONObject: a) else { return "[]" }
        return String(decoding: d, as: UTF8.self)
    }

    /// Reads the saved text. Anything damaged is skipped, never a crash.
    public static func decode(_ raw: String?) -> [Int64: PlaceNote] {
        guard let raw = raw, let a = (try? JSONSerialization.jsonObject(with: Data(raw.utf8))) as? [Any] else { return [:] }
        var out: [Int64: PlaceNote] = [:]
        for x in a {
            guard let o = x as? [String: Any], let id = (o["id"] as? NSNumber)?.int64Value else { continue }
            let s = min(max((o["s"] as? NSNumber)?.intValue ?? 0, 0), 5), t = o["t"] as? String ?? ""
            if s == 0 && Nearby.blank(t) { continue }
            out[id] = PlaceNote(placeId: id, name: o["n"] as? String ?? "", stars: s, note: Nearby.take(t, MAX_NOTE), at: (o["at"] as? NSNumber)?.int64Value ?? 0)
        }
        return out
    }

    /// "★★★☆☆" style text for a rating.
    public static func stars(_ n: Int) -> String { let k = min(max(n, 0), 5); return String(repeating: "★", count: k) + String(repeating: "☆", count: 5 - k) }
}
