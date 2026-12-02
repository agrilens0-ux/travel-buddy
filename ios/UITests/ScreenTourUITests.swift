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
    private func openTab(_ tab: String) -> Bool {
        let t = app.tabBars.buttons[tab]
        guard t.waitForExistence(timeout: 10) else { log.append("MISSING TAB \(tab)"); XCTFail("tab \(tab) missing"); return false }
        dismissKeyboard(); t.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap(); return true
    }

    private func crashed(_ what: String) -> Bool {
        if app.state != .runningForeground { log.append("CRASH after \(what)"); XCTFail("app crashed on \(what)"); app.launch(); return true }
        return false
    }

    private func scrollTo(_ el: XCUIElement, max: Int = 8) {
        var n = 0
        while !(el.exists && el.isHittable) && n < max { app.swipeUp(); n += 1 }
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
            for id in ["top-search", "top-sos", "top-menu", "tile-back", "tile-expense", "tile-food"] {
                let b = app.buttons[id]
                guard b.waitForExistence(timeout: 3) else { log.append("Home > \(id): not found"); continue }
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
            ("Translate", ["Speak", "Talk", "Chat", "Camera"]),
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
            if app.buttons["sub-Chat"].exists { app.buttons["sub-Chat"].tap(); if app.buttons["chat-phrases"].waitForExistence(timeout: 3) { app.buttons["chat-phrases"].tap(); sleep(1); snap("Translate_Chat_Phrases"); tapDone(); sleep(1)
                let sosChip = app.buttons["chat-sos"]
                if sosChip.waitForExistence(timeout: 3) { if !sosChip.isHittable { app.swipeDown(); sleep(1) }; sosChip.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap(); sleep(2); snap("Translate_Chat_SOS"); tapDone(); sleep(1) } } }
        }

        // Explore: Places has a switch, "All places" and "This month"; the Ask button sits next to the title
        if openTab("Explore") {
            if app.buttons["sub-Places"].waitForExistence(timeout: 5) {
                app.buttons["sub-Places"].tap(); sleep(1)
                if app.buttons["sub-This month"].waitForExistence(timeout: 5) { app.buttons["sub-This month"].tap(); sleep(1); snap("Explore_Places_This_month"); log.append("ok Explore > Places > This month") }
                else { log.append("Places: no This month switch"); XCTFail("no This month switch") }
            }
            let ask = app.buttons["top-ask"]
            if ask.waitForExistence(timeout: 3) { ask.tap(); sleep(1); snap("Explore_Ask"); log.append("ok Explore > Ask"); back() } else { log.append("Explore: no Ask"); XCTFail("no Ask on Explore") }
        }

        // Trip: one page that lists everything; open every row
        if openTab("Trip") {
            sleep(1); snap("tab_Trip")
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
