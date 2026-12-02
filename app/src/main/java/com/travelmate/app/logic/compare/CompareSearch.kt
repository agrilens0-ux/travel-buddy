package com.travelmate.app.logic.compare

import java.text.Normalizer

/**
 * Airport and city search for the pickers. Works offline on the bundled lists. Accents are ignored ("Zurich" finds "Zürich"), other names
 * work ("Bombay" finds Mumbai), and the order is: a code that matches exactly, a city that starts with the text, an other name that starts
 * with it, an airport name that starts with it, then words and parts. Indian places and bigger airports come first.
 */
object CompareSearch {
    /** Lower case, accents removed, extra letters folded (o with a stroke, d with a bar, dotless i, sharp s), spaces collapsed. */
    fun fold(s: String): String {
        val n = Normalizer.normalize(s, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        return n.lowercase().replace("ø", "o").replace("ð", "d").replace("ı", "i").replace("ß", "ss").replace("æ", "ae").replace("œ", "oe")
            .replace("ł", "l").replace("đ", "d").trim().replace(Regex("\\s+"), " ")
    }

    private val SPLIT = Regex("[\\s,()/.\\-]+")
    private fun words(folded: String) = folded.split(SPLIT).filter { it.isNotEmpty() }

    private val RANK_BOOST = intArrayOf(0, 2, 5, 9, 18)

    /** Score of how well [q] (already folded) matches the fields, or 0 for no match. */
    private fun score(q: String, code: String?, primary: String, aliases: String, secondary: String, extra: String): Int {
        val p = fold(primary); val al = fold(aliases); val sec = fold(secondary)
        val pBase = p.substringBefore(" (").trim()             // "goa (dabolim)" is also found as "goa"
        return when {
            code != null && code.lowercase() == q -> 85
            pBase == q || p == q -> 84
            p.startsWith(q) -> 80
            al.isNotEmpty() && words(al).any { it == q } -> 79
            al.isNotEmpty() && words(al).any { it.startsWith(q) } -> 76
            sec.startsWith(q) -> 70
            words(p).any { it.startsWith(q) } -> 55
            words(sec).any { it.startsWith(q) } || words(fold(extra)).any { it.startsWith(q) } -> 40
            p.contains(q) || sec.contains(q) -> 20
            else -> 0
        }
    }

    /** Up to [limit] airports for what was typed. Needs at least 2 letters. An empty list for less. */
    fun airports(text: String, all: List<Airport>, limit: Int = 8): List<Airport> {
        val q = fold(text)
        if (q.length < 2) return emptyList()
        return all.mapNotNull { a ->
            val s = score(q, a.iata, a.city, a.aliases, a.name, a.country)
            if (s == 0) null else a to (s + (if (a.isIndia) 15 else 0) + RANK_BOOST[a.rank.coerceIn(0, 4)])
        }.sortedWith(compareByDescending<Pair<Airport, Int>> { it.second }.thenBy { it.first.iata }).take(limit).map { it.first }
    }

    /** Up to [limit] hotel destinations for what was typed. Needs at least 2 letters. */
    fun cities(text: String, all: List<City>, limit: Int = 8): List<City> {
        val q = fold(text)
        if (q.length < 2) return emptyList()
        return all.mapNotNull { c ->
            val s = score(q, null, c.name, c.aliases, c.area, c.country)
            if (s == 0) null else c to (s + (if (c.isIndia) 15 else 0) + popBoost(c.popK))
        }.sortedWith(compareByDescending<Pair<City, Int>> { it.second }.thenBy { it.first.name }).take(limit).map { it.first }
    }

    private fun popBoost(popK: Int): Int = when { popK >= 5000 -> 12; popK >= 1000 -> 9; popK >= 300 -> 6; popK >= 100 -> 3; else -> 0 }

    /** The best airport for a city name ("Goa", "Delhi", "Bombay"), preferring [cc] when given; null when none matches at all. */
    fun airportForCity(name: String, all: List<Airport>, cc: String = ""): Airport? {
        val q = fold(name)
        if (q.length < 2) return null
        val hits = all.mapNotNull { a ->
            val s = score(q, a.iata, a.city, a.aliases, a.name, a.country)
            if (s < 70) null else a to (s + (if (cc.isNotBlank() && a.cc.equals(cc, true)) 30 else 0) + RANK_BOOST[a.rank.coerceIn(0, 4)])
        }
        return hits.maxByOrNull { it.second }?.first
    }

    /** The airports named in a free text such as "Flight BOM-DEL" or "Mumbai to Delhi", in the order they appear (IATA codes in capitals, or city names). */
    fun airportsInText(text: String, all: List<Airport>): List<Airport> {
        val found = ArrayList<Pair<Int, Airport>>()
        val byCode = all.associateBy { it.iata }
        Regex("\\b[A-Z]{3}\\b").findAll(text).forEach { m -> byCode[m.value]?.let { found += m.range.first to it } }
        val folded = fold(text)
        val seen = found.map { it.second.iata }.toMutableSet()
        // city names: longest first so "new delhi" wins over "delhi"
        val cityNames = all.filter { it.rank >= 2 }.flatMap { a ->
            (listOf(fold(a.city).substringBefore(" (").trim()) + words(fold(a.aliases)).filter { it.length >= 5 }).map { a to it }
        }.filter { it.second.length >= 4 }.sortedByDescending { it.second.length }
        for ((a, c) in cityNames) {
            if (a.iata in seen) continue
            val i = Regex("(^|[^a-z])" + Regex.escape(c) + "($|[^a-z])").find(folded)?.range?.first ?: continue
            // the same city can have two airports (Goa): keep the first
            if (found.any { it.second.city.substringBefore(" (") == a.city.substringBefore(" (") }) continue
            found += i to a; seen += a.iata
        }
        return found.sortedBy { it.first }.map { it.second }
    }
}
