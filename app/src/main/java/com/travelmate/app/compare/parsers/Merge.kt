package com.travelmate.app.compare.parsers

/** Can the cheapest price be trusted? Looks only at what the sites said about ONE flight or stay (port of COMPARE priceCheck.js). Advice, never a guarantee. */
data class PriceCheck(val level: String, val note: String)

fun priceCheck(sites: List<SiteEntry>): PriceCheck {
    if (sites.size < 2) return PriceCheck("single", "only 1 site found this")
    val low = sites[0].priceNum
    val close = sites.count { it.priceNum <= low * 1.1 }
    if (close >= 2) return PriceCheck("agree", "$close sites within 10% of this price")
    val gap = Math.round((1 - low.toDouble() / sites[1].priceNum) * 100).toInt()
    if (sites[1].priceNum >= low * 1.25) return PriceCheck("low", "$gap% below the next site (${sites[1].site}): check it before booking")
    return PriceCheck("spread", "sites differ by 10-25%")
}

/** A merged flight: one row per airline, with every site that sells it. */
data class FlightMerged(
    val airline: String, val depart: String, val arrive: String, val duration: String, val stops: String,
    val price: String, val priceNum: Int, val bookWith: String, val sites: List<SiteEntry>,
    val selfTransfer: Boolean, val airlineSite: Pair<String, String>?, val check: PriceCheck,
)

/** A merged hotel: one row per hotel, rating on a 10-point scale, with every site that sells it. */
data class HotelMerged(
    val key: String, val name: String, val rating: String, val type: String, val stars: Int, val area: String,
    val price: String, val priceNum: Int, val bookWith: String, val sites: List<SiteEntry>, val check: PriceCheck,
    val pricesDiffer: Boolean,
)

/** Port of COMPARE flights/merge.js and hotels/merge.js (the rules are in docs/PORTING.md and must stay identical). */
object Merge {
    /** Airline home pages (COMPARE airlineSites.js), keys are [Txt.normAirline] names. */
    val AIRLINE_SITES: Map<String, Pair<String, String>> = mapOf(
        "indigo" to ("IndiGo" to "https://www.goindigo.in/"),
        "airindia" to ("Air India" to "https://www.airindia.com/"),
        "airindiaexpress" to ("Air India Express" to "https://www.airindiaexpress.com/"),
        "spicejet" to ("SpiceJet" to "https://www.spicejet.com/"),
        "akasa" to ("Akasa Air" to "https://www.akasaair.com/"),
        "vietjet" to ("VietJet" to "https://www.vietjetair.com/"),
        "vietnam" to ("Vietnam Airlines" to "https://www.vietnamairlines.com/"),
        "thai" to ("Thai Airways" to "https://www.thaiairways.com/"),
        "malaysia" to ("Malaysia Airlines" to "https://www.malaysiaairlines.com/"),
        "cathaypacific" to ("Cathay Pacific" to "https://www.cathaypacific.com/"),
        "singapore" to ("Singapore Airlines" to "https://www.singaporeair.com/"),
        "emirates" to ("Emirates" to "https://www.emirates.com/"),
        "qatar" to ("Qatar Airways" to "https://www.qatarairways.com/"),
        "etihad" to ("Etihad" to "https://www.etihad.com/"),
        "turkish" to ("Turkish Airlines" to "https://www.turkishairlines.com/"),
        "britishairways" to ("British Airways" to "https://www.britishairways.com/"),
        "lufthansa" to ("Lufthansa" to "https://www.lufthansa.com/"),
        "airasia" to ("AirAsia" to "https://www.airasia.com/"),
        "scoot" to ("Scoot" to "https://www.flyscoot.com/"),
        "oman" to ("Oman Air" to "https://www.omanair.com/"),
        "srilankan" to ("SriLankan" to "https://www.srilankan.com/"),
    )

    /** The cheapest flight of each airline, cheapest first, at most [limit] (COMPARE googleFlights.js does this for the base source: the page lists many flights per airline). */
    fun cheapestPerAirline(rows: List<FlightRow>, limit: Int = 8): List<FlightRow> {
        val best = LinkedHashMap<String, FlightRow>()
        for (f in rows) { val k = Txt.normAirline(f.airline); if (k.isNotEmpty() && (!best.containsKey(k) || f.priceNum < best.getValue(k).priceNum)) best[k] = f }
        return best.values.sortedBy { it.priceNum }.take(limit)
    }

    private val SELF = Regex("\\+|,|multiple", RegexOption.IGNORE_CASE)

    private class FRow(var airline: String, var depart: String, var arrive: String, var duration: String, var stops: String, var price: String, var priceNum: Int,
                       var bookWith: String, val sites: MutableList<SiteEntry>)

    /**
     * [results] = what each source returned; [order] = source names in priority order. The FIRST one gives the base rows, the others add their
     * cheapest flight per airline to the matching row (or a new row). If a later site is cheaper, the row's times, duration and stops are replaced
     * by that site's (empty if it has none): one site's times are never shown with another site's price.
     */
    fun mergeFlights(results: Map<String, List<FlightRow>>, order: List<String>): List<FlightMerged> {
        val rows = ArrayList<FRow>()
        for (r in results[order.firstOrNull()] ?: emptyList()) {
            rows += FRow(r.airline, r.depart, r.arrive, r.duration, r.stops, r.price, r.priceNum, r.bookWith.ifBlank { r.site }, r.sites.ifEmpty { listOf(SiteEntry(r.site, r.price, r.priceNum)) }.toMutableList())
        }
        for (name in order.drop(1)) {
            val list = results[name]
            if (list.isNullOrEmpty()) continue
            val best = LinkedHashMap<String, FlightRow>()
            for (f in list) {
                val k = Txt.normAirline(f.airline)
                if (k.isNotEmpty() && (!best.containsKey(k) || f.priceNum < best.getValue(k).priceNum)) best[k] = f
            }
            for ((k, f) in best) {
                val entry = SiteEntry(f.site, f.price, f.priceNum)
                val row = rows.firstOrNull { Txt.normAirline(it.airline) == k }
                if (row == null) rows += FRow(f.airline, f.depart, f.arrive, f.duration, f.stops, f.price, f.priceNum, f.site, mutableListOf(entry))
                else {
                    row.sites += entry
                    if (f.priceNum < row.priceNum) {
                        row.depart = f.depart; row.arrive = f.arrive; row.duration = f.duration; row.stops = f.stops
                        row.price = f.price; row.priceNum = f.priceNum; row.bookWith = f.site
                    }
                }
            }
        }
        return rows.map { r ->
            val sites = r.sites.sortedBy { it.priceNum }
            FlightMerged(r.airline, r.depart, r.arrive, r.duration, r.stops, r.price, r.priceNum, r.bookWith, sites, SELF.containsMatchIn(r.airline),
                AIRLINE_SITES[Txt.normAirline(r.airline)], priceCheck(sites))
        }.sortedBy { it.priceNum }
    }

    private class HRow(val key: String, val name: String, var rating: String, var type: String, var stars: Int, var area: String, val sites: MutableList<SiteEntry>)

    /** One row per hotel; one entry per site (the cheapest). Ratings go onto a 10-point scale. With 3+ sites a price below median/2.5 or above median x 2.5 is dropped. */
    fun mergeHotels(results: Map<String, List<HotelRow>>, order: List<String>): List<HotelMerged> {
        val rows = ArrayList<HRow>()
        for (name in order) {
            for (h in results[name] ?: emptyList()) {
                val key = Txt.normHotel(h.name)
                if (key.length < 3) continue
                // same hotel = same name key, or one name contains the other (only for long names, to avoid false matches)
                var row = rows.firstOrNull { it.key == key || (key.length >= 8 && it.key.length >= 8 && (it.key.contains(key) || key.contains(it.key))) }
                val entries = h.sites.ifEmpty { listOf(SiteEntry(h.site, h.price, h.priceNum, h.taxesExcluded)) }
                val scale = if (h.ratingScale > 0) h.ratingScale else if (h.site == "Google Hotels") 5 else 10
                val rating = if (h.rating.isNotBlank()) (if (scale == 10) h.rating else "%.1f".format(java.util.Locale.US, (h.rating.toDoubleOrNull() ?: 0.0) * 10 / scale)) else ""
                if (row == null) { row = HRow(key, h.name, rating, h.type.ifBlank { "hotel" }, 0, h.area, mutableListOf()); rows += row }
                else { if (row.rating.isBlank() && rating.isNotBlank()) row.rating = rating; if (h.type != "home") row.type = "hotel"; if (row.area.isBlank()) row.area = h.area }
                if (h.stars > row.stars) row.stars = h.stars
                for (e in entries) {
                    // one entry per site: keep the cheapest if a site shows up twice
                    val i = row.sites.indexOfFirst { it.site == e.site }
                    if (i < 0) row.sites += e else if (e.priceNum < row.sites[i].priceNum) row.sites[i] = e
                }
            }
        }
        return rows.map { r ->
            var sites = r.sites.sortedBy { it.priceNum }
            if (sites.size >= 3) {
                val mid = sites[sites.size / 2].priceNum
                val kept = sites.filter { it.priceNum >= mid / 2.5 && it.priceNum <= mid * 2.5 }
                if (kept.size >= 2) sites = kept
            }
            val c = sites[0]
            HotelMerged(r.key, r.name, r.rating, r.type, r.stars, r.area, c.price, c.priceNum, c.site, sites, priceCheck(sites),
                sites.size >= 2 && sites.last().priceNum > sites[0].priceNum * 1.6)
        }.sortedBy { it.priceNum }
    }

    // ---- sorting and filtering (docs/PORTING.md, "Screens") -----------------------------------------------------------

    enum class FlightSort { CHEAPEST, FASTEST, BEST }
    enum class HotelSort { CHEAPEST, TOP_RATED }
    enum class Band(val label: String, val from: Int, val to: Int) { EARLY("Early (0-6)", 0, 6), MORNING("Morning (6-12)", 6, 12), AFTERNOON("Afternoon (12-18)", 12, 18), EVENING("Evening (18-24)", 18, 24) }

    data class FlightFilter(val nonStop: Boolean = false, val hideSelfTransfer: Boolean = false, val band: Band? = null, val airline: String = "")
    data class HotelFilter(val hotelsOnly: Boolean = false, val minStars: Int = 0, val onTwoSites: Boolean = false)

    private val NONSTOP = Regex("non-?stop|direct", RegexOption.IGNORE_CASE)

    fun filterFlights(rows: List<FlightMerged>, f: FlightFilter): List<FlightMerged> = rows.filter { r ->
        (!f.nonStop || NONSTOP.containsMatchIn(r.stops)) &&
            (!f.hideSelfTransfer || !r.selfTransfer) &&
            (f.band == null || Txt.hour24(r.depart)?.let { it >= f.band.from && it < f.band.to } == true) &&
            (f.airline.isBlank() || Txt.normAirline(r.airline) == Txt.normAirline(f.airline))
    }

    fun sortFlights(rows: List<FlightMerged>, s: FlightSort): List<FlightMerged> = when (s) {
        FlightSort.CHEAPEST -> rows.sortedBy { it.priceNum }
        FlightSort.FASTEST -> rows.sortedWith(compareBy<FlightMerged> { Txt.minutes(it.duration) ?: Int.MAX_VALUE }.thenBy { it.priceNum })
        FlightSort.BEST -> {
            val minP = rows.minOfOrNull { it.priceNum }?.coerceAtLeast(1) ?: 1
            val minD = rows.mapNotNull { Txt.minutes(it.duration) }.minOrNull()?.coerceAtLeast(1) ?: 1
            fun score(r: FlightMerged): Double {
                val d = Txt.minutes(r.duration)
                return 0.6 * r.priceNum / minP + 0.4 * (if (d == null) 3.0 else d.toDouble() / minD)
            }
            rows.sortedBy { score(it) }
        }
    }

    private val NOT_HOTEL = Regex("hostel|dorm|capsule|apartment|homestay|villa|guest ?house|\\bPG\\b|bungalow|cabin|cottage|rental|bnb|co-?living|lodge|\\bhut\\b|studio|bed and breakfast|\\bflat\\b|\\btent\\b|camp", RegexOption.IGNORE_CASE)

    fun filterHotels(rows: List<HotelMerged>, f: HotelFilter): List<HotelMerged> = rows.filter { r ->
        (!f.hotelsOnly || (r.type != "home" && !NOT_HOTEL.containsMatchIn(r.name))) && r.stars >= f.minStars && (!f.onTwoSites || r.sites.size >= 2)
    }

    fun sortHotels(rows: List<HotelMerged>, s: HotelSort): List<HotelMerged> = when (s) {
        HotelSort.CHEAPEST -> rows.sortedBy { it.priceNum }
        HotelSort.TOP_RATED -> rows.sortedWith(compareByDescending<HotelMerged> { it.rating.toDoubleOrNull() ?: 0.0 }.thenBy { it.priceNum })
    }
}
