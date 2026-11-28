import XCTest
import TravelMateCore
@testable import TravelMate

final class PlanStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }

    func testPlanSurvivesRestartAndIsOrderedByTime() {
        let d = dir(); let s = PlanStore(directory: d, remind: false)
        XCTAssertTrue(s.add(title: "Dinner", timeMillis: 2_000))
        XCTAssertTrue(s.add(title: "Flight", timeMillis: 1_000, notes: "Gate 4", placeName: "Noi Bai"))
        let again = PlanStore(directory: d, remind: false)
        XCTAssertEqual(again.sorted.map { $0.title }, ["Flight", "Dinner"])
        XCTAssertEqual(again.sorted[0].placeName, "Noi Bai")
    }

    func testBlankTitleAndBlankPlaceAreHandled() {
        let s = PlanStore(directory: dir(), remind: false)
        XCTAssertFalse(s.add(title: "   ", timeMillis: 1))
        s.add(title: "Meet", timeMillis: 1, placeName: "   ")
        XCTAssertNil(s.events[0].placeName)
    }

    func testDeleteAndIdsStayUnique() {
        let d = dir(); let s = PlanStore(directory: d, remind: false)
        s.add(title: "a", timeMillis: 1); s.add(title: "b", timeMillis: 2); s.delete(s.events[1].id)
        let again = PlanStore(directory: d, remind: false); again.add(title: "c", timeMillis: 3)
        XCTAssertEqual(Set(again.events.map { $0.id }).count, 2)
    }

    func testTimeTypedByThePersonBecomesTheRightMoment() throws {
        let day = ExpiryLogic.epochDay(year: 2026, month: 12, day: 25)!
        let ms = try XCTUnwrap(PlanTime.toMillis(epochDay: day, time: "2:30pm", zone: TimeZone(identifier: "UTC")!))
        XCTAssertEqual(ms, (day * 86_400 + 14 * 3600 + 30 * 60) * 1000)
        XCTAssertNil(PlanTime.toMillis(epochDay: day, time: "9", zone: .current))
    }
}
