package com.travelmate.app.logic

import com.travelmate.app.data.Expense

/** Which currency a new expense starts in: the trip's currency, else the last one used, else the phone's country, else home. */
object CurrencyPick {
    fun initial(trip: String?, lastUsed: String?, phone: String?, home: String): String =
        listOf(trip, lastUsed, phone, home).mapNotNull { it?.uppercase() }.firstOrNull { CurrencyLogic.isCode(it) } ?: "USD"
}

/** The last few currency pairs used in the converter, newest first, so a repeat conversion is one tap. */
object RecentPairs {
    const val MAX = 3
    fun push(list: List<RateTrend.Pair>, pair: RateTrend.Pair): List<RateTrend.Pair> =
        if (pair.from == pair.to) list else (listOf(pair) + list.filter { it != pair }).take(MAX)
}

/**
 * Split a bill with friends who do not have the app: names, who paid how much, equal shares.
 * Nothing is saved; the result is a plain message to share.
 */
object SplitBill {
    data class Person(val name: String, val paidMinor: Long)

    /** A name is trimmed, commas (the list separator) removed, and cut to 24 characters. */
    fun cleanName(raw: String): String = raw.replace(',', ' ').trim().replace(Regex("\\s+"), " ").take(24)

    fun total(people: List<Person>): Long = people.sumOf { it.paidMinor }

    /** Equal share of the total, in minor units, rounded down (the leftover cents go to the first people). */
    fun share(people: List<Person>): Long = if (people.isEmpty()) 0 else total(people) / people.size

    /** Who pays whom, fewest payments. Same rule as the Who pays page, so the numbers always agree. */
    fun transfers(people: List<Person>, currency: String): List<Transfer> {
        val named = people.map { it.copy(name = cleanName(it.name)) }.filter { it.name.isNotEmpty() }
        if (named.size < 2 || total(named) <= 0) return emptyList()
        val all = named.joinToString(", ") { it.name }
        val bills = named.filter { it.paidMinor > 0 }.map {
            Expense(title = "Split", amountMinor = it.paidMinor, currency = currency, category = "Other", paidBy = it.name, participants = all, dateMillis = 0L, business = false)
        }
        return Splitter.settle(bills)
    }

    /** The message that is shared: a headline, one line per payment, the footer. */
    fun message(title: String, people: List<Person>, currency: String): String {
        val named = people.map { it.copy(name = cleanName(it.name)) }.filter { it.name.isNotEmpty() }
        val label = title.trim().ifEmpty { "our bill" }
        val t = transfers(named, currency)
        return buildString {
            append("Splitting $label: ${Splitter.format(total(named))} $currency between ${named.size} people, ${Splitter.format(share(named))} $currency each.\n")
            if (t.isEmpty()) append("Everyone is even. Nothing to pay.\n")
            else t.forEach { append("- ${it.from} pays ${it.to} ${Splitter.format(it.amountMinor)} ${it.currency}\n") }
            append("Sent from Travel Buddy.")
        }
    }

    /** Names for a count: "Me", "Friend 2", ... Used when the traveller only picks how many people. */
    fun defaultNames(count: Int): List<String> = (1..count.coerceIn(2, 12)).map { if (it == 1) "Me" else "Friend $it" }
}
