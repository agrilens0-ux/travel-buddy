package com.travelmate.app.logic

import com.travelmate.app.data.DocumentItem
import com.travelmate.app.data.EmergencyContact
import com.travelmate.app.data.Event
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The content of a one-page-per-topic trip sheet you can print or keep as a PDF: where you stay, your plans, emergency numbers, document list. */
object TripSheet {
    data class Section(val title: String, val lines: List<String>)

    data class Hotel(val name: String, val address: String, val phone: String)

    private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    /**
     * Passport and document numbers are left out on purpose: a printed sheet is easy to lose. Only type, name and expiry appear.
     * Past plans are left out. [noteLines] ruled lines are added at the end for handwriting.
     */
    fun sections(
        countryName: String?, hotel: Hotel, events: List<Event>, docs: List<DocumentItem>, contacts: List<EmergencyContact>,
        emergency: List<EmergencyNumber>, now: Long, zone: ZoneId = ZoneId.systemDefault(), noteLines: Int = 10,
    ): List<Section> {
        val out = ArrayList<Section>()
        if (hotel.name.isNotBlank() || hotel.address.isNotBlank() || hotel.phone.isNotBlank())
            out += Section("Where I am staying", listOf(hotel.name, hotel.address, if (hotel.phone.isNotBlank()) "Phone: ${hotel.phone}" else "").filter { it.isNotBlank() })

        val upcoming = events.filter { it.timeMillis >= now - 3_600_000L }.sortedBy { it.timeMillis }
        if (upcoming.isNotEmpty()) {
            val lines = ArrayList<String>()
            var lastDay: LocalDate? = null
            upcoming.forEach { e ->
                val z = Instant.ofEpochMilli(e.timeMillis).atZone(zone)
                if (z.toLocalDate() != lastDay) { lines += z.format(dayFmt); lastDay = z.toLocalDate() }
                lines += "  ${z.format(timeFmt)}  ${e.title}" + if (e.notes.isNotBlank()) " (${e.notes.trim().replace('\n', ' ').take(80)})" else ""
            }
            out += Section("My plans", lines)
        }

        out += Section("Emergency numbers" + (countryName?.let { " ($it)" } ?: ""), emergency.map { "${it.label}: ${it.number}" })

        if (contacts.isNotEmpty()) out += Section("My emergency contacts", contacts.map { "${it.name}: ${it.phone}" + if (it.note.isNotBlank()) " (${it.note})" else "" })

        val today = LocalDate.now(zone)
        if (docs.isNotEmpty()) out += Section("My documents (numbers not printed)", docs.sortedBy { it.expiryDay ?: Long.MAX_VALUE }.map { d ->
            "${d.type}: ${d.title}" + (d.expiryDay?.let { ", expires ${LocalDate.ofEpochDay(it)}" + if (it < today.toEpochDay()) " (EXPIRED)" else "" } ?: "")
        })

        out += Section("Notes", List(noteLines) { "________________________________________________________________" })
        return out
    }

    /** Breaks [text] into lines of at most [width] characters, at spaces where possible. Very long words are cut. */
    fun wrap(text: String, width: Int): List<String> {
        if (text.isEmpty()) return listOf("")
        val out = ArrayList<String>()
        text.split('\n').forEach { para ->
            var line = StringBuilder()
            para.split(' ').forEach { w0 ->
                var w = w0
                while (w.length > width) { if (line.isNotEmpty()) { out += line.toString(); line = StringBuilder() }; out += w.take(width); w = w.drop(width) }
                if (line.isEmpty()) line.append(w) else if (line.length + 1 + w.length <= width) line.append(' ').append(w) else { out += line.toString(); line = StringBuilder(w) }
            }
            out += line.toString()
        }
        return out
    }
}
