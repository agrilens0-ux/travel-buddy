package com.travelmate.app

import com.travelmate.app.logic.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class GroupLogicTest {
    private fun uid(n: Int) = "TM-0000-0000-" + n.toString(16).uppercase().padStart(4, '0')
    private val t0 = 1_800_000_000_000L
    private val leader = uid(1)
    private val meta = GroupMeta("G-000000000001", "Vietnam trip", leader, GroupMeta.SMALL)

    private fun member(n: Int, name: String = "Person $n", family: String = "", at: Long = t0, phone: String? = null) = GMember(uid(n), name, family, phone, t0, at)
    private fun exp(owner: Int, seq: Long, amount: Long, payer: Int = owner, shared: List<Int> = listOf(1, 2, 3), at: Long = t0, cur: String = "USD", title: String = "Dinner", deleted: Boolean = false) =
        GExpense(GroupIds.itemId(uid(owner), seq), uid(owner), title, amount, cur, "Food", uid(payer), shared.map { uid(it) }, t0, at, deleted)
    private fun state(members: List<GMember> = emptyList(), expenses: List<GExpense> = emptyList(), notices: List<GNotice> = emptyList()) =
        GroupState(members.associateBy { it.userId }, expenses.associateBy { it.id }, notices.associateBy { it.id })

    // ===================== IDs and invites =====================
    @Test fun idsAreRandomWellFormedAndNeverRepeat() {
        val ids = (1..100_000).map { GroupIds.newUserId() }
        assertEquals(ids.size, ids.toSet().size); assertTrue(ids.all { GroupIds.validUser(it) })
        assertTrue(GroupIds.validGroup(GroupIds.newGroupId())); assertEquals(32, GroupIds.keyBytes(GroupIds.newKey())!!.size)
        assertFalse(GroupIds.validUser("TM-0000-0000-000I")); assertFalse(GroupIds.validUser("tm-0000-0000-0001")); assertFalse(GroupIds.validUser("TM-0000-0000")); assertFalse(GroupIds.validGroup("G-12"))
        assertTrue(GroupIds.validItem(GroupIds.itemId(uid(5), 42))); assertFalse(GroupIds.validItem("TM-0000-0000-0005/")); assertEquals(uid(5), GroupIds.ownerOfItem(GroupIds.itemId(uid(5), 7)))
        assertNull(GroupIds.keyBytes("short")); assertNull(GroupIds.keyBytes("!!!"))
    }

    @Test fun inviteRoundTripsAndIsFoundInsideAMessage() {
        val inv = Invite(GroupIds.newGroupId(), "Hanoi & friends \"2027\"", GroupIds.newKey(), GroupIds.newUserId(), "Asha", 50)
        val text = GroupInvite.encode(inv)
        assertEquals(inv, GroupInvite.decode(text)); assertEquals(inv, GroupInvite.decode("Join my trip on TravelMate!\n$text\nSee you at the airport"))
        assertTrue(text.length < 600)
    }

    @Test fun badInvitesAreRefused() {
        val ok = Invite(GroupIds.newGroupId(), "Trip", GroupIds.newKey(), GroupIds.newUserId(), "Asha", 12)
        for (bad in listOf("", "hello", "TMG1.", "TMG1.AAAAAAAAAAAAAAAAAAAAAAAAAAAA", GroupInvite.encode(ok.copy(maxMembers = 200)), GroupInvite.encode(ok.copy(maxMembers = 1)),
            GroupInvite.encode(ok.copy(key = "AAAA")), GroupInvite.encode(ok.copy(groupId = "x")), GroupInvite.encode(ok.copy(leaderId = "nobody")), GroupInvite.encode(ok.copy(name = "   "))))
            assertNull("'$bad'", GroupInvite.decode(bad))
    }

    // ===================== encrypted files =====================
    private val key = GroupIds.keyBytes(GroupIds.newKey())!!

    @Test fun anEncryptedFileOpensOnlyWithTheRightKey() {
        val blob = GroupCrypto.encrypt("secret expenses".toByteArray(), meta.groupId, key)
        assertEquals(meta.groupId, GroupCrypto.peekGroup(blob)); assertEquals("secret expenses", String(GroupCrypto.decrypt(blob, key)))
        try { GroupCrypto.decrypt(blob, GroupIds.keyBytes(GroupIds.newKey())!!); throw AssertionError("opened with the wrong key") } catch (e: GroupException) { assertTrue(e.message!!.isNotBlank()) }
        assertFalse("the text is not readable in the file", String(blob, Charsets.ISO_8859_1).contains("secret"))
        assertFalse("a new random start each time", blob.contentEquals(GroupCrypto.encrypt("secret expenses".toByteArray(), meta.groupId, key)))
    }

    @Test fun aChangedOrForeignFileIsRefused() {
        val blob = GroupCrypto.encrypt(ByteArray(500) { it.toByte() }, meta.groupId, key)
        for (pos in listOf(5, 20, 30, 100, blob.size - 1)) { val bad = blob.copyOf(); bad[pos] = (bad[pos] + 1).toByte(); try { GroupCrypto.decrypt(bad, key); throw AssertionError("change at $pos not noticed") } catch (e: GroupException) {} }
        for (junk in listOf(ByteArray(0), ByteArray(10), "not a group file at all, just some text of enough length to pass the size check".toByteArray(), ByteArray(9_000_000))) {
            assertNull(GroupCrypto.peekGroup(junk)); try { GroupCrypto.decrypt(junk, key); throw AssertionError("accepted junk") } catch (e: GroupException) {}
        }
        // changing the group named in the clear is noticed too (it is part of what is signed)
        val other = blob.copyOf(); "G-000000000002".toByteArray().copyInto(other, 4)
        try { GroupCrypto.decrypt(other, key); throw AssertionError("group name swapped without notice") } catch (e: GroupException) {}
    }

    @Test fun aPacketRoundTripsExactly() {
        val s = state(listOf(member(1, "Asha", "Family A", phone = "+84 90 111"), member(2, "Raj", at = t0 + 5)), listOf(exp(2, 1, 12_345, shared = listOf(1, 2))),
            listOf(GNotice(GroupIds.itemId(leader, 1), GNotice.MEET, "Lobby at 8", 21.03, 105.85, leader, t0, t0)))
        val d = GroupPacket.decode(GroupPacket.encode(meta, uid(2), s, t0))
        assertEquals(meta.groupId, d.groupId); assertEquals(uid(2), d.senderId); assertEquals(s, d.state); assertEquals(0, d.skipped)
    }

    @Test fun badPacketsAreRefusedOrSkippedNeverCrash() {
        for (bad in listOf("", "{", "[]", """{"v":2,"g":"G-000000000001","from":"${uid(1)}"}""", """{"v":1,"g":"x","from":"y"}""")) try { GroupPacket.decode(bad.toByteArray()); throw AssertionError("accepted: $bad") } catch (e: GroupException) {}
        val d = GroupPacket.decode("""{"v":1,"g":"${meta.groupId}","from":"${uid(2)}","members":[1,{"u":"x"},{"u":"${uid(2)}","n":"Ok","j":1,"t":1}],"expenses":["a"],"notices":null}""".toByteArray())
        assertEquals(1, d.state.members.size); assertEquals(3, d.skipped)
    }

    // ===================== merging what phones know =====================
    @Test fun mergingTheSameThingTwiceChangesNothing() {
        val a = state(listOf(member(1), member(2)), listOf(exp(2, 1, 5_000)))
        val once = GroupMerge.merge(GroupState(), a, meta); val twice = GroupMerge.merge(once.state, a, meta)
        assertEquals(once.state, twice.state); assertEquals(0, twice.newMembers + twice.newExpenses + twice.changedExpenses)
    }

    @Test fun theOrderPhonesMeetInDoesNotMatter() {
        val rnd = Random(3)
        val phones = (1..5).map { p -> state(listOf(member(1), member(p + 1, at = t0 + p)), (1..6).map { exp(p + 1, it.toLong(), 1_000L * it + p, at = t0 + rnd.nextInt(1000)) }) }
        fun fold(order: List<Int>) = order.fold(GroupState()) { acc, i -> GroupMerge.merge(acc, phones[i], meta).state }
        val ref = fold(listOf(0, 1, 2, 3, 4))
        repeat(20) { assertEquals(ref, fold(phones.indices.shuffled(rnd))) }
        assertEquals(30, ref.expenses.size)
    }

    @Test fun onlyTheOwnerChangesAnEntry() {
        val mine = exp(2, 1, 5_000, at = t0)
        val base = state(listOf(member(1), member(2), member(3)), listOf(mine))
        // the owner edits: accepted
        val edited = GroupMerge.merge(base, state(expenses = listOf(mine.copy(amountMinor = 6_000, updatedAt = t0 + 10))), meta).state.expenses[mine.id]!!
        assertEquals(6_000L, edited.amountMinor)
        // an older copy: ignored
        assertEquals(6_000L, GroupMerge.merge(GroupMerge.merge(base, state(expenses = listOf(mine.copy(amountMinor = 6_000, updatedAt = t0 + 10))), meta).state, state(expenses = listOf(mine)), meta).state.expenses[mine.id]!!.amountMinor)
        // somebody else claims the entry (the ID says it is person 2's): refused
        val steal = mine.copy(ownerId = uid(3), amountMinor = 1, updatedAt = t0 + 99)
        val r = GroupMerge.merge(base, state(expenses = listOf(steal)), meta)
        assertEquals(5_000L, r.state.expenses[mine.id]!!.amountMinor); assertEquals(uid(2), r.state.expenses[mine.id]!!.ownerId); assertTrue(r.rejected >= 1)
        // an entry that pretends to be person 2's but carries person 3's owner id is refused outright
        assertEquals(1, GroupMerge.merge(GroupState(), state(expenses = listOf(mine.copy(ownerId = uid(3)))), meta).rejected)
    }

    @Test fun deletingIsAnEditAndSpreads() {
        val e = exp(2, 1, 5_000)
        val deleted = GroupMerge.merge(state(expenses = listOf(e)), state(expenses = listOf(e.copy(deleted = true, updatedAt = t0 + 1))), meta).state
        assertTrue(deleted.expenses[e.id]!!.deleted); assertTrue(GroupSplit.settle(deleted).isEmpty())
        // an old copy of the live entry cannot bring it back
        assertTrue(GroupMerge.merge(deleted, state(expenses = listOf(e)), meta).state.expenses[e.id]!!.deleted)
    }

    @Test fun twoEditsAtTheSameTimeEndTheSameOnEveryPhone() {
        val a = exp(2, 1, 5_000, at = t0 + 5); val b = exp(2, 1, 7_000, at = t0 + 5)
        assertEquals(GroupMerge.merge(state(expenses = listOf(a)), state(expenses = listOf(b)), meta).state, GroupMerge.merge(state(expenses = listOf(b)), state(expenses = listOf(a)), meta).state)
    }

    @Test fun theGroupNeverGrowsPastItsSize() {
        val small = meta.copy(maxMembers = 12)
        val r = GroupMerge.merge(GroupState(), state((1..30).map { member(it) }), small)
        assertEquals(12, r.state.members.size); assertEquals(18, r.rejected)
        val large = GroupMerge.merge(GroupState(), state((1..80).map { member(it) }), meta.copy(maxMembers = GroupMeta.LARGE))
        assertEquals(50, large.state.members.size)
    }

    @Test fun onlyTheLeaderRemovesPeopleAndPostsNotices() {
        val base = state(listOf(member(1), member(2), member(3)))
        val byFriend = member(3).copy(removed = true, removedBy = uid(2), updatedAt = t0 + 1)
        assertFalse(GroupMerge.merge(base, state(listOf(byFriend)), meta).state.members[uid(3)]!!.removed)
        val byLeader = member(3).copy(removed = true, removedBy = leader, updatedAt = t0 + 1)
        val gone = GroupMerge.merge(base, state(listOf(byLeader)), meta).state
        assertTrue(gone.members[uid(3)]!!.removed)
        assertTrue("once removed, a late old copy cannot bring them back", GroupMerge.merge(gone, state(listOf(member(3, at = t0 + 50))), meta).state.members[uid(3)]!!.removed)
        // notices
        val real = GNotice(GroupIds.itemId(leader, 1), GNotice.NOTICE, "Bus at 7", null, null, leader, t0, t0)
        val fake = GNotice(GroupIds.itemId(uid(2), 1), GNotice.NOTICE, "Bus at 9", null, null, uid(2), t0, t0)
        val n = GroupMerge.merge(base, state(notices = listOf(real, fake)), meta)
        assertEquals(setOf(real.id), n.state.notices.keys); assertEquals(1, n.rejected)
    }

    @Test fun hostileEntriesAreDroppedNotTrusted() {
        val evil = listOf(
            exp(2, 1, 0), exp(2, 2, -5), exp(2, 3, GroupSanitize.MAX_AMOUNT + 1), exp(2, 4, 100, cur = "DOLLARS"), exp(2, 5, 100, shared = emptyList()),
            exp(2, 6, 100).copy(dateMillis = 5), exp(2, 7, 100).copy(title = "   "), exp(2, 8, 100).copy(id = "garbage"), exp(2, 9, 100).copy(payerId = "someone"),
        )
        val r = GroupMerge.merge(GroupState(), state(listOf(member(2)), evil), meta)
        assertEquals(0, r.state.expenses.size); assertEquals(evil.size, r.rejected)
        val m = GroupMerge.merge(GroupState(), state(listOf(GMember("nobody", "X", "", null, t0, t0), GMember(uid(9), "\u0000\u0007Bad\nName", "F".repeat(500), "call me", t0, t0))), meta).state.members
        assertEquals(1, m.size); assertEquals("BadName", m[uid(9)]!!.name); assertEquals(30, m[uid(9)]!!.family.length); assertNull("a phone must contain digits", m[uid(9)]!!.phone)
    }

    // ===================== who pays whom =====================
    @Test fun twoPeopleCalledRajAreTwoPeople() {
        val s = state(listOf(member(1, "Asha"), member(2, "Raj"), member(3, "Raj")), listOf(exp(2, 1, 3_000, payer = 2, shared = listOf(1, 2, 3))))
        val t = GroupSplit.settle(s)
        assertEquals(2, t.size); assertTrue(t.all { it.toKey == uid(2) }); assertEquals(setOf(uid(1), uid(3)), t.map { it.fromKey }.toSet()); assertTrue(t.all { it.amountMinor == 1_000L })
    }

    @Test fun familiesSettleAsOneUnit() {
        val s = state(
            listOf(member(1, "Asha", "Sharma family"), member(2, "Ben", "Sharma family"), member(3, "Chi", "Tran family"), member(4, "Dev", "Tran family"), member(5, "Eli")),
            listOf(exp(1, 1, 5_000, shared = listOf(1, 2, 3, 4, 5)), exp(3, 1, 1_000, shared = listOf(1, 2, 3, 4, 5))),
        )
        val t = GroupSplit.settle(s)
        assertTrue(t.all { it.fromLabel in setOf("Sharma family", "Tran family", "Eli") && it.toLabel in setOf("Sharma family", "Tran family", "Eli") })
        // after the payments, every family and person is even
        val unitBal = HashMap<String, Long>()
        for ((id, v) in GroupSplit.personBalances(s.expenses.values, "USD")) unitBal.merge(GroupSplit.unitKey(s.members[id], id), v, Long::plus)
        t.forEach { x -> unitBal.merge(x.fromKey, x.amountMinor, Long::plus); unitBal.merge(x.toKey, -x.amountMinor, Long::plus) }
        assertTrue("not even: $unitBal", unitBal.values.all { it == 0L })
        assertEquals("the five people are three units", 3, s.members.values.map { GroupSplit.unitKey(it, it.userId) }.toSet().size)
        assertTrue("a family is one unit, so nobody pays their own family", t.none { it.fromKey == it.toKey })
    }

    @Test fun everyPhoneGetsTheSameAnswer() {
        val rnd = Random(11)
        val members = (1..20).map { member(it, "P$it", if (it % 4 == 0) "Fam ${it % 3}" else "") }
        val expenses = (1..300).map { exp(1 + rnd.nextInt(20), it.toLong(), 100L + rnd.nextInt(90_000), payer = 1 + rnd.nextInt(20), shared = (1..20).shuffled(rnd).take(1 + rnd.nextInt(20))) }
        val ref = GroupSplit.settle(state(members, expenses))
        repeat(15) { assertEquals(ref, GroupSplit.settle(state(members.shuffled(rnd), expenses.shuffled(rnd)))) }
        val bal = GroupSplit.personBalances(expenses, "USD"); assertEquals(0L, bal.values.sum())
        assertTrue("${ref.size} payments for 20 people", ref.size <= 19)
    }

    @Test fun currenciesAreSettledSeparatelyAndOddCentsAreNeverLost() {
        val s = state(listOf(member(1), member(2), member(3)), listOf(exp(1, 1, 1_000, shared = listOf(1, 2, 3)), exp(2, 1, 20_001, shared = listOf(1, 2, 3), cur = "VND"), exp(3, 1, 1, shared = listOf(1, 2), cur = "EUR")))
        for (c in listOf("USD", "VND", "EUR")) assertEquals(c, 0L, GroupSplit.personBalances(s.expenses.values, c).values.sum())
        assertEquals(setOf("USD", "VND", "EUR"), GroupSplit.settle(s).map { it.currency }.toSet())
    }

    @Test fun totalsForOnePerson() {
        val s = state(listOf(member(1), member(2)), listOf(exp(1, 1, 3_000, shared = listOf(1, 2)), exp(2, 1, 1_000, shared = listOf(1, 2))))
        assertEquals(3_000L to 2_000L, GroupSplit.totals(s, uid(1), "USD")); assertEquals(1_000L to 2_000L, GroupSplit.totals(s, uid(2), "USD"))
    }

    // ===================== a full group of 50 =====================
    @Test fun aFullGroupOfFiftyWithThousandsOfExpensesIsQuick() {
        val rnd = Random(5); val big = meta.copy(maxMembers = GroupMeta.LARGE)
        val members = (1..50).map { member(it, "Person $it", "Room ${it / 2}") }
        val expenses = (1..4000).map { exp(1 + rnd.nextInt(50), it.toLong(), 100L + rnd.nextInt(500_000), payer = 1 + rnd.nextInt(50), shared = (1..50).shuffled(rnd).take(2 + rnd.nextInt(10))) }
        val t0n = System.nanoTime()
        val blob = GroupCrypto.encrypt(GroupPacket.encode(big, uid(1), state(members, expenses), t0), big.groupId, key)
        val back = GroupPacket.decode(GroupCrypto.decrypt(blob, key))
        val merged = GroupMerge.merge(GroupState(), back.state, big)
        val settle = GroupSplit.settle(merged.state)
        val ms = (System.nanoTime() - t0n) / 1_000_000
        assertEquals(50, merged.state.members.size); assertEquals(4000, merged.state.expenses.size); assertEquals(0, merged.rejected)
        assertTrue("${blob.size} bytes", blob.size < 2_500_000); assertTrue("took $ms ms", ms < 8_000); assertTrue(settle.size <= 25)
    }
}
