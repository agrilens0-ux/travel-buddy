package com.travelmate.app

import com.travelmate.app.backup.BackupCrypto
import com.travelmate.app.logic.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64

/**
 * The other direction of the cross-platform proof: files and merge cases made by the iPhone code (Swift), saved in docs/ios/swift-vectors.json.
 * The Android code must open the iPhone's encrypted file, read its invitation, merge to the same result and settle up to the same payments,
 * so an iPhone and an Android phone can be in the same group.
 */
class SwiftMadeVectorsTest {
    @Test fun androidOpensTheBackupTheIPhoneMadeAndReproducesItsPinHashes() {
        val b = j.getJSONObject("backup"); val blob = Base64.getDecoder().decode(b.getString("blobBase64"))
        val counts = com.travelmate.app.backup.Backup.check(blob, b.getString("password").toCharArray())          // Android's own reader
        b.getJSONObject("counts").keys().forEach { k -> assertEquals(k, b.getJSONObject("counts").getInt(k), counts[k]) }
        assertEquals(1, counts["Documents"]); assertEquals(2, counts["Expenses"]); assertEquals(1, counts["Passwords"]); assertEquals(1, counts["Group expenses"])
        val plain = JSONObject(String(BackupCrypto.decrypt(blob, b.getString("password").toCharArray())))
        // every key Android's restore insists on is present, with the right kind of value
        val e = plain.getJSONArray("expenses").getJSONObject(0); e.getLong("id"); e.getString("title"); e.getLong("amountMinor"); e.getString("currency"); e.getString("category"); e.getString("paidBy"); e.getString("participants"); e.getLong("dateMillis"); e.getBoolean("business")
        val ev = plain.getJSONArray("events").getJSONObject(0); ev.getLong("id"); ev.getString("title"); ev.getLong("timeMillis"); ev.getString("notes"); assertEquals(4L, ev.getLong("clientId")); ev.getDouble("lat")
        val d = plain.getJSONArray("documents").getJSONObject(0); d.getString("type"); d.getString("number"); d.getString("holder"); d.getString("notes"); assertEquals(21000L, d.getLong("expiryDay"))
        val g = plain.getJSONArray("groups").getJSONObject(0); g.getString("key"); g.getInt("max"); g.getLong("nextSeq"); g.getBoolean("sharePhone")
        val gm = plain.getJSONArray("gmembers").getJSONObject(1); gm.getString("g"); gm.getString("u"); gm.getLong("j"); assertTrue(gm.isNull("p")); assertTrue(gm.isNull("rb"))
        plain.getJSONArray("gexpenses").getJSONObject(0).getString("s")
        assertEquals(7, plain.getInt("version"))
        val pins = j.getJSONArray("pins")
        for (i in 0 until pins.length()) { val p = pins.getJSONObject(i); val salt = Base64.getDecoder().decode(p.getString("saltBase64"))
            assertEquals(p.getString("hashBase64"), Base64.getEncoder().encodeToString(com.travelmate.app.security.PinLogic.hash(p.getString("pin"), salt))) }
    }

    private val j = JSONObject(File("../docs/ios/swift-vectors.json").readText())
    private val meta = GroupMeta(j.getString("groupId"), j.getString("name"), j.getString("leaderId"), GroupMeta.SMALL)

    private fun canonical(s: GroupState): JSONObject =
        JSONObject(String(GroupPacket.encode(meta, meta.leaderId, GroupState(s.members.toSortedMap(), s.expenses.toSortedMap(), s.notices.toSortedMap()), 0L), Charsets.UTF_8))

    @Test fun androidOpensTheFileTheIPhoneMade() {
        val c = j.getJSONObject("crypto")
        val blob = Base64.getDecoder().decode(c.getString("blobBase64"))
        assertEquals(meta.groupId, GroupCrypto.peekGroup(blob))
        assertEquals(c.getString("plaintext"), String(GroupCrypto.decrypt(blob, GroupIds.keyBytes(j.getString("keyBase64Url"))!!), Charsets.UTF_8))
    }

    @Test fun androidReadsTheIPhonesInvitation() {
        val i = GroupInvite.decode("Join!\n" + j.getJSONObject("invite").getString("text") + "\n")!!
        assertEquals(meta.groupId, i.groupId); assertEquals(meta.name, i.name); assertEquals(meta.leaderId, i.leaderId)
        assertEquals(j.getJSONObject("invite").getString("leaderName"), i.leaderName); assertEquals(j.getString("keyBase64Url"), i.key)
    }

    @Test fun androidMergesAndSettlesExactlyLikeTheIPhone() {
        val merges = j.getJSONArray("merge")
        assertEquals(5, merges.length())
        for (i in 0 until merges.length()) {
            val v = merges.getJSONObject(i)
            val r = GroupMerge.merge(GroupPacket.decode(v.getString("local").toByteArray()).state, GroupPacket.decode(v.getString("incoming").toByteArray()).state, meta)
            assertEquals(v.getString("name"), null, jsonDiff(JSONObject(v.getString("expected")), canonical(r.state)))
            assertEquals(v.getString("name"), v.getInt("rejected"), r.rejected)
            val want = v.getJSONArray("transfers"); val got = GroupSplit.settle(r.state)
            assertEquals(v.getString("name"), want.length(), got.size)
            for (k in got.indices) { val w = want.getJSONObject(k)
                assertEquals(w.getString("fromKey"), got[k].fromKey); assertEquals(w.getString("toKey"), got[k].toKey); assertEquals(w.getLong("amountMinor"), got[k].amountMinor)
                assertEquals(w.getString("currency"), got[k].currency); assertEquals(w.getString("fromLabel"), got[k].fromLabel); assertEquals(w.getString("toLabel"), got[k].toLabel) }
        }
        // the cases really did something
        assertTrue(merges.getJSONObject(0).getJSONArray("transfers").length() > 0 || merges.getJSONObject(4).getJSONArray("transfers").length() > 0)
    }
}

/** Compares two JSON values by meaning (numbers by value, not by how many digits were written) and says where they first differ, or returns null. */
fun jsonDiff(a: Any?, b: Any?, path: String = "$"): String? = when {
    a is JSONObject && b is JSONObject -> {
        val keys = a.keySet() + b.keySet()
        keys.firstNotNullOfOrNull { k -> if (!a.has(k) || !b.has(k)) "$path.$k missing on one side" else jsonDiff(a.get(k), b.get(k), "$path.$k") }
    }
    a is org.json.JSONArray && b is org.json.JSONArray ->
        if (a.length() != b.length()) "$path length ${a.length()} vs ${b.length()}" else (0 until a.length()).firstNotNullOfOrNull { jsonDiff(a.get(it), b.get(it), "$path[$it]") }
    a == JSONObject.NULL && b == JSONObject.NULL -> null
    a is Number && b is Number -> if (a.toDouble() == b.toDouble()) null else "$path: $a vs $b"
    a == b -> null
    else -> "$path: '$a' vs '$b'"
}
