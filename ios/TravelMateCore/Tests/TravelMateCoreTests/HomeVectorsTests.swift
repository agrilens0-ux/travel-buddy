import XCTest
@testable import TravelMateCore

final class HomeVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/home-vectors.json"))) as! [String: Any]
    }
    private func n(_ v: Any?) -> NSNumber? { v is NSNull ? nil : v as? NSNumber }
    private func s(_ v: Any?) -> String? { v is NSNull ? nil : v as? String }
    private func d(_ v: Any?) -> Double { (v as! NSNumber).doubleValue }
    private func tz(_ id: String) -> TimeZone { TimeZone(identifier: id)! }
    private func epochDay(_ iso: String) -> Int64 { let p = iso.split(separator: "-").map { Int($0)! }; return ExpiryLogic.epochDay(year: p[0], month: p[1], day: p[2])! }

    func testWhatWorksNowAndWhatToSuggest() throws {
        for v in try vectors()["contexts"] as! [[String: Any]] {
            var c = TravelContext()
            c.countryIso = s(v["countryIso"]); c.mode = TravelMode(rawValue: v["mode"] as! String)!; c.zoneId = v["zoneId"] as! String; c.nowMillis = n(v["nowMillis"])!.int64Value
            c.online = n(v["online"])!.boolValue; c.unmetered = n(v["unmetered"])!.boolValue; c.batteryPercent = n(v["batteryPercent"])?.intValue; c.charging = n(v["charging"])!.boolValue; c.lowPower = n(v["lowPower"])!.boolValue
            c.offline = OfflineResources(languagePacks: Set(v["languagePacks"] as! [String]), speechModels: n(v["speechModels"])!.intValue, mapAreas: n(v["mapAreas"])!.intValue, savedPlaces: n(v["savedPlaces"])!.intValue,
                                         ratesAgeDays: n(v["ratesAgeDays"])?.int64Value, savedAnswers: n(v["savedAnswers"])!.intValue, hotelSaved: n(v["hotelSaved"])!.boolValue)
            c.nextPlanTitle = s(v["nextPlanTitle"]); c.nextPlanMillis = n(v["nextPlanMillis"])?.int64Value; c.destinationLanguages = v["destinationLanguages"] as! [String]
            c.homeCurrency = v["homeCurrency"] as! String; c.localCurrency = s(v["localCurrency"]); c.keyForAiSaved = n(v["keyForAiSaved"])!.boolValue; c.notificationsOn = n(v["notificationsOn"])!.boolValue; c.hasTelephony = n(v["hasTelephony"])!.boolValue
            let name = v["name"] as! String
            XCTAssertEqual(c.localHour, n(v["localHour"])!.intValue, name); XCTAssertEqual(c.minutesToNextPlan, n(v["minutesToNextPlan"])?.int64Value, name); XCTAssertEqual(c.missingLanguage, s(v["missingLanguage"]), name)
            let caps = (v["capabilities"] as! [[String: Any]]).map { Capability(name: $0["name"] as! String, status: CapStatus(rawValue: $0["status"] as! String)!, detail: $0["detail"] as! String, fixGroup: s($0["fixGroup"]), fixSub: s($0["fixSub"])) }
            XCTAssertEqual(Capabilities.evaluate(c), caps, name)
            func sug(_ k: String) -> [Suggestion] { (v[k] as! [[String: Any]]).map { Suggestion(text: $0["text"] as! String, group: $0["group"] as! String, sub: $0["sub"] as! String, priority: n($0["priority"])!.intValue) } }
            XCTAssertEqual(Capabilities.suggestions(c), sug("suggestions"), name); XCTAssertEqual(Capabilities.suggestions(c, limit: 10), sug("suggestions10"), name)
        }
    }

    func testSpendingSummaryInTwoZones() throws {
        let j = try vectors()
        let list = (j["expenses"] as! [[String: Any]]).map { o in Expense(title: o["title"] as! String, amountMinor: n(o["amountMinor"])!.int64Value, currency: o["currency"] as! String, category: o["category"] as! String, paidBy: o["paidBy"] as! String, participants: o["participants"] as! String, dateMillis: n(o["dateMillis"])!.int64Value,
            business: n(o["business"])!.boolValue, homeMinor: n(o["homeMinor"])?.int64Value, homeCurrency: o["homeCurrency"] as! String) }
        let rates = (j["rates"] as! [String: NSNumber]).mapValues { $0.doubleValue }
        for zone in ["UTC", "Asia/Ho_Chi_Minh"] {
            let w = j["summary_\(zone)"] as! [String: Any]
            let r = Insights.summarize(list, home: "USD", rates: rates, today: epochDay("2026-11-26"), zone: tz(zone))
            XCTAssertEqual(r.total, d(w["total"]), accuracy: 1e-9, zone); XCTAssertEqual(r.unconverted, n(w["unconverted"])!.intValue); XCTAssertEqual(r.dailyAverage, d(w["dailyAverage"]), accuracy: 1e-9, zone)
            XCTAssertEqual(r.biggestTitle, s(w["biggestTitle"])); XCTAssertEqual(r.biggestAmount, d(w["biggestAmount"]), accuracy: 1e-9); XCTAssertEqual(r.businessTotal, d(w["businessTotal"]), accuracy: 1e-9)
            let slices = w["slices"] as! [[String: Any]]
            XCTAssertEqual(r.slices.map { $0.cat.rawValue }, slices.map { $0["cat"] as! String }, zone)
            for (a, b) in zip(r.slices, slices) { XCTAssertEqual(a.amount, d(b["amount"]), accuracy: 1e-9, zone) }
            let pd = w["perDay"] as! [[String: Any]]
            XCTAssertEqual(r.perDay.map { ExpiryLogic.format($0.day) }, pd.map { $0["day"] as! String }, zone)
            for (a, b) in zip(r.perDay, pd) { XCTAssertEqual(a.amount, d(b["amount"]), accuracy: 1e-9, zone) }
            let bd = Insights.byDay(list, home: "USD", rates: rates, zone: tz(zone)); let wbd = j["byDay_\(zone)"] as! [[String: Any]]
            XCTAssertEqual(bd.map { ExpiryLogic.format($0.day) }, wbd.map { $0["day"] as! String }, zone)
            for (a, b) in zip(bd, wbd) { XCTAssertEqual(a.amount, d(b["amount"]), accuracy: 1e-9, zone) }
        }
        let e = j["emptySummary"] as! [String: Any]
        let es = Insights.summarize([], home: "USD", rates: rates, today: epochDay("2026-11-26"), zone: tz("UTC"))
        XCTAssertEqual(es.total, 0); XCTAssertEqual(es.dailyAverage, 0); XCTAssertNil(es.biggestTitle); XCTAssertEqual(es.perDay.count, n(e["perDayCount"])!.intValue)
    }

    func testPerPersonBudgetCsvAndNudges() throws {
        let j = try vectors(); let rates: [String: Double] = ["USD": 1, "EUR": 0.9, "VND": 25_000]
        let l = [Expense(title: "A", amountMinor: 3000, currency: "USD", paidBy: "Raj", participants: "Raj, Asha, Raj", dateMillis: 0), Expense(title: "B", amountMinor: 1000, currency: "USD", paidBy: "Asha", participants: "", dateMillis: 0), Expense(title: "C", amountMinor: 600, currency: "USD", paidBy: " ", participants: "", dateMillis: 0)]
        let pp = Insights.perPerson(l, home: "USD", rates: rates); let wpp = j["perPerson"] as! [[String: Any]]
        XCTAssertEqual(pp.map { $0.name }, wpp.map { $0["name"] as! String }); for (a, b) in zip(pp, wpp) { XCTAssertEqual(a.amount, d(b["amount"]), accuracy: 1e-9) }
        for v in j["budget"] as! [[String: Any]] { XCTAssertEqual(Insights.budgetUsed(spent: d(v["spent"]), budget: d(v["budget"])), d(v["used"]), accuracy: 1e-12) }

        let list = (j["expenses"] as! [[String: Any]]).map { o in Expense(title: o["title"] as! String, amountMinor: n(o["amountMinor"])!.int64Value, currency: o["currency"] as! String, category: o["category"] as! String, paidBy: o["paidBy"] as! String, participants: o["participants"] as! String, dateMillis: n(o["dateMillis"])!.int64Value,
            business: n(o["business"])!.boolValue, homeMinor: n(o["homeMinor"])?.int64Value, homeCurrency: o["homeCurrency"] as! String) }
        let csv = j["csv"] as! [String: Any]; let utc = tz("UTC")
        XCTAssertEqual(Insights.toCsv(list, businessOnly: false, zone: utc), csv["all"] as? String); XCTAssertEqual(Insights.toCsv(list, businessOnly: true, zone: utc), csv["business"] as? String)
        let tricky = [Expense(title: "=cmd|' /C calc'!A0", amountMinor: 100, currency: "USD", category: "Food", paidBy: "A, \"B\"", participants: "x\ny", dateMillis: Int64(1_795_669_200_000)), Expense(title: "+1", amountMinor: 5, currency: "USD", paidBy: "Me", participants: "Me", dateMillis: Int64(1_795_669_200_000))]
        XCTAssertEqual(Insights.toCsv(tricky, businessOnly: false, zone: utc), csv["tricky"] as? String)

        for v in j["nudge"] as! [[String: Any]] {
            XCTAssertEqual(BackupNudge.due(hasData: n(v["hasData"])!.boolValue, installDay: n(v["installDay"])!.int64Value, lastBackupDay: n(v["lastBackupDay"])?.int64Value, lastNudgeDay: n(v["lastNudgeDay"])?.int64Value, today: n(v["today"])!.int64Value), n(v["due"])!.boolValue, "\(v)")
        }
        for v in j["nudgeMessage"] as! [[String: Any]] { XCTAssertEqual(BackupNudge.message(daysSinceBackup: n(v["days"])?.int64Value), v["text"] as? String) }
    }
}
