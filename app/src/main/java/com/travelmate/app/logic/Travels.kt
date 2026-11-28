package com.travelmate.app.logic

import com.travelmate.app.data.Stay
import com.travelmate.app.data.StayDao

/** Where you have been and for how many days, including the Schengen 90 days in any 180 rule. Works on days, never on times. */
object Travels {
    /** The Schengen area (lower-case country codes). Check the official list before relying on it. */
    val SCHENGEN: Set<String> = setOf(
        "at", "be", "bg", "hr", "cz", "dk", "ee", "fi", "fr", "de", "gr", "hu", "is", "it", "lv", "li", "lt", "lu", "mt", "nl", "no", "pl", "pt", "ro", "sk", "si", "es", "se", "ch",
    )
    const val SCHENGEN_LIMIT = 90
    const val SCHENGEN_WINDOW = 180

    sealed class Move {
        object Nothing : Move()
        data class Extend(val stay: Stay, val toDay: Long) : Move()
        data class Create(val stay: Stay) : Move()
    }

    /**
     * What to write down when the phone says it is in [country] today. The same country as the last record carries on that
     * record (when the gap is 30 days or less, counting the unlogged days as spent there, the cautious choice for visa rules);
     * a different country starts a new record. Nothing happens if no country is known or today is already written.
     */
    fun plan(last: Stay?, country: String?, today: Long): Move {
        val c = country?.trim()?.lowercase().orEmpty()
        if (c.length != 2) return Move.Nothing
        if (last != null && last.country == c) {
            if (last.endDay >= today) return Move.Nothing
            if (today - last.endDay <= 30) return Move.Extend(last, today)
        }
        return Move.Create(Stay(country = c, startDay = today, endDay = today, auto = true))
    }

    suspend fun autoLog(dao: StayDao, country: String?, today: Long) {
        when (val m = plan(dao.last(), country, today)) {
            is Move.Extend -> dao.update(m.stay.copy(endDay = m.toDay))
            is Move.Create -> dao.insert(m.stay)
            Move.Nothing -> {}
        }
    }

    private fun daysOf(stays: List<Stay>, from: Long, to: Long, keep: (Stay) -> Boolean): Set<Long> {
        val out = HashSet<Long>()
        for (s in stays) {
            if (!keep(s)) continue
            val a = maxOf(s.startDay, from); val b = minOf(s.endDay, to)
            var d = a; while (d <= b) { out += d; d++ }
        }
        return out
    }

    /** Different days spent outside [home] during a calendar year ([yearStart]..[yearEnd] are epoch days). If home is unknown, every day counts. */
    fun daysAbroad(stays: List<Stay>, home: String?, yearStart: Long, yearEnd: Long): Int {
        val h = home?.trim()?.lowercase().orEmpty()
        return daysOf(stays, yearStart, yearEnd) { h.isEmpty() || it.country != h }.size
    }

    /** Days spent in the Schengen area in the 180 days ending today (today included). */
    fun schengenUsed(stays: List<Stay>, today: Long): Int = daysOf(stays, today - SCHENGEN_WINDOW + 1, today) { it.country in SCHENGEN }.size

    fun schengenLeft(stays: List<Stay>, today: Long): Int = (SCHENGEN_LIMIT - schengenUsed(stays, today)).coerceAtLeast(0)

    /** The first day on which one more day becomes available again (when the oldest counted day leaves the 180-day window), or null if none is used. */
    fun schengenNextRelief(stays: List<Stay>, today: Long): Long? =
        daysOf(stays, today - SCHENGEN_WINDOW + 1, today) { it.country in SCHENGEN }.minOrNull()?.plus(SCHENGEN_WINDOW)

    data class CountrySummary(val country: String, val days: Int, val visits: Int, val lastDay: Long)

    /** Each country you have stayed in, newest first: distinct days, number of separate stays, and the last day. */
    fun history(stays: List<Stay>): List<CountrySummary> =
        stays.groupBy { it.country }.map { (c, list) ->
            CountrySummary(c, daysOf(list, Long.MIN_VALUE / 2, Long.MAX_VALUE / 2) { true }.size, list.size, list.maxOf { it.endDay })
        }.sortedByDescending { it.lastDay }
}
