import XCTest
import TravelMateCore
@testable import TravelMate

final class CheckInStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }

    func testStartSetsTheDeadlineAndSurvivesRestart() throws {
        let d = dir(); let s = CheckInStore(directory: d, notify: false)
        s.setMinutes(90); s.start(at: 1_000_000)
        XCTAssertEqual(s.state.deadline, 1_000_000 + 90 * 60_000)
        let again = CheckInStore(directory: d, notify: false)
        XCTAssertEqual(again.state.deadline, s.state.deadline); XCTAssertTrue(again.active)
        XCTAssertTrue(again.isDue(now: 1_000_000 + 91 * 60_000)); XCTAssertFalse(again.isDue(now: 1_000_000 + 89 * 60_000))
    }

    func testImOkayEndsItAndRepeatStartsAFullNewPeriod() {
        let s = CheckInStore(directory: dir(), notify: false)
        s.start(); s.imOkay(); XCTAssertFalse(s.active)
        s.setRepeat(true); s.start(); s.imOkay(); XCTAssertTrue(s.active)
    }

    func testSwitchingOffCancelsAndNothingStartsWhileOff() {
        let s = CheckInStore(directory: dir(), notify: false)
        s.start(); s.setEnabled(false); XCTAssertFalse(s.active)
        s.start(); XCTAssertFalse(s.active)
    }

    func testLengthStaysWithinLimitsAndContactIsCleaned() {
        let s = CheckInStore(directory: dir(), notify: false)
        s.setMinutes(1); XCTAssertEqual(s.state.minutes, 15); s.setMinutes(99_999); XCTAssertEqual(s.state.minutes, 1440)
        s.setContact(name: "  Ben\u{07}  ", phone: " +84 90 ")
        XCTAssertEqual(s.state.contactName, "Ben"); XCTAssertEqual(s.state.contactPhone, "+84 90")
    }

    func testExtendingAnOverdueCheckInGivesAFullPeriod() {
        let s = CheckInStore(directory: dir(), notify: false)
        s.start(at: 0)                                     // deadline long past
        s.extend(minutes: 60)
        let left = (s.state.deadline ?? 0) - Int64(Date().timeIntervalSince1970 * 1000)
        XCTAssertGreaterThan(left, 59 * 60_000); XCTAssertLessThanOrEqual(left, 60 * 60_000)
    }
}
