package com.travelmate.app.money

import android.content.Context
import com.travelmate.app.logic.Ledgers

/** The expense headings you created (even while still empty) and the one you used last. Kept in the settings that travel inside the backup. */
class LedgerStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tm_ledgers", Context.MODE_PRIVATE)

    var created: List<String>
        get() = decode(prefs.getString("names", ""))
        set(v) { prefs.edit().putString("names", encode(v)).apply() }

    var last: String
        get() = Ledgers.clean(prefs.getString("last", "") ?: "") ?: Ledgers.DEFAULT
        set(v) { prefs.edit().putString("last", Ledgers.clean(v) ?: Ledgers.DEFAULT).apply() }

    /** Adds a heading (ignoring case duplicates) and returns its stored spelling, or null if the text was blank. */
    fun create(name: String, known: List<String>): String? {
        val n = Ledgers.canonical(name, known + created) ?: return null
        if (created.none { it.equals(n, true) }) created = created + n
        return n
    }

    /** Keeps the created list and the "last used" heading in step after a rename. The expenses themselves are moved by the caller. */
    fun renamed(from: String, to: String) {
        created = Ledgers.renameInList(created, from, to)
        if (last.equals(from, true)) last = to
    }

    /** Keeps the created list and the "last used" heading in step after a delete (the expenses moved to Personal). */
    fun removed(name: String) {
        created = Ledgers.removeFromList(created, name)
        if (last.equals(name, true)) last = Ledgers.DEFAULT
    }

    companion object {
        fun encode(list: List<String>): String = list.mapNotNull { Ledgers.clean(it) }.distinctBy { it.lowercase() }.joinToString("\n")
        fun decode(raw: String?): List<String> = raw.orEmpty().split('\n').mapNotNull { Ledgers.clean(it) }.distinctBy { it.lowercase() }.take(30)
    }
}
