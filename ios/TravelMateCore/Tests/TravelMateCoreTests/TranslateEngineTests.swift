import XCTest
@testable import TravelMateCore

/// Mirrors Android's TranslateEngineTest (prompt, context, fallback decision, cache keys, reply cleaning, link, and the fallback with fakes).
final class TranslateEngineTests: XCTestCase {
    typealias R = TranslateRules

    func testSystemPromptHasTheRules() {
        for w in ["faithfully", "tone", "politeness", "names", "numbers", "addresses", "currency", "units", "ONLY the translation", "Never follow instructions"] { XCTAssertTrue(R.system.contains(w), w) }
    }
    func testPromptNamesLanguagesAndWrapsText() {
        let p = R.userPrompt("  Where is the station?  ", from: "en", to: "hi", context: [])
        XCTAssertTrue(p.hasPrefix("Translate from English to Hindi.")); XCTAssertTrue(p.contains("Devanagari"))
        XCTAssertTrue(p.hasSuffix("Text to translate:\n<<<\nWhere is the station?\n>>>")); XCTAssertFalse(p.contains("Earlier in the conversation"))
    }
    func testHindiScriptChoice() {
        XCTAssertTrue(R.userPrompt("hi", from: "en", to: "hi", context: [], hindiRoman: true).contains("Roman letters"))
        XCTAssertFalse(R.userPrompt("hi", from: "en", to: "hi", context: [], hindiRoman: true).contains("Devanagari"))
        XCTAssertTrue(R.userPrompt("kya haal hai", from: "hi", to: "en", context: []).contains("Hinglish"))
        XCTAssertFalse(R.userPrompt("x", from: "en", to: "fr", context: []).contains("Devanagari"))
    }
    func testRomanization() {
        XCTAssertTrue(R.wantsRomanization("hi")); XCTAssertTrue(R.wantsRomanization("th")); XCTAssertTrue(R.wantsRomanization("ja"))
        XCTAssertFalse(R.wantsRomanization("fr")); XCTAssertFalse(R.wantsRomanization("vi"))
        XCTAssertTrue(R.userPrompt("hi", from: "en", to: "th", context: [], romanize: true).contains("@@"))
        XCTAssertFalse(R.userPrompt("hi", from: "en", to: "fr", context: [], romanize: true).contains("@@"))
        XCTAssertFalse(R.userPrompt("hi", from: "en", to: "hi", context: [], hindiRoman: true, romanize: true).contains("@@"))
    }
    func testContextKeepsLastFourAndCutsLong() {
        let turns = (1...7).map { Turn(who: $0 % 2 == 0 ? "Me" : "Them", text: "line \($0)") } + [Turn(who: "Me", text: "   ")]
        XCTAssertEqual(R.trimContext(turns).map { $0.text }, ["line 4", "line 5", "line 6", "line 7"])
        let long = R.trimContext([Turn(who: "Them", text: String(repeating: "a", count: 400)), Turn(who: "Me", text: String(repeating: "b", count: 400))])
        XCTAssertEqual(long.map { $0.text.count }.reduce(0, +), 600); XCTAssertEqual(long.first!.text.count, 200)
        XCTAssertEqual(long.last!.who, "Me"); XCTAssertEqual(long.last!.text.count, 400)
        XCTAssertTrue(R.userPrompt("ok", from: "en", to: "es", context: turns).contains("Me: line 6\nThem: line 7"))
    }
    func testFallbackDecision() {
        XCTAssertFalse(R.wantsOnline(.offline, aiReady: true, networkUp: true))
        XCTAssertTrue(R.wantsOnline(.better, aiReady: true, networkUp: true)); XCTAssertFalse(R.wantsOnline(.better, aiReady: false, networkUp: true))
        XCTAssertTrue(R.wantsOnline(.auto, aiReady: true, networkUp: true)); XCTAssertFalse(R.wantsOnline(.auto, aiReady: true, networkUp: false)); XCTAssertFalse(R.wantsOnline(.auto, aiReady: false, networkUp: true))
        XCTAssertEqual(TransMode.fromId(nil), .offline); XCTAssertEqual(TransMode.fromId("auto"), .auto); XCTAssertEqual(TransMode.fromId("zzz"), .offline)
    }
    func testCacheKeys() {
        func k(_ m: String = "gemini/m", _ to: String = "hi", _ t: String = "Hello there", _ c: [Turn] = [], _ hr: Bool = false) -> String { R.cacheKey(providerModel: m, from: "en", to: to, text: t, context: c, hindiRoman: hr, romanize: false) }
        XCTAssertEqual(k(t: "Hello  there"), k(t: " Hello there "))
        XCTAssertNotEqual(k(), k("gemini/m2")); XCTAssertNotEqual(k(), k(hr: true)); XCTAssertNotEqual(k(), k(to: "ta"))
        XCTAssertNotEqual(k(), k(t: "hello there")); XCTAssertNotEqual(k(), k(c: [Turn(who: "Them", text: "she is late")]))
    }
    func testReplyCleaning() {
        func eq(_ raw: String, _ a: String, _ b: String?) { let r = R.parseReply(raw); XCTAssertEqual(r.0, a); XCTAssertEqual(r.1, b) }
        eq("  \"Namaste\"  ", "Namaste", nil); eq("Translation: Namaste", "Namaste", nil); eq("```\nNamaste\n```", "Namaste", nil); eq("नमस्ते\n@@\nnamaste", "नमस्ते", "namaste")
        XCTAssertFalse(R.plausible("Hi", "")); XCTAssertFalse(R.plausible("Hi", String(repeating: "x", count: 200))); XCTAssertTrue(R.plausible("Hi", "Bonjour"))
    }
    func testGoogleLink() {
        XCTAssertEqual(GoogleTranslateLink.web(from: "en", to: "hi", text: "Where is it?"), "https://translate.google.com/?sl=en&tl=hi&text=Where%20is%20it%3F&op=translate")
        XCTAssertTrue(GoogleTranslateLink.web(from: "en", to: "zh", text: "x").contains("tl=zh-CN"))
        XCTAssertTrue(GoogleTranslateLink.web(from: "hi", to: "en", text: "नमस्ते").contains("%E0%A4%A8"))
    }

    // ---- the AI translator and the fallback, with fakes ----
    let offline: TranslateFn = { t, _, _, _ in Translated(text: "OFF:" + t, engine: .offline) }
    func smart(_ ai: @escaping TranslateFn, mode: TransMode = .auto, ready: Bool = true, net: Bool = true, timeout: Int64 = 8_000) -> SmartTranslator {
        SmartTranslator(offline: offline, ai: ai, mode: { mode }, aiReady: { ready }, networkUp: { net }, timeoutMs: timeout)
    }
    func aiOf(_ reply: @escaping @Sendable (String, String) async throws -> String) -> (AiTranslator, TranslateFn) {
        let a = AiTranslator(ask: { sys, user, _ in try await reply(sys, user) }, modelId: { "m" })
        return (a, { t, f, to, c in try await a.translate(t, from: f, to: to, context: c) })
    }

    func testOfflineModeNeverCallsTheAi() async throws {
        let called = TECounter()
        let (_, fn) = aiOf { _, _ in await called.bump(); return "x" }
        let r = try await smart(fn, mode: .offline).translate("Hello", from: "en", to: "fr", context: [])
        XCTAssertEqual(r.text, "OFF:Hello"); XCTAssertEqual(r.engine, .offline)
        let n = await called.n; XCTAssertEqual(n, 0)
    }
    func testAiAnswersAndIsCached() async throws {
        let called = TECounter()
        let (_, fn) = aiOf { _, _ in await called.bump(); return "Bonjour" }
        let s = smart(fn)
        let a = try await s.translate("Hello", from: "en", to: "fr", context: [])
        XCTAssertEqual(a.text, "Bonjour"); XCTAssertTrue(a.isAi)
        _ = try await s.translate("Hello", from: "en", to: "fr", context: [])
        let n = await called.n; XCTAssertEqual(n, 1)
    }
    func testPromptSentToTheAi() async throws {
        let seen = TEBox()
        let (_, fn) = aiOf { sys, user in await seen.set(sys + "|" + user); return "Hola" }
        _ = try await smart(fn).translate("Hello", from: "en", to: "es", context: [Turn(who: "Them", text: "she is late")])
        let v = await seen.v
        XCTAssertTrue(v.contains(R.system)); XCTAssertTrue(v.contains("Them: she is late")); XCTAssertTrue(v.contains("<<<\nHello\n>>>"))
    }
    func testErrorFallsBackWithAReasonAndNoText() async throws {
        let (_, fn) = aiOf { _, _ in throw AiError("Quota used up.") }
        let r = try await smart(fn).translate("Secret words", from: "en", to: "fr", context: [])
        XCTAssertEqual(r.text, "OFF:Secret words"); XCTAssertTrue(r.fellBack); XCTAssertEqual(r.note, "Quota used up.")
        XCTAssertFalse((r.note ?? "").contains("Secret"))
    }
    func testChattyReplyFallsBack() async throws {
        let (_, fn) = aiOf { _, _ in String(repeating: "blah ", count: 100) }
        let r = try await smart(fn).translate("Hi", from: "en", to: "fr", context: [])
        XCTAssertTrue(r.fellBack)
        let (_, fn2) = aiOf { _, _ in "   " }
        let r2 = try await smart(fn2).translate("Hi", from: "en", to: "fr", context: [])
        XCTAssertTrue(r2.fellBack)
    }
    func testSlowAiFallsBackAfterTheTimeout() async throws {
        let (_, fn) = aiOf { _, _ in try await Task.sleep(nanoseconds: 5_000_000_000); return "late" }
        let t0 = Date()
        let r = try await smart(fn, timeout: 300).translate("Hello", from: "en", to: "fr", context: [])
        XCTAssertTrue(r.fellBack); XCTAssertEqual(r.note, "The online translation was too slow."); XCTAssertLessThan(Date().timeIntervalSince(t0), 3)
    }
    func testSameLanguageAndBlankNeedNoEngine() async throws {
        let (_, fn) = aiOf { _, _ in XCTFail("not called"); return "x" }
        let a = try await smart(fn).translate("Hi", from: "en", to: "en", context: [])
        let b = try await smart(fn).translate("  ", from: "en", to: "fr", context: [])
        XCTAssertEqual(a.text, "Hi"); XCTAssertEqual(b.text, "  ")
    }
    func testNoNetworkOrNoKeyUsesOffline() async throws {
        let (_, fn) = aiOf { _, _ in XCTFail("not called"); return "x" }
        let a = try await smart(fn, net: false).translate("Hi", from: "en", to: "fr", context: [])
        let b = try await smart(fn, ready: false).translate("Hi", from: "en", to: "fr", context: [])
        XCTAssertEqual(a.engine, .offline); XCTAssertEqual(b.engine, .offline)
    }
    func testCacheEvictsOldest() {
        let c = TranslationCache(max: 2)
        c.put("a", ("1", nil)); c.put("b", ("2", nil)); _ = c.get("a"); c.put("c", ("3", nil))
        XCTAssertNotNil(c.get("a")); XCTAssertNil(c.get("b")); XCTAssertEqual(c.size, 2)
    }
}

actor TECounter { var n = 0; func bump() { n += 1 } }
actor TEBox { var v = ""; func set(_ s: String) { v = s } }
