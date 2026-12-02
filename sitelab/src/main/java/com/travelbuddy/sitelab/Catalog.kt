package com.travelbuddy.sitelab

import java.net.URLEncoder
import java.time.LocalDate

/** Candidate sites and test routes. Link templates come from COMPARE (docs/PORTING.md and src/links/sites.json), checked against the live sites. */
object Catalog {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    // ---- targets ---------------------------------------------------------------------------------------------------
    private class Airport(val code: String, val cc: String, val kiwi: String)
    private val airports = mapOf(
        "BOM" to Airport("BOM", "IN", "mumbai-maharashtra-india"),
        "DEL" to Airport("DEL", "IN", "delhi-india"),
        "GOI" to Airport("GOI", "IN", "goa-india"),
        "BLR" to Airport("BLR", "IN", "bengaluru-karnataka-india"),
        "HYD" to Airport("HYD", "IN", "hyderabad-india"),
        "DXB" to Airport("DXB", "AE", "dubai-united-arab-emirates"),
    )

    fun flightTargets(today: LocalDate = LocalDate.now()): List<Target> {
        val dep = today.plusDays(14); val ret = today.plusDays(21)
        fun r(from: String, to: String, round: Boolean): Target {
            val a = airports.getValue(from); val b = airports.getValue(to)
            val intl = a.cc != b.cc
            val vars = mutableMapOf(
                "FROM" to from, "TO" to to, "FROM_L" to from.lowercase(), "TO_L" to to.lowercase(),
                "FROM_CC" to a.cc, "TO_CC" to b.cc, "INTL" to intl.toString(), "INTL_YN" to if (intl) "y" else "n",
                "ADULTS" to "1", "FROM_KIWI" to a.kiwi, "TO_KIWI" to b.kiwi,
            )
            vars += Dates.dateVars("DEP", dep)
            vars += Dates.dateVars("RET", ret)
            val q = if (round) "Flights from $from to $to on ${dep} through ${ret}" else "One way flights from $from to $to on $dep"
            vars["GF_Q"] = enc(q)
            return Target("$from-$to" + if (round) "-RT" else "", "$from-$to" + if (round) " return" else "", vars, intl, true, round)
        }
        return listOf(r("BOM", "DEL", false), r("DEL", "DXB", false), r("DEL", "GOI", true), r("DEL", "BLR", false), r("BLR", "HYD", false))
    }

    private class Dest(val name: String, val full: String, val india: Boolean)
    fun hotelTargets(today: LocalDate = LocalDate.now()): List<Target> {
        val inD = today.plusDays(14); val outD = today.plusDays(17)
        fun h(d: Dest): Target {
            val slug = d.name.lowercase().replace(Regex("[^a-z0-9]+"), "-")
            val vars = mutableMapOf(
                "DEST" to enc(d.full), "DEST_SHORT" to enc(d.name), "DEST_KAYAK" to d.full.replace(", ", ","),
                "DEST_SLUG" to slug, "NIGHTS" to "3", "ADULTS" to "2", "IN" to inD.toString(), "OUT" to outD.toString(),
            )
            vars += Dates.dateVars("IN", inD).filterKeys { it != "IN" }
            vars += Dates.dateVars("OUT", outD).filterKeys { it != "OUT" }
            vars["GH_Q"] = enc("hotels in ${d.full} from ${vars["IN_LONG"]} to ${vars["OUT_LONG"]} for 2 adults")
            return Target(d.name, d.name, vars, !d.india, d.india, false)
        }
        return listOf(
            h(Dest("Goa", "Goa, India", true)), h(Dest("Dubai", "Dubai, United Arab Emirates", false)),
            h(Dest("Mumbai", "Mumbai, India", true)), h(Dest("Jaipur", "Jaipur, India", true)), h(Dest("Delhi", "Delhi, India", true)),
        )
    }

    fun fill(template: String, vars: Map<String, String>): String =
        Regex("\\{([A-Z_]+)\\}").replace(template) { vars[it.groupValues[1]] ?: it.value }

    // ---- sites -----------------------------------------------------------------------------------------------------
    private const val TIME = """\d{1,2}:\d{2}"""

    val flights: List<SiteDef> = listOf(
        SiteDef("Google Flights", Kind.FLIGHTS, "https://www.google.com/travel/flights?hl=en&curr=INR&q={GF_Q}",
            waitRegex = """\d{1,2}:\d{2}\s?[AP]M\s?[–-]\s?\d{1,2}:\d{2}\s?[AP]M""", scrolls = 1),
        SiteDef("ixigo", Kind.FLIGHTS, "https://www.ixigo.com/search/result/flight?from={FROM}&to={TO}&date={DEP_DDMMYYYY}&adults={ADULTS}&children=0&infants=0&class=e&source=Search+Form",
            clicks = listOf("\\+\\s?\\d+ More"), scrolls = 2, settleMs = 3000),
        SiteDef("Cleartrip", Kind.FLIGHTS, "https://www.cleartrip.com/flights/results?adults={ADULTS}&childs=0&infants=0&class=Economy&depart_date={DEP_DMY}&from={FROM}&to={TO}&intl={INTL_YN}",
            clicks = listOf("Show \\d+ more airlines"), scrolls = 2, settleMs = 3000),
        SiteDef("HappyFares", Kind.FLIGHTS, "https://www.happyfares.in/flights/origin={FROM}&destination={TO}&onward={DEP_DMY_DASH}&return=&type=DOMESTIC&class=ECONOMY&adult={ADULTS}&child=0&infant=0&direct=&discount=&nocache=&defence=&originName=&destinationName=&BType=&student=&senior=&doctor=&ccode=IN",
            domesticOnly = true, waitRegex = "View \\d+ Fares", settleMs = 2500),
        SiteDef("Kayak", Kind.FLIGHTS, "https://www.kayak.co.in/flights/{FROM}-{TO}/{DEP}/{ADULTS}adults?sort=price_a",
            "https://www.kayak.co.in/flights/{FROM}-{TO}/{DEP}/{RET}/{ADULTS}adults?sort=price_a", clicks = listOf("Show \\d+ more airlines")),
        SiteDef("Momondo", Kind.FLIGHTS, "https://www.momondo.in/flight-search/{FROM}-{TO}/{DEP}/{ADULTS}adults?sort=price_a",
            "https://www.momondo.in/flight-search/{FROM}-{TO}/{DEP}/{RET}/{ADULTS}adults?sort=price_a", clicks = listOf("Show \\d+ more airlines")),
        SiteDef("Cheapflights", Kind.FLIGHTS, "https://www.cheapflights.com/flight-search/{FROM}-{TO}/{DEP}/{ADULTS}adults?sort=price_a",
            "https://www.cheapflights.com/flight-search/{FROM}-{TO}/{DEP}/{RET}/{ADULTS}adults?sort=price_a"),
        SiteDef("Skiplagged", Kind.FLIGHTS, "https://skiplagged.com/flights/{FROM}/{TO}/{DEP}", "https://skiplagged.com/flights/{FROM}/{TO}/{DEP}/{RET}",
            waitRegex = "(?m)^Select$", scrolls = 4, scrollPx = 2500),
        SiteDef("Trip.com", Kind.FLIGHTS, "https://in.trip.com/flights/showfarefirst?dcity={FROM_L}&acity={TO_L}&ddate={DEP}&triptype=ow&class=y&quantity={ADULTS}",
            clicks = listOf("^Show More$"), scrolls = 2),
        SiteDef("Akasa Air website", Kind.FLIGHTS, "https://www.akasaair.com/", prefilled = false, domesticOnly = true),
        SiteDef("Kiwi.com", Kind.FLIGHTS, "https://www.kiwi.com/en/search/results/{FROM_KIWI}/{TO_KIWI}/{DEP}/no-return?currency=INR&sortBy=price",
            "https://www.kiwi.com/en/search/results/{FROM_KIWI}/{TO_KIWI}/{DEP}/{RET}?currency=INR&sortBy=price",
            waitRegex = "(?m)^Select$", preClicks = listOf("^Reject all$"), settleMs = 3000),
        SiteDef("eDreams", Kind.FLIGHTS, "https://www.edreams.in/travel/#results/type=O;dep={DEP};from={FROM};to={TO};internal=false;adults={ADULTS};children=0;infants=0;cabin=ECONOMY",
            waitRegex = "(?m)^Select$", scrolls = 3),
        SiteDef("Expedia", Kind.FLIGHTS, "https://www.expedia.co.in/Flights-Search?trip=oneway&leg1=from:{FROM},to:{TO},departure:{DEP_DMY}TANYT&passengers=adults:{ADULTS}&mode=search",
            clicks = listOf("^Show all$")),
        SiteDef("Vietjet website", Kind.FLIGHTS, "https://www.vietjetair.com/en", prefilled = false),
        SiteDef("Skyscanner", Kind.FLIGHTS, "https://www.skyscanner.co.in/transport/flights/{FROM_L}/{TO_L}/{DEP_YYMMDD}/?adultsv2={ADULTS}&cabinclass=economy",
            "https://www.skyscanner.co.in/transport/flights/{FROM_L}/{TO_L}/{DEP_YYMMDD}/{RET_YYMMDD}/?adultsv2={ADULTS}&cabinclass=economy"),
        SiteDef("MakeMyTrip", Kind.FLIGHTS, "https://www.makemytrip.com/flight/search?itinerary={FROM}-{TO}-{DEP_DMY}&tripType=O&paxType=A-{ADULTS}_C-0_I-0&intl={INTL}&cabinClass=E",
            "https://www.makemytrip.com/flight/search?itinerary={FROM}-{TO}-{DEP_DMY}_{TO}-{FROM}-{RET_DMY}&tripType=R&paxType=A-{ADULTS}_C-0_I-0&intl={INTL}&cabinClass=E"),
        SiteDef("Goibibo", Kind.FLIGHTS, "https://www.goibibo.com/flights/air-{FROM}-{TO}-{DEP_YYYYMMDD}--{ADULTS}-0-0-E-D/"),
        SiteDef("Yatra", Kind.FLIGHTS, "https://flight.yatra.com/air-search-ui/dom2/trigger?type=O&viewName=normal&flexi=0&noOfSegments=1&origin={FROM}&originCountry={FROM_CC}&destination={TO}&destinationCountry={TO_CC}&flight_depart_date={DEP_DMY}&ADT={ADULTS}&CHD=0&INF=0&class=Economy&source=fresco-home"),
        SiteDef("EaseMyTrip", Kind.FLIGHTS, "https://flight.easemytrip.com/FlightList/Index?srcCode={FROM}&destCode={TO}&depDate={DEP_DMY}&adult={ADULTS}&child=0&infant=0&cabin=0&tripType=O"),
        SiteDef("Agoda Flights", Kind.FLIGHTS, "https://www.agoda.com/flights/results?departureFrom={FROM}&arrivalTo={TO}&departDate={DEP}&adults={ADULTS}&cabinType=Economy&tripType=OneWay"),
        SiteDef("Booking.com Flights", Kind.FLIGHTS, "https://flights.booking.com/flights/{FROM}.AIRPORT-{TO}.AIRPORT/?type=ONEWAY&adults={ADULTS}&cabinClass=ECONOMY&from={FROM}.AIRPORT&to={TO}.AIRPORT&depart={DEP}&currency=INR"),
        SiteDef("IndiGo", Kind.FLIGHTS, "https://www.goindigo.in/", prefilled = false, domesticOnly = false),
        SiteDef("Air India", Kind.FLIGHTS, "https://www.airindia.com/", prefilled = false),
        SiteDef("SpiceJet", Kind.FLIGHTS, "https://www.spicejet.com/", prefilled = false),
        SiteDef("Air India Express", Kind.FLIGHTS, "https://www.airindiaexpress.com/", prefilled = false),
        SiteDef("Emirates", Kind.FLIGHTS, "https://www.emirates.com/in/english/", prefilled = false),
        SiteDef("Qatar Airways", Kind.FLIGHTS, "https://www.qatarairways.com/en-in/homepage.html", prefilled = false),
        SiteDef("Singapore Airlines", Kind.FLIGHTS, "https://www.singaporeair.com/en_UK/in/home", prefilled = false),
    )

    val hotels: List<SiteDef> = listOf(
        SiteDef("Google Hotels", Kind.HOTELS, "https://www.google.com/travel/search?hl=en&curr=INR&q={GH_Q}", waitRegex = "₹\\s?[\\d,]{3,}", scrolls = 1),
        SiteDef("Booking.com", Kind.HOTELS, "https://www.booking.com/searchresults.html?ss={DEST}&checkin={IN}&checkout={OUT}&group_adults={ADULTS}&no_rooms=1&selected_currency=INR&order=price",
            waitRegex = "See availability", scrolls = 2, scrollPx = 3000),
        SiteDef("Agoda", Kind.HOTELS, "https://www.agoda.com/search?textToSearch={DEST_SHORT}&checkIn={IN}&los={NIGHTS}&rooms=1&adults={ADULTS}&currency=INR",
            waitRegex = "Per night before taxes and fees", scrolls = 2, scrollPx = 900),
        SiteDef("OYO", Kind.HOTELS, "https://www.oyorooms.com/hotels-in-{DEST_SLUG}/?checkin={IN_DMY}&checkout={OUT_DMY}&guests={ADULTS}&roomConfig[]={ADULTS}",
            indiaOnly = true, waitRegex = "Book Now", scrolls = 2, scrollPx = 3000),
        SiteDef("FabHotels", Kind.HOTELS, "https://www.fabhotels.com/hotels-in-{DEST_SLUG}?checkIn={IN}&checkOut={OUT}&adults={ADULTS}",
            indiaOnly = true, waitRegex = "Select rooms", scrolls = 2, scrollPx = 3000),
        SiteDef("Treebo", Kind.HOTELS, "https://www.treebo.com/hotels-in-{DEST_SLUG}/?checkin={IN}&checkout={OUT}&roomconfig={ADULTS}-0", indiaOnly = true),
        SiteDef("Vio", Kind.HOTELS, "https://www.vio.com/", prefilled = false, waitRegex = "View deal"),
        SiteDef("Trip.com Hotels", Kind.HOTELS, "https://in.trip.com/hotels/", prefilled = false, waitRegex = "Check Availability"),
        SiteDef("Hostelworld", Kind.HOTELS, "https://www.hostelworld.com/hostels/{DEST_SHORT}"),
        SiteDef("Airbnb", Kind.HOTELS, "https://www.airbnb.co.in/s/{DEST}/homes?checkin={IN}&checkout={OUT}&adults={ADULTS}"),
        SiteDef("Kayak Hotels", Kind.HOTELS, "https://www.kayak.co.in/hotels/{DEST_KAYAK}/{IN}/{OUT}/{ADULTS}adults"),
        SiteDef("Momondo Hotels", Kind.HOTELS, "https://www.momondo.in/hotels/{DEST_KAYAK}/{IN}/{OUT}/{ADULTS}adults"),
        SiteDef("ixigo Hotels", Kind.HOTELS, "https://www.ixigo.com/hotels/search?city={DEST_SHORT}&checkIn={IN}&checkOut={OUT}&rooms=1&adults={ADULTS}"),
        SiteDef("MakeMyTrip Hotels", Kind.HOTELS, "https://www.makemytrip.com/hotels/", prefilled = false),
        SiteDef("Goibibo Hotels", Kind.HOTELS, "https://www.goibibo.com/hotels/", prefilled = false),
        SiteDef("Cleartrip Hotels", Kind.HOTELS, "https://www.cleartrip.com/hotels/", prefilled = false),
        SiteDef("Yatra Hotels", Kind.HOTELS, "https://hotel.yatra.com/", prefilled = false),
        SiteDef("EaseMyTrip Hotels", Kind.HOTELS, "https://hotel.easemytrip.com/", prefilled = false),
        SiteDef("Trivago", Kind.HOTELS, "https://www.trivago.in/", prefilled = false),
        SiteDef("Hotels.com", Kind.HOTELS, "https://in.hotels.com/Hotel-Search?destination={DEST}&startDate={IN}&endDate={OUT}&adults={ADULTS}&rooms=1"),
        SiteDef("Expedia Hotels", Kind.HOTELS, "https://www.expedia.co.in/Hotel-Search?destination={DEST}&startDate={IN}&endDate={OUT}&adults={ADULTS}&rooms=1"),
        SiteDef("Tripadvisor", Kind.HOTELS, "https://www.tripadvisor.in/Search?q={DEST_SHORT}", prefilled = false),
        SiteDef("Skyscanner Hotels", Kind.HOTELS, "https://www.skyscanner.co.in/hotels", prefilled = false),
        SiteDef("Zostel", Kind.HOTELS, "https://www.zostel.com/", prefilled = false),
        SiteDef("goSTOPS", Kind.HOTELS, "https://www.gostops.com/", prefilled = false),
        SiteDef("Taj Hotels", Kind.HOTELS, "https://www.tajhotels.com/en-in/", prefilled = false),
        SiteDef("Lemon Tree Hotels", Kind.HOTELS, "https://www.lemontreehotels.com/", prefilled = false),
        SiteDef("Marriott", Kind.HOTELS, "https://www.marriott.com/search/findHotels.mi?destinationAddress.city={DEST_SHORT}&fromDate={IN_MDY}&toDate={OUT_MDY}&numberOfRooms=1&numberOfGuests={ADULTS}"),
        SiteDef("Hilton", Kind.HOTELS, "https://www.hilton.com/en/search/?query={DEST_SHORT}&arrivalDate={IN}&departureDate={OUT}&flexibleDates=false&numRooms=1&numAdults={ADULTS}"),
        SiteDef("Accor", Kind.HOTELS, "https://all.accor.com/booking/en/accor/hotels/{DEST_SLUG}?compositions={ADULTS}&dateIn={IN}&nights={NIGHTS}&destination={DEST_SHORT}"),
        SiteDef("IHG", Kind.HOTELS, "https://www.ihg.com/hotels/us/en/find-hotels/hotel-search?qDest={DEST}&qAdlt={ADULTS}&qRms=1"),
        SiteDef("Hyatt", Kind.HOTELS, "https://www.hyatt.com/search/hotels/en-US/{DEST_SHORT}?checkinDate={IN}&checkoutDate={OUT}&rooms=1&adults={ADULTS}"),
    )

    // ---- plan ------------------------------------------------------------------------------------------------------
    fun buildJobs(cfg: SurveyConfig, today: LocalDate = LocalDate.now()): List<Job> {
        val jobs = ArrayList<Job>()
        for (kind in listOf(Kind.FLIGHTS, Kind.HOTELS)) {
            if (kind !in cfg.kinds) continue
            val sites = (if (kind == Kind.FLIGHTS) flights else hotels).filter { cfg.onlySites.isEmpty() || it.name in cfg.onlySites || it.name.replace(' ', '_') in cfg.onlySites }
            val targets = if (kind == Kind.FLIGHTS) flightTargets(today) else hotelTargets(today)
            val perSite = when (cfg.setName) { "all" -> targets.size; "quick" -> 1; else -> 2 }
            for (pass in 0 until perSite) for (site in sites) {
                if (!site.prefilled) {                       // a home page: the same for every route, one request is enough
                    if (pass == 0) jobs += Job(site, targets.first().copy(id = "home", label = "home page"), 0)
                    continue
                }
                val usable = targets.filter { (!site.domesticOnly || !it.intl) && (!site.indiaOnly || it.india) }
                usable.getOrNull(pass)?.let { jobs += Job(site, it, pass) }
            }
        }
        return jobs
    }

    fun urlFor(job: Job): Pair<String, String> {
        val t = job.target
        val useRet = t.roundTrip && job.site.urlRet != null
        val tpl = if (useRet) job.site.urlRet!! else job.site.url
        val note = if (t.roundTrip && !useRet && job.site.prefilled) "one-way link used (no return template)" else ""
        return fill(tpl, t.vars) to note
    }
}
