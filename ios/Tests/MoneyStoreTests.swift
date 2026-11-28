import XCTest
import TravelMateCore
@testable import TravelMate

final class MoneyStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private let rates: [String: Double] = ["USD": 1, "VND": 25_000, "EUR": 0.9]

    func testExpenseIsSavedWithTheHomeAmountOfThatDay() {
        let d = dir(); let s = ExpenseStore(directory: d)
        XCTAssertTrue(s.add(title: "Pho", amountMinor: 25_000_00, currency: "vnd", category: "", paidBy: "Me", participants: "", business: false, payment: "Cash", home: "USD", rates: rates))
        XCTAssertEqual(s.expenses[0].homeMinor, 100)                 // 2,500,000 VND at 25,000 per dollar... stored in cents of VND: 2,500,000 minor = 25,000.00 VND = 1.00 USD
        let again = ExpenseStore(directory: d)
        XCTAssertEqual(again.expenses.count, 1); XCTAssertEqual(again.expenses[0].currency, "VND")
    }

    func testUnknownCurrencyKeepsNoHomeAmountInsteadOfGuessing() {
        let s = ExpenseStore(directory: dir())
        s.add(title: "Odd", amountMinor: 500, currency: "XYZ", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: rates)
        XCTAssertNil(s.expenses[0].homeMinor)
    }

    func testBadInputIsRefused() {
        let s = ExpenseStore(directory: dir())
        XCTAssertFalse(s.add(title: "  ", amountMinor: 500, currency: "USD", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: rates))
        XCTAssertFalse(s.add(title: "x", amountMinor: 0, currency: "USD", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: rates))
        XCTAssertFalse(s.add(title: "x", amountMinor: 5, currency: "US", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: rates))
        XCTAssertTrue(s.expenses.isEmpty)
    }

    func testIdsDoNotRepeatAfterDeleteAndRestart() {
        let d = dir(); let s = ExpenseStore(directory: d)
        s.add(title: "a", amountMinor: 1, currency: "USD", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: rates)
        s.add(title: "b", amountMinor: 1, currency: "USD", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: rates)
        s.delete(s.expenses[1].id)
        let again = ExpenseStore(directory: d)
        again.add(title: "c", amountMinor: 1, currency: "USD", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: rates)
        XCTAssertEqual(Set(again.expenses.map { $0.id }).count, 2)
    }

    func testRatesAreSavedAndRestored() throws {
        let d = dir(); let r = RateStore(directory: d, home: "USD")
        var table: [String: Double] = ["USD": 1.0]; for i in 0..<60 { table["C\(i)"] = 2.0 }
        let body = try JSONSerialization.data(withJSONObject: ["result": "success", "rates": table, "time_next_update_unix": 1])
        XCTAssertTrue(r.accept(body))
        XCTAssertGreaterThan(r.nextUpdate, Date())                    // never sooner than an hour away
        XCTAssertEqual(RateStore(directory: d, home: "USD").rates.count, 61)
        XCTAssertFalse(r.accept(Data("junk".utf8)))
        XCTAssertEqual(r.rates.count, 61)                              // bad data does not replace good rates
    }
}
