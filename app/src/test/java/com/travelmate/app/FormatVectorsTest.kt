package com.travelmate.app

import com.travelmate.app.logic.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64

/**
 * The "golden examples" of the group file format, saved in docs/ios/test-vectors.json. Any other implementation (an iPhone app, a web page) must
 * reproduce them exactly: open the encrypted file, read the invitation, merge the same way, and settle up to the same payments.
 * First run writes the file; later runs check that the Android code still agrees with it, so a change to the format cannot go unnoticed.
 */
class FormatVectorsTest {
    private val file = File("../docs/ios/test-vectors.json")
    private fun uid(n: Int) = "TM-0000-0000-" + n.toString(16).uppercase().padStart(4, '0')
    private val t0 = 1_800_000_000_000L
    private val meta = GroupMeta("G-0000000000A1", "Vietnam trip", uid(1), GroupMeta.SMALL)
    private val keyBytes = ByteArray(32) { (it * 7 + 3).toByte() }
    private val keyText = Base64.getUrlEncoder().withoutPadding().encodeToString(keyBytes)

    private fun m(n: Int, name: String, family: String = "", at: Long = t0, phone: String? = null, removed: Boolean = false, by: String? = null) = GMember(uid(n), name, family, phone, t0, at, removed, by)
    private fun e(owner: Int, seq: Long, amount: Long, payer: Int, shared: List<Int>, at: Long = t0, cur: String = "USD", title: String = "Dinner", deleted: Boolean = false) =
        GExpense(GroupIds.itemId(uid(owner), seq), uid(owner), title, amount, cur, "Food", uid(payer), shared.map { uid(it) }, t0, at, deleted)
    private fun state(members: List<GMember> = emptyList(), expenses: List<GExpense> = emptyList(), notices: List<GNotice> = emptyList()) =
        GroupState(members.associateBy { it.userId }, expenses.associateBy { it.id }, notices.associateBy { it.id })

    /** A state as text, with everything in a fixed order, so two implementations can compare results exactly. */
    private fun canonical(s: GroupState): String = String(GroupPacket.encode(meta, uid(1), GroupState(s.members.toSortedMap(), s.expenses.toSortedMap(), s.notices.toSortedMap()), 0L), Charsets.UTF_8)

    private data class Case(val name: String, val local: GroupState, val incoming: GroupState)

    private val mergeCases = listOf(
        Case("new people and expenses arrive", state(listOf(m(1, "Asha"))), state(listOf(m(1, "Asha"), m(2, "Raj")), listOf(e(2, 1, 5_000, 2, listOf(1, 2))))),
        Case("the owner edits their own entry", state(listOf(m(1, "Asha"), m(2, "Raj")), listOf(e(2, 1, 5_000, 2, listOf(1, 2), at = t0))), state(expenses = listOf(e(2, 1, 6_000, 2, listOf(1, 2), at = t0 + 10)))),
        Case("an older copy is ignored", state(expenses = listOf(e(2, 1, 6_000, 2, listOf(1, 2), at = t0 + 10))), state(expenses = listOf(e(2, 1, 5_000, 2, listOf(1, 2), at = t0)))),
        Case("someone else's entry cannot be taken over", state(expenses = listOf(e(2, 1, 5_000, 2, listOf(1, 2)))), state(expenses = listOf(e(2, 1, 1, 2, listOf(1, 2), at = t0 + 99).copy(ownerId = uid(3))))),
        Case("a deleted entry stays deleted", state(expenses = listOf(e(2, 1, 5_000, 2, listOf(1, 2), deleted = true, at = t0 + 5))), state(expenses = listOf(e(2, 1, 5_000, 2, listOf(1, 2), at = t0)))),
        Case("two edits at the same time end the same everywhere", state(expenses = listOf(e(2, 1, 5_000, 2, listOf(1, 2), at = t0 + 5))), state(expenses = listOf(e(2, 1, 7_000, 2, listOf(1, 2), at = t0 + 5)))),
        Case("only the leader removes people", state(listOf(m(1, "Asha"), m(2, "Raj"), m(3, "Chi"))), state(listOf(m(3, "Chi", at = t0 + 1, removed = true, by = uid(2)), m(2, "Raj", at = t0 + 1, removed = true, by = uid(1))))),
        Case("only the leader posts notices", state(listOf(m(1, "Asha"))), state(notices = listOf(
            GNotice(GroupIds.itemId(uid(1), 1), GNotice.MEET, "Lobby at 8", 21.03, 105.85, uid(1), t0, t0), GNotice(GroupIds.itemId(uid(2), 1), GNotice.NOTICE, "I am the boss", null, null, uid(2), t0, t0)))),
        Case("bad entries are dropped", state(listOf(m(1, "Asha"))), state(listOf(m(2, "Raj")), listOf(e(2, 1, 0, 2, listOf(1)), e(2, 2, 100, 2, listOf(1), cur = "DOLLARS"), e(2, 3, 100, 2, emptyList()), e(2, 4, 100, 2, listOf(1)).copy(id = "garbage")))),
    )

    private val settleCases = listOf(
        "two people called Raj are two people" to state(listOf(m(1, "Asha"), m(2, "Raj"), m(3, "Raj")), listOf(e(2, 1, 3_000, 2, listOf(1, 2, 3)))),
        "families settle as one unit" to state(
            listOf(m(1, "Asha", "Sharma family"), m(2, "Ben", "Sharma family"), m(3, "Chi", "Tran family"), m(4, "Dev", "Tran family"), m(5, "Eli")),
            listOf(e(1, 1, 5_000, 1, listOf(1, 2, 3, 4, 5)), e(3, 1, 1_000, 3, listOf(1, 2, 3, 4, 5)))),
        "odd cents go to the first IDs, two currencies" to state(listOf(m(1, "A"), m(2, "B"), m(3, "C")), listOf(e(1, 1, 1_001, 1, listOf(1, 2, 3)), e(2, 1, 20_001, 2, listOf(1, 2, 3), cur = "VND"))),
    )

    private fun b64(s: ByteArray) = Base64.getEncoder().encodeToString(s)

    @Test fun goldenExamplesStayTrue() {
        if (!file.exists()) { file.parentFile.mkdirs(); file.writeText(generate().toString(2)) }       // first run only; then the file is checked like any other run
        val j = JSONObject(file.readText())

        // 1. the encrypted file opens with the key and gives the plaintext
        val c = j.getJSONObject("crypto")
        val plain = String(GroupCrypto.decrypt(Base64.getDecoder().decode(c.getString("blobBase64")), GroupIds.keyBytes(c.getString("keyBase64Url"))!!), Charsets.UTF_8)
        assertEquals(c.getString("plaintext"), plain)
        assertEquals(c.getString("groupId"), GroupCrypto.peekGroup(Base64.getDecoder().decode(c.getString("blobBase64"))))

        // 2. the invitation reads back to the same details
        val inv = j.getJSONObject("invite"); val d = GroupInvite.decode("Join us!\n" + inv.getString("text") + "\nBye")!!
        assertEquals(inv.getString("groupId"), d.groupId); assertEquals(inv.getString("name"), d.name); assertEquals(inv.getString("leaderId"), d.leaderId)
        assertEquals(inv.getString("leaderName"), d.leaderName); assertEquals(inv.getInt("maxMembers"), d.maxMembers); assertEquals(inv.getString("keyBase64Url"), d.key)

        // 3. merging gives exactly the expected result
        val merges = j.getJSONArray("merge")
        assertEquals(mergeCases.size, merges.length())
        for (i in 0 until merges.length()) {
            val v = merges.getJSONObject(i)
            val r = GroupMerge.merge(GroupPacket.decode(v.getString("local").toByteArray()).state, GroupPacket.decode(v.getString("incoming").toByteArray()).state, meta)
            // compare what the packets CONTAIN, not how the text is laid out (the order of fields inside text is not part of the format)
            assertTrue(v.getString("name") + "\nexpected: " + v.getString("expected") + "\nactual:   " + canonical(r.state), JSONObject(v.getString("expected")).similar(JSONObject(canonical(r.state))))
            assertEquals(v.getString("name"), v.getInt("rejected"), r.rejected)
        }

        // 4. settling up gives exactly the expected payments
        val settles = j.getJSONArray("settle")
        assertEquals(settleCases.size, settles.length())
        for (i in 0 until settles.length()) {
            val v = settles.getJSONObject(i)
            val t = GroupSplit.settle(GroupPacket.decode(v.getString("state").toByteArray()).state)
            val want = v.getJSONArray("transfers")
            assertEquals(v.getString("name"), want.length(), t.size)
            for (k in t.indices) { val w = want.getJSONObject(k); val x = t[k]
                assertEquals(w.getString("fromKey"), x.fromKey); assertEquals(w.getString("toKey"), x.toKey); assertEquals(w.getLong("amountMinor"), x.amountMinor); assertEquals(w.getString("currency"), x.currency)
                assertEquals(w.getString("fromLabel"), x.fromLabel); assertEquals(w.getString("toLabel"), x.toLabel) }
        }
    }

    @Test fun theExamplesCoverTheRulesThatMatter() {
        // a guard on the examples themselves: the cases must really exercise the rules (not all be "nothing happened")
        val results = mergeCases.map { GroupMerge.merge(it.local, it.incoming, meta) }
        assertTrue("some case must add people and expenses", results.any { it.newMembers > 0 && it.newExpenses > 0 })
        assertTrue("some case must change an entry", results.any { it.changedExpenses > 0 })
        assertTrue("some case must refuse a bad entry", results.count { it.rejected > 0 } >= 3)
        assertTrue("some case must post a notice", results.any { it.newNotices > 0 })
        assertTrue("settling must produce payments", settleCases.all { GroupSplit.settle(it.second).isNotEmpty() })
    }

    private fun generate(): JSONObject {
        val plain = "golden example: expenses stay private"
        val blob = GroupCrypto.encrypt(plain.toByteArray(), meta.groupId, keyBytes)
        val out = JSONObject()
        out.put("about", "Golden examples of the TravelMate group file format. See docs/GROUP_FORMAT.md. Generated by FormatVectorsTest; do not edit by hand.")
        out.put("crypto", JSONObject().put("groupId", meta.groupId).put("keyBase64Url", keyText).put("plaintext", plain).put("blobBase64", b64(blob)))
        val invite = GroupInvite.encode(Invite(meta.groupId, meta.name, keyText, meta.leaderId, "Asha", meta.maxMembers))
        out.put("invite", JSONObject().put("text", invite).put("groupId", meta.groupId).put("name", meta.name).put("keyBase64Url", keyText).put("leaderId", meta.leaderId).put("leaderName", "Asha").put("maxMembers", meta.maxMembers))
        out.put("merge", JSONArray().also { a -> mergeCases.forEach { c ->
            val r = GroupMerge.merge(c.local, c.incoming, meta)
            a.put(JSONObject().put("name", c.name).put("local", canonical(c.local)).put("incoming", canonical(c.incoming)).put("expected", canonical(r.state)).put("rejected", r.rejected)) } })
        out.put("settle", JSONArray().also { a -> settleCases.forEach { (name, s) ->
            a.put(JSONObject().put("name", name).put("state", canonical(s)).put("transfers", JSONArray().also { t -> GroupSplit.settle(s).forEach { x ->
                t.put(JSONObject().put("fromKey", x.fromKey).put("fromLabel", x.fromLabel).put("toKey", x.toKey).put("toLabel", x.toLabel).put("amountMinor", x.amountMinor).put("currency", x.currency)) } })) } })
        return out
    }
}
