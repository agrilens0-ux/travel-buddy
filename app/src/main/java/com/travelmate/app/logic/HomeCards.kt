package com.travelmate.app.logic

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Pure logic of the Home dashboard cards: which cards, in which order, which are hidden; the trip hero line; the "Today" agenda;
 * the cached weather line; the money line. No Android, so it is unit-tested (HomeCardsTest).
 */
object HomeCards {
    /** The cards below the header, in the default order. The header (greeting and clocks) is always first and cannot be hidden. */
    enum class Card(val key: String, val title: String, val locked: Boolean = false, val defaultHidden: Boolean = false) {
        TRIP("trip", "My trip"),
        SHORTCUTS("shortcuts", "Do it now (shortcuts)", locked = true),
        TODAY("today", "Today"),
        NEXT("next", "Next up", defaultHidden = true),
        MONEY("money", "Money today", defaultHidden = true),
        OFFLINE("offline", "Offline readiness", defaultHidden = true),
        AROUND("around", "Near me", defaultHidden = true),
        READY("ready", "Ready to go"),
        SAFETY("safety", "Safety", locked = true),
        MODE("mode", "Trip style", defaultHidden = true),
        MONTH("month", "This month", defaultHidden = true),
        TIPS("tips", "Tips and battery saver", defaultHidden = true);

        companion object { fun of(key: String): Card? = entries.firstOrNull { it.key == key } }
    }

    data class Entry(val card: Card, val visible: Boolean)

    /** The saved choice as text: keys in order, a leading "-" marks a hidden card. Empty = the default. */
    fun encode(entries: List<Entry>): String = entries.joinToString(",") { (if (it.visible || it.card.locked) "" else "-") + it.card.key }

    /**
     * The cards to show, from the saved text. Unknown keys are dropped, repeats ignored, cards the text does not mention (added by a newer version)
     * are appended visible, and locked cards (shortcuts, safety) are always visible.
     */
    fun decode(saved: String?): List<Entry> {
        val seen = LinkedHashMap<Card, Boolean>()
        saved.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { raw ->
            val hidden = raw.startsWith("-")
            val c = Card.of(raw.removePrefix("-")) ?: return@forEach
            if (c !in seen) seen[c] = !hidden || c.locked
        }
        // no saved text: the cards marked defaultHidden start under "More on Home". A saved text (an existing layout) is never changed.
        val fresh = saved.isNullOrBlank()
        Card.entries.forEach { if (it !in seen) seen[it] = !(fresh && it.defaultHidden) }
        return seen.map { Entry(it.key, it.value) }
    }

    fun visible(saved: String?): List<Card> = decode(saved).filter { it.visible }.map { it.card }

    /**
     * The cards under "More on Home": only for a traveller who has not customised Home (no saved text). Someone who saved a layout
     * keeps exactly that layout, and Edit Home can bring any card back for anyone.
     */
    fun more(saved: String?): List<Card> = if (saved.isNullOrBlank()) decode(saved).filter { !it.visible }.map { it.card } else emptyList()

    /** Moves the card at [index] by [delta] places (-1 up, +1 down), staying inside the list. */
    fun move(entries: List<Entry>, index: Int, delta: Int): List<Entry> {
        val to = index + delta
        if (index !in entries.indices || to !in entries.indices) return entries
        val m = entries.toMutableList(); val e = m.removeAt(index); m.add(to, e); return m
    }

    fun setVisible(entries: List<Entry>, card: Card, visible: Boolean): List<Entry> =
        entries.map { if (it.card == card && !card.locked) it.copy(visible = visible) else it }

    // ---- the trip hero ----

    /** "Day 3 of 7", "Starts in 9 days", "Starts tomorrow", "Ended 2 days ago", or "N days planned" / "No dates yet" without dates. */
    fun tripLine(t: Trip, today: LocalDate): String {
        if (!t.hasDates) return if (t.plannedDays > 0) "${t.plannedDays} day${if (t.plannedDays == 1) "" else "s"} planned" else "No dates yet"
        val day = TripMath.currentDay(t, today)
        if (day != null) return "Day $day of ${t.dayCount}"
        val toStart = ChronoUnit.DAYS.between(today, t.startDay)
        if (toStart > 0) return when (toStart) { 1L -> "Starts tomorrow"; else -> "Starts in $toStart days" }
        val ago = ChronoUnit.DAYS.between(t.endDay, today)
        return if (ago <= 1L) "Ended yesterday" else "Ended $ago days ago"
    }

    /**
     * The one gold button on the trip hero. Before the trip: get ready (nothing once everything is ready); on the trip: take me back to the hotel;
     * after: start a new trip. Null = no button. The same rule as the Trip tab.
     */
    fun primaryLabel(phase: TripPhase, summary: ReadySummary?): String? = when (phase) {
        TripPhase.BEFORE -> if (summary != null && summary.total > 0 && summary.percent >= 100) null else "Get ready for this trip"
        TripPhase.ON -> "Take me back to my hotel"
        TripPhase.AFTER -> "Start a new trip"
    }

    /** "Ready 62%" or "" when there are no checks. */
    fun readinessText(s: ReadySummary?): String = if (s == null || s.total == 0) "" else "Ready ${s.percent}%"

    // ---- the Today agenda ----

    data class AgendaItem(val key: String, val title: String, val time: String, val day: String, val place: String, val now: Boolean)

    /** "08:30" or "8:30 AM" in the given zone. */
    fun timeText(millis: Long, zone: ZoneId, h24: Boolean): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a", Locale.ENGLISH))

    /** "Today", "Tomorrow" or "Tue 3 Dec". */
    fun dayText(millis: Long, today: LocalDate, zone: ZoneId): String {
        val d = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return when (ChronoUnit.DAYS.between(today, d)) {
            0L -> "Today"; 1L -> "Tomorrow"
            else -> d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
        }
    }

    /**
     * The next [max] things of the trip, from today's date in the trip's zone: first what is left today (and what is on now), else what comes next on
     * later days. Repeating items count once per day; cancelled and finished items are left out. Times are in the trip's zone.
     */
    fun agenda(events: List<com.travelmate.app.data.Event>, extraOf: (Long) -> PlanExtra, nowMillis: Long, zone: ZoneId, h24: Boolean, max: Int = 3, lookAheadDays: Int = 60): List<AgendaItem> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusDays(lookAheadDays.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val occ = PlanLogic.expand(events, extraOf, from, to).filter { PlanLogic.statusOf(it, nowMillis) == PlanStatus.UPCOMING }
        return occ.take(max).map {
            AgendaItem(it.key, it.event.title, timeText(it.startMillis, zone, h24), dayText(it.startMillis, today, zone), it.event.placeName.orEmpty(), PlanLogic.isNow(it, nowMillis))
        }
    }

    // ---- weather (cached text only) ----

    /** "Partly cloudy, 24 to 31 °C" from the saved forecast: today's entry, else the first. "" when nothing is saved. Never fetches. */
    fun weatherLine(days: List<WeatherDay>, today: LocalDate, ageHours: Long): String {
        if (days.isEmpty()) return ""
        val d = days.firstOrNull { it.date == today.toString() } ?: days.first()
        val rain = if (d.rainChance >= 50) ", rain ${d.rainChance}%" else ""
        val old = if (ageHours >= 24) " (saved ${ageHours / 24} day${if (ageHours / 24 == 1L) "" else "s"} ago)" else ""
        return "${WeatherLogic.describe(d.code)}, ${Math.round(d.minC)} to ${Math.round(d.maxC)} °C$rain$old"
    }

    // ---- money ----

    /**
     * "Spent today 45.00 EUR" or, with a budget (home currency, 0 = none), "Spent today 45.00 EUR · 755.00 EUR left of 1,000.00 EUR".
     * [spentTrip] is everything spent under the trip's heading.
     */
    fun moneyLine(spentToday: Double, spentTrip: Double, budget: Double, home: String): String {
        fun m(v: Double) = CurrencyLogic.format(v, home) + " " + home
        val a = "Spent today ${m(spentToday)}"
        if (budget <= 0.0) return a
        val left = budget - spentTrip
        return a + " · " + if (left >= 0) "${m(left)} left of ${m(budget)}" else "${m(-left)} over the ${m(budget)} budget"
    }

    /** The one "Money today" line under the trip hero: only on the trip, and only when the full Money card is not already on Home. */
    fun showMoneyLine(phase: TripPhase, hasTrip: Boolean, moneyCardVisible: Boolean): Boolean = hasTrip && phase == TripPhase.ON && !moneyCardVisible

    /** The text of that line: what was spent (with the budget left), or "Nothing spent yet today". */
    fun moneyLineText(hasExpenses: Boolean, line: String): String = if (hasExpenses) line else "Nothing spent yet"

    /** The budget for the Money line: the heading's budget in home money when there is one, else the old trip-wide budget (0 = none). */
    fun effectiveBudget(headingBudgetHome: Double?, legacy: Double): Double =
        headingBudgetHome?.takeIf { it > 0.0 && it.isFinite() } ?: legacy.takeIf { it > 0.0 && it.isFinite() } ?: 0.0

    /** Share of the budget used, 0..1 (more than 1 is capped); null without a budget. */
    fun budgetFraction(spentTrip: Double, budget: Double): Float? = if (budget <= 0.0) null else (spentTrip / budget).toFloat().coerceIn(0f, 1f)
}
