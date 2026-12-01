package com.travelmate.app.logic

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class SharedKind(val label: String) {
    FLIGHT("Flight"), STAY("Stay"), TRANSFER("Transfer"), DINING("Dining"), ACTIVITY("Activity"), NOTE("Note");
    companion object { fun of(s: String): SharedKind = values().firstOrNull { it.name.equals(s.trim(), ignoreCase = true) } ?: NOTE }
}

data class SharedHotel(val name: String, val address: String, val phone: String, val lat: Double?, val lon: Double?, val notes: String)
data class SharedContact(val role: String, val name: String, val phone: String)
data class SharedItem(
    /** null = no set time (shown first; the Plan gets it at 09:00). */
    val time: LocalTime?, val kind: SharedKind, val title: String, val place: String,
    val lat: Double?, val lon: Double?, val notes: String, val confirmation: String, val contactIndex: Int?,
)
data class SharedDay(val date: LocalDate, val title: String, val items: List<SharedItem>)

/** One trip sent by a travel agent, friend or family member. [packageText] is the trip file text it was read from (kept so it can be shown again). */
data class SharedTrip(
    val id: String, val title: String, val client: String,
    val startDay: LocalDate, val endDay: LocalDate, val tz: String,
    val travellers: List<String>, val hotel: SharedHotel?, val contacts: List<SharedContact>, val days: List<SharedDay>, val notes: String,
    val packageText: String = "",
) {
    val zone: ZoneId get() = runCatching { ZoneId.of(tz) }.getOrDefault(ZoneId.of("Asia/Kolkata"))
    fun contactFor(item: SharedItem): SharedContact? = item.contactIndex?.let { contacts.getOrNull(it) }
    fun driver(): SharedContact? = contacts.firstOrNull { it.role.contains("driver", ignoreCase = true) }
}

/** What happened when a trip file was read. Plain-English [message] is safe to show. */
sealed class TripCheck(val message: String) {
    data class Valid(val trip: SharedTrip) : TripCheck("Trip file read.")
    data class Malformed(val why: String = "") : TripCheck(
        "That does not look like a trip file. Please paste the whole text or choose the trip file." + if (why.isEmpty()) "" else " ($why)")
    object TooOld : TripCheck("This trip finished a while ago, so it was not added.")
}

typealias TripImportResult = TripCheck

/** Day-count words shown on the trip screen. */
sealed class TripStatus(val text: String) {
    class Upcoming(val days: Long) : TripStatus(if (days == 1L) "Starts tomorrow" else "$days days to go")
    class Running(val day: Int, val of: Int) : TripStatus("Day $day of $of")
    object Done : TripStatus("Trip completed")
}

object TripFile {
    /** Old packaged files start with this. The text after it is the trip, encoded; any trailing signature part is ignored. */
    const val PREFIX = "XPT1-"
    const val MAX_PAYLOAD_BYTES = 200 * 1024
    const val MAX_PACKAGE_CHARS = 300 * 1024
    const val MAX_DAYS = 60
    const val MAX_TRIP_DAYS = 365L
    const val MAX_ITEMS_PER_DAY = 60
    const val MAX_CONTACTS = 20
    /** A trip that ended more than this many days ago is refused. */
    const val OLD_AFTER_DAYS = 30L
    private const val MAX_TEXT = 4000

    private val B64U_DEC get() = java.util.Base64.getUrlDecoder()

    /** Reads a trip from plain trip-file JSON, or from an old "XPT1-..." package. Never throws. */
    fun read(text: String, today: LocalDate = LocalDate.now()): TripCheck = try {
        check(text, today)
    } catch (e: Throwable) {
        TripCheck.Malformed()
    }

    private fun check(raw: String, today: LocalDate): TripCheck {
        if (raw.length > MAX_PACKAGE_CHARS * 2) return TripCheck.Malformed("too big")
        val trimmed = raw.trim().removePrefix("﻿").trim()
        val json: String
        val code: String
        if (trimmed.startsWith("{")) {
            if (trimmed.toByteArray(Charsets.UTF_8).size > MAX_PAYLOAD_BYTES) return TripCheck.Malformed("too big")
            json = trimmed; code = trimmed
        } else {
            code = trimmed.filterNot { it.isWhitespace() }
            if (code.length > MAX_PACKAGE_CHARS) return TripCheck.Malformed("too big")
            if (!code.startsWith(PREFIX)) return TripCheck.Malformed()
            val parts = code.substring(PREFIX.length).split('.')
            if (parts.isEmpty() || parts.size > 2 || parts[0].isEmpty()) return TripCheck.Malformed()
            val payload = B64U_DEC.decode(parts[0])
            if (payload.size > MAX_PAYLOAD_BYTES) return TripCheck.Malformed("too big")
            json = String(payload, Charsets.UTF_8)
        }
        val trip = when (val r = parse(json)) {
            is Parsed.Bad -> return TripCheck.Malformed(r.why)
            is Parsed.Ok -> r.trip.copy(packageText = code)
        }
        if (ChronoUnit.DAYS.between(trip.endDay, today) > OLD_AFTER_DAYS) return TripCheck.TooOld
        return TripCheck.Valid(trip)
    }

    /** Finds a trip inside a longer text (a message around a code, or a pasted file) and reads it. Never throws. */
    fun readFromText(text: String, today: LocalDate = LocalDate.now()): TripCheck = try {
        extract(text, today)
    } catch (e: Throwable) { TripCheck.Malformed() }

    private fun extract(text: String, today: LocalDate): TripCheck {
        var first: TripCheck? = null
        // 1) plain JSON: the first balanced { ... } block that reads as a trip
        var from = text.indexOf('{')
        var tries = 0
        while (from >= 0 && tries < 5) {
            val end = balancedEnd(text, from)
            if (end > from) {
                val r = read(text.substring(from, end + 1), today)
                if (r is TripCheck.Valid || r is TripCheck.TooOld) return r
                if (first == null) first = r
            }
            from = text.indexOf('{', from + 1); tries++
        }
        // 2) an old XPT1- package, possibly with words around it
        val at = text.indexOf(PREFIX)
        if (at >= 0) {
            val tokens = text.substring(at).split(Regex("\\s+")).filter { it.isNotEmpty() }
            val ok = Regex("[A-Za-z0-9_\\-.]+")
            val run = ArrayList<String>()
            for (t in tokens) { if (ok.matches(t)) run += t else break }
            // Trailing words of the message can look like code, so drop them one by one until it reads.
            var n = run.size
            var k = 0
            while (n >= 1 && k < 12) {
                val r = read(run.take(n).joinToString(""), today)
                if (r is TripCheck.Valid || r is TripCheck.TooOld) return r
                if (first == null) first = r
                n--; k++
            }
        }
        return first ?: TripCheck.Malformed()
    }

    /** Index of the } that closes the { at [start], or -1. Quotes and escapes are respected. */
    private fun balancedEnd(s: String, start: Int): Int {
        var depth = 0; var inStr = false; var esc = false
        for (i in start until s.length) {
            val c = s[i]
            if (inStr) { if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false; continue }
            when (c) { '"' -> inStr = true; '{' -> depth++; '}' -> { depth--; if (depth == 0) return i } }
        }
        return -1
    }

    // ---- reading the JSON ----

    internal sealed class Parsed { class Ok(val trip: SharedTrip) : Parsed(); class Bad(val why: String) : Parsed() }

    private fun str(o: JSONObject, k: String): String {
        val v = o.opt(k)
        return if (v is String) v.trim().take(MAX_TEXT) else if (v is Number || v is Boolean) v.toString() else ""
    }

    private fun num(o: JSONObject, k: String, lo: Double, hi: Double): Double? {
        val v = o.opt(k)
        val d = when (v) { is Number -> v.toDouble(); is String -> v.trim().toDoubleOrNull(); else -> null } ?: return null
        return if (d.isNaN() || d < lo || d > hi) null else d
    }
    private fun lat(o: JSONObject) = num(o, "lat", -90.0, 90.0)
    private fun lon(o: JSONObject) = num(o, "lon", -180.0, 180.0)

    private fun date(s: String): LocalDate? = runCatching { LocalDate.parse(s.trim()) }.getOrNull()
    private fun time(s: String): LocalTime? = runCatching { LocalTime.parse(s.trim()) }.getOrNull()

    internal fun parse(json: String): Parsed {
        val o = try { JSONObject(json) } catch (e: Exception) { return Parsed.Bad("not readable") }
        if (o.optInt("v", -1) != 1) return Parsed.Bad("unknown version")
        val id = str(o, "id").take(64)
        if (id.isEmpty()) return Parsed.Bad("no trip id")
        val title = str(o, "title")
        if (title.isEmpty()) return Parsed.Bad("no title")
        val start = date(str(o, "startDay")) ?: return Parsed.Bad("bad start day")
        val end = date(str(o, "endDay")) ?: return Parsed.Bad("bad end day")
        if (end.isBefore(start)) return Parsed.Bad("end day is before start day")
        // a trip file is a real trip: a span of centuries would make every day list, PDF and reminder run for ever
        if (ChronoUnit.DAYS.between(start, end) > MAX_TRIP_DAYS) return Parsed.Bad("longer than $MAX_TRIP_DAYS days")
        if (start.year !in 1970..2200 || end.year !in 1970..2200) return Parsed.Bad("dates out of range")
        val tz = str(o, "tz").ifEmpty { "Asia/Kolkata" }
        if (runCatching { ZoneId.of(tz) }.isFailure) return Parsed.Bad("unknown time zone")

        val travellers = (o.optJSONArray("travellers") ?: JSONArray()).let { a ->
            (0 until a.length()).mapNotNull { (a.opt(it) as? String)?.trim()?.take(120)?.ifEmpty { null } }
        }
        val hotel = o.optJSONObject("hotel")?.let { h ->
            val name = str(h, "name")
            if (name.isEmpty()) null else SharedHotel(name, str(h, "address"), str(h, "phone"), lat(h), lon(h), str(h, "notes"))
        }
        val ca = o.optJSONArray("contacts") ?: JSONArray()
        if (ca.length() > MAX_CONTACTS) return Parsed.Bad("too many contacts")
        // Keep positions: a bad contact becomes an empty slot so contactIndex numbers still line up.
        val contacts = (0 until ca.length()).map { i ->
            val c = ca.optJSONObject(i)
            if (c == null) SharedContact("", "", "") else SharedContact(str(c, "role"), str(c, "name"), str(c, "phone"))
        }
        val da = o.optJSONArray("days") ?: return Parsed.Bad("no days")
        if (da.length() > MAX_DAYS) return Parsed.Bad("more than $MAX_DAYS days")
        val days = ArrayList<SharedDay>()
        for (i in 0 until da.length()) {
            val d = da.optJSONObject(i) ?: return Parsed.Bad("day ${i + 1} is damaged")
            val dd = date(str(d, "date"))?.takeIf { x -> x.year in 1970..2200 } ?: return Parsed.Bad("day ${i + 1} has a bad date")
            val ia = d.optJSONArray("items") ?: JSONArray()
            if (ia.length() > MAX_ITEMS_PER_DAY) return Parsed.Bad("too many items on day ${i + 1}")
            val items = ArrayList<SharedItem>()
            for (j in 0 until ia.length()) {
                val it = ia.optJSONObject(j) ?: continue
                val t = str(it, "title")
                if (t.isEmpty()) continue
                val ts = str(it, "time")
                val ci = (it.opt("contactIndex") as? Number)?.toInt()?.takeIf { x -> x in contacts.indices }
                items += SharedItem(time(ts), SharedKind.of(str(it, "kind")), t, str(it, "place"), lat(it), lon(it), str(it, "notes"), str(it, "confirmation"), ci)
            }
            days += SharedDay(dd, str(d, "title"), items.sortedBy { x -> x.time ?: LocalTime.MIN })
        }
        days.sortBy { it.date }
        return Parsed.Ok(SharedTrip(id, title, str(o, "client"), start, end, tz, travellers, hotel, contacts, days, str(o, "notes")))
    }

    // ---- day counts ----

    fun status(trip: SharedTrip, today: LocalDate): TripStatus = when {
        today.isBefore(trip.startDay) -> TripStatus.Upcoming(ChronoUnit.DAYS.between(today, trip.startDay))
        today.isAfter(trip.endDay) -> TripStatus.Done
        else -> TripStatus.Running((ChronoUnit.DAYS.between(trip.startDay, today) + 1).toInt(), (ChronoUnit.DAYS.between(trip.startDay, trip.endDay) + 1).toInt())
    }

    /** Index of the day to open: today's, else the first one still to come, else null. */
    fun focusDay(trip: SharedTrip, today: LocalDate): Int? =
        trip.days.indexOfFirst { it.date == today }.takeIf { it >= 0 } ?: trip.days.indexOfFirst { it.date.isAfter(today) }.takeIf { it >= 0 }

    // ---- Plan events ----

    data class PlanEvent(val title: String, val timeMillis: Long, val notes: String, val placeName: String?, val lat: Double?, val lon: Double?)

    /** The Plan items an import creates: one per dated item. An item with no time goes at 09:00. Times are in the trip's own time zone. */
    fun planEvents(trip: SharedTrip): List<PlanEvent> = trip.days.flatMap { day ->
        day.items.map { it ->
            val ms = day.date.atTime(it.time ?: LocalTime.of(9, 0)).atZone(trip.zone).toInstant().toEpochMilli()
            val notes = buildList {
                add("${trip.title}${if (day.title.isNotEmpty()) " · " + day.title else ""}")
                if (it.place.isNotEmpty()) add("Place: ${it.place}")
                if (it.confirmation.isNotEmpty()) add("Confirmation: ${it.confirmation}")
                trip.contactFor(it)?.let { c -> add("Contact: ${c.name} ${c.phone}".trim()) }
                if (it.notes.isNotEmpty()) add(it.notes)
            }.joinToString("\n")
            PlanEvent(it.title, ms, notes, it.place.ifEmpty { null }, if (it.lon != null) it.lat else null, if (it.lat != null) it.lon else null)
        }
    }

    /** "geo:" link for Directions. */
    fun geoUri(lat: Double, lon: Double, label: String): String = "geo:$lat,$lon?q=$lat,$lon(${label.replace("(", " ").replace(")", " ").replace("&", " ").replace("#", " ").replace(" ", "%20")})"

    fun whatsAppDigits(phone: String): String = phone.filter { it.isDigit() }
}
