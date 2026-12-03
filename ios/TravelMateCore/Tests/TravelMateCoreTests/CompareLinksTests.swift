import XCTest
@testable import TravelMateCore

/// The twin of Android's CompareLinksTest: the same links, the same form checks, the same airport and city search, the same prefill rules.
final class CompareLinksTests: XCTestCase {
    private func asset(_ n: String) -> String { try! String(contentsOf: CompareRealPagesTests.root.appendingPathComponent("app/src/main/assets/compare/\(n)"), encoding: .utf8) }
    private lazy var data = CompareData.fromJson(airports: asset("airports.json"), cities: asset("cities.json"), places: asset("places.json"))!
    private lazy var sites = CompareLinks.parseSites(asset("sites.json"))
    private let today = CDate.make(2026, 12, 3), dep = CDate.make(2026, 12, 20), ret = CDate.make(2027, 1, 5)

    private func flight(ret: Int64? = nil, from: String = "BOM", to: String = "DEL", toCc: String = "IN", adults: Int = 2) -> CompareQuery { CompareQuery(.flights, from: from, to: to, fromCc: "IN", toCc: toCc, depart: dep, ret: ret, adults: adults) }
    private var hotel: CompareQuery { CompareQuery(.hotels, adults: 2, destination: "Goa", destinationFull: "Goa, India", checkIn: dep, checkOut: CDate.make(2026, 12, 24)) }

    func testPlaceholdersHaveTheRightValues() {
        let v = CompareLinks.flightVars(flight(ret: ret))
        XCTAssertEqual(v["FROM_L"], "bom"); XCTAssertEqual(v["DEP_YYMMDD"], "261220"); XCTAssertEqual(v["DEP_DDMMYYYY"], "20122026")
        XCTAssertEqual(v["DEP_DDMM"], "2012"); XCTAssertEqual(v["DEP_DMY"], "20/12/2026"); XCTAssertEqual(v["DEP_DMY_DASH"], "20-12-2026"); XCTAssertEqual(v["DEP_YYYYMMDD"], "20261220")
        XCTAssertEqual(v["DEP_MDY"], "12/20/2026"); XCTAssertEqual(v["DEP"], "2026-12-20"); XCTAssertEqual(v["ADULTS"], "2"); XCTAssertEqual(v["INTL"], "false"); XCTAssertEqual(v["INTL_YN"], "n")
        XCTAssertEqual(v["RET_YYMMDD"], "270105"); XCTAssertEqual(v["RET_DDMM"], "0501"); XCTAssertEqual(v["RET_DMY"], "05/01/2027"); XCTAssertEqual(v["RET_DDMMYYYY"], "05012027")
        let intl = CompareLinks.flightVars(flight(to: "DXB", toCc: "AE"))
        XCTAssertEqual(intl["INTL"], "true"); XCTAssertEqual(intl["INTL_YN"], "y"); XCTAssertEqual(intl["TO_CC"], "AE"); XCTAssertNil(intl["RET"])
        let h = CompareLinks.hotelVars(hotel)
        XCTAssertEqual(h["DEST"], "Goa%2C%20India"); XCTAssertEqual(h["DEST_SHORT"], "Goa"); XCTAssertEqual(h["DEST_KAYAK"], "Goa,India"); XCTAssertEqual(h["DEST_SLUG"], "goa")
        XCTAssertEqual(h["IN_LONG"], "20%20December%202026"); XCTAssertEqual(h["OUT_LONG"], "24%20December%202026"); XCTAssertEqual(h["NIGHTS"], "4"); XCTAssertEqual(h["OUT"], "2026-12-24")
        var sp = hotel; sp.destination = "São Paulo"
        XCTAssertEqual(CompareLinks.hotelVars(sp)["DEST_SLUG"], "sao-paulo")
        XCTAssertEqual(CompareLinks.enc("ü &"), "%C3%BC%20%26")
    }

    func testEveryTemplateUsesOnlyKnownPlaceholders() {
        for s in sites[.flights]! { for u in [s.url] + (s.urlRet.map { [$0] } ?? []) { XCTAssertTrue(CompareLinks.flightPlaceholders.isSuperset(of: CompareLinks.placeholdersOf(u)), "\(s.name) \(u)") } }
        for s in sites[.hotels]! { XCTAssertTrue(CompareLinks.hotelPlaceholders.isSuperset(of: CompareLinks.placeholdersOf(s.url)), s.name) }
        for s in sites[.flights]! { XCTAssertTrue(CompareLinks.placeholdersOf(s.url).allSatisfy { !$0.hasPrefix("RET") }, s.name) }
        XCTAssertTrue(sites[.flights]!.count >= 30); XCTAssertTrue(sites[.hotels]!.count >= 30)
    }

    private func checkAll(_ links: [CompareLink], _ expected: Int) {
        XCTAssertEqual(links.count, expected)
        for l in links {
            XCTAssertTrue(CompareLinks.isSafeUrl(l.url), "\(l.name) \(l.url)")
            XCTAssertFalse(l.url.contains("{") || l.url.contains(" "), l.url)
            XCTAssertFalse(l.note.isEmpty)
        }
    }

    func testEverySiteBuildsAValidLinkForEveryKindOfSearch() {
        let f = sites[.flights]!, h = sites[.hotels]!
        checkAll(CompareLinks.buildLinks(.flights, flight(), f, today: today), f.count)
        checkAll(CompareLinks.buildLinks(.flights, flight(ret: ret), f, today: today), f.count)
        checkAll(CompareLinks.buildLinks(.flights, flight(ret: ret, from: "DEL", to: "SIN", toCc: "SG"), f, today: today), f.count)
        checkAll(CompareLinks.buildLinks(.hotels, hotel, h, today: today), h.count)
        var z = hotel; z.destination = "Zürich & Co"; z.destinationFull = "Zürich & Co, Switzerland"
        checkAll(CompareLinks.buildLinks(.hotels, z, h, today: today), h.count)
    }

    func testLinksCarryTheSearchAndNotesAreHonest() {
        let f = sites[.flights]!
        let oneWay = Dictionary(CompareLinks.buildLinks(.flights, flight(), f, today: today).map { ($0.name, $0) }, uniquingKeysWith: { a, _ in a })
        XCTAssertEqual(oneWay["Skyscanner"]!.url, "https://www.skyscanner.co.in/transport/flights/bom/del/261220/?adultsv2=2&cabinclass=economy")
        XCTAssertTrue(oneWay["MakeMyTrip"]!.url.contains("itinerary=BOM-DEL-20/12/2026") && oneWay["MakeMyTrip"]!.url.contains("intl=false"))
        XCTAssertEqual(oneWay["Skyscanner"]!.note, "opens the search for you")
        XCTAssertEqual(oneWay["IndiGo"]!.note, "opens the home page: type your trip")
        XCTAssertTrue(oneWay["ixigo"]!.url.contains("date=20122026"))
        let round = Dictionary(CompareLinks.buildLinks(.flights, flight(ret: ret), f, today: today).map { ($0.name, $0) }, uniquingKeysWith: { a, _ in a })
        XCTAssertTrue(round["Skyscanner"]!.url.contains("/261220/270105/"))
        XCTAssertTrue(round["MakeMyTrip"]!.url.contains("BOM-DEL-20/12/2026_DEL-BOM-05/01/2027"))
        XCTAssertEqual(round["Goibibo"]!.note, "opens the outbound flight; add the return on the site")
        let hot = Dictionary(CompareLinks.buildLinks(.hotels, hotel, sites[.hotels]!, today: today).map { ($0.name, $0) }, uniquingKeysWith: { a, _ in a })
        XCTAssertEqual(hot["Kayak Hotels"]!.url, "https://www.kayak.co.in/hotels"); XCTAssertTrue(hot["Vrbo"]!.url.contains("destination=Goa%2C%20India&startDate=2026-12-20"))
        XCTAssertTrue(hot["Booking.com"]!.url.contains("ss=Goa%2C%20India&checkin=2026-12-20&checkout=2026-12-24&group_adults=2"))
        XCTAssertEqual(hot["Taj Hotels"]!.note, "opens the home page: type your stay")
        for l in Array(oneWay.values) + Array(hot.values) { let n = l.note.lowercased(); XCTAssertFalse(n.contains("price") || n.contains("cheap") || n.contains("best")) }
        XCTAssertEqual(oneWay["IndiGo"]!.section, "Airlines"); XCTAssertEqual(hot["Hilton"]!.section, "Hotel chains"); XCTAssertEqual(oneWay["Skyscanner"]!.section, "Travel sites")
    }

    func testValidation() {
        func p(_ q: CompareQuery) -> [String] { CompareLinks.validate(q, today: today).map { $0.field } }
        XCTAssertTrue(p(flight()).isEmpty); XCTAssertTrue(p(flight(ret: ret)).isEmpty); XCTAssertTrue(p(hotel).isEmpty)
        XCTAssertEqual(p(flight(from: "BO")), ["from"]); XCTAssertEqual(p(flight(to: "BOM")), ["to"]); XCTAssertEqual(p(flight(from: "bom")), ["from"])
        var q = flight(); q.depart = nil; XCTAssertEqual(p(q), ["depart"])
        q = flight(); q.depart = today - 1; XCTAssertEqual(p(q), ["depart"])
        q = flight(); q.depart = today; XCTAssertTrue(p(q).isEmpty)
        XCTAssertEqual(p(flight(ret: dep - 1)), ["ret"]); XCTAssertTrue(p(flight(ret: dep)).isEmpty)
        XCTAssertEqual(p(flight(adults: 0)), ["adults"]); XCTAssertEqual(p(flight(adults: 10)), ["adults"]); XCTAssertTrue(p(flight(adults: 9)).isEmpty)
        var h = hotel; h.destination = " "; XCTAssertEqual(p(h), ["destination"])
        h = hotel; h.checkOut = dep; XCTAssertEqual(p(h), ["checkOut"])
        h = hotel; h.checkOut = dep + 31; XCTAssertEqual(p(h), ["checkOut"])
        h = hotel; h.checkOut = dep + 30; XCTAssertTrue(p(h).isEmpty)
        h = hotel; h.checkOut = dep + 1; XCTAssertTrue(p(h).isEmpty)
        h = hotel; h.checkIn = today - 1; h.checkOut = dep; XCTAssertEqual(p(h), ["checkIn"])
        XCTAssertTrue(CompareLinks.buildLinks(.flights, flight(from: "x"), sites[.flights]!, today: today).isEmpty)
        XCTAssertFalse(CompareLinks.isSafeUrl("http://a.com/x")); XCTAssertFalse(CompareLinks.isSafeUrl("https://a.com/{X}")); XCTAssertFalse(CompareLinks.isSafeUrl("https://a.com/a b"))
        XCTAssertFalse(CompareLinks.isSafeUrl("intent://x#Intent;end"))
    }

    func testDataSizesAndContent() {
        XCTAssertTrue(asset("airports.json").utf8.count < 150_000); XCTAssertTrue(asset("cities.json").utf8.count < 60_000)
        XCTAssertTrue(data.airports.filter { $0.isIndia }.count >= 100); XCTAssertTrue((500...900).contains(data.airports.count))
        XCTAssertTrue(data.places.count == 102 && data.places.values.allSatisfy { $0.iata.isEmpty || data.airport($0.iata) != nil })
    }

    func testAirportSearch() {
        func top(_ q: String) -> String? { CompareSearch.airports(q, data.airports).first?.iata }
        XCTAssertEqual(top("bom"), "BOM"); XCTAssertEqual(top("Mumbai"), "BOM"); XCTAssertEqual(top("Bombay"), "BOM"); XCTAssertEqual(top("Bangalore"), "BLR")
        XCTAssertEqual(top("calcutta"), "CCU"); XCTAssertEqual(top("Madras"), "MAA"); XCTAssertEqual(top("Delhi"), "DEL"); XCTAssertEqual(top("cochin"), "COK")
        XCTAssertEqual(top("new delhi"), "DEL"); XCTAssertEqual(top("lhr"), "LHR"); XCTAssertEqual(top("zurich"), "ZRH"); XCTAssertEqual(top("trivandrum"), "TRV")
        XCTAssertEqual(Set(CompareSearch.airports("goa", data.airports).prefix(2).map { $0.iata }), ["GOI", "GOX"])
        XCTAssertTrue(CompareSearch.airports("m", data.airports).isEmpty)
        XCTAssertTrue(CompareSearch.airports("dubai", data.airports).contains { $0.iata == "DXB" })
        XCTAssertTrue(CompareSearch.airports("indira gandhi", data.airports).contains { $0.iata == "DEL" })
        XCTAssertEqual(CompareSearch.airports("DEL", data.airports).first?.iata, "DEL")
        XCTAssertEqual(Set(CompareSearch.airports("del", data.airports, limit: 1).map { $0.cc }), ["IN"])
    }

    func testCitySearch() {
        func top(_ q: String) -> String? { CompareSearch.cities(q, data.cities).first?.name }
        XCTAssertEqual(top("Bombay"), "Mumbai"); XCTAssertEqual(top("mumbai"), "Mumbai")
        XCTAssertEqual(CompareSearch.cities("goa", data.cities).first { $0.isIndia }?.name, "Goa")
        XCTAssertTrue(CompareSearch.cities("munnar", data.cities).contains { $0.name == "Munnar" }); XCTAssertTrue(CompareSearch.cities("zurich", data.cities).contains { $0.cc == "CH" })
        XCTAssertEqual(CompareSearch.cities("goa", data.cities).first { $0.isIndia }?.full, "Goa, India")
        XCTAssertEqual(CompareSearch.fold("Ø"), "o"); XCTAssertEqual(CompareSearch.fold("Reykjavík"), "reykjavik"); XCTAssertEqual(CompareSearch.fold("Ð"), "d")
    }

    func testAirportInText() {
        XCTAssertEqual(CompareSearch.airportsInText("IndiGo 6E 123 BOM-DEL", data.airports).map { $0.iata }, ["BOM", "DEL"])
        XCTAssertEqual(CompareSearch.airportsInText("Flight Mumbai to Delhi", data.airports).map { $0.iata }, ["BOM", "DEL"])
        let g = CompareSearch.airportForCity("Goa", data.airports, cc: "IN")!.iata
        XCTAssertTrue(g == "GOI" || g == "GOX")
    }

    private func trip(_ cities: [String], cc: String = "in", s: Int64? = nil, e: Int64? = nil, adults: Int = 3) -> Trip {
        Trip(id: "t1", name: "T", country: cc, cities: cities, startDay: s ?? dep, endDay: e ?? dep + 5, adults: adults)
    }

    func testPrefillFromTheActiveTrip() {
        let f = ComparePrefill.flights(trip: trip(["Goa"]), flights: [], last: CompareQuery(.flights, from: "DEL", fromCc: "IN"), data: data, today: today)
        XCTAssertEqual(f.from, "DEL"); XCTAssertTrue(f.to == "GOI" || f.to == "GOX"); XCTAssertEqual(f.depart, dep); XCTAssertEqual(f.ret, dep + 5); XCTAssertEqual(f.adults, 3)
        XCTAssertTrue(CompareLinks.validate(f, today: today).isEmpty)
        let h = ComparePrefill.hotels(trip: trip(["Goa"]), last: nil, data: data, today: today)
        XCTAssertEqual(h.destination, "Goa"); XCTAssertEqual(h.destinationFull, "Goa, India"); XCTAssertEqual(h.checkIn, dep); XCTAssertEqual(h.checkOut, dep + 5)
        XCTAssertTrue(CompareLinks.validate(h, today: today).isEmpty)
        let past = ComparePrefill.flights(trip: trip(["Goa"], s: today - 20, e: today - 10), flights: [], last: nil, data: data, today: today)
        XCTAssertNil(past.depart); XCTAssertNil(past.ret)
        let none = ComparePrefill.flights(trip: nil, flights: [], last: nil, data: data, today: today)
        XCTAssertEqual(none.to, ""); XCTAssertNil(none.depart)
        XCTAssertEqual(ComparePrefill.hotels(trip: trip(["Goa"], s: today - 2, e: today + 3), last: nil, data: data, today: today).checkIn, today)
        XCTAssertEqual(ComparePrefill.hotels(trip: trip(["Nowhereville"]), last: nil, data: data, today: today).destination, "Nowhereville")
    }

    func testPlanFlightItemsWin() {
        let d = dep + 2
        let q = ComparePrefill.flights(trip: trip(["Goa"]), flights: [FlightHint(title: "Flight BOM-DEL", place: nil, date: d), FlightHint(title: "Flight later", place: nil, date: d + 9)], last: nil, data: data, today: today)
        XCTAssertEqual(q.from, "BOM"); XCTAssertEqual(q.to, "DEL"); XCTAssertEqual(q.depart, d); XCTAssertEqual(q.ret, dep + 5)
        let one = ComparePrefill.flights(trip: nil, flights: [FlightHint(title: "Flight to Mumbai", place: "Mumbai airport", date: d)], last: nil, data: data, today: today)
        XCTAssertEqual(one.to, "BOM")
    }

    func testPlaceEntryPoints() {
        let q = ComparePrefill.hotelsInPlace("udaipur", fallbackName: "Udaipur", data: data, last: nil)
        XCTAssertEqual(q.destination, "Udaipur"); XCTAssertEqual(q.adults, 2)
        XCTAssertEqual(ComparePrefill.flightsToPlace("udaipur", data: data, last: nil).to, "UDR")
        XCTAssertEqual(ComparePrefill.hotelsInPlace("goa-coast", fallbackName: "x", data: data, last: nil).destination, "Goa")
        XCTAssertEqual(ComparePrefill.flightsToPlace("no-such", data: data, last: nil).to, "")
    }

    func testHistoryKeepsFiveNewestFirstAndNeverTheSameTwice() {
        let store = CompareHistory(MemoryKeyValue())
        for c in ["AAA", "BBB", "CCC", "DDD", "EEE", "FFF", "GGG"] { var q = flight(); q.to = c; store.add(q) }
        XCTAssertEqual(store.recent().count, 5)
        let q = flight(ret: ret); store.add(q); store.add(flight()); store.add(q)
        XCTAssertEqual(store.recent().first, q); XCTAssertEqual(store.recent().filter { $0 == q }.count, 1)
        store.add(hotel); XCTAssertEqual(store.last(.hotels), hotel); XCTAssertEqual(store.last(.flights), q)
        XCTAssertEqual(q.summary(), "BOM to DEL, 20 Dec - 5 Jan")
        XCTAssertEqual(CompareQuery.listFromJson(CompareQuery.listToJson(store.recent())), store.recent())
        XCTAssertTrue(CompareQuery.listFromJson("garbage").isEmpty)
        store.clear(); XCTAssertTrue(store.recent().isEmpty)
    }
}
