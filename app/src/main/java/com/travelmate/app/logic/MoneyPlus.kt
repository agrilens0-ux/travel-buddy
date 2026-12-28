package com.travelmate.app.logic

import com.travelmate.app.data.Expense
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure helpers behind the improved Money tab: the overview card, budgets and their alerts, cash and card wallets, fees, rate age,
 * the keypad, tip maths, chart data, quick-add suggestions and the settle-up message. No Android here, so all of it is unit-tested.
 * Every number is computed from the saved expenses and saved rates; nothing is invented.
 */

/** A budget for one heading, in the currency it was typed in. Stored as text lines `heading TAB currency TAB amount`. */
object Budgets {
    data class Budget(val name: String, val currency: String, val amount: Double)

    enum class Level { NONE, OK, WARN, OVER }

    private fun key(name: String) = name.trim().lowercase()

    fun decode(raw: String?): Map<String, Budget> {
        val out = LinkedHashMap<String, Budget>()
        raw.orEmpty().split('\n').forEach { line ->
            val p = line.split('\t')
            if (p.size != 3) return@forEach
            val name = Ledgers.clean(p[0]) ?: return@forEach
            val amount = p[2].toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() } ?: return@forEach
            if (!CurrencyLogic.isCode(p[1])) return@forEach
            out[key(name)] = Budget(name, p[1], amount)
        }
        return out
    }

    fun encode(map: Map<String, Budget>): String =
        map.values.take(40).joinToString("\n") { "${it.name}\t${it.currency}\t${"%.2f".format(Locale.US, it.amount)}" }

    fun with(map: Map<String, Budget>, name: String, currency: String, amount: Double?): Map<String, Budget> {
        val m = LinkedHashMap(map)
        val n = Ledgers.clean(name) ?: return map
        if (amount == null || amount <= 0 || !amount.isFinite() || !CurrencyLogic.isCode(currency.uppercase())) m.remove(key(n))
        else m[key(n)] = Budget(n, currency.uppercase(), amount)
        return m
    }

    fun get(map: Map<String, Budget>, name: String?): Budget? = name?.let { map[key(it)] }

    /** Keeps budgets in step with a rename (the budget moves) or delete (the budget goes). */
    fun renamed(map: Map<String, Budget>, from: String, to: String): Map<String, Budget> {
        val b = map[key(from)] ?: return map
        val m = LinkedHashMap(map); m.remove(key(from))
        Ledgers.clean(to)?.let { if (!m.containsKey(key(it))) m[key(it)] = b.copy(name = it) }
        return m
    }

    fun removed(map: Map<String, Budget>, name: String): Map<String, Budget> = LinkedHashMap(map).also { it.remove(key(name)) }

    /** The budget in the home currency at the saved rates, or null when no rate is known for its currency. */
    fun inHome(b: Budget, home: String, rates: Map<String, Double>): Double? =
        if (b.currency.equals(home, true)) b.amount else CurrencyLogic.convert(b.amount, b.currency, home, rates)

    /** Spent and budget in whole cents, so 80.00 of 100.00 is exactly 80% whatever the floating-point sums look like. */
    private fun cents(v: Double): Long = Math.round(v * 100.0)

    /** Whole percent of the budget used, rounded down in cents (79.999999 of 100 that is really 80.00 counts as 80). 0 with no budget. */
    fun percent(spent: Double, budget: Double): Int {
        if (budget <= 0) return 0
        val b = cents(budget).coerceAtLeast(1L)
        return (cents(spent).coerceAtLeast(0L) * 100L / b).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /** NONE with no budget, OK under 80%, WARN from 80% up to the budget, OVER once the budget is reached or passed. Compared in cents. */
    fun level(spent: Double, budget: Double): Level {
        if (budget <= 0) return Level.NONE
        val b = cents(budget).coerceAtLeast(1L); val s = cents(spent)
        return when {
            s >= b -> Level.OVER
            s * 5L >= b * 4L -> Level.WARN
            else -> Level.OK
        }
    }

    /** What the typed budget means: null for an empty box (no budget), a positive amount, or [Invalid] when the text is not a number. */
    sealed class Typed { object Empty : Typed(); object Invalid : Typed(); data class Amount(val value: Double) : Typed() }

    fun parseTyped(text: String): Typed {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty()) return Typed.Empty
        if (!Regex("""\d{1,12}(\.\d{1,2})?""").matches(t)) return Typed.Invalid
        val v = t.toDouble()
        return if (v > 0) Typed.Amount(v) else Typed.Invalid
    }

    /** The budget as shown in the box: whole numbers plain, otherwise up to two decimals. */
    fun editText(v: Double): String = if (Math.abs(v - Math.rint(v)) < 0.005) "%.0f".format(Locale.US, v) else "%.2f".format(Locale.US, v)

    fun message(level: Level, spent: Double, budget: Double, home: String): String? = when (level) {
        Level.WARN -> "You have used ${percent(spent, budget)}% of your budget. ${CurrencyLogic.format(budget - spent, home)} $home left."
        Level.OVER -> if (cents(spent) > cents(budget)) "Over budget by ${CurrencyLogic.format(spent - budget, home)} $home." else "You have used all of your budget."
        else -> null
    }
}

/** How old the saved exchange rates are, in plain words, with a stronger warning when they are old. */
object RateAge {
    /** True when opening the Currency page should quietly fetch rates: online, and the saved ones are missing or older than one day. */
    fun shouldAutoUpdate(fetchedAtMillis: Long, nowMillis: Long, online: Boolean): Boolean =
        online && (fetchedAtMillis <= 0L || nowMillis - fetchedAtMillis > 86_400_000L)

    enum class Level { NONE, FRESH, OLD, STALE }

    fun level(ageDays: Long?): Level = when {
        ageDays == null -> Level.NONE
        ageDays >= 7 -> Level.STALE
        ageDays >= 3 -> Level.OLD
        else -> Level.FRESH
    }

    fun text(ageDays: Long?): String = when {
        ageDays == null -> "No rates saved yet"
        ageDays <= 0 -> "Rates from today"
        ageDays == 1L -> "Rates from yesterday"
        else -> "Rates from $ageDays days ago"
    }

    /** The extra line shown when the rates are old, or null when they are fresh. */
    fun warning(ageDays: Long?): String? = when (level(ageDays)) {
        Level.NONE -> "Tap Update rates once while online. After that it works offline."
        Level.OLD -> "These rates are $ageDays days old. Update them when you are online."
        Level.STALE -> "These rates are $ageDays days old and may be far off. Update them as soon as you are online, and check big prices again."
        Level.FRESH -> null
    }

    fun dateLabel(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        if (millis <= 0) "no date" else Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
}

/** The money overview card: one heading (or all of them) in the home currency, at the saved rates. */
object MoneyOverview {
    data class Overview(
        val heading: String?,
        val count: Int,
        val spent: Double,
        val today: Double,
        val byCategory: List<Pair<String, Double>>,
        val cash: Double,
        val card: Double,
        val other: Double,
        /** Of [spent], the ATM and exchange fees. */
        val fees: Double,
        /** Amounts with no known home-currency value, in their own currency. Never part of [spent]. */
        val unconverted: Map<String, Long>,
        val budget: Double?,
        val level: Budgets.Level,
    ) {
        val used: Double get() = if (budget == null || budget <= 0) 0.0 else spent / budget
    }

    fun build(
        all: List<Expense>, heading: String?, home: String, rates: Map<String, Double>, budgetHome: Double?,
        today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault(),
    ): Overview {
        var spent = 0.0; var todayV = 0.0; var cash = 0.0; var card = 0.0; var other = 0.0; var fees = 0.0; var count = 0
        val cat = LinkedHashMap<String, Double>(); val loose = LinkedHashMap<String, Long>()
        for (e in Ledgers.filter(all, heading)) {
            if (e.category == Insights.SETTLEMENT) continue
            count++
            val v = Insights.homeValue(e, home, rates)
            if (v == null) { loose.merge(e.currency.uppercase(), e.amountMinor, Long::plus); continue }
            spent += v
            if (Instant.ofEpochMilli(e.dateMillis).atZone(zone).toLocalDate() == today) todayV += v
            when (e.payment) { "Cash" -> cash += v; "Card" -> card += v; else -> other += v }
            val c = Insights.categoryOf(e)
            if (c == Cat.FEES) fees += v
            cat.merge(c.label, v, Double::plus)
        }
        val b = budgetHome?.takeIf { it > 0 }
        return Overview(heading, count, spent, todayV, cat.entries.sortedByDescending { it.value }.map { it.key to it.value },
            cash, card, other, fees, loose, b, if (b == null) Budgets.Level.NONE else Budgets.level(spent, b))
    }

    /** One line of text: what the Trip dashboard's expense tile shows. The tile and the overview card call the same [build]. */
    fun tripLine(all: List<Expense>, ledger: String?, home: String, rates: Map<String, Double>): String {
        val o = build(all, ledger, home, rates, null)
        return if (o.count == 0) "Nothing spent yet" else "${CurrencyLogic.format(o.spent, home)} $home spent" + if (o.unconverted.isNotEmpty()) " (plus other currencies)" else ""
    }
}

/** ATM and exchange fees are saved as their own expense under the category Fees (no database change), so they add to the true trip cost. */
object Fees {
    fun expenseFor(main: Expense, feeMinor: Long, home: String, rates: Map<String, Double>, title: String = "Fee: ${main.title}"): Expense = main.copy(
        id = 0, title = title.take(60), amountMinor = feeMinor, category = Cat.FEES.label,
        participants = main.paidBy.trim().ifEmpty { "Me" }, business = main.business,
        homeMinor = Insights.freeze(feeMinor, main.currency, home, rates), homeCurrency = home,
    )
}

/** The on-screen number pad. Keys are "0".."9", "." and "<" (delete one). Returns the new text. */
object Keypad {
    fun press(current: String, key: String, maxDecimals: Int = 2, maxDigits: Int = 12): String = when (key) {
        "<" -> current.dropLast(1)
        "." -> when {
            '.' in current || maxDecimals == 0 -> current
            current.isEmpty() -> "0."
            else -> "$current."
        }
        else -> when {
            key.length != 1 || !key[0].isDigit() -> current
            current == "0" -> key
            current.count { it.isDigit() } >= maxDigits -> current
            '.' in current && current.substringAfter('.').length >= maxDecimals -> current
            else -> current + key
        }
    }
}

/** Tip maths. [percent] is a plain number (10 means 10%). Amounts are rounded to cents. */
object TipMath {
    data class Result(val tip: Double, val total: Double, val perPerson: Double, val tipPerPerson: Double)

    private fun cents(v: Double) = Math.round(v * 100.0) / 100.0

    fun compute(bill: Double, percent: Double, people: Int, roundUpTotal: Boolean = false): Result? {
        if (bill <= 0 || !bill.isFinite() || percent < 0 || percent > 100 || people < 1 || people > 50) return null
        var tip = cents(bill * percent / 100.0)
        var total = cents(bill + tip)
        if (roundUpTotal) { val up = Math.ceil(total - 1e-9); tip = cents(tip + (up - total)); total = up }
        return Result(tip, total, cents(total / people), cents(tip / people))
    }
}

/** What the price in the typed or camera-read text comes to at home, for the price-check helper. */
object PriceCheck {
    data class Result(val amount: Double, val inHome: Double, val rateOne: Double)

    fun check(amount: Double?, from: String, home: String, rates: Map<String, Double>): Result? {
        if (amount == null || amount <= 0) return null
        val one = CurrencyLogic.convert(1.0, from, home, rates) ?: return null
        return Result(amount, amount * one, one)
    }

    /** The price read from the camera text: the first plausible amount (see [Prices.extract]). */
    fun fromText(text: String): Double? = Prices.extract(text, 1).firstOrNull()
}

/** The numbers behind the charts. */
object ChartData {
    /** Every day of the last [days] days ending [today] (oldest first), zero where nothing was spent. Settlements are not spending. */
    fun perDay(expenses: List<Expense>, home: String, rates: Map<String, Double>, days: Int, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Pair<LocalDate, Double>> {
        val m = HashMap<LocalDate, Double>()
        for (e in expenses) {
            if (e.category == Insights.SETTLEMENT) continue
            val v = Insights.homeValue(e, home, rates) ?: continue
            m.merge(Instant.ofEpochMilli(e.dateMillis).atZone(zone).toLocalDate(), v, Double::plus)
        }
        return (days - 1 downTo 0).map { today.minusDays(it.toLong()) }.map { it to (m[it] ?: 0.0) }
    }

    data class Share(val label: String, val amount: Double, val percent: Int)

    /** Whole-number percentages that add up to 100 (largest remainder), so the labels never say 99% or 101%. */
    fun shares(items: List<Pair<String, Double>>): List<Share> {
        val total = items.sumOf { it.second }
        if (total <= 0) return items.map { Share(it.first, it.second, 0) }
        val raw = items.map { it.second / total * 100.0 }
        val floors = raw.map { it.toInt() }.toMutableList()
        var left = 100 - floors.sum()
        raw.indices.sortedByDescending { raw[it] - floors[it] }.forEach { if (left > 0) { floors[it]++; left-- } }
        return items.mapIndexed { i, p -> Share(p.first, p.second, floors[i]) }
    }

    fun byCategory(expenses: List<Expense>, home: String, rates: Map<String, Double>): List<Share> {
        val m = HashMap<String, Double>()
        for (e in expenses) {
            if (e.category == Insights.SETTLEMENT) continue
            val v = Insights.homeValue(e, home, rates) ?: continue
            m.merge(Insights.categoryOf(e).label, v, Double::plus)
        }
        return shares(m.entries.sortedByDescending { it.value }.map { it.key to it.value })
    }

    /** A round number at or above [v] for the top of an axis: 1, 2, 5 times a power of ten. */
    /** The bar chart in words for screen readers: the days covered, the total, the busiest day. */
    fun describeDays(data: List<Pair<LocalDate, Double>>, home: String): String {
        val total = data.sumOf { it.second }
        if (data.isEmpty() || total <= 0.0) return "Spending per day chart. No spending in the last ${data.size} days."
        val top = data.maxByOrNull { it.second }!!
        return "Spending per day chart for the last ${data.size} days. Total ${CurrencyLogic.format(total, home)} $home. " +
            "Busiest day ${top.first.dayOfMonth} ${top.first.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)}, ${CurrencyLogic.format(top.second, home)} $home."
    }

    fun niceMax(v: Double): Double {
        if (v <= 0 || !v.isFinite()) return 1.0
        val p = Math.pow(10.0, Math.floor(Math.log10(v)))
        return listOf(1.0, 2.0, 5.0, 10.0).map { it * p }.first { it >= v - 1e-9 }
    }
}

/** Recent "what for" texts for one-tap quick add. */
object QuickAdd {
    data class Suggestion(val title: String, val category: String, val payment: String)

    /** Shown before there is any history, so the first expenses are one tap and an amount. The category is guessed from the word. */
    val STARTERS: List<Suggestion> = listOf("Food", "Taxi", "Coffee", "Tickets", "Shopping", "Water").map { Suggestion(it, "", "") }

    /** The most recent distinct titles (ignoring case), newest first, never settlements. */
    fun recent(expenses: List<Expense>, max: Int = 6): List<Suggestion> {
        val seen = HashSet<String>(); val out = ArrayList<Suggestion>()
        for (e in expenses.sortedByDescending { it.dateMillis }) {
            if (e.category == Insights.SETTLEMENT || e.category == Cat.FEES.label) continue
            val t = e.title.trim()
            if (t.isEmpty() || !seen.add(t.lowercase())) continue
            out += Suggestion(t, Insights.categoryOf(e).label, e.payment)
            if (out.size >= max) break
        }
        return out
    }

    /** Past titles starting with (or containing) what is typed, best matches first. */
    fun matching(expenses: List<Expense>, typed: String, max: Int = 4): List<Suggestion> {
        val q = typed.trim().lowercase()
        if (q.length < 2) return emptyList()
        val all = recent(expenses, 200)
        return (all.filter { it.title.lowercase().startsWith(q) } + all.filter { !it.title.lowercase().startsWith(q) && q in it.title.lowercase() })
            .filter { !it.title.equals(typed.trim(), true) }.take(max)
    }
}

/** The shareable "who owes whom" message. */
object SettleMessage {
    data class Line(val from: String, val to: String, val amountMinor: Long, val currency: String)

    fun lines(transfers: List<Transfer>) = transfers.map { Line(it.from, it.to, it.amountMinor, it.currency) }

    fun build(heading: String, lines: List<Line>): String {
        if (lines.isEmpty()) return "Settling up, $heading: everyone is even. Nothing to pay."
        return buildString {
            append("Settling up, $heading").append(" ${SettleText.MESSAGE_SUFFIX}\n")
            lines.forEach { append("- ${it.from} pays ${it.to} ${Splitter.format(it.amountMinor)} ${it.currency}\n") }
            append("Sent from Travel Buddy.")
        }
    }

    /** A friendly note for one person who owes money. */
    fun reminder(heading: String, line: Line): String =
        "Hi ${line.from}, a friendly reminder from our trip \"$heading\": please pay ${line.to} ${Splitter.format(line.amountMinor)} ${line.currency}. Thanks!"
}
