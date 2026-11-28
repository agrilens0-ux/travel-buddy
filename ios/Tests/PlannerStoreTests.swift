import XCTest
import TravelMateCore
@testable import TravelMate

final class PlannerStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private func sp(_ t: String, ai: Bool = false) -> SavedPlan { SavedPlan(id: 0, country: "fr", title: "France, 3 days", days: 3, travellers: 2, ai: ai, text: t, savedAt: 1_000) }

    func testBundledPlansAreInsideTheApp() {
        let p = BundledPlanner.shared
        XCTAssertGreaterThanOrEqual(p.countries().count, 15)
        XCTAssertNotNil(p.forCountry("vn", days: 5)); XCTAssertEqual(p.forCountry("jp", days: 10)?.days.count, 10)
        XCTAssertTrue(p.honestNote.contains("estimates"))
    }

    func testSavedPlansSurviveARestartAndKeepNewestFirst() {
        let d = dir(); let s = SavedPlansStore(directory: d)
        s.add(sp("one")); s.add(sp("two \"quoted\"\nline", ai: true))
        let again = SavedPlansStore(directory: d)
        XCTAssertEqual(again.plans.map { $0.text }, ["two \"quoted\"\nline", "one"])
        XCTAssertTrue(again.plans[0].ai); XCTAssertEqual(Set(again.plans.map { $0.id }).count, 2)
    }

    func testDeleteAndTheFiftyPlanLimit() {
        let d = dir(); let s = SavedPlansStore(directory: d)
        for i in 0..<55 { s.add(sp("p\(i)")) }
        XCTAssertEqual(s.plans.count, PlannerStore.max)
        s.delete(s.plans[0].id)
        XCTAssertEqual(SavedPlansStore(directory: d).plans.count, PlannerStore.max - 1)
    }

    func testDamagedFileGivesAnEmptyList() throws {
        let d = dir(); try FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        try Data("not json".utf8).write(to: d.appendingPathComponent("trip_plans.json"))
        XCTAssertTrue(SavedPlansStore(directory: d).plans.isEmpty)
    }

    func testTheSavedFileUsesAndroidsKeys() throws {
        let d = dir(); let s = SavedPlansStore(directory: d); s.add(sp("x"))
        let o = try XCTUnwrap(((try JSONSerialization.jsonObject(with: Data(contentsOf: d.appendingPathComponent("trip_plans.json")))) as? [[String: Any]])?.first)
        XCTAssertEqual(Set(o.keys), ["id", "c", "t", "d", "n", "ai", "x", "at"])
    }

    func testAddingADayToThePlanMakesANineOClockItem() throws {
        let plan = PlanStore(directory: dir(), remind: false)
        let day = ExpiryLogic.epochDay(year: 2027, month: 3, day: 14)!
        let ms = try XCTUnwrap(PlanTime.toMillis(epochDay: day, time: "09:00", zone: TimeZone(identifier: "UTC")!))
        XCTAssertTrue(plan.add(title: "Vietnam day 1: Hanoi Old Quarter", timeMillis: ms, notes: "Morning: a\nAfternoon: b\nEvening: c"))
        XCTAssertEqual(plan.events.first?.timeMillis, (day * 86_400 + 9 * 3600) * 1000)
        XCTAssertTrue(plan.events[0].notes.hasPrefix("Morning: "))
    }
}
