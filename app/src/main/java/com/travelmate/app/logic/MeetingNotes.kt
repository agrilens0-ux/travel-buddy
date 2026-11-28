package com.travelmate.app.logic

import com.travelmate.app.data.Event

/** Saving a line from a conversation into the notes of the meeting it belongs to. */
object MeetingNotes {
    const val MAX_NOTES = 4000
    private const val HOUR = 3_600_000L

    /**
     * The meeting that is on now or about to start: a plan whose title starts with "Meeting" and that began up to 3 hours ago or
     * starts within the next 12 hours. If several fit, the one closest to now wins. null when there is none.
     */
    fun pick(events: List<Event>, now: Long): Event? =
        events.filter { it.title.startsWith("Meeting") && it.timeMillis in (now - 3 * HOUR)..(now + 12 * HOUR) }
            .minByOrNull { Math.abs(it.timeMillis - now) }

    /** Adds "- text" on a new line. Repeating the exact same line is ignored. Keeps the newest [MAX_NOTES] characters. Null if [text] is blank. */
    fun append(existing: String, text: String): String? {
        val line = "- " + text.trim().replace(Regex("""\s+"""), " ")
        if (line.length <= 2) return null
        if (existing.lines().any { it.trim() == line }) return existing
        val joined = if (existing.isBlank()) line else existing.trimEnd() + "\n" + line
        return if (joined.length > MAX_NOTES) joined.takeLast(MAX_NOTES).substringAfter('\n', joined.takeLast(MAX_NOTES)) else joined
    }
}
