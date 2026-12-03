import XCTest
@testable import TravelMateCore

/// Port of the Android ReadyGo cases: 16 checks in four groups, passport against the trip END, manual ticks.
final class ReadyGoTests: XCTestCase {
    private func d(_ y: Int, _ m: Int, _ day: Int) -> Int64 { ExpiryLogic.epochDay(year: y, month: m, day: day)! }
    private func trip(end: Int64? = nil) -> Trip { Trip(id: "t1", name: "Goa", country: "in", startDay: end.map { $0 - 4 }, endDay: end) }

    func testSixteenChecksInFourGroups() {
        let checks = ReadyGo.evaluate(ReadyFacts(), trip(), today: d(2026, 12, 1))
        XCTAssertEqual(checks.count, 16)
        XCTAssertEqual(Set(checks.map { $0.key }).count, 16)
        XCTAssertEqual(ReadyGo.groups.map { ReadyGo.groupSummary(checks, $0).total }, [5, 4, 3, 4])
        XCTAssertEqual(ReadyGo.checksText(ReadySummary(done: 1, total: 1)), "1 of 1 check")
    }

    func testPassportAgainstTripEndNeverAUniversalRule() {
        let today = d(2026, 12, 1), end = d(2026, 12, 20)
        XCTAssertFalse(ReadyGo.passportCheck(nil, trip(end: end), today: today).ok)
        XCTAssertTrue(ReadyGo.passportCheck(d(2027, 1, 5), trip(end: end), today: today).ok)       // 16 days after the trip: fine, but with a "check the rule" note
        XCTAssertTrue(ReadyGo.passportCheck(d(2027, 1, 5), trip(end: end), today: today).detail.contains("Check this country's rule"))
        XCTAssertFalse(ReadyGo.passportCheck(d(2026, 12, 10), trip(end: end), today: today).ok)    // expires mid trip
        XCTAssertFalse(ReadyGo.passportCheck(d(2026, 11, 30), trip(end: end), today: today).ok)    // already expired
        XCTAssertFalse(ReadyGo.passportCheck(d(2027, 6, 1), trip(), today: today).ok)              // no dates: cannot compare
        let rules = ["in": 6]
        XCTAssertFalse(ReadyGo.passportCheck(d(2027, 1, 5), trip(end: end), today: today, rules: rules).ok)
        XCTAssertTrue(ReadyGo.passportCheck(d(2027, 6, 20), trip(end: end), today: today, rules: rules).ok)
        XCTAssertEqual(ReadyGo.plusMonths(d(2026, 8, 31), 6), d(2027, 2, 28))
    }

    func testAutomaticAndManualChecks() {
        var f = ReadyFacts(); f.hasVisaDoc = true; f.hasInsuranceDoc = false; f.manual = [ReadyGo.insurance, ReadyGo.forex]
        f.hasHotelPin = true; f.planCount = 3; f.backupDaysAgo = 31; f.notificationsOn = true; f.currencyNeeded = true; f.ratesAgeDays = 3
        let c = Dictionary(uniqueKeysWithValues: ReadyGo.evaluate(f, trip(), today: d(2026, 12, 1)).map { ($0.key, $0) })
        XCTAssertTrue(c[ReadyGo.visa]!.ok); XCTAssertTrue(c[ReadyGo.insurance]!.ok); XCTAssertTrue(c[ReadyGo.forex]!.ok); XCTAssertFalse(c[ReadyGo.connect]!.ok)
        XCTAssertTrue(c[ReadyGo.hotel]!.ok); XCTAssertTrue(c[ReadyGo.itinerary]!.ok); XCTAssertFalse(c[ReadyGo.backup]!.ok); XCTAssertTrue(c[ReadyGo.notify]!.ok); XCTAssertTrue(c[ReadyGo.rates]!.ok)
        XCTAssertEqual(c[ReadyGo.itinerary]!.detail, "3 items in My plan, kept on this phone.")
    }

    func testManualTicksTextOnlyKeepsManualKeys() {
        var m = ReadyGo.withTick([:], tripId: "t1", key: ReadyGo.visa, on: true)
        m = ReadyGo.withTick(m, tripId: "t1", key: ReadyGo.passport, on: true)          // not manual: ignored
        m = ReadyGo.withTick(m, tripId: "t2", key: ReadyGo.connect, on: true)
        XCTAssertEqual(ReadyGo.parseManual(ReadyGo.encodeManual(m)), ["t1": [ReadyGo.visa], "t2": [ReadyGo.connect]])
        XCTAssertEqual(ReadyGo.parseManual(ReadyGo.encodeManual(ReadyGo.withTick(m, tripId: "t1", key: ReadyGo.visa, on: false)))["t1"] ?? [], [])
        XCTAssertEqual(ReadyGo.parseManual("nope"), [:])
        XCTAssertEqual(ReadyGo.fixFor(ReadyGo.notify)?.0, "System")
    }

    func testSameListFeedsTheTripReadinessNumber() {
        TripReadiness.clearRegistered(); defer { TripReadiness.clearRegistered() }
        TripReadiness.useLegacy = false
        TripReadiness.register { c in ReadyGo.evaluate(ReadyFacts(), c.trip, today: c.today) }
        let s = TripReadiness.summary(TripReadiness.run(ReadinessContext(trip: trip(), today: d(2026, 12, 1), input: nil)))
        XCTAssertEqual(s.total, 16)
    }
}
