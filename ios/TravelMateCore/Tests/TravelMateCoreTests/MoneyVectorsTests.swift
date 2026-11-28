import XCTest
@testable import TravelMateCore

/// Reproduces docs/ios/money-vectors.json (made by the Android code).
final class MoneyVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/money-vectors.json"))) as! [String: Any]
    }
    private func i64(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }

    func testSplitAndSettle() throws {
        for v in try vectors()["split"] as! [[String: Any]] {
            let name = v["name"] as! String
            let list = (v["expenses"] as! [[String: Any]]).map { Expense(title: $0["title"] as! String, amountMinor: i64($0["amountMinor"]), currency: $0["currency"] as! String, paidBy: $0["paidBy"] as! String, participants: $0["participants"] as! String, dateMillis: 0) }
            for (cur, want) in v["balances"] as! [String: [String: Any]] {
                let got = Dictionary(uniqueKeysWithValues: Splitter.balances(list, currency: cur).map { ($0.name, $0.minor) })
                XCTAssertEqual(got.count, want.count, name)
                for (k, x) in want { XCTAssertEqual(got[k], i64(x), "\(name) \(k)") }
            }
            let t = Splitter.settle(list); let want = v["transfers"] as! [[String: Any]]
            XCTAssertEqual(t.count, want.count, name)
            for (k, w) in want.enumerated() where k < t.count {
                XCTAssertEqual(t[k].from, w["from"] as? String, name); XCTAssertEqual(t[k].to, w["to"] as? String, name)
                XCTAssertEqual(t[k].amountMinor, i64(w["amountMinor"]), name); XCTAssertEqual(t[k].currency, w["currency"] as? String, name)
            }
        }
    }

    func testParseAndFormat() throws {
        let j = try vectors()
        for v in j["parse"] as! [[String: Any]] {
            let want: Int64? = v["minor"] is NSNull ? nil : i64(v["minor"])
            XCTAssertEqual(Splitter.parseMinor(v["input"] as! String), want, "parse \(v["input"]!)")
        }
        for v in j["format"] as! [[String: Any]] { XCTAssertEqual(Splitter.format(i64(v["minor"])), v["text"] as? String) }
        for v in j["formatValue"] as! [[String: Any]] { XCTAssertEqual(CurrencyLogic.format((v["value"] as! NSNumber).doubleValue, code: v["code"] as! String), v["text"] as? String, "\(v["value"]!) \(v["code"]!)") }
    }

    func testConvertAndCountries() throws {
        let j = try vectors()
        for v in j["convert"] as! [[String: Any]] {
            let rates = (v["rates"] as! [String: NSNumber]).mapValues { $0.doubleValue }
            let got = CurrencyLogic.convert((v["amount"] as! NSNumber).doubleValue, from: v["from"] as! String, to: v["to"] as! String, rates: rates)
            if v["result"] is NSNull { XCTAssertNil(got) } else { XCTAssertEqual(got!, (v["result"] as! NSNumber).doubleValue, accuracy: 1e-9) }
        }
        for v in j["currencyOf"] as! [[String: Any]] { XCTAssertEqual(CurrencyLogic.currencyOf(v["country"] as? String), v["code"] as? String, "\(v["country"]!)") }
    }

    func testCategorize() throws {
        for v in try vectors()["categorize"] as! [[String: Any]] { XCTAssertEqual(Insights.categorize(v["title"] as! String).rawValue, v["label"] as? String, v["title"] as! String) }
    }

    func testReportAndCsv() throws {
        let r = try vectors()["report"] as! [String: Any]
        let list = (r["expenses"] as! [[String: Any]]).map { o in
            Expense(title: o["title"] as! String, amountMinor: i64(o["amountMinor"]), currency: o["currency"] as! String, category: o["category"] as! String, dateMillis: i64(o["dateMillis"]), business: (o["business"] as! NSNumber).boolValue,
                    payment: o["payment"] as! String, homeMinor: o["homeMinor"] is NSNull ? nil : i64(o["homeMinor"]), homeCurrency: o["homeCurrency"] as! String) }
        let rep = ExpenseReport.build(list, from: .min, to: .max, businessOnly: false, home: "USD")
        XCTAssertEqual(rep.totalHomeMinor, i64(r["totalHomeMinor"]))
        let cats = r["byCategory"] as! [[String: Any]]
        XCTAssertEqual(rep.byCategory.map { $0.label }, cats.map { $0["label"] as! String })
        XCTAssertEqual(rep.byCategory.map { $0.minor }, cats.map { i64($0["minor"]) })
        XCTAssertEqual(rep.notConverted, (r["notConverted"] as! [String: NSNumber]).mapValues { $0.int64Value })
        XCTAssertEqual(ExpenseReport.build(list, from: .min, to: .max, businessOnly: true, home: "USD").lines.count, (r["businessOnlyCount"] as! NSNumber).intValue)
        XCTAssertEqual(ExpenseReport.csv(rep, timeZone: TimeZone(identifier: "UTC")!), r["csv"] as? String)
    }
}
