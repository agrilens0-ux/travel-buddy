import XCTest
@testable import TravelMateCore

/// Port of the Android DocFieldsTest cases: stored text, masking, checks, passport against the trip, search, per-trip filter.
final class DocFieldsTests: XCTestCase {
    private func d(_ y: Int, _ m: Int, _ day: Int) -> Int64 { ExpiryLogic.epochDay(year: y, month: m, day: day)! }

    func testEncodeDecodeKeepsNotesAndDropsBlankFields() {
        let s = DocFields.encode(["nationality": " Indian ", "issuedBy": "  "], notes: "My own note")
        XCTAssertTrue(s.hasPrefix("\u{2063}tm1{")); XCTAssertEqual(DocFields.decode(s), DocFields.Parsed(fields: ["nationality": "Indian"], notes: "My own note"))
        XCTAssertEqual(DocFields.encode(["a": " "], notes: "just notes"), "just notes")
        XCTAssertEqual(DocFields.decode("an older note"), DocFields.Parsed(fields: [:], notes: "an older note"))
        XCTAssertEqual(DocFields.decode("\u{2063}tm1garbage\nrest").notes, "rest")
        XCTAssertEqual(DocFields.decode(DocFields.encode(["a": "1"], notes: "")).notes, "")
        let line = "\u{2063}tm1{\"flight\":\"AI 302\"}\nhello"      // what Android writes
        XCTAssertEqual(DocFields.decode(line).fields["flight"], "AI 302")
    }

    func testMaskShowsOnlyTheLastFour() {
        XCTAssertEqual(DocFields.mask("N1234567"), "\u{2022}\u{2022}\u{2022}\u{2022} 4567"); XCTAssertEqual(DocFields.mask("123"), "\u{2022}\u{2022}\u{2022}\u{2022}"); XCTAssertEqual(DocFields.mask("  "), "")
    }

    func testTypesAndDefaults() {
        XCTAssertEqual(DocFields.types.count, 8); XCTAssertEqual(DocFields.normalType("Hotel"), "Hotel booking"); XCTAssertEqual(DocFields.normalType("Boat pass"), "Other"); XCTAssertEqual(DocFields.normalType(nil), "Other")
        XCTAssertTrue(DocFields.defaultEveryTrip("Passport")); XCTAssertFalse(DocFields.defaultEveryTrip("Ticket")); XCTAssertEqual(DocFields.label("Ticket"), "Flight ticket")
        XCTAssertEqual(DocFields.spec("Nope").type, "Other")
    }

    func testValidate() {
        XCTAssertEqual(DocFields.validate(type: "Passport", title: "", fields: [:], expiryText: ""), ["Give the document a name."])
        XCTAssertEqual(DocFields.validate(type: "Passport", title: "P", fields: [:], expiryText: "31/02/2030"), ["Expiry date: not understood. Use 2029-03-15 or 15/03/2029."])
        XCTAssertEqual(DocFields.validate(type: "Passport", title: "P", fields: ["issued": "2030-01-01"], expiryText: "2029-01-01"), ["The issue date must be before the expiry date."])
        XCTAssertEqual(DocFields.validate(type: "Ticket", title: "T", fields: ["depTime": "25:00", "depDate": "2026-12-10", "arrDate": "2026-12-09"], expiryText: ""), ["Departure time: use 24-hour time like 14:35.", "Arrival must not be before departure."])
        XCTAssertEqual(DocFields.validate(type: "Visa", title: "V", fields: ["stay": "abc"], expiryText: ""), ["Permitted stay (days): use a whole number of days."])
        XCTAssertEqual(DocFields.validate(type: "Insurance", title: "I", fields: ["phone": "12"], expiryText: ""), ["Emergency phone: use digits, spaces and + only."])
        XCTAssertTrue(DocFields.validate(type: "Hotel booking", title: "H", fields: ["checkIn": "2026-12-10", "checkOut": "2026-12-16"], expiryText: "").isEmpty)
        XCTAssertEqual(DocFields.validate(type: "Hotel booking", title: "H", fields: ["checkIn": "2026-12-10", "checkOut": "2026-12-09"], expiryText: ""), ["Check-out must not be before check-in."])
    }

    func testPassportAgainstTheTrip() {
        let end = d(2026, 12, 16)
        XCTAssertEqual(DocFields.passportVsTrip(expiryDay: nil, tripStart: nil, tripEnd: end).level, .none)
        XCTAssertEqual(DocFields.passportVsTrip(expiryDay: d(2026, 12, 10), tripStart: nil, tripEnd: end).level, .expiresInTrip)
        XCTAssertEqual(DocFields.passportVsTrip(expiryDay: d(2027, 3, 1), tripStart: nil, tripEnd: end).level, .check)
        XCTAssertEqual(DocFields.passportVsTrip(expiryDay: d(2028, 3, 1), tripStart: nil, tripEnd: end).level, .ok)
        XCTAssertTrue(DocFields.passportVsTrip(expiryDay: d(2027, 3, 1), tripStart: nil, tripEnd: end).text.contains("about 2 months after your trip ends"))
        XCTAssertEqual(DocFields.passportVsTrip(expiryDay: d(2027, 3, 1), tripStart: nil, tripEnd: nil).level, .none)
        let trip = Trip(id: "t", name: "x", startDay: d(2026, 12, 10), endDay: end)
        let p = DocumentItem(id: 1, type: "Passport", title: "Asha's passport", expiryDay: d(2027, 3, 1))
        XCTAssertNotNil(DocFields.passportTripAlert(p, trip, today: d(2026, 12, 1))); XCTAssertNil(DocFields.passportTripAlert(p, trip, today: d(2027, 1, 1)))
        XCTAssertNil(DocFields.passportTripAlert(DocumentItem(id: 2, type: "Visa", title: "v", expiryDay: d(2027, 3, 1)), trip, today: 0))
    }

    func testSearchAndTravellerFilterAndTripFilter() {
        let notes = DocFields.encode(["airline": "Vietjet", "flight": "VJ 123"], notes: "window seat")
        let t = DocumentItem(id: 1, type: "Ticket", title: "Hanoi flight", number: "ABC123XY", holder: "Asha", notes: notes)
        let p = DocumentItem(id: 2, type: "Passport", title: "Passport", number: "N 98765432", holder: "Raj")
        XCTAssertTrue(DocFields.matches(t, "vietjet")); XCTAssertTrue(DocFields.matches(t, "window")); XCTAssertTrue(DocFields.matches(t, "flight ticket")); XCTAssertTrue(DocFields.matches(t, "23xy"))
        XCTAssertFalse(DocFields.matches(t, "bc12")); XCTAssertTrue(DocFields.matches(p, "5432")); XCTAssertFalse(DocFields.matches(p, "9876")); XCTAssertTrue(DocFields.matches(p, ""))
        XCTAssertEqual(DocFields.search([t, p], "raj").map { $0.id }, [2])
        XCTAssertEqual(DocFields.byTraveller([t, p], " asha").count, 0); XCTAssertEqual(DocFields.byTraveller([t, p], "asha").map { $0.id }, [1]); XCTAssertEqual(DocFields.byTraveller([t, p], nil).count, 2)
        var trip = Trip(id: "t1", name: "x"); trip.travellers = ["Mina", "asha"]
        XCTAssertEqual(DocFields.travellerNames([t, p], trip), ["Mina", "asha", "Raj"])
        let links = TripLinks().with(.doc, 1, "t1")
        XCTAssertTrue(DocFields.isThisTripOnly(t, links)); XCTAssertFalse(DocFields.isThisTripOnly(p, links))
        XCTAssertEqual(DocFields.forTrip(trip, [t, p], links).count, 2); XCTAssertEqual(DocFields.forTrip(trip, [t, p], TripLinks().with(.doc, 1, "other")).map { $0.id }, [2])
        XCTAssertEqual(DocFields.whenText(DocumentItem(id: 3, type: "Ticket", title: "t", notes: DocFields.encode(["depDate": "2026-12-10", "depTime": "14:35"], notes: ""))), "2026-12-10 14:35")
        XCTAssertEqual(DocFields.whenText(DocumentItem(id: 4, type: "Hotel booking", title: "h", notes: DocFields.encode(["checkIn": "2026-12-10"], notes: ""))), "2026-12-10 to ?")
    }

    func testLockTiming() {
        XCTAssertTrue(DocLockLogic.needsAuth(switchOn: true, canAuth: true, unlockedAt: -1, now: 100, windowMs: DocLockLogic.walletMs))
        XCTAssertFalse(DocLockLogic.needsAuth(switchOn: true, canAuth: true, unlockedAt: 100, now: 100 + 119_000, windowMs: DocLockLogic.walletMs))
        XCTAssertTrue(DocLockLogic.needsAuth(switchOn: true, canAuth: true, unlockedAt: 100, now: 100 + 121_000, windowMs: DocLockLogic.walletMs))
        XCTAssertFalse(DocLockLogic.needsAuth(switchOn: false, canAuth: true, unlockedAt: -1, now: 0, windowMs: 1)); XCTAssertFalse(DocLockLogic.needsAuth(switchOn: true, canAuth: false, unlockedAt: -1, now: 0, windowMs: 1))
    }
}
