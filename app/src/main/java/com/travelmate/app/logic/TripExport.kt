package com.travelmate.app.logic

import com.travelmate.app.data.Event
import com.travelmate.app.data.Pin
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What goes in a shared text. The traveller picks; nothing is sent anywhere by the app itself. */
enum class ShareField(val label: String) { SUMMARY("Name, dates and cities"), TRAVELLERS("Travellers"), HOTEL("Hotel"), PLAN("Plan, day by day"), NOTES("Notes") }

/** Turns one trip into text, a PDF page list, a calendar file and the trip-file format. Pure: the screens only pass data in. */
object TripExport {
    private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    fun dateText(d: LocalDate?) = d?.format(dateFmt) ?: ""

    fun datesLine(t: Trip): String = when {
        t.hasDates -> "${dateText(t.startDay)} to ${dateText(t.endDay)} (${t.dayCount} day${if (t.dayCount == 1) "" else "s"})"
        t.dayCount > 0 -> "${t.dayCount} days, dates not set"
        else -> "Dates not set"
    }

    private fun planLines(t: Trip, events: List<Event>): List<Pair<String, List<String>>> {
        val zone = t.zone
        return events.sortedBy { it.timeMillis }.groupBy { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() }.entries.map { (d, list) ->
            val n = if (t.hasDates) " (day ${java.time.temporal.ChronoUnit.DAYS.between(t.startDay, d) + 1})" else ""
            (dateText(d) + n) to list.map { e ->
                val at = Instant.ofEpochMilli(e.timeMillis).atZone(zone).toLocalTime().format(timeFmt)
                "$at  ${e.title}" + (e.placeName?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
            }
        }
    }

    /** Plain text to paste in a message. Only the chosen [fields] are included. Never contains document numbers or expenses. */
    fun shareText(t: Trip, events: List<Event>, hotel: Pin?, fields: Set<ShareField>): String = buildString {
        append(t.name)
        if (ShareField.SUMMARY in fields) {
            append("\n").append(datesLine(t))
            if (t.cities.isNotEmpty()) append("\n").append(t.cities.joinToString(" - "))
        }
        if (ShareField.TRAVELLERS in fields && t.travellers.isNotEmpty()) append("\nTravellers: ").append(t.travellers.joinToString(", "))
        if (ShareField.HOTEL in fields && hotel != null) {
            append("\nHotel: ").append(hotel.name)
            hotel.note.lineSequence().firstOrNull { it.isNotBlank() }?.let { append(", ").append(it) }
        }
        if (ShareField.PLAN in fields) {
            val plan = planLines(t, events)
            if (plan.isNotEmpty()) { append("\n\nPlan"); plan.forEach { (d, ls) -> append("\n").append(d); ls.forEach { append("\n  ").append(it) } } }
        }
        if (ShareField.NOTES in fields && t.notes.isNotBlank()) append("\n\nNotes: ").append(t.notes.trim())
        append("\n\nMade with Travel Buddy")
    }

    /** The pages of the PDF (for TripPdf.write). */
    fun pdfSections(t: Trip, events: List<Event>, hotel: Pin?): List<TripSheet.Section> = buildList {
        add(TripSheet.Section("Trip", buildList {
            add(datesLine(t))
            if (t.cities.isNotEmpty()) add("Cities: " + t.cities.joinToString(", "))
            if (t.country.isNotBlank()) add("Country: " + t.country.uppercase())
            add("Purpose: " + t.purpose.label)
            if (t.travellers.isNotEmpty()) add("Travellers: " + t.travellers.joinToString(", ")) else add("Travellers: ${t.adults} adult${if (t.adults == 1) "" else "s"}" + if (t.children > 0) ", ${t.children} children" else "")
        }))
        if (hotel != null) add(TripSheet.Section("Hotel", listOfNotNull(hotel.name, hotel.note.takeIf { it.isNotBlank() })))
        planLines(t, events).forEach { (d, ls) -> add(TripSheet.Section(d, ls)) }
        if (t.notes.isNotBlank()) add(TripSheet.Section("Notes", t.notes.lines()))
    }

    /** The calendar file of the trip's Plan items (the existing Ics writer). */
    fun ics(events: List<Event>, now: Long = System.currentTimeMillis()): String = Ics.build(events, now)

    /**
     * The trip in the existing trip-file format (docs/TRIPS.md), or null when the trip has no dates (the format needs them) or is longer than
     * the format's 60-day limit. Plan items outside the dates are left out. Reading it back with [TripFile.read] gives a valid trip.
     */
    fun tripFileJson(t: Trip, events: List<Event>, hotel: Pin?): String? {
        if (!t.hasDates || t.dayCount > TripFile.MAX_DAYS) return null
        val zone = t.zone
        val byDay = events.groupBy { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() }
        val days = JSONArray()
        for (d in TripMath.dayList(t)) {
            val items = JSONArray()
            (byDay[d.date] ?: emptyList()).sortedBy { it.timeMillis }.take(TripFile.MAX_ITEMS_PER_DAY).forEach { e ->
                val o = JSONObject().put("time", Instant.ofEpochMilli(e.timeMillis).atZone(zone).toLocalTime().format(timeFmt)).put("kind", "ACTIVITY").put("title", e.title.ifBlank { "Plan item" })
                e.placeName?.takeIf { it.isNotBlank() }?.let { o.put("place", it) }
                if (e.lat != null && e.lon != null) { o.put("lat", e.lat); o.put("lon", e.lon) }
                if (e.notes.isNotBlank()) o.put("notes", e.notes)
                items.put(o)
            }
            days.put(JSONObject().put("date", d.date.toString()).put("title", "Day ${d.number}").put("items", items))
        }
        val o = JSONObject().put("v", 1).put("id", (t.fileId ?: "TRIP-" + t.id).take(64)).put("title", t.name)
            .put("startDay", t.startDay.toString()).put("endDay", t.endDay.toString()).put("tz", zone.id)
            .put("travellers", JSONArray(t.travellers)).put("notes", t.notes).put("days", days)
        if (hotel != null) {
            val h = JSONObject().put("name", hotel.name).put("lat", hotel.lat).put("lon", hotel.lon)
            if (hotel.note.isNotBlank()) h.put("notes", hotel.note)
            o.put("hotel", h)
        }
        return o.toString(2)
    }

    /** A file name safe on every phone: "Vietnam trip" gives "Vietnam-trip". */
    fun fileStem(t: Trip): String = t.name.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').take(40).ifEmpty { "trip" }
}
