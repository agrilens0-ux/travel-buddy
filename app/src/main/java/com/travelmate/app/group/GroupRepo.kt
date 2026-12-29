package com.travelmate.app.group

import androidx.room.withTransaction
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.GroupExpenseRow
import com.travelmate.app.data.GroupMemberRow
import com.travelmate.app.data.GroupNoticeRow
import com.travelmate.app.data.Profile
import com.travelmate.app.data.TravelGroup
import com.travelmate.app.logic.GExpense
import com.travelmate.app.logic.GMember
import com.travelmate.app.logic.GNotice
import com.travelmate.app.logic.GroupCrypto
import com.travelmate.app.logic.GroupException
import com.travelmate.app.logic.GroupIds
import com.travelmate.app.logic.GroupInvite
import com.travelmate.app.logic.GroupMerge
import com.travelmate.app.logic.GroupMeta
import com.travelmate.app.logic.GroupPacket
import com.travelmate.app.logic.GroupSanitize
import com.travelmate.app.logic.GroupState
import com.travelmate.app.logic.Invite

/** What happened when a friend's update file was opened. */
data class ImportOutcome(val groupName: String, val newPeople: Int, val newExpenses: Int, val changedExpenses: Int, val newNotices: Int, val skipped: Int)

sealed class JoinOutcome {
    data class Joined(val group: TravelGroup) : JoinOutcome()
    data class AlreadyIn(val group: TravelGroup) : JoinOutcome()
    data class Failed(val why: String) : JoinOutcome()
}

/**
 * Everything the group screens do, in one place, always through the rules in GroupLogic. Reading and writing happen inside one database
 * transaction, so a crash in the middle of opening a friend's file can never leave a half-merged group.
 */
class GroupRepo(private val db: AppDb, private val clock: () -> Long = { System.currentTimeMillis() }) {
    private val dao get() = db.groups()

    // ---------------- my details ----------------
    suspend fun profile(): Profile? = dao.profileNow()

    /** Saves my details. The ID is made once, the first time, and never changes after that. */
    suspend fun saveProfile(name: String, phone: String, email: String): Profile {
        val cleanName = GroupSanitize.text(name, 40)
        require(cleanName.isNotEmpty()) { "Please enter your name." }
        val old = dao.profileNow()
        val p = Profile(1, old?.userId ?: GroupIds.newUserId(), cleanName, GroupSanitize.text(phone, 24), GroupSanitize.text(email, 80))
        db.withTransaction {
            dao.putProfile(p)
            // my own entry in every group follows my details, so friends see the new name or number after my next update
            dao.groupsNow().forEach { g -> refreshMe(g, p) }
        }
        return p
    }

    private suspend fun refreshMe(g: TravelGroup, p: Profile) {
        val now = clock()
        val have = dao.membersNow(g.groupId).firstOrNull { it.userId == p.userId }
        val phone = if (g.sharePhone && p.phone.isNotBlank()) p.phone else null
        if (have == null || have.name != p.name || have.phone != phone) {
            dao.putMembers(listOf((have ?: newMemberRow(g.groupId, p.userId, p.name, now)).copy(name = p.name, phone = phone, updatedAt = now)))
        }
    }

    private fun newMemberRow(groupId: String, userId: String, name: String, now: Long) =
        GroupMemberRow(groupId, userId, name, "", null, now, now, false, null, 0L)

    // ---------------- groups ----------------
    private fun meta(g: TravelGroup) = GroupMeta(g.groupId, g.name, g.leaderId, g.maxMembers)

    private fun need(p: Profile?): Profile = p ?: throw GroupException("Please save your details first (your name is needed).")

    suspend fun createGroup(name: String, maxMembers: Int): TravelGroup {
        val me = need(dao.profileNow())
        val cleanName = GroupSanitize.text(name, 60); require(cleanName.isNotEmpty()) { "Please give the group a name." }
        require(maxMembers == GroupMeta.SMALL || maxMembers == GroupMeta.LARGE) { "Choose a small or a large group." }
        val now = clock()
        val g = TravelGroup(GroupIds.newGroupId(), cleanName, GroupIds.newKey(), me.userId, maxMembers, now, 1L, false, 0L, 0L)
        db.withTransaction { dao.putGroup(g); dao.putMembers(listOf(newMemberRow(g.groupId, me.userId, me.name, now))) }
        return g
    }

    suspend fun inviteFor(g: TravelGroup, leaderName: String): String = GroupInvite.encode(Invite(g.groupId, g.name, g.keyB64, g.leaderId, leaderName, g.maxMembers))

    suspend fun join(inviteText: String): JoinOutcome {
        val me = dao.profileNow() ?: return JoinOutcome.Failed("Please save your details first (your name is needed).")
        val inv = GroupInvite.decode(inviteText) ?: return JoinOutcome.Failed("That does not look like a Travel Buddy group invitation.")
        dao.group(inv.groupId)?.let { return JoinOutcome.AlreadyIn(it) }
        val now = clock()
        val g = TravelGroup(inv.groupId, inv.name, inv.key, inv.leaderId, inv.maxMembers, now, GroupIds.seedSeq(now), false, 0L, 0L)          // not 1: see seedSeq
        db.withTransaction {
            dao.putGroup(g)
            // the leader is known from the invitation (their own update will bring their real details); I add myself
            val rows = mutableListOf(newMemberRow(g.groupId, me.userId, me.name, now))
            if (inv.leaderId != me.userId) rows += newMemberRow(g.groupId, inv.leaderId, inv.leaderName, 1L).copy(updatedAt = 1L)
            dao.putMembers(rows)
        }
        return JoinOutcome.Joined(g)
    }

    suspend fun leave(groupId: String) = db.withTransaction { dao.deleteMembers(groupId); dao.deleteExpenses(groupId); dao.deleteNotices(groupId); dao.deleteGroup(groupId) }

    // ---------------- reading ----------------
    suspend fun state(groupId: String): GroupState = GroupState(
        dao.membersNow(groupId).map { it.toLogic() }.associateBy { it.userId },
        dao.expensesNow(groupId).map { it.toLogic() }.associateBy { it.id },
        dao.noticesNow(groupId).map { it.toLogic() }.associateBy { it.id },
    )

    // ---------------- my own changes ----------------
    private suspend fun nextId(g: TravelGroup, me: Profile): Pair<String, TravelGroup> {
        // read the counter fresh (not the copy the caller read earlier) and keep it above every id of mine already in the group
        val cur = dao.group(g.groupId) ?: g
        val seq = GroupIds.nextSeqAfter(dao.expensesNow(g.groupId).map { it.id } + dao.noticesNow(g.groupId).map { it.id }, me.userId, cur.nextSeq)
        dao.raiseNextSeq(g.groupId, seq + 1)
        return GroupIds.itemId(me.userId, seq) to cur.copy(nextSeq = seq + 1)
    }

    suspend fun addExpense(groupId: String, title: String, amountMinor: Long, currency: String, category: String, payerId: String, sharedWith: List<String>, dateMillis: Long): GExpense {
        val me = need(dao.profileNow()); val g = dao.group(groupId) ?: throw GroupException("This group no longer exists.")
        return db.withTransaction {
            val (id, _) = nextId(dao.group(groupId) ?: g, me)
            val e = GExpense(id, me.userId, title, amountMinor, currency, category, payerId, sharedWith, dateMillis, clock())
            val clean = GroupSanitize.expense(e) ?: throw GroupException("Check the amount, the currency (three letters) and who shares it.")
            dao.putExpenses(listOf(clean.toRow(groupId))); clean
        }
    }

    /** Only my own entries can be changed or deleted, here and again when a friend's phone merges them. */
    suspend fun editExpense(groupId: String, id: String, title: String, amountMinor: Long, currency: String, category: String, payerId: String, sharedWith: List<String>) {
        val me = need(dao.profileNow())
        db.withTransaction {
            val old = dao.expensesNow(groupId).firstOrNull { it.id == id }?.toLogic() ?: throw GroupException("That expense no longer exists.")
            if (old.ownerId != me.userId) throw GroupException("You can only change your own entries.")
            val e = old.copy(title = title, amountMinor = amountMinor, currency = currency, category = category, payerId = payerId, sharedWith = sharedWith, updatedAt = maxOf(clock(), old.updatedAt + 1))
            val clean = GroupSanitize.expense(e) ?: throw GroupException("Check the amount, the currency (three letters) and who shares it.")
            dao.putExpenses(listOf(clean.toRow(groupId)))
        }
    }

    suspend fun deleteExpense(groupId: String, id: String) {
        val me = need(dao.profileNow())
        db.withTransaction {
            val old = dao.expensesNow(groupId).firstOrNull { it.id == id }?.toLogic() ?: return@withTransaction
            if (old.ownerId != me.userId) throw GroupException("You can only delete your own entries.")
            dao.putExpenses(listOf(old.copy(deleted = true, updatedAt = maxOf(clock(), old.updatedAt + 1)).toRow(groupId)))
        }
    }

    /** My family or room name (people in one family or room settle up as one), and whether friends in this group may see my phone number. */
    suspend fun updateMe(groupId: String, family: String, sharePhone: Boolean) {
        val me = need(dao.profileNow()); val g = dao.group(groupId) ?: return
        db.withTransaction {
            dao.setSharePhone(groupId, sharePhone)
            val have = dao.membersNow(groupId).firstOrNull { it.userId == me.userId } ?: newMemberRow(groupId, me.userId, me.name, clock())
            val phone = if (sharePhone && me.phone.isNotBlank()) me.phone else null
            dao.putMembers(listOf(have.copy(name = me.name, family = GroupSanitize.text(family, 30), phone = phone, updatedAt = maxOf(clock(), have.updatedAt + 1))))
        }
    }

    suspend fun postNotice(groupId: String, kind: String, text: String, lat: Double?, lon: Double?): GNotice {
        val me = need(dao.profileNow()); val g = dao.group(groupId) ?: throw GroupException("This group no longer exists.")
        if (g.leaderId != me.userId) throw GroupException("Only the group leader can post notices.")
        return db.withTransaction {
            val (id, _) = nextId(dao.group(groupId) ?: g, me)
            val n = GroupSanitize.notice(GNotice(id, kind, text, lat, lon, me.userId, clock(), clock())) ?: throw GroupException("Please write the notice.")
            dao.putNotices(listOf(n.toRow(groupId))); n
        }
    }

    suspend fun deleteNotice(groupId: String, id: String) {
        val me = need(dao.profileNow()); val g = dao.group(groupId) ?: return
        if (g.leaderId != me.userId) throw GroupException("Only the group leader can remove notices.")
        db.withTransaction {
            val old = dao.noticesNow(groupId).firstOrNull { it.id == id }?.toLogic() ?: return@withTransaction
            dao.putNotices(listOf(old.copy(deleted = true, updatedAt = maxOf(clock(), old.updatedAt + 1)).toRow(groupId)))
        }
    }

    /** The leader removes someone (for example a person who has left the trip). They stay in old expenses, but cannot be added to new ones. */
    suspend fun removeMember(groupId: String, userId: String) {
        val me = need(dao.profileNow()); val g = dao.group(groupId) ?: return
        if (g.leaderId != me.userId) throw GroupException("Only the group leader can remove people.")
        if (userId == me.userId) throw GroupException("The leader cannot remove themselves.")
        db.withTransaction {
            val have = dao.membersNow(groupId).firstOrNull { it.userId == userId } ?: return@withTransaction
            dao.putMembers(listOf(have.copy(removed = true, removedBy = me.userId, updatedAt = maxOf(clock(), have.updatedAt + 1))))
        }
    }

    /**
     * The leader starts a new group code (for example if an invitation reached someone it should not have). The new group keeps the people and the
     * expenses, but has a new secret key, so the old code and old files stop working. Everyone must join again with the new invitation.
     */
    suspend fun newCode(groupId: String): TravelGroup {
        val me = need(dao.profileNow()); val old = dao.group(groupId) ?: throw GroupException("This group no longer exists.")
        if (old.leaderId != me.userId) throw GroupException("Only the group leader can start a new code.")
        val fresh = old.copy(groupId = GroupIds.newGroupId(), keyB64 = GroupIds.newKey(), createdAt = clock(), lastImportAt = 0L, lastExportAt = 0L)
        db.withTransaction {
            dao.putGroup(fresh)
            dao.putMembers(dao.membersNow(groupId).map { it.copy(groupId = fresh.groupId) })
            dao.putExpenses(dao.expensesNow(groupId).map { it.copy(groupId = fresh.groupId) })
            dao.putNotices(dao.noticesNow(groupId).map { it.copy(groupId = fresh.groupId) })
            // the data moved: the old group (and its old key) must not stay behind as a second, duplicate group
            dao.deleteMembers(groupId); dao.deleteExpenses(groupId); dao.deleteNotices(groupId); dao.deleteGroup(groupId)
        }
        return fresh
    }

    // ---------------- sharing ----------------
    /** The update file for friends: everything this phone knows about the group, encrypted with the group's key. */
    suspend fun export(groupId: String): ByteArray {
        val me = need(dao.profileNow()); val g = dao.group(groupId) ?: throw GroupException("This group no longer exists.")
        val key = GroupIds.keyBytes(g.keyB64) ?: throw GroupException("This group's key is damaged.")
        val now = clock()
        val blob = GroupCrypto.encrypt(GroupPacket.encode(meta(g), me.userId, state(groupId), now), g.groupId, key)
        dao.setLastExport(groupId, now)
        return blob
    }

    /** Opens a friend's update file: finds which of my groups it belongs to, decrypts it, merges it, and saves what changed. */
    suspend fun import(blob: ByteArray): ImportOutcome {
        val gid = GroupCrypto.peekGroup(blob) ?: throw GroupException("This is not a Travel Buddy group file.")
        val g = dao.group(gid) ?: throw GroupException("This file is for a group you have not joined yet. Ask the group leader for the invitation first.")
        val me = dao.profileNow()
        val key = GroupIds.keyBytes(g.keyB64) ?: throw GroupException("This group's key is damaged.")
        val packet = GroupPacket.decode(GroupCrypto.decrypt(blob, key))
        if (packet.groupId != gid) throw GroupException("The file does not match its group.")
        return db.withTransaction {
            val local = state(gid)
            val r = GroupMerge.merge(local, packet.state, meta(g))
            val now = clock()
            // what changed is saved row by row; the sender is marked as heard from now
            dao.putMembers(r.state.members.values.filter { local.members[it.userId] != it || it.userId == packet.senderId }.map { m ->
                val seen = dao.membersNow(gid).firstOrNull { it.userId == m.userId }?.lastSeenAt ?: 0L
                m.toRow(gid, if (m.userId == packet.senderId) now else seen)
            })
            dao.putExpenses(r.state.expenses.values.filter { local.expenses[it.id] != it }.map { it.toRow(gid) })
            dao.putNotices(r.state.notices.values.filter { local.notices[it.id] != it }.map { it.toRow(gid) })
            dao.setLastImport(gid, now)
            // my own items that friends hold (after a re-join or a restore) must never be given out again
            me?.let { dao.raiseNextSeq(gid, GroupIds.nextSeqAfter(r.state.expenses.keys + r.state.notices.keys, it.userId, 1L)) }
            ImportOutcome(g.name, r.newMembers, r.newExpenses, r.changedExpenses, r.newNotices, r.rejected + packet.skipped)
        }
    }
}

// ---------------- rows <-> plain objects ----------------
internal fun GroupMemberRow.toLogic() = GMember(userId, name, family, phone, joinedAt, updatedAt, removed, removedBy)
internal fun GMember.toRow(groupId: String, lastSeen: Long = 0L) = GroupMemberRow(groupId, userId, name, family, phone, joinedAt, updatedAt, removed, removedBy, lastSeen)
internal fun GroupExpenseRow.toLogic() = GExpense(id, ownerId, title, amountMinor, currency, category, payerId, sharedWith.split(',').filter { it.isNotBlank() }, dateMillis, updatedAt, deleted)
internal fun GExpense.toRow(groupId: String) = GroupExpenseRow(groupId, id, ownerId, title, amountMinor, currency, category, payerId, sharedWith.joinToString(","), dateMillis, updatedAt, deleted)
internal fun GroupNoticeRow.toLogic() = GNotice(id, kind, text, lat, lon, authorId, atMillis, updatedAt, deleted)
internal fun GNotice.toRow(groupId: String) = GroupNoticeRow(groupId, id, kind, text, lat, lon, authorId, atMillis, updatedAt, deleted)
