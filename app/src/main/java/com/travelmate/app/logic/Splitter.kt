package com.travelmate.app.logic

import com.travelmate.app.data.Expense
import java.util.Locale

data class Transfer(val from: String, val to: String, val amountMinor: Long, val currency: String)

object Splitter {

    fun names(csv: String): List<String> = csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * Net balance per person for one currency. Positive = is owed money, negative = owes money.
     * Shares are in whole minor units; any leftover cent goes to the first people in the list,
     * so the balances always add up to exactly zero.
     */
    fun balances(expenses: List<Expense>, currency: String): Map<String, Long> {
        val net = linkedMapOf<String, Long>()
        // "raj", "Raj" and "RAJ " are one friend: the first spelling seen is the one shown
        val canon = HashMap<String, String>()
        fun who(n: String): String { val t = n.trim(); return canon.getOrPut(t.lowercase()) { t } }
        for (e in expenses.filter { it.currency == currency }) {
            val people = names(e.participants).map(::who).distinct()
            if (people.isEmpty()) continue
            val base = e.amountMinor / people.size
            val extra = (e.amountMinor % people.size).toInt()
            net.merge(who(e.paidBy), e.amountMinor, Long::plus)
            people.forEachIndexed { i, p ->
                net.merge(p, -(base + if (i < extra) 1 else 0), Long::plus)
            }
        }
        return net
    }

    /** Fewest-payments settlement: biggest debtor pays biggest creditor until all are even. */
    fun settle(expenses: List<Expense>): List<Transfer> {
        val out = mutableListOf<Transfer>()
        for (cur in expenses.map { it.currency }.distinct()) {
            val debtors = balances(expenses, cur).filter { it.value < 0 }
                .map { it.key to -it.value }.toMutableList()
            val creditors = balances(expenses, cur).filter { it.value > 0 }
                .map { it.key to it.value }.toMutableList()
            debtors.sortByDescending { it.second }
            creditors.sortByDescending { it.second }
            var d = 0
            var c = 0
            while (d < debtors.size && c < creditors.size) {
                val pay = minOf(debtors[d].second, creditors[c].second)
                out += Transfer(debtors[d].first, creditors[c].first, pay, cur)
                debtors[d] = debtors[d].first to debtors[d].second - pay
                creditors[c] = creditors[c].first to creditors[c].second - pay
                if (debtors[d].second == 0L) d++
                if (creditors[c].second == 0L) c++
            }
        }
        return out
    }

    fun format(minor: Long): String {
        if (minor == Long.MIN_VALUE) return "-92233720368547758.08"
        val a = Math.abs(minor)
        return (if (minor < 0) "-" else "") + "%d.%02d".format(Locale.US, a / 100, a % 100)
    }

    /** A plain-English reason when [text] has three or more decimals (like 1.234 for dinars): amounts are kept to 2 decimals, so say so instead of just "invalid". Null for anything else. */
    fun tooManyDecimals(text: String): String? =
        if (Regex("""\d{1,12}[.,]\d{3,}""").matches(text.trim())) "Amounts are kept to 2 decimals. Round it, for example 12.35 instead of 12.345." else null

    /**
     * Yen, won, dong and a few other currencies have no cents. Amounts are kept as hundredths for every currency, so a fraction such as
     * 12.50 JPY would be saved as if it were real money. Returns the sentence to show instead, or null when the amount is fine.
     */
    fun noCentsMessage(text: String, currency: String): String? {
        val digits = runCatching { java.util.Currency.getInstance(currency.trim().uppercase()).defaultFractionDigits }.getOrNull() ?: return null
        if (digits != 0) return null
        val t = text.trim().replace(',', '.')
        val frac = t.substringAfter('.', "")
        if (frac.isEmpty() || frac.all { it == '0' }) return null
        return "${currency.trim().uppercase()} has no cents. Use a whole number, like ${t.substringBefore('.').ifEmpty { "0" }}."
    }

    /** Parses "12.5", "12,50", "1200" -> minor units. Returns null if not a valid positive amount. */
    fun parseMinor(text: String): Long? {
        val t = text.trim().replace(',', '.')
        // at most 12 digits before the point: a longer number is a typing slip, and would overflow when turned into cents
        if (!Regex("""\d{1,12}(\.\d{1,2})?""").matches(t)) return null
        val parts = t.split('.')
        val frac = (parts.getOrElse(1) { "" } + "00").take(2)
        val v = parts[0].toLong() * 100 + frac.toLong()
        return if (v > 0) v else null
    }
}
