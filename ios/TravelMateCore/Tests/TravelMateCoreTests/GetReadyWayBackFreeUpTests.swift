import XCTest
@testable import TravelMateCore

/// Mirrors the Android GetReadyWayBackFreeUpTest (GetReadyTest, WayBackTest, FreeUpTest) for the Swift ports.
final class GetReadyTests: XCTestCase {
    let hanoi = LatLon(21.0285, 105.8542)

    func testPlanListsMissingThingsOnly() {
        let all = GetReady.plan(tripName: "Vietnam", country: "vn", havePacks: [], haveAreaNames: [], hotel: hanoi, airport: nil, wayBackKm: 5)
        XCTAssertEqual(all.map { $0.key }, ["lang-vi", "map-core", "map-wide"])
        let some = GetReady.plan(tripName: "Vietnam", country: "vn", havePacks: ["vi"], haveAreaNames: [GetReady.coreName("Vietnam")], hotel: hanoi, airport: nil, wayBackKm: 5, haveWorld: true)
        XCTAssertEqual(some.map { $0.key }, ["map-wide"])
    }

    func testNoHotelMeansNoHotelMaps() {
        let l = GetReady.plan(tripName: "Vietnam", country: "vn", havePacks: [], haveAreaNames: [], hotel: nil, airport: nil, wayBackKm: 5, haveWorld: true)
        XCTAssertEqual(l.map { $0.key }, ["lang-vi"])
    }

    func testAirportFarFromHotelGetsItsOwnMap() {
        let air = LatLon(21.2212, 105.8072)
        XCTAssertTrue(GetReady.plan(tripName: "V", country: "vn", havePacks: ["vi"], haveAreaNames: [], hotel: hanoi, airport: air, wayBackKm: 5, haveWorld: true).contains { $0.key == "map-airport" })
        XCTAssertFalse(GetReady.plan(tripName: "V", country: "vn", havePacks: ["vi"], haveAreaNames: [], hotel: hanoi, airport: LatLon(21.03, 105.855), wayBackKm: 5, haveWorld: true).contains { $0.key == "map-airport" })
    }

    func testEveryMapDownloadStaysInsideTheProviderRules() {
        for km in WayBack.choices {
            for it in GetReady.plan(tripName: "V", country: "vn", havePacks: [], haveAreaNames: [], hotel: hanoi, airport: LatLon(21.2, 105.8), wayBackKm: km) {
                guard let m = it.map else { continue }
                XCTAssertLessThanOrEqual(m.tiles, MapMath.safeTileLimit, "\(m.name) \(m.tiles)")
                XCTAssertLessThanOrEqual(m.estBytes, MapMath.maxBytes)
            }
        }
    }

    func testWideAreaReachesTenKmBeyondTheAlertButNeverUnder40() {
        XCTAssertEqual(GetReady.wideRadiusKm(5), 40); XCTAssertEqual(GetReady.wideRadiusKm(30), 40); XCTAssertEqual(GetReady.wideRadiusKm(0), 40)
        let w = GetReady.wideArea("w", lat: 21.0, lon: 105.0, radiusKm: 40)
        XCTAssertTrue((8...GetReady.wideMaxZoom).contains(w.maxZoom))
        let b = w.box     // west, south, east, north
        XCTAssertTrue(WayBack.inside([b[1], b[0], b[3], b[2]], lat: 21.0 + 30 / 111.32, lon: 105.0))
    }

    func testSizeLineIsHonest() {
        XCTAssertEqual(GetReady.sizeLine([]), "Nothing to download.")
        XCTAssertTrue(GetReady.sizeLine(GetReady.plan(tripName: "V", country: "vn", havePacks: [], haveAreaNames: [], hotel: hanoi, airport: nil, wayBackKm: 5)).contains("map downloads"))
    }

    func testOverallProgressIsWeightedAndFailuresDoNotCount() {
        let items = GetReady.plan(tripName: "V", country: "vn", havePacks: [], haveAreaNames: [], hotel: hanoi, airport: nil, wayBackKm: 5, haveWorld: true)
        let s0 = items.map { GetReady.ItemState($0) }
        XCTAssertEqual(GetReady.percent(s0), 0)
        var lang = s0[0]; lang.status = .done
        let p = GetReady.percent([lang] + s0.dropFirst())
        XCTAssertTrue((1...99).contains(p))
        var failed = lang; failed.status = .failed
        XCTAssertEqual(GetReady.percent([failed] + s0.dropFirst()), 0)
        let done = s0.map { s -> GetReady.ItemState in var x = s; x.status = .done; return x }
        XCTAssertEqual(GetReady.percent(done), 100); XCTAssertTrue(GetReady.allGood(done)); XCTAssertTrue(GetReady.finished(done))
        XCTAssertFalse(GetReady.finished(s0))
        var running = s0[0]; running.status = .running; running.doneBytes = GetReady.langPackBytes * 10
        XCTAssertLessThan(running.fraction, 1)
    }

    func testBlockedRules() {
        XCTAssertNotNil(GetReady.blocked(wifiOnly: true, online: true, unmetered: false, freeBytes: 10 << 30, needBytes: 1 << 20))
        XCTAssertNil(GetReady.blocked(wifiOnly: false, online: true, unmetered: false, freeBytes: 10 << 30, needBytes: 1 << 20))
        XCTAssertNotNil(GetReady.blocked(wifiOnly: false, online: false, unmetered: false, freeBytes: 10 << 30, needBytes: 1 << 20))
        XCTAssertNotNil(GetReady.blocked(wifiOnly: false, online: true, unmetered: true, freeBytes: 50 << 20, needBytes: 100 << 20))
    }
}

final class WayBackTests: XCTestCase {
    let hotel = LatLon(21.0285, 105.8542)
    let far = LatLon(21.0285 + 30 / 111.32, 105.8542)
    let near = LatLon(21.03, 105.855)

    func testAlertsOnlyWhenOfflineAndFar() {
        XCTAssertTrue(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: far, accuracyM: 20, fixAgeMs: 1000).alert)
        XCTAssertFalse(WayBack.check(online: true, thresholdKm: 5, hotel: hotel, here: far, accuracyM: 20, fixAgeMs: 1000).alert)
        XCTAssertFalse(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: near, accuracyM: 20, fixAgeMs: 1000).alert)
        XCTAssertFalse(WayBack.check(online: false, thresholdKm: 0, hotel: hotel, here: far, accuracyM: 20, fixAgeMs: 1000).alert)
        XCTAssertFalse(WayBack.check(online: false, thresholdKm: 5, hotel: nil, here: far, accuracyM: 20, fixAgeMs: 1000).alert)
        XCTAssertFalse(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: nil, accuracyM: nil, fixAgeMs: 0).alert)
        XCTAssertFalse(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: far, accuracyM: 20, fixAgeMs: WayBack.maxFixAgeMs + 1).alert)
    }

    func testRoughPositionCannotCauseAFalseAlarm() {
        let justOver = LatLon(21.0285 + 5.2 / 111.32, 105.8542)
        XCTAssertTrue(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: justOver, accuracyM: 10, fixAgeMs: 0).alert)
        XCTAssertFalse(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: justOver, accuracyM: 400, fixAgeMs: 0).alert)
    }

    func testThresholdChoicesAndLater() {
        XCTAssertEqual(WayBack.choices, [0, 2, 5, 10, 30]); XCTAssertEqual(WayBack.defaultKm, 5)
        let twenty = LatLon(21.0285 + 20 / 111.32, 105.8542)
        XCTAssertFalse(WayBack.check(online: false, thresholdKm: 30, hotel: hotel, here: twenty, accuracyM: 5, fixAgeMs: 0).alert)
        XCTAssertTrue(WayBack.check(online: false, thresholdKm: 10, hotel: hotel, here: twenty, accuracyM: 5, fixAgeMs: 0).alert)
        XCTAssertFalse(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: far, accuracyM: 5, fixAgeMs: 0, quietUntilMs: 100, nowMs: 50).alert)
        XCTAssertTrue(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: far, accuracyM: 5, fixAgeMs: 0, quietUntilMs: 100, nowMs: 150).alert)
    }

    func testArrivedStopsWatching() {
        XCTAssertTrue(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: LatLon(21.0286, 105.8543), accuracyM: 5, fixAgeMs: 0).arrived)
        XCTAssertFalse(WayBack.check(online: false, thresholdKm: 5, hotel: hotel, here: far, accuracyM: 5, fixAgeMs: 0).arrived)
    }

    func testTextsAreCalmAndPlain() {
        XCTAssertEqual(WayBack.bannerText(30_000), "You are 30 km from your hotel. Open the way back")
        XCTAssertEqual(WayBack.bannerText(5200), "You are 5.2 km from your hotel. Open the way back")
        XCTAssertEqual(WayBack.distanceText(448), "450 m")
        XCTAssertTrue(WayBack.coverageText(hereCovered: false, hotelCovered: true, online: false).contains("blank"))
        XCTAssertTrue(WayBack.coverageText(hereCovered: true, hotelCovered: true, online: false).hasPrefix("Map saved"))
        XCTAssertEqual(WayBack.label(0), "Off"); XCTAssertEqual(WayBack.label(10), "10 km")
    }

    func testFitBoxShowsBothPointsWithMargin() {
        let b = WayBack.fitBox(hotel: hotel, here: far)
        XCTAssertTrue(b[0] < hotel.lat && b[2] > far.lat); XCTAssertTrue(b[3] > b[1])
        let same = WayBack.fitBox(hotel: hotel, here: hotel)
        XCTAssertTrue(same[2] - same[0] > 0.003)
        let only = WayBack.fitBox(hotel: hotel, here: nil)
        XCTAssertTrue(only[0] < hotel.lat && only[2] > hotel.lat)
    }

    func testPlainDrawingKeepsEverythingInside() {
        let pts = [hotel, far, LatLon(21.1, 105.9)]
        let scale = WayBack.scaleFor(pts, centre: hotel, size: 100)
        for (x, y) in WayBack.project(pts, centre: hotel, metersPerUnit: scale, size: 100) { XCTAssertTrue((0.0...100.0).contains(x) && (0.0...100.0).contains(y), "\(x),\(y)") }
        let h = WayBack.project([hotel], centre: hotel, metersPerUnit: scale, size: 100)[0]
        XCTAssertEqual(h.0, 50, accuracy: 0.001); XCTAssertEqual(h.1, 50, accuracy: 0.001)
        XCTAssertLessThan(WayBack.project([far], centre: hotel, metersPerUnit: scale, size: 100)[0].1, 50)
    }

    func testWayBackSettingRoundTripsThroughTheBackupAndRefusesBadValues() throws {
        var f = BackupFile()
        f.setWayBackKm(10)
        let back = try BackupFile.parse(try f.toJSON())
        XCTAssertEqual(back.wayBackKm(), 10)
        var g = back; g.setWayBackKm(7); XCTAssertNil(g.wayBackKm())
        g.setWayBackKm(nil); XCTAssertNil(g.wayBackKm())
    }

    func testThinKeepsEnds() {
        let t = (0..<1000).map { LatLon(Double($0) / 1000, 0) }
        let th = WayBack.thin(t, max: 100)
        XCTAssertEqual(th.count, 100); XCTAssertEqual(th.first, t.first); XCTAssertEqual(th.last, t.last)
        XCTAssertEqual(WayBack.thin(Array(t.prefix(5)), max: 100).count, 5)
    }
}

final class FreeUpTests: XCTestCase {
    func d(_ y: Int, _ m: Int, _ dd: Int) -> Int64 { CDate.make(y, m, dd) }
    var today: Int64 { d(2026, 12, 20) }
    func trip(_ id: String, _ country: String, _ s: Int64?, _ e: Int64?, archived: Bool = false) -> Trip { Trip(id: id, name: id, country: country, startDay: s, endDay: e, archived: archived) }
    func pack(_ id: String, _ country: String, langs: [String] = [], areas: [PackArea] = [], lat: Double? = nil, lon: Double? = nil, speech: [String] = []) -> TripPackage {
        TripPackage(tripId: id, country: country, langs: langs, speech: speech, areas: areas, routeBytes: 0, anchorLat: lat, anchorLon: lon)
    }
    var vn: Trip { trip("vn", "vn", d(2026, 12, 1), d(2026, 12, 10)) }
    var vnPack: TripPackage { pack("vn", "vn", langs: ["vi"], areas: [PackArea(name: "vn core", bytes: 20_000_000, box: [21.0, 105.8, 21.05, 105.9]), PackArea(name: "vn wide", bytes: 15_000_000, box: [20.6, 105.4, 21.4, 106.3])]) }

    func testFinishedWhenEndPassedOrBackHome() {
        XCTAssertTrue(FreeUp.tripFinished(vn, today: today, homeCountry: "in", networkSaysHome: false))
        let running = trip("x", "vn", d(2026, 12, 18), d(2026, 12, 25))
        XCTAssertFalse(FreeUp.tripFinished(running, today: today, homeCountry: "in", networkSaysHome: false))
        XCTAssertTrue(FreeUp.tripFinished(running, today: today, homeCountry: "in", networkSaysHome: true))
        XCTAssertFalse(FreeUp.tripFinished(trip("x", "vn", d(2026, 12, 28), d(2026, 12, 30)), today: today, homeCountry: "in", networkSaysHome: true))
        XCTAssertFalse(FreeUp.tripFinished(running, today: today, homeCountry: "", networkSaysHome: true))
        XCTAssertFalse(FreeUp.tripFinished(trip("x", "in", d(2026, 12, 1), d(2026, 12, 10)), today: today, homeCountry: "in", networkSaysHome: false))
        XCTAssertTrue(FreeUp.tripFinished(trip("x", "vn", nil, nil, archived: true), today: today, homeCountry: "in", networkSaysHome: false))
        XCTAssertFalse(FreeUp.tripFinished(trip("x", "", d(2026, 12, 1), d(2026, 12, 10)), today: today, homeCountry: "in", networkSaysHome: false))
    }

    func testPlanListsOnlyWhatGetReadyDownloaded() {
        let p = FreeUp.plan(vn, packages: [vnPack], trips: [vn], today: today, homeCountry: "in", networkSaysHome: false, sizeOfLang: { _ in 45_000_000 })
        XCTAssertEqual(p.items.count, 3); XCTAssertEqual(p.bytes, 80_000_000)
        XCTAssertTrue(FreeUp.question(p).contains("Vietnam"))
        XCTAssertTrue(FreeUp.title(p).hasPrefix("Welcome home. Free up"))
    }

    func testAnotherUpcomingTripKeepsItsLanguageAndMaps() {
        let vn2 = trip("vn2", "vn", d(2027, 2, 1), d(2027, 2, 10))
        let pk2 = pack("vn2", "vn", areas: [PackArea(name: "vn wide", bytes: 15_000_000, box: [20.6, 105.4, 21.4, 106.3])], lat: 21.0285, lon: 105.8542)
        let p = FreeUp.plan(vn, packages: [vnPack, pk2], trips: [vn, vn2], today: today, homeCountry: "in", networkSaysHome: false)
        XCTAssertTrue(p.items.allSatisfy { $0.kind != .language })
        XCTAssertTrue(p.items.allSatisfy { !$0.title.contains("vn wide") })
        XCTAssertTrue(p.items.allSatisfy { !$0.title.contains("vn core") })
        XCTAssertTrue(p.isEmpty); XCTAssertFalse(p.kept.isEmpty)
    }

    func testMapCoveringAnotherTripsHotelIsKept() {
        let th = trip("th", "th", d(2027, 1, 1), d(2027, 1, 10))
        let pk = pack("th", "th", langs: ["th"], lat: 21.02, lon: 105.85)
        let p = FreeUp.plan(vn, packages: [vnPack, pk], trips: [vn, th], today: today, homeCountry: "in", networkSaysHome: false)
        XCTAssertTrue(p.items.allSatisfy { !$0.title.contains("vn core") && !$0.title.contains("vn wide") })
        XCTAssertTrue(p.items.contains { $0.kind == .language })
    }

    func testHomeLanguageAndHomeCountryPacksAreNeverOffered() {
        let p = FreeUp.plan(vn, packages: [pack("vn", "vn", langs: ["vi", "hi", "en"])], trips: [vn], today: today, homeCountry: "in", networkSaysHome: false, homeLanguages: ["en"])
        XCTAssertEqual(p.items.filter { $0.kind == .language }.map { $0.key }, ["vi"])
        XCTAssertTrue(p.kept.contains { $0.contains("Hindi") })
        let own = FreeUp.plan(vn, packages: [pack("vn", "vn", langs: ["vi"])], trips: [vn], today: today, homeCountry: "in", networkSaysHome: false, homeLanguages: ["vi"])
        XCTAssertTrue(own.isEmpty)
    }

    func testFinishedOtherTripDoesNotProtect() {
        let old = trip("old", "vn", d(2026, 6, 1), d(2026, 6, 10))
        let p = FreeUp.plan(vn, packages: [vnPack, pack("old", "vn", langs: ["vi"])], trips: [vn, old], today: today, homeCountry: "in", networkSaysHome: false)
        XCTAssertTrue(p.items.contains { $0.kind == .language })
    }

    func testNothingDownloadedMeansNothingOffered() {
        XCTAssertTrue(FreeUp.plan(vn, packages: [], trips: [vn], today: today, homeCountry: "in", networkSaysHome: false).isEmpty)
        XCTAssertTrue(FreeUp.plans(packages: [], trips: [vn], today: today, homeCountry: "in", networkSaysHome: false).isEmpty)
    }

    func testGoneItemsAreNotListed() {
        let p = FreeUp.plan(vn, packages: [vnPack], trips: [vn], today: today, homeCountry: "in", networkSaysHome: false, langOnPhone: { _ in false }, areaOnPhone: { $0 == "vn wide" })
        XCTAssertEqual(p.items.count, 1)
    }

    func testATripAtHomeOrUpcomingIsNeverListed() {
        let up = trip("up", "vn", d(2027, 1, 1), d(2027, 1, 5))
        XCTAssertTrue(FreeUp.plans(packages: [pack("up", "vn", langs: ["vi"])], trips: [up], today: today, homeCountry: "in", networkSaysHome: false).isEmpty)
    }

    func testLaterRemembersSevenDaysAndDismissIsForGood() {
        let day = today
        XCTAssertTrue(FreeUp.due(FreeUp.State(), today: day))
        let later = FreeUp.State(laterUntilDay: FreeUp.laterUntil(day))
        XCTAssertFalse(FreeUp.due(later, today: day + 6)); XCTAssertTrue(FreeUp.due(later, today: day + 7))
        XCTAssertFalse(FreeUp.due(FreeUp.State(dismissed: true), today: day + 100))
        XCTAssertTrue(FreeUp.shouldNotify(FreeUp.State(), today: day)); XCTAssertFalse(FreeUp.shouldNotify(FreeUp.State(notified: true), today: day))
        XCTAssertFalse(FreeUp.shouldNotify(later, today: day))
    }

    func testPackageJsonRoundTrips() {
        var p = vnPack; p.anchorLat = 21.0; p.anchorLon = 105.0; p.routeBytes = 5; p.at = 9
        XCTAssertEqual(TripPackage.listFromJson(TripPackage.listToJson([p])), [p])
        XCTAssertTrue(TripPackage.listFromJson("garbage").isEmpty)
        let m = vnPack.merge(pack("vn", "vn", langs: ["vi", "th"], areas: [PackArea(name: "vn core", bytes: 1)]))
        XCTAssertEqual(m.langs, ["vi", "th"]); XCTAssertEqual(m.areas.count, 2); XCTAssertEqual(m.areas.first { $0.name == "vn core" }?.bytes, 1)
    }
}
