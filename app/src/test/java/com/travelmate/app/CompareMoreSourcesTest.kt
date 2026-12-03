package com.travelmate.app

import com.travelmate.app.compare.LiveSources
import com.travelmate.app.compare.parsers.FlightParsers
import com.travelmate.app.compare.parsers.Guards
import com.travelmate.app.compare.parsers.HotelParsers
import com.travelmate.app.compare.parsers.Merge
import com.travelmate.app.compare.parsers.Txt
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * eDreams, Cleartrip and Google Hotels, on page text read by the app itself on the emulator on 2026-12-03 (debug_<id>.txt of a debug build).
 * `cleartrip-bom-del-spike` is the spike's read of the same page (the list layout with city lines); the two `-sparse` pages are what the app got
 * from Cleartrip live: a page with one card (the list did not fill), which must be called too few, never shown.
 */
class CompareMoreSourcesTest {
    private fun text(n: String) = javaClass.classLoader!!.getResourceAsStream("compare/pages/$n.txt")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
    private fun page(n: String) = Txt.lines(text(n))

    @Test fun eDreamsBomDel() {
        val r = FlightParsers.eDreams(page("edreams-bom-del"))
        assertEquals(28, r.size)
        r[0].let { assertEquals("Akasa Air", it.airline); assertEquals("18:35", it.depart); assertEquals("21:00", it.arrive); assertEquals("2h 25m", it.duration); assertEquals("Non-stop", it.stops); assertEquals(9484, it.priceNum); assertEquals("eDreams", it.site) }
        assertTrue(r.all { it.priceNum in 1000..100000 && it.airline.isNotBlank() })
        assertTrue("nearby-airport cards (BOM to HDO) are not in the list", r.none { it.depart == "10:15" && it.priceNum == 9500 })
        val c = Guards.checkFlights(text("edreams-bom-del"), r, listOf("BOM", "Mumbai"), listOf("DEL", "Delhi"))
        assertEquals(Guards.Verdict.OK, c.verdict)
    }

    @Test fun eDreamsDelGoi() {
        val t = text("edreams-del-goi")
        val r = FlightParsers.eDreams(Txt.lines(t))
        assertEquals(14, r.size)
        assertTrue(r.all { it.priceNum > 1000 })
        assertEquals(Guards.Verdict.OK, Guards.checkFlights(t, r, listOf("DEL", "Delhi"), listOf("GOI", "GOX", "Goa")).verdict)
    }

    @Test fun cleartripSpikeLayoutWithCities() {
        val r = FlightParsers.cleartrip(page("cleartrip-bom-del-spike"))
        assertTrue(r.size >= 5)
        r[0].let { assertEquals("SpiceJet", it.airline); assertEquals("22:30", it.depart); assertEquals("00:50", it.arrive); assertEquals("2h 20m", it.duration); assertEquals("Non-stop", it.stops); assertEquals(6911, it.priceNum) }
        assertEquals("the same card listed twice is kept once", 1, r.count { it.airline == "SpiceJet" && it.depart == "22:30" })
        assertTrue("Navi Mumbai (NMI) cards are another airport and are not read", r.none { it.airline == "Air India Express" && it.arrive == "07:35" } && r.none { it.airline == "Air India Express" && it.depart == "20:35" })
        assertTrue(r.any { it.airline == "Air India Express" && it.depart == "05:30" && it.arrive == "07:55" && it.priceNum == 7404 })
        assertTrue(r.any { it.airline == "Akasa Air" && it.priceNum == 6911 && it.arrive == "21:00" })
        assertTrue(r.any { it.airline == "IndiGo" && it.depart == "06:00" && it.priceNum == 7162 })
    }

    @Test fun cleartripSparseLivePagesAreTooFewNotPrices() {
        for ((n, from, to) in listOf(Triple("cleartrip-bom-del-sparse", listOf("BOM", "Mumbai"), listOf("DEL", "Delhi")), Triple("cleartrip-del-goi-sparse", listOf("DEL", "Delhi"), listOf("GOI", "GOX", "Goa")))) {
            val t = text(n)
            val r = FlightParsers.cleartrip(Txt.lines(t))
            assertTrue("$n: at most the one card of the page", r.size <= 1)
            val c = Guards.checkFlights(t, r, from, to)
            assertTrue("$n must not be shown as results", c.verdict != Guards.Verdict.OK && c.rows.isEmpty())
        }
    }

    @Test fun cleartripLayoutWithoutCityLines() {
        val lines = listOf("Partial Refundable", "Air India Express", "IX-1464", "05:30", "2h 5m", "Non-stop", "07:35", "₹7,213", "Book",
            "Flight Details", "Partial Refundable", "SpiceJet", "SG-613", "22:30", "2h 20m", "Non-stop", "00:50", "₹7,300", "Book", "IndiGo", "6E-762", "06:00", "2h 10m", "1 Stop", "08:10", "₹7,162", "Book")
        val r = FlightParsers.cleartrip(lines)
        assertEquals(listOf("Air India Express", "SpiceJet", "IndiGo"), r.map { it.airline })
        assertEquals("1 stop", r[2].stops)
        // a card under a "nearby airport" note is dropped
        val near = FlightParsers.cleartrip(listOf("Flight departs from nearby airport: Navi Mumbai", "Partial Refundable", "Air India Express", "IX-1464", "05:30", "2h 5m", "Non-stop", "07:35", "₹7,213", "Book"))
        assertEquals(0, near.size)
    }

    @Test fun googleHotelsGoaAndMumbai() {
        val goa = HotelParsers.googleHotels(page("googlehotels-goa"))
        assertEquals(18, goa.size)
        goa.first { it.name == "Falcon Resorts Goa by Dia Hotels" }.let { assertEquals(2560, it.priceNum); assertEquals("4.1", it.rating); assertEquals(5, it.ratingScale); assertEquals(3, it.stars); assertEquals("Google Hotels", it.site) }
        assertEquals(2175, goa.first { it.name == "Sea Breeze Village Calangute" }.priceNum)
        assertTrue("sponsored cards at the top are advertising and are not read", goa.none { it.name == "Fairfield by Marriott Goa Calangute" })
        assertTrue(goa.none { it.name == "GREAT DEAL" })
        assertEquals(Guards.Verdict.OK, Guards.checkHotels(text("googlehotels-goa"), goa, listOf("Goa")).verdict)
        val mum = HotelParsers.googleHotels(page("googlehotels-mumbai"))
        assertTrue(mum.size >= 10)
        assertTrue(mum.all { it.priceNum in 300..200000 && it.name.isNotBlank() })
        assertEquals(Guards.Verdict.OK, Guards.checkHotels(text("googlehotels-mumbai"), mum, listOf("Mumbai")).verdict)
    }

    @Test fun googleHotelsInDollarsIsNeverShownAsPrices() {
        val usd = listOf("Skip to main content", "Goa hotels", "Falcon Resorts Goa", "$78", "4.1", "(896)", "3-star hotel", "View prices", "Grand Vatika Resort", "$95", "4.5", "(1.6K)", "View prices",
            "Goa · 7,743 results", "Currency​USD", "Goa")
        assertEquals(0, HotelParsers.googleHotels(usd).size)
        val c = Guards.checkHotels(usd.joinToString("\n") + "\nGoa Goa Goa Goa Goa", emptyList(), listOf("Goa"))
        assertEquals(Guards.Verdict.WRONG_CURRENCY, c.verdict); assertTrue(c.rows.isEmpty())
        val none = Guards.checkHotels("No results found for these dates in Goa. Try other dates, Goa.", emptyList(), listOf("Goa"))
        assertTrue(none.verdict != Guards.Verdict.OK)
    }

    @Test fun newSourcesFitTheSourceList() {
        val ids = LiveSources.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(LiveSources.EDREAMS.late && LiveSources.CLEARTRIP.late && LiveSources.GOOGLE_HOTELS.late)
        assertTrue(LiveSources.ALL.filter { it.late }.map { it.id }.toSet() == setOf("ed", "ct", "gh"))
        assertEquals(14.5, LiveSources.EDREAMS.mb, 0.0)
        val q = CompareQuery(CompareKind.FLIGHTS, "BOM", "DEL", "IN", "IN", LocalDate.of(2026, 12, 24))
        assertEquals("https://www.edreams.in/travel/#results/type=O;dep=2026-12-24;from=BOM;to=DEL;internal=false;adults=1;children=0;infants=0;cabin=ECONOMY", LiveSources.url(LiveSources.EDREAMS, q))
        assertEquals("https://www.cleartrip.com/flights/results?adults=1&childs=0&infants=0&class=Economy&depart_date=24/12/2026&from=BOM&to=DEL&intl=n", LiveSources.url(LiveSources.CLEARTRIP, q))
        assertTrue(LiveSources.url(LiveSources.CLEARTRIP, q.copy(to = "DXB", toCc = "AE")).endsWith("intl=y"))
        val h = CompareQuery(CompareKind.HOTELS, destination = "Goa", destinationFull = "Goa, India", checkIn = LocalDate.of(2026, 12, 17), checkOut = LocalDate.of(2026, 12, 20), adults = 2)
        assertEquals("https://www.google.com/travel/search?hl=en&curr=INR&q=hotels%20in%20Goa%2C%20India%20from%2017%20December%202026%20to%2020%20December%202026%20for%202%20adults", LiveSources.url(LiveSources.GOOGLE_HOTELS, h))
        assertTrue(LiveSources.of(CompareKind.FLIGHTS).indexOf(LiveSources.TRIP) < LiveSources.of(CompareKind.FLIGHTS).indexOf(LiveSources.EDREAMS))
    }

    @Test fun mergeWithTheNewRows() {
        val order = listOf("Google Flights", "Skiplagged", "Booking.com Flights", "HappyFares", "Trip.com", "Cleartrip", "eDreams")
        val src = mapOf(
            "Google Flights" to Merge.cheapestPerAirline(FlightParsers.googleFlights(Txt.lines(text("google-flights-bom-del")))),
            "HappyFares" to FlightParsers.happyFares(page("happyfares-bom-del")),
            "Cleartrip" to FlightParsers.cleartrip(page("cleartrip-bom-del-spike")),
            "eDreams" to FlightParsers.eDreams(page("edreams-bom-del")),
        )
        val m = Merge.mergeFlights(src, order)
        assertTrue(m == m.sortedBy { it.priceNum })
        val sites = m.flatMap { it.sites.map { s -> s.site } }.toSet()
        assertTrue("Cleartrip" in sites && "eDreams" in sites)
        val akasa = m.first { it.airline == "Akasa Air" }
        assertEquals(setOf("HappyFares", "Google Flights", "Cleartrip", "eDreams"), akasa.sites.map { it.site }.toSet())
        assertTrue(akasa.sites == akasa.sites.sortedBy { it.priceNum })
        assertEquals(akasa.priceNum, akasa.sites.first().priceNum)
        // a row only eDreams knows keeps its own times and price
        assertEquals(1, akasa.sites.count { it.site == "eDreams" })
        // hotels: Google Hotels rows join the same hotel from another site and rate on the 10-point scale
        val g = HotelParsers.googleHotels(page("googlehotels-goa"))
        val other = listOf(com.travelmate.app.compare.parsers.HotelRow("OYO", "Sea Breeze Village Calangute", "4.0", 5, "₹2,500", 2500), com.travelmate.app.compare.parsers.HotelRow("FabHotels", "Sea Breeze Village Calangute", "", 5, "₹2,600", 2600))
        val hm = Merge.mergeHotels(mapOf("OYO" to other.take(1), "FabHotels" to other.drop(1), "Google Hotels" to g), listOf("OYO", "FabHotels", "Google Hotels"))
        val sb = hm.first { it.name == "Sea Breeze Village Calangute" }
        assertEquals(listOf("Google Hotels", "OYO", "FabHotels"), sb.sites.map { it.site })
        assertEquals(2175, sb.priceNum)
        assertTrue(hm == hm.sortedBy { it.priceNum })
    }
}
