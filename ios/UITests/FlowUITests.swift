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
        dismissKeyboard(); tab.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    }
    private func openSub(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        let b = app.buttons["sub-\(name)"]; XCTAssertTrue(b.waitForExistence(timeout: 5), "no sub-tab \(name)", file: file, line: line); b.tap()
    }
    private func openMore(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        openTab("More")
        var row = app.buttons["more-\(name)"]; var n = 0
        while !(row.exists && row.isHittable) && n < 8 { app.swipeUp(); row = app.buttons["more-\(name)"]; n += 1 }
        if !row.exists { try? app.debugDescription.write(toFile: "\(dir)/missing_row_\(name.replacingOccurrences(of: " ", with: "_")).txt", atomically: true, encoding: .utf8); snap("missing_row_\(name.replacingOccurrences(of: " ", with: "_"))") }
        XCTAssertTrue(row.exists, "no row \(name)", file: file, line: line); row.tap()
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
        openTab("Home"); app.buttons["Business"].tap()            // Meetings and Clients are tabs under Trip in Business mode
        openTab("Trip"); openSub("Clients")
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
        type("What for", "Flowlunch"); type("Amount", "12.50"); type("Cur", "USD")
        app.buttons["Save"].tap()
        snap("expense_list"); XCTAssertTrue(has("Flowlunch"), "expense not in list")
        openMore("Search everything")
        let s = app.searchFields.firstMatch; XCTAssertTrue(s.waitForExistence(timeout: 5)); s.tap(); s.typeText("Flowlunch")
        XCTAssertTrue(has("Flowlunch"), "search did not find the expense"); snap("search_result")
    }

    func testAssistantAnswersAndTaxiCardShows() {
        openMore("Assistant")
        type("For example: I lost my passport", "I lost my passport")
        app.buttons["Ask"].tap()
        XCTAssertTrue(has("passport", timeout: 8) && has("Answer"), "no answer"); snap("assistant_answer")
        openMore("Taxi card")
        type("Hotel name", "Grand Hanoi")
        app.buttons["Show the driver"].tap()
        XCTAssertTrue(has("Please take me to this address"), "taxi card not shown"); XCTAssertTrue(has("Grand Hanoi")); snap("taxi_card")
    }

    func testStayAddedByHandAndPrivacyScoreShows() {
        openMore("My travels")
        app.buttons["Add a stay by hand"].tap()
        type("Country code (for example fr)", "fr")
        app.buttons["Save"].tap()
        XCTAssertTrue(has("FR"), "stay not listed"); snap("stay_added")
        app.navigationBars.buttons.element(boundBy: 0).tap()
        openMore("Privacy and storage")
        XCTAssertTrue(has("Protection score") || has("Storage used"), "privacy screen empty"); snap("privacy")
    }

    private func openAiSettings() {
        openMore("AI settings")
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
        openMore("Card, ATM or desk?")
        let f = app.textFields.matching(NSPredicate(format: "placeholderValue BEGINSWITH 'Price in'")).firstMatch
        XCTAssertTrue(f.waitForExistence(timeout: 5)); f.tap(); f.typeText("100")
        XCTAssertTrue(has("Cheapest first")); snap("payment_compare")
    }
}
