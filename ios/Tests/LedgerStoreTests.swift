import XCTest
import TravelMateCore
@testable import TravelMate

final class LedgerStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private let rates: [String: Double] = ["USD": 1, "VND": 25_000]

    private func add(_ s: ExpenseStore, _ title: String, heading: String, business: Bool = false) {
        s.add(title: title, amountMinor: 1_000, currency: "USD", category: "", paidBy: "Me", participants: "Me", business: business, payment: "", home: "USD", rates: rates, heading: heading)
    }

    func testHeadingIsStoredEmptyForPersonalAndSurvivesARestart() {
        let d = dir(); let s = ExpenseStore(directory: d)
        add(s, "Lunch", heading: "Personal"); add(s, "Hotel", heading: "Goa trip")
        XCTAssertEqual(s.expenses[0].ledger, ""); XCTAssertEqual(s.expenses[1].ledger, "Goa trip")
        let again = ExpenseStore(directory: d)
        XCTAssertEqual(again.expenses.map { $0.ledger }, ["", "Goa trip"])
    }

    func testTheBusinessHeadingAlwaysMeansABusinessExpense() {
        let s = ExpenseStore(directory: dir())
        add(s, "Flight", heading: "business")
        XCTAssertTrue(s.expenses[0].business); XCTAssertEqual(s.expenses[0].ledger, "business")
    }

    func testCreatedHeadingsAndTheLastOneAreKeptWithoutDuplicates() {
        let d = dir(); let s = ExpenseStore(directory: d)
        XCTAssertEqual(s.ledgers.last, "Personal"); XCTAssertEqual(s.ledgers.created, [])
        XCTAssertEqual(s.ledgers.create("  Goa   trip ", known: ["Personal"]), "Goa trip")
        XCTAssertEqual(s.ledgers.create("goa TRIP", known: ["Personal", "Goa trip"]), "Goa trip")
        XCTAssertNil(s.ledgers.create("   ", known: []))
        s.ledgers.setLast("Goa trip")
        let again = ExpenseStore(directory: d)
        XCTAssertEqual(again.ledgers.created, ["Goa trip"]); XCTAssertEqual(again.ledgers.last, "Goa trip")
    }

    func testARepaymentGoesUnderItsHeadingAndClearsOnlyThatHeadingsDebt() {
        let s = ExpenseStore(directory: dir())
        s.add(title: "Dinner", amountMinor: 2_000, currency: "USD", category: "", paidBy: "Me", participants: "Me, Raj", business: false, payment: "", home: "USD", rates: rates, heading: "Goa trip")
        let goa = Ledgers.filter(s.expenses, ledger: "Goa trip")
        let t = Splitter.settle(goa); XCTAssertEqual(t.count, 1); XCTAssertEqual(t[0].from, "Raj")
        s.addSettlement(from: "Raj", to: "Me", amountMinor: t[0].amountMinor, currency: "USD", heading: "Goa trip")
        XCTAssertEqual(s.expenses.last?.category, Insights.settlement); XCTAssertEqual(s.expenses.last?.ledger, "Goa trip")
        XCTAssertTrue(Splitter.settle(Ledgers.filter(s.expenses, ledger: "Goa trip")).isEmpty)
    }

    func testRestoreKeepsTheCurrentValueWhenTheBackupHasNone() {
        let s = ExpenseStore(directory: dir())
        s.ledgers.create("Spain", known: []); s.ledgers.setLast("Spain")
        s.ledgers.restore(names: nil, last: nil)
        XCTAssertEqual(s.ledgers.created, ["Spain"]); XCTAssertEqual(s.ledgers.last, "Spain")
        s.ledgers.restore(names: "Goa trip", last: nil)
        XCTAssertEqual(s.ledgers.created, ["Goa trip"]); XCTAssertEqual(s.ledgers.last, "Spain")
    }

    func testAnExpenseFileFromBeforeHeadingsStillOpens() throws {
        let d = dir(); try FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        let old = #"[{"id":1,"title":"Flight","amountMinor":100,"currency":"USD","category":"","paidBy":"Me","participants":"Me","dateMillis":5,"business":true,"payment":"","homeCurrency":""}]"#
        try Data(old.utf8).write(to: d.appendingPathComponent("expenses.json"))
        let s = ExpenseStore(directory: d)
        XCTAssertEqual(s.expenses.count, 1); XCTAssertEqual(s.expenses[0].ledger, "Business")
    }
}
