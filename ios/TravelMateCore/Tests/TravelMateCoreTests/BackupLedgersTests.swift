import XCTest
@testable import TravelMateCore

/// Headings travel in the backup both ways: `ledger` on every expense and the tm_ledgers settings (same keys as Android).
final class BackupLedgersTests: XCTestCase {
    func testLedgerAndSettingsRoundTripAndKeepOtherSettings() throws {
        var f = BackupFile()
        f.expenses = [Expense(id: 1, title: "Hotel", amountMinor: 100, currency: "USD", dateMillis: 5, ledger: "Goa trip"), Expense(id: 2, title: "Lunch", amountMinor: 50, currency: "USD", dateMillis: 6)]
        f.passthrough = ["settings": ["tm_rates": ["home": "VND"]]]
        f.setLedgerSettings(names: "Goa trip\nSpain", last: "Goa trip")
        let json = try f.toJSON()
        let obj = try JSONSerialization.jsonObject(with: json) as! [String: Any]
        let exps = obj["expenses"] as! [[String: Any]]
        XCTAssertEqual(exps[0]["ledger"] as? String, "Goa trip"); XCTAssertEqual(exps[1]["ledger"] as? String, "")
        let settings = obj["settings"] as! [String: Any]
        XCTAssertEqual((settings["tm_ledgers"] as! [String: Any])["names"] as? String, "Goa trip\nSpain")
        XCTAssertEqual((settings["tm_rates"] as! [String: Any])["home"] as? String, "VND")
        let back = try BackupFile.parse(json)
        XCTAssertEqual(back.expenses, f.expenses)
        XCTAssertEqual(back.ledgerSettings().names, "Goa trip\nSpain"); XCTAssertEqual(back.ledgerSettings().last, "Goa trip")
    }

    func testAnAndroidBackupWithoutHeadingsMapsBusinessAndIgnoresBadSettings() throws {
        let j = #"{"version":7,"exportedAt":1,"expenses":[{"id":1,"title":"Flight","amountMinor":9,"currency":"USD","category":"","paidBy":"Me","participants":"Me","dateMillis":1,"business":true,"payment":"","homeMinor":null,"homeCurrency":""}],"settings":{"tm_ledgers":{"names":5,"last":"Spain"}}}"#
        let f = try BackupFile.parse(Data(j.utf8))
        XCTAssertEqual(f.expenses[0].ledger, "Business")
        XCTAssertNil(f.ledgerSettings().names)                   // a number where text is expected is refused
        XCTAssertEqual(f.ledgerSettings().last, "Spain")
    }

    func testNothingSetLeavesTheSettingsPartOut() {
        var f = BackupFile()
        f.setLedgerSettings(names: nil, last: nil)
        XCTAssertNil(f.passthrough["settings"])
    }
}
