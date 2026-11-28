import XCTest
@testable import TravelMateCore

final class RatesTests: XCTestCase {
    private func body(count: Int, usd: Double = 1.0, result: String = "success") -> Data {
        var r: [String: Double] = ["USD": usd]
        for i in 0..<count { r["C" + String(UnicodeScalar(65 + i / 26)!) + String(UnicodeScalar(65 + i % 26)!)] = 1.5 + Double(i) }
        return try! JSONSerialization.data(withJSONObject: ["result": result, "rates": r, "time_next_update_unix": 1_800_000_000])
    }

    func testGoodTableIsAccepted() {
        let t = Rates.parse(body(count: 60))
        XCTAssertEqual(t?.rates["USD"], 1.0); XCTAssertEqual(t?.nextUpdateMillis, 1_800_000_000_000)
    }
    func testBadTablesAreRefused() {
        XCTAssertNil(Rates.parse(body(count: 10)))                     // too few
        XCTAssertNil(Rates.parse(body(count: 60, usd: 2.0)))           // USD must be 1
        XCTAssertNil(Rates.parse(body(count: 60, result: "error")))
        XCTAssertNil(Rates.parse(Data("not json".utf8)))
    }
    func testZeroAndNegativeRatesAreDropped() {
        var r: [String: Double] = ["USD": 1.0, "ZZZ": 0, "NEG": -3]
        for i in 0..<60 { r["A\(i)"] = 2.0 }
        let d = try! JSONSerialization.data(withJSONObject: ["result": "success", "rates": r])
        let t = Rates.parse(d)
        XCTAssertNil(t?.rates["ZZZ"]); XCTAssertNil(t?.rates["NEG"]); XCTAssertNotNil(t)
    }
}
