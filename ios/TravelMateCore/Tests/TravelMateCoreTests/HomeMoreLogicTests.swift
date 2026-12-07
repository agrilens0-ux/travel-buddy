import XCTest
@testable import TravelMateCore

/// Mirrors the Android HomeCardsTest (the parts that do not need the Trip model) and MoreLogicTest.
final class HomeMoreLogicTests: XCTestCase {
    typealias Card = HomeCards.Card

    func testDefaultOrderKeepsEveryCardKnown() {
        let d = HomeCards.decode("")
        XCTAssertEqual(d.map { $0.card }, Card.allCases)   // visible/hidden defaults are in SimplifyTests
        XCTAssertEqual(Card.allCases.map { $0.key }, ["trip", "shortcuts", "today", "next", "money", "offline", "around", "ready", "safety", "mode", "month", "tips"])
    }

    func testSaveAndReadBackKeepsOrderAndHidden() {
        var e = HomeCards.decode(nil)
        e = HomeCards.move(e, index: 0, delta: 2)
        e = HomeCards.setVisible(e, card: .month, visible: false)
        XCTAssertEqual(HomeCards.decode(HomeCards.encode(e)), e)
        XCTAssertFalse(HomeCards.visible(HomeCards.encode(e)).contains(.month))
    }

    func testLockedCardsCannotBeHidden() {
        let e = HomeCards.setVisible(HomeCards.decode(nil), card: .safety, visible: false)
        XCTAssertTrue(e.first { $0.card == .safety }!.visible)
        XCTAssertTrue(HomeCards.visible("-safety,-shortcuts").contains(.safety))
        XCTAssertTrue(HomeCards.visible("-shortcuts").contains(.shortcuts))
    }

    func testUnknownDuplicatesAndNewCards() {
        let d = HomeCards.decode("next,bogus,next,-today")
        XCTAssertEqual(d.prefix(2).map { $0.card }, [.next, .today])
        XCTAssertFalse(d[1].visible)
        XCTAssertEqual(d.count, Card.allCases.count)
        XCTAssertTrue(d.dropFirst(2).allSatisfy { $0.visible })
    }

    func testMoveStaysInside() {
        let e = HomeCards.decode(nil)
        XCTAssertEqual(HomeCards.move(e, index: 0, delta: -1), e); XCTAssertEqual(HomeCards.move(e, index: e.count - 1, delta: 1), e)
        XCTAssertEqual(HomeCards.move(e, index: 1, delta: -1)[0].card, .shortcuts)
    }

    func testTripLines() {
        let s: Int64 = 20797, e: Int64 = 20803   // 2026-12-10 .. 2026-12-16
        XCTAssertEqual(HomeCards.tripLine(startDay: s, endDay: e, plannedDays: 0, today: 20799), "Day 3 of 7")
        XCTAssertEqual(HomeCards.tripLine(startDay: s, endDay: e, plannedDays: 0, today: 20788), "Starts in 9 days")
        XCTAssertEqual(HomeCards.tripLine(startDay: s, endDay: e, plannedDays: 0, today: 20796), "Starts tomorrow")
        XCTAssertEqual(HomeCards.tripLine(startDay: s, endDay: e, plannedDays: 0, today: 20806), "Ended 3 days ago")
        XCTAssertEqual(HomeCards.tripLine(startDay: s, endDay: e, plannedDays: 0, today: 20804), "Ended yesterday")
        XCTAssertEqual(HomeCards.tripLine(startDay: nil, endDay: nil, plannedDays: 5, today: 20788), "5 days planned")
        XCTAssertEqual(HomeCards.tripLine(startDay: nil, endDay: nil, plannedDays: 0, today: 20788), "No dates yet")
        XCTAssertEqual(HomeCards.readinessText(percent: 62, total: 8), "Ready 62%")
        XCTAssertEqual(HomeCards.readinessText(percent: 0, total: 0), "")
    }

    func testTimeAndDayText() {
        let utc = TimeZone(identifier: "UTC")!, tokyo = TimeZone(identifier: "Asia/Tokyo")!
        let t: Int64 = (20799 * 86400 + 10 * 3600) * 1000   // 2026-12-12 10:00 UTC
        XCTAssertEqual(HomeCards.timeText(t, zone: utc, h24: true), "10:00")
        XCTAssertEqual(HomeCards.timeText(t, zone: tokyo, h24: true), "19:00")
        XCTAssertEqual(HomeCards.timeText(t + 9 * 3600_000 - 3600_000, zone: utc, h24: false), "6:00 PM")
        XCTAssertEqual(HomeCards.dayText(t, today: 20799, zone: utc), "Today")
        XCTAssertEqual(HomeCards.dayText(t, today: 20798, zone: utc), "Tomorrow")
        XCTAssertEqual(HomeCards.dayText(t, today: 20790, zone: utc), "Sat 12 Dec")
    }

    func testWeatherLineFromCache() {
        let days = [WeatherDay(date: "2026-12-11", maxC: 20, minC: 15, rainMm: 0, rainChance: 0, code: 0), WeatherDay(date: "2026-12-12", maxC: 31.4, minC: 24.2, rainMm: 5, rainChance: 70, code: 63)]
        XCTAssertEqual(HomeCards.weatherLine(days, todayIso: "2026-12-12", ageHours: 2), "Rain, 24 to 31 °C, rain 70%")
        XCTAssertEqual(HomeCards.weatherLine(days, todayIso: "2026-12-10", ageHours: 49), "Clear sky, 15 to 20 °C (saved 2 days ago)")
        XCTAssertEqual(HomeCards.weatherLine([], todayIso: "2026-12-10", ageHours: 0), "")
    }

    func testMoneyLines() {
        XCTAssertEqual(HomeCards.moneyLine(spentToday: 45, spentTrip: 300, budget: 0, home: "EUR"), "Spent today 45.00 EUR")
        XCTAssertEqual(HomeCards.moneyLine(spentToday: 45, spentTrip: 300, budget: 1000, home: "EUR"), "Spent today 45.00 EUR · 700.00 EUR left of 1,000.00 EUR")
        XCTAssertTrue(HomeCards.moneyLine(spentToday: 0, spentTrip: 1200, budget: 1000, home: "EUR").contains("200.00 EUR over"))
        XCTAssertNil(HomeCards.budgetFraction(spentTrip: 5, budget: 0)); XCTAssertEqual(HomeCards.budgetFraction(spentTrip: 2000, budget: 1000)!, 1)
    }

    // ---- More logic ----

    func testSizeFormatting() {
        XCTAssertEqual(OfflineLogic.size(0), "0 KB"); XCTAssertEqual(OfflineLogic.size(-5), "0 KB")
        XCTAssertEqual(OfflineLogic.size(1500), "1 KB"); XCTAssertEqual(OfflineLogic.size(1_048_576), "1.0 MB")
        XCTAssertEqual(OfflineLogic.size(3_670_016), "3.5 MB"); XCTAssertEqual(OfflineLogic.size(1_610_612_736), "1.50 GB")
    }

    func testTotalsAndFractions() {
        let items = [OfflineLogic.Item(kind: .map, key: "a", title: "A", detail: "", bytes: 100), OfflineLogic.Item(kind: .language, key: "hi", title: "Hindi", detail: "", bytes: 50), OfflineLogic.Item(kind: .logos, key: "l", title: "L", detail: "", bytes: -9)]
        XCTAssertEqual(OfflineLogic.total(items), 150)
        XCTAssertEqual(OfflineLogic.share(100, 4), 25); XCTAssertEqual(OfflineLogic.share(100, 0), 0)
        XCTAssertEqual(OfflineLogic.usedFraction(usedBytes: 0, freeBytes: 0), 0, accuracy: 0.0001); XCTAssertEqual(OfflineLogic.usedFraction(usedBytes: 1, freeBytes: 3), 0.25, accuracy: 0.0001)
        XCTAssertEqual(OfflineLogic.summary(usedBytes: 1_048_576, freeBytes: 2_097_152), "1.0 MB used for offline use. 2.0 MB free on this phone.")
    }

    func testWifiOnlyBlocksMobileData() {
        XCTAssertNil(OfflineLogic.blockedReason(wifiOnly: true, online: true, unmetered: true))
        XCTAssertNotNil(OfflineLogic.blockedReason(wifiOnly: true, online: true, unmetered: false))
        XCTAssertNil(OfflineLogic.blockedReason(wifiOnly: false, online: true, unmetered: false))
        XCTAssertNotNil(OfflineLogic.blockedReason(wifiOnly: false, online: false, unmetered: false))
    }

    func testSuggestionsForATrip() {
        let s = OfflineLogic.suggestions(countryIso: "VN", haveLanguages: [], areaCountries: [], whisperReady: false, whisperMb: 183)
        XCTAssertEqual(s.map { $0.action }, [.downloadLanguage, .openMaps, .downloadWhisper])
        XCTAssertEqual(s[0].code, "vi")
        XCTAssertTrue(OfflineLogic.suggestions(countryIso: "vn", haveLanguages: ["vi"], areaCountries: ["Vietnam"], whisperReady: true, whisperMb: 183).isEmpty)
        XCTAssertTrue(OfflineLogic.suggestions(countryIso: "vn", haveLanguages: ["vi"], areaCountries: ["VN"], whisperReady: true, whisperMb: 0).isEmpty)
        XCTAssertEqual(OfflineLogic.suggestions(countryIso: "gb", haveLanguages: [], areaCountries: [], whisperReady: false, whisperMb: 0).map { $0.action }, [.openMaps])
        XCTAssertTrue(OfflineLogic.suggestions(countryIso: "", haveLanguages: [], areaCountries: [], whisperReady: false, whisperMb: 100).isEmpty)
    }

    func testEveryDeleteWarningSaysWhatStops() {
        for k in OfflineLogic.Kind.allCases { XCTAssertTrue(OfflineLogic.deleteWarning(k, "X").count > 40) }
        XCTAssertTrue(OfflineLogic.deleteWarning(.language, "Hindi").contains("Hindi"))
    }

    func testDiagnosticsHaveNoPersonalData() {
        let t = Diagnostics.build(appVersion: "0.18.0", versionCode: 28, phoneModel: "Google Pixel 8", osVersion: "14", sdk: 34, usedBytes: 5_000_000, freeBytes: 9_000_000_000,
                                  parts: [("Language packs", 4_000_000), ("Your data", 1_000_000), ("Other", 0)], exitReport: "", crashFirstLine: nil)
        XCTAssertTrue(t.contains("0.18.0") && t.contains("code 28") && t.contains("Google Pixel 8") && t.contains("Android: 14 (API 34)"))
        XCTAssertTrue(t.contains("Language packs: 3.8 MB")); XCTAssertFalse(t.contains("Other:"))
        XCTAssertTrue(t.contains("nothing unusual recorded")); XCTAssertTrue(t.contains("No personal data"))
        let c = Diagnostics.build(appVersion: "1", versionCode: 1, phoneModel: "m", osVersion: "14", sdk: 34, usedBytes: 0, freeBytes: 0, parts: [], exitReport: "Android's record of why Travel Buddy stopped:\n• Tue: the app crashed", crashFirstLine: "java.lang.IllegalStateException: boom")
        XCTAssertTrue(c.contains("boom") && c.contains("the app crashed"))
        let i = Diagnostics.build(appVersion: "1", versionCode: 1, phoneModel: "iPhone15,2", osName: "iOS", osVersion: "17.2", usedBytes: 0, freeBytes: 0, parts: [], exitReport: "", crashFirstLine: nil)
        XCTAssertTrue(i.contains("iOS: 17.2\n"))
    }

    func testHelpTextParsing() {
        let b = HelpDoc.parse("# Title\nintro line\nmore **bold** text\n\n## Part\n- one\n1. two\n| a | b |\n|---|---|\n| c | d |\n> a note\n")
        XCTAssertEqual(b[0], .h1("Title"))
        XCTAssertEqual(b[1], .para("intro line more bold text"))
        XCTAssertEqual(b[2], .h2("Part"))
        XCTAssertEqual(b[3], .bullet("one")); XCTAssertEqual(b[4], .bullet("1. two"))
        XCTAssertEqual(b[5], .bullet("a  ·  b")); XCTAssertEqual(b[6], .bullet("c  ·  d"))
        XCTAssertEqual(b[7], .para("a note"))
    }

    func testPlaceholdersAreShownHonestly() {
        let raw = "Made by **[OWNER NAME]**. Contact: [CONTACT EMAIL]."
        XCTAssertTrue(HelpDoc.hasPlaceholders(raw))
        let shown = HelpDoc.fillPlaceholders(raw)
        XCTAssertFalse(shown.contains("[OWNER NAME]") || shown.contains("[CONTACT EMAIL]")); XCTAssertTrue(shown.contains("to be filled in by the owner"))
        XCTAssertFalse(HelpDoc.hasPlaceholders(shown))
    }

    func testBundledLegalTextsMatchTheDocs() throws {
        var root = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { root.deleteLastPathComponent() }
        func read(_ p: String) throws -> String { try String(contentsOf: root.appendingPathComponent(p), encoding: .utf8).replacingOccurrences(of: "\r\n", with: "\n") }
        for (asset, doc) in [("privacy.md", "PRIVACY-POLICY.md"), ("terms.md", "TERMS.md"), ("credits.md", "CREDITS.md")] {
            XCTAssertEqual(try read("docs/\(doc)"), try read("app/src/main/assets/help/\(asset)"), asset)
        }
        XCTAssertTrue(try read("app/src/main/assets/help/howto.md").contains("Offline Center"))
    }
}
