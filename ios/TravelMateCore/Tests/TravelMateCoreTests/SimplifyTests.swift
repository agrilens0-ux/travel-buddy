import XCTest
@testable import TravelMateCore

/// Mirrors the Android HomeCardsTest / HomeDashboardTest additions of the simplification pass.
final class SimplifyTests: XCTestCase {
    typealias Card = HomeCards.Card

    func testDefaultShowsFiveCardsAndTheRestWaitUnderMoreOnHome() {
        XCTAssertEqual(HomeCards.decode("").map { $0.card }, Card.allCases)
        XCTAssertEqual(HomeCards.visible(""), [.trip, .shortcuts, .today, .ready, .safety])
        XCTAssertEqual(HomeCards.visible(nil).count, 5)
        XCTAssertEqual(HomeCards.more(nil).count, Card.allCases.count - 5)
        XCTAssertEqual(Set(HomeCards.visible("") + HomeCards.more("")), Set(Card.allCases))
    }

    func testASavedLayoutIsNeverChanged() {
        let old = Card.allCases.map { $0.key }.joined(separator: ",")
        XCTAssertEqual(HomeCards.visible(old), Card.allCases); XCTAssertTrue(HomeCards.more(old).isEmpty)
        XCTAssertTrue(HomeCards.visible("trip,shortcuts,safety").contains(.money))
        XCTAssertTrue(HomeCards.more("trip,-today").isEmpty)
        XCTAssertFalse(HomeCards.visible("trip,-today").contains(.today))
    }

    func testEditHomeCanBringAnyCardBack() {
        let saved = HomeCards.encode(HomeCards.setVisible(HomeCards.decode(nil), card: .money, visible: true))
        XCTAssertTrue(HomeCards.visible(saved).contains(.money)); XCTAssertEqual(HomeCards.decode(saved).count, Card.allCases.count)
    }

    func testNewCataloguePagesExist() {
        for k in ["compare", "weather", "trips", "newtrip", "languages", "backup", "expenses", "docs"] { XCTAssertNotNil(Shortcuts.find(k), k) }
        XCTAssertEqual(Shortcuts.find("compare")?.sub, "Compare"); XCTAssertEqual(Shortcuts.find("weather")?.sub, "Ready")
    }

    func testEveryPhaseSetHasEightRealDistinctTiles() {
        for m in TravelMode.allCases { for p in [TripPhase.before, .on, .after] {
            let d = Shortcuts.defaults(m, p)
            XCTAssertEqual(d.count, 8, "\(m) \(p)"); XCTAssertEqual(Set(d).count, d.count)
            XCTAssertTrue(d.allSatisfy { Shortcuts.find($0) != nil })
        } }
    }

    func testPhaseSetsFollowTheAudit() {
        XCTAssertEqual(Shortcuts.defaults(.holiday, .before), ["newtrip", "ready", "compare", "docs", "maps", "languages", "packing", "currency"])
        XCTAssertEqual(Shortcuts.defaults(.holiday, .on), ["speak", "camera", "back", "taxi", "expense", "currency", "food", "plan"])
        XCTAssertEqual(Shortcuts.defaults(.solo, .on, hasPlan: false).last, "maps")
        let biz = Shortcuts.defaults(.business, .on)
        XCTAssertTrue(biz.contains("docs") && biz.contains("meetings") && !biz.contains("food"))
        XCTAssertEqual(Shortcuts.defaults(.senior), Shortcuts.defaults(.senior, .on))
        XCTAssertEqual(Shortcuts.defaults(.family, .after), ["expenses", "group", "docs", "trips", "notes", "backup", "newtrip", "compare"])
        for m in TravelMode.allCases { XCTAssertTrue(Shortcuts.defaults(m, .on).contains("camera")) }
    }

    func testPhaseFollowsTheTripDates() {
        func d(_ y: Int, _ m: Int, _ dd: Int) -> Int64 { CDate.make(y, m, dd) }
        let today = d(2026, 12, 10)
        XCTAssertEqual(TripPhase.of(startDay: nil, endDay: nil, today: today), .before)
        XCTAssertEqual(TripPhase.of(startDay: d(2026, 12, 20), endDay: d(2026, 12, 25), today: today), .before)
        XCTAssertEqual(TripPhase.of(startDay: d(2026, 12, 11), endDay: d(2026, 12, 25), today: today), .on)
        XCTAssertEqual(TripPhase.of(startDay: d(2026, 12, 1), endDay: d(2026, 12, 25), today: today), .on)
        XCTAssertEqual(TripPhase.of(startDay: d(2026, 12, 1), endDay: d(2026, 12, 10), today: today), .on)
        XCTAssertEqual(TripPhase.of(startDay: d(2026, 12, 1), endDay: d(2026, 12, 9), today: today), .after)
    }

    func testCustomisedTilesAreKeptInEveryPhase() {
        for p in [TripPhase.before, .on, .after] { XCTAssertEqual(Shortcuts.current("maps,sos", .holiday, phase: p), ["maps", "sos"]) }
        XCTAssertEqual(Shortcuts.current("", .holiday, phase: .after), Shortcuts.defaults(.holiday, .after))
        XCTAssertEqual(Shortcuts.shown(nil, .solo, mostUsedFirst: false, counts: [:], phase: .before).map { $0.key }, Shortcuts.defaults(.solo, .before))
    }

    func testOneGoodFixIsEnough() {
        XCTAssertTrue(FixPolicy.settled(10)); XCTAssertTrue(FixPolicy.settled(150))
        XCTAssertFalse(FixPolicy.settled(nil)); XCTAssertFalse(FixPolicy.settled(800)); XCTAssertFalse(FixPolicy.settled(-1))
    }

    func testPlainWording() {
        XCTAssertEqual(Card.around.title, "Near me"); XCTAssertEqual(Card.mode.title, "Trip style")
    }
}
