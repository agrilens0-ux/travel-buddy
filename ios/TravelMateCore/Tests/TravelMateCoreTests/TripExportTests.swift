import XCTest
@testable import TravelMateCore

final class TripExportTests: XCTestCase {
    private func d(_ y: Int, _ m: Int, _ day: Int) -> Int64 { ExpiryLogic.epochDay(year: y, month: m, day: day)! }
    private let utc = TimeZone(identifier: "UTC")!
    private func sample() -> (Trip, [PlanEvent], Pin) {
        let t = Trip(id: "t1", name: "Vietnam trip", cities: ["Hanoi", "Hue"], startDay: d(2026, 12, 10), endDay: d(2026, 12, 12), travellers: ["Asha"], notes: "Bring cash", tz: "UTC")
        let e1 = PlanEvent(id: 1, title: "Flight", timeMillis: TripMath.startOfDay(d(2026, 12, 10), utc) + 9 * 3_600_000, placeName: "Airport")
        let e2 = PlanEvent(id: 2, title: "Dinner", timeMillis: TripMath.startOfDay(d(2026, 12, 11), utc) + 19 * 3_600_000 + 30 * 60_000, notes: "Table for 2", lat: 21.0, lon: 105.8)
        return (t, [e2, e1], Pin(id: 5, name: "Hotel Sun", lat: 21.03, lon: 105.85, note: "1 Main St\nDesk 24h", home: false, kind: "hotel"))
    }

    func testDateAndRangeWords() {
        XCTAssertEqual(TripExport.dateText(d(2026, 12, 10)), "Thu 10 Dec 2026")
        XCTAssertEqual(TripExport.dateText(d(1970, 1, 1)), "Thu 1 Jan 1970")
        XCTAssertEqual(TripExport.dateText(d(2024, 2, 29)), "Thu 29 Feb 2024")
        XCTAssertEqual(TripExport.datesLine(sample().0), "Thu 10 Dec 2026 to Sat 12 Dec 2026 (3 days)")
    }

    func testShareTextOnlyChosenFields() {
        let (t, ev, h) = sample()
        XCTAssertEqual(TripExport.shareText(t, ev, hotel: h, fields: [.summary]), "Vietnam trip\nThu 10 Dec 2026 to Sat 12 Dec 2026 (3 days)\nHanoi - Hue\n\nMade with Travel Buddy")
        let all = TripExport.shareText(t, ev, hotel: h, fields: Set(ShareField.allCases))
        XCTAssertTrue(all.contains("Hotel: Hotel Sun, 1 Main St")); XCTAssertTrue(all.contains("Travellers: Asha"))
        XCTAssertTrue(all.contains("Thu 10 Dec 2026 (day 1)\n  09:00  Flight (Airport)")); XCTAssertTrue(all.contains("19:30  Dinner")); XCTAssertTrue(all.contains("Notes: Bring cash"))
    }

    func testTripFileReadsBackAsValidTrip() throws {
        let (t, ev, h) = sample()
        let json = try XCTUnwrap(TripExport.tripFileJson(t, ev, hotel: h))
        guard case .valid(let back) = TripFile.read(json, today: d(2026, 12, 1)) else { return XCTFail("not valid") }
        XCTAssertEqual(back.title, "Vietnam trip"); XCTAssertEqual(back.days.count, 3); XCTAssertEqual(back.days[0].items.count, 1); XCTAssertEqual(back.hotel?.name, "Hotel Sun")
        var open = t; open.startDay = nil; open.endDay = nil
        XCTAssertNil(TripExport.tripFileJson(open, ev, hotel: h))
        var long = t; long.endDay = long.startDay! + 90; XCTAssertNil(TripExport.tripFileJson(long, ev, hotel: h))
        XCTAssertEqual(TripExport.fileStem(t), "Vietnam-trip")
    }

    func testPdfSectionsAndIcs() {
        let (t, ev, h) = sample()
        let s = TripExport.pdfSections(t, ev, hotel: h)
        XCTAssertEqual(s.map { $0.title }, ["Trip", "Hotel", "Thu 10 Dec 2026 (day 1)", "Fri 11 Dec 2026 (day 2)", "Notes"])
        XCTAssertTrue(TripExport.ics(ev, now: 0).contains("BEGIN:VEVENT"))
    }
}
