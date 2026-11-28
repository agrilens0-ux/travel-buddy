package com.travelmate.app.logic

/** Finds prices in text read from a menu, sign or conversation, and shows them in your home currency. */
object Prices {
    data class Converted(val original: Double, val inHome: Double)

    // not part of a time (12:30), a percentage (10%) or a longer number; thousands may be separated by . , or a space
    // A space only joins thousands when there are at least two groups ("1 234 567"). One lone group ("2 120") is usually a quantity next to
    // a price ("Combo 2 120,000"), and merging them would show a price twenty times too big.
    private val number = Regex("""(?<![\d:.,])\d{1,3}(?:\s\d{3}){2,}(?:[.,]\d{1,2})?(?![\d:%])|(?<![\d:.,])\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?(?![\d:%])|(?<![\d:.,])\d+(?:[.,]\d{1,2})?(?![\d:%])""")

    /**
     * The amounts in [text], in the order they appear. Small whole numbers (under 10) are skipped, because on a menu they are
     * usually a quantity or a list number, and numbers of 10 or more digits are skipped because they are phone numbers.
     */
    fun extract(text: String, max: Int = 4): List<Double> =
        number.findAll(text).mapNotNull { m ->
            val raw = m.value
            if (raw.count { it.isDigit() } >= 10) return@mapNotNull null
            val v = ReceiptParser.normalize(raw)?.toDoubleOrNull() ?: return@mapNotNull null
            if (v < 10.0 && '.' !in raw && ',' !in raw) null else v
        }.take(max).toList()

    /** The prices in [text] converted from [from] to [to] with saved [rates]. Empty if the currencies match or no rate is saved. */
    fun convertAll(text: String, from: String?, to: String, rates: Map<String, Double>): List<Converted> {
        if (from == null || from == to || rates.isEmpty()) return emptyList()
        return extract(text).mapNotNull { v -> CurrencyLogic.convert(v, from, to, rates)?.let { Converted(v, it) } }
    }
}
