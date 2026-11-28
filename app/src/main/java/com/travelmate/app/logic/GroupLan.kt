package com.travelmate.app.logic

import java.security.MessageDigest

/**
 * "Sync on Wi-Fi": phones of one group on the same Wi-Fi (or one phone's hotspot) find each other and swap the group's encrypted update file
 * directly, with no internet and no server. Android and iPhone speak exactly this protocol, written in docs/LAN_SYNC.md.
 *
 * Finding each other: every phone announces a service of type [SERVICE_TYPE] (Bonjour / mDNS) with a small TXT record: the version, the short
 * tags of its groups, and its own unique ID. No group name or key is announced.
 * Talking: one TCP connection. The phone with the smaller ID connects and sends one frame holding its encrypted update file. The other phone
 * answers with one frame holding its own file, but only if the first frame opens with a key it has (a stranger gets nothing back, not even a refusal).
 * A frame is the four letters "TML1", the length as four bytes (big-endian) and then the file.
 */
object GroupLan {
    const val SERVICE_TYPE = "_travelmate._tcp"
    const val VERSION = "1"
    const val SESSION_MS = 5 * 60_000L              // stop by itself after five minutes, to save battery
    const val AGAIN_AFTER_MS = 60_000L              // do not sync with the same friend again for a minute
    const val CONNECT_MS = 10_000
    const val READ_MS = 15_000
    const val MAX_TAGS = 20
    private val MAGIC = byteArrayOf('T'.code.toByte(), 'M'.code.toByte(), 'L'.code.toByte(), '1'.code.toByte())
    const val HEADER = 8
    val MAX_FRAME get() = GroupCrypto.MAX_FILE_BYTES

    /** The same short tag as Sync nearby: the first four bytes of the group ID's SHA-256, as hex. */
    fun tag(groupId: String): String = MessageDigest.getInstance("SHA-256").digest(groupId.toByteArray()).take(4).joinToString("") { "%02x".format(it) }

    // ---------------- frames ----------------

    /** Wraps a payload in a frame. A payload must not be empty or bigger than [MAX_FRAME]. */
    fun frame(payload: ByteArray): ByteArray {
        require(payload.isNotEmpty() && payload.size <= MAX_FRAME) { "bad payload size" }
        val n = payload.size
        return MAGIC + byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte()) + payload
    }

    sealed class Parsed {
        /** Not enough bytes yet; [missing] more are needed for the frame, or null when even the header is incomplete. */
        data class NeedMore(val missing: Int?) : Parsed()
        data class Frame(val payload: ByteArray, val consumed: Int) : Parsed()
        data class Bad(val reason: String) : Parsed()
    }

    /** Looks at the start of what has been received so far. A wrong beginning or a size that is zero or too big is bad at once, before waiting for more. */
    fun parse(buf: ByteArray, length: Int = buf.size): Parsed {
        for (i in 0 until minOf(length, 4)) if (buf[i] != MAGIC[i]) return Parsed.Bad("not a Travel Buddy Wi-Fi message")
        if (length < HEADER) return Parsed.NeedMore(null)
        val n = ((buf[4].toInt() and 0xFF) shl 24) or ((buf[5].toInt() and 0xFF) shl 16) or ((buf[6].toInt() and 0xFF) shl 8) or (buf[7].toInt() and 0xFF)
        if (n <= 0 || n > MAX_FRAME) return Parsed.Bad("bad size")
        if (length < HEADER + n) return Parsed.NeedMore(HEADER + n - length)
        return Parsed.Frame(buf.copyOfRange(HEADER, HEADER + n), HEADER + n)
    }

    // ---------------- announcements ----------------

    data class Peer(val tags: List<String>, val userId: String)

    /** What a phone announces for the groups it is syncing now. */
    fun txt(groupIds: List<String>, userId: String): Map<String, String> = linkedMapOf("v" to VERSION, "t" to groupIds.map { tag(it) }.distinct().take(MAX_TAGS).joinToString(","), "u" to userId)

    /** Reads what another phone announced. Anything wrong with it (another version, bad ID, bad tags) means it is ignored. */
    fun parseTxt(map: Map<String, String>): Peer? {
        if (map["v"] != VERSION) return null
        val u = map["u"] ?: return null; if (!GroupIds.validUser(u)) return null
        val tags = (map["t"] ?: return null).split(',')
        if (tags.isEmpty() || tags.size > MAX_TAGS || tags.any { !Regex("[0-9a-f]{8}").matches(it) }) return null
        return Peer(tags, u)
    }

    /** Which of my groups the other phone is also in (by tag), in the order given. */
    fun shared(myGroupIds: List<String>, peer: Peer): List<String> = myGroupIds.filter { tag(it) in peer.tags }

    /** Of any two phones exactly one connects (the one with the smaller ID), so they never both try at once. */
    fun shouldInitiate(myUserId: String, otherUserId: String) = myUserId < otherUserId

    /** Plain words for the problems people meet. */
    fun explain(reason: String): String = when (reason) {
        "no-wifi" -> "This phone is not on Wi-Fi. Join the same Wi-Fi as your friends, or ask one of them to switch on a hotspot and join it."
        "isolated" -> "No friends were found. Some hotel and airport Wi-Fi stops phones from seeing each other. Ask one friend to share a hotspot and join it."
        "permission" -> "Allow Travel Buddy to find devices on the local network, then try again."
        else -> "Sync on Wi-Fi could not start. Check that Wi-Fi is on, then try again."
    }
}
