import Foundation

// Swift port of the pure rules added in the Android tab passes (2026-12-08): TranslateTab.kt, FirstPair.kt, MoneyFast.kt, PageSearch.kt, ExpenseEdit.kt,
// CountryChoices.kt, OfflineCoverage.startView, Destinations.countryFirst, HomeCards.primaryLabel, ReadyGo passport wording and the PlanLogic additions.
// Everything here is plain text/number rules (no screens), proven by TabPassTests.

/// What Send says when a language pack is missing, instead of doing nothing.
public enum ChatRules {
    public static func needPackMessage(_ names: [String]) -> String {
        names.isEmpty ? "" : "Download \(names.joined(separator: " and ")) first (tap Download), then send again. After that it works with no internet."
    }
}

/// Which language the picker offers first: the ones used lately, then English, then the ones already on the phone.
public enum LangPick {
    public static let maxRecent = 4

    /// The languages the saved pairs of Speak, Talk and Type use that are not on the phone yet (English never needs a pack).
    public static func neededCodes(_ pairValues: [String], have: Set<String>, base: String = "en") -> [String] {
        var seen = Set<String>()
        return pairValues.filter { !$0.isEmpty && $0 != base && !have.contains($0) && seen.insert($0).inserted }.sorted()
    }

    public static func rememberUse(_ recent: [String], _ code: String) -> [String] { Array(([code] + recent.filter { $0 != code }).prefix(maxRecent)) }
    public static func encode(_ list: [String]) -> String { list.joined(separator: ",") }
    public static func decode(_ raw: String?) -> [String] {
        var seen = Set<String>()
        return Array((raw ?? "").split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty && seen.insert($0).inserted }.prefix(maxRecent))
    }

    /// The list shown in the language picker. With no search: recent ones first, then English, then the ones with a pack on the phone, then the rest by name.
    /// With a search: names that start with the text, then names that contain it.
    public static func order(all: [String], recent: [String], packs: Set<String>, query: String, base: String, name: (String) -> String) -> [String] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        func byName(_ a: String, _ b: String) -> Bool { name(a).localizedCaseInsensitiveCompare(name(b)) == .orderedAscending }
        if !q.isEmpty {
            let hits = all.filter { name($0).range(of: q, options: .caseInsensitive) != nil }
            func starts(_ c: String) -> Bool { name(c).range(of: q, options: [.caseInsensitive, .anchored]) != nil }
            return hits.sorted { let a = starts($0), b = starts($1); return a != b ? a : byName($0, $1) }
        }
        let rec = recent.filter { all.contains($0) }
        let rest = all.filter { !rec.contains($0) }
        let english = rest.filter { $0 == base }
        let have = rest.filter { $0 != base && packs.contains($0) }.sorted(by: byName)
        let other = rest.filter { $0 != base && !packs.contains($0) }.sorted(by: byName)
        return rec + english + have + other
    }
}

/// Which tab of the phrasebook opens first.
public enum PhrasebookStart {
    /// The Saved tab is only worth opening when something is saved; otherwise open the first ready-made group so the page is never empty.
    public static func category(requested: String?, savedCount: Int, ownCount: Int, first: String, favourites: String = "Saved", own: String = "My own") -> String {
        guard let r = requested else { return first }
        if r == favourites && savedCount == 0 { return first }
        if r == own && ownCount == 0 { return first }
        return r
    }
}

/// The one line that says how far a language download is.
public enum PackProgress {
    public static func percent(soFarBytes: Int64, totalBytes: Int64, guessBytes: Int64 = 30 * 1024 * 1024) -> Int? {
        if soFarBytes <= 0 { return nil }
        let total = totalBytes > 0 ? totalBytes : guessBytes
        return Int(min(99, max(1, soFarBytes * 100 / total)))
    }
    public static func label(name: String, percent: Int?, online: Bool) -> String {
        if !online { return "Waiting for internet… tap to cancel" }
        guard let p = percent else { return "Downloading \(name)… tap to cancel" }
        return "Downloading \(name) \(p)%… tap to cancel"
    }
}

/// The Translate tab's fixed row (Phrases | History | Emergency) and its history order.
public enum TranslateQuick {
    public static func historyOrder(_ current: String) -> [ConvKind] {
        let first: ConvKind
        switch current { case "Talk": first = .talk; case "Type", "Chat": first = .chat; default: first = .speak }
        return [first] + [ConvKind.speak, .talk, .chat].filter { $0 != first }
    }
    public static func shownOn(_ page: String) -> Bool { NavData.translateSubs.contains(page) }
}

/// The language pair a brand new user starts with: the trip country language when a trip exists, otherwise ask once (short, skippable).
public enum FirstPair {
    public enum Action: Equatable { case nothing, useTripLanguage, ask }
    public static let keys = ["speak", "talk", "chat"]

    public static func isExistingInstall(firstInstallMillis: Int64, lastUpdateMillis: Int64) -> Bool { lastUpdateMillis - firstInstallMillis > 60_000 }
    public static func tripLanguage(_ tripCountry: String?) -> String? { LangData.suggest(tripCountry).first }
    public static func decide(alreadyAnswered: Bool, hasStoredPair: Bool, existingInstall: Bool, tripCountry: String?) -> Action {
        if alreadyAnswered || hasStoredPair || existingInstall { return .nothing }
        return tripLanguage(tripCountry) != nil ? .useTripLanguage : .ask
    }
    /// What the question starts on: the language of the trip or phone country, otherwise Hindi (the old default).
    public static func suggestion(tripCountry: String?, phoneCountry: String?) -> String { tripLanguage(tripCountry) ?? LangData.suggest(phoneCountry).first ?? "hi" }
}

/// Which currency a new expense starts in: the trip's currency, else the last one used, else the phone's country, else home.
public enum CurrencyPick {
    public static func initial(trip: String?, lastUsed: String?, phone: String?, home: String) -> String {
        [trip, lastUsed, phone, home].compactMap { $0?.uppercased() }.first { CurrencyLogic.isCode($0) } ?? "USD"
    }
}

/// The last few currency pairs used in the converter, newest first.
public enum RecentPairs {
    public static let max = 3
    public static func push(_ list: [RateTrend.Pair], _ pair: RateTrend.Pair) -> [RateTrend.Pair] {
        if pair.from == pair.to { return list }
        return Array(([pair] + list.filter { $0 != pair }).prefix(max))
    }
}

/// Split a bill with friends who do not have the app: names, who paid how much, equal shares. Nothing is saved; the result is a plain message to share.
public enum SplitBill {
    public struct Person: Equatable { public var name: String; public var paidMinor: Int64; public init(_ name: String, _ paidMinor: Int64) { self.name = name; self.paidMinor = paidMinor } }

    /// A name is trimmed, commas removed, and cut to 24 characters.
    public static func cleanName(_ raw: String) -> String {
        let t = raw.replacingOccurrences(of: ",", with: " ").trimmingCharacters(in: .whitespacesAndNewlines)
        let one = t.split(whereSeparator: { $0.isWhitespace }).joined(separator: " ")
        return String(one.prefix(24))
    }
    public static func total(_ people: [Person]) -> Int64 { people.reduce(0) { $0 + $1.paidMinor } }
    public static func share(_ people: [Person]) -> Int64 { people.isEmpty ? 0 : total(people) / Int64(people.count) }

    private static func named(_ people: [Person]) -> [Person] { people.map { Person(cleanName($0.name), $0.paidMinor) }.filter { !$0.name.isEmpty } }

    /// Who pays whom, fewest payments. Same rule as the Who pays page.
    public static func transfers(_ people: [Person], currency: String) -> [Transfer] {
        let n = named(people)
        if n.count < 2 || total(n) <= 0 { return [] }
        let all = n.map { $0.name }.joined(separator: ", ")
        let bills = n.filter { $0.paidMinor > 0 }.map {
            Expense(title: "Split", amountMinor: $0.paidMinor, currency: currency, category: "Other", paidBy: $0.name, participants: all, dateMillis: 0, business: false)
        }
        return Splitter.settle(bills)
    }

    /// The message that is shared: a headline, one line per payment, the footer.
    public static func message(title: String, people: [Person], currency: String) -> String {
        let n = named(people)
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let label = t.isEmpty ? "our bill" : t
        var s = "Splitting \(label): \(Splitter.format(total(n))) \(currency) between \(n.count) people, \(Splitter.format(share(n))) \(currency) each.\n"
        let tr = transfers(n, currency: currency)
        if tr.isEmpty { s += "Everyone is even. Nothing to pay.\n" }
        else { for x in tr { s += "- \(x.from) pays \(x.to) \(Splitter.format(x.amountMinor)) \(x.currency)\n" } }
        return s + "Sent from Travel Buddy."
    }

    public static func defaultNames(_ count: Int) -> [String] { (1...min(12, max(2, count))).map { $0 == 1 ? "Me" : "Friend \($0)" } }
}

/// Editing a saved expense: the same form, prefilled. The id, the date and the receipt photo stay.
public enum ExpenseEdit {
    public static func updated(_ old: Expense, title: String, amountMinor: Int64, currency: String, categoryLabel: String?, paidBy: String,
                               participants: String, business: Bool, payment: String, ledgerStored: String, home: String, rates: [String: Double]) -> Expense {
        let sameMoney = old.amountMinor == amountMinor && old.currency.lowercased() == currency.lowercased() && old.homeMinor != nil && old.homeCurrency.lowercased() == home.lowercased()
        var e = old
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        e.title = t.isEmpty ? "Expense" : t
        e.amountMinor = amountMinor; e.currency = currency
        e.category = categoryLabel ?? Insights.categorize(title).rawValue
        let p = paidBy.trimmingCharacters(in: .whitespacesAndNewlines)
        e.paidBy = p.isEmpty ? "Me" : p
        e.participants = participants; e.business = business; e.payment = payment; e.ledger = ledgerStored
        e.homeMinor = sameMoney ? old.homeMinor : Insights.freeze(amountMinor: amountMinor, currency: currency, home: home, rates: rates)
        e.homeCurrency = sameMoney ? old.homeCurrency : home
        return e
    }

    /// The category to keep when the form has none picked: a settlement keeps its own label, anything else is guessed again from the words.
    public static func keepCategory(_ old: Expense, picked: Cat?) -> String? {
        if let p = picked { return p.rawValue }
        return Cat.fromLabel(old.category) == nil ? old.category : nil
    }
}

/// The country picker: type to search, and the countries used lately (then the most common ones) come first.
public enum CountryChoices {
    public static let common = ["us", "gb", "fr", "de", "it", "es", "jp", "th", "in", "ae", "au", "ca", "mx", "tr", "sg"]
    public static let maxRecent = 5

    public struct Result: Equatable { public let first: [String]; public let rest: [String] }

    public static func shown(all: [String], name: (String) -> String, query: String, recent: [String], common: [String] = CountryChoices.common) -> Result {
        let q = Destinations.fold(query)
        if q.isEmpty {
            var seen = Set<String>()
            let top = Array((recent + common).filter { all.contains($0) && seen.insert($0).inserted }.prefix(maxRecent + 6))
            return Result(first: top, rest: all.filter { !top.contains($0) })
        }
        let hits = all.filter { Destinations.fold(name($0)).contains(q) || $0.lowercased() == q }
        func starts(_ c: String) -> Bool { Destinations.fold(name(c)).hasPrefix(q) || c.lowercased() == q }
        let sorted = hits.enumerated().sorted { let a = starts($0.element), b = starts($1.element); return a != b ? a : $0.offset < $1.offset }.map { $0.element }
        return Result(first: [], rest: sorted)
    }

    /// The newest choice goes to the front; no repeats; at most `maxRecent`.
    public static func pushRecent(_ list: [String], _ code: String) -> [String] { Array(([code.lowercased()] + list.filter { $0.lowercased() != code.lowercased() }).prefix(maxRecent)) }
    public static func parse(_ raw: String?) -> [String] {
        var seen = Set<String>()
        return Array((raw ?? "").split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces).lowercased() }.filter { $0.count == 2 && seen.insert($0).inserted }.prefix(maxRecent))
    }
    public static func encode(_ list: [String]) -> String { list.joined(separator: ",") }
}

/// Where the Maps page opens when it was not left somewhere before.
public enum MapStart {
    public struct View: Equatable { public let lat, lon, zoom: Double }
    /// The hotel, else the last known position of the phone, else the first saved map area (box = south, west, north, east), else nil (world view).
    public static func startView(hotel: (Double, Double)?, lastKnown: (Double, Double)?, savedBoxes: [[Double]]) -> View? {
        if let h = hotel { return View(lat: h.0, lon: h.1, zoom: 12) }
        if let l = lastKnown { return View(lat: l.0, lon: l.1, zoom: 12) }
        if let b = savedBoxes.first, b.count == 4 { return View(lat: (b[0] + b[2]) / 2, lon: (b[1] + b[3]) / 2, zoom: 11) }
        return nil
    }
}

/// The plain rules of the Maps page layout.
public enum MapsLayout {
    public static let tiles = ["Save Place", "Offline Map", "More"]
    public static let moreItems = ["My Places", "Import GPX or KML", "Export places as GPX", "Export places as KML",
                                   "Open this spot in Google Maps", "Open this spot in Organic Maps", "Open this spot in any maps app", "Get Organic Maps (offline maps)"]
    public static func showTakeMeBack(_ hasHotel: Bool) -> Bool { hasHotel }
    public static func takeMeBackLabel(_ hotelName: String?) -> String {
        let n = (hotelName ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        return "Take me back to " + (n.isEmpty ? "your hotel" : n)
    }
}

extension Destinations {
    /// Puts the places of the trip's own country first. The order inside each group is kept. No country: unchanged.
    public static func countryFirst(_ list: [Destination], _ countryCode: String?) -> [Destination] {
        let cc = (countryCode ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if cc.count != 2 { return list }
        return list.filter { $0.countryCode.lowercased() == cc.lowercased() } + list.filter { $0.countryCode.lowercased() != cc.lowercased() }
    }
}

extension HomeCards {
    /// The one gold button on the trip hero. Before the trip: get ready (nothing once everything is ready); on the trip: take me back to the hotel;
    /// after: start a new trip. nil = no button. (No trip at all: the screen shows "Start a trip".)
    public static func primaryLabel(_ phase: TripPhase, _ summary: ReadySummary?) -> String? {
        switch phase {
        case .before: if let s = summary, s.total > 0, s.percent >= 100 { return nil }; return "Get ready for this trip"
        case .on: return "Take me back to my hotel"
        case .after: return "Start a new trip"
        }
    }
}

extension PlanLogic {
    /// True when something in the "More options" fold of the plan form is already set, so the fold opens by itself.
    public static func hasMoreOptions(repeats: Bool, leads: [Int], confirmation: String, hasDocsOrFiles: Bool, notes: String, leaveAlert: Bool) -> Bool {
        repeats || leads.sorted() != [defaultLead] || !confirmation.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || hasDocsOrFiles
            || !notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || leaveAlert
    }

    /// A time box was just tapped (`fresh`) and characters were added after the suggested time ("21:00" became "21:001530"): keep only what was typed.
    public static func typedOverSuggestion(old: String, new: String, fresh: Bool) -> String {
        if fresh && !old.isEmpty && new.count > old.count && new.hasPrefix(old) { return String(new.dropFirst(old.count)) }
        return new
    }

    /// Four typed digits become a clock time: "1430" gives "14:30". Anything else is left as typed.
    public static func autoColon(_ text: String) -> String {
        if text.count == 4 && text.allSatisfy({ $0 >= "0" && $0 <= "9" }) { return String(text.prefix(2)) + ":" + String(text.suffix(2)) }
        return text
    }

    /// The date and start time a NEW activity opens with: the next full hour on the clock of `zone`. `wanted` (an epoch day in that zone) is the day the traveller
    /// was looking at: another day than today starts at 09:00. Returns the epoch day and the minutes since midnight.
    public static func defaultStart(now: Date, zone: TimeZone, wantedDay: Int64? = nil) -> (day: Int64, minutes: Int) {
        let next = now.addingTimeInterval(3600)
        let nextDay = Zones.day(zone, next), nextHour = Zones.hour(zone, next)
        let today = Zones.day(zone, now)
        if let w = wantedDay, w > today { return (w, 9 * 60) }
        return (nextDay, nextHour * 60)
    }
}

/// Search by what you want to DO, not only by what you saved: typing "passport", "weather", "taxi" or "split" finds the page that does it.
public enum PageSearch {
    private static let words: [String: String] = [
        "speak": "translate speech voice say listen microphone", "talk": "conversation two way translate", "chat": "type text write message translate",
        "camera": "scan sign menu photo picture translate", "phrases": "phrasebook phrase sentences",
        "taxi": "address driver show hotel address", "back": "hotel way back lost directions return",
        "expense": "spend spent cost money pay receipt add", "currency": "convert converter exchange rate money",
        "group": "split bill share friends", "maps": "map directions route navigate offline",
        "food": "restaurant eat lunch dinner cafe", "atm": "cash bank withdraw money", "pharmacy": "medicine drug chemist",
        "hospital": "doctor clinic emergency", "transport": "bus taxi train metro station", "nearby": "around places close",
        "places": "attractions sights visit destinations ideas where to go", "guide": "country guide tips customs", "planner": "plan trip itinerary build",
        "ask": "assistant ai question help", "plan": "itinerary schedule booking reminder agenda day", "docs": "passport visa ticket insurance papers documents id",
        "ready": "checklist offline prepare readiness", "packing": "luggage list todo to-do bag", "pickup": "airport sign name card",
        "meetings": "meeting notes work", "clients": "client contacts business", "sos": "help emergency police ambulance fire danger",
        "notes": "note memo write", "time": "clock timezone time zone call jet lag", "essentials": "plug voltage tipping water rules",
        "compare": "flight flights hotel hotels price prices cheap booking fares", "weather": "forecast rain temperature hot cold sun",
        "trips": "trip saved import share", "newtrip": "new trip add create start", "languages": "download language pack offline",
        "backup": "restore export save copy", "expenses": "report csv spending list total",
    ]

    static func tokens(_ s: String) -> [String] {
        s.lowercased().split(whereSeparator: { !(($0 >= "a" && $0 <= "z") || ($0 >= "0" && $0 <= "9")) }).map(String.init)
    }

    /// The pages that match `query` (at least two letters), best first, at most `limit`. Every word typed must match the start of a word of the page name or its extra words.
    public static func find(_ query: String, limit: Int = 6) -> [Shortcut] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.count < 2 { return [] }
        let typed = tokens(q)
        if typed.isEmpty { return [] }
        var scored: [(Shortcut, Int, Int)] = []
        for (i, s) in Shortcuts.all.enumerated() {
            let name = tokens(s.label), extra = tokens(words[s.key] ?? "")
            if !typed.allSatisfy({ t in name.contains { $0.hasPrefix(t) } || extra.contains { $0.hasPrefix(t) } }) { continue }
            let l = s.label.lowercased()
            let score: Int
            if l == q { score = 100 } else if l.hasPrefix(q) { score = 80 } else if typed.allSatisfy({ t in name.contains { $0.hasPrefix(t) } }) { score = 60 } else { score = 30 }
            scored.append((s, score, i))
        }
        let sorted = scored.sorted { $0.1 != $1.1 ? $0.1 > $1.1 : $0.2 < $1.2 }.map { $0.0 }
        var seen = Set<String>()
        return Array(sorted.filter { seen.insert($0.group + "/" + $0.sub + "/" + ($0.arg ?? "")).inserted }.prefix(limit))
    }
}
