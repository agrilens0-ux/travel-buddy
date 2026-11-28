import XCTest
@testable import TravelMateCore

/// Reproduces every golden example in docs/ios/test-vectors.json (made by the Android code).
final class VectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        let url = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent().appendingPathComponent("docs/ios/test-vectors.json")
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url)) as! [String: Any]
    }
    private let meta = GroupMeta(groupId: "G-0000000000A1", name: "Vietnam trip", leaderId: "TM-0000-0000-0001", maxMembers: 12)

    func testCryptoOpensAndroidFile() throws {
        let c = try vectors()["crypto"] as! [String: Any]
        let blob = Data(base64Encoded: c["blobBase64"] as! String)!
        let key = GroupIds.keyBytes(c["keyBase64Url"] as! String)!
        XCTAssertEqual(c["groupId"] as? String, GroupCrypto.peekGroup(blob))
        XCTAssertEqual(c["plaintext"] as? String, String(decoding: try GroupCrypto.decrypt(blob, key: key), as: UTF8.self))
        // and our own file opens, a wrong key and a changed group id do not
        let mine = try GroupCrypto.encrypt(Data("hello".utf8), groupId: meta.groupId, key: key)
        XCTAssertEqual(try GroupCrypto.decrypt(mine, key: key), Data("hello".utf8))
        XCTAssertThrowsError(try GroupCrypto.decrypt(mine, key: Data(repeating: 1, count: 32)))
        var bad = mine; bad[5] = bad[5] == 0x30 ? 0x31 : 0x30
        XCTAssertThrowsError(try GroupCrypto.decrypt(bad, key: key))
    }

    func testInvite() throws {
        let i = try vectors()["invite"] as! [String: Any]
        let d = GroupInvite.decode("Join us!\n" + (i["text"] as! String) + "\nBye")!
        XCTAssertEqual(d.groupId, i["groupId"] as? String); XCTAssertEqual(d.name, i["name"] as? String); XCTAssertEqual(d.leaderId, i["leaderId"] as? String)
        XCTAssertEqual(d.leaderName, i["leaderName"] as? String); XCTAssertEqual(d.maxMembers, (i["maxMembers"] as! NSNumber).intValue); XCTAssertEqual(d.key, i["keyBase64Url"] as? String)
        XCTAssertEqual(GroupInvite.decode(GroupInvite.encode(d)), d)
    }

    private func canonical(_ s: GroupState) -> [String: Any] {
        try! JSONSerialization.jsonObject(with: GroupPacket.encode(meta, senderId: "TM-0000-0000-0001", state: s, now: 0)) as! [String: Any]
    }

    func testMergeCases() throws {
        let merges = try vectors()["merge"] as! [[String: Any]]
        XCTAssertEqual(merges.count, 9)
        for v in merges {
            let name = v["name"] as! String
            let local = try GroupPacket.decode(Data((v["local"] as! String).utf8)).state
            let incoming = try GroupPacket.decode(Data((v["incoming"] as! String).utf8)).state
            let r = GroupMerge.merge(local, incoming, meta)
            let expected = try JSONSerialization.jsonObject(with: Data((v["expected"] as! String).utf8)) as! [String: Any]
            XCTAssertTrue(NSDictionary(dictionary: expected).isEqual(to: canonical(r.state)), "\(name)\nexpected: \(expected)\nactual: \(canonical(r.state))")
            XCTAssertEqual(r.rejected, (v["rejected"] as! NSNumber).intValue, name)
        }
    }

    func testSettleCases() throws {
        let settles = try vectors()["settle"] as! [[String: Any]]
        XCTAssertEqual(settles.count, 3)
        for v in settles {
            let name = v["name"] as! String
            let t = GroupSplit.settle(try GroupPacket.decode(Data((v["state"] as! String).utf8)).state)
            let want = v["transfers"] as! [[String: Any]]
            XCTAssertEqual(want.count, t.count, name)
            for (k, w) in want.enumerated() where k < t.count {
                XCTAssertEqual(w["fromKey"] as? String, t[k].fromKey, name); XCTAssertEqual(w["toKey"] as? String, t[k].toKey, name)
                XCTAssertEqual((w["amountMinor"] as! NSNumber).int64Value, t[k].amountMinor, name); XCTAssertEqual(w["currency"] as? String, t[k].currency, name)
                XCTAssertEqual(w["fromLabel"] as? String, t[k].fromLabel, name); XCTAssertEqual(w["toLabel"] as? String, t[k].toLabel, name)
            }
        }
    }

    func testIdsLookRight() {
        for _ in 0..<50 { XCTAssertTrue(GroupIds.validUser(GroupIds.newUserId())); XCTAssertTrue(GroupIds.validGroup(GroupIds.newGroupId())); XCTAssertNotNil(GroupIds.keyBytes(GroupIds.newKey())) }
        XCTAssertFalse(GroupIds.validUser("TM-0000-0000-000I"))
    }
}
