package com.travelmate.app

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.backup.Backup
import com.travelmate.app.data.AppDb
import com.travelmate.app.group.GroupRepo
import com.travelmate.app.group.JoinOutcome
import com.travelmate.app.logic.GNotice
import com.travelmate.app.logic.GroupException
import com.travelmate.app.logic.GroupSplit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Several "phones" (each with its own database) travelling together: files are passed between them as they would be over WhatsApp. */
@RunWith(AndroidJUnit4::class)
class GroupDeviceTest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbs = mutableListOf<AppDb>()
    private var now = 1_800_000_000_000L
    private fun phone(): GroupRepo { val db = Room.inMemoryDatabaseBuilder(ctx, AppDb::class.java).allowMainThreadQueries().build(); dbs += db; return GroupRepo(db) { now++ } }

    @Before fun setUp() { dbs.clear() }
    @After fun tearDown() { dbs.forEach { it.close() } }

    private fun fail(msg: String): Nothing = throw AssertionError(msg)
    private suspend fun expectRefused(block: suspend () -> Unit) { try { block(); fail("should have been refused") } catch (e: GroupException) { assertTrue(e.message!!.isNotBlank()) } catch (e: IllegalArgumentException) {} }

    @Test fun twoPhonesShareAGroupAndEndUpIdentical() = runBlocking {
        val a = phone(); val b = phone()
        val pa = a.saveProfile("Asha", "+91 90000 11111", "asha@example.com"); val pb = b.saveProfile("Raj", "", "")
        assertNotEquals("every phone has its own unique ID", pa.userId, pb.userId)
        assertEquals("the ID never changes when details change", pa.userId, a.saveProfile("Asha S", "+91 90000 11111", "asha@example.com").userId)

        val g = a.createGroup("Vietnam trip", 12); assertEquals(pa.userId, g.leaderId)
        val joined = b.join(a.inviteFor(g, "Asha S")); assertTrue(joined is JoinOutcome.Joined)
        assertTrue("joining twice is harmless", b.join(a.inviteFor(g, "Asha S")) is JoinOutcome.AlreadyIn)

        // Raj sends his first update; the leader opens it and now sees Raj
        val r1 = a.import(b.export(g.groupId)); assertEquals(1, r1.newPeople)
        assertEquals(setOf(pa.userId, pb.userId), a.state(g.groupId).members.keys)

        // the leader adds an expense shared by both, and shares it; Raj adds his own
        a.addExpense(g.groupId, "Dinner", 120_000, "USD", "Food", pa.userId, listOf(pa.userId, pb.userId), now)
        b.import(a.export(g.groupId))
        assertEquals(1, b.state(g.groupId).expenses.size)
        val mine = b.addExpense(g.groupId, "Taxi", 40_000, "USD", "Transport", pb.userId, listOf(pa.userId, pb.userId), now)
        a.import(b.export(g.groupId)); b.import(a.export(g.groupId))

        // both phones now hold exactly the same thing, and the same answer to "who pays whom"
        assertEquals(a.state(g.groupId), b.state(g.groupId))
        assertEquals(GroupSplit.settle(a.state(g.groupId)), GroupSplit.settle(b.state(g.groupId)))
        val pay = GroupSplit.settle(a.state(g.groupId)).single()
        assertEquals(pb.userId, pay.fromKey); assertEquals(pa.userId, pay.toKey); assertEquals(40_000L, pay.amountMinor)    // Raj owes Asha 60,000 - 20,000

        // Raj corrects his own entry and everybody follows; nobody can change someone else's
        b.editExpense(g.groupId, mine.id, "Taxi to hotel", 45_000, "USD", "Transport", pb.userId, listOf(pa.userId, pb.userId))
        a.import(b.export(g.groupId))
        assertEquals(45_000L, a.state(g.groupId).expenses[mine.id]!!.amountMinor)
        expectRefused { a.editExpense(g.groupId, mine.id, "Mine now", 1, "USD", "", pa.userId, listOf(pa.userId)) }
        expectRefused { a.deleteExpense(g.groupId, mine.id) }
        val dinner = a.state(g.groupId).expenses.values.first { it.title == "Dinner" }
        expectRefused { b.editExpense(g.groupId, dinner.id, "Free dinner", 1, "USD", "", pb.userId, listOf(pb.userId)) }

        // deleting spreads too
        b.deleteExpense(g.groupId, mine.id); a.import(b.export(g.groupId))
        assertTrue(a.state(g.groupId).expenses[mine.id]!!.deleted)
    }

    @Test fun onlyTheLeaderPostsNoticesAndRemovesPeople() = runBlocking {
        val a = phone(); val b = phone(); val pa = a.saveProfile("Asha", "", ""); val pb = b.saveProfile("Raj", "", "")
        val g = a.createGroup("Trip", 12); b.join(a.inviteFor(g, "Asha")); a.import(b.export(g.groupId))
        val n = a.postNotice(g.groupId, GNotice.MEET, "Lobby at 8:00", 21.03, 105.85)
        b.import(a.export(g.groupId)); assertEquals("Lobby at 8:00", b.state(g.groupId).notices[n.id]!!.text)
        expectRefused { b.postNotice(g.groupId, GNotice.NOTICE, "I am the boss now", null, null) }
        expectRefused { b.removeMember(g.groupId, pa.userId) }
        expectRefused { a.removeMember(g.groupId, pa.userId) }                               // the leader cannot remove themselves
        a.removeMember(g.groupId, pb.userId); b.import(a.export(g.groupId))
        assertTrue(b.state(g.groupId).members[pb.userId]!!.removed)
        a.deleteNotice(g.groupId, n.id); b.import(a.export(g.groupId)); assertTrue(b.state(g.groupId).notices[n.id]!!.deleted)
    }

    @Test fun myFamilyNameAndSharedPhoneTravelToFriends() = runBlocking {
        val a = phone(); val b = phone(); a.saveProfile("Asha", "+91 1", ""); val pb = b.saveProfile("Raj", "+84 90 123 456", "")
        val g = a.createGroup("Trip", 50); assertEquals(50, g.maxMembers); assertEquals("the invitation carries the group size", 50, b.join(a.inviteFor(g, "Asha")).let { (it as JoinOutcome.Joined).group.maxMembers })
        a.import(b.export(g.groupId))
        assertEquals("phone stays private until ticked", null, a.state(g.groupId).members[pb.userId]!!.phone)
        b.updateMe(g.groupId, "Sharma family", true); a.import(b.export(g.groupId))
        val seen = a.state(g.groupId).members[pb.userId]!!; assertEquals("Sharma family", seen.family); assertEquals("+84 90 123 456", seen.phone)
        b.updateMe(g.groupId, "Sharma family", false); a.import(b.export(g.groupId))
        assertEquals("un-ticking removes the number again", null, a.state(g.groupId).members[pb.userId]!!.phone)
    }

    @Test fun strangersAndDamagedFilesAreRefused() = runBlocking {
        val a = phone(); val b = phone(); val c = phone(); a.saveProfile("Asha", "", ""); b.saveProfile("Raj", "", ""); c.saveProfile("Eve", "", "")
        val g = a.createGroup("Trip", 12); b.join(a.inviteFor(g, "Asha"))
        val file = a.export(g.groupId)
        expectRefused { c.import(file) }                                                      // never invited: no key, and not even a group
        val bad = file.copyOf(); bad[bad.size - 3] = (bad[bad.size - 3] + 1).toByte()
        expectRefused { b.import(bad) }
        expectRefused { b.import(ByteArray(40) { 7 }) }
        expectRefused { b.import("hello".toByteArray()) }
        assertTrue(c.join("not an invitation") is JoinOutcome.Failed)
        val d = phone(); assertTrue("details are needed before joining", d.join(a.inviteFor(g, "Asha")) is JoinOutcome.Failed)
    }

    @Test fun aNewCodeLocksTheOldOneOut() = runBlocking {
        val a = phone(); val b = phone(); a.saveProfile("Asha", "", ""); b.saveProfile("Raj", "", "")
        val g = a.createGroup("Trip", 12); b.join(a.inviteFor(g, "Asha")); a.import(b.export(g.groupId))
        a.addExpense(g.groupId, "Dinner", 50_000, "USD", "", a.profile()!!.userId, listOf(a.profile()!!.userId, b.profile()!!.userId), now)
        val g2 = a.newCode(g.groupId)
        assertNotEquals(g.groupId, g2.groupId); assertNotEquals(g.keyB64, g2.keyB64)
        assertTrue("the old group is gone, not left as a duplicate", a.state(g.groupId).members.isEmpty() && a.state(g.groupId).expenses.isEmpty())
        assertEquals("people and expenses carry over", 1, a.state(g2.groupId).expenses.size); assertEquals(2, a.state(g2.groupId).members.size)
        expectRefused { b.import(a.export(g2.groupId)) }                                      // Raj has not joined the new code yet
        assertTrue(b.join(a.inviteFor(g2, "Asha")) is JoinOutcome.Joined)
        b.import(a.export(g2.groupId)); assertEquals(1, b.state(g2.groupId).expenses.size)
        expectRefused { b.newCode(g2.groupId) }                                               // only the leader
    }

    @Test fun leavingDeletesTheGroupFromThisPhoneOnly() = runBlocking {
        val a = phone(); val b = phone(); a.saveProfile("Asha", "", ""); b.saveProfile("Raj", "", "")
        val g = a.createGroup("Trip", 12); b.join(a.inviteFor(g, "Asha")); a.import(b.export(g.groupId))
        b.leave(g.groupId)
        assertTrue(b.state(g.groupId).members.isEmpty()); assertEquals(2, a.state(g.groupId).members.size)
    }

    @Test fun myIdAndGroupsComeBackFromABackup() = runBlocking {
        val a = phone(); val pa = a.saveProfile("Asha", "+91 1", "a@x.org"); val g = a.createGroup("Trip", 50)
        a.addExpense(g.groupId, "Dinner", 50_000, "USD", "Food", pa.userId, listOf(pa.userId), now)
        a.postNotice(g.groupId, GNotice.NOTICE, "Welcome", null, null)
        val before = a.state(g.groupId)
        val pass = "correct horse".toCharArray()
        val file = Backup.export(dbs[0], pass, null, ctx)
        assertTrue("the backup lists the groups", Backup.check(file, pass).let { it["Groups"] == 1 && it["Group expenses"] == 1 })

        val newPhone = phone()                                                                // a brand new phone
        Backup.restore(dbs[1], file, pass, null, ctx)
        assertEquals("my unique ID is the same on the new phone", pa.userId, newPhone.profile()!!.userId)
        assertEquals(before, newPhone.state(g.groupId))
        val restored = dbs[1].groups().group(g.groupId)!!; assertEquals(g.keyB64, restored.keyB64); assertTrue(restored.nextSeq >= g.nextSeq + 2)   // the counter carries on (and is lifted on restore): new entries never reuse an ID
        val more = newPhone.addExpense(g.groupId, "Lunch", 10_000, "USD", "", pa.userId, listOf(pa.userId), now)
        assertFalse(before.expenses.containsKey(more.id))

        // an old backup (no groups inside) leaves the groups that are on the phone
        val old = org.json.JSONObject(String(com.travelmate.app.backup.BackupCrypto.decrypt(file, pass))).apply { remove("groups"); remove("profile"); remove("gmembers"); remove("gexpenses"); remove("gnotices"); put("version", 6) }
        Backup.restore(dbs[1], com.travelmate.app.backup.BackupCrypto.encrypt(old.toString().toByteArray(), pass), pass, null, ctx)
        assertNotNull(dbs[1].groups().group(g.groupId))
    }
}
