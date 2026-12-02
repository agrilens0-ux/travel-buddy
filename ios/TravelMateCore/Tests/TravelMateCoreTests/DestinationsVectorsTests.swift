import XCTest
@testable import TravelMateCore

final class DestinationsVectorsTests: XCTestCase {
    private var root: URL { var u = URL(fileURLWithPath: #filePath); for _ in 0..<5 { u.deleteLastPathComponent() }; return u }
    private func vectors() throws -> [String: Any] {
        try JSONSerialization.jsonObject(with: Data(contentsOf: root.appendingPathComponent("docs/ios/destinations-vectors.json"))) as! [String: Any]
    }
    private func assetText(_ name: String) throws -> String {
        try String(contentsOf: root.appendingPathComponent("app/src/main/assets/destinations/\(name)"), encoding: .utf8)
    }
    private func all() throws -> [Destination] { Destinations.parse(try assetText("destinations.json")) }
    private func ids(_ l: [Destination]) -> [String] { l.map { $0.id } }

    func testOrderAndSearch() throws {
        let j = try vectors(), all = try all()
        XCTAssertEqual(ids(all), j["order"] as! [String])
        for v in j["search"] as! [[String: Any]] { XCTAssertEqual(ids(Destinations.search(all, v["query"] as! String)), v["ids"] as! [String], "search '\(v["query"]!)'") }
        XCTAssertEqual(ids(Destinations.ordered(all.reversed())), ids(all))
    }

    func testSeasonsAndMonths() throws {
        let j = try vectors(), all = try all()
        for v in j["bestIn"] as! [[String: Any]] {
            let m = (v["month"] as! NSNumber).intValue
            XCTAssertEqual(ids(Destinations.bestIn(all, m)), v["ids"] as! [String], "month \(m)")
            XCTAssertEqual(Destinations.monthName(m), v["name"] as! String)
        }
        for v in j["months"] as! [[String: Any]] { XCTAssertEqual(Destinations.monthNumber(v["text"] as! String), (v["month"] as? NSNumber)?.intValue, "'\(v["text"]!)'") }
    }

    func testLabelsContinentsAndPlanner() throws {
        let j = try vectors(), all = try all()
        for v in j["labels"] as! [[String: Any]] {
            let id = v["id"] as! String
            let d = try XCTUnwrap(Destinations.byId(all, id), id)
            XCTAssertEqual(d.months, (v["months"] as! [NSNumber]).map { $0.intValue }, id)
            XCTAssertEqual(Destinations.bestLabel(d), v["label"] as! String, id)
            XCTAssertEqual(Destinations.continent(d.countryCode), v["continent"] as! String, id)
            XCTAssertEqual(Destinations.plannerIso(d), v["plannerIso"] as? String, id)
        }
        XCTAssertEqual(ids(all.filter { $0.isIndia }), j["india"] as! [String])
    }

    func testMoodsAndCombined() throws {
        let j = try vectors(), all = try all()
        let moods = Destinations.parseMoods(try assetText("moods.json"))
        let list = j["moodList"] as! [[String: Any]]
        XCTAssertEqual(moods.map { $0.id }, list.map { $0["id"] as! String })
        XCTAssertEqual(moods.map { $0.label }, list.map { $0["label"] as! String })
        XCTAssertEqual(moods.map { $0.description }, list.map { $0["description"] as! String })
        for v in j["moods"] as! [[String: Any]] { XCTAssertEqual(ids(Destinations.byMood(all, v["mood"] as! String)), v["ids"] as! [String], "mood \(v["mood"]!)") }
        for v in j["combined"] as! [[String: Any]] {
            XCTAssertEqual(ids(Destinations.browse(all, filter: .india, month: 12, mood: "culture")), v["ids"] as! [String], v["note"] as! String)
        }
    }

    func testEveryPlaceHasKnownMoodsAndMonths() throws {
        let all = try all(), known = Set(Destinations.parseMoods(try assetText("moods.json")).map { $0.id })
        XCTAssertFalse(all.isEmpty)
        for d in all {
            XCTAssertFalse(d.months.isEmpty, d.id); XCTAssertTrue(d.moods.allSatisfy { known.contains($0) }, d.id)
            XCTAssertNotEqual(Destinations.continent(d.countryCode), "Other", d.id)
        }
        for m in 1...12 { XCTAssertFalse(Destinations.monthNote(m).isEmpty) }
    }

    func testFilterTagsAndCombos() throws {
        let j = try vectors(), tagged = Destinations.withTags(try all(), Destinations.parseTags(try assetText("destination-tags.json")))
        for v in j["filterTags"] as! [[String: Any]] {
            let id = v["id"] as! String, d = try XCTUnwrap(Destinations.byId(tagged, id), id)
            XCTAssertEqual(Destinations.travelTypes(d).map { $0.rawValue }.sorted(), v["travel"] as! [String], id)
            XCTAssertEqual(Destinations.experiences(d).map { $0.rawValue }.sorted(), v["experience"] as! [String], id)
            XCTAssertEqual(Destinations.budgetBands(d.guide.budget).map { $0.rawValue }.sorted(), v["budget"] as! [String], id)
            XCTAssertEqual(Destinations.stays(d.guide.bestDays).map { $0.rawValue }.sorted(), v["stay"] as! [String], id)
            XCTAssertEqual(Destinations.stayLabel(d.guide.bestDays), v["stayLabel"] as! String, id)
        }
        for v in j["filterCombos"] as! [[String: Any]] {
            let f = Destinations.PlaceFilter.fromJson(String(decoding: try JSONSerialization.data(withJSONObject: v["filter"]!), as: UTF8.self))
            let now = (v["nowMonth"] as? NSNumber)?.intValue ?? 1
            XCTAssertEqual(ids(Destinations.browse(tagged, f, nowMonth: now)), v["ids"] as! [String], v["note"] as! String)
            XCTAssertEqual(Destinations.PlaceFilter.fromJson(f.toJson()), f)
        }
        XCTAssertEqual(Destinations.PlaceFilter.fromJson("junk"), Destinations.PlaceFilter())
    }

    func testBrowseCombinesAndSurvivesGarbage() throws {
        let all = try all()
        XCTAssertEqual(ids(Destinations.browse(all, filter: .all, month: 1)), ids(all))
        XCTAssertTrue(Destinations.browse(all, filter: .all, month: 1, onlyIds: []).isEmpty)
        XCTAssertTrue(Destinations.browse(all, filter: .all, month: 1, mood: "nosuchmood").isEmpty)
        XCTAssertEqual(ids(Destinations.browse(all, filter: .india, month: 1, onlyIds: ["paris", "udaipur", "nope"])), ["udaipur"])
        XCTAssertTrue(Destinations.parse("not json").isEmpty); XCTAssertTrue(Destinations.parse("{}").isEmpty)
        let l = Destinations.parse(#"[{"id":"a"},{"id":"b","name":"B","country":"Fr","countryCode":"fr","months":["March","bogus","December"]},5]"#)
        XCTAssertEqual(l.count, 1); XCTAssertEqual(l[0].months, [3, 12]); XCTAssertEqual(l[0].countryCode, "FR")
        XCTAssertEqual(Destinations.wishlistShareText([]), ""); XCTAssertEqual(Destinations.wishlistShareText(["Paris", "Udaipur"]), "My travel wishlist:\n- Paris\n- Udaipur")
        XCTAssertTrue(Destinations.shareText(try XCTUnwrap(Destinations.byId(all, "paris"))).contains("Best time to go: Apr to Jun, Sep to Nov"))
    }
}
