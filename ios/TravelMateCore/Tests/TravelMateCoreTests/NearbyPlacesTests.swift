import XCTest
@testable import TravelMateCore

/// The cases of Android's NearbyPlacesTest, with the same expected values: vegetarian marks, clubs and bars, place details, opening hours, Google link, private notes.
final class NearbyPlacesTests: XCTestCase {
    private let sample = """
    {"version":0.6,"generator":"Overpass API","elements":[
      {"type":"node","id":101,"lat":21.0286,"lon":105.8543,"tags":{"amenity":"restaurant","name":"Quan Chay","cuisine":"vietnamese;vegetarian","opening_hours":"Mo-Su 08:00-22:00","phone":"+84 24 1234 5678","website":"https://quanchay.example","addr:housenumber":"12","addr:street":"Hang Bac","addr:city":"Hanoi","wheelchair":"yes","takeaway":"yes","outdoor_seating":"no"}},
      {"type":"node","id":102,"lat":21.0290,"lon":105.8550,"tags":{"amenity":"restaurant","name":"Bun Cha 34","diet:vegetarian":"yes"}},
      {"type":"node","id":103,"lat":21.0291,"lon":105.8551,"tags":{"amenity":"cafe","name":"Green Leaf","diet:vegan":"only"}},
      {"type":"node","id":104,"lat":21.0292,"lon":105.8552,"tags":{"amenity":"restaurant","name":"Indian Curry House","cuisine":"indian"}},
      {"type":"node","id":105,"lat":21.0293,"lon":105.8553,"tags":{"amenity":"restaurant","name":"Steak Palace","diet:vegetarian":"no"}},
      {"type":"node","id":106,"lat":21.0294,"lon":105.8554,"tags":{"amenity":"restaurant","name":"Vegan Corner","diet:vegan":"yes","brand":"Corner"}},
      {"type":"way","id":900,"center":{"lat":21.0300,"lon":105.8560},"tags":{"amenity":"restaurant","name":"Building Diner","diet:vegetarian":"only"}},
      {"type":"node","id":201,"lat":21.0301,"lon":105.8561,"tags":{"amenity":"nightclub","name":"Club 22","opening_hours":"Fr,Sa 22:00-04:00"}},
      {"type":"way","id":901,"center":{"lat":21.0302,"lon":105.8562},"tags":{"amenity":"nightclub"}},
      {"type":"node","id":202,"lat":21.0303,"lon":105.8563,"tags":{"amenity":"bar","name":"Beer Corner"}},
      {"type":"node","id":203,"lat":21.0304,"lon":105.8564,"tags":{"amenity":"pub","name":"The Old Pub"}},
      {"type":"node","id":300,"lat":21.0305,"lon":105.8565,"tags":{"amenity":"school","name":"School"}}]}
    """

    private func places() throws -> [Place] { try Nearby.parse(sample, now: 1) }
    private func byName(_ n: String) throws -> Place { try places().first { $0.name == n }! }
    private func info(_ n: String) throws -> Nearby.PlaceInfo { Nearby.info(try byName(n).extra) }

    func testVegetarianPlacesComeFromFoodPlaces() throws {
        let all = try places()
        XCTAssertTrue(all.allSatisfy { $0.category != Nearby.VEG })
        let v = Nearby.vegetarianView(all)
        XCTAssertEqual(Set(v.marked.map { $0.name }), ["Quan Chay", "Bun Cha 34", "Green Leaf", "Vegan Corner", "Building Diner"])
        XCTAssertEqual(v.unknown.map { $0.name }, ["Indian Curry House"])
        XCTAssertTrue((v.marked + v.unknown).allSatisfy { $0.name != "Steak Palace" })
    }

    func testVegetarianStatesAreDistinguished() throws {
        XCTAssertEqual(try info("Quan Chay").veg, .ONLY)
        XCTAssertEqual(try info("Bun Cha 34").veg, .OPTIONS)
        XCTAssertEqual(try info("Green Leaf").veg, .VEGAN_ONLY)
        XCTAssertEqual(try info("Vegan Corner").veg, .VEGAN_OPTIONS)
        XCTAssertEqual(try info("Building Diner").veg, .ONLY)
        XCTAssertEqual(try info("Indian Curry House").veg, .UNKNOWN)
        XCTAssertEqual(try info("Steak Palace").veg, .NO)
        XCTAssertFalse(Nearby.Veg.UNKNOWN.marked); XCTAssertFalse(Nearby.Veg.NO.marked); XCTAssertTrue(Nearby.Veg.OPTIONS.marked)
    }

    func testVegetarianOnlyListedBeforeOptions() throws {
        let order = Nearby.vegetarianView(try places()).marked.map { Nearby.info($0.extra).veg.ordinal }
        XCTAssertEqual(order, order.sorted())
    }

    func testWayElementsUseCenterAndNegativeId() throws {
        let w = try byName("Building Diner")
        XCTAssertEqual(w.id, -900); XCTAssertEqual(w.lat, 21.0300, accuracy: 1e-9)
        let all = try places(); XCTAssertEqual(Set(all.map { $0.id }).count, all.count)
    }

    func testClubsAndBarsAreFound() throws {
        let all = try places()
        XCTAssertEqual(all.filter { $0.category == Nearby.CLUB }.map { $0.name }, ["Club 22", "Club"])
        XCTAssertEqual(all.filter { $0.category == Nearby.BAR }.map { $0.name }, ["Beer Corner", "The Old Pub"])
        XCTAssertEqual(try info("The Old Pub").kind, "pub")
        XCTAssertTrue(Nearby.labels.contains { $0.0 == Nearby.CLUB } && Nearby.labels.contains { $0.0 == Nearby.BAR })
        let q = Nearby.query(lat: 21, lon: 105)
        XCTAssertTrue(q.contains("nightclub") && q.contains("bar|pub") && q.contains("way(around") && q.contains("out center"))
    }

    func testDetailsAreKept() throws {
        let i = try info("Quan Chay")
        XCTAssertEqual(i.cuisine, "vietnamese, vegetarian"); XCTAssertEqual(i.address, "12 Hang Bac, Hanoi")
        XCTAssertEqual(i.phone, "+84 24 1234 5678"); XCTAssertEqual(i.website, "https://quanchay.example")
        XCTAssertEqual(i.wheelchair, "yes"); XCTAssertEqual(i.outdoorSeating, "no")
        XCTAssertEqual(try info("Beer Corner").phone, "")
    }

    func testDescriptionUsesOnlyWhatTheMapSays() throws {
        let p = try byName("Quan Chay")
        XCTAssertEqual(Nearby.describe(p.name, p.category, Nearby.info(p.extra)), "A vietnamese, vegetarian restaurant: vegetarian food only, takeaway available, no outdoor seating, wheelchair accessible.")
        let bar = try byName("Beer Corner")
        XCTAssertEqual(Nearby.describe(bar.name, bar.category, Nearby.info(bar.extra)), "A bar.")
        let v = try byName("Vegan Corner")
        XCTAssertTrue(Nearby.describe(v.name, v.category, Nearby.info(v.extra)).contains("has vegan options"))
    }

    func testOldSavedListsStillRead() {
        XCTAssertEqual(Nearby.info("veg").veg, .OPTIONS)
        XCTAssertEqual(Nearby.info("bank").kind, "bank")
        XCTAssertEqual(Nearby.info("").veg, .UNKNOWN)
        XCTAssertEqual(Nearby.info("{broken").veg, .UNKNOWN)
    }

    /// 2026-11-23 is a Monday, so day 1 = Mo. Weekday index 0 = Monday.
    private func isOpen(_ h: String, _ day: Int, _ hour: Int, _ minute: Int = 0) -> Bool? { Nearby.openNow(h, weekday: day - 1, minuteOfDay: hour * 60 + minute) }

    func testOpeningHours() {
        let oh = "Mo-Fr 09:00-18:00; Sa 10:00-14:00; Su off"
        XCTAssertEqual(isOpen(oh, 1, 9), true)
        XCTAssertEqual(isOpen(oh, 1, 18), false)
        XCTAssertEqual(isOpen(oh, 1, 8, 59), false)
        XCTAssertEqual(isOpen(oh, 6, 12), true)
        XCTAssertEqual(isOpen(oh, 7, 12), false)
        XCTAssertEqual(isOpen("24/7", 3, 3), true)
        XCTAssertEqual(isOpen("Mo-Fr 09:00-12:00,14:00-18:00", 2, 15), true)
        XCTAssertEqual(isOpen("Mo-Fr 09:00-12:00,14:00-18:00", 2, 13), false)
        XCTAssertEqual(isOpen("08:00-20:00", 4, 10), true)
    }

    func testOpeningHoursAfterMidnight() {
        let club = "Fr,Sa 22:00-04:00"
        XCTAssertEqual(isOpen(club, 5, 23), true)
        XCTAssertEqual(isOpen(club, 6, 2), true)
        XCTAssertEqual(isOpen(club, 5, 2), false)
        XCTAssertEqual(isOpen(club, 2, 23), false)
    }

    func testComplicatedOrEmptyHoursAreNotGuessed() {
        XCTAssertNil(isOpen("", 1, 10)); XCTAssertNil(isOpen("Mo-Fr sunrise-sunset", 1, 10)); XCTAssertNil(isOpen("Mo-Fr 09:00-18:00; PH off", 1, 10))
        XCTAssertNil(isOpen("Jan-Mar Mo 09:00-12:00", 1, 10)); XCTAssertNil(isOpen("by appointment", 1, 10))
    }

    func testPhoneClockVersionMatchesWeekdayVersion() {
        var cal = Calendar(identifier: .gregorian); cal.timeZone = TimeZone(identifier: "UTC")!
        let monday = cal.date(from: DateComponents(year: 2026, month: 11, day: 23, hour: 9, minute: 0))!
        XCTAssertEqual(Nearby.openNow("Mo-Fr 09:00-18:00", at: monday, calendar: cal), true)
        XCTAssertEqual(Nearby.openNow("Su 09:00-18:00", at: monday, calendar: cal), false)
    }

    func testWalkingTime() {
        XCTAssertEqual(Nearby.walkMinutes(0), 1); XCTAssertEqual(Nearby.walkMinutes(50), 1); XCTAssertEqual(Nearby.walkMinutes(1000), 16)
    }

    func testGoogleLinkCarriesNameAndPlaceOnly() {
        XCTAssertEqual(Nearby.googleMapsUrl("Quan Chay & Co", lat: 21.0286, lon: 105.8543), "https://www.google.com/maps/search/?api=1&query=Quan+Chay+%26+Co+21.02860%2C105.85430")
    }

    func testWikipediaTagAndSummary() throws {
        let r = Nearby.wikipediaRef("en:Hoan Kiem Lake"); XCTAssertEqual(r?.0, "en"); XCTAssertEqual(r?.1, "Hoan Kiem Lake")
        XCTAssertNil(Nearby.wikipediaRef("Hoan Kiem Lake")); XCTAssertNil(Nearby.wikipediaRef("")); XCTAssertNil(Nearby.wikipediaRef("en:"))
        let url = Wiki.summaryUrl(lang: "en", title: "Hoan Kiem Lake")
        XCTAssertTrue(url.hasPrefix("https://en.wikipedia.org/w/api.php?") && url.contains("titles=Hoan+Kiem+Lake") && !url.contains("coord"))
        XCTAssertEqual(try Wiki.parseSummary(#"{"query":{"pages":[{"pageid":1,"title":"Hoan Kiem Lake","extract":"A lake in Hanoi.\n"}]}}"#), "A lake in Hanoi.")
        XCTAssertNil(try Wiki.parseSummary(#"{"query":{"pages":[{"title":"X","missing":true}]}}"#))
        XCTAssertNil(try Wiki.parseSummary(#"{"query":{"pages":[{"title":"X","extract":""}]}}"#))
        XCTAssertThrowsError(try Wiki.parseSummary("junk"))
    }

    func testOwnNotesAreKeptTrimmedAndRemovable() {
        var m = PlaceNotes.put([:], placeId: 5, name: " Quan Chay ", stars: 4, note: "  great   tofu \n ", now: 100)
        XCTAssertEqual(m[5], PlaceNote(placeId: 5, name: "Quan Chay", stars: 4, note: "great tofu", at: 100))
        m = PlaceNotes.put(m, placeId: 5, name: "Quan Chay", stars: 9, note: "", now: 200)
        XCTAssertEqual(m[5]?.stars, 5)
        m = PlaceNotes.put(m, placeId: 6, name: "Bar", stars: 0, note: String(repeating: "x", count: 1000), now: 300)
        XCTAssertEqual(m[6]?.note.count, PlaceNotes.MAX_NOTE)
        m = PlaceNotes.put(m, placeId: 5, name: "Quan Chay", stars: 0, note: "   ", now: 400)
        XCTAssertNil(m[5]); XCTAssertEqual(Set(m.keys), [6])
    }

    func testOwnNotesRoundTripAndSurviveDamage() {
        let m = PlaceNotes.put(PlaceNotes.put([:], placeId: 1, name: "A", stars: 3, note: "ok", now: 1), placeId: -900, name: "Way place", stars: 5, note: "best", now: 2)
        XCTAssertEqual(PlaceNotes.decode(PlaceNotes.encode(m)), m)
        XCTAssertEqual(PlaceNotes.decode(nil), [:]); XCTAssertEqual(PlaceNotes.decode("junk"), [:])
        XCTAssertEqual(Set(PlaceNotes.decode(#"[{"id":7,"s":2},{"s":3},"x",{"id":8,"s":0,"t":""}]"#).keys), [7])
        XCTAssertEqual(PlaceNotes.stars(3), "★★★☆☆")
    }
}
