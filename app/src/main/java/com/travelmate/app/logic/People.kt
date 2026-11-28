package com.travelmate.app.logic

import com.travelmate.app.data.Expense

/**
 * The saved list of names used by "Paid by" and "Shared by" in Expenses, so you pick a name instead of typing it every time.
 * "Me" is always first. Names are matched ignoring case ("raj" and "Raj" are one person).
 */
object People {
    const val ME = "Me"
    const val MAX = 60
    const val MAX_LEN = 30

    /** A typed name made tidy: single spaces, no commas (commas separate people), at most [MAX_LEN] characters. Blank gives null. */
    fun clean(raw: String): String? =
        raw.replace(',', ' ').replace(Regex("""\s+"""), " ").trim().take(MAX_LEN).trim().ifEmpty { null }

    /** Everything to offer in the drop-downs: Me, the saved names, then anyone already used in an expense (and any [extra], like group members). */
    fun known(saved: Collection<String>, expenses: List<Expense> = emptyList(), extra: Collection<String> = emptyList()): List<String> {
        val seen = LinkedHashMap<String, String>()
        seen[ME.lowercase()] = ME
        fun put(n: String?) { clean(n ?: "")?.let { seen.putIfAbsent(it.lowercase(), it) } }
        saved.forEach(::put)
        extra.forEach(::put)
        expenses.forEach { e -> put(e.paidBy); Splitter.names(e.participants).forEach(::put) }
        return seen.values.take(MAX)
    }

    /** Adds a new name to a list (no duplicates ignoring case). Returns the list unchanged for a blank name. */
    fun add(list: List<String>, raw: String): List<String> {
        val n = clean(raw) ?: return list
        if (list.any { it.equals(n, true) }) return list
        return (list + n).take(MAX)
    }

    /** The spelling already in [list] for [raw] (so "raj" gives "Raj"), or the cleaned text itself. */
    fun canonical(raw: String, list: List<String>): String? {
        val n = clean(raw) ?: return null
        return list.firstOrNull { it.equals(n, true) } ?: n
    }

    /** Ticks or unticks [name] in a selection. Case-insensitive; keeps order. */
    fun toggle(selected: List<String>, name: String): List<String> =
        if (selected.any { it.equals(name, true) }) selected.filterNot { it.equals(name, true) } else selected + name

    fun parse(csv: String): List<String> = Splitter.names(csv).mapNotNull { clean(it) }.distinctBy { it.lowercase() }
    fun join(list: List<String>): String = list.joinToString(", ")

    /** What to store in the settings: only the saved names the user added (not "Me"). */
    fun encode(list: List<String>): String {
        val out = StringBuilder()
        for (n in list.mapNotNull { clean(it) }.filter { !it.equals(ME, true) }.distinctBy { it.lowercase() }.take(MAX)) {
            if (out.length + n.length + 1 > 3900) break
            if (out.isNotEmpty()) out.append('\n')
            out.append(n)
        }
        return out.toString()
    }

    fun decode(raw: String?): List<String> = raw.orEmpty().split('\n').mapNotNull { clean(it) }.filter { !it.equals(ME, true) }.distinctBy { it.lowercase() }.take(MAX)
}
