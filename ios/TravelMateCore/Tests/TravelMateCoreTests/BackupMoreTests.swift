import XCTest
@testable import TravelMateCore

final class BackupMoreTests: XCTestCase {
    func testBudgetsHomeCardsAndWifiRoundTripThroughTheBackupJson() throws {
        var f = BackupFile()
        f.setLedgerSettings(names: "Goa", last: "Goa")
        f.setLedgerBudgets("Goa\tINR\t20000.00")
        f.setTripShortcuts(keys: "speak,camera", mostUsed: true)
        f.setHomeCards("trip,shortcuts,-today")
        f.setOfflineWifiOnly(false)
        let back = try BackupFile.parse(try f.toJSON())
        XCTAssertEqual(back.ledgerBudgets(), "Goa\tINR\t20000.00")
        XCTAssertEqual(back.ledgerSettings().names, "Goa")
        XCTAssertEqual(back.homeCards(), "trip,shortcuts,-today")
        XCTAssertEqual(back.tripShortcuts().keys, "speak,camera")
        XCTAssertEqual(back.offlineWifiOnly(), false)
        var g = back; g.setHomeCards(nil); g.setOfflineWifiOnly(nil); g.setLedgerBudgets(nil)
        XCTAssertNil(g.homeCards()); XCTAssertNil(g.offlineWifiOnly()); XCTAssertNil(g.ledgerBudgets())
        XCTAssertEqual(g.ledgerSettings().last, "Goa")
    }
}
