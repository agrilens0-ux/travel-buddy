import Foundation

// Swift port of logic/PackPlan.kt: Packing and To-do. The suggested list (destination, length, purpose, forecast), quantities, luggage weights (cabin and checked),
// reusable templates and the "Before you leave" tasks. The items stay in the packing list; quantity, weight, bag and reminder live in the settings text
// `tm_tready` / `packmeta`, keyed by trip + list + item text, exactly like Android.

public enum Bag: String { case cabin = "CABIN", checked = "CHECKED"
    public var label: String { self == .cabin ? "Cabin" : "Checked" }
    public static func of(_ s: String?) -> Bag { Bag(rawValue: s ?? "") ?? .checked }
}

public struct PackMeta: Equatable {
    public var qty = 1, weightG = 0; public var bag = Bag.checked; public var remindAt: Int64? = nil
    public init(qty: Int = 1, weightG: Int = 0, bag: Bag = .checked, remindAt: Int64? = nil) { self.qty = qty; self.weightG = weightG; self.bag = bag; self.remindAt = remindAt }
    public var totalG: Int64 { Int64(max(qty, 1)) * Int64(max(weightG, 0)) }
}

public struct PackSuggestion: Equatable {
    public let group, text: String; public let qty: Int, weightG: Int; public let bag: Bag; public let why: String
    public init(group: String, text: String, qty: Int = 1, weightG: Int = 0, bag: Bag = .checked, why: String = "") { self.group = group; self.text = text; self.qty = qty; self.weightG = weightG; self.bag = bag; self.why = why }
}

public struct WeightTotals: Equatable {
    public let cabinG: Int64, checkedG: Int64; public let unweighed: Int
    public var totalG: Int64 { cabinG + checkedG }
}

public struct TemplateItem: Equatable {
    public var group, text: String; public var qty = 1, weightG = 0; public var bag = Bag.checked
    public init(group: String, text: String, qty: Int = 1, weightG: Int = 0, bag: Bag = .checked) { self.group = group; self.text = text; self.qty = qty; self.weightG = weightG; self.bag = bag }
}
public struct PackTemplate: Equatable { public var name: String; public var items: [TemplateItem]
    public init(name: String, items: [TemplateItem]) { self.name = name; self.items = items } }
public struct TaskSuggestion: Equatable { public let group, text: String; public let daysBefore: Int }

public enum PackPlan {
    public static let gClothing = "Clothing", gBusiness = "Business essentials", gElectronics = "Electronics", gHealth = "Health and personal care"
    public static let gDocs = "Documents and money", gWeather = "Weather", gKids = "Children", gLeisure = "Leisure", gMine = "My items"
    public static let maxTemplates = 20

    public static func metaKey(_ tripId: String, _ kind: String, _ text: String) -> String { "\(tripId)|\(kind)|\(text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased())" }

    public static func suggest(country: String, days: Int, purpose: TripPurpose, adults: Int, children: Int, forecast: [WeatherDay]) -> [PackSuggestion] {
        let d = days <= 0 ? 7 : days
        let wear = min(d, 7)
        var out: [PackSuggestion] = []
        func add(_ g: String, _ t: String, _ q: Int = 1, _ w: Int = 0, _ b: Bag = .checked, _ why: String = "") { out.append(PackSuggestion(group: g, text: t, qty: q, weightG: w, bag: b, why: why)) }
        func up(_ x: Double) -> Int { Int(x.rounded(.up)) }

        add(gDocs, "Passport", 1, 40, .cabin)
        add(gDocs, "Tickets and booking confirmations", 1, 0, .cabin)
        add(gDocs, "Bank cards and some cash", 1, 30, .cabin)
        add(gDocs, "Travel insurance details", 1, 0, .cabin)

        add(gClothing, "Tops or T-shirts", wear, 150, .checked, "\(wear) for a \(d)-day trip (wash once if longer)")
        add(gClothing, "Trousers or skirts", max(up(Double(wear) / 3.0), 2), 500)
        add(gClothing, "Underwear", min(d + 1, 8), 60)
        add(gClothing, "Socks", min(d + 1, 8), 50)
        add(gClothing, "Comfortable walking shoes", 1, 900)
        add(gClothing, "Sleepwear", 1, 250)

        add(gElectronics, "Phone and charger", 1, 250, .cabin)
        add(gElectronics, "Power bank", 1, 300, .cabin, "Keep power banks in the cabin bag, not in checked luggage")
        let plugs = Essentials.forCountry(country)
        add(gElectronics, plugs.map { "Plug adapter (here: type \($0.plugs))" } ?? "Travel plug adapter", 1, 120, .checked, plugs.map { "\($0.volts) V, \($0.hz) Hz here" } ?? "")
        add(gElectronics, "Headphones", 1, 80, .cabin)

        add(gHealth, "Regular medicines in their original box", 1, 200, .cabin)
        add(gHealth, "Toothbrush and toothpaste", 1, 120)
        add(gHealth, "Soap and shampoo (small bottles)", 1, 250)
        add(gHealth, "Hand sanitiser", 1, 100)
        add(gHealth, "Pain relief and stomach tablets", 1, 80)

        switch purpose {
        case .business:
            add(gBusiness, "Laptop and charger", 1, 2200, .cabin)
            add(gBusiness, "Business cards", 1, 60, .cabin)
            add(gBusiness, "Formal shirts or blouses", max(up(Double(wear) / 2.0), 2), 200)
            add(gBusiness, "Blazer or formal jacket", 1, 800)
            add(gBusiness, "Formal shoes", 1, 900)
            add(gBusiness, "Presentation files, saved offline", 1, 0, .cabin)
            add(gBusiness, "Notebook and pen", 1, 250, .cabin)
            add(gBusiness, "Invitation letter or company ID", 1, 0, .cabin)
        case .family:
            add(gDocs, "Copies of every family member's passport", 1, 0, .cabin)
            add(gLeisure, "Day bag", 1, 400, .cabin)
            add(gLeisure, "Reusable water bottle", adults + max(children, 0), 150)
        case .leisure:
            add(gLeisure, "Day bag", 1, 400, .cabin)
            add(gLeisure, "Sunglasses", 1, 40, .cabin)
            add(gLeisure, "Camera", 1, 500, .cabin)
            add(gLeisure, "Reusable water bottle", 1, 150)
        }
        if children > 0 {
            add(gKids, "Children's medicines", 1, 150, .cabin)
            add(gKids, "Spare clothes for the children", children * 2, 200)
            add(gKids, "Snacks and games for the journey", 1, 500, .cabin)
            add(gKids, "Wet wipes", 1, 150, .cabin)
        }
        for t in WeatherLogic.packingExtras(forecast) { add(gWeather, t, 1, weatherWeight(t), .checked, "From the saved forecast") }
        var seen = Set<String>(); return out.filter { seen.insert($0.text.lowercased()).inserted }
    }

    static func weatherWeight(_ t: String) -> Int {
        if t.hasPrefix("Umbrella") { return 400 }; if t.hasPrefix("Warm jacket") { return 900 }; if t.hasPrefix("Sunscreen") { return 150 }; if t.hasPrefix("Thermal") { return 300 }
        if t.hasPrefix("Waterproof shoes") { return 900 }; if t.hasPrefix("Gloves") { return 150 }; if t.hasPrefix("Hat and sun") { return 120 }; if t.hasPrefix("Water bottle") { return 150 }
        return 0
    }

    public static func missing(_ all: [PackSuggestion], haveTexts: [String]) -> [PackSuggestion] {
        let have = Set(haveTexts.map { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() })
        return all.filter { !have.contains($0.text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()) }
    }

    // MARK: weights
    public static func totals(_ metas: [PackMeta]) -> WeightTotals {
        WeightTotals(cabinG: metas.filter { $0.bag == .cabin }.reduce(0) { $0 + $1.totalG }, checkedG: metas.filter { $0.bag == .checked }.reduce(0) { $0 + $1.totalG }, unweighed: metas.filter { $0.weightG <= 0 }.count)
    }

    public static func kg(_ grams: Int64) -> String { grams < 1000 ? "\(grams) g" : JFormat.fixed(Double(grams) / 1000.0, 1) + " kg" }

    public static func limitText(totalG: Int64, limitKg: Double?) -> String? {
        guard let l = limitKg, l > 0 else { return nil }
        let limitG = Int64(l * 1000)
        var lt = JFormat.fixed(l, 1); if lt.hasSuffix(".0") { lt.removeLast(2) }
        return totalG <= limitG ? "\(kg(limitG - totalG)) under your \(lt) kg limit" : "\(kg(totalG - limitG)) OVER your \(lt) kg limit"
    }

    // MARK: meta storage
    public static func encodeMeta(_ m: [String: PackMeta]) -> String {
        var o: [String: [String: Any]] = [:]
        for (k, v) in m { var j: [String: Any] = ["q": v.qty, "w": v.weightG, "b": v.bag.rawValue]; if let r = v.remindAt { j["r"] = r }; o[k] = j }
        let d = try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys]); return d.flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
    }

    public static func decodeMeta(_ json: String?) -> [String: PackMeta] {
        guard let s = json, let d = s.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] else { return [:] }
        var m: [String: PackMeta] = [:]
        for (k, v) in o {
            guard let j = v as? [String: Any] else { continue }
            func n(_ key: String, _ def: Int) -> Int { (j[key] as? NSNumber)?.intValue ?? def }
            m[k] = PackMeta(qty: min(max(n("q", 1), 1), 99), weightG: min(max(n("w", 0), 0), 50_000), bag: Bag.of(j["b"] as? String), remindAt: (j["r"] as? NSNumber)?.int64Value)
        }
        return m
    }

    // MARK: templates
    public static func encodeTemplates(_ list: [PackTemplate]) -> String {
        let a: [[String: Any]] = list.prefix(maxTemplates).map { t in
            ["name": t.name, "items": t.items.map { i in ["g": i.group, "t": i.text, "q": i.qty, "w": i.weightG, "b": i.bag.rawValue] as [String: Any] }]
        }
        let d = try? JSONSerialization.data(withJSONObject: a); return d.flatMap { String(data: $0, encoding: .utf8) } ?? "[]"
    }

    public static func decodeTemplates(_ json: String?) -> [PackTemplate] {
        guard let s = json, let d = s.data(using: .utf8), let a = (try? JSONSerialization.jsonObject(with: d)) as? [Any] else { return [] }
        return a.compactMap { x -> PackTemplate? in
            guard let o = x as? [String: Any], let name = o["name"] as? String, let ia = o["items"] as? [Any] else { return nil }
            let items = ia.compactMap { y -> TemplateItem? in
                guard let i = y as? [String: Any], let t = i["t"] as? String else { return nil }
                func n(_ k: String, _ def: Int) -> Int { (i[k] as? NSNumber)?.intValue ?? def }
                return TemplateItem(group: i["g"] as? String ?? gMine, text: t, qty: min(max(n("q", 1), 1), 99), weightG: min(max(n("w", 0), 0), 50_000), bag: Bag.of(i["b"] as? String))
            }
            return PackTemplate(name: name, items: items)
        }
    }

    public static func saveTemplate(_ list: [PackTemplate], _ t: PackTemplate) -> [PackTemplate]? {
        let name = String(t.name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40))
        if name.isEmpty || t.items.isEmpty { return nil }
        var l = list.filter { $0.name.caseInsensitiveCompare(name) != .orderedSame }
        var c = t; c.name = name; l.append(c)
        return Array(l.suffix(maxTemplates))
    }

    public static func templateAdds(_ t: PackTemplate, haveTexts: [String]) -> [TemplateItem] {
        let have = Set(haveTexts.map { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() })
        return t.items.filter { !have.contains($0.text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()) }
    }

    // MARK: Before you leave
    public static func beforeYouLeave(_ purpose: TripPurpose) -> [TaskSuggestion] {
        var l = [
            TaskSuggestion(group: "Travel", text: "Do the web check-in (it opens a day or two before; check your airline)", daysBefore: 1),
            TaskSuggestion(group: "Money", text: "Exchange some currency, or order a forex card", daysBefore: 7),
            TaskSuggestion(group: "Travel", text: "Confirm the hotel booking and the arrival time", daysBefore: 3),
            TaskSuggestion(group: "Travel", text: "Arrange airport transport (taxi, pickup or train)", daysBefore: 2),
            TaskSuggestion(group: "Phone", text: "Charge your phone, power bank and other devices", daysBefore: 1),
            TaskSuggestion(group: "Phone", text: "Download the offline resources: language pack, offline map, rates", daysBefore: 5),
            TaskSuggestion(group: "Documents", text: "Check your passport covers the whole trip and this country's entry rule", daysBefore: 14),
            TaskSuggestion(group: "Documents", text: "Save copies of tickets and bookings", daysBefore: 5),
            TaskSuggestion(group: "Home", text: "Lock windows and doors, switch off water and gas", daysBefore: 0),
        ]
        if purpose == .business {
            l.append(TaskSuggestion(group: "Work", text: "Set an out-of-office reply and hand over urgent work", daysBefore: 1))
            l.append(TaskSuggestion(group: "Work", text: "Confirm meeting times and addresses", daysBefore: 3))
        }
        return l
    }

    /// When to remind for a task: `daysBefore` days before the trip starts, at 09:00 in the trip's zone. nil with no start date or if that moment has passed.
    public static func reminderAt(_ trip: Trip, daysBefore: Int, nowMillis: Int64) -> Int64? {
        guard let start = trip.startDay else { return nil }
        let c = ExpiryLogic.civil(fromEpochDay: start - Int64(daysBefore))
        var cal = Calendar(identifier: .gregorian); cal.timeZone = trip.zone
        guard let d = cal.date(from: DateComponents(timeZone: trip.zone, year: c.year, month: c.month, day: c.day, hour: 9, minute: 0)) else { return nil }
        let at = Int64((d.timeIntervalSince1970 * 1000).rounded())
        return at > nowMillis ? at : nil
    }

    public static func canRemind(_ trip: Trip, today: Int64) -> Bool { (trip.startDay ?? Int64.min) > today }
}
