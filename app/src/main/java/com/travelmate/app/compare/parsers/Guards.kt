package com.travelmate.app.compare.parsers

/**
 * Sanity checks run on every page before its rows are shown, so a soft refusal (empty page, "no results", another city, another currency)
 * is never shown as real prices. Pure Kotlin.
 */
object Guards {
    /** What a page turned out to be. */
    enum class Verdict { OK, BLOCKED, NO_RESULTS, WRONG_PLACE, WRONG_CURRENCY, TOO_FEW, FORMAT_CHANGED, BLANK }

    data class Checked<T>(val verdict: Verdict, val rows: List<T>, val note: String = "")

    const val MIN_FLIGHT_ROWS = 2
    const val MIN_HOTEL_ROWS = 2
    /** INR price ranges that are believable for one adult one way / one room per night. */
    val FLIGHT_INR = 500..1_000_000
    val HOTEL_NIGHT_INR = 150..1_000_000

    private val BLOCK = Regex(
        "access denied|are you a robot|not a robot|captcha|just a moment|bot or not|unusual traffic|verify you are (a )?human|press (&|and) hold|" +
            "pardon our interruption|request blocked|automated (access|queries)|too many requests|attention required|checking your browser|security check|" +
            "you have been blocked|human verification|confirm you are a human|person or a robot|challenge validation|show us your human side|\\brobot\\b",
        RegexOption.IGNORE_CASE)
    private val NO_RESULTS = Regex(
        "no (flights|results|hotels|properties|stays|rooms) (were )?(found|available)|no flights? (match|available)|we couldn.t find|0 results|sold out for|nothing matches|there are no (flights|hotels)|no availability",
        RegexOption.IGNORE_CASE)

    enum class PageKind { RESULTS, BLOCKED, NO_RESULTS, ERROR, BLANK, OTHER }

    private val ERROR_PAGE = Regex("oops|something went wrong|page not found|\\b404\\b|no longer available|error occurred|try again later|service unavailable|temporarily unavailable|not available in your", RegexOption.IGNORE_CASE)

    /**
     * What kind of page is this? (the Classifier of the spike, kept pure). Result rows win; a page that says "no flights found" is an honest empty
     * page even when it also says "Oops" (the spike once called it a block); a robot check is a block; an error page is an error; short text is blank.
     */
    fun classify(text: String, rowCount: Int, http: Int = 0): PageKind {
        if (rowCount >= 2) return PageKind.RESULTS
        if (text.trim().length < 40) return if (http == 403 || http == 429) PageKind.BLOCKED else PageKind.BLANK
        if (NO_RESULTS.containsMatchIn(text.take(8000))) return PageKind.NO_RESULTS
        if (BLOCK.containsMatchIn(text.take(6000)) || http == 403 || http == 429) return PageKind.BLOCKED
        if (ERROR_PAGE.containsMatchIn(text.take(3000))) return PageKind.ERROR
        return PageKind.OTHER
    }

    /** Is this page a robot / rate-limit wall? Only meaningful when it has no result rows (a real list that mentions "robot" in a footer is fine). */
    fun looksBlocked(text: String, rowCount: Int): Boolean = rowCount < 2 && BLOCK.containsMatchIn(text.take(6000))

    fun looksEmpty(text: String): Boolean = NO_RESULTS.containsMatchIn(text.take(8000))

    /** Money written in a currency that is not rupees, while no rupee price is on the page: "USD", "EUR", ... (null when the page is rupees or has none). */
    fun foreignCurrency(text: String): String? {
        val rupee = Regex("₹|\\bINR\\s?\\d|\\bRs\\.?\\s?\\d").containsMatchIn(text)
        if (rupee) return null
        return when {
            Regex("US\\$\\s?\\d|\\$\\s?\\d{2,}").containsMatchIn(text) -> "USD"
            Regex("€\\s?\\d").containsMatchIn(text) -> "EUR"
            Regex("£\\s?\\d").containsMatchIn(text) -> "GBP"
            Regex("\\bAED\\s?\\d").containsMatchIn(text) -> "AED"
            else -> null
        }
    }

    /** The page must name the place: any of [terms] (airport codes, city names) found as a word, ignoring case. */
    fun mentionsAny(text: String, terms: List<String>): Boolean {
        val t = terms.map { it.trim() }.filter { it.length >= 2 }
        if (t.isEmpty()) return true
        return t.any { Regex("(?<![A-Za-z])" + Regex.escape(it) + "(?![A-Za-z])", RegexOption.IGNORE_CASE).containsMatchIn(text) }
    }

    fun checkFlights(text: String, rows: List<FlightRow>, fromTerms: List<String>, toTerms: List<String>, minRows: Int = MIN_FLIGHT_ROWS): Checked<FlightRow> {
        val sane = rows.filter { it.priceNum in FLIGHT_INR }
        val dropped = rows.size - sane.size
        if (text.length < 40) return Checked(Verdict.BLANK, emptyList(), "the page stayed empty")
        if (sane.isEmpty()) {
            if (looksEmpty(text)) return Checked(Verdict.NO_RESULTS, emptyList(), "the site says there are no flights")
            if (looksBlocked(text, 0)) return Checked(Verdict.BLOCKED, emptyList(), "the site showed a robot check")
            foreignCurrency(text)?.let { return Checked(Verdict.WRONG_CURRENCY, emptyList(), "prices are in $it, not rupees: not shown") }
            return Checked(Verdict.FORMAT_CHANGED, emptyList(), "no prices could be read (the page may have changed)")
        }
        if (!mentionsAny(text, fromTerms) || !mentionsAny(text, toTerms)) return Checked(Verdict.WRONG_PLACE, emptyList(), "the page does not mention your airports")
        if (sane.size < minRows) return Checked(Verdict.TOO_FEW, emptyList(), "only ${sane.size} price read: too few to trust")
        return Checked(Verdict.OK, sane, if (dropped > 0) "$dropped implausible price(s) ignored" else "")
    }

    fun checkHotels(text: String, rows: List<HotelRow>, destinationTerms: List<String>, minRows: Int = MIN_HOTEL_ROWS): Checked<HotelRow> {
        val sane = rows.filter { it.priceNum in HOTEL_NIGHT_INR }
        val dropped = rows.size - sane.size
        if (text.length < 40) return Checked(Verdict.BLANK, emptyList(), "the page stayed empty")
        if (sane.isEmpty()) {
            if (looksEmpty(text)) return Checked(Verdict.NO_RESULTS, emptyList(), "the site has no stays for these dates")
            if (looksBlocked(text, 0)) return Checked(Verdict.BLOCKED, emptyList(), "the site showed a robot check")
            foreignCurrency(text)?.let { return Checked(Verdict.WRONG_CURRENCY, emptyList(), "prices are in $it, not rupees: not shown") }
            return Checked(Verdict.FORMAT_CHANGED, emptyList(), "no prices could be read (the page may have changed)")
        }
        // the city must be on the page at least twice (heading and cards); a link that is not honoured shows another city
        val hits = destinationTerms.filter { it.trim().length >= 2 }.sumOf { Regex(Regex.escape(it.trim()), RegexOption.IGNORE_CASE).findAll(text).count() }
        if (destinationTerms.any { it.trim().length >= 2 } && hits < 2) return Checked(Verdict.WRONG_PLACE, emptyList(), "the page does not show ${destinationTerms.first()}")
        if (sane.size < minRows) return Checked(Verdict.TOO_FEW, emptyList(), "only ${sane.size} price read: too few to trust")
        return Checked(Verdict.OK, sane, if (dropped > 0) "$dropped implausible price(s) ignored" else "")
    }
}
