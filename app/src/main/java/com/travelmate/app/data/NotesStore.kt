package com.travelmate.app.data

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

enum class NoteKind { SPEAK, TALK, CAMERA, MANUAL }

/** One saved note. Notes are only ever created when you press a save button, and stay until you delete them. */
data class Note(val id: Long, val title: String, val body: String, val kind: NoteKind, val createdAt: Long)

/** The pure rules for the notes list (newest first), kept apart from the file so they can be tested without a phone. */
object NotesLogic {
    const val MAX_TITLE = 120
    const val MAX_BODY = 20_000

    fun newestFirst(list: List<Note>): List<Note> = list.sortedWith(compareByDescending<Note> { it.createdAt }.thenByDescending { it.id })

    /** Adds a note. A blank title becomes the first line of the body, or "Note". Returns the new list and the new note. */
    fun add(list: List<Note>, title: String, body: String, kind: NoteKind, now: Long): Pair<List<Note>, Note> {
        val b = body.trim().take(MAX_BODY)
        val t = title.trim().ifEmpty { b.lineSequence().firstOrNull().orEmpty().trim() }.ifEmpty { "Note" }.take(MAX_TITLE)
        val id = (list.maxOfOrNull { it.id } ?: 0L) + 1
        val n = Note(id, t, b, kind, now)
        return newestFirst(list + n) to n
    }

    fun delete(list: List<Note>, id: Long): List<Note> = list.filter { it.id != id }

    fun get(list: List<Note>, id: Long): Note? = list.firstOrNull { it.id == id }

    /** Notes whose title or text contains every word typed (not case sensitive). */
    fun search(list: List<Note>, query: String): List<Note> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return list
        return list.filter { n -> val hay = (n.title + "\n" + n.body).lowercase(); words.all { it in hay } }
    }

    /** The text to share: title, date line, then the body. */
    fun asText(n: Note, dateText: String): String = "${n.title}\n$dateText\n\n${n.body}".trim()

    fun toJson(list: List<Note>): JSONArray = JSONArray().also { a ->
        list.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("kind", it.kind.name).put("at", it.createdAt)) }
    }

    /** Reads a saved list; unknown kinds become MANUAL and damaged items are skipped, so one bad note never hides the rest. */
    fun fromJson(a: JSONArray?): List<Note> {
        if (a == null) return emptyList()
        val out = ArrayList<Note>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val id = o.optLong("id", -1L).takeIf { it >= 0 } ?: continue
            val kind = runCatching { NoteKind.valueOf(o.optString("kind")) }.getOrDefault(NoteKind.MANUAL)
            out += Note(id, o.optString("title"), o.optString("body"), kind, o.optLong("at"))
        }
        return newestFirst(out)
    }
}

/** Notes kept in one private file inside the app (nothing leaves the phone unless you share a note or make a backup). */
class NotesStore(private val file: File, private val writer: (File, String) -> Unit = { f, t -> f.writeText(t) }, private val key: (() -> ByteArray)? = null) {
    /** On the phone the file is kept encrypted ([TextVault]); an older plain file is read once and sealed on the next save. */
    constructor(ctx: Context) : this(File(ctx.applicationContext.filesDir, "notes.json"), { f, t -> f.writeText(t) }, { DbKey.get(ctx.applicationContext, TextVault.KEY_ENTRY) })

    private val lock = Any()

    fun list(): List<Note> = synchronized(lock) { read() }

    fun get(id: Long): Note? = NotesLogic.get(list(), id)

    fun add(title: String, body: String, kind: NoteKind, now: Long = System.currentTimeMillis()): Note = synchronized(lock) {
        val (list, n) = NotesLogic.add(read(), title, body, kind, now)
        write(list); n
    }

    fun delete(id: Long): Boolean = synchronized(lock) { write(NotesLogic.delete(read(), id)) }

    fun search(query: String): List<Note> = NotesLogic.search(list(), query)

    /** For backups: all notes as JSON, and putting them back (replaces the current notes). */
    fun toJson(): JSONArray = NotesLogic.toJson(list())
    fun replaceFromJson(a: JSONArray): Boolean = synchronized(lock) { write(NotesLogic.fromJson(a)) }

    private fun read(): List<Note> {
        if (!file.exists()) return emptyList()
        val r = runCatching { TextVault.read(file, key) }.getOrNull() ?: return emptyList()
        val list = runCatching { NotesLogic.fromJson(JSONArray(r.text ?: return emptyList())) }.getOrDefault(emptyList())
        if (r.wasPlain && list.isNotEmpty()) write(list)          // an older plain file is sealed now
        return list
    }

    /** False when the last save did not work (phone full). The notes already saved are then still intact. */
    @Volatile var lastWriteOk = true
        private set

    // write to a temporary file first, so a crash or a full phone half-way never destroys the notes already saved
    private fun write(list: List<Note>): Boolean = SafeFile.writeTextAtomic(file, NotesLogic.toJson(list).toString(), TextVault.writer(key, writer)).also { lastWriteOk = it }
}
