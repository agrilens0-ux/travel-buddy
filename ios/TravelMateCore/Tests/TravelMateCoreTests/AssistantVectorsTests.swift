import XCTest
@testable import TravelMateCore

final class AssistantVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/assistant-vectors.json"))) as! [String: Any]
    }
    private func s(_ v: Any?) -> String? { v is NSNull || v == nil ? nil : v as? String }
    private func b(_ v: Any?) -> Bool { (v as! NSNumber).boolValue }
    private func d(_ v: Any?) -> Double { (v as! NSNumber).doubleValue }

    func testNumberWordsAndSpokenExpenses() throws {
        let j = try vectors()
        for v in j["numbers"] as! [[String: Any]] { XCTAssertEqual(NumberWords.replace(v["text"] as! String), v["result"] as? String, "'\(v["text"]!)'") }
        for v in j["spoken"] as! [[String: Any]] {
            let tag = "'\(v["text"]!)'"; let r = VoiceParser.parse(v["text"] as! String, defaultCurrency: "USD")
            XCTAssertEqual(r != nil, b(v["ok"]), tag)
            if let r = r {
                XCTAssertEqual(r.title, s(v["title"]), tag); XCTAssertEqual(r.amountMinor, (v["amountMinor"] as! NSNumber).int64Value, tag); XCTAssertEqual(r.currency, s(v["currency"]), tag)
                XCTAssertEqual(r.paidBy, s(v["paidBy"]), tag); XCTAssertEqual(r.people, v["people"] as! [String], tag)
                XCTAssertEqual(VoiceParser.parse(v["text"] as! String, defaultCurrency: "VND")?.currency, s(v["currencyWithVndDefault"]), tag)
            }
        }
    }

    func testArrivalNormAndFlags() throws {
        let j = try vectors()
        for v in j["arrival"] as! [[String: Any]] { XCTAssertEqual(ArrivalLogic.needsSetup(last: s(v["last"]), current: s(v["current"])), b(v["needs"]), "\(v)") }
        for v in j["flags"] as! [[String: Any]] { XCTAssertEqual(ArrivalLogic.flag(s(v["iso"])), v["flag"] as? String, "\(v["iso"] ?? "nil")") }
        for v in j["norm"] as! [[String: Any]] { XCTAssertEqual(Assistant.norm(v["text"] as! String), v["norm"] as? String, "'\(v["text"]!)'") }
    }

    func testWhatTheTravellerWantsAndCurrencyQuestions() throws {
        let j = try vectors()
        XCTAssertEqual(Intent.allCases.map { $0.rawValue }, j["intents"] as! [String]); XCTAssertEqual(Target.allCases.map { $0.rawValue }, j["targets"] as! [String])
        for v in j["classify"] as! [[String: Any]] {
            let t = v["text"] as! String
            XCTAssertEqual(Assistant.classify(t).rawValue, v["intent"] as? String, "'\(t)'"); XCTAssertEqual(Assistant.nearbyCategory(Assistant.norm(t)), s(v["nearby"]), "'\(t)'")
        }
        for v in j["currencyAsk"] as! [[String: Any]] {
            let r = Assistant.currencyAsk(v["text"] as! String, defaultFrom: s(v["defaultFrom"]), defaultTo: v["defaultTo"] as! String); let tag = "\(v["text"]!) \(v["defaultFrom"] ?? "nil")"
            XCTAssertEqual(r != nil, b(v["ok"]), tag)
            if let r = r { XCTAssertEqual(r.amount, d(v["amount"]), accuracy: 1e-9, tag); XCTAssertEqual(r.from, s(v["from"]), tag); XCTAssertEqual(r.to, s(v["to"]), tag) }
        }
    }

    func testEveryReplyInThreeSituations() throws {
        func context(_ name: String) -> AssistantContext {
            var c = AssistantContext()
            switch name {
            case "in Vietnam with a saved hotel":
                c.online = false; c.country = "vn"; c.hotelName = "Hotel Lotus"; c.hotelKm = 1.4; c.nextPlanTitle = "Client lunch"; c.nextPlanWhen = "12:30"; c.languageName = "Vietnamese"; c.languageReady = true; c.mapAreas = 2; c.savedAnswers = 3; c.ratesAgeDays = 0
                c.embassyNote = "Indian Embassy +84 24 3824 4989"; c.emergencyNumber = "113"; c.homeCurrency = "USD"; c.localCurrency = "VND"; c.notificationsOn = false; c.backupDaysAgo = 12; c.batteryPercent = 9
                c.convert = { a, f, t in a * (f == "VND" && t == "USD" ? 0.00004 : f == "USD" && t == "VND" ? 25_000.0 : 1.0) }
            case "online but nothing prepared": c.online = true; c.ratesAgeDays = 4; c.convert = { a, f, t in f == t ? a : nil }
            default: break
            }
            return c
        }
        var checked = 0
        for v in try vectors()["replies"] as! [[String: Any]] {
            let tag = "\(v["context"]!) / \(v["intent"]!)"
            let r = Assistant.reply(Intent(rawValue: v["intent"] as! String)!, v["text"] as! String, context(v["context"] as! String))
            XCTAssertEqual(r?.text, s(v["reply"]), tag)
            if let r = r {
                XCTAssertEqual(r.local, b(v["local"]), tag)
                XCTAssertEqual(r.actions.map { "\($0.label)|\($0.target.rawValue)|\($0.arg ?? "-")" }, (v["actions"] as! [[String: Any]]).map { "\($0["label"]!)|\($0["target"]!)|\(s($0["arg"]) ?? "-")" }, tag)
            }
            checked += 1
        }
        XCTAssertEqual(checked, 3 * Intent.allCases.count)
    }

    func testUniversalSearch() throws {
        let items = [SearchItem(kind: "Expense", title: "Lunch in Hanoi", subtitle: "500 dong", target: .EXPENSES), SearchItem(kind: "Plan", title: "Client lunch", subtitle: "12:30 Pho 24", target: .PLAN, arg: "p1"), SearchItem(kind: "Document", title: "Passport", subtitle: "expires 2030", target: .DOCS),
                     SearchItem(kind: "Client", title: "Mr Tran", subtitle: "Tran Ltd, director", target: .CLIENTS), SearchItem(kind: "Expense", title: "Taxi to airport", subtitle: "lunch money", target: .EXPENSES), SearchItem(kind: "Plan", title: "lunch", subtitle: "", target: .PLAN), SearchItem(kind: "Plan", title: "Dinner", subtitle: "after lunch", target: .PLAN)]
        for v in try vectors()["search"] as! [[String: Any]] { XCTAssertEqual(UniversalSearch.search(v["query"] as! String, items).map { $0.title + "|" + $0.subtitle }, v["titles"] as! [String], "'\(v["query"]!)'") }
    }
}
