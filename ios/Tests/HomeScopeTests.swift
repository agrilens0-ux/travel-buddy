import XCTest
import TravelMateCore
@testable import TravelMate

final class HomeScopeTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private func settings() -> TripSettings { TripSettings(defaults: UserDefaults(suiteName: UUID().uuidString)!) }

    func testHomeOnlyTalksAboutThingsThatExistOnIPhone() {
        let c = HomeScope.context(settings: settings(), rates: RateStore(directory: dir()), plan: PlanStore(directory: dir(), remind: false), notificationsOn: false)
        let names = HomeScope.capabilities(c).map { $0.name }
        XCTAssertEqual(Set(names), ["Currency", "Reminders", "Emergency text", "AI guide"])   // nothing about maps or nearby places, which are not built here yet
        XCTAssertTrue(HomeScope.suggestions(c).allSatisfy { ["Plan", "Safety"].contains($0.sub) })
        XCTAssertTrue(HomeScope.suggestions(c).contains { $0.text.contains("Notifications are off") })
    }

    func testNextPlanAndItsSuggestionAppear() {
        let plan = PlanStore(directory: dir(), remind: false); let now = Date()
        plan.add(title: "Client lunch", timeMillis: Int64(now.timeIntervalSince1970 * 1000) + 45 * 60_000)
        plan.add(title: "Old", timeMillis: Int64(now.timeIntervalSince1970 * 1000) - 3 * 3_600_000)
        let c = HomeScope.context(settings: settings(), rates: RateStore(directory: dir()), plan: plan, notificationsOn: true, now: now)
        XCTAssertEqual(c.nextPlanTitle, "Client lunch")
        XCTAssertTrue(HomeScope.suggestions(c).contains { $0.text.hasPrefix("Client lunch starts in") })
    }

    func testRateAgeFeedsTheCurrencyCard() {
        let rates = RateStore(directory: dir(), home: "EUR")
        var table: [String: Double] = ["USD": 1.0]; for i in 0..<60 { table["C\(i)"] = 2.0 }
        XCTAssertTrue(rates.accept(try! JSONSerialization.data(withJSONObject: ["result": "success", "rates": table, "time_next_update_unix": 1]), now: Date().addingTimeInterval(-10 * 86_400)))
        var c = HomeScope.context(settings: settings(), rates: rates, plan: PlanStore(directory: dir(), remind: false), notificationsOn: true)
        c.localCurrency = "VND"                                                                // pretend the traveller is in Vietnam
        let cur = HomeScope.capabilities(c).first { $0.name == "Currency" }
        XCTAssertEqual(cur?.status, .limited); XCTAssertTrue(cur?.detail.contains("10 days ago") ?? false)
    }
}
