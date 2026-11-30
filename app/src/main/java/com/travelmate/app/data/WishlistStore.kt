package com.travelmate.app.data

import android.content.Context
import org.json.JSONArray

/** Where the wishlist text is kept. Phone storage in the app, memory in tests. */
interface WishlistStorage {
    fun read(): String?
    fun write(text: String)
}

class MemoryWishlistStorage(var text: String? = null) : WishlistStorage {
    override fun read() = text
    override fun write(text: String) { this.text = text }
}

private class PrefsWishlistStorage(ctx: Context) : WishlistStorage {
    private val prefs = ctx.applicationContext.getSharedPreferences("destination_wishlist", Context.MODE_PRIVATE)
    override fun read() = prefs.getString("ids", null)
    override fun write(text: String) { prefs.edit().putString("ids", text).apply() }
}

/** Remembers the last Places filter (not the typed search) on this phone, so it is still set the next time the page opens. */
class PlaceFilterStore(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("destination_filter", Context.MODE_PRIVATE)
    fun load(): com.travelmate.app.logic.Destinations.PlaceFilter = com.travelmate.app.logic.Destinations.PlaceFilter.fromJson(prefs.getString("filter", null))
    fun save(f: com.travelmate.app.logic.Destinations.PlaceFilter) { prefs.edit().putString("filter", f.toJson()).apply() }
}

/**
 * The places a person has hearted, in the order they were added. Private to this phone.
 * [knownIds] (when given) drops ids that no longer exist when the list is loaded.
 */
class WishlistStore(private val storage: WishlistStorage, private val knownIds: Set<String>? = null) {
    private val ids = LinkedHashSet<String>()

    init {
        val arr = runCatching { JSONArray(storage.read() ?: "[]") }.getOrNull() ?: JSONArray()
        for (i in 0 until arr.length()) {
            val id = arr.optString(i).trim()
            if (id.isNotEmpty() && (knownIds == null || id in knownIds)) ids += id
        }
    }

    fun list(): List<String> = ids.toList()
    fun contains(id: String) = id in ids
    val size get() = ids.size

    /** Returns true when the id was added now, false when it was already there or blank. */
    fun add(id: String): Boolean {
        val k = id.trim()
        if (k.isEmpty() || (knownIds != null && k !in knownIds) || !ids.add(k)) return false
        save(); return true
    }

    fun remove(id: String): Boolean { if (!ids.remove(id.trim())) return false; save(); return true }

    /** Adds when missing, removes when present. Returns true when the place is hearted afterwards. */
    fun toggle(id: String): Boolean = if (contains(id.trim())) { remove(id); false } else add(id)

    private fun save() = storage.write(JSONArray(ids.toList()).toString())

    companion object {
        @Volatile private var instance: WishlistStore? = null
        /** One shared store for the app, so every screen sees the same hearts. */
        fun get(ctx: Context, knownIds: Set<String>? = null): WishlistStore =
            instance ?: synchronized(this) { instance ?: WishlistStore(PrefsWishlistStorage(ctx), knownIds).also { instance = it } }
    }
}
