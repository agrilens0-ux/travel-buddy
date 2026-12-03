import XCTest
@testable import TravelMateCore

/// The twin of Android's CompareLiveRulesTest (politeness, consent and source store, saved results, progress) plus the source applicability and
/// address tests of CompareRealPagesTest, and the unlock store rules.
final class CompareLiveRulesTests: XCTestCase {
    private var clock: Int64 = 1_000_000_000
    private let kv = MemoryKeyValue()
    private func polite(_ store: MemoryKeyValue? = nil) -> Politeness { Politeness(store ?? kv) { [unowned self] in self.clock } }

    func testThreeRequestsPerHourPerSite() {
        let p = polite()
        for _ in 0..<3 { XCTAssertEqual(p.gate("Google Flights"), .open); p.noteRequest("Google Flights"); clock += 60_000 }
        XCTAssertEqual(p.gate("Google Flights"), .rateLimited(retryAtMs: 1_000_000_000 + Politeness.hourMs))
        XCTAssertEqual(p.minutesUntilOpen("Google Flights"), 57)
        XCTAssertEqual(p.gate("Skiplagged"), .open)
        clock += 58 * 60_000
        XCTAssertEqual(p.gate("Google Flights"), .open)
        XCTAssertEqual(p.requestsInLastHour("Google Flights"), 1)
    }

    func testBlockedSiteIsLeftAloneFor30MinutesAndRemembered() {
        let p = polite()
        p.noteRequest("Skiplagged"); p.noteBlocked("Skiplagged")
        if case .blocked = p.gate("Skiplagged") {} else { XCTFail("blocked") }
        XCTAssertEqual(p.minutesUntilOpen("Skiplagged"), 30)
        let again = polite()
        if case .blocked = again.gate("Skiplagged") {} else { XCTFail("blocked after restart") }
        clock += 29 * 60_000
        if case .blocked = again.gate("Skiplagged") {} else { XCTFail("still blocked") }
        XCTAssertEqual(again.minutesUntilOpen("Skiplagged"), 1)
        clock += 61_000
        XCTAssertEqual(again.gate("Skiplagged"), .open)
        again.noteBlocked("Skiplagged"); again.liftBlock("Skiplagged")
        XCTAssertEqual(again.gate("Skiplagged"), .open)
    }

    func testRequestsPersistAcrossRestarts() {
        for _ in 0..<3 { polite().noteRequest("OYO") }
        if case .rateLimited = polite().gate("OYO") {} else { XCTFail("rate limited") }
        polite().clear(["OYO"])
        XCTAssertEqual(polite().gate("OYO"), .open)
    }

    func testStartsAreAtLeastOneAndAHalfSecondApart() {
        let g = StartGate()
        XCTAssertEqual(g.reserve(10_000), 0); XCTAssertEqual(g.reserve(10_000), 1_500); XCTAssertEqual(g.reserve(10_100), 2_900); XCTAssertEqual(g.reserve(20_000), 0)
    }

    func testConsentSourcesAndNotifyStore() {
        let s = LiveSettings(MemoryKeyValue())
        XCTAssertFalse(s.consented()); XCTAssertFalse(s.mobileDataAllowed()); XCTAssertFalse(s.notifyWhenDone())
        s.setConsented(true); XCTAssertTrue(s.consented())
        XCTAssertTrue(s.enabled(LiveSources.GOOGLE)); XCTAssertFalse(s.enabled(LiveSources.AIRBNB))
        s.setEnabled(LiveSources.GOOGLE, false); s.setEnabled(LiveSources.AIRBNB, true)
        XCTAssertFalse(s.enabled(LiveSources.GOOGLE)); XCTAssertTrue(s.enabled(LiveSources.AIRBNB)); XCTAssertTrue(s.enabled(LiveSources.OYO))
        s.setEnabled(LiveSources.GOOGLE, true); s.setEnabled(LiveSources.AIRBNB, false)
        XCTAssertTrue(s.enabled(LiveSources.GOOGLE)); XCTAssertFalse(s.enabled(LiveSources.AIRBNB))
        s.setMobileDataAllowed(true); s.setNotifyWhenDone(true)
        XCTAssertTrue(s.mobileDataAllowed() && s.notifyWhenDone())
    }

    private let q = CompareQuery(.flights, from: "BOM", to: "DEL", fromCc: "IN", toCc: "IN", depart: CDate.make(2026, 12, 20))

    func testSavedResultsRoundTripAndStaleness() {
        let g = FlightRow(site: "Google Flights", airline: "IndiGo", depart: "6:00 AM", arrive: "8:10 AM", duration: "2 hr 10 min", stops: "Nonstop", price: "₹6,584", priceNum: 6584)
        var s = LiveState()
        s.phase = .done; s.query = q; s.key = "k1"
        s.sites = [SiteState(id: "gf", name: "Google Flights", linkName: "Google Flights", status: .ok, rows: 1), SiteState(id: "sk", name: "Skiplagged", linkName: "Skiplagged", status: .running)]
        s.startedAtMs = 1000; s.readAtMs = 5000; s.finishedAtMs = 6000; s.megabytes = 2.5; s.rawFlights = ["Google Flights": [g]]
        s = s.remerged()
        let back = LiveCache.fromJson(LiveCache.toJson(s))!
        XCTAssertEqual(back.query, q); XCTAssertEqual(back.key, "k1"); XCTAssertEqual(back.flights.count, 1); XCTAssertEqual(back.flights[0].priceNum, 6584); XCTAssertTrue(back.fromCache)
        XCTAssertEqual(back.sites.first { $0.id == "sk" }?.status, .stopped)
        XCTAssertNil(LiveCache.fromJson("not json"))
        XCTAssertTrue(LiveCache.fresh(back, key: "k1", now: 5000 + 29 * 60_000)); XCTAssertFalse(LiveCache.fresh(back, key: "k1", now: 5000 + 31 * 60_000)); XCTAssertFalse(LiveCache.fresh(back, key: "other", now: 6000))
    }

    func testIncompleteWarningAndProgressCap() {
        func site(_ id: String, _ st: SiteStatus) -> SiteState { SiteState(id: id, name: id, linkName: id, status: st) }
        var three = LiveState(); three.phase = .done; three.query = q; three.key = "k"
        three.sites = [site("a", .ok), site("b", .ok), site("c", .ok), site("d", .blocked), site("e", .skipped)]
        XCTAssertTrue(three.incomplete)
        var four = three; four.sites.append(site("f", .ok)); XCTAssertFalse(four.incomplete)
        XCTAssertEqual(three.total, 4)
        var hotels = three; hotels.query = CompareQuery(.hotels); XCTAssertFalse(hotels.incomplete)
        var running = LiveState(); running.phase = .running; running.query = q; running.key = "k"; running.sites = [site("a", .ok), site("b", .ok), site("c", .ok), site("d", .ok)]
        XCTAssertEqual(running.percent, 97)
        var done = running; done.phase = .done; XCTAssertEqual(done.percent, 100)
        var half = running; half.sites = [site("a", .ok), site("b", .running)]; XCTAssertEqual(half.percent, 50)
    }

    // ---- which sources run for which query, addresses, default-on set ----

    func testApplicability() {
        let dom = CompareQuery(.flights, from: "BOM", to: "DEL", fromCc: "IN", toCc: "IN", depart: CDate.make(2026, 12, 20))
        var intl = dom; intl.to = "DXB"; intl.toCc = "AE"
        XCTAssertNil(LiveSources.skip(LiveSources.HAPPY, dom)); XCTAssertEqual(LiveSources.skip(LiveSources.HAPPY, intl)?.reason, "domestic India flights only")
        XCTAssertNil(LiveSources.skip(LiveSources.GOOGLE, intl))
        let goa = CompareQuery(.hotels, adults: 2, destination: "Goa", destinationFull: "Goa, India", checkIn: CDate.make(2026, 12, 20), checkOut: CDate.make(2026, 12, 23))
        var dubai = goa; dubai.destination = "Dubai"; dubai.destinationFull = "Dubai, United Arab Emirates"
        var typed = goa; typed.destination = "Rishikesh"; typed.destinationFull = "Rishikesh"
        for s in [LiveSources.OYO, LiveSources.FAB, LiveSources.TREEBO] {
            XCTAssertNil(LiveSources.skip(s, goa)); XCTAssertEqual(LiveSources.skip(s, dubai)?.reason, "India only"); XCTAssertTrue(LiveSources.skip(s, typed)!.reason.hasPrefix("India only"))
        }
        XCTAssertNil(LiveSources.skip(LiveSources.BOOKING, dubai)); XCTAssertNil(LiveSources.skip(LiveSources.AIRBNB, dubai))
        // default-on mirrors Android: everything except Airbnb, eDreams, Cleartrip, Google Hotels and Momondo
        XCTAssertFalse(LiveSources.AIRBNB.defaultOn)
        XCTAssertTrue(LiveSources.all.filter { !["abb", "ed", "ct", "gh", "momondo"].contains($0.id) }.allSatisfy { $0.defaultOn })
        XCTAssertTrue([LiveSources.EDREAMS, LiveSources.CLEARTRIP, LiveSources.GOOGLE_HOTELS, LiveSources.MOMONDO].allSatisfy { !$0.defaultOn })
        XCTAssertTrue(LiveSources.KAYAK.defaultOn)
    }

    func testUrlsAndCacheKeys() {
        let q = CompareQuery(.flights, from: "BOM", to: "DEL", fromCc: "IN", toCc: "IN", depart: CDate.make(2026, 12, 24), adults: 3)
        XCTAssertEqual(LiveSources.url(LiveSources.GOOGLE, q), "https://www.google.com/travel/flights?hl=en&curr=INR&q=One%20way%20flights%20from%20BOM%20to%20DEL%20on%202026-12-24")
        XCTAssertEqual(LiveSources.url(LiveSources.SKIPLAGGED, q), "https://skiplagged.com/flights/BOM/DEL/2026-12-24")
        XCTAssertTrue(LiveSources.url(LiveSources.HAPPY, q).hasPrefix("https://www.happyfares.in/flights/origin=BOM&destination=DEL&onward=24-12-2026&return=&type=DOMESTIC"))
        XCTAssertTrue(LiveSources.url(LiveSources.BOOKING_FLIGHTS, q).contains("BOM.AIRPORT-DEL.AIRPORT") && LiveSources.url(LiveSources.BOOKING_FLIGHTS, q).contains("currency=INR"))
        XCTAssertEqual(LiveSources.url(LiveSources.EDREAMS, q), "https://www.edreams.in/travel/#results/type=O;dep=2026-12-24;from=BOM;to=DEL;internal=false;adults=1;children=0;infants=0;cabin=ECONOMY")
        XCTAssertEqual(LiveSources.url(LiveSources.CLEARTRIP, q), "https://www.cleartrip.com/flights/results?adults=1&childs=0&infants=0&class=Economy&depart_date=24/12/2026&from=BOM&to=DEL&intl=n")
        var ae = q; ae.to = "DXB"; ae.toCc = "AE"
        XCTAssertTrue(LiveSources.url(LiveSources.CLEARTRIP, ae).hasSuffix("intl=y"))
        XCTAssertEqual(LiveSources.url(LiveSources.KAYAK, q), "https://www.kayak.co.in/flights/BOM-DEL/2026-12-24?sort=price_a")
        let h = CompareQuery(.hotels, adults: 2, destination: "Goa", destinationFull: "Goa, India", checkIn: CDate.make(2026, 12, 17), checkOut: CDate.make(2026, 12, 20))
        XCTAssertEqual(LiveSources.url(LiveSources.OYO, h), "https://www.oyorooms.com/hotels-in-goa/?checkin=17/12/2026&checkout=20/12/2026&guests=2&roomConfig[]=2")
        XCTAssertEqual(LiveSources.url(LiveSources.FAB, h), "https://www.fabhotels.com/hotels-in-goa?checkIn=2026-12-17&checkOut=2026-12-20&adults=2")
        XCTAssertEqual(LiveSources.url(LiveSources.TREEBO, h), "https://www.treebo.com/hotels-in-goa/?checkin=2026-12-17&checkout=2026-12-20&roomconfig=2-0")
        XCTAssertEqual(LiveSources.url(LiveSources.BOOKING, h), "https://www.booking.com/searchresults.html?ss=Goa%2C%20India&checkin=2026-12-17&checkout=2026-12-20&group_adults=2&no_rooms=1&selected_currency=INR&order=price")
        XCTAssertEqual(LiveSources.url(LiveSources.GOOGLE_HOTELS, h), "https://www.google.com/travel/search?hl=en&curr=INR&q=hotels%20in%20Goa%2C%20India%20from%2017%20December%202026%20to%2020%20December%202026%20for%202%20adults")
        let ids = ["gf", "sk"]
        var one = q; one.adults = 1
        XCTAssertEqual(LiveSources.cacheKey(q, ids), LiveSources.cacheKey(one, Array(ids.reversed())))
        var other = q; other.depart = CDate.make(2026, 12, 25)
        XCTAssertNotEqual(LiveSources.cacheKey(q, ids), LiveSources.cacheKey(other, ids)); XCTAssertNotEqual(LiveSources.cacheKey(q, ids), LiveSources.cacheKey(q, ["gf"]))
        var h3 = h; h3.adults = 3
        XCTAssertNotEqual(LiveSources.cacheKey(h, ["oyo"]), LiveSources.cacheKey(h3, ["oyo"]))
    }

    func testSourceListIsConsistent() {
        let ids = LiveSources.all.map { $0.id }
        XCTAssertEqual(ids.count, Set(ids).count)
        XCTAssertEqual(Set(LiveSources.all.filter { $0.late }.map { $0.id }), ["ed", "ct", "gh"])
        XCTAssertEqual(LiveSources.EDREAMS.mb, 14.5)
        let fl = LiveSources.of(.flights)
        XCTAssertTrue(fl.firstIndex(of: LiveSources.TRIP)! < fl.firstIndex(of: LiveSources.EDREAMS)!)
    }

    // ---- the one-time unlock ----

    func testUnlockKeepsOnlyTheSitesOwnCookies() {
        var clockMs: Int64 = 5_000_000_000_000
        let store = UnlockStore(MemoryKeyValue()) { clockMs }
        let mine = StoredCookie(name: "pass", value: "abc", domain: ".kayak.co.in")
        let sub = StoredCookie(name: "s2", value: "x", domain: "www.kayak.com")
        let foreign = StoredCookie(name: "t", value: "evil", domain: ".doubleclick.net")
        let lookalike = StoredCookie(name: "u", value: "evil", domain: "notkayak.com")
        XCTAssertEqual(store.capture("kayak", from: [mine, sub, foreign, lookalike]), 2)
        XCTAssertTrue(store.isUnlocked("kayak")); XCTAssertFalse(store.isUnlocked("momondo"))
        XCTAssertEqual(Set(store.cookies("kayak").map { $0.name }), ["pass", "s2"])
        XCTAssertEqual(store.capture("kayak", from: [foreign]), 0)               // nothing of the site: nothing kept, the old pass stays
        XCTAssertTrue(store.label("kayak").hasPrefix("Unlocked today"))
        clockMs += 3 * 86_400_000
        XCTAssertEqual(store.label("kayak"), "Unlocked 3 days ago"); XCTAssertFalse(store.isOld("kayak"))
        clockMs += 40 * 86_400_000
        XCTAssertTrue(store.isOld("kayak"))
        store.markRefused("kayak")
        XCTAssertTrue(store.needsUnlockAgain("kayak")); XCTAssertFalse(store.hasPass("kayak")); XCTAssertEqual(store.label("kayak"), "Unlock expired: unlock again")
        XCTAssertTrue(store.cookies("kayak").isEmpty)
        store.capture("kayak", from: [mine]); store.capture("momondo", from: [StoredCookie(name: "m", value: "1", domain: "momondo.in")])
        store.forget("kayak"); XCTAssertFalse(store.hasPass("kayak")); XCTAssertTrue(store.isUnlocked("momondo"))
        store.forgetAll(); XCTAssertFalse(store.hasPass("momondo")); XCTAssertEqual(store.label("momondo"), "Needs a one-time unlock")
    }

    func testUnlockSiteOwnership() {
        let k = UnlockSites.byId("kayak")!
        XCTAssertTrue(k.owns("kayak.com")); XCTAssertTrue(k.owns("www.kayak.co.in")); XCTAssertTrue(k.owns(".kayak.com"))
        XCTAssertFalse(k.owns("evilkayak.com")); XCTAssertFalse(k.owns("kayak.com.evil.io")); XCTAssertFalse(k.owns(nil))
        XCTAssertEqual(LiveSources.unlockUrl(k, CompareQuery(.flights, from: "BOM", to: "DEL", depart: CDate.make(2026, 12, 20)), links: []), "https://www.kayak.co.in/flights/BOM-DEL/2026-12-20?sort=price_a")
        XCTAssertEqual(LiveSources.unlockUrl(UnlockSites.byId("agoda")!, CompareQuery(.flights), links: []), "https://www.agoda.com/")
    }

    func testPolitenessBlockRaisesUnlockAgainInTheManager() {
        // the rule the SearchManager applies after a refusal: the pause starts, and an unlocked site becomes "unlock again"
        let store = UnlockStore(MemoryKeyValue()); let p = polite()
        store.capture("kayak", from: [StoredCookie(name: "pass", value: "abc", domain: "kayak.com")])
        p.noteBlocked("Kayak"); store.markRefused("kayak")
        XCTAssertEqual(p.minutesUntilOpen("Kayak"), 30); XCTAssertTrue(store.needsUnlockAgain("kayak"))
        p.liftBlock("Kayak")                                      // a person unlocked again
        XCTAssertEqual(p.gate("Kayak"), .open)
    }
}
