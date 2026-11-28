package com.travelmate.app.ai

import org.json.JSONObject

data class PlanStop(val time: String, val title: String, val note: String)
data class ParsedPlan(val summary: String, val stops: List<PlanStop>, val tips: List<String>)

object Prompts {
    const val GUIDE_MAX_TOKENS = 8000L
    const val PLAN_MAX_TOKENS = 12000L

    val GUIDE_SYSTEM = """
        You are the pocket guide inside a private travel app. The user asks general questions about customs, etiquette, safety, transport, food, language and everyday practicalities abroad.
        You know only what the user typed; you do not know who they are, and you must not ask for personal details.
        Keep answers short and practical (under 150 words unless asked for more). Use plain language.
        Say when you are unsure. Remind the user to confirm opening hours, prices and rules locally, because your information can be out of date.
        For anything urgent or dangerous, tell them to call the local emergency number first.
        Decline requests to help with anything illegal or harmful, briefly and politely.
    """.trimIndent()

    const val INSIGHT_MAX_TOKENS = 6000L

    /** For "What might they mean?": a short, careful read of tone and likely meaning, never a guess about the person. */
    val INSIGHT_SYSTEM = """
        You help a traveller understand something a person said to them. You get the original words and a machine translation, which can contain mistakes.
        Reply in plain text with exactly these short parts:
        Meaning: one sentence on the literal meaning.
        Tone: warm, formal, hesitant, firm, joking, and so on, and how polite it is.
        Might imply: what the words could suggest in context. Say clearly when you are unsure. Never present a guess as a fact.
        Cultural note: one sentence, only if it genuinely helps.
        Good reply: one natural reply in English.
        Keep it under 130 words. Base everything only on the words and normal customs. Do not speculate about the person's hidden motives, character, or private life.
    """.trimIndent()

    val PLAN_SYSTEM = """
        You plan one day of a trip for a traveller. You know only what the request says.
        Reply with ONLY a JSON object, no other text, in exactly this shape:
        {"summary": "one sentence", "stops": [{"time": "HH:MM", "title": "short title", "note": "one practical sentence"}], "tips": ["short tip"]}
        Rules: 24-hour times in ascending order; 5 to 9 stops; include meals and rest; leave realistic travel time between stops; keep to the stated start and end times, budget, pace and interests; never schedule anything inside a busy window the user lists; mention in a note when opening hours should be double-checked.
    """.trimIndent()

    /** Builds the planner request text. Every free-text field is scrubbed before it can be sent. */
    class PlanRequest(
        val where: String, val date: String, val start: String, val end: String,
        val interests: String, val budget: String, val pace: String, val group: String,
        val busy: String, val notes: String,
    ) {
        fun toText(): String = buildString {
            appendLine("Plan my day.")
            appendLine("Place: ${where.ifBlank { "not given" }}")
            appendLine("Date: $date")
            appendLine("Day runs from $start to $end")
            if (interests.isNotBlank()) appendLine("Interests: $interests")
            if (budget.isNotBlank()) appendLine("Budget for the day: $budget")
            appendLine("Pace: $pace")
            if (group.isNotBlank()) appendLine("Travelling: $group")
            if (busy.isNotBlank()) appendLine("Busy and unavailable: $busy")
            if (notes.isNotBlank()) appendLine("Other notes: $notes")
        }.trim()
    }

    /**
     * Reads the planner's JSON reply. Tolerates code fences and stray text around the object, and
     * drops stops whose time is not a real HH:MM. Returns null if no usable plan is found.
     */
    fun parsePlan(reply: String): ParsedPlan? {
        val start = reply.indexOf('{'); val end = reply.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching { JSONObject(reply.substring(start, end + 1)) }.getOrNull() ?: return null
        val arr = obj.optJSONArray("stops") ?: return null
        val stops = (0 until arr.length()).mapNotNull { i ->
            val s = arr.optJSONObject(i) ?: return@mapNotNull null
            val t = s.optString("time").trim()
            val title = s.optString("title").trim()
            if (!PlanTime.valid(t) || title.isEmpty()) null else PlanStop(t, title, s.optString("note").trim())
        }.sortedBy { it.time.padStart(5, '0') }
        if (stops.isEmpty()) return null
        val tips = obj.optJSONArray("tips")?.let { a -> (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotEmpty() } }.orEmpty()
        return ParsedPlan(obj.optString("summary").trim(), stops, tips)
    }
}
