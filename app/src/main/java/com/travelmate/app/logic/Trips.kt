package com.travelmate.app.logic

import com.travelmate.app.data.DocumentItem
import com.travelmate.app.data.Event
import com.travelmate.app.data.PackingItem
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * The Trip core: ONE trip model, and pure functions that connect the existing data (Plan items, documents, packing,
 * expenses, notes, the hotel place) to a trip by its id, without copying that data. See docs/TRIP-MODEL.md.
 * Nothing here touches Android, so every function is unit-tested.
 */

enum class TripPurpose(val label: String) {
    LEISURE("Leisure"), BUSINESS("Business"), FAMILY("Family");
    companion object { fun of(s: String?): TripPurpose = entries.firstOrNull { it.name.equals(s, true) || it.label.equals(s, true) } ?: LEISURE }
}

enum class TripSource { MANUAL, IMPORTED, PLANNER;
    companion object { fun of(s: String?): TripSource = entries.firstOrNull { it.name.equals(s, true) } ?: MANUAL }
}

/** Where a trip is in time. ARCHIVED wins over the dates. */
/** Where the traveller is in the trip story: decides the ONE obvious action on the Trip tab. */
enum class TripPhase { NONE, BEFORE, ON, AFTER }

enum class TripSection(val label: String) { ACTIVE("Active"), UPCOMING("Upcoming"), PAST("Past"), ARCHIVED("Archived") }

/**
 * One trip. Only plain, non-sensitive facts: no passport or ticket numbers, no expense amounts (those stay in Documents and Money).
 * [startDay] and [endDay] may both be null (a planner trip with only a day count, [plannedDays]).
 */
data class Trip(
    val id: String,
    val name: String,
    /** Two-letter country code, lower case, or "". */
    val country: String = "",
    val cities: List<String> = emptyList(),
    val startDay: LocalDate? = null,
    val endDay: LocalDate? = null,
    /** Length of a trip that has no dates yet. Ignored when the dates are set. */
    val plannedDays: Int = 0,
    /** Names of the people travelling. */
    val travellers: List<String> = emptyList(),
    val adults: Int = 1,
    val children: Int = 0,
    val purpose: TripPurpose = TripPurpose.LEISURE,
    /** The id of a saved hotel place (a Pin), or null. */
    val hotelPinId: Long? = null,
    val archived: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val source: TripSource = TripSource.MANUAL,
    val notes: String = "",
    /** The expense heading (ledger) that belongs to this trip, in the Money section. "" = none yet. */
    val ledger: String = "",
    /** The id of the imported trip file (TripFileStore) this trip came from, or null. */
    val fileId: String? = null,
    /** Time zone id of the destination, or "" for the phone's own. */
    val tz: String = "",
    /** Plan items this trip created itself (planner or import). Deleting the trip removes exactly these. */
    val ownedEvents: List<Long> = emptyList(),
) {
    val hasDates: Boolean get() = startDay != null && endDay != null && !endDay.isBefore(startDay)
    val dayCount: Int get() = if (hasDates) (ChronoUnit.DAYS.between(startDay, endDay) + 1).toInt() else plannedDays.coerceAtLeast(0)
    val zone: ZoneId get() = runCatching { if (tz.isBlank()) ZoneId.systemDefault() else ZoneId.of(tz) }.getOrDefault(ZoneId.systemDefault())
    val travellerCount: Int get() = if (travellers.isNotEmpty()) maxOf(travellers.size, adults + children) else (adults + children).coerceAtLeast(1)
}

/** One day of a trip: [number] is 1-based, [date] is null for a trip with no dates. */
data class TripDay(val number: Int, val date: LocalDate?)

/** A check of "am I ready", from any source. [group] is a heading such as "Documents" or "Offline preparation". */
data class ReadyCheck(val key: String, val title: String, val ok: Boolean, val group: String = "General", val detail: String = "")
data class ReadySummary(val done: Int, val total: Int) {
    val percent: Int get() = if (total == 0) 0 else done * 100 / total
}

/** What a readiness check may look at. [input] is the data the existing Ready page gathers (language packs, maps, passport...). */
data class ReadinessContext(val trip: Trip, val today: LocalDate, val input: ReadinessInput?)

fun interface ReadinessCheck { fun evaluate(ctx: ReadinessContext): List<ReadyCheck> }

/**
 * The pluggable list of checks behind "Trip readiness %". The default check wraps today's [Readiness.evaluate]. The Ready-to-go work
 * adds its own with [register]; the dashboard and the Ready page then show the same number.
 */
object TripReadiness {
    private val extra = java.util.concurrent.CopyOnWriteArrayList<ReadinessCheck>()
    private val legacy = ReadinessCheck { c ->
        c.input?.let { Readiness.evaluate(it) }.orEmpty().map { ReadyCheck("legacy:" + it.title, it.title, it.ok, "General", it.detail) }
    }
    /** When true (the start value) the existing eight checks are part of the list. The Ready-to-go work sets it to false once its own checks cover them. */
    @Volatile var useLegacy = true
    /** Adds a check to the list. Checks with the same [ReadyCheck.key] count once. */
    fun register(check: ReadinessCheck) { extra.add(check) }
    fun clearRegistered() { extra.clear(); useLegacy = true }
    fun run(ctx: ReadinessContext): List<ReadyCheck> =
        ((if (useLegacy) listOf(legacy) else emptyList()) + extra).flatMap { runCatching { it.evaluate(ctx) }.getOrDefault(emptyList()) }
            .distinctBy { it.key }
    fun summary(checks: List<ReadyCheck>) = ReadySummary(checks.count { it.ok }, checks.size)
}

/** What links a piece of existing data to a trip. The data itself is never copied. */
enum class LinkKind(val key: String) { EVENT("event"), DOC("doc"), PACKING("pack"), NOTE("note"), PLACE("place") }

/** (kind, id) to trip id. Immutable: every change returns a new set. */
class TripLinks(private val map: Map<String, String> = emptyMap()) {
    private fun k(kind: LinkKind, id: Long) = "${kind.key}:$id"
    fun tripOf(kind: LinkKind, id: Long): String? = map[k(kind, id)]
    fun with(kind: LinkKind, id: Long, tripId: String) = TripLinks(map + (k(kind, id) to tripId))
    fun without(kind: LinkKind, id: Long) = TripLinks(map - k(kind, id))
    fun withoutTrip(tripId: String) = TripLinks(map.filterValues { it != tripId })
    fun idsOf(kind: LinkKind, tripId: String): Set<Long> =
        map.entries.filter { it.value == tripId && it.key.startsWith(kind.key + ":") }.mapNotNull { it.key.substringAfter(':').toLongOrNull() }.toSet()
    fun size() = map.size
    fun toJson(): JSONObject = JSONObject().also { o -> map.forEach { (a, b) -> o.put(a, b) } }
    companion object {
        fun fromJson(o: JSONObject?): TripLinks {
            if (o == null) return TripLinks()
            val m = LinkedHashMap<String, String>()
            for (key in o.keys()) { val v = o.optString(key, ""); if (v.isNotEmpty()) m[key] = v }
            return TripLinks(m)
        }
    }
}

/** The next thing in the plan: [daysAway] is whole calendar days from today; [when] is the words ("Today", "Tomorrow", "In 7 days"). */
data class NextActivity(val event: Event, val daysAway: Long, val whenText: String)

object TripMath {
    // ---- JSON (the settings-backed store) ----

    fun toJson(t: Trip): JSONObject = JSONObject()
        .put("id", t.id).put("name", t.name).put("country", t.country).put("cities", JSONArray(t.cities))
        .put("start", t.startDay?.toString() ?: JSONObject.NULL).put("end", t.endDay?.toString() ?: JSONObject.NULL).put("days", t.plannedDays)
        .put("travellers", JSONArray(t.travellers)).put("adults", t.adults).put("children", t.children)
        .put("purpose", t.purpose.name).put("hotel", t.hotelPinId ?: JSONObject.NULL).put("archived", t.archived)
        .put("created", t.createdAt).put("updated", t.updatedAt).put("source", t.source.name).put("notes", t.notes)
        .put("ledger", t.ledger).put("file", t.fileId ?: JSONObject.NULL).put("tz", t.tz).put("owned", JSONArray(t.ownedEvents))

    fun fromJson(o: JSONObject): Trip? = try {
        val id = o.getString("id"); val name = o.optString("name", "").ifBlank { "My trip" }
        fun strs(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).trim().ifEmpty { null } } } ?: emptyList()
        fun day(k: String) = if (o.isNull(k)) null else runCatching { LocalDate.parse(o.getString(k)) }.getOrNull()
        Trip(
            id, name, o.optString("country", ""), strs("cities"), day("start"), day("end"), o.optInt("days", 0), strs("travellers"),
            o.optInt("adults", 1).coerceIn(0, 99), o.optInt("children", 0).coerceIn(0, 99), TripPurpose.of(o.optString("purpose")),
            if (o.isNull("hotel")) null else o.optLong("hotel"), o.optBoolean("archived"), o.optLong("created"), o.optLong("updated"),
            TripSource.of(o.optString("source")), o.optString("notes", ""), o.optString("ledger", ""),
            if (o.isNull("file")) null else o.optString("file").ifEmpty { null }, o.optString("tz", ""),
            o.optJSONArray("owned")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optLong(i, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE } } } ?: emptyList(),
        )
    } catch (e: Exception) { null }

    fun listToJson(l: List<Trip>): String = JSONArray().also { a -> l.forEach { a.put(toJson(it)) } }.toString()
    fun listFromJson(s: String?): List<Trip> = try {
        val a = JSONArray(s ?: "[]"); (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { fromJson(it) } }   // one damaged entry must not hide the others
    } catch (e: Exception) { emptyList() }

    // ---- time ----

    /** Day 1..N with dates (dates are null when the trip has none). */
    fun dayList(t: Trip): List<TripDay> =
        (1..t.dayCount).map { TripDay(it, if (t.hasDates) t.startDay!!.plusDays((it - 1).toLong()) else null) }

    /** 1-based number of today's day, or null when today is outside the trip (or it has no dates). */
    fun currentDay(t: Trip, today: LocalDate): Int? =
        if (!t.hasDates || today.isBefore(t.startDay) || today.isAfter(t.endDay)) null else (ChronoUnit.DAYS.between(t.startDay, today) + 1).toInt()

    fun section(t: Trip, today: LocalDate): TripSection = when {
        t.archived -> TripSection.ARCHIVED
        !t.hasDates -> TripSection.UPCOMING
        today.isAfter(t.endDay) -> TripSection.PAST
        today.isBefore(t.startDay) -> TripSection.UPCOMING
        else -> TripSection.ACTIVE
    }

    /** No trip = NONE; dates in the future or none = BEFORE; today inside the dates = ON; after the last day = AFTER. */
    fun phase(t: Trip?, today: LocalDate): TripPhase = when {
        t == null -> TripPhase.NONE
        !t.hasDates -> TripPhase.BEFORE
        today.isAfter(t.endDay) -> TripPhase.AFTER
        today.isBefore(t.startDay) -> TripPhase.BEFORE
        else -> TripPhase.ON
    }

    /** "Starts in 12 days", "Starts tomorrow", "Day 2 of 7", "Ended", "No dates yet". */
    fun statusText(t: Trip, today: LocalDate): String {
        if (!t.hasDates) return "No dates yet"
        val d = ChronoUnit.DAYS.between(today, t.startDay)
        return when {
            d > 1 -> "Starts in $d days"
            d == 1L -> "Starts tomorrow"
            today.isAfter(t.endDay) -> "Ended"
            else -> "Day ${currentDay(t, today)} of ${t.dayCount}"
        }
    }

    /** Active first, then upcoming (soonest first), then past (latest first), then archived. Within the same bucket, newest created first for ties. */
    fun sorted(trips: List<Trip>, today: LocalDate): List<Trip> = trips.sortedWith(
        compareBy<Trip> { section(it, today).ordinal }
            .thenBy { when (section(it, today)) { TripSection.PAST, TripSection.ARCHIVED -> -(it.startDay?.toEpochDay() ?: 0L); else -> it.startDay?.toEpochDay() ?: Long.MAX_VALUE } }
            .thenByDescending { it.createdAt },
    )

    /** The trip to show when none is chosen: the one running now, else the soonest upcoming one, else null. Archived trips are never picked. */
    fun defaultActive(trips: List<Trip>, today: LocalDate): Trip? =
        sorted(trips.filter { !it.archived }, today).firstOrNull { section(it, today).let { s -> s == TripSection.ACTIVE || s == TripSection.UPCOMING } }

    /** The trip the dashboard shows: the chosen one if it exists and is not archived, else [defaultActive]. */
    fun effectiveActive(trips: List<Trip>, activeId: String?, today: LocalDate): Trip? =
        trips.firstOrNull { it.id == activeId && !it.archived } ?: defaultActive(trips, today)

    // ---- what belongs to a trip (links) ----

    private fun dayRange(t: Trip): LongRange? =
        if (!t.hasDates) null else t.startDay!!.atStartOfDay(t.zone).toInstant().toEpochMilli() until t.endDay!!.plusDays(1).atStartOfDay(t.zone).toInstant().toEpochMilli()

    /**
     * The Plan items of a trip: linked to it, or (when not linked to another trip) inside its dates. Sorted by time.
     * A Plan item linked to a different trip never shows here, even inside the dates.
     */
    fun eventsFor(t: Trip, events: List<Event>, links: TripLinks): List<Event> {
        val range = dayRange(t)
        return events.filter { e ->
            val owner = links.tripOf(LinkKind.EVENT, e.id)
            owner == t.id || (owner == null && range != null && e.timeMillis in range)
        }.sortedBy { it.timeMillis }
    }

    /** The Plan items on one calendar day of the trip. */
    fun eventsOnDay(events: List<Event>, day: LocalDate, zone: ZoneId): List<Event> =
        events.filter { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() == day }.sortedBy { it.timeMillis }

    /** Documents of a trip: linked to it, plus documents not linked to any trip (a passport belongs to every trip). Trash is ignored. */
    fun documentsFor(t: Trip, docs: List<DocumentItem>, links: TripLinks): List<DocumentItem> =
        docs.filter { it.deletedAt == null && links.tripOf(LinkKind.DOC, it.id).let { o -> o == null || o == t.id } }

    /** Packing items of the trip's list ("pack" kind). Linked to this trip, or not linked and this is the active trip. */
    fun packingFor(t: Trip, items: List<PackingItem>, links: TripLinks, activeId: String?): List<PackingItem> =
        items.filter { it.kind == Packing.PACK && links.tripOf(LinkKind.PACKING, it.id).let { o -> o == t.id || (o == null && t.id == activeId) } }

    fun packingProgress(items: List<PackingItem>): Pair<Int, Int> = Packing.progress(items)

    /**
     * The next Plan item that has not started (up to 30 minutes ago counts as "starting now"). With [extraOf] the smart-plan facts count: a
     * cancelled or finished item is never "next", and a repeating item gives its next real occurrence (the returned event carries that time).
     */
    fun nextActivity(events: List<Event>, nowMillis: Long, zone: ZoneId, extraOf: ((Long) -> PlanExtra)? = null): NextActivity? {
        val from = nowMillis - 30 * 60_000L
        val e: Event = if (extraOf == null) events.filter { it.timeMillis >= from }.minByOrNull { it.timeMillis } ?: return null
        else events.mapNotNull { ev ->
            val x = extraOf(ev.id)
            if (x.status != null) null else PlanLogic.nextStarts(ev.timeMillis, x, from - 1, 1).firstOrNull()?.let { ev.copy(timeMillis = it) }
        }.minByOrNull { it.timeMillis } ?: return null
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(today, Instant.ofEpochMilli(e.timeMillis).atZone(zone).toLocalDate())
        val text = HomePlan.countdown((e.timeMillis - nowMillis) / 60_000L, days)
        return NextActivity(e, days, text)
    }

    // ---- the expense heading ----

    /** A name for the trip's expense heading that no other trip already uses ("Vietnam", else "Vietnam 2"), at most [Ledgers.MAX_LEN] characters. */
    fun ledgerName(t: Trip, otherTripLedgers: Collection<String>): String {
        val base = Ledgers.clean(t.name) ?: "Trip"
        val taken = otherTripLedgers.map { it.lowercase() }.toSet() + setOf(Ledgers.DEFAULT.lowercase(), Ledgers.BUSINESS.lowercase())
        if (base.lowercase() !in taken) return base
        var n = 2
        while (true) {
            val suffix = " $n"
            val c = base.take(Ledgers.MAX_LEN - suffix.length).trim() + suffix
            if (c.lowercase() !in taken) return c
            n++
        }
    }

    // ---- making trips ----

    /** A copy for "Duplicate": new id, "(copy)" name, not archived, nothing linked and nothing owned, no ledger yet. Dates move with [shiftDays]. */
    fun duplicate(t: Trip, newId: String, now: Long, shiftDays: Long = 0): Trip = t.copy(
        id = newId, name = (t.name + " (copy)").take(80), archived = false, createdAt = now, updatedAt = now, source = TripSource.MANUAL, fileId = null,
        ledger = "", ownedEvents = emptyList(),
        startDay = t.startDay?.plusDays(shiftDays), endDay = t.endDay?.plusDays(shiftDays),
    )

    /** A trip from an imported trip file. [existing] (same file id) keeps its id, ledger, archive state and own links. */
    fun fromShared(s: SharedTrip, pinId: Long?, ownedEvents: List<Long>, existing: Trip?, newId: String, now: Long): Trip {
        val base = existing ?: Trip(id = newId, name = s.title, createdAt = now)
        return base.copy(
            name = s.title, startDay = s.startDay, endDay = s.endDay, travellers = s.travellers, adults = s.travellers.size.coerceAtLeast(1),
            hotelPinId = pinId, notes = s.notes, source = TripSource.IMPORTED, fileId = s.id, tz = s.tz, updatedAt = now,
            ownedEvents = emptyList(),   // an imported trip's Plan items are removed by the import's own delete (TripImporter)
        )
    }

    /** A trip from the Explore planner. Dates may be null (then [days] is the length). */
    fun fromPlanner(name: String, country: String, cities: List<String>, start: LocalDate?, end: LocalDate?, days: Int,
                    adults: Int, children: Int, travellerNames: List<String>, purpose: String, newId: String, now: Long): Trip =
        Trip(
            id = newId, name = name.trim().take(80).ifEmpty { "My trip" }, country = country.lowercase(), cities = cities.map { it.trim() }.filter { it.isNotEmpty() },
            startDay = start, endDay = end.takeIf { start != null }, plannedDays = days, travellers = travellerNames, adults = adults, children = children,
            purpose = TripPurpose.of(purpose), createdAt = now, updatedAt = now, source = TripSource.PLANNER,
        )

    /** One Plan item per planned day that has a date: at 09:00, the stops in the notes (the same shape as "Add to my Plan" in the planner). */
    fun plannerEvents(tripName: String, days: List<PlanBuilder.PlanDay>, zone: ZoneId): List<Event> =
        days.mapIndexedNotNull { i, d ->
            val date = d.date ?: return@mapIndexedNotNull null
            Event(
                title = "$tripName day ${i + 1}: ${d.title}",
                timeMillis = date.atTime(LocalTime.of(9, 0)).atZone(zone).toInstant().toEpochMilli(),
                notes = d.stops.joinToString("\n") { s -> "${s.time}: ${s.text}" + if (s.note.isNotBlank()) " (${s.note})" else "" },
            )
        }

    /** Why a form should not be saved, or null when it is fine. Plain words. */
    fun problem(name: String, start: LocalDate?, end: LocalDate?): String? = when {
        name.isBlank() -> "Give the trip a name."
        (start == null) != (end == null) -> "Set both the first and the last day, or neither."
        start != null && end != null && end.isBefore(start) -> "The last day is before the first day."
        start != null && end != null && ChronoUnit.DAYS.between(start, end) > 365 -> "A trip can be at most a year long."
        else -> null
    }

    fun namesFromText(text: String): List<String> = text.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(20)

    /** "10 - 16 December 2026" (same month), "28 Dec 2026 - 3 Jan 2027" (otherwise), "7 days" when there are no dates. */
    fun rangeText(t: Trip): String {
        if (!t.hasDates) return if (t.dayCount > 0) "${t.dayCount} days, dates not set" else "Dates not set"
        val s = t.startDay!!; val e = t.endDay!!
        val month = java.time.format.DateTimeFormatter.ofPattern("MMMM", java.util.Locale.ENGLISH); val mon = java.time.format.DateTimeFormatter.ofPattern("MMM", java.util.Locale.ENGLISH)
        return when {
            s == e -> "${s.dayOfMonth} ${s.format(month)} ${s.year}"
            s.year == e.year && s.month == e.month -> "${s.dayOfMonth} - ${e.dayOfMonth} ${s.format(month)} ${s.year}"
            s.year == e.year -> "${s.dayOfMonth} ${s.format(mon)} - ${e.dayOfMonth} ${e.format(mon)} ${s.year}"
            else -> "${s.dayOfMonth} ${s.format(mon)} ${s.year} - ${e.dayOfMonth} ${e.format(mon)} ${e.year}"
        }
    }

    /** Cities as one line for the hero card: "Mumbai, Hanoi". */
    fun citiesLine(t: Trip): String = t.cities.joinToString(", ")
}
