import XCTest
@testable import TravelMateCore

/// Swift talking to the Android code over a real TCP connection. Only runs in the cloud-Mac job (.github/workflows/lan-cross.yml), which starts
/// the Android side at the same time and shares a folder named by TM_LAN_DIR. Anywhere else these tests are skipped.
final class LanCrossTests: XCTestCase {
    let t0: Int64 = 1_800_000_000_000
    func uid(_ n: Int) -> String { "TM-0000-0000-" + String(format: "%04X", n) }

    private func dir() throws -> URL { let v = ProcessInfo.processInfo.environment["TM_LAN_DIR"]; try XCTSkipUnless(v != nil, "only runs in the cross-platform job"); return URL(fileURLWithPath: v!) }
    private func vec() throws -> (meta: GroupMeta, key: String) {
        var url = URL(fileURLWithPath: #filePath); for _ in 0..<5 { url.deleteLastPathComponent() }
        let j = try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/swift-vectors.json"))) as! [String: Any]
        return (GroupMeta(groupId: j["groupId"] as! String, name: j["name"] as! String, leaderId: j["leaderId"] as! String, maxMembers: 12), j["keyBase64Url"] as! String)
    }

    /// The iPhone: Linh, the leader, with one expense.
    private func swiftPhone() throws -> LanExchangeTests.Phone {
        let (meta, key) = try vec()
        var g = StoredGroup(meta: meta, key: key, leaderName: "Linh", state: GroupState(members: [uid(1): GMember(userId: uid(1), name: "Linh", joinedAt: t0, updatedAt: t0)]), nextSeq: 2, myId: uid(1))
        let e = GExpense(id: GroupIds.itemId(uid(1), 1), ownerId: uid(1), title: "Swift lunch", amountMinor: 4_500, currency: "USD", category: "Food", payerId: uid(1), sharedWith: [uid(1), uid(7)], dateMillis: t0, updatedAt: t0)
        g.state.expenses[e.id] = e
        return LanExchangeTests.Phone(g)
    }

    func testSwiftServesTheAndroidClient() async throws {
        let d = try dir(); let phone = try swiftPhone()
        let handled = expectation(description: "answered a member")
        let server = try LanServer(readSeconds: 30, handler: { blob in let r = phone.handle(blob); if r != nil { handled.fulfill() }; return r }); defer { server.stop() }
        let port = try await server.start()
        try String(port).write(to: d.appendingPathComponent("swift-port.txt"), atomically: true, encoding: .utf8)
        await fulfillment(of: [handled], timeout: 300)
        XCTAssertNotNil(phone.g.state.members[uid(7)], "the iPhone now knows the Android phone's owner")
        XCTAssertEqual(phone.g.state.expenses.values.first { $0.title == "Android coffee" }?.amountMinor, 1_234)
        XCTAssertNotNil(phone.g.state.expenses.values.first { $0.title == "Swift lunch" })
        try "ok".write(to: d.appendingPathComponent("swift-server-ok.txt"), atomically: true, encoding: .utf8)
    }

    func testSwiftAsksTheAndroidServer() async throws {
        let d = try dir(); let phone = try swiftPhone()
        let portFile = d.appendingPathComponent("kt-port.txt")
        var port: UInt16? = nil
        for _ in 0..<1200 { if let t = try? String(contentsOf: portFile, encoding: .utf8), let p = UInt16(t.trimmingCharacters(in: .whitespacesAndNewlines)) { port = p; break }; try await Task.sleep(nanoseconds: 250_000_000) }
        let reply = try await LanExchange.ask(host: "127.0.0.1", port: try XCTUnwrap(port, "no port from the Android server"), mine: phone.file(), readSeconds: 30)
        _ = try GroupEngine.importFile(&phone.g, blob: try XCTUnwrap(reply, "the Android phone must answer a member"))
        XCTAssertNotNil(phone.g.state.members[uid(7)], "the iPhone now knows the Android phone's owner")
        XCTAssertEqual(phone.g.state.expenses.values.first { $0.title == "Android coffee" }?.amountMinor, 1_234)
        XCTAssertNotNil(phone.g.state.expenses.values.first { $0.title == "Swift lunch" })
        try "ok".write(to: d.appendingPathComponent("swift-client-ok.txt"), atomically: true, encoding: .utf8)
    }
}
