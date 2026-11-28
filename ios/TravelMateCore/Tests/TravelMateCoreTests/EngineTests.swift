import XCTest
@testable import TravelMateCore

/// Two phones, no server: they only ever exchange the encrypted file.
final class EngineTests: XCTestCase {
    let t: Int64 = 1_800_000_000_000
    let a = "TM-AAAA-AAAA-AAA1", b = "TM-BBBB-BBBB-BBB2", c = "TM-CCCC-CCCC-CCC3"

    func twoPhones() throws -> (StoredGroup, StoredGroup) {
        let ga = try GroupEngine.create(name: "Vietnam", maxMembers: 12, myId: a, myName: "Asha", at: t)
        let gb = try GroupEngine.join(invite: GroupEngine.invite(ga), myId: b, myName: "Ben", at: t + 1)
        return (ga, gb)
    }

    func testJoinAndShareExpense() throws {
        var (ga, gb) = try twoPhones()
        _ = try GroupEngine.addExpense(&gb, title: "Dinner", amountMinor: 9_000, currency: "usd", category: "Food", payerId: b, sharedWith: [a, b], dateMillis: t, at: t + 5)
        let r = try GroupEngine.importFile(&ga, blob: GroupEngine.export(gb, at: t + 6))
        XCTAssertEqual(r.newExpenses, 1); XCTAssertEqual(r.newMembers, 1)
        XCTAssertEqual(ga.state.members.count, 2)
        let pay = GroupSplit.settle(ga.state)
        XCTAssertEqual(pay.count, 1); XCTAssertEqual(pay[0].fromKey, a); XCTAssertEqual(pay[0].toKey, b); XCTAssertEqual(pay[0].amountMinor, 4_500)
    }

    func testOnlyOwnerEditsAndDeletes() throws {
        var (ga, gb) = try twoPhones()
        let e = try GroupEngine.addExpense(&gb, title: "Taxi", amountMinor: 500, currency: "USD", category: "", payerId: b, sharedWith: [a, b], dateMillis: t, at: t + 5)
        _ = try GroupEngine.importFile(&ga, blob: GroupEngine.export(gb))
        XCTAssertThrowsError(try GroupEngine.deleteExpense(&ga, id: e.id))                      // A cannot touch B's entry
        try GroupEngine.editExpense(&gb, id: e.id, { $0.amountMinor = 700 }, at: t + 9)
        _ = try GroupEngine.importFile(&ga, blob: GroupEngine.export(gb))
        XCTAssertEqual(ga.state.expenses[e.id]?.amountMinor, 700)
        try GroupEngine.deleteExpense(&gb, id: e.id, at: t + 20)
        _ = try GroupEngine.importFile(&ga, blob: GroupEngine.export(gb))
        XCTAssertEqual(ga.state.expenses[e.id]?.deleted, true)
        XCTAssertTrue(GroupSplit.settle(ga.state).isEmpty)
    }

    func testOnlyLeaderPostsAndRemoves() throws {
        var (ga, gb) = try twoPhones()
        XCTAssertThrowsError(try GroupEngine.postNotice(&gb, kind: GNotice.notice, text: "I am the boss"))
        XCTAssertThrowsError(try GroupEngine.removeMember(&gb, userId: a))
        try GroupEngine.postNotice(&ga, kind: GNotice.meet, text: "Lobby at 8", lat: 21.03, lon: 105.85, at: t + 3)
        _ = try GroupEngine.importFile(&gb, blob: GroupEngine.export(ga))
        XCTAssertEqual(gb.state.notices.count, 1)
        XCTAssertThrowsError(try GroupEngine.removeMember(&ga, userId: b))                      // unknown person: nothing to remove
        _ = try GroupEngine.importFile(&ga, blob: GroupEngine.export(gb))                          // now A has heard of B
        try GroupEngine.removeMember(&ga, userId: b, at: t + 50)
        XCTAssertEqual(ga.state.members[b]?.removed, true)
    }

    func testFileForAnotherGroupOrKeyIsRefused() throws {
        var (ga, _) = try twoPhones()
        let other = try GroupEngine.create(name: "Other", maxMembers: 12, myId: c, myName: "Chi", at: t)
        XCTAssertThrowsError(try GroupEngine.importFile(&ga, blob: GroupEngine.export(other)))
        XCTAssertNil(GroupEngine.groupIndex(for: try GroupEngine.export(other), in: [ga]))
        XCTAssertThrowsError(try GroupEngine.importFile(&ga, blob: Data("not a file at all, just text here..........".utf8)))
    }

    func testGroupSizeIsEnforced() throws {
        var ga = try GroupEngine.create(name: "Tiny", maxMembers: 12, myId: a, myName: "Asha", at: t)
        for i in 0..<14 {
            let id = "TM-0000-0000-" + String(format: "%04X", i + 16)
            let gx = try GroupEngine.join(invite: GroupEngine.invite(ga), myId: id, myName: "P\(i)", at: t + 1)
            _ = try? GroupEngine.importFile(&ga, blob: GroupEngine.export(gx))
        }
        XCTAssertEqual(ga.state.members.values.filter { !$0.removed }.count, 12)
    }

    func testStoredGroupSurvivesSaveAndLoad() throws {
        let (ga, _) = try twoPhones()
        let back = try JSONDecoder().decode(StoredGroup.self, from: JSONEncoder().encode(ga))
        XCTAssertEqual(back, ga)
    }

    func testBadInputIsRefusedNotCrashing() throws {
        var (ga, _) = try twoPhones()
        XCTAssertThrowsError(try GroupEngine.addExpense(&ga, title: "", amountMinor: 100, currency: "USD", category: "", payerId: a, sharedWith: [a], dateMillis: t))
        XCTAssertThrowsError(try GroupEngine.addExpense(&ga, title: "x", amountMinor: 0, currency: "USD", category: "", payerId: a, sharedWith: [a], dateMillis: t))
        XCTAssertThrowsError(try GroupEngine.addExpense(&ga, title: "x", amountMinor: 5, currency: "USD", category: "", payerId: a, sharedWith: [], dateMillis: t))
        XCTAssertThrowsError(try GroupEngine.create(name: "  ", maxMembers: 12, myId: a, myName: "A"))
        XCTAssertThrowsError(try GroupEngine.create(name: "x", maxMembers: 7, myId: a, myName: "A"))
        XCTAssertThrowsError(try GroupEngine.join(invite: "hello", myId: b, myName: "B"))
    }
}
