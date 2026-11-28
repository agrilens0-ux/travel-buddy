import XCTest
import TravelMateCore
@testable import TravelMate

final class GroupStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private func person(_ name: String) -> Profile { Profile(userId: GroupIds.newUserId(), name: name) }

    func testGroupsSurviveRestart() throws {
        let d = dir(); let me = person("Asha")
        let s = GroupStore(directory: d)
        let id = try XCTUnwrap(s.create(name: "Vietnam", maxMembers: 12, profile: me))
        s.change(id) { _ = try GroupEngine.addExpense(&$0, title: "Taxi", amountMinor: 1_000, currency: "USD", category: "", payerId: me.userId, sharedWith: [me.userId], dateMillis: GroupEngine.now()) }
        let again = GroupStore(directory: d)
        XCTAssertEqual(again.group(id)?.state.expenses.count, 1)
    }

    func testTwoPhonesThroughFiles() throws {
        let a = person("Asha"), b = person("Ben")
        let sa = GroupStore(directory: dir()), sb = GroupStore(directory: dir())
        let id = try XCTUnwrap(sa.create(name: "Trip", maxMembers: 12, profile: a))
        XCTAssertEqual(sb.join(invite: GroupEngine.invite(try XCTUnwrap(sa.group(id))), profile: b), id)
        sb.change(id) { _ = try GroupEngine.addExpense(&$0, title: "Dinner", amountMinor: 3_000, currency: "VND", category: "", payerId: b.userId, sharedWith: [a.userId, b.userId], dateMillis: GroupEngine.now()) }
        let msg = sa.importFile(try GroupEngine.export(try XCTUnwrap(sb.group(id))))
        XCTAssertTrue(msg.contains("1 new"), msg)
        XCTAssertEqual(GroupSplit.settle(try XCTUnwrap(sa.group(id)).state).first?.amountMinor, 1_500)
    }

    func testFriendlyMessagesForWrongFiles() throws {
        let s = GroupStore(directory: dir())
        XCTAssertTrue(s.importFile(Data("hello".utf8)).contains("not a Travel Buddy"))
        let other = try GroupEngine.create(name: "Other", maxMembers: 12, myId: GroupIds.newUserId(), myName: "X")
        XCTAssertTrue(s.importFile(try GroupEngine.export(other)).contains("not in the group"))
    }

    func testJoiningTwiceDoesNotDuplicate() throws {
        let a = person("Asha"), b = person("Ben")
        let sa = GroupStore(directory: dir()), sb = GroupStore(directory: dir())
        let id = try XCTUnwrap(sa.create(name: "Trip", maxMembers: 12, profile: a))
        let inv = GroupEngine.invite(try XCTUnwrap(sa.group(id)))
        _ = sb.join(invite: inv, profile: b); _ = sb.join(invite: inv, profile: b)
        XCTAssertEqual(sb.groups.count, 1)
    }

    func testAmountParsing() {
        XCTAssertEqual(parseMinor("12.50", currency: "USD"), 1250)
        XCTAssertEqual(parseMinor("12,5", currency: "USD"), 1250)
        XCTAssertEqual(parseMinor("250000", currency: "VND"), 250000)
        XCTAssertNil(parseMinor("250000.5", currency: "VND"))
        XCTAssertNil(parseMinor("1.234", currency: "USD"))
        XCTAssertNil(parseMinor("abc", currency: "USD")); XCTAssertNil(parseMinor("", currency: "USD")); XCTAssertNil(parseMinor("0", currency: "USD"))
        XCTAssertNil(parseMinor("1.2.3", currency: "USD")); XCTAssertNil(parseMinor("99999999999999999999", currency: "USD"))
    }
}
