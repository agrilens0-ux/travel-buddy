import XCTest
@testable import TravelMateCore

/// The other direction: files and merge cases made by the SWIFT code, which the Android tests must open and reproduce
/// (docs/ios/swift-vectors.json). Writes the file only when TM_SWIFT_VECTORS_OUT is set (the CI does this and uploads it).
final class SwiftMadeVectorsTests: XCTestCase {
    let t0: Int64 = 1_800_000_000_000
    func uid(_ n: Int) -> String { "TM-0000-0000-" + String(format: "%04X", n) }
    let meta = GroupMeta(groupId: "G-0000000000B2", name: "Hội An trip 🍜", leaderId: "TM-0000-0000-0001", maxMembers: 12)
    var keyBytes: Data { Data((0..<32).map { UInt8(($0 * 5 + 1) & 0xFF) }) }

    func m(_ n: Int, _ name: String, family: String = "", at: Int64? = nil, phone: String? = nil) -> GMember { GMember(userId: uid(n), name: name, family: family, phone: phone, joinedAt: t0, updatedAt: at ?? t0) }
    func e(_ owner: Int, _ seq: Int64, _ amount: Int64, payer: Int, shared: [Int], title: String = "Dinner", cur: String = "USD", at: Int64? = nil) -> GExpense {
        GExpense(id: GroupIds.itemId(uid(owner), seq), ownerId: uid(owner), title: title, amountMinor: amount, currency: cur, category: "Food", payerId: uid(payer), sharedWith: shared.map(uid), dateMillis: t0, updatedAt: at ?? t0)
    }
    func state(_ ms: [GMember] = [], _ es: [GExpense] = [], _ ns: [GNotice] = []) -> GroupState {
        var a: [String: GMember] = [:]; ms.forEach { a[$0.userId] = $0 }; var b: [String: GExpense] = [:]; es.forEach { b[$0.id] = $0 }; var c: [String: GNotice] = [:]; ns.forEach { c[$0.id] = $0 }
        return GroupState(members: a, expenses: b, notices: c)
    }
    func packet(_ s: GroupState) -> String { String(decoding: GroupPacket.encode(meta, senderId: uid(1), state: s, now: 0), as: UTF8.self) }

    func testWriteSwiftMadeVectors() throws {
        let key = keyBytes; let keyText = B64.urlEncode(key)
        // 1. an encrypted update file and an invitation made by Swift
        let plain = "swift-made: expenses stay private ✓ Phở"
        let blob = try GroupCrypto.encrypt(Data(plain.utf8), groupId: meta.groupId, key: key)
        let inv = GroupInvite.encode(Invite(groupId: meta.groupId, name: meta.name, key: keyText, leaderId: meta.leaderId, leaderName: "Linh ❤", maxMembers: 12))
        XCTAssertEqual(try GroupCrypto.decrypt(blob, key: key), Data(plain.utf8))

        // 2. merge cases: inputs are Swift packets; the expected result is what the Swift merge gives
        let notice = GNotice(id: GroupIds.itemId(uid(1), 1), kind: GNotice.meet, text: "Lobby at 8 — Phố cổ", lat: 21.0285, lon: 105.8542, authorId: uid(1), atMillis: t0, updatedAt: t0)
        let cases: [(String, GroupState, GroupState)] = [
            ("people, a unicode expense and a notice arrive", state([m(1, "Linh")]), state([m(1, "Linh"), m(2, "Quân", family: "Nguyễn family", phone: "+84 90 123 4567")], [e(2, 1, 250_000, payer: 2, shared: [1, 2], title: "Phở 🍜", cur: "VND")], [notice])),
            ("the owner edits their entry", state([m(1, "Linh"), m(2, "Quân")], [e(2, 1, 5_000, payer: 2, shared: [1, 2])]), state([], [e(2, 1, 6_500, payer: 2, shared: [1, 2], at: t0 + 10)])),
            ("same timestamp tie", state([], [e(2, 1, 5_000, payer: 2, shared: [1, 2], at: t0 + 5)]), state([], [e(2, 1, 7_000, payer: 2, shared: [1, 2], at: t0 + 5)])),
            ("only the leader removes people", state([m(1, "Linh"), m(2, "Quân"), m(3, "Mai")]), state([GMember(userId: uid(3), name: "Mai", joinedAt: t0, updatedAt: t0 + 1, removed: true, removedBy: uid(2))])),
            ("odd cents and families", state([m(1, "A", family: "Fam"), m(2, "B", family: "Fam"), m(3, "C")]), state([], [e(1, 1, 1_001, payer: 1, shared: [1, 2, 3]), e(3, 1, 777, payer: 3, shared: [1, 2, 3])])),
        ]
        var merges: [[String: Any]] = []
        for (name, local, incoming) in cases {
            let r = GroupMerge.merge(local, incoming, meta)
            merges.append(["name": name, "local": packet(local), "incoming": packet(incoming), "expected": packet(r.state), "rejected": r.rejected, "transfers": GroupSplit.settle(r.state).map {
                ["fromKey": $0.fromKey, "fromLabel": $0.fromLabel, "toKey": $0.toKey, "toLabel": $0.toLabel, "amountMinor": $0.amountMinor, "currency": $0.currency] as [String: Any] }])
        }
        // 3. a backup file and PIN hashes made by Swift (Android must open the backup with its own code and reproduce the hashes)
        var bf = BackupFile()
        bf.exportedAt = t0
        bf.expenses = [Expense(id: 1, title: "Bún chả 🍜", amountMinor: 90_000, currency: "VND", category: "Food", paidBy: "Me", participants: "Me, Ben", dateMillis: t0, business: true, payment: "Card", homeMinor: 360, homeCurrency: "USD"),
                       Expense(id: 2, title: "Taxi", amountMinor: 700, currency: "EUR", dateMillis: t0)]
        bf.events = [PlanEvent(id: 1, title: "Dinner", timeMillis: t0 + 3_600_000, notes: "n", placeName: "Pho", lat: 21.0285, lon: 105.8542, clientId: 4)]
        bf.documents = [BackupFile.Doc(item: DocumentItem(id: 1, type: "Passport", title: "Passport", number: "P1", holder: "Linh", expiryDay: 21_000, notes: ""), photoBase64: Data("img".utf8).base64EncodedString())]
        bf.packing = [PackingItem(id: 1, kind: "pack", category: "Health", text: "Sanitiser", done: true)]
        bf.medical = MedicalCard(fullName: "Linh", bloodGroup: "A+", allergies: "None")
        bf.profile = BackupFile.Profile(userId: uid(1), name: "Linh", phone: "+84 90", email: "l@x.vn")
        let sg = StoredGroup(meta: meta, key: keyText, leaderName: "Linh", state: state([m(1, "Linh"), m(2, "Quân")], [e(2, 1, 5_000, payer: 2, shared: [1, 2])]), nextSeq: 2, myId: uid(1), createdAt: t0, sharePhone: true, lastImportAt: 0, lastExportAt: 0)
        bf.groups = [sg]
        bf.passthrough = ["vault": [["id": 1, "title": "Wifi", "username": "g", "secret": "s", "notes": ""]], "contacts": [["id": 1, "name": "Mum", "phone": "+91", "note": ""]]]
        bf.clients = [Client(id: 1, name: "Mr Tran", company: "Tran Ltd", tags: "vip")]; bf.stays = [Stay(id: 1, country: "vn", startDay: 21_000, endDay: 21_005)]
        bf.pins = [Pin(id: 1, name: "Hotel Linh", lat: 21.0285, lon: 105.8542, note: "lake", home: true, kind: "hotel")]
        let backupPass = "swift made password"
        let backupBlob = try BackupCrypto.encrypt(try bf.toJSON(), password: backupPass)
        let pinSalt = Data((0..<16).map { UInt8(($0 * 7 + 2) & 0xFF) })
        let pins = ["4821", "0000", "123456789012"].map { ["pin": $0, "saltBase64": pinSalt.base64EncodedString(), "hashBase64": PinLogic.hash($0, salt: pinSalt).base64EncodedString()] }
        let out: [String: Any] = ["about": "Made by the Swift code (TravelMateCore). The Android tests must open and reproduce all of it. Generated by SwiftMadeVectorsTests.",
                                  "groupId": meta.groupId, "name": meta.name, "leaderId": meta.leaderId, "keyBase64Url": keyText,
                                  "crypto": ["plaintext": plain, "blobBase64": blob.base64EncodedString()], "invite": ["text": inv, "leaderName": "Linh ❤"], "merge": merges,
                                  "backup": ["password": backupPass, "blobBase64": backupBlob.base64EncodedString(), "counts": Dictionary(uniqueKeysWithValues: bf.counts().map { ($0.0, $0.1) })], "pins": pins]
        if let path = ProcessInfo.processInfo.environment["TM_SWIFT_VECTORS_OUT"] {
            try JSONSerialization.data(withJSONObject: out, options: [.prettyPrinted, .sortedKeys]).write(to: URL(fileURLWithPath: path))
        }
        XCTAssertEqual(merges.count, 5)
    }
}
