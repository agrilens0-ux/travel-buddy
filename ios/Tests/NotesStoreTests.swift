import XCTest
import TravelMateCore
@testable import TravelMate

final class NotesStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private func defaults() -> UserDefaults { UserDefaults(suiteName: UUID().uuidString)! }
    private func line(_ mine: Bool, _ s: String, _ t: String, _ at: Int64) -> ConvLine { ConvLine(mine: mine, spoken: s, translated: t, timeMillis: at) }

    func testNotesAreNewestFirstAndSurviveReopening() {
        let d = dir(); let s = NotesStore(directory: d)
        s.add(title: "First", body: "one", kind: .manual, now: 100); s.add(title: "Second", body: "two", kind: .speak, now: 300); s.add(title: "Third", body: "three", kind: .camera, now: 200)
        let again = NotesStore(directory: d)
        XCTAssertEqual(again.notes.map { $0.title }, ["Second", "Third", "First"]); XCTAssertEqual(again.notes[1].kind, .camera)
    }

    func testDeleteSearchAndBlankTitle() {
        let s = NotesStore(directory: dir())
        let a = s.add(title: "", body: "Hello there\nsecond", kind: .manual, now: 1); s.add(title: "Taxi", body: "Airport 40 euros", kind: .talk, now: 2)
        XCTAssertEqual(a.title, "Hello there")
        XCTAssertEqual(s.search("AIRPORT euros").map { $0.title }, ["Taxi"]); XCTAssertEqual(s.search(" ").count, 2)
        s.delete(a.id); XCTAssertNil(s.get(a.id)); XCTAssertEqual(s.notes.count, 1)
    }

    func testDamagedFileGivesAnEmptyList() throws {
        let d = dir(); try FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        try Data("{not json".utf8).write(to: d.appendingPathComponent("notes.json"))
        XCTAssertTrue(NotesStore(directory: d).notes.isEmpty)
    }

    func testFinishedConversationsAreKeptSeparatelyForSpeakAndTalk() {
        let d = dir(); let s = ConversationStore(directory: d)
        XCTAssertNil(s.add(kind: .speak, lang: "vi", lines: []))                                   // nothing said: nothing saved
        s.add(kind: .speak, lang: "vi", lines: [line(false, "Xin chào", "Hello", 10)], now: 100)
        s.add(kind: .talk, lang: "fr", lines: [line(true, "Hi", "Salut", 20), line(false, "Oui", "Yes", 30)], now: 200)
        let again = ConversationStore(directory: d)
        XCTAssertEqual(again.list(.speak).count, 1); XCTAssertEqual(again.list(.talk).first?.lines.count, 2); XCTAssertEqual(again.list(.talk).first?.startedAt, 20)
        again.clear(.speak); XCTAssertTrue(again.list(.speak).isEmpty); XCTAssertEqual(again.list(.talk).count, 1)
        again.clearAll(); XCTAssertTrue(ConversationStore(directory: d).all.isEmpty)
    }

    func testOldConversationsFollowTheKeepForDaysChoice() {
        let c = ConversationStore(directory: dir()); let chat = ChatStore(directory: dir(), defaults: defaults())
        chat.onPurge = { c.purgeOlderThan($0) }
        let now = Int64(Date().timeIntervalSince1970 * 1000), day: Int64 = 86_400_000
        c.add(kind: .talk, lang: "vi", lines: [line(false, "a", "b", 1)], now: now - 10 * day); c.add(kind: .talk, lang: "vi", lines: [line(false, "c", "d", 2)], now: now - 2 * day)
        chat.purge(now: now)                                                                         // 7 days by default
        XCTAssertEqual(c.all.count, 1)
        chat.retentionDays = -1; XCTAssertEqual(c.all.count, 1)                                      // "Do not save" does not erase conversations you ended on purpose
    }

    func testTalkLinesStayInMemoryOnly() {
        let t = TalkChat(); t.add(line(true, "Hi", "Salut", 1)); XCTAssertEqual(t.lines.count, 1)
        t.clear(); XCTAssertTrue(t.lines.isEmpty)
    }

    func testNotesTravelInTheBackupBothWays() throws {
        let a = Stores(root: dir(), decoy: false), b = Stores(root: dir(), decoy: false)
        a.notes.add(title: "Camera: menu", body: "Fish", kind: .camera, now: 5)
        b.notes.add(title: "Old", body: "will be replaced", kind: .manual, now: 1)
        let blob = try BackupService.export(a, password: "a long password")
        try BackupService.restore(blob, password: "a long password", into: b)
        XCTAssertEqual(b.notes.notes.map { $0.title }, ["Camera: menu"])
        XCTAssertEqual(b.notes.notes.first?.kind, .camera)
    }
}
