package com.travelmate.app.nearby

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** The user's own star rating (1 to 5) and short note for one place. Private: kept only on this phone. */
data class PlaceNote(val placeId: Long, val name: String, val stars: Int, val note: String, val at: Long)

/** The pure rules for the private notes, so they can be tested without a phone. */
object PlaceNotes {
    const val MAX_NOTE = 300

    /** Adds, replaces or (for no stars and no text) removes the note for [placeId]. Stars are limited to 0..5; 0 means no rating. */
    fun put(all: Map<Long, PlaceNote>, placeId: Long, name: String, stars: Int, note: String, now: Long): Map<Long, PlaceNote> {
        val text = note.trim().replace(Regex("\\s+"), " ").take(MAX_NOTE)
        val s = stars.coerceIn(0, 5)
        val out = LinkedHashMap(all)
        if (s == 0 && text.isEmpty()) out.remove(placeId) else out[placeId] = PlaceNote(placeId, name.trim().take(80), s, text, now)
        return out
    }

    fun encode(all: Map<Long, PlaceNote>): String = JSONArray().also { a ->
        all.values.forEach { a.put(JSONObject().put("id", it.placeId).put("n", it.name).put("s", it.stars).put("t", it.note).put("at", it.at)) }
    }.toString()

    /** Reads the saved text. Anything damaged is skipped, never a crash. */
    fun decode(raw: String?): Map<Long, PlaceNote> {
        val out = LinkedHashMap<Long, PlaceNote>()
        val a = try { JSONArray(raw ?: return out) } catch (e: Exception) { return out }
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            if (!o.has("id")) continue
            val s = o.optInt("s", 0).coerceIn(0, 5); val t = o.optString("t")
            if (s == 0 && t.isBlank()) continue
            out[o.getLong("id")] = PlaceNote(o.getLong("id"), o.optString("n"), s, t.take(MAX_NOTE), o.optLong("at"))
        }
        return out
    }

    /** "★★★☆☆" style text for a rating. */
    fun stars(n: Int): String = "★".repeat(n.coerceIn(0, 5)) + "☆".repeat(5 - n.coerceIn(0, 5))
}

/** Saves the notes in the app's private storage (not shared with other apps, not sent anywhere). */
class PlaceNotesStore(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("tm_place_notes", Context.MODE_PRIVATE)
    fun load(): Map<Long, PlaceNote> = PlaceNotes.decode(p.getString("notes", ""))
    /** Returns the new full set after saving. */
    fun save(placeId: Long, name: String, stars: Int, note: String): Map<Long, PlaceNote> {
        val next = PlaceNotes.put(load(), placeId, name, stars, note, System.currentTimeMillis())
        p.edit().putString("notes", PlaceNotes.encode(next)).apply(); return next
    }
}
