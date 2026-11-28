import XCTest
import TravelMateCore
@testable import TravelMate

final class ProfileStoreTests: XCTestCase {
    private func tempDir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }

    func testIdIsMadeOnceAndKept() {
        let dir = tempDir()
        let a = ProfileStore(directory: dir)
        XCTAssertTrue(GroupIds.validUser(a.profile.userId))
        a.update(name: "Asha", phone: "+84 90 123", email: "a@b.c")
        let b = ProfileStore(directory: dir)           // "app restart"
        XCTAssertEqual(a.profile.userId, b.profile.userId)
        XCTAssertEqual(b.profile.name, "Asha"); XCTAssertEqual(b.profile.phone, "+84 90 123")
    }

    func testDifferentPhonesGetDifferentIds() {
        XCTAssertNotEqual(ProfileStore(directory: tempDir()).profile.userId, ProfileStore(directory: tempDir()).profile.userId)
    }

    func testDamagedFileMakesAFreshProfileInsteadOfCrashing() throws {
        let dir = tempDir(); try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        try Data("garbage".utf8).write(to: dir.appendingPathComponent("profile.json"))
        XCTAssertTrue(GroupIds.validUser(ProfileStore(directory: dir).profile.userId))
    }
}
