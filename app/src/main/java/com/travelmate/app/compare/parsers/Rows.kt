package com.travelmate.app.compare.parsers

import java.text.Normalizer

/** One price a site shows for a flight or a stay (the merged rows list one of these per site). */
data class SiteEntry(val site: String, val price: String, val priceNum: Int, val taxesExcluded: Boolean = false)

/**
 * One flight row as a parser reads it. [priceNum] is whole rupees, [price] the text as the site wrote it (spaces removed).
 * A row of the first merge source also arrives with [sites] and [bookWith] already filled.
 */
data class FlightRow(
    val site: String,
    val airline: String,
    val depart: String = "",
    val arrive: String = "",
    val duration: String = "",
    val stops: String = "",
    val price: String = "",
    val priceNum: Int = 0,
    val currency: String = "INR",
    val bookWith: String = "",
    val sites: List<SiteEntry> = emptyList(),
)

/** One hotel (or home) row as a parser reads it. [rating] is the site's own number as text, on the scale [ratingScale] (5 or 10). */
data class HotelRow(
    val site: String,
    val name: String,
    val rating: String = "",
    val ratingScale: Int = 0,
    val price: String = "",
    val priceNum: Int = 0,
    val total: Int = 0,
    val nights: Int = 0,
    val type: String = "hotel",
    val area: String = "",
    val stars: Int = 0,
    val currency: String = "INR",
    val taxesExcluded: Boolean = false,
    val sites: List<SiteEntry> = emptyList(),
)

/** A day of the Trip.com price strip. */
data class DayPrice(val date: String, val label: String, val price: String, val priceNum: Int)

/** Small text helpers shared by the parsers and the merge (port of COMPARE src/lib/text.js). */
object Txt {
    private val RUPEE_LINE = Regex("^₹\\s?[\\d,]+$")

    /** The page text as lines: no-break spaces become plain spaces, each line is trimmed and empty lines are dropped (pageLines() of COMPARE). */
    fun lines(text: String): List<String> =
        text.replace(' ', ' ').replace(' ', ' ').replace(' ', ' ').split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    /** "₹ 1,23,456" -> 123456 (0 when there is no digit). */
    fun num(s: String): Int = s.filter { it in '0'..'9' }.take(9).toIntOrNull() ?: 0

    /** Is this whole line a rupee amount, like "₹ 22,839"? */
    fun isRupee(s: String) = RUPEE_LINE.matches(s)

    /** 123456 -> "₹1,23,456" (Indian grouping). */
    fun rupees(n: Int): String {
        val s = n.toString()
        if (s.length <= 3) return "₹$s"
        val head = s.substring(0, s.length - 3); val tail = s.substring(s.length - 3)
        val sb = StringBuilder()
        var i = head.length
        val groups = ArrayList<String>()
        while (i > 0) { groups.add(0, head.substring(maxOf(0, i - 2), i)); i -= 2 }
        sb.append(groups.joinToString(",")).append(',').append(tail)
        return "₹$sb"
    }

    private val AIRLINE_END = Regex("(international|airlines|airways|air)$")

    /** Airline name -> comparison key, so "VietJet Air", "Vietjet" and "VietJet" match; "Thai Airways International" = "THAI". */
    fun normAirline(a: String): String {
        var t = a.lowercase().filter { it in 'a'..'z' }
        for (i in 0 until 3) {
            val s = AIRLINE_END.replace(t, "")
            if (s == t || s.length <= 3) break
            t = s
        }
        return t
    }

    private val HOTEL_WORDS = Regex("\\b(hotel|the|resort|and|by|a)\\b")
    private val MARKS = Regex("\\p{Mn}+")

    /** Hotel name -> comparison key, so "The Grand Hotel & Resort" and "Grand Hotel Resort" match. */
    fun normHotel(n: String): String {
        val folded = MARKS.replace(Normalizer.normalize(n.lowercase(), Normalizer.Form.NFD), "")
        return HOTEL_WORDS.replace(folded, " ").filter { it in 'a'..'z' || it in '0'..'9' }
    }

    /** Minutes of "2 hr 10 min", "2h 10m", "02h : 15m", "8h 25m" (null when there is no duration). */
    fun minutes(d: String): Int? {
        val h = Regex("(\\d+)\\s*(?:hr|h)\\b").find(d)?.groupValues?.get(1)?.toIntOrNull()
        val m = Regex("(\\d+)\\s*(?:min|m)\\b").find(d)?.groupValues?.get(1)?.toIntOrNull()
        if (h == null && m == null) return null
        return (h ?: 0) * 60 + (m ?: 0)
    }

    /** Hour of day (0..23) of "6:00 AM", "18:35" or "12:50 AM+1" (null when there is no time). */
    fun hour24(t: String): Int? {
        val m = Regex("(\\d{1,2}):(\\d{2})\\s?([AP]M)?", RegexOption.IGNORE_CASE).find(t) ?: return null
        var h = m.groupValues[1].toInt()
        val ap = m.groupValues[3].uppercase()
        if (ap == "AM" && h == 12) h = 0
        if (ap == "PM" && h < 12) h += 12
        return if (h in 0..23) h else null
    }

    fun <T> uniqueBy(l: List<T>, key: (T) -> String): List<T> { val seen = HashSet<String>(); return l.filter { seen.add(key(it)) } }
}
