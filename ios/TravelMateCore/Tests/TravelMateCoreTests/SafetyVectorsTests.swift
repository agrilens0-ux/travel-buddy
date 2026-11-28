import XCTest
@testable import TravelMateCore

final class SafetyVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/safety-vectors.json"))) as! [String: Any]
    }
    private func i(_ v: Any?) -> Int { (v as! NSNumber).intValue }
    private func l(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }

    func testStepsAndLabels() throws {
        let j = try vectors()
        XCTAssertEqual(CheckInLogic.choices, (j["choices"] as! [NSNumber]).map { $0.intValue })
        XCTAssertEqual(CheckInLogic.followUpMin, l(j["followUp"])); XCTAssertEqual(CheckInLogic.minMinutes, i(j["min"])); XCTAssertEqual(CheckInLogic.maxMinutes, i(j["max"]))
        for v in j["steps"] as! [[String: Any]] {
            let m = i(v["min"])
            XCTAssertEqual(CheckInLogic.clamp(m), i(v["clamp"]), "\(m)"); XCTAssertEqual(CheckInLogic.stepUp(m), i(v["up"]), "up \(m)")
            XCTAssertEqual(CheckInLogic.stepDown(m), i(v["down"]), "down \(m)"); XCTAssertEqual(CheckInLogic.choiceLabel(m), v["label"] as? String, "label \(m)")
        }
    }

    func testRemainingAndExtended() throws {
        let j = try vectors()
        for v in j["remaining"] as! [[String: Any]] {
            XCTAssertEqual(CheckInLogic.remainingText(deadline: l(v["deadline"]), now: l(v["now"])), v["text"] as? String, "\(v)")
            XCTAssertEqual(CheckInLogic.isDue(deadline: l(v["deadline"]), now: l(v["now"])), (v["due"] as! NSNumber).boolValue)
        }
        for v in j["extended"] as! [[String: Any]] { XCTAssertEqual(CheckInLogic.extended(deadline: l(v["deadline"]), now: l(v["now"]), addMinutes: i(v["add"])), l(v["result"])) }
    }

    func testAlertTextIsTheSameAsAndroid() throws {
        for v in try vectors()["alert"] as! [[String: Any]] {
            let t = CheckInLogic.alertText(timeText: v["time"] as! String, name: v["name"] as! String, lat: v["lat"] is NSNull ? nil : (v["lat"] as! NSNumber).doubleValue,
                                           lon: v["lon"] is NSNull ? nil : (v["lon"] as! NSNumber).doubleValue, accuracyM: v["acc"] is NSNull ? nil : Float(truncating: v["acc"] as! NSNumber), ageMinutes: l(v["age"]))
            XCTAssertEqual(t, v["text"] as? String)
        }
    }

    func testEmergencyNumbersMatchAndroidForEveryCountry() throws {
        let j = try vectors()
        for v in j["emergency"] as! [[String: Any]] {
            let c = v["country"] as! String
            XCTAssertEqual(EmergencyData.isKnown(c), (v["known"] as! NSNumber).boolValue, c)
            let want = (v["numbers"] as! [[String: Any]]).map { EmergencyNumber(label: $0["label"] as! String, number: $0["number"] as! String) }
            XCTAssertEqual(EmergencyData.forCountry(c), want, c)
        }
        XCTAssertEqual(EmergencyData.forCountry(nil), (j["nullCountry"] as! [[String: Any]]).map { EmergencyNumber(label: $0["label"] as! String, number: $0["number"] as! String) })
        XCTAssertEqual(EmergencyData.helpPhrases, j["helpPhrases"] as! [String])
    }

    func testLostPhoneListsAreIPhoneSpecificButSameShape() throws {
        let j = try vectors()
        XCTAssertEqual(CheckInLogic.lostPhoneSteps.count, (j["lostPhoneSteps"] as! [Any]).count)
        XCTAssertEqual(CheckInLogic.prepSteps.count, (j["prepSteps"] as! [Any]).count)
        XCTAssertTrue(CheckInLogic.lostPhoneSteps.joined().contains("Find My")); XCTAssertFalse(CheckInLogic.lostPhoneSteps.joined().contains("Google"))
        XCTAssertFalse(CheckInLogic.prepSteps.joined().contains("Google"))
    }
}
