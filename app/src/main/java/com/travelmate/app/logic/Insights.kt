package com.travelmate.app.logic

import com.travelmate.app.data.Expense
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class Cat(val label: String) {
    FOOD("Food"), TRANSPORT("Transport"), STAY("Stay"), SHOPPING("Shopping"), FUN("Activities"), OTHER("Other"),
    /** ATM and exchange fees, so the true cost of the trip shows. Never guessed from a title (see [Insights.categorize]). */
    FEES("Fees");

    companion object { fun fromLabel(s: String): Cat? = entries.firstOrNull { it.label.equals(s, ignoreCase = true) } }
}

/** Turns the expense list into the numbers behind the charts. Everything is converted to the home currency. */
object Insights {
    private val keywords = mapOf(
        Cat.FOOD to listOf("lunch", "dinner", "breakfast", "brunch", "coffee", "cafe", "café", "restaurant", "food", "pho", "meal", "snack",
            "drink", "drinks", "beer", "bar", "tea", "street food", "bakery", "groceries", "supermarket", "pizza", "noodle", "rice", "bun cha",
            "ramen", "sushi", "udon", "burger", "sandwich", "pasta", "curry", "kebab", "taco", "dumpling", "bread", "dessert", "ice cream", "wine", "cocktail", "juice", "izakaya", "supper"),
        Cat.TRANSPORT to listOf("taxi", "grab", "uber", "bus", "train", "metro", "subway", "flight", "airfare", "fuel", "petrol", "gas", "parking",
            "toll", "ferry", "rickshaw", "tuk", "scooter", "bike", "car rental", "transfer", "airport", "cab", "tram", "shinkansen", "ride"),
        Cat.STAY to listOf("hotel", "hostel", "airbnb", "rent", "room", "guesthouse", "resort", "lodging", "stay", "villa"),
        Cat.SHOPPING to listOf("shop", "shopping", "souvenir", "gift", "market", "clothes", "shirt", "mall", "bag", "sim", "charger"),
        Cat.FUN to listOf("museum", "tour", "ticket", "show", "entry", "temple", "park", "cruise", "spa", "massage", "concert", "movie", "excursion"),
    )

    /** Guesses a category from what the expense was for. Whole words only, so "cart" never counts as "car". */
    fun categorize(title: String): Cat {
        val raw = title.lowercase().split(Regex("""[^\p{L}]+""")).filter { it.isNotEmpty() }
        val words = (raw + raw.map { it.removeSuffix("es") } + raw.map { it.removeSuffix("s") }).toSet()   // plurals: taxis, tickets, buses
        val text = " " + title.lowercase() + " "
        for ((cat, list) in keywords) {
            if (list.any { k -> if (k.contains(' ')) text.contains(" $k ") else k in words }) return cat
        }
        return Cat.OTHER
    }

    fun categoryOf(e: Expense): Cat =
        Cat.fromLabel(e.category) ?: categorize(e.title)

    /** The category given to "A paid B back" entries, which settle a debt but are not spending. */
    const val SETTLEMENT = "Settlement"

    data class Slice(val cat: Cat, val amount: Double)

    data class Summary(
        val total: Double,
        val slices: List<Slice>,
        /** The last 7 days ending today, oldest first. */
        val perDay: List<Pair<LocalDate, Double>>,
        val unconverted: Int,
        val dailyAverage: Double,
        val biggestTitle: String?,
        val biggestAmount: Double,
        val businessTotal: Double,
    )

    fun summarize(
        expenses: List<Expense>, home: String, rates: Map<String, Double>,
        today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault(),
    ): Summary {
        var total = 0.0; var business = 0.0; var unconverted = 0
        var biggest: Pair<String, Double>? = null
        val byCat = HashMap<Cat, Double>()
        val byDay = HashMap<LocalDate, Double>()
        var earliest: LocalDate? = null
        for (e in expenses) {
            if (e.category == SETTLEMENT) continue          // paying a friend back is not spending
            val v = e.amountMinor / 100.0
            val inHome = homeValue(e, home, rates)
            if (inHome == null) { unconverted++; continue }
            total += inHome
            if (e.business) business += inHome
            byCat.merge(categoryOf(e), inHome, Double::plus)
            val d = Instant.ofEpochMilli(e.dateMillis).atZone(zone).toLocalDate()
            byDay.merge(d, inHome, Double::plus)
            if (earliest == null || d < earliest) earliest = d
            if (biggest == null || inHome > biggest.second) biggest = e.title to inHome
        }
        val days = earliest?.let { (today.toEpochDay() - it.toEpochDay() + 1).coerceAtLeast(1) } ?: 1L
        return Summary(
            total = total,
            slices = byCat.map { Slice(it.key, it.value) }.sortedByDescending { it.amount },
            perDay = (6 downTo 0).map { today.minusDays(it.toLong()) }.map { it to (byDay[it] ?: 0.0) },
            unconverted = unconverted,
            dailyAverage = if (total == 0.0) 0.0 else total / days,
            biggestTitle = biggest?.first, biggestAmount = biggest?.second ?: 0.0,
            businessTotal = business,
        )
    }

    /**
     * What an expense is worth in the home currency. The rate saved when it was entered wins, so old totals never move when
     * today's rates change. Falls back to today's saved rates for older entries; null when no rate is known.
     */
    fun homeValue(e: Expense, home: String, rates: Map<String, Double>): Double? = when {
        e.currency == home -> e.amountMinor / 100.0
        e.homeMinor != null && e.homeCurrency == home -> e.homeMinor / 100.0
        else -> CurrencyLogic.convert(e.amountMinor / 100.0, e.currency, home, rates)
    }

    /** The home-currency amount to save with a new expense, using the rates saved right now. null if no rate is known. */
    fun freeze(amountMinor: Long, currency: String, home: String, rates: Map<String, Double>): Long? =
        if (currency == home) amountMinor else CurrencyLogic.convert(amountMinor / 100.0, currency, home, rates)?.let { Math.round(it * 100.0) }

    /** What each person's share of the spending comes to, in the home currency. People are split equally; settlements are not spending. */
    fun perPerson(expenses: List<Expense>, home: String, rates: Map<String, Double>): List<Pair<String, Double>> {
        val totals = linkedMapOf<String, Double>()
        for (e in expenses) {
            if (e.category == SETTLEMENT) continue
            val v = homeValue(e, home, rates) ?: continue
            val people = Splitter.names(e.participants).distinct().ifEmpty { listOf(e.paidBy.trim().ifEmpty { "Me" }) }
            people.forEach { totals.merge(it, v / people.size, Double::plus) }
        }
        return totals.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    /** Total spending for each day that has any, newest first, in the home currency. */
    fun byDay(expenses: List<Expense>, home: String, rates: Map<String, Double>, zone: ZoneId = ZoneId.systemDefault()): List<Pair<LocalDate, Double>> {
        val m = HashMap<LocalDate, Double>()
        for (e in expenses) {
            if (e.category == SETTLEMENT) continue
            val v = homeValue(e, home, rates) ?: continue
            m.merge(Instant.ofEpochMilli(e.dateMillis).atZone(zone).toLocalDate(), v, Double::plus)
        }
        return m.entries.sortedByDescending { it.key }.map { it.key to it.value }
    }

    /** Share of the budget used, from 0 to 1 (more than 1 means over budget). */
    fun budgetUsed(spent: Double, budget: Double): Double = if (budget <= 0) 0.0 else spent / budget

    // ---------------- CSV report ----------------

    /** Spreadsheets run text starting with = + - @ as a formula. A leading apostrophe stops that. */
    private fun safe(cell: String): String {
        val c = cell.replace("\r", " ").replace("\n", " ")
        val guarded = if (c.isNotEmpty() && c[0] in "=+-@\t") "'$c" else c
        return if (guarded.any { it == ',' || it == '"' }) "\"" + guarded.replace("\"", "\"\"") + "\"" else guarded
    }

    fun toCsv(expenses: List<Expense>, businessOnly: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val rows = expenses.filter { !businessOnly || it.business }.sortedBy { it.dateMillis }
        return buildString {
            append("date,title,category,amount,currency,paid_by,shared_by,business,payment,amount_home,home_currency\r\n")
            rows.forEach { e ->
                val d = Instant.ofEpochMilli(e.dateMillis).atZone(zone).toLocalDate()
                append(listOf(d.toString(), e.title, categoryOf(e).label, Splitter.format(e.amountMinor), e.currency,
                    e.paidBy, Splitter.names(e.participants).joinToString("; "), if (e.business) "yes" else "no",
                    e.payment, e.homeMinor?.let { Splitter.format(it) } ?: "", if (e.homeMinor != null) e.homeCurrency else "")
                    .joinToString(",") { safe(it) }).append("\r\n")
            }
        }
    }
}
