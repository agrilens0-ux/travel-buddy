package com.travelmate.app.ai

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Models the user can pick, with published per-million-token prices (US dollars, checked 2026-10). */
object Pricing {
    data class Model(val id: String, val label: String, val inPerM: Double, val outPerM: Double, val note: String, val fallbacks: Boolean)

    val MODELS = listOf(
        Model("claude-opus-5-5", "Claude Opus 5.5", 4.0, 20.0, "Smartest. Default.", fallbacks = true),
        Model("claude-sonnet-5-5", "Claude Sonnet 5.5", 2.0, 10.0, "Faster, half the price.", fallbacks = true),
        Model("claude-haiku-5-5", "Claude Haiku 5.5", 0.10, 0.50, "Cheapest, simple answers.", fallbacks = false),
    )
    const val DEFAULT_MODEL = "claude-opus-5-5"

    fun find(id: String): Model = MODELS.firstOrNull { it.id == id } ?: MODELS.first()

    fun cost(model: String, inTokens: Long, outTokens: Long): Double {
        val m = find(model)
        return inTokens / 1_000_000.0 * m.inPerM + outTokens / 1_000_000.0 * m.outPerM
    }

    /** Rough token count for English or mixed text (about 3 characters per token, rounded up on purpose). */
    fun estimateTokens(text: String): Long = (text.length / 3L) + 1

    /** Worst case for one request: all input plus the full output allowance. */
    fun worstCase(model: String, promptChars: Int, maxOut: Long): Double =
        cost(model, estimateTokens("x".repeat(promptChars)), maxOut)
}

/** Monthly spending guard. The app refuses to send when the worst case would pass the cap. */
object Budget {
    fun allowed(usedUsd: Double, capUsd: Double, worstCaseUsd: Double): Boolean = usedUsd + worstCaseUsd <= capUsd + 1e-9
    fun monthKey(date: LocalDate = LocalDate.now()): String = "%04d-%02d".format(date.year, date.monthValue)
}

/** Turns the planner's "09:30" into a real time on the chosen day. */
object PlanTime {
    // 14:30, 9:05, 9.30, and with am or pm: 2:30pm, 2:30 PM, 9am, 12 am. A bare "9" or "930" is ambiguous and is refused.
    private val clock = Regex("""(\d{1,2})(?:[:.](\d{2}))?\s*([ap]\.?m\.?)?""", RegexOption.IGNORE_CASE)

    /** The time of day in [text], or null if it is not a clear time. */
    fun parse(text: String): LocalTime? {
        val m = clock.matchEntire(text.trim()) ?: return null
        val h = m.groupValues[1].toInt(); val min = m.groupValues[2].ifEmpty { null }?.toInt(); val ap = m.groupValues[3].lowercase().firstOrNull()
        if (min != null && min !in 0..59) return null
        return if (ap != null) {
            if (h !in 1..12) null else LocalTime.of(h % 12 + if (ap == 'p') 12 else 0, min ?: 0)
        } else {
            if (min == null || h !in 0..23) null else LocalTime.of(h, min)
        }
    }

    fun valid(text: String) = parse(text) != null

    fun toMillis(date: LocalDate, time: String, zone: ZoneId = ZoneId.systemDefault()): Long? =
        parse(time)?.let { date.atTime(it).atZone(zone).toInstant().toEpochMilli() }
}
