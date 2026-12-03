import XCTest
@testable import TravelMateCore

/// The twin of Android's WipeCoverageTest: "Erase all data" must cover every settings key and Keychain service the app creates, or the name must be
/// on the documented keep list. The app sources are read from the checkout (ios/TravelMate and the Core sources).
final class WipeCoverageTests: XCTestCase {
    private var iosDir: URL { URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent() }

    private func sources() -> [(name: String, text: String)] {
        var out: [(String, String)] = []
        for sub in ["TravelMate", "TravelMateCore/Sources"] {
            let root = iosDir.appendingPathComponent(sub)
            guard let en = FileManager.default.enumerator(at: root, includingPropertiesForKeys: nil) else { continue }
            for case let u as URL in en where u.pathExtension == "swift" {
                if u.lastPathComponent == "WipeList.swift" { continue }
                if let t = try? String(contentsOf: u, encoding: .utf8) { out.append((u.lastPathComponent, t)) }
            }
        }
        return out
    }

    private func matches(_ pattern: String, in text: String) -> [String] {
        guard let rx = try? NSRegularExpression(pattern: pattern) else { return [] }
        let ns = text as NSString
        return rx.matches(in: text, range: NSRange(location: 0, length: ns.length)).map { ns.substring(with: $0.range(at: 1)) }
    }

    func testEverySettingsKeyIsWipedOrDeliberatelyKept() {
        let known = Set(WipeList.defaultsKeys).union(WipeList.keptDefaults).union(WipeList.insideRealFolder)
        var missing: [String] = []
        // a key is a quoted tm_/ai_/tr_ name with no dot (so "tm_trips.json" file names are not keys)
        for s in sources() {
            for k in matches("\"((?:tm_|ai_|tr_)[A-Za-z0-9_]*)\"", in: s.text) {
                let prefixOk = WipeList.defaultsPrefixes.contains { k.hasPrefix($0) } || WipeList.keptDefaultsPrefixes.contains { k.hasPrefix($0) }
                if !known.contains(k) && !prefixOk { missing.append("\(k) in \(s.name)") }
            }
            for k in matches("forKey: \"(placeFilter)\"", in: s.text) where !known.contains(k) { missing.append("\(k) in \(s.name)") }
        }
        XCTAssertTrue(missing.isEmpty, "settings keys neither wiped nor listed as kept: \(Set(missing).sorted())")
        XCTAssertTrue(Set(WipeList.defaultsKeys).isDisjoint(with: WipeList.keptDefaults))
        XCTAssertTrue(sources().count > 20, "the app sources were not found")
    }

    func testEveryKeychainServiceIsWipedOrDeliberatelyKept() {
        let known = Set(WipeList.keychainServices).union(WipeList.keptKeychainServices)
        var missing: [String] = []
        for s in sources() { for k in matches("\"(com\\.travelbuddy\\.app\\.[a-z]+)", in: s.text) where !known.contains(k) { missing.append("\(k) in \(s.name)") } }
        XCTAssertTrue(missing.isEmpty, "Keychain services neither wiped nor kept: \(Set(missing).sorted())")
    }

    func testPersonalItemsAreOnTheList() {
        for k in ["tm_allowance", "tm_taxi_name", "tm_taxi_address", "tm_hotel_phone", "tm_last_backup", "tr_cam_hist"] { XCTAssertTrue(WipeList.defaultsKeys.contains(k), k) }
        XCTAssertEqual(WipeList.folders, ["real"])
        XCTAssertTrue(WipeList.keychainServices.contains("com.travelbuddy.app.vault")); XCTAssertTrue(WipeList.keychainServices.contains("com.travelbuddy.app.medical"))
        XCTAssertFalse(WipeList.keptDefaults.contains("tr_cam_hist"))
    }
}
