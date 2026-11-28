import Foundation

/// One place to browse, read from the bundled destinations.json (the same file the Android app uses).
public struct Destination: Equatable, Identifiable {
    public var id: String
    public var name: String, city: String, region: String, country: String, countryCode: String
    public var isIndia: Bool
    public var tagline: String, description: String, longDescription: String, bestSeason: String
    /// Best months as numbers 1 to 12, in calendar order.
    public var months: [Int]
    /// Photo address (Unsplash). Empty means no photo; the app uses the bundled copy when there is one.
    public var image: String
    public var moods: [String]
    /// Optional trip guide (new places have it, older ones may not).
    public var guide: DestinationGuide
    /// Photo credit line for a photo that is not from Unsplash (author, licence, source). Empty for Unsplash photos.
    public var photoCredit: String
    public init(id: String, name: String, city: String = "", region: String = "", country: String, countryCode: String = "", isIndia: Bool = false, tagline: String = "",
                description: String = "", longDescription: String = "", bestSeason: String = "", months: [Int] = [], image: String = "", moods: [String] = [],
                guide: DestinationGuide = DestinationGuide(), photoCredit: String = "") {
        self.guide = guide; self.photoCredit = photoCredit
        self.id = id; self.name = name; self.city = city; self.region = region; self.country = country; self.countryCode = countryCode; self.isIndia = isIndia
        self.tagline = tagline; self.description = description; self.longDescription = longDescription; self.bestSeason = bestSeason; self.months = months; self.image = image; self.moods = moods
    }
}

/// One day of a sample itinerary: a short title and one plain paragraph.
public struct GuideDay: Equatable { public var title: String, text: String
    public init(title: String, text: String) { self.title = title; self.text = text } }

/// The trip-planning part of a place. Every field is optional, so places without a guide still work.
public struct DestinationGuide: Equatable {
    public var bestDays = "", budget = "", gettingAround = ""
    public var highlights: [String] = [], routes: [String] = [], bookAhead: [String] = [], food: [String] = []
    public var itinerary: [GuideDay] = []
    public init(bestDays: String = "", highlights: [String] = [], routes: [String] = [], bookAhead: [String] = [], budget: String = "", gettingAround: String = "", food: [String] = [], itinerary: [GuideDay] = []) {
        self.bestDays = bestDays; self.highlights = highlights; self.routes = routes; self.bookAhead = bookAhead; self.budget = budget; self.gettingAround = gettingAround; self.food = food; self.itinerary = itinerary
    }
    public var isEmpty: Bool { bestDays.isEmpty && highlights.isEmpty && routes.isEmpty && bookAhead.isEmpty && budget.isEmpty && gettingAround.isEmpty && food.isEmpty && itinerary.isEmpty }
}

/// One travel mood such as Romance. `description` is one plain line for the caption.
public struct DestinationMood: Equatable, Identifiable {
    public var id: String, label: String, description: String
    public init(id: String, label: String, description: String) { self.id = id; self.label = label; self.description = description }
}

/// Browsing and inspiration data for the Destinations screen and the seasonal guide. Same rules as Android's Destinations.kt.
public enum Destinations {
    public static let assetFolder = "destinations"
    public static let destinationsFile = "destinations.json", moodsFile = "moods.json"
    public static func imageFile(_ s: Destination) -> String { "img/\(s.id).jpg" }

    public enum Filter: String, CaseIterable {
        case all = "ALL", india = "INDIA", international = "INTERNATIONAL", thisMonth = "THIS_MONTH"
        public var label: String { switch self { case .all: return "All"; case .india: return "India"; case .international: return "International"; case .thisMonth: return "Best this month" } }
    }

    private static let monthNames = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"]

    /// 1 to 12 gives the English name. Anything else gives an empty text.
    public static func monthName(_ month: Int) -> String { (1...12).contains(month) ? monthNames[month - 1] : "" }
    public static func shortMonth(_ month: Int) -> String { String(monthName(month).prefix(3)) }

    /// "December" gives 12, "dec" gives 12, unknown gives nil.
    public static func monthNumber(_ name: String) -> Int? {
        let n = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if n.utf16.count < 3 { return nil }
        let i = monthNames.firstIndex { $0.lowercased() == n || (n.utf16.count == 3 && $0.lowercased().hasPrefix(n)) }
        return i.map { $0 + 1 }
    }

    // MARK: loading

    private static func s(_ o: [String: Any], _ k: String) -> String {
        switch o[k] {
        case let v as String: return v.trimmingCharacters(in: .whitespacesAndNewlines)
        case let v as NSNumber: return CFGetTypeID(v) == CFBooleanGetTypeID() ? (v.boolValue ? "true" : "false") : v.stringValue
        default: return ""
        }
    }

    private static func strings(_ v: Any?) -> [String] {
        ((v as? [Any]) ?? []).map { x -> String in
            switch x { case let t as String: return t.trimmingCharacters(in: .whitespacesAndNewlines)
            case let n as NSNumber: return CFGetTypeID(n) == CFBooleanGetTypeID() ? (n.boolValue ? "true" : "false") : n.stringValue
            default: return "" }
        }.filter { !$0.isEmpty }
    }

    private static func parseGuide(_ o: [String: Any]?) -> DestinationGuide {
        guard let o = o else { return DestinationGuide() }
        let days = ((o["itinerary"] as? [Any]) ?? []).compactMap { x -> GuideDay? in
            guard let d = x as? [String: Any] else { return nil }
            let g = GuideDay(title: s(d, "title"), text: s(d, "text"))
            return g.text.isEmpty ? nil : g
        }
        return DestinationGuide(bestDays: s(o, "bestDays"), highlights: strings(o["highlights"]), routes: strings(o["routes"]), bookAhead: strings(o["bookAhead"]),
                                budget: s(o, "budget"), gettingAround: s(o, "gettingAround"), food: strings(o["food"]), itinerary: days)
    }

    /// Reads the bundled JSON text. Entries without a name, id or country are skipped. Never throws.
    public static func parse(_ json: String) -> [Destination] {
        guard let arr = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [Any] else { return [] }
        var out: [Destination] = []
        for item in arr {
            guard let o = item as? [String: Any] else { continue }
            let name = s(o, "name"), country = s(o, "country"), id = s(o, "id")
            if name.isEmpty || country.isEmpty || id.isEmpty { continue }
            let ms = (o["months"] as? [Any]) ?? []
            let months = Array(Set(ms.compactMap { m -> Int? in
                if let t = m as? String { return monthNumber(t) }
                if let n = m as? NSNumber, CFGetTypeID(n) != CFBooleanGetTypeID() { return monthNumber(n.stringValue) }
                return nil
            })).sorted()
            var moods: [String] = []
            for m in (o["moods"] as? [Any]) ?? [] {
                let t = ((m as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                if !t.isEmpty && !moods.contains(t) { moods.append(t) }
            }
            let isIndia: Bool = {
                if let b = o["isIndia"] as? NSNumber, CFGetTypeID(b) == CFBooleanGetTypeID() { return b.boolValue }
                if let t = o["isIndia"] as? String { return t.lowercased() == "true" }
                return false
            }()
            out.append(Destination(id: id, name: name, city: s(o, "city"), region: s(o, "region"), country: country, countryCode: s(o, "countryCode").uppercased(), isIndia: isIndia,
                                   tagline: s(o, "tagline"), description: s(o, "description"), longDescription: s(o, "longDescription"), bestSeason: s(o, "bestSeason"),
                                   months: months, image: s(o, "image"), moods: moods,
                                   guide: parseGuide(o["guide"] as? [String: Any]), photoCredit: s(o, "photoCredit")))
        }
        return ordered(out)
    }

    private static func lessU16(_ a: String, _ b: String) -> Bool { a.utf16.lexicographicallyPrecedes(b.utf16) }

    /// Stable order: India first, then by name (accents ignored), then by id.
    public static func ordered(_ list: [Destination]) -> [Destination] {
        let keyed = list.enumerated().map { (i: $0.offset, d: $0.element, f: fold($0.element.name)) }
        return keyed.sorted { a, b in
            if a.d.isIndia != b.d.isIndia { return a.d.isIndia }
            if a.f != b.f { return lessU16(a.f, b.f) }
            if a.d.id != b.d.id { return lessU16(a.d.id, b.d.id) }
            return a.i < b.i
        }.map { $0.d }
    }

    // MARK: search

    /// Lower case, with accents removed: "Île" and "ile" match.
    public static func fold(_ s: String) -> String {
        let kept = s.decomposedStringWithCanonicalMapping.unicodeScalars.filter { $0.properties.generalCategory != .nonspacingMark }
        // letters that do not split into base + accent are mapped by hand, exactly as Android does (after lower case and trim)
        return String(String.UnicodeScalarView(kept)).lowercased().trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "ø", with: "o").replacingOccurrences(of: "ð", with: "d").replacingOccurrences(of: "đ", with: "d")
            .replacingOccurrences(of: "ı", with: "i").replacingOccurrences(of: "ł", with: "l").replacingOccurrences(of: "æ", with: "ae").replacingOccurrences(of: "ß", with: "ss")
    }

    /// Every word you type must appear in the name, city, region, country or tagline. An empty search gives everything.
    public static func search(_ list: [Destination], _ query: String) -> [Destination] {
        let words = fold(query).components(separatedBy: .whitespacesAndNewlines).filter { !$0.isEmpty }
        if words.isEmpty { return list }
        return list.filter { d in
            let hay = fold("\(d.name) \(d.city) \(d.region) \(d.country) \(d.tagline)")
            return words.allSatisfy { hay.range(of: $0) != nil }
        }
    }

    // MARK: continents

    private static let continentTable: [String: String] = {
        var m: [String: String] = [:]
        for (codes, name) in [("AT BE CH CZ DE DK ES FR GB GR HR HU IE IS IT MC NL NO PL PT SE", "Europe"), ("BT CN HK IN ID JP KH KR LK MV MY NP PH SG TH TW VN", "Asia"),
                              ("AE JO OM TR", "Middle East"), ("EG KE MA MU NA SC TZ ZA ZM", "Africa"), ("AR BR CA CL CO CR EC MX PE US", "Americas"), ("AU FJ NZ PF", "Oceania")] {
            for c in codes.split(separator: " ") { m[String(c)] = name }
        }
        return m
    }()
    public static let continents = ["Europe", "Asia", "Middle East", "Africa", "Americas", "Oceania"]

    /// The area of the world for a country code. "Other" for a code that is not in the small table.
    public static func continent(_ countryCode: String) -> String { continentTable[countryCode.uppercased()] ?? "Other" }
    public static func inContinent(_ list: [Destination], _ continent: String) -> [Destination] { list.filter { self.continent($0.countryCode) == continent } }

    // MARK: filters and seasons

    public static func bestIn(_ list: [Destination], _ month: Int) -> [Destination] { list.filter { $0.months.contains(month) } }

    public static func filter(_ list: [Destination], _ f: Filter, _ month: Int) -> [Destination] {
        switch f {
        case .all: return list
        case .india: return list.filter { $0.isIndia }
        case .international: return list.filter { !$0.isIndia }
        case .thisMonth: return bestIn(list, month)
        }
    }

    // MARK: moods and wishlist

    /// Reads moods.json. Entries without an id or label are skipped. Never throws.
    public static func parseMoods(_ json: String) -> [DestinationMood] {
        guard let arr = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [Any] else { return [] }
        var out: [DestinationMood] = []
        for item in arr {
            guard let o = item as? [String: Any] else { continue }
            let id = s(o, "id"), label = s(o, "label")
            if id.isEmpty || label.isEmpty || out.contains(where: { $0.id == id }) { continue }
            out.append(DestinationMood(id: id, label: label, description: s(o, "description")))
        }
        return out
    }

    public static func byMood(_ list: [Destination], _ moodId: String) -> [Destination] { list.filter { $0.moods.contains(moodId) } }

    /// Every browsing filter in one go: the quick filter, the area, the mood (empty means any), the words typed,
    /// and "only these ids" for the wishlist (nil means not limited). Order of `list` is kept.
    public static func browse(_ list: [Destination], filter f: Filter, month: Int, area: String = "", mood: String = "", query: String = "", onlyIds: [String]? = nil) -> [Destination] {
        var l = filter(list, f, month)
        if !area.isEmpty { l = inContinent(l, area) }
        if !mood.isEmpty { l = byMood(l, mood) }
        if let ids = onlyIds { let keep = Set(ids); l = l.filter { keep.contains($0.id) } }
        return search(l, query)
    }

    /// Plain text for sharing the wishlist. Empty list gives an empty text.
    public static func wishlistShareText(_ names: [String]) -> String {
        if names.isEmpty { return "" }
        return (["My travel wishlist:"] + names.map { "- \($0)" }).joined(separator: "\n")
    }

    /// Short text such as "Dec to Apr" or "Apr, Jun to Aug". "All year" when every month is listed.
    public static func bestLabel(_ d: Destination) -> String {
        let m = d.months
        if m.isEmpty { return "" }
        if m.count == 12 { return "All year" }
        var runs: [[Int]] = []
        for x in m { if let last = runs.last?.last, last == x - 1 { runs[runs.count - 1].append(x) } else { runs.append([x]) } }
        if runs.count > 1, runs.first!.first == 1, runs.last!.last == 12 {
            let first = runs.removeFirst(); runs[runs.count - 1].append(contentsOf: first)
        }
        return runs.map { r in r.count == 1 ? shortMonth(r[0]) : "\(shortMonth(r.first!)) to \(shortMonth(r.last!))" }.joined(separator: ", ")
    }

    /// One quiet line for the seasonal guide. It is about planning, not about the weather.
    public static func monthNote(_ month: Int) -> String {
        switch month {
        case 1: return "A new year. A good time to start dreaming about the trips ahead."
        case 2: return "A short month, and a good one to book spring and summer trips."
        case 3: return "Spring is coming. Many people plan their summer holidays now."
        case 4: return "A busy time for travel plans. Book early for the places you love."
        case 5: return "The start of the summer holiday season for many families."
        case 6: return "School holidays begin for many. Popular places fill up, so ask early."
        case 7: return "Mid-year. Good time to plan autumn and winter trips."
        case 8: return "Late summer. Start thinking about the festive season trips."
        case 9: return "A calm month to plan. Many autumn journeys begin about now."
        case 10: return "Festive travel is close. The best rooms and guides go early."
        case 11: return "Year-end trips are being booked now. Plan before the rush."
        case 12: return "The holiday season. Good to book early, and to keep some days free."
        default: return ""
        }
    }

    /// Countries that have a bundled sample plan in the Android Trip planner (a plan is offered only for these).
    public static let plannerCountries: Set<String> = ["ae", "at", "au", "ch", "cz", "de", "es", "fr", "gb", "gr", "id", "in", "it", "jp", "kr", "lk", "mv", "my", "nz", "pt", "sg", "th", "tr", "us", "vn"]

    /// The Trip planner country code for this place, only when a bundled plan exists.
    public static func plannerIso(_ d: Destination) -> String? {
        let c = d.countryCode.lowercased()
        return c.utf16.count == 2 && plannerCountries.contains(c) ? c : nil
    }

    public static func byId(_ list: [Destination], _ id: String) -> Destination? { list.first { $0.id == id } }

    /// Plain text for the Share button.
    public static func shareText(_ d: Destination) -> String {
        var lines = ["\(d.name), \(d.country)"]
        if !d.tagline.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { lines.append(d.tagline) }
        if !d.months.isEmpty { lines.append("Best time to go: \(bestLabel(d))") }
        return lines.joined(separator: "\n")
    }
}
