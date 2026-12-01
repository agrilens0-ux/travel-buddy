import XCTest
@testable import TravelMateCore

/// Port of Android PlanLogicTest cases: types, repeat across a clock change, status, reminders, week days, JSON and the plan .ics.
final class PlanLogicTests: XCTestCase {
    private func d(_ y: Int, _ m: Int, _ day: Int) -> Int64 { ExpiryLogic.epochDay(year: y, month: m, day: day)! }
    private let paris = TimeZone(identifier: "Europe/Paris")!, utc = TimeZone(identifier: "UTC")!

    func testTypeGuessFromTitle() {
        XCTAssertEqual(PlanType.guess("Flight to Hanoi"), .flight); XCTAssertEqual(PlanType.guess("Hotel check-in"), .hotel)
        XCTAssertEqual(PlanType.guess("Dinner with Raj"), .food); XCTAssertEqual(PlanType.guess("Meeting: Hanoi Silk"), .meeting)
        XCTAssertEqual(PlanType.guess("Taxi to the station"), .transport); XCTAssertEqual(PlanType.guess("Visit the museum"), .sight)
        XCTAssertEqual(PlanType.guess("Scarf shopping"), .other); XCTAssertEqual(PlanType.guess("Carpet"), .other)       // "car" must be a whole word
    }

    func testDailyRepeatKeepsLocalTimeAcrossAClockChange() {
        // Paris clocks go forward on 2027-03-28: 09:00 stays 09:00 local (an hour earlier in UTC afterwards)
        var x = PlanExtra(); x.tz = "Europe/Paris"; x.repeatRule = Repeat(kind: .daily, untilDay: d(2027, 3, 30))
        let first = PlanLogic.moment(day: d(2027, 3, 27), hour: 9, minute: 0, second: 0, subMillis: 0, zone: paris)
        let s = PlanLogic.starts(first, x, from: 0, to: Int64.max / 2)
        XCTAssertEqual(s.count, 4)
        XCTAssertEqual(s.map { TripMath.dayOf($0, zone: paris) }, [d(2027, 3, 27), d(2027, 3, 28), d(2027, 3, 29), d(2027, 3, 30)])
        XCTAssertEqual(s[0] - TripMath.startOfDay(d(2027, 3, 27), paris), 9 * 3_600_000)
        XCTAssertEqual(s[2] - TripMath.startOfDay(d(2027, 3, 29), paris), 9 * 3_600_000)
        XCTAssertEqual(s[1] - s[0], 23 * 3_600_000)         // the clock change day is 23 hours long in real time
        x.skipDays = [d(2027, 3, 28)]
        XCTAssertEqual(PlanLogic.starts(first, x, from: 0, to: Int64.max / 2).count, 3)
    }

    func testWeeklyRepeatAndTheCap() {
        var x = PlanExtra(); x.tz = "UTC"; x.repeatRule = Repeat(kind: .weekly, untilDay: d(2027, 1, 31))
        let first = TripMath.startOfDay(d(2027, 1, 4), utc) + 10 * 3_600_000
        XCTAssertEqual(PlanLogic.starts(first, x, from: 0, to: Int64.max / 2).count, 4)      // 4, 11, 18, 25 January
        x.repeatRule = Repeat(kind: .daily, untilDay: d(2035, 1, 1))
        XCTAssertEqual(PlanLogic.starts(first, x, from: 0, to: Int64.max / 2).count, PlanLogic.maxOccurrences)
        XCTAssertEqual(PlanLogic.starts(first, PlanExtra(), from: first, to: first + 1), [first]); XCTAssertEqual(PlanLogic.starts(first, PlanExtra(), from: first + 1, to: first + 5), [])
    }

    func testStatusByTheClockAndByChoice() {
        let e = PlanEvent(id: 1, title: "x", timeMillis: 1_000_000)
        var x = PlanExtra(); x.endMillis = 1_000_000 + 30 * 60_000
        func occ(_ x: PlanExtra) -> PlanOcc { PlanLogic.expand([e], extraOf: { _ in x }, from: 0, to: 2_000_000_000)[0] }
        XCTAssertEqual(PlanLogic.statusOf(occ(x), now: 1_000_000 + 29 * 60_000), .upcoming)
        XCTAssertEqual(PlanLogic.statusOf(occ(x), now: 1_000_000 + 31 * 60_000), .completed)
        XCTAssertEqual(PlanLogic.statusOf(occ(PlanExtra()), now: 1_000_000 + 59 * 60_000), .upcoming)          // no end: an hour
        XCTAssertEqual(PlanLogic.statusOf(occ(PlanExtra()), now: 1_000_000 + 61 * 60_000), .completed)
        var c = PlanExtra(); c.status = .cancelled; XCTAssertEqual(PlanLogic.statusOf(occ(c), now: 0), .cancelled)
        var done = PlanExtra(); done.status = .completed; XCTAssertEqual(PlanLogic.statusOf(occ(done), now: 0), .completed)
        XCTAssertTrue(PlanLogic.isNow(occ(x), now: 1_000_000 + 60_000)); XCTAssertFalse(PlanLogic.isNow(occ(x), now: 500_000))
    }

    func testReminderTimes() {
        let start: Int64 = 10_000_000_000
        let r = PlanLogic.reminderTimes(start, leads: [15, 60, 1440], now: start - 3 * 3_600_000)
        XCTAssertEqual(r.map { $0.lead }, [60, 15]); XCTAssertEqual(r.map { $0.at }, [start - 3_600_000, start - 900_000])
        let late = PlanLogic.reminderTimes(start, leads: [15, 60], now: start - 5 * 60_000)             // every lead past: the shortest fires soon
        XCTAssertEqual(late.count, 1); XCTAssertEqual(late[0].lead, 15); XCTAssertEqual(late[0].at, start - 5 * 60_000 + 5_000)
        XCTAssertTrue(PlanLogic.reminderTimes(start, leads: [15], now: start).isEmpty)
        XCTAssertEqual(PlanLogic.reminderTimes(start, leads: [15, 15, -3], now: 0).count, 1)
    }

    func testLeadWordsAndCustomLead() {
        XCTAssertEqual(PlanLogic.leadLabel(0), "At start"); XCTAssertEqual(PlanLogic.leadLabel(180), "3 hrs before"); XCTAssertEqual(PlanLogic.leadLabel(1440), "1 day before")
        XCTAssertEqual(PlanLogic.leadLabel(90), "1 h 30 min before"); XCTAssertEqual(PlanLogic.leadShort(45), "45 min before")
        XCTAssertEqual(PlanLogic.leadsSummary([]), "No reminder"); XCTAssertEqual(PlanLogic.leadsSummary([15, 60]), "2 reminders")
        XCTAssertEqual(PlanLogic.customLead(amount: "2", unit: "hours"), 120); XCTAssertEqual(PlanLogic.customLead(amount: "31", unit: "days"), nil); XCTAssertNil(PlanLogic.customLead(amount: "x", unit: "min"))
        XCTAssertEqual(PlanLogic.toggleLead([15], 60), [60, 15]); XCTAssertEqual(PlanLogic.toggleLead([60, 15], 15), [60])
        XCTAssertEqual(PlanLogic.toggleLead([1, 2, 3, 4, 5], 99), [1, 2, 3, 4, 5])
        XCTAssertEqual(PlanLogic.durationLabel(90), "1 h 30 min"); XCTAssertEqual(PlanLogic.durationLabel(0), "")
    }

    func testWeekDaysAndChips() {
        let w = PlanLogic.weekDays(d(2026, 12, 10))            // a Thursday
        XCTAssertEqual(w.first, d(2026, 12, 7)); XCTAssertEqual(w.last, d(2026, 12, 13)); XCTAssertEqual(w.count, 7)
        XCTAssertEqual(PlanLogic.weekDays(d(2026, 12, 13)).first, d(2026, 12, 7))      // Sunday belongs to the week that began on Monday
        XCTAssertEqual(PlanLogic.chipDays(tripDays: [5, 6], itemDays: [99], today: 0), [5, 6])
        XCTAssertEqual(PlanLogic.chipDays(tripDays: [], itemDays: [99, 3], today: 0).count, 15)
        let (a, b) = PlanLogic.dayBounds(d(2027, 3, 28), zone: paris); XCTAssertEqual(b - a, 23 * 3_600_000)
        XCTAssertEqual(PlanLogic.offsetText(TimeZone(identifier: "Asia/Kolkata")!, at: Date(timeIntervalSince1970: 0)), "UTC+5:30")
        XCTAssertEqual(PlanLogic.destinationZone(tripTz: "Asia/Bangkok", countryZones: [], phone: utc).identifier, "Asia/Bangkok")
        XCTAssertEqual(PlanLogic.destinationZone(tripTz: "", countryZones: ["Asia/Ho_Chi_Minh"], phone: utc).identifier, "Asia/Ho_Chi_Minh")
        XCTAssertEqual(PlanLogic.destinationZone(tripTz: "", countryZones: ["a", "b"], phone: utc).identifier, utc.identifier)
    }

    func testJsonRoundTripAndPlainRecordsAreNotStored() {
        var x = PlanExtra(); x.type = .flight; x.endMillis = 99; x.leads = [60, 15]; x.confirmation = "AB12"; x.docIds = [3]; x.files = [PlanFile(uri: "file:///a", name: "a.pdf")]
        x.status = .completed; x.repeatRule = Repeat(kind: .weekly, untilDay: 20000); x.skipDays = [19999]; x.tz = "Asia/Tokyo"; x.leaveAlert = true; x.leaveAtMillis = 5
        XCTAssertEqual(PlanLogic.mapFromJson(PlanLogic.mapToJson([7: x])), [7: x])
        XCTAssertEqual(PlanLogic.mapToJson([7: PlanExtra()]), "{}"); XCTAssertTrue(PlanExtra().isPlain)
        XCTAssertEqual(PlanLogic.mapFromJson("garbage"), [:])
        let kv = MemoryKeyValue(); let s = PlanExtraStore(kv); s.put(1, x); s.put(2, x); s.prune([2])
        XCTAssertEqual(s.all().keys.sorted(), [2]); s.put(2, PlanExtra()); XCTAssertTrue(s.all().isEmpty)
        XCTAssertEqual(PlanExtra().effectiveLeads, [15])
    }

    func testFormProblems() {
        XCTAssertEqual(PlanLogic.problem(title: " ", startMillis: 1, endMillis: nil, repeatRule: Repeat(), now: 0, firstDay: nil), "Say what the plan is.")
        XCTAssertEqual(PlanLogic.problem(title: "x", startMillis: nil, endMillis: nil, repeatRule: Repeat(), now: 0, firstDay: nil), "Use a time like 14:30 or 2:30 pm.")
        XCTAssertEqual(PlanLogic.problem(title: "x", startMillis: 5, endMillis: 5, repeatRule: Repeat(), now: 0, firstDay: nil), "The end must be after the start.")
        XCTAssertEqual(PlanLogic.problem(title: "x", startMillis: 5, endMillis: nil, repeatRule: Repeat(kind: .daily, untilDay: 3), now: 0, firstDay: 10), "The repeat must end on or after the first day.")
        XCTAssertEqual(PlanLogic.problem(title: "x", startMillis: 5, endMillis: nil, repeatRule: Repeat(kind: .daily, untilDay: 500), now: 0, firstDay: 10), "A repeat can run for at most one year.")
        XCTAssertNil(PlanLogic.problem(title: "x", startMillis: 5, endMillis: 9, repeatRule: Repeat(), now: 0, firstDay: nil))
    }

    func testPlanIcsHasEndsAlarmsCategoryAndSkipsCancelled() {
        let e = PlanEvent(id: 4, title: "Flight, VN123", timeMillis: 1_800_000_000_000, notes: "Gate 4", placeName: "HAN", lat: 21.2, lon: 105.8)
        var x = PlanExtra(); x.type = .flight; x.endMillis = e.timeMillis + 2 * 3_600_000; x.leads = [180, 30]; x.confirmation = "SECRET1"
        var gone = PlanExtra(); gone.status = .cancelled
        let ics = Ics.buildPlan(PlanLogic.expand([e, PlanEvent(id: 5, title: "Cancelled", timeMillis: e.timeMillis)], extraOf: { $0 == 4 ? x : gone }, from: 0, to: Int64.max / 2), now: 0)
        XCTAssertTrue(ics.contains("SUMMARY:Flight\\, VN123")); XCTAssertTrue(ics.contains("CATEGORIES:Flight")); XCTAssertTrue(ics.contains("TRIGGER:-PT180M")); XCTAssertTrue(ics.contains("TRIGGER:-PT30M"))
        XCTAssertTrue(ics.contains("GEO:21.200000;105.800000")); XCTAssertFalse(ics.contains("Cancelled")); XCTAssertFalse(ics.contains("SECRET1"))
        XCTAssertEqual(ics.components(separatedBy: "BEGIN:VEVENT").count - 1, 1); XCTAssertEqual(ics.components(separatedBy: "BEGIN:VALARM").count - 1, 2)
    }
}
