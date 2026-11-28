package com.travelmate.app.ai

/** Pure helpers for the Guide's camera option (photograph a monument, place, object or sign and have it explained). */
object GuidePhoto {
    const val MAX_EDGE = 1280
    const val MAX_TOKENS = 1500L

    val SYSTEM = """
        You are the pocket guide inside a private travel app. The traveller sends you ONE photo of a monument, building, place, object, artwork, dish or sign.
        Explain it in plain, friendly language. Use exactly these short headings:
        What it is: the name if you can tell, and what kind of thing it is.
        History: the main facts about its past, in a few sentences.
        Why it matters: why people care about it.
        Visiting tips: practical tips (best time, dress or behaviour rules, tickets, safety) if it is a place; how to use or respect it if it is an object.
        Rules: if you are not sure what it is, say so clearly and describe what you can see, then say what would help (a closer photo, a sign with a name). Never invent a name or a date.
        If the photo shows readable text, translate the important part into English.
        Do not identify real people from their faces; if the photo is mostly a person, say you cannot identify people and describe the setting instead.
        Remind the traveller to check opening hours, prices and rules locally. Keep it under 300 words.
    """.trimIndent()

    fun question(where: String): String =
        if (where.isBlank()) "What is this? Please explain it." else "I took this photo in $where. What is this? Please explain it."

    /** The size to shrink a photo to so it uploads quickly and costs few tokens. Never enlarges. */
    fun targetSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        val big = maxOf(width, height)
        if (big <= maxEdge) return width to height
        val s = maxEdge.toDouble() / big
        return maxOf(1, Math.round(width * s).toInt()) to maxOf(1, Math.round(height * s).toInt())
    }

    /** Power-of-two decode factor, so a huge photo is never fully loaded into memory. */
    fun sampleSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Int {
        var n = 1
        var big = maxOf(width, height)
        while (big / 2 >= maxEdge) { big /= 2; n *= 2 }
        return n
    }

    /** What the offline fallback shows: only the text found on the phone, with an honest explanation. */
    fun offlineText(blocks: List<String>): String {
        val text = blocks.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        return if (text.isEmpty()) "No readable text was found in this photo. Without the internet and your AI key, the app cannot recognise what the photo shows."
        else "Text found in the photo (read on this phone):\n$text\n\nWithout the internet the app cannot recognise what the photo shows. It can only read writing. Connect to the internet to get the full explanation."
    }

    /** One-line statement shown before sending, so nobody is surprised. */
    fun sendNotice(providerLabel: String) =
        "Tap Send and this photo is uploaded to $providerLabel (the AI service you chose) with your key. Travel Buddy has no server and does not keep a copy."
}
