package com.travelmate.app.data

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Which tab a conversation belongs to. Speak, Talk and Chat each keep their own. */
enum class ConvKind { SPEAK, TALK, CHAT }

/**
 * One line of a conversation. [spoken] is what was said in its own language, [translated] is the other language.
 * For lines from other people [mine] is false; for lines you said it is true.
 */
data class ConvLine(val mine: Boolean, val spoken: String, val translated: String, val timeMillis: Long)

/** A finished conversation, kept so you can look at it later. [lang] is the other person's language code. */
data class PastConversation(val id: Long, val kind: ConvKind, val lang: String, val startedAt: Long, val endedAt: Long, val lines: List<ConvLine>)

/** The pure rules for the list of finished conversations. */
object ConvLogic {
    fun newestFirst(list: List<PastConversation>) = list.sortedByDescending { it.endedAt }

    fun add(list: List<PastConversation>, kind: ConvKind, lang: String, lines: List<ConvLine>, now: Long): Pair<List<PastConversation>, PastConversation?> {
        if (lines.isEmpty()) return list to null
        val id = (list.maxOfOrNull { it.id } ?: 0L) + 1
        val c = PastConversation(id, kind, lang, lines.minOf { it.timeMillis }, now, lines.sortedBy { it.timeMillis })
        return newestFirst(list + c) to c
    }

    fun of(list: List<PastConversation>, kind: ConvKind) = list.filter { it.kind == kind }

    /** Drops finished conversations that ended before [before] (the "delete saved text after N days" rule). */
    fun purge(list: List<PastConversation>, before: Long) = list.filter { it.endedAt >= before }

    fun toJson(list: List<PastConversation>): JSONArray = JSONArray().also { a ->
        list.forEach { c ->
            a.put(JSONObject().put("id", c.id).put("kind", c.kind.name).put("lang", c.lang).put("start", c.startedAt).put("end", c.endedAt)
                .put("lines", JSONArray().also { la -> c.lines.forEach { l ->
                    la.put(JSONObject().put("m", l.mine).put("s", l.spoken).put("t", l.translated).put("at", l.timeMillis)) } }))
        }
    }

    fun fromJson(a: JSONArray?): List<PastConversation> {
        if (a == null) return emptyList()
        val out = ArrayList<PastConversation>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val kind = runCatching { ConvKind.valueOf(o.optString("kind")) }.getOrNull() ?: continue
            val la = o.optJSONArray("lines") ?: continue
            val lines = (0 until la.length()).mapNotNull { j -> la.optJSONObject(j)?.let { ConvLine(it.optBoolean("m"), it.optString("s"), it.optString("t"), it.optLong("at")) } }
            out += PastConversation(o.optLong("id"), kind, o.optString("lang"), o.optLong("start"), o.optLong("end"), lines)
        }
        return newestFirst(out)
    }
}

/**
 * Finished Speak and Talk conversations, in one private file inside the app. Like the live conversation text, they follow the
 * "delete saved text after N days" choice and "Clear all". Audio is never stored.
 */
class ConversationStore(private val file: File, private val writer: (File, String) -> Unit = { f, t -> f.writeText(t) }, private val key: (() -> ByteArray)? = null) {
    /** On the phone the file is kept encrypted ([TextVault]); an older plain file is read once and sealed on the next save. */
    constructor(ctx: Context) : this(File(ctx.applicationContext.filesDir, "conversations.json"), { f, t -> f.writeText(t) }, { DbKey.get(ctx.applicationContext, TextVault.KEY_ENTRY) })

    private val lock = Any()

    fun list(kind: ConvKind): List<PastConversation> = ConvLogic.of(synchronized(lock) { read() }, kind)

    fun add(kind: ConvKind, lang: String, lines: List<ConvLine>, now: Long = System.currentTimeMillis()): PastConversation? = synchronized(lock) {
        val (list, c) = ConvLogic.add(read(), kind, lang, lines, now)
        if (c != null) write(list)
        c
    }

    fun delete(id: Long): Boolean = synchronized(lock) { write(read().filter { it.id != id }) }

    fun clear(kind: ConvKind): Boolean = synchronized(lock) { write(read().filter { it.kind != kind }) }

    fun purgeOlderThan(before: Long): Boolean = synchronized(lock) { val l = read(); val kept = ConvLogic.purge(l, before); if (kept.size != l.size) write(kept) else true }

    private fun read(): List<PastConversation> {
        if (!file.exists()) return emptyList()
        val r = runCatching { TextVault.read(file, key) }.getOrNull() ?: return emptyList()
        val list = runCatching { ConvLogic.fromJson(JSONArray(r.text ?: return emptyList())) }.getOrDefault(emptyList())
        if (r.wasPlain && list.isNotEmpty()) write(list)          // an older plain file is sealed now
        return list
    }

    /** False when the last save did not work (phone full). The conversations already saved are then still intact. */
    @Volatile var lastWriteOk = true
        private set

    private fun write(list: List<PastConversation>): Boolean = SafeFile.writeTextAtomic(file, ConvLogic.toJson(list).toString(), TextVault.writer(key, writer)).also { lastWriteOk = it }
}
