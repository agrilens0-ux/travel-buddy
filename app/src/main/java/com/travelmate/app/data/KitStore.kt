package com.travelmate.app.data

import android.content.Context
import com.travelmate.app.logic.EmergencyKit
import com.travelmate.app.logic.KitField
import org.json.JSONArray
import org.json.JSONObject

/**
 * Settings of the Emergency kit, in the settings file `tm_ekit` (erased by Erase all data, never in a backup, see WipeList).
 * The decoy gets an empty in-memory store, so decoy mode never reads or writes the real card, and the lock-screen card is never shown for it.
 * [card] is the ONLY copy of personal text that the lock-screen screen can read: just the fields the traveller ticked, nothing else.
 */
class KitStore(private val kv: KeyValue) {
    constructor(ctx: Context, decoy: Boolean = false) : this(if (decoy) MemoryKeyValue() else PrefsKeyValue(ctx, PREFS))

    /** Lock-screen card on or off. Off by default. */
    var cardOn: Boolean
        get() = kv.get(K_ON) == "1"
        set(v) { kv.put(K_ON, if (v) "1" else null) }

    var visible: Set<KitField>
        get() = EmergencyKit.decodeFields(kv.get(K_FIELDS))
        set(v) { kv.put(K_FIELDS, EmergencyKit.encodeFields(v)) }

    /** Free text: the language the traveller speaks (not in the medical card). */
    var language: String
        get() = kv.get(K_LANG).orEmpty()
        set(v) { kv.put(K_LANG, v.trim().ifEmpty { null }) }

    /** Remember the last good position while the traveller has location open. Off by default. */
    var rememberFix: Boolean
        get() = kv.get(K_REMEMBER) == "1"
        set(v) { kv.put(K_REMEMBER, if (v) "1" else null); if (!v) kv.put(K_FIX, null) }

    /** The last good position (only ever one) or null. */
    fun lastFix(): EmergencyKit.Place? = runCatching {
        val o = JSONObject(kv.get(K_FIX) ?: return null)
        EmergencyKit.Place(o.getDouble("lat"), o.getDouble("lon"), if (o.has("acc")) o.getDouble("acc").toFloat() else null, o.getLong("t"))
    }.getOrNull()

    /** Saves [p] only when the feature is on and [p] is newer than what is saved. Returns true when it saved. */
    fun saveFix(p: EmergencyKit.Place): Boolean {
        if (!rememberFix) return false
        val old = lastFix()
        if (old != null && old.timeMillis >= p.timeMillis) return false
        kv.put(K_FIX, JSONObject().put("lat", p.lat).put("lon", p.lon).put("t", p.timeMillis).also { o -> p.accuracyM?.let { o.put("acc", it.toDouble()) } }.toString())
        return true
    }

    /** What the lock-screen screen shows, as saved by [saveCard]. */
    fun card(): List<Pair<String, String>> = runCatching {
        val a = JSONArray(kv.get(K_CARD) ?: return emptyList())
        (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } }
    }.getOrDefault(emptyList())

    fun saveCard(lines: List<Pair<String, String>>) {
        kv.put(K_CARD, if (lines.isEmpty()) null else JSONArray().also { a -> lines.forEach { a.put(JSONArray().put(it.first).put(it.second)) } }.toString())
    }

    /** Switching the card off removes the copy at once. */
    fun clearCard() = saveCard(emptyList())

    companion object {
        const val PREFS = "tm_ekit"
        private const val K_ON = "card_on"; private const val K_FIELDS = "fields"; private const val K_LANG = "language"
        private const val K_REMEMBER = "remember_fix"; private const val K_FIX = "fix"; private const val K_CARD = "card"
    }
}
