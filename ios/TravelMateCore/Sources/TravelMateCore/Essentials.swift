import Foundation

// Swift port of HomeClock, WorldClock, TravelMode, Packing, Allowance, SosLogic. Proven by docs/ios/essentials-vectors.json (made by the Android code).

enum Zones {
    static func tz(_ id: String) -> TimeZone? { TimeZone(identifier: id) }
    static func offset(_ z: TimeZone, _ at: Date) -> Int { z.secondsFromGMT(for: at) }
    /// The calendar day (days since 1970-01-01) at `at` in zone `z`.
    static func day(_ z: TimeZone, _ at: Date) -> Int64 { Int64((Double(Int(at.timeIntervalSince1970.rounded(.down)) + offset(z, at)) / 86_400).rounded(.down)) }
    static func hour(_ z: TimeZone, _ at: Date) -> Int { let s = Int(at.timeIntervalSince1970.rounded(.down)) + offset(z, at); return ((s % 86_400) + 86_400) % 86_400 / 3600 }
}

public enum HomeClock {
    static func formatter(_ pattern: String, _ z: TimeZone, _ locale: Locale) -> DateFormatter {
        let f = DateFormatter(); f.locale = locale; f.timeZone = z; f.calendar = Calendar(identifier: .gregorian); f.dateFormat = pattern; return f
    }

    /// "6:40 PM" or "18:40".
    public static func time(_ now: Date, zone: TimeZone, twentyFourHour: Bool, locale: Locale = .current) -> String { formatter(twentyFourHour ? "HH:mm" : "h:mm a", zone, locale).string(from: now) }
    /// "Thu 26 Nov".
    public static func day(_ now: Date, zone: TimeZone, locale: Locale = .current) -> String { formatter("EEE d MMM", zone, locale).string(from: now) }

    /// How the home date compares with the date where you are: "same day", "tomorrow" or "yesterday".
    public static func dayNote(_ now: Date, here: TimeZone, home: TimeZone) -> String {
        let a = Zones.day(here, now), b = Zones.day(home, now)
        return b > a ? "tomorrow" : b < a ? "yesterday" : "same day"
    }

    /// "same time as home", "3.5 h ahead of home" or "5 h behind home".
    public static func difference(_ now: Date, here: TimeZone, home: TimeZone) -> String {
        let minutes = (Zones.offset(here, now) - Zones.offset(home, now)) / 60
        if minutes == 0 { return "same time as home" }
        let a = abs(minutes), hours = a / 60, rest = a % 60
        let n = rest == 0 ? "\(hours) h" : (rest == 30 && hours > 0) ? "\(hours).5 h" : hours == 0 ? "\(rest) min" : "\(hours) h \(rest) min"
        return minutes > 0 ? "\(n) ahead of home" : "\(n) behind home"
    }

    static let modern = ["Asia/Calcutta": "Asia/Kolkata", "Asia/Saigon": "Asia/Ho_Chi_Minh", "Asia/Katmandu": "Asia/Kathmandu", "Asia/Rangoon": "Asia/Yangon", "Europe/Kiev": "Europe/Kyiv"]

    /// "Asia/Ho_Chi_Minh" becomes "Ho Chi Minh". Old spellings show their current name.
    public static func city(_ zoneId: String) -> String {
        let id = modern[zoneId] ?? zoneId
        let tail = id.firstIndex(of: "/").map { String(id[id.index(after: $0)...]) } ?? id
        return tail.replacingOccurrences(of: "_", with: " ")
    }

    /// A zone this phone understands, or nil.
    public static func parse(_ zoneId: String?) -> TimeZone? { zoneId.flatMap { $0.contains("/") ? Zones.tz($0) : nil } }

    /// The zone for the HERE clock: the phone's own, unless its clock is off and the country has exactly one time zone.
    public static func hereZone(phone: TimeZone, countryZones: [String], now: Date) -> TimeZone {
        guard countryZones.count == 1, let only = parse(countryZones[0]) else { return phone }
        return Zones.offset(only, now) == Zones.offset(phone, now) ? phone : only
    }

    /// Old names become current names, and zones whose clocks always show the same time collapse to the first one.
    public static func cleanZones(_ raw: [String]) -> [String] {
        var ok: [String] = []
        for id in raw.map({ id in modern[id].flatMap { parse($0) != nil ? $0 : nil } ?? id }) where id.contains("/") && !id.hasPrefix("Etc/") && parse(id) != nil && !ok.contains(id) { ok.append(id) }
        var seen = Set<String>()
        let jan = Date(timeIntervalSince1970: 1_767_225_600), jul = Date(timeIntervalSince1970: 1_782_864_000)   // 2026-01-01 and 2026-07-01 UTC
        return ok.filter { id in let z = Zones.tz(id)!; return seen.insert("\(Zones.offset(z, jan))/\(Zones.offset(z, jul))").inserted }
    }
}

public enum WorldClock {
    public static let max = 6
    public static func parse(_ raw: String?) -> [String] {
        var out: [String] = []
        for p in (raw ?? "").split(separator: ",", omittingEmptySubsequences: false).map({ $0.trimmingCharacters(in: .whitespacesAndNewlines) }) where p.contains("/") && Zones.tz(p) != nil && !out.contains(p) { out.append(p) }
        return Array(out.prefix(max))
    }
    public static func encode(_ list: [String]) -> String { list.joined(separator: ",") }
    public static func add(_ list: [String], _ id: String) -> [String] {
        if Zones.tz(id) == nil || !id.contains("/") { return list }
        return Array((list.filter { $0 != id } + [id]).suffix(max))
    }
    public static func city(_ id: String) -> String { (id.firstIndex(of: "/").map { String(id[id.index(after: $0)...]) } ?? id).replacingOccurrences(of: "_", with: " ") }
    public static func dayNote(here: TimeZone, zone: TimeZone, at: Date) -> String { HomeClock.dayNote(at, here: here, home: zone) }
    public static func isWorking(_ zone: TimeZone, at: Date) -> Bool { (9..<18).contains(Zones.hour(zone, at)) }
}

public struct Tile: Equatable { public let key, label, group, sub: String }

/// The kind of trip. It changes which shortcuts Home shows first, a few tips, and (for Senior) text size.
public enum TravelMode: String, CaseIterable {
    case business = "BUSINESS", holiday = "HOLIDAY", family = "FAMILY", solo = "SOLO", senior = "SENIOR"
    static func t(_ k: String, _ l: String, _ g: String, _ s: String) -> Tile { Tile(key: k, label: l, group: g, sub: s) }

    public var label: String { switch self { case .business: return "Business"; case .holiday: return "Holiday"; case .family: return "Family"; case .solo: return "Solo"; case .senior: return "Senior and accessible" } }
    public var blurb: String {
        switch self {
        case .business: return "Meetings, clients, expenses and time at home."; case .holiday: return "Sights, food, maps and a relaxed plan."
        case .family: return "Keeping everyone together, safe and fed."; case .solo: return "Independent, careful and easy to reach."; case .senior: return "Larger text and the simplest shortcuts."
        }
    }
    public var tiles: [Tile] {
        switch self {
        case .business: return [Self.t("chat", "Talk", "Translate", "Talk"), Self.t("meet", "Meetings", "Trip", "Meetings"), Self.t("clients", "Clients", "Trip", "Clients"), Self.t("expenses", "Expenses", "More", "Expenses"), Self.t("docs", "Documents", "Trip", "Docs"), Self.t("currency", "Currency", "More", "Currency")]
        case .holiday: return [Self.t("camera", "Camera", "Translate", "Camera"), Self.t("nearby", "Nearby", "Trip", "Nearby"), Self.t("maps", "Maps", "Trip", "Maps"), Self.t("plan", "My plan", "Trip", "Plan"), Self.t("phrases", "Phrases", "Translate", "Phrases"), Self.t("expenses", "Expenses", "More", "Expenses")]
        case .family: return [Self.t("back", "Take me back", "Trip", "Back"), Self.t("nearby", "Nearby", "Trip", "Nearby"), Self.t("phrases", "Phrases", "Translate", "Phrases"), Self.t("sos", "SOS", "More", "SOS"), Self.t("expenses", "Split costs", "More", "Expenses"), Self.t("docs", "Documents", "Trip", "Docs")]
        case .solo: return [Self.t("back", "Take me back", "Trip", "Back"), Self.t("sos", "SOS", "More", "SOS"), Self.t("nearby", "Nearby", "Trip", "Nearby"), Self.t("maps", "Maps", "Trip", "Maps"), Self.t("chat", "Translate", "Translate", "Speak"), Self.t("expenses", "Expenses", "More", "Expenses")]
        case .senior: return [Self.t("back", "Take me back", "Trip", "Back"), Self.t("sos", "SOS", "More", "SOS"), Self.t("chat", "Translate", "Translate", "Speak"), Self.t("ask", "Ask for help", "AI", "Assistant"), Self.t("docs", "Documents", "Trip", "Docs"), Self.t("nearby", "Nearby", "Trip", "Nearby")]
        }
    }
    public var tips: [String] {
        switch self {
        case .business: return ["Scan a business card in Clients: it saves the name, phone and email.", "Mark expenses as business to export them for your company.", "Check Time for the hours when a call home suits both of you."]
        case .holiday: return ["Point the camera at a menu or sign to read it.", "Ask the AI guide to plan a day around your hotel.", "Save your hotel on the map once, then Take me back works with no signal."]
        case .family: return ["Add every family member's passport in Documents so the expiry reminders cover everyone.", "Fill in the medical card for allergies and conditions.", "Save a meeting point as a Safe place, so anyone who is separated can find it."]
        case .solo: return ["Add a trusted contact in More > Backup and security, then SOS can text your location in one tap.", "Share your location from Take me back when you meet someone new.", "Back up your data before you travel."]
        case .senior: return ["Text is larger in this mode.", "Fill in the medical card so a doctor can read it for you.", "Ask Travel Buddy in plain words, for example \"take me to my hotel\"."]
        }
    }
    public var textScale: Float { self == .senior ? 1.3 : 1 }
    public static func from(_ name: String?) -> TravelMode { allCases.first { $0.rawValue == name } ?? .holiday }
}

public struct PackingItem: Codable, Equatable, Identifiable {
    public var id: Int64 = 0
    public var kind: String, category: String, text: String
    public var done = false
    public init(id: Int64 = 0, kind: String, category: String, text: String, done: Bool = false) { self.id = id; self.kind = kind; self.category = category; self.text = text; self.done = done }
}

public enum Packing {
    public static let pack = "pack", home = "home"

    public static func packingTemplate(_ mode: TravelMode) -> [(String, [String])] {
        var m: [(String, [String])] = [
            ("Documents and money", ["Passport", "Visa or entry permit, if needed", "Tickets and booking confirmations", "Travel insurance details", "Bank cards", "Some cash in local currency"]),
            ("Phone and power", ["Phone and charger", "Power bank", "Travel plug adapter", "Headphones"]),
            ("Health", ["Regular medicines, in their original box", "Pain relief and stomach tablets", "Hand sanitiser", "Glasses or contact lenses"]),
            ("Clothes and washing", ["Underwear and socks", "Comfortable shoes", "Toothbrush and toothpaste", "Soap and shampoo", "Light towel"]),
        ]
        switch mode {
        case .business: m.append(("Work", ["Business cards", "Laptop and charger", "Formal clothes", "Presentation files, saved offline", "Notebook and pen", "Company ID or invitation letter"]))
        case .holiday: m.append(("Holiday", ["Sunglasses", "Day bag", "Camera", "Swimwear", "Reusable water bottle"]))
        case .family: m.append(("Family", ["Copies of every family member's passport", "Children's medicines", "Snacks and games for the journey", "Spare clothes for the children", "Wet wipes"]))
        case .solo: m.append(("Solo and safety", ["Paper and phone copies of your documents", "Small padlock", "Whistle or personal alarm", "Offline maps downloaded", "Itinerary shared with someone you trust"]))
        case .senior: m.append(("Comfort and care", ["Prescriptions and a doctor's letter", "Spare glasses", "Pill organiser", "Comfortable walking shoes", "Walking stick, if you use one"]))
        }
        return m
    }

    public static func homeTemplate(_ mode: TravelMode) -> [(String, [String])] {
        var m: [(String, [String])] = [
            ("Documents", ["Check your passport is valid for at least 6 months", "Check visa and entry rules", "Buy travel insurance", "Print or save copies of tickets and bookings"]),
            ("Money", ["Tell your bank you are travelling", "Get some local cash", "Check your cards work abroad"]),
            ("Phone", ["Download the language pack", "Save an offline map of your hotel area", "Back up your phone", "Charge phone and power bank"]),
            ("Home", ["Lock windows and doors", "Switch off water and gas, unplug appliances", "Ask a neighbour to look after post and plants", "Take out the rubbish"]),
            ("People", ["Share your itinerary with someone you trust", "Save an emergency contact in the app"]),
        ]
        if mode == .business { m.append(("Work", ["Set an out-of-office reply", "Hand over urgent work", "Confirm meeting times and addresses", "Load documents for the meetings"])) }
        return m
    }

    /// The template as ready-to-save items. Items already present (ignoring case and spaces) are left out, so adding twice never duplicates.
    public static func items(kind: String, template: [(String, [String])], existing: [String] = []) -> [PackingItem] {
        let have = Set(existing.map { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() })
        return template.flatMap { cat, list in list.filter { !have.contains($0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()) }.map { PackingItem(kind: kind, category: cat, text: $0) } }
    }

    public static func progress(_ items: [PackingItem]) -> (done: Int, total: Int) { (items.filter { $0.done }.count, items.count) }
}

public struct AllowanceSettings: Equatable {
    public var dailyHome: Double = 0
    public var caps: [(Cat, Double)] = []
    public init(dailyHome: Double = 0, caps: [(Cat, Double)] = []) { self.dailyHome = dailyHome; self.caps = caps }
    public var enabled: Bool { dailyHome > 0 || !caps.isEmpty }
    public static func == (a: AllowanceSettings, b: AllowanceSettings) -> Bool { a.dailyHome == b.dailyHome && a.caps.map { "\($0.0)\($0.1)" } == b.caps.map { "\($0.0)\($0.1)" } }
}

public enum Allowance {
    public static func encode(_ s: AllowanceSettings) -> String {
        (["daily=" + JFormat.fixed(s.dailyHome, 2)] + s.caps.map { "\($0.0.rawValue)=" + JFormat.fixed($0.1, 2) }).joined(separator: ";")
    }

    public static func decode(_ raw: String?) -> AllowanceSettings {
        var daily = 0.0; var caps: [(Cat, Double)] = []
        for part in (raw ?? "").split(separator: ";", omittingEmptySubsequences: false) {
            let kv = part.split(separator: "=", maxSplits: 1, omittingEmptySubsequences: false).map(String.init)
            let k = kv.count > 0 ? kv[0] : "", v = kv.count > 1 ? kv[1] : ""
            guard let n = Double(v), n > 0, n.isFinite else { continue }
            if k == "daily" { daily = n }
            else if let c = Cat.fromLabel(k) { if let i = caps.firstIndex(where: { $0.0 == c }) { caps[i].1 = n } else { caps.append((c, n)) } }
        }
        return AllowanceSettings(dailyHome: daily, caps: caps)
    }

    public struct DayStatus { public let spent, limit, left: Double; public let overDaily: Bool; public let overCaps: [(cat: Cat, value: Double, cap: Double)]
        public var over: Bool { overDaily || !overCaps.isEmpty } }

    public static func status(_ s: AllowanceSettings, _ expenses: [Expense], day: Int64, home: String, rates: [String: Double], zone: TimeZone) -> DayStatus {
        var total = 0.0; var byCat: [Cat: Double] = [:]
        for e in expenses {
            if e.category == Insights.settlement { continue }
            if Zones.day(zone, Date(timeIntervalSince1970: Double(e.dateMillis) / 1000)) != day { continue }
            guard let v = Insights.homeValue(e, home: home, rates: rates) else { continue }
            total += v; byCat[Insights.categoryOf(e), default: 0] += v
        }
        let over = s.caps.compactMap { c, cap -> (cat: Cat, value: Double, cap: Double)? in if let v = byCat[c], v > cap { return (c, v, cap) }; return nil }
        return DayStatus(spent: total, limit: s.dailyHome, left: s.dailyHome > 0 ? s.dailyHome - total : 0, overDaily: s.dailyHome > 0 && total > s.dailyHome, overCaps: over)
    }

    /// The days in `expenses` that are over the allowance, oldest first.
    public static func overDays(_ s: AllowanceSettings, _ expenses: [Expense], home: String, rates: [String: Double], zone: TimeZone) -> [Int64] {
        if !s.enabled { return [] }
        let days = Set(expenses.map { Zones.day(zone, Date(timeIntervalSince1970: Double($0.dateMillis) / 1000)) }).sorted()
        return days.filter { status(s, expenses, day: $0, home: home, rates: rates, zone: zone).over }
    }
}

extension Insights {
    /// The amount in the home currency for an expense: the one saved with it, else today's saved rates; nil when no rate is known.
    public static func homeValue(_ e: Expense, home: String, rates: [String: Double]) -> Double? {
        if e.currency == home { return Double(e.amountMinor) / 100 }
        if let h = e.homeMinor, e.homeCurrency == home { return Double(h) / 100 }
        return CurrencyLogic.convert(Double(e.amountMinor) / 100, from: e.currency, to: home, rates: rates)
    }

    /// The home-currency amount to save with a new expense. Nil if no rate is known.
    public static func freeze(amountMinor: Int64, currency: String, home: String, rates: [String: Double]) -> Int64? {
        if currency == home { return amountMinor }
        return CurrencyLogic.convert(Double(amountMinor) / 100, from: currency, to: home, rates: rates).map { Int64(($0 * 100 + 0.5).rounded(.down)) }
    }
}

public struct MedicalCard: Codable, Equatable {
    public var fullName = "", bloodGroup = "", allergies = "", conditions = "", medications = "", insurance = "", embassy = ""
    public init(fullName: String = "", bloodGroup: String = "", allergies: String = "", conditions: String = "", medications: String = "", insurance: String = "", embassy: String = "") {
        self.fullName = fullName; self.bloodGroup = bloodGroup; self.allergies = allergies; self.conditions = conditions; self.medications = medications; self.insurance = insurance; self.embassy = embassy
    }
    public var isEmpty: Bool { [fullName, bloodGroup, allergies, conditions, medications, insurance, embassy].allSatisfy { $0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty } }
}

public enum SosLogic {
    /// The text sent to a trusted contact. Uses an OpenStreetMap link so it opens in any browser.
    public static func smsBody(lat: Double, lon: Double, accuracyM: Float?, ageMinutes: Int64, name: String = "") -> String {
        let l = JFormat.fixed(lat, 5), o = JFormat.fixed(lon, 5)
        let who = name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "" : " This is \(name)."
        let acc = accuracyM.map { ", accurate to about \(Int($0)) m" } ?? ""
        let old = ageMinutes >= 5 ? " (position from \(ageMinutes) minutes ago)" : ""
        return "I need help.\(who) My location: https://www.openstreetmap.org/?mlat=\(l)&mlon=\(o)#map=17/\(l)/\(o) (\(l), \(o)\(acc))\(old). Sent from Travel Buddy."
    }

    public static func smsTarget(_ phone: String) -> String {
        "smsto:" + String(phone.unicodeScalars.filter { $0.properties.generalCategory == .decimalNumber || $0 == "+" })
    }

    /// The medical card as plain lines, skipping empty fields.
    public static func cardLines(_ c: MedicalCard) -> [(String, String)] {
        [("Name", c.fullName), ("Blood group", c.bloodGroup), ("Allergies", c.allergies), ("Conditions", c.conditions), ("Medication", c.medications), ("Insurance", c.insurance), ("Embassy", c.embassy)]
            .filter { !$0.1.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
    }

    public static let lostPassportSteps = [
        "Report it to the local police and ask for a written report.",
        "Contact your embassy or consulate for an emergency travel document.",
        "Bring your passport copy or photo (check Documents) and passport photos.",
        "Tell your hotel, and your airline if you fly soon.",
        "If a visa was inside it, ask the embassy how to replace that too.",
    ]
}
