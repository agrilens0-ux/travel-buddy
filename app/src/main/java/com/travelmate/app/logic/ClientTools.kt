package com.travelmate.app.logic

import com.travelmate.app.data.Client
import com.travelmate.app.data.Event
import java.text.DateFormat
import java.util.Date

/** Searching, grouping and exporting clients, and the one-screen summary before a meeting. All on the phone. */
object ClientTools {
    /** Tags typed as "supplier, hanoi" become a clean list: trimmed, no blanks, no repeats (any case), at most 8 of 24 characters. */
    fun tags(raw: String): List<String> =
        raw.split(',', ';').map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(8)

    fun encodeTags(list: List<String>): String = list.joinToString(", ")

    fun allTags(clients: List<Client>): List<String> =
        clients.flatMap { tags(it.tags) }.groupBy { it.lowercase() }.map { (_, v) -> v.first() to v.size }.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase() }).map { it.first }

    /** Every word must appear in the name, company, role, notes, phone, email or tags. Optionally only clients with [tag]. */
    fun filter(clients: List<Client>, query: String, tag: String? = null): List<Client> {
        val words = query.trim().lowercase().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        return clients.filter { c ->
            (tag == null || tags(c.tags).any { it.equals(tag, true) }) &&
                words.all { w -> listOf(c.name, c.company, c.role, c.notes, c.phone, c.email, c.tags).any { it.lowercase().contains(w) } }
        }
    }

    // a lone carriage return would also end a line, so every kind of line break becomes "\n" text
    private fun vEsc(s: String) = s.replace("\\", "\\\\").replace("\r\n", "\\n").replace("\r", "\\n").replace("\n", "\\n").replace(";", "\\;").replace(",", "\\,")

    /** A vCard 3.0 file that phones and mail programs can import. */
    fun vCard(clients: List<Client>): String = buildString {
        clients.forEach { c ->
            append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
            append("FN:").append(vEsc(c.name)).append("\r\n")
            append("N:").append(vEsc(c.name)).append(";;;;\r\n")
            if (c.company.isNotBlank()) append("ORG:").append(vEsc(c.company)).append("\r\n")
            if (c.role.isNotBlank()) append("TITLE:").append(vEsc(c.role)).append("\r\n")
            if (c.phone.isNotBlank()) append("TEL;TYPE=WORK:").append(vEsc(c.phone)).append("\r\n")
            if (c.email.isNotBlank()) append("EMAIL;TYPE=WORK:").append(vEsc(c.email)).append("\r\n")
            val note = listOfNotNull(c.notes.takeIf { it.isNotBlank() }, c.tags.takeIf { it.isNotBlank() }?.let { "Tags: $it" }).joinToString("\n")
            if (note.isNotEmpty()) append("NOTE:").append(vEsc(note)).append("\r\n")
            append("END:VCARD\r\n")
        }
    }

    /** Spreadsheets run text starting with = + - @ as a formula, so those cells get a leading apostrophe. */
    private fun cell(s: String): String {
        val c = s.replace("\r", " ").replace("\n", " ")
        // a phone number such as "+84 90 123 4567" is safe and must stay exactly as typed; any other text starting with = + - @ gets the apostrophe
        val phoneLike = Regex("""\+?[\d\s().-]{5,}""").matches(c) && c.any { it.isDigit() } && c.none { it == '=' || it == '@' }
        val g = if (c.isNotEmpty() && c[0] in "=+-@\t" && !phoneLike) "'$c" else c
        return if (g.any { it == ',' || it == '"' }) "\"" + g.replace("\"", "\"\"") + "\"" else g
    }

    fun csv(clients: List<Client>): String = buildString {
        append("name,company,role,phone,email,tags,notes\r\n")
        clients.forEach { c -> append(listOf(c.name, c.company, c.role, c.phone, c.email, c.tags, c.notes).joinToString(",") { cell(it) }).append("\r\n") }
    }

    /** What to read before walking in: who they are, what you noted last time, and your other plans with them. */
    fun prepCard(client: Client?, meeting: Event, all: List<Event>, now: Long, fmt: DateFormat): List<String> {
        val lines = ArrayList<String>()
        if (client == null) { lines += "No client linked. Choose one when you plan the meeting to see their notes here."; return lines }
        lines += listOf(client.name, client.role, client.company).filter { it.isNotBlank() }.joinToString(" · ")
        if (client.phone.isNotBlank()) lines += "Phone: ${client.phone}"
        if (client.notes.isNotBlank()) lines += "About them: ${client.notes.trim()}"
        val earlier = all.filter { it.clientId == client.id && it.id != meeting.id && it.timeMillis < meeting.timeMillis }.sortedByDescending { it.timeMillis }
        earlier.firstOrNull { it.notes.isNotBlank() }?.let { lines += "Last notes (${fmt.format(Date(it.timeMillis))}): ${it.notes.trim().take(300)}" }
        val later = all.count { it.clientId == client.id && it.id != meeting.id && it.timeMillis >= now && it.timeMillis > meeting.timeMillis }
        if (later > 0) lines += "$later more planned with them after this."
        if (earlier.isEmpty()) lines += "First recorded meeting with them."
        return lines
    }
}
