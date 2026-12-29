package com.travelmate.app.logic

import java.security.SecureRandom
import java.util.Base64

// =====================================================================================================================
// Travelling together, with no server. Everyone has a random unique ID; a group has a secret key. What each phone knows
// (people, shared expenses, notices) is merged with what other phones send, in any order, any number of times.
// Everything here is plain logic (no Android), so it can be tested thoroughly.
// =====================================================================================================================

/** Random unique IDs and keys. People are always identified by their ID, never by their name, so two "Raj"s can never be mixed up. */
object GroupIds {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"          // no I, L, O, U: easy to read out loud
    private val rnd = SecureRandom()

    private fun chunk(n: Int) = (1..n).map { ALPHABET[rnd.nextInt(ALPHABET.length)] }.joinToString("")

    /** "TM-7K3Q-9XPD-4FB2": 60 random bits, so two phones in the world never get the same one in practice. */
    fun newUserId(): String = "TM-" + chunk(4) + "-" + chunk(4) + "-" + chunk(4)

    /** "G-" and 12 characters. */
    fun newGroupId(): String = "G-" + chunk(12)

    /** A new secret key for a group: 32 random bytes as URL-safe text. */
    fun newKey(): String { val b = ByteArray(32); rnd.nextBytes(b); return Base64.getUrlEncoder().withoutPadding().encodeToString(b) }

    private const val C = "[0-9A-HJKMNP-TV-Z]"
    private val userRx = Regex("TM-$C{4}-$C{4}-$C{4}")
    private val groupRx = Regex("G-$C{12}")
    private val itemRx = Regex("TM-$C{4}-$C{4}-$C{4}/\\d{1,9}")

    fun validUser(s: String) = userRx.matches(s)
    fun validGroup(s: String) = groupRx.matches(s)
    /** The ID of an expense or notice: its owner's ID and a counter that only that owner's phone ever increases. */
    fun itemId(userId: String, seq: Long) = "$userId/$seq"
    fun validItem(s: String) = itemRx.matches(s)
    fun ownerOfItem(s: String) = s.substringBefore('/')

    /** The counter part of an item id ("TM-.../17" gives 17), or 0 when it is not an id. */
    fun seqOf(s: String): Long = s.substringAfter('/', "").toLongOrNull() ?: 0L

    /**
     * Where this phone's own counter starts in a group it has just joined (or been restored into). It must be higher than anything this person
     * made there before on ANY phone, or a new expense would get the id of an old one and silently replace it for everybody. Seconds since
     * 1 Jan 2026 never repeat and stay within the 9 digits the shared file format allows, until about 2057.
     */
    fun seedSeq(nowMs: Long): Long = ((nowMs / 1000L) - 1_767_225_600L).coerceIn(1L, 999_999_000L)

    /** One above the highest counter [userId] has used among [ids], never lower than [current]. */
    fun nextSeqAfter(ids: Collection<String>, userId: String, current: Long): Long =
        maxOf(current, (ids.filter { ownerOfItem(it) == userId }.maxOfOrNull { seqOf(it) } ?: 0L) + 1L)

    fun keyBytes(key: String): ByteArray? = runCatching { Base64.getUrlDecoder().decode(key) }.getOrNull()?.takeIf { it.size == 32 }
}

data class GroupMeta(val groupId: String, val name: String, val leaderId: String, val maxMembers: Int) {
    companion object {
        const val SMALL = 12
        const val LARGE = 50
    }
}

data class GMember(
    val userId: String, val name: String, val family: String, val phone: String?, val joinedAt: Long, val updatedAt: Long,
    val removed: Boolean = false, val removedBy: String? = null,
)

data class GExpense(
    val id: String, val ownerId: String, val title: String, val amountMinor: Long, val currency: String, val category: String,
    val payerId: String, val sharedWith: List<String>, val dateMillis: Long, val updatedAt: Long, val deleted: Boolean = false,
)

data class GNotice(
    val id: String, val kind: String, val text: String, val lat: Double?, val lon: Double?, val authorId: String, val atMillis: Long,
    val updatedAt: Long, val deleted: Boolean = false,
) { companion object { const val NOTICE = "NOTICE"; const val MEET = "MEET" } }

data class GroupState(val members: Map<String, GMember> = emptyMap(), val expenses: Map<String, GExpense> = emptyMap(), val notices: Map<String, GNotice> = emptyMap())

/** The invitation: everything a friend needs to join (the group's name, ID, secret key, and who leads). Shown as a QR code or sent as text. */
data class Invite(val groupId: String, val name: String, val key: String, val leaderId: String, val leaderName: String, val maxMembers: Int)

object GroupInvite {
    private val token = Regex("TMG1\\.[A-Za-z0-9_-]{20,4000}")

    fun encode(i: Invite): String {
        val j = org.json.JSONObject().put("g", i.groupId).put("n", i.name).put("k", i.key).put("l", i.leaderId).put("ln", i.leaderName).put("m", i.maxMembers)
        return "TMG1." + Base64.getUrlEncoder().withoutPadding().encodeToString(j.toString().toByteArray(Charsets.UTF_8))
    }

    /** Finds an invitation inside any text (a WhatsApp message, a scanned code) and checks every part of it. */
    fun decode(text: String): Invite? {
        val t = token.find(text)?.value ?: return null
        return runCatching {
            val j = org.json.JSONObject(String(Base64.getUrlDecoder().decode(t.removePrefix("TMG1.")), Charsets.UTF_8))
            val i = Invite(j.getString("g"), GroupSanitize.text(j.getString("n"), 60), j.getString("k"), j.getString("l"), GroupSanitize.text(j.getString("ln"), 40), j.getInt("m"))
            i.takeIf { GroupIds.validGroup(it.groupId) && GroupIds.validUser(it.leaderId) && GroupIds.keyBytes(it.key) != null && it.maxMembers in 2..GroupMeta.LARGE && it.name.isNotBlank() }
        }.getOrNull()
    }
}

/** Cleans everything that arrives from another phone: a file from a friend must never be able to crash the app or fill it with junk. */
object GroupSanitize {
    fun text(s: String, max: Int): String = s.filter { !it.isISOControl() || it == ' ' }.trim().take(max)
    fun currency(s: String): String? = s.uppercase().takeIf { Regex("[A-Z]{3}").matches(it) }
    const val MAX_AMOUNT = 1_000_000_000_000L
    const val MAX_EXPENSES = 20_000
    const val MAX_NOTICES = 200
    private const val YEAR_2000 = 946_684_800_000L
    private const val YEAR_2100 = 4_102_444_800_000L
    fun time(t: Long): Boolean = t in YEAR_2000..YEAR_2100

    fun member(m: GMember): GMember? {
        if (!GroupIds.validUser(m.userId)) return null
        if (m.updatedAt !in 0..YEAR_2100 || m.joinedAt !in 0..YEAR_2100) return null           // a time far in the future would make an entry win every merge forever
        val name = text(m.name, 40); if (name.isEmpty()) return null
        val phone = m.phone?.let { text(it, 24) }?.takeIf { p -> p.any { it.isDigit() } }
        val removedBy = m.removedBy?.takeIf { GroupIds.validUser(it) }
        return m.copy(name = name, family = text(m.family, 30), phone = phone, removedBy = removedBy, removed = m.removed && removedBy != null)
    }

    fun expense(e: GExpense): GExpense? {
        if (!GroupIds.validItem(e.id) || !GroupIds.validUser(e.ownerId) || GroupIds.ownerOfItem(e.id) != e.ownerId || !GroupIds.validUser(e.payerId)) return null
        if (e.amountMinor !in 1..MAX_AMOUNT) return null
        val cur = currency(e.currency) ?: return null
        val shared = e.sharedWith.filter { GroupIds.validUser(it) }.distinct().take(GroupMeta.LARGE)
        if (shared.isEmpty() || !time(e.dateMillis) || e.updatedAt !in 0..YEAR_2100) return null
        val title = text(e.title, 100); if (title.isEmpty()) return null
        return e.copy(title = title, currency = cur, category = text(e.category, 20), sharedWith = shared)
    }

    fun notice(n: GNotice): GNotice? {
        if (!GroupIds.validItem(n.id) || !GroupIds.validUser(n.authorId) || GroupIds.ownerOfItem(n.id) != n.authorId) return null
        if (n.kind != GNotice.NOTICE && n.kind != GNotice.MEET) return null
        if (n.updatedAt !in 0..YEAR_2100 || n.atMillis !in 0..YEAR_2100) return null
        val text = text(n.text, 300); if (text.isEmpty() && !n.deleted) return null
        val ok = n.lat != null && n.lon != null && Geo.validLat(n.lat) && Geo.validLon(n.lon)
        return n.copy(text = text, lat = if (ok) n.lat else null, lon = if (ok) n.lon else null)
    }
}

/** The result of merging what another phone sent into what this phone knows. */
data class MergeResult(val state: GroupState, val newMembers: Int, val newExpenses: Int, val changedExpenses: Int, val newNotices: Int, val rejected: Int)

object GroupMerge {
    private fun <T> pick(a: T, b: T, stamp: (T) -> Long, tie: (T) -> String): T {
        // the later edit wins; if two edits carry the same time, every phone (on any system) picks the same one: the one whose fixed text has the larger SHA-256
        val ta = stamp(a); val tb = stamp(b)
        return if (ta != tb) (if (ta > tb) a else b) else (if (sha(tie(a)) >= sha(tie(b))) a else b)
    }

    private fun sha(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    private const val SEP = "\u0001"
    private fun f6(d: Double?) = d?.let { String.format(java.util.Locale.US, "%.6f", it) } ?: ""

    /** The fixed text of an entry used only to break a tie: its fields in a set order, joined by U+0001, booleans as true/false, positions with six decimals. */
    internal fun tieText(m: GMember) = listOf(m.userId, m.name, m.family, m.phone ?: "", m.joinedAt, m.updatedAt, m.removed, m.removedBy ?: "").joinToString(SEP)
    internal fun tieText(e: GExpense) = listOf(e.id, e.ownerId, e.title, e.amountMinor, e.currency, e.category, e.payerId, e.sharedWith.sorted().joinToString(","), e.dateMillis, e.updatedAt, e.deleted).joinToString(SEP)
    internal fun tieText(n: GNotice) = listOf(n.id, n.kind, n.text, f6(n.lat), f6(n.lon), n.authorId, n.atMillis, n.updatedAt, n.deleted).joinToString(SEP)

    /**
     * Merges [incoming] into [local]. Safe to repeat and to apply in any order. Rules:
     *  - an expense can only be changed by its owner (its ID starts with the owner's ID, and an incoming copy may never change the owner);
     *  - only the leader can remove a person or post notices;
     *  - nobody can join past the group size;
     *  - anything malformed is dropped and counted, never trusted.
     */
    fun merge(local: GroupState, incoming: GroupState, meta: GroupMeta): MergeResult {
        var rejected = 0
        val members = LinkedHashMap(local.members); var newMembers = 0
        for (raw in incoming.members.toSortedMap().values) {
            val m = GroupSanitize.member(raw) ?: run { rejected++; null } ?: continue
            val have = members[m.userId]
            if (have == null) {
                if (members.values.count { !it.removed } >= meta.maxMembers && !m.removed) { rejected++; continue }
                if (m.removed && m.removedBy != meta.leaderId) { rejected++; continue }
                members[m.userId] = m; newMembers++
            } else {
                if (have.removed) continue                                                            // once removed by the leader, removed
                if (m.removed && m.removedBy != meta.leaderId) { rejected++; continue }               // only the leader removes
                members[m.userId] = pick(have, m, { it.updatedAt }, { tieText(it) })
            }
        }
        val expenses = LinkedHashMap(local.expenses); var newExp = 0; var changed = 0
        for (raw in incoming.expenses.toSortedMap().values) {
            val e = GroupSanitize.expense(raw) ?: run { rejected++; null } ?: continue
            val have = expenses[e.id]
            if (have == null) { if (expenses.size >= GroupSanitize.MAX_EXPENSES) { rejected++; continue }; expenses[e.id] = e; newExp++ }
            else if (have.ownerId != e.ownerId) rejected++                                            // nobody takes over someone else's entry
            else { val chosen = pick(have, e, { it.updatedAt }, { tieText(it) }); if (chosen != have) { expenses[e.id] = chosen; changed++ } }
        }
        val notices = LinkedHashMap(local.notices); var newNot = 0
        for (raw in incoming.notices.toSortedMap().values) {
            val n = GroupSanitize.notice(raw) ?: run { rejected++; null } ?: continue
            if (n.authorId != meta.leaderId) { rejected++; continue }                                 // only the leader posts
            val have = notices[n.id]
            if (have == null) { notices[n.id] = n; newNot++ } else notices[n.id] = pick(have, n, { it.updatedAt }, { tieText(it) })
        }
        val kept = notices.values.sortedWith(compareByDescending<GNotice> { it.updatedAt }.thenBy { it.id }).take(GroupSanitize.MAX_NOTICES).associateBy { it.id }
        return MergeResult(GroupState(members, expenses, kept), newMembers, newExp, changed, newNot, rejected)
    }
}

/** "Who pays whom" for a group: every phone must reach the very same answer, so people are always handled in a fixed order by their ID. */
object GroupSplit {
    data class Transfer(val fromKey: String, val fromLabel: String, val toKey: String, val toLabel: String, val amountMinor: Long, val currency: String)

    /** A settling unit: a family or room if the person named one, otherwise the person alone. */
    fun unitKey(m: GMember?, userId: String): String = if (m == null || m.family.isBlank()) userId else "F:" + m.family.trim().lowercase()
    fun unitLabel(m: GMember?, userId: String): String = if (m == null) userId else if (m.family.isBlank()) m.name else m.family.trim()

    /** Each person's net balance in one currency (positive: is owed money). Cents that do not divide go to the people first in ID order. */
    fun personBalances(expenses: Collection<GExpense>, currency: String): Map<String, Long> {
        val net = sortedMapOf<String, Long>()
        for (e in expenses.filter { !it.deleted && it.currency == currency }.sortedBy { it.id }) {
            val people = e.sharedWith.distinct().sorted()
            if (people.isEmpty()) continue                                  // nobody shares it (damaged row): nothing to divide, and never a division by zero
            val base = e.amountMinor / people.size; val extra = (e.amountMinor % people.size).toInt()
            net.merge(e.payerId, e.amountMinor, Long::plus)
            people.forEachIndexed { i, p -> net.merge(p, -(base + if (i < extra) 1 else 0), Long::plus) }
        }
        return net
    }

    /** A short list of payments that settles everyone (greedy, not proven to be the fewest possible), counting each family or room as one unit. */
    fun settle(state: GroupState): List<Transfer> {
        val out = ArrayList<Transfer>()
        for (cur in state.expenses.values.filter { !it.deleted }.map { it.currency }.distinct().sorted()) {
            val units = sortedMapOf<String, Long>(); val labels = HashMap<String, String>()
            for ((id, v) in personBalances(state.expenses.values, cur)) {
                val m = state.members[id]; val k = unitKey(m, id)
                units.merge(k, v, Long::plus); labels.putIfAbsent(k, unitLabel(m, id))
            }
            val debtors = units.filter { it.value < 0 }.map { it.key to -it.value }.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first }).toMutableList()
            val creditors = units.filter { it.value > 0 }.map { it.key to it.value }.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first }).toMutableList()
            var d = 0; var c = 0
            while (d < debtors.size && c < creditors.size) {
                val pay = minOf(debtors[d].second, creditors[c].second)
                out += Transfer(debtors[d].first, labels[debtors[d].first].orEmpty(), creditors[c].first, labels[creditors[c].first].orEmpty(), pay, cur)
                debtors[d] = debtors[d].first to debtors[d].second - pay; creditors[c] = creditors[c].first to creditors[c].second - pay
                if (debtors[d].second == 0L) d++
                if (creditors[c].second == 0L) c++
            }
        }
        return out
    }

    /** What one person spent for the group and what their share was, in one currency. */
    fun totals(state: GroupState, userId: String, currency: String): Pair<Long, Long> {
        val paid = state.expenses.values.filter { !it.deleted && it.currency == currency && it.payerId == userId }.sumOf { it.amountMinor }
        val bal = personBalances(state.expenses.values, currency)[userId] ?: 0L
        return paid to (paid - bal)
    }
}
