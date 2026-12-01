import XCTest
@testable import TravelMateCore

/// Port of Android TripModelTest cases: the Trip core, its JSON, links, readiness list and the store.
final class TripsTests: XCTestCase {
    private func d(_ y: Int, _ m: Int, _ day: Int) -> Int64 { ExpiryLogic.epochDay(year: y, month: m, day: day)! }
    private let utc = TimeZone(identifier: "UTC")!
    private func trip(_ id: String = "t1", start: Int64? = nil, end: Int64? = nil, archived: Bool = false, created: Int64 = 0) -> Trip {
        Trip(id: id, name: "Vietnam", startDay: start, endDay: end, archived: archived, createdAt: created, tz: "UTC")
    }

    func testDaysAndDatesAndStatus() {
        let t = trip(start: d(2026, 12, 10), end: d(2026, 12, 16))
        XCTAssertEqual(t.dayCount, 7); XCTAssertTrue(t.hasDates)
        XCTAssertEqual(TripMath.dayList(t).first, TripDay(number: 1, date: d(2026, 12, 10)))
        XCTAssertEqual(TripMath.currentDay(t, today: d(2026, 12, 11)), 2); XCTAssertNil(TripMath.currentDay(t, today: d(2026, 12, 9)))
        XCTAssertEqual(TripMath.statusText(t, today: d(2026, 12, 1)), "Starts in 9 days")
        XCTAssertEqual(TripMath.statusText(t, today: d(2026, 12, 9)), "Starts tomorrow")
        XCTAssertEqual(TripMath.statusText(t, today: d(2026, 12, 11)), "Day 2 of 7")
        XCTAssertEqual(TripMath.statusText(t, today: d(2026, 12, 17)), "Ended")
        XCTAssertEqual(TripMath.statusText(trip(), today: 0), "No dates yet")
        XCTAssertEqual(TripMath.rangeText(t), "10 - 16 December 2026")
        XCTAssertEqual(TripMath.rangeText(trip(start: d(2026, 12, 28), end: d(2027, 1, 3))), "28 Dec 2026 - 3 Jan 2027")
        XCTAssertEqual(TripMath.rangeText(trip(start: d(2026, 11, 28), end: d(2026, 12, 3))), "28 Nov - 3 Dec 2026")
        var p = trip(); p.plannedDays = 5; XCTAssertEqual(p.dayCount, 5); XCTAssertEqual(TripMath.rangeText(p), "5 days, dates not set")
    }

    func testSectionsSortingAndActive() {
        let today = d(2026, 12, 11)
        let running = trip("a", start: d(2026, 12, 10), end: d(2026, 12, 16))
        let soon = trip("b", start: d(2026, 12, 20), end: d(2026, 12, 22))
        let later = trip("c", start: d(2027, 2, 1), end: d(2027, 2, 3))
        let past = trip("d", start: d(2026, 5, 1), end: d(2026, 5, 3))
        let arch = trip("e", start: d(2026, 12, 12), end: d(2026, 12, 13), archived: true)
        XCTAssertEqual(TripMath.sorted([past, later, arch, soon, running], today: today).map { $0.id }, ["a", "b", "c", "d", "e"])
        XCTAssertEqual(TripMath.defaultActive([past, later, arch, soon], today: today)?.id, "b")
        XCTAssertEqual(TripMath.effectiveActive([running, soon], activeId: "b", today: today)?.id, "b")
        XCTAssertEqual(TripMath.effectiveActive([running, arch], activeId: "e", today: today)?.id, "a")
        XCTAssertNil(TripMath.defaultActive([past, arch], today: today))
    }

    func testJsonRoundTripAndAndroidShape() {
        let t = Trip(id: "tabc", name: "Goa", country: "in", cities: ["Panaji"], startDay: d(2027, 1, 2), endDay: d(2027, 1, 5), travellers: ["Asha", "Raj"], adults: 2, children: 1, purpose: .family,
                     hotelPinId: 7, createdAt: 5, updatedAt: 6, source: .imported, notes: "n", ledger: "Goa", fileId: "f1", tz: "Asia/Kolkata", ownedEvents: [1, 2])
        XCTAssertEqual(TripMath.listFromJson(TripMath.listToJson([t])), [t])
        let android = #"[{"id":"t1","name":"","start":"2026-12-10","end":null,"days":3,"hotel":null,"file":null,"purpose":"BUSINESS","adults":150}]"#
        let r = TripMath.listFromJson(android)
        XCTAssertEqual(r.first?.name, "My trip"); XCTAssertEqual(r.first?.startDay, d(2026, 12, 10)); XCTAssertEqual(r.first?.purpose, .business); XCTAssertEqual(r.first?.adults, 99)
        XCTAssertFalse(r.first!.hasDates)
        XCTAssertEqual(TripMath.listFromJson("not json"), [])
    }

    func testEventsLinkedAndByDate() {
        let t = trip("t1", start: d(2026, 12, 10), end: d(2026, 12, 11))
        let inside = PlanEvent(id: 1, title: "in", timeMillis: TripMath.startOfDay(d(2026, 12, 10), utc) + 3_600_000)
        let outside = PlanEvent(id: 2, title: "out", timeMillis: TripMath.startOfDay(d(2026, 12, 12), utc) + 1000)
        let linkedOut = PlanEvent(id: 3, title: "linked", timeMillis: TripMath.startOfDay(d(2026, 12, 20), utc))
        let other = PlanEvent(id: 4, title: "other", timeMillis: TripMath.startOfDay(d(2026, 12, 11), utc) + 1000)
        let links = TripLinks().with(.event, 3, "t1").with(.event, 4, "t2")
        XCTAssertEqual(TripMath.eventsFor(t, [outside, other, linkedOut, inside], links).map { $0.id }, [1, 3])
        XCTAssertEqual(TripMath.eventsOnDay([inside, outside], day: d(2026, 12, 10), zone: utc).map { $0.id }, [1])
        let last = PlanEvent(id: 5, title: "late", timeMillis: TripMath.startOfDay(d(2026, 12, 12), utc) - 1)
        XCTAssertEqual(TripMath.eventsFor(t, [last], TripLinks()).count, 1)
    }

    func testDocumentsAndPackingLinks() {
        let t = trip("t1")
        let docs = [DocumentItem(id: 1, type: "Passport", title: "P"), DocumentItem(id: 2, type: "Visa", title: "V"), DocumentItem(id: 3, type: "Ticket", title: "T"), DocumentItem(id: 4, type: "Other", title: "x", deletedAt: 9)]
        let links = TripLinks().with(.doc, 2, "t1").with(.doc, 3, "t2")
        XCTAssertEqual(TripMath.documentsFor(t, docs, links).map { $0.id }, [1, 2])
        let items = [PackingItem(id: 1, kind: "pack", category: "c", text: "a"), PackingItem(id: 2, kind: "pack", category: "c", text: "b"), PackingItem(id: 3, kind: "home", category: "c", text: "h")]
        let pl = TripLinks().with(.pack, 2, "t2")
        XCTAssertEqual(TripMath.packingFor(t, items, pl, activeId: "t1").map { $0.id }, [1])
        XCTAssertEqual(TripMath.packingFor(t, items, pl, activeId: "t9").map { $0.id }, [])
    }

    func testLinksJson() {
        let l = TripLinks().with(.event, 5, "t1").with(.note, 9, "t1").with(.doc, 2, "t2")
        XCTAssertEqual(l.idsOf(.event, "t1"), [5]); XCTAssertEqual(l.withoutTrip("t1").size, 1)
        XCTAssertEqual(TripLinks.fromJson(l.toJson()), l); XCTAssertEqual(TripLinks.fromJson("garbage").size, 0)
        XCTAssertNil(l.without(.event, 5).tripOf(.event, 5))
    }

    func testLedgerNameIsUniquePerTrip() {
        let t = trip(); XCTAssertEqual(TripMath.ledgerName(t, otherTripLedgers: []), "Vietnam")
        XCTAssertEqual(TripMath.ledgerName(t, otherTripLedgers: ["vietnam"]), "Vietnam 2")
        XCTAssertEqual(TripMath.ledgerName(t, otherTripLedgers: ["Vietnam", "Vietnam 2"]), "Vietnam 3")
        var p = t; p.name = "Personal"; XCTAssertEqual(TripMath.ledgerName(p, otherTripLedgers: []), "Personal 2")
    }

    func testDuplicateProblemAndNames() {
        var t = trip("t1", start: d(2026, 12, 10), end: d(2026, 12, 12)); t.ledger = "L"; t.ownedEvents = [1]; t.fileId = "f"; t.archived = true
        let c = TripMath.duplicate(t, newId: "t2", now: 9, shiftDays: 7)
        XCTAssertEqual(c.name, "Vietnam (copy)"); XCTAssertEqual(c.startDay, d(2026, 12, 17)); XCTAssertEqual(c.ledger, ""); XCTAssertTrue(c.ownedEvents.isEmpty); XCTAssertNil(c.fileId); XCTAssertFalse(c.archived)
        XCTAssertEqual(TripMath.problem(name: " ", start: nil, end: nil), "Give the trip a name.")
        XCTAssertEqual(TripMath.problem(name: "x", start: 1, end: nil), "Set both the first and the last day, or neither.")
        XCTAssertEqual(TripMath.problem(name: "x", start: 5, end: 4), "The last day is before the first day.")
        XCTAssertEqual(TripMath.problem(name: "x", start: 0, end: 400), "A trip can be at most a year long.")
        XCTAssertNil(TripMath.problem(name: "x", start: 0, end: 365))
        XCTAssertEqual(TripMath.namesFromText("Asha, raj\nASHA,, Mina"), ["Asha", "raj", "Mina"])
    }

    func testNextActivity() {
        let now: Int64 = TripMath.startOfDay(d(2026, 12, 10), utc) + 9 * 3_600_000
        let e1 = PlanEvent(id: 1, title: "old", timeMillis: now - 31 * 60_000), e2 = PlanEvent(id: 2, title: "soon", timeMillis: now + 20 * 60_000), e3 = PlanEvent(id: 3, title: "later", timeMillis: now + 3 * 86_400_000)
        let n = TripMath.nextActivity([e3, e1, e2], nowMillis: now, zone: utc)
        XCTAssertEqual(n?.event.id, 2); XCTAssertEqual(n?.whenText, "In 20 min")
        XCTAssertEqual(TripMath.nextActivity([e3], nowMillis: now, zone: utc)?.whenText, "In 3 days")
        XCTAssertNil(TripMath.nextActivity([e1], nowMillis: now, zone: utc))
    }

    func testReadinessPluggable() {
        TripReadiness.clearRegistered(); defer { TripReadiness.clearRegistered() }
        let ctx = ReadinessContext(trip: trip(), today: 0, input: nil)
        XCTAssertEqual(TripReadiness.run(ctx).count, 0)
        TripReadiness.register { _ in [ReadyCheck(key: "a", title: "A", ok: true), ReadyCheck(key: "b", title: "B", ok: false)] }
        TripReadiness.register { _ in [ReadyCheck(key: "a", title: "A again", ok: false)] }
        let r = TripReadiness.run(ctx); XCTAssertEqual(r.count, 2)
        let s = TripReadiness.summary(r); XCTAssertEqual(s.done, 1); XCTAssertEqual(s.total, 2); XCTAssertEqual(s.percent, 50)
        let input = ReadinessInput(needsLanguage: false, languageReady: false, speechApplicable: false, speechReady: false, mapSaved: true, currencyNeeded: false, ratesAgeDays: nil, passportDaysLeft: 400, contacts: 1, backupDaysAgo: 1, notificationsOn: true)
        XCTAssertEqual(TripReadiness.run(ReadinessContext(trip: trip(), today: 0, input: input)).count, 10)
        TripReadiness.useLegacy = false
        XCTAssertEqual(TripReadiness.run(ReadinessContext(trip: trip(), today: 0, input: input)).count, 2)
    }

    func testStoreActiveLinksAndDelete() {
        let s = TripStore(MemoryKeyValue()); let today = d(2026, 12, 1)
        XCTAssertNil(s.active(today: today))
        s.put(trip("a", start: d(2026, 12, 10), end: d(2026, 12, 12))); s.put(trip("b", start: d(2026, 12, 5), end: d(2026, 12, 6)))
        XCTAssertEqual(s.active(today: today)?.id, "b")
        s.activeId = "a"; XCTAssertEqual(s.active(today: today)?.id, "a")
        s.link(.event, 1, "a"); s.link(.doc, 2, "b")
        var edited = s.get("a")!; edited.name = "Renamed"; s.put(edited)
        XCTAssertEqual(s.list().count, 2); XCTAssertEqual(s.get("a")?.name, "Renamed")
        s.delete("a")
        XCTAssertEqual(s.list().map { $0.id }, ["b"]); XCTAssertNil(s.activeId); XCTAssertEqual(s.links().size, 1)
        XCTAssertTrue(s.newId().hasPrefix("t")); XCTAssertEqual(s.newId().count, 13)
    }

    func testFileStoreAndBackupSettingsPart() throws {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("tm-trips-\(UUID().uuidString).json")
        defer { try? FileManager.default.removeItem(at: url) }
        let kv = FileKeyValue(url: url); let s = TripStore(kv); s.put(trip("a")); s.activeId = "a"
        XCTAssertEqual(TripStore(FileKeyValue(url: url)).list().map { $0.id }, ["a"])
        var f = BackupFile(); f.setSettingsPart(BackupFile.tripsSettingsFile, kv.all())
        let again = try BackupFile.parse(try f.toJSON())
        let part = again.settingsPart("tm_trips", keys: BackupFile.tripKeys)
        XCTAssertEqual(part["active"], "a"); XCTAssertEqual(TripMath.listFromJson(part["trips"]).first?.id, "a")
        XCTAssertTrue(again.settingsPart("tm_plan", keys: BackupFile.planKeys).isEmpty)
        kv.erase(); XCTAssertEqual(FileKeyValue(url: url).all().count, 0)
    }
}
