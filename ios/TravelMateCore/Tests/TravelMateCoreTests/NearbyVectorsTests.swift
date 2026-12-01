import XCTest
@testable import TravelMateCore

final class NearbyVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/nearby-vectors.json"))) as! [String: Any]
    }
    private func s(_ v: Any?) -> String? { v is NSNull || v == nil ? nil : v as? String }
    private func b(_ v: Any?) -> Bool { (v as! NSNumber).boolValue }
    private func d(_ v: Any?) -> Double { (v as! NSNumber).doubleValue }
    private func i(_ v: Any?) -> Int { (v as! NSNumber).intValue }
    private func l(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }
    private func strs(_ v: Any?) -> [String] { (v as! [Any]).map { $0 as! String } }

    func testNearbyPlaces() throws {
        let j = try vectors()
        XCTAssertEqual(Nearby.labels.map { "\($0.0)|\($0.1)" }, (j["labels"] as! [[String: Any]]).map { "\($0["key"]!)|\($0["label"]!)" })
        for v in j["fresh"] as! [[String: Any]] { XCTAssertEqual(Nearby.isFresh(savedLat: d(v["savedLat"]), savedLon: d(v["savedLon"]), savedAtMillis: l(v["savedAt"]), savedRadiusM: i(v["savedRadius"]), lat: d(v["lat"]), lon: d(v["lon"]), radiusM: i(v["radius"]), now: l(v["now"])), b(v["fresh"]), "\(v)") }
        XCTAssertEqual([Nearby.query(lat: 21.0285, lon: 105.8542), Nearby.query(lat: -33.8688, lon: 151.2093, radiusM: 500), Nearby.query(lat: 0, lon: 0, radiusM: 2000)], strs(j["query"]))
        let o = j["overpass"] as! [String: Any]
        let places = try Nearby.parse(o["json"] as! String, now: 1_800_000_000_000); let want = o["places"] as! [[String: Any]]
        XCTAssertEqual(places.count, want.count)
        func obj(_ s: String) -> NSDictionary { (try? JSONSerialization.jsonObject(with: Data(s.utf8))) as? NSDictionary ?? [:] }
        for (p, w) in zip(places, want) {
            XCTAssertEqual(Place(id: p.id, name: p.name, category: p.category, lat: p.lat, lon: p.lon, extra: "", savedAt: p.savedAt), Place(id: l(w["id"]), name: w["name"] as! String, category: w["category"] as! String, lat: d(w["lat"]), lon: d(w["lon"]), extra: "", savedAt: 1_800_000_000_000))
            XCTAssertEqual(obj(p.extra), obj(w["extra"] as! String), "extra of \(p.name)")          // the key order of the saved text may differ; its content may not
        }
        let vv = Nearby.vegetarianView(places), wvv = j["vegView"] as! [String: Any]
        XCTAssertEqual(vv.marked.map { $0.id }, (wvv["marked"] as! [NSNumber]).map { $0.int64Value }); XCTAssertEqual(vv.unknown.map { $0.id }, (wvv["unknown"] as! [NSNumber]).map { $0.int64Value })
        let details = j["details"] as! [[String: Any]]; XCTAssertEqual(details.count, places.count)
        for (p, w) in zip(places, details) { let inf = Nearby.info(p.extra); XCTAssertEqual(p.id, l(w["id"])); XCTAssertEqual(inf.veg.rawValue, w["veg"] as? String); XCTAssertEqual(inf.veg.label, w["vegLabel"] as? String); XCTAssertEqual(Nearby.describe(p.name, p.category, inf), w["describe"] as? String, p.name) }
        for v in j["walkMinutes"] as! [[String: Any]] { XCTAssertEqual(Nearby.walkMinutes(d(v["metres"])), i(v["minutes"])) }
        let g = j["googleUrl"] as! [String]; XCTAssertEqual([Nearby.googleMapsUrl("Quan Chay & Co", lat: 21.0286, lon: 105.8543), Nearby.googleMapsUrl("Phở 24", lat: -33.8688, lon: 151.2093)], g)
        for v in j["wikipediaRef"] as! [[String: Any]] { let r = Nearby.wikipediaRef(v["tag"] as! String); XCTAssertEqual(r?.0, s(v["lang"]), "\(v)"); XCTAssertEqual(r?.1, s(v["title"]), "\(v)") }
        for v in j["openNow"] as! [[String: Any]] {
            var cal = Calendar(identifier: .gregorian); cal.timeZone = TimeZone(identifier: "UTC")!
            let at = cal.date(from: DateComponents(year: i(v["year"]), month: i(v["month"]), day: i(v["day"]), hour: i(v["hour"]), minute: i(v["minute"])))!
            XCTAssertEqual(Nearby.openNow(v["hours"] as! String, at: at, calendar: cal).map { $0 ? "true" : "false" }, s(v["open"]), "\(v)")
        }
        let errs = strs(j["overpassErrors"])
        for (k, raw) in ["not json", "{}", "{\"elements\":[]}"].enumerated() { let out: String; do { out = String(try Nearby.parse(raw, now: 0).count) } catch { out = "error: " + ((error as? NearbyError)?.message ?? "") }; XCTAssertEqual(out, errs[k], raw) }
        XCTAssertEqual(Nearby.servers.count, 4)
    }

    func testTilesExtraKindsAndBigRadii() throws {
        let j = try vectors()
        XCTAssertEqual(Nearby.radii, (j["radii"] as! [NSNumber]).map { $0.intValue })
        for v in j["bigRadius"] as! [[String: Any]] {
            let r = i(v["radius"]); XCTAssertEqual(Nearby.queryTimeoutSec(r), i(v["timeout"])); XCTAssertEqual(Nearby.outLimit(r), i(v["outLimit"])); XCTAssertEqual(Nearby.readTimeoutMs(r), i(v["readTimeoutMs"]))
        }
        XCTAssertEqual(Nearby.moreLabels.map { "\($0.0)|\($0.1)" }, (j["moreLabels"] as! [[String: Any]]).map { "\($0["key"]!)|\($0["label"]!)" })
        let tiles = j["tiles"] as! [[String: Any]]
        XCTAssertEqual(Nearby.tiles.map { "\($0.0)|\($0.1)" }, tiles.map { "\($0["key"]!)|\($0["label"]!)" })
        for t in tiles { XCTAssertEqual(Nearby.moreNeeded(t["key"] as! String), strs(t["fetch"]), "\(t)") }
        XCTAssertEqual(Nearby.moreTiles.map { "\($0.0)|\($0.1)" }, (j["moreTiles"] as! [[String: Any]]).map { "\($0["key"]!)|\($0["label"]!)" })
        for q in j["queryMore"] as! [[String: Any]] {
            let c = q["category"] as! String
            XCTAssertEqual(Nearby.queryMore(c, lat: 21.0285, lon: 105.8542, radiusM: 1000), q["r1000"] as? String, c)
            XCTAssertEqual(Nearby.queryMore(c, lat: 21.0285, lon: 105.8542, radiusM: 10000), q["r10000"] as? String, c)
        }
        let om = j["overpassMore"] as! [String: Any]
        let more = try Nearby.parse(om["json"] as! String, now: 1_800_000_000_000), want = om["places"] as! [[String: Any]]
        XCTAssertEqual(more.map { $0.id }, want.map { l($0["id"]) }); XCTAssertEqual(more.map { $0.name }, want.map { $0["name"] as! String }); XCTAssertEqual(more.map { $0.category }, want.map { $0["category"] as! String })
        func obj(_ s: String) -> NSDictionary { (try? JSONSerialization.jsonObject(with: Data(s.utf8))) as? NSDictionary ?? [:] }
        for (p, w) in zip(more, want) { XCTAssertEqual(obj(p.extra), obj(w["extra"] as! String), p.name) }
        let base = try Nearby.parse((j["overpass"] as! [String: Any])["json"] as! String, now: 1_800_000_000_000)
        let all = base + more
        for v in j["select"] as! [[String: Any]] {
            let key = v["key"] as! String
            XCTAssertEqual(Nearby.select(key, all, transportKind: s(v["kind"]) ?? "").map { $0.id }, (v["ids"] as! [NSNumber]).map { $0.int64Value }, "\(v)")
        }
        XCTAssertEqual(Nearby.shareText("Quan Chay", lat: 21.0286, lon: 105.8543), j["shareText"] as? String)
        XCTAssertTrue(Nearby.isBusyReply("{\"remark\":\"runtime error: Query timed out\",\"elements\":[]}")); XCTAssertFalse(Nearby.isBusyReply("{\"elements\":[]}"))
    }

    func testWikipediaSights() throws {
        let j = try vectors()
        for v in j["wikiUrl"] as! [[String: Any]] { XCTAssertEqual(Wiki.url(lat: d(v["lat"]), lon: d(v["lon"]), radiusM: i(v["radius"]), limit: i(v["limit"]), lang: v["lang"] as! String), v["url"] as? String, "\(v)") }
        let w = j["wiki"] as! [String: Any]; let places = try Wiki.parse(w["json"] as! String); let want = w["places"] as! [[String: Any]]
        XCTAssertEqual(places, want.map { WikiPlace(pageId: l($0["id"]), title: $0["title"] as! String, summary: $0["summary"] as! String, lat: d($0["lat"]), lon: d($0["lon"])) })
        let sorted = Wiki.sortByDistance(places, lat: 21.0285, lon: 105.8542); let ws = w["sorted"] as! [[String: Any]]
        XCTAssertEqual(sorted.map { $0.0.title }, ws.map { $0["title"] as! String }); for (a, x) in zip(sorted, ws) { XCTAssertEqual(a.1, d(x["meters"]), accuracy: 1e-5) }
        XCTAssertEqual(Wiki.decode(Wiki.encode(places)), places); XCTAssertEqual([nil, "", "junk", "[{}]"].map { Wiki.decode($0).count }, (w["decodeBad"] as! [NSNumber]).map { $0.intValue })
        XCTAssertEqual(Wiki.pageUrl(WikiPlace(pageId: 77, title: "x", summary: "y", lat: 0, lon: 0)), w["pageUrl"] as? String); XCTAssertEqual(Wiki.pageUrl(WikiPlace(pageId: 77, title: "x", summary: "y", lat: 0, lon: 0), lang: "fr"), w["pageUrlFr"] as? String)
        XCTAssertEqual(Wiki.transitUrl(lat: 21.0285, lon: 105.8542), w["transit"] as? String)
        let errs = strs(w["errors"]); for (k, raw) in ["not json", "{}"].enumerated() { let out: String; do { out = String(try Wiki.parse(raw).count) } catch { out = "error: " + ((error as? NearbyError)?.message ?? "") }; XCTAssertEqual(out, errs[k], raw) }
    }

    func testStoragePrivacyAndReliability() throws {
        let j = try vectors()
        for v in j["storage"] as! [[String: Any]] { let b = StorageLogic.classify(v["path"] as! String); XCTAssertEqual(b.rawValue, v["bucket"] as? String, "\(v["path"]!)"); XCTAssertEqual(b.label, v["label"] as? String) }
        for v in j["storageMb"] as! [[String: Any]] { XCTAssertEqual(StorageLogic.mb(l(v["bytes"])), v["text"] as? String, "\(v["bytes"]!)") }
        XCTAssertEqual(StorageLogic.Bucket.allCases.map { "\($0.rawValue)|\($0.label)" }, strs(j["buckets"]))
        for v in j["privacy"] as! [[String: Any]] {
            let items = PrivacyScore.items(appPin: b(v["pin"]), duressPin: b(v["duress"]), backupDaysAgo: v["days"] is NSNull || v["days"] == nil ? nil : l(v["days"]), aiOn: b(v["ai"]))
            XCTAssertEqual(PrivacyScore.score(items), i(v["score"]), "\(v)")
            XCTAssertEqual(items, (v["items"] as! [[String: Any]]).map { PrivacyScore.Item(ok: b($0["ok"]), title: $0["title"] as! String, detail: $0["detail"] as! String, points: i($0["points"])) }, "\(v)")
        }
        for v in j["reliability"] as! [[String: Any]] {
            XCTAssertEqual(Reliability.evaluate(notificationsOn: b(v["notifications"]), ignoringBatteryOptimisation: b(v["battery"])), (v["checks"] as! [[String: Any]]).map { Reliability.Check(title: $0["title"] as! String, ok: b($0["ok"]), fix: $0["fix"] as! String) })
        }
    }
}
