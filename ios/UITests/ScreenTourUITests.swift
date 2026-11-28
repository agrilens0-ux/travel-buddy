import XCTest

/// Opens every screen reachable from the five tabs (Home, Money, Translate, Trip, More), takes a picture of each,
/// and fails if the app crashes. Pictures go to /tmp/tm-shots so the build can keep them.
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

    private func snap(_ name: String) {
        let safe = name.replacingOccurrences(of: "[^A-Za-z0-9]+", with: "_", options: .regularExpression)
        let shot = XCUIScreen.main.screenshot()
        try? shot.pngRepresentation.write(to: URL(fileURLWithPath: "\(dir)/\(safe).png"))
        add(XCTAttachment(screenshot: shot))
    }

    private func back() {
        let nav = app.navigationBars.firstMatch
        for name in ["Close", "Cancel", "Done"] where app.buttons[name].exists { app.buttons[name].firstMatch.tap(); return }
        if nav.buttons.count > 0 { nav.buttons.element(boundBy: 0).coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() }
    }

    private func dismissKeyboard() {
        guard app.keyboards.count > 0 else { return }
        for n in ["Return", "return", "Done", "done", "Go", "go", "Search", "search", "Next", "next"] where app.keyboards.buttons[n].exists { app.keyboards.buttons[n].tap(); break }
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

    func testTourEveryScreen() {
        // the first page a new user sees
        if app.buttons["Skip for now"].waitForExistence(timeout: 20) { snap("welcome"); app.buttons["Skip for now"].tap() } else { log.append("no welcome page") }

        // Home, and the buttons on it
        if openTab("Home") {
            sleep(1); snap("tab_Home"); app.swipeUp(); snap("tab_Home_scrolled"); app.swipeUp(); snap("tab_Home_bottom")
            for _ in 0..<4 { app.swipeDown() }
            for label in ["Take me back to my hotel", "Ask Travel Buddy anything", "Search everything on this phone"] {
                let b = app.buttons[label]
                guard b.waitForExistence(timeout: 3) else { log.append("Home > \(label): not found"); continue }
                b.tap(); sleep(1); snap("Home_\(label)")
                if crashed("Home > \(label)") { _ = openTab("Home"); continue }
                log.append("ok Home > \(label)"); back()
                if !app.tabBars.buttons["Home"].waitForExistence(timeout: 3) { app.terminate(); app.launch(); _ = openTab("Home") }
            }
        }

        // the four tabs with a row of sub-tabs
        let hubs: [(String, [String])] = [
            ("Money", ["Expenses", "Group", "Currency"]),
            ("Translate", ["Speak", "Talk", "Camera", "Phrases"]),
            ("Trip", ["Maps", "Nearby", "Back", "Plan", "Ready", "Packing"]),
        ]
        for (tab, subs) in hubs {
            guard openTab(tab) else { continue }
            snap("tab_\(tab)")
            for sub in subs {
                let b = app.buttons["sub-\(sub)"]
                guard b.waitForExistence(timeout: 5) else { log.append("\(tab) > \(sub): no sub-tab"); continue }
                b.tap(); sleep(1); snap("\(tab)_\(sub)")
                if crashed("\(tab) > \(sub)") { _ = openTab(tab); continue }
                log.append("ok \(tab) > \(sub)")
            }
        }

        // More: every row
        if openTab("More") {
            snap("tab_More")
            var ids: [String] = []
            let rows = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'more-'"))
            for _ in 0..<6 {
                for i in 0..<rows.count { let id = rows.element(boundBy: i).identifier; if !ids.contains(id) { ids.append(id) } }
                app.swipeUp()
            }
            for _ in 0..<6 { app.swipeDown() }
            for id in ids {
                var row = app.buttons[id]; var tries = 0
                while !(row.exists && row.isHittable) && tries < 6 { app.swipeUp(); row = app.buttons[id]; tries += 1 }
                guard row.exists, row.isHittable else { log.append("More > \(id): could not tap (skipped)"); for _ in 0..<6 { app.swipeDown() }; continue }
                row.tap(); sleep(1); snap("More_\(id)")
                if crashed("More > \(id)") { _ = openTab("More"); continue }
                log.append("ok More > \(id)")
                back()
                if !app.tabBars.buttons["More"].waitForExistence(timeout: 3) { log.append("stuck after \(id)"); app.terminate(); app.launch(); _ = openTab("More") }
                for _ in 0..<6 { app.swipeDown() }
            }
        }
        try? log.joined(separator: "\n").write(toFile: "\(dir)/tour.txt", atomically: true, encoding: .utf8)
    }
}
