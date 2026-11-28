import XCTest
import TravelMateCore
@testable import TravelMate

final class EssentialsStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private func defaults() -> UserDefaults { let n = UUID().uuidString; return UserDefaults(suiteName: n)! }

    func testSettingsAreRememberedAndBadValuesFallBack() {
        let d = defaults(); let s = TripSettings(defaults: d)
        XCTAssertEqual(s.mode, .holiday)
        s.mode = .business; s.homeZoneId = "Asia/Kolkata"; s.addWorld("Asia/Tokyo"); s.addWorld("bad"); s.addWorld("Asia/Tokyo")
        let again = TripSettings(defaults: d)
        XCTAssertEqual(again.mode, .business); XCTAssertEqual(again.homeZone.identifier, "Asia/Kolkata"); XCTAssertEqual(again.worldZones, ["Asia/Tokyo"])
        d.set("nonsense", forKey: "tm_home_zone"); XCTAssertEqual(TripSettings(defaults: d).homeZone, .current)
    }

    func testPackingTemplateIsAddedOnceAndTicksSurviveRestart() {
        let d = dir(); let s = PackingStore(directory: d)
        let n = s.addTemplate(kind: Packing.pack, mode: .business)
        XCTAssertGreaterThan(n, 20)
        XCTAssertEqual(s.addTemplate(kind: Packing.pack, mode: .business), 0)          // never twice
        s.toggle(s.list(Packing.pack)[0].id)
        let again = PackingStore(directory: d)
        XCTAssertEqual(Packing.progress(again.list(Packing.pack)).done, 1); XCTAssertEqual(again.list(Packing.home).count, 0)
        XCTAssertGreaterThan(again.addTemplate(kind: Packing.home, mode: .business), 0)
    }

    func testCustomItemsAreCleanedAndNotDuplicated() {
        let s = PackingStore(directory: dir())
        s.addCustom(kind: Packing.pack, category: "My items", text: "  Umbrella  "); s.addCustom(kind: Packing.pack, category: "My items", text: "umbrella"); s.addCustom(kind: Packing.pack, category: "My items", text: "   ")
        XCTAssertEqual(s.list(Packing.pack).map { $0.text }, ["Umbrella"])
        s.delete(s.items[0].id); XCTAssertTrue(s.items.isEmpty)
    }

    func testMedicalCardIsEncryptedOnDisk() throws {
        let d = dir(); let key = CryptoBox.newKey(); let s = MedicalStore(directory: d, key: key)
        s.save(MedicalCard(fullName: "Asha Rao", bloodGroup: "O+", allergies: "Penicillin"))
        let raw = try Data(contentsOf: d.appendingPathComponent("medical.bin"))
        XCTAssertNil(raw.range(of: Data("Penicillin".utf8)))
        XCTAssertEqual(MedicalStore(directory: d, key: key).card.allergies, "Penicillin")
        XCTAssertTrue(MedicalStore(directory: d, key: CryptoBox.newKey()).card.isEmpty)       // wrong key shows nothing
    }
}
