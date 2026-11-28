import XCTest
@testable import TravelMateCore

/// The Kotlin LedgersAndPairsTest cases, ported with the same expected values.
final class LedgersAndPairsTests: XCTestCase {
    private let utc = TimeZone(identifier: "UTC")!
    private let t0: Int64 = 1_700_000_000_000
    private func ex(_ title: String, _ minor: Int64, _ ledger: String = "", business: Bool = false, cur: String = "USD", payment: String = "", cat: String = "", at: Int64? = nil) -> Expense {
        Expense(title: title, amountMinor: minor, currency: cur, category: cat, paidBy: "Me", participants: "Me", dateMillis: at ?? t0, business: business, payment: payment, ledger: ledger)
    }

    // MARK: headings
    func testEmptyHeadingMeansPersonalAndNamesAreKeptTidy() {
        XCTAssertEqual(Ledgers.of(ex("a", 1)), "Personal")
        XCTAssertEqual(Ledgers.of(ex("a", 1, "Goa trip")), "Goa trip")
        XCTAssertEqual(Ledgers.clean("  Group:   Goa\n trip  "), "Group: Goa trip")
        XCTAssertNil(Ledgers.clean("   "))
        XCTAssertEqual(Ledgers.clean(String(repeating: "x", count: 100))!.count, Ledgers.maxLen)
        XCTAssertEqual(Ledgers.stored("personal"), "")
        XCTAssertEqual(Ledgers.stored("Business"), "Business")
    }

    func testHeadingListHasPersonalFirstIsCaseInsensitiveAndKeepsEmptyOnes() {
        let list = [ex("a", 1, "Business"), ex("b", 1, "business"), ex("c", 1), ex("d", 1, "Goa trip")]
        XCTAssertEqual(Ledgers.names(list), ["Personal", "Business", "Goa trip"])
        XCTAssertEqual(Ledgers.names(list, extra: ["goa TRIP", "Spain"]), ["Personal", "Business", "Goa trip", "Spain"])
        XCTAssertEqual(Ledgers.canonical("goa TRIP", known: Ledgers.names(list)), "Goa trip")
        XCTAssertEqual(Ledgers.canonical(" New   one ", known: Ledgers.names(list)), "New one")
    }

    func testEachHeadingHasItsOwnTotalAndTheyAddUp() {
        let rates = ["USD": 1.0]
        let list = [ex("lunch", 1_000), ex("dinner", 2_000, "Goa trip"), ex("hotel", 5_000, "Goa trip"), ex("flight", 40_000, "Business", business: true),
                    ex("Raj paid me back", 2_000, "Goa trip", cat: Insights.settlement)]
        let t = Dictionary(uniqueKeysWithValues: Ledgers.totals(list, home: "USD", rates: rates).map { ($0.name, $0.total) })
        XCTAssertEqual(t["Personal"]!, 10.0, accuracy: 0.001); XCTAssertEqual(t["Goa trip"]!, 70.0, accuracy: 0.001); XCTAssertEqual(t["Business"]!, 400.0, accuracy: 0.001)
        XCTAssertEqual(Ledgers.filter(list, ledger: "Goa trip").filter { $0.category != Insights.settlement }.count, 2)
        XCTAssertEqual(Ledgers.filter(list, ledger: nil).count, list.count)
        XCTAssertEqual(Insights.summarize(list, home: "USD", rates: rates, today: 19_700, zone: utc).total, t.values.reduce(0, +), accuracy: 0.001)
    }

    func testSummaryCutsTheSameMoneyFourWaysAndTheCutsAddUp() {
        let rates = ["USD": 1.0, "VND": 25_000.0]
        let day: Int64 = 86_400_000
        let list = [ex("lunch", 1_000, payment: "Cash"), ex("taxi", 500, "Goa trip", payment: "Card", at: t0 + day), ex("hotel", 2_500_000, "Business", business: true, cur: "VND", at: t0 + day), ex("mystery", 700, cur: "XYZ")]
        let s = ExpenseSummary.build(list, home: "USD", rates: rates, zone: utc)
        XCTAssertEqual(s.count, 4)
        XCTAssertEqual(s.total, 10.0 + 5.0 + 1.0, accuracy: 0.001)
        for sum in [s.byCategory.map { $0.amount }, s.byDay.map { $0.amount }, s.byPayment.map { $0.amount }, s.byLedger.map { $0.amount }] { XCTAssertEqual(sum.reduce(0, +), s.total, accuracy: 0.001) }
        XCTAssertEqual(s.notConverted, ["XYZ": 700])
        XCTAssertEqual(s.total, s.business + s.personal, accuracy: 0.001)
        XCTAssertEqual(s.byDay.count, 2); XCTAssertTrue(s.byPayment.contains { $0.name == "Not said" })
    }

    func testReportCanBeForOneHeadingAndShowsBusinessAndPersonalSplit() {
        let list = [ex("lunch", 1_000), ex("dinner", 2_000, "Goa trip"), ex("flight", 40_000, "Business", business: true), ex("hotel", 9_000, "Goa trip", business: true)]
        let all = ExpenseReport.build(list, from: .min, to: .max, businessOnly: false, home: "USD")
        XCTAssertEqual(all.lines.count, 4); XCTAssertEqual(all.businessHomeMinor, 49_000); XCTAssertNil(all.ledger)
        let goa = ExpenseReport.build(list, from: .min, to: .max, businessOnly: false, home: "USD", ledger: "goa TRIP")
        XCTAssertEqual(goa.lines.count, 2); XCTAssertEqual(goa.totalHomeMinor, 11_000); XCTAssertEqual(goa.businessHomeMinor, 9_000)
        let text = ExpenseReport.sections(goa, periodText: "Everything", businessOnly: false, timeZone: utc)[0].lines.joined(separator: "\n")
        XCTAssertTrue(text.contains("Heading: goa TRIP")); XCTAssertTrue(text.contains("Business: 90.00 USD")); XCTAssertTrue(text.contains("Personal: 20.00 USD"))
        XCTAssertEqual(ExpenseReport.csv(goa, timeZone: utc).components(separatedBy: "\r\n")[0], "date,description,category,business,paid with,amount,currency,amount in USD")
        let withH = ExpenseReport.csv(goa, timeZone: utc, withHeading: true).trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: "\r\n")
        XCTAssertTrue(withH[0].hasSuffix(",heading")); XCTAssertTrue(withH[1].hasSuffix(",Goa trip")); XCTAssertTrue(withH.last!.hasPrefix("TOTAL"))
        XCTAssertEqual(withH[0].filter { $0 == "," }.count, withH.last!.filter { $0 == "," }.count)
    }

    func testSavedHeadingNamesRoundTripThroughTheSettingsText() {
        let raw = Ledgers.encodeNames(["Goa trip", "goa TRIP", "  Spain  ", ""])
        XCTAssertEqual(Ledgers.decodeNames(raw), ["Goa trip", "Spain"])
        XCTAssertEqual(Ledgers.decodeNames(nil), [])
    }

    func testAnOldSavedExpenseWithoutHeadingGetsOneFromTheBusinessFlag() throws {
        let old = #"{"id":1,"title":"Flight","amountMinor":100,"currency":"USD","category":"","paidBy":"Me","participants":"Me","dateMillis":5,"business":true,"payment":"","homeCurrency":""}"#
        XCTAssertEqual(try JSONDecoder().decode(Expense.self, from: Data(old.utf8)).ledger, "Business")
        let plain = old.replacingOccurrences(of: "\"business\":true", with: "\"business\":false")
        XCTAssertEqual(try JSONDecoder().decode(Expense.self, from: Data(plain.utf8)).ledger, "")
    }

    // MARK: currency pairs
    func testSavingAPairWorksAndSaysWhyWhenItCannot() {
        var list: [RateTrend.Pair] = []
        let r = CurrencyPairs.save(list, from: "USD", to: "VND"); XCTAssertTrue(r.saved); list = r.list; XCTAssertEqual(r.message, "Saved USD to VND.")
        XCTAssertEqual(list, [RateTrend.Pair("USD", "VND")])
        XCTAssertEqual(CurrencyPairs.save(list, from: "usd", to: "vnd").message, "USD to VND is already saved.")
        XCTAssertFalse(CurrencyPairs.save(list, from: "USD", to: "USD").saved)
        XCTAssertFalse(CurrencyPairs.save(list, from: "US", to: "VND").saved)
        XCTAssertFalse(CurrencyPairs.save(list, from: "", to: "").saved)
        XCTAssertEqual(list, RateTrend.parseFavourites(RateTrend.encodeFavourites(list)))
    }

    func testAFullListIsRefusedWithAMessage() {
        let codes = ["AUD", "BRL", "CAD", "CHF", "CNY", "EUR", "GBP", "HKD", "IDR", "INR", "JPY", "KRW"]
        let list = codes.reduce([RateTrend.Pair]()) { CurrencyPairs.save($0, from: "USD", to: $1).list }
        XCTAssertEqual(list.count, RateTrend.maxFavourites)
        let r = CurrencyPairs.save(list, from: "USD", to: "THB")
        XCTAssertFalse(r.saved); XCTAssertEqual(r.list, list); XCTAssertTrue(r.message.contains("Remove one"))
        XCTAssertEqual(RateTrend.parseFavourites(RateTrend.encodeFavourites(list)).count, RateTrend.maxFavourites)
    }

    func testSearchFindsCurrenciesByCodeOrName() {
        let all = CurrencyPairs.codes(["USD": 1.0, "VND": 25_000.0, "INR": 83.0, "EUR": 0.9, "THB": 35.0, "bad": 1.0])
        XCTAssertEqual(all, ["EUR", "INR", "THB", "USD", "VND"])
        XCTAssertEqual(CurrencyPairs.name("VND"), "Vietnamese Dong")
        XCTAssertEqual(CurrencyPairs.search(all, "dong").first, "VND")
        XCTAssertEqual(CurrencyPairs.search(all, "ind").first, "INR")
        XCTAssertEqual(CurrencyPairs.search(all, "thb").first, "THB")
        XCTAssertEqual(CurrencyPairs.search(all, "zzzz"), [])
        XCTAssertEqual(CurrencyPairs.search(all, "", prefer: ["VND"]), ["VND", "EUR", "INR", "THB", "USD"])
        XCTAssertEqual(CurrencyPairs.name("XYZ"), "XYZ")
        XCTAssertTrue(CurrencyPairs.codes([:]).contains("USD") && CurrencyPairs.codes([:]).contains("VND"))
    }
}
