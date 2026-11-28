import XCTest
import Network
@testable import TravelMateCore

final class LanVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/lan-vectors.json"))) as! [String: Any]
    }
    private func hex(_ d: Data) -> String { d.map { String(format: "%02x", $0) }.joined() }
    private func unhex(_ s: String) -> Data { var d = Data(); var i = s.startIndex; while i < s.endIndex { let j = s.index(i, offsetBy: 2); d.append(UInt8(s[i..<j], radix: 16)!); i = j }; return d }
    private func s(_ v: Any?) -> String? { v is NSNull || v == nil ? nil : v as? String }
    private func i(_ v: Any?) -> Int { (v as! NSNumber).intValue }
    private func b(_ v: Any?) -> Bool { (v as! NSNumber).boolValue }

    func testConstantsTagsAndFrames() throws {
        let j = try vectors(); let c = j["constants"] as! [String: Any]
        XCTAssertEqual(GroupLan.serviceType, c["serviceType"] as? String); XCTAssertEqual(GroupLan.version, c["version"] as? String); XCTAssertEqual(GroupLan.sessionMs, Int64(i(c["sessionMs"]))); XCTAssertEqual(GroupLan.againAfterMs, Int64(i(c["againMs"])))
        XCTAssertEqual(GroupLan.connectMs, i(c["connectMs"])); XCTAssertEqual(GroupLan.readMs, i(c["readMs"])); XCTAssertEqual(GroupLan.maxTags, i(c["maxTags"])); XCTAssertEqual(GroupLan.header, i(c["header"])); XCTAssertEqual(GroupLan.maxFrame, i(c["maxFrame"]))
        for v in j["tags"] as! [[String: Any]] { XCTAssertEqual(GroupLan.tag(v["group"] as! String), v["tag"] as? String) }
        for v in j["frames"] as! [[String: Any]] { XCTAssertEqual(hex(try GroupLan.frame(unhex(v["payload"] as! String))), v["frame"] as? String) }
        XCTAssertThrowsError(try GroupLan.frame(Data())); XCTAssertThrowsError(try GroupLan.frame(Data(count: GroupLan.maxFrame + 1)))
    }

    func testReadingFramesPiecemeal() throws {
        for v in try vectors()["parse"] as! [[String: Any]] {
            let r = GroupLan.parse(unhex(v["buffer"] as! String)); let name = v["name"] as! String
            switch s(v["kind"])! {
            case "needMore": XCTAssertEqual(r, .needMore(missing: v["missing"] is NSNull || v["missing"] == nil ? nil : i(v["missing"])), name)
            case "frame": XCTAssertEqual(r, .frame(payload: unhex(v["payload"] as! String), consumed: i(v["consumed"])), name)
            default: XCTAssertEqual(r, .bad(v["reason"] as! String), name)
            }
        }
    }

    func testAnnouncementsAndWhoConnects() throws {
        let j = try vectors()
        for v in j["txt"] as! [[String: Any]] { XCTAssertEqual(GroupLan.txt(groupIds: v["groups"] as! [String], userId: v["user"] as! String), (v["txt"] as! [String: String]), "\(v["user"]!)") }
        let groups = ["G-0000000000A1", "G-0000000000B2", "G-ZZZZZZZZZZZZ"]
        for v in j["parseTxt"] as! [[String: Any]] {
            let p = GroupLan.parseTxt(v["txt"] as! [String: String]); let tag = "\(v["txt"]!)"
            XCTAssertEqual(p != nil, b(v["ok"]), tag)
            if let p = p { XCTAssertEqual(p.tags, v["tags"] as! [String], tag); XCTAssertEqual(p.userId, s(v["user"]), tag); XCTAssertEqual(GroupLan.shared(groups, p), v["shared"] as! [String], tag) }
        }
        for v in j["initiate"] as! [[String: Any]] { XCTAssertEqual(GroupLan.shouldInitiate(me: v["me"] as! String, other: v["other"] as! String), b(v["connect"]), "\(v)") }
        for v in j["explain"] as! [[String: Any]] { XCTAssertEqual(GroupLan.explain(v["reason"] as! String), v["text"] as? String) }
    }
}

/// Two phones on one computer: real TCP connections on the loopback address, with the real group files, key and merge.
final class LanExchangeTests: XCTestCase {
    let t0: Int64 = 1_800_000_000_000
    func uid(_ n: Int) -> String { "TM-0000-0000-" + String(format: "%04X", n) }
    let meta = GroupMeta(groupId: "G-0000000000C3", name: "Trip", leaderId: "TM-0000-0000-0001", maxMembers: 12)
    var key: Data { Data((0..<32).map { UInt8(($0 * 3 + 7) & 0xFF) }) }

    /// One phone: what it knows, and what it does when a friend connects. Strangers get no answer.
    final class Phone: @unchecked Sendable {
        var g: StoredGroup; private let lock = NSLock()
        init(_ g: StoredGroup) { self.g = g }
        func file() -> Data { lock.lock(); defer { lock.unlock() }; return try! GroupEngine.export(g, at: 1_800_000_000_000) }
        func handle(_ blob: Data) -> Data? {
            lock.lock(); defer { lock.unlock() }
            guard GroupCrypto.peekGroup(blob) == g.meta.groupId, (try? GroupEngine.importFile(&g, blob: blob)) != nil else { return nil }
            return try? GroupEngine.export(g, at: 1_800_000_000_000)
        }
    }

    func phone(_ n: Int, _ name: String, expenses: Int = 0, key k: Data? = nil) throws -> Phone {
        var g = try GroupEngine.join(invite: GroupInvite.encode(Invite(groupId: meta.groupId, name: meta.name, key: B64.urlEncode(k ?? key), leaderId: meta.leaderId, leaderName: "Asha", maxMembers: 12)), myId: uid(n), myName: name, at: t0)
        for i in 0..<expenses { _ = try GroupEngine.addExpense(&g, title: "Dinner \(i)", amountMinor: 1_000 + Int64(i), currency: "USD", category: "Food", payerId: uid(n), sharedWith: [uid(n)], dateMillis: t0, at: t0 + Int64(i)) }
        return Phone(g)
    }

    func serve(_ p: Phone, readSeconds: Double = 2) async throws -> LanServer { let s = try LanServer(readSeconds: readSeconds, handler: { p.handle($0) }); _ = try await s.start(); return s }

    func testTwoPhonesEndUpKnowingTheSameThings() async throws {
        let a = try phone(1, "Asha", expenses: 1), b = try phone(2, "Ben", expenses: 1)
        let server = try await serve(b); defer { server.stop() }
        let reply = try await LanExchange.ask(host: "127.0.0.1", port: server.port, mine: a.file(), readSeconds: 3)
        let r = try GroupEngine.importFile(&a.g, blob: XCTUnwrap(reply))
        XCTAssertGreaterThanOrEqual(r.newExpenses, 1); XCTAssertEqual(Set(a.g.state.members.keys), Set(b.g.state.members.keys))
        XCTAssertEqual(Set(a.g.state.expenses.keys), Set(b.g.state.expenses.keys)); XCTAssertEqual(a.g.state.expenses.count, 2)               // the answer was made after merging
        XCTAssertEqual(GroupSplit.settle(a.g.state), GroupSplit.settle(b.g.state))
    }

    func testAStrangerWithoutTheKeyGetsNoAnswerAtAll() async throws {
        let b = try phone(2, "Ben", expenses: 1); let eve = try phone(9, "Eve", key: Data(repeating: 1, count: 32))
        let server = try await serve(b); defer { server.stop() }
        let reply = try await LanExchange.ask(host: "127.0.0.1", port: server.port, mine: eve.file(), readSeconds: 3)
        XCTAssertNil(reply); XCTAssertNil(b.g.state.members[uid(9)])                              // nothing was learned and nothing was added
    }

    func testAnotherGroupAndGarbageAndRefusedSizesGetNoAnswer() async throws {
        let b = try phone(2, "Ben"); let server = try await serve(b); defer { server.stop() }
        let other = try GroupEngine.create(name: "Other", maxMembers: 12, myId: uid(9), myName: "Eve", at: t0)
        let r1 = try await LanExchange.ask(host: "127.0.0.1", port: server.port, mine: GroupEngine.export(other), readSeconds: 3); XCTAssertNil(r1)
        // raw bytes that are not a frame, a zero length and a length over the limit: the connection is closed with nothing sent back
        for raw in [Data("GET / HTTP/1.1\r\n\r\n".utf8), Data([0x54, 0x4D, 0x4C, 0x31, 0, 0, 0, 0]), Data([0x54, 0x4D, 0x4C, 0x31, 0, 0x80, 0, 1])] {
            let conn = LanConn(NWConnection(host: "127.0.0.1", port: NWEndpoint.Port(rawValue: server.port)!, using: .tcp)); defer { conn.cancel() }
            try await conn.start(timeout: 3); try await conn.send(raw); conn.arm(3)
            let got = try? await conn.receive(max: 10); XCTAssertTrue(got == nil || got! == nil, "nothing may come back for \(raw.count) bytes")
        }
    }

    func testAPhoneThatGoesQuietDoesNotHangTheOtherOne() async throws {
        let b = try phone(2, "Ben"); let server = try await serve(b, readSeconds: 0.4); defer { server.stop() }
        let conn = LanConn(NWConnection(host: "127.0.0.1", port: NWEndpoint.Port(rawValue: server.port)!, using: .tcp)); defer { conn.cancel() }
        try await conn.start(timeout: 3)                                                          // connects and says nothing
        conn.arm(3); let t = Date(); let got = try? await conn.receive(max: 10)
        XCTAssertLessThan(Date().timeIntervalSince(t), 2.5); XCTAssertTrue(got == nil || got! == nil)    // the server gave up and closed
    }

    func testTheConnectingSideGivesUpPlainlyWhenNobodyListensOrTheAnswerIsJunk() async throws {
        let s = try LanServer(handler: { _ in nil }); let port = try await s.start(); s.stop(); try await Task.sleep(nanoseconds: 200_000_000)
        do { _ = try await LanExchange.ask(host: "127.0.0.1", port: port, mine: Data(count: 10), connectSeconds: 2); XCTFail("nobody is listening") } catch { XCTAssertTrue((error as? LanError)?.message.contains("could not be reached") ?? false) }
        // a raw listener that answers with bytes that are not a frame at all
        let raw = try NWListener(using: .tcp); let q = DispatchQueue(label: "test.junk")
        raw.newConnectionHandler = { c in c.start(queue: q); c.receive(minimumIncompleteLength: 1, maximumLength: 64) { _, _, _, _ in c.send(content: Data("junk junk junk".utf8), completion: .contentProcessed { _ in }) } }
        let jp: UInt16 = await withCheckedContinuation { cont in var done = false; raw.stateUpdateHandler = { s in if case .ready = s, !done { done = true; cont.resume(returning: raw.port!.rawValue) } }; raw.start(queue: q) }
        defer { raw.cancel() }
        do { _ = try await LanExchange.ask(host: "127.0.0.1", port: jp, mine: Data(count: 10), readSeconds: 2); XCTFail("junk must be refused") } catch { XCTAssertTrue((error as? LanError)?.message.contains("not a Travel Buddy") ?? false) }
    }

    func testABigGroupFileTravelsInOnePiece() async throws {
        let big = try phone(1, "Asha", expenses: 300), b = try phone(2, "Ben")
        let server = try await serve(b, readSeconds: 5); defer { server.stop() }
        let reply = try await LanExchange.ask(host: "127.0.0.1", port: server.port, mine: big.file(), readSeconds: 5)
        XCTAssertEqual(b.g.state.expenses.count, 300); XCTAssertEqual(GroupCrypto.peekGroup(try XCTUnwrap(reply)), meta.groupId)
    }
}
