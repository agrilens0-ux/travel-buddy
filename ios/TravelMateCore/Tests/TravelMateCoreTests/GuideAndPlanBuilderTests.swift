import XCTest
@testable import TravelMateCore

/// The cases of Android's CountryGuideAndPlanBuilderTest.
final class GuideAndPlanBuilderTests: XCTestCase {
    private func ids(_ iso: String) -> [CountryGuide.Id] { CountryGuide.sections(iso: iso, currency: "XXX").map { $0.id } }
    private func planner() throws -> TripPlanner {
        var url = URL(fileURLWithPath: #filePath); for _ in 0..<5 { url.deleteLastPathComponent() }
        return TripPlanner(json: try Data(contentsOf: url.appendingPathComponent("docs/ios/planner-plans.json")))
    }
    private func date(_ y: Int, _ m: Int, _ d: Int) -> Date { PlanBuilder.utc.date(from: DateComponents(year: y, month: m, day: d))! }

    func testEveryCountryHasTheAlwaysRows() {
        XCTAssertFalse(CountryGuide.countries().isEmpty)
        for c in CountryGuide.countries() { let i = ids(c); for id in [CountryGuide.Id.GLANCE, .CUSTOMS, .PHRASES, .CONTACTS, .VISA] { XCTAssertTrue(i.contains(id), "\(c) \(id)") } }
    }

    func testSectionsWithoutVerifiedDataAreHidden() {
        let br = ids("br"); XCTAssertFalse(br.contains(.SCAMS)); XCTAssertFalse(br.contains(.FOOD)); XCTAssertFalse(br.contains(.TRANSPORT)); XCTAssertTrue(br.contains(.SAFETY))
        let jp = ids("jp"); XCTAssertTrue(jp.contains(.SCAMS) && jp.contains(.FOOD) && jp.contains(.TRANSPORT))
        XCTAssertTrue(ids("it").contains(.TRANSPORT)); XCTAssertFalse(ids("it").contains(.FOOD))
    }

    func testVisaNeverInventsRulesAndUnknownHasNoGuide() {
        for c in CountryGuide.countries() { let v = CountryGuide.sections(iso: c, currency: nil).first { $0.id == .VISA }!; XCTAssertEqual(v.lines.count, 1); XCTAssertTrue(v.lines[0].contains("embassy")) }
        XCTAssertTrue(CountryGuide.sections(iso: "zz", currency: nil).isEmpty); XCTAssertTrue(CountryGuide.sections(iso: nil, currency: nil).isEmpty)
        for c in CountryGuide.countries() { for s in CountryGuide.sections(iso: c, currency: nil) where [.TRANSPORT, .FOOD, .SCAMS].contains(s.id) { XCTAssertNotNil(s.source, "\(c) \(s.id)") } }
    }

    func testTimeZoneOnlyForSingleZoneCountries() {
        let now = Date(timeIntervalSince1970: 1_796_083_200)      // 2026-12-01
        XCTAssertEqual(CountryGuide.timeZoneText("in", now: now), "UTC+5:30 (Kolkata)"); XCTAssertEqual(CountryGuide.timeZoneText("jp", now: now), "UTC+9 (Tokyo)")
        XCTAssertNil(CountryGuide.timeZoneText("us", now: now)); XCTAssertNil(CountryGuide.timeZoneText("au", now: now))
    }

    func testDatesSetTheNumberOfDays() throws {
        let pl = try planner(), base = PlanBuilder.Prefs(country: "vn", days: 4)
        var p = base; p.start = date(2027, 3, 1); p.end = date(2027, 3, 6)
        XCTAssertEqual(p.tripDays, 6)
        let b = PlanBuilder.build(p, planner: pl)!
        XCTAssertEqual(b.days.count, 6); XCTAssertEqual(b.days[2].date, date(2027, 3, 3))
        var q = base; q.start = date(2027, 1, 1); q.end = date(2027, 6, 1); XCTAssertEqual(q.tripDays, TripPlanner.maxDays)
        var r = base; r.start = date(2027, 3, 6); r.end = date(2027, 3, 1); XCTAssertEqual(r.tripDays, 4)
    }

    func testPaceChangesStopsPerDay() throws {
        let pl = try planner(); var p = PlanBuilder.Prefs(country: "vn", days: 4)
        p.pace = .RELAXED; XCTAssertEqual(PlanBuilder.build(p, planner: pl)!.days[0].stops.count, 2)
        p.pace = .BALANCED; XCTAssertEqual(PlanBuilder.build(p, planner: pl)!.days[0].stops.count, 3)
        p.pace = .PACKED; XCTAssertEqual(PlanBuilder.build(p, planner: pl)!.days[0].stops.count, 4)
    }

    func testInterestsOrderTheExtrasButNeverInvent() throws {
        let pl = try planner(), names = pl.thingsToDo("vn").map { $0.name }
        var p = PlanBuilder.Prefs(country: "vn", days: 4); p.pace = .PACKED; p.interests = [.FOOD]
        let b = PlanBuilder.build(p, planner: pl)!
        XCTAssertTrue(b.days[0].stops.last!.text.contains("Pho and banh mi"))
        for d in b.days { XCTAssertTrue(names.contains { d.stops.last!.text.contains($0) }) }
    }

    func testCostsAreTheBundledEstimatesWhateverThePreferences() throws {
        let pl = try planner(); var p = PlanBuilder.Prefs(country: "vn", days: 4)
        let plain = PlanBuilder.estimate(PlanBuilder.build(p, planner: pl)!, planner: pl)!
        var fancy = p; fancy.stay = "Luxury"; fancy.pace = .PACKED
        XCTAssertEqual(PlanBuilder.estimate(PlanBuilder.build(fancy, planner: pl)!, planner: pl)!.totalUsd, plain.totalUsd, accuracy: 0.001)
        XCTAssertEqual(TripPlanner.totalEstimate(pl.forCountry("vn", days: 4)!, travellers: 1).totalUsd, plain.totalUsd, accuracy: 0.001)
        p.adults = 2; p.children = 1
        XCTAssertEqual(TripPlanner.totalEstimate(pl.forCountry("vn", days: 4)!, travellers: 3).totalUsd, PlanBuilder.estimate(PlanBuilder.build(p, planner: pl)!, planner: pl)!.totalUsd, accuracy: 0.001)
    }

    func testBudgetCheckAndFoodNotes() throws {
        let pl = try planner(); var p = PlanBuilder.Prefs(country: "vn", days: 4)
        XCTAssertNil(PlanBuilder.budgetCheck(500, p))
        p.budgetUsd = 600; XCTAssertTrue(PlanBuilder.budgetCheck(500, p)!.contains("within"))
        p.budgetUsd = 400; XCTAssertTrue(PlanBuilder.budgetCheck(500, p)!.contains("above"))
        p.budgetUsd = 300; p.budgetPerPerson = true; p.adults = 2; XCTAssertTrue(PlanBuilder.budgetCheck(500, p)!.contains("within"))
        let base = PlanBuilder.Prefs(country: "vn", days: 4)
        XCTAssertTrue(PlanBuilder.foodNotes(base, planner: pl).isEmpty)
        var f = base; f.food = [.VEG, .JAIN, .LOCAL]
        let n = PlanBuilder.foodNotes(f, planner: pl); XCTAssertEqual(n.count, 3); XCTAssertTrue(n.last!.contains("Pho and banh mi"))
    }

    func testEditingAndSavedText() throws {
        let pl = try planner(), base = PlanBuilder.Prefs(country: "vn", days: 4)
        let d = PlanBuilder.build(base, planner: pl)!.days[0]
        let removed = PlanBuilder.removeStop(d, 1)
        XCTAssertEqual(removed.stops.count, 2); XCTAssertEqual(removed.stops[1].text, d.stops[2].text)
        XCTAssertEqual(PlanBuilder.moveStop(d, 1, -1).stops[0].text, d.stops[1].text)
        XCTAssertEqual(PlanBuilder.moveStop(d, 0, -1), d); XCTAssertEqual(PlanBuilder.removeStop(d, 9), d)
        XCTAssertEqual(PlanBuilder.setNote(d, 0, " book ahead ").stops[0].note, "book ahead")
        XCTAssertTrue(PlanBuilder.addStop(d, "Visit my friend").stops.last!.own); XCTAssertEqual(PlanBuilder.addStop(d, "  "), d)
        var p = base; p.cities = ["Hanoi", "Saigon"]
        let b = PlanBuilder.build(p, planner: pl)!
        var days = b.days; days[0] = PlanBuilder.setNote(PlanBuilder.removeStop(days[0], 0), 0, "my note")
        let t = PlanBuilder.text(b, days: days, countryName: "Vietnam", planner: pl) { "$" + String(Int($0)) }
        XCTAssertTrue(t.contains("Hanoi, Saigon")); XCTAssertTrue(t.contains("my note")); XCTAssertTrue(t.contains("ESTIMATED total")); XCTAssertTrue(t.contains("by public transport"))
        XCTAssertFalse(t.contains(b.days[0].stops[0].text))
        XCTAssertNil(PlanBuilder.build(PlanBuilder.Prefs(country: "zz"), planner: pl)); XCTAssertEqual(pl.forCountry("vn", days: 5)!.days.count, 5)
    }
}
