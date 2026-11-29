import Foundation

// Swift port of logic/Shortcuts.kt (the "Do it now" grid on Home), logic/HomePlan.kt (countdown, Around you now, Ready to go) and logic/LeaveBy.kt.
// Same keys, same defaults, same saved text ("speak,camera,...") as Android, so the backup (tm_trip: shortcuts, shortcuts_use) restores on either phone.

public struct Shortcut: Equatable {
    public let key, label, group, sub: String
    public let arg: String?
    public var icon: String { key }
    init(_ key: String, _ label: String, _ group: String, _ sub: String, arg: String? = nil) { self.key = key; self.label = label; self.group = group; self.sub = sub; self.arg = arg }
}

public enum Shortcuts {
    public static let MAX = 8
    public static let all: [Shortcut] = [
        Shortcut("speak", "Translate speech", "Translate", "Speak"), Shortcut("talk", "Talk", "Translate", "Talk"), Shortcut("chat", "Chat", "Translate", "Chat"),
        Shortcut("camera", "Camera translate", "Translate", "Camera"), Shortcut("phrases", "Phrases", "Translate", "Phrases"),
        Shortcut("taxi", "Show address", "Trip", "Taxi"), Shortcut("back", "Take me back", "Trip", "Back"),
        Shortcut("expense", "Add expense", "Money", "Expenses", arg: "add"), Shortcut("currency", "Currency", "Money", "Currency"), Shortcut("group", "Group costs", "Money", "Group"),
        Shortcut("maps", "Maps", "Explore", "Maps"),
        Shortcut("food", "Food near me", "Explore", "Nearby", arg: "FOOD"), Shortcut("atm", "Cash machine", "Explore", "Nearby", arg: "ATM"),
        Shortcut("pharmacy", "Pharmacy", "Explore", "Nearby", arg: "PHARMACY"), Shortcut("hospital", "Hospital", "Explore", "Nearby", arg: "HOSPITAL"),
        Shortcut("transport", "Bus and taxi", "Explore", "Nearby", arg: "TRANSPORT"), Shortcut("nearby", "Nearby", "Explore", "Nearby"),
        Shortcut("places", "Places to visit", "Explore", "Places"), Shortcut("guide", "Guide", "Explore", "Guide"), Shortcut("planner", "Trip planner", "Explore", "Planner"),
        Shortcut("ask", "Ask", "Explore", "Assistant"),
        Shortcut("plan", "My plan", "Trip", "Plan"), Shortcut("docs", "Documents", "Trip", "Docs"), Shortcut("ready", "Ready to go?", "Trip", "Ready"), Shortcut("packing", "Packing", "Trip", "Packing"),
        Shortcut("pickup", "Pickup card", "Trip", "PickupCard"), Shortcut("meetings", "Meetings", "Trip", "Meetings"), Shortcut("clients", "Clients", "Trip", "Clients"),
        Shortcut("sos", "SOS", "More", "SOS"), Shortcut("notes", "Notes", "More", "Notes"), Shortcut("time", "Time and calls", "More", "Time"), Shortcut("essentials", "Country essentials", "More", "Essentials"),
    ]
    private static let byKey: [String: Shortcut] = Dictionary(uniqueKeysWithValues: all.map { ($0.key, $0) })
    public static func find(_ key: String) -> Shortcut? { byKey[key] }

    public static func defaults(_ mode: TravelMode) -> [String] {
        switch mode {
        case .holiday: return ["speak", "camera", "taxi", "back", "expense", "currency", "food", "maps"]
        case .business: return ["talk", "meetings", "clients", "taxi", "back", "expense", "currency", "docs"]
        case .family: return ["back", "taxi", "food", "pharmacy", "sos", "expense", "speak", "maps"]
        case .solo: return ["back", "sos", "speak", "camera", "food", "atm", "expense", "maps"]
        case .senior: return ["back", "sos", "speak", "taxi", "ask", "docs", "pharmacy", "expense"]
        }
    }

    static func distinct(_ keys: [String]) -> [String] { var seen = Set<String>(); return keys.filter { seen.insert($0).inserted } }

    /// Reads the saved text. Unknown or repeated names are dropped, the rest keep their order, at most MAX. Blank means "not changed" (nil).
    public static func parse(_ saved: String?) -> [String]? {
        let text = (saved ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if text.isEmpty { return nil }
        let keys = Array(distinct(text.split(separator: ",", omittingEmptySubsequences: false).map { $0.trimmingCharacters(in: .whitespaces) }.filter { byKey[$0] != nil }).prefix(MAX))
        return keys.isEmpty ? nil : keys
    }
    public static func encode(_ keys: [String]) -> String { Array(distinct(keys.filter { byKey[$0] != nil }).prefix(MAX)).joined(separator: ",") }
    public static func current(_ saved: String?, _ mode: TravelMode) -> [String] { parse(saved) ?? defaults(mode) }
    public static func add(_ keys: [String], _ key: String) -> [String] { byKey[key] == nil || keys.contains(key) || keys.count >= MAX ? keys : keys + [key] }
    public static func remove(_ keys: [String], _ key: String) -> [String] { keys.filter { $0 != key } }
    public static func move(_ keys: [String], _ index: Int, _ delta: Int) -> [String] {
        let to = index + delta
        guard keys.indices.contains(index), keys.indices.contains(to) else { return keys }
        var m = keys; let k = m.remove(at: index); m.insert(k, at: to); return m
    }
    public static func byUse(_ keys: [String], _ counts: [String: Int]) -> [String] {
        keys.enumerated().sorted { let a = counts[$0.element] ?? 0, b = counts[$1.element] ?? 0; return a != b ? a > b : $0.offset < $1.offset }.map { $0.element }
    }
    public static func parseCounts(_ text: String?) -> [String: Int] {
        var out: [String: Int] = [:]
        for p in (text ?? "").split(separator: ",", omittingEmptySubsequences: false) {
            let kv = p.split(separator: "=", omittingEmptySubsequences: false).map(String.init)
            if kv.count == 2, byKey[kv[0]] != nil, let n = Int(kv[1]), n > 0 { out[kv[0]] = min(n, 100_000) }
        }
        return out
    }
    public static func encodeCounts(_ c: [String: Int]) -> String { c.filter { byKey[$0.key] != nil && $0.value > 0 }.sorted { $0.key < $1.key }.map { "\($0.key)=\($0.value)" }.joined(separator: ",") }
    public static func bump(_ c: [String: Int], _ key: String) -> [String: Int] { guard byKey[key] != nil else { return c }; var m = c; m[key] = min((c[key] ?? 0) + 1, 100_000); return m }
    public static func shown(_ saved: String?, _ mode: TravelMode, mostUsedFirst: Bool, counts: [String: Int]) -> [Shortcut] {
        let keys = current(saved, mode)
        return (mostUsedFirst ? byUse(keys, counts) : keys).compactMap { byKey[$0] }
    }
}

public enum HomePlan {
    public static func countdown(_ minutes: Int64, daysAway: Int64) -> String {
        if (-30...4).contains(minutes) { return "Starting now" }
        if minutes < -30 { return "Started" }
        if minutes < 60 { return "In \(minutes) min" }
        if minutes < 24 * 60 && daysAway <= 0 { return "In \(minutes / 60) h \(minutes % 60) min" }
        if daysAway <= 0 { return "Today" }
        if daysAway == 1 { return "Tomorrow" }
        return "In \(daysAway) days"
    }
    public static func distance(_ m: Double) -> String {
        if m < 950 { return "\(max(Int(m / 10) * 10, 10)) m" }
        if m < 10_000 { return JFormat.fixed(m / 1000.0, 1) + " km" }
        return "\(Int(m / 1000)) km"
    }
    public static let aroundOrder = ["FOOD", "ATM", "PHARMACY", "TRANSPORT", "HOSPITAL", "POLICE"]
    public struct Near: Equatable { public let place: Place; public let meters: Double }

    /// 3 to 5 suggestions from places already saved on the phone: the nearest place of each useful kind, nearest first. Nothing is fetched.
    public static func around(_ places: [Place], distanceOf: (Place) -> Double, max m: Int = 5) -> [Near] {
        let picks: [Near] = aroundOrder.compactMap { c in
            let inCat = places.filter { $0.category == c }
            guard let best = inCat.min(by: { distanceOf($0) < distanceOf($1) }) else { return nil }
            return Near(place: best, meters: distanceOf(best))
        }
        let sorted = picks.enumerated().sorted { $0.element.meters != $1.element.meters ? $0.element.meters < $1.element.meters : $0.offset < $1.offset }.map { $0.element }
        return Array(sorted.prefix(min(max(m, 1), 5)))
    }

    public struct ReadyItem: Equatable {
        public let key: String
        public let ok: Bool
        public let text: String
        public let fixLabel, fixGroup, fixSub: String?
        init(_ key: String, _ ok: Bool, _ text: String, _ fixLabel: String? = nil, _ fixGroup: String? = nil, _ fixSub: String? = nil) {
            self.key = key; self.ok = ok; self.text = text; self.fixLabel = fixLabel; self.fixGroup = fixGroup; self.fixSub = fixSub
        }
    }

    public struct ReadyInput {
        public var mapAreas: Int, hotelSaved: Bool, missingLanguageName: String?, contacts: Int, soonestDocTitle: String?, soonestDocDaysLeft: Int64?
        public var spentToday: Double, dailyLimit: Double, budget: Double, spentTotal: Double, home: String
        public init(mapAreas: Int, hotelSaved: Bool, missingLanguageName: String?, contacts: Int, soonestDocTitle: String?, soonestDocDaysLeft: Int64?, spentToday: Double, dailyLimit: Double, budget: Double, spentTotal: Double, home: String) {
            self.mapAreas = mapAreas; self.hotelSaved = hotelSaved; self.missingLanguageName = missingLanguageName; self.contacts = contacts; self.soonestDocTitle = soonestDocTitle; self.soonestDocDaysLeft = soonestDocDaysLeft
            self.spentToday = spentToday; self.dailyLimit = dailyLimit; self.budget = budget; self.spentTotal = spentTotal; self.home = home
        }
    }

    public static func ready(_ i: ReadyInput) -> [ReadyItem] {
        var out: [ReadyItem] = []
        out.append(i.mapAreas > 0 ? ReadyItem("maps", true, "Map saved for offline use") : ReadyItem("maps", false, "No offline map saved", "Save this area for offline", "Explore", "Maps"))
        if let l = i.missingLanguageName { out.append(ReadyItem("lang", false, "\(l) pack not downloaded", "Download \(l) pack", "More", "Languages")) } else { out.append(ReadyItem("lang", true, "Language pack on the phone")) }
        out.append(i.hotelSaved ? ReadyItem("hotel", true, "Hotel saved for Take me back") : ReadyItem("hotel", false, "Hotel not saved", "Save my hotel", "Trip", "Back"))
        out.append(i.contacts > 0 ? ReadyItem("contact", true, "Emergency contact set") : ReadyItem("contact", false, "No emergency contact", "Add a contact", "More", "Safety"))
        if let t = i.soonestDocTitle, let d = i.soonestDocDaysLeft {
            if d <= 0 { out.append(ReadyItem("docs", false, "\(t) has expired", "Open documents", "Trip", "Docs")) }
            else if d <= 90 { out.append(ReadyItem("docs", false, "\(t) expires in \(d) days", "Open documents", "Trip", "Docs")) }
            else { out.append(ReadyItem("docs", true, "Documents are valid")) }
        } else { out.append(ReadyItem("docs", true, "No document is about to expire")) }
        out.append(spending(i))
        return out
    }

    public static func spending(_ i: ReadyInput) -> ReadyItem {
        func m(_ v: Double) -> String { CurrencyLogic.format(v, code: i.home) + " " + i.home }
        if i.dailyLimit > 0 {
            return i.spentToday > i.dailyLimit ? ReadyItem("spend", false, "Today \(m(i.spentToday)), over your \(m(i.dailyLimit)) daily limit", "See expenses", "Money", "Expenses")
                                               : ReadyItem("spend", true, "Today \(m(i.spentToday)) of \(m(i.dailyLimit))")
        }
        if i.budget > 0 {
            return i.spentTotal > i.budget ? ReadyItem("spend", false, "Spent \(m(i.spentTotal)), over your budget of \(m(i.budget))", "See expenses", "Money", "Expenses")
                                           : ReadyItem("spend", true, "Spent \(m(i.spentTotal)) of \(m(i.budget)) budget; today \(m(i.spentToday))")
        }
        return ReadyItem("spend", true, i.spentToday > 0 ? "Spent today: \(m(i.spentToday))" : "Nothing spent today")
    }

    /// Problems first (so the one-tap fixes are on top), then the things that are fine. Stable.
    public static func sorted(_ items: [ReadyItem]) -> [ReadyItem] { items.enumerated().sorted { $0.element.ok != $1.element.ok ? !$0.element.ok : $0.offset < $1.offset }.map { $0.element } }
}

/// A rough "when should I leave" from the straight-line distance (x1.3 for streets, walk up to 1500 m at 5 km/h, else 20 km/h plus 8 minutes). No live traffic.
public enum LeaveBy {
    public static let routeFactor = 1.3, walkLimitM = 1500.0
    public struct Result: Equatable { public let leaveAtMillis: Int64; public let travelMinutes: Int; public let walking: Bool; public let bufferMinutes: Int }
    public static func estimate(straightLineM: Double, eventAtMillis: Int64, bufferMinutes: Int = 10) -> Result {
        let route = max(straightLineM, 0) * routeFactor
        let walking = route <= walkLimitM
        let minutes = walking ? Int((route / 5000.0 * 60.0).rounded(.up)) : Int((route / 20_000.0 * 60.0).rounded(.up)) + 8
        let total = max(minutes, 1) + bufferMinutes
        return Result(leaveAtMillis: eventAtMillis - Int64(total) * 60_000, travelMinutes: max(minutes, 1), walking: walking, bufferMinutes: bufferMinutes)
    }
    public static func describe(_ r: Result, time: (Int64) -> String) -> String {
        "Leave by \(time(r.leaveAtMillis)): about \(r.travelMinutes) min \(r.walking ? "on foot" : "by taxi or local transport"), plus \(r.bufferMinutes) min to spare. A rough guide from the distance, with no live traffic."
    }
}
