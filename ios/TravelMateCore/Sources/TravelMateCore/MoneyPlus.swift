import Foundation

// Swift port of logic/MoneyPlus.kt: the overview card, budgets and their alerts, cash and card wallets, fees, rate age, the keypad, tip maths,
// chart data, quick-add suggestions and the settle-up message. Every number is computed from the saved expenses and saved rates.

/// A budget for one heading, in the currency it was typed in. Stored as text lines `heading TAB currency TAB amount` (the same as Android, so backups interoperate).
public enum Budgets {
    public struct Budget: Equatable {
        public let name: String, currency: String, amount: Double
        public init(name: String, currency: String, amount: Double) { self.name = name; self.currency = currency; self.amount = amount }
    }
    public enum Level { case noBudget, ok, warn, over }

    private static func key(_ name: String) -> String { name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }

    /// The saved text as a list in saved order (Android keeps a LinkedHashMap).
    public static func decode(_ raw: String?) -> [Budget] {
        var out: [Budget] = []
        for line in (raw ?? "").components(separatedBy: "\n") {
            let p = line.components(separatedBy: "\t")
            if p.count != 3 { continue }
            guard let name = Ledgers.clean(p[0]), let amount = Double(p[2]), amount > 0, amount.isFinite, CurrencyLogic.isCode(p[1]) else { continue }
            let b = Budget(name: name, currency: p[1], amount: amount)
            if let i = out.firstIndex(where: { key($0.name) == key(name) }) { out[i] = b } else { out.append(b) }
        }
        return out
    }

    public static func encode(_ list: [Budget]) -> String {
        list.prefix(40).map { "\($0.name)\t\($0.currency)\t\(JFormat.fixed($0.amount, 2))" }.joined(separator: "\n")
    }

    public static func with(_ list: [Budget], name: String, currency: String, amount: Double?) -> [Budget] {
        guard let n = Ledgers.clean(name) else { return list }
        var m = list
        if amount == nil || amount! <= 0 || !amount!.isFinite || !CurrencyLogic.isCode(currency.uppercased()) { m.removeAll { key($0.name) == key(n) } }
        else {
            let b = Budget(name: n, currency: currency.uppercased(), amount: amount!)
            if let i = m.firstIndex(where: { key($0.name) == key(n) }) { m[i] = b } else { m.append(b) }
        }
        return m
    }

    public static func get(_ list: [Budget], _ name: String?) -> Budget? { name.flatMap { n in list.first { key($0.name) == key(n) } } }

    /// Keeps budgets in step with a rename (the budget moves) or delete (the budget goes).
    public static func renamed(_ list: [Budget], from: String, to: String) -> [Budget] {
        guard let b = get(list, from) else { return list }
        var m = list; m.removeAll { key($0.name) == key(from) }
        if let t = Ledgers.clean(to), !m.contains(where: { key($0.name) == key(t) }) { m.append(Budget(name: t, currency: b.currency, amount: b.amount)) }
        return m
    }

    public static func removed(_ list: [Budget], _ name: String) -> [Budget] { list.filter { key($0.name) != key(name) } }

    /// The budget in the home currency at the saved rates, or nil when no rate is known for its currency.
    public static func inHome(_ b: Budget, home: String, rates: [String: Double]) -> Double? {
        b.currency.lowercased() == home.lowercased() ? b.amount : CurrencyLogic.convert(b.amount, from: b.currency, to: home, rates: rates)
    }

    /// none with no budget, ok under 80%, warn from 80% up to the budget, over once the budget is reached or passed.
    public static func level(spent: Double, budget: Double) -> Level {
        if budget <= 0 { return .noBudget }
        if spent >= budget { return .over }
        if spent >= budget * 0.8 { return .warn }
        return .ok
    }

    public static func message(_ level: Level, spent: Double, budget: Double, home: String) -> String? {
        switch level {
        case .warn: return "You have used \(Int(spent / budget * 100))% of your budget. \(CurrencyLogic.format(budget - spent, code: home)) \(home) left."
        case .over: return spent > budget ? "Over budget by \(CurrencyLogic.format(spent - budget, code: home)) \(home)." : "You have used all of your budget."
        default: return nil
        }
    }
}

/// How old the saved exchange rates are, in plain words, with a stronger warning when they are old.
public enum RateAge {
    public enum Level { case noRates, fresh, old, stale }

    public static func level(_ ageDays: Int64?) -> Level {
        guard let a = ageDays else { return .noRates }
        return a >= 7 ? .stale : a >= 3 ? .old : .fresh
    }

    public static func text(_ ageDays: Int64?) -> String {
        guard let a = ageDays else { return "No rates saved yet" }
        if a <= 0 { return "Rates from today" }
        return a == 1 ? "Rates from yesterday" : "Rates from \(a) days ago"
    }

    /// True when opening the Currency page should quietly fetch rates: online, and the saved ones are missing or older than one day.
    public static func shouldAutoUpdate(fetchedAtMillis: Int64, nowMillis: Int64, online: Bool) -> Bool {
        online && (fetchedAtMillis <= 0 || nowMillis - fetchedAtMillis > 86_400_000)
    }

    /// The extra line shown when the rates are old, or nil when they are fresh.
    public static func warning(_ ageDays: Int64?) -> String? {
        switch level(ageDays) {
        case .noRates: return "Tap Update rates once while online. After that it works offline."
        case .old: return "These rates are \(ageDays!) days old. Update them when you are online."
        case .stale: return "These rates are \(ageDays!) days old and may be far off. Update them as soon as you are online, and check big prices again."
        case .fresh: return nil
        }
    }

    public static func dateLabel(_ millis: Int64, zone: TimeZone = .current) -> String {
        if millis <= 0 { return "no date" }
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = zone; f.calendar = Calendar(identifier: .gregorian); f.dateFormat = "d MMM yyyy"
        return f.string(from: Date(timeIntervalSince1970: Double(millis) / 1000))
    }
}

/// The money overview card: one heading (or all of them) in the home currency, at the saved rates.
public enum MoneyOverview {
    public struct Overview {
        public let heading: String?
        public let count: Int
        public let spent, today: Double
        public let byCategory: [(label: String, amount: Double)]
        public let cash, card, other: Double
        /// Of `spent`, the ATM and exchange fees.
        public let fees: Double
        /// Amounts with no known home-currency value, in their own currency (minor units). Never part of `spent`.
        public let unconverted: [(code: String, minor: Int64)]
        public let budget: Double?
        public let level: Budgets.Level
        public var used: Double { (budget ?? 0) <= 0 ? 0 : spent / budget! }
    }

    /// `today` is the epoch day (days since 1970-01-01) in `zone`.
    public static func build(_ all: [Expense], heading: String?, home: String, rates: [String: Double], budgetHome: Double?, today: Int64, zone: TimeZone = .current) -> Overview {
        var spent = 0.0, todayV = 0.0, cash = 0.0, card = 0.0, other = 0.0, fees = 0.0, count = 0
        var catOrder: [String] = [], cat: [String: Double] = [:]
        var looseOrder: [String] = [], loose: [String: Int64] = [:]
        for e in Ledgers.filter(all, ledger: heading) {
            if e.category == Insights.settlement { continue }
            count += 1
            guard let v = Insights.homeValue(e, home: home, rates: rates) else {
                let c = e.currency.uppercased(); if loose[c] == nil { looseOrder.append(c) }; loose[c, default: 0] += e.amountMinor; continue
            }
            spent += v
            if Zones.day(zone, Date(timeIntervalSince1970: Double(e.dateMillis) / 1000)) == today { todayV += v }
            switch e.payment { case "Cash": cash += v; case "Card": card += v; default: other += v }
            let c = Insights.categoryOf(e)
            if c == .fees { fees += v }
            if cat[c.rawValue] == nil { catOrder.append(c.rawValue) }
            cat[c.rawValue, default: 0] += v
        }
        let sorted = catOrder.enumerated().sorted { cat[$0.element]! != cat[$1.element]! ? cat[$0.element]! > cat[$1.element]! : $0.offset < $1.offset }.map { (label: $0.element, amount: cat[$0.element]!) }
        let b = budgetHome.flatMap { $0 > 0 ? $0 : nil }
        return Overview(heading: heading, count: count, spent: spent, today: todayV, byCategory: sorted, cash: cash, card: card, other: other, fees: fees,
                        unconverted: looseOrder.map { ($0, loose[$0]!) }, budget: b, level: b == nil ? .noBudget : Budgets.level(spent: spent, budget: b!))
    }

    /// One line of text: what the Trip dashboard's expense tile shows. The tile and the overview card use the same `build`.
    public static func tripLine(_ all: [Expense], ledger: String, home: String, rates: [String: Double]) -> String {
        let o = build(all, heading: ledger, home: home, rates: rates, budgetHome: nil, today: 0)
        if o.count == 0 { return "Nothing spent yet" }
        return "\(CurrencyLogic.format(o.spent, code: home)) \(home) spent" + (o.unconverted.isEmpty ? "" : " (plus other currencies)")
    }
}

/// ATM and exchange fees are saved as their own expense under the category Fees, so they add to the true trip cost.
public enum Fees {
    public static func expenseFor(_ main: Expense, feeMinor: Int64, home: String, rates: [String: Double], title: String? = nil) -> Expense {
        var e = main
        let payer = main.paidBy.trimmingCharacters(in: .whitespacesAndNewlines)
        e.id = 0
        e.title = String((title ?? "Fee: \(main.title)").prefix(60))
        e.amountMinor = feeMinor; e.category = Cat.fees.rawValue
        e.participants = payer.isEmpty ? "Me" : payer
        e.homeMinor = Insights.freeze(amountMinor: feeMinor, currency: main.currency, home: home, rates: rates); e.homeCurrency = home
        return e
    }
}

/// The on-screen number pad. Keys are "0".."9", "." and "<" (delete one). Returns the new text.
public enum Keypad {
    public static func press(_ current: String, _ key: String, maxDecimals: Int = 2, maxDigits: Int = 12) -> String {
        switch key {
        case "<": return String(current.dropLast())
        case ".":
            if current.contains(".") || maxDecimals == 0 { return current }
            return current.isEmpty ? "0." : current + "."
        default:
            guard key.count == 1, key.first!.isASCII, key.first!.isNumber else { return current }
            if current == "0" { return key }
            if current.filter({ $0.isNumber }).count >= maxDigits { return current }
            if let dot = current.firstIndex(of: "."), current[current.index(after: dot)...].count >= maxDecimals { return current }
            return current + key
        }
    }
}

/// Tip maths. `percent` is a plain number (10 means 10%). Amounts are rounded to cents.
public enum TipMath {
    public struct Result: Equatable { public let tip, total, perPerson, tipPerPerson: Double }

    private static func cents(_ v: Double) -> Double { Double(JFormat.round(v * 100.0)) / 100.0 }

    public static func compute(bill: Double, percent: Double, people: Int, roundUpTotal: Bool = false) -> Result? {
        if bill <= 0 || !bill.isFinite || percent < 0 || percent > 100 || people < 1 || people > 50 { return nil }
        var tip = cents(bill * percent / 100.0)
        var total = cents(bill + tip)
        if roundUpTotal { let up = (total - 1e-9).rounded(.up); tip = cents(tip + (up - total)); total = up }
        return Result(tip: tip, total: total, perPerson: cents(total / Double(people)), tipPerPerson: cents(tip / Double(people)))
    }
}

/// What the price in the typed or camera-read text comes to at home, for the price-check helper.
public enum PriceCheck {
    public struct Result: Equatable { public let amount, inHome, rateOne: Double }

    public static func check(_ amount: Double?, from: String, home: String, rates: [String: Double]) -> Result? {
        guard let a = amount, a > 0, let one = CurrencyLogic.convert(1.0, from: from, to: home, rates: rates) else { return nil }
        return Result(amount: a, inHome: a * one, rateOne: one)
    }

    /// The price read from the camera text: the first plausible amount (see `Prices.extract`).
    public static func fromText(_ text: String) -> Double? { Prices.extract(text, max: 1).first }
}

/// The numbers behind the charts.
public enum ChartData {
    /// Every day of the last `days` days ending `today` (an epoch day, oldest first), zero where nothing was spent. Settlements are not spending.
    public static func perDay(_ expenses: [Expense], home: String, rates: [String: Double], days: Int, today: Int64, zone: TimeZone = .current) -> [(day: Int64, amount: Double)] {
        var m: [Int64: Double] = [:]
        for e in expenses {
            if e.category == Insights.settlement { continue }
            guard let v = Insights.homeValue(e, home: home, rates: rates) else { continue }
            m[Zones.day(zone, Date(timeIntervalSince1970: Double(e.dateMillis) / 1000)), default: 0] += v
        }
        return stride(from: days - 1, through: 0, by: -1).map { let d = today - Int64($0); return (d, m[d] ?? 0) }
    }

    public struct Share: Equatable { public let label: String, amount: Double, percent: Int }

    /// Whole-number percentages that add up to 100 (largest remainder), so the labels never say 99% or 101%.
    public static func shares(_ items: [(String, Double)]) -> [Share] {
        let total = items.reduce(0) { $0 + $1.1 }
        if total <= 0 { return items.map { Share(label: $0.0, amount: $0.1, percent: 0) } }
        let raw = items.map { $0.1 / total * 100.0 }
        var floors = raw.map { Int($0) }
        var left = 100 - floors.reduce(0, +)
        let order = raw.indices.sorted { let a = raw[$0] - Double(floors[$0]), b = raw[$1] - Double(floors[$1]); return a != b ? a > b : $0 < $1 }
        for i in order where left > 0 { floors[i] += 1; left -= 1 }
        return items.enumerated().map { Share(label: $0.element.0, amount: $0.element.1, percent: floors[$0.offset]) }
    }

    public static func byCategory(_ expenses: [Expense], home: String, rates: [String: Double]) -> [Share] {
        var order: [String] = [], m: [String: Double] = [:]
        for e in expenses {
            if e.category == Insights.settlement { continue }
            guard let v = Insights.homeValue(e, home: home, rates: rates) else { continue }
            let c = Insights.categoryOf(e).rawValue
            if m[c] == nil { order.append(c) }
            m[c, default: 0] += v
        }
        return shares(order.enumerated().sorted { m[$0.element]! != m[$1.element]! ? m[$0.element]! > m[$1.element]! : $0.offset < $1.offset }.map { ($0.element, m[$0.element]!) })
    }

    /// What each person's share of the spending comes to, in the home currency (people split equally; settlements are not spending), biggest first.
    public static func perPerson(_ expenses: [Expense], home: String, rates: [String: Double]) -> [(name: String, amount: Double)] {
        var order: [String] = [], m: [String: Double] = [:]
        for e in expenses {
            if e.category == Insights.settlement { continue }
            guard let v = Insights.homeValue(e, home: home, rates: rates) else { continue }
            var seen = Set<String>(); var people = Splitter.names(e.participants).filter { seen.insert($0).inserted }
            if people.isEmpty { let p = e.paidBy.trimmingCharacters(in: .whitespacesAndNewlines); people = [p.isEmpty ? "Me" : p] }
            for p in people { if m[p] == nil { order.append(p) }; m[p, default: 0] += v / Double(people.count) }
        }
        return order.enumerated().sorted { m[$0.element]! != m[$1.element]! ? m[$0.element]! > m[$1.element]! : $0.offset < $1.offset }.map { ($0.element, m[$0.element]!) }
    }

    /// A round number at or above `v` for the top of an axis: 1, 2, 5 times a power of ten.
    public static func niceMax(_ v: Double) -> Double {
        if v <= 0 || !v.isFinite { return 1.0 }
        let p = pow(10.0, floor(log10(v)))
        return [1.0, 2.0, 5.0, 10.0].map { $0 * p }.first { $0 >= v - 1e-9 } ?? p * 10
    }
}

/// Recent "what for" texts for one-tap quick add.
public enum QuickAdd {
    public struct Suggestion: Equatable { public let title: String, category: String, payment: String }

    /// The most recent distinct titles (ignoring case), newest first, never settlements or fees.
    public static func recent(_ expenses: [Expense], max: Int = 6) -> [Suggestion] {
        var seen = Set<String>(); var out: [Suggestion] = []
        let sorted = expenses.enumerated().sorted { $0.element.dateMillis != $1.element.dateMillis ? $0.element.dateMillis > $1.element.dateMillis : $0.offset < $1.offset }.map { $0.element }
        for e in sorted {
            if e.category == Insights.settlement || e.category == Cat.fees.rawValue { continue }
            let t = e.title.trimmingCharacters(in: .whitespacesAndNewlines)
            if t.isEmpty || !seen.insert(t.lowercased()).inserted { continue }
            out.append(Suggestion(title: t, category: Insights.categoryOf(e).rawValue, payment: e.payment))
            if out.count >= max { break }
        }
        return out
    }

    /// Past titles starting with (or containing) what is typed, best matches first.
    public static func matching(_ expenses: [Expense], typed: String, max: Int = 4) -> [Suggestion] {
        let q = typed.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.count < 2 { return [] }
        let all = recent(expenses, max: 200)
        let starts = all.filter { $0.title.lowercased().hasPrefix(q) }
        let contains = all.filter { !$0.title.lowercased().hasPrefix(q) && $0.title.lowercased().contains(q) }
        return Array((starts + contains).filter { $0.title.lowercased() != typed.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }.prefix(max))
    }
}

/// The shareable "who owes whom" message.
public enum SettleMessage {
    public struct Line: Equatable {
        public let from, to: String; public let amountMinor: Int64; public let currency: String
        public init(from: String, to: String, amountMinor: Int64, currency: String) { self.from = from; self.to = to; self.amountMinor = amountMinor; self.currency = currency }
    }

    public static func lines(_ transfers: [Transfer]) -> [Line] { transfers.map { Line(from: $0.from, to: $0.to, amountMinor: $0.amountMinor, currency: $0.currency) } }

    public static func build(heading: String, lines: [Line]) -> String {
        if lines.isEmpty { return "Settling up, \(heading): everyone is even. Nothing to pay." }
        var s = "Settling up, \(heading) \(SettleText.messageSuffix)\n"
        for l in lines { s += "- \(l.from) pays \(l.to) \(Splitter.format(l.amountMinor)) \(l.currency)\n" }
        return s + "Sent from Travel Buddy."
    }

    /// A friendly note for one person who owes money.
    public static func reminder(heading: String, line: Line) -> String {
        "Hi \(line.from), a friendly reminder from our trip \"\(heading)\": please pay \(line.to) \(Splitter.format(line.amountMinor)) \(line.currency). Thanks!"
    }
}
