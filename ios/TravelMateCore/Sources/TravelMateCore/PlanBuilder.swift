import Foundation

/// Builds the editable trip plan shown by the Planner from the user's preferences, on top of the bundled TripPlanner data (port of Android logic/PlanBuilder.kt).
/// TripPlanner itself is not changed. Preferences only choose WHICH of the existing stops to show and add notes. Costs stay the bundled mid-range ESTIMATES.
public enum PlanBuilder {
    public enum Pace: String, CaseIterable { case RELAXED, BALANCED, PACKED
        public var label: String { switch self { case .RELAXED: return "Relaxed"; case .BALANCED: return "Balanced"; case .PACKED: return "Packed" } } }
    public enum Transport: String, CaseIterable { case PUBLIC, TAXI, CAR
        public var label: String { switch self { case .PUBLIC: return "Public transport"; case .TAXI: return "Taxi"; case .CAR: return "Rental car" } }
        public var by: String { switch self { case .PUBLIC: return "public transport"; case .TAXI: return "taxi"; case .CAR: return "rental car" } } }
    public enum Food: String, CaseIterable { case VEG, JAIN, INDIAN, LOCAL
        public var label: String { switch self { case .VEG: return "Vegetarian"; case .JAIN: return "Jain"; case .INDIAN: return "Indian"; case .LOCAL: return "Local" } } }
    public enum Interest: String, CaseIterable { case SIGHTSEEING, SHOPPING, FOOD, NATURE, NIGHTLIFE, MEETINGS
        public var label: String { switch self { case .SIGHTSEEING: return "Sightseeing"; case .SHOPPING: return "Shopping"; case .FOOD: return "Food"; case .NATURE: return "Nature"; case .NIGHTLIFE: return "Nightlife"; case .MEETINGS: return "Meetings" } }
        /// The categories of the bundled "things to do" list this interest asks for.
        public var cats: Set<String> { switch self { case .SIGHTSEEING: return ["Sights", "Culture"]; case .SHOPPING: return ["Shopping"]; case .FOOD: return ["Food"]; case .NATURE: return ["Nature"]; case .NIGHTLIFE: return ["Fun"]; case .MEETINGS: return [] } } }
    public static let PURPOSES = ["Leisure", "Business", "Family"]
    public static let STAYS = ["Budget", "Mid-range", "Luxury"]

    public struct Prefs: Equatable {
        public var country: String
        public var cities: [String] = []
        public var start: Date? = nil, end: Date? = nil
        public var days = 5, adults = 1, children = 0
        public var purpose = PlanBuilder.PURPOSES[0]
        public var budgetUsd: Double? = nil
        public var budgetPerPerson = false
        public var stay = PlanBuilder.STAYS[1]
        public var food: Set<Food> = []
        public var pace = Pace.BALANCED
        public var interests: Set<Interest> = []
        public var transport = Transport.PUBLIC
        public init(country: String, cities: [String] = [], start: Date? = nil, end: Date? = nil, days: Int = 5, adults: Int = 1, children: Int = 0, purpose: String = PlanBuilder.PURPOSES[0], budgetUsd: Double? = nil,
                    budgetPerPerson: Bool = false, stay: String = PlanBuilder.STAYS[1], food: Set<Food> = [], pace: Pace = .BALANCED, interests: Set<Interest> = [], transport: Transport = .PUBLIC) {
            self.country = country; self.cities = cities; self.start = start; self.end = end; self.days = days; self.adults = adults; self.children = children; self.purpose = purpose; self.budgetUsd = budgetUsd
            self.budgetPerPerson = budgetPerPerson; self.stay = stay; self.food = food; self.pace = pace; self.interests = interests; self.transport = transport
        }
        public var travellers: Int { min(max(adults + children, 1), 20) }
        /// Days from the dates when both are set, else `days`. Always within the planner's limits.
        public var tripDays: Int {
            var n = days
            if let s = start, let e = end, e >= s { n = (utc.dateComponents([.day], from: utc.startOfDay(for: s), to: utc.startOfDay(for: e)).day ?? 0) + 1 }
            return min(max(n, TripPlanner.minDays), TripPlanner.maxDays)
        }
    }

    public static let utc: Calendar = { var c = Calendar(identifier: .gregorian); c.timeZone = TimeZone(identifier: "UTC")!; return c }()
    public static func addDays(_ d: Date, _ n: Int) -> Date { utc.date(byAdding: .day, value: n, to: d) ?? d }

    public struct Stop: Equatable { public var time: String, text: String, note: String, own: Bool
        public init(time: String, text: String, note: String = "", own: Bool = false) { self.time = time; self.text = text; self.note = note; self.own = own } }
    public struct PlanDay: Equatable { public var title: String; public var date: Date?; public var stops: [Stop]; public var costPerPersonUsd: Double; public var getAround: String
        public init(title: String, date: Date?, stops: [Stop], costPerPersonUsd: Double, getAround: String) { self.title = title; self.date = date; self.stops = stops; self.costPerPersonUsd = costPerPersonUsd; self.getAround = getAround } }
    public struct Built: Equatable { public var prefs: Prefs; public var title, bestFor: String; public var days: [PlanDay]; public var foodNotes, extras, tips: [String]; public var source: String }

    /// Stops per day: Relaxed drops the afternoon, Balanced shows morning, afternoon and evening, Packed adds one more thing from the bundled list.
    public static func build(_ p: Prefs, planner: TripPlanner) -> Built? {
        guard let it = planner.forCountry(p.country, days: p.tripDays) else { return nil }
        let wanted = Set(p.interests.flatMap { $0.cats })
        let things = planner.thingsToDo(p.country).enumerated().sorted { let a = wanted.contains($0.element.category) ? 1 : 0, b = wanted.contains($1.element.category) ? 1 : 0; return a != b ? a > b : $0.offset < $1.offset }.map { $0.element }
        var left = things
        var days: [PlanDay] = []
        for (i, d) in it.days.enumerated() {
            var stops = [Stop(time: "Morning", text: d.morning)]
            if p.pace != .RELAXED { stops.append(Stop(time: "Afternoon", text: d.afternoon)) }
            stops.append(Stop(time: "Evening", text: d.evening))
            // an extra is never something the plan already visits (checked against the whole plan's text)
            if p.pace == .PACKED, let idx = left.firstIndex(where: { t in !it.days.contains { x in [x.morning, x.afternoon, x.evening].contains { $0.range(of: t.name, options: .caseInsensitive) != nil } } }) {
                let t = left.remove(at: idx)
                stops.append(Stop(time: "Extra", text: "Also consider: \(t.name) (\(t.category)\(t.costUsd > 0 ? ", about $\(Int(t.costUsd))" : ", free or very cheap")). \(t.note)"))
            }
            days.append(PlanDay(title: d.title, date: p.start.map { addDays($0, i) }, stops: stops, costPerPersonUsd: d.cost.total, getAround: "Getting around: by \(p.transport.by)"))
        }
        let extras = left.map { t in "\(t.name): \(t.category), " + (t.costUsd <= 0 ? "free or very cheap" : "about $\(Int(t.costUsd))") + ". \(t.note)" }
        return Built(prefs: p, title: it.title, bestFor: it.bestFor, days: days, foodNotes: foodNotes(p, planner: planner), extras: extras, tips: it.tips, source: it.source + " Last checked \(it.lastChecked).")
    }

    /// Short notes from the food choices. Only things that are generally true or come from the bundled lists.
    public static func foodNotes(_ p: Prefs, planner: TripPlanner) -> [String] {
        var out: [String] = []
        if p.food.contains(.VEG) { out.append("Vegetarian: learn to say \"I am vegetarian\" (Translate > Phrases > Food). Ask what a dish is cooked with, stock and sauces may contain meat or fish.") }
        if p.food.contains(.JAIN) { out.append("Jain: ask for no onion, garlic or root vegetables and say so when you order. Few places outside India know the rules, so confirm every dish.") }
        if p.food.contains(.INDIAN) { out.append("Indian food: use Nearby > Indian food to find restaurants around you.") }
        if p.food.contains(.LOCAL) {
            let f = planner.thingsToDo(p.country).filter { $0.category == "Food" }
            out.append(f.isEmpty ? "Local food: ask your hotel for a busy local place." : "Local food to try: " + f.map { $0.name }.joined(separator: "; "))
        }
        return out
    }

    /// Estimated total for the whole group, built from the bundled costs. Children are counted like adults (the tables have no child prices).
    public static func estimate(_ b: Built, planner: TripPlanner) -> TripPlanner.Estimate? {
        guard let it = planner.forCountry(b.prefs.country, days: b.prefs.tripDays) else { return nil }
        return TripPlanner.totalEstimate(it, travellers: b.prefs.travellers)
    }

    /// "within" / "above" the user's budget, or nil when no budget was given.
    public static func budgetCheck(_ totalUsd: Double, _ p: Prefs) -> String? {
        guard let limit = p.budgetUsd else { return nil }
        let cap = p.budgetPerPerson ? limit * Double(p.travellers) : limit
        return totalUsd <= cap ? "The estimate is within your budget of $\(Int(cap))." : "The estimate is about $\(Int(totalUsd - cap)) above your budget of $\(Int(cap))."
    }

    // MARK: editing (pure, so it is tested)
    public static func removeStop(_ d: PlanDay, _ i: Int) -> PlanDay { guard d.stops.indices.contains(i) else { return d }; var c = d; c.stops.remove(at: i); return c }
    public static func moveStop(_ d: PlanDay, _ i: Int, _ by: Int) -> PlanDay {
        let j = i + by
        guard d.stops.indices.contains(i), d.stops.indices.contains(j) else { return d }
        var c = d; let s = c.stops.remove(at: i); c.stops.insert(s, at: j); return c
    }
    public static func setNote(_ d: PlanDay, _ i: Int, _ note: String) -> PlanDay { guard d.stops.indices.contains(i) else { return d }; var c = d; c.stops[i].note = note.trimmingCharacters(in: .whitespacesAndNewlines); return c }
    public static func addStop(_ d: PlanDay, _ text: String) -> PlanDay {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.isEmpty { return d }
        var c = d; c.stops.append(Stop(time: "Added", text: t, own: true)); return c
    }

    // MARK: output
    static func dateText(_ d: Date) -> String { let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = TimeZone(identifier: "UTC"); f.dateFormat = "EEE d MMM yyyy"; return f.string(from: d) }

    /// The plan with the user's edits, as sections for the PDF and as text for "Save offline".
    public static func sections(_ b: Built, days: [PlanDay], countryName: String, planner: TripPlanner, usd: (Double) -> String) -> [TripSheet.Section] {
        let p = b.prefs
        var out: [TripSheet.Section] = []
        var head: [String] = []
        head.append(countryName + (p.cities.isEmpty ? "" : ": " + p.cities.joined(separator: ", ")))
        if let s = p.start, let e = p.end { head.append("\(dateText(s)) to \(dateText(e)) (\(days.count) days)") } else { head.append("\(days.count) days") }
        head.append("\(p.adults) adult\(p.adults != 1 ? "s" : "")" + (p.children > 0 ? ", \(p.children) child\(p.children != 1 ? "ren" : "")" : ""))
        head.append("Purpose: \(p.purpose). Pace: \(p.pace.label). Transport: \(p.transport.label). Stay: \(p.stay).")
        head.append("Built-in route: \(b.title)")
        out.append(TripSheet.Section(title: "Trip", lines: head))
        for (i, d) in days.enumerated() {
            var lines: [String] = []
            for s in d.stops {
                lines.append("\(s.time): \(s.text)")
                if !s.note.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { lines.append("   Note: \(s.note)") }
            }
            lines.append(d.getAround)
            lines.append("Estimate: about \(usd(d.costPerPersonUsd)) per person")
            out.append(TripSheet.Section(title: "Day \(i + 1): \(d.title)" + (d.date.map { " (\(dateText($0)))" } ?? ""), lines: lines))
        }
        if let e = estimate(b, planner: planner) {
            var l = ["ESTIMATED total for \(p.travellers): \(usd(e.totalUsd))",
                     "Stay \(usd(e.byGroup.stay)), food \(usd(e.byGroup.food)), transport \(usd(e.byGroup.transport)), activities \(usd(e.byGroup.activities))"]
            if let c = budgetCheck(e.totalUsd, p) { l.append(c) }
            l.append("These are rough mid-range estimates. Flights are not included. Confirm prices before you pay.")
            out.append(TripSheet.Section(title: "Estimated expenses", lines: l))
        }
        if !b.foodNotes.isEmpty { out.append(TripSheet.Section(title: "Food", lines: b.foodNotes)) }
        if !b.tips.isEmpty { out.append(TripSheet.Section(title: "Tips", lines: b.tips)) }
        out.append(TripSheet.Section(title: "Source", lines: [b.source]))
        return out
    }

    public static func text(_ b: Built, days: [PlanDay], countryName: String, planner: TripPlanner, usd: (Double) -> String) -> String {
        sections(b, days: days, countryName: countryName, planner: planner, usd: usd).map { $0.title + "\n" + $0.lines.joined(separator: "\n") }.joined(separator: "\n\n")
    }
}
