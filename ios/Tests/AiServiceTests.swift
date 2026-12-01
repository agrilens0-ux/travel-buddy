import XCTest
import TravelMateCore
@testable import TravelMate

final class AiServiceTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private func settings() -> AiSettingsStore { AiSettingsStore(defaults: UserDefaults(suiteName: UUID().uuidString)!, secrets: MemorySecretStore()) }

    /// A fake internet: records every request and answers from a list.
    final class Net {
        var requests: [URLRequest] = []; var answers: [(Int, String)]
        init(_ a: [(Int, String)]) { answers = a }
        func send(_ r: URLRequest) async throws -> (Data, Int) { requests.append(r); let a = answers.isEmpty ? (200, "{}") : answers.removeFirst(); return (Data(a.1.utf8), a.0) }
    }
    private func gateway(_ s: AiSettingsStore, _ net: Net) -> AiGatewayService { AiGatewayService(settings: s, cache: AiCache(directory: dir()), send: net.send) }
    private let openAIOk = (200, #"{"choices":[{"message":{"content":"Use the metro."},"finish_reason":"stop"}],"usage":{"prompt_tokens":40,"completion_tokens":10}}"#)

    func testSettingsAreOffByDefaultAndKeysStayInTheSecretStore() {
        let s = settings()
        XCTAssertFalse(s.enabled); XCTAssertTrue(s.economy); XCTAssertEqual(s.provider, .claude); XCTAssertEqual(s.model(), "claude-haiku-5-5"); XCTAssertEqual(s.tokenCap, 300_000)
        s.setApiKey(.openai, "  sk-testkey1234567890  "); XCTAssertEqual(s.apiKey(.openai), "sk-testkey1234567890"); XCTAssertEqual(s.keyHint(.openai), "…7890"); XCTAssertFalse(s.hasKey(.claude))
        s.provider = .openai; XCTAssertEqual(s.model(), "gpt-5-mini"); s.setModel(.openai, "gpt-4.1"); XCTAssertEqual(s.model(), "gpt-4.1")
        s.wipe(); XCTAssertFalse(s.hasKey(.openai)); XCTAssertNil(s.chosenModel(.openai))
    }

    func testUsageIsCountedAndResetsAndPricesApply() {
        let s = settings(); s.provider = .claude; s.setModel(.claude, "claude-haiku-5-5")
        XCTAssertEqual(s.record(.claude, 1_000_000, 1_000_000), 0.6, accuracy: 1e-9); XCTAssertEqual(s.usedTokensTotal(), 2_000_000)
        s.noteCacheHit(); XCTAssertEqual(s.cacheHits(), 1); s.resetUsage(); XCTAssertEqual(s.usedTokensTotal(), 0)
        XCTAssertFalse(s.pricesKnown(.openai)); s.setPrices(.openai, inPerM: 0.25, outPerM: 2); XCTAssertTrue(s.pricesKnown(.openai)); XCTAssertEqual(s.cost(.openai, 1_000_000, 500_000), 1.25, accuracy: 1e-9)
    }

    func testAskSendsToTheChosenServiceCountsTokensAndRemembersTheAnswer() async throws {
        let s = settings(); s.provider = .openai; s.setApiKey(.openai, "sk-testkey1234567890"); let net = Net([openAIOk]); let g = gateway(s, net)
        let r = try await g.ask(.guide, system: Prompts.guideSystem, user: "How do I get to the old town?", maxTokens: 8000, effort: .low)
        XCTAssertEqual(r.text, "Use the metro."); XCTAssertFalse(r.cached); XCTAssertEqual(s.usedTokensTotal(), 50)
        let req = net.requests[0]
        XCTAssertEqual(req.url?.absoluteString, "https://api.openai.com/v1/chat/completions"); XCTAssertEqual(req.value(forHTTPHeaderField: "Authorization"), "Bearer sk-testkey1234567890")
        let body = try JSONSerialization.jsonObject(with: req.httpBody!) as! [String: Any]
        XCTAssertEqual(body["model"] as? String, "gpt-5-mini"); XCTAssertEqual(body["max_completion_tokens"] as? Int, 1500); XCTAssertEqual(body["reasoning_effort"] as? String, "low")      // economy caps the answer and the thinking
        XCTAssertTrue(((body["messages"] as! [[String: Any]])[0]["content"] as! String).hasSuffix("Be brief: use as few words as possible while staying accurate and useful."))
        let again = try await g.ask(.guide, system: Prompts.guideSystem, user: "How do I get to the old town?", maxTokens: 8000, effort: .low)       // the same question again
        XCTAssertTrue(again.cached); XCTAssertEqual(again.text, "Use the metro."); XCTAssertEqual(net.requests.count, 1); XCTAssertEqual(s.cacheHits(), 1); XCTAssertEqual(s.usedTokensTotal(), 50)
    }

    func testNothingIsSentWithoutAKeyOrOverTheMonthlyLimit() async {
        let s = settings(); s.provider = .openai; let net = Net([openAIOk]); let g = gateway(s, net)
        do { _ = try await g.ask(.guide, system: "s", user: "q", maxTokens: 100, effort: .low); XCTFail("no key") } catch { XCTAssertTrue((error as? AiError)?.message.contains("No API key") ?? false) }
        s.setApiKey(.openai, "sk-testkey1234567890"); s.tokenCap = 1000; s.record(.openai, 900, 90)
        do { _ = try await g.ask(.guide, system: "s", user: "q", maxTokens: 100, effort: .low); XCTFail("over the limit") } catch { XCTAssertTrue((error as? AiError)?.message.contains("monthly limit") ?? false) }
        XCTAssertTrue(net.requests.isEmpty)
        s.provider = .custom; s.setApiKey(.custom, "anything-long-enough"); s.setModel(.custom, "some-model"); s.customBase = "http://insecure.example.com"
        do { _ = try await g.ask(.guide, system: "s", user: "q", maxTokens: 100, effort: .low); XCTFail("insecure address") } catch { XCTAssertTrue((error as? AiError)?.message.contains("https://") ?? false) }
    }

    func testRefusalsAreNotSavedAndBadKeysAreWordedPlainly() async throws {
        let s = settings(); s.provider = .openai; s.setApiKey(.openai, "sk-testkey1234567890")
        let net = Net([(200, #"{"choices":[{"message":{"content":null,"refusal":"no"}}]}"#), (401, "{}")]); let g = gateway(s, net)
        let r = try await g.ask(.guide, system: "s", user: "bad request", maxTokens: 100, effort: .low)
        XCTAssertTrue(r.refused); XCTAssertNil(g.cachedAnswer(.guide, system: "s", user: "bad request"))
        do { _ = try await g.ask(.guide, system: "s", user: "another", maxTokens: 100, effort: .low); XCTFail("401") } catch { XCTAssertEqual((error as? AiError)?.message, "The key was rejected (not accepted by the service). Check it in Settings.") }
    }

    func testRetriesOncePlainlyWhenAServiceRejectsASetting() async throws {
        let s = settings(); s.provider = .openai; s.setApiKey(.openai, "sk-testkey1234567890"); s.economy = false
        let net = Net([(400, #"{"error":{"message":"Unsupported parameter: reasoning_effort"}}"#), openAIOk]); let g = gateway(s, net)
        _ = try await g.ask(.plan, system: "s", user: "plan it", maxTokens: 12000, effort: .medium)
        XCTAssertEqual(net.requests.count, 2)
        let first = try JSONSerialization.jsonObject(with: net.requests[0].httpBody!) as! [String: Any]
        let second = try JSONSerialization.jsonObject(with: net.requests[1].httpBody!) as! [String: Any]
        XCTAssertEqual(first["reasoning_effort"] as? String, "medium"); XCTAssertNil(second["reasoning_effort"]); XCTAssertNotNil(second["max_tokens"])      // the plainest request
    }

    func testGeminiAndClaudeRequestsAreShapedForTheirServices() async throws {
        let s = settings(); s.provider = .gemini; s.setApiKey(.gemini, "AIzaSyABCDEFGHIJKL"); s.setModel(.gemini, "models/gemini-2.5-flash")
        let net = Net([(200, #"{"candidates":[{"content":{"parts":[{"text":"Hi"}]},"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":5,"candidatesTokenCount":1}}"#),
                       (200, #"{"content":[{"type":"text","text":"Bonjour"}],"usage":{"input_tokens":4,"output_tokens":2}}"#)]); let g = gateway(s, net)
        _ = try await g.ask(.guide, system: "s", user: "q1", maxTokens: 1000, effort: .low)
        XCTAssertEqual(net.requests[0].url?.absoluteString, "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"); XCTAssertEqual(net.requests[0].value(forHTTPHeaderField: "x-goog-api-key"), "AIzaSyABCDEFGHIJKL")
        let gb = try JSONSerialization.jsonObject(with: net.requests[0].httpBody!) as! [String: Any]
        XCTAssertEqual(((gb["generationConfig"] as! [String: Any])["thinkingConfig"] as! [String: Any])["thinkingBudget"] as? Int, 0)
        s.provider = .claude; s.setApiKey(.claude, "sk-ant-abcdefghijkl")
        let r = try await g.ask(.guide, system: "s", user: "q2", maxTokens: 1000, effort: .low); XCTAssertEqual(r.text, "Bonjour")
        let c = net.requests[1]
        XCTAssertEqual(c.url?.absoluteString, "https://api.anthropic.com/v1/messages"); XCTAssertEqual(c.value(forHTTPHeaderField: "x-api-key"), "sk-ant-abcdefghijkl"); XCTAssertEqual(c.value(forHTTPHeaderField: "anthropic-version"), "2023-06-01")
        let cb = try JSONSerialization.jsonObject(with: c.httpBody!) as! [String: Any]
        XCTAssertEqual(cb["model"] as? String, "claude-haiku-5-5"); XCTAssertEqual(cb["max_tokens"] as? Int, 1000)
    }

    func testListingModelsChecksTheKeyForFreeAndKeepsChatModelsOnly() async throws {
        let s = settings(); s.provider = .openai; s.setApiKey(.openai, "sk-testkey1234567890")
        let net = Net([(200, #"{"data":[{"id":"gpt-5-mini"},{"id":"whisper-1"},{"id":"gpt-4o"},{"id":"text-embedding-3-small"}]}"#)]); let g = gateway(s, net)
        let ids = try await g.listModels()
        XCTAssertEqual(ids, ["gpt-5-mini", "gpt-4o"]); XCTAssertEqual(net.requests[0].httpMethod, "GET"); XCTAssertEqual(s.usedTokensTotal(), 0)
        XCTAssertEqual(AiSettingsStore.monthKey(Date(timeIntervalSince1970: 1_800_000_000)), "2027-01")
    }

    func testSavedAnswersExpireAndStayWithinTheLimit() {
        let c = AiCache(directory: dir()); let now: Int64 = 1_800_000_000_000
        for i in 0..<(AiGateway.maxSaved + 20) { c.put(AiCache.Entry(hash: "h\(i)", kind: "GUIDE", question: "q", answer: "a", time: now + Int64(i))) }
        XCTAssertEqual(c.entries.count, AiGateway.maxSaved); XCTAssertNil(c.get("h0"))
        c.prune(before: now + 100); XCTAssertTrue(c.entries.allSatisfy { $0.time >= now + 100 })
    }
}
