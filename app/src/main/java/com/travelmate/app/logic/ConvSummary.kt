package com.travelmate.app.logic

import com.travelmate.app.data.ConvKind
import com.travelmate.app.data.ConvLine
import com.travelmate.app.data.Note
import com.travelmate.app.data.PastConversation

/** Builds the plain summary of a finished conversation (no AI, no internet) and the text an optional AI summary would send. */
object ConvSummary {
    const val MAX_LINES = 300
    const val MAX_AI_CHARS = 6_000

    const val AI_SYSTEM = "You summarise a short conversation between a business traveller and a local person, translated by an app. " +
        "Write 3 to 6 short bullet points in plain simple English: what was asked, what was agreed or decided, prices or times mentioned, and anything the traveller still has to do. " +
        "The text may contain translation mistakes; do not invent details that are not in it."
    const val AI_MAX_TOKENS = 700L

    fun kindName(kind: ConvKind) = when (kind) { ConvKind.SPEAK -> "Speak"; ConvKind.TALK -> "Talk"; ConvKind.CHAT -> "Type" }

    fun title(kind: ConvKind, langName: String, endedAt: Long, fmt: (Long) -> String): String =
        "${kindName(kind)} conversation, $langName, ${fmt(endedAt)}"

    /** One line as plain text: the English version first, the original words in brackets. */
    fun lineText(l: ConvLine, langName: String): String =
        if (l.mine) "You: ${l.spoken}" + (if (l.translated.isNotBlank()) "  (said in $langName: ${l.translated})" else "")
        else "Them: ${l.translated}" + (if (l.spoken.isNotBlank() && l.spoken != l.translated) "  (original: ${l.spoken})" else "")

    /** The offline summary: when, languages, how many lines, then the lines. */
    fun offline(c: PastConversation, langName: String, fmt: (Long) -> String): String = buildString {
        val theirs = c.lines.count { !it.mine }; val yours = c.lines.size - theirs
        appendLine("When: ${fmt(c.startedAt)} to ${fmt(c.endedAt)}")
        appendLine("Languages: $langName and English")
        append("Lines: ${c.lines.size}")
        if (c.kind != ConvKind.SPEAK) append(" (them $theirs, you $yours)")
        appendLine()
        appendLine()
        c.lines.take(MAX_LINES).forEach { appendLine(lineText(it, langName)) }
        if (c.lines.size > MAX_LINES) appendLine("…and ${c.lines.size - MAX_LINES} more lines not shown here.")
    }.trimEnd()

    /** The note for a conversation, with the offline summary as its body, or [aiSummary] on top when there is one. */
    fun noteBody(c: PastConversation, langName: String, fmt: (Long) -> String, aiSummary: String? = null): String {
        val base = offline(c, langName, fmt)
        return if (aiSummary.isNullOrBlank()) base else "AI summary (can contain mistakes):\n${aiSummary.trim()}\n\n$base"
    }

    /** The text an AI summary would send: only the English side of each line, newest last, cut to a safe length. */
    fun aiText(c: PastConversation): String {
        val sb = StringBuilder()
        for (l in c.lines) {
            val line = if (l.mine) "Traveller: ${l.spoken}" else "Local person: ${l.translated}"
            if (sb.length + line.length + 1 > MAX_AI_CHARS) { sb.append("…(the rest is not sent)"); break }
            sb.appendLine(line)
        }
        return sb.toString().trimEnd()
    }

    /** A note saved from a camera translation. */
    fun cameraNote(original: String, english: String, langName: String, whenText: String, place: String?): Pair<String, String> {
        val first = english.trim().lineSequence().firstOrNull().orEmpty().take(50).trim()
        val title = "Camera: " + first.ifEmpty { original.trim().take(50) }
        val body = buildString {
            appendLine("Translation (English):"); appendLine(english.trim()); appendLine()
            appendLine("Original ($langName):"); appendLine(original.trim()); appendLine()
            append("Date: $whenText")
            if (!place.isNullOrBlank()) append("\nPlace: ${place.trim()}")
        }
        return title to body
    }

    /** Short preview of a note for lists. */
    fun preview(n: Note): String = n.body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.endsWith(":") }.orEmpty().take(100)
}
