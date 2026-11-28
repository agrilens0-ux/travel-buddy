import XCTest

/// Opens every screen reachable from the five tabs (one level deep), takes a picture of each,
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

    private func labels() -> [String] {
        var seen: [String] = []
        for _ in 0..<8 {
            for i in 0..<min(app.cells.count, 40) { let c = app.cells.element(boundBy: i); guard c.exists else { continue }; let l = c.staticTexts.firstMatch.exists ? c.staticTexts.firstMatch.label : ""; if !l.isEmpty && l.count < 100 && !seen.contains(l) { seen.append(l) } }
            app.swipeUp()
        }
        for _ in 0..<8 { app.swipeDown() }
        return seen
    }

    private func back() {
        let nav = app.navigationBars.firstMatch
        for name in ["Close", "Cancel", "Done"] where app.buttons[name].exists { app.buttons[name].firstMatch.tap(); return }
        if nav.buttons.count > 0 { nav.buttons.element(boundBy: 0).coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() }
    }

    func testTourEveryScreen() {
        for tab in ["Home", "Translate", "Trip", "AI", "More"] {
            let t = app.tabBars.buttons[tab]
            guard t.waitForExistence(timeout: 10) else { log.append("MISSING TAB \(tab)"); XCTFail("tab \(tab) missing"); continue }
            t.tap(); snap("tab_\(tab)")
            for name in labels() {
                var cell = app.cells.containing(.staticText, identifier: name).firstMatch
                var tries = 0
                while !cell.exists && tries < 8 { app.swipeUp(); cell = app.cells.containing(.staticText, identifier: name).firstMatch; tries += 1 }
                guard cell.exists, cell.isHittable else { log.append("\(tab) > \(name): could not tap (skipped)"); for _ in 0..<8 { app.swipeDown() }; continue }
                cell.tap(); snap("\(tab)_\(name)")
                if app.state != .runningForeground { log.append("CRASH after \(tab) > \(name)"); XCTFail("app crashed on \(tab) > \(name)"); app.launch(); app.tabBars.buttons[tab].tap(); continue }
                log.append("ok \(tab) > \(name)")
                back()
                if !app.tabBars.buttons[tab].waitForExistence(timeout: 3) { log.append("stuck after \(name)"); app.terminate(); app.launch(); app.tabBars.buttons[tab].tap() }
                for _ in 0..<8 { app.swipeDown() }
            }
        }
        try? log.joined(separator: "\n").write(toFile: "\(dir)/tour.txt", atomically: true, encoding: .utf8)
    }
}
