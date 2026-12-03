package com.travelmate.app.compare.parsers

import com.travelmate.app.compare.parsers.Txt.isRupee
import com.travelmate.app.compare.parsers.Txt.num

/**
 * Parsers of the sites a person unlocks once (see UnlockStore). Only sites whose page text was really read in a test have one.
 * Page formats recorded on 2026-12-03 (src/test/resources/compare/pages/kayak-bom-del.txt, momondo-bom-del.txt).
 */
object UnlockParsers {
    const val KAYAK = "Kayak"
    const val MOMONDO = "Momondo"

    private val TIME = Regex("""^\d{1,2}:\d{2}(\+\d)?$""")
    private val DUR = Regex("""^\d+h( \d+m)?$""")
    private val CODE = Regex("""^[A-Z]{3}$""")
    private val STOPS = Regex("""^(direct|nonstop|non-stop|\d+ stops?)$""", RegexOption.IGNORE_CASE)

    fun flights(id: String, lines: List<String>): List<FlightRow> = when (id) {
        "kayak" -> kayakFamily(KAYAK, lines)
        "momondo" -> kayakFamily(MOMONDO, lines)
        else -> emptyList()
    }

    /**
     * Kayak and Momondo (one engine). A result card is the lines `22:30 | BOM | 2h 20m | direct | 00:50+1 | DEL | SpiceJet | ₹ 6,489`
     * (a stop reads `1 stop`); "Go to ..." lines and sponsored cards (no times) between cards are ignored.
     */
    fun kayakFamily(site: String, lines: List<String>): List<FlightRow> {
        val out = ArrayList<FlightRow>()
        var i = 0
        while (i + 7 < lines.size) {
            if (TIME.matches(lines[i]) && CODE.matches(lines[i + 1]) && DUR.matches(lines[i + 2]) && STOPS.matches(lines[i + 3]) && TIME.matches(lines[i + 4]) && CODE.matches(lines[i + 5])) {
                val airline = lines[i + 6]
                val price = lines[i + 7]
                if (isRupee(price) && airline.any { it.isLetter() } && !isRupee(airline)) {
                    val stops = lines[i + 3].let { if (it.equals("direct", true)) "Nonstop" else it }
                    out += FlightRow(site, airline, lines[i], lines[i + 4], lines[i + 2], stops, Txt.rupees(num(price)), num(price))
                    i += 8; continue
                }
            }
            i++
        }
        return Txt.uniqueBy(out) { "${it.airline}|${it.depart}|${it.arrive}|${it.priceNum}" }
    }
}
