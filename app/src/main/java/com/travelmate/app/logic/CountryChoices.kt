package com.travelmate.app.logic

/** The country picker: type to search, and the countries you used lately (then the most common ones) come first. */
object CountryChoices {
    /** Shown first when nothing is typed, after the recent ones. */
    val COMMON = listOf("us", "gb", "fr", "de", "it", "es", "jp", "th", "in", "ae", "au", "ca", "mx", "tr", "sg")
    const val MAX_RECENT = 5

    /** The list to show. With a search: the countries whose name (accents ignored) or 2-letter code matches, names that start with it first. */
    fun shown(all: List<String>, name: (String) -> String, query: String, recent: List<String>, common: List<String> = COMMON): Result {
        val q = Destinations.fold(query)
        if (q.isEmpty()) {
            val top = (recent + common).filter { it in all }.distinct().take(MAX_RECENT + 6)
            return Result(top, all.filter { it !in top })
        }
        val hits = all.filter { Destinations.fold(name(it)).contains(q) || it.equals(q, true) }
        val sorted = hits.sortedBy { if (Destinations.fold(name(it)).startsWith(q) || it.equals(q, true)) 0 else 1 }
        return Result(emptyList(), sorted)
    }

    class Result(val first: List<String>, val rest: List<String>)

    /** The newest choice goes to the front; no repeats; at most [MAX_RECENT]. */
    fun pushRecent(list: List<String>, code: String): List<String> =
        (listOf(code.lowercase()) + list.filter { !it.equals(code, true) }).take(MAX_RECENT)

    fun parse(raw: String?): List<String> = (raw ?: "").split(',').map { it.trim().lowercase() }.filter { it.length == 2 }.distinct().take(MAX_RECENT)
    fun encode(list: List<String>): String = list.joinToString(",")
}
