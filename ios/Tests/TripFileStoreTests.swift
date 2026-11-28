import XCTest
import TravelMateCore
@testable import TravelMate

final class TripFileStoreTests: XCTestCase {
    private func dir() -> URL { FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString) }
    private let today = ExpiryLogic.epochDay(year: 2027, month: 2, day: 1)!

    private func json(id: String = "T1", days: String, extra: String = "") -> String {
        #"{"v":1,"id":"\#(id)","title":"Test trip","startDay":"2027-02-12","endDay":"2027-02-14","days":\#(days)\#(extra)}"#
    }
    private let twoItems = #"[{"date":"2027-02-12","items":[{"time":"10:00","title":"A"},{"time":"12:00","title":"B"}]},{"date":"2027-02-13","items":[{"time":"08:00","title":"C"}]}]"#
    private let withHotel = #","hotel":{"name":"Chalet","address":"Main St","lat":46.0,"lon":7.7,"phone":"+41 1"},"contacts":[{"role":"Driver","name":"M","phone":"1"},{"role":"Guide","name":"G","phone":"2"}]"#

    private func trip(_ s: String) -> SharedTrip {
        guard case .valid(let t) = TripFile.read(s, today: today) else { fatalError("bad test trip") }
        return t
    }

    private struct Rig {
        let plan: PlanStore, places: PlacesStore, store: TripFileStore, importer: TripImporter
        init(_ d: URL) {
            plan = PlanStore(directory: d, remind: false); places = PlacesStore(directory: d); store = TripFileStore(directory: d.appendingPathComponent("trips"))
            importer = TripImporter(plan: plan, places: places, store: store, now: { 42 })
        }
    }

    func testImportCreatesEventsPinAndStores() {
        let r = Rig(dir())
        let c = r.importer.importTrip(trip(json(days: twoItems, extra: withHotel)))
        XCTAssertEqual(c, ImportCounts(events: 3, hotelSaved: true, contacts: 2, replaced: false))
        XCTAssertEqual(r.plan.events.map { $0.title }, ["A", "B", "C"])
        let pin = r.places.pins[0]
        XCTAssertEqual(r.places.pins.count, 1); XCTAssertEqual(pin.kind, "hotel"); XCTAssertTrue(pin.home); XCTAssertEqual(pin.name, "Chalet"); XCTAssertEqual(pin.note, "Main St\n+41 1")
        let e = r.store.get("T1")!
        XCTAssertEqual(e.eventIds.count, 3); XCTAssertEqual(e.pinId, pin.id); XCTAssertEqual(e.importedAt, 42)
        XCTAssertEqual(r.store.list().count, 1)
        XCTAssertEqual(c.sentence(), "Trip added. 3 Plan items, hotel saved as a place, 2 contacts.")
    }

    func testReimportReplacesNotDuplicates() {
        let r = Rig(dir())
        r.importer.importTrip(trip(json(days: twoItems, extra: withHotel)))
        r.plan.add(title: "My own", timeMillis: 1)                         // the client's own item must stay
        let c = r.importer.importTrip(trip(json(days: #"[{"date":"2027-02-12","items":[{"time":"10:00","title":"A2"}]}]"#, extra: withHotel)))
        XCTAssertTrue(c.replaced)
        XCTAssertEqual(Set(r.plan.events.map { $0.title }), ["My own", "A2"]); XCTAssertEqual(r.plan.events.count, 2)
        XCTAssertEqual(r.places.pins.count, 1); XCTAssertEqual(r.store.list().count, 1)
        XCTAssertTrue(c.sentence().hasPrefix("Trip updated."))
    }

    func testDeleteRemovesExactlyItsOwn() {
        let r = Rig(dir())
        r.places.add(name: "Old pin", at: LatLon(1, 1), kind: "other")
        r.importer.importTrip(trip(json(days: twoItems, extra: withHotel)))
        r.plan.add(title: "My own", timeMillis: 1)
        r.importer.importTrip(trip(json(id: "T2", days: #"[{"date":"2027-02-20","items":[{"time":"10:00","title":"Other trip"}]}]"#)))
        r.importer.delete("T1")
        XCTAssertEqual(Set(r.plan.events.map { $0.title }), ["My own", "Other trip"])
        XCTAssertEqual(r.places.pins.map { $0.name }, ["Old pin"])
        XCTAssertNil(r.store.get("T1")); XCTAssertNotNil(r.store.get("T2"))
        r.importer.delete("nope")                                          // unknown id is harmless
    }

    func testHotelWithoutPositionSavesNoPin() {
        let r = Rig(dir())
        let c = r.importer.importTrip(trip(json(days: twoItems, extra: #","hotel":{"name":"No coords"}"#)))
        XCTAssertFalse(c.hotelSaved); XCTAssertTrue(r.places.pins.isEmpty)
    }

    func testImportKeepsPlaceAndPositionOnPlanItems() {
        let r = Rig(dir())
        r.importer.importTrip(trip(json(days: #"[{"date":"2027-02-12","items":[{"time":"10:00","title":"A","place":"Airport","lat":47.4,"lon":8.5,"confirmation":"C1"}]}]"#)))
        let e = r.plan.events[0]
        XCTAssertEqual(e.placeName, "Airport"); XCTAssertEqual(e.lat, 47.4); XCTAssertEqual(e.lon, 8.5); XCTAssertTrue(e.notes.contains("Confirmation: C1"))
    }

    func testStoreSkipsDamagedFilesAndSurvivesRestart() throws {
        let d = dir()
        let store = TripFileStore(directory: d)
        store.put(TripEntry(trip: trip(json(days: twoItems)), eventIds: [1, 2], pinId: nil, importedAt: 5))
        XCTAssertEqual(store.list().count, 1)
        XCTAssertEqual(TripFileStore(directory: d).get("T1")?.eventIds, [1, 2])
        try Data("{ not json".utf8).write(to: d.appendingPathComponent("trip_zzzz.json"))
        XCTAssertEqual(store.list().count, 1)
        XCTAssertNotNil(store.remove("T1")); XCTAssertNil(store.remove("T1")); XCTAssertTrue(store.list().isEmpty)
    }

    func testIncomingTextImportsOrSaysWhy() {
        let r = Rig(dir())
        XCTAssertEqual(importTripText("hello", importer: r.importer, today: today), TripFile.readFromText("hello", today: today).message)
        XCTAssertTrue(importTripText("Hello! \(json(days: twoItems)) Bye", importer: r.importer, today: today).hasPrefix("Trip added."))
        XCTAssertEqual(r.plan.events.count, 3)
    }

    func testLinkTakesTheCodeOfATravelbuddyLink() {
        let link = TripLink()
        link.take(URL(string: "https://example.com/trip?code=abc")!); XCTAssertNil(link.pending)
        link.take(URL(string: "travelbuddy://other?code=abc")!); XCTAssertNil(link.pending)
        link.take(URL(string: "travelbuddy://trip?code=XPT1-abc.def")!); XCTAssertEqual(link.pending, "XPT1-abc.def")
        link.pending = nil
        link.take(URL(string: "travelbuddy://trip?code=")!); XCTAssertNil(link.pending)
    }
}
