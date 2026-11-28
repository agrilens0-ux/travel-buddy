package com.travelmate.app.logic

import java.time.LocalDate
import java.time.Month
import java.util.Locale

// ============================== universal search ==============================

data class SearchItem(val kind: String, val title: String, val subtitle: String, val target: Target, val arg: String? = null)

object UniversalSearch {
    /** Case-insensitive match on the title or the details. Titles that start with the words rank first. Returns at most [limit]. */
    fun search(query: String, items: List<SearchItem>, limit: Int = 30): List<SearchItem> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val words = q.split(Regex("""\s+"""))
        fun score(i: SearchItem): Int {
            val t = i.title.lowercase(); val s = i.subtitle.lowercase()
            if (!words.all { it in t || it in s }) return 0
            return when {
                t == q -> 100
                t.startsWith(q) -> 80
                words.all { it in t } -> 60
                else -> 30
            }
        }
        return items.map { it to score(it) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.distinct().take(limit)
    }
}

// ============================== tickets and hotel bookings ==============================

object DocParser {
    data class Result(val type: String?, val title: String?, val reference: String?, val dateIso: String?, val notes: String)

    private val months = Month.entries.associateBy { it.name.take(3).lowercase() }

    /** Every date in the text, in the order they appear. Understands 2027-03-12, 12/03/2027, 12 Mar 2027 and Mar 12, 2027. */
    fun dates(text: String): List<LocalDate> {
        val found = mutableListOf<Pair<Int, LocalDate>>()
        fun add(i: Int, y: Int, m: Int, d: Int) = runCatching { LocalDate.of(y, m, d) }.getOrNull()?.let { found += i to it }
        Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b""").findAll(text).forEach { add(it.range.first, it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt()) }
        Regex("""\b(\d{1,2})[/.](\d{1,2})[/.](\d{4})\b""").findAll(text).forEach { add(it.range.first, it.groupValues[3].toInt(), it.groupValues[2].toInt(), it.groupValues[1].toInt()) }
        Regex("""(?i)\b(\d{1,2})(?:st|nd|rd|th)?\s+([A-Za-z]{3,9})\.?,?\s+(\d{4})\b""").findAll(text).forEach { m ->
            months[m.groupValues[2].take(3).lowercase()]?.let { add(m.range.first, m.groupValues[3].toInt(), it.value, m.groupValues[1].toInt()) }
        }
        Regex("""(?i)\b([A-Za-z]{3,9})\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})\b""").findAll(text).forEach { m ->
            months[m.groupValues[1].take(3).lowercase()]?.let { add(m.range.first, m.groupValues[3].toInt(), it.value, m.groupValues[2].toInt()) }
        }
        return found.sortedBy { it.first }.map { it.second }.distinct()
    }

    fun parse(rawLines: List<String>): Result {
        val lines = rawLines.flatMap { it.lines() }.map { it.trim() }.filter { it.isNotEmpty() }
        val text = lines.joinToString("\n")
        val low = text.lowercase()
        val type = when {
            Regex("""(?i)boarding pass|e-?ticket|flight|airline|departure|gate\b|seat\b""").containsMatchIn(text) -> "Ticket"
            Regex("""(?i)hotel|resort|check-?in|check-?out|nights?\b|reservation|guest""").containsMatchIn(text) -> "Hotel"
            Regex("""(?i)\bvisa\b""").containsMatchIn(text) -> "Visa"
            Regex("""(?i)insurance|policy""").containsMatchIn(text) -> "Insurance"
            Regex("""(?i)passport|P<""").containsMatchIn(text) -> "Passport"
            else -> null
        }
        // the label may be any case, but the code itself is capitals and digits (so the word "reference" is never taken for the code)
        val ref = Regex("""(?i:booking|confirmation|reservation|reference|ref|pnr|record locator|order)(?i:\s*(?:no\.?|number|code|id|#))*\s*[:#\-]?\s*([A-Z0-9]{5,12})\b""").findAll(text)
            .map { it.groupValues[1].uppercase() }.firstOrNull { r -> r.any { it.isDigit() } || r.length == 6 }
        val flight = Regex("""\b([A-Z]{2}|[A-Z]\d|\d[A-Z])\s?(\d{2,4})\b""").findAll(text.uppercase()).map { it.value.replace(" ", "") }
            .firstOrNull { it.any { c -> c.isLetter() } && it.any { c -> c.isDigit() } && !Regex("""^\d{4}$""").matches(it) && "FLIGHT" in low || it.matches(Regex("""[A-Z]{2}\d{2,4}""")) && "flight" in low }
        val ds = dates(text)
        val title = when (type) {
            "Ticket" -> "Flight" + (flight?.let { " $it" } ?: "") + (ds.firstOrNull()?.let { " ${it}" } ?: "")
            "Hotel" -> lines.firstOrNull { l -> l.length in 4..48 && l.any { it.isLetter() } && l.none { it.isDigit() } && !Regex("""(?i)booking|confirm|reservation|guest|check|nights|room""").containsMatchIn(l) }?.let { "Hotel: $it" } ?: "Hotel booking"
            else -> null
        }
        // the date the user cares about: the travel day for a ticket, the check-out for a hotel, otherwise the last date (an expiry)
        val key = when (type) { "Ticket" -> ds.firstOrNull(); "Hotel" -> ds.lastOrNull(); else -> ds.lastOrNull() }
        val notes = buildString {
            if (type == "Hotel" && ds.size >= 2) append("Check-in ${ds.first()}, check-out ${ds.last()}. ")
            if (type == "Ticket" && ds.size >= 2) append("Dates ${ds.joinToString(", ")}. ")
            ref?.let { append("Reference $it. ") }
        }.trim()
        return Result(type, title, ref, key?.toString(), notes)
    }
}

// ============================== payment cost comparison ==============================

/** How much a purchase really costs in your home currency by card, ATM cash, or a currency exchange desk. */
object PaymentCompare {
    data class Option(val name: String, val totalHome: Double, val extraHome: Double, val note: String)

    /**
     * [amountLocal] is the price in the local currency. Fees are what the user enters (typical defaults are shown on screen):
     * [cardFxPct] the card's foreign-use charge, [atmFlatLocal] the machine's flat fee, [atmFxPct] the bank's charge on withdrawals,
     * [deskMarginPct] how far the desk's rate is from the fair rate. Returns the options cheapest first.
     */
    fun compare(
        amountLocal: Double, local: String, home: String, rates: Map<String, Double>,
        cardFxPct: Double, atmFlatLocal: Double, atmFxPct: Double, deskMarginPct: Double,
    ): List<Option>? {
        val fair = CurrencyLogic.convert(amountLocal, local, home, rates) ?: return null
        val atmBase = CurrencyLogic.convert(amountLocal + atmFlatLocal, local, home, rates) ?: return null
        val list = listOf(
            Option("Card", fair * (1 + cardFxPct / 100), fair * cardFxPct / 100, "Pay in ${local}. If asked to pay in $home instead, say no: that rate is usually worse."),
            Option("Cash from an ATM", atmBase * (1 + atmFxPct / 100), atmBase * (1 + atmFxPct / 100) - fair, "Take out larger amounts less often, to pay the flat fee fewer times."),
            Option("Cash from an exchange desk", fair * (1 + deskMarginPct / 100), fair * deskMarginPct / 100, "Airport and hotel desks are usually the most expensive."),
        )
        return list.sortedBy { it.totalHome }
    }
}

// ============================== low-battery mode ==============================

object LowPowerLogic {
    const val AUTO = "auto"; const val ON = "on"; const val OFF = "off"
    const val THRESHOLD_PERCENT = 20

    /** On when switched on, or in Auto mode when the battery is at or below 20% and not charging. */
    fun effective(mode: String, levelPercent: Int, charging: Boolean): Boolean = when (mode) {
        ON -> true
        OFF -> false
        else -> levelPercent in 0..THRESHOLD_PERCENT && !charging
    }

    fun label(mode: String) = mode.replaceFirstChar { it.titlecase(Locale.US) }
}
