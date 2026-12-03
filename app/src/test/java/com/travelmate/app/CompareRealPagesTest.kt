package com.travelmate.app

import com.travelmate.app.compare.LiveSources
import com.travelmate.app.compare.parsers.FlightParsers
import com.travelmate.app.compare.parsers.Guards
import com.travelmate.app.compare.parsers.HotelParsers
import com.travelmate.app.compare.parsers.Merge
import com.travelmate.app.compare.parsers.Txt
import com.travelmate.app.logic.compare.CompareKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parsers run on the REAL page text recorded on 2026-12-03 by the spike (src/test/resources/compare/pages, copied from
 * docs/compare/spike-results-2026-12-03.json). Expected rows were checked by eye against the page text. When a site changes its page:
 * record the new page text here first, then fix the parser.
 */
class CompareRealPagesTest {
    private fun text(n: String) = javaClass.classLoader!!.getResourceAsStream("compare/pages/$n.txt")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
    private fun page(n: String) = Txt.lines(text(n))
    private val bomTerms = listOf("BOM", "Mumbai")
    private val delTerms = listOf("DEL", "Delhi")

    @Test fun googleFlights() {
        val r = FlightParsers.googleFlights(page("google-flights-bom-del"))
        assertEquals(52, r.size)                                   // "55 results returned", 3 of them say "Price unavailable"
        r[0].let { assertEquals("IndiGo", it.airline); assertEquals("6:00 AM", it.depart); assertEquals("8:10 AM", it.arrive); assertEquals("2 hr 10 min", it.duration); assertEquals("Nonstop", it.stops); assertEquals(6584, it.priceNum); assertEquals("₹6,584", it.price) }
        r[3].let { assertEquals("Air India", it.airline); assertEquals("6:30 AM", it.depart); assertEquals(7214, it.priceNum) }
        assertTrue("next-day arrival kept", r.any { it.depart == "10:30 PM" && it.arrive == "12:35 AM+1" && it.priceNum == 7372 })
        assertTrue("unsold rows are not prices", r.none { it.airline.contains("Express") && it.depart == "5:20 PM" })
        assertEquals(6584, r.minOf { it.priceNum })
        assertEquals(setOf("IndiGo", "Air India", "Akasa Air"), r.map { it.airline }.toSet())
    }

    @Test fun skiplaggedRealPage() {
        val r = FlightParsers.skiplagged(page("skiplagged-bom-del"))
        assertEquals(14, r.size)
        assertEquals(1, FlightParsers.hiddenCityLeftOut.get())      // the 5:30 AM card is flagged "Skiplagging" (a hidden-city ticket): left out
        r[0].let { assertEquals("Air India", it.airline); assertEquals("7:30 AM", it.depart); assertEquals("9:50 AM", it.arrive); assertEquals("2h 20m", it.duration); assertEquals("Nonstop", it.stops); assertEquals(7905, it.priceNum) }
        assertTrue(r.any { it.airline == "IndiGo" && it.stops == "1 Stop" && it.duration == "4h 10m" && it.priceNum == 8928 && it.arrive == "1:55 AM" })
        assertTrue(r.any { it.airline == "Starlight Airlines" && it.priceNum == 8091 })
        assertTrue(r.none { it.airline == "Air India Express" })
        assertEquals(9393, r.last().priceNum)
    }

    @Test fun skiplaggedPageOfOnlyHiddenCityTicketsIsNotShown() {
        val t = text("skiplagged-bom-del-small")
        val rows = FlightParsers.skiplagged(Txt.lines(t))
        assertEquals(0, rows.size); assertEquals(6, FlightParsers.hiddenCityLeftOut.get())
        val c = Guards.checkFlights(t, rows, bomTerms, delTerms)
        assertTrue(c.verdict != Guards.Verdict.OK); assertTrue(c.rows.isEmpty())
    }

    @Test fun happyFares() {
        val r = FlightParsers.happyFares(page("happyfares-bom-del"))
        assertEquals(6, r.size)
        r[0].let { assertEquals("Air India", it.airline); assertEquals("06:30", it.depart); assertEquals("08:45", it.arrive); assertEquals("2h 15m", it.duration); assertEquals("Non-stop", it.stops); assertEquals(7227, it.priceNum) }   // 7,427 struck through, 7,227 charged
        assertEquals(6369, r.minOf { it.priceNum })
        assertTrue("the Rs 200 instant-off line is not a fare", r.none { it.priceNum == 200 || it.priceNum == 400 })
        assertTrue("fare lock text is not a fare", r.none { it.priceNum == 370 })
    }

    @Test fun tripCom() {
        val r = FlightParsers.tripCom(page("tripcom-bom-del"))
        assertEquals(4, r.size)
        r[0].let { assertEquals("IndiGo", it.airline); assertEquals("06:00", it.depart); assertEquals("08:10", it.arrive); assertEquals("2h 10m", it.duration); assertEquals(7469, it.priceNum) }   // 7,469 and 7,657 shown: the lower is the day-strip price
        assertEquals("Akasa Air", r[2].airline); assertEquals(7635, r[2].priceNum)
        assertEquals("Akasa Air", r[3].airline); assertEquals(7720, r[3].priceNum)
    }

    @Test fun tripComAppBannerIsNotAnAirline() {
        // seen live on 2026-12-03: after a card's prices Trip.com can show a line "Download" (app banner) before the airline line is reached
        val l = listOf("10:00", "2h 10m", "12:10", "BOM T2", "DEL T1", "₹ 8,888", "₹ 9,100", "Download", "Get the app for better prices", "IndiGo", "Airbus A321neo")
        val r = FlightParsers.tripCom(l)
        assertEquals(1, r.size); assertEquals("IndiGo", r[0].airline)
        assertTrue(FlightParsers.tripCom(l.filter { it != "IndiGo" }).isEmpty())
    }

    /** DEL-GOI, read live on the emulator on 2026-12-03 (connecting flights; first versions of the parsers polluted airline names and HappyFares gave nothing). */
    @Test fun delGoiLivePagesGiveCleanAirlines() {
        val hf = FlightParsers.happyFares(page("happyfares-del-goi"))
        assertTrue(hf.size == 3)
        hf[0].let { assertEquals("Air India", it.airline); assertEquals("23:00", it.depart); assertEquals("06:20", it.arrive); assertEquals("7h 20m", it.duration); assertEquals("1 stop", it.stops); assertEquals(11387, it.priceNum) }
        val bad = Regex("operated by|Business|Economy|[a-z][A-Z][a-z]+ ?(Air India|IndiGo)$|₹|^-$")
        val all = mapOf("hf" to hf, "bkf" to FlightParsers.bookingFlights(page("booking-flights-del-goi")), "gf" to FlightParsers.googleFlights(page("google-flights-del-goi")),
            "trip" to FlightParsers.tripCom(page("tripcom-del-goi")), "sk" to FlightParsers.skiplagged(page("skiplagged-del-goi")))
        all.forEach { (k, rows) ->
            assertTrue("$k gave rows", rows.isNotEmpty())
            rows.forEach { r -> assertTrue("$k airline '${r.airline}'", !bad.containsMatchIn(r.airline) && r.airline.length < 45) }
        }
        assertTrue(all.getValue("bkf").any { it.airline == "Air India" })
        assertEquals("Air India Express", FlightParsers.cleanGoogleAirline("Air India ExpressAir India"))
        assertEquals("IndiGo", FlightParsers.cleanGoogleAirline("IndiGo")); assertEquals("Air India", FlightParsers.cleanOperatedBy("Air India, operated by Air India Express"))
    }

    @Test fun bookingFlights() {
        val r = FlightParsers.bookingFlights(page("booking-flights-bom-del"))
        assertEquals(15, r.size)
        r[1].let { assertEquals("IndiGo", it.airline); assertEquals("6:00 AM", it.depart); assertEquals("8:10 AM", it.arrive); assertEquals("2h 10m", it.duration); assertEquals("Non-stop", it.stops); assertEquals(6940, it.priceNum); assertEquals("INR6,940", it.price) }
        r[3].let { assertEquals("Akasa Air", it.airline); assertEquals(6911, it.priceNum) }      // no fare-name line on this card
        assertEquals(6911, r.minOf { it.priceNum })
        assertEquals(setOf("IndiGo", "Akasa Air"), r.map { it.airline }.toSet())
    }

    @Test fun oyo() {
        val r = HotelParsers.oyo(page("oyo-goa"))
        assertEquals(20, r.size)
        r[0].let { assertEquals("Collection O Siolim Formerly Celeb Da Luna", it.name); assertEquals("4.6", it.rating); assertEquals(5, it.ratingScale); assertEquals(2288, it.priceNum); assertEquals("Pernem, Goa", it.area) }   // 1,998 + 290 taxes, NOT the page slider's 1,258
        r[1].let { assertEquals("Townhouse Calangute Formerly Hotel Horizon", it.name); assertEquals(2266, it.priceNum) }
        assertTrue(r.all { it.site == "OYO (member price)" })
        assertTrue(r.none { it.priceNum == 1548 || it.priceNum == 107344 })
    }

    @Test fun fabHotels() {
        val r = HotelParsers.fabHotels(page("fabhotels-goa"))
        assertEquals(4, r.size)                                    // the 5th card, "Sold out!", has no price and must not borrow another card's
        r[0].let { assertEquals("FabHotel Prime Rendezvous Beach Resort", it.name); assertEquals("Donapaula", it.area); assertEquals("3.9", it.rating); assertEquals(2820, it.priceNum) }   // 2,518 + 302 taxes
        assertEquals(listOf(2820, 2970, 3952, 4290), r.map { it.priceNum })
        assertTrue(r.none { it.name.contains("Aurelia") })
    }

    @Test fun treebo() {
        val r = HotelParsers.treebo(page("treebo-goa"))
        assertEquals(8, r.size)
        r[1].let { assertEquals("Treebo Green Village Resort with Pool", it.name); assertEquals("4.7", it.rating); assertEquals(10938, it.total); assertEquals(3, it.nights); assertEquals(3646, it.priceNum) }   // total for 3 nights / 3
        assertEquals(4340, r[0].priceNum)
    }

    @Test fun bookingHotels() {
        val r = HotelParsers.bookingHotels(page("booking-goa"))
        assertEquals(15, r.size)
        r[0].let { assertEquals("Hotel Near Calangute Beach", it.name); assertEquals("3.0", it.rating); assertEquals(10, it.ratingScale); assertEquals(756, it.priceNum); assertEquals("Calangute", it.area) }   // (2,160 + 108) / 3
        r[2].let { assertEquals("Art Tribe House", it.name); assertEquals("10", it.rating); assertEquals(758, it.priceNum) }    // discounted card: current price 2,152 + 122, not the original 2,445
        assertEquals("", r[1].rating)
        val dubai = HotelParsers.bookingHotels(page("booking-dubai"))
        assertEquals(12, dubai.size); assertEquals("Dubai hostel", dubai[0].name)
    }

    @Test fun airbnb() {
        val r = HotelParsers.airbnb(page("airbnb-goa"), 3)
        assertEquals(18, r.size)
        r[0].let { assertEquals("Flat in Calangute", it.name); assertEquals(9600, it.total); assertEquals(3200, it.priceNum); assertEquals("4.92", it.rating); assertEquals("home", it.type) }   // "₹9,600 for 3 nights"
        assertTrue(r.all { it.type == "home" })
        // Hotels only hides homes
        val merged = Merge.mergeHotels(mapOf("Airbnb" to r), listOf("Airbnb"))
        assertTrue(Merge.filterHotels(merged, Merge.HotelFilter(hotelsOnly = true)).isEmpty())
    }

    // ---- guards: a soft refusal is never shown as prices ------------------------------------------------------------

    @Test fun guardsOkOnRealPages() {
        val g = text("google-flights-bom-del")
        assertEquals(Guards.Verdict.OK, Guards.checkFlights(g, FlightParsers.googleFlights(Txt.lines(g)), bomTerms, delTerms).verdict)
        val o = text("oyo-goa")
        assertEquals(Guards.Verdict.OK, Guards.checkHotels(o, HotelParsers.oyo(Txt.lines(o)), listOf("Goa")).verdict)
    }

    @Test fun guardWrongPlace() {
        val o = text("oyo-goa")
        val c = Guards.checkHotels(o, HotelParsers.oyo(Txt.lines(o)), listOf("Jaipur"))
        assertEquals(Guards.Verdict.WRONG_PLACE, c.verdict); assertTrue(c.rows.isEmpty())
        val g = text("google-flights-bom-del")
        assertEquals(Guards.Verdict.WRONG_PLACE, Guards.checkFlights(g, FlightParsers.googleFlights(Txt.lines(g)), listOf("BLR", "Bengaluru"), delTerms).verdict)
    }

    @Test fun guardBlockedNoResultsForeignCurrencyBlank() {
        val kayak = "Skip to main content\nSecurity Check: Please confirm that you are a real KAYAK user. Continue\nTop Intl Flights Compare and book"
        assertEquals(Guards.Verdict.BLOCKED, Guards.checkFlights(kayak, emptyList(), bomTerms, delTerms).verdict)
        val easemytrip = "Oops! No flights found\nThere were no flights found for this date & route combination\nModify Search and try again to see results"
        assertEquals(Guards.Verdict.NO_RESULTS, Guards.checkFlights(easemytrip, emptyList(), bomTerms, delTerms).verdict)
        val usd = "Flights\nBOM Mumbai\nDEL Delhi\n\$85\n\$92\n\$110\nCurrency USD"
        assertEquals(Guards.Verdict.WRONG_CURRENCY, Guards.checkFlights(usd, emptyList(), bomTerms, delTerms).verdict)
        assertEquals(Guards.Verdict.BLANK, Guards.checkFlights("200-OK", emptyList(), bomTerms, delTerms).verdict)
        assertEquals(Guards.Verdict.FORMAT_CHANGED, Guards.checkHotels("Hotels in Goa and many words of text that has no prices at all, only an offer page", emptyList(), listOf("Goa")).verdict)
        assertTrue(Guards.looksBlocked("Are you a person or a robot?", 0)); assertFalse(Guards.looksBlocked("some real list with a robot in the footer", 12))
    }

    @Test fun guardPricePlausibilityAndMinimumRows() {
        val g = text("google-flights-bom-del")
        val rows = FlightParsers.googleFlights(Txt.lines(g))
        assertEquals(Guards.Verdict.TOO_FEW, Guards.checkFlights(g, rows.take(1), bomTerms, delTerms).verdict)
        val cheap = rows.take(5).map { it.copy(priceNum = 40) }     // 40 rupees for a flight is not a price
        assertEquals(Guards.Verdict.FORMAT_CHANGED, Guards.checkFlights(g, cheap, bomTerms, delTerms).verdict)
        val mixed = rows.take(5) + rows[5].copy(priceNum = 3_000_000)
        val ok = Guards.checkFlights(g, mixed, bomTerms, delTerms)
        assertEquals(Guards.Verdict.OK, ok.verdict); assertEquals(5, ok.rows.size)
    }

    // ---- end to end on real text: parse, merge across sites, sort ----------------------------------------------------

    @Test fun realFlightsMergeAcrossSites() {
        val src = mapOf(
            "Google Flights" to Merge.cheapestPerAirline(FlightParsers.googleFlights(page("google-flights-bom-del"))),
            "Skiplagged" to FlightParsers.skiplagged(page("skiplagged-bom-del")),
            "Booking.com Flights" to FlightParsers.bookingFlights(page("booking-flights-bom-del")),
            "HappyFares" to FlightParsers.happyFares(page("happyfares-bom-del")),
            "Trip.com" to FlightParsers.tripCom(page("tripcom-bom-del")),
        )
        val m = Merge.mergeFlights(src, listOf("Google Flights", "Skiplagged", "Booking.com Flights", "HappyFares", "Trip.com"))
        // one row per airline: IndiGo, Air India, Akasa Air (Air India Express from Skiplagged is hidden-city and left out; Starlight is its own airline)
        assertEquals(listOf("Akasa Air", "IndiGo", "Air India", "Starlight Airlines"), m.map { it.airline })
        val akasa = m[0]
        assertEquals(6369, akasa.priceNum); assertEquals("HappyFares", akasa.bookWith)             // HappyFares 6,369 beats Google 7,261 and Booking 6,911
        assertEquals("18:35", akasa.depart)                                                        // the times are HappyFares' times, replaced with the price
        assertEquals(listOf("HappyFares", "Booking.com Flights", "Google Flights", "Trip.com"), akasa.sites.map { it.site })
        assertEquals(Merge.AIRLINE_SITES["akasa"]!!.first, akasa.airlineSite!!.first)
        val indigo = m[1]; assertEquals(6584, indigo.priceNum); assertEquals("Google Flights", indigo.bookWith); assertEquals("6:00 AM", indigo.depart)
        // sorting and filters
        assertEquals("Akasa Air", Merge.sortFlights(m, Merge.FlightSort.CHEAPEST).first().airline)
        assertTrue(Merge.filterFlights(m, Merge.FlightFilter(nonStop = true)).size >= 3)
        assertTrue(Merge.filterFlights(m, Merge.FlightFilter(band = Merge.Band.EVENING)).all { (Txt.hour24(it.depart) ?: 0) >= 18 })
        assertEquals(listOf("IndiGo"), Merge.filterFlights(m, Merge.FlightFilter(airline = "indigo")).map { it.airline })
    }

    @Test fun realHotelsMergeAcrossSites() {
        val src = mapOf(
            "OYO" to HotelParsers.oyo(page("oyo-goa")), "FabHotels" to HotelParsers.fabHotels(page("fabhotels-goa")),
            "Treebo" to HotelParsers.treebo(page("treebo-goa")), "Booking.com" to HotelParsers.bookingHotels(page("booking-goa")),
            "Airbnb" to HotelParsers.airbnb(page("airbnb-goa"), 3),
        )
        val m = Merge.mergeHotels(src, src.keys.toList())
        assertTrue(m.size >= 50)
        assertTrue(m == m.sortedBy { it.priceNum })
        val only = Merge.filterHotels(m, Merge.HotelFilter(hotelsOnly = true))
        assertTrue(only.none { it.type == "home" })
        assertTrue(Merge.sortHotels(m, Merge.HotelSort.TOP_RATED).first().rating.toDouble() >= 9.5)    // ratings are on a 10-point scale: 5.0 of 5 = 10.0
        val fab = m.first { it.name.startsWith("FabHotel Prime Rendezvous") }
        assertEquals("7.8", fab.rating)                                                 // 3.9 of 5 -> 7.8 of 10
    }

    // ---- which sources run for which query ---------------------------------------------------------------------------

    @Test fun applicability() {
        val dom = com.travelmate.app.logic.compare.CompareQuery(CompareKind.FLIGHTS, "BOM", "DEL", "IN", "IN", java.time.LocalDate.of(2026, 12, 20))
        val intl = dom.copy(to = "DXB", toCc = "AE")
        assertNull(LiveSources.skip(LiveSources.HAPPY, dom)); assertEquals("domestic India flights only", LiveSources.skip(LiveSources.HAPPY, intl)!!.reason)
        assertNull(LiveSources.skip(LiveSources.GOOGLE, intl))
        val goa = com.travelmate.app.logic.compare.CompareQuery(CompareKind.HOTELS, destination = "Goa", destinationFull = "Goa, India", checkIn = java.time.LocalDate.of(2026, 12, 20), checkOut = java.time.LocalDate.of(2026, 12, 23), adults = 2)
        val dubai = goa.copy(destination = "Dubai", destinationFull = "Dubai, United Arab Emirates")
        val typed = goa.copy(destination = "Rishikesh", destinationFull = "Rishikesh")
        for (s in listOf(LiveSources.OYO, LiveSources.FAB, LiveSources.TREEBO)) {
            assertNull(LiveSources.skip(s, goa)); assertEquals("India only", LiveSources.skip(s, dubai)!!.reason); assertTrue(LiveSources.skip(s, typed)!!.reason.startsWith("India only"))
        }
        assertNull(LiveSources.skip(LiveSources.BOOKING, dubai)); assertNull(LiveSources.skip(LiveSources.AIRBNB, dubai))
        assertFalse(LiveSources.AIRBNB.defaultOn); assertTrue(LiveSources.ALL.filter { it.id !in setOf("abb", "ed", "ct", "gh", "kayak", "momondo") }.all { it.defaultOn }); assertTrue(listOf(LiveSources.EDREAMS, LiveSources.CLEARTRIP, LiveSources.GOOGLE_HOTELS).none { it.defaultOn })
    }

    @Test fun urlsAndCacheKeys() {
        val q = com.travelmate.app.logic.compare.CompareQuery(CompareKind.FLIGHTS, "BOM", "DEL", "IN", "IN", java.time.LocalDate.of(2026, 12, 24), null, 3)
        assertEquals("https://www.google.com/travel/flights?hl=en&curr=INR&q=One%20way%20flights%20from%20BOM%20to%20DEL%20on%202026-12-24", LiveSources.url(LiveSources.GOOGLE, q))
        assertEquals("https://skiplagged.com/flights/BOM/DEL/2026-12-24", LiveSources.url(LiveSources.SKIPLAGGED, q))
        assertTrue(LiveSources.url(LiveSources.HAPPY, q).startsWith("https://www.happyfares.in/flights/origin=BOM&destination=DEL&onward=24-12-2026&return=&type=DOMESTIC"))
        assertTrue(LiveSources.url(LiveSources.BOOKING_FLIGHTS, q).contains("BOM.AIRPORT-DEL.AIRPORT") && LiveSources.url(LiveSources.BOOKING_FLIGHTS, q).contains("currency=INR"))
        val h = com.travelmate.app.logic.compare.CompareQuery(CompareKind.HOTELS, destination = "Goa", destinationFull = "Goa, India", checkIn = java.time.LocalDate.of(2026, 12, 17), checkOut = java.time.LocalDate.of(2026, 12, 20), adults = 2)
        assertEquals("https://www.oyorooms.com/hotels-in-goa/?checkin=17/12/2026&checkout=20/12/2026&guests=2&roomConfig[]=2", LiveSources.url(LiveSources.OYO, h))
        assertEquals("https://www.fabhotels.com/hotels-in-goa?checkIn=2026-12-17&checkOut=2026-12-20&adults=2", LiveSources.url(LiveSources.FAB, h))
        assertEquals("https://www.treebo.com/hotels-in-goa/?checkin=2026-12-17&checkout=2026-12-20&roomconfig=2-0", LiveSources.url(LiveSources.TREEBO, h))
        assertEquals("https://www.booking.com/searchresults.html?ss=Goa%2C%20India&checkin=2026-12-17&checkout=2026-12-20&group_adults=2&no_rooms=1&selected_currency=INR&order=price", LiveSources.url(LiveSources.BOOKING, h))
        // same search = same key (the number of adults does not change a flight search: it is always read for one adult); another date or another source set = another key
        val ids = listOf("gf", "sk")
        assertEquals(LiveSources.cacheKey(q, ids), LiveSources.cacheKey(q.copy(adults = 1), ids.reversed()))
        assertTrue(LiveSources.cacheKey(q, ids) != LiveSources.cacheKey(q.copy(depart = java.time.LocalDate.of(2026, 12, 25)), ids))
        assertTrue(LiveSources.cacheKey(q, ids) != LiveSources.cacheKey(q, listOf("gf")))
        assertTrue(LiveSources.cacheKey(h, listOf("oyo")) != LiveSources.cacheKey(h.copy(adults = 3), listOf("oyo")))
    }
}
