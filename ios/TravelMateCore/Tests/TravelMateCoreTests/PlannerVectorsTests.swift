import XCTest
@testable import TravelMateCore

/// The bundled plans come from docs/ios/planner-plans.json (written by the Android tests); the golden examples from planner-vectors.json.
final class PlannerVectorsTests: XCTestCase {
    private func root() -> URL { var url = URL(fileURLWithPath: #filePath); for _ in 0..<5 { url.deleteLastPathComponent() }; return url }
    private func planner() throws -> TripPlanner { TripPlanner(json: try Data(contentsOf: root().appendingPathComponent("docs/ios/planner-plans.json"))) }
    private func vectors() throws -> [String: Any] {
        try JSONSerialization.jsonObject(with: Data(contentsOf: root().appendingPathComponent("docs/ios/planner-vectors.json"))) as! [String: Any]
    }
    private func d(_ v: Any?) -> Double { (v as! NSNumber).doubleValue }
    private func usd(_ v: Double) -> String { let t = "$" + CurrencyLogic.format(v, code: "USD"); if let r = t.range(of: ".00") { return String(t[..<r.lowerBound]) }; return t }

    private func costMatches(_ c: TripPlanner.Cost, _ j: [String: Any], _ msg: String) {
        XCTAssertEqual(c.stay, d(j["stay"]), accuracy: 1e-9, msg); XCTAssertEqual(c.food, d(j["food"]), accuracy: 1e-9, msg)
        XCTAssertEqual(c.transport, d(j["transport"]), accuracy: 1e-9, msg); XCTAssertEqual(c.activities, d(j["activities"]), accuracy: 1e-9, msg)
    }

    func testBundledDataLoads() throws {
        let p = try planner()
        XCTAssertGreaterThanOrEqual(p.countries().count, 15)
        XCTAssertEqual(Set(p.countries()).count, p.countries().count)
        XCTAssertTrue(p.honestNote.contains("estimates"))
        for it in p.itineraries {
            XCTAssertGreaterThanOrEqual(it.days.count, 3, it.country); XCTAssertFalse(it.tips.isEmpty, it.country)
            XCTAssertGreaterThanOrEqual(p.thingsToDo(it.country).count, 3, it.country)
        }
        XCTAssertEqual(p.tripTypes.first, "Culture"); XCTAssertEqual(p.budgets, ["Low", "Medium", "High"])
    }

    func testForCountryCutsAndExtendsLikeAndroid() throws {
        let p = try planner()
        for v in try vectors()["forCountry"] as! [[String: Any]] {
            let iso = v["iso"] as! String; let n = (v["days"] as! NSNumber).intValue; let msg = "\(iso) \(n)"
            let got = p.forCountry(iso, days: n)
            if v["plan"] is NSNull { XCTAssertNil(got, msg); continue }
            let j = v["plan"] as! [String: Any]; let g = try XCTUnwrap(got, msg)
            XCTAssertEqual(g.country, j["country"] as? String, msg); XCTAssertEqual(g.title, j["title"] as? String, msg)
            let days = j["days"] as! [[String: Any]]
            XCTAssertEqual(g.days.count, days.count, msg)
            for (a, b) in zip(g.days, days) {
                XCTAssertEqual(a.title, b["title"] as? String, msg); XCTAssertEqual(a.morning, b["morning"] as? String, msg)
                XCTAssertEqual(a.afternoon, b["afternoon"] as? String, msg); XCTAssertEqual(a.evening, b["evening"] as? String, msg)
                costMatches(a.cost, b, msg)
            }
        }
    }

    func testHas() throws {
        let p = try planner()
        for v in try vectors()["has"] as! [[String: Any]] { XCTAssertEqual(p.has(v["iso"] as? String), v["has"] as? Bool, "\(v)") }
        XCTAssertFalse(p.has(nil))
    }

    func testEstimates() throws {
        let p = try planner()
        for v in try vectors()["estimates"] as! [[String: Any]] {
            let msg = "\(v["iso"]!) \(v["days"]!) \(v["travellers"]!)"
            let plan = try XCTUnwrap(p.forCountry(v["iso"] as! String, days: (v["days"] as! NSNumber).intValue))
            let e = TripPlanner.totalEstimate(plan, travellers: (v["travellers"] as! NSNumber).intValue)
            XCTAssertEqual(e.perDayUsd, d(v["perDayUsd"]), accuracy: 1e-9, msg); XCTAssertEqual(e.totalUsd, d(v["totalUsd"]), accuracy: 1e-9, msg)
            XCTAssertEqual(e.travellers, (v["usedTravellers"] as! NSNumber).intValue, msg)
            costMatches(e.byGroup, v["byGroup"] as! [String: Any], msg); costMatches(TripPlanner.perPerson(plan), v["perPerson"] as! [String: Any], msg)
        }
    }

    func testConvert() throws {
        for v in try vectors()["convert"] as! [[String: Any]] {
            let rates = (v["rates"] as! [String: Any]).mapValues { d($0) }
            let got = TripPlanner.convert(d(v["usd"]), to: v["to"] as! String, rates: rates)
            if v["result"] is NSNull { XCTAssertNil(got, "\(v)") } else { XCTAssertEqual(try XCTUnwrap(got, "\(v)"), d(v["result"]), accuracy: 1e-9, "\(v)") }
        }
    }

    func testAiRequestText() throws {
        for v in try vectors()["aiRequest"] as! [[String: Any]] {
            XCTAssertEqual(TripPlanner.aiRequest(iso: v["iso"] as! String, countryName: v["name"] as! String, days: (v["days"] as! NSNumber).intValue, travellers: (v["travellers"] as! NSNumber).intValue,
                                                 tripType: v["tripType"] as! String, budget: v["budget"] as! String), v["text"] as? String)
        }
    }

    func testPlanTextIsTheSameAsAndroid() throws {
        let p = try planner()
        for v in try vectors()["planText"] as! [[String: Any]] {
            let plan = try XCTUnwrap(p.forCountry(v["iso"] as! String, days: (v["days"] as! NSNumber).intValue))
            XCTAssertEqual(PlanText.render(plan, travellers: (v["travellers"] as! NSNumber).intValue, usd: usd), v["text"] as? String, "\(v["iso"]!)")
        }
    }

    func testSavedPlansStoreAgreesWithAndroid() throws {
        let s = try vectors()["store"] as! [String: Any]
        let want = (s["list"] as! [[String: Any]]).map { o in
            SavedPlan(id: (o["id"] as! NSNumber).int64Value, country: o["country"] as! String, title: o["title"] as! String, days: (o["days"] as! NSNumber).intValue, travellers: (o["travellers"] as! NSNumber).intValue,
                      ai: o["ai"] as! Bool, text: o["text"] as! String, savedAt: (o["savedAt"] as! NSNumber).int64Value) }
        XCTAssertEqual(PlannerStore.decode(s["encoded"] as? String), want)            // Android's own text opens here
        XCTAssertEqual(PlannerStore.decode(PlannerStore.encode(want)), want)
        for g in s["garbage"] as! [[String: Any]] { XCTAssertEqual(PlannerStore.decode(g["text"] as? String).count, (g["count"] as! NSNumber).intValue, "\(g)") }
        XCTAssertTrue(PlannerStore.decode(nil).isEmpty)
    }

    func testListRules() {
        func sp(_ id: Int64, _ t: String = "x") -> SavedPlan { SavedPlan(id: id, country: "fr", title: "France 3 days", days: 3, travellers: 2, ai: false, text: t, savedAt: 1000) }
        let two = PlannerStore.add(PlannerStore.add([], sp(0, "a")), sp(0, "b"))
        XCTAssertEqual(two.count, 2); XCTAssertEqual(Set(two.map { $0.id }).count, 2); XCTAssertEqual(two[0].text, "b")
        XCTAssertEqual(PlannerStore.delete(two, two[0].id).count, 1)
        var big: [SavedPlan] = []; for _ in 0..<60 { big = PlannerStore.add(big, sp(0)) }
        XCTAssertEqual(big.count, PlannerStore.max)
    }
}
