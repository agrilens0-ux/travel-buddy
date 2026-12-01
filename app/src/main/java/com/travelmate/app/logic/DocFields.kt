package com.travelmate.app.logic

import com.travelmate.app.data.DocumentItem
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.json.JSONObject

/**
 * The wallet's pure rules: which extra fields each kind of document has, how they are stored, masking, checks, search and the
 * per-trip filter. No Android here, so all of it is unit tested.
 *
 * Storage (no database change): the extra fields live as one JSON line at the start of the document's existing `notes` column,
 * followed by the traveller's own notes. The column is inside the encrypted database, so the fields are encrypted the same way,
 * travel in the encrypted backup, and are erased by `wipeReal`. The main number of a document stays in the `number` column.
 */
object DocFields {
    enum class Kind { TEXT, DATE, TIME, PHONE, DAYS }

    data class Field(val key: String, val label: String, val kind: Kind = Kind.TEXT, val hint: String = "")

    /**
     * One kind of document. [type] is what is stored in the database. [numberLabel] names the main number (masked on screen);
     * null = this kind has no number. [expiryLabel] names the date saved in the expiry column (it drives reminders); null = none.
     * [everyTrip] = the default for "For every trip" (a passport); false = "For this trip" (a ticket).
     */
    data class Spec(
        val type: String, val label: String, val numberLabel: String?, val fields: List<Field>,
        val expiryLabel: String?, val everyTrip: Boolean,
    )

    val SPECS: List<Spec> = listOf(
        Spec("Passport", "Passport", "Passport number", listOf(
            Field("nationality", "Nationality"), Field("issuedBy", "Issuing country"), Field("issued", "Issue date", Kind.DATE, "2019-03-15"),
        ), "Expiry date", true),
        Spec("Visa", "Visa", "Visa number", listOf(
            Field("country", "Country"), Field("entry", "Entry type", hint = "Single, double or multiple"),
            Field("from", "Valid from", Kind.DATE, "2026-12-01"), Field("stay", "Permitted stay (days)", Kind.DAYS),
        ), "Valid to", true),
        Spec("Ticket", "Flight ticket", "Booking reference (PNR)", listOf(
            Field("airline", "Airline"), Field("flight", "Flight number", hint = "AI 302"), Field("terminal", "Terminal"),
            Field("depDate", "Departure date", Kind.DATE, "2026-12-10"), Field("depTime", "Departure time", Kind.TIME, "14:35"),
            Field("arrDate", "Arrival date", Kind.DATE, "2026-12-10"), Field("arrTime", "Arrival time", Kind.TIME, "18:20"),
        ), null, false),
        Spec("Hotel booking", "Hotel booking", "Confirmation number", listOf(
            Field("hotel", "Hotel"), Field("address", "Address"),
            Field("checkIn", "Check-in", Kind.DATE, "2026-12-10"), Field("checkOut", "Check-out", Kind.DATE, "2026-12-16"),
        ), null, false),
        Spec("Insurance", "Insurance", "Policy number", listOf(
            Field("insurer", "Insurer"), Field("from", "Coverage from", Kind.DATE, "2026-12-01"), Field("phone", "Emergency phone", Kind.PHONE),
        ), "Coverage ends", true),
        Spec("ID card", "ID card", "ID number", emptyList(), "Expiry date", true),
        Spec("Loyalty card", "Loyalty card", "Membership number", listOf(Field("programme", "Programme")), "Expiry date", true),
        Spec("Other", "Other", "Reference (optional)", emptyList(), "Expiry date (optional)", false),
    )

    val TYPES: List<String> = SPECS.map { it.type }

    /** Older versions saved hotel scans as "Hotel"; any unknown name becomes "Other". */
    fun normalType(t: String?): String = when {
        t == null -> "Other"
        t == "Hotel" -> "Hotel booking"
        t in TYPES -> t
        else -> "Other"
    }

    fun spec(type: String): Spec = SPECS.firstOrNull { it.type == type } ?: SPECS.last()

    fun label(type: String): String = spec(type).label

    fun defaultEveryTrip(type: String): Boolean = spec(type).everyTrip

    // ---- storage -----------------------------------------------------------------------------------------------------

    private const val MARK = "⁣tm1"        // an invisible separator plus a version tag, never typed by a person

    data class Parsed(val fields: Map<String, String>, val notes: String)

    /** Packs the fields (blank ones dropped) and the traveller's notes into the one stored text. */
    fun encode(fields: Map<String, String>, notes: String): String {
        val clean = fields.filterValues { it.isNotBlank() }.mapValues { it.value.trim() }
        if (clean.isEmpty()) return notes
        val o = JSONObject(); clean.toSortedMap().forEach { (k, v) -> o.put(k, v) }
        return MARK + o.toString() + "\n" + notes
    }

    /** Reads the stored text back. Text without the tag (an older document) is all notes and has no fields. */
    fun decode(stored: String): Parsed {
        if (!stored.startsWith(MARK)) return Parsed(emptyMap(), stored)
        val nl = stored.indexOf('\n')
        val json = if (nl < 0) stored.substring(MARK.length) else stored.substring(MARK.length, nl)
        val notes = if (nl < 0) "" else stored.substring(nl + 1)
        val f = runCatching { JSONObject(json).let { o -> o.keys().asSequence().associateWith { k -> o.optString(k) } } }.getOrNull() ?: return Parsed(emptyMap(), notes)
        return Parsed(f, notes)
    }

    fun fieldsOf(d: DocumentItem): Map<String, String> = decode(d.notes).fields
    fun notesOf(d: DocumentItem): String = decode(d.notes).notes

    // ---- masking -----------------------------------------------------------------------------------------------------

    /** Shows only the last 4 characters. A number of 4 or fewer is hidden completely so nothing leaks. */
    fun mask(number: String): String {
        val n = number.trim()
        if (n.isEmpty()) return ""
        return if (n.length <= 4) "••••" else "•••• " + n.takeLast(4)
    }

    /** How long a revealed number stays visible. */
    const val REVEAL_MS = 8_000L
    /** How long a copied number stays on the clipboard before the app clears it. */
    const val CLIPBOARD_MS = 30_000L

    // ---- checks ------------------------------------------------------------------------------------------------------

    /** What is wrong with the form, in plain words; empty = fine. [expiryText] is the typed date for the expiry column. */
    fun validate(type: String, title: String, fields: Map<String, String>, expiryText: String): List<String> {
        val out = ArrayList<String>()
        val sp = spec(type)
        if (title.isBlank()) out += "Give the document a name."
        if (expiryText.isNotBlank() && ExpiryLogic.parseDate(expiryText) == null) out += "${sp.expiryLabel ?: "Date"}: not understood. Use 2029-03-15 or 15/03/2029."
        for (f in sp.fields) {
            val v = fields[f.key]?.trim().orEmpty()
            if (v.isEmpty()) continue
            when (f.kind) {
                Kind.DATE -> if (ExpiryLogic.parseDate(v) == null) out += "${f.label}: not understood. Use 2029-03-15 or 15/03/2029."
                Kind.TIME -> if (!Regex("""([01]?\d|2[0-3]):[0-5]\d""").matches(v)) out += "${f.label}: use 24-hour time like 14:35."
                Kind.DAYS -> if (v.toIntOrNull()?.let { it in 1..3650 } != true) out += "${f.label}: use a whole number of days."
                Kind.PHONE -> if (!Regex("""\+?[0-9 ()\-]{5,20}""").matches(v)) out += "${f.label}: use digits, spaces and + only."
                Kind.TEXT -> {}
            }
        }
        fun d(k: String) = fields[k]?.let { ExpiryLogic.parseDate(it) }
        val exp = ExpiryLogic.parseDate(expiryText)
        if (type == "Passport" && d("issued") != null && exp != null && d("issued")!! >= exp) out += "The issue date must be before the expiry date."
        if (type == "Visa" && d("from") != null && exp != null && d("from")!! > exp) out += "Valid from must not be after valid to."
        if (type == "Insurance" && d("from") != null && exp != null && d("from")!! > exp) out += "Coverage must start before it ends."
        if (type == "Hotel booking" && d("checkIn") != null && d("checkOut") != null && d("checkOut")!! < d("checkIn")!!) out += "Check-out must not be before check-in."
        if (type == "Ticket" && d("depDate") != null && d("arrDate") != null && d("arrDate")!! < d("depDate")!!) out += "Arrival must not be before departure."
        return out
    }

    // ---- passport against the trip -----------------------------------------------------------------------------------

    enum class Level { NONE, OK, CHECK, EXPIRES_IN_TRIP }

    data class PassportCheck(val level: Level, val text: String)

    /** The flag margin in months. This is NOT a legal rule: it only decides when the app says "check the destination's rule". */
    const val MARGIN_MONTHS = 6

    /**
     * Passport expiry against the trip dates. There is no universal six-month rule, so this only compares dates and, when the expiry is
     * close to the trip, tells the traveller plainly to check the destination's own rule. Entry rules are not stored in the app.
     */
    fun passportVsTrip(expiryDay: Long?, tripStart: LocalDate?, tripEnd: LocalDate?, margin: Int = MARGIN_MONTHS): PassportCheck {
        if (expiryDay == null) return PassportCheck(Level.NONE, "No expiry date saved.")
        val exp = LocalDate.ofEpochDay(expiryDay)
        val rule = "Many countries require 3-6 months of validity: check the destination's rule."
        if (tripEnd == null) return PassportCheck(Level.NONE, "Expires ${ExpiryLogic.format(expiryDay)}. $rule")
        if (!exp.isAfter(tripEnd)) return PassportCheck(Level.EXPIRES_IN_TRIP, "Expires ${ExpiryLogic.format(expiryDay)}, before your trip ends on $tripEnd. You cannot travel home on it.")
        val gap = ChronoUnit.MONTHS.between(tripEnd, exp).toInt()
        val within = tripEnd.plusMonths(margin.toLong()).isAfter(exp)
        val rel = if (gap <= 0) "less than a month after your trip ends" else "about $gap month${if (gap == 1) "" else "s"} after your trip ends"
        return if (within) PassportCheck(Level.CHECK, "Expires ${ExpiryLogic.format(expiryDay)}, $rel. $rule")
        else PassportCheck(Level.OK, "Expires ${ExpiryLogic.format(expiryDay)}, $rel. $rule")
    }

    /** Text for a reminder about this passport and trip, or null when nothing needs saying. */
    fun passportTripAlert(d: DocumentItem, trip: Trip, today: LocalDate): String? {
        if (d.type != "Passport" || d.deletedAt != null || trip.archived) return null
        val end = trip.endDay ?: return null
        if (end.isBefore(today)) return null
        val c = passportVsTrip(d.expiryDay, trip.startDay, end)
        return if (c.level == Level.CHECK || c.level == Level.EXPIRES_IN_TRIP) "${d.title}: ${c.text}" else null
    }

    // ---- search, filter ----------------------------------------------------------------------------------------------

    /**
     * Matches on the title, traveller, category, notes, the non-secret extra fields and the last digits of the number.
     * A typed number only matches the END of the stored number (what you see masked), never the middle.
     */
    fun matches(d: DocumentItem, query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        val p = decode(d.notes)
        val hay = listOf(d.title, d.holder, d.type, label(d.type), p.notes) + p.fields.values
        if (hay.any { it.lowercase().contains(q) }) return true
        val digits = d.number.replace(" ", "").lowercase()
        val qq = q.replace(" ", "")
        return qq.length in 2..4 && digits.isNotEmpty() && digits.endsWith(qq)
    }

    fun search(docs: List<DocumentItem>, query: String) = docs.filter { matches(it, query) }

    /** Names for the traveller chips: the trip's travellers first, then anyone who owns a document. No duplicates (ignoring case). */
    fun travellerNames(docs: List<DocumentItem>, trip: Trip?): List<String> {
        val seen = LinkedHashMap<String, String>()
        (trip?.travellers.orEmpty() + docs.map { it.holder }).map { it.trim() }.filter { it.isNotEmpty() }.forEach { seen.putIfAbsent(it.lowercase(), it) }
        return seen.values.toList()
    }

    fun byTraveller(docs: List<DocumentItem>, name: String?): List<DocumentItem> =
        if (name == null) docs else docs.filter { it.holder.trim().equals(name, ignoreCase = true) }

    /** "For this trip" documents of [trip] plus the ones for every trip (see [TripMath.documentsFor]). */
    fun forTrip(trip: Trip?, docs: List<DocumentItem>, links: TripLinks): List<DocumentItem> =
        if (trip == null) docs.filter { it.deletedAt == null } else TripMath.documentsFor(trip, docs, links)

    /** Is this document tied to ONE trip (true) or to every trip (false)? */
    fun isThisTripOnly(d: DocumentItem, links: TripLinks): Boolean = links.tripOf(LinkKind.DOC, d.id) != null

    /** The date worth showing under a ticket or hotel booking, as text, or "" when none. */
    fun whenText(d: DocumentItem): String {
        val f = fieldsOf(d)
        return when (d.type) {
            "Ticket" -> listOfNotNull(f["depDate"], f["depTime"]).joinToString(" ")
            "Hotel booking" -> if (f["checkIn"] != null || f["checkOut"] != null) "${f["checkIn"] ?: "?"} to ${f["checkOut"] ?: "?"}" else ""
            else -> ""
        }
    }
}
