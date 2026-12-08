import XCTest
@testable import TravelMateCore

/// The cases of Android's ListenLogicTest (speech helpers and the Chat conversation history).
final class ListenLogicTests: XCTestCase {
    func testBestResultPicksHighestConfidence() {
        XCTAssertEqual(BestResult.pick(["one", "two", "three"], scores: [0.2, 0.9, 0.5]), "two")
    }

    func testBestResultFallsBackToFirstWhenScoresUnknown() {
        XCTAssertEqual(BestResult.pick(["one", "two"], scores: nil), "one")
        XCTAssertEqual(BestResult.pick(["one", "two"], scores: [-1, -1]), "one")
        XCTAssertEqual(BestResult.pick(["one", "two"], scores: [0.5]), "one")          // wrong size: ignored
    }

    func testBestResultSkipsBlanksAndHandlesEmpty() {
        XCTAssertEqual(BestResult.pick(["  ", "real"], scores: [0.9, 0.1]), "real")
        XCTAssertEqual(BestResult.pick(["", " real "], scores: nil), "real")
        XCTAssertNil(BestResult.pick(["", " "], scores: nil)); XCTAssertNil(BestResult.pick(nil, scores: nil))
    }

    func testRetryOnlyWhenNothingWasHeardAndTriesRemain() {
        XCTAssertTrue(SpeechRetry.shouldRetry(noMatchOrTimeout: true, heardAnything: false, attempt: 0))
        XCTAssertTrue(SpeechRetry.shouldRetry(noMatchOrTimeout: true, heardAnything: false, attempt: SpeechRetry.maxRetries - 1))
        XCTAssertFalse(SpeechRetry.shouldRetry(noMatchOrTimeout: true, heardAnything: false, attempt: SpeechRetry.maxRetries))
        XCTAssertFalse(SpeechRetry.shouldRetry(noMatchOrTimeout: true, heardAnything: true, attempt: 0))      // something was heard: use it
        XCTAssertFalse(SpeechRetry.shouldRetry(noMatchOrTimeout: false, heardAnything: false, attempt: 0))    // a real error is not a retry case
    }

    func testPatienceValuesAreLongerThanTheOldOnes() {
        XCTAssertGreaterThan(SpeechTuning.completeSilenceMs, 1_800); XCTAssertGreaterThan(SpeechTuning.offlineEndPauseMs, 1_100); XCTAssertGreaterThan(SpeechTuning.maxResults, 1)
        XCTAssertTrue(SpeechRetry.catchFail.hasPrefix("I did not catch that"))
    }

    private func quiet() -> [Int16] { (0..<100).map { $0 % 2 == 0 ? 800 : -800 } }

    func testAutoGainLiftsQuietSpeech() {
        let g = AutoGain(); var buf = quiet()
        for _ in 0..<60 { buf = quiet(); g.apply(&buf, buf.count) }
        XCTAssertGreaterThan(g.gain, 4, "gain should rise for a quiet voice, was \(g.gain)")
        XCTAssertGreaterThan(Int(buf.max()!), 4_000)
    }

    func testAutoGainLeavesSilenceAndLoudSpeechAlone() {
        let q = AutoGain(); var silence = (0..<100).map { Int16($0 % 3 - 1) }
        q.apply(&silence, silence.count); XCTAssertEqual(q.gain, 1, accuracy: 0.0001)
        let loud = AutoGain(); var buf: [Int16] = (0..<100).map { $0 % 2 == 0 ? 20_000 : -20_000 }
        loud.apply(&buf, buf.count); XCTAssertEqual(loud.gain, 1, accuracy: 0.0001); XCTAssertEqual(buf[0], 20_000)
    }

    func testAutoGainDropsAtOnceAndNeverClips() {
        let g = AutoGain()
        for _ in 0..<60 { var b = quiet(); g.apply(&b, b.count) }
        var shout: [Int16] = (0..<100).map { $0 % 2 == 0 ? 30_000 : -30_000 }
        let peak = g.apply(&shout, shout.count)
        XCTAssertEqual(peak, 30_000); XCTAssertEqual(g.gain, 1, accuracy: 0.0001)
        XCTAssertEqual(AutoGain.level(4_000), 0.5, accuracy: 0.0001); XCTAssertEqual(AutoGain.level(99_000), 1)
        // a loud sample after the gain rose is clamped, not wrapped
        let h = AutoGain(); for _ in 0..<80 { var q = quiet(); h.apply(&q, q.count) }
        var edge: [Int16] = [100, -100, 100]; h.apply(&edge, 3)    // below the noise floor, so the high gain stays and lifts these
        XCTAssertGreaterThan(h.gain, 4); XCTAssertTrue(edge[0] > 100)
    }

    func testChatHasItsOwnHistoryAndSummary() {
        XCTAssertEqual(ConvKind(rawValue: "CHAT"), .chat)
        var list: [PastConversation] = []
        list = ConvLogic.add(list, kind: .chat, lang: "es", lines: [ConvLine(mine: true, spoken: "Hello", translated: "Hola", timeMillis: 1), ConvLine(mine: false, spoken: "Adiós", translated: "Goodbye", timeMillis: 2)], now: 5).list
        list = ConvLogic.add(list, kind: .talk, lang: "es", lines: [ConvLine(mine: false, spoken: "a", translated: "b", timeMillis: 3)], now: 6).list
        XCTAssertEqual(ConvLogic.of(list, kind: .chat).count, 1); XCTAssertEqual(ConvLogic.of(list, kind: .talk).count, 1); XCTAssertEqual(ConvLogic.of(list, kind: .speak).count, 0)
        let c = ConvLogic.of(list, kind: .chat)[0]
        XCTAssertEqual(ConvSummary.title(kind: .chat, langName: "Spanish", endedAt: c.endedAt, fmt: { "T\($0)" }), "Type conversation, Spanish, T5")
        XCTAssertTrue(ConvSummary.offline(c, langName: "Spanish", fmt: { "T\($0)" }).contains("(them 1, you 1)"))
        // the saved format keeps the kind
        XCTAssertEqual(ConvLogic.fromJSON(ConvLogic.toJSON(list)).map { $0.kind }, list.map { $0.kind })
        list = list.filter { $0.kind != .chat }
        XCTAssertEqual(ConvLogic.of(list, kind: .chat).count, 0); XCTAssertEqual(ConvLogic.of(list, kind: .talk).count, 1)
    }
}
