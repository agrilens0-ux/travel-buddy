package com.travelmate.app.logic

import com.travelmate.app.data.Expense
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * An expense report you can hand to whoever reimburses you: the chosen period, each expense with its amount in the home currency (at the
 * rate of the day it was entered), and totals by category. Paying a friend back is not spending and is left out. Receipt photos kept in the
 * app are private to the phone and not part of the report, so it says to keep the paper or original receipts.
 */
object ExpenseReport {
    enum class Period(val label: String) { WEEK("Last 7 days"), MONTH("Last 30 days"), THIS_MONTH("This month"), ALL("Everything") }

    data class Line(val expense: Expense, val homeMinor: Long?)

    data class Report(
        val lines: List<Line>,
        val homeCurrency: String,
        val totalHomeMinor: Long,
        val byCategory: List<Pair<String, Long>>,
        /** Expenses with no known amount in the home currency, summed by their own currency (never added to the total). */
        val notConverted: Map<String, Long>,
        /** The heading the report is for, or null when it covers every heading. */
        val ledger: String? = null,
        /** Of [totalHomeMinor], the part marked as business; the rest is personal. */
        val businessHomeMinor: Long = 0L,
    )

    fun start(period: Period, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long = when (period) {
        Period.WEEK -> now - 7 * 86_400_000L
        Period.MONTH -> now - 30 * 86_400_000L
        Period.THIS_MONTH -> LocalDate.ofInstant(Instant.ofEpochMilli(now), zone).withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        Period.ALL -> Long.MIN_VALUE
    }

    /** The amount in the home currency: the one saved with the expense, or the plain amount when it was already in the home currency. */
    private fun homeAmount(e: Expense, home: String): Long? = when {
        e.homeMinor != null && e.homeCurrency.equals(home, true) -> e.homeMinor
        e.currency.equals(home, true) -> e.amountMinor
        else -> null
    }

    fun build(expenses: List<Expense>, fromMillis: Long, toMillis: Long, businessOnly: Boolean, home: String, ledger: String? = null): Report {
        val chosen = expenses.filter { it.category != Insights.SETTLEMENT && it.dateMillis in fromMillis..toMillis && (!businessOnly || it.business) && (ledger == null || Ledgers.of(it).equals(ledger, ignoreCase = true)) }
            .sortedBy { it.dateMillis }
        val lines = chosen.map { Line(it, homeAmount(it, home)) }
        val byCat = LinkedHashMap<String, Long>(); val loose = LinkedHashMap<String, Long>(); var total = 0L; var biz = 0L
        for (l in lines) {
            val h = l.homeMinor
            if (h == null) loose[l.expense.currency.uppercase()] = (loose[l.expense.currency.uppercase()] ?: 0L) + l.expense.amountMinor
            else { total += h; if (l.expense.business) biz += h; val c = Insights.categoryOf(l.expense).label; byCat[c] = (byCat[c] ?: 0L) + h }
        }
        return Report(lines, home.uppercase(), total, byCat.entries.sortedByDescending { it.value }.map { it.key to it.value }, loose, ledger, biz)
    }

    private fun money(minor: Long) = Splitter.format(minor)
    private val dayFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH)
    private fun day(e: Expense, zone: ZoneId) = Instant.ofEpochMilli(e.dateMillis).atZone(zone).format(dayFmt)

    private fun cell(s: String): String {
        // a cell starting with = + - @ can run as a formula when the file is opened in a spreadsheet, so it is made plain text
        val safe = if (s.isNotEmpty() && s[0] in "=+-@") "'$s" else s
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    /** [withHeading] adds a "heading" column at the end; the default file keeps its original columns. */
    fun csv(r: Report, zone: ZoneId = ZoneId.systemDefault(), withHeading: Boolean = false): String = buildString {
        append("date,description,category,business,paid with,amount,currency,amount in ${r.homeCurrency}" + (if (withHeading) ",heading" else "") + "\r\n")
        r.lines.forEach { l ->
            val e = l.expense
            append(listOf(day(e, zone), e.title, Insights.categoryOf(e).label, if (e.business) "yes" else "no", e.payment, money(e.amountMinor), e.currency.uppercase(), l.homeMinor?.let { money(it) } ?: "")
                .let { if (withHeading) it + Ledgers.of(e) else it }
                .joinToString(",") { cell(it) }).append("\r\n")
        }
        append((listOf("TOTAL", "", "", "", "", "", "", money(r.totalHomeMinor)) + if (withHeading) listOf("") else emptyList()).joinToString(",") { cell(it) }).append("\r\n")
    }

    fun sections(r: Report, periodText: String, businessOnly: Boolean, zone: ZoneId = ZoneId.systemDefault()): List<TripSheet.Section> {
        val out = ArrayList<TripSheet.Section>()
        val summary = ArrayList<String>()
        summary += "Heading: ${r.ledger ?: "All headings"}"
        summary += "Period: $periodText" + if (businessOnly) " (business expenses only)" else ""
        summary += "${r.lines.size} expense${if (r.lines.size == 1) "" else "s"}"
        summary += "Total: ${money(r.totalHomeMinor)} ${r.homeCurrency}"
        if (!businessOnly) {
            summary += "  Business: ${money(r.businessHomeMinor)} ${r.homeCurrency}"
            summary += "  Personal: ${money(r.totalHomeMinor - r.businessHomeMinor)} ${r.homeCurrency}"
        }
        summary += "By category:"
        r.byCategory.forEach { (c, v) -> summary += "  $c: ${money(v)} ${r.homeCurrency}" }
        if (r.notConverted.isNotEmpty()) summary += "Not included in the total (no ${r.homeCurrency} amount known): " + r.notConverted.entries.joinToString(", ") { "${money(it.value)} ${it.key}" }
        out += TripSheet.Section("Summary", summary)
        out += TripSheet.Section("Expenses", if (r.lines.isEmpty()) listOf("Nothing in this period.") else r.lines.map { l ->
            val e = l.expense
            "${day(e, zone)}  ${e.title}  [${Insights.categoryOf(e).label}${if (e.payment.isNotBlank()) ", ${e.payment}" else ""}]  ${money(e.amountMinor)} ${e.currency.uppercase()}" +
                (l.homeMinor?.takeIf { !e.currency.equals(r.homeCurrency, true) }?.let { " = ${money(it)} ${r.homeCurrency}" } ?: "")
        })
        out += TripSheet.Section("Note", listOf("Amounts in ${r.homeCurrency} use the exchange rate of the day each expense was entered.", "Receipt photos are not included in this report (any photo you kept stays private on the phone). Keep the paper or original receipts for your records."))
        return out
    }
}
