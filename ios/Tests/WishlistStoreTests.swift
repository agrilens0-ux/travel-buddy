import XCTest
@testable import TravelMate

final class WishlistStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }

    func testAddRemoveToggleContainsList() {
        let s = WishlistStore()
        XCTAssertTrue(s.list().isEmpty)
        XCTAssertTrue(s.add("paris")); XCTAssertTrue(s.add("kyoto")); XCTAssertTrue(s.add("bali"))
        XCTAssertFalse(s.add("paris")); XCTAssertFalse(s.add("  "))
        XCTAssertEqual(s.list(), ["paris", "kyoto", "bali"]); XCTAssertEqual(s.size, 3)
        XCTAssertTrue(s.contains("kyoto")); XCTAssertFalse(s.contains("rome"))
        XCTAssertTrue(s.remove("kyoto")); XCTAssertFalse(s.remove("kyoto"))
        XCTAssertEqual(s.list(), ["paris", "bali"])
        XCTAssertFalse(s.toggle("paris")); XCTAssertTrue(s.toggle("paris"))      // off then on again: now last
        XCTAssertEqual(s.list(), ["bali", "paris"])
    }

    func testSavesAndReloadsInOrder() {
        let d = dir()
        let a = WishlistStore(directory: d); a.add("b"); a.add("a"); a.add("c"); a.remove("a")
        XCTAssertEqual(WishlistStore(directory: d).list(), ["b", "c"])
    }

    func testIgnoresUnknownIdsAndGarbageOnLoad() {
        let known: Set<String> = ["paris", "kyoto"]
        let s = WishlistStore(knownIds: known, initialText: #"["paris","gone","kyoto","paris",5,""]"#)
        XCTAssertEqual(s.list(), ["paris", "kyoto"])
        XCTAssertFalse(s.add("gone"))
        XCTAssertEqual(WishlistStore(initialText: "not json").list(), [])
        XCTAssertEqual(WishlistStore(initialText: nil).list(), [])
    }

    func testSavedTextIsTheJsonListAndSharedStoreIsOnePerFolder() {
        let d = dir()
        let s = WishlistStore.shared(directory: d); s.add("x")
        XCTAssertTrue(WishlistStore.shared(directory: d) === s)
        XCTAssertEqual(s.text, #"["x"]"#)
        XCTAssertFalse(WishlistStore.shared(directory: dir()) === s)
    }
}
