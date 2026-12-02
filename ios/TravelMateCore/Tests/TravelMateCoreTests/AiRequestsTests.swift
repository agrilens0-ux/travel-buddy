import XCTest
@testable import TravelMateCore

/// The cases of Android's AiRequestsTest: requests are built and replies parsed from fixtures. No network, no real key.
final class AiRequestsTests: XCTestCase {
    private func fail(_ status: Int, _ body: String) -> String { AiReplies.failure(status: status, body: body).message }
    private func obj(_ s: String) -> [String: Any] { try! JSONSerialization.jsonObject(with: Data(s.utf8)) as! [String: Any] }
    private let jpeg = Data([1, 2, 3])

    func testGeminiUrlUsesModelsPathAndNoKey() {
        XCTAssertEqual(AiRequests.geminiUrl(base: "https://generativelanguage.googleapis.com/v1beta/", model: "gemini-flash-latest"), "https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent")
        XCTAssertEqual(AiRequests.geminiUrl(base: "https://x/v1beta", model: "models/gemini-3.8-flash"), "https://x/v1beta/models/gemini-3.8-flash:generateContent")
        XCTAssertFalse(AiRequests.geminiUrl(base: "https://x/v1beta", model: "m").contains("?key="))
    }

    func testDefaultModels() {
        XCTAssertEqual(AiRequests.defaultModel(.gemini, economy: false), "gemini-flash-latest")
        XCTAssertEqual(AiRequests.defaultModel(.gemini, economy: true), "gemini-flash-latest")
        XCTAssertEqual(AiRequests.defaultModel(.openai, economy: false), "gpt-5-mini")
        XCTAssertEqual(AiRequests.defaultModel(.claude, economy: true), "claude-haiku-5-5")
        XCTAssertEqual(AiRequests.defaultModel(.claude, economy: false), Pricing.defaultModel)
        XCTAssertEqual(AiRequests.defaultModel(.custom, economy: false), "")
    }

    func testGeminiBodyShape() {
        let j = obj(AiRequests.geminiBody(system: "SYS", user: "hello", jpeg: nil, maxTokens: 200, noThinking: true))
        XCTAssertEqual((((j["systemInstruction"] as! [String: Any])["parts"] as! [[String: Any]])[0])["text"] as? String, "SYS")
        let c = (j["contents"] as! [[String: Any]])[0]
        XCTAssertEqual(c["role"] as? String, "user"); XCTAssertEqual(((c["parts"] as! [[String: Any]])[0])["text"] as? String, "hello")
        let g = j["generationConfig"] as! [String: Any]
        XCTAssertEqual(g["maxOutputTokens"] as? Int, 200)
        XCTAssertEqual((g["thinkingConfig"] as! [String: Any])["thinkingBudget"] as? Int, 0)
    }

    func testGeminiBodyLeavesRoomForThinkingAndAddsImage() {
        let j = obj(AiRequests.geminiBody(system: "S", user: "u", jpeg: jpeg, maxTokens: 16, noThinking: false))
        let g = j["generationConfig"] as! [String: Any]
        XCTAssertGreaterThanOrEqual(g["maxOutputTokens"] as! Int, 1024); XCTAssertNil(g["thinkingConfig"])
        let img = ((((j["contents"] as! [[String: Any]])[0])["parts"] as! [[String: Any]])[1])["inline_data"] as! [String: Any]
        XCTAssertEqual(img["mime_type"] as? String, "image/jpeg"); XCTAssertEqual(img["data"] as? String, "AQID")
        // a bigger limit is never lowered
        XCTAssertEqual((obj(AiRequests.geminiBody(system: "S", user: "u", jpeg: nil, maxTokens: 3000, noThinking: false))["generationConfig"] as! [String: Any])["maxOutputTokens"] as? Int, 3000)
    }

    func testThinkingOffOnlyFor25() {
        XCTAssertTrue(AiRequests.geminiCanSkipThinking(model: "gemini-2.5-flash", economy: true, low: true))
        XCTAssertFalse(AiRequests.geminiCanSkipThinking(model: "gemini-2.5-pro", economy: true, low: true))
        XCTAssertFalse(AiRequests.geminiCanSkipThinking(model: "gemini-flash-latest", economy: true, low: true))
        XCTAssertFalse(AiRequests.geminiCanSkipThinking(model: "gemini-3.8-flash", economy: true, low: true))
        XCTAssertFalse(AiRequests.geminiCanSkipThinking(model: "gemini-2.5-flash", economy: false, low: false))
        XCTAssertTrue(AiRequests.geminiCanSkipThinking(model: "models/gemini-2.5-flash", economy: false, low: true))
    }

    func testGeminiParsesSuccessBlockedAndEmpty() throws {
        let r = try AiReplies.parseGemini(#"{"candidates":[{"content":{"role":"model","parts":[{"text":"OK"}]},"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":5,"candidatesTokenCount":1,"thoughtsTokenCount":3}}"#)
        XCTAssertEqual(r.text, "OK"); XCTAssertEqual(r.inputTokens, 5); XCTAssertEqual(r.outputTokens, 4); XCTAssertFalse(r.refused)
        let b = try AiReplies.parseGemini(#"{"promptFeedback":{"blockReason":"SAFETY"}}"#)
        XCTAssertTrue(b.refused); XCTAssertEqual(b.text, "")
        XCTAssertTrue(try AiReplies.parseGemini(#"{"candidates":[{"finishReason":"SAFETY"}]}"#).refused)
        XCTAssertThrowsError(try AiReplies.parseGemini("not json")) { XCTAssertTrue(($0 as! AiError).message.contains("could not read")) }
    }

    func testGeminiErrorMessages() {
        let bad = fail(400, #"{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}"#)
        XCTAssertTrue(bad.contains("key is not valid"), bad)
        let quota = fail(429, #"{"error":{"code":429,"message":"You exceeded your current quota","status":"RESOURCE_EXHAUSTED"}}"#)
        XCTAssertTrue(quota.contains("Quota used up"), quota); XCTAssertTrue(quota.contains("exceeded your current quota"))
        let nf = fail(404, #"{"error":{"code":404,"message":"models/gemini-1.5-flash is not found for API version v1beta","status":"NOT_FOUND"}}"#)
        XCTAssertTrue(nf.contains("Model not found"), nf); XCTAssertTrue(nf.contains("gemini-1.5-flash"))
        XCTAssertTrue(fail(403, #"{"error":{"code":403,"message":"Your project has been denied access.","status":"PERMISSION_DENIED"}}"#).contains("permission denied"))
        XCTAssertTrue(fail(400, #"{"error":{"code":400,"message":"User location is not supported for the API use.","status":"FAILED_PRECONDITION"}}"#).contains("region"))
        XCTAssertTrue(fail(403, #"{"error":{"message":"x","status":"PERMISSION_DENIED"}}"#.replacingOccurrences(of: "x", with: "free_tier_verification_required")).contains("verification"))
        XCTAssertTrue(fail(503, #"{"error":{"status":"UNAVAILABLE"}}"#).contains("trouble"))
        XCTAssertTrue(fail(401, "").contains("rejected"))
    }

    func testErrorMessagesNeverEchoAKeyAndAreShort() {
        let m = fail(400, #"{"error":{"message":"bad request for AIzaSyA1234567890abcdefghijkLMN here"}}"#)
        XCTAssertFalse(m.contains("AIzaSyA1234567890"), m); XCTAssertTrue(m.contains("[key]"), m)
        let k = fail(400, #"{"error":{"message":"bad sk-proj_abcdefghij1234 here"}}"#)
        XCTAssertFalse(k.contains("sk-proj"), k)
        let long = fail(400, "{\"error\":{\"message\":\"" + String(repeating: "x", count: 500) + "\"}}")
        XCTAssertEqual(long, "The request was refused by the service (400). The service said: \"" + String(repeating: "x", count: 160) + "\"")
    }

    func testOpenAiAndClaudeErrorsAndParsing() throws {
        XCTAssertTrue(fail(401, #"{"error":{"message":"Incorrect API key provided: sk-abc","type":"invalid_request_error","code":"invalid_api_key"}}"#).contains("key is not valid"))
        XCTAssertTrue(fail(401, #"{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"#).contains("key is not valid"))
        let o = try AiReplies.parseOpenAI(#"{"choices":[{"message":{"content":"Hi"},"finish_reason":"stop"}],"usage":{"prompt_tokens":3,"completion_tokens":2}}"#)
        XCTAssertEqual(o.text, "Hi"); XCTAssertEqual(o.inputTokens, 3)
        let c = try AiReplies.parseClaude(#"{"content":[{"type":"text","text":"Hello"}],"stop_reason":"end_turn","usage":{"input_tokens":7,"output_tokens":2}}"#)
        XCTAssertEqual(c.text, "Hello"); XCTAssertEqual(c.inputTokens, 7); XCTAssertFalse(c.refused)
        XCTAssertTrue(try AiReplies.parseClaude(#"{"content":[],"stop_reason":"refusal"}"#).refused)
    }

    func testImageBodies() {
        let cj = obj(AiRequests.claudeImageBody(model: "claude-haiku-5-5", system: "S", user: "What is this?", jpeg: jpeg, maxTokens: 500))
        XCTAssertEqual(cj["max_tokens"] as? Int, 500); XCTAssertEqual(cj["system"] as? String, "S")
        let parts = ((cj["messages"] as! [[String: Any]])[0])["content"] as! [[String: Any]]
        XCTAssertEqual(parts[0]["type"] as? String, "image"); XCTAssertEqual((parts[0]["source"] as! [String: Any])["data"] as? String, "AQID")
        XCTAssertEqual((parts[0]["source"] as! [String: Any])["media_type"] as? String, "image/jpeg"); XCTAssertEqual(parts[1]["text"] as? String, "What is this?")

        let oj = obj(AiRequests.openAiImageBody(model: "gpt-5-mini", system: "S", user: "Q", jpeg: jpeg, maxTokens: 500, official: true))
        XCTAssertEqual(oj["max_completion_tokens"] as? Int, 1500); XCTAssertNil(oj["max_tokens"])
        let msgs = oj["messages"] as! [[String: Any]]
        XCTAssertEqual(msgs[0]["role"] as? String, "system")
        let content = msgs[1]["content"] as! [[String: Any]]
        XCTAssertEqual(content[0]["text"] as? String, "Q")
        XCTAssertEqual((content[1]["image_url"] as! [String: Any])["url"] as? String, "data:image/jpeg;base64,AQID")
        let cust = obj(AiRequests.openAiImageBody(model: "m", system: "S", user: "Q", jpeg: jpeg, maxTokens: 4000, official: false))
        XCTAssertEqual(cust["max_tokens"] as? Int, 4000); XCTAssertNil(cust["max_completion_tokens"])
    }

    func testPhotoSizing() {
        XCTAssertTrue(GuidePhoto.targetSize(4000, 3000) == (1280, 960))
        XCTAssertTrue(GuidePhoto.targetSize(3000, 4000) == (960, 1280))
        XCTAssertTrue(GuidePhoto.targetSize(800, 600) == (800, 600))
        XCTAssertTrue(GuidePhoto.targetSize(0, 5) == (1, 1))
        XCTAssertEqual(GuidePhoto.sampleSize(1000, 800), 1); XCTAssertEqual(GuidePhoto.sampleSize(2600, 2000), 2); XCTAssertEqual(GuidePhoto.sampleSize(5200, 4000), 4)
    }

    func testPhotoTexts() {
        XCTAssertTrue(GuidePhoto.question("").hasPrefix("What is this"))
        XCTAssertTrue(GuidePhoto.question("Rome, Italy").contains("Rome, Italy"))
        XCTAssertTrue(GuidePhoto.offlineText([]).contains("No readable text"))
        let t = GuidePhoto.offlineText([" Colosseo ", "", "Ingresso"])
        XCTAssertTrue(t.contains("Colosseo\nIngresso")); XCTAssertTrue(t.contains("cannot recognise what"))
        XCTAssertTrue(GuidePhoto.sendNotice("Gemini (Google)").contains("uploaded to Gemini (Google)"))
        XCTAssertTrue(GuidePhoto.system.contains("History") && GuidePhoto.system.contains("Visiting tips"))
        XCTAssertTrue(GuidePhoto.system.hasPrefix("You are the pocket guide") && GuidePhoto.system.hasSuffix("Keep it under 300 words."))
    }

    func testCameraSummaryJoinsAndChunks() {
        XCTAssertEqual(CameraSummary.joinOriginal([" a ", "", "b"]), "a\nb")
        XCTAssertEqual(CameraSummary.chunks(["one", "two"], max: 100), ["one\ntwo"])
        XCTAssertEqual(CameraSummary.chunks(["aaaa", "bbbb"], max: 6), ["aaaa", "bbbb"])
        XCTAssertEqual(CameraSummary.chunks(["abcdefg"], max: 3), ["abc", "def", "g"])
        XCTAssertTrue(CameraSummary.chunks([]).isEmpty)
        XCTAssertEqual(CameraSummary.joinTranslated(["X ", "", "Y"]), "X\nY")
    }
}
