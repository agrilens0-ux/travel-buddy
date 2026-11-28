package com.travelmate.app.logic

import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class GroupException(message: String) : Exception(message)

/**
 * The update file one phone sends to the others. It is encrypted with the group's secret key (AES-256-GCM), so a person who finds the file but
 * was never invited sees nothing, and any change to the file is detected. The group ID is the only thing in the clear, so a phone knows which key to try.
 */
object GroupCrypto {
    private const val MAGIC = "TMG1"
    private const val ID_LEN = 14                       // "G-" and 12 characters
    private const val IV_LEN = 12
    const val MAX_FILE_BYTES = 8 * 1024 * 1024

    fun encrypt(plain: ByteArray, groupId: String, key: ByteArray): ByteArray {
        require(groupId.length == ID_LEN && key.size == 32)
        val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        c.updateAAD((MAGIC + groupId).toByteArray())
        return (MAGIC + groupId).toByteArray() + iv + c.doFinal(plain)
    }

    /** The group a file belongs to, read without any key, or null if it is not one of ours. */
    fun peekGroup(blob: ByteArray): String? {
        if (blob.size < MAGIC.length + ID_LEN + IV_LEN + 16 || blob.size > MAX_FILE_BYTES) return null
        if (String(blob, 0, MAGIC.length) != MAGIC) return null
        return String(blob, MAGIC.length, ID_LEN).takeIf { GroupIds.validGroup(it) }
    }

    fun decrypt(blob: ByteArray, key: ByteArray): ByteArray {
        val gid = peekGroup(blob) ?: throw GroupException("This is not a Travel Buddy group file.")
        val head = MAGIC.length + ID_LEN
        try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, blob.copyOfRange(head, head + IV_LEN)))
            c.updateAAD((MAGIC + gid).toByteArray())
            return c.doFinal(blob, head + IV_LEN, blob.size - head - IV_LEN)
        } catch (e: Exception) { throw GroupException("This file could not be opened. It may be damaged, or from a different group code.") }
    }
}

object GroupPacket {
    const val VERSION = 1

    fun encode(meta: GroupMeta, senderId: String, state: GroupState, now: Long): ByteArray {
        val j = JSONObject().put("v", VERSION).put("g", meta.groupId).put("from", senderId).put("at", now)
        j.put("members", JSONArray().also { a -> state.members.values.forEach { m ->
            a.put(JSONObject().put("u", m.userId).put("n", m.name).put("f", m.family).put("p", m.phone ?: JSONObject.NULL).put("j", m.joinedAt).put("t", m.updatedAt)
                .put("r", m.removed).put("rb", m.removedBy ?: JSONObject.NULL)) } })
        j.put("expenses", JSONArray().also { a -> state.expenses.values.forEach { e ->
            a.put(JSONObject().put("i", e.id).put("o", e.ownerId).put("ti", e.title).put("a", e.amountMinor).put("c", e.currency).put("ca", e.category)
                .put("p", e.payerId).put("s", JSONArray(e.sharedWith)).put("d", e.dateMillis).put("t", e.updatedAt).put("x", e.deleted)) } })
        j.put("notices", JSONArray().also { a -> state.notices.values.forEach { n ->
            a.put(JSONObject().put("i", n.id).put("k", n.kind).put("tx", n.text).put("la", n.lat ?: JSONObject.NULL).put("lo", n.lon ?: JSONObject.NULL)
                .put("au", n.authorId).put("at", n.atMillis).put("t", n.updatedAt).put("x", n.deleted)) } })
        return j.toString().toByteArray(Charsets.UTF_8)
    }

    data class Decoded(val groupId: String, val senderId: String, val sentAt: Long, val state: GroupState, val skipped: Int)

    /** Reads a packet. Entries that do not parse are skipped and counted; the rest are checked again by [GroupMerge]. */
    fun decode(plain: ByteArray): Decoded {
        val j = try { JSONObject(String(plain, Charsets.UTF_8)) } catch (e: Exception) { throw GroupException("The file is damaged.") }
        if (j.optInt("v", 0) != VERSION) throw GroupException("This file is from a newer version of the app.")
        val gid = j.optString("g"); val from = j.optString("from")
        if (!GroupIds.validGroup(gid) || !GroupIds.validUser(from)) throw GroupException("The file is damaged.")
        var skipped = 0
        fun <T> JSONArray?.items(cap: Int, f: (JSONObject) -> T): List<T> {
            if (this == null) return emptyList()
            val out = ArrayList<T>()
            for (i in 0 until minOf(length(), cap)) { val o = optJSONObject(i); if (o == null) { skipped++; continue }; try { out += f(o) } catch (e: Exception) { skipped++ } }
            if (length() > cap) skipped += length() - cap
            return out
        }
        val members = j.optJSONArray("members").items(GroupMeta.LARGE * 2) { o ->
            GMember(o.getString("u"), o.getString("n"), o.optString("f"), if (o.isNull("p")) null else o.getString("p"), o.getLong("j"), o.getLong("t"), o.optBoolean("r"), if (o.isNull("rb")) null else o.getString("rb"))
        }
        val expenses = j.optJSONArray("expenses").items(GroupSanitize.MAX_EXPENSES) { o ->
            val s = o.getJSONArray("s")
            GExpense(o.getString("i"), o.getString("o"), o.getString("ti"), o.getLong("a"), o.getString("c"), o.optString("ca"), o.getString("p"),
                (0 until minOf(s.length(), GroupMeta.LARGE * 2)).map { s.getString(it) }, o.getLong("d"), o.getLong("t"), o.optBoolean("x"))
        }
        val notices = j.optJSONArray("notices").items(GroupSanitize.MAX_NOTICES) { o ->
            GNotice(o.getString("i"), o.getString("k"), o.optString("tx"), if (o.isNull("la")) null else o.getDouble("la"), if (o.isNull("lo")) null else o.getDouble("lo"),
                o.getString("au"), o.getLong("at"), o.getLong("t"), o.optBoolean("x"))
        }
        return Decoded(gid, from, j.optLong("at"), GroupState(members.associateBy { it.userId }, expenses.associateBy { it.id }, notices.associateBy { it.id }), skipped)
    }
}
