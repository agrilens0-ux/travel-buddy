import XCTest
@testable import TravelMateCore

final class DocsVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/docs-vectors.json"))) as! [String: Any]
    }
    private func i64(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }
    private func opt64(_ v: Any?) -> Int64? { v is NSNull ? nil : i64(v) }
    private func today(_ j: [String: Any]) -> Int64 { let p = (j["today"] as! String).split(separator: "-").map { Int($0)! }; return ExpiryLogic.epochDay(year: p[0], month: p[1], day: p[2])! }

    func testThresholds() throws { XCTAssertEqual(ExpiryLogic.thresholds, (try vectors()["thresholds"] as! [NSNumber]).map { $0.intValue }) }

    func testParseAndFormat() throws {
        let j = try vectors()
        for v in j["parse"] as! [[String: Any]] { XCTAssertEqual(ExpiryLogic.parseDate(v["text"] as! String), opt64(v["day"]), "parse '\(v["text"]!)'") }
        for v in j["format"] as! [[String: Any]] { XCTAssertEqual(ExpiryLogic.format(i64(v["day"])), v["text"] as? String) }
    }

    func testStatusDescribePassport() throws {
        let j = try vectors(); let t = today(j)
        XCTAssertEqual(t, 20784)
        for v in j["status"] as! [[String: Any]] {
            let day = i64(v["day"]); let tag = "day \(day)"
            XCTAssertEqual(ExpiryLogic.daysLeft(day, today: t), i64(v["daysLeft"]), tag)
            XCTAssertEqual(ExpiryLogic.status(day, today: t).rawValue, v["status"] as? String, tag)
            XCTAssertEqual(ExpiryLogic.describe(day, today: t), v["describe"] as? String, tag)
            XCTAssertEqual(ExpiryLogic.passportWarning(type: "Passport", expiryDay: day, today: t), v["passport"] as? String, tag)
            XCTAssertEqual(ExpiryLogic.passportWarning(type: "Visa", expiryDay: day, today: t), v["visa"] as? String, tag)
        }
        let n = j["noExpiry"] as! [String: Any]
        XCTAssertEqual(ExpiryLogic.status(nil, today: t).rawValue, n["status"] as? String); XCTAssertEqual(ExpiryLogic.describe(nil, today: t), n["describe"] as? String)
    }

    func testNotify() throws {
        for v in try vectors()["notify"] as! [[String: Any]] {
            XCTAssertEqual(ExpiryLogic.thresholdToNotify(daysLeft: i64(v["daysLeft"]), lastNotified: opt64(v["last"]).map { Int($0) }).map { Int64($0) }, opt64(v["stage"]), "\(v)")
        }
    }

    func testLeaveBy() throws {
        let j = try vectors()
        for v in j["leaveBy"] as! [[String: Any]] {
            let r = LeaveBy.estimate(straightLineM: (v["meters"] as! NSNumber).doubleValue, eventAtMillis: 1_800_000_000_000)
            XCTAssertEqual(r.leaveAtMillis, i64(v["leaveAt"]), "\(v)"); XCTAssertEqual(r.travelMinutes, (v["minutes"] as! NSNumber).intValue); XCTAssertEqual(r.walking, (v["walking"] as! NSNumber).boolValue)
        }
        for v in j["fromRoute"] as! [[String: Any]] {
            let r = LeaveBy.fromRoute(durationSeconds: (v["seconds"] as! NSNumber).doubleValue, walking: false, eventAtMillis: 1_800_000_000_000, bufferMinutes: 15)
            XCTAssertEqual(r.leaveAtMillis, i64(v["leaveAt"]), "\(v)"); XCTAssertEqual(r.travelMinutes, (v["minutes"] as! NSNumber).intValue)
        }
    }

    func testCalendarRoundTripEveryDayOf400Years() {
        var d: Int64 = ExpiryLogic.epochDay(year: 1900, month: 1, day: 1)!
        for _ in 0..<(400 * 366) {
            let c = ExpiryLogic.civil(fromEpochDay: d)
            XCTAssertEqual(ExpiryLogic.epochDay(year: c.year, month: c.month, day: c.day), d)
            d += 1
        }
    }

    func testVaultEncryptsAndDetectsTampering() throws {
        let key = CryptoBox.newKey(); let plain = Data("passport photo bytes".utf8)
        let blob = try Vault.seal(plain, key: key)
        XCTAssertNotEqual(blob, plain); XCTAssertFalse(blob.range(of: plain) != nil)
        XCTAssertEqual(try Vault.open(blob, key: key), plain)
        XCTAssertThrowsError(try Vault.open(blob, key: CryptoBox.newKey()))
        var bad = blob; bad[bad.count - 1] ^= 1
        XCTAssertThrowsError(try Vault.open(bad, key: key))
        XCTAssertThrowsError(try Vault.seal(plain, key: Data(count: 5)))
    }

    func testTrashEmptiesAfter30Days() {
        let now: Int64 = 10_000_000_000
        let day: Int64 = 86_400_000
        let docs = [DocumentItem(id: 1, type: "Passport", title: "a", deletedAt: now - 31 * day), DocumentItem(id: 2, type: "Visa", title: "b", deletedAt: now - 29 * day), DocumentItem(id: 3, type: "Visa", title: "c")]
        XCTAssertEqual(Vault.expiredTrash(docs, now: now).map { $0.id }, [1])
    }
}

final class ReminderPlanTests: XCTestCase {
    let today = ExpiryLogic.epochDay(year: 2026, month: 11, day: 27)!

    func testRemindersAreScheduledForFutureStagesOnly() {
        let d = DocumentItem(id: 1, type: "Passport", title: "Passport", expiryDay: today + 100)
        let p = ExpiryReminders.plan([d], today: today)
        XCTAssertEqual(p.map { $0.threshold }, [90, 30, 7, 0, -1])         // 180 is already past
        XCTAssertEqual(p[0].day, today + 10)
        XCTAssertEqual(p[3].text, "Passport: expires today")
        XCTAssertEqual(p[4].text, "Passport: expired 1 day ago")
    }
    func testTrashedAndUndatedAreSkippedAndLimitHolds() {
        let docs = [DocumentItem(id: 1, type: "Visa", title: "a", expiryDay: today + 400, deletedAt: 5), DocumentItem(id: 2, type: "Visa", title: "b")]
        XCTAssertTrue(ExpiryReminders.plan(docs, today: today).isEmpty)
        let many = (1...40).map { DocumentItem(id: Int64($0), type: "Other", title: "d\($0)", expiryDay: today + 500 + Int64($0)) }
        XCTAssertEqual(ExpiryReminders.plan(many, today: today).count, 60)
        XCTAssertEqual(ExpiryReminders.plan(many, today: today, limit: 5).count, 5)
    }
}
