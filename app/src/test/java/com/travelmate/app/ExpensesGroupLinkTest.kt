package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.logic.ExpenseDraft
import com.travelmate.app.logic.GMember
import com.travelmate.app.logic.GroupBridge
import com.travelmate.app.logic.Ledgers
import com.travelmate.app.logic.People
import com.travelmate.app.logic.VoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpensesGroupLinkTest {
    private fun ex(id: Long, title: String, ledger: String = "", paid: String = "Me", people: String = "Me") =
        Expense(id = id, title = title, amountMinor = 1000, currency = "USD", category = "", paidBy = paid, participants = people, dateMillis = 1L, business = false, ledger = ledger)

    // ---------- 1. rename / delete a heading ----------
    @Test fun renameMovesEveryExpenseAndKeepsTheRest() {
        val all = listOf(ex(1, "a", "Goa"), ex(2, "b", "goa"), ex(3, "c"), ex(4, "d", "Spain"))
        val changed = Ledgers.renamed(all, "Goa", "Goa trip")
        assertEquals(listOf(1L, 2L), changed.map { it.id })
        assertTrue(changed.all { it.ledger == "Goa trip" })
        assertEquals(setOf("Personal", "Goa trip", "Spain"), Ledgers.names(all.map { e -> changed.firstOrNull { it.id == e.id } ?: e }).toSet())
    }

    @Test fun renamingOntoAnExistingHeadingMergesThemAndUsesItsSpelling() {
        val all = listOf(ex(1, "a", "Goa"), ex(2, "b", "Spain"))
        val changed = Ledgers.renamed(all, "Goa", "spain")
        assertEquals("Spain", changed.single().ledger)
    }

    @Test fun builtInHeadingsCannotBeRenamedOrDeletedAndBadNamesAreExplained() {
        assertNotNull(Ledgers.renameProblem("Personal", "Home"))
        assertNotNull(Ledgers.renameProblem("Business", "Work"))
        assertNotNull(Ledgers.renameProblem("Goa", "personal"))
        assertNotNull(Ledgers.renameProblem("Goa", "  "))
        assertNotNull(Ledgers.renameProblem("Goa", "Goa"))
        assertNull(Ledgers.renameProblem("Goa", "goa"))             // only the case changes: allowed
        assertNull(Ledgers.renameProblem("Goa", "Goa trip"))
        assertTrue(Ledgers.movedToPersonal(listOf(ex(1, "a", "Business")), "Business").isEmpty())
    }

    @Test fun deletingAHeadingMovesItsExpensesToPersonalAndLosesNothing() {
        val all = listOf(ex(1, "a", "Goa"), ex(2, "b", "Goa"), ex(3, "c", "Spain"))
        val moved = Ledgers.movedToPersonal(all, "Goa")
        assertEquals(listOf(1L, 2L), moved.map { it.id })
        assertTrue(moved.all { Ledgers.of(it) == "Personal" })
        // amounts, titles and people are untouched
        assertEquals(all[0].copy(ledger = ""), moved[0])
        assertEquals(listOf("Personal", "Spain"), Ledgers.names(listOf(moved[0], moved[1], all[2])))
    }

    @Test fun createdHeadingListFollowsRenameAndDelete() {
        assertEquals(listOf("Goa trip", "Spain"), Ledgers.renameInList(listOf("Goa", "Spain"), "goa", "Goa trip"))
        assertEquals(listOf("Spain"), Ledgers.renameInList(listOf("Goa", "Spain"), "Goa", "spain"))
        assertEquals(listOf("Spain"), Ledgers.removeFromList(listOf("Goa", "Spain"), "GOA"))
    }

    // ---------- 2. saved names ----------
    @Test fun nameListHasMeFirstNoDuplicatesAndIncludesNamesAlreadyUsed() {
        val used = listOf(ex(1, "a", paid = "raj", people = "Me, Raj, Anil"))
        assertEquals(listOf("Me", "Mina", "RAJ", "Anil"), People.known(listOf("Mina", "RAJ", "me"), used))
        assertEquals(4, People.known(listOf("Mina"), used).size)
    }

    @Test fun addingANameIsTidyCaseInsensitiveAndNeverDuplicates() {
        assertEquals(listOf("Raj"), People.add(emptyList(), "  Raj  "))
        assertEquals(listOf("Raj"), People.add(listOf("Raj"), "RAJ"))
        assertEquals(listOf("Raj"), People.add(listOf("Raj"), "   "))
        assertEquals("Raj Kumar", People.clean("Raj,   Kumar"))          // a comma would split one person into two
        assertEquals(People.MAX_LEN, People.clean("x".repeat(100))!!.length)
        assertEquals("Raj", People.canonical("raj", listOf("Me", "Raj")))
    }

    @Test fun selectionTogglesAndRoundTripsThroughText() {
        var sel = People.parse("Me, Raj")
        sel = People.toggle(sel, "raj"); assertEquals(listOf("Me"), sel)
        sel = People.toggle(sel, "Anil"); assertEquals("Me, Anil", People.join(sel))
    }

    @Test fun savedNamesSurviveTheSettingsRoundTripWithoutMeAndStayShortEnoughForBackup() {
        val enc = People.encode(listOf("Me", "Raj", "raj", "Anil"))
        assertEquals("Raj\nAnil", enc)
        assertEquals(listOf("Raj", "Anil"), People.decode(enc))
        val many = (1..200).map { "Friend number $it with a long name" }
        assertTrue(People.encode(many).length <= 4000)
        assertTrue(People.decode(People.encode(many)).size <= People.MAX)
    }

    // ---------- 3. matching names to group members ----------
    private val meId = "TM-0000-0000-0001"
    private val rajId = "TM-0000-0000-0002"
    private val anilId = "TM-0000-0000-0003"
    private val members = listOf(
        GMember(meId, "Sam Smith", "", null, 1, 1), GMember(rajId, "Raj Patel", "", null, 1, 1), GMember(anilId, "Anil", "", null, 1, 1),
        GMember("TM-0000-0000-0004", "Raj Shah", "", null, 1, 1, removed = true),
    )

    @Test fun namesMatchMembersByFullNameOrUnambiguousFirstName() {
        assertEquals(meId, GroupBridge.matchMember("Me", members, meId))
        assertEquals(rajId, GroupBridge.matchMember("raj patel", members, meId))
        assertEquals(rajId, GroupBridge.matchMember("Raj", members, meId))      // the other Raj has been removed, so this is not ambiguous
        assertEquals(anilId, GroupBridge.matchMember("ANIL", members, meId))
        assertNull(GroupBridge.matchMember("Mina", members, meId))
        assertNull(GroupBridge.matchMember("", members, meId))
        val twins = members + GMember("TM-0000-0000-0005", "Raj Roy", "", null, 1, 1)
        assertNull(GroupBridge.matchMember("Raj", twins, meId))                 // two Rajes: ask, never guess
    }

    @Test fun sendingKeepsPayerAndSplitAndReportsUnknownNames() {
        val r = GroupBridge.resolve("Raj", listOf("Me", "Raj", "Mina"), members, meId)
        assertEquals(rajId, r.payerId)
        assertEquals(listOf(meId, rajId), r.sharedIds)
        assertEquals(listOf("Mina"), r.unmatched)
        // the user's own choices fix the unknown names: Mina is really Anil, and Zed is left out
        val fixed = GroupBridge.resolve("Raj", listOf("Me", "Mina", "Zed"), members, meId, mapOf("mina" to anilId, "zed" to null))
        assertEquals(listOf(meId, anilId), fixed.sharedIds)
        assertTrue(fixed.unmatched.isEmpty())
        assertNull(GroupBridge.resolve("Mina", listOf("Me"), members, meId).payerId)
    }

    // ---------- 5. the links between the tabs ----------
    private val g1 = "G-0000000000AB"
    private val g2 = "G-0000000000CD"
    private val gx1 = "$meId/7"
    private val gx2 = "$meId/8"

    @Test fun linksRoundTripAndRejectGarbage() {
        val links = listOf(GroupBridge.Link(5, g1, gx1), GroupBridge.Link(6, g2, gx2))
        assertEquals(links, GroupBridge.decode(GroupBridge.encode(links)))
        assertTrue(GroupBridge.decode("x|y|z\n5|nope|$gx1\n\n5|$g1").isEmpty())
        assertTrue(GroupBridge.encode((1..500L).map { GroupBridge.Link(it, g1, gx1) }).length <= 4000)
    }

    @Test fun eachExpenseKnowsItsGroupAndEachGroupKnowsItsExpenses() {
        var links = emptyList<GroupBridge.Link>()
        links = GroupBridge.add(links, GroupBridge.Link(5, g1, gx1))
        links = GroupBridge.add(links, GroupBridge.Link(5, g2, gx2))
        links = GroupBridge.add(links, GroupBridge.Link(6, g1, gx2))
        assertEquals(setOf(g1, g2), GroupBridge.forExpense(links, 5).map { it.groupId }.toSet())
        assertEquals(setOf(5L, 6L), GroupBridge.forGroup(links, g1).map { it.expenseId }.toSet())
        assertTrue(GroupBridge.alreadySent(links, 5, g1)); assertFalse(GroupBridge.alreadySent(links, 6, g2))
        // sending the same expense to the same group again replaces the link instead of doubling it
        assertEquals(3, GroupBridge.add(links, GroupBridge.Link(5, g1, "$meId/9")).size)
        assertTrue(GroupBridge.forget(links, 5).none { it.expenseId == 5L })
        assertTrue(GroupBridge.forgetGroup(links, g1).none { it.groupId == g1 })
    }

    // ---------- 4. voice into the group form ----------
    @Test fun spokenSentenceFillsTheGroupForm() {
        val d = VoiceParser.parse("dinner 1200 paid by Raj", "USD")!!
        assertEquals("Dinner", d.title); assertEquals(120_000L, d.amountMinor)
        val r = GroupBridge.fromVoice(d, members, meId)
        assertEquals(rajId, r.payerId)
        assertEquals(setOf(meId, rajId), r.sharedIds.toSet())
        // nobody named: shared by everyone (an empty list means everyone in the group form)
        val solo = GroupBridge.fromVoice(ExpenseDraft("Taxi", 500, "USD", "Me", listOf("Me")), members, meId)
        assertEquals(meId, solo.payerId); assertTrue(solo.sharedIds.isEmpty())
        // a name that is not in the group is reported, not guessed
        val unknown = GroupBridge.fromVoice(VoiceParser.parse("lunch 20 split with Mina", "USD")!!, members, meId)
        assertEquals(listOf("Mina"), unknown.unmatched)
    }
}
