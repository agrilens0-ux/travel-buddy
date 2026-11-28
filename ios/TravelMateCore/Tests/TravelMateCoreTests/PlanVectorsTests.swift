import XCTest
@testable import TravelMateCore

final class PlanVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/plan-vectors.json"))) as! [String: Any]
    }
    private func i64(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }
    private func opt64(_ v: Any?) -> Int64? { v is NSNull ? nil : i64(v) }

    func testTimeParsing() throws {
        for v in try vectors()["time"] as! [[String: Any]] { XCTAssertEqual(PlanTime.parse(v["text"] as! String).map { Int64($0) }, opt64(v["minutes"]), "'\(v["text"]!)'") }
    }

    func testToMillisInThreeZones() throws {
        let day = ExpiryLogic.epochDay(year: 2026, month: 12, day: 25)!
        for v in try vectors()["toMillis"] as! [[String: Any]] {
            XCTAssertEqual(PlanTime.toMillis(epochDay: day, time: v["time"] as! String, zone: TimeZone(identifier: v["zone"] as! String)!), opt64(v["millis"]), "\(v)")
        }
    }

    func testReminderTiming() throws {
        let j = try vectors()
        for v in j["delay"] as! [[String: Any]] { XCTAssertEqual(Reminders.delayMillis(event: i64(v["event"]), now: i64(v["now"])), opt64(v["delay"]), "\(v)") }
        for v in j["lead"] as! [[String: Any]] { XCTAssertEqual(Reminders.describeLead(event: i64(v["minutes"]) * 60_000, now: 0), v["text"] as? String, "\(v)") }
    }

    func testIcsIsByteForByteTheSameAsAndroid() throws {
        let j = try vectors()
        let events = (j["events"] as! [[String: Any]]).map { o in
            PlanEvent(id: i64(o["id"]), title: o["title"] as! String, timeMillis: i64(o["timeMillis"]), notes: o["notes"] as! String, placeName: o["placeName"] as? String,
                      lat: o["lat"] is NSNull ? nil : (o["lat"] as! NSNumber).doubleValue, lon: o["lon"] is NSNull ? nil : (o["lon"] as! NSNumber).doubleValue) }
        let now: Int64 = 1_800_000_000_000 - 1000
        XCTAssertEqual(Ics.build(events, now: now), j["ics"] as? String)
        XCTAssertEqual(Ics.build([], now: 1_800_000_000_000), j["icsEmpty"] as? String)
    }
}
