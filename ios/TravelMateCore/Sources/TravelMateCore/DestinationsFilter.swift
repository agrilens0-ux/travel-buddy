import Foundation

// Port of the guide model and the filter and tag rules of Android's logic/Destinations.kt (docs/ios/destinations-vectors.json keys filterTags and filterCombos).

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

extension Destinations {
    public static let tagsFile = "destination-tags.json"

    static func str(_ o: [String: Any], _ k: String) -> String { ((o[k] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines) }
    static func strings(_ a: Any?) -> [String] {
        ((a as? [Any]) ?? []).map { x -> String in
            switch x { case let t as String: return t.trimmingCharacters(in: .whitespacesAndNewlines)
            case let n as NSNumber: return CFGetTypeID(n) == CFBooleanGetTypeID() ? (n.boolValue ? "true" : "false") : n.stringValue
            default: return "" }
        }.filter { !$0.isEmpty }
    }

    static func parseGuide(_ o: [String: Any]?) -> DestinationGuide {
        guard let o = o else { return DestinationGuide() }
        let days: [GuideDay] = ((o["itinerary"] as? [Any]) ?? []).compactMap { x in (x as? [String: Any]).map { GuideDay(title: str($0, "title"), text: str($0, "text")) } }.filter { !$0.text.isEmpty }
        return DestinationGuide(bestDays: str(o, "bestDays"), highlights: strings(o["highlights"]), routes: strings(o["routes"]), bookAhead: strings(o["bookAhead"]), budget: str(o, "budget"),
                                gettingAround: str(o, "gettingAround"), food: strings(o["food"]), itinerary: days)
    }

    public enum TravelType: String, CaseIterable { case FAMILY, COUPLE
        public var label: String { self == .FAMILY ? "Family" : "Couple" } }
    public enum BudgetBand: String, CaseIterable { case BUDGET, MID_RANGE, LUXURY
        public var label: String { switch self { case .BUDGET: return "Budget"; case .MID_RANGE: return "Mid-range"; case .LUXURY: return "Luxury" } } }
    public enum Stay: String, CaseIterable { case WEEKEND, SHORT, LONG
        public var label: String { switch self { case .WEEKEND: return "Weekend"; case .SHORT: return "3-5 days"; case .LONG: return "7-10 days" } } }
    public enum Experience: String, CaseIterable { case ADVENTURE, BEACHES, NATURE, SHOPPING, CULTURE
        public var label: String { switch self { case .ADVENTURE: return "Adventure"; case .BEACHES: return "Beaches"; case .NATURE: return "Nature"; case .SHOPPING: return "Shopping"; case .CULTURE: return "Culture" } } }

    /// Reads destination-tags.json: {"tags": {"place-id": ["adventure", "beaches", ...]}}. Never throws.
    public static func parseTags(_ json: String) -> [String: Set<String>] {
        guard let root = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any], let tags = root["tags"] as? [String: Any] else { return [:] }
        var out: [String: Set<String>] = [:]
        for (id, v) in tags { out[id] = Set(strings(v).map { $0.lowercased() }) }
        return out
    }

    /// The places with their extra tags set (places not in the map keep none).
    public static func withTags(_ list: [Destination], _ tags: [String: Set<String>]) -> [Destination] {
        list.map { d in var c = d; if let t = tags[d.id] { c.tags = t }; return c }
    }

    public static func travelTypes(_ d: Destination) -> Set<TravelType> {
        var s = Set<TravelType>(); if d.moods.contains("family") { s.insert(.FAMILY) }; if d.moods.contains("romance") { s.insert(.COUPLE) }; return s
    }

    public static func experiences(_ d: Destination) -> Set<Experience> {
        var s = Set<Experience>()
        if d.moods.contains("culture") { s.insert(.CULTURE) }
        if d.moods.contains("wild") || d.tags.contains("nature") { s.insert(.NATURE) }
        if d.tags.contains("adventure") { s.insert(.ADVENTURE) }
        if d.tags.contains("beaches") { s.insert(.BEACHES) }
        if d.tags.contains("shopping") { s.insert(.SHOPPING) }
        return s
    }

    /// The bands named at the start of the budget text, as a range: "Budget to mid-range" gives BUDGET and MID_RANGE. Empty when there is no budget text.
    public static func budgetBands(_ budgetText: String) -> Set<BudgetBand> {
        var head = budgetText; if let i = head.firstIndex(of: ".") { head = String(head[..<i]) }; if let i = head.firstIndex(of: ",") { head = String(head[..<i]) }
        head = head.lowercased()
        let ns = head as NSString
        let re = try! NSRegularExpression(pattern: "budget|mid-range|high")
        let hits = re.matches(in: head, range: NSRange(location: 0, length: ns.length)).map { m -> Int in switch ns.substring(with: m.range) { case "budget": return 0; case "mid-range": return 1; default: return 2 } }
        guard let lo = hits.min(), let hi = hits.max() else { return [] }
        return Set(BudgetBand.allCases.enumerated().filter { $0.offset >= lo && $0.offset <= hi }.map { $0.element })
    }

    /// "Budget", "Mid-range" or "Budget to Mid-range": the plain label of a band set, empty for none.
    public static func budgetLabel(_ bands: Set<BudgetBand>) -> String {
        let s = BudgetBand.allCases.filter { bands.contains($0) }
        return s.isEmpty ? "" : (s.count == 1 ? s[0].label : "\(s.first!.label) to \(s.last!.label)")
    }

    /// The headline stay in days from guide.bestDays, such as 4...5, or nil.
    public static func stayDays(_ bestDays: String) -> ClosedRange<Int>? {
        let ns = bestDays as NSString
        guard let re = try? NSRegularExpression(pattern: "(\\d+)(?:\\s+to\\s+(\\d+))?\\s+days?"), let m = re.firstMatch(in: bestDays, range: NSRange(location: 0, length: ns.length)),
              let lo = Int(ns.substring(with: m.range(at: 1))) else { return nil }
        let hi = m.range(at: 2).location == NSNotFound ? lo : (Int(ns.substring(with: m.range(at: 2))) ?? lo)
        return (1...60).contains(lo) && hi >= lo ? lo...hi : nil
    }

    /// "4 to 5 days", "3 days", or empty when the guide has no number.
    public static func stayLabel(_ bestDays: String) -> String {
        guard let r = stayDays(bestDays) else { return "" }
        return r.lowerBound == r.upperBound ? "\(r.lowerBound) days" : "\(r.lowerBound) to \(r.upperBound) days"
    }

    public static func stays(_ bestDays: String) -> Set<Stay> {
        guard let r = stayDays(bestDays) else { return [] }
        func overlaps(_ a: Int, _ b: Int) -> Bool { r.lowerBound <= b && r.upperBound >= a }
        var s = Set<Stay>(); if overlaps(1, 3) { s.insert(.WEEKEND) }; if overlaps(3, 5) { s.insert(.SHORT) }; if overlaps(7, 10) { s.insert(.LONG) }; return s
    }

    /// Everything the Filter sheet can set. An empty set or "" means "any". Selections inside one group are OR, groups are AND.
    public struct PlaceFilter: Equatable {
        public var quick: Filter = .all
        public var wishlistOnly = false
        public var area = ""
        public var countries: Set<String> = []
        public var travel: Set<TravelType> = []
        public var budget: Set<BudgetBand> = []
        public var duration: Set<Stay> = []
        public var experience: Set<Experience> = []
        public var month = 0
        public var moods: Set<String> = []
        public init(quick: Filter = .all, wishlistOnly: Bool = false, area: String = "", countries: Set<String> = [], travel: Set<TravelType> = [], budget: Set<BudgetBand> = [],
                    duration: Set<Stay> = [], experience: Set<Experience> = [], month: Int = 0, moods: Set<String> = []) {
            self.quick = quick; self.wishlistOnly = wishlistOnly; self.area = area; self.countries = countries; self.travel = travel; self.budget = budget
            self.duration = duration; self.experience = experience; self.month = month; self.moods = moods
        }
        /// How many separate filters are on (the quick chip All counts as none).
        public var activeCount: Int {
            [quick != .all, wishlistOnly, !area.isEmpty, !countries.isEmpty, !travel.isEmpty, !budget.isEmpty, !duration.isEmpty, !experience.isEmpty, month != 0, !moods.isEmpty].filter { $0 }.count
        }
        /// How many of those are set in the Filter sheet (everything but the quick chips and wishlist).
        public var sheetCount: Int { activeCount - (quick != .all ? 1 : 0) - (wishlistOnly ? 1 : 0) }

        public func toJson() -> String {
            let o: [String: Any] = ["quick": quick.rawValue, "wishlistOnly": wishlistOnly, "area": area, "countries": countries.sorted(), "travel": travel.map { $0.rawValue }.sorted(),
                                    "budget": budget.map { $0.rawValue }.sorted(), "duration": duration.map { $0.rawValue }.sorted(), "experience": experience.map { $0.rawValue }.sorted(), "month": month, "moods": moods.sorted()]
            guard let d = try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys]) else { return "{}" }
            return String(decoding: d, as: UTF8.self)
        }

        /// Reads what `toJson` wrote. Anything unreadable gives the default (no filters).
        public static func fromJson(_ text: String?) -> PlaceFilter {
            guard let text = text, let o = (try? JSONSerialization.jsonObject(with: Data(text.utf8))) as? [String: Any] else { return PlaceFilter() }
            func set<E: RawRepresentable & Hashable>(_ k: String, _: E.Type) -> Set<E> where E.RawValue == String { Set(Destinations.strings(o[k]).compactMap { E(rawValue: $0) }) }
            let area = Destinations.str(o, "area"), month = (o["month"] as? NSNumber)?.intValue ?? 0
            return PlaceFilter(quick: Filter(rawValue: (o["quick"] as? String) ?? "") ?? .all, wishlistOnly: (o["wishlistOnly"] as? NSNumber)?.boolValue ?? false,
                               area: Destinations.continents.contains(area) ? area : "", countries: Set(Destinations.strings(o["countries"]).map { $0.uppercased() }),
                               travel: set("travel", TravelType.self), budget: set("budget", BudgetBand.self), duration: set("duration", Stay.self), experience: set("experience", Experience.self),
                               month: (1...12).contains(month) ? month : 0, moods: Set(Destinations.strings(o["moods"])))
        }
    }

    /// True when the place passes every filter. `nowMonth` is only used by the quick chip "Best this month". `wishIds` only when wishlistOnly.
    public static func matches(_ d: Destination, _ f: PlaceFilter, nowMonth: Int, wishIds: Set<String> = []) -> Bool {
        if f.quick == .india && !d.isIndia { return false }
        if f.quick == .international && d.isIndia { return false }
        if f.quick == .thisMonth && !d.months.contains(nowMonth) { return false }
        if f.wishlistOnly && !wishIds.contains(d.id) { return false }
        if !f.area.isEmpty && continent(d.countryCode) != f.area { return false }
        if !f.countries.isEmpty && !f.countries.contains(d.countryCode) { return false }
        if !f.travel.isEmpty && travelTypes(d).isDisjoint(with: f.travel) { return false }
        if !f.budget.isEmpty && budgetBands(d.guide.budget).isDisjoint(with: f.budget) { return false }
        if !f.duration.isEmpty && stays(d.guide.bestDays).isDisjoint(with: f.duration) { return false }
        if !f.experience.isEmpty && experiences(d).isDisjoint(with: f.experience) { return false }
        if f.month != 0 && !d.months.contains(f.month) { return false }
        if !f.moods.isEmpty && Set(d.moods).isDisjoint(with: f.moods) { return false }
        return true
    }

    /// The full browse used by the Places page: the filter sheet, the quick chips, the wishlist and the typed words. Order of `list` is kept.
    public static func browse(_ list: [Destination], _ f: PlaceFilter, nowMonth: Int, query: String = "", wishIds: [String] = []) -> [Destination] {
        let ids = Set(wishIds)
        return search(list.filter { matches($0, f, nowMonth: nowMonth, wishIds: ids) }, query)
    }

    /// Countries that have at least one place, as code to name, sorted by name (accents ignored).
    public static func countries(_ list: [Destination]) -> [(code: String, name: String)] {
        var seen = Set<String>(), out: [(code: String, name: String)] = []
        for d in list where seen.insert(d.countryCode + "|" + d.country).inserted { out.append((d.countryCode, d.country)) }
        return out.enumerated().sorted { let a = fold($0.element.name), b = fold($1.element.name); return a != b ? lessU16(a, b) : $0.offset < $1.offset }.map { $0.element }
    }

    /// Why there is no visa filter. Shown instead of invented rules.
    public static let visaNote = "Visa rules: check the official embassy site"
}
