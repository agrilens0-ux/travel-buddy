import Foundation

/// Trip Planner: curated day-by-day itineraries that are bundled in the app, so they work with no internet.
/// The plan text and prices live in docs/ios/planner-plans.json, which the Android tests write from TripPlanner.kt, so both apps show the same plans.
/// They are written by hand from general travel knowledge. They are NOT live internet data. Prices are rough mid-range estimates in US dollars.
public struct TripPlanner {
    public static let minDays = 1
    public static let maxDays = 14

    /// Rough cost for one person for one day, in US dollars.
    public struct Cost: Equatable {
        public var stay, food, transport, activities: Double
        public init(stay: Double, food: Double, transport: Double, activities: Double) { self.stay = stay; self.food = food; self.transport = transport; self.activities = activities }
        public var total: Double { stay + food + transport + activities }
        public static func + (a: Cost, b: Cost) -> Cost { Cost(stay: a.stay + b.stay, food: a.food + b.food, transport: a.transport + b.transport, activities: a.activities + b.activities) }
        public static let zero = Cost(stay: 0, food: 0, transport: 0, activities: 0)
    }

    public struct Day: Equatable {
        public var title, morning, afternoon, evening: String
        public var cost: Cost
        public init(title: String, morning: String, afternoon: String, evening: String, cost: Cost) { self.title = title; self.morning = morning; self.afternoon = afternoon; self.evening = evening; self.cost = cost }
    }

    public struct Itinerary: Equatable {
        public var country, title, bestFor: String
        public var days: [Day]
        public var tips: [String]
        public var source: String
        public var lastChecked: String
    }

    public struct Thing: Equatable {
        public var name: String
        public var category: String      // "Sights", "Food", "Nature", "Culture", "Fun" or "Shopping"
        public var costUsd: Double
        public var note: String
    }

    public struct Estimate: Equatable { public var perDayUsd, totalUsd: Double; public var byGroup: Cost; public var travellers: Int }

    public private(set) var itineraries: [Itinerary] = []
    public private(set) var things: [String: [Thing]] = [:]
    public private(set) var honestNote = ""
    public private(set) var tripTypes: [String] = []
    public private(set) var budgets: [String] = []

    public init() {}

    /// Reads the bundled plans (docs/ios/planner-plans.json). Returns an empty planner if the data is damaged, never crashes.
    public init(json: Data) {
        guard let o = (try? JSONSerialization.jsonObject(with: json)) as? [String: Any] else { return }
        func num(_ v: Any?) -> Double { (v as? NSNumber)?.doubleValue ?? 0 }
        honestNote = o["honestNote"] as? String ?? ""
        tripTypes = o["tripTypes"] as? [String] ?? []; budgets = o["budgets"] as? [String] ?? []
        for p in (o["itineraries"] as? [[String: Any]]) ?? [] {
            guard let country = p["country"] as? String, let title = p["title"] as? String else { continue }
            let days: [Day] = ((p["days"] as? [[String: Any]]) ?? []).map { d in
                Day(title: d["title"] as? String ?? "", morning: d["morning"] as? String ?? "", afternoon: d["afternoon"] as? String ?? "", evening: d["evening"] as? String ?? "",
                    cost: Cost(stay: num(d["stay"]), food: num(d["food"]), transport: num(d["transport"]), activities: num(d["activities"])))
            }
            itineraries.append(Itinerary(country: country, title: title, bestFor: p["bestFor"] as? String ?? "", days: days, tips: p["tips"] as? [String] ?? [],
                                         source: p["source"] as? String ?? honestNote, lastChecked: p["lastChecked"] as? String ?? ""))
        }
        for (iso, list) in (o["things"] as? [String: [[String: Any]]]) ?? [:] {
            things[iso] = list.map { Thing(name: $0["name"] as? String ?? "", category: $0["category"] as? String ?? "", costUsd: num($0["costUsd"]), note: $0["note"] as? String ?? "") }
        }
    }

    // MARK: queries

    public func countries() -> [String] { itineraries.map { $0.country } }
    public func has(_ iso: String?) -> Bool { guard let iso else { return false }; let l = iso.lowercased(); return itineraries.contains { $0.country == l } }
    public func thingsToDo(_ iso: String) -> [Thing] { things[iso.lowercased()] ?? [] }

    /// The bundled plan for `iso`, cut or extended to `days` days. Nil when there is no plan for the country.
    public func forCountry(_ iso: String, days: Int) -> Itinerary? {
        let code = iso.lowercased()
        guard var base = itineraries.first(where: { $0.country == code }) else { return nil }
        let n = min(max(days, Self.minDays), Self.maxDays)
        if n <= base.days.count { base.days = Array(base.days.prefix(n)); return base }
        let avg = Self.averageCost(base)
        let spare = things[base.country] ?? []
        let have = base.days.count
        for i in have..<n {
            let pick = spare.isEmpty ? "something you liked" : spare[(i - have) % spare.count].name
            base.days.append(Day(title: "Day \(i + 1): free day", morning: "Slow start. Revisit a place you liked.", afternoon: "Try: \(pick).", evening: "Relax and eat somewhere local.", cost: avg))
        }
        return base
    }

    static func averageCost(_ p: Itinerary) -> Cost {
        let n = Double(max(p.days.count, 1))
        let sum = p.days.reduce(Cost.zero) { $0 + $1.cost }
        return Cost(stay: sum.stay / n, food: sum.food / n, transport: sum.transport / n, activities: sum.activities / n)
    }

    /// Cost for one person for the whole plan.
    public static func perPerson(_ plan: Itinerary) -> Cost { plan.days.reduce(Cost.zero) { $0 + $1.cost } }

    /// Total for the group. Rooms are shared: from the 2nd traveller on, the stay part counts at 60 percent.
    public static func totalEstimate(_ plan: Itinerary, travellers: Int) -> Estimate {
        let n = min(max(travellers, 1), 20)
        let one = perPerson(plan)
        let stayFactor = 1.0 + Double(n - 1) * 0.6
        let group = Cost(stay: one.stay * stayFactor, food: one.food * Double(n), transport: one.transport * Double(n), activities: one.activities * Double(n))
        let d = Double(max(plan.days.count, 1))
        return Estimate(perDayUsd: group.total / d, totalUsd: group.total, byGroup: group, travellers: n)
    }

    /// Converts US dollars to `to` using rates (units per 1 USD). Nil when the currency is unknown.
    public static func convert(_ usd: Double, to: String, rates: [String: Double]) -> Double? {
        if to.caseInsensitiveCompare("USD") == .orderedSame { return usd }
        var r = rates
        if r["USD"] == nil { r["USD"] = 1.0 }
        return CurrencyLogic.convert(usd, from: "USD", to: to, rates: r)
    }

    /// "$1,234" for whole dollars, "$12.50" otherwise: what the Android screen shows for dollar amounts.
    public static func usdText(_ v: Double) -> String {
        let t = "$" + CurrencyLogic.format(v, code: "USD")
        if let r = t.range(of: ".00") { return String(t[..<r.lowerBound]) }
        return t
    }

    /// Text for the AI "make it fit me" request. Only generic trip facts, nothing personal.
    public static func aiRequest(iso: String, countryName: String, days: Int, travellers: Int, tripType: String, budget: String) -> String {
        "Plan a \(days)-day trip to \(countryName) for \(travellers) traveller(s).\n" +
        "Trip type: \(tripType). Budget level: \(budget).\n" +
        "Give a day-by-day plan (morning, afternoon, evening), what to do, rough daily costs in US dollars, and three short tips.\n" +
        "Keep it short and plain. Say clearly that prices are estimates."
    }

    /// The system prompt the planner sends with the AI request (same words as Android).
    public static let aiSystem = "You are a careful travel planner. You are given only a country, number of days, number of travellers, trip type and budget level. " +
        "Reply in plain simple English with short sentences. Use headings 'Day 1', 'Day 2' and so on, with morning, afternoon and evening lines. " +
        "Give rough costs in US dollars and clearly say they are estimates that can be wrong. Do not invent exact opening hours or prices."
}

/// A plan the user saved: either the bundled one (a text copy) or an AI answer.
public struct SavedPlan: Equatable, Identifiable {
    public var id: Int64
    public var country, title: String
    public var days, travellers: Int
    public var ai: Bool
    public var text: String
    public var savedAt: Int64
    public init(id: Int64, country: String, title: String, days: Int, travellers: Int, ai: Bool, text: String, savedAt: Int64) {
        self.id = id; self.country = country; self.title = title; self.days = days; self.travellers = travellers; self.ai = ai; self.text = text; self.savedAt = savedAt
    }
}

/// Pure list logic plus JSON (same keys as Android: id, c, t, d, n, ai, x, at), so it is unit-tested. The app's SavedPlansStore does the disk part.
public enum PlannerStore {
    public static let max = 50

    public static func encode(_ list: [SavedPlan]) -> String {
        let a: [[String: Any]] = list.map { ["id": $0.id, "c": $0.country, "t": $0.title, "d": $0.days, "n": $0.travellers, "ai": $0.ai, "x": $0.text, "at": $0.savedAt] }
        guard let d = try? JSONSerialization.data(withJSONObject: a, options: [.withoutEscapingSlashes]) else { return "[]" }
        return String(decoding: d, as: UTF8.self)
    }

    /// Never throws: damaged or empty text gives an empty list, and bad entries are skipped.
    public static func decode(_ s: String?) -> [SavedPlan] {
        guard let s, !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, let a = (try? JSONSerialization.jsonObject(with: Data(s.utf8))) as? [Any] else { return [] }
        return a.compactMap { e in
            guard let o = e as? [String: Any], let id = (o["id"] as? NSNumber)?.int64Value, let c = o["c"] as? String, let t = o["t"] as? String,
                  let d = (o["d"] as? NSNumber)?.intValue, let n = (o["n"] as? NSNumber)?.intValue, let x = o["x"] as? String else { return nil }
            return SavedPlan(id: id, country: c, title: t, days: d, travellers: n, ai: (o["ai"] as? NSNumber)?.boolValue ?? false, text: x, savedAt: (o["at"] as? NSNumber)?.int64Value ?? 0)
        }
    }

    /// Adds a plan, newest first, and keeps at most `max`. The id is made unique here.
    public static func add(_ list: [SavedPlan], _ p: SavedPlan) -> [SavedPlan] {
        var q = p
        q.id = Swift.max(p.id, (list.map { $0.id }.max() ?? 0) + 1)
        return Array(([q] + list).prefix(max))
    }

    public static func delete(_ list: [SavedPlan], _ id: Int64) -> [SavedPlan] { list.filter { $0.id != id } }
}

/// Plain text copy of a plan, so a saved plan can be reopened offline exactly as it was.
public enum PlanText {
    public static func render(_ p: TripPlanner.Itinerary, travellers: Int, usd: (Double) -> String) -> String {
        var s = ""
        func line(_ t: String = "") { s += t + "\n" }
        line(p.title); line("Best for: \(p.bestFor)"); line()
        for (i, d) in p.days.enumerated() {
            line("Day \(i + 1): \(d.title)")
            line("Morning: \(d.morning)"); line("Afternoon: \(d.afternoon)"); line("Evening: \(d.evening)")
            line("About \(usd(d.cost.total)) per person"); line()
        }
        let e = TripPlanner.totalEstimate(p, travellers: travellers)
        line("Estimated total for \(travellers): \(usd(e.totalUsd))")
        if !p.tips.isEmpty { line(); line("Tips"); for t in p.tips { line("- \(t)") } }
        line(); s += p.source
        return s
    }
}
