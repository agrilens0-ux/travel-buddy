import XCTest
import TravelMateCore
@testable import TravelMate

final class LanStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private func person(_ name: String) -> Profile { Profile(userId: GroupIds.newUserId(), name: name) }

    func testAFriendConnectingGetsTheMergedAnswerAndWeLearnWhoItWas() throws {
        let a = person("Asha"), b = person("Ben"); let sa = GroupStore(directory: dir()), sb = GroupStore(directory: dir())
        let id = try XCTUnwrap(sa.create(name: "Trip", maxMembers: 12, profile: a))
        XCTAssertEqual(sb.join(invite: GroupEngine.invite(try XCTUnwrap(sa.group(id))), profile: b), id)
        sb.change(id) { _ = try GroupEngine.addExpense(&$0, title: "Dinner", amountMinor: 3_000, currency: "USD", category: "", payerId: b.userId, sharedWith: [a.userId, b.userId], dateMillis: GroupEngine.now()) }
        let out = try XCTUnwrap(sa.exchange(try sb.exportFile(id), groupId: id))
        XCTAssertEqual(out.friend, b.userId); XCTAssertTrue(out.summary.contains("1 new"))
        XCTAssertEqual(sa.group(id)?.state.expenses.count, 1)                                         // Asha learned Ben's expense
        let back = sb.importFile(out.reply); XCTAssertTrue(back.contains("people"))                    // and the answer carries Asha's side back to Ben
        XCTAssertNotNil(sb.group(id)?.state.members[a.userId])
    }

    func testAStrangerOrAnotherGroupGetsNothing() throws {
        let a = person("Asha"); let sa = GroupStore(directory: dir()); let id = try XCTUnwrap(sa.create(name: "Trip", maxMembers: 12, profile: a))
        let eve = GroupStore(directory: dir()); let eid = try XCTUnwrap(eve.create(name: "Eve's", maxMembers: 12, profile: person("Eve")))
        XCTAssertNil(sa.exchange(try eve.exportFile(eid), groupId: id))                              // another group, another key
        var g = try XCTUnwrap(sa.group(id)); g.key = GroupIds.newKey()                                // right group id, wrong key
        let fake = try GroupEngine.export(g)
        XCTAssertNil(sa.exchange(fake, groupId: id)); XCTAssertNil(sa.exchange(Data("garbage".utf8), groupId: id))
        XCTAssertEqual(sa.group(id)?.state.members.count, 1)
    }

    func testTheAnnouncementNamesNoOneAndFindsTheSameGroup() throws {
        let txt = GroupLan.txt(groupIds: ["G-0000000000A1"], userId: "TM-0000-0000-0001")
        XCTAssertFalse(txt.values.contains { $0.contains("A1") || $0.contains("Trip") })             // only a short tag, never the group's ID or name
        let peer = try XCTUnwrap(GroupLan.parseTxt(txt)); XCTAssertEqual(GroupLan.shared(["G-0000000000B2", "G-0000000000A1"], peer), ["G-0000000000A1"])
    }
}
