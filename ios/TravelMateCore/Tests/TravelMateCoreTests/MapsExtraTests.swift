import XCTest
@testable import TravelMateCore

/// The cases of Android's PlaceFileTest, OfflineStatusTest, MapMathTest (scale bar, estimate) and AreaPlacesTest.
final class MapsExtraTests: XCTestCase {
    private let pts = [PlacePoint(name: "Hotel & Spa", lat: 21.0285, lon: 105.8542, note: "Room <12>"), PlacePoint(name: "Airport", lat: 21.2212, lon: 105.8072)]

    func testGpxRoundTrip() {
        let back = PlaceFile.parseGpx(PlaceFile.gpx(pts))
        XCTAssertEqual(back.count, 2); XCTAssertEqual(back[0].name, "Hotel & Spa"); XCTAssertEqual(back[0].note, "Room <12>")
        XCTAssertEqual(back[0].lat, 21.0285, accuracy: 1e-6); XCTAssertEqual(back[0].lon, 105.8542, accuracy: 1e-6)
    }

    func testKmlRoundTripKeepsLongitudeFirst() {
        let kml = PlaceFile.kml(pts)
        XCTAssertTrue(kml.contains("105.854200,21.028500,0"))
        let back = PlaceFile.parseKml(kml)
        XCTAssertEqual(back.count, 2); XCTAssertEqual(back[0].lat, 21.0285, accuracy: 1e-6); XCTAssertEqual(back[0].lon, 105.8542, accuracy: 1e-6)
    }

    func testReadsOtherAppsFiles() {
        let gpx = "<gpx><wpt lon='10.5' lat='-3.25'><name><![CDATA[Cafe A&B]]></name></wpt><wpt lat='1' lon='2'/><trk><trkpt lat='9' lon='9'/></trk></gpx>"
        let r = PlaceFile.parseAny(gpx)
        XCTAssertEqual(r.count, 2); XCTAssertEqual(r[0].name, "Cafe A&B"); XCTAssertEqual(r[0].lat, -3.25, accuracy: 1e-9); XCTAssertEqual(r[1].name, "Imported place")
    }

    func testSkipsBadAndUnknown() {
        XCTAssertTrue(PlaceFile.parseGpx("<gpx><wpt lat='95' lon='2'><name>x</name></wpt><wpt lat='a' lon='2'/></gpx>").isEmpty)
        XCTAssertTrue(PlaceFile.parseKml("<kml><Placemark><name>Line</name><LineString><coordinates>1,2 3,4</coordinates></LineString></Placemark></kml>").isEmpty)
        XCTAssertTrue(PlaceFile.parseAny("hello").isEmpty); XCTAssertTrue(PlaceFile.parseAny("").isEmpty)
        XCTAssertEqual(PlaceFile.parseGpx(PlaceFile.gpx([PlacePoint(name: "bad", lat: 200, lon: 0)])).count, 0)
    }

    func testImportTwiceAddsNothing() {
        XCTAssertTrue(PlaceFile.newOnly(pts, pts).isEmpty)
        XCTAssertEqual(PlaceFile.newOnly(pts + [PlacePoint(name: "New", lat: 1, lon: 1)], pts).count, 1)
        XCTAssertEqual(PlaceFile.newOnly([pts[0], pts[0]], []).count, 1)
    }

    func testSearchFindsSavedPlacesByNameParts() {
        let p = [PlacePoint(name: "Grand Hotel Hanoi", lat: 1, lon: 1), PlacePoint(name: "Hanoi Airport", lat: 2, lon: 2), PlacePoint(name: "Car park", lat: 3, lon: 3)]
        XCTAssertEqual(PlaceSearch.filter(p, "hanoi").map { $0.name }, ["Hanoi Airport", "Grand Hotel Hanoi"])
        XCTAssertEqual(PlaceSearch.filter(p, "hotel  HANOI").map { $0.name }, ["Grand Hotel Hanoi"])
        XCTAssertTrue(PlaceSearch.filter(p, "  ").isEmpty); XCTAssertTrue(PlaceSearch.filter(p, "zzz").isEmpty)
    }

    func testOfflineStatus() {
        var l = OfflineStatus.lines(online: true, readyAreas: 0, areasWithPlaces: 0, savedPlaces: 0)
        XCTAssertTrue(l[0].hasPrefix("Map: needs internet")); XCTAssertTrue(l[1].contains("last list")); XCTAssertEqual(l.count, 5)
        l = OfflineStatus.lines(online: false, readyAreas: 2, areasWithPlaces: 1, savedPlaces: 3)
        XCTAssertTrue(l[0].contains("2 saved areas")); XCTAssertTrue(l[1].contains("saved areas")); XCTAssertTrue(l[2].contains("3 saved")); XCTAssertEqual(l.last, "You are offline now.")
        XCTAssertTrue(OfflineStatus.lines(online: true, readyAreas: 1, areasWithPlaces: 0, savedPlaces: 0)[0].contains("1 saved area."))
        XCTAssertEqual(OfflineStatus.chip(online: true, readyAreas: 0), "Online · no saved map yet"); XCTAssertEqual(OfflineStatus.chip(online: false, readyAreas: 0), "Offline · no saved map")
        XCTAssertEqual(OfflineStatus.chip(online: false, readyAreas: 1), "Offline · 1 saved map"); XCTAssertEqual(OfflineStatus.chip(online: true, readyAreas: 3), "Online · 3 saved maps")
    }

    func testScaleBarAndEstimate() {
        XCTAssertEqual(MapMath.estimateBytes(100), MapMath.estBaseBytes + MapMath.estTileBytes * 100); XCTAssertEqual(MapMath.estimateBytes(1_000_000), MapMath.maxBytes)
        XCTAssertEqual(MapMath.niceScale(730).meters, 500); XCTAssertEqual(MapMath.niceScale(730).label, "500 m")
        XCTAssertEqual(MapMath.niceScale(2400).meters, 2000); XCTAssertEqual(MapMath.niceScale(2400).label, "2 km")
        XCTAssertEqual(MapMath.niceScale(100).meters, 100); XCTAssertEqual(MapMath.niceScale(0).meters, 0)
        XCTAssertTrue(MapMath.metersPerPixel(lat: 0, zoom: 0) > MapMath.metersPerPixel(lat: 60, zoom: 0))
    }

    private func p(_ id: Int64, _ lat: Double, _ lon: Double) -> Place { Place(id: id, name: "P\(id)", category: "FOOD", lat: lat, lon: lon, extra: "{\"k\":\"cafe\"}", savedAt: 5) }

    func testAreaPlaces() {
        let set = AreaPlaceSet(name: "Hanoi centre", south: 21.0, west: 105.8, north: 21.1, east: 105.9, savedAt: 5, places: [p(1, 21.03, 105.85), p(2, 21.05, 105.82)])
        let back = AreaPlaces.decode(AreaPlaces.encode(set))!
        XCTAssertEqual(back.name, "Hanoi centre"); XCTAssertEqual(back.places.count, 2); XCTAssertEqual(back.places[0].extra, "{\"k\":\"cafe\"}"); XCTAssertEqual(back.north, 21.1, accuracy: 1e-9)
        XCTAssertNil(AreaPlaces.decode("not json")); XCTAssertNil(AreaPlaces.decode("{}"))
        XCTAssertEqual(AreaPlaces.circleFor(south: 0, west: 0, north: 1, east: 1).radiusM, 5000)
        XCTAssertEqual(AreaPlaces.circleFor(south: 21.0, west: 105.0, north: 21.0001, east: 105.0001).radiusM, 500)
        let c = AreaPlaces.circleFor(south: 21.0, west: 105.8, north: 21.04, east: 105.84); XCTAssertEqual(c.lat, 21.02, accuracy: 1e-9); XCTAssertTrue((2000...4000).contains(c.radiusM))
        XCTAssertEqual(AreaPlaces.inside([p(1, 21.03, 105.85), p(2, 22.0, 105.85)], south: 21.0, west: 105.8, north: 21.1, east: 105.9).map { $0.id }, [1])
        XCTAssertEqual(AreaPlaces.placesAt([set], lat: 21.05, lon: 105.85).count, 2); XCTAssertTrue(AreaPlaces.placesAt([set], lat: 10, lon: 100).isEmpty)
        var other = set; other.name = "x"; other.savedAt = 9; other.places = [p(2, 21.05, 105.82), p(3, 21.06, 105.86)]
        XCTAssertEqual(AreaPlaces.placesAt([set, other], lat: 21.05, lon: 105.85).map { $0.id }, [2, 3, 1])
        let a = AreaPlaces.fileName("Around Hotel/../x")
        XCTAssertNotNil(a.range(of: "^[a-z0-9_]+_[0-9a-f]+\\.json$", options: .regularExpression)); XCTAssertNotEqual(AreaPlaces.fileName("Ha Noi"), AreaPlaces.fileName("Ha-Noi"))
        XCTAssertNotNil(AreaPlaces.fileName("日本").range(of: "^[a-z0-9_]+\\.json$", options: .regularExpression))
    }
}
