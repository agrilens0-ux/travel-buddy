package com.travelbuddy.sitelab

/** Finds prices in page text and decides what kind of page it is. Pure functions, no Android: easy to unit test and to move into the main app. */
object Classifier {
    data class Found(val count: Int, val min: Long, val currency: String, val rows: List<String>)

    private val amount = Regex("""(₹|Rs\.?|INR|US\$|\$|€|£|AED)\s?(\d{1,3}(?:,\d{2,3})+|\d{2,7})(?:\.\d{1,2})?""")
    private val filterLine = Regex("""^(Under|Above|Over|Below)\b|(₹|Rs\.?|\$|€|£)\s?\d[\d,]*\s*(–|-|to)\s*(₹|Rs\.?|\$|€|£)?\s?\d|&\s?above|\band above\b|^\d[\d,]*\+$|\boff\b|cashback|instant|convenience|discount|coupon|\bsave\b|\bupto\b|\bup to\b|\bfee\b|credit""", RegexOption.IGNORE_CASE)
    private fun plausible(cur: String, v: Long) = when (cur) {
        "₹", "Rs", "Rs.", "INR" -> v in 300..3_000_000
        "AED" -> v in 100..100_000
        else -> v in 20..30_000
    }
    private fun cur(c: String) = when (c) { "₹", "Rs", "Rs.", "INR" -> "INR"; "$", "US$" -> "USD"; "€" -> "EUR"; "£" -> "GBP"; else -> c }

    fun findPrices(text: String): Found {
        var n = 0; var min = Long.MAX_VALUE; var minCur = ""
        val rows = LinkedHashSet<String>()
        val lines = text.split('\n').map { it.trim() }
        for ((i, line) in lines.withIndex()) {
            var any = false
            if (filterLine.containsMatchIn(line)) continue      // price-bucket filters ("Under ₹1,500", "₹1,501 - ₹2,000") are not prices
            for (m in amount.findAll(line)) {
                val v = m.groupValues[2].replace(",", "").toLongOrNull() ?: continue
                if (!plausible(m.groupValues[1], v)) continue
                any = true; n++
                // the lowest price in the page's own currency family: INR first, because the app is rupees first
                val c = cur(m.groupValues[1])
                val better = minCur.isEmpty() || (c == "INR" && minCur != "INR") || (c == minCur && v < min)
                if (better) { min = v; minCur = c }
            }
            if (any && rows.size < 14) rows += lines.subList(maxOf(0, i - 4), i + 1).filter { it.isNotEmpty() }.joinToString(" | ").take(220)
        }
        return Found(n, if (n == 0) 0 else min, minCur, rows.toList())
    }

    private val blocked = Regex(
        "access denied|are you a robot|not a robot|captcha|just a moment|bot or not|unusual traffic|verify you are (a )?human|" +
            "press (&|and) hold|pardon our interruption|request blocked|automated (access|queries)|too many requests|attention required|" +
            "checking your browser|security check|you have been blocked|human verification|confirm you are a human|incident id|reference #|" +
            "person or a robot|challenge validation|\\brobot\\b",
        RegexOption.IGNORE_CASE)
    private val blockedShort = Regex("\\b(403|429)\\b|forbidden", RegexOption.IGNORE_CASE)
    private val errorPage = Regex("oops|something went wrong|page not found|\\b404\\b|no longer available|couldn't find|error occurred|try again later|service unavailable|temporarily unavailable|not available in your", RegexOption.IGNORE_CASE)

    private val timeTok = Regex("""\b\d{1,2}:\d{2}\b""")
    private val hotelTok = Regex("per night|/ ?night|\\breviews?\\b|\\bnight\\b|taxes", RegexOption.IGNORE_CASE)

    /** True when the page looks like real results (not a form or promo strip). */
    fun resultsMarker(site: SiteDef, text: String, f: Found): Boolean {
        site.waitRegex?.let { return Regex(it).containsMatchIn(text) }
        if (f.count < 5) return false
        return if (site.kind == Kind.FLIGHTS) timeTok.findAll(text).take(6).count() >= 4 else hotelTok.findAll(text).take(8).count() >= 4
    }

    fun classify(site: SiteDef, text: String, f: Found, http: Int, pageStarted: Boolean, marker: Boolean): Pair<PageState, String> {
        val len = text.substringAfter('\n').length      // the first line is the page title, added by the reader
        if (f.count >= 5 && (site.waitRegex == null || marker)) {
            return PageState.PRICES to if (marker) "" else "prices present but no results marker (guess)"
        }
        if (len < 40 && blocked.containsMatchIn(text.substringBefore('\n'))) return PageState.BLOCKED to "challenge page (title: ${text.substringBefore('\n').take(40)})"
        if (len < 40) return if (!pageStarted) PageState.NO_LOAD to "nothing loaded" else if (http in 400..599) httpState(http) else PageState.BLANK to "page text empty"
        if (blocked.containsMatchIn(text) && (f.count < 5 || len < 3000)) return PageState.BLOCKED to "robot check text: " + (blocked.find(text)?.value ?: "")
        if ((http == 403 || http == 429) && f.count < 5) return PageState.BLOCKED to "HTTP $http"
        if (len < 1500 && blockedShort.containsMatchIn(text) && f.count < 5) return PageState.BLOCKED to "403/429 page"
        if (errorPage.containsMatchIn(text) && (len < 3000 || f.count < 5)) return PageState.ERROR to "error page: " + (errorPage.find(text)?.value ?: "")
        if (http in 400..599) return httpState(http)
        if (f.count >= 5) return PageState.FORM_ONLY to "prices on page (${f.count}) but no results marker: promotions or form"
        return PageState.FORM_ONLY to if (f.count > 0) "few prices (${f.count}): form/promo" else "form or content without prices"
    }

    private fun httpState(code: Int) = if (code == 403 || code == 429) PageState.BLOCKED to "HTTP $code" else PageState.ERROR to "HTTP $code"
}
