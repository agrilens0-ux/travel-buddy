import XCTest
@testable import TravelMateCore

final class EraseAllTests: XCTestCase {
    func testOnlyTheWordEraseConfirms() {
        XCTAssertTrue(EraseAll.confirmed("ERASE"))
        XCTAssertTrue(EraseAll.confirmed("  erase "))
        XCTAssertFalse(EraseAll.confirmed(""))
        XCTAssertFalse(EraseAll.confirmed("ERAS"))
        XCTAssertFalse(EraseAll.confirmed("ERASE ALL"))
        XCTAssertFalse(EraseAll.confirmed("yes"))
    }
    func testDecoyNeverGetsTheButton() {
        XCTAssertFalse(EraseAll.available(decoy: true))
        XCTAssertTrue(EraseAll.available(decoy: false))
    }
}
