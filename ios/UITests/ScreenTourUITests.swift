import XCTest

/// Opens every screen reachable from the five tabs (Home, Translate, Explore, Trip, Money), the second-level choices, the Menu and the pages on top,
/// takes a picture of each, and fails if the app crashes. Pictures go to /tmp/tm-shots so the build can keep them.
final class ScreenTourUITests: XCTestCase {
    let app = XCUIApplication()
    var log: [String] = []
    let dir = "/tmp/tm-shots"

    override func setUp() {
        continueAfterFailure = true
        try? FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
        addUIInterruptionMonitor(withDescription: "permissions") { alert in
            for b in ["Allow While Using App", "Allow", "OK", "Don’t Allow", "Don't Allow"] where alert.buttons[b].exists { alert.buttons[b].tap(); return true }
            return false
        }
        // The Documents wallet asks for the iPhone passcode (Face ID / Touch ID); the system prompt cannot be passed or closed by a test and would cover every
        // page after it. The lock itself is covered by unit tests, so the tour opens the wallet unlocked.
        app.launchArguments += ["-tm_doclock_wallet", "NO"]
        app.launch()
    }

    /// Closes the open sheet by its Done button, tapping the middle of it so no scrolling is needed.
    private func tapDone() {
        let b = app.buttons["Done"].firstMatch
        if b.waitForExistence(timeout: 3) { b.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() } else { app.swipeDown() }
    }
    private func snap(_ name: String) {
        let safe = name.replacingOccurrences(of: "[^A-Za-z0-9]+", with: "_", options: .regularExpression)
        let shot = XCUIScreen.main.screenshot()
        try? shot.pngRepresentation.write(to: URL(fileURLWithPath: "\(dir)/\(safe).png"))
        add(XCTAttachment(screenshot: shot))
    }

    /// Goes back one level: closes a sheet, or taps the Back arrow of the page on top.
    private func back() {
        for name in ["Close", "Cancel", "Done"] where app.buttons[name].exists { app.buttons[name].firstMatch.tap(); return }
        let nav = app.navigationBars.firstMatch
        if nav.buttons.count > 0 { nav.buttons.element(boundBy: 0).coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() }
    }

    private func dismissKeyboard() {
        guard app.keyboards.count > 0 else { return }
        for n in ["Return", "return", "Done", "done", "Go", "go", "Search", "search", "Next", "next"] where app.keyboards.buttons[n].exists { app.keyboards.buttons[n].coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap(); break }
        if app.keyboards.count > 0 { app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.06)).tap() }
        _ = app.keyboards.element.waitForNonExistence(timeout: 2)
    }
    /// Closes every sheet or full-screen card that is still open (Phrasebook, SOS card, the simulator's "Translation is not supported" sheet, ...),
    /// one at a time, until the tab bar can be tapped. Writes the screen description to the tour folder if something stays open.
    private func closeSheets(until t: XCUIElement) {
        var tries = 0
        func hittable(_ q: XCUIElementQuery) -> XCUIElement? { q.allElementsBoundByIndex.first { $0.exists && $0.isHittable } }
        while tries < 10 {
            let close = hittable(app.buttons.matching(identifier: "Close"))
            let done = hittable(app.buttons.matching(identifier: "Done")) ?? hittable(app.buttons.matching(identifier: "chat-sheet-done"))
            if let c = close { c.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() }
            else if let d = done { d.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() }
            else if !t.isHittable { app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.12)).press(forDuration: 0.1, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.95))) }
            else { return }
            sleep(1); tries += 1
        }
        log.append("a sheet stayed open before switching tabs")
        try? app.debugDescription.write(toFile: "\(dir)/sheet_stuck.txt", atomically: true, encoding: .utf8)
    }

    private func openTab(_ tab: String) -> Bool {
        let t = app.tabBars.buttons[tab]
        guard t.waitForExistence(timeout: 10) else { log.append("MISSING TAB \(tab)"); XCTFail("tab \(tab) missing"); return false }
        // a sheet (Phrasebook, SOS, a system sheet) left open covers the tab bar: close it first
        closeSheets(until: t)
        dismissKeyboard(); t.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap(); sleep(1); return true
    }

    private func crashed(_ what: String) -> Bool {
        if app.state != .runningForeground { log.append("CRASH after \(what)"); XCTFail("app crashed on \(what)"); app.launch(); return true }
        return false
    }

    private func scrollTo(_ el: XCUIElement, max: Int = 8) {
        // Scrolls by dragging from the lower part of the page (a swipe in the middle can start on a map and pan it instead of scrolling), and asks for
        // the element's frame, not isHittable, which raises an error for an element whose tap point is off screen.
        var n = 0
        let w = app.frame.width, h = app.frame.height
        func inFrame() -> Bool { el.exists && el.frame.midX > 0 && el.frame.midX < w && el.frame.midY > h * 0.1 && el.frame.midY < h * 0.9 }
        func onScreen() -> Bool { inFrame() && el.isHittable }
        while !onScreen() && n < max * 2 {
            if el.exists && (el.frame.midX >= w || el.frame.midX <= 0) && el.frame.midY > h * 0.12 && el.frame.midY < h * 0.88 {
                // beside the screen in a row that scrolls sideways
                let y = el.frame.midY / h
                let from = el.frame.midX >= w ? CGVector(dx: 0.9, dy: y) : CGVector(dx: 0.1, dy: y), to = el.frame.midX >= w ? CGVector(dx: 0.1, dy: y) : CGVector(dx: 0.9, dy: y)
                app.coordinate(withNormalizedOffset: from).press(forDuration: 0.1, thenDragTo: app.coordinate(withNormalizedOffset: to))
            } else {
                // start points differ from try to try: the lowest one can sit on a sideways-scrolling chip row (it eats the drag, as on Explore > Maps),
                // the middle ones on a map; one of them is plain page
                let starts: [CGFloat?] = [nil, 0.80, nil, 0.31, 0.87, nil]      // nil = the plain swipe
                if let s = starts[n % starts.count] {
                    app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: s)).press(forDuration: 0.1, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: Swift.max(s - 0.55, 0.04))))
                } else { app.swipeUp() }
            }
            n += 1
        }
    }

    /// A tab keeps the page that was last opened inside it (Home > Take me back leaves the Trip tab on that page). Goes back until the tab's own page shows.
    private func popToRoot() {
        var n = 0
        while n < 6, let b = app.buttons.matching(NSPredicate(format: "label == 'Back'")).allElementsBoundByIndex.first(where: { $0.exists && $0.isHittable }) {
            b.tap(); sleep(1); n += 1
        }
    }

    func testTourEveryScreen() {
        // the first page a new user sees
        if app.buttons["Skip for now"].waitForExistence(timeout: 20) { snap("welcome"); app.buttons["Skip for now"].tap() } else { log.append("no welcome page") }

        // Home: the dashboard from top to bottom
        if openTab("Home") {
            sleep(1); snap("tab_Home")
            let edit = app.buttons["Edit shortcuts"]
            if edit.waitForExistence(timeout: 3) {
                edit.tap(); sleep(1); snap("Home_edit_shortcuts"); log.append("ok Home > Edit shortcuts"); back()
                _ = app.tabBars.buttons["Home"].waitForExistence(timeout: 3)
            } else { log.append("Home: no Edit shortcuts button") }
            app.swipeUp(); snap("tab_Home_scrolled"); app.swipeUp(); snap("tab_Home_scrolled2"); app.swipeUp(); snap("tab_Home_scrolled3"); app.swipeUp(); snap("tab_Home_bottom")
            for _ in 0..<8 { app.swipeDown() }
            // Edit home: the card order and switches
            let editHome = app.buttons["edit-home"]
            if editHome.waitForExistence(timeout: 3) { editHome.tap(); sleep(1); snap("Home_edit_home"); log.append("ok Home > Edit home"); back(); _ = app.tabBars.buttons["Home"].waitForExistence(timeout: 3) } else { log.append("Home: no Edit home"); XCTFail("no Edit home button") }
            // the top bar and a few tiles
            for id in ["top-search", "top-sos", "top-menu", "tile-currency", "tile-food"] {
                // the shortcut tiles depend on the travel mode and on whether a trip is active (the dashboard then offers Talk, Meetings, Clients, Show address,
                // Take me back, Add expense, Currency, Documents and no Food tile; with no trip: Translate first, no Take me back): "tile-currency" is in every set and "tile-food" stands for "any other shortcut tile"
                let b = id == "tile-food"
                    ? app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'tile-' AND NOT (identifier IN {'tile-currency'})")).firstMatch
                    : app.buttons[id]
                guard b.waitForExistence(timeout: 3) else { log.append("Home > \(id): not found"); XCTFail("Home > \(id) not found"); continue }
                b.tap(); sleep(1); snap("Home_\(id)")
                if crashed("Home > \(id)") { _ = openTab("Home"); continue }
                log.append("ok Home > \(id)")
                if id.hasPrefix("top-") { back() }          // a page on top of Home: Back returns to Home
                _ = openTab("Home")                         // a tile opens a page in another tab: go Home again
                if !app.buttons["top-search"].waitForExistence(timeout: 3) { app.terminate(); app.launch(); _ = openTab("Home") }
            }
        }

        // the tabs with a block of big choices
        let hubs: [(String, [String])] = [
            ("Translate", ["Speak", "Talk", "Type", "Camera"]),
            ("Explore", ["Maps", "Nearby", "Places", "Guide", "Planner"]),
            ("Money", ["Expenses", "Group", "Currency", "Insights"]),
        ]
        for (tab, subs) in hubs {
            guard openTab(tab) else { continue }
            snap("tab_\(tab)")
            for sub in subs {
                let b = app.buttons["sub-\(sub)"]
                guard b.waitForExistence(timeout: 5) else { log.append("\(tab) > \(sub): no choice"); XCTFail("\(tab) > \(sub) missing"); continue }
                b.tap(); sleep(1); snap("\(tab)_\(sub)")
                if crashed("\(tab) > \(sub)") { _ = openTab(tab); continue }
                log.append("ok \(tab) > \(sub)")
            }
        }

        // Money: the five modes of Expenses, the keypad form scrolled, Currency and Insights scrolled
        if openTab("Money") {
            if app.buttons["sub-Expenses"].waitForExistence(timeout: 5) { app.buttons["sub-Expenses"].tap() }
            sleep(1); snap("Money_overview_top")
            app.swipeUp(); snap("Money_add_form_1"); app.swipeUp(); snap("Money_add_form_2"); app.swipeUp(); snap("Money_add_form_3")
            for _ in 0..<6 { app.swipeDown() }
            for m in ["History", "Who pays", "Summary", "Report"] {
                let b = app.buttons["sub-\(m)"]
                _ = b.waitForExistence(timeout: 3)
                if b.exists { scrollTo(b); b.tap(); sleep(1); snap("Money_mode_\(m)"); log.append("ok Money > \(m)") } else { log.append("Money: no mode \(m)"); XCTFail("no Money mode \(m)") }
                for _ in 0..<6 { app.swipeDown() }
            }
            for sub in ["Currency", "Insights"] {
                let b = app.buttons["sub-\(sub)"]
                if b.waitForExistence(timeout: 3) { b.tap(); sleep(1); app.swipeUp(); snap("Money_\(sub)_scrolled"); app.swipeUp(); snap("Money_\(sub)_scrolled2"); app.swipeUp(); snap("Money_\(sub)_scrolled3"); for _ in 0..<8 { app.swipeDown() } }
            }
        }

        // Translate: the clearer-listening microphone says plainly that it is Android-only
        if openTab("Translate") {
            let hq = app.buttons["top-hq"]
            if hq.waitForExistence(timeout: 5) {
                hq.tap(); sleep(1); snap("Translate_hq_sheet")
                let said = app.staticTexts["Clearer listening is Android-only for now"].waitForExistence(timeout: 3)
                if !said { log.append("HQ sheet text missing"); XCTFail("HQ sheet text missing") } else { log.append("ok Translate > HQ sheet") }
                if app.buttons["hq-close"].exists { app.buttons["hq-close"].tap() } else { app.swipeDown() }
            } else { log.append("Translate: no HQ microphone"); XCTFail("no HQ microphone on Translate") }
            // Speak: the orb and the Auto Detect row; Talk: Start Conversation opens the full-screen mode; Camera: Scan makes the preview bigger
            if app.buttons["sub-Speak"].exists {
                app.buttons["sub-Speak"].tap()
                if app.buttons["speak-orb"].waitForExistence(timeout: 5) { app.switches["auto-detect"].tap(); sleep(1); snap("Translate_Speak_autodetect"); log.append("ok Speak orb") } else { XCTFail("Speak orb missing"); log.append("Speak orb missing") }
                app.buttons["sub-Talk"].tap()
                if app.buttons["talk-start"].waitForExistence(timeout: 5) { app.buttons["talk-start"].tap(); sleep(1); snap("Translate_Talk_full"); if app.buttons["talk-close"].exists { app.buttons["talk-close"].tap() }; log.append("ok Talk start") } else { XCTFail("Talk start missing"); log.append("Talk start missing") }
                app.buttons["sub-Camera"].tap()
                if app.buttons["cam-capture"].waitForExistence(timeout: 5) { app.buttons["cam-scan"].tap(); sleep(1); snap("Translate_Camera_scan"); app.buttons["cam-scan"].tap(); log.append("ok Camera controls") } else { XCTFail("Camera controls missing"); log.append("Camera controls missing") }
            }
            if app.buttons["sub-Type"].exists { app.buttons["sub-Type"].tap(); if app.buttons["quick-phrases"].waitForExistence(timeout: 3) { app.buttons["quick-phrases"].tap(); sleep(1); snap("Translate_Type_Phrases"); tapDone(); sleep(1)
                let sosChip = app.buttons["quick-emergency"]
                if sosChip.waitForExistence(timeout: 3) { if !sosChip.isHittable { app.swipeDown(); sleep(1) }; sosChip.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap(); sleep(2); snap("Translate_Type_Emergency"); tapDone(); sleep(1) } } }
        }

        // Explore (parity with Android): Maps tiles and panels, Nearby tiles and map, Places chips and Filters, Guide modes, Planner result; the Ask button sits next to the title
        if openTab("Explore") {
            func tapIf(_ id: String, wait: Double = 4, snapAs: String? = nil, _ note: String) -> Bool {
                let b = app.buttons[id]
                // a lazily built tile below the fold is not in the screen tree until it has been scrolled near: scroll first, then ask
                if !b.exists { scrollTo(b, max: 4) }
                guard b.waitForExistence(timeout: wait) else {
                    log.append("Explore: no \(id)"); XCTFail("Explore: no \(id)")
                    snap("missing_\(id)"); try? app.debugDescription.write(toFile: "\(dir)/missing_\(id).txt", atomically: true, encoding: .utf8)      // what the screen really holds
                    return false
                }
                scrollTo(b, max: 4); b.tap(); sleep(1); if let s = snapAs { snap(s) }; log.append("ok \(note)"); return !crashed(note)
            }
            // Maps
            if app.buttons["sub-Maps"].waitForExistence(timeout: 5) {
                app.buttons["sub-Maps"].tap(); sleep(2)
                _ = tapIf("maps-status-chip", snapAs: "Explore_Maps_status", "Explore > Maps > status chip")
                if app.buttons["Got it"].waitForExistence(timeout: 3) { app.buttons["Got it"].tap(); sleep(1) }
                if tapIf("maps-tile-offline", snapAs: "Explore_Maps_offline_panel", "Explore > Maps > Offline Map") { _ = app.buttons["maps-tile-offline"].exists }
                // My Places moved into the More menu of the Maps tiles (a system menu, not tapped in the tour)
                _ = tapIf("maps-tile-save", snapAs: "Explore_Maps_save_place", "Explore > Maps > Save Place")
                let nameField = app.textFields["place-name"]
                if nameField.waitForExistence(timeout: 3) { nameField.tap(); nameField.typeText("Test Hotel"); dismissKeyboard(); _ = tapIf("place-save", "Explore > Maps > saved a hotel") }
                sleep(1); snap("Explore_Maps_after_save")
            }
            // Nearby
            if app.buttons["sub-Nearby"].waitForExistence(timeout: 5) {
                app.buttons["sub-Nearby"].tap(); sleep(1); snap("Explore_Nearby_top")
                _ = tapIf("nearby-tile-MORE", snapAs: "Explore_Nearby_more_row", "Explore > Nearby > More places")
                _ = tapIf("nearby-tile-HOTEL", snapAs: "Explore_Nearby_hotels", "Explore > Nearby > Hotels")
                _ = tapIf("nearby-radius-10000", "Explore > Nearby > 10 km")
                if app.buttons["sub-Map view"].waitForExistence(timeout: 3) { app.buttons["sub-Map view"].tap(); sleep(2); snap("Explore_Nearby_map_view"); log.append("ok Explore > Nearby > Map view"); app.buttons["sub-List view"].tap() }
            }
            // Places
            if app.buttons["sub-Places"].waitForExistence(timeout: 5) {
                app.buttons["sub-Places"].tap(); sleep(1); snap("Explore_Places_list")
                if tapIf("places-chip-filters", snapAs: "Explore_Places_filters_sheet", "Explore > Places > Filters") {
                    _ = tapIf("filter-BEACHES", "Explore > Places > Filters > Beaches"); snap("Explore_Places_filters_beaches")
                    _ = tapIf("filters-show", "Explore > Places > Show")
                    if app.staticTexts["places-count"].waitForExistence(timeout: 3) { snap("Explore_Places_filtered"); log.append("ok Places count: " + app.staticTexts["places-count"].label) }
                    _ = tapIf("places-clear", "Explore > Places > Clear filters")
                }
                _ = tapIf("places-chip-month", snapAs: "Explore_Places_This_month", "Explore > Places > This month")
                _ = tapIf("places-chip-all", "Explore > Places > All")
                let card = app.buttons.containing(NSPredicate(format: "label CONTAINS 'Best:'")).firstMatch
                if card.waitForExistence(timeout: 5) {
                    card.tap(); sleep(2); snap("Explore_Place_details"); log.append("ok Explore > Place details")
                    if app.buttons["place-visa"].exists || app.buttons["section-Weather and best time to visit"].exists {
                        let w = app.buttons["section-Weather and best time to visit"]; scrollTo(w, max: 10); if w.exists { w.tap(); sleep(1) }; snap("Explore_Place_details_expanded")
                    }
                    back()
                } else { log.append("Places: no card to open") }
            }
            // Guide
            if app.buttons["sub-Guide"].waitForExistence(timeout: 5) {
                app.buttons["sub-Guide"].tap(); sleep(1); snap("Explore_Guide_country")
                if app.buttons["sub-Ask AI"].waitForExistence(timeout: 3) { app.buttons["sub-Ask AI"].tap(); sleep(1); snap("Explore_Guide_ask_ai"); log.append("ok Explore > Guide > Ask AI"); app.buttons["sub-Country guide"].tap() }
            }
            // Planner
            if app.buttons["sub-Planner"].waitForExistence(timeout: 5) {
                app.buttons["sub-Planner"].tap(); sleep(1); snap("Explore_Planner_rows")
                if tapIf("planner-create", snapAs: "Explore_Planner_result_top", "Explore > Planner > Create my trip plan") {
                    for k in 1...3 { app.swipeUp(); snap("Explore_Planner_result_\(k)") }
                    for _ in 0..<12 { app.swipeDown() }
                }
            }
            let ask = app.buttons["top-ask"]
            if ask.waitForExistence(timeout: 3) { ask.tap(); sleep(1); snap("Explore_Ask"); log.append("ok Explore > Ask"); back() } else { log.append("Explore: no Ask"); XCTFail("no Ask on Explore") }
        }

        // Trip: one page that lists everything; open every row
        if openTab("Trip") {
            popToRoot(); sleep(1); snap("tab_Trip")
            // with no trip the page lists rows (nav-<title>); with an active trip the same pages are tiles (tile-<title>)
            let rows = ["My plan", "Documents", "Ready to go?", "Packing and to-do", "My trips", "Pickup name card", "Saved places", "Directions", "Medical card", "Trip sheet (PDF)"]
            let tileName = ["Packing and to-do": "Packing", "Pickup name card": "Pickup card"]
            for r in rows {
                var row = app.buttons["nav-\(r)"]
                if !row.waitForExistence(timeout: 3), let t = tileName[r] ?? (["My plan", "Documents", "Ready to go?", "My trips"].contains(r) ? r : nil) { row = app.buttons["tile-\(t)"] }
                scrollTo(row)
                guard row.exists, row.isHittable else { log.append("Trip > \(r): could not tap"); XCTFail("Trip > \(r) not found"); for _ in 0..<6 { app.swipeDown() }; continue }
                row.tap(); sleep(1); snap("Trip_\(r)")
                if crashed("Trip > \(r)") { _ = openTab("Trip"); continue }
                log.append("ok Trip > \(r)"); back()
                if !app.tabBars.buttons["Trip"].waitForExistence(timeout: 3) { log.append("stuck after \(r)"); app.terminate(); app.launch(); _ = openTab("Trip") }
                for _ in 0..<6 { app.swipeDown() }
            }
            let tmb = app.buttons["take-me-back"]
            if tmb.waitForExistence(timeout: 3) { tmb.tap(); sleep(1); snap("Trip_Take_me_back"); log.append("ok Trip > Take me back"); back() }
        }

        // the Menu: every row opens a page with a Back arrow
        if openTab("Home") {
            let menu = app.buttons["top-menu"]
            if menu.waitForExistence(timeout: 5) {
                menu.tap(); sleep(1); snap("Menu")
                let titles = ["My details", "Notes", "My travels", "SOS", "Backup and security", "Passwords", "Privacy and storage", "Offline Center", "Language packs", "Country essentials", "Time and calls", "Destination facts", "All settings", "AI settings", "Help and support"]
                for t in titles {
                    let row = app.buttons["nav-\(t)"]
                    scrollTo(row)
                    guard row.exists, row.isHittable else { log.append("Menu > \(t): could not tap"); XCTFail("Menu > \(t) not found"); for _ in 0..<6 { app.swipeDown() }; continue }
                    row.tap(); sleep(1); snap("Menu_\(t)")
                    if crashed("Menu > \(t)") { _ = openTab("Home"); app.buttons["top-menu"].tap(); continue }
                    log.append("ok Menu > \(t)"); back()
                    if !app.buttons["nav-SOS"].waitForExistence(timeout: 3) && !app.buttons["nav-\(t)"].exists { log.append("stuck after \(t)"); app.terminate(); app.launch(); _ = openTab("Home"); app.buttons["top-menu"].tap() }
                    for _ in 0..<8 { app.swipeDown() }
                }
                // Help and support: every page one step deeper (Back returns to Help)
                for _ in 0..<8 { app.swipeDown() }
                let help = app.buttons["nav-Help and support"]; scrollTo(help)
                if help.exists && help.isHittable {
                    help.tap(); sleep(1); snap("Help_list")
                    for r in ["How to use the app", "Report a problem", "About", "Privacy policy", "Terms of use", "Credits and licences"] {
                        let row = app.buttons["nav-\(r)"]; scrollTo(row)
                        guard row.exists, row.isHittable else { log.append("Help > \(r): could not tap"); XCTFail("Help > \(r) not found"); continue }
                        row.tap(); sleep(1)
                        if r == "Report a problem" { let b = app.buttons["build-diagnostics"]; if b.waitForExistence(timeout: 3) { b.tap(); sleep(1) } }
                        snap("Help_\(r)"); log.append("ok Help > \(r)"); back()
                        if !app.buttons["nav-About"].waitForExistence(timeout: 3) { log.append("stuck after Help > \(r)"); break }
                    }
                }
            } else { log.append("Home: no Menu button"); XCTFail("no Menu button") }
        }
        try? log.joined(separator: "\n").write(toFile: "\(dir)/tour.txt", atomically: true, encoding: .utf8)
    }
}
