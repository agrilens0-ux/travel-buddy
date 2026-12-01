package com.travelmate.app.logic

import com.travelmate.app.data.Expense
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Headings ("ledgers") keep different kinds of spending apart: Personal, Business, "Goa trip with Raj" and so on. Each expense is filed under
 * one heading, kept in the expense's own `ledger` text. An empty value means the default heading, [DEFAULT]. Group expenses made with the Group
 * feature live in their own tables and are never part of these headings, so they can never be mixed into personal totals.
 */
object Ledgers {
    const val DEFAULT = "Personal"
    const val BUSINESS = "Business"
    const val MAX_LEN = 40

    /** The heading an expense is filed under (the default when none was set). */
    fun of(e: Expense): String = e.ledger.trim().ifEmpty { DEFAULT }

    /** A typed heading made tidy: single spaces, at most [MAX_LEN] characters, no line breaks. Blank gives null. */
    fun clean(raw: String): String? =
        raw.replace(Regex("""\s+"""), " ").trim().take(MAX_LEN).trim().ifEmpty { null }

    /** The text to store: the default heading is stored as empty so old and new data look the same. */
    fun stored(name: String): String = clean(name)?.takeIf { !it.equals(DEFAULT, ignoreCase = true) } ?: ""

    /** All headings in use, plus any [extra] ones (created but still empty). The default is always first. Names are matched ignoring case. */
    fun names(expenses: List<Expense>, extra: Collection<String> = emptyList()): List<String> {
        val seen = LinkedHashMap<String, String>()
        seen[DEFAULT.lowercase()] = DEFAULT
        (expenses.map { of(it) } + extra.mapNotNull { clean(it) }).forEach { seen.putIfAbsent(it.lowercase(), it) }
        return seen.values.toList()
    }

    /** Returns the existing spelling of [name] when it matches ignoring case, so "goa trip" and "Goa Trip" are one heading. */
    fun canonical(name: String, known: List<String>): String? {
        val c = clean(name) ?: return null
        return known.firstOrNull { it.equals(c, ignoreCase = true) } ?: c
    }

    /** The expenses under one heading, or all of them when [ledger] is null. */
    fun filter(expenses: List<Expense>, ledger: String?): List<Expense> =
        if (ledger == null) expenses else expenses.filter { of(it).equals(ledger, ignoreCase = true) }

    /** Personal and Business have a fixed meaning, so they cannot be renamed or deleted. */
    fun isFixed(name: String): Boolean = name.equals(DEFAULT, true) || name.equals(BUSINESS, true)

    /** Null when [from] may be renamed to [to]; otherwise a short plain sentence saying why not. */
    fun renameProblem(from: String, to: String): String? {
        val n = clean(to) ?: return "Type a name for the heading."
        return when {
            isFixed(from) -> "\"$from\" is a built-in heading and keeps its name."
            n.equals(from, false) -> "That is already its name."
            n.equals(DEFAULT, true) || n.equals(BUSINESS, true) -> "\"$n\" is a built-in heading. To move expenses there, delete this heading and choose Personal."
            else -> null
        }
    }

    /**
     * The expenses that must change when heading [from] is renamed to [to]: all of them are re-filed under the new name. If [to] is another
     * heading that already exists, the two simply become one. Returns only the expenses that change.
     */
    fun renamed(expenses: List<Expense>, from: String, to: String, known: List<String> = names(expenses)): List<Expense> {
        val target = canonical(to, known.filterNot { it.equals(from, true) }) ?: return emptyList()
        return filter(expenses, from).map { it.copy(ledger = stored(target)) }
    }

    /** What deleting heading [name] does: its expenses move to Personal (nothing is ever lost). Returns only the expenses that change. */
    fun movedToPersonal(expenses: List<Expense>, name: String): List<Expense> =
        if (isFixed(name)) emptyList() else filter(expenses, name).map { it.copy(ledger = "") }

    /** The trips whose linked heading is [from] (ignoring case), pointing at [to] instead ("" when the heading was deleted). Only changed trips are returned. */
    fun retargetTrips(trips: List<Trip>, from: String, to: String): List<Trip> =
        trips.filter { it.ledger.isNotBlank() && it.ledger.equals(from, true) && !it.ledger.equals(to, false) }.map { it.copy(ledger = to) }

    /** The list of created (still empty) headings after [from] became [to]. */
    fun renameInList(list: List<String>, from: String, to: String): List<String> {
        val n = clean(to) ?: return list
        val others = list.filterNot { it.equals(from, true) }
        // renaming onto a heading that is already listed just merges into it (its spelling stays)
        return if (others.any { it.equals(n, true) }) others else list.map { if (it.equals(from, true)) n else it }
    }

    fun removeFromList(list: List<String>, name: String): List<String> = list.filterNot { it.equals(name, true) }

    /** One line per heading: how many expenses and the total in the home currency. Settlements are not spending. */
    data class LedgerTotal(val name: String, val count: Int, val total: Double, val unconverted: Int)

    fun totals(expenses: List<Expense>, home: String, rates: Map<String, Double>, extra: Collection<String> = emptyList()): List<LedgerTotal> =
        names(expenses, extra).map { n ->
            var count = 0; var total = 0.0; var loose = 0
            for (e in filter(expenses, n)) {
                if (e.category == Insights.SETTLEMENT) continue
                count++
                val v = Insights.homeValue(e, home, rates)
                if (v == null) loose++ else total += v
            }
            LedgerTotal(n, count, total, loose)
        }
}

/** The Summary view of the Expenses screen: the same expenses cut four ways, all in the home currency at the saved rates. */
object ExpenseSummary {
    data class Result(
        val total: Double,
        val count: Int,
        val byCategory: List<Pair<String, Double>>,
        val byDay: List<Pair<LocalDate, Double>>,
        val byPayment: List<Pair<String, Double>>,
        val byLedger: List<Pair<String, Double>>,
        val business: Double,
        val personal: Double,
        /** Expenses with no known home-currency amount, summed in their own currency (never added to the total). */
        val notConverted: Map<String, Long>,
    )

    fun build(expenses: List<Expense>, home: String, rates: Map<String, Double>, zone: ZoneId = ZoneId.systemDefault()): Result {
        val cat = HashMap<String, Double>(); val day = HashMap<LocalDate, Double>(); val pay = HashMap<String, Double>(); val led = LinkedHashMap<String, Double>()
        val loose = LinkedHashMap<String, Long>()
        var total = 0.0; var count = 0; var business = 0.0
        for (e in expenses) {
            if (e.category == Insights.SETTLEMENT) continue
            count++
            val v = Insights.homeValue(e, home, rates)
            if (v == null) { loose.merge(e.currency.uppercase(), e.amountMinor, Long::plus); continue }
            total += v
            if (e.business) business += v
            cat.merge(Insights.categoryOf(e).label, v, Double::plus)
            day.merge(Instant.ofEpochMilli(e.dateMillis).atZone(zone).toLocalDate(), v, Double::plus)
            pay.merge(e.payment.ifBlank { "Not said" }, v, Double::plus)
            led.merge(Ledgers.of(e), v, Double::plus)
        }
        return Result(
            total, count,
            cat.entries.sortedByDescending { it.value }.map { it.key to it.value },
            day.entries.sortedByDescending { it.key }.map { it.key to it.value },
            pay.entries.sortedByDescending { it.value }.map { it.key to it.value },
            led.entries.sortedByDescending { it.value }.map { it.key to it.value },
            business, total - business, loose,
        )
    }
}
