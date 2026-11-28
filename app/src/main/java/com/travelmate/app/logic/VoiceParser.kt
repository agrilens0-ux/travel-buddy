package com.travelmate.app.logic

/** What a spoken sentence like "lunch 500 dong split with Raj" turns into. The user always confirms it. */
data class ExpenseDraft(
    val title: String,
    val amountMinor: Long,
    val currency: String,
    val paidBy: String,
    /** Everyone who shares the cost, including the payer. */
    val people: List<String>,
)

object VoiceParser {
    private val currencyWords = mapOf(
        "dong" to "VND", "vnd" to "VND", "dollar" to "USD", "dollars" to "USD", "usd" to "USD", "bucks" to "USD",
        "rupee" to "INR", "rupees" to "INR", "inr" to "INR", "euro" to "EUR", "euros" to "EUR", "eur" to "EUR",
        "baht" to "THB", "thb" to "THB", "yen" to "JPY", "jpy" to "JPY", "pound" to "GBP", "pounds" to "GBP", "gbp" to "GBP",
        "ringgit" to "MYR", "myr" to "MYR", "rupiah" to "IDR", "idr" to "IDR", "won" to "KRW", "krw" to "KRW",
        "yuan" to "CNY", "rmb" to "CNY", "cny" to "CNY", "dirham" to "AED", "dirhams" to "AED", "aed" to "AED",
        "sgd" to "SGD", "aud" to "AUD", "cad" to "CAD", "chf" to "CHF", "franc" to "CHF", "francs" to "CHF",
    )

    /** "dong" -> VND, "usd" -> USD ... or null. Shared with the assistant's currency questions. */
    val currencyCodeFor: (String) -> String? = { w -> currencyWords[w.lowercase()] }

    private val amountRegex = Regex("""(\d[\d,]*(?:\.\d+)?)\s*(k|thousand|million|m)?\b""", RegexOption.IGNORE_CASE)
    private val peopleRegex = Regex("""\b(?:split(?:\s+it)?(?:\s+with)?|shared?\s+with|with)\s+([a-z][a-z' ,&-]*)""", RegexOption.IGNORE_CASE)
    private val paidByRegex = Regex("""\bpaid\s+by\s+([a-z]+)""", RegexOption.IGNORE_CASE)
    private val namePaidRegex = Regex("""^\s*([a-z]+)\s+paid\b""", RegexOption.IGNORE_CASE)
    private val filler = setOf("spent", "spend", "paid", "pay", "for", "on", "at", "a", "an", "the", "i", "my", "was", "cost", "costs", "it", "and", "split", "with", "of")

    private fun cap(s: String) = s.trim().replaceFirstChar { it.uppercase() }

    /** Returns null if no amount could be found. */
    fun parse(text: String, defaultCurrency: String): ExpenseDraft? {
        val raw = NumberWords.replace(text.trim())          // "twenty five thousand dong" is read as "25000 dong"
        if (raw.isEmpty()) return null

        // Which number is the price? "room 302 cost 500 dollars" and "taxi 2 people 300 baht" have several. A number straight before a
        // currency word wins; otherwise the largest one. Numbers above a trillion are slips of the tongue (or the speech service), not prices.
        fun valueOf(m: MatchResult): Double? {
            var v = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
            when (m.groupValues[2].lowercase()) { "k", "thousand" -> v *= 1_000; "million", "m" -> v *= 1_000_000 }
            return v.takeIf { it > 0 && it.isFinite() && it <= 1_000_000_000_000.0 }
        }
        // only the next few characters matter, and only the first dozens of numbers: a long scrap of text must never be scanned over and over
        fun wordAfter(m: MatchResult) = raw.substring(m.range.last + 1, minOf(raw.length, m.range.last + 1 + 24)).trim().split(Regex("""\s+""")).firstOrNull()?.lowercase()?.trim(',', '.')
        val found = amountRegex.findAll(raw).take(60).filter { valueOf(it) != null }.toList()
        val a = found.firstOrNull { m -> wordAfter(m)?.let { it in currencyWords } == true } ?: found.maxByOrNull { valueOf(it)!! } ?: return null
        val value = valueOf(a)!!
        val minor = Math.round(value * 100)

        // currency: a word right after the amount, a 3-letter code, or the default
        val after = raw.substring(a.range.last + 1).trim().split(Regex("""\s+""")).firstOrNull()?.lowercase()?.trim(',', '.')
        val currency = (after?.let { currencyWords[it] })
            ?: raw.split(Regex("""\W+""")).firstNotNullOfOrNull { currencyWords[it.lowercase()] }
            ?: defaultCurrency

        // who shares it
        var others = emptyList<String>()
        var rest = raw
        peopleRegex.find(raw)?.let { m ->
            others = m.groupValues[1].split(Regex("""\s*(?:,|&|\band\b)\s*"""))
                .map { it.trim().trim('.', ',') }
                .filter { it.isNotEmpty() && it.lowercase() !in setOf("me", "myself", "us", "everyone") && it.length <= 20 }
                .map { cap(it) }
            rest = raw.removeRange(m.range)
        }

        var payer = "Me"
        val paidBy = paidByRegex.find(rest) ?: namePaidRegex.find(rest)
        paidBy?.let { m ->
            val who = m.groupValues[1]
            if (who.lowercase() !in filler && who.lowercase() != "i" && who.lowercase() !in setOf("me", "myself")) payer = cap(who)
            rest = rest.removeRange(m.range)
        }

        // title: what is left after removing the amount, the currency word and filler words
        rest = rest.replaceFirst(a.value, " ")
        val words = rest.split(Regex("""[^A-Za-z']+""")).filter { it.isNotEmpty() }
            .filter { it.lowercase() !in filler && it.lowercase() !in currencyWords.keys }
        val title = cap(words.joinToString(" ").ifBlank { "Expense" })

        val people = (listOf("Me") + others + if (payer != "Me") listOf(payer) else emptyList()).distinct()
        return ExpenseDraft(title, minor, currency, payer, people)
    }
}

/** Decides when to offer "set everything up for the country you just arrived in". */
object ArrivalLogic {
    /** True when the phone's country is known and differs from the one last set up (or none was set up yet). */
    fun needsSetup(lastCountry: String?, current: String?): Boolean {
        val c = current?.trim()?.lowercase().orEmpty()
        if (c.isEmpty()) return false
        return c != lastCountry?.trim()?.lowercase()
    }

    /** A flag emoji built from the two-letter country code, or an empty string if it is not valid. */
    fun flag(iso: String?): String {
        val c = iso?.trim()?.uppercase().orEmpty()
        if (c.length != 2 || !c.all { it in 'A'..'Z' }) return ""
        return String(Character.toChars(0x1F1E6 + (c[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (c[1] - 'A')))
    }
}
