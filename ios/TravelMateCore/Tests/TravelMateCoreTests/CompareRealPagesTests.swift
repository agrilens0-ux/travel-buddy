import XCTest
@testable import TravelMateCore

/// The twin of Android's CompareRealPagesTest, CompareMoreSourcesTest and CompareSharedFixturesTest: the Swift parsers run on the SAME real page text
/// (app/src/test/resources/compare/pages, read from the checkout) and must give the same rows, counts and values as the Android parsers.
final class CompareRealPagesTests: XCTestCase {
    static var root: URL { var u = URL(fileURLWithPath: #filePath); for _ in 0..<5 { u.deleteLastPathComponent() }; return u }
    private func text(_ n: String) -> String { try! String(contentsOf: Self.root.appendingPathComponent("app/src/test/resources/compare/pages/\(n).txt"), encoding: .utf8) }
    private func page(_ n: String) -> [String] { CTxt.lines(text(n)) }
    private let bom = ["BOM", "Mumbai"], del = ["DEL", "Delhi"]

    func testGoogleFlights() {
        let r = FlightParsers.googleFlights(page("google-flights-bom-del"))
        XCTAssertEqual(r.count, 52)
        XCTAssertEqual(r[0].airline, "IndiGo"); XCTAssertEqual(r[0].depart, "6:00 AM"); XCTAssertEqual(r[0].arrive, "8:10 AM"); XCTAssertEqual(r[0].duration, "2 hr 10 min")
        XCTAssertEqual(r[0].stops, "Nonstop"); XCTAssertEqual(r[0].priceNum, 6584); XCTAssertEqual(r[0].price, "₹6,584")
        XCTAssertEqual(r[3].airline, "Air India"); XCTAssertEqual(r[3].depart, "6:30 AM"); XCTAssertEqual(r[3].priceNum, 7214)
        XCTAssertTrue(r.contains { $0.depart == "10:30 PM" && $0.arrive == "12:35 AM+1" && $0.priceNum == 7372 })
        XCTAssertTrue(r.allSatisfy { !($0.airline.contains("Express") && $0.depart == "5:20 PM") })
        XCTAssertEqual(r.map { $0.priceNum }.min(), 6584)
        XCTAssertEqual(Set(r.map { $0.airline }), ["IndiGo", "Air India", "Akasa Air"])
    }

    func testSkiplaggedRealPage() {
        let r = FlightParsers.skiplagged(page("skiplagged-bom-del"))
        XCTAssertEqual(r.count, 14)
        XCTAssertEqual(FlightParsers.hiddenCityLeftOut, 1)
        XCTAssertEqual(r[0].airline, "Air India"); XCTAssertEqual(r[0].depart, "7:30 AM"); XCTAssertEqual(r[0].arrive, "9:50 AM"); XCTAssertEqual(r[0].duration, "2h 20m"); XCTAssertEqual(r[0].stops, "Nonstop"); XCTAssertEqual(r[0].priceNum, 7905)
        XCTAssertTrue(r.contains { $0.airline == "IndiGo" && $0.stops == "1 Stop" && $0.duration == "4h 10m" && $0.priceNum == 8928 && $0.arrive == "1:55 AM" })
        XCTAssertTrue(r.contains { $0.airline == "Starlight Airlines" && $0.priceNum == 8091 })
        XCTAssertTrue(r.allSatisfy { $0.airline != "Air India Express" })
        XCTAssertEqual(r.last?.priceNum, 9393)
    }

    func testSkiplaggedPageOfOnlyHiddenCityTicketsIsNotShown() {
        let t = text("skiplagged-bom-del-small")
        let rows = FlightParsers.skiplagged(CTxt.lines(t))
        XCTAssertEqual(rows.count, 0); XCTAssertEqual(FlightParsers.hiddenCityLeftOut, 6)
        let c = Guards.checkFlights(t, rows, from: bom, to: del)
        XCTAssertTrue(c.verdict != .ok && c.rows.isEmpty)
    }

    func testHappyFares() {
        let r = FlightParsers.happyFares(page("happyfares-bom-del"))
        XCTAssertEqual(r.count, 6)
        XCTAssertEqual(r[0].airline, "Air India"); XCTAssertEqual(r[0].depart, "06:30"); XCTAssertEqual(r[0].arrive, "08:45"); XCTAssertEqual(r[0].duration, "2h 15m"); XCTAssertEqual(r[0].stops, "Non-stop"); XCTAssertEqual(r[0].priceNum, 7227)
        XCTAssertEqual(r.map { $0.priceNum }.min(), 6369)
        XCTAssertTrue(r.allSatisfy { $0.priceNum != 200 && $0.priceNum != 400 && $0.priceNum != 370 })
    }

    func testTripCom() {
        let r = FlightParsers.tripCom(page("tripcom-bom-del"))
        XCTAssertEqual(r.count, 4)
        XCTAssertEqual(r[0].airline, "IndiGo"); XCTAssertEqual(r[0].depart, "06:00"); XCTAssertEqual(r[0].arrive, "08:10"); XCTAssertEqual(r[0].duration, "2h 10m"); XCTAssertEqual(r[0].priceNum, 7469)
        XCTAssertEqual(r[2].airline, "Akasa Air"); XCTAssertEqual(r[2].priceNum, 7635)
        XCTAssertEqual(r[3].airline, "Akasa Air"); XCTAssertEqual(r[3].priceNum, 7720)
    }

    func testTripComAppBannerIsNotAnAirline() {
        let l = ["10:00", "2h 10m", "12:10", "BOM T2", "DEL T1", "₹ 8,888", "₹ 9,100", "Download", "Get the app for better prices", "IndiGo", "Airbus A321neo"]
        let r = FlightParsers.tripCom(l)
        XCTAssertEqual(r.count, 1); XCTAssertEqual(r[0].airline, "IndiGo")
        XCTAssertTrue(FlightParsers.tripCom(l.filter { $0 != "IndiGo" }).isEmpty)
    }

    func testDelGoiLivePagesGiveCleanAirlines() {
        let hf = FlightParsers.happyFares(page("happyfares-del-goi"))
        XCTAssertEqual(hf.count, 3)
        XCTAssertEqual(hf[0].airline, "Air India"); XCTAssertEqual(hf[0].depart, "23:00"); XCTAssertEqual(hf[0].arrive, "06:20"); XCTAssertEqual(hf[0].duration, "7h 20m"); XCTAssertEqual(hf[0].stops, "1 stop"); XCTAssertEqual(hf[0].priceNum, 11387)
        let bad = try! NSRegularExpression(pattern: "operated by|Business|Economy|[a-z][A-Z][a-z]+ ?(Air India|IndiGo)$|₹|^-$")
        let all: [String: [FlightRow]] = ["hf": hf, "bkf": FlightParsers.bookingFlights(page("booking-flights-del-goi")), "gf": FlightParsers.googleFlights(page("google-flights-del-goi")),
                                          "trip": FlightParsers.tripCom(page("tripcom-del-goi")), "sk": FlightParsers.skiplagged(page("skiplagged-del-goi"))]
        for (k, rows) in all {
            XCTAssertFalse(rows.isEmpty, "\(k) gave rows")
            for r in rows {
                let a = r.airline
                XCTAssertTrue(bad.firstMatch(in: a, range: NSRange(location: 0, length: (a as NSString).length)) == nil && a.count < 45, "\(k) airline '\(a)'")
            }
        }
        XCTAssertTrue(all["bkf"]!.contains { $0.airline == "Air India" })
        XCTAssertEqual(FlightParsers.cleanGoogleAirline("Air India ExpressAir India"), "Air India Express")
        XCTAssertEqual(FlightParsers.cleanGoogleAirline("IndiGo"), "IndiGo"); XCTAssertEqual(FlightParsers.cleanOperatedBy("Air India, operated by Air India Express"), "Air India")
    }

    func testBookingFlights() {
        let r = FlightParsers.bookingFlights(page("booking-flights-bom-del"))
        XCTAssertEqual(r.count, 15)
        XCTAssertEqual(r[1].airline, "IndiGo"); XCTAssertEqual(r[1].depart, "6:00 AM"); XCTAssertEqual(r[1].arrive, "8:10 AM"); XCTAssertEqual(r[1].duration, "2h 10m"); XCTAssertEqual(r[1].stops, "Non-stop"); XCTAssertEqual(r[1].priceNum, 6940); XCTAssertEqual(r[1].price, "INR6,940")
        XCTAssertEqual(r[3].airline, "Akasa Air"); XCTAssertEqual(r[3].priceNum, 6911)
        XCTAssertEqual(r.map { $0.priceNum }.min(), 6911)
        XCTAssertEqual(Set(r.map { $0.airline }), ["IndiGo", "Akasa Air"])
    }

    func testOyo() {
        let r = HotelParsers.oyo(page("oyo-goa"))
        XCTAssertEqual(r.count, 20)
        XCTAssertEqual(r[0].name, "Collection O Siolim Formerly Celeb Da Luna"); XCTAssertEqual(r[0].rating, "4.6"); XCTAssertEqual(r[0].ratingScale, 5); XCTAssertEqual(r[0].priceNum, 2288); XCTAssertEqual(r[0].area, "Pernem, Goa")
        XCTAssertEqual(r[1].name, "Townhouse Calangute Formerly Hotel Horizon"); XCTAssertEqual(r[1].priceNum, 2266)
        XCTAssertTrue(r.allSatisfy { $0.site == "OYO (member price)" })
        XCTAssertTrue(r.allSatisfy { $0.priceNum != 1548 && $0.priceNum != 107344 })
    }

    func testFabHotels() {
        let r = HotelParsers.fabHotels(page("fabhotels-goa"))
        XCTAssertEqual(r.count, 4)
        XCTAssertEqual(r[0].name, "FabHotel Prime Rendezvous Beach Resort"); XCTAssertEqual(r[0].area, "Donapaula"); XCTAssertEqual(r[0].rating, "3.9"); XCTAssertEqual(r[0].priceNum, 2820)
        XCTAssertEqual(r.map { $0.priceNum }, [2820, 2970, 3952, 4290])
        XCTAssertTrue(r.allSatisfy { !$0.name.contains("Aurelia") })
    }

    func testTreebo() {
        let r = HotelParsers.treebo(page("treebo-goa"))
        XCTAssertEqual(r.count, 8)
        XCTAssertEqual(r[1].name, "Treebo Green Village Resort with Pool"); XCTAssertEqual(r[1].rating, "4.7"); XCTAssertEqual(r[1].total, 10938); XCTAssertEqual(r[1].nights, 3); XCTAssertEqual(r[1].priceNum, 3646)
        XCTAssertEqual(r[0].priceNum, 4340)
    }

    func testBookingHotels() {
        let r = HotelParsers.bookingHotels(page("booking-goa"))
        XCTAssertEqual(r.count, 15)
        XCTAssertEqual(r[0].name, "Hotel Near Calangute Beach"); XCTAssertEqual(r[0].rating, "3.0"); XCTAssertEqual(r[0].ratingScale, 10); XCTAssertEqual(r[0].priceNum, 756); XCTAssertEqual(r[0].area, "Calangute")
        XCTAssertEqual(r[2].name, "Art Tribe House"); XCTAssertEqual(r[2].rating, "10"); XCTAssertEqual(r[2].priceNum, 758)
        XCTAssertEqual(r[1].rating, "")
        let dubai = HotelParsers.bookingHotels(page("booking-dubai"))
        XCTAssertEqual(dubai.count, 12); XCTAssertEqual(dubai[0].name, "Dubai hostel")
    }

    func testAirbnb() {
        let r = HotelParsers.airbnb(page("airbnb-goa"), nights: 3)
        XCTAssertEqual(r.count, 18)
        XCTAssertEqual(r[0].name, "Flat in Calangute"); XCTAssertEqual(r[0].total, 9600); XCTAssertEqual(r[0].priceNum, 3200); XCTAssertEqual(r[0].rating, "4.92"); XCTAssertEqual(r[0].type, "home")
        XCTAssertTrue(r.allSatisfy { $0.type == "home" })
        let merged = Merge.mergeHotels(["Airbnb": r], order: ["Airbnb"])
        XCTAssertTrue(Merge.filterHotels(merged, Merge.HotelFilter(hotelsOnly: true)).isEmpty)
    }

    // ---- guards ----

    func testGuardsOkOnRealPages() {
        let g = text("google-flights-bom-del")
        XCTAssertEqual(Guards.checkFlights(g, FlightParsers.googleFlights(CTxt.lines(g)), from: bom, to: del).verdict, .ok)
        let o = text("oyo-goa")
        XCTAssertEqual(Guards.checkHotels(o, HotelParsers.oyo(CTxt.lines(o)), destinationTerms: ["Goa"]).verdict, .ok)
    }

    func testGuardWrongPlace() {
        let o = text("oyo-goa")
        let c = Guards.checkHotels(o, HotelParsers.oyo(CTxt.lines(o)), destinationTerms: ["Jaipur"])
        XCTAssertEqual(c.verdict, .wrongPlace); XCTAssertTrue(c.rows.isEmpty)
        let g = text("google-flights-bom-del")
        XCTAssertEqual(Guards.checkFlights(g, FlightParsers.googleFlights(CTxt.lines(g)), from: ["BLR", "Bengaluru"], to: del).verdict, .wrongPlace)
    }

    func testGuardBlockedNoResultsForeignCurrencyBlank() {
        let kayak = "Skip to main content\nSecurity Check: Please confirm that you are a real KAYAK user. Continue\nTop Intl Flights Compare and book"
        XCTAssertEqual(Guards.checkFlights(kayak, [], from: bom, to: del).verdict, .blocked)
        let emt = "Oops! No flights found\nThere were no flights found for this date & route combination\nModify Search and try again to see results"
        XCTAssertEqual(Guards.checkFlights(emt, [], from: bom, to: del).verdict, .noResults)
        let usd = "Flights\nBOM Mumbai\nDEL Delhi\n$85\n$92\n$110\nCurrency USD"
        XCTAssertEqual(Guards.checkFlights(usd, [], from: bom, to: del).verdict, .wrongCurrency)
        XCTAssertEqual(Guards.checkFlights("200-OK", [], from: bom, to: del).verdict, .blank)
        XCTAssertEqual(Guards.checkHotels("Hotels in Goa and many words of text that has no prices at all, only an offer page", [], destinationTerms: ["Goa"]).verdict, .formatChanged)
        XCTAssertTrue(Guards.looksBlocked("Are you a person or a robot?", rowCount: 0)); XCTAssertFalse(Guards.looksBlocked("some real list with a robot in the footer", rowCount: 12))
    }

    func testGuardPricePlausibilityAndMinimumRows() {
        let g = text("google-flights-bom-del")
        let rows = FlightParsers.googleFlights(CTxt.lines(g))
        XCTAssertEqual(Guards.checkFlights(g, Array(rows.prefix(1)), from: bom, to: del).verdict, .tooFew)
        var cheap = Array(rows.prefix(5)); for i in cheap.indices { cheap[i].priceNum = 40 }
        XCTAssertEqual(Guards.checkFlights(g, cheap, from: bom, to: del).verdict, .formatChanged)
        var odd = rows[5]; odd.priceNum = 3_000_000
        let ok = Guards.checkFlights(g, Array(rows.prefix(5)) + [odd], from: bom, to: del)
        XCTAssertEqual(ok.verdict, .ok); XCTAssertEqual(ok.rows.count, 5)
    }

    func testClassifier() {
        XCTAssertEqual(Guards.classify("anything at all, long enough to be a page of text for sure", rowCount: 5), .results)
        XCTAssertEqual(Guards.classify("Skip to main content Security Check: Please confirm that you are a real KAYAK user. Continue", rowCount: 0), .blocked)
        XCTAssertEqual(Guards.classify("Are you a person or a robot? Please don't take this personally", rowCount: 0), .blocked)
        XCTAssertEqual(Guards.classify("Oops! No flights found There were no flights found for this date and route. Modify search", rowCount: 0), .noResults)
        XCTAssertEqual(Guards.classify("200-OK", rowCount: 0), .blank); XCTAssertEqual(Guards.classify("", rowCount: 0, http: 403), .blocked)
        XCTAssertEqual(Guards.classify("Something went wrong while we were loading your page. Please try again later.", rowCount: 0), .error)
        XCTAssertEqual(Guards.classify("A page of promotional text about hotels and nothing else, no prices and no list in it", rowCount: 0), .other)
    }

    // ---- merge on real text ----

    func testRealFlightsMergeAcrossSites() {
        let src: [String: [FlightRow]] = [
            "Google Flights": Merge.cheapestPerAirline(FlightParsers.googleFlights(page("google-flights-bom-del"))),
            "Skiplagged": FlightParsers.skiplagged(page("skiplagged-bom-del")),
            "Booking.com Flights": FlightParsers.bookingFlights(page("booking-flights-bom-del")),
            "HappyFares": FlightParsers.happyFares(page("happyfares-bom-del")),
            "Trip.com": FlightParsers.tripCom(page("tripcom-bom-del")),
        ]
        let m = Merge.mergeFlights(src, order: ["Google Flights", "Skiplagged", "Booking.com Flights", "HappyFares", "Trip.com"])
        XCTAssertEqual(m.map { $0.airline }, ["Akasa Air", "IndiGo", "Air India", "Starlight Airlines"])
        let akasa = m[0]
        XCTAssertEqual(akasa.priceNum, 6369); XCTAssertEqual(akasa.bookWith, "HappyFares"); XCTAssertEqual(akasa.depart, "18:35")
        XCTAssertEqual(akasa.sites.map { $0.site }, ["HappyFares", "Booking.com Flights", "Google Flights", "Trip.com"])
        XCTAssertEqual(akasa.airlineSite?.name, Merge.airlineSites["akasa"]!.name)
        let indigo = m[1]; XCTAssertEqual(indigo.priceNum, 6584); XCTAssertEqual(indigo.bookWith, "Google Flights"); XCTAssertEqual(indigo.depart, "6:00 AM")
        XCTAssertEqual(Merge.sortFlights(m, .cheapest).first?.airline, "Akasa Air")
        XCTAssertTrue(Merge.filterFlights(m, Merge.FlightFilter(nonStop: true)).count >= 3)
        XCTAssertTrue(Merge.filterFlights(m, Merge.FlightFilter(band: .evening)).allSatisfy { (CTxt.hour24($0.depart) ?? 0) >= 18 })
        XCTAssertEqual(Merge.filterFlights(m, Merge.FlightFilter(airline: "indigo")).map { $0.airline }, ["IndiGo"])
    }

    func testRealHotelsMergeAcrossSites() {
        let order = ["OYO", "FabHotels", "Treebo", "Booking.com", "Airbnb"]
        let src: [String: [HotelRow]] = ["OYO": HotelParsers.oyo(page("oyo-goa")), "FabHotels": HotelParsers.fabHotels(page("fabhotels-goa")), "Treebo": HotelParsers.treebo(page("treebo-goa")),
                                         "Booking.com": HotelParsers.bookingHotels(page("booking-goa")), "Airbnb": HotelParsers.airbnb(page("airbnb-goa"), nights: 3)]
        let m = Merge.mergeHotels(src, order: order)
        XCTAssertTrue(m.count >= 50)
        XCTAssertEqual(m.map { $0.priceNum }, m.map { $0.priceNum }.sorted())
        XCTAssertTrue(Merge.filterHotels(m, Merge.HotelFilter(hotelsOnly: true)).allSatisfy { $0.type != "home" })
        XCTAssertTrue((Double(Merge.sortHotels(m, .topRated).first!.rating) ?? 0) >= 9.5)
        XCTAssertEqual(m.first { $0.name.hasPrefix("FabHotel Prime Rendezvous") }?.rating, "7.8")
    }

    // ---- eDreams, Cleartrip, Google Hotels ----

    func testEDreamsBomDel() {
        let r = FlightParsers.eDreams(page("edreams-bom-del"))
        XCTAssertEqual(r.count, 28)
        XCTAssertEqual(r[0].airline, "Akasa Air"); XCTAssertEqual(r[0].depart, "18:35"); XCTAssertEqual(r[0].arrive, "21:00"); XCTAssertEqual(r[0].duration, "2h 25m"); XCTAssertEqual(r[0].stops, "Non-stop"); XCTAssertEqual(r[0].priceNum, 9484); XCTAssertEqual(r[0].site, "eDreams")
        XCTAssertTrue(r.allSatisfy { (1000...100000).contains($0.priceNum) && !$0.airline.isEmpty })
        XCTAssertTrue(r.allSatisfy { !($0.depart == "10:15" && $0.priceNum == 9500) })
        XCTAssertEqual(Guards.checkFlights(text("edreams-bom-del"), r, from: bom, to: del).verdict, .ok)
    }

    func testEDreamsDelGoi() {
        let t = text("edreams-del-goi")
        let r = FlightParsers.eDreams(CTxt.lines(t))
        XCTAssertEqual(r.count, 14)
        XCTAssertTrue(r.allSatisfy { $0.priceNum > 1000 })
        XCTAssertEqual(Guards.checkFlights(t, r, from: ["DEL", "Delhi"], to: ["GOI", "GOX", "Goa"]).verdict, .ok)
    }

    func testCleartripSpikeLayoutWithCities() {
        let r = FlightParsers.cleartrip(page("cleartrip-bom-del-spike"))
        XCTAssertTrue(r.count >= 5)
        XCTAssertEqual(r[0].airline, "SpiceJet"); XCTAssertEqual(r[0].depart, "22:30"); XCTAssertEqual(r[0].arrive, "00:50"); XCTAssertEqual(r[0].duration, "2h 20m"); XCTAssertEqual(r[0].stops, "Non-stop"); XCTAssertEqual(r[0].priceNum, 6911)
        XCTAssertEqual(r.filter { $0.airline == "SpiceJet" && $0.depart == "22:30" }.count, 1)
        XCTAssertTrue(r.allSatisfy { !($0.airline == "Air India Express" && $0.arrive == "07:35") } && r.allSatisfy { !($0.airline == "Air India Express" && $0.depart == "20:35") })
        XCTAssertTrue(r.contains { $0.airline == "Air India Express" && $0.depart == "05:30" && $0.arrive == "07:55" && $0.priceNum == 7404 })
        XCTAssertTrue(r.contains { $0.airline == "Akasa Air" && $0.priceNum == 6911 && $0.arrive == "21:00" })
        XCTAssertTrue(r.contains { $0.airline == "IndiGo" && $0.depart == "06:00" && $0.priceNum == 7162 })
    }

    func testCleartripSparseLivePagesAreTooFewNotPrices() {
        for (n, from, to) in [("cleartrip-bom-del-sparse", ["BOM", "Mumbai"], ["DEL", "Delhi"]), ("cleartrip-del-goi-sparse", ["DEL", "Delhi"], ["GOI", "GOX", "Goa"])] {
            let t = text(n)
            let r = FlightParsers.cleartrip(CTxt.lines(t))
            XCTAssertTrue(r.count <= 1, n)
            let c = Guards.checkFlights(t, r, from: from, to: to)
            XCTAssertTrue(c.verdict != .ok && c.rows.isEmpty, n)
        }
    }

    func testCleartripLayoutWithoutCityLines() {
        let lines = ["Partial Refundable", "Air India Express", "IX-1464", "05:30", "2h 5m", "Non-stop", "07:35", "₹7,213", "Book",
                     "Flight Details", "Partial Refundable", "SpiceJet", "SG-613", "22:30", "2h 20m", "Non-stop", "00:50", "₹7,300", "Book", "IndiGo", "6E-762", "06:00", "2h 10m", "1 Stop", "08:10", "₹7,162", "Book"]
        let r = FlightParsers.cleartrip(lines)
        XCTAssertEqual(r.map { $0.airline }, ["Air India Express", "SpiceJet", "IndiGo"])
        XCTAssertEqual(r[2].stops, "1 stop")
        XCTAssertEqual(FlightParsers.cleartrip(["Flight departs from nearby airport: Navi Mumbai", "Partial Refundable", "Air India Express", "IX-1464", "05:30", "2h 5m", "Non-stop", "07:35", "₹7,213", "Book"]).count, 0)
    }

    func testGoogleHotelsGoaAndMumbai() {
        let goa = HotelParsers.googleHotels(page("googlehotels-goa"))
        XCTAssertEqual(goa.count, 18)
        let f = goa.first { $0.name == "Falcon Resorts Goa by Dia Hotels" }!
        XCTAssertEqual(f.priceNum, 2560); XCTAssertEqual(f.rating, "4.1"); XCTAssertEqual(f.ratingScale, 5); XCTAssertEqual(f.stars, 3); XCTAssertEqual(f.site, "Google Hotels")
        XCTAssertEqual(goa.first { $0.name == "Sea Breeze Village Calangute" }?.priceNum, 2175)
        XCTAssertTrue(goa.allSatisfy { $0.name != "Fairfield by Marriott Goa Calangute" && $0.name != "GREAT DEAL" })
        XCTAssertEqual(Guards.checkHotels(text("googlehotels-goa"), goa, destinationTerms: ["Goa"]).verdict, .ok)
        let mum = HotelParsers.googleHotels(page("googlehotels-mumbai"))
        XCTAssertTrue(mum.count >= 10)
        XCTAssertTrue(mum.allSatisfy { (300...200000).contains($0.priceNum) && !$0.name.isEmpty })
        XCTAssertEqual(Guards.checkHotels(text("googlehotels-mumbai"), mum, destinationTerms: ["Mumbai"]).verdict, .ok)
    }

    func testGoogleHotelsInDollarsIsNeverShownAsPrices() {
        let usd = ["Skip to main content", "Goa hotels", "Falcon Resorts Goa", "$78", "4.1", "(896)", "3-star hotel", "View prices", "Grand Vatika Resort", "$95", "4.5", "(1.6K)", "View prices",
                   "Goa · 7,743 results", "Currency\u{200B}USD", "Goa"]
        XCTAssertEqual(HotelParsers.googleHotels(usd).count, 0)
        let c = Guards.checkHotels(usd.joined(separator: "\n") + "\nGoa Goa Goa Goa Goa", [], destinationTerms: ["Goa"])
        XCTAssertEqual(c.verdict, .wrongCurrency); XCTAssertTrue(c.rows.isEmpty)
        XCTAssertTrue(Guards.checkHotels("No results found for these dates in Goa. Try other dates, Goa.", [], destinationTerms: ["Goa"]).verdict != .ok)
    }

    func testMergeWithTheNewRows() {
        let order = ["Google Flights", "Skiplagged", "Booking.com Flights", "HappyFares", "Trip.com", "Cleartrip", "eDreams"]
        let src: [String: [FlightRow]] = [
            "Google Flights": Merge.cheapestPerAirline(FlightParsers.googleFlights(page("google-flights-bom-del"))), "HappyFares": FlightParsers.happyFares(page("happyfares-bom-del")),
            "Cleartrip": FlightParsers.cleartrip(page("cleartrip-bom-del-spike")), "eDreams": FlightParsers.eDreams(page("edreams-bom-del")),
        ]
        let m = Merge.mergeFlights(src, order: order)
        XCTAssertEqual(m.map { $0.priceNum }, m.map { $0.priceNum }.sorted())
        let sites = Set(m.flatMap { $0.sites.map { $0.site } })
        XCTAssertTrue(sites.contains("Cleartrip") && sites.contains("eDreams"))
        let akasa = m.first { $0.airline == "Akasa Air" }!
        XCTAssertEqual(Set(akasa.sites.map { $0.site }), ["HappyFares", "Google Flights", "Cleartrip", "eDreams"])
        XCTAssertEqual(akasa.sites.map { $0.priceNum }, akasa.sites.map { $0.priceNum }.sorted())
        XCTAssertEqual(akasa.priceNum, akasa.sites[0].priceNum)
        XCTAssertEqual(akasa.sites.filter { $0.site == "eDreams" }.count, 1)
        let g = HotelParsers.googleHotels(page("googlehotels-goa"))
        let oyo = [HotelRow(site: "OYO", name: "Sea Breeze Village Calangute", rating: "4.0", ratingScale: 5, price: "₹2,500", priceNum: 2500)]
        let fab = [HotelRow(site: "FabHotels", name: "Sea Breeze Village Calangute", rating: "", ratingScale: 5, price: "₹2,600", priceNum: 2600)]
        let hm = Merge.mergeHotels(["OYO": oyo, "FabHotels": fab, "Google Hotels": g], order: ["OYO", "FabHotels", "Google Hotels"])
        let sb = hm.first { $0.name == "Sea Breeze Village Calangute" }!
        XCTAssertEqual(sb.sites.map { $0.site }, ["Google Hotels", "OYO", "FabHotels"])
        XCTAssertEqual(sb.priceNum, 2175)
        XCTAssertEqual(hm.map { $0.priceNum }, hm.map { $0.priceNum }.sorted())
    }

    func testKayakAndMomondoUnlockedPages() {
        let k = UnlockParsers.flights("kayak", page("kayak-bom-del"))
        XCTAssertTrue(k.count >= 3, "kayak rows \(k.count)")
        XCTAssertTrue(k.allSatisfy { $0.site == "Kayak" && $0.priceNum > 500 && !$0.airline.isEmpty })
        let m = UnlockParsers.flights("momondo", page("momondo-bom-del"))
        XCTAssertTrue(m.count >= 3, "momondo rows \(m.count)")
        XCTAssertTrue(m.allSatisfy { $0.site == "Momondo" })
    }

    // ---- the COMPARE reference project's shared fixtures ----

    private func res(_ n: String) -> [[String: Any]] {
        let d = try! Data(contentsOf: Self.root.appendingPathComponent("app/src/test/resources/compare/\(n)"))
        return try! JSONSerialization.jsonObject(with: d) as! [[String: Any]]
    }

    private func subset(_ actual: Any?, _ expected: Any, _ path: String) {
        if let e = expected as? [Any] {
            guard let a = actual as? [Any] else { return XCTFail("\(path): not a list") }
            XCTAssertEqual(a.count, e.count, "\(path): length")
            for i in 0..<min(a.count, e.count) { subset(a[i], e[i], "\(path)[\(i)]") }
        } else if let e = expected as? [String: Any] {
            guard let a = actual as? [String: Any] else { return XCTFail("\(path): not an object") }
            for (k, v) in e { if a[k] == nil { XCTFail("\(path).\(k) missing") } else { subset(a[k], v, "\(path).\(k)") } }
        } else if let e = expected as? NSNumber, !(expected is Bool) {
            XCTAssertEqual((actual as? NSNumber)?.doubleValue, e.doubleValue, path)
        } else if let e = expected as? String {
            XCTAssertEqual(actual as? String, e, path)
        } else if let e = expected as? Bool {
            XCTAssertEqual(actual as? Bool, e, path)
        }
    }

    private func flightJson(_ r: FlightRow) -> [String: Any] { ["site": r.site, "airline": r.airline, "depart": r.depart, "arrive": r.arrive, "duration": r.duration, "stops": r.stops, "price": r.price, "priceNum": r.priceNum] }
    private func hotelJson(_ r: HotelRow) -> [String: Any] { ["site": r.site, "name": r.name, "rating": r.rating, "ratingScale": r.ratingScale, "price": r.price, "priceNum": r.priceNum, "total": r.total, "nights": r.nights, "type": r.type] }

    func testSharedParserFixtures() {
        var ran = 0
        for c in res("parsers.json") {
            let id = c["id"] as! String
            let l = c["lines"] as! [String]
            let actual: [Any]
            switch c["parser"] as! String {
            case "skiplagged": actual = FlightParsers.skiplagged(l).map { flightJson($0) }
            case "booking": actual = HotelParsers.bookingHotels(l).map { hotelJson($0) }
            case "oyo": actual = HotelParsers.oyo(l).map { hotelJson($0) }
            case "fabhotels": actual = HotelParsers.fabHotels(l).map { hotelJson($0) }
            case "treebo": actual = HotelParsers.treebo(l).map { hotelJson($0) }
            case "airbnb": actual = HotelParsers.airbnb(l).map { hotelJson($0) }
            case "calendar": actual = FlightParsers.tripCalendar(l, dep: (c["args"] as! [String: Any])["dep"] as! String).map { ["date": $0.date, "label": $0.label, "price": $0.price, "priceNum": $0.priceNum] as [String: Any] }
            case "cards":
                if ((c["args"] as! [String: Any])["kind"] as? String) == "trip" {
                    actual = FlightParsers.tripCardsReference(l).map { ["airline": $0.airline, "depart": $0.depart, "arrive": $0.arrive, "duration": $0.duration, "stops": $0.stops, "priceNum": $0.priceNum, "prices": $0.prices] as [String: Any] }
                } else { continue }
            default: continue
            }
            subset(actual, c["expect"] as Any, id)
            ran += 1
        }
        XCTAssertEqual(ran, 10, "number of shared parser fixtures that apply")
    }

    private func entries(_ o: [String: Any]) -> [SiteEntry] {
        ((o["sites"] as? [[String: Any]]) ?? []).map { SiteEntry($0["site"] as! String, ($0["price"] as? String) ?? "", ($0["priceNum"] as? NSNumber)?.intValue ?? 0) }
    }

    private func str(_ o: [String: Any], _ k: String) -> String { (o[k] as? String) ?? "" }
    private func int(_ o: [String: Any], _ k: String) -> Int { (o[k] as? NSNumber)?.intValue ?? 0 }
    private func flightRow(_ o: [String: Any]) -> FlightRow {
        FlightRow(site: str(o, "site"), airline: str(o, "airline"), depart: str(o, "depart"), arrive: str(o, "arrive"), duration: str(o, "duration"), stops: str(o, "stops"),
                  price: str(o, "price"), priceNum: int(o, "priceNum"), bookWith: str(o, "bookWith"), sites: entries(o))
    }
    private func hotelRow(_ o: [String: Any]) -> HotelRow {
        let type: String = (o["type"] as? String) ?? "hotel"
        return HotelRow(site: str(o, "site"), name: str(o, "name"), rating: str(o, "rating"), ratingScale: int(o, "ratingScale"), price: str(o, "price"), priceNum: int(o, "priceNum"),
                        type: type, stars: int(o, "stars"), sites: entries(o))
    }
    private func siteJson(_ l: [SiteEntry]) -> [[String: Any]] { l.map { e -> [String: Any] in ["site": e.site, "priceNum": e.priceNum] } }

    func testSharedMergeFixtures() {
        let merges = res("merge.json")
        XCTAssertEqual(merges.count, 7)
        for c in merges {
            let order = c["order"] as! [String]
            let results = c["results"] as! [String: [[String: Any]]]
            let id = c["id"] as! String
            var actual: [Any] = []
            if (c["kind"] as! String) == "flights" {
                var map: [String: [FlightRow]] = [:]
                for (k, v) in results { map[k] = v.map { flightRow($0) } }
                for r in Merge.mergeFlights(map, order: order) {
                    var o: [String: Any] = ["airline": r.airline, "bookWith": r.bookWith, "priceNum": r.priceNum, "depart": r.depart, "stops": r.stops, "selfTransfer": r.selfTransfer]
                    o["sites"] = siteJson(r.sites)
                    o["airlineSite"] = ["name": r.airlineSite?.name ?? ""]
                    actual.append(o)
                }
            } else {
                var map: [String: [HotelRow]] = [:]
                for (k, v) in results { map[k] = v.map { hotelRow($0) } }
                for r in Merge.mergeHotels(map, order: order) {
                    var o: [String: Any] = ["name": r.name, "rating": r.rating, "stars": r.stars, "priceNum": r.priceNum, "bookWith": r.bookWith]
                    o["sites"] = siteJson(r.sites)
                    actual.append(o)
                }
            }
            subset(actual, c["expect"] as Any, id)
        }
    }
}
