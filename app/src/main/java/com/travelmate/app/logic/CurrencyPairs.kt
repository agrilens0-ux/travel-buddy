package com.travelmate.app.logic

import java.util.Locale

/** Currency names for the From / To pickers, and the rules for saving a favourite pair. Pure logic, no network. */
object CurrencyPairs {
    /** The English name of a currency code ("VND" gives "Vietnamese Dong"), or the code itself when the phone does not know it. */
    fun name(code: String): String = runCatching { java.util.Currency.getInstance(code.uppercase()).getDisplayName(Locale.ENGLISH) }.getOrNull()
        ?.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) } ?: code.uppercase()

    /** The codes to choose from: every code in the saved rates, or a short common list while no rates have been downloaded yet. */
    fun codes(rates: Map<String, Double>): List<String> {
        val base = if (rates.isNotEmpty()) rates.keys.filter { CurrencyLogic.isCode(it) } else common
        return base.distinct().sorted()
    }

    private val common = listOf("USD", "EUR", "GBP", "INR", "VND", "THB", "SGD", "MYR", "IDR", "PHP", "JPY", "KRW", "CNY", "HKD", "AED", "AUD", "NZD", "CAD", "CHF", "ZAR", "BRL", "MXN", "TRY", "SAR")

    /**
     * Codes that match what was typed, best first: a code that starts with the text, then a name that starts with it (or a word in it), then any
     * code or name that contains it. An empty search gives every code, with [prefer] ones (the current choices and home) first.
     */
    fun search(all: List<String>, query: String, prefer: List<String> = emptyList()): List<String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return (prefer.filter { it in all }.distinct() + all).distinct()
        fun rank(c: String): Int {
            val code = c.lowercase(); val n = name(c).lowercase()
            return when {
                code == q -> 0
                code.startsWith(q) -> 1
                n.startsWith(q) -> 2
                n.split(' ', '-').any { it.startsWith(q) } -> 3
                code.contains(q) || n.contains(q) -> 4
                else -> 99
            }
        }
        return all.map { it to rank(it) }.filter { it.second < 99 }.sortedWith(compareBy({ it.second }, { it.first })).map { it.first }
    }

    data class SaveResult(val list: List<RateTrend.Pair>, val message: String, val saved: Boolean)

    /** Saves [from] to [to]. Says plainly why when it cannot, instead of doing nothing. Never drops a saved pair on its own. */
    fun save(list: List<RateTrend.Pair>, from: String, to: String): SaveResult {
        val f = from.trim().uppercase(); val t = to.trim().uppercase()
        val p = RateTrend.Pair(f, t)
        return when {
            !CurrencyLogic.isCode(f) || !CurrencyLogic.isCode(t) -> SaveResult(list, "Choose both currencies first.", false)
            f == t -> SaveResult(list, "Choose two different currencies.", false)
            p in list -> SaveResult(list, "$f to $t is already saved.", false)
            list.size >= RateTrend.MAX_FAVOURITES -> SaveResult(list, "You can save up to ${RateTrend.MAX_FAVOURITES} pairs. Remove one first.", false)
            else -> SaveResult(RateTrend.add(list, p), "Saved $f to $t.", true)
        }
    }
}
