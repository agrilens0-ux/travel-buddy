import XCTest
@testable import TravelMateCore

final class MapsVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/maps-vectors.json"))) as! [String: Any]
    }
    private func d(_ v: Any?) -> Double { (v as! NSNumber).doubleValue }
    private func i(_ v: Any?) -> Int { (v as! NSNumber).intValue }
    private func l(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }
    private func b(_ v: Any?) -> Bool { (v as! NSNumber).boolValue }
    private func ll(_ v: Any?) -> LatLon { let a = v as! [NSNumber]; return LatLon(a[0].doubleValue, a[1].doubleValue) }
    private func oll(_ v: Any?) -> LatLon? { v is NSNull || v == nil ? nil : ll(v) }
    private func near(_ a: LatLon?, _ b: LatLon?, _ tag: String) { if let a = a, let b = b { XCTAssertEqual(a.lat, b.lat, accuracy: 1e-9, tag); XCTAssertEqual(a.lon, b.lon, accuracy: 1e-9, tag) } else { XCTAssertNil(a, tag); XCTAssertNil(b, tag) } }

    func testDistancesBearingsAndText() throws {
        let j = try vectors()
        for v in j["geo"] as! [[String: Any]] {
            let a = ll(v["a"]), bb = ll(v["b"]); let tag = "\(v["a"]!) \(v["b"]!)"
            XCTAssertEqual(Geo.distanceKm(a.lat, a.lon, bb.lat, bb.lon), d(v["km"]), accuracy: 1e-9, tag)
            XCTAssertEqual(Geo.format(d(v["km"])), v["text"] as? String, tag)
            XCTAssertEqual(Nav.bearing(a, bb), d(v["bearing"]), accuracy: 1e-7, tag); XCTAssertEqual(Nav.cardinal(d(v["bearing"])), v["cardinal"] as? String, tag)
            XCTAssertEqual(Nav.distanceM(a, bb), d(v["distanceM"]), accuracy: 1e-6, tag)
        }
        for v in j["format"] as! [[String: Any]] { XCTAssertEqual(Geo.format(d(v["km"])), v["text"] as? String, "\(v["km"]!)") }
        for v in j["geoUri"] as! [[String: Any]] { XCTAssertEqual(Geo.geoUri(d(v["lat"]), d(v["lon"]), v["name"] as! String), v["uri"] as? String) }
        for v in j["valid"] as! [[String: Any]] { XCTAssertEqual(Geo.validLat(d(v["lat"])), b(v["okLat"])); XCTAssertEqual(Geo.validLon(d(v["lon"])), b(v["okLon"])) }
        for v in j["turn"] as! [[String: Any]] {
            let t = Nav.turnAngle(heading: d(v["heading"]), bearingToTarget: d(v["bearing"])); XCTAssertEqual(t, d(v["turn"]), accuracy: 1e-9, "\(v)"); XCTAssertEqual(Nav.hint(t), v["hint"] as? String, "\(v)")
        }
        for v in j["cardinal"] as! [[String: Any]] { XCTAssertEqual(Nav.cardinal(d(v["bearing"])), v["text"] as? String, "\(v["bearing"]!)") }
        for v in j["coords"] as! [[String: Any]] {
            let p = ll(v["p"]); XCTAssertEqual(Nav.decimal(p), v["decimal"] as? String); XCTAssertEqual(Nav.dms(p), v["dms"] as? String); XCTAssertEqual(Nav.shareText("Hotel", p), v["share"] as? String)
        }
    }

    func testSafePlacesAndTrail() throws {
        let j = try vectors()
        let sp = j["safePlaces"] as! [String: Any]
        let places = (sp["places"] as! [[String: Any]]).map { SafePlace(name: $0["name"] as! String, kind: $0["kind"] as! String, at: ll($0["at"]), primary: b($0["primary"])) }
        let ch = sp["choices"] as! [[String: Any]]
        func name(_ v: Any?) -> String? { v is NSNull ? nil : (v as! [String: Any])["name"] as? String }
        XCTAssertEqual(SafePlaces.choose(places, here: oll(ch[0]["here"]))?.name, name(ch[0]["chosen"]))
        XCTAssertEqual(SafePlaces.choose(places, here: nil)?.name, name(ch[1]["chosen"]))
        XCTAssertEqual(SafePlaces.choose(places.map { var p = $0; if p.name == "Parking" { p.primary = true }; return p }, here: oll(ch[2]["here"]))?.name, name(ch[2]["chosen"]))
        XCTAssertEqual(SafePlaces.choose(places.filter { $0.kind == "other" || $0.kind == "parking" }, here: oll(ch[3]["here"]))?.name, name(ch[3]["chosen"]))
        XCTAssertEqual(SafePlaces.choose([], here: oll(ch[4]["here"]))?.name, name(ch[4]["chosen"]))
        for v in j["kindLabels"] as! [[String: Any]] { XCTAssertEqual(SafePlaces.kindLabel(v["kind"] as! String), v["label"] as? String) }

        let t = j["trail"] as! [String: Any]; let crumbs = (t["crumbs"] as! [Any]).map { ll($0) }
        XCTAssertEqual(Trail.length(crumbs), d(t["length"]), accuracy: 1e-6)
        for v in t["record"] as! [[String: Any]] { XCTAssertEqual(Trail.shouldRecord(last: oll(v["last"]), now: ll(v["now"]), accuracyM: v["acc"] is NSNull ? nil : Float(truncating: v["acc"] as! NSNumber)), b(v["record"]), "\(v)") }
        for v in t["retrace"] as! [[String: Any]] {
            near(Trail.retraceTarget(crumbs, here: ll(v["here"])), oll(v["target"]), "target \(v["here"]!)"); near(Trail.retraceTarget(crumbs, here: ll(v["here"]), minStepM: 5), oll(v["target5"]), "target5 \(v["here"]!)")
        }
        XCTAssertNil(Trail.retraceTarget([], here: LatLon(0, 0))); XCTAssertTrue(t["emptyRetrace"] == nil || t["emptyRetrace"] is NSNull)
    }

    func testTilesBoxesAndGpx() throws {
        let j = try vectors()
        for v in j["tiles"] as! [[String: Any]] {
            let bx = (v["box"] as! [NSNumber]).map { $0.doubleValue }; let tag = "\(bx)"
            XCTAssertEqual(MapMath.tileCount(west: bx[0], south: bx[1], east: bx[2], north: bx[3], minZoom: 8, maxZoom: 12), l(v["count8_12"]), tag)
            XCTAssertEqual(MapMath.tileCount(west: bx[0], south: bx[1], east: bx[2], north: bx[3], minZoom: 0, maxZoom: 15), l(v["count0_15"]), tag)
            XCTAssertEqual(MapMath.bestMaxZoom(west: bx[0], south: bx[1], east: bx[2], north: bx[3]), v["bestMaxZoom"] is NSNull ? nil : i(v["bestMaxZoom"]), tag)
            XCTAssertEqual(MapMath.fitsAtAll(west: bx[0], south: bx[1], east: bx[2], north: bx[3]), b(v["fits"]), tag)
        }
        for v in j["boxAround"] as! [[String: Any]] {
            let got = MapMath.boxAround(lat: d(v["lat"]), lon: d(v["lon"]), radiusKm: d(v["radiusKm"])); let want = (v["box"] as! [NSNumber]).map { $0.doubleValue }
            for (x, y) in zip(got, want) { XCTAssertEqual(x, y, accuracy: 1e-9, "\(v)") }
        }
        let m = j["mapMisc"] as! [String: Any]
        for v in m["mb"] as! [[String: Any]] { XCTAssertEqual(MapMath.mb(l(v["bytes"])), v["text"] as? String) }
        for v in m["clamp"] as! [[String: Any]] { XCTAssertEqual(MapMath.clampZoom(d(v["zoom"])), i(v["z"]), "\(v["zoom"]!)") }

        let g = j["gpx"] as! [String: Any]
        let crumbs = (g["crumbs"] as! [[String: Any]]).map { Crumb(lat: d($0["lat"]), lon: d($0["lon"]), timeMillis: l($0["timeMillis"])) }
        XCTAssertEqual(Gpx.build(crumbs, name: "Walk <1> & \"co\"", waypoint: ("Hotel & spa", LatLon(21.0285, 105.8542))), g["withWaypoint"] as? String)
        XCTAssertEqual(Gpx.build(crumbs), g["plain"] as? String)
        XCTAssertNil(Gpx.build([])); XCTAssertTrue(g["none"] == nil || g["none"] is NSNull); XCTAssertNil(Gpx.build([Crumb(lat: 99, lon: 0, timeMillis: 1)])); XCTAssertTrue(g["allBad"] == nil || g["allBad"] is NSNull)
    }

    func testRoutingEverything() throws {
        let r = (try vectors())["routing"] as! [String: Any]
        let hotel = LatLon(21.0340, 105.8480), hanoi = LatLon(21.0285, 105.8542)
        for v in r["url"] as! [[String: Any]] { XCTAssertEqual(Routing.url(v["mode"] as! String, from: hotel, to: hanoi), v["url"] as? String) }
        for v in r["defaultMode"] as! [[String: Any]] { XCTAssertEqual(Routing.defaultMode(straightLineM: d(v["m"])), v["mode"] as? String) }
        for v in r["instruction"] as! [[String: Any]] {
            let t = Routing.instruction(type: v["type"] as! String, modifier: v["modifier"] is NSNull ? nil : v["modifier"] as? String, street: v["street"] as! String, exit: v["exit"] is NSNull ? nil : i(v["exit"]), bearing: v["bearing"] is NSNull ? nil : d(v["bearing"]))
            XCTAssertEqual(t, v["text"] as? String, "\(v)")
        }
        let route = try Routing.parse(r["osrm"] as! String, name: "To hotel", mode: Routing.walk, now: 1_800_000_000_000)
        let p = r["parsed"] as! [String: Any]
        XCTAssertEqual(route.name, p["name"] as? String); XCTAssertEqual(route.distanceM, d(p["distanceM"])); XCTAssertEqual(route.durationS, d(p["durationS"])); XCTAssertEqual(route.savedAt, l(p["savedAt"]))
        XCTAssertEqual(route.points.count, (p["points"] as! [Any]).count); for (a, w) in zip(route.points, p["points"] as! [Any]) { near(a, ll(w), "point") }
        let steps = p["steps"] as! [[String: Any]]
        XCTAssertEqual(route.steps.map { $0.text }, steps.map { $0["text"] as! String }); XCTAssertEqual(route.steps.map { $0.distanceM }, steps.map { d($0["distanceM"]) })
        // Android's saved text opens here, and ours opens again
        let fromAndroid = try XCTUnwrap(Routing.decode(r["encoded"] as? String)); XCTAssertEqual(fromAndroid, route)
        XCTAssertEqual(Routing.decode(Routing.encode(route)), route); XCTAssertTrue(b(r["decodedOk"]))
        for v in r["progress"] as! [[String: Any]] {
            let pr = Guidance.progress(route, here: ll(v["here"])); let tag = "\(v["here"]!)"
            XCTAssertEqual(pr.stepIndex, i(v["step"]), tag); XCTAssertEqual(pr.toNextM, d(v["toNextM"]), accuracy: 1e-5, tag); XCTAssertEqual(pr.remainingM, d(v["remainingM"]), accuracy: 1e-5, tag)
            XCTAssertEqual(pr.offRouteM, d(v["offRouteM"]), accuracy: 1e-5, tag); XCTAssertEqual(pr.arrived, b(v["arrived"]), tag); XCTAssertEqual(pr.offRoute, b(v["offRoute"]), tag)
        }
        for v in r["errors"] as! [[String: Any]] {
            XCTAssertThrowsError(try Routing.parse(v["input"] as! String, name: "x", mode: "walk", now: 0), "\(v["input"]!)") { XCTAssertEqual(($0 as? RoutingError)?.message, v["message"] as? String) }
        }
        for v in r["decodeBad"] as! [[String: Any]] { XCTAssertEqual(Routing.decode(v["raw"] as? String) == nil, b(v["isNull"]), "\(v)") }
        let t = r["text"] as! [String: Any]
        for v in t["distance"] as! [[String: Any]] { XCTAssertEqual(Routing.distanceText(d(v["m"])), v["text"] as? String, "\(v["m"]!)") }
        for v in t["duration"] as! [[String: Any]] { XCTAssertEqual(Routing.durationText(d(v["s"])), v["text"] as? String, "\(v["s"]!)") }

        let s = r["simplify"] as! [String: Any]
        let line = (s["input"] as! [Any]).map { ll($0) }
        func kept(_ out: [LatLon]) -> [Int] { out.map { p in line.firstIndex(of: p)! } }
        XCTAssertEqual(kept(Routing.simplify(line)), (s["keptIndices"] as! [NSNumber]).map { $0.intValue }); XCTAssertEqual(Routing.simplify(line).count, i(s["count"]))
        XCTAssertEqual(kept(Routing.simplify(line, maxPoints: 100)), (s["kept100"] as! [NSNumber]).map { $0.intValue })
        XCTAssertEqual(Routing.simplify(Array(line.prefix(50))).count, i(s["shortUnchanged"]))
    }

    func testStillWatchAndBattery() throws {
        let j = try vectors(); let w = StillWatch()
        for v in j["still"] as! [[String: Any]] {
            if let p = oll(v["p"]) { w.update(p, nowMs: l(v["t"])) }
            XCTAssertEqual(w.isStill(nowMs: l(v["askAt"])), b(v["still"]), "\(v)")
        }
        for v in j["battery"] as! [[String: Any]] { XCTAssertEqual(FollowGuard.battery(percent: v["percent"] is NSNull ? nil : i(v["percent"]), charging: b(v["charging"])).rawValue, v["state"] as? String, "\(v)") }
    }

    func testJavaStyleRoundingOfExactHalves() {
        XCTAssertEqual(JFormat.fixed(0.125, 2), "0.13"); XCTAssertEqual(JFormat.fixed(0.375, 2), "0.38"); XCTAssertEqual(JFormat.fixed(2.5, 0), "3")
        XCTAssertEqual(JFormat.fixed(-0.000004, 5), "-0.00000"); XCTAssertEqual(JFormat.fixed(1234567.891, 2), "1234567.89"); XCTAssertEqual(JFormat.fixed(9.96, 1), "10.0")
        XCTAssertEqual(JFormat.padded(5.2, 1, width: 4), "05.2")
    }
}

final class OfflinePlanTests: XCTestCase {
    let gb: Int64 = 1_073_741_824
    func testACityFitsAndSaysHowDetailed() {
        guard case .go(let z, let tiles, let msg) = OfflinePlan.decide(west: 105.80, south: 20.98, east: 105.90, north: 21.08, name: "Hanoi", freeBytes: 5 * gb) else { return XCTFail("a city must fit") }
        XCTAssertGreaterThanOrEqual(z, 8); XCTAssertLessThanOrEqual(tiles, MapMath.safeTileLimit); XCTAssertTrue(msg.contains("Hanoi") && msg.contains("level \(z)"))
    }
    func testTheWholeWorldIsRefusedWithAPlainReason() {
        XCTAssertEqual(OfflinePlan.decide(west: -180, south: -85, east: 180, north: 85, name: "The world", freeBytes: 5 * gb), .refuse("That area is too large. Zoom in on one city or district and try again."))
    }
    func testTooLittleStorageIsRefused() {
        if case .refuse(let m) = OfflinePlan.decide(west: 105.85, south: 21.02, east: 105.86, north: 21.03, name: "x", freeBytes: 60 * 1024 * 1024) { XCTAssertTrue(m.contains("Not enough free storage")) } else { XCTFail("should refuse") }
        XCTAssertTrue(FreeSpace.enough(free: 100 * 1024 * 1024, needed: 50 * 1024 * 1024)); XCTAssertFalse(FreeSpace.enough(free: 100 * 1024 * 1024 - 1, needed: 50 * 1024 * 1024))
    }
    func testFiftyMegabyteRuleAndProgressText() {
        XCTAssertFalse(OfflinePlan.overLimit(bytes: MapMath.maxBytes)); XCTAssertTrue(OfflinePlan.overLimit(bytes: MapMath.maxBytes + 1))
        XCTAssertEqual(OfflinePlan.progressText(name: "Hanoi", completed: 50, expected: 200, bytes: 1_572_864, complete: false), "Downloading \"Hanoi\": 25%  (1.5 MB)")
        XCTAssertEqual(OfflinePlan.progressText(name: "Hanoi", completed: 200, expected: 200, bytes: 3_145_728, complete: true), "Saved \"Hanoi\" (3.0 MB).")
        XCTAssertEqual(OfflinePlan.progressText(name: "x", completed: 0, expected: 0, bytes: 0, complete: false), "Downloading \"x\": 0%  (0.0 MB)")
    }
}
