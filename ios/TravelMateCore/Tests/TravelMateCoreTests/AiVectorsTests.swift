import XCTest
@testable import TravelMateCore

final class AiVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/ai-vectors.json"))) as! [String: Any]
    }
    private func s(_ v: Any?) -> String? { v is NSNull || v == nil ? nil : v as? String }
    private func b(_ v: Any?) -> Bool { (v as! NSNumber).boolValue }
    private func i(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }
    private func d(_ v: Any?) -> Double { (v as! NSNumber).doubleValue }

    func testPrivacyScrubbing() throws {
        for v in try vectors()["scrub"] as! [[String: Any]] {
            let r = Scrubber.scrub(v["input"] as! String); let tag = v["input"] as! String
            XCTAssertEqual(r.text, v["text"] as? String, tag); XCTAssertEqual(r.removed, v["removed"] as! [String], tag)
        }
    }

    func testPromptsAndPlanReading() throws {
        let j = try vectors(); let p = j["prompts"] as! [String: Any]
        XCTAssertEqual(Prompts.guideSystem, p["guide"] as? String); XCTAssertEqual(Prompts.insightSystem, p["insight"] as? String); XCTAssertEqual(Prompts.planSystem, p["plan"] as? String)
        XCTAssertEqual(Prompts.guideMaxTokens, i(p["guideMax"])); XCTAssertEqual(Prompts.planMaxTokens, i(p["planMax"])); XCTAssertEqual(Prompts.insightMaxTokens, i(p["insightMax"]))
        for v in j["planRequest"] as! [[String: Any]] {
            let r = Prompts.PlanRequest(where_: v["where"] as! String, date: v["date"] as! String, start: v["start"] as! String, end: v["end"] as! String, interests: v["interests"] as! String, budget: v["budget"] as! String,
                                        pace: v["pace"] as! String, group: v["group"] as! String, busy: v["busy"] as! String, notes: v["notes"] as! String)
            XCTAssertEqual(r.toText(), v["text"] as? String)
        }
        for v in j["parsePlan"] as! [[String: Any]] {
            let plan = Prompts.parsePlan(v["reply"] as! String); let tag = v["reply"] as! String
            XCTAssertEqual(plan != nil, b(v["ok"]), tag)
            if let plan = plan {
                XCTAssertEqual(plan.summary, s(v["summary"]) ?? "", tag)
                XCTAssertEqual(plan.stops.map { "\($0.time)|\($0.title)|\($0.note)" }, (v["stops"] as! [[String: Any]]).map { "\($0["time"]!)|\($0["title"]!)|\($0["note"]!)" }, tag)
                XCTAssertEqual(plan.tips, v["tips"] as! [String], tag)
            }
        }
    }

    func testProvidersKeysAndAddresses() throws {
        let j = try vectors()
        for v in j["providers"] as! [[String: Any]] {
            let p = Provider.fromId(v["id"] as? String)
            XCTAssertEqual(p.id, v["id"] as? String); XCTAssertEqual(p.label, v["label"] as? String); XCTAssertEqual(p.defaultBase, v["base"] as? String); XCTAssertEqual(p.keyPrefix, s(v["prefix"])); XCTAssertEqual(p.keyHelp, v["help"] as? String); XCTAssertEqual(p.note, v["note"] as? String)
        }
        for v in j["fromId"] as! [[String: Any]] { XCTAssertEqual(Provider.fromId(s(v["id"])).id, v["provider"] as? String) }
        for v in j["keys"] as! [[String: Any]] { XCTAssertEqual(Provider.fromId(v["provider"] as? String).looksLikeKey(v["key"] as! String), b(v["ok"]), "\(v)") }
        for v in j["bases"] as! [[String: Any]] { XCTAssertEqual(Provider.claude.validBase(v["url"] as! String), b(v["valid"]), "\(v["url"]!)") }
    }

    func testModelChoiceAndPrices() throws {
        let j = try vectors()
        for v in j["models"] as! [[String: Any]] {
            let p = Provider.fromId(v["provider"] as? String); let ids = v["ids"] as! [String]
            XCTAssertEqual(ModelPicker.chatModels(p, ids), v["chat"] as! [String], p.id); XCTAssertEqual(ModelPicker.pickCheap(p, ids), s(v["cheap"]), p.id)
        }
        for v in j["reasoning"] as! [[String: Any]] { XCTAssertEqual(ModelPicker.isReasoning(Provider.fromId(v["provider"] as? String), v["model"] as! String), b(v["reasoning"]), "\(v)") }
        let pr = j["pricing"] as! [String: Any]
        XCTAssertEqual(Pricing.models.map { "\($0.id)|\($0.label)|\($0.inPerM)|\($0.outPerM)|\($0.note)|\($0.fallbacks)" }, (pr["models"] as! [[String: Any]]).map { "\($0["id"]!)|\($0["label"]!)|\(d($0["in"]))|\(d($0["out"]))|\($0["note"]!)|\(b($0["fallbacks"]))" })
        XCTAssertEqual(Pricing.defaultModel, pr["default"] as? String)
        for v in pr["cost"] as! [[String: Any]] { XCTAssertEqual(Pricing.cost(v["model"] as! String, inTokens: i(v["in"]), outTokens: i(v["out"])), d(v["cost"]), accuracy: 1e-12, "\(v)") }
        for v in pr["tokens"] as! [[String: Any]] { XCTAssertEqual(Pricing.estimateTokens(v["text"] as! String), i(v["tokens"]), "\(v["text"]!)") }
        for v in pr["worst"] as! [[String: Any]] { XCTAssertEqual(Pricing.worstCase(v["model"] as! String, promptChars: Int(i(v["chars"])), maxOut: i(v["max"])), d(v["worst"]), accuracy: 1e-12) }
        let bu = j["budget"] as! [String: Any]
        for v in bu["allowed"] as! [[String: Any]] { XCTAssertEqual(Budget.allowed(used: d(v["used"]), cap: d(v["cap"]), worstCase: d(v["worst"])), b(v["ok"]), "\(v)") }
        for v in bu["monthKey"] as! [[String: Any]] { let p = (v["date"] as! String).split(separator: "-").map { Int($0)! }; XCTAssertEqual(Budget.monthKey(year: p[0], month: p[1]), v["key"] as? String) }
    }

    func testGatewayRulesAndHowRepliesAreRead() throws {
        let j = try vectors(); let g = j["gateway"] as! [String: Any]
        for v in g["economyCap"] as! [[String: Any]] { XCTAssertEqual(AiGateway.economyCap(AiKind(rawValue: v["kind"] as! String)!), i(v["cap"])) }
        XCTAssertEqual(AiGateway.effectiveMax(.guide, requested: 8000, economy: true), 1500); XCTAssertEqual(AiGateway.effectiveMax(.guide, requested: 8000, economy: false), 8000); XCTAssertEqual(AiGateway.effectiveMax(.test, requested: 10, economy: true), 10)
        for v in g["hash"] as! [[String: Any]] { XCTAssertEqual(AiGateway.hash(Provider.fromId(v["provider"] as? String), v["model"] as! String, v["system"] as! String, v["user"] as! String), v["hash"] as? String) }
        func check(_ key: String, _ parse: (String) throws -> AiResult) {
            for v in j[key] as! [[String: Any]] {
                let reply = v["reply"] as! String
                if let e = s(v["error"]) { XCTAssertThrowsError(try parse(reply), reply) { XCTAssertEqual(($0 as? AiError)?.message, e) } }
                else { let r = try! parse(reply); XCTAssertEqual(r.text, v["text"] as? String, reply); XCTAssertEqual(r.inputTokens, i(v["in"]), reply); XCTAssertEqual(r.outputTokens, i(v["out"]), reply); XCTAssertEqual(r.refused, b(v["refused"]), reply) }
            }
        }
        check("openAiParse", AiReplies.parseOpenAI); check("geminiParse", AiReplies.parseGemini)
        for v in j["failures"] as! [[String: Any]] { XCTAssertEqual(AiReplies.failure(status: Int(i(v["status"])), body: v["body"] as! String).message, v["message"] as? String, "\(v["status"]!)") }
    }

    func testClaudeReplyIsReadAndRefusalsAreSeen() throws {
        let ok = try AiReplies.parseClaude("""
        {"content":[{"type":"text","text":"Bonjour"},{"type":"thinking","text":"hidden"},{"type":"text","text":" ami"}],"usage":{"input_tokens":11,"output_tokens":3},"stop_reason":"end_turn"}
        """)
        XCTAssertEqual(ok, AiResult(text: "Bonjour ami", inputTokens: 11, outputTokens: 3, refused: false))
        XCTAssertTrue(try AiReplies.parseClaude("{\"content\":[],\"stop_reason\":\"refusal\"}").refused)
        XCTAssertThrowsError(try AiReplies.parseClaude("nope"))
    }
}
