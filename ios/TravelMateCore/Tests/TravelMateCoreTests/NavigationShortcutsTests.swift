import XCTest
@testable import TravelMateCore

/// The same cases as Android's NavLayoutTest, ShortcutsTest, HomePlanTest and LeaveByTest, for the Swift ports.
final class NavigationShortcutsTests: XCTestCase {
    func testFiveTabsAndShortSecondLevel() {
        XCTAssertEqual(NavData.tabNames, ["Home", "Translate", "Explore", "Trip", "Money"])
        for t in NavData.tabNames { XCTAssertLessThanOrEqual(NavData.subsOf(t).count, 5) }
        XCTAssertEqual(NavData.translateSubs, ["Speak", "Talk", "Type", "Camera"])
        XCTAssertEqual(NavData.exploreSubs, ["Maps", "Nearby", "Places", "Guide", "Planner"])
        XCTAssertEqual(NavData.moneySubs, ["Expenses", "Group", "Currency", "Insights"])
        for s in NavData.tabNames.flatMap({ NavData.subsOf($0) }) { XCTAssertLessThanOrEqual(NavData.tabLabel(s).count, 10) }
    }

    func testMenuAndTripListHaveNoDuplicates() {
        XCTAssertEqual(MoreMenuData.sections.map { $0.0 }, ["Me", "Safety and backup", "Offline Center", "Settings", "Help and support"])
        let subs = MoreMenuData.sections.flatMap { $0.1 }.map { $0.sub }
        XCTAssertEqual(subs.count, Set(subs).count)
        for p in ["Offline", "AllSettings", "Help", "HelpHowTo", "HelpPrivacy", "HelpTerms", "HelpAbout", "HelpCredits", "HelpReport"] {
            XCTAssertTrue(MoreMenuData.subs.contains(p), p); XCTAssertEqual(NavData.resolve("More", p), .page(p, nil))
            XCTAssertNotEqual(NavData.pageTitle(p), p)
        }
        XCTAssertTrue(MoreMenuData.subPages.allSatisfy { sp in !subs.contains(sp.0) })
        let hub = (TripHubData.items + TripHubData.business).map { $0.sub }
        XCTAssertTrue(subs.allSatisfy { !hub.contains($0) })
        XCTAssertEqual(Set(NavData.tripPages.filter { $0 != "Back" }), Set(hub))
    }

    func testEveryOldLinkStillLands() {
        let old: [(String, String)] = [
            ("Money", "Expenses"), ("Money", "Group"), ("More", "Expenses"), ("More", "Currency"), ("Money", "Insights"),
            ("Translate", "Speak"), ("Translate", "Talk"), ("Translate", "Type"), ("Translate", "Chat"), ("Translate", "Camera"), ("Translate", "Phrases"), ("Translate", "Languages"),
            ("AI", "Assistant"), ("AI", "Guide"), ("AI", "Planner"), ("AI", "Destinations"), ("AI", "Seasons"), ("AI", "Trips"),
            ("Trip", "Maps"), ("Trip", "Nearby"), ("Trip", "Back"), ("Trip", "Taxi"), ("Trip", "Plan"), ("Trip", "Meetings"), ("Trip", "Clients"),
            ("Trip", "Docs"), ("Trip", "Ready"), ("Trip", "Packing"), ("Trip", "Essentials"), ("Trip", "Time"), ("Trip", "Intel"),
            ("More", "Notes"), ("More", "Languages"), ("More", "Essentials"), ("More", "Time"), ("More", "Intel"), ("More", "Travels"),
            ("More", "PickupCard"), ("More", "SOS"), ("More", "Safety"), ("More", "Vault"), ("More", "Privacy"), ("More", "Settings"),
            ("More", "MyDetails"), ("More", "Menu"), ("More", "Docs"), ("More", "Ready"), ("More", "Packing"),
        ]
        for (g, s) in old { XCTAssertNotEqual(NavData.resolve(g, s), .tab("Home", "Home"), "\(g)/\(s)") }
        XCTAssertEqual(NavData.resolve("Home", "Search"), .search)
        XCTAssertEqual(NavData.resolve("Home", "Home"), .tab("Home", "Home"))
        for m in TravelMode.allCases { for t in m.tiles { XCTAssertNotEqual(NavData.resolve(t.group, t.sub), .tab("Home", "Home"), t.label) } }
        for s in Shortcuts.all { XCTAssertNotEqual(NavData.resolve(s.group, s.sub), .tab("Home", "Home"), s.key) }
    }

    func testMovedPagesAndFallbacks() {
        XCTAssertEqual(NavData.resolve("Translate", "Phrases"), .tab("Translate", "Type"))
        XCTAssertEqual(NavData.resolve("Trip", "Taxi"), .page("Back", "Trip"))
        XCTAssertEqual(NavData.resolve("AI", "Destinations"), .tab("Explore", "Places"))
        XCTAssertEqual(NavData.resolve("AI", "Seasons"), .tab("Explore", "Places"))
        XCTAssertEqual(NavData.resolve("Trip", "Maps"), .tab("Explore", "Maps"))
        XCTAssertEqual(NavData.resolve("AI", "Assistant"), .page("Assistant", nil))
        XCTAssertEqual(NavData.resolve("AI", "Trips"), .page("Trips", "Trip"))
        XCTAssertEqual(NavData.resolve("More", "SOS"), .page("SOS", nil))
        XCTAssertEqual(NavData.resolve("Money", "Nonsense"), .tab("Money", "Expenses"))
        XCTAssertEqual(NavData.resolve("More", "Nonsense"), .page("Menu", nil))
        XCTAssertEqual(NavData.resolve("AI", "Nonsense"), .page("Assistant", nil))
        XCTAssertEqual(NavData.resolve("Elsewhere", "Nonsense"), .tab("Home", "Home"))
    }

    func testShortcutDefaultsAndEditing() {
        XCTAssertEqual(Shortcuts.defaults(.holiday), ["speak", "camera", "taxi", "back", "expense", "currency", "docs", "maps"])
        XCTAssertEqual(Shortcuts.defaults(.senior), ["back", "sos", "speak", "camera", "taxi", "docs", "pharmacy", "expense"])
        for m in TravelMode.allCases { XCTAssertTrue(Shortcuts.defaults(m).contains("camera")) }
        for m in [TravelMode.holiday, .solo, .family] { XCTAssertTrue(Shortcuts.defaults(m).contains("docs")) }
        for m in TravelMode.allCases { XCTAssertEqual(Shortcuts.defaults(m).count, 8); XCTAssertTrue(Shortcuts.defaults(m).allSatisfy { Shortcuts.find($0) != nil }) }
        XCTAssertNil(Shortcuts.parse("  ")); XCTAssertNil(Shortcuts.parse("nonsense"))
        XCTAssertEqual(Shortcuts.parse("maps, bad, maps,sos"), ["maps", "sos"])
        XCTAssertEqual(Shortcuts.current("", .family), Shortcuts.defaults(.family, .on))
        XCTAssertEqual(Shortcuts.current("sos,maps", .family), ["sos", "maps"])
        XCTAssertEqual(Shortcuts.encode(["maps", "maps", "zzz", "sos"]), "maps,sos")
        let full = Shortcuts.defaults(.holiday)
        XCTAssertEqual(Shortcuts.add(full, "sos"), full)                          // full grid
        XCTAssertEqual(Shortcuts.add(["maps"], "sos"), ["maps", "sos"]); XCTAssertEqual(Shortcuts.add(["maps"], "maps"), ["maps"])
        XCTAssertEqual(Shortcuts.move(["a1", "b"].map { _ in "maps" }, 0, 1), ["maps", "maps"])
        XCTAssertEqual(Shortcuts.move(["maps", "sos", "back"], 2, -1), ["maps", "back", "sos"])
        XCTAssertEqual(Shortcuts.move(["maps", "sos"], 0, -1), ["maps", "sos"])
        XCTAssertEqual(Shortcuts.remove(["maps", "sos"], "maps"), ["sos"])
        XCTAssertEqual(Shortcuts.byUse(["maps", "sos", "back"], ["back": 5, "sos": 1]), ["back", "sos", "maps"])
        XCTAssertEqual(Shortcuts.byUse(["maps", "sos", "back"], [:]), ["maps", "sos", "back"])
        let c = Shortcuts.bump(Shortcuts.bump([:], "maps"), "maps")
        XCTAssertEqual(Shortcuts.parseCounts(Shortcuts.encodeCounts(c)), ["maps": 2]); XCTAssertEqual(Shortcuts.parseCounts("maps=x,zzz=3,sos=0,back=2"), ["back": 2])
        XCTAssertEqual(Shortcuts.shown("maps,sos", .holiday, mostUsedFirst: true, counts: ["sos": 3]).map { $0.key }, ["sos", "maps"])
        XCTAssertEqual(Shortcuts.find("food")?.arg, "FOOD"); XCTAssertEqual(Shortcuts.find("expense")?.arg, "add")
    }

    func testBackupCarriesShortcutsAndKeepsOtherTripSettings() throws {
        var f = BackupFile()
        f.passthrough = ["settings": ["tm_trip": ["mode": "SOLO"], "tm_rates": ["home": "VND"]]]
        f.setTripShortcuts(keys: "maps,sos", mostUsed: true)
        let back = try BackupFile.parse(try f.toJSON())
        XCTAssertEqual(back.tripShortcuts().keys, "maps,sos"); XCTAssertEqual(back.tripShortcuts().mostUsed, true)
        let trip = (back.passthrough["settings"] as! [String: Any])["tm_trip"] as! [String: Any]
        XCTAssertEqual(trip["mode"] as? String, "SOLO")
        var g = back; g.setTripShortcuts(keys: nil, mostUsed: nil)
        XCTAssertNil(g.tripShortcuts().keys); XCTAssertEqual(((g.passthrough["settings"] as! [String: Any])["tm_trip"] as! [String: Any])["mode"] as? String, "SOLO")
        let bad = try BackupFile.parse(Data(#"{"version":7,"exportedAt":1,"settings":{"tm_trip":{"shortcuts":5,"shortcuts_use":"yes"}}}"#.utf8))
        XCTAssertNil(bad.tripShortcuts().keys); XCTAssertNil(bad.tripShortcuts().mostUsed)
    }

    func testHomePlanCountdownDistanceAroundAndReady() {
        XCTAssertEqual(HomePlan.countdown(2, daysAway: 0), "Starting now"); XCTAssertEqual(HomePlan.countdown(25, daysAway: 0), "In 25 min")
        XCTAssertEqual(HomePlan.countdown(190, daysAway: 0), "In 3 h 10 min"); XCTAssertEqual(HomePlan.countdown(30 * 60, daysAway: 1), "Tomorrow"); XCTAssertEqual(HomePlan.countdown(5000, daysAway: 5), "In 5 days")
        XCTAssertEqual(HomePlan.distance(84), "80 m"); XCTAssertEqual(HomePlan.distance(2), "10 m"); XCTAssertEqual(HomePlan.distance(1234), "1.2 km"); XCTAssertEqual(HomePlan.distance(25_000), "25 km")
        func p(_ id: Int64, _ cat: String, _ lat: Double) -> Place { Place(id: id, name: "n\(id)", category: cat, lat: lat, lon: 0, extra: "", savedAt: 0) }
        let places = [p(1, "FOOD", 0.002), p(2, "FOOD", 0.001), p(3, "ATM", 0.0005), p(4, "CLUB", 0.0001)]
        let near = HomePlan.around(places, distanceOf: { $0.lat * 111_000 })
        XCTAssertEqual(near.map { $0.place.id }, [3, 2])                        // nearest of each useful kind, CLUB is not one, nearest first
        let i = HomePlan.ReadyInput(mapAreas: 0, hotelSaved: true, missingLanguageName: "Hindi", contacts: 1, soonestDocTitle: "Passport", soonestDocDaysLeft: 30, spentToday: 10, dailyLimit: 0, budget: 0, spentTotal: 10, home: "USD")
        let items = HomePlan.sorted(HomePlan.ready(i))
        XCTAssertEqual(items.prefix(3).map { $0.key }, ["maps", "lang", "docs"]); XCTAssertTrue(items.prefix(3).allSatisfy { !$0.ok })
        XCTAssertEqual(items[0].fixLabel, "Save this area for offline"); XCTAssertEqual(items[1].fixLabel, "Download Hindi pack")
        var over = i; over.dailyLimit = 5
        XCTAssertFalse(HomePlan.spending(over).ok); XCTAssertEqual(HomePlan.spending(i).text, "Spent today: 10.00 USD")
    }

    func testLeaveBy() {
        let w = LeaveBy.estimate(straightLineM: 500, eventAtMillis: 10_000_000)       // 650 m route: walk 8 min + 10 spare
        XCTAssertTrue(w.walking); XCTAssertEqual(w.travelMinutes, 8); XCTAssertEqual(w.leaveAtMillis, 10_000_000 - 18 * 60_000)
        let t = LeaveBy.estimate(straightLineM: 5000, eventAtMillis: 10_000_000)      // 6.5 km: 20 + 8 minutes
        XCTAssertFalse(t.walking); XCTAssertEqual(t.travelMinutes, 28)
        XCTAssertEqual(LeaveBy.estimate(straightLineM: 0, eventAtMillis: 0).travelMinutes, 1)
    }
}
