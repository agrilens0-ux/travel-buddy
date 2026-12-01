import Foundation

// Swift port of the personal money tools (Splitter, CurrencyLogic, Insights.categorize, ExpenseReport).
// Proven by docs/ios/money-vectors.json, which the Android code generates.

/// A personal expense. Money is whole minor units (cents).
public struct Expense: Codable, Equatable, Identifiable {
    public var id: Int64
    public var title: String
    public var amountMinor: Int64
    public var currency: String
    public var category: String
    public var paidBy: String
    /// comma separated names that share this cost
    public var participants: String
    public var dateMillis: Int64
    public var business: Bool
    /// "", "Cash" or "Card"
    public var payment: String
    /// The amount in the home currency at the rate of the day it was entered; nil = not known.
    public var homeMinor: Int64?
    public var homeCurrency: String
    /// The heading ("ledger") the expense is filed under. Empty = the default heading, Personal (see `Ledgers`).
    public var ledger: String

    public init(id: Int64 = 0, title: String, amountMinor: Int64, currency: String, category: String = "", paidBy: String = "", participants: String = "", dateMillis: Int64, business: Bool = false, payment: String = "", homeMinor: Int64? = nil, homeCurrency: String = "", ledger: String = "") {
        self.id = id; self.title = title; self.amountMinor = amountMinor; self.currency = currency; self.category = category; self.paidBy = paidBy; self.participants = participants
        self.dateMillis = dateMillis; self.business = business; self.payment = payment; self.homeMinor = homeMinor; self.homeCurrency = homeCurrency; self.ledger = ledger
    }

    enum CodingKeys: String, CodingKey { case id, title, amountMinor, currency, category, paidBy, participants, dateMillis, business, payment, homeMinor, homeCurrency, ledger }

    /// Reads files saved before headings existed: a missing heading becomes "Business" for a business expense and empty (Personal) otherwise, exactly like the Android database migration.
    public init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = try c.decode(Int64.self, forKey: .id); title = try c.decode(String.self, forKey: .title); amountMinor = try c.decode(Int64.self, forKey: .amountMinor)
        currency = try c.decode(String.self, forKey: .currency); category = try c.decode(String.self, forKey: .category); paidBy = try c.decode(String.self, forKey: .paidBy)
        participants = try c.decode(String.self, forKey: .participants); dateMillis = try c.decode(Int64.self, forKey: .dateMillis); business = try c.decodeIfPresent(Bool.self, forKey: .business) ?? false
        payment = try c.decodeIfPresent(String.self, forKey: .payment) ?? ""; homeMinor = try c.decodeIfPresent(Int64.self, forKey: .homeMinor); homeCurrency = try c.decodeIfPresent(String.self, forKey: .homeCurrency) ?? ""
        ledger = try c.decodeIfPresent(String.self, forKey: .ledger) ?? (business ? "Business" : "")
    }
}

public struct Transfer: Equatable { public let from, to: String; public let amountMinor: Int64; public let currency: String }

public enum Splitter {
    public static func names(_ csv: String) -> [String] {
        csv.split(separator: ",", omittingEmptySubsequences: false).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
    }

    /// Net balance per person for one currency, in the order people were first seen. Positive = is owed money. Leftover cents go to the first people in the list.
    public static func balances(_ expenses: [Expense], currency: String) -> [(name: String, minor: Int64)] {
        var order: [String] = []; var net: [String: Int64] = [:]
        var canon: [String: String] = [:]
        func who(_ n: String) -> String { let t = n.trimmingCharacters(in: .whitespacesAndNewlines); if let c = canon[t.lowercased()] { return c }; canon[t.lowercased()] = t; return t }
        func add(_ k: String, _ v: Int64) { if net[k] == nil { order.append(k); net[k] = v } else { net[k]! += v } }
        for e in expenses where e.currency == currency {
            var seen = Set<String>(); var people: [String] = []
            for p in names(e.participants).map(who) where seen.insert(p).inserted { people.append(p) }
            if people.isEmpty { continue }
            let n = Int64(people.count); let base = e.amountMinor / n; let extra = Int(e.amountMinor % n)
            add(who(e.paidBy), e.amountMinor)
            for (i, p) in people.enumerated() { add(p, -(base + (i < extra ? 1 : 0))) }
        }
        return order.map { ($0, net[$0]!) }
    }

    /// Fewest-payments settlement: biggest debtor pays biggest creditor until all are even.
    public static func settle(_ expenses: [Expense]) -> [Transfer] {
        var out: [Transfer] = []
        var currencies: [String] = []; for e in expenses where !currencies.contains(e.currency) { currencies.append(e.currency) }
        for cur in currencies {
            let b = balances(expenses, currency: cur)
            var debtors = b.filter { $0.minor < 0 }.map { ($0.name, -$0.minor) }
            var creditors = b.filter { $0.minor > 0 }.map { ($0.name, $0.minor) }
            debtors = stableDescending(debtors); creditors = stableDescending(creditors)
            var d = 0, c = 0
            while d < debtors.count && c < creditors.count {
                let pay = min(debtors[d].1, creditors[c].1)
                out.append(Transfer(from: debtors[d].0, to: creditors[c].0, amountMinor: pay, currency: cur))
                debtors[d].1 -= pay; creditors[c].1 -= pay
                if debtors[d].1 == 0 { d += 1 }
                if creditors[c].1 == 0 { c += 1 }
            }
        }
        return out
    }

    static func stableDescending(_ a: [(String, Int64)]) -> [(String, Int64)] {
        a.enumerated().sorted { $0.element.1 != $1.element.1 ? $0.element.1 > $1.element.1 : $0.offset < $1.offset }.map { $0.element }
    }

    public static func format(_ minor: Int64) -> String { String(format: "%lld.%02lld", minor / 100, minor % 100) }

    /// Parses "12.5", "12,50", "1200" into minor units. Nil if not a valid positive amount.
    public static func parseMinor(_ text: String) -> Int64? {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: ",", with: ".")
        guard t.range(of: "^[0-9]{1,12}(\\.[0-9]{1,2})?$", options: .regularExpression) != nil else { return nil }
        let parts = t.components(separatedBy: ".")
        let frac = String((((parts.count > 1 ? parts[1] : "") + "00").prefix(2)))
        let v = Int64(parts[0])! * 100 + Int64(frac)!
        return v > 0 ? v : nil
    }
}

public enum CurrencyLogic {
    /// Rates are "units of this currency per 1 US dollar".
    public static func convert(_ amount: Double, from: String, to: String, rates: [String: Double]) -> Double? {
        guard let f = rates[from.uppercased()], let t = rates[to.uppercased()], f > 0, t > 0 else { return nil }
        return amount / f * t
    }

    public static func isCode(_ s: String) -> Bool { s.count == 3 && s.allSatisfy { $0 >= "A" && $0 <= "Z" } }

    /// 1234567.891 -> "1,234,567.89". Whole currencies like VND/JPY show no decimals from 100 up.
    public static func format(_ value: Double, code: String = "") -> String {
        let whole: Set<String> = ["VND", "JPY", "KRW", "IDR", "CLP", "UGX"]
        let noDecimals = whole.contains(code.uppercased()) && abs(value) >= 100
        let f = NumberFormatter()
        f.locale = Locale(identifier: "en_US_POSIX"); f.numberStyle = .decimal; f.usesGroupingSeparator = true; f.groupingSeparator = ","; f.groupingSize = 3
        f.decimalSeparator = "."; f.roundingMode = .halfUp
        f.minimumFractionDigits = noDecimals ? 0 : 2; f.maximumFractionDigits = noDecimals ? 0 : 2
        return f.string(from: NSNumber(value: value)) ?? String(value)
    }

    static let byCountry: [String: String] = [
        "in": "INR", "vn": "VND", "th": "THB", "id": "IDR", "my": "MYR", "sg": "SGD", "ph": "PHP",
        "jp": "JPY", "kr": "KRW", "cn": "CNY", "tw": "TWD", "hk": "HKD",
        "fr": "EUR", "de": "EUR", "es": "EUR", "it": "EUR", "nl": "EUR", "be": "EUR", "at": "EUR",
        "pt": "EUR", "ie": "EUR", "fi": "EUR", "gr": "EUR",
        "gb": "GBP", "ch": "CHF", "se": "SEK", "dk": "DKK", "no": "NOK", "pl": "PLN", "cz": "CZK",
        "hu": "HUF", "ro": "RON", "tr": "TRY", "ru": "RUB", "ua": "UAH",
        "ae": "AED", "sa": "SAR", "qa": "QAR", "kw": "KWD", "il": "ILS", "eg": "EGP", "ma": "MAD", "jo": "JOD",
        "us": "USD", "ca": "CAD", "mx": "MXN", "br": "BRL", "ar": "ARS", "cl": "CLP", "co": "COP", "pe": "PEN",
        "au": "AUD", "nz": "NZD", "za": "ZAR", "ke": "KES", "ng": "NGN", "tz": "TZS",
        "pk": "PKR", "bd": "BDT", "lk": "LKR",
    ]
    public static func currencyOf(_ country: String?) -> String? { byCountry[(country ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()] }
}

public enum Cat: String, CaseIterable {
    case food = "Food", transport = "Transport", stay = "Stay", shopping = "Shopping", fun = "Activities", other = "Other"
    /// ATM and exchange fees, so the true cost of the trip shows. Never guessed from a title (see `Insights.categorize`).
    case fees = "Fees"
    public static func fromLabel(_ s: String) -> Cat? { allCases.first { $0.rawValue.lowercased() == s.lowercased() } }
}

public enum Insights {
    public static let settlement = "Settlement"

    static let keywords: [(Cat, [String])] = [
        (.food, ["lunch", "dinner", "breakfast", "brunch", "coffee", "cafe", "café", "restaurant", "food", "pho", "meal", "snack",
                 "drink", "drinks", "beer", "bar", "tea", "street food", "bakery", "groceries", "supermarket", "pizza", "noodle", "rice", "bun cha"]),
        (.transport, ["taxi", "grab", "uber", "bus", "train", "metro", "subway", "flight", "airfare", "fuel", "petrol", "gas", "parking",
                      "toll", "ferry", "rickshaw", "tuk", "scooter", "bike", "car rental", "transfer", "airport"]),
        (.stay, ["hotel", "hostel", "airbnb", "rent", "room", "guesthouse", "resort", "lodging", "stay", "villa"]),
        (.shopping, ["shop", "shopping", "souvenir", "gift", "market", "clothes", "shirt", "mall", "bag", "sim", "charger"]),
        (.fun, ["museum", "tour", "ticket", "show", "entry", "temple", "park", "cruise", "spa", "massage", "concert", "movie", "excursion"]),
    ]

    /// Guesses a category from what the expense was for. Whole words only, so "cart" never counts as "car".
    public static func categorize(_ title: String) -> Cat {
        let lower = title.lowercased()
        var raw: [String] = []; var cur = ""
        for ch in lower { if ch.isLetter { cur.append(ch) } else if !cur.isEmpty { raw.append(cur); cur = "" } }
        if !cur.isEmpty { raw.append(cur) }
        func drop(_ s: String, _ suf: String) -> String { s.hasSuffix(suf) ? String(s.dropLast(suf.count)) : s }
        let words = Set(raw + raw.map { drop($0, "es") } + raw.map { drop($0, "s") })
        let text = " " + lower + " "
        for (cat, list) in keywords {
            if list.contains(where: { $0.contains(" ") ? text.contains(" \($0) ") : words.contains($0) }) { return cat }
        }
        return .other
    }

    public static func categoryOf(_ e: Expense) -> Cat { Cat.fromLabel(e.category) ?? categorize(e.title) }
}

public enum ExpenseReport {
    public struct Line { public let expense: Expense; public let homeMinor: Int64? }
    public struct Report {
        public let lines: [Line]; public let homeCurrency: String; public let totalHomeMinor: Int64
        public let byCategory: [(label: String, minor: Int64)]
        /// Expenses with no known home-currency amount, summed by their own currency (never added to the total).
        public let notConverted: [String: Int64]
        /// The heading the report is for, or nil when it covers every heading.
        public let ledger: String?
        /// Of `totalHomeMinor`, the part marked as business; the rest is personal.
        public let businessHomeMinor: Int64
    }

    public enum Period: CaseIterable {
        case week, month, thisMonth, all
        public var label: String { switch self { case .week: return "Last 7 days"; case .month: return "Last 30 days"; case .thisMonth: return "This month"; case .all: return "Everything" } }
    }

    /// The first moment of a period, in milliseconds (Int64.min for everything).
    public static func start(_ period: Period, now: Int64, zone: TimeZone = .current) -> Int64 {
        switch period {
        case .week: return now - 7 * 86_400_000
        case .month: return now - 30 * 86_400_000
        case .thisMonth:
            var cal = Calendar(identifier: .gregorian); cal.timeZone = zone
            let d = Date(timeIntervalSince1970: Double(now) / 1000)
            let first = cal.date(from: cal.dateComponents([.year, .month], from: d)) ?? d
            return Int64((first.timeIntervalSince1970 * 1000).rounded())
        case .all: return Int64.min
        }
    }

    static func homeAmount(_ e: Expense, _ home: String) -> Int64? {
        if let h = e.homeMinor, e.homeCurrency.lowercased() == home.lowercased() { return h }
        if e.currency.lowercased() == home.lowercased() { return e.amountMinor }
        return nil
    }

    public static func build(_ expenses: [Expense], from: Int64, to: Int64, businessOnly: Bool, home: String, ledger: String? = nil) -> Report {
        let wanted = ledger?.lowercased()
        func inRange(_ e: Expense) -> Bool { e.category != Insights.settlement && e.dateMillis >= from && e.dateMillis <= to }
        func inLedger(_ e: Expense) -> Bool { wanted == nil || Ledgers.of(e).lowercased() == wanted! }
        let chosen = expenses.enumerated().filter { inRange($0.element) && (!businessOnly || $0.element.business) && inLedger($0.element) }
            .sorted { $0.element.dateMillis != $1.element.dateMillis ? $0.element.dateMillis < $1.element.dateMillis : $0.offset < $1.offset }.map { $0.element }
        let lines = chosen.map { Line(expense: $0, homeMinor: homeAmount($0, home)) }
        var catOrder: [String] = []; var byCat: [String: Int64] = [:]; var loose: [String: Int64] = [:]; var total: Int64 = 0; var biz: Int64 = 0
        for l in lines {
            if let h = l.homeMinor {
                total += h; if l.expense.business { biz += h }; let c = Insights.categoryOf(l.expense).rawValue
                if byCat[c] == nil { catOrder.append(c) }; byCat[c, default: 0] += h
            } else { loose[l.expense.currency.uppercased(), default: 0] += l.expense.amountMinor }
        }
        let sortedCats = catOrder.enumerated().sorted { byCat[$0.element]! != byCat[$1.element]! ? byCat[$0.element]! > byCat[$1.element]! : $0.offset < $1.offset }.map { ($0.element, byCat[$0.element]!) }
        return Report(lines: lines, homeCurrency: home.uppercased(), totalHomeMinor: total, byCategory: sortedCats, notConverted: loose, ledger: ledger, businessHomeMinor: biz)
    }

    static func cell(_ s: String) -> String {
        let safe = (s.first.map { "=+-@".contains($0) } ?? false) ? "'" + s : s
        if safe.contains(where: { $0 == "," || $0 == "\"" || $0 == "\n" || $0 == "\r" }) { return "\"" + safe.replacingOccurrences(of: "\"", with: "\"\"") + "\"" }
        return safe
    }

    static func day(_ e: Expense, _ tz: TimeZone) -> String {
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = tz; f.dateFormat = "yyyy-MM-dd"
        return f.string(from: Date(timeIntervalSince1970: Double(e.dateMillis) / 1000))
    }

    /// `withHeading` adds a "heading" column at the end; the default file keeps its original columns.
    public static func csv(_ r: Report, timeZone: TimeZone = .current, withHeading: Bool = false) -> String {
        var s = "date,description,category,business,paid with,amount,currency,amount in \(r.homeCurrency)" + (withHeading ? ",heading" : "") + "\r\n"
        for l in r.lines {
            let e = l.expense
            var row = [day(e, timeZone), e.title, Insights.categoryOf(e).rawValue, e.business ? "yes" : "no", e.payment, Splitter.format(e.amountMinor), e.currency.uppercased(), l.homeMinor.map { Splitter.format($0) } ?? ""]
            if withHeading { row.append(Ledgers.of(e)) }
            s += row.map(cell).joined(separator: ",") + "\r\n"
        }
        var total = ["TOTAL", "", "", "", "", "", "", Splitter.format(r.totalHomeMinor)]
        if withHeading { total.append("") }
        s += total.map(cell).joined(separator: ",") + "\r\n"
        return s
    }

    /// The pages of the printable report (same words as Android).
    public static func sections(_ r: Report, periodText: String, businessOnly: Bool, timeZone: TimeZone = .current) -> [TripSheet.Section] {
        func money(_ m: Int64) -> String { Splitter.format(m) }
        var summary: [String] = []
        summary.append("Heading: \(r.ledger ?? "All headings")")
        summary.append("Period: \(periodText)" + (businessOnly ? " (business expenses only)" : ""))
        summary.append("\(r.lines.count) expense\(r.lines.count == 1 ? "" : "s")")
        summary.append("Total: \(money(r.totalHomeMinor)) \(r.homeCurrency)")
        if !businessOnly {
            summary.append("  Business: \(money(r.businessHomeMinor)) \(r.homeCurrency)")
            summary.append("  Personal: \(money(r.totalHomeMinor - r.businessHomeMinor)) \(r.homeCurrency)")
        }
        summary.append("By category:")
        for c in r.byCategory { summary.append("  \(c.label): \(money(c.minor)) \(r.homeCurrency)") }
        if !r.notConverted.isEmpty {
            // Android keeps these in the order they appear in the date-sorted lines; rebuild that order
            var order: [String] = []
            for l in r.lines where l.homeMinor == nil { let c = l.expense.currency.uppercased(); if !order.contains(c) { order.append(c) } }
            summary.append("Not included in the total (no \(r.homeCurrency) amount known): " + order.map { "\(money(r.notConverted[$0]!)) \($0)" }.joined(separator: ", "))
        }
        var out = [TripSheet.Section(title: "Summary", lines: summary)]
        out.append(TripSheet.Section(title: "Expenses", lines: r.lines.isEmpty ? ["Nothing in this period."] : r.lines.map { l in
            let e = l.expense
            var t = "\(day(e, timeZone))  \(e.title)  [\(Insights.categoryOf(e).rawValue)\(e.payment.isEmpty ? "" : ", \(e.payment)")]  \(money(e.amountMinor)) \(e.currency.uppercased())"
            if let h = l.homeMinor, e.currency.lowercased() != r.homeCurrency.lowercased() { t += " = \(money(h)) \(r.homeCurrency)" }
            return t
        }))
        out.append(TripSheet.Section(title: "Note", lines: ["Amounts in \(r.homeCurrency) use the exchange rate of the day each expense was entered.", "Receipt photos are not included in this report (any photo you kept stays private on the phone). Keep the paper or original receipts for your records."]))
        return out
    }
}
