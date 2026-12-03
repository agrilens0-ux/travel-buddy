import XCTest
@testable import TravelMateCore

/// Port of the pure parts of Android's TripReadyPackTest: PackPlan, PickupLayout, HotelBack.
final class TripReadyPackTests: XCTestCase {
    private func d(_ y: Int, _ m: Int, _ day: Int) -> Int64 { ExpiryLogic.epochDay(year: y, month: m, day: day)! }

    func testSuggestionsGrowWithTheTripButStopAtSeven() {
        let long = PackPlan.suggest(country: "vn", days: 14, purpose: .leisure, adults: 1, children: 0, forecast: [])
        XCTAssertEqual(long.first { $0.text == "Tops or T-shirts" }?.qty, 7)
        XCTAssertEqual(long.first { $0.text == "Underwear" }?.qty, 8)
        let short = PackPlan.suggest(country: "vn", days: 3, purpose: .leisure, adults: 1, children: 0, forecast: [])
        XCTAssertEqual(short.first { $0.text == "Tops or T-shirts" }?.qty, 3); XCTAssertEqual(short.first { $0.text == "Trousers or skirts" }?.qty, 2)
        XCTAssertEqual(short.first { $0.text == "Power bank" }?.bag, .cabin)
        XCTAssertEqual(Set(short.map { $0.text.lowercased() }).count, short.count)
    }

    func testPurposeAndChildrenChangeTheList() {
        let biz = PackPlan.suggest(country: "", days: 4, purpose: .business, adults: 1, children: 0, forecast: [])
        XCTAssertTrue(biz.contains { $0.text == "Laptop and charger" }); XCTAssertEqual(biz.first { $0.text == "Formal shirts or blouses" }?.qty, 2)
        let fam = PackPlan.suggest(country: "", days: 4, purpose: .family, adults: 2, children: 2, forecast: [])
        XCTAssertEqual(fam.first { $0.text == "Spare clothes for the children" }?.qty, 4); XCTAssertEqual(fam.first { $0.text == "Reusable water bottle" }?.qty, 4)
        XCTAssertFalse(PackPlan.suggest(country: "", days: 4, purpose: .leisure, adults: 1, children: 0, forecast: []).contains { $0.group == PackPlan.gKids })
    }

    func testWeightsLimitsAndMetaRoundTrip() {
        let t = PackPlan.totals([PackMeta(qty: 3, weightG: 100, bag: .cabin), PackMeta(qty: 1, weightG: 900, bag: .checked), PackMeta(qty: 2, weightG: 0, bag: .checked)])
        XCTAssertEqual(t.cabinG, 300); XCTAssertEqual(t.checkedG, 900); XCTAssertEqual(t.unweighed, 1); XCTAssertEqual(t.totalG, 1200)
        XCTAssertEqual(PackPlan.kg(850), "850 g"); XCTAssertEqual(PackPlan.kg(2400), "2.4 kg")
        XCTAssertEqual(PackPlan.limitText(totalG: 7000, limitKg: 7), "0 g under your 7 kg limit")
        XCTAssertEqual(PackPlan.limitText(totalG: 8500, limitKg: 7.5), "1.0 kg OVER your 7.5 kg limit")
        XCTAssertNil(PackPlan.limitText(totalG: 1, limitKg: nil))
        let m = ["t1|pack|socks": PackMeta(qty: 4, weightG: 50, bag: .cabin, remindAt: 99)]
        XCTAssertEqual(PackPlan.decodeMeta(PackPlan.encodeMeta(m)), m)
        XCTAssertEqual(PackPlan.metaKey("t1", "pack", "  Socks "), "t1|pack|socks")
        XCTAssertEqual(PackPlan.decodeMeta("[]"), [:])
    }

    func testTemplatesAndTasks() {
        let tpl = PackTemplate(name: "Beach", items: [TemplateItem(group: "Clothing", text: "Hat", qty: 2), TemplateItem(group: "Clothing", text: "Socks")])
        XCTAssertNil(PackPlan.saveTemplate([], PackTemplate(name: " ", items: tpl.items))); XCTAssertNil(PackPlan.saveTemplate([], PackTemplate(name: "x", items: [])))
        let l = PackPlan.saveTemplate([tpl], PackTemplate(name: "beach", items: [TemplateItem(group: "g", text: "Towel")]))!
        XCTAssertEqual(l.count, 1); XCTAssertEqual(l[0].items.map { $0.text }, ["Towel"])
        XCTAssertEqual(PackPlan.decodeTemplates(PackPlan.encodeTemplates([tpl])), [tpl])
        XCTAssertEqual(PackPlan.templateAdds(tpl, haveTexts: [" socks"]).map { $0.text }, ["Hat"])
        XCTAssertEqual(PackPlan.beforeYouLeave(.leisure).count, 9); XCTAssertEqual(PackPlan.beforeYouLeave(.business).count, 11)
    }

    func testReminderIsNineInTheMorningInTheTripZone() {
        let utc = TimeZone(identifier: "UTC")!
        var trip = Trip(id: "t", name: "x", startDay: d(2026, 12, 10), endDay: d(2026, 12, 12)); trip.tz = "UTC"
        let at = PackPlan.reminderAt(trip, daysBefore: 3, nowMillis: 0)
        XCTAssertEqual(at, TripMath.startOfDay(d(2026, 12, 7), utc) + 9 * 3_600_000)
        XCTAssertNil(PackPlan.reminderAt(trip, daysBefore: 3, nowMillis: at!))                 // already passed
        XCTAssertNil(PackPlan.reminderAt(Trip(id: "n", name: "n"), daysBefore: 1, nowMillis: 0))
        XCTAssertTrue(PackPlan.canRemind(trip, today: d(2026, 12, 1))); XCTAssertFalse(PackPlan.canRemind(trip, today: d(2026, 12, 10)))
    }

    func testPickupSizesFitAndSettingsRoundTrip() {
        let t = PickupText(welcome: "Welcome", name: "Mr Ramanathan Venkataraghavan", company: "Hanoi Silk Co", subtitle: "Driver: Minh")
        let portrait = PickupLayout.sizes(t, hasLogo: false, size: .auto, widthDp: 360, heightDp: 600)
        XCTAssertGreaterThan(portrait.name, portrait.company); XCTAssertGreaterThanOrEqual(portrait.name, 12); XCTAssertEqual(portrait.logoDp, 0)
        let small = PickupLayout.sizes(t, hasLogo: false, size: .small, widthDp: 360, heightDp: 600)
        XCTAssertLessThan(small.name, portrait.name)
        XCTAssertGreaterThan(PickupLayout.sizes(t, hasLogo: true, size: .auto, widthDp: 360, heightDp: 600).logoDp, 0)
        XCTAssertGreaterThan(PickupLayout.linesNeeded("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", widthDp: 100, sp: 20), 1)
        XCTAssertEqual(PickupLayout.fitSp("", widthDp: 100, heightDp: 100, maxSp: 50), 12)
        XCTAssertEqual(PickupLayout.defaultName(travellers: [" ", " Asha "], profileName: "Me"), "Asha"); XCTAssertEqual(PickupLayout.defaultName(travellers: [], profileName: " Me "), "Me")
        var s = PickupSettings(text: t, size: .medium, white: false, langCode: "vi", hasLogo: true, maxBrightness: false); s.text.welcomeT = "Chao mung"
        XCTAssertEqual(PickupSettings.fromJson(PickupSettings.toJson(s)), s)
        XCTAssertTrue(PickupLayout.bilingual(s.text)); XCTAssertFalse(PickupLayout.bilingual(t))
        XCTAssertEqual(PickupSettings.decodeAll(PickupSettings.encodeAll(["t1": "{}"])), ["t1": "{}"])
    }

    func testHotelBackTexts() {
        XCTAssertTrue(HotelBack.mapStatus(areaSaved: true, placesOnly: false).hasPrefix("Offline MAP: available"))
        XCTAssertTrue(HotelBack.mapStatus(areaSaved: false, placesOnly: true).contains("only the list of places"))
        XCTAssertTrue(HotelBack.mapStatus(areaSaved: false, placesOnly: false).contains("not saved"))
        XCTAssertTrue(HotelBack.navStatus.hasPrefix("Offline TURN-BY-TURN: not available"))
        XCTAssertEqual(HotelBack.distanceText(meters: 10, ageMinutes: 0), "You are at the hotel.")
        XCTAssertEqual(HotelBack.distanceText(meters: 1234, ageMinutes: 5), "About 1.2 km in a straight line, from your last known position (5 min old). This is an estimate: the walking or driving route is longer.")
        XCTAssertEqual(HotelBack.distanceText(meters: 400, ageMinutes: nil), "About 400 m in a straight line. This is an estimate: the walking or driving route is longer.")
        XCTAssertEqual(HotelBack.dialable(" +84 (24) 123-456 "), "+8424123456")
        XCTAssertEqual(HotelBack.shareText(name: "Sun", local: "", english: "1 Main", phone: "123", at: nil), "Sun\n1 Main\nPhone: 123")
        XCTAssertEqual(HotelBack.decodeLocal(HotelBack.encodeLocal(["t1": HotelLocal(text: "So 1 Pho", source: .translated), "t2": HotelLocal()])), ["t1": HotelLocal(text: "So 1 Pho", source: .translated)])
        XCTAssertEqual(HotelBack.localLanguage("vn"), "vi")
    }
}
