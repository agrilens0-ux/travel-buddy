package com.travelmate.app.logic

import org.json.JSONObject
import java.util.Locale

/** day (epoch day) to rates per 1 USD, for the tracked currencies only. */
typealias RateHistory = Map<Long, Map<String, Double>>

/** Saved currency pairs, a short rate history for them, and how fresh the saved rates are. Pure logic, no network. */
object RateTrend {
    const val MAX_FAVOURITES = 6
    const val MAX_DAYS = 30

    data class Pair(val from: String, val to: String) { val key get() = "$from>$to" }

    fun parseFavourites(raw: String?): List<Pair> =
        raw.orEmpty().split(',').mapNotNull { p ->
            val parts = p.trim().split('>')
            if (parts.size == 2 && CurrencyLogic.isCode(parts[0]) && CurrencyLogic.isCode(parts[1]) && parts[0] != parts[1]) Pair(parts[0].uppercase(), parts[1].uppercase()) else null
        }.distinct().take(MAX_FAVOURITES)

    fun encodeFavourites(list: List<Pair>): String = list.joinToString(",") { it.key }

    /** Adds the pair at the front (or moves it there), keeping at most [MAX_FAVOURITES]. A same-currency pair is ignored. */
    fun add(list: List<Pair>, p: Pair): List<Pair> = if (p.from == p.to) list else (listOf(p) + list.filter { it != p }).take(MAX_FAVOURITES)

    fun decodeHistory(raw: String?): RateHistory = runCatching {
        val j = JSONObject(raw ?: return emptyMap())
        j.keys().asSequence().mapNotNull { k ->
            val day = k.toLongOrNull() ?: return@mapNotNull null
            val o = j.getJSONObject(k)
            day to o.keys().asSequence().associateWith { o.getDouble(it) }.filterValues { it.isFinite() && it > 0 }
        }.toMap()
    }.getOrDefault(emptyMap())

    fun encodeHistory(h: RateHistory): String {
        val j = JSONObject()
        h.toSortedMap().forEach { (d, m) -> j.put(d.toString(), JSONObject().also { o -> m.forEach { (c, v) -> o.put(c, v) } }) }
        return j.toString()
    }

    /** Records today's value of each tracked currency from the full table. Older days beyond [MAX_DAYS] are dropped; today replaces itself. */
    fun record(h: RateHistory, today: Long, rates: Map<String, Double>, tracked: Set<String>): RateHistory {
        val snap = tracked.mapNotNull { c -> rates[c]?.let { c to it } }.toMap()
        if (snap.isEmpty()) return h
        return (h + (today to snap)).filterKeys { it > today - MAX_DAYS }
    }

    /** One value per recorded day for converting 1 [from] into [to], oldest first. Days that lack either currency are skipped. */
    fun series(h: RateHistory, from: String, to: String): List<Double> =
        h.toSortedMap().values.mapNotNull { m -> CurrencyLogic.convert(1.0, from, to, m) }

    /** How many units to show so the value is readable: 1, 10, 100... up to 1,000,000 until the result reaches 0.1. Falls back to 1. */
    fun unitFor(one: Double?): Double =
        generateSequence(1.0) { it * 10 }.takeWhile { it <= 1_000_000.0 }.firstOrNull { (one ?: 1.0) * it >= 0.1 } ?: 1.0

    /** The two lines shown by the currency widget: the rate, and how fresh the saved rates are. */
    fun widgetLines(from: String?, to: String?, rates: Map<String, Double>, ageDays: Long?): kotlin.Pair<String, String> {
        if (rates.isEmpty()) return "No rates yet" to "Open the app and tap Update rates"
        if (from == null || to == null) return "Save a pair" to "Currency tab: Save a pair"
        val one = CurrencyLogic.convert(1.0, from, to, rates) ?: return "$from to $to" to "Rate not found"
        val unit = unitFor(one)
        return "${CurrencyLogic.format(unit, from)} $from = ${CurrencyLogic.format(one * unit, to)} $to" to badge(freshness(ageDays, true), ageDays)
    }

    /** Percentage change from the first to the last value, or null with fewer than two values. */
    fun changePercent(s: List<Double>): Double? = if (s.size < 2 || s.first() == 0.0) null else (s.last() - s.first()) / s.first() * 100.0

    fun describeChange(pct: Double?): String = when {
        pct == null -> "Trend needs a few days of saved rates."
        Math.abs(pct) < 0.1 -> "Steady over the saved days."
        pct > 0 -> String.format(Locale.US, "Up %.1f%% over the saved days.", pct)
        else -> String.format(Locale.US, "Down %.1f%% over the saved days.", -pct)
    }

    enum class Freshness { NONE, FRESH, OKAY, OLD }

    /** FRESH: saved today or yesterday. OKAY: up to a week. OLD: more than a week, or no rates at all (NONE). */
    fun freshness(ageDays: Long?, hasRates: Boolean): Freshness = when {
        !hasRates || ageDays == null -> Freshness.NONE
        ageDays <= 1 -> Freshness.FRESH
        ageDays <= 7 -> Freshness.OKAY
        else -> Freshness.OLD
    }

    fun badge(f: Freshness, ageDays: Long?): String = when (f) {
        Freshness.NONE -> "No rates yet"
        Freshness.FRESH -> "Rates up to date"
        Freshness.OKAY -> "Rates $ageDays days old"
        Freshness.OLD -> "Rates $ageDays days old: update when online"
    }
}
