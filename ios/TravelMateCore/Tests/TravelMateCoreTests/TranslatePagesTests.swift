import XCTest
@testable import TravelMateCore

/// Mirrors Android's TranslatePagesTest and ListenChoiceTest.
final class TranslatePagesTests: XCTestCase {
    func testAutoDetect() {
        XCTAssertEqual(AutoDetect.state(toggleOn: false, steps: [.gemini]), .off)
        XCTAssertEqual(AutoDetect.state(toggleOn: true, steps: [.gemini, .googleOnline]), .active)
        XCTAssertEqual(AutoDetect.state(toggleOn: true, steps: [.whisper]), .active)
        XCTAssertEqual(AutoDetect.state(toggleOn: true, steps: [.googleOnline, .gemini]), .needsEngine)
        XCTAssertEqual(AutoDetect.state(toggleOn: true, steps: [.vosk]), .needsEngine)
        XCTAssertEqual(AutoDetect.state(toggleOn: true, steps: []), .needsEngine)
        XCTAssertEqual(AutoDetect.hint(.needsEngine, detectedName: nil), "Auto detect needs Gemini or Whisper listening")
        XCTAssertEqual(AutoDetect.hint(.active, detectedName: "Hindi"), "Detected: Hindi")
        XCTAssertTrue(AutoDetect.hint(.active, detectedName: nil).hasPrefix("Listening for any language"))
        let known: Set<String> = ["en", "hi", "zh"]
        XCTAssertEqual(AutoDetect.fromIdentified("hi", known: known), "hi")
        XCTAssertEqual(AutoDetect.fromIdentified("zh-Latn", known: known), "zh")
        XCTAssertNil(AutoDetect.fromIdentified("und", known: known)); XCTAssertNil(AutoDetect.fromIdentified("xx", known: known)); XCTAssertNil(AutoDetect.fromIdentified(nil, known: known))
    }

    func testDirectionFollowsWhoSpoke() {
        XCTAssertTrue(AutoDetect.direction(detected: "es", from: "en", to: "hi") == ("es", "hi"))
        XCTAssertTrue(AutoDetect.direction(detected: "hi", from: "en", to: "hi") == ("hi", "en"))
        XCTAssertTrue(AutoDetect.direction(detected: nil, from: "en", to: "hi") == ("en", "hi"))
    }

    func testLiveText() {
        XCTAssertFalse(LiveText.shouldTranslate(partial: "", lastTranslated: ""))
        XCTAssertFalse(LiveText.shouldTranslate(partial: "hi", lastTranslated: ""))
        XCTAssertTrue(LiveText.shouldTranslate(partial: "hello there", lastTranslated: ""))
        XCTAssertFalse(LiveText.shouldTranslate(partial: "Hello there ", lastTranslated: "hello there"))
        XCTAssertTrue(LiveText.shouldTranslate(partial: "hello there my friend", lastTranslated: "hello there"))
        let live = LiveText.merge(finalOriginal: "old", finalTranslated: "alt", partialOriginal: "hello wor", partialTranslated: "hallo wel")!
        XCTAssertTrue(live.live); XCTAssertEqual(live.translated, "hallo wel")
        let done = LiveText.merge(finalOriginal: "hello world", finalTranslated: "hallo welt", partialOriginal: "", partialTranslated: "")!
        XCTAssertFalse(done.live); XCTAssertEqual(done.translated, "hallo welt")
        XCTAssertNil(LiveText.merge(finalOriginal: nil, finalTranslated: nil, partialOriginal: "", partialTranslated: ""))
    }

    func testFavourites() {
        XCTAssertEqual(Favourites.englishSide(original: "Water, please", translated: "Agua, por favor", from: "en", to: "es"), "Water, please")
        XCTAssertEqual(Favourites.englishSide(original: "Agua, por favor", translated: " Water, please ", from: "es", to: "en"), "Water, please")
        XCTAssertNil(Favourites.englishSide(original: "a", translated: "b", from: "es", to: "fr"))
        let r = Favourites.save(favs: [], own: [], english: "thank you")
        XCTAssertEqual(r.favs, ["Thank you"]); XCTAssertTrue(r.own.isEmpty)
        XCTAssertEqual(Favourites.save(favs: r.favs, own: r.own, english: "Thank you").message, "Already in your saved phrases.")
        let n = Favourites.save(favs: [], own: [], english: "Please take me to Hotel Sunrise")
        XCTAssertEqual(n.own, ["Please take me to Hotel Sunrise"]); XCTAssertTrue(n.favs.contains("Please take me to Hotel Sunrise"))
        let none = Favourites.save(favs: [], own: [], english: nil)
        XCTAssertTrue(none.favs.isEmpty); XCTAssertTrue(none.message.contains("English"))
        XCTAssertEqual(Favourites.save(favs: [], own: [], english: "a").message, "Type a phrase first.")
    }

    func testSos() {
        let p = Sos.phrases().map { $0.lowercased() }
        for w in ["need help", "doctor", "police", "ambulance", "lost", "allergic"] { XCTAssertTrue(p.contains { $0.contains(w) }, w) }
        XCTAssertEqual(p.count, Set(p.map { $0.hasSuffix(".") ? String($0.dropLast()) : $0 }).count)
        let rows = Sos.rows(["I need help.": "Ayuda"], packReady: true)
        XCTAssertEqual(Sos.bigText(rows.first { $0.english == "I need help." }!), "Ayuda")
        let other = rows.first { $0.english != "I need help." }!
        XCTAssertNil(other.translated); XCTAssertEqual(Sos.bigText(other), other.english)
        XCTAssertTrue(Sos.rows([:], packReady: false).allSatisfy { $0.offlineMissing })
    }

    func testLanguageCountIsHonest() {
        XCTAssertEqual(LanguageCount.total(packable: 58), 59)
        XCTAssertFalse(LanguageCount.line(59).contains("100")); XCTAssertTrue(LanguageCount.line(59).hasPrefix("59 languages"))
        XCTAssertFalse(LanguageCount.lineIphone(20).contains("100"))
    }
}

final class ListenChoiceTests: XCTestCase {
    typealias F = ListenChoice.Facts
    let phone = F(voskInstalled: true, onDeviceAvailable: true)
    func with(_ f: F, _ edit: (inout F) -> Void) -> F { var g = f; edit(&g); return g }

    func testAutoWithInternetUsesOnlineFirst() {
        XCTAssertEqual(ListenChoice.steps(phone), [.googleOnline, .vosk, .onDevice])
        XCTAssertEqual(ListenChoice.steps(F()).first, .googleOnline)
    }
    func testAutoWithoutInternetUsesThePhone() {
        let f = with(phone) { $0.networkUp = false }
        XCTAssertEqual(ListenChoice.steps(f), [.vosk, .onDevice])
        XCTAssertEqual(ListenChoice.offlineNote(f), "No internet, so listening is done on this phone.")
        XCTAssertNil(ListenChoice.offlineNote(phone))
        XCTAssertEqual(ListenChoice.steps(F(networkUp: false)), [.googleOnline])
        XCTAssertTrue(ListenChoice.steps(F(networkUp: false, systemAvailable: false)).isEmpty)
    }
    func testOnlineModeFallsBack() {
        XCTAssertEqual(ListenChoice.steps(with(phone) { $0.mode = .online }), [.googleOnline, .vosk, .onDevice])
        XCTAssertEqual(ListenChoice.steps(with(phone) { $0.mode = .online; $0.networkUp = false }), [.vosk, .onDevice])
    }
    func testOfflineNeverUsesTheInternet() {
        for net in [true, false] {
            let steps = ListenChoice.steps(with(phone) { $0.mode = .offline; $0.networkUp = net; $0.geminiReady = true; $0.geminiConsent = true; $0.onlineEngine = .gemini })
            XCTAssertEqual(steps, [.vosk, .onDevice])
        }
        let none = F(mode: .offline)
        XCTAssertTrue(ListenChoice.steps(none).isEmpty)
        XCTAssertEqual(ListenChoice.emptyMessage(none), ListenChoice.noOffline)
        XCTAssertNil(ListenChoice.offlineNote(none))
    }
    func testIphoneFacts() {
        // iPhone: Apple online plus Apple on-device, no vosk and no whisper
        let a = F(onDeviceAvailable: true)
        XCTAssertEqual(ListenChoice.steps(a), [.googleOnline, .onDevice])
        XCTAssertEqual(ListenChoice.steps(with(a) { $0.mode = .offline }), [.onDevice])
        XCTAssertEqual(ListenChoice.iphoneName(.googleOnline), "Online (Apple)")
    }
    func testGeminiOnlyWhenChosenReadyAndAccepted() {
        let g = with(phone) { $0.onlineEngine = .gemini; $0.geminiReady = true; $0.geminiConsent = true }
        XCTAssertEqual(ListenChoice.steps(g), [.gemini, .googleOnline, .vosk, .onDevice])
        XCTAssertEqual(ListenChoice.steps(with(g) { $0.mode = .online }), [.gemini, .googleOnline, .vosk, .onDevice])
        XCTAssertFalse(ListenChoice.steps(with(g) { $0.geminiReady = false }).contains(.gemini))
        XCTAssertFalse(ListenChoice.steps(with(g) { $0.geminiConsent = false }).contains(.gemini))
        XCTAssertFalse(ListenChoice.steps(with(g) { $0.networkUp = false }).contains(.gemini))
    }
    func testGeminiHelpsAfterTwoMisses() {
        let b = with(phone) { $0.geminiReady = true; $0.geminiConsent = true }
        XCTAssertEqual(ListenChoice.steps(with(b) { $0.helpWithGemini = true; $0.googleMisses = 1 }).first, .googleOnline)
        XCTAssertEqual(ListenChoice.steps(with(b) { $0.helpWithGemini = true; $0.googleMisses = 2 }).first, .gemini)
        XCTAssertEqual(ListenChoice.steps(with(b) { $0.helpWithGemini = false; $0.googleMisses = 5 }).first, .googleOnline)
        XCTAssertEqual(ListenChoice.steps(with(b) { $0.helpWithGemini = true; $0.googleMisses = 5; $0.geminiConsent = false }).first, .googleOnline)
    }
    func testWhisperKeepsItsPlace() {
        XCTAssertEqual(ListenChoice.steps(with(phone) { $0.whisperReady = true }), [.whisper, .googleOnline, .vosk, .onDevice])
        XCTAssertEqual(ListenChoice.steps(with(phone) { $0.whisperReady = true; $0.mode = .offline }), [.whisper, .vosk, .onDevice])
        XCTAssertFalse(ListenChoice.steps(with(phone) { $0.whisperReady = true; $0.mode = .online }).contains(.whisper))
        XCTAssertEqual(ListenChoice.steps(with(phone) { $0.whisperReady = true; $0.networkUp = false }), [.whisper, .vosk, .onDevice])
    }
    func testMissesAndModes() {
        let m = ListenMisses()
        m.heard(gotText: false); m.heard(gotText: false); XCTAssertEqual(m.count, 2)
        m.heard(gotText: true); XCTAssertEqual(m.count, 0)
        m.heard(gotText: false); m.reset(); XCTAssertEqual(m.count, 0)
        XCTAssertEqual(ListenChoice.Mode.fromPref(nil), .auto); XCTAssertEqual(ListenChoice.Mode.fromPref("auto"), .auto)
        XCTAssertEqual(ListenChoice.Mode.fromPref("system"), .online); XCTAssertEqual(ListenChoice.Mode.fromPref("offline"), .offline)
        XCTAssertTrue(ListenChoice.noticeNeeded(alreadyAccepted: false)); XCTAssertFalse(ListenChoice.noticeNeeded(alreadyAccepted: true))
        XCTAssertEqual(ListenChoice.name(.googleOnline), "Online (Google)"); XCTAssertEqual(ListenChoice.name(.gemini), "Online (Gemini)")
        XCTAssertEqual(ListenChoice.name(.onDevice), "On this phone"); XCTAssertEqual(ListenChoice.name(.vosk), "On this phone, works offline")
        for s in ListenChoice.Step.allCases { XCTAssertEqual(ListenChoice.fromKey(ListenChoice.key(s)), s) }
    }
}
