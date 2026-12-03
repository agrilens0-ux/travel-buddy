import XCTest
@testable import TravelMateCore

/// The cases of Android's PinDelayTest.
final class PinDelayTests: XCTestCase {
    func testScheduleEscalatesAndCaps() {
        XCTAssertEqual(PinDelay.delayFor(4), 0); XCTAssertEqual(PinDelay.delayFor(5), 30_000); XCTAssertEqual(PinDelay.delayFor(6), 60_000)
        XCTAssertEqual(PinDelay.delayFor(7), 300_000); XCTAssertEqual(PinDelay.delayFor(8), 900_000)
        XCTAssertEqual(PinDelay.delayFor(9), 1_800_000); XCTAssertEqual(PinDelay.delayFor(50), 1_800_000)
    }

    func testStateMachine() {
        var s = PinDelay.State()
        for _ in 0..<4 { s = PinDelay.afterWrong(s, wallNow: 1000, elapsedNow: 1000); XCTAssertEqual(PinDelay.remainingMs(s, wallNow: 1000, elapsedNow: 1000), 0) }
        s = PinDelay.afterWrong(s, wallNow: 1000, elapsedNow: 1000)
        XCTAssertEqual(PinDelay.remainingMs(s, wallNow: 1000, elapsedNow: 1000), 30_000)
        XCTAssertEqual(PinDelay.remainingMs(s, wallNow: 1000, elapsedNow: 11_000), 20_000)
        XCTAssertEqual(PinDelay.remainingMs(s, wallNow: 1000, elapsedNow: 40_000), 0)
        s = PinDelay.afterCorrect()
        XCTAssertEqual(s.attempts, 0); XCTAssertEqual(PinDelay.remainingMs(s, wallNow: 1, elapsedNow: 1), 0)
    }

    func testClockChangesDoNotShortenTheWait() {
        let s = PinDelay.afterWrong(PinDelay.State(attempts: 4), wallNow: 1_000_000, elapsedNow: 500_000)
        XCTAssertEqual(PinDelay.remainingMs(s, wallNow: 1_000_000 + 86_400_000, elapsedNow: 500_000), 30_000)
        XCTAssertEqual(PinDelay.remainingMs(s, wallNow: 1_010_000, elapsedNow: 100), 20_000)
        XCTAssertEqual(PinDelay.remainingMs(s, wallNow: 5, elapsedNow: 100), 30_000)
    }

    func testDescribe() {
        XCTAssertEqual(PinDelay.describe(30_000), "30 seconds"); XCTAssertEqual(PinDelay.describe(60_000), "1 minute")
        XCTAssertEqual(PinDelay.describe(250_000), "4 minutes 10 seconds"); XCTAssertEqual(PinDelay.describe(1), "1 second")
    }
}
