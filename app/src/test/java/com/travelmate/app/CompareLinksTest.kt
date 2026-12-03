package com.travelmate.app

import com.travelmate.app.data.CompareStore
import com.travelmate.app.data.MemoryKeyValue
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.compare.*
import java.io.File
import java.net.URI
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CompareLinksTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "app/src/main/assets/compare/sites.json").isFile }
    private fun asset(n: String) = File(root, "app/src/main/assets/compare/$n").readText(Charsets.UTF_8)
    private val data by lazy { CompareData.fromJson(asset("airports.json"), asset("cities.json"), asset("places.json")) }
    private val sites by lazy { CompareLinks.parseSites(asset("sites.json")) }
    private val today = LocalDate.of(2026, 12, 3)
    private val dep = LocalDate.of(2026, 12, 20)
    private val ret = LocalDate.of(2027, 1, 5)

    private fun flight(ret: LocalDate? = null, from: String = "BOM", to: String = "DEL", toCc: String = "IN", adults: Int = 2) =
        CompareQuery(CompareKind.FLIGHTS, from, to, "IN", toCc, dep, ret, adults)
    private val hotel = CompareQuery(CompareKind.HOTELS, destination = "Goa", destinationFull = "Goa, India", checkIn = dep, checkOut = LocalDate.of(2026, 12, 24), adults = 2)

    @Test fun placeholdersHaveTheRightValues() {
        val v = CompareLinks.flightVars(flight(ret))
        assertEquals("bom", v["FROM_L"]); assertEquals("261220", v["DEP_YYMMDD"]); assertEquals("20122026", v["DEP_DDMMYYYY"])
        assertEquals("2012", v["DEP_DDMM"]); assertEquals("20/12/2026", v["DEP_DMY"]); assertEquals("20-12-2026", v["DEP_DMY_DASH"]); assertEquals("20261220", v["DEP_YYYYMMDD"])
        assertEquals("12/20/2026", v["DEP_MDY"]); assertEquals("2026-12-20", v["DEP"]); assertEquals("2", v["ADULTS"]); assertEquals("false", v["INTL"]); assertEquals("n", v["INTL_YN"])
        assertEquals("270105", v["RET_YYMMDD"]); assertEquals("0501", v["RET_DDMM"]); assertEquals("05/01/2027", v["RET_DMY"]); assertEquals("05012027", v["RET_DDMMYYYY"])
        val intl = CompareLinks.flightVars(flight(to = "DXB", toCc = "AE"))
        assertEquals("true", intl["INTL"]); assertEquals("y", intl["INTL_YN"]); assertEquals("AE", intl["TO_CC"]); assertNull(intl["RET"])
        val h = CompareLinks.hotelVars(hotel)
        assertEquals("Goa%2C%20India", h["DEST"]); assertEquals("Goa", h["DEST_SHORT"]); assertEquals("Goa,India", h["DEST_KAYAK"]); assertEquals("goa", h["DEST_SLUG"])
        assertEquals("20%20December%202026", h["IN_LONG"]); assertEquals("24%20December%202026", h["OUT_LONG"]); assertEquals("4", h["NIGHTS"]); assertEquals("2026-12-24", h["OUT"])
        assertEquals("sao-paulo", CompareLinks.hotelVars(hotel.copy(destination = "São Paulo"))["DEST_SLUG"])
        assertEquals("%C3%BC%20%26", CompareLinks.enc("ü &"))
    }

    @Test fun everyTemplateUsesOnlyKnownPlaceholders() {
        sites[CompareKind.FLIGHTS]!!.forEach { s -> listOfNotNull(s.url, s.urlRet).forEach { assertTrue("${s.name} $it", CompareLinks.FLIGHT_PLACEHOLDERS.containsAll(CompareLinks.placeholdersOf(it))) } }
        sites[CompareKind.HOTELS]!!.forEach { s -> assertTrue(s.name, CompareLinks.HOTEL_PLACEHOLDERS.containsAll(CompareLinks.placeholdersOf(s.url))) }
        // a return-only placeholder must never sit in the one-way link
        sites[CompareKind.FLIGHTS]!!.forEach { s -> assertTrue(s.name, CompareLinks.placeholdersOf(s.url).none { it.startsWith("RET") }) }
        assertTrue(sites[CompareKind.FLIGHTS]!!.size >= 30); assertTrue(sites[CompareKind.HOTELS]!!.size >= 30)
    }

    private fun checkAll(links: List<CompareLink>, expected: Int) {
        assertEquals(expected, links.size)
        links.forEach {
            assertTrue("${it.name} ${it.url}", CompareLinks.isSafeUrl(it.url))
            assertFalse(it.url, it.url.contains("{") || it.url.contains(" "))
            assertEquals("https", URI(it.url).scheme)
            assertTrue(it.note.isNotBlank())
        }
    }

    @Test fun everySiteBuildsAValidLinkForEveryKindOfSearch() {
        val f = sites[CompareKind.FLIGHTS]!!; val h = sites[CompareKind.HOTELS]!!
        checkAll(CompareLinks.buildLinks(CompareKind.FLIGHTS, flight(), f, today), f.size)
        checkAll(CompareLinks.buildLinks(CompareKind.FLIGHTS, flight(ret), f, today), f.size)
        checkAll(CompareLinks.buildLinks(CompareKind.FLIGHTS, flight(ret, "DEL", "SIN", "SG"), f, today), f.size)
        checkAll(CompareLinks.buildLinks(CompareKind.HOTELS, hotel, h, today), h.size)
        checkAll(CompareLinks.buildLinks(CompareKind.HOTELS, hotel.copy(destination = "Zürich & Co", destinationFull = "Zürich & Co, Switzerland"), h, today), h.size)
    }

    @Test fun linksCarryTheSearchAndNotesAreHonest() {
        val f = sites[CompareKind.FLIGHTS]!!
        val oneWay = CompareLinks.buildLinks(CompareKind.FLIGHTS, flight(), f, today).associateBy { it.name }
        assertEquals("https://www.skyscanner.co.in/transport/flights/bom/del/261220/?adultsv2=2&cabinclass=economy", oneWay["Skyscanner"]!!.url)
        assertTrue(oneWay["MakeMyTrip"]!!.url.contains("itinerary=BOM-DEL-20/12/2026") && oneWay["MakeMyTrip"]!!.url.contains("intl=false"))
        assertEquals("opens the search for you", oneWay["Skyscanner"]!!.note)
        assertEquals("opens the home page: type your trip", oneWay["IndiGo"]!!.note)
        assertTrue(oneWay["ixigo"]!!.url.contains("date=20122026"))
        val round = CompareLinks.buildLinks(CompareKind.FLIGHTS, flight(ret), f, today).associateBy { it.name }
        assertTrue(round["Skyscanner"]!!.url.contains("/261220/270105/"))
        assertTrue(round["MakeMyTrip"]!!.url.contains("BOM-DEL-20/12/2026_DEL-BOM-05/01/2027"))
        assertEquals("opens the outbound flight; add the return on the site", round["Goibibo"]!!.note)
        val hot = CompareLinks.buildLinks(CompareKind.HOTELS, hotel, sites[CompareKind.HOTELS]!!, today).associateBy { it.name }
        assertEquals("https://www.kayak.co.in/hotels", hot["Kayak Hotels"]!!.url); assertTrue(hot["Vrbo"]!!.url.contains("destination=Goa%2C%20India&startDate=2026-12-20"))
        assertTrue(hot["Booking.com"]!!.url.contains("ss=Goa%2C%20India&checkin=2026-12-20&checkout=2026-12-24&group_adults=2"))
        assertEquals("opens the home page: type your stay", hot["Taj Hotels"]!!.note)
        // no site may claim a price
        (oneWay.values + hot.values).forEach { assertFalse(it.note.contains("price", true) || it.note.contains("cheap", true) || it.note.contains("best", true)) }
        assertEquals("Airlines", oneWay["IndiGo"]!!.section); assertEquals("Hotel chains", hot["Hilton"]!!.section); assertEquals("Travel sites", oneWay["Skyscanner"]!!.section)
    }

    @Test fun validation() {
        fun p(q: CompareQuery) = CompareLinks.validate(q, today).map { it.field }
        assertTrue(p(flight()).isEmpty()); assertTrue(p(flight(ret)).isEmpty()); assertTrue(p(hotel).isEmpty())
        assertEquals(listOf("from"), p(flight(from = "BO"))); assertEquals(listOf("to"), p(flight(to = "BOM")))
        assertEquals(listOf("from"), p(flight(from = "bom")))
        assertEquals(listOf("depart"), p(flight().copy(depart = null))); assertEquals(listOf("depart"), p(flight().copy(depart = today.minusDays(1))))
        assertTrue(p(flight().copy(depart = today)).isEmpty())
        assertEquals(listOf("ret"), p(flight(dep.minusDays(1)))); assertTrue(p(flight(dep)).isEmpty())
        assertEquals(listOf("adults"), p(flight(adults = 0))); assertEquals(listOf("adults"), p(flight(adults = 10))); assertTrue(p(flight(adults = 9)).isEmpty())
        assertEquals(listOf("destination"), p(hotel.copy(destination = " ")))
        assertEquals(listOf("checkOut"), p(hotel.copy(checkOut = dep))); assertEquals(listOf("checkOut"), p(hotel.copy(checkOut = dep.plusDays(31))))
        assertTrue(p(hotel.copy(checkOut = dep.plusDays(30))).isEmpty()); assertTrue(p(hotel.copy(checkOut = dep.plusDays(1))).isEmpty())
        assertEquals(listOf("checkIn"), p(hotel.copy(checkIn = today.minusDays(1), checkOut = dep)))
        // an invalid search builds nothing
        assertTrue(CompareLinks.buildLinks(CompareKind.FLIGHTS, flight(from = "x"), sites[CompareKind.FLIGHTS]!!, today).isEmpty())
        assertFalse(CompareLinks.isSafeUrl("http://a.com/x")); assertFalse(CompareLinks.isSafeUrl("https://a.com/{X}")); assertFalse(CompareLinks.isSafeUrl("https://a.com/a b"))
        assertFalse(CompareLinks.isSafeUrl("intent://x#Intent;end"))
    }

    // ---- search
    @Test fun dataSizesAndContent() {
        assertTrue(asset("airports.json").toByteArray().size < 150_000); assertTrue(asset("cities.json").toByteArray().size < 60_000)
        assertTrue(data.airports.count { it.isIndia } >= 100); assertTrue(data.airports.size in 500..900)
        assertTrue(data.places.size == 102 && data.places.values.all { it.iata.isEmpty() || data.airport(it.iata) != null })
    }

    @Test fun airportSearch() {
        fun top(q: String) = CompareSearch.airports(q, data.airports).firstOrNull()?.iata
        assertEquals("BOM", top("bom")); assertEquals("BOM", top("Mumbai")); assertEquals("BOM", top("Bombay")); assertEquals("BLR", top("Bangalore"))
        assertEquals("CCU", top("calcutta")); assertEquals("MAA", top("Madras")); assertEquals("DEL", top("Delhi")); assertEquals("COK", top("cochin"))
        assertEquals("DEL", top("new delhi")); assertEquals("LHR", top("lhr")); assertEquals("ZRH", top("zurich")); assertEquals("TRV", top("trivandrum"))
        assertTrue(CompareSearch.airports("goa", data.airports).take(2).map { it.iata }.toSet() == setOf("GOI", "GOX"))
        assertTrue(CompareSearch.airports("m", data.airports).isEmpty())
        assertTrue(CompareSearch.airports("dubai", data.airports).any { it.iata == "DXB" })
        assertTrue(CompareSearch.airports("tokyo", data.airports).map { it.iata }.containsAll(listOf("HND", "NRT")))
        assertTrue(CompareSearch.airports("narita", data.airports).any { it.iata == "NRT" })
        assertTrue(CompareSearch.airports("indira gandhi", data.airports).any { it.iata == "DEL" })
        assertEquals("DEL", CompareSearch.airports("DEL", data.airports).first().iata)
        assertEquals(setOf("IN"), CompareSearch.airports("del", data.airports, 1).map { it.cc }.toSet())
    }

    @Test fun citySearch() {
        fun top(q: String) = CompareSearch.cities(q, data.cities).firstOrNull()?.name
        assertEquals("Mumbai", top("Bombay")); assertEquals("Mumbai", top("mumbai")); assertEquals("Goa", CompareSearch.cities("goa", data.cities).first { it.isIndia }.name)
        assertTrue(CompareSearch.cities("munnar", data.cities).any { it.name == "Munnar" }); assertTrue(CompareSearch.cities("zurich", data.cities).any { it.cc == "CH" })
        assertEquals("Goa, India", CompareSearch.cities("goa", data.cities).first { it.isIndia }.full)
        assertEquals("o", CompareSearch.fold("Ø")); assertEquals("reykjavik", CompareSearch.fold("Reykjavík")); assertEquals("d", CompareSearch.fold("Ð"))
    }

    @Test fun airportInText() {
        assertEquals(listOf("BOM", "DEL"), CompareSearch.airportsInText("IndiGo 6E 123 BOM-DEL", data.airports).map { it.iata })
        assertEquals(listOf("BOM", "DEL"), CompareSearch.airportsInText("Flight Mumbai to Delhi", data.airports).map { it.iata })
        assertEquals("GOI", CompareSearch.airportForCity("Goa", data.airports, "IN")!!.iata.let { if (it == "GOX") "GOI" else it })
    }

    // ---- prefill
    private fun trip(cities: List<String>, cc: String = "in", s: LocalDate? = dep, e: LocalDate? = dep.plusDays(5), adults: Int = 3) =
        Trip(id = "t1", name = "T", country = cc, cities = cities, startDay = s, endDay = e, adults = adults)

    @Test fun prefillFromTheActiveTrip() {
        val f = ComparePrefill.flights(trip(listOf("Goa")), emptyList(), CompareQuery(CompareKind.FLIGHTS, from = "DEL", fromCc = "IN"), data, today)
        assertEquals("DEL", f.from); assertTrue(f.to == "GOI" || f.to == "GOX"); assertEquals(dep, f.depart); assertEquals(dep.plusDays(5), f.ret); assertEquals(3, f.adults)
        assertTrue(CompareLinks.validate(f, today).isEmpty())
        val h = ComparePrefill.hotels(trip(listOf("Goa")), null, data, today)
        assertEquals("Goa", h.destination); assertEquals("Goa, India", h.destinationFull); assertEquals(dep, h.checkIn); assertEquals(dep.plusDays(5), h.checkOut)
        assertTrue(CompareLinks.validate(h, today).isEmpty())
        // a trip in the past leaves the dates empty; no trip gives an empty form
        val past = ComparePrefill.flights(trip(listOf("Goa"), s = today.minusDays(20), e = today.minusDays(10)), emptyList(), null, data, today)
        assertNull(past.depart); assertNull(past.ret)
        val none = ComparePrefill.flights(null, emptyList(), null, data, today)
        assertEquals("", none.to); assertNull(none.depart)
        // a trip already running: out today
        assertEquals(today, ComparePrefill.hotels(trip(listOf("Goa"), s = today.minusDays(2), e = today.plusDays(3)), null, data, today).checkIn)
        // an unknown city stays as typed
        assertEquals("Nowhereville", ComparePrefill.hotels(trip(listOf("Nowhereville")), null, data, today).destination)
    }

    @Test fun planFlightItemsWin() {
        val d = dep.plusDays(2)
        val q = ComparePrefill.flights(trip(listOf("Goa")), listOf(FlightHint("Flight BOM-DEL", null, d), FlightHint("Flight later", null, d.plusDays(9))), null, data, today)
        assertEquals("BOM", q.from); assertEquals("DEL", q.to); assertEquals(d, q.depart); assertEquals(dep.plusDays(5), q.ret)
        val one = ComparePrefill.flights(null, listOf(FlightHint("Flight to Mumbai", "Mumbai airport", d)), null, data, today)
        assertEquals("BOM", one.to)
    }

    @Test fun placeEntryPoints() {
        val q = ComparePrefill.hotelsInPlace("udaipur", "Udaipur", data, null)
        assertEquals("Udaipur", q.destination); assertEquals(2, q.adults)
        assertEquals("UDR", ComparePrefill.flightsToPlace("udaipur", data, null).to)
        assertEquals("Goa", ComparePrefill.hotelsInPlace("goa-coast", "x", data, null).destination)
        assertEquals("", ComparePrefill.flightsToPlace("no-such", data, null).to)
    }

    // ---- history
    @Test fun historyKeepsFiveNewestFirstAndNeverTheSameTwice() {
        val store = CompareStore(MemoryKeyValue())
        for (c in listOf("AAA", "BBB", "CCC", "DDD", "EEE", "FFF", "GGG")) store.add(flight().copy(to = c))
        val l = store.recent()
        assertEquals(5, l.size)
        val q = flight(ret); store.add(q); store.add(flight()); store.add(q)
        assertEquals(q, store.recent().first()); assertEquals(1, store.recent().count { it == q })
        store.add(hotel); assertEquals(hotel, store.last(CompareKind.HOTELS)); assertEquals(q, store.last(CompareKind.FLIGHTS))
        assertEquals(q.summary(), "BOM to DEL, 20 Dec - 5 Jan")
        val back = CompareQuery.listFromJson(CompareQuery.listToJson(store.recent())); assertEquals(store.recent(), back)
        assertTrue(CompareQuery.listFromJson("garbage").isEmpty())
        store.clear(); assertTrue(store.recent().isEmpty())
    }

    @Test fun decoyStoreIsInMemoryAndSeparate() {
        val a = CompareStore(MemoryKeyValue()); val b = CompareStore(MemoryKeyValue())
        a.add(flight()); assertTrue(b.recent().isEmpty())
    }

    @Test fun backupAndWipeCoverTheKey() {
        assertTrue("tm_compare" in com.travelmate.app.backup.BackupSettings.files)
        assertTrue("tm_compare" in com.travelmate.app.data.AppDb.WIPED_PREFS)
        assertTrue(CompareFlags.LIVE_PRICES)
    }
}
