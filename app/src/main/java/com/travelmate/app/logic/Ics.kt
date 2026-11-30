package com.travelmate.app.logic

import com.travelmate.app.data.Event
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Turns plans into an iCalendar (.ics) file that Google Calendar, Outlook and Apple Calendar can import. */
object Ics {
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    // a lone carriage return would also end a line in some calendar apps, so every kind of line break becomes "\n" text
    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\r\n", "\\n").replace("\r", "\\n").replace("\n", "\\n").replace(";", "\\;").replace(",", "\\,")

    /** Lines longer than 75 characters are folded onto the next line, which starts with a space. */
    private fun fold(line: String): String {
        if (line.length <= 75) return line
        // never cut between the two halves of an emoji (a surrogate pair): move the cut one step earlier
        var end = 75; if (line[end].isLowSurrogate()) end--
        val sb = StringBuilder(line.substring(0, end))
        var i = end
        while (i < line.length) { var e = minOf(i + 74, line.length); if (e < line.length && line[e].isLowSurrogate()) e--; sb.append("\r\n ").append(line, i, e); i = e }
        return sb.toString()
    }

    /**
     * The smart Plan as a calendar: real end times (else [defaultMinutes]), the place, every reminder as its own alarm, the activity type as a
     * category, and a repeating item as one entry per day it falls on (so each lands on the right local time across a clock change).
     * Cancelled items are left out. Booking numbers and attachments are never written. Times are in UTC.
     */
    fun buildPlan(occs: List<PlanOcc>, now: Long = System.currentTimeMillis(), defaultMinutes: Long = 60): String = buildString {
        append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//TravelMate//Plan//EN\r\nCALSCALE:GREGORIAN\r\n")
        occs.filter { it.extra.status != PlanStatus.CANCELLED }.sortedWith(compareBy({ it.startMillis }, { it.id })).forEach { o ->
            val e = o.event
            val start = Instant.ofEpochMilli(o.startMillis)
            val end = if (o.endMillis > o.startMillis) Instant.ofEpochMilli(o.endMillis) else start.plusSeconds(defaultMinutes * 60)
            append("BEGIN:VEVENT\r\n")
            append("UID:travelmate-${e.id}-${o.startMillis}@travelmate.local\r\n")
            append("DTSTAMP:").append(stamp.format(Instant.ofEpochMilli(now))).append("\r\n")
            append("DTSTART:").append(stamp.format(start)).append("\r\n")
            append("DTEND:").append(stamp.format(end)).append("\r\n")
            append(fold("SUMMARY:" + esc(e.title))).append("\r\n")
            if (e.notes.isNotBlank()) append(fold("DESCRIPTION:" + esc(e.notes))).append("\r\n")
            if (!e.placeName.isNullOrBlank()) append(fold("LOCATION:" + esc(e.placeName))).append("\r\n")
            if (e.lat != null && e.lon != null) append("GEO:").append(String.format(Locale.US, "%.6f;%.6f", e.lat, e.lon)).append("\r\n")
            append("CATEGORIES:").append(esc(o.extra.typeFor(e).label)).append("\r\n")
            val leads = o.extra.effectiveLeads
            leads.forEach { m -> append("BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:Reminder\r\nTRIGGER:-PT${m}M\r\nEND:VALARM\r\n") }
            append("END:VEVENT\r\n")
        }
        append("END:VCALENDAR\r\n")
    }

    /** Each plan lasts [minutes] minutes and has an alert 15 minutes before. Times are written in UTC, so they land correctly in any time zone. */
    fun build(events: List<Event>, now: Long = System.currentTimeMillis(), minutes: Long = 60): String = buildString {
        append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//TravelMate//Plan//EN\r\nCALSCALE:GREGORIAN\r\n")
        events.sortedBy { it.timeMillis }.forEach { e ->
            val start = Instant.ofEpochMilli(e.timeMillis)
            append("BEGIN:VEVENT\r\n")
            append("UID:travelmate-${e.id}-${e.timeMillis}@travelmate.local\r\n")
            append("DTSTAMP:").append(stamp.format(Instant.ofEpochMilli(now))).append("\r\n")
            append("DTSTART:").append(stamp.format(start)).append("\r\n")
            append("DTEND:").append(stamp.format(start.plusSeconds(minutes * 60))).append("\r\n")
            append(fold("SUMMARY:" + esc(e.title))).append("\r\n")
            if (e.notes.isNotBlank()) append(fold("DESCRIPTION:" + esc(e.notes))).append("\r\n")
            if (!e.placeName.isNullOrBlank()) append(fold("LOCATION:" + esc(e.placeName))).append("\r\n")
            if (e.lat != null && e.lon != null) append("GEO:").append(String.format(Locale.US, "%.6f;%.6f", e.lat, e.lon)).append("\r\n")
            append("BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:Reminder\r\nTRIGGER:-PT15M\r\nEND:VALARM\r\n")
            append("END:VEVENT\r\n")
        }
        append("END:VCALENDAR\r\n")
    }
}
