import XCTest
import TravelMateCore
@testable import TravelMate

final class PlacesStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private let hanoi = LatLon(21.0285, 105.8542)

    func testPlacesSurviveRestartAndOnlyOneIsMain() {
        let d = dir(); let s = PlacesStore(directory: d)
        XCTAssertTrue(s.add(name: "Hotel A", at: hanoi, kind: "hotel", primary: true)); XCTAssertTrue(s.add(name: "Hotel B", at: LatLon(21.03, 105.85), kind: "hotel", primary: true))
        let again = PlacesStore(directory: d)
        XCTAssertEqual(again.pins.map { $0.name }, ["Hotel A", "Hotel B"]); XCTAssertEqual(again.pins.filter { $0.home }.map { $0.name }, ["Hotel B"])
        XCTAssertEqual(SafePlaces.choose(again.safePlaces, here: hanoi)?.name, "Hotel B")                    // the main place wins over the nearest
    }

    func testBadPlacesAreRefused() {
        let s = PlacesStore(directory: dir())
        XCTAssertFalse(s.add(name: "  ", at: hanoi, kind: "hotel")); XCTAssertFalse(s.add(name: "x", at: LatLon(95, 0), kind: "hotel")); XCTAssertFalse(s.add(name: "x", at: hanoi, kind: "castle"))
        XCTAssertTrue(s.pins.isEmpty)
    }

    func testTrailRecordsOnlyRealMovementAndKeepsItsLimit() {
        let s = PlacesStore(directory: dir())
        XCTAssertTrue(s.record(hanoi, accuracyM: 5)); XCTAssertFalse(s.record(LatLon(21.02851, 105.8542), accuracyM: 5))      // 1 metre: not worth keeping
        XCTAssertFalse(s.record(LatLon(21.0300, 105.8542), accuracyM: 80))                                                  // a poor fix is not trusted
        XCTAssertTrue(s.record(LatLon(21.0300, 105.8542), accuracyM: 10)); XCTAssertEqual(s.crumbs.count, 2)
        let d = dir(); let big = PlacesStore(directory: d)
        for i in 0..<(Trail.maxPoints + 50) { big.record(LatLon(10 + Double(i) * 0.001, 20), accuracyM: 5) }
        XCTAssertEqual(big.crumbs.count, Trail.maxPoints); XCTAssertEqual(PlacesStore(directory: d).crumbs.count, Trail.maxPoints)
    }

    func testSavedRouteSurvivesRestartAndCanBeForgotten() throws {
        let d = dir(); let s = PlacesStore(directory: d)
        let r = Route(name: "To hotel", mode: Routing.walk, distanceM: 500, durationS: 400, points: [hanoi, LatLon(21.03, 105.85)], steps: [RouteStep(text: "Start", distanceM: 500, at: hanoi)], savedAt: 1)
        s.saveRoute(r); XCTAssertEqual(PlacesStore(directory: d).route, r)
        s.saveRoute(nil); XCTAssertNil(PlacesStore(directory: d).route)
    }

    func testPlacesTravelInBackupsBothWays() throws {
        let a = Stores(root: dir(), decoy: false), b = Stores(root: dir(), decoy: false)
        a.places.add(name: "Hotel Lotus", at: hanoi, kind: "hotel", note: "near the lake", primary: true)
        let blob = try BackupService.export(a, password: "a long password")
        XCTAssertEqual(try BackupService.check(blob, password: "a long password").first(where: { $0.0 == "Places" })?.1, 1)
        try BackupService.restore(blob, password: "a long password", into: b)
        XCTAssertEqual(b.places.pins.first?.name, "Hotel Lotus"); XCTAssertEqual(b.places.pins.first?.home, true); XCTAssertEqual(b.places.pins.first?.note, "near the lake")
    }
}
