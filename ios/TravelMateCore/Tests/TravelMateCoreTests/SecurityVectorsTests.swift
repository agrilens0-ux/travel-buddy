import XCTest
@testable import TravelMateCore

final class SecurityVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/security-vectors.json"))) as! [String: Any]
    }

    func testPinRulesAndHashesMatchAndroid() throws {
        let j = try vectors()
        for v in j["pinValid"] as! [[String: Any]] { XCTAssertEqual(PinLogic.isValid(v["pin"] as! String), (v["valid"] as! NSNumber).boolValue, "'\(v["pin"]!)'") }
        for v in j["pinHash"] as! [[String: Any]] {
            let pin = v["pin"] as! String; let salt = Data(base64Encoded: v["saltBase64"] as! String)!; let want = Data(base64Encoded: v["hashBase64"] as! String)!
            XCTAssertEqual(PinLogic.hash(pin, salt: salt), want, pin)
            XCTAssertTrue(PinLogic.matches(pin, salt: salt, expected: want)); XCTAssertFalse(PinLogic.matches(pin + "1", salt: salt, expected: want))
        }
    }

    func testLockGrace() throws {
        let g = (try vectors())["grace"] as! [String: Any]
        XCTAssertEqual(LockGrace.normalMs, (g["normal"] as! NSNumber).int64Value); XCTAssertEqual(LockGrace.externalMs, (g["external"] as! NSNumber).int64Value)
        for v in g["cases"] as! [[String: Any]] { XCTAssertEqual(LockGrace.shouldLock(awayMs: (v["awayMs"] as! NSNumber).int64Value, externalActive: (v["external"] as! NSNumber).boolValue), (v["lock"] as! NSNumber).boolValue, "\(v)") }
    }

    func testIOpenTheBackupAndroidMadeAndSeeEverything() throws {
        let b = (try vectors())["backup"] as! [String: Any]
        let blob = Data(base64Encoded: b["blobBase64"] as! String)!
        let plain = try BackupCrypto.decrypt(blob, password: b["password"] as! String)
        XCTAssertEqual(String(decoding: plain, as: UTF8.self), b["plaintext"] as? String)
        XCTAssertThrowsError(try BackupCrypto.decrypt(blob, password: "wrong password"))
        var bad = blob; bad[bad.count - 1] ^= 1
        XCTAssertThrowsError(try BackupCrypto.decrypt(bad, password: b["password"] as! String))
        XCTAssertThrowsError(try BackupCrypto.decrypt(Data("nope".utf8), password: "x"))

        let f = try BackupFile.parse(plain)
        for (k, n) in f.counts() { XCTAssertEqual(n, (b["counts"] as! [String: NSNumber])[k]?.intValue, k) }
        XCTAssertEqual(f.expenses.count, 2); XCTAssertEqual(f.expenses[0].title, "Phở"); XCTAssertNil(f.expenses[1].homeMinor)
        XCTAssertEqual(f.events[0].clientId, 7); XCTAssertEqual(f.documents[0].item.expiryDay, 21000); XCTAssertEqual(f.documents[0].photoBase64, Data("photo-bytes".utf8).base64EncodedString())
        XCTAssertEqual(f.medical?.allergies, "Penicillin"); XCTAssertEqual(f.profile?.userId, "TM-0000-0000-0001")
        XCTAssertEqual(f.groups?.count, 1); XCTAssertEqual(f.groups?[0].state.expenses.count, 1); XCTAssertEqual(f.groups?[0].nextSeq, 3)
        XCTAssertEqual((f.passthrough["vault"] as? [Any])?.count, 1)          // kept although the iPhone has no passwords screen yet
    }

    func testRoundTripKeepsEverythingIncludingWhatTheIPhoneDoesNotHaveYet() throws {
        let b = (try vectors())["backup"] as! [String: Any]
        let first = try BackupFile.parse(try BackupCrypto.decrypt(Data(base64Encoded: b["blobBase64"] as! String)!, password: b["password"] as! String))
        let again = try BackupFile.parse(try first.toJSON())
        XCTAssertEqual(again.expenses, first.expenses); XCTAssertEqual(again.events, first.events); XCTAssertEqual(again.documents, first.documents); XCTAssertEqual(again.packing, first.packing)
        XCTAssertEqual(again.medical, first.medical); XCTAssertEqual(again.profile, first.profile); XCTAssertEqual(again.groups, first.groups)
        let jsonOf = { (x: Any?) in try! JSONSerialization.data(withJSONObject: x as Any, options: [.sortedKeys]) }
        XCTAssertEqual(again.pins, first.pins); XCTAssertEqual(first.pins.count, 1); XCTAssertEqual(first.pins[0].kind, "hotel")
        XCTAssertEqual(again.clients, first.clients); XCTAssertEqual(again.stays, first.stays); XCTAssertEqual(first.clients.first?.tags, "vip"); XCTAssertEqual(first.stays.first?.country, "vn")
        for k in ["vault", "contacts", "settings"] { XCTAssertEqual(jsonOf(again.passthrough[k]), jsonOf(first.passthrough[k]), k) }
        // and it can be sealed and opened again with a new password
        let sealed = try BackupCrypto.encrypt(try first.toJSON(), password: "another password 1")
        XCTAssertEqual(try BackupFile.parse(try BackupCrypto.decrypt(sealed, password: "another password 1")).counts().map { $0.1 }, first.counts().map { $0.1 })
    }

    func testBackupFromANewerVersionOrGarbageIsRefused() {
        XCTAssertThrowsError(try BackupFile.parse(Data("{\"version\":99}".utf8)))
        XCTAssertThrowsError(try BackupFile.parse(Data("junk".utf8)))
        XCTAssertNoThrow(try BackupFile.parse(Data("{\"version\":3}".utf8)))        // an old backup with nothing in it still opens
        XCTAssertNil(try BackupFile.parse(Data("{\"version\":3}".utf8)).groups)     // and leaves current groups alone
    }
}
