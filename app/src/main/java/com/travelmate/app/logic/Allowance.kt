package com.travelmate.app.logic

import com.travelmate.app.data.Expense
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** A company daily allowance (per-diem) in the home currency, with optional limits for single categories. */
data class AllowanceSettings(val dailyHome: Double = 0.0, val caps: Map<Cat, Double> = emptyMap()) {
    val enabled get() = dailyHome > 0 || caps.isNotEmpty()
}

object Allowance {
    /** Saved as plain text like "daily=60;Food=25;Transport=15". */
    fun encode(s: AllowanceSettings): String =
        (listOf("daily=" + String.format(Locale.US, "%.2f", s.dailyHome)) + s.caps.map { (c, v) -> "${c.label}=" + String.format(Locale.US, "%.2f", v) }).joinToString(";")

    fun decode(raw: String?): AllowanceSettings {
        var daily = 0.0; val caps = linkedMapOf<Cat, Double>()
        raw.orEmpty().split(';').forEach { part ->
            val (k, v) = part.split('=', limit = 2).let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
            val n = v.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() } ?: return@forEach
            if (k == "daily") daily = n else Cat.fromLabel(k)?.let { caps[it] = n }
        }
        return AllowanceSettings(daily, caps)
    }

    data class DayStatus(val spent: Double, val limit: Double, val left: Double, val overDaily: Boolean, val overCaps: List<Triple<Cat, Double, Double>>) {
        /** True when the day is over the daily allowance or any category limit. */
        val over get() = overDaily || overCaps.isNotEmpty()
    }

    /** How [day] stands against the allowance. Settlements are not spending. Expenses without a known home amount are left out. */
    fun status(s: AllowanceSettings, expenses: List<Expense>, day: LocalDate, home: String, rates: Map<String, Double>, zone: ZoneId = ZoneId.systemDefault()): DayStatus {
        var total = 0.0; val byCat = HashMap<Cat, Double>()
        for (e in expenses) {
            if (e.category == Insights.SETTLEMENT) continue
            if (Instant.ofEpochMilli(e.dateMillis).atZone(zone).toLocalDate() != day) continue
            val v = Insights.homeValue(e, home, rates) ?: continue
            total += v; byCat.merge(Insights.categoryOf(e), v, Double::plus)
        }
        val overCaps = s.caps.mapNotNull { (c, cap) -> byCat[c]?.takeIf { it > cap }?.let { Triple(c, it, cap) } }
        return DayStatus(spent = total, limit = s.dailyHome, left = if (s.dailyHome > 0) s.dailyHome - total else 0.0, overDaily = s.dailyHome > 0 && total > s.dailyHome, overCaps = overCaps)
    }

    /** The days in [expenses] that are over the allowance, oldest first, for the business report. */
    fun overDays(s: AllowanceSettings, expenses: List<Expense>, home: String, rates: Map<String, Double>, zone: ZoneId = ZoneId.systemDefault()): List<LocalDate> {
        if (!s.enabled) return emptyList()
        val days = expenses.map { Instant.ofEpochMilli(it.dateMillis).atZone(zone).toLocalDate() }.distinct().sorted()
        return days.filter { status(s, expenses, it, home, rates, zone).over }
    }
}
