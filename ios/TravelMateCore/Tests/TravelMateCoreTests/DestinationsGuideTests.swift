import XCTest
@testable import TravelMateCore

/// Android DestinationsTest cases that the shared vectors do not cover: the optional guide, photo credits, accented search.
final class DestinationsGuideTests: XCTestCase {
    private var assets: URL { var u = URL(fileURLWithPath: #filePath); for _ in 0..<5 { u.deleteLastPathComponent() }; return u.appendingPathComponent("app/src/main/assets/destinations") }
    private func all() throws -> [Destination] { Destinations.parse(try String(contentsOf: assets.appendingPathComponent("destinations.json"), encoding: .utf8)) }

    func testLoadsEveryDestinationWithGuideAndCredit() throws {
        let all = try all()
        XCTAssertEqual(all.count, 102)
        XCTAssertEqual(Set(all.map { $0.id }).count, all.count)
        XCTAssertEqual(all.filter { $0.image.isEmpty }.count, 13)
        for d in all {
            if d.image.isEmpty { continue }
            let unsplash = d.image.hasPrefix("https://images.unsplash.com/")
            let commons = d.image.hasPrefix("https://commons.wikimedia.org/wiki/File:") && !d.photoCredit.trimmingCharacters(in: .whitespaces).isEmpty
            XCTAssertTrue(unsplash || commons, d.id)
        }
        XCTAssertGreaterThan(all.filter { !$0.photoCredit.isEmpty }.count, 0)
    }

    func testGuidesAreComplete() throws {
        let withGuide = try all().filter { !$0.guide.isEmpty }
        XCTAssertGreaterThanOrEqual(withGuide.count, 8)
        for s in withGuide {
            let g = s.guide
            XCTAssertTrue(!g.bestDays.isEmpty && g.highlights.count >= 3 && !g.routes.isEmpty && !g.bookAhead.isEmpty, s.id)
            XCTAssertTrue(!g.budget.isEmpty && !g.gettingAround.isEmpty && g.food.count >= 3, s.id)
            XCTAssertTrue(g.itinerary.count >= 3 && g.itinerary.allSatisfy { $0.text.utf16.count > 30 }, s.id)
            let text = (g.highlights + g.routes + g.bookAhead + g.food + [g.budget, g.gettingAround] + g.itinerary.map { $0.text }).joined(separator: " ")
            XCTAssertNil(text.range(of: "[$€£]\\s?[0-9]", options: .regularExpression), "price in \(s.id)")
        }
    }

    func testGuideParsingSurvivesGarbage() {
        let l = Destinations.parse(#"""
        [{"id":"a","name":"A","country":"X","photoCredit":" Jane, CC BY ","guide":{"bestDays":" 3 days ","highlights":["one"," ","two"],"itinerary":[{"title":"Day 1","text":"Walk"},{"title":"x","text":""},5],"food":"nope"}},
         {"id":"b","name":"B","country":"X","guide":5}]
        """#)
        let a = l.first { $0.id == "a" }!, b = l.first { $0.id == "b" }!
        XCTAssertEqual(a.photoCredit, "Jane, CC BY"); XCTAssertEqual(a.guide.bestDays, "3 days"); XCTAssertEqual(a.guide.highlights, ["one", "two"])
        XCTAssertEqual(a.guide.itinerary, [GuideDay(title: "Day 1", text: "Walk")]); XCTAssertTrue(a.guide.food.isEmpty); XCTAssertFalse(a.guide.isEmpty)
        XCTAssertTrue(b.guide.isEmpty); XCTAssertEqual(b.photoCredit, "")
    }

    func testSearchFindsAccentedNamesWithPlainLetters() throws {
        let all = try all()
        func has(_ q: String, _ id: String) -> Bool { Destinations.search(all, q).contains { $0.id == id } }
        XCTAssertTrue(has("kitzbuhel", "austrian-alps")); XCTAssertTrue(has("Kitzbühel", "austrian-alps"))
        XCTAssertTrue(has("hillerod", "denmark-frederiksborg-castle")); XCTAssertTrue(has("Hillerød", "denmark-frederiksborg-castle"))
        XCTAssertTrue(has("bessastadir", "iceland-retreat-bessastadir")); XCTAssertTrue(has("reykjavik", "iceland-retreat-bessastadir"))
        XCTAssertTrue(has("krakow wilanow", "poland-wawel-royal-castle")); XCTAssertTrue(has("hue", "imperial-city-hue"))
        XCTAssertEqual(Destinations.fold("Hillerød"), "hillerod"); XCTAssertEqual(Destinations.fold("Topkapı"), "topkapi")
    }

    func testPlannerAndContinentsForNewPlaces() throws {
        let all = try all()
        XCTAssertEqual(Destinations.plannerIso(all.first { $0.id == "paris" }!), "fr")
        XCTAssertNil(Destinations.plannerIso(all.first { $0.countryCode == "BT" }!))
        XCTAssertGreaterThanOrEqual(all.filter { Destinations.plannerIso($0) != nil }.count, 35)
        XCTAssertEqual(all.count, Destinations.continents.reduce(0) { $0 + Destinations.inContinent(all, $1).count })
    }
}
