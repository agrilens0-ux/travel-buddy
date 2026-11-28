import Foundation

// Swift port of what Home shows: TravelContext + Capabilities (what works now, what to suggest), Insights (spending summary), BackupNudge.
// Proven by docs/ios/home-vectors.json (made by the Android code).

public struct OfflineResources: Equatable {
    public var languagePacks: Set<String>, speechModels: Int, mapAreas: Int, savedPlaces: Int, ratesAgeDays: Int64?, savedAnswers: Int, hotelSaved: Bool
    public init(languagePacks: Set<String> = [], speechModels: Int = 0, mapAreas: Int = 0, savedPlaces: Int = 0, ratesAgeDays: Int64? = nil, savedAnswers: Int = 0, hotelSaved: Bool = false) {
        self.languagePacks = languagePacks; self.speechModels = speechModels; self.mapAreas = mapAreas; self.savedPlaces = savedPlaces; self.ratesAgeDays = ratesAgeDays; self.savedAnswers = savedAnswers; self.hotelSaved = hotelSaved
    }
}

/// Everything the app knows about the traveller's situation right now. Read on the phone, never sent anywhere.
public struct TravelContext {
    public var countryIso: String? = nil
    public var mode: TravelMode = .holiday
    public var zoneId: String = TimeZone.current.identifier
    public var nowMillis: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    public var online = true, unmetered = true
    public var batteryPercent: Int? = nil
    public var charging = false, lowPower = false
    public var offline = OfflineResources()
    public var nextPlanTitle: String? = nil
    public var nextPlanMillis: Int64? = nil
    public var destinationLanguages: [String] = []
    public var homeCurrency = "USD"
    public var localCurrency: String? = nil
    public var keyForAiSaved = false, notificationsOn = true, hasTelephony = true
    public init() {}

    public var localHour: Int { Zones.hour(TimeZone(identifier: zoneId) ?? .current, Date(timeIntervalSince1970: Double(nowMillis) / 1000)) }
    public var minutesToNextPlan: Int64? { nextPlanMillis.map { ($0 - nowMillis) / 60_000 }.flatMap { $0 >= -30 ? $0 : nil } }
    /// The destination language the traveller has NOT prepared yet, if any (only when none of the country's languages is on the phone).
    public var missingLanguage: String? {
        if destinationLanguages.contains(where: { $0 != "en" && offline.languagePacks.contains($0) }) { return nil }
        return destinationLanguages.first { $0 != "en" }
    }
}

public enum CapStatus: String { case ready = "READY", limited = "LIMITED", unavailable = "UNAVAILABLE" }
public struct Capability: Equatable { public let name: String, status: CapStatus, detail: String, fixGroup: String?, fixSub: String? }
public struct Suggestion: Equatable { public let text: String, group: String, sub: String, priority: Int }

public enum Capabilities {
    static func age(_ d: Int64?) -> String? { guard let d = d else { return nil }; return d == 0 ? "today" : d == 1 ? "1 day ago" : "\(d) days ago" }
    static func cap(_ n: String, _ s: CapStatus, _ d: String, _ g: String? = nil, _ f: String? = nil) -> Capability { Capability(name: n, status: s, detail: d, fixGroup: g, fixSub: f) }

    public static func evaluate(_ c: TravelContext) -> [Capability] {
        var out: [Capability] = []
        let ready = c.destinationLanguages.isEmpty || c.destinationLanguages.allSatisfy { $0 == "en" } || c.missingLanguage == nil
        if ready && c.destinationLanguages.contains(where: { $0 != "en" }) { out.append(cap("Translation", .ready, "The local language pack is on the phone, so it works offline.")) }
        else if ready { out.append(cap("Translation", .ready, "English is widely used here; no pack needed.")) }
        else if c.online { out.append(cap("Translation", .limited, "The local language pack is not downloaded yet. Download it while you have internet.", "Translate", "Languages")) }
        else { out.append(cap("Translation", .unavailable, "No local language pack and no internet, so only saved phrases work.", "Translate", "Phrases")) }

        if c.offline.mapAreas > 0 { out.append(cap("Maps", .ready, "\(c.offline.mapAreas) saved map area\(c.offline.mapAreas == 1 ? "" : "s") work offline.")) }
        else if c.online { out.append(cap("Maps", .limited, "Works online only. Save your city while you have internet.", "Trip", "Maps")) }
        else { out.append(cap("Maps", .limited, "No saved area. Only places you already looked at may show. Take me back still works with GPS.", "Trip", "Back")) }

        out.append(c.offline.hotelSaved ? cap("Take me back", .ready, "Your hotel is saved. It needs only GPS, not internet.") : cap("Take me back", .limited, "Save your hotel so it can bring you back.", "Trip", "Back"))

        if c.offline.savedPlaces > 0 { out.append(cap("Nearby", .ready, "\(c.offline.savedPlaces) places saved for offline use.")) }
        else if c.online { out.append(cap("Nearby", .limited, "Nothing saved yet. Press update while online.", "Trip", "Nearby")) }
        else { out.append(cap("Nearby", .unavailable, "Nothing saved and no internet.", "Trip", "Nearby")) }

        if c.localCurrency == nil || c.homeCurrency == c.localCurrency { out.append(cap("Currency", .ready, "No conversion needed.")) }
        else if let a = c.offline.ratesAgeDays {
            out.append(a > 7 ? cap("Currency", .limited, "Rates are \(age(a)!); they may be out of date.", "More", "Currency") : cap("Currency", .ready, "Rates saved \(age(a)!)."))
        } else { out.append(cap("Currency", c.online ? .limited : .unavailable, "No rates saved yet." + (c.online ? " Update once." : ""), "More", "Currency")) }

        if !c.keyForAiSaved { out.append(cap("AI guide", .unavailable, "Switched off. Add your own key in Settings to use it.", "More", "Settings")) }
        else if !c.online { out.append(cap("AI guide", .limited, "Needs internet. \(c.offline.savedAnswers > 0 ? "\(c.offline.savedAnswers) saved answers are still available." : "")".trimmingCharacters(in: .whitespaces))) }
        else { out.append(cap("AI guide", .ready, "Ready, using your own key.")) }

        out.append(c.notificationsOn ? cap("Reminders", .ready, "Allowed.") : cap("Reminders", .unavailable, "Notifications are off, so reminders cannot show.", "More", "Safety"))
        out.append(c.hasTelephony ? cap("Emergency text", .ready, "Opens your messages app. It needs a SIM; the app cannot see whether it was delivered.")
                                  : cap("Emergency text", .limited, "This phone has no SIM, so it can only share through other apps.", "More", "SOS"))
        return out
    }

    /// The few things worth telling the traveller right now, most important first.
    public static func suggestions(_ c: TravelContext, limit: Int = 3) -> [Suggestion] {
        var out: [Suggestion] = []
        func s(_ t: String, _ g: String, _ sub: String, _ p: Int) { out.append(Suggestion(text: t, group: g, sub: sub, priority: p)) }
        if let bat = c.batteryPercent, bat <= 20, !c.charging { s("Battery is at \(bat)%. Battery saver is on; screenshots of your hotel and booking help if the phone dies.", "Trip", "Back", 100) }
        if let m = c.minutesToNextPlan, (-30...120).contains(m) {
            s("\(c.nextPlanTitle ?? "Your next plan") \(m <= 0 ? "is starting now" : "starts in \(m < 60 ? "\(m) min" : "\(m / 60) h \(m % 60) min")").", "Trip", "Plan", 90)
        }
        if c.missingLanguage != nil && c.online { s("You have internet\(c.unmetered ? " on Wi-Fi" : ""). Download the local language now, so translation works when you do not.", "Translate", "Languages", c.unmetered ? 80 : 55) }
        if !c.offline.hotelSaved { s("Save your hotel so Take me back can get you home with no signal.", "Trip", "Back", 70) }
        if c.offline.mapAreas == 0 && c.online && c.unmetered { s("Save an offline map of this area while you are on Wi-Fi.", "Trip", "Maps", 60) }
        if !c.online && c.offline.mapAreas == 0 { s("You are offline with no saved map. Take me back still works with GPS.", "Trip", "Back", 75) }
        if !c.notificationsOn { s("Notifications are off, so reminders will not show.", "More", "Safety", 65) }
        let h = c.localHour
        if c.offline.hotelSaved && (h >= 22 || h < 5) { s("It is late. Take me back is one tap away.", "Trip", "Back", 50) }
        if c.mode == .business, let m = c.minutesToNextPlan, (0...180).contains(m) { s("Meeting soon: your phrases and conversation mode are ready.", "Translate", "Phrases", 45) }
        let sorted = out.enumerated().sorted { $0.element.priority != $1.element.priority ? $0.element.priority > $1.element.priority : $0.offset < $1.offset }.map { $0.element }
        var seen = Set<String>(); var unique: [Suggestion] = []
        for x in sorted where seen.insert(x.sub + x.group).inserted { unique.append(x) }
        return Array(unique.prefix(limit))
    }
}

extension Insights {
    public struct Slice: Equatable { public let cat: Cat; public let amount: Double }
    public struct Summary {
        public let total: Double
        public let slices: [Slice]
        /// The last 7 days ending today, oldest first.
        public let perDay: [(day: Int64, amount: Double)]
        public let unconverted: Int
        public let dailyAverage: Double
        public let biggestTitle: String?
        public let biggestAmount: Double
        public let businessTotal: Double
    }

    static func dayOf(_ e: Expense, _ zone: TimeZone) -> Int64 { Zones.day(zone, Date(timeIntervalSince1970: Double(e.dateMillis) / 1000)) }

    public static func summarize(_ expenses: [Expense], home: String, rates: [String: Double], today: Int64, zone: TimeZone) -> Summary {
        var total = 0.0, business = 0.0; var unconverted = 0
        var biggest: (String, Double)? = nil
        var catOrder: [Cat] = []; var byCat: [Cat: Double] = [:]; var byDay: [Int64: Double] = [:]; var earliest: Int64? = nil
        for e in expenses {
            if e.category == settlement { continue }
            guard let v = homeValue(e, home: home, rates: rates) else { unconverted += 1; continue }
            total += v; if e.business { business += v }
            let c = categoryOf(e); if byCat[c] == nil { catOrder.append(c) }; byCat[c, default: 0] += v
            let d = dayOf(e, zone); byDay[d, default: 0] += v
            if earliest == nil || d < earliest! { earliest = d }
            if biggest == nil || v > biggest!.1 { biggest = (e.title, v) }
        }
        let days = earliest.map { max(today - $0 + 1, 1) } ?? 1
        let slices = catOrder.enumerated().sorted { byCat[$0.element]! != byCat[$1.element]! ? byCat[$0.element]! > byCat[$1.element]! : $0.offset < $1.offset }.map { Slice(cat: $0.element, amount: byCat[$0.element]!) }
        return Summary(total: total, slices: slices, perDay: (0...6).reversed().map { (today - Int64($0), byDay[today - Int64($0)] ?? 0) }, unconverted: unconverted,
                       dailyAverage: total == 0 ? 0 : total / Double(days), biggestTitle: biggest?.0, biggestAmount: biggest?.1 ?? 0, businessTotal: business)
    }

    /// What each person's share of the spending comes to, in the home currency. People are split equally; settlements are not spending.
    public static func perPerson(_ expenses: [Expense], home: String, rates: [String: Double]) -> [(name: String, amount: Double)] {
        var order: [String] = []; var totals: [String: Double] = [:]
        for e in expenses {
            if e.category == settlement { continue }
            guard let v = homeValue(e, home: home, rates: rates) else { continue }
            var seen = Set<String>(); var people = Splitter.names(e.participants).filter { seen.insert($0).inserted }
            if people.isEmpty { let p = e.paidBy.trimmingCharacters(in: .whitespacesAndNewlines); people = [p.isEmpty ? "Me" : p] }
            for p in people { if totals[p] == nil { order.append(p) }; totals[p, default: 0] += v / Double(people.count) }
        }
        return order.enumerated().sorted { totals[$0.element]! != totals[$1.element]! ? totals[$0.element]! > totals[$1.element]! : $0.offset < $1.offset }.map { ($0.element, totals[$0.element]!) }
    }

    /// Total spending for each day that has any, newest first, in the home currency.
    public static func byDay(_ expenses: [Expense], home: String, rates: [String: Double], zone: TimeZone) -> [(day: Int64, amount: Double)] {
        var m: [Int64: Double] = [:]
        for e in expenses { if e.category == settlement { continue }; if let v = homeValue(e, home: home, rates: rates) { m[dayOf(e, zone), default: 0] += v } }
        return m.sorted { $0.key > $1.key }.map { ($0.key, $0.value) }
    }

    /// Share of the budget used, from 0 to 1 (more than 1 means over budget).
    public static func budgetUsed(spent: Double, budget: Double) -> Double { budget <= 0 ? 0 : spent / budget }

    /// Spreadsheets run text starting with = + - @ as a formula. A leading apostrophe stops that.
    static func safe(_ cell: String) -> String {
        let c = cell.replacingOccurrences(of: "\r", with: " ").replacingOccurrences(of: "\n", with: " ")
        let guarded = (c.first.map { "=+-@\t".contains($0) } ?? false) ? "'" + c : c
        return guarded.contains(where: { $0 == "," || $0 == "\"" }) ? "\"" + guarded.replacingOccurrences(of: "\"", with: "\"\"") + "\"" : guarded
    }

    public static func toCsv(_ expenses: [Expense], businessOnly: Bool, zone: TimeZone) -> String {
        let rows = expenses.enumerated().filter { !businessOnly || $0.element.business }.sorted { $0.element.dateMillis != $1.element.dateMillis ? $0.element.dateMillis < $1.element.dateMillis : $0.offset < $1.offset }.map { $0.element }
        var s = "date,title,category,amount,currency,paid_by,shared_by,business,payment,amount_home,home_currency\r\n"
        for e in rows {
            s += [ExpiryLogic.format(dayOf(e, zone)), e.title, categoryOf(e).rawValue, Splitter.format(e.amountMinor), e.currency, e.paidBy, Splitter.names(e.participants).joined(separator: "; "), e.business ? "yes" : "no",
                  e.payment, e.homeMinor.map { Splitter.format($0) } ?? "", e.homeMinor != nil ? e.homeCurrency : ""].map(safe).joined(separator: ",") + "\r\n"
        }
        return s
    }
}

/// When to remind the traveller to make an encrypted backup: only when there is something worth saving, never in the first week, at most once a week. Whole days only.
public enum BackupNudge {
    public static let firstAfterDays: Int64 = 7, staleAfterDays: Int64 = 14, repeatEveryDays: Int64 = 7
    public static func due(hasData: Bool, installDay: Int64, lastBackupDay: Int64?, lastNudgeDay: Int64?, today: Int64) -> Bool {
        if !hasData { return false }
        if let n = lastNudgeDay, today - n < repeatEveryDays { return false }
        if let b = lastBackupDay { return today - b >= staleAfterDays }
        return today - installDay >= firstAfterDays
    }
    public static func message(daysSinceBackup: Int64?) -> String {
        if let d = daysSinceBackup { return "Your last backup was \(d) days ago. A fresh one takes a minute and protects you if the phone is lost." }
        return "You have not made a backup yet. If this phone is lost, your trip data is lost with it. It takes a minute."
    }
}
