import XCTest
import TravelMateCore
@testable import TravelMate

/// Realistic situations for the client, travel, facts, rate and nearby stores.
final class ToolStoreScenarioTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }

    func testClientSurvivesRestartTagsAreCleanedAndMeetingLinks() {
        let d = dir(); let s = ClientStore(directory: d)
        XCTAssertFalse(s.add(Client(name: "   ")))
        XCTAssertTrue(s.add(Client(name: "Mr Linh", company: "Hanoi Silk", tags: " VIP , supplier,vip ")))
        let again = ClientStore(directory: d)
        XCTAssertEqual(again.clients.count, 1)
        XCTAssertEqual(ClientTools.tags(again.clients[0].tags).count, 2)
        let plan = PlanStore(directory: dir(), remind: false)
        plan.add(title: "Meet", timeMillis: 5_000, clientId: again.clients[0].id)
        XCTAssertEqual(plan.events[0].clientId, again.clients[0].id)
        again.delete(again.clients[0].id)
        XCTAssertTrue(ClientStore(directory: d).clients.isEmpty)
    }

    func testStayAutoLogExtendsThenStartsNewAfterCountryChange() {
        let s = StayStore(directory: dir())
        s.autoLog(country: "vn", today: 20_000); s.autoLog(country: "vn", today: 20_001); s.autoLog(country: "vn", today: 20_001)
        XCTAssertEqual(s.stays.count, 1); XCTAssertEqual(s.stays[0].endDay, 20_001)
        s.autoLog(country: "th", today: 20_002)
        XCTAssertEqual(s.stays.map { $0.country }, ["vn", "th"])
        s.autoLog(country: nil, today: 20_003); s.autoLog(country: "x", today: 20_003)
        XCTAssertEqual(s.stays.count, 2)
        XCTAssertFalse(s.add(country: "fra", start: 1, end: 2)); XCTAssertFalse(s.add(country: "fr", start: 5, end: 2))
        XCTAssertTrue(s.add(country: " FR ", start: 1, end: 2)); XCTAssertEqual(s.stays.last?.country, "fr")
    }

    func testFactsAndRateWatchSurviveRestart() {
        let d = dir(); let f = FactsStore(directory: d)
        f.saveHolidays("vn-2026", "[]", now: 1)
        XCTAssertEqual(FactsStore(directory: d).saved.holidaysAt["vn-2026"], 1)
        let w = RateWatch(directory: d); let p = RateTrend.Pair("USD", "VND")
        w.add(p, rates: ["USD": 1, "VND": 25_000], today: 100)
        let again = RateWatch(directory: d)
        XCTAssertEqual(again.favourites, [p]); again.remove(p)
        XCTAssertTrue(RateWatch(directory: d).favourites.isEmpty)
    }

    func testNearbyStoreStartsEmptyAndFreshnessNeedsData() {
        let n = NearbyStore(directory: dir())
        XCTAssertTrue(n.saved.places.isEmpty)
        XCTAssertFalse(n.isFresh(lat: 21, lon: 105, radius: 1000))
    }
}
