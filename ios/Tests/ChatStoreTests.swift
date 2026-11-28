import XCTest
import TravelMateCore
@testable import TravelMate

final class ChatStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private func defaults() -> UserDefaults { UserDefaults(suiteName: UUID().uuidString)! }
    private let day: Int64 = 86_400_000

    func testOldLinesAreRemovedAfterTheChosenDays() {
        let d = defaults(); let dr = dir(); let s = ChatStore(directory: dr, defaults: d)
        let now: Int64 = 1_800_000_000_000
        s.add(mine: true, big: "old", small: "", now: now - 8 * day); s.add(mine: false, big: "recent", small: "x", now: now - 2 * day)
        s.purge(now: now)
        XCTAssertEqual(s.lines.map { $0.big }, ["recent"])                       // 7 days by default
        s.retentionDays = 1; XCTAssertTrue(s.lines.allSatisfy { $0.time >= Int64(Date().timeIntervalSince1970 * 1000) - day })
        XCTAssertEqual(ChatStore(directory: dr, defaults: d).retentionDays, 1)    // the choice is remembered
    }

    func testDoNotSaveKeepsNothingAndBlankLinesAreIgnored() {
        let s = ChatStore(directory: dir(), defaults: defaults())
        s.add(mine: true, big: "   ", small: ""); XCTAssertTrue(s.lines.isEmpty)
        s.retentionDays = -1; s.add(mine: true, big: "hello", small: "xin chào"); XCTAssertTrue(s.lines.isEmpty)
    }

    func testSearchIgnoresAccentsAndTheConversationSurvivesRestart() {
        let d = defaults(); let dr = dir(); let s = ChatStore(directory: dr, defaults: d)
        s.add(mine: false, big: "Ga tàu ở đâu?", small: "Where is the train station?")
        XCTAssertEqual(ChatStore(directory: dr, defaults: d).search("ga tau").count, 1); XCTAssertEqual(s.search("bus").count, 0); XCTAssertEqual(s.search("").count, 1)
        s.clear(); XCTAssertTrue(ChatStore(directory: dr, defaults: d).lines.isEmpty)
    }

    func testOwnPhrasesAndStarsFollowTheAndroidRules() {
        let dr = dir(); let s = ChatStore(directory: dr, defaults: defaults())
        XCTAssertNil(s.addOwn("Where is the market?")); XCTAssertEqual(s.addOwn("where is the market?"), "That phrase is already in your list."); XCTAssertEqual(s.addOwn("Hello"), "That phrase is already in your list.")
        XCTAssertEqual(s.addOwn("x"), "Type a phrase first.")
        s.toggleStar("Hello"); XCTAssertTrue(s.starred.contains("Hello"))
        let again = ChatStore(directory: dr, defaults: defaults())
        XCTAssertEqual(again.own, ["Where is the market?"]); XCTAssertTrue(again.starred.contains("Hello"))
        again.toggleStar("Hello"); XCTAssertFalse(again.starred.contains("Hello")); again.removeOwn("Where is the market?"); XCTAssertTrue(again.own.isEmpty)
    }

    func testTranslatedPhrasesAreRememberedForOfflineUse() {
        let dr = dir(); let c = PhraseCache(directory: dr)
        XCTAssertNil(c.get("vi", "Hello")); c.set("vi", ["Hello", "Thank you", "Bad"], ["Xin chào", "Cảm ơn", ""])
        let again = PhraseCache(directory: dr)
        XCTAssertEqual(again.get("vi", "Hello"), "Xin chào"); XCTAssertEqual(again.get("vi", "Thank you"), "Cảm ơn"); XCTAssertNil(again.get("vi", "Bad")); XCTAssertNil(again.get("fr", "Hello"))
    }

    func testLanguageCodesAreMappedForApple() {
        XCTAssertEqual(AppleLang.code("zh"), "zh-Hans"); XCTAssertEqual(AppleLang.code("pt"), "pt-BR"); XCTAssertEqual(AppleLang.code("vi"), "vi"); XCTAssertEqual(AppleLang.code("no"), "nb")
        XCTAssertTrue(AppleLang.supported("vi")); XCTAssertFalse(AppleLang.supported("ta")); XCTAssertEqual(AppleLang.locale("vi"), "vi-VN"); XCTAssertEqual(AppleLang.locale("en"), "en-US")
        XCTAssertTrue(AppleLang.codes.allSatisfy { LangData.name($0) != $0 && LangData.name($0).first?.isUppercase == true })                      // every offered language has its fixed English name
    }
}
