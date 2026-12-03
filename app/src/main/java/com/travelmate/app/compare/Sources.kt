package com.travelmate.app.compare

import com.travelmate.app.compare.parsers.FlightParsers
import com.travelmate.app.compare.parsers.FlightRow
import com.travelmate.app.compare.parsers.Guards
import com.travelmate.app.compare.parsers.HotelParsers
import com.travelmate.app.compare.parsers.HotelRow
import com.travelmate.app.compare.parsers.Txt
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareLinks
import com.travelmate.app.logic.compare.CompareQuery
import java.net.URLEncoder
import java.time.LocalDate

/**
 * One website the app can read prices from. [name] is the same text as the Layer 1 link name ([linkName]), so a result row can offer
 * its Open button. Timing and interactions come from the spike (docs/compare/SPIKE-REPORT.md).
 */
data class LiveSource(
    val id: String,
    val name: String,
    val kind: CompareKind,
    val defaultOn: Boolean,
    val linkName: String,
    /** Rows needed before the page counts as "results are here". */
    val readyRows: Int,
    val scrolls: Int = 0,
    val scrollPx: Int = 2500,
    val clicks: List<String> = emptyList(),
    val timeoutMs: Long = 40_000,
    val settleMs: Long = 1_200,
    val retryOnEmpty: Boolean = false,
    /** Measured download per search in MB (spike, one site at a time, images and fonts blocked). */
    val mb: Double,
    /** One short line for the Sources sheet. */
    val about: String,
    /** Heavy or best-effort page: runs after the light sites (so their rows show first) and may use the extra time of the search budget. */
    val late: Boolean = false,
)

/** Why a source was not run for this query (shown as a "skipped" chip with the reason). */
data class Skip(val reason: String)

object LiveSources {
    val GOOGLE = LiveSource("gf", FlightParsers.GOOGLE, CompareKind.FLIGHTS, true, "Google Flights", 4, scrolls = 0, mb = 1.4, about = "Many airlines, fast")
    val SKIPLAGGED = LiveSource("sk", FlightParsers.SKIPLAGGED, CompareKind.FLIGHTS, true, "Skiplagged", 3, scrolls = 3, mb = 1.2, about = "Cheap fares; tricky hidden-city tickets are left out")
    val BOOKING_FLIGHTS = LiveSource("bkf", FlightParsers.BOOKING, CompareKind.FLIGHTS, true, "Booking.com Flights", 3, mb = 3.2, about = "Prices in rupees")
    val HAPPY = LiveSource("hf", FlightParsers.HAPPY, CompareKind.FLIGHTS, true, "HappyFares", 3, mb = 3.0, about = "Domestic India flights only")
    val TRIP = LiveSource("trip", FlightParsers.TRIP, CompareKind.FLIGHTS, true, "Trip.com", 3, mb = 6.9, about = "Heavier page, about 7 MB")

    val OYO = LiveSource("oyo", HotelParsers.OYO, CompareKind.HOTELS, true, "OYO", 3, scrolls = 2, scrollPx = 3000, mb = 1.4, about = "OYO hotels only, India only")
    val FAB = LiveSource("fab", HotelParsers.FAB, CompareKind.HOTELS, true, "FabHotels", 3, scrolls = 2, scrollPx = 3000, mb = 0.9, about = "FabHotels only, India only")
    val TREEBO = LiveSource("treebo", HotelParsers.TREEBO, CompareKind.HOTELS, true, "Treebo", 3, scrolls = 2, scrollPx = 3000, mb = 2.3, about = "Treebo hotels only, India only")
    val BOOKING = LiveSource("bk", HotelParsers.BOOKING, CompareKind.HOTELS, true, "Booking.com", 3, scrolls = 2, scrollPx = 3000, clicks = listOf("load more results"), retryOnEmpty = true, mb = 3.6, about = "Many hotels, most countries")
    val AIRBNB = LiveSource("abb", HotelParsers.AIRBNB, CompareKind.HOTELS, false, "Airbnb", 5, mb = 5.5, about = "Homes and apartments, not hotels; off unless you switch it on")

    val CLEARTRIP = LiveSource("ct", FlightParsers.CLEARTRIP, CompareKind.FLIGHTS, false, "Cleartrip", 3, scrolls = 2, mb = 3.7, late = true, about = "Best effort, off unless you switch it on: often shows too few flights")
    val EDREAMS = LiveSource("ed", FlightParsers.EDREAMS, CompareKind.FLIGHTS, false, "eDreams", 3, scrolls = 3, timeoutMs = 45_000, mb = 14.5, late = true, about = "Heavy: about 15 MB, read last; off unless you switch it on; prices often higher than other sites")
    val GOOGLE_HOTELS = LiveSource("gh", HotelParsers.GOOGLE_HOTELS, CompareKind.HOTELS, false, "Google Hotels", 3, scrolls = 1, mb = 6.9, late = true, about = "Best effort, off unless you switch it on: nightly price, rupees only, Google sometimes shows no results")

    val ALL: List<LiveSource> = listOf(GOOGLE, SKIPLAGGED, BOOKING_FLIGHTS, HAPPY, TRIP, CLEARTRIP, EDREAMS, OYO, FAB, TREEBO, BOOKING, GOOGLE_HOTELS, AIRBNB) + UnlockSources.ALL          // + the sites a person unlocks once
    fun of(kind: CompareKind) = ALL.filter { it.kind == kind }
    fun byId(id: String) = ALL.firstOrNull { it.id == id }

    /** Flights are always read for ONE adult, outbound leg only ("price per adult, one way"): sites differ on how they price a return trip or a group. */
    fun flightNote(q: CompareQuery): String =
        if (q.ret != null) "Prices are for the outbound flight only, one adult, one way. Add the return on the site." else "Prices are for one adult, one way."

    private fun isIndiaText(s: String) = Regex("\\bindia\\b", RegexOption.IGNORE_CASE).containsMatchIn(s)

    /** Is the destination in India (for the India-only chains)? Null = cannot tell (free text without a country). */
    fun hotelInIndia(q: CompareQuery): Boolean? {
        val full = q.destinationFull.ifBlank { q.destination }
        if (isIndiaText(full)) return true
        return if (full.contains(',')) false else null
    }

    /** null = the source can run for this query; otherwise the reason it is skipped. */
    fun skip(src: LiveSource, q: CompareQuery): Skip? = when (src.id) {
        "hf" -> if (q.fromCc.equals("IN", true) && q.toCc.equals("IN", true)) null else Skip("domestic India flights only")
        "oyo", "fab", "treebo" -> when (hotelInIndia(q)) { true -> null; false -> Skip("India only"); null -> Skip("India only: pick the city from the list") }
        else -> null
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun dmy(d: LocalDate) = "%02d/%02d/%04d".format(d.dayOfMonth, d.monthValue, d.year)
    private fun longDate(d: LocalDate) = "${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)} ${d.year}"
    private fun dmyDash(d: LocalDate) = "%02d-%02d-%04d".format(d.dayOfMonth, d.monthValue, d.year)
    private fun slug(s: String) = Regex("[^a-z0-9]+").replace(com.travelmate.app.logic.compare.CompareSearch.fold(s), "-").trim('-')

    /** The address of the search page. Same templates as the spike. */
    fun url(src: LiveSource, q: CompareQuery): String {
        val dep = q.depart; val inD = q.checkIn; val outD = q.checkOut
        val place = q.destinationFull.ifBlank { q.destination }
        return when (src.id) {
            "gf" -> "https://www.google.com/travel/flights?hl=en&curr=INR&q=" + enc("One way flights from ${q.from} to ${q.to} on $dep")
            "sk" -> "https://skiplagged.com/flights/${q.from}/${q.to}/$dep"
            "bkf" -> "https://flights.booking.com/flights/${q.from}.AIRPORT-${q.to}.AIRPORT/?type=ONEWAY&adults=1&cabinClass=ECONOMY&from=${q.from}.AIRPORT&to=${q.to}.AIRPORT&depart=$dep&currency=INR"
            "hf" -> "https://www.happyfares.in/flights/origin=${q.from}&destination=${q.to}&onward=${dmyDash(dep!!)}&return=&type=DOMESTIC&class=ECONOMY&adult=1&child=0&infant=0&direct=&discount=&nocache=&defence=&originName=&destinationName=&BType=&student=&senior=&doctor=&ccode=IN"
            "ct" -> "https://www.cleartrip.com/flights/results?adults=1&childs=0&infants=0&class=Economy&depart_date=${dmy(dep!!)}&from=${q.from}&to=${q.to}&intl=${if (q.fromCc.equals("IN", true) && q.toCc.equals("IN", true)) "n" else "y"}"
            "ed" -> "https://www.edreams.in/travel/#results/type=O;dep=$dep;from=${q.from};to=${q.to};internal=false;adults=1;children=0;infants=0;cabin=ECONOMY"
            "gh" -> "https://www.google.com/travel/search?hl=en&curr=INR&q=" + enc("hotels in $place from ${longDate(inD!!)} to ${longDate(outD!!)} for ${q.adults} adults")
            "trip" -> "https://in.trip.com/flights/showfarefirst?dcity=${q.from.lowercase()}&acity=${q.to.lowercase()}&ddate=$dep&triptype=ow&class=y&quantity=1"
            "oyo" -> "https://www.oyorooms.com/hotels-in-${slug(q.destination)}/?checkin=${dmy(inD!!)}&checkout=${dmy(outD!!)}&guests=${q.adults}&roomConfig[]=${q.adults}"
            "fab" -> "https://www.fabhotels.com/hotels-in-${slug(q.destination)}?checkIn=$inD&checkOut=$outD&adults=${q.adults}"
            "treebo" -> "https://www.treebo.com/hotels-in-${slug(q.destination)}/?checkin=$inD&checkout=$outD&roomconfig=${q.adults}-0"
            "bk" -> "https://www.booking.com/searchresults.html?ss=${enc(place)}&checkin=$inD&checkout=$outD&group_adults=${q.adults}&no_rooms=1&selected_currency=INR&order=price"
            "abb" -> "https://www.airbnb.co.in/s/${enc(place)}/homes?checkin=$inD&checkout=$outD&adults=${q.adults}"
            else -> UnlockSources.url(src, q)
        }
    }

    /** The result of reading one page of one source. */
    sealed interface Read {
        data class Flights(val checked: Guards.Checked<FlightRow>) : Read
        data class Hotels(val checked: Guards.Checked<HotelRow>) : Read
    }

    /** Words that must appear on a flight page for a place: its airport code and city names. */
    fun placeTerms(code: String, cityNames: List<String>) = listOf(code) + cityNames

    /** Parses ONE page text (lines) into rows for [src] without guards: used while polling to see whether results are there yet. */
    fun parseFlights(src: LiveSource, lines: List<String>): List<FlightRow> = when (src.id) {
        "gf" -> FlightParsers.googleFlights(lines)
        "sk" -> FlightParsers.skiplagged(lines)
        "bkf" -> FlightParsers.bookingFlights(lines)
        "hf" -> FlightParsers.happyFares(lines)
        "trip" -> FlightParsers.tripCom(lines)
        "kayak", "momondo" -> com.travelmate.app.compare.parsers.UnlockParsers.flights(src.id, lines)
        "ct" -> FlightParsers.cleartrip(lines)
        "ed" -> FlightParsers.eDreams(lines)
        else -> emptyList()
    }

    fun parseHotels(src: LiveSource, lines: List<String>, nights: Int): List<HotelRow> = when (src.id) {
        "oyo" -> HotelParsers.oyo(lines)
        "fab" -> HotelParsers.fabHotels(lines)
        "treebo" -> HotelParsers.treebo(lines)
        "bk" -> HotelParsers.bookingHotels(lines)
        "gh" -> HotelParsers.googleHotels(lines)
        "abb" -> HotelParsers.airbnb(lines, nights)
        else -> emptyList()
    }

    /** Number of rows a snapshot of the page has right now (any kind). */
    fun rowCount(src: LiveSource, text: String, nights: Int): Int {
        val l = Txt.lines(text)
        return if (src.kind == CompareKind.FLIGHTS) parseFlights(src, l).size else parseHotels(src, l, nights).size
    }

    /** All snapshots of a page (after each scroll) -> one checked list: rows of every snapshot are united (virtualised lists lose cards when scrolled past). */
    fun readFlights(src: LiveSource, texts: List<String>, fromTerms: List<String>, toTerms: List<String>): Guards.Checked<FlightRow> {
        val all = texts.flatMap { parseFlights(src, Txt.lines(it)) }
        val rows = Txt.uniqueBy(all) { "${it.airline}|${it.depart}|${it.arrive}|${it.priceNum}" }
        return Guards.checkFlights(texts.maxByOrNull { it.length } ?: "", rows, fromTerms, toTerms)
    }

    fun readHotels(src: LiveSource, texts: List<String>, destTerms: List<String>, nights: Int): Guards.Checked<HotelRow> {
        val all = texts.flatMap { parseHotels(src, Txt.lines(it), nights) }
        val rows = Txt.uniqueBy(all) { "${it.name}|${it.priceNum}" }
        return Guards.checkHotels(texts.maxByOrNull { it.length } ?: "", rows, destTerms)
    }

    /** Cache key of a search: the query and the sources that will run. Same key within 30 minutes = same results. */
    fun cacheKey(q: CompareQuery, sourceIds: List<String>): String =
        CompareQuery.toJson(q.copy(adults = if (q.kind == CompareKind.FLIGHTS) 1 else q.adults, ret = if (q.kind == CompareKind.FLIGHTS) null else q.ret)).toString() + "|" + sourceIds.sorted().joinToString(",")

    fun nights(q: CompareQuery) = if (q.kind == CompareKind.HOTELS) CompareLinks.nights(q) else 0
}
