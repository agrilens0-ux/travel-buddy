import Foundation

// Swift port of logic/HomeCards.kt: which Home cards, in which order, which are hidden; the trip hero line; the money line; the cached weather line.
// The trip hero and the Today agenda take plain numbers, so this file does not depend on the Trip model (the screens read the trip and pass them in).

public enum HomeCards {
    /// The cards below the header, in the default order. The header (greeting and clocks) is always first and cannot be hidden.
    public enum Card: String, CaseIterable {
        case trip, shortcuts, today, next, money, offline, around, ready, safety, mode, month, tips
        public var key: String { rawValue }
        public var title: String {
            switch self {
            case .trip: return "My trip"; case .shortcuts: return "Do it now (shortcuts)"; case .today: return "Today"; case .next: return "Next up"
            case .money: return "Money today"; case .offline: return "Offline readiness"; case .around: return "Near me"; case .ready: return "Ready to go"
            case .safety: return "Safety"; case .mode: return "Trip style"; case .month: return "This month"; case .tips: return "Tips and battery saver"
            }
        }
        public var locked: Bool { self == .shortcuts || self == .safety }
        /// Starts under "More on Home" for a traveller who has not customised Home.
        public var defaultHidden: Bool {
            switch self { case .next, .money, .offline, .around, .mode, .month, .tips: return true; default: return false }
        }
        public static func of(_ key: String) -> Card? { Card(rawValue: key) }
    }

    public struct Entry: Equatable {
        public let card: Card
        public var visible: Bool
        public init(card: Card, visible: Bool) { self.card = card; self.visible = visible }
    }

    /// The saved choice as text: keys in order, a leading "-" marks a hidden card. Empty = the default.
    public static func encode(_ entries: [Entry]) -> String { entries.map { ($0.visible || $0.card.locked ? "" : "-") + $0.card.key }.joined(separator: ",") }

    /// The cards to show, from the saved text. Unknown keys are dropped, repeats ignored, cards the text does not mention are appended visible, and locked cards are always visible.
    public static func decode(_ saved: String?) -> [Entry] {
        var order: [Card] = [], vis: [Card: Bool] = [:]
        for part in (saved ?? "").components(separatedBy: ",") {
            let raw = part.trimmingCharacters(in: .whitespacesAndNewlines)
            if raw.isEmpty { continue }
            let hidden = raw.hasPrefix("-")
            guard let c = Card.of(hidden ? String(raw.dropFirst()) : raw) else { continue }
            if vis[c] == nil { order.append(c); vis[c] = !hidden || c.locked }
        }
        // no saved text: the cards marked defaultHidden start under "More on Home". A saved text (an existing layout) is never changed.
        let fresh = (saved ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        for c in Card.allCases where vis[c] == nil { order.append(c); vis[c] = !(fresh && c.defaultHidden) }
        return order.map { Entry(card: $0, visible: vis[$0]!) }
    }

    public static func visible(_ saved: String?) -> [Card] { decode(saved).filter { $0.visible }.map { $0.card } }

    /// The cards under "More on Home": only for a traveller who has not customised Home (no saved text). A saved layout is kept exactly.
    public static func more(_ saved: String?) -> [Card] {
        (saved ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? decode(saved).filter { !$0.visible }.map { $0.card } : []
    }

    /// Moves the card at `index` by `delta` places (-1 up, +1 down), staying inside the list.
    public static func move(_ entries: [Entry], index: Int, delta: Int) -> [Entry] {
        let to = index + delta
        if !entries.indices.contains(index) || !entries.indices.contains(to) { return entries }
        var m = entries; let e = m.remove(at: index); m.insert(e, at: to); return m
    }

    public static func setVisible(_ entries: [Entry], card: Card, visible: Bool) -> [Entry] {
        entries.map { $0.card == card && !card.locked ? Entry(card: $0.card, visible: visible) : $0 }
    }

    // ---- the trip hero ----

    /// "Day 3 of 7", "Starts in 9 days", "Starts tomorrow", "Ended 2 days ago", or "N days planned" / "No dates yet" without dates.
    /// `startDay` and `endDay` are epoch days (days since 1970-01-01); nil for both = no dates.
    public static func tripLine(startDay: Int64?, endDay: Int64?, plannedDays: Int, today: Int64) -> String {
        guard let s = startDay, let e = endDay else { return plannedDays > 0 ? "\(plannedDays) day\(plannedDays == 1 ? "" : "s") planned" : "No dates yet" }
        if today >= s && today <= e { return "Day \(today - s + 1) of \(e - s + 1)" }
        let toStart = s - today
        if toStart > 0 { return toStart == 1 ? "Starts tomorrow" : "Starts in \(toStart) days" }
        let ago = today - e
        return ago <= 1 ? "Ended yesterday" : "Ended \(ago) days ago"
    }

    /// "Ready 62%" or "" when there are no checks. `percent` is the readiness percent (whole number).
    public static func readinessText(percent: Int, total: Int) -> String { total == 0 ? "" : "Ready \(percent)%" }

    // ---- the Today agenda ----

    public struct AgendaItem: Equatable {
        public let key, title, time, day, place: String
        public let now: Bool
        public init(key: String, title: String, time: String, day: String, place: String, now: Bool) { self.key = key; self.title = title; self.time = time; self.day = day; self.place = place; self.now = now }
    }

    /// "08:30" or "8:30 AM" in the given zone.
    public static func timeText(_ millis: Int64, zone: TimeZone, h24: Bool) -> String {
        HomeClock.formatter(h24 ? "HH:mm" : "h:mm a", zone, Locale(identifier: "en_US_POSIX")).string(from: Date(timeIntervalSince1970: Double(millis) / 1000))
    }

    /// "Today", "Tomorrow" or "Tue 3 Dec". `today` is the epoch day in `zone`.
    public static func dayText(_ millis: Int64, today: Int64, zone: TimeZone) -> String {
        let d = Date(timeIntervalSince1970: Double(millis) / 1000)
        switch Zones.day(zone, d) - today {
        case 0: return "Today"
        case 1: return "Tomorrow"
        default: return HomeClock.formatter("EEE d MMM", zone, Locale(identifier: "en_US_POSIX")).string(from: d)
        }
    }

    // ---- weather (cached text only) ----

    /// "Partly cloudy, 24 to 31 °C" from the saved forecast: today's entry (`todayIso` = "2026-12-12"), else the first. "" when nothing is saved. Never fetches.
    public static func weatherLine(_ days: [WeatherDay], todayIso: String, ageHours: Int64) -> String {
        guard let first = days.first else { return "" }
        let d = days.first { $0.date == todayIso } ?? first
        let rain = d.rainChance >= 50 ? ", rain \(d.rainChance)%" : ""
        let old = ageHours >= 24 ? " (saved \(ageHours / 24) day\(ageHours / 24 == 1 ? "" : "s") ago)" : ""
        return "\(WeatherLogic.describe(d.code)), \(JFormat.round(d.minC)) to \(JFormat.round(d.maxC)) °C\(rain)\(old)"
    }

    // ---- money ----

    /// "Spent today 45.00 EUR" or, with a budget (home currency, 0 = none), "Spent today 45.00 EUR · 755.00 EUR left of 1,000.00 EUR".
    public static func moneyLine(spentToday: Double, spentTrip: Double, budget: Double, home: String) -> String {
        func m(_ v: Double) -> String { CurrencyLogic.format(v, code: home) + " " + home }
        let a = "Spent today \(m(spentToday))"
        if budget <= 0 { return a }
        let left = budget - spentTrip
        return a + " · " + (left >= 0 ? "\(m(left)) left of \(m(budget))" : "\(m(-left)) over the \(m(budget)) budget")
    }

    /// Share of the budget used, 0..1 (more than 1 is capped); nil without a budget.
    public static func budgetFraction(spentTrip: Double, budget: Double) -> Float? { budget <= 0 ? nil : min(1, max(0, Float(spentTrip / budget))) }
}
