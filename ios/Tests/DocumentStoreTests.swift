import XCTest
import TravelMateCore
@testable import TravelMate

final class DocumentStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private let key = CryptoBox.newKey()

    func testPhotoIsEncryptedOnDiskAndReadsBack() throws {
        let d = dir(); let s = DocumentStore(directory: d, key: key)
        let photo = Data("PASSPORT-PHOTO-BYTES-1234567890".utf8)
        XCTAssertTrue(s.add(type: "Passport", title: "My passport", number: "P1234567", holder: "Asha", expiryDay: 21_000, notes: "", photo: photo))
        let doc = try XCTUnwrap(s.live.first)
        let onDisk = try Data(contentsOf: d.appendingPathComponent(doc.photoFile))
        XCTAssertNil(onDisk.range(of: photo))                                  // plain bytes never appear in the file
        XCTAssertEqual(s.photo(of: doc), photo)
        XCTAssertNil(DocumentStore(directory: d, key: CryptoBox.newKey()).photo(of: doc))   // a wrong key shows nothing
    }

    func testSurvivesRestartAndTrashWorks() throws {
        let d = dir(); let s = DocumentStore(directory: d, key: key)
        s.add(type: "Visa", title: "Vietnam visa", number: "", holder: "", expiryDay: 21_100, notes: "", photo: nil)
        let id = try XCTUnwrap(s.live.first?.id)
        s.trash(id)
        let again = DocumentStore(directory: d, key: key)
        XCTAssertTrue(again.live.isEmpty); XCTAssertEqual(again.trashed.count, 1)
        again.restore(id); XCTAssertEqual(again.live.count, 1)
    }

    func testOldTrashIsEmptiedAndItsPhotoRemoved() throws {
        let d = dir(); let s = DocumentStore(directory: d, key: key)
        s.add(type: "Ticket", title: "Flight", number: "", holder: "", expiryDay: nil, notes: "", photo: Data("x".utf8))
        let doc = try XCTUnwrap(s.live.first); s.trash(doc.id, now: 1_000)
        s.emptyOldTrash(now: 1_000 + 31 * 86_400_000)
        XCTAssertTrue(s.docs.isEmpty)
        XCTAssertFalse(FileManager.default.fileExists(atPath: d.appendingPathComponent(doc.photoFile).path))
    }

    func testOrderPutsSoonestExpiryFirstAndUndatedLast() {
        let s = DocumentStore(directory: dir(), key: key)
        s.add(type: "Other", title: "Loyalty", number: "", holder: "", expiryDay: nil, notes: "", photo: nil)
        s.add(type: "Visa", title: "Later", number: "", holder: "", expiryDay: 22_000, notes: "", photo: nil)
        s.add(type: "Passport", title: "Sooner", number: "", holder: "", expiryDay: 21_000, notes: "", photo: nil)
        XCTAssertEqual(s.live.map { $0.title }, ["Sooner", "Later", "Loyalty"])
    }

    func testBlankTitleIsRefused() {
        XCTAssertFalse(DocumentStore(directory: dir(), key: key).add(type: "Visa", title: "  ", number: "", holder: "", expiryDay: nil, notes: "", photo: nil))
    }

    func testLocalTodayUsesThePersonsTimeZone() {
        // 2026-11-27 23:30 UTC is already the 28th in Vietnam (UTC+7) and still the 27th in New York
        let t = Date(timeIntervalSince1970: 1_795_822_200)
        let utc = DocumentReminders.localToday(t, TimeZone(identifier: "UTC")!)
        XCTAssertEqual(ExpiryLogic.format(utc), "2026-11-27")
        XCTAssertEqual(ExpiryLogic.format(DocumentReminders.localToday(t, TimeZone(identifier: "Asia/Ho_Chi_Minh")!)), "2026-11-28")
        XCTAssertEqual(ExpiryLogic.format(DocumentReminders.localToday(t, TimeZone(identifier: "America/New_York")!)), "2026-11-27")
    }
}
