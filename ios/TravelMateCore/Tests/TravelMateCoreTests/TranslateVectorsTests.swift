import XCTest
@testable import TravelMateCore

final class TranslateVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/translate-vectors.json"))) as! [String: Any]
    }
    private func s(_ v: Any?) -> String? { v is NSNull || v == nil ? nil : v as? String }
    private func i(_ v: Any?) -> Int { (v as! NSNumber).intValue }
    private func l(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }
    private func b(_ v: Any?) -> Bool { (v as! NSNumber).boolValue }

    func testPhrasebook() throws {
        let j = try vectors(); let pb = j["phrasebook"] as! [String: Any]
        let cats = (pb["categories"] as! [[String: Any]]).map { ($0["name"] as! String) + "|" + ($0["phrases"] as! [String]).joined(separator: "|") }
        XCTAssertEqual(PhrasebookData.categories.map { "\($0.0)|" + $0.1.joined(separator: "|") }, cats)
        let lim = pb["limits"] as! [String: Any]
        XCTAssertEqual(PhrasebookData.maxOwn, i(lim["maxOwn"])); XCTAssertEqual(PhrasebookData.maxLen, i(lim["maxLen"])); XCTAssertEqual(PhrasebookData.favourites, lim["favourites"] as? String); XCTAssertEqual(PhrasebookData.own, lim["own"] as? String)
        for v in j["parseOwn"] as! [[String: Any]] {
            let r = PhrasebookData.parseOwn(s(v["raw"])); XCTAssertEqual(r.count, i(v["count"]), "\(v["raw"] ?? "nil")"); XCTAssertEqual(Array(r.prefix(5)), v["list"] as! [String]); XCTAssertEqual(PhrasebookData.encodeOwn(Array(r.prefix(3))), v["encoded"] as? String)
        }
        for v in j["addOwn"] as! [[String: Any]] {
            let own = (v["own"] as! [String]) + (i(v["ownCount"]) > 3 ? (4...i(v["ownCount"])).map { "own \($0)" } : [])
            let r = PhrasebookData.addOwn(own, v["text"] as! String); let tag = "\(v["text"]!)"
            XCTAssertEqual(r.list.count, i(v["resultCount"]), tag); XCTAssertEqual(r.list.last, s(v["last"]), tag); XCTAssertEqual(r.reason, s(v["reason"]), tag)
        }
        for v in j["quick"] as! [[String: Any]] { XCTAssertEqual(PhrasebookData.quick(own: v["own"] as! [String], starred: Set(v["starred"] as! [String]), limit: i(v["limit"])), v["result"] as! [String]) }
    }

    func testLanguages() throws {
        let j = try vectors()
        for v in j["langNames"] as! [[String: Any]] { XCTAssertEqual(LangData.name(v["code"] as! String), v["name"] as? String) }
        for v in j["suggest"] as! [[String: Any]] { XCTAssertEqual(LangData.suggest(s(v["country"])), v["packs"] as! [String], "\(v["country"] ?? "nil")") }
        for v in j["unused"] as! [[String: Any]] { XCTAssertEqual(LangData.unused(downloaded: Set(v["downloaded"] as! [String]), countryIso: s(v["country"])), v["unused"] as! [String], "\(v)") }
    }

    func testListeningRules() throws {
        let j = try vectors(); let lim = j["idleLimits"] as! [String: Any]
        XCTAssertEqual(TalkIdle.silenceMs, l(lim["silence"])); XCTAssertEqual(TalkIdle.maxMs, l(lim["max"]))
        for v in j["idle"] as! [[String: Any]] { XCTAssertEqual(TalkIdle.reason(now: l(v["now"]), startedAt: l(v["startedAt"]), lastActivity: l(v["lastActivity"])), s(v["reason"]), "\(v)") }
        for v in j["talkFilter"] as! [[String: Any]] { XCTAssertEqual(TalkFilter.usable(v["text"] as! String, previous: s(v["previous"]), sincePreviousMs: l(v["sinceMs"])), b(v["usable"]), "\(v)") }
    }

    func testSavedConversation() throws {
        let c = (try vectors())["chat"] as! [String: Any]
        let lines = (c["lines"] as! [[String: Any]]).map { ChatLog.Line(mine: b($0["mine"]), big: $0["big"] as! String, small: $0["small"] as! String, time: l($0["time"])) }
        for v in c["search"] as! [[String: Any]] { XCTAssertEqual(lines.map { ChatLog.matches(v["query"] as! String, $0) }, (v["matches"] as! [NSNumber]).map { $0.boolValue }, "'\(v["query"]!)'") }
        let utc = TimeZone(identifier: "UTC")!
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = utc; f.dateFormat = "d MMM yyyy"
        let t = DateFormatter(); t.locale = Locale(identifier: "en_US_POSIX"); t.timeZone = utc; t.dateFormat = "HH:mm"
        let df: (Int64) -> String = { f.string(from: Date(timeIntervalSince1970: Double($0) / 1000)) }, tf: (Int64) -> String = { t.string(from: Date(timeIntervalSince1970: Double($0) / 1000)) }
        func day(_ iso: String) -> Int64 { let p = iso.split(separator: "-").map { Int($0)! }; return ExpiryLogic.epochDay(year: p[0], month: p[1], day: p[2])! }
        let today = day("2027-01-15")
        for v in c["days"] as! [[String: Any]] { XCTAssertEqual(ChatLog.dayLabel(day(v["day"] as! String), today: today, zone: utc, format: df), v["label"] as? String, "\(v["day"]!)") }
        for v in c["dayOf"] as! [[String: Any]] { XCTAssertEqual(ExpiryLogic.format(ChatLog.day(l(v["millis"]), zone: utc)), v["day"] as? String, "\(v["millis"]!)") }
        XCTAssertEqual(ChatLog.export(lines, dateFormat: df, timeFormat: tf), c["export"] as? String)
        XCTAssertEqual(ChatLog.export([], dateFormat: df, timeFormat: tf), c["exportEmpty"] as? String)
    }
}
