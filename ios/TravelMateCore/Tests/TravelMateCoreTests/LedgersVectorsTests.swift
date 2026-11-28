import XCTest
@testable import TravelMateCore

/// Reproduces docs/ios/ledgers-vectors.json (made by the Android code).
final class LedgersVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/ledgers-vectors.json"))) as! [String: Any]
    }
    private func i64(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }
    private func dbl(_ v: Any?) -> Double { (v as! NSNumber).doubleValue }
    private func opt(_ v: Any?) -> String? { v is NSNull ? nil : (v as? String) }
    private func strs(_ v: Any?) -> [String] { v as! [String] }

    private func expenses(_ j: [String: Any]) -> [Expense] {
        (j["expenses"] as! [[String: Any]]).map { o in
            Expense(title: o["title"] as! String, amountMinor: i64(o["amountMinor"]), currency: o["currency"] as! String, category: o["category"] as! String, paidBy: "Me", participants: "Me", dateMillis: i64(o["dateMillis"]),
                    business: (o["business"] as! NSNumber).boolValue, payment: o["payment"] as! String, homeMinor: o["homeMinor"] is NSNull ? nil : i64(o["homeMinor"]), homeCurrency: o["homeCurrency"] as! String, ledger: o["ledger"] as! String)
        }
    }
    private func rates(_ j: [String: Any]) -> [String: Double] { (j["rates"] as! [String: Any]).mapValues { dbl($0) } }

    func testHeadingRules() throws {
        let j = try vectors(); let list = expenses(j)
        for v in j["clean"] as! [[String: Any]] { XCTAssertEqual(Ledgers.clean(v["input"] as! String), opt(v["output"]), "clean \(v["input"]!)") }
        for v in j["stored"] as! [[String: Any]] { XCTAssertEqual(Ledgers.stored(v["input"] as! String), v["output"] as? String, "stored \(v["input"]!)") }
        let n = j["names"] as! [String: Any]
        XCTAssertEqual(Ledgers.names(list), strs(n["plain"]))
        XCTAssertEqual(Ledgers.names(list, extra: ["goa TRIP", "Spain", " ", "business"]), strs(n["extra"]))
        let known = Ledgers.names(list)
        for v in j["canonical"] as! [[String: Any]] { XCTAssertEqual(Ledgers.canonical(v["input"] as! String, known: known), opt(v["output"]), "canonical \(v["input"]!)") }
        let f = j["filter"] as! [String: Any]
        XCTAssertEqual(Ledgers.filter(list, ledger: "GOA trip").count, Int(i64(f["goa"]))); XCTAssertEqual(Ledgers.filter(list, ledger: nil).count, Int(i64(f["all"]))); XCTAssertEqual(Ledgers.filter(list, ledger: "Personal").count, Int(i64(f["personal"])))
        let want = j["totals"] as! [[String: Any]]; let got = Ledgers.totals(list, home: "USD", rates: rates(j), extra: ["Empty one"])
        XCTAssertEqual(got.count, want.count)
        for (g, w) in zip(got, want) { XCTAssertEqual(g.name, w["name"] as? String); XCTAssertEqual(g.count, Int(i64(w["count"]))); XCTAssertEqual(g.total, dbl(w["total"]), accuracy: 1e-9); XCTAssertEqual(g.unconverted, Int(i64(w["unconverted"]))) }
        for v in j["nameText"] as! [[String: Any]] {
            if let raw = v["raw"] as? String { XCTAssertEqual(Ledgers.decodeNames(raw), strs(v["decoded"]), "decode \(raw)") }
            if let l = v["list"] as? [String] { XCTAssertEqual(Ledgers.encodeNames(l), v["encoded"] as? String) }
        }
    }

    func testSummary() throws {
        let j = try vectors(); let list = expenses(j)
        for v in j["summary"] as! [[String: Any]] {
            let z = TimeZone(identifier: v["zone"] as! String)!; let led = opt(v["ledger"]); let tag = "\(v["zone"]!) \(led ?? "all")"
            let s = ExpenseSummary.build(Ledgers.filter(list, ledger: led), home: "USD", rates: rates(j), zone: z)
            XCTAssertEqual(s.total, dbl(v["total"]), accuracy: 1e-9, tag); XCTAssertEqual(s.count, Int(i64(v["count"])), tag)
            XCTAssertEqual(s.business, dbl(v["business"]), accuracy: 1e-9, tag); XCTAssertEqual(s.personal, dbl(v["personal"]), accuracy: 1e-9, tag)
            func same(_ got: [(name: String, amount: Double)], _ key: String) {
                let want = v[key] as! [[String: Any]]; XCTAssertEqual(got.count, want.count, "\(tag) \(key)")
                for (g, w) in zip(got, want) { XCTAssertEqual(g.name, w["name"] as? String, "\(tag) \(key)"); XCTAssertEqual(g.amount, dbl(w["amount"]), accuracy: 1e-9, "\(tag) \(key)") }
            }
            same(s.byCategory, "byCategory"); same(s.byPayment, "byPayment"); same(s.byLedger, "byLedger")
            let days = v["byDay"] as! [[String: Any]]; XCTAssertEqual(s.byDay.count, days.count, tag)
            for (g, w) in zip(s.byDay, days) { XCTAssertEqual(ExpiryLogic.format(g.day), w["day"] as? String, tag); XCTAssertEqual(g.amount, dbl(w["amount"]), accuracy: 1e-9, tag) }
            XCTAssertEqual(s.notConverted, (v["notConverted"] as! [String: Any]).mapValues { i64($0) }, tag)
        }
    }

    func testReports() throws {
        let j = try vectors(); let list = expenses(j)
        for v in j["report"] as! [[String: Any]] {
            let z = TimeZone(identifier: v["zone"] as! String)!; let led = opt(v["ledger"]); let bo = (v["businessOnly"] as! NSNumber).boolValue; let tag = "\(v["zone"]!) \(led ?? "all") \(bo)"
            let r = ExpenseReport.build(list, from: .min, to: .max, businessOnly: bo, home: "USD", ledger: led)
            XCTAssertEqual(r.lines.count, Int(i64(v["lines"])), tag); XCTAssertEqual(r.totalHomeMinor, i64(v["total"]), tag); XCTAssertEqual(r.businessHomeMinor, i64(v["business"]), tag)
            let cats = v["byCategory"] as! [[String: Any]]; XCTAssertEqual(r.byCategory.count, cats.count, tag)
            for (g, w) in zip(r.byCategory, cats) { XCTAssertEqual(g.label, w["name"] as? String, tag); XCTAssertEqual(g.minor, i64(w["minor"]), tag) }
            XCTAssertEqual(r.notConverted, (v["notConverted"] as! [String: Any]).mapValues { i64($0) }, tag)
            XCTAssertEqual(ExpenseReport.csv(r, timeZone: z), v["csv"] as? String, tag)
            XCTAssertEqual(ExpenseReport.csv(r, timeZone: z, withHeading: true), v["csvHeading"] as? String, tag)
            let secs = v["sections"] as! [[String: Any]]; let got = ExpenseReport.sections(r, periodText: "Everything", businessOnly: bo, timeZone: z)
            XCTAssertEqual(got.count, secs.count, tag)
            for (g, w) in zip(got, secs) { XCTAssertEqual(g.title, w["title"] as? String, tag); XCTAssertEqual(g.lines, strs(w["lines"]), "\(tag) \(g.title)") }
        }
    }

    func testPeriodStarts() throws {
        let p = try vectors()["periods"] as! [String: Any]; let now = i64(p["now"])
        let all: [String: ExpenseReport.Period] = ["WEEK": .week, "MONTH": .month, "THIS_MONTH": .thisMonth, "ALL": .all]
        for v in p["starts"] as! [[String: Any]] {
            let period = all[v["period"] as! String]!
            XCTAssertEqual(period.label, v["label"] as? String)
            XCTAssertEqual(ExpenseReport.start(period, now: now, zone: TimeZone(identifier: v["zone"] as! String)!), i64(v["start"]), "\(v["zone"]!) \(v["period"]!)")
        }
    }

    func testPairs() throws {
        let j = try vectors()
        var list: [RateTrend.Pair] = []
        for v in j["savePair"] as! [[String: Any]] {
            let r = CurrencyPairs.save(list, from: v["from"] as! String, to: v["to"] as! String); list = r.list
            XCTAssertEqual(r.saved, (v["saved"] as! NSNumber).boolValue); XCTAssertEqual(r.message, v["message"] as? String); XCTAssertEqual(r.list.map { $0.key }, strs(v["list"]))
        }
        let s = j["pairSearch"] as! [String: Any]
        let all = CurrencyPairs.codes(["USD": 1.0, "VND": 25_000.0, "INR": 83.0, "EUR": 0.9, "THB": 35.0, "bad": 1.0])
        XCTAssertEqual(all, strs(s["codes"]))
        XCTAssertEqual(CurrencyPairs.codes([:]).contains("USD") && CurrencyPairs.codes([:]).contains("VND"), (s["commonHasUsdVnd"] as! NSNumber).boolValue)
        for q in s["queries"] as! [[String: Any]] { XCTAssertEqual(CurrencyPairs.search(all, q["query"] as! String), strs(q["result"]), "search \(q["query"]!)") }
        XCTAssertEqual(CurrencyPairs.search(all, "", prefer: ["VND"]), strs(s["preferred"]))
        let n = s["names"] as! [String: Any]
        for (k, w) in n { XCTAssertEqual(CurrencyPairs.name(k), w as? String, "name \(k)") }
    }
}
