import Foundation

// Swift port of logic/Ledgers.kt (headings), ExpenseSummary and CurrencyPairs.
// Proven by the Android test cases ported to LedgersAndPairsTests and by docs/ios/ledgers-vectors.json (made by the Android code).

/// Headings ("ledgers") keep different kinds of spending apart: Personal, Business, "Goa trip with Raj" and so on. Each expense is filed under one
/// heading, kept in the expense's own `ledger` text. An empty value means the default heading. Group expenses live in their own tables and are never
/// part of these headings, so they can never be mixed into personal totals.
public enum Ledgers {
    public static let defaultName = "Personal"
    public static let business = "Business"
    public static let maxLen = 40

    /// The heading an expense is filed under (the default when none was set).
    public static func of(_ e: Expense) -> String { let t = e.ledger.trimmingCharacters(in: .whitespacesAndNewlines); return t.isEmpty ? defaultName : t }

    /// A typed heading made tidy: single spaces, at most `maxLen` characters, no line breaks. Blank gives nil.
    public static func clean(_ raw: String) -> String? {
        let single = raw.replacingOccurrences(of: "[ \\t\\n\\u{0B}\\u{0C}\\r]+", with: " ", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines)
        // Kotlin's take() counts UTF-16 units
        let units = Array(single.utf16)
        let cut = units.count > maxLen ? String(decoding: units.prefix(maxLen), as: UTF16.self) : single
        let t = cut.trimmingCharacters(in: .whitespacesAndNewlines)
        return t.isEmpty ? nil : t
    }

    /// The text to store: the default heading is stored as empty so old and new data look the same.
    public static func stored(_ name: String) -> String {
        guard let c = clean(name), c.lowercased() != defaultName.lowercased() else { return "" }
        return c
    }

    /// All headings in use, plus any `extra` ones (created but still empty). The default is always first. Names are matched ignoring case.
    public static func names(_ expenses: [Expense], extra: [String] = []) -> [String] {
        var order: [String] = [defaultName.lowercased()]; var seen: [String: String] = [defaultName.lowercased(): defaultName]
        for n in expenses.map({ of($0) }) + extra.compactMap({ clean($0) }) { let k = n.lowercased(); if seen[k] == nil { seen[k] = n; order.append(k) } }
        return order.map { seen[$0]! }
    }

    /// Returns the existing spelling of `name` when it matches ignoring case, so "goa trip" and "Goa Trip" are one heading.
    public static func canonical(_ name: String, known: [String]) -> String? {
        guard let c = clean(name) else { return nil }
        return known.first { $0.lowercased() == c.lowercased() } ?? c
    }

    /// The expenses under one heading, or all of them when `ledger` is nil.
    public static func filter(_ expenses: [Expense], ledger: String?) -> [Expense] {
        guard let l = ledger else { return expenses }
        return expenses.filter { of($0).lowercased() == l.lowercased() }
    }

    /// One line per heading: how many expenses and the total in the home currency. Settlements are not spending.
    public struct LedgerTotal: Equatable { public let name: String; public let count: Int; public let total: Double; public let unconverted: Int }

    public static func totals(_ expenses: [Expense], home: String, rates: [String: Double], extra: [String] = []) -> [LedgerTotal] {
        names(expenses, extra: extra).map { n in
            var count = 0, loose = 0; var total = 0.0
            for e in filter(expenses, ledger: n) {
                if e.category == Insights.settlement { continue }
                count += 1
                if let v = Insights.homeValue(e, home: home, rates: rates) { total += v } else { loose += 1 }
            }
            return LedgerTotal(name: n, count: count, total: total, unconverted: loose)
        }
    }

    // MARK: the created-headings text kept in the settings (file tm_ledgers, key names / last)

    public static func encodeNames(_ list: [String]) -> String {
        var seen = Set<String>(); var out: [String] = []
        for n in list.compactMap({ clean($0) }) where seen.insert(n.lowercased()).inserted { out.append(n) }
        return out.joined(separator: "\n")
    }

    public static func decodeNames(_ raw: String?) -> [String] {
        var seen = Set<String>(); var out: [String] = []
        for n in (raw ?? "").components(separatedBy: "\n").compactMap({ clean($0) }) where seen.insert(n.lowercased()).inserted { out.append(n) }
        return Array(out.prefix(30))
    }
}

/// The Summary view of the Expenses screen: the same expenses cut four ways, all in the home currency at the saved rates.
public enum ExpenseSummary {
    public struct Result {
        public let total: Double
        public let count: Int
        public let byCategory: [(name: String, amount: Double)]
        /// Epoch day (days since 1970-01-01), newest first.
        public let byDay: [(day: Int64, amount: Double)]
        public let byPayment: [(name: String, amount: Double)]
        public let byLedger: [(name: String, amount: Double)]
        public let business: Double
        public let personal: Double
        /// Expenses with no known home-currency amount, summed in their own currency (never added to the total).
        public let notConverted: [String: Int64]
    }

    private static func sortedDesc(_ order: [String], _ m: [String: Double]) -> [(name: String, amount: Double)] {
        order.enumerated().sorted { m[$0.element]! != m[$1.element]! ? m[$0.element]! > m[$1.element]! : $0.offset < $1.offset }.map { ($0.element, m[$0.element]!) }
    }

    public static func build(_ expenses: [Expense], home: String, rates: [String: Double], zone: TimeZone = .current) -> Result {
        var catO: [String] = [], payO: [String] = [], ledO: [String] = []
        var cat: [String: Double] = [:], pay: [String: Double] = [:], led: [String: Double] = [:], day: [Int64: Double] = [:]
        var loose: [String: Int64] = [:]
        var total = 0.0, business = 0.0; var count = 0
        for e in expenses {
            if e.category == Insights.settlement { continue }
            count += 1
            guard let v = Insights.homeValue(e, home: home, rates: rates) else { loose[e.currency.uppercased(), default: 0] += e.amountMinor; continue }
            total += v
            if e.business { business += v }
            let c = Insights.categoryOf(e).rawValue; if cat[c] == nil { catO.append(c) }; cat[c, default: 0] += v
            day[Zones.day(zone, Date(timeIntervalSince1970: Double(e.dateMillis) / 1000)), default: 0] += v
            let p = e.payment.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Not said" : e.payment; if pay[p] == nil { payO.append(p) }; pay[p, default: 0] += v
            let l = Ledgers.of(e); if led[l] == nil { ledO.append(l) }; led[l, default: 0] += v
        }
        return Result(total: total, count: count, byCategory: sortedDesc(catO, cat), byDay: day.sorted { $0.key > $1.key }.map { ($0.key, $0.value) },
                      byPayment: sortedDesc(payO, pay), byLedger: sortedDesc(ledO, led), business: business, personal: total - business, notConverted: loose)
    }
}

/// Currency names for the From / To pickers, and the rules for saving a favourite pair. Pure logic, no network.
public enum CurrencyPairs {
    /// The English name of a currency code ("VND" gives "Vietnamese Dong"), or the code itself when the phone does not know it.
    /// The names come from the phone's own list, so a few may be worded a little differently on iPhone and Android.
    public static func name(_ code: String) -> String {
        let up = code.uppercased()
        if let n = Locale(identifier: "en_US").localizedString(forCurrencyCode: up), !n.trimmingCharacters(in: .whitespaces).isEmpty, n.lowercased() != up.lowercased() { return n }
        return up
    }

    static let common = ["USD", "EUR", "GBP", "INR", "VND", "THB", "SGD", "MYR", "IDR", "PHP", "JPY", "KRW", "CNY", "HKD", "AED", "AUD", "NZD", "CAD", "CHF", "ZAR", "BRL", "MXN", "TRY", "SAR"]

    /// The codes to choose from: every code in the saved rates, or a short common list while no rates have been downloaded yet.
    public static func codes(_ rates: [String: Double]) -> [String] {
        let base = rates.isEmpty ? common : rates.keys.filter { CurrencyLogic.isCode($0) }
        var seen = Set<String>(); return base.filter { seen.insert($0).inserted }.sorted()
    }

    /// Codes that match what was typed, best first: a code that starts with the text, then a name that starts with it (or a word in it), then any
    /// code or name that contains it. An empty search gives every code, with `prefer` ones (the current choices and home) first.
    public static func search(_ all: [String], _ query: String, prefer: [String] = []) -> [String] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        func uniq(_ a: [String]) -> [String] { var s = Set<String>(); return a.filter { s.insert($0).inserted } }
        if q.isEmpty { return uniq(prefer.filter { all.contains($0) }.reduce(into: [String]()) { if !$0.contains($1) { $0.append($1) } } + all) }
        func rank(_ c: String) -> Int {
            let code = c.lowercased(); let n = name(c).lowercased()
            if code == q { return 0 }
            if code.hasPrefix(q) { return 1 }
            if n.hasPrefix(q) { return 2 }
            if n.components(separatedBy: CharacterSet(charactersIn: " -")).contains(where: { $0.hasPrefix(q) }) { return 3 }
            if code.contains(q) || n.contains(q) { return 4 }
            return 99
        }
        return all.map { ($0, rank($0)) }.filter { $0.1 < 99 }.sorted { $0.1 != $1.1 ? $0.1 < $1.1 : $0.0 < $1.0 }.map { $0.0 }
    }

    public struct SaveResult: Equatable { public let list: [RateTrend.Pair]; public let message: String; public let saved: Bool }

    /// Saves `from` to `to`. Says plainly why when it cannot, instead of doing nothing. Never drops a saved pair on its own.
    public static func save(_ list: [RateTrend.Pair], from: String, to: String) -> SaveResult {
        let f = from.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(), t = to.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let p = RateTrend.Pair(f, t)
        if !CurrencyLogic.isCode(f) || !CurrencyLogic.isCode(t) { return SaveResult(list: list, message: "Choose both currencies first.", saved: false) }
        if f == t { return SaveResult(list: list, message: "Choose two different currencies.", saved: false) }
        if list.contains(p) { return SaveResult(list: list, message: "\(f) to \(t) is already saved.", saved: false) }
        if list.count >= RateTrend.maxFavourites { return SaveResult(list: list, message: "You can save up to \(RateTrend.maxFavourites) pairs. Remove one first.", saved: false) }
        return SaveResult(list: RateTrend.add(list, p), message: "Saved \(f) to \(t).", saved: true)
    }
}
