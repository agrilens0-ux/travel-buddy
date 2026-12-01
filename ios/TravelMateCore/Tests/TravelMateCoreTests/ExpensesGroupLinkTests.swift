import XCTest
@testable import TravelMateCore

/// The cases of Android's ExpensesGroupLinkTest, with the same expected values.
final class ExpensesGroupLinkTests: XCTestCase {
    private func ex(_ id: Int64, _ title: String, _ ledger: String = "", paid: String = "Me", people: String = "Me") -> Expense {
        Expense(id: id, title: title, amountMinor: 1000, currency: "USD", category: "", paidBy: paid, participants: people, dateMillis: 1, business: false, ledger: ledger)
    }

    // 1. rename / delete a heading
    func testRenameMovesEveryExpenseAndKeepsTheRest() {
        let all = [ex(1, "a", "Goa"), ex(2, "b", "goa"), ex(3, "c"), ex(4, "d", "Spain")]
        let changed = Ledgers.renamed(all, from: "Goa", to: "Goa trip")
        XCTAssertEqual(changed.map { $0.id }, [1, 2]); XCTAssertTrue(changed.allSatisfy { $0.ledger == "Goa trip" })
        let after = all.map { e in changed.first { $0.id == e.id } ?? e }
        XCTAssertEqual(Set(Ledgers.names(after)), ["Personal", "Goa trip", "Spain"])
    }

    func testRenamingOntoAnExistingHeadingMergesThemAndUsesItsSpelling() {
        let all = [ex(1, "a", "Goa"), ex(2, "b", "Spain")]
        XCTAssertEqual(Ledgers.renamed(all, from: "Goa", to: "spain").map { $0.ledger }, ["Spain"])
    }

    func testBuiltInHeadingsCannotBeRenamedOrDeletedAndBadNamesAreExplained() {
        XCTAssertNotNil(Ledgers.renameProblem("Personal", "Home")); XCTAssertNotNil(Ledgers.renameProblem("Business", "Work"))
        XCTAssertNotNil(Ledgers.renameProblem("Goa", "personal")); XCTAssertNotNil(Ledgers.renameProblem("Goa", "  "))
        XCTAssertNotNil(Ledgers.renameProblem("Goa", "Goa"))
        XCTAssertNil(Ledgers.renameProblem("Goa", "goa"))             // only the case changes: allowed
        XCTAssertNil(Ledgers.renameProblem("Goa", "Goa trip"))
        XCTAssertEqual(Ledgers.renameProblem("Goa", "  "), "Type a name for the heading.")
        XCTAssertEqual(Ledgers.renameProblem("Personal", "Home"), "\"Personal\" is a built-in heading and keeps its name.")
        XCTAssertEqual(Ledgers.renameProblem("Goa", "Goa"), "That is already its name.")
        XCTAssertEqual(Ledgers.renameProblem("Goa", "personal"), "\"personal\" is a built-in heading. To move expenses there, delete this heading and choose Personal.")
        XCTAssertTrue(Ledgers.movedToPersonal([ex(1, "a", "Business")], name: "Business").isEmpty)
    }

    func testDeletingAHeadingMovesItsExpensesToPersonalAndLosesNothing() {
        let all = [ex(1, "a", "Goa"), ex(2, "b", "Goa"), ex(3, "c", "Spain")]
        let moved = Ledgers.movedToPersonal(all, name: "Goa")
        XCTAssertEqual(moved.map { $0.id }, [1, 2]); XCTAssertTrue(moved.allSatisfy { Ledgers.of($0) == "Personal" })
        var first = all[0]; first.ledger = ""
        XCTAssertEqual(moved[0], first)
        XCTAssertEqual(Ledgers.names([moved[0], moved[1], all[2]]), ["Personal", "Spain"])
    }

    func testCreatedHeadingListFollowsRenameAndDelete() {
        XCTAssertEqual(Ledgers.renameInList(["Goa", "Spain"], from: "goa", to: "Goa trip"), ["Goa trip", "Spain"])
        XCTAssertEqual(Ledgers.renameInList(["Goa", "Spain"], from: "Goa", to: "spain"), ["Spain"])
        XCTAssertEqual(Ledgers.removeFromList(["Goa", "Spain"], name: "GOA"), ["Spain"])
    }

    // 2. saved names
    func testNameListHasMeFirstNoDuplicatesAndIncludesNamesAlreadyUsed() {
        let used = [ex(1, "a", paid: "raj", people: "Me, Raj, Anil")]
        XCTAssertEqual(People.known(["Mina", "RAJ", "me"], expenses: used), ["Me", "Mina", "RAJ", "Anil"])
        XCTAssertEqual(People.known(["Mina"], expenses: used).count, 4)
        XCTAssertEqual(People.known(["Mina"], extra: ["Zed", "mina"]), ["Me", "Mina", "Zed"])
    }

    func testAddingANameIsTidyCaseInsensitiveAndNeverDuplicates() {
        XCTAssertEqual(People.add([], "  Raj  "), ["Raj"]); XCTAssertEqual(People.add(["Raj"], "RAJ"), ["Raj"]); XCTAssertEqual(People.add(["Raj"], "   "), ["Raj"])
        XCTAssertEqual(People.clean("Raj,   Kumar"), "Raj Kumar")
        XCTAssertEqual(People.clean(String(repeating: "x", count: 100))!.utf16.count, People.maxLen)
        XCTAssertEqual(People.canonical("raj", ["Me", "Raj"]), "Raj")
        XCTAssertEqual(People.canonical("Zed", ["Me", "Raj"]), "Zed"); XCTAssertNil(People.canonical(" ", ["Me"]))
    }

    func testSelectionTogglesAndRoundTripsThroughText() {
        var sel = People.parse("Me, Raj")
        sel = People.toggle(sel, "raj"); XCTAssertEqual(sel, ["Me"])
        sel = People.toggle(sel, "Anil"); XCTAssertEqual(People.join(sel), "Me, Anil")
    }

    func testSavedNamesSurviveTheSettingsRoundTripWithoutMeAndStayShortEnoughForBackup() {
        let enc = People.encode(["Me", "Raj", "raj", "Anil"])
        XCTAssertEqual(enc, "Raj\nAnil"); XCTAssertEqual(People.decode(enc), ["Raj", "Anil"])
        let many = (1...200).map { "Friend number \($0) with a long name" }
        XCTAssertLessThanOrEqual(People.encode(many).utf16.count, 4000)
        XCTAssertLessThanOrEqual(People.decode(People.encode(many)).count, People.max)
    }

    // 3. matching names to group members
    private let meId = "TM-0000-0000-0001", rajId = "TM-0000-0000-0002", anilId = "TM-0000-0000-0003"
    private var members: [GMember] { [
        GMember(userId: meId, name: "Sam Smith", joinedAt: 1, updatedAt: 1), GMember(userId: rajId, name: "Raj Patel", joinedAt: 1, updatedAt: 1), GMember(userId: anilId, name: "Anil", joinedAt: 1, updatedAt: 1),
        GMember(userId: "TM-0000-0000-0004", name: "Raj Shah", joinedAt: 1, updatedAt: 1, removed: true),
    ] }

    func testNamesMatchMembersByFullNameOrUnambiguousFirstName() {
        XCTAssertEqual(GroupBridge.matchMember("Me", members: members, meId: meId), meId)
        XCTAssertEqual(GroupBridge.matchMember("raj patel", members: members, meId: meId), rajId)
        XCTAssertEqual(GroupBridge.matchMember("Raj", members: members, meId: meId), rajId)      // the other Raj has been removed, so this is not ambiguous
        XCTAssertEqual(GroupBridge.matchMember("ANIL", members: members, meId: meId), anilId)
        XCTAssertNil(GroupBridge.matchMember("Mina", members: members, meId: meId)); XCTAssertNil(GroupBridge.matchMember("", members: members, meId: meId))
        let twins = members + [GMember(userId: "TM-0000-0000-0005", name: "Raj Roy", joinedAt: 1, updatedAt: 1)]
        XCTAssertNil(GroupBridge.matchMember("Raj", members: twins, meId: meId))                 // two Rajes: ask, never guess
    }

    func testSendingKeepsPayerAndSplitAndReportsUnknownNames() {
        let r = GroupBridge.resolve(payerName: "Raj", participantNames: ["Me", "Raj", "Mina"], members: members, meId: meId)
        XCTAssertEqual(r.payerId, rajId); XCTAssertEqual(r.sharedIds, [meId, rajId]); XCTAssertEqual(r.unmatched, ["Mina"])
        let overrides: [String: String?] = ["mina": anilId, "zed": nil]
        let fixed = GroupBridge.resolve(payerName: "Raj", participantNames: ["Me", "Mina", "Zed"], members: members, meId: meId, overrides: overrides)
        XCTAssertEqual(fixed.sharedIds, [meId, anilId]); XCTAssertTrue(fixed.unmatched.isEmpty)
        XCTAssertNil(GroupBridge.resolve(payerName: "Mina", participantNames: ["Me"], members: members, meId: meId).payerId)
    }

    // 5. the links between the tabs
    private let g1 = "G-0000000000AB", g2 = "G-0000000000CD"
    private var gx1: String { "\(meId)/7" }
    private var gx2: String { "\(meId)/8" }

    func testLinksRoundTripAndRejectGarbage() {
        let links = [GroupBridge.Link(5, g1, gx1), GroupBridge.Link(6, g2, gx2)]
        XCTAssertEqual(GroupBridge.decode(GroupBridge.encode(links)), links)
        XCTAssertTrue(GroupBridge.decode("x|y|z\n5|nope|\(gx1)\n\n5|\(g1)").isEmpty)
        XCTAssertLessThanOrEqual(GroupBridge.encode((1...500).map { GroupBridge.Link(Int64($0), g1, gx1) }).utf16.count, 4000)
        // the newest links are the ones kept
        let kept = GroupBridge.decode(GroupBridge.encode((1...500).map { GroupBridge.Link(Int64($0), g1, gx1) }))
        XCTAssertEqual(kept.last?.expenseId, 500)
    }

    func testEachExpenseKnowsItsGroupAndEachGroupKnowsItsExpenses() {
        var links: [GroupBridge.Link] = []
        links = GroupBridge.add(links, GroupBridge.Link(5, g1, gx1)); links = GroupBridge.add(links, GroupBridge.Link(5, g2, gx2)); links = GroupBridge.add(links, GroupBridge.Link(6, g1, gx2))
        XCTAssertEqual(Set(GroupBridge.forExpense(links, expenseId: 5).map { $0.groupId }), [g1, g2])
        XCTAssertEqual(Set(GroupBridge.forGroup(links, groupId: g1).map { $0.expenseId }), [5, 6])
        XCTAssertTrue(GroupBridge.alreadySent(links, expenseId: 5, groupId: g1)); XCTAssertFalse(GroupBridge.alreadySent(links, expenseId: 6, groupId: g2))
        XCTAssertEqual(GroupBridge.add(links, GroupBridge.Link(5, g1, "\(meId)/9")).count, 3)
        XCTAssertTrue(GroupBridge.forget(links, expenseId: 5).allSatisfy { $0.expenseId != 5 })
        XCTAssertTrue(GroupBridge.forgetGroup(links, groupId: g1).allSatisfy { $0.groupId != g1 })
    }

    // 4. voice into the group form
    func testSpokenSentenceFillsTheGroupForm() throws {
        let d = try XCTUnwrap(VoiceParser.parse("dinner 1200 paid by Raj", defaultCurrency: "USD"))
        XCTAssertEqual(d.title, "Dinner"); XCTAssertEqual(d.amountMinor, 120_000)
        let r = GroupBridge.fromVoice(d, members: members, meId: meId)
        XCTAssertEqual(r.payerId, rajId); XCTAssertEqual(Set(r.sharedIds), [meId, rajId])
        let solo = GroupBridge.fromVoice(ExpenseDraft(title: "Taxi", amountMinor: 500, currency: "USD", paidBy: "Me", people: ["Me"]), members: members, meId: meId)
        XCTAssertEqual(solo.payerId, meId); XCTAssertTrue(solo.sharedIds.isEmpty)
        let unknown = GroupBridge.fromVoice(try XCTUnwrap(VoiceParser.parse("lunch 20 split with Mina", defaultCurrency: "USD")), members: members, meId: meId)
        XCTAssertEqual(unknown.unmatched, ["Mina"])
    }
}
