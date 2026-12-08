package com.travelmate.app.money

import android.content.Context
import com.travelmate.app.logic.Budgets
import com.travelmate.app.logic.Ledgers

/** The expense headings you created (even while still empty) and the one you used last. Kept in the settings that travel inside the backup. */
class LedgerStore(context: Context, decoy: Boolean = false) {
    /** The decoy keeps its own headings and budgets, so it never shows or changes the real ones. */
    private val prefs = context.applicationContext.getSharedPreferences(if (decoy) "tm_ledgers_decoy" else "tm_ledgers", Context.MODE_PRIVATE)

    var created: List<String>
        get() = decode(prefs.getString("names", ""))
        set(v) { prefs.edit().putString("names", encode(v)).apply() }

    /** Budgets per heading (see [Budgets]); kept in the same settings file, so they travel in the backup and are erased with the data. */
    var budgets: Map<String, Budgets.Budget>
        get() = Budgets.decode(prefs.getString("budgets", ""))
        set(v) { prefs.edit().putString("budgets", Budgets.encode(v)).apply() }

    fun budgetFor(heading: String?): Budgets.Budget? = Budgets.get(budgets, heading)

    fun setBudget(heading: String, currency: String, amount: Double?) { budgets = Budgets.with(budgets, heading, currency, amount) }

    var last: String
        get() = Ledgers.clean(prefs.getString("last", "") ?: "") ?: Ledgers.DEFAULT
        set(v) { prefs.edit().putString("last", Ledgers.clean(v) ?: Ledgers.DEFAULT).apply() }

    /** The currency of the last expense saved, so the next one starts in it when there is no trip currency. */
    var lastCurrency: String
        get() = prefs.getString("last_currency", "") ?: ""
        set(v) { prefs.edit().putString("last_currency", v.uppercase().take(3)).apply() }

    /** Adds a heading (ignoring case duplicates) and returns its stored spelling, or null if the text was blank. */
    fun create(name: String, known: List<String>): String? {
        val n = Ledgers.canonical(name, known + created) ?: return null
        if (created.none { it.equals(n, true) }) created = created + n
        return n
    }

    /** Keeps the created list and the "last used" heading in step after a rename. The expenses themselves are moved by the caller. */
    fun renamed(from: String, to: String) {
        created = Ledgers.renameInList(created, from, to)
        budgets = Budgets.renamed(budgets, from, to)
        if (last.equals(from, true)) last = to
    }

    /** Keeps the created list and the "last used" heading in step after a delete (the expenses moved to Personal). */
    fun removed(name: String) {
        created = Ledgers.removeFromList(created, name)
        budgets = Budgets.removed(budgets, name)
        if (last.equals(name, true)) last = Ledgers.DEFAULT
    }

    companion object {
        fun encode(list: List<String>): String = list.mapNotNull { Ledgers.clean(it) }.distinctBy { it.lowercase() }.joinToString("\n")
        fun decode(raw: String?): List<String> = raw.orEmpty().split('\n').mapNotNull { Ledgers.clean(it) }.distinctBy { it.lowercase() }.take(30)
    }
}
