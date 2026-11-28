package com.travelmate.app.logic

import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/** Searching, day headings and export for the saved conversation. */
object ChatLog {
    data class Line(val mine: Boolean, val big: String, val small: String, val time: Long)

    /** Every word typed must appear in either language of the line. Blank search matches everything. */
    fun matches(query: String, line: Line): Boolean {
        val words = plain(query.trim()).split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val big = plain(line.big); val small = plain(line.small)
        return words.all { w -> big.contains(w) || small.contains(w) }
    }

    /** Lower case without accents, so "xin chao" finds "Xin chào" and "ga tau" finds "ga tàu" (the keyboard often has no accents). */
    private fun plain(s: String): String =
        java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "").replace('đ', 'd')

    fun day(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** "Today", "Yesterday" or the date. */
    fun dayLabel(d: LocalDate, today: LocalDate, fmt: DateFormat): String = when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> fmt.format(Date(d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()))
    }

    /** Plain text, oldest first: "[10:32] Them: ..." and "[10:33] Me: ...", with the translation on the next line. */
    fun export(lines: List<Line>, dateFmt: DateFormat, timeFmt: DateFormat): String = buildString {
        var last: String? = null
        lines.sortedBy { it.time }.forEach { l ->
            val d = dateFmt.format(Date(l.time))
            if (d != last) { if (last != null) append("\n"); append(d).append("\n"); last = d }
            append("[").append(timeFmt.format(Date(l.time))).append("] ").append(if (l.mine) "Me" else "Them").append(": ").append(l.big.replace("\n", " ")).append("\n")
            if (l.small.isNotBlank()) append("    ").append(l.small.replace("\n", " ")).append("\n")
        }
    }
}
