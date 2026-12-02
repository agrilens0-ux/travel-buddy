import XCTest

/// Real use: fill in forms and press the main buttons, then check the result shows on screen.
final class FlowUITests: XCTestCase {
    let app = XCUIApplication()
    let dir = "/tmp/tm-shots"

    override func setUp() {
        continueAfterFailure = false
        try? FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
        addUIInterruptionMonitor(withDescription: "permissions") { alert in
            for b in ["Allow While Using App", "Allow", "OK"] where alert.buttons[b].exists { alert.buttons[b].tap(); return true }
            return false
        }
        app.launchArguments += ["-tm_welcome_done", "YES"]       // the welcome page has its own test in the screen tour
        app.launch()
    }

    private func snap(_ name: String) {
        let shot = XCUIScreen.main.screenshot()
        try? shot.pngRepresentation.write(to: URL(fileURLWithPath: "\(dir)/flow_\(name).png"))
        add(XCTAttachment(screenshot: shot))
    }

    private func dismissKeyboard() {
        guard app.keyboards.count > 0 else { return }
        for n in ["Return", "return", "Done", "done", "Go", "go", "Search", "search", "Next", "next"] where app.keyboards.buttons[n].exists { app.keyboards.buttons[n].tap(); break }
        if app.keyboards.count > 0 { app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.06)).tap() }
        _ = app.keyboards.element.waitForNonExistence(timeout: 2)
    }
    private func openTab(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        let tab = app.tabBars.buttons[name]; XCTAssertTrue(tab.waitForExistence(timeout: 10), "no tab \(name)", file: file, line: line); 
        // a page or sheet left open (for example the Ask page) covers the tab bar: close it first
        var tries = 0
        while !tab.isHittable && tries < 5 {
            let close = app.buttons["Close"].firstMatch, done = app.buttons["Done"].firstMatch
            if close.exists { close.tap() } else if done.exists { done.tap() } else if app.navigationBars.buttons.count > 0 { app.navigationBars.buttons.element(boundBy: 0).tap() } else { app.swipeDown() }
            sleep(1); tries += 1
        }
        dismissKeyboard(); tab.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    }
    private func openSub(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        let b = app.buttons["sub-\(name)"]; XCTAssertTrue(b.waitForExistence(timeout: 5), "no choice \(name)", file: file, line: line); b.tap()
    }
    private func scrollTo(_ el: XCUIElement, max: Int = 10) { var n = 0; while !(el.exists && el.isHittable) && n < max { app.swipeUp(); n += 1 } }
    /// Taps a row of the Trip list or the Menu (NavRow, identifier "nav-<title>"), scrolling to it first.
    private func openRow(_ title: String, file: StaticString = #filePath, line: UInt = #line) {
        let row = app.buttons["nav-\(title)"]; _ = row.waitForExistence(timeout: 5); scrollTo(row)
        if !row.exists { try? app.debugDescription.write(toFile: "\(dir)/missing_row_\(title.replacingOccurrences(of: " ", with: "_")).txt", atomically: true, encoding: .utf8); snap("missing_row_\(title.replacingOccurrences(of: " ", with: "_"))") }
        XCTAssertTrue(row.exists, "no row \(title)", file: file, line: line); row.tap()
    }
    private func openMenu(_ title: String) {
        let m = app.buttons["top-menu"]; XCTAssertTrue(m.waitForExistence(timeout: 10), "no Menu button"); dismissKeyboard(); m.tap()
        openRow(title)
    }
    private func type(_ field: String, _ text: String) {
        let f = app.textFields[field]; XCTAssertTrue(f.waitForExistence(timeout: 5), "no field \(field)"); f.tap()
        if let old = f.value as? String, old != field, !old.isEmpty { f.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: old.count)) }
        f.typeText(text); dismissKeyboard()
    }
    private func has(_ text: String, timeout: TimeInterval = 5) -> Bool {
        app.staticTexts.matching(NSPredicate(format: "label CONTAINS[c] %@", text)).firstMatch.waitForExistence(timeout: timeout)
    }

    func testClientThenMeetingAppearsInPlan() {
        openTab("Home")
        let business = app.buttons["Business"]; scrollTo(business); business.tap()      // Meetings and Clients are listed on the Trip page in Business mode
        openTab("Trip"); openRow("Clients")
        app.buttons["Add client"].tap()
        type("Name", "Flow Tester"); type("Company", "Hanoi Silk")
        app.buttons["Save"].tap()
        XCTAssertTrue(has("Flow Tester"), "client not in list"); snap("client_list")
        app.cells.containing(.staticText, identifier: "Flow Tester").firstMatch.tap()
        let t = app.textFields["Time (14:30 or 2:30pm)"]; XCTAssertTrue(t.waitForExistence(timeout: 5))
        t.tap(); t.press(forDuration: 1.0); if app.menuItems["Select All"].exists { app.menuItems["Select All"].tap() }; t.typeText("10:00")
        app.buttons["Add to my plan"].tap()
        XCTAssertTrue(has("Added"), "meeting was not added"); snap("client_meeting")
    }

    func testExpenseAddedAndFoundBySearch() {
        openTab("Money")
        // the add form is on the screen itself (same as Android); the labels are the Android ones
        for k in ["1", "2", "point", "5", "0"] { let b = app.buttons["pad-" + k]; scrollTo(b); b.tap() }
        type("What for", "Flowlunch"); type("Cur", "USD")
        let save = app.buttons["Save expense"]; scrollTo(save); save.tap()
        snap("expense_list"); XCTAssertTrue(has("Flowlunch"), "expense not in list")
        let top = app.buttons["top-search"]; XCTAssertTrue(top.waitForExistence(timeout: 5), "no Search in the top bar"); top.tap()
        let s = app.searchFields.firstMatch; XCTAssertTrue(s.waitForExistence(timeout: 5)); s.tap(); s.typeText("Flowlunch")
        XCTAssertTrue(has("Flowlunch"), "search did not find the expense"); snap("search_result")
    }

    func testAssistantAnswersAndTaxiCardShows() {
        openTab("Explore"); let ask = app.buttons["top-ask"]; XCTAssertTrue(ask.waitForExistence(timeout: 5), "no Ask on Explore"); ask.tap()
        type("For example: I lost my passport", "I lost my passport")
        app.buttons["Ask"].tap()
        XCTAssertTrue(has("passport", timeout: 8) && has("Answer"), "no answer"); snap("assistant_answer")
        // the Taxi card lives on the Trip page: Take me back, then Show address
        openTab("Trip"); let tmb = app.buttons["take-me-back"]; XCTAssertTrue(tmb.waitForExistence(timeout: 12), "no Take me back button"); tmb.tap()
        let taxi = app.buttons.matching(NSPredicate(format: "label CONTAINS[c] 'taxi card'")).firstMatch
        var n = 0; while !(taxi.exists && taxi.isHittable) && n < 8 { app.swipeUp(); n += 1 }
        if !taxi.exists { snap("missing_taxi_row"); try? app.debugDescription.write(toFile: "\(dir)/missing_taxi_row.txt", atomically: true, encoding: .utf8) }
        XCTAssertTrue(taxi.exists, "no Show address (taxi card) row on Take me back"); taxi.tap()
        type("Hotel name", "Grand Hanoi")
        app.buttons["Show the driver"].tap()
        XCTAssertTrue(has("Please take me to this address"), "taxi card not shown"); XCTAssertTrue(has("Grand Hanoi")); snap("taxi_card")
    }

    func testStartATripShowsTheDashboardAndTheReadyChecklist() {
        openTab("Trip")
        let start = app.buttons["start-trip"]; XCTAssertTrue(start.waitForExistence(timeout: 5), "no Start a trip button"); start.tap()
        type("Trip name", "Flow Vietnam")
        let save = app.buttons["trip-save"]; XCTAssertTrue(save.waitForExistence(timeout: 5), "no Save in the trip form"); save.tap()
        XCTAssertTrue(has("Flow Vietnam"), "trip not listed in My trips"); snap("trip_my_trips")
        openTab("Trip")
        XCTAssertTrue(has("Trip readiness", timeout: 8), "no readiness card on the Trip dashboard"); snap("trip_dashboard")
        let ready = app.buttons["tile-Ready to go?"]; scrollTo(ready); XCTAssertTrue(ready.exists, "no Ready to go tile"); ready.tap()
        XCTAssertTrue(has("Passport valid for this trip", timeout: 10), "Ready to go does not list the passport check"); snap("trip_ready")
        XCTAssertTrue(has("Offline preparation"), "Ready to go has no groups")
    }

    func testStayAddedByHandAndPrivacyScoreShows() {
        openMenu("My travels")
        app.buttons["Add a stay by hand"].tap()
        type("Country code (for example fr)", "fr")
        app.buttons["Save"].tap()
        XCTAssertTrue(has("FR"), "stay not listed"); snap("stay_added")
        app.navigationBars.buttons.element(boundBy: 0).tap()
        openRow("Privacy and storage")
        XCTAssertTrue(has("Protection score") || has("Storage used"), "privacy screen empty"); snap("privacy")
    }

    private func openAiSettings() {
        openMenu("AI settings")
    }

    func testAiKeySavesAndSurvivesRestart() {
        openAiSettings()
        let f = app.secureTextFields["Paste your key"]; XCTAssertTrue(f.waitForExistence(timeout: 5), "no key field"); f.tap()
        f.typeText("sk-ant-api03-TESTKEY-abcdefghijklmnopqrstuvwxyz")
        app.buttons["Save key"].tap()
        sleep(2)
        snap("ai_key_after_save")
        try? app.debugDescription.write(toFile: "\(dir)/ai_after_save.txt", atomically: true, encoding: .utf8)
        app.swipeUp(); snap("ai_key_after_save_scrolled")
        try? app.debugDescription.write(toFile: "\(dir)/ai_after_save_scrolled.txt", atomically: true, encoding: .utf8)
        app.swipeDown()
        XCTAssertTrue(has("Key saved", timeout: 5), "screen does not show a saved key")
        XCTAssertFalse(has("refused to store", timeout: 1), "Keychain refused the key")
        app.terminate(); app.launch()
        openAiSettings()
        snap("ai_key_after_restart")
        XCTAssertTrue(has("Key saved", timeout: 5), "the key was gone after restarting the app")
    }

    func testPaymentCompareAcceptsAnAmount() {
        openTab("Money"); openSub("Insights")
        let pay = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Card, ATM'")).firstMatch; scrollTo(pay)
        XCTAssertTrue(pay.exists, "no Card, ATM or desk? row in Insights"); pay.tap()
        let f = app.textFields.matching(NSPredicate(format: "placeholderValue BEGINSWITH 'Price in'")).firstMatch
        XCTAssertTrue(f.waitForExistence(timeout: 5)); f.tap(); f.typeText("100")
        XCTAssertTrue(has("Cheapest first")); snap("payment_compare")
    }
}
