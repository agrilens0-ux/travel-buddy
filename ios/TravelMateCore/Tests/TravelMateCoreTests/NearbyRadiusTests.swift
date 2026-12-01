import XCTest
@testable import TravelMateCore

/// The cases of Android's NearbyRadiusTest: the 5 km search (query size, timeouts, caps, merging, busy replies) and the Take me back switch.
final class NearbyRadiusTests: XCTestCase {
    private func place(_ id: Int64, _ cat: String, _ dLat: Double) -> Place { Place(id: id, name: "p\(id)", category: cat, lat: 10.0 + dLat, lon: 106.0, extra: "", savedAt: 0) }

    func testSmallRadiiKeepTheOriginalQuery() {
        for r in [500, 1000, 2000] {
            let q = Nearby.query(lat: 10, lon: 106, radiusM: r)
            XCTAssertTrue(q.hasPrefix("[out:json][timeout:25];("), q); XCTAssertTrue(q.hasSuffix(";out center body 300;"), q)
            XCTAssertFalse(q.contains("maxsize"))
        }
    }

    func testFiveKmGetsMoreTimeRoomAndRows() {
        let q = Nearby.query(lat: 10, lon: 106, radiusM: 5000)
        XCTAssertTrue(q.hasPrefix("[out:json][timeout:60][maxsize:268435456];("), q)
        XCTAssertTrue(q.contains("(around:5000,10.00000,106.00000)")); XCTAssertTrue(q.hasSuffix(";out center body 1500;"))
        XCTAssertGreaterThan(Nearby.readTimeoutMs(5000), Nearby.readTimeoutMs(1000))
        XCTAssertEqual(Nearby.readTimeoutMs(1000), 15_000); XCTAssertEqual(Nearby.readTimeoutMs(2000), 25_000); XCTAssertEqual(Nearby.readTimeoutMs(3000), 45_000)
    }

    func testCapKeepsTheNearestOfEachKindAndSortsByDistance() {
        let food = (1...300).map { place(Int64($0), Nearby.FOOD, Double($0) * 0.0001) }
        let police = [place(1000, Nearby.POLICE, 0.05), place(1001, Nearby.POLICE, 0.001)]
        let out = Nearby.capNearest(Array(food.reversed()) + police, lat: 10, lon: 106)
        XCTAssertEqual(out.count, 250 + 2); XCTAssertEqual(out.filter { $0.category == Nearby.FOOD }.count, 250)
        XCTAssertTrue(out.allSatisfy { !(251...300).contains($0.id) }, "the 50 farthest food places are dropped")
        XCTAssertEqual(out.map { $0.id }, JText.stableSorted(out) { abs($0.lat - 10) < abs($1.lat - 10) }.map { $0.id })
        let i = out.firstIndex { $0.id == 1001 }!
        XCTAssertTrue((9...11).contains(i), "the near police station sits among the first food places, was \(i)")
    }

    func testMergeCountsAPlaceOnceAndNewerWins() {
        func named(_ l: [Place], _ n: String) -> [Place] { l.map { var p = $0; p.name = n; return p } }
        let old = named([place(1, Nearby.FOOD, 0), place(2, Nearby.FOOD, 0.001)], "old")
        let new = named([place(2, Nearby.FOOD, 0.001), place(3, Nearby.BAR, 0.002)], "new")
        let m = Nearby.merge(old, new)
        XCTAssertEqual(Set(m.map { $0.id }), [1, 2, 3]); XCTAssertEqual(m.count, 3); XCTAssertEqual(m.first { $0.id == 2 }!.name, "new")
    }

    func testRadiusAndCountText() {
        XCTAssertEqual(Nearby.radiusText(500), "500 m"); XCTAssertEqual(Nearby.radiusText(1000), "1 km"); XCTAssertEqual(Nearby.radiusText(5000), "5 km"); XCTAssertEqual(Nearby.radiusText(2500), "2.5 km")
        XCTAssertEqual(Nearby.countsText([place(1, Nearby.FOOD, 0), place(2, Nearby.FOOD, 0), place(3, Nearby.BAR, 0)]), "Food 2, Bars and pubs 1")
        XCTAssertEqual(Nearby.countsText([]), "")
    }

    func testBusyRemarkIsRecognisedOnlyWhenNothingCameBack() {
        XCTAssertTrue(Nearby.isBusyReply(#"{"elements":[],"remark":"runtime error: Query timed out in \"query\" at line 3 after 26 seconds."}"#))
        XCTAssertTrue(Nearby.isBusyReply(#"{"elements":[],"remark":"runtime error: Query ran out of memory"}"#))
        XCTAssertFalse(Nearby.isBusyReply(#"{"elements":[{"type":"node","id":1}],"remark":"runtime error: Query timed out"}"#), "some data came back, use it")
        XCTAssertFalse(Nearby.isBusyReply(#"{"elements":[]}"#)); XCTAssertFalse(Nearby.isBusyReply("not json"))
    }

    func testTakeMeBackOffStopsEverything() {
        let on = BackState(enabled: true, recording: true, retrace: true)
        XCTAssertTrue(on.liveGps); XCTAssertTrue(on.mayRecord)
        let off = on.turnedOff()
        XCTAssertFalse(off.liveGps); XCTAssertFalse(off.mayRecord); XCTAssertFalse(off.retrace); XCTAssertFalse(off.recording)
        let back = off.turnedOn()
        XCTAssertTrue(back.liveGps); XCTAssertFalse(back.mayRecord, "breadcrumbs stay off until the user asks")
        XCTAssertFalse(BackState(enabled: false, recording: true).mayRecord)
    }
}
