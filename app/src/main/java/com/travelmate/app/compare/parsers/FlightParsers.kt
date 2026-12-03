package com.travelmate.app.compare.parsers

import com.travelmate.app.compare.parsers.Txt.isRupee
import com.travelmate.app.compare.parsers.Txt.num

/**
 * Flight page text (lines) -> rows. Pure Kotlin. Each parser reads the text formats recorded on 2026-12-03 (docs/compare/SPIKE-REPORT.md, section 2)
 * and the COMPARE reference parsers (fixtures/parsers.json). When a site changes its page: record the page text as a new fixture first, then fix.
 */
object FlightParsers {
    const val GOOGLE = "Google Flights"
    const val SKIPLAGGED = "Skiplagged"
    const val BOOKING = "Booking.com Flights"
    const val HAPPY = "HappyFares"
    const val TRIP = "Trip.com"
    const val CLEARTRIP = "Cleartrip"
    const val EDREAMS = "eDreams"

    private val G_TIME = Regex("^\\d{1,2}:\\d{2} ?[AP]M(\\+\\d)?$")
    private val G_IATA = Regex("^[A-Z]{3}$")
    private val G_PRICE = Regex("^₹\\s?\\d[\\d,]*$")
    private val G_DETAIL = Regex("^(Nonstop|\\d+ stops?)(\\d+ hr)?(?: ?(\\d+ min))?(.*)$")
    private val NOT_AN_AIRLINE = Regex("AM|PM|\\bhr\\b|\\bmin\\b|stop|\\bkg\\b|CO2|emission|Separate|Avoids|trees|layover", RegexOption.IGNORE_CASE)

    /**
     * Google Flights result list. A row (as text lines): `6:00 AM | BOM | 8:10 AM | DEL | ₹6,584 | Nonstop2 hr 10 minIndiGo | -17% emissions`.
     * Rows with "Price unavailable" are skipped. Next-day arrivals read `12:50 AM+1`.
     */
    fun googleFlights(lines: List<String>): List<FlightRow> {
        val out = ArrayList<FlightRow>()
        var i = 0
        while (i < lines.size - 5) {
            if (G_TIME.matches(lines[i]) && G_IATA.matches(lines[i + 1]) && G_TIME.matches(lines[i + 2]) && G_IATA.matches(lines[i + 3])) {
                val dep = lines[i]; val arr = lines[i + 2]
                var price = ""; var detail: MatchResult? = null; var detailAt = -1
                var j = i + 4
                while (j < minOf(lines.size, i + 12)) {
                    val l = lines[j]
                    if (G_TIME.matches(l) && j + 1 < lines.size && G_IATA.matches(lines[j + 1])) break      // the next flight starts
                    if (price.isEmpty() && G_PRICE.matches(l)) price = l
                    else if (detail == null) { val m = G_DETAIL.find(l); if (m != null) { detail = m; detailAt = j } }
                    if (price.isNotEmpty() && detail != null) break
                    j++
                }
                if (price.isNotEmpty() && detail != null) {
                    val d = detail
                    val rest = d.groupValues[4].trim()
                    val airline = cleanGoogleAirline(rest.ifBlank { lines.getOrNull(detailAt + 1).orEmpty() }.trim())
                    val dur = (d.groupValues[2].ifBlank { "" } + (if (d.groupValues[3].isNotBlank()) " " + d.groupValues[3] else "")).trim()
                    if (Regex("[A-Za-z]{3,}").containsMatchIn(airline) && !NOT_AN_AIRLINE.containsMatchIn(airline)) {
                        out += FlightRow(GOOGLE, airline, dep, arr, dur, if (d.groupValues[1] == "Nonstop") "Nonstop" else d.groupValues[1], price.replace(" ", ""), num(price))
                    }
                }
                i += 4
            } else i++
        }
        return out.filter { it.priceNum > 0 }
    }

    private val GLUED = Regex("^(.+?[a-z])(Air India Express|Air India|IndiGo|SpiceJet|Akasa Air|Vistara|Alliance Air)$")

    /** Google writes a code-share as two names with no space ("Air India ExpressAir India"): the first is the airline sold. */
    fun cleanGoogleAirline(a: String): String = GLUED.find(a)?.groupValues?.get(1) ?: a

    /** Booking.com says "Air India, operated by Air India Express": the airline sold is the part before the comma. */
    fun cleanOperatedBy(a: String): String = a.substringBefore(", operated by").trim()

    private val SK_SELECT = Regex("^Select flight from ([A-Z]{3}) at (\\d{1,2}:\\d{2} ?[AP]M) to ([A-Z]{3}) at (\\d{1,2}:\\d{2} ?[AP]M)$")
    private val SK_DUR = Regex("^\\d+h(\\s?\\d+\\s?min)?$")
    private val SK_STOPS = Regex("^(Nonstop|\\d+ Stops?)$", RegexOption.IGNORE_CASE)
    private val SK_TIME = Regex("^\\d{1,2}:\\d{2}\\s?[AP]M$")

    /** Number of "hidden city" cards (flagged "Skiplagging") left out by the last [skiplagged] call on this thread. */
    @JvmStatic val hiddenCityLeftOut = ThreadLocal<Int>()

    /**
     * Skiplagged. Current layout: each card starts with `Select flight from BOM at 7:30 AM to DEL at 9:50 AM` and holds times, route, stops,
     * duration, airline, price. Older layout (COMPARE fixture): the card ends with a `Select` line. Cards flagged "Skiplagging" are hidden-city
     * tickets (the plane really goes elsewhere): they are left out, never mixed into the list.
     */
    fun skiplagged(lines: List<String>): List<FlightRow> {
        hiddenCityLeftOut.set(0)
        val starts = lines.indices.filter { SK_SELECT.matches(lines[it]) }
        if (starts.isEmpty()) return skiplaggedLegacy(lines)
        val out = ArrayList<FlightRow>()
        var hidden = 0
        for ((n, s) in starts.withIndex()) {
            val e = if (n + 1 < starts.size) starts[n + 1] else lines.size
            val m = SK_SELECT.find(lines[s])!!
            val full = lines.subList(s + 1, e)
            val priceIdx = full.indexOfFirst { isRupee(it) }
            if (priceIdx < 1) continue
            val block = full.subList(0, priceIdx + 1)          // the card ends at its price (the last card must not swallow the page footer)
            if (block.any { it == "Skiplagging" }) { hidden++; continue }
            val stops = block.firstOrNull { SK_STOPS.matches(it) } ?: ""
            val dur = block.firstOrNull { SK_DUR.matches(it) } ?: ""
            val airline = block[priceIdx - 1]
            if (stops.isEmpty() || dur.isEmpty()) continue          // a real card always has stops and a duration (an app banner or ad does not)
            if (SK_TIME.matches(airline) || SK_DUR.matches(airline) || SK_STOPS.matches(airline) || airline == "Select") continue
            val price = block[priceIdx]
            out += FlightRow(SKIPLAGGED, airline, m.groupValues[2], m.groupValues[4], dur.replace(Regex("\\s+min"), "m").replace(Regex("\\s+"), " "), stops,
                price.replace(" ", ""), num(price))
        }
        hiddenCityLeftOut.set(hidden)
        return out
    }

    private fun skiplaggedLegacy(lines: List<String>): List<FlightRow> {
        val out = ArrayList<FlightRow>()
        var prev = lines.indexOfFirst { Regex("^Choose (departing|returning) flight", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        var s = prev + 1
        while (s < lines.size) {
            if (lines[s] != "Select") { s++; continue }
            val price = lines.getOrNull(s - 1) ?: ""; val duration = lines.getOrNull(s - 2) ?: ""; val stops = lines.getOrNull(s - 3) ?: ""; val airline = lines.getOrNull(s + 1)
            val times = lines.subList(maxOf(prev + 1, 0), s).filter { SK_TIME.matches(it) }
            prev = s + 1
            if (isRupee(price) && airline != null && !SK_TIME.matches(airline) && airline != "Select") {
                out += FlightRow(SKIPLAGGED, airline, times.getOrElse(0) { "" }, times.getOrElse(1) { "" }, duration.replace(Regex("\\s+min"), "m").replace(Regex("\\s+"), " "), stops,
                    price.replace(" ", ""), num(price))
            }
            s++
        }
        return out
    }

    private val BK_OPTION = Regex("^Flight option \\d+ of \\d+$")
    private val BK_TIME = Regex("^\\d{1,2}:\\d{2} ?[AP]M$")
    private val BK_DATE = Regex("^[A-Z][a-z]{2} \\d{1,2}$")
    private val BK_PRICE = Regex("^INR\\s?(\\d[\\d,]*)$")
    private val BK_STOPS = Regex("^(Direct|\\d+ stops?)$", RegexOption.IGNORE_CASE)
    private val BK_DUR = Regex("^\\d+h(\\s?\\d+m)?$")
    private val BK_FARE = Regex("^(Saver|Standard|Flex|Basic|Light|Economy|Classic|Value|Comfort|Flexible)( .*)?$", RegexOption.IGNORE_CASE)

    /** Booking.com Flights: `Flight option 2 of 15 | ... | 6:00 AM | BOM | · | Dec 17 | Direct | 2h 10m | 2 hours 10 minutes | 8:10 AM | DEL | · | Dec 17 | IndiGo | Saver | INR6,940 | View details`. */
    fun bookingFlights(lines: List<String>): List<FlightRow> {
        val starts = lines.indices.filter { BK_OPTION.matches(lines[it]) }
        val out = ArrayList<FlightRow>()
        for ((n, s) in starts.withIndex()) {
            val e = if (n + 1 < starts.size) starts[n + 1] else lines.size
            val block = lines.subList(s + 1, e)
            val priceIdx = block.indexOfFirst { BK_PRICE.matches(it) }
            if (priceIdx < 0) continue
            val times = block.filter { BK_TIME.matches(it) }
            if (times.size < 2) continue
            val arrIdx = block.indexOfFirst { it == times[1] }
            // the airline is the first real line after the arrival date, before the fare name and the price
            var airline = ""
            var k = arrIdx + 1
            while (k < priceIdx) {
                val l = block[k]
                if (l.isNotBlank() && l != "·" && !BK_DATE.matches(l) && !BK_FARE.matches(l) && !BK_TIME.matches(l) && !Regex("^[A-Z]{3}$").matches(l) && Regex("[A-Za-z]{3,}").containsMatchIn(l)) { airline = cleanOperatedBy(l); break }
                k++
            }
            if (airline.isBlank()) continue
            val stops = block.firstOrNull { BK_STOPS.matches(it) } ?: ""
            val dur = block.firstOrNull { BK_DUR.matches(it) } ?: ""
            val amount = BK_PRICE.find(block[priceIdx])!!.groupValues[1]
            out += FlightRow(BOOKING, airline, times[0], times[1], dur, if (stops.equals("Direct", true)) "Non-stop" else stops, "INR$amount", num(amount))
        }
        return out
    }

    private val HF_CODE = Regex("^[A-Z0-9]{2}-\\d{1,4}$")
    private val HF_TIME = Regex("^\\d{2}:\\d{2}$")
    private val HF_DUR = Regex("^(\\d+)h\\s?:\\s?(\\d+)m$")
    private val HF_STOPS = Regex("^(Non-?stop|\\d+ (Stops?|changes?))$", RegexOption.IGNORE_CASE)

    /**
     * HappyFares (domestic India). A card: `Air India | AI-2928 | 06:30 | BOM (T: 2) | 02h : 15m | 08:45 | DEL (T: 3) | Non-stop | Airbus A320neo | ₹7,427 | ₹7,227 | Lock this fare | ₹200 instant off`.
     * The first amount is struck through, the second is the fare charged; a "₹200 instant off" line is a discount, not a fare.
     */
    fun happyFares(lines: List<String>): List<FlightRow> {
        // a connecting flight has one more line (a number such as "603") between the flight code and the first time
        val codes = lines.indices.filter { it > 0 && HF_CODE.matches(lines[it]) && (1..3).any { k -> HF_TIME.matches(lines.getOrElse(it + k) { "" }) } }
        val out = ArrayList<FlightRow>()
        for ((n, c) in codes.withIndex()) {
            val e = if (n + 1 < codes.size) codes[n + 1] - 1 else lines.size
            val block = lines.subList(c + 1, maxOf(c + 1, e))
            val times = block.filter { HF_TIME.matches(it) }
            val dm = block.mapNotNull { HF_DUR.find(it) }.firstOrNull()
            val stops = block.firstOrNull { HF_STOPS.matches(it) } ?: ""
            val prices = block.filter { isRupee(it) }.take(2)
            if (prices.isEmpty() || times.size < 2) continue
            val charged = if (prices.size == 2 && num(prices[1]) < num(prices[0])) prices[1] else prices[0]
            val dur = dm?.let { "${it.groupValues[1].toInt()}h ${it.groupValues[2]}m" } ?: ""
            out += FlightRow(HAPPY, lines[c - 1], times[0], times[1], dur, if (stops.equals("Nonstop", true)) "Non-stop" else stops.replace(Regex("(?i)change"), "stop"), charged.replace(" ", ""), num(charged))
        }
        return Txt.uniqueBy(out) { "${it.airline}|${it.depart}|${it.priceNum}" }
    }

    private val TR_TIME = Regex("^\\d{1,2}:\\d{2}$")
    private val TR_DUR = Regex("^\\d+h(\\s?\\d+m)?$")
    private val TR_SKIP = Regex("^(Discounted fare|Included|Carry-on|Checked|Direct|Select|Student|International Student|Youth|Senior|Country|Group|Trip\\.com|Sign in|Continue|More Options|By signing|Submit|Airbus|Boeing|ATR|Embraer|Bombardier|-?\\d+%|\\+\\d$|Free|Not included|\\d+ (kg|pcs)|Download|Get the|Get our|Scan |Install|Open in|Offer|Coupon|Save |Book |Price|Flight details|Baggage|Refund|Show |Hide |View |Details)", RegexOption.IGNORE_CASE)

    /**
     * Trip.com as the phone shows it (the site redirects to its mobile layout): `06:00 | 2h 10m | 08:10 | BOM T2 | DEL T1 | ₹ 7,469 | ₹ 7,657 | IndiGo | Airbus A321neo`.
     * Two prices per card: the lower one is the one in the day strip (checked on the page), so it is taken.
     */
    fun tripCom(lines: List<String>): List<FlightRow> {
        val starts = lines.indices.filter { it + 2 < lines.size && TR_TIME.matches(lines[it]) && TR_DUR.matches(lines[it + 1]) && TR_TIME.matches(lines[it + 2]) }
        val out = ArrayList<FlightRow>()
        for ((n, s) in starts.withIndex()) {
            val e = if (n + 1 < starts.size) starts[n + 1] else lines.size
            val block = lines.subList(s, e)
            val prices = block.filter { isRupee(it) }.map { num(it) }
            if (prices.isEmpty()) continue
            val lastPrice = block.indexOfLast { isRupee(it) }
            var airline = ""
            for (k in lastPrice + 1 until block.size) {
                val l = block[k]
                if (Regex("^Trip\\.com offers").containsMatchIn(l)) break
                if (TR_SKIP.containsMatchIn(l) || l.contains('₹') || l == "-" || Regex("^(Business|Economy|Premium|First)\\b").containsMatchIn(l)) continue
                if (Regex("[A-Za-z]{3,}").containsMatchIn(l) && l.length < 45) { airline = l; break }
            }
            if (airline.isBlank()) continue
            val layovers = block.count { Regex("^\\d+[hm].*\\sin\\s").containsMatchIn(it) }
            val explicit = block.firstOrNull { Regex("^(non-?stop|direct|\\d+ stops?)$", RegexOption.IGNORE_CASE).matches(it) }
            val stops = explicit ?: if (layovers == 0) "Non-stop" else "$layovers ${if (layovers == 1) "stop" else "stops"}"
            val low = prices.min()
            out += FlightRow(TRIP, airline, block[0], block[2], block[1], stops, Txt.rupees(low), low)
        }
        return Txt.uniqueBy(out) { "${it.airline}|${it.depart}|${it.arrive}|${it.priceNum}" }
    }

    private val ED_TIME = Regex("^\\d{1,2}:\\d{2}$")
    private val ED_DUR = Regex("^(\\d+h)?\\s?(\\d+')?$")
    private val ED_PLACE = Regex("^.+\\(([A-Z]{3})\\)$")
    private val ED_STOPS = Regex("^(Direct|\\d+ stops?)$", RegexOption.IGNORE_CASE)

    /**
     * eDreams. A card: `DEPARTURE | · Akasa Air | 18:35 | 2h 25' | Direct | 21:00 | Mumbai (BOM) | Delhi (DEL) | Hand luggage | Only 3 tickets left! | ₹8,853 | Per passenger | Select`.
     * The page also lists nearby airports (BOM to HDO) as cards: only the airport pair most cards have is kept, so the list is for the asked route.
     */
    fun eDreams(lines: List<String>): List<FlightRow> {
        val starts = lines.indices.filter { lines[it].startsWith("· ") && it + 5 < lines.size && ED_TIME.matches(lines[it + 1]) }
        class Card(val row: FlightRow, val route: String)
        val cards = ArrayList<Card>()
        for ((n, s) in starts.withIndex()) {
            val e = if (n + 1 < starts.size) starts[n + 1] else lines.size
            val b = lines.subList(s, e)
            val dur = b.getOrNull(2) ?: ""; val stops = b.getOrNull(3) ?: ""
            if (dur.isEmpty() || !ED_DUR.matches(dur) || !ED_STOPS.matches(stops) || !ED_TIME.matches(b.getOrNull(4) ?: "")) continue
            val from = ED_PLACE.find(b.getOrNull(5) ?: "")?.groupValues?.get(1) ?: continue
            val to = ED_PLACE.find(b.getOrNull(6) ?: "")?.groupValues?.get(1) ?: continue
            val priceAt = b.indexOfFirst { isRupee(it) }
            if (priceAt < 0) continue
            val airline = b[0].removePrefix("· ").trim()
            if (airline.isBlank()) continue
            val price = b[priceAt]
            cards += Card(FlightRow(EDREAMS, airline, b[1], b[4], dur.replace("'", "m").trim(), if (stops.equals("Direct", true)) "Non-stop" else stops, price.replace(" ", ""), num(price)), "$from-$to")
        }
        val main = cards.groupingBy { it.route }.eachCount().maxByOrNull { it.value }?.key ?: return emptyList()
        return Txt.uniqueBy(cards.filter { it.route == main }.map { it.row }) { "${it.airline}|${it.depart}|${it.arrive}|${it.priceNum}" }
    }

    private val CT_CODE = Regex("^[A-Z0-9]{2}[ -]\\d{1,4}$")
    private val CT_TIME = Regex("^\\d{2}:\\d{2}$")
    private val CT_DUR = Regex("^\\d+h( \\d+m)?$")
    private val CT_STOPS = Regex("^(Non[ -]?stop|\\d+ Stops?)$", RegexOption.IGNORE_CASE)

    /**
     * Cleartrip. Two layouts were seen (the site switches between them): (A) `SpiceJet | SG 613 | 22:30 | Mumbai | 2h 20m | Non stop | 00:50 | 18 Dec | New Delhi | ₹6,911 | Book`, and
     * (B) `Air India Express | IX-1464 | 05:30 | 2h 5m | Non-stop | 07:35 | ₹7,213 | Book`. The first price line after the arrival is the fare. Cards of another airport
     * (a `Flight departs from nearby airport` line above, or a `Navi Mumbai (NMI)` place line) are dropped. The same card is often listed twice: kept once.
     */
    fun cleartrip(lines: List<String>): List<FlightRow> {
        val starts = lines.indices.filter { it > 0 && CT_CODE.matches(lines[it]) && CT_TIME.matches(lines.getOrElse(it + 1) { "" }) }
        val out = ArrayList<FlightRow>()
        for ((n, s) in starts.withIndex()) {
            val e = if (n + 1 < starts.size) starts[n + 1] - 1 else lines.size
            val b = lines.subList(s + 1, maxOf(s + 1, e))          // b[0] = departure time
            if (lines.subList(maxOf(0, s - 6), s).any { it.contains("nearby airport", true) }) continue
            val priceAt = b.indexOfFirst { isRupee(it) }
            if (priceAt < 3) continue
            val card = b.subList(0, priceAt)
            if (card.any { Regex("\\([A-Z]{3}\\)$").containsMatchIn(it) }) continue
            val times = card.filter { CT_TIME.matches(it) }
            val dur = card.firstOrNull { CT_DUR.matches(it) } ?: continue
            val stops = card.firstOrNull { CT_STOPS.matches(it) } ?: continue
            if (times.size < 2) continue
            val airline = lines[s - 1]
            if (airline.isBlank() || CT_TIME.matches(airline) || airline == "Book" || airline.contains("nearby airport", true) || airline.startsWith("Partial")) continue
            out += FlightRow(CLEARTRIP, airline, times[0], times[1], dur, if (stops.startsWith("Non", true)) "Non-stop" else stops.replace("Stops", "stops").replace("Stop", "stop"), b[priceAt].replace(" ", ""), num(b[priceAt]))
        }
        return Txt.uniqueBy(out) { "${it.airline}|${it.depart}|${it.arrive}|${it.priceNum}" }
    }

    /** A card of the COMPARE reference layout (kind "trip"): the card ends at its `Select` line; used by the shared fixture and as a fallback. */
    data class TripCard(val airline: String, val depart: String, val arrive: String, val duration: String, val stops: String, val priceNum: Int, val prices: List<Int>)

    fun tripCardsReference(lines: List<String>): List<TripCard> {
        val cards = ArrayList<TripCard>()
        var prev = -1
        lines.forEachIndexed { e, l ->
            if (l != "Select") return@forEachIndexed
            val block = lines.subList(prev + 1, e)
            prev = e
            val times = block.withIndex().filter { TR_TIME.matches(it.value) }
            if (times.size < 2) return@forEachIndexed
            val t = times[0].index
            val duration = block.firstOrNull { TR_DUR.matches(it) } ?: ""
            var stops = block.firstOrNull { Regex("^(non-?stop|direct|\\d+ stops?)$", RegexOption.IGNORE_CASE).matches(it) } ?: ""
            if (stops.isEmpty()) {
                val n = block.count { Regex("^\\d+[hm].*\\sin\\s").containsMatchIn(it) }
                stops = if (n == 0) "Non-stop" else "$n ${if (n == 1) "stop" else "stops"}"
            }
            val airline = block.getOrNull(t - 1) ?: return@forEachIndexed
            val prices = block.subList(t, block.size).filter { isRupee(it) }.map { num(it) }
            if (airline.isBlank() || prices.isEmpty()) return@forEachIndexed
            cards += TripCard(airline.trim(), times[0].value, times[1].value, duration, stops, prices[0], prices)
        }
        return cards
    }

    private val MONTHS = mapOf("Jan" to 0, "Feb" to 1, "Mar" to 2, "Apr" to 3, "May" to 4, "Jun" to 5, "Jul" to 6, "Aug" to 7, "Sep" to 8, "Oct" to 9, "Nov" to 10, "Dec" to 11)

    /** The Trip.com strip of nearby days: `Wed, Dec 2` then `₹ 16,796` (`View` = not loaded). Port of COMPARE parseCalendar. */
    fun tripCalendar(lines: List<String>, dep: String): List<DayPrice> {
        val (dy, dm) = dep.split("-").map { it.toInt() }.let { it[0] to it[1] }
        val out = ArrayList<DayPrice>()
        for (i in 0 until lines.size - 1) {
            val m = Regex("^(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun),\\s(\\w{3})\\s(\\d{1,2})$").find(lines[i]) ?: continue
            val mon = MONTHS[m.groupValues[1]] ?: continue
            if (!isRupee(lines[i + 1])) continue
            var year = dy
            if (mon < dm - 1 - 6) year++ else if (mon > dm - 1 + 6) year--
            val date = "%04d-%02d-%02d".format(year, mon + 1, m.groupValues[2].toInt())
            if (out.none { it.date == date }) out += DayPrice(date, lines[i], lines[i + 1].replace(Regex("\\s"), ""), num(lines[i + 1]))
        }
        return out
    }
}
