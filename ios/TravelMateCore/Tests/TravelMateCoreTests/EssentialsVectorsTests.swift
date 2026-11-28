import XCTest
@testable import TravelMateCore

final class EssentialsVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/essentials-vectors.json"))) as! [String: Any]
    }
    private func date(_ iso: String) -> Date { ISO8601DateFormatter().date(from: iso)! }
    private func tz(_ id: String) -> TimeZone { TimeZone(identifier: id)! }
    private func d(_ v: Any?) -> Double { (v as! NSNumber).doubleValue }
    private func b(_ v: Any?) -> Bool { (v as! NSNumber).boolValue }
    private func s(_ v: Any?) -> String? { v is NSNull ? nil : v as? String }
    private func epochDay(_ iso: String) -> Int64 { let p = iso.split(separator: "-").map { Int($0)! }; return ExpiryLogic.epochDay(year: p[0], month: p[1], day: p[2])! }

    func testClocksForEveryInstantAndZonePair() throws {
        let us = Locale(identifier: "en_US")
        for v in try vectors()["clocks"] as! [[String: Any]] {
            let now = date(v["now"] as! String), here = tz(v["here"] as! String), home = tz(v["home"] as! String); let tag = "\(v["now"]!) \(v["here"]!) \(v["home"]!)"
            XCTAssertEqual(HomeClock.time(now, zone: here, twentyFourHour: false, locale: us), v["time12"] as? String, tag)
            XCTAssertEqual(HomeClock.time(now, zone: here, twentyFourHour: true, locale: us), v["time24"] as? String, tag)
            XCTAssertEqual(HomeClock.day(now, zone: here, locale: us), v["day"] as? String, tag)
            XCTAssertEqual(HomeClock.dayNote(now, here: here, home: home), v["dayNote"] as? String, tag)
            XCTAssertEqual(HomeClock.difference(now, here: here, home: home), v["difference"] as? String, tag)
        }
    }

    func testCitiesZonesAndHereZone() throws {
        let j = try vectors()
        for v in j["cities"] as! [[String: Any]] { XCTAssertEqual(HomeClock.city(v["zone"] as! String), v["city"] as? String) }
        let now = date("2026-11-26T18:40:00Z")
        for v in j["hereZone"] as! [[String: Any]] { XCTAssertEqual(HomeClock.hereZone(phone: tz(v["phone"] as! String), countryZones: v["country"] as! [String], now: now).identifier.replacingOccurrences(of: "GMT", with: "UTC"), v["result"] as? String, "\(v)") }
        XCTAssertEqual(HomeClock.cleanZones(["Asia/Calcutta", "Asia/Kolkata", "Asia/Saigon", "Etc/UTC", "Europe/Kiev", "Europe/Kyiv", "nonsense", "Asia/Ho_Chi_Minh", "UTC", "America/New_York", "America/Detroit", "Asia/Katmandu", ""]), j["cleanZones"] as! [String])
        for v in j["parseZone"] as! [[String: Any]] { XCTAssertEqual(HomeClock.parse(v["id"] as? String) != nil, b(v["valid"]), "\(v["id"]!)") }
    }

    func testWorldClock() throws {
        let w = try vectors()["world"] as! [String: Any]
        for v in w["parse"] as! [[String: Any]] { XCTAssertEqual(WorldClock.parse(v["raw"] as? String), v["result"] as! [String]) }
        for v in w["add"] as! [[String: Any]] { XCTAssertEqual(WorldClock.add(v["list"] as! [String], v["id"] as! String), v["result"] as! [String], "\(v["id"]!)") }
        for v in w["city"] as! [[String: Any]] { XCTAssertEqual(WorldClock.city(v["id"] as! String), v["city"] as? String) }
        for v in w["working"] as! [[String: Any]] {
            let now = date(v["now"] as! String), z = tz(v["zone"] as! String)
            XCTAssertEqual(WorldClock.isWorking(z, at: now), b(v["working"]), "\(v)")
            XCTAssertEqual(WorldClock.dayNote(here: tz("Asia/Ho_Chi_Minh"), zone: z, at: now), v["dayNote"] as? String, "\(v)")
        }
    }

    func testModesAndPacking() throws {
        let j = try vectors()
        for v in j["modes"] as! [[String: Any]] {
            let m = TravelMode(rawValue: v["name"] as! String)!
            XCTAssertEqual(m.label, v["label"] as? String); XCTAssertEqual(m.blurb, v["blurb"] as? String); XCTAssertEqual(m.tips, v["tips"] as! [String]); XCTAssertEqual(Double(m.textScale), d(v["scale"]), accuracy: 1e-6)
            let tiles = (v["tiles"] as! [[String: Any]]).map { Tile(key: $0["key"] as! String, label: $0["label"] as! String, group: $0["group"] as! String, sub: $0["sub"] as! String) }
            XCTAssertEqual(m.tiles, tiles, m.rawValue)
        }
        for v in j["modeFrom"] as! [[String: Any]] { XCTAssertEqual(TravelMode.from(s(v["name"])).rawValue, v["mode"] as? String) }
        func flat(_ a: [(String, [String])]) -> [String] { a.map { "\($0.0)|" + $0.1.joined(separator: "|") } }
        func want(_ a: Any?) -> [String] { (a as! [[String: Any]]).map { ($0["category"] as! String) + "|" + ($0["items"] as! [String]).joined(separator: "|") } }
        for v in j["packing"] as! [[String: Any]] {
            let m = TravelMode(rawValue: v["mode"] as! String)!
            XCTAssertEqual(flat(Packing.packingTemplate(m)), want(v["pack"]), m.rawValue); XCTAssertEqual(flat(Packing.homeTemplate(m)), want(v["home"]), m.rawValue)
        }
        let got = Packing.items(kind: Packing.pack, template: Packing.packingTemplate(.business), existing: ["passport", "  Power bank ", "something else"]).map { "\($0.kind)|\($0.category)|\($0.text)" }
        XCTAssertEqual(got, (j["packItems"] as! [[String: Any]]).map { "\($0["kind"]!)|\($0["category"]!)|\($0["text"]!)" })
        XCTAssertFalse(got.contains { $0.hasSuffix("|Passport") })
        var items = Packing.items(kind: "pack", template: [("x", ["a", "b", "c"])]); items[0].done = true
        XCTAssertEqual(Packing.progress(items).done, 1); XCTAssertEqual(Packing.progress(items).total, 3)
    }

    func testAllowance() throws {
        let al = try vectors()["allowance"] as! [String: Any]
        for v in al["decode"] as! [[String: Any]] {
            let st = Allowance.decode(v["raw"] as? String); let tag = "\(v["raw"]!)"
            XCTAssertEqual(st.dailyHome, d(v["daily"]), accuracy: 1e-9, tag); XCTAssertEqual(st.enabled, b(v["enabled"]), tag)
            XCTAssertEqual(st.caps.map { "\($0.0.rawValue)=\($0.1)" }, (v["caps"] as! [[String: Any]]).map { "\($0["cat"]!)=\(d($0["value"]))" }, tag)
            XCTAssertEqual(Allowance.encode(st), v["encoded"] as? String, tag)
        }
        let list = (al["expenses"] as! [[String: Any]]).map { o in Expense(title: o["title"] as! String, amountMinor: (o["amountMinor"] as! NSNumber).int64Value, currency: o["currency"] as! String, category: o["category"] as! String,
            dateMillis: (o["dateMillis"] as! NSNumber).int64Value, homeMinor: o["homeMinor"] is NSNull ? nil : (o["homeMinor"] as! NSNumber).int64Value, homeCurrency: o["homeCurrency"] as! String) }
        let rates = (al["rates"] as! [String: NSNumber]).mapValues { $0.doubleValue }
        let caps = (al["caps"] as! [String: NSNumber]).map { (Cat.fromLabel($0.key)!, $0.value.doubleValue) }.sorted { $0.0.rawValue < $1.0.rawValue }
        let settings = AllowanceSettings(dailyHome: d(al["daily"]), caps: caps)
        for zone in ["UTC", "Asia/Ho_Chi_Minh"] {
            for v in al["status_\(zone)"] as! [[String: Any]] {
                let st = Allowance.status(settings, list, day: epochDay(v["day"] as! String), home: "USD", rates: rates, zone: tz(zone)); let tag = "\(zone) \(v["day"]!)"
                XCTAssertEqual(st.spent, d(v["spent"]), accuracy: 1e-9, tag); XCTAssertEqual(st.left, d(v["left"]), accuracy: 1e-9, tag)
                XCTAssertEqual(st.overDaily, b(v["overDaily"]), tag); XCTAssertEqual(st.over, b(v["over"]), tag)
                XCTAssertEqual(st.overCaps.map { $0.cat.rawValue }.sorted(), (v["overCaps"] as! [[String: Any]]).map { $0["cat"] as! String }.sorted(), tag)
            }
            XCTAssertEqual(Allowance.overDays(settings, list, home: "USD", rates: rates, zone: tz(zone)).map { ExpiryLogic.format($0) }, al["overDays_\(zone)"] as! [String], zone)
        }
        XCTAssertEqual(Allowance.overDays(AllowanceSettings(), list, home: "USD", rates: rates, zone: tz("UTC")), [])
    }

    func testHomeValueFreezeAndSos() throws {
        let j = try vectors()
        let r: [String: Double] = ["USD": 1.0, "EUR": 0.9, "VND": 25_000.0]
        for v in j["homeValue"] as! [[String: Any]] {
            let e = Expense(title: "x", amountMinor: (v["amountMinor"] as! NSNumber).int64Value, currency: v["currency"] as! String, dateMillis: 0, homeMinor: v["homeMinor"] is NSNull ? nil : (v["homeMinor"] as! NSNumber).int64Value, homeCurrency: v["homeCurrency"] as! String)
            let got = Insights.homeValue(e, home: "USD", rates: r)
            if v["value"] is NSNull { XCTAssertNil(got) } else { XCTAssertEqual(got!, d(v["value"]), accuracy: 1e-9, "\(v)") }
        }
        for v in j["freeze"] as! [[String: Any]] {
            let got = Insights.freeze(amountMinor: (v["amountMinor"] as! NSNumber).int64Value, currency: v["currency"] as! String, home: v["home"] as! String, rates: r)
            XCTAssertEqual(got, v["result"] is NSNull ? nil : (v["result"] as! NSNumber).int64Value, "\(v)")
        }
        let sos = j["sos"] as! [String: Any]
        for v in sos["sms"] as! [[String: Any]] {
            XCTAssertEqual(SosLogic.smsBody(lat: d(v["lat"]), lon: d(v["lon"]), accuracyM: v["acc"] is NSNull ? nil : Float(truncating: v["acc"] as! NSNumber), ageMinutes: (v["age"] as! NSNumber).int64Value, name: v["name"] as! String), v["text"] as? String)
        }
        for v in sos["target"] as! [[String: Any]] { XCTAssertEqual(SosLogic.smsTarget(v["phone"] as! String), v["target"] as? String) }
        for v in sos["card"] as! [[String: Any]] {
            let c = MedicalCard(fullName: v["fullName"] as! String, bloodGroup: v["bloodGroup"] as! String, allergies: v["allergies"] as! String, conditions: v["conditions"] as! String, medications: v["medications"] as! String, insurance: v["insurance"] as! String, embassy: v["embassy"] as! String)
            XCTAssertEqual(c.isEmpty, b(v["isEmpty"])); XCTAssertEqual(SosLogic.cardLines(c).map { "\($0.0)=\($0.1)" }, (v["lines"] as! [[String]]).map { "\($0[0])=\($0[1])" })
        }
        XCTAssertEqual(SosLogic.lostPassportSteps, sos["lostPassportSteps"] as! [String])
    }
}
