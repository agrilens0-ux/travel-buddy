import XCTest
import TravelMateCore
@testable import TravelMate

final class SecurityStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private func pins() -> PinService { PinService(store: MemorySecretStore(), defaults: UserDefaults(suiteName: UUID().uuidString)!) }

    func testPinRules() {
        let p = pins()
        XCTAssertFalse(p.setMain("12")); XCTAssertFalse(p.setDuress("5555"))           // no duress before a main PIN
        XCTAssertTrue(p.setMain("1234")); XCTAssertFalse(p.setDuress("1234"))           // the two must differ
        XCTAssertTrue(p.setDuress("4321")); XCTAssertFalse(p.setMain("4321"))
        XCTAssertEqual(p.check("1234"), .main); XCTAssertEqual(p.check("4321"), .duress); XCTAssertEqual(p.check("0000"), .wrong)
        p.removeMain(); XCTAssertFalse(p.hasMain); XCTAssertFalse(p.hasDuress)           // removing the main PIN removes the duress PIN too
    }

    func testWipeLimitCountsFailuresAndResets() {
        let p = pins(); p.setMain("1234"); p.wipeLimit = 3
        XCTAssertFalse(p.recordFailure()); XCTAssertFalse(p.recordFailure()); XCTAssertTrue(p.recordFailure())
        p.resetFailures(); XCTAssertEqual(p.failures, 0); XCTAssertFalse(p.recordFailure())
        p.wipeLimit = 0; for _ in 0..<50 { XCTAssertFalse(p.recordFailure()) }          // 0 means never erase
    }

    func testFiveWrongPinsStartAWaitThatBlocksEvenTheRightPin() {
        let p = pins(); p.setMain("1234"); let m = AppModel(pins: p, base: dir())
        for _ in 0..<5 { m.unlock("0000") }
        XCTAssertGreaterThan(p.delayRemainingMs(), 0)
        m.unlock("1234"); XCTAssertEqual(m.mode, .locked); XCTAssertTrue(m.message.contains("Wait"))
        XCTAssertEqual(p.delayRemainingMs(wall: PinService.wallNowMs() + 40_000, elapsed: PinService.elapsedNowMs() + 40_000), 0)
        p.resetFailures(); XCTAssertEqual(p.delayRemainingMs(), 0)
    }

    func testRightPinOpensRealAndDuressPinOpensAnEmptyDecoy() throws {
        let base = dir(); let p = pins(); p.setMain("1234"); p.setDuress("4321")
        let m = AppModel(pins: p, base: base)
        XCTAssertEqual(m.mode, .locked); XCTAssertNil(m.stores)
        m.unlock("1234"); XCTAssertEqual(m.mode, .real)
        m.stores!.expenses.add(title: "Secret dinner", amountMinor: 500, currency: "USD", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: [:])
        m.lockNow(); XCTAssertEqual(m.mode, .locked)
        m.unlock("4321"); XCTAssertEqual(m.mode, .decoy)
        XCTAssertTrue(m.stores!.decoy); XCTAssertTrue(m.stores!.expenses.expenses.isEmpty)              // the decoy shows nothing real
        m.stores!.expenses.add(title: "Decoy lunch", amountMinor: 100, currency: "USD", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: [:])
        m.lockNow(); m.unlock("1234")
        XCTAssertEqual(m.stores!.expenses.expenses.map { $0.title }, ["Secret dinner"])                  // and the real side never saw the decoy
    }

    func testTooManyWrongPinsErasesRealButNotTheDecoyOrPins() throws {
        let base = dir(); let p = pins(); p.setMain("1234"); p.setDuress("4321"); p.wipeLimit = 2
        let m = AppModel(pins: p, base: base)
        m.unlock("1234"); m.stores!.expenses.add(title: "Real", amountMinor: 500, currency: "USD", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: [:])
        m.lockNow(); m.unlock("4321"); m.stores!.expenses.add(title: "Decoy", amountMinor: 100, currency: "USD", category: "", paidBy: "Me", participants: "", business: false, payment: "", home: "USD", rates: [:])
        m.lockNow()
        m.unlock("0000"); XCTAssertTrue(m.message.contains("1 tries left") || m.message.contains("tries left")); m.unlock("0001")
        XCTAssertTrue(m.message.contains("erased")); XCTAssertEqual(m.mode, .locked)
        XCTAssertFalse(FileManager.default.fileExists(atPath: base.appendingPathComponent("real").path))
        XCTAssertTrue(FileManager.default.fileExists(atPath: base.appendingPathComponent("decoy").path))
        XCTAssertTrue(p.hasMain)
        m.unlock("1234"); XCTAssertTrue(m.stores!.expenses.expenses.isEmpty)                               // real side starts empty again
    }

    func testLockOnlyAfterTheGracePeriod() {
        let base = dir(); let p = pins(); p.setMain("1234")
        let m = AppModel(pins: p, base: base); m.unlock("1234")
        let t = Date(); m.didLeave(now: t); m.didReturn(now: t.addingTimeInterval(20)); XCTAssertEqual(m.mode, .real)       // short trip to the camera
        m.didLeave(now: t); m.didReturn(now: t.addingTimeInterval(40)); XCTAssertEqual(m.mode, .locked)
        m.unlock("1234"); m.expectExternal(now: t); m.didLeave(now: t); m.didReturn(now: t.addingTimeInterval(120)); XCTAssertEqual(m.mode, .real)   // 5 minutes while in a picker
    }

    func testBackupRoundTripBetweenTwoPhones() throws {
        let a = Stores(root: dir(), decoy: false), b = Stores(root: dir(), decoy: false)
        a.profile.update(name: "Asha", phone: "+91 98", email: "a@b.c")
        a.expenses.add(title: "Phở", amountMinor: 250_000, currency: "VND", category: "Food", paidBy: "Me", participants: "Me, Ben", business: true, payment: "Cash", home: "USD", rates: ["USD": 1, "VND": 25_000])
        a.plan.add(title: "Dinner", timeMillis: 1_800_000_000_000)
        a.packing.addTemplate(kind: Packing.pack, mode: .solo)
        a.medical.save(MedicalCard(fullName: "Asha", allergies: "Penicillin"))
        a.documents.add(type: "Passport", title: "Passport", number: "P1", holder: "Asha", expiryDay: 21_000, notes: "", photo: Data("photo".utf8))
        _ = a.groups.create(name: "Trip", maxMembers: 12, profile: a.profile.profile)
        a.extras.set(["vault": [["id": 1, "title": "Wifi", "username": "g", "secret": "s", "notes": ""]]])

        let blob = try BackupService.export(a, password: "a long password")
        XCTAssertThrowsError(try BackupService.export(a, password: "short"))
        let counts = try BackupService.check(blob, password: "a long password"); XCTAssertEqual(counts.first(where: { $0.0 == "Expenses" })?.1, 1)
        XCTAssertThrowsError(try BackupService.restore(blob, password: "wrong password", into: b))
        XCTAssertTrue(b.expenses.expenses.isEmpty)                                                          // a wrong password changes nothing

        try BackupService.restore(blob, password: "a long password", into: b)
        XCTAssertEqual(b.profile.profile.userId, a.profile.profile.userId); XCTAssertEqual(b.expenses.expenses.first?.title, "Phở")
        XCTAssertEqual(b.plan.events.count, 1); XCTAssertEqual(b.medical.card.allergies, "Penicillin"); XCTAssertEqual(b.groups.groups.count, 1)
        XCTAssertEqual(b.groups.groups.first?.myId, a.profile.profile.userId)
        XCTAssertEqual(b.documents.photo(of: b.documents.live[0]), Data("photo".utf8))
        XCTAssertEqual((b.extras.sections["vault"] as? [Any])?.count, 1)                                    // kept although the iPhone has no passwords screen yet
        XCTAssertGreaterThan(b.packing.items.count, 10)
    }
}
