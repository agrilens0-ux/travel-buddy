package com.travelmate.app.logic

import com.travelmate.app.data.Event
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * The smart Plan (My plan page): pure logic, no Android. The Plan item itself stays in the `event` table (title, start, notes, place).
 * Everything new about an item (type, end time, reminders, booking, attachments, status, repeat, time zone) lives in a small side record
 * ([PlanExtra]) keyed by the event id, like the trip links, so the database did not change. An item without a record behaves exactly as
 * before: one reminder 15 minutes before, an hour long, upcoming.
 */

enum class PlanType(val key: String, val label: String) {
    FLIGHT("flight", "Flight"), HOTEL("hotel", "Hotel"), MEETING("meeting", "Meeting"), SIGHTSEEING("sight", "Sightseeing"),
    RESTAURANT("food", "Restaurant"), TRANSPORT("transport", "Transport"), OTHER("other", "Other");

    companion object {
        fun of(key: String?): PlanType? = entries.firstOrNull { it.key == key }

        /** A type for an older item that has none, guessed from its title ("Dinner with Raj" is a restaurant). Other when unsure. */
        fun guess(title: String): PlanType {
            val t = title.lowercase()
            fun has(vararg w: String) = w.any { Regex("\\b" + Regex.escape(it) + "\\b").containsMatchIn(t) }
            return when {
                has("flight", "fly", "airport", "boarding") -> FLIGHT
                has("hotel", "check-in", "check in", "checkout", "check-out", "hostel", "resort") -> HOTEL
                t.startsWith("meeting") || has("meeting", "meet", "interview", "conference") -> MEETING
                has("dinner", "lunch", "breakfast", "restaurant", "brunch", "cafe", "coffee") -> RESTAURANT
                has("taxi", "train", "bus", "ferry", "transfer", "pickup", "pick-up", "metro", "car") -> TRANSPORT
                has("visit", "tour", "temple", "museum", "trip to", "day trip", "hike", "beach", "market", "palace") -> SIGHTSEEING
                else -> OTHER
            }
        }
    }
}

enum class PlanStatus(val label: String) { UPCOMING("Upcoming"), COMPLETED("Completed"), CANCELLED("Cancelled") }

enum class RepeatKind(val key: String, val label: String, val days: Int) { NONE("none", "Does not repeat", 0), DAILY("daily", "Every day", 1), WEEKLY("weekly", "Every week", 7) }

/** A repeat rule, not a row per day. [untilDay] is the last day (epoch day, in the item's time zone) it may happen on. */
data class Repeat(val kind: RepeatKind = RepeatKind.NONE, val untilDay: Long = 0L) {
    val active: Boolean get() = kind != RepeatKind.NONE
}

/** A file linked to an item (never copied, never uploaded): the address the phone's file picker gave, and its name. */
data class PlanFile(val uri: String, val name: String)

/** Everything extra about one Plan item. [leads] is minutes before the start, null = the old single 15-minute reminder. */
data class PlanExtra(
    val type: PlanType? = null,
    /** The end, in milliseconds, or 0 for "no end time". For a repeating item only the length (end minus start) is used. */
    val endMillis: Long = 0L,
    val leads: List<Int>? = null,
    val confirmation: String = "",
    /** Documents (ids in the Documents wallet) this item links to. The documents stay where they are. */
    val docIds: List<Long> = emptyList(),
    val files: List<PlanFile> = emptyList(),
    /** What the traveller chose: cancelled or completed. null = decided by the clock. */
    val status: PlanStatus? = null,
    val repeat: Repeat = Repeat(),
    /** Days (epoch day) a repeating item is skipped on. */
    val skipDays: Set<Long> = emptySet(),
    /** The time zone the time was entered in, or "" for the phone's. */
    val tz: String = "",
    /** A "time to leave" alert was asked for, and the moment worked out when it was saved (0 = none). It is an estimate. */
    val leaveAlert: Boolean = false,
    val leaveAtMillis: Long = 0L,
) {
    val zone: ZoneId get() = runCatching { if (tz.isBlank()) ZoneId.systemDefault() else ZoneId.of(tz) }.getOrDefault(ZoneId.systemDefault())
    val effectiveLeads: List<Int> get() = leads ?: listOf(PlanLogic.DEFAULT_LEAD)
    fun typeFor(e: Event): PlanType = type ?: PlanType.guess(e.title)
    /** True when nothing differs from a plain old item (so it need not be stored). */
    val isPlain: Boolean get() = this == PlanExtra()
}

/** One real happening of an item: a single item gives one, a repeating item gives one per day it falls on. */
data class PlanOcc(val event: Event, val extra: PlanExtra, val startMillis: Long, val endMillis: Long, val index: Int) {
    val id: Long get() = event.id
    val key: String get() = "${event.id}@$startMillis"
    val repeats: Boolean get() = extra.repeat.active
}

object PlanLogic {
    const val DEFAULT_LEAD = 15

    /** True when something in the "More options" fold of the plan form is already set, so the fold opens by itself and nothing is hidden. */
    fun hasMoreOptions(repeats: Boolean, leads: List<Int>, confirmation: String, hasDocsOrFiles: Boolean, notes: String, leaveAlert: Boolean): Boolean =
        repeats || leads.sorted() != listOf(DEFAULT_LEAD) || confirmation.isNotBlank() || hasDocsOrFiles || notes.isNotBlank() || leaveAlert

    /**
     * A time box was just tapped ([fresh]) and characters were added after the suggested time ("21:00" became "21:001530"): keep only what was
     * typed. Deleting, or editing in the middle of the text, is left alone.
     */
    fun typedOverSuggestion(old: String, new: String, fresh: Boolean): String =
        if (fresh && old.isNotEmpty() && new.length > old.length && new.startsWith(old)) new.substring(old.length) else new

    /** Four typed digits become a clock time: "1430" gives "14:30". Anything else is left as typed. */
    fun autoColon(text: String): String = if (text.length == 4 && text.all { it.isDigit() }) text.substring(0, 2) + ":" + text.substring(2) else text

    /**
     * The date and start time a NEW activity opens with: the next full hour on the clock of [zone] (the clock the form shows), so a trip in
     * another country is not given the phone's time. [wanted] is the day the traveller was looking at: another day than today starts at 09:00.
     */
    fun defaultStart(now: Instant, zone: ZoneId, wanted: LocalDate? = null): Pair<LocalDate, LocalTime> {
        val next = now.atZone(zone).plusHours(1).truncatedTo(java.time.temporal.ChronoUnit.HOURS)
        val today = now.atZone(zone).toLocalDate()
        return if (wanted == null || wanted <= today) next.toLocalDate() to next.toLocalTime() else wanted to LocalTime.of(9, 0)
    }
    const val MAX_LEADS = 5
    const val MAX_OCCURRENCES = 400
    /** Without an end time an item counts as finished an hour after it starts. */
    const val DEFAULT_LENGTH_MIN = 60

    /** The lengths offered as quick buttons. */
    val DURATIONS = listOf(30, 60, 90, 120, 180)
    /** The reminders offered as buttons, in minutes before. */
    val LEAD_CHOICES = listOf(0, 15, 30, 45, 60, 180, 1440, 2880)

    // ---- times ----

    private fun localDate(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** The length (milliseconds) of an item: its end minus start, or 0 when it has no end. */
    fun lengthMillis(startMillis: Long, extra: PlanExtra): Long = if (extra.endMillis > startMillis) extra.endMillis - startMillis else 0L

    /**
     * The starts of an item that fall in [fromMillis, toMillis). A single item gives its own start. A repeating one keeps its LOCAL time of day in
     * the item's own zone (so "09:00 every day" stays 09:00 across a clock change) and never gives more than [MAX_OCCURRENCES] starts.
     */
    fun starts(firstMillis: Long, extra: PlanExtra, fromMillis: Long, toMillis: Long): List<Long> {
        val r = extra.repeat
        if (!r.active) return if (firstMillis in fromMillis until toMillis) listOf(firstMillis) else emptyList()
        val zone = extra.zone
        val first = Instant.ofEpochMilli(firstMillis).atZone(zone)
        val date0 = first.toLocalDate(); val time = first.toLocalTime()
        val step = r.kind.days.toLong()
        val lastDay = LocalDate.ofEpochDay(maxOf(r.untilDay, date0.toEpochDay()))
        val capDay = date0.plusDays(step * (MAX_OCCURRENCES - 1))
        val end = if (capDay.isBefore(lastDay)) capDay else lastDay
        // jump close to the window instead of walking from the first day
        val fromDate = localDate(fromMillis, zone)
        var k = if (fromDate.isAfter(date0)) maxOf(0L, ChronoUnit.DAYS.between(date0, fromDate) / step - 1) else 0L
        val out = ArrayList<Long>()
        while (true) {
            val d = date0.plusDays(k * step)
            if (d.isAfter(end)) break
            val ms = d.atTime(time).atZone(zone).toInstant().toEpochMilli()
            if (ms >= toMillis) break
            if (ms >= fromMillis && d.toEpochDay() !in extra.skipDays) out += ms
            k++
        }
        return out
    }

    /** True when [occMillis] is one of the starts of this item (used when a reminder fires, so a repeat is checked against its rule). */
    fun isOccurrence(firstMillis: Long, extra: PlanExtra, occMillis: Long): Boolean =
        starts(firstMillis, extra, occMillis, occMillis + 1).isNotEmpty() || (occMillis == firstMillis)

    /** Every happening in the window, in time order. Cancelled-by-skip days are left out; a cancelled item is kept (it shows struck through). */
    fun expand(events: List<Event>, extraOf: (Long) -> PlanExtra, fromMillis: Long, toMillis: Long): List<PlanOcc> {
        val out = ArrayList<PlanOcc>()
        for (e in events) {
            val x = extraOf(e.id)
            val len = lengthMillis(e.timeMillis, x)
            starts(e.timeMillis, x, fromMillis, toMillis).forEachIndexed { i, s -> out += PlanOcc(e, x, s, if (len > 0) s + len else 0L, i) }
            // an item whose time began before the window but is still going on (a long hotel stay) is not repeated here: keep it simple
        }
        return out.sortedWith(compareBy({ it.startMillis }, { it.event.id }))
    }

    /** The next [count] starts of an item that are not yet over (used to schedule reminders). */
    fun nextStarts(firstMillis: Long, extra: PlanExtra, nowMillis: Long, count: Int = 4): List<Long> {
        val r = extra.repeat
        if (!r.active) return if (firstMillis > nowMillis) listOf(firstMillis) else emptyList()
        val horizon = nowMillis + 800L * 86_400_000L
        return starts(firstMillis, extra, nowMillis, horizon).take(count)
    }

    // ---- status ----

    fun statusOf(o: PlanOcc, nowMillis: Long): PlanStatus {
        val x = o.extra
        if (x.status == PlanStatus.CANCELLED) return PlanStatus.CANCELLED
        if (!o.repeats && x.status == PlanStatus.COMPLETED) return PlanStatus.COMPLETED
        val end = if (o.endMillis > 0) o.endMillis else o.startMillis + DEFAULT_LENGTH_MIN * 60_000L
        return if (end < nowMillis) PlanStatus.COMPLETED else PlanStatus.UPCOMING
    }

    /** True when it is on now (started, not over, not cancelled). */
    fun isNow(o: PlanOcc, nowMillis: Long): Boolean = statusOf(o, nowMillis) == PlanStatus.UPCOMING && o.startMillis <= nowMillis

    // ---- reminders ----

    /**
     * The moments reminders should fire for one start, one per lead, in time order. A lead already past is dropped, but when every lead is
     * past and the item has not begun, the shortest one fires after [minDelayMillis] (the old rule: an item starting in 5 minutes still gets its reminder).
     * Each is the START minus the lead in absolute milliseconds, so it lands on the right instant in any zone and across a clock change.
     */
    fun reminderTimes(startMillis: Long, leads: List<Int>, nowMillis: Long, minDelayMillis: Long = 5_000L, allowImmediate: Boolean = true): List<Pair<Int, Long>> {
        if (startMillis <= nowMillis) return emptyList()
        val all = leads.filter { it >= 0 }.distinct().sortedDescending().map { it to startMillis - it * 60_000L }
        val future = all.filter { it.second > nowMillis }
        if (future.isNotEmpty()) return future.sortedBy { it.second }
        // a restart or re-check must not fire a reminder again that already went off: only a fresh save may fire "now"
        if (!allowImmediate) return emptyList()
        val shortest = all.lastOrNull() ?: return emptyList()
        return listOf(shortest.first to nowMillis + minDelayMillis)
    }

    fun leadLabel(minutes: Int): String = when {
        minutes <= 0 -> "At start"
        minutes % 1440 == 0 -> "${minutes / 1440} day${if (minutes / 1440 == 1) "" else "s"} before"
        minutes % 60 == 0 -> "${minutes / 60} hr${if (minutes / 60 == 1) "" else "s"} before"
        minutes > 60 -> "${minutes / 60} h ${minutes % 60} min before"
        else -> "$minutes min before"
    }

    /** "3 hrs" / "30 min" / "1 day" for the small reminder chip on a card. */
    fun leadShort(minutes: Int): String = when {
        minutes <= 0 -> "at start"
        minutes % 1440 == 0 -> "${minutes / 1440} day${if (minutes / 1440 == 1) "" else "s"} before"
        minutes % 60 == 0 -> "${minutes / 60} hr${if (minutes / 60 == 1) "" else "s"} before"
        else -> "$minutes min before"
    }

    fun leadsSummary(leads: List<Int>): String = when (leads.size) {
        0 -> "No reminder"
        1 -> leadShort(leads[0])
        else -> "${leads.size} reminders"
    }

    /** A custom reminder typed as a number and a unit, in minutes; null when it is not 1 minute to 30 days. */
    fun customLead(amount: String, unit: String): Int? {
        val n = amount.trim().toIntOrNull() ?: return null
        val m = when (unit) { "days" -> n.toLong() * 1440; "hours" -> n.toLong() * 60; else -> n.toLong() }
        return if (m in 1..(30L * 1440)) m.toInt() else null
    }

    /** The reminder list with [lead] added or removed, sorted from the longest, at most [MAX_LEADS]. */
    fun toggleLead(leads: List<Int>, lead: Int): List<Int> =
        if (lead in leads) leads - lead else if (leads.size >= MAX_LEADS) leads else (leads + lead).sortedDescending()

    fun durationLabel(minutes: Long): String = when {
        minutes <= 0 -> ""
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0L -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }

    // ---- days and weeks ----

    fun groupByDay(occs: List<PlanOcc>, zone: ZoneId): Map<LocalDate, List<PlanOcc>> =
        occs.groupBy { localDate(it.startMillis, zone) }.toSortedMap()

    /** The seven days (Monday first by default) of the week that holds [day]. */
    fun weekDays(day: LocalDate, first: DayOfWeek = DayOfWeek.MONDAY): List<LocalDate> {
        val back = ((day.dayOfWeek.value - first.value) + 7) % 7
        val start = day.minusDays(back.toLong())
        return (0..6).map { start.plusDays(it.toLong()) }
    }

    /** The days to offer as chips: the trip's days when it has dates, else today and the days after it, plus any day that has an item. */
    fun chipDays(tripDays: List<LocalDate>, itemDays: Collection<LocalDate>, today: LocalDate, window: Int = 14): List<LocalDate> =
        if (tripDays.isNotEmpty()) tripDays else ((0 until window).map { today.plusDays(it.toLong()) } + itemDays).distinct().sorted()

    /** The start and end of one calendar day in [zone], in milliseconds (DST days are 23 or 25 hours long). */
    fun dayBounds(day: LocalDate, zone: ZoneId): Pair<Long, Long> =
        day.atStartOfDay(zone).toInstant().toEpochMilli() to day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    // ---- time zone ----

    /**
     * The zone a trip's times are shown in: the trip's own, else the single zone of its country when the country has just one, else the phone's.
     * [countryZones] are the zones of the trip's country.
     */
    fun destinationZone(tripTz: String, countryZones: List<String>, phone: ZoneId): ZoneId {
        runCatching { if (tripTz.isNotBlank()) return ZoneId.of(tripTz) }
        return countryZones.singleOrNull()?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: phone
    }

    /** "UTC+7" or "UTC+5:30" for a zone at an instant. */
    fun offsetText(zone: ZoneId, at: Instant): String {
        val s = zone.rules.getOffset(at).totalSeconds
        val a = Math.abs(s); val h = a / 3600; val m = a % 3600 / 60
        return "UTC" + (if (s < 0) "-" else "+") + h + (if (m != 0) ":" + m.toString().padStart(2, '0') else "")
    }

    /** True when the two zones show the same clock at that instant. */
    fun sameClock(a: ZoneId, b: ZoneId, at: Instant): Boolean = a.rules.getOffset(at) == b.rules.getOffset(at)

    // ---- the side record on disk ----

    fun toJson(x: PlanExtra): JSONObject = JSONObject().apply {
        x.type?.let { put("ty", it.key) }
        if (x.endMillis > 0) put("end", x.endMillis)
        x.leads?.let { put("ld", JSONArray(it)) }
        if (x.confirmation.isNotBlank()) put("cf", x.confirmation)
        if (x.docIds.isNotEmpty()) put("dc", JSONArray(x.docIds))
        if (x.files.isNotEmpty()) put("fl", JSONArray(x.files.map { JSONObject().put("u", it.uri).put("n", it.name) }))
        x.status?.let { put("st", it.name) }
        if (x.repeat.active) put("rp", JSONObject().put("k", x.repeat.kind.key).put("u", x.repeat.untilDay))
        if (x.skipDays.isNotEmpty()) put("sk", JSONArray(x.skipDays.sorted()))
        if (x.tz.isNotBlank()) put("tz", x.tz)
        if (x.leaveAlert) put("la", true)
        if (x.leaveAtMillis > 0) put("lt", x.leaveAtMillis)
    }

    fun fromJson(o: JSONObject): PlanExtra {
        fun longs(a: JSONArray?) = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optLong(it, Long.MIN_VALUE).takeIf { v -> v != Long.MIN_VALUE } }
        val rp = o.optJSONObject("rp")
        val fl = o.optJSONArray("fl")
        return PlanExtra(
            type = PlanType.of(o.optString("ty", "").ifEmpty { null }),
            endMillis = o.optLong("end", 0L),
            leads = o.optJSONArray("ld")?.let { a -> (0 until a.length()).map { a.optInt(it, 15) }.filter { it >= 0 }.distinct().take(MAX_LEADS) },
            confirmation = o.optString("cf", ""),
            docIds = longs(o.optJSONArray("dc")),
            files = (0 until (fl?.length() ?: 0)).mapNotNull { i -> fl!!.optJSONObject(i)?.let { f -> f.optString("u", "").takeIf { it.isNotEmpty() }?.let { PlanFile(it, f.optString("n", "File")) } } },
            status = o.optString("st", "").let { s -> PlanStatus.entries.firstOrNull { it.name == s && it != PlanStatus.UPCOMING } },
            repeat = rp?.let { r -> Repeat(RepeatKind.entries.firstOrNull { it.key == r.optString("k") } ?: RepeatKind.NONE, r.optLong("u", 0L)) } ?: Repeat(),
            skipDays = longs(o.optJSONArray("sk")).toSet(),
            tz = o.optString("tz", ""),
            leaveAlert = o.optBoolean("la", false),
            leaveAtMillis = o.optLong("lt", 0L),
        )
    }

    fun mapToJson(m: Map<Long, PlanExtra>): String = JSONObject().also { o -> m.forEach { (id, x) -> if (!x.isPlain) o.put(id.toString(), toJson(x)) } }.toString()

    fun mapFromJson(s: String?): Map<Long, PlanExtra> {
        val o = runCatching { JSONObject(s ?: return emptyMap()) }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<Long, PlanExtra>()
        o.keys().forEach { k -> k.toLongOrNull()?.let { id -> o.optJSONObject(k)?.let { out[id] = fromJson(it) } } }
        return out
    }

    // ---- checking the form ----

    /** A plain problem with the new item, or null when it is fine. */
    fun problem(title: String, startMillis: Long?, endMillis: Long?, repeat: Repeat, nowMillis: Long, firstDay: LocalDate?): String? = when {
        title.isBlank() -> "Say what the plan is."
        startMillis == null -> "Use a time like 14:30 or 2:30 pm."
        endMillis != null && endMillis <= startMillis -> "The end must be after the start."
        repeat.active && firstDay != null && repeat.untilDay < firstDay.toEpochDay() -> "The repeat must end on or after the first day."
        repeat.active && firstDay != null && repeat.untilDay - firstDay.toEpochDay() > 366 -> "A repeat can run for at most one year."
        else -> null
    }
}
