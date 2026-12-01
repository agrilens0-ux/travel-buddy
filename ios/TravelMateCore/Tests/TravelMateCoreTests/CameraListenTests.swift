import XCTest
@testable import TravelMateCore

/// Mirrors Android's CameraOverlayTest and GeminiListenTest.
final class CameraOverlayTests: XCTestCase {
    func det(_ t: String, _ cx: Float = 100, _ cy: Float = 100, _ w: Float = 80, _ h: Float = 20) -> Det { Det(t, cx: cx, cy: cy, w: w, h: h) }

    func testCacheKeyAndSameText() {
        XCTAssertEqual(CameraOverlay.cacheKey("  Hello   world ", from: "en", to: "hi"), CameraOverlay.cacheKey("Hello world", from: "en", to: "hi"))
        XCTAssertNotEqual(CameraOverlay.cacheKey("a", from: "en", to: "hi"), CameraOverlay.cacheKey("a", from: "hi", to: "en"))
        XCTAssertTrue(CameraOverlay.sameText("Mumbai Central", "Mumbai Centra1")); XCTAssertFalse(CameraOverlay.sameText("Mumbai", "Delhi")); XCTAssertTrue(CameraOverlay.sameText("a  b", "a b"))
    }
    func testTrackerKeepsOneBlockAndSmooths() {
        let t = BlockTracker(smooth: 0.5)
        let a = t.update(now: 0, dets: [det("Exit", 100)], translations: { _ in nil })
        let b = t.update(now: 400, dets: [det("Exit", 110)], translations: { _ in nil })
        XCTAssertEqual(b.count, 1); XCTAssertEqual(a[0].id, b[0].id); XCTAssertEqual(b[0].cx, 105, accuracy: 0.01)
    }
    func testTranslationKeptWhileTextUnchanged() {
        let t = BlockTracker()
        t.update(now: 0, dets: [det("Exit")], translations: { _ in nil })
        t.setTranslation("Exit", "Sortie")
        XCTAssertEqual(t.update(now: 400, dets: [det("Exit")], translations: { _ in nil })[0].translated, "Sortie")
        let c = t.update(now: 800, dets: [det("Entrance door")], translations: { _ in nil })
        XCTAssertNil(c[0].translated); XCTAssertEqual(c[0].text, "Entrance door")
    }
    func testGraceTime() {
        let t = BlockTracker()
        t.update(now: 0, dets: [det("Exit")], translations: { _ in nil })
        let gone = t.update(now: 400, dets: [], translations: { _ in nil })
        XCTAssertEqual(gone.count, 1); XCTAssertFalse(gone[0].visible)
        XCTAssertEqual(t.update(now: CameraOverlay.graceMs + 100, dets: [], translations: { _ in nil }).count, 0)
    }
    func testTwoBlocksStaySeparateAndCacheUsed() {
        let t = BlockTracker()
        let a = t.update(now: 0, dets: [det("One", 100, 50), det("Two", 100, 200)], translations: { _ in nil })
        let b = t.update(now: 300, dets: [det("Two", 100, 202), det("One", 100, 50)], translations: { _ in nil })
        XCTAssertEqual(b.count, 2); XCTAssertEqual(a.first { $0.text == "One" }!.id, b.first { $0.text == "One" }!.id)
        let u = BlockTracker()
        XCTAssertEqual(u.update(now: 0, dets: [det("Exit")], translations: { $0 == "Exit" ? "Sortie" : nil })[0].translated, "Sortie")
    }
    func testFillCenterAndFitSize() {
        let f = CameraOverlay.fillCenter(300, 400, 600, 600)
        XCTAssertEqual(f.scale, 2, accuracy: 0.001); XCTAssertEqual(f.dx, 0, accuracy: 0.001); XCTAssertEqual(f.dy, -100, accuracy: 0.001)
        XCTAssertLessThan(CameraOverlay.fitSize(80, 200, 40), CameraOverlay.fitSize(5, 200, 40))
        XCTAssertEqual(CameraOverlay.fitSize(5000, 50, 10), 6, accuracy: 0.001); XCTAssertEqual(CameraOverlay.fitSize(0, 50, 10), 6, accuracy: 0.001)
        let s = CameraOverlay.fitSize(30, 150, 60)
        let perLine = max(Int(150 / (s * 0.55)), 1)
        XCTAssertLessThanOrEqual(ceil(30.0 / Double(perLine)) * Double(s) * 1.2, 60.01)
    }
    func testCorners() {
        let d = CameraOverlay.detFromCorners("x", [0, 0, 100, 0, 100, 20, 0, 20])!
        XCTAssertEqual(d.w, 100, accuracy: 0.01); XCTAssertEqual(d.h, 20, accuracy: 0.01); XCTAssertEqual(d.cx, 50, accuracy: 0.01); XCTAssertEqual(d.cy, 10, accuracy: 0.01); XCTAssertEqual(d.angle, 0, accuracy: 0.01)
        XCTAssertEqual(CameraOverlay.detFromCorners("x", [0, 0, 100, 100, 80, 120, -20, 20])!.angle, 45, accuracy: 0.5)
        XCTAssertNil(CameraOverlay.detFromCorners("x", [1, 2]))
    }
    func testBackgroundAndColours() {
        let blue = 0xFF1060C0
        XCTAssertEqual(CameraOverlay.sampleBackground(det("x"), 300, 300) { x, y in x == 0 && y == 0 ? 0xFFFF0000 : blue }, blue)
        XCTAssertNil(CameraOverlay.sampleBackground(det("x"), 300, 300) { _, _ in nil })
        XCTAssertEqual(CameraOverlay.textColorFor(0xFF1060C0), 0xFFFFFFFF); XCTAssertEqual(CameraOverlay.textColorFor(0xFFF0F0E0), 0xFF111111)
        XCTAssertEqual(CameraOverlay.yuvToArgb(128, 128, 128), 0xFF808080)
        let red = CameraOverlay.yuvToArgb(80, 90, 240)
        XCTAssertTrue(((red >> 16) & 0xFF) > 200 && (red & 0xFF) < 80)
    }
    func testUprightToRaw() {
        XCTAssertTrue(CameraOverlay.uprightToRaw(0, 0, 30, 40, rotation: 90) == (0, 29))
        XCTAssertTrue(CameraOverlay.uprightToRaw(0, 0, 30, 40, rotation: 270) == (39, 0))
        XCTAssertTrue(CameraOverlay.uprightToRaw(0, 0, 30, 40, rotation: 180) == (29, 39))
        XCTAssertTrue(CameraOverlay.uprightToRaw(5, 6, 30, 40, rotation: 0) == (5, 6))
    }
    func testLangPlan() {
        let sup: (String) -> Bool = { $0 != "xx" }
        XCTAssertEqual(CameraLang.plan(source: nil, target: "en", downloaded: [], supported: sup), .unknown)
        XCTAssertEqual(CameraLang.plan(source: "und", target: "en", downloaded: [], supported: sup), .unknown)
        XCTAssertEqual(CameraLang.plan(source: "en", target: "en", downloaded: [], supported: sup), .sameAsTarget("en"))
        XCTAssertEqual(CameraLang.plan(source: "xx", target: "en", downloaded: [], supported: sup), .unsupported("xx"))
        XCTAssertEqual(CameraLang.plan(source: "hi", target: "en", downloaded: ["hi"], supported: sup), .ready("hi"))
        XCTAssertEqual(CameraLang.plan(source: "hi", target: "fr", downloaded: ["fr"], supported: sup), .needPack("hi", missing: ["hi"]))
        XCTAssertEqual(CameraLang.plan(source: "hi", target: "fr", downloaded: [], supported: sup), .needPack("hi", missing: ["hi", "fr"]))
        XCTAssertEqual(CameraLang.fromIdentified("iw"), "he"); XCTAssertEqual(CameraLang.fromIdentified("hi-Latn"), "hi"); XCTAssertNil(CameraLang.fromIdentified("und")); XCTAssertNotNil(CameraLang.fromIdentified("fr"))
    }
    func testVoteAndAutoScript() {
        let v = LangVote(window: 4, needed: 2)
        XCTAssertNil(v.add("hi")); XCTAssertNil(v.add("fr")); XCTAssertEqual(v.add("hi"), "hi"); v.reset(); XCTAssertNil(v.add(nil))
        let a = AutoScript(["latin", "deva", "zh"], patience: 2)
        XCTAssertEqual(a.current, "latin"); a.report(found: false); XCTAssertEqual(a.current, "latin"); a.report(found: false); XCTAssertEqual(a.current, "deva")
        a.report(found: true); a.report(found: true); XCTAssertEqual(a.current, "deva"); a.lock("zh"); XCTAssertEqual(a.current, "zh")
    }
}

final class GeminiListenTests: XCTestCase {
    func le16(_ b: [UInt8], _ at: Int) -> Int { Int(b[at]) | (Int(b[at + 1]) << 8) }
    func le32(_ b: [UInt8], _ at: Int) -> Int { le16(b, at) | (le16(b, at + 2) << 16) }

    func testWavHeader() {
        let w = [UInt8](GeminiListen.wav([1, -2, 300, Int16.min, Int16.max]))
        XCTAssertEqual(w.count, 54)
        XCTAssertEqual(String(decoding: w[0..<4], as: UTF8.self), "RIFF"); XCTAssertEqual(String(decoding: w[8..<12], as: UTF8.self), "WAVE")
        XCTAssertEqual(String(decoding: w[12..<16], as: UTF8.self), "fmt "); XCTAssertEqual(String(decoding: w[36..<40], as: UTF8.self), "data")
        XCTAssertEqual(le32(w, 4), 46); XCTAssertEqual(le32(w, 16), 16); XCTAssertEqual(le16(w, 20), 1); XCTAssertEqual(le16(w, 22), 1)
        XCTAssertEqual(le32(w, 24), 16_000); XCTAssertEqual(le32(w, 28), 32_000); XCTAssertEqual(le16(w, 32), 2); XCTAssertEqual(le16(w, 34), 16); XCTAssertEqual(le32(w, 40), 10)
        XCTAssertEqual(le16(w, 44), 1); XCTAssertEqual(le16(w, 46), 0xFFFE); XCTAssertEqual(le16(w, 48), 300)
        XCTAssertEqual(le16(w, 50), Int(UInt16(bitPattern: Int16.min))); XCTAssertEqual(le16(w, 52), Int(Int16.max))
        XCTAssertEqual(GeminiListen.wav([]).count, 44)
    }
    func testRequestBody() throws {
        let wav = GeminiListen.wav([1, 2, 3])
        let body = AiRequests.geminiAudioBody(system: GeminiListen.system, user: GeminiListen.prompt(code: "hi", languageName: "Hindi"), wav: wav, maxTokens: 400, noThinking: true)
        let j = try JSONSerialization.jsonObject(with: Data(body.utf8)) as! [String: Any]
        let sys = ((j["systemInstruction"] as! [String: Any])["parts"] as! [[String: Any]])[0]["text"] as! String
        XCTAssertEqual(sys, GeminiListen.system)
        let parts = ((j["contents"] as! [[String: Any]])[0])["parts"] as! [[String: Any]]
        XCTAssertEqual(parts.count, 2); XCTAssertTrue((parts[0]["text"] as! String).contains("Hindi"))
        let audio = parts[1]["inline_data"] as! [String: Any]
        XCTAssertEqual(audio["mime_type"] as? String, "audio/wav"); XCTAssertEqual(audio["data"] as? String, wav.base64EncodedString())
        let g = j["generationConfig"] as! [String: Any]
        XCTAssertEqual(g["temperature"] as? Int, 0); XCTAssertEqual(g["maxOutputTokens"] as? Int, 400)
        XCTAssertEqual((g["thinkingConfig"] as! [String: Any])["thinkingBudget"] as? Int, 0)
        let t = try JSONSerialization.jsonObject(with: Data(AiRequests.geminiBody(system: "S", user: "u", jpeg: nil, maxTokens: 200, noThinking: false).utf8)) as! [String: Any]
        XCTAssertNil((t["generationConfig"] as! [String: Any])["temperature"])
        XCTAssertEqual((((t["contents"] as! [[String: Any]])[0])["parts"] as! [[String: Any]]).count, 1)
    }
    func testPrompt() {
        let hi = GeminiListen.prompt(code: "hi", languageName: "Hindi")
        XCTAssertTrue(hi.contains("Hindi (code hi)")); XCTAssertTrue(hi.contains("Devanagari")); XCTAssertTrue(hi.contains("English words in English letters"))
        XCTAssertTrue(GeminiListen.prompt(code: "en", languageName: "English").contains("English (code en)"))
        XCTAssertTrue(GeminiListen.prompt(code: "ar", languageName: "Arabic").contains("usual script"))
        XCTAssertTrue(GeminiListen.prompt(code: "", languageName: "").contains("may be any language"))
        XCTAssertTrue(GeminiListen.system.contains("no translation")); XCTAssertTrue(GeminiListen.system.contains(GeminiListen.noSpeech))
    }
    func testReplyCleaning() {
        XCTAssertEqual(GeminiListen.clean("  where is the station \n"), "where is the station")
        XCTAssertEqual(GeminiListen.clean("\"मुझे पानी चाहिए\""), "मुझे पानी चाहिए")
        XCTAssertEqual(GeminiListen.clean("```\nhello there\n```"), "hello there")
        XCTAssertEqual(GeminiListen.clean("NO_SPEECH"), ""); XCTAssertEqual(GeminiListen.clean("no speech"), ""); XCTAssertEqual(GeminiListen.clean("  "), "")
    }
    func testReplyParsingUsesTheNormalGeminiParser() throws {
        let r = try AiReplies.parseGemini(#"{"candidates":[{"content":{"parts":[{"text":"Good morning"}]},"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":40,"candidatesTokenCount":3}}"#)
        XCTAssertEqual(GeminiListen.clean(r.text), "Good morning"); XCTAssertEqual(r.inputTokens, 40)
    }
    func testErrorsAndTokens() {
        XCTAssertTrue(AiReplies.failure(status: 429, body: #"{"error":{"message":"quota","status":"RESOURCE_EXHAUSTED"}}"#).message.contains("Quota used up"))
        XCTAssertTrue(AiReplies.failure(status: 400, body: #"{"error":{"message":"API key not valid","status":"INVALID_ARGUMENT"}}"#).message.contains("key is not valid"))
        XCTAssertTrue(AiReplies.failure(status: 503, body: "").message.contains("having trouble"))
        XCTAssertTrue(GeminiListen.fallbackNote("No internet connection, so far.").hasPrefix("Gemini listening did not work (No internet connection, so far)"))
        XCTAssertTrue(GeminiListen.fallbackNote("x").hasSuffix("Please speak again."))
        XCTAssertEqual(GeminiListen.estimateTokens(wavBytes: 44), 32); XCTAssertEqual(GeminiListen.estimateTokens(wavBytes: 44 + 10 * 32_000), 10 * 32 + 32)
        let n = GeminiListen.notice()
        XCTAssertTrue(n.contains("your own key")); XCTAssertTrue(n.contains("no server")); XCTAssertTrue(n.contains("no copy"))
    }
}
