import XCTest
@testable import TravelMateCore

final class ToolsVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/tools-vectors.json"))) as! [String: Any]
    }
    private func s(_ v: Any?) -> String? { v is NSNull || v == nil ? nil : v as? String }
    private func b(_ v: Any?) -> Bool { (v as! NSNumber).boolValue }
    private func d(_ v: Any?) -> Double { (v as! NSNumber).doubleValue }
    private func i(_ v: Any?) -> Int { (v as! NSNumber).intValue }
    private func l(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }
    private func ol(_ v: Any?) -> Int64? { v is NSNull || v == nil ? nil : l(v) }
    private func od(_ v: Any?) -> Double? { v is NSNull || v == nil ? nil : d(v) }
    private func strs(_ v: Any?) -> [String] { (v as! [Any]).map { $0 as! String } }
    private func near(_ a: [Double], _ b: [Double], _ tag: String) { XCTAssertEqual(a.count, b.count, tag); for (x, y) in zip(a, b) { XCTAssertEqual(x, y, accuracy: 1e-9, tag) } }
    private func day(_ iso: String) -> Int64 { let p = iso.split(separator: "-").map { Int($0)! }; return ExpiryLogic.epochDay(year: p[0], month: p[1], day: p[2])! }
    private func tz(_ id: String) -> TimeZone { TimeZone(identifier: id)! }
    private func date(_ iso: String) -> Date { ISO8601DateFormatter().date(from: iso)! }

    func testReceiptsPricesAndTickets() throws {
        let j = try vectors()
        for v in j["receipts"] as! [[String: Any]] { let r = ReceiptParser.parse(strs(v["lines"])); XCTAssertEqual(r, ReceiptParser.Result(total: s(v["total"]), merchant: s(v["merchant"]), currency: s(v["currency"])), "\(v["lines"]!)") }
        for v in j["normalize"] as! [[String: Any]] { XCTAssertEqual(ReceiptParser.normalize(v["raw"] as! String), s(v["result"]), "'\(v["raw"]!)'") }
        for v in j["prices"] as! [[String: Any]] {
            let t = v["text"] as! String; let tag = "'\(t)'"
            near(Prices.extract(t), (v["amounts"] as! [NSNumber]).map { $0.doubleValue }, tag); near(Prices.extract(t, max: 2), (v["amounts2"] as! [NSNumber]).map { $0.doubleValue }, tag)
            let conv = Prices.convertAll(t, from: "VND", to: "USD", rates: ["USD": 1.0, "VND": 25_000.0]); let want = v["converted"] as! [[String: Any]]
            XCTAssertEqual(conv.count, want.count, tag); for (a, w) in zip(conv, want) { XCTAssertEqual(a.original, d(w["original"]), accuracy: 1e-9, tag); XCTAssertEqual(a.inHome, d(w["inHome"]), accuracy: 1e-12, tag) }
            XCTAssertEqual(Prices.convertAll(t, from: "VND", to: "USD", rates: [:]).count, i(v["noRate"]), tag)
        }
        for v in j["dates"] as! [[String: Any]] { XCTAssertEqual(DocParser.dates(v["text"] as! String).map { ExpiryLogic.format($0) }, strs(v["dates"]), "'\(v["text"]!)'") }
        for v in j["tickets"] as! [[String: Any]] {
            let r = DocParser.parse(strs(v["lines"]))
            XCTAssertEqual(r, DocParser.Result(type: s(v["type"]), title: s(v["title"]), reference: s(v["reference"]), dateIso: s(v["date"]), notes: v["notes"] as! String), "\(v["lines"]!)")
        }
    }

    func testPayingBatteryReadiness() throws {
        let j = try vectors(); let rates: [String: Double] = ["USD": 1.0, "VND": 25_000.0, "EUR": 0.9]
        for v in j["payment"] as! [[String: Any]] {
            let r = PaymentCompare.compare(amountLocal: d(v["amount"]), local: v["local"] as! String, home: v["home"] as! String, rates: rates, cardFxPct: 3, atmFlatLocal: 50_000, atmFxPct: 2, deskMarginPct: 8)
            XCTAssertEqual(r != nil, b(v["ok"]), "\(v)")
            if let r = r { let w = v["options"] as! [[String: Any]]; XCTAssertEqual(r.map { $0.name }, w.map { $0["name"] as! String }); XCTAssertEqual(r.map { $0.note }, w.map { $0["note"] as! String })
                for (a, x) in zip(r, w) { XCTAssertEqual(a.totalHome, d(x["total"]), accuracy: 1e-9); XCTAssertEqual(a.extraHome, d(x["extra"]), accuracy: 1e-9) } }
        }
        for v in j["lowPower"] as! [[String: Any]] { XCTAssertEqual(LowPowerLogic.effective(mode: v["mode"] as! String, levelPercent: i(v["level"]), charging: b(v["charging"])), b(v["on"]), "\(v)") }
        XCTAssertEqual(["auto", "on", "off", ""].map { LowPowerLogic.label($0) }, strs(j["lowPowerLabels"]))
        let inputs = [ReadinessInput(needsLanguage: false, languageReady: false, speechApplicable: false, speechReady: false, mapSaved: false, currencyNeeded: false, ratesAgeDays: nil, passportDaysLeft: nil, contacts: 0, backupDaysAgo: nil, notificationsOn: false),
                      ReadinessInput(needsLanguage: true, languageReady: true, speechApplicable: true, speechReady: true, mapSaved: true, currencyNeeded: true, ratesAgeDays: 0, passportDaysLeft: 400, contacts: 2, backupDaysAgo: 5, notificationsOn: true),
                      ReadinessInput(needsLanguage: true, languageReady: false, speechApplicable: true, speechReady: false, mapSaved: false, currencyNeeded: true, ratesAgeDays: 5, passportDaysLeft: 100, contacts: 0, backupDaysAgo: 45, notificationsOn: true),
                      ReadinessInput(needsLanguage: true, languageReady: true, speechApplicable: false, speechReady: false, mapSaved: true, currencyNeeded: true, ratesAgeDays: 2, passportDaysLeft: 0, contacts: 1, backupDaysAgo: 30, notificationsOn: true),
                      ReadinessInput(needsLanguage: false, languageReady: false, speechApplicable: false, speechReady: false, mapSaved: true, currencyNeeded: true, ratesAgeDays: 1, passportDaysLeft: -3, contacts: 1, backupDaysAgo: 31, notificationsOn: false),
                      ReadinessInput(needsLanguage: false, languageReady: false, speechApplicable: false, speechReady: false, mapSaved: true, currencyNeeded: true, ratesAgeDays: 1, passportDaysLeft: 183, contacts: 1, backupDaysAgo: 31, notificationsOn: false)]
        let want = j["readiness"] as! [[String: Any]]; XCTAssertEqual(inputs.count, want.count)
        for (inp, w) in zip(inputs, want) {
            let items = Readiness.evaluate(inp); XCTAssertEqual(Readiness.percent(items), i(w["percent"]))
            XCTAssertEqual(items, (w["items"] as! [[String: Any]]).map { Readiness.Item(ok: b($0["ok"]), title: $0["title"] as! String, detail: $0["detail"] as! String, fixGroup: s($0["fixGroup"]), fixSub: s($0["fixSub"])) }, "\(w["percent"]!)")
        }
        XCTAssertEqual(Readiness.percent([]), i(j["readinessEmpty"]))
    }

    func testCountryGuideTimeAndFacts() throws {
        let j = try vectors()
        let ess = j["essentials"] as! [[String: Any]]
        XCTAssertEqual(Essentials.byCountry.count, ess.count)
        for v in ess { XCTAssertEqual(Essentials.byCountry[v["country"] as! String], Essential(plugs: v["plugs"] as! String, volts: i(v["volts"]), hz: i(v["hz"]), drive: v["drive"] as! String, tipping: v["tipping"] as! String, dial: v["dial"] as! String), "\(v["country"]!)") }
        for v in j["essentialsLookup"] as! [[String: Any]] { XCTAssertEqual(Essentials.forCountry(s(v["iso"])) != nil, b(v["found"]), "\(v["iso"] ?? "nil")") }
        XCTAssertEqual(Essentials.tippingChecked.sorted(), strs(j["tippingChecked"])); XCTAssertEqual(Essentials.tippingCheckedOn, j["tippingCheckedOn"] as? String)
        for v in j["powerAdvice"] as! [[String: Any]] { XCTAssertEqual(Essentials.powerAdvice(home: Essentials.forCountry(v["home"] as? String)!, dest: Essentials.forCountry(v["dest"] as? String)!), v["advice"] as? String, "\(v["home"]!)>\(v["dest"]!)") }

        let home = tz("Asia/Kolkata"); let at = date("2027-01-15T06:00:00Z")
        for v in j["time"] as! [[String: Any]] {
            let away = tz(v["away"] as! String); let diff = TimeLogic.diffHours(home: home, away: away, at: at); let tag = v["away"] as! String
            XCTAssertEqual(diff, d(v["diff"]), accuracy: 1e-9, tag); XCTAssertEqual(TimeLogic.jetLagDays(diff), i(v["jetLag"]), tag)
            XCTAssertEqual(TimeLogic.overlap(home: home, away: away, epochDay: day("2027-01-15")), (v["overlap"] as! [NSNumber]).map { $0.boolValue }, tag)
            XCTAssertEqual(TimeLogic.overlap(home: home, away: away, epochDay: day("2027-07-15"), from: 8, to: 20), (v["overlap8"] as! [NSNumber]).map { $0.boolValue }, tag)
        }
        for v in j["jetLag"] as! [[String: Any]] { XCTAssertEqual(TimeLogic.jetLagDays(d(v["diff"])), i(v["days"]), "\(v["diff"]!)") }

        let intel = j["intel"] as! [String: Any]
        for v in intel["bundled"] as! [[String: Any]] {
            let recs = Intel.bundled(country: s(v["country"]), languages: strs(v["languages"]), currency: s(v["currency"]))
            XCTAssertEqual(recs, (v["records"] as! [[String: Any]]).map { IntelRecord(category: $0["category"] as! String, title: $0["title"] as! String, body: $0["body"] as! String, source: $0["source"] as! String, lastVerified: s($0["lastVerified"]), validity: $0["validity"] as! String, live: b($0["live"])) }, "\(v["country"] ?? "nil")")
        }
        XCTAssertEqual(Intel.all, strs(intel["categories"])); XCTAssertEqual(Intel.checkedOn, intel["checkedOn"] as? String); XCTAssertEqual(Intel.officialLinks.map { "\($0.0)|\($0.1)" }, strs(intel["links"]))
        let h = j["holidays"] as! [String: Any]; let parsed = Intel.parseHolidays(h["json"] as! String)
        XCTAssertEqual(parsed.map { "\($0.date)|\($0.name)" }, strs(h["parsed"])); XCTAssertEqual(Intel.parseHolidays("not json").count, (h["bad"] as! [Any]).count)
        XCTAssertEqual(Intel.upcoming(parsed, today: "2027-03-01").map { "\($0.date)|\($0.name)" }, strs(h["upcoming"])); XCTAssertEqual(Intel.upcoming(parsed, today: "2027-01-01", limit: 1).map { $0.date }, strs(h["upcoming1"]))
    }

    func testWeatherAndRates() throws {
        let j = try vectors(); let w = j["weather"] as! [String: Any]
        XCTAssertEqual([WeatherLogic.url(lat: 21.0285, lon: 105.8542), WeatherLogic.url(lat: -33.8688, lon: 151.2093), WeatherLogic.url(lat: 0.005, lon: -0.005)], strs(w["url"]))
        let days = WeatherLogic.parse(w["json"] as! String); let wd = w["days"] as! [[String: Any]]; XCTAssertEqual(days.count, wd.count)
        for (a, x) in zip(days, wd) { XCTAssertEqual(a, WeatherDay(date: x["date"] as! String, maxC: d(x["maxC"]), minC: d(x["minC"]), rainMm: d(x["rainMm"]), rainChance: i(x["rainChance"]), code: i(x["code"]))); XCTAssertEqual(WeatherLogic.dayLabel(a.date), x["label"] as? String) }
        XCTAssertEqual(WeatherLogic.summary(days), w["summary"] as? String); XCTAssertEqual(WeatherLogic.summary([]), w["summaryEmpty"] as? String)
        XCTAssertEqual(WeatherLogic.packingExtras(days), strs(w["extras"])); XCTAssertEqual(WeatherLogic.packingExtras([]).count, (w["extrasEmpty"] as! [Any]).count)
        for v in w["describe"] as! [[String: Any]] { XCTAssertEqual(WeatherLogic.describe(i(v["code"])), v["text"] as? String, "\(v["code"]!)") }
        XCTAssertEqual(["nope", "{}", "{\"daily\":{}}", "{\"daily\":{\"time\":[\"2027-01-01\"]}}"].map { WeatherLogic.parse($0).count }, (w["bad"] as! [NSNumber]).map { $0.intValue })
        for v in w["stale"] as! [[String: Any]] { XCTAssertEqual(WeatherLogic.isStale(fetchedAtMillis: l(v["fetched"]), nowMillis: l(v["now"]), hours: i(v["hours"])), b(v["stale"]), "\(v)") }
        XCTAssertEqual(WeatherLogic.dayLabel("soon"), w["dayLabelBad"] as? String)

        let r = j["rates"] as! [String: Any]
        for v in r["favs"] as! [[String: Any]] { let p = RateTrend.parseFavourites(s(v["raw"])); XCTAssertEqual(p.map { $0.key }, strs(v["parsed"]), "\(v["raw"] ?? "nil")"); XCTAssertEqual(RateTrend.encodeFavourites(p), v["encoded"] as? String) }
        let base = RateTrend.parseFavourites("USD>VND,EUR>INR,GBP>JPY,AUD>CAD,CHF>SEK,NOK>DKK")
        for v in r["add"] as! [[String: Any]] { let k = (v["pair"] as! String).components(separatedBy: ">"); XCTAssertEqual(RateTrend.add(base, RateTrend.Pair(k[0], k[1])).map { $0.key }, strs(v["result"]), "\(v["pair"]!)") }
        let rates: [String: Double] = ["USD": 1.0, "VND": 25_000.0, "EUR": 0.9]
        let h0 = RateTrend.record([:], today: 20780, rates: rates, tracked: ["VND", "EUR", "XXX"]); let h1 = RateTrend.record(h0, today: 20781, rates: ["USD": 1.0, "VND": 25_500.0, "EUR": 0.91], tracked: ["VND", "EUR", "USD"]); let h2 = RateTrend.record(h1, today: 20781 + 40, rates: rates, tracked: ["VND"])
        let hist = r["history"] as! [String: Any]
        XCTAssertEqual(RateTrend.decodeHistory(hist["h0"] as? String), h0); XCTAssertEqual(RateTrend.decodeHistory(hist["h1"] as? String), h1); XCTAssertEqual(RateTrend.decodeHistory(hist["h2"] as? String), h2)
        XCTAssertEqual(RateTrend.decodeHistory(RateTrend.encodeHistory(h1)), h1); XCTAssertEqual(RateTrend.decodeHistory("junk").count, i(hist["bad"])); XCTAssertEqual(RateTrend.decodeHistory(nil).count, i(hist["empty"]))
        near(RateTrend.series(h1, from: "USD", to: "VND"), (hist["series"] as! [NSNumber]).map { $0.doubleValue }, "series"); XCTAssertEqual(RateTrend.series(h1, from: "USD", to: "XXX").count, (hist["seriesNone"] as! [Any]).count)
        XCTAssertEqual(RateTrend.changePercent(RateTrend.series(h1, from: "USD", to: "VND")), od(hist["change"]))     // one day has no USD, so there is no trend yet: both sides say nothing
        for v in r["unit"] as! [[String: Any]] { XCTAssertEqual(RateTrend.unitFor(od(v["one"])), d(v["unit"]), "\(v)") }
        for v in r["widget"] as! [[String: Any]] {
            let useRates = v["empty"] == nil ? rates : [:]; let out = RateTrend.widgetLines(from: s(v["from"]), to: s(v["to"]), rates: useRates, ageDays: ol(v["age"]))
            XCTAssertEqual(out.0, v["line1"] as? String, "\(v)"); XCTAssertEqual(out.1, v["line2"] as? String, "\(v)")
        }
        for v in r["change"] as! [[String: Any]] { let p = RateTrend.changePercent((v["series"] as! [NSNumber]).map { $0.doubleValue }); XCTAssertEqual(p, od(v["pct"])); XCTAssertEqual(RateTrend.describeChange(p), v["text"] as? String) }
        for v in r["fresh"] as! [[String: Any]] { let f = RateTrend.freshness(ol(v["age"]), hasRates: b(v["has"])); XCTAssertEqual(f.rawValue, v["freshness"] as? String); XCTAssertEqual(RateTrend.badge(f, ol(v["age"])), v["badge"] as? String) }
    }

    func testClientsCardsSheetAndStays() throws {
        let j = try vectors(); let c = j["clients"] as! [String: Any]
        let clients = (c["data"] as! [[String: Any]]).map { Client(id: l($0["id"]), name: $0["name"] as! String, company: $0["company"] as! String, role: $0["role"] as! String, phone: $0["phone"] as! String, email: $0["email"] as! String, notes: $0["notes"] as! String, metMillis: l($0["metMillis"]), tags: $0["tags"] as! String) }
        for v in c["tags"] as! [[String: Any]] { XCTAssertEqual(ClientTools.tags(v["raw"] as! String), strs(v["tags"]), "'\(v["raw"]!)'"); XCTAssertEqual(ClientTools.encodeTags(ClientTools.tags(v["raw"] as! String)), v["encoded"] as? String) }
        XCTAssertEqual(ClientTools.allTags(clients), strs(c["allTags"]))
        for v in c["filter"] as! [[String: Any]] { XCTAssertEqual(ClientTools.filter(clients, query: v["query"] as! String, tag: s(v["tag"])).map { $0.id }, (v["ids"] as! [NSNumber]).map { $0.int64Value }, "\(v)") }
        XCTAssertEqual(ClientTools.vCard(clients), c["vcard"] as? String); XCTAssertEqual(ClientTools.vCard([]), c["vcardEmpty"] as? String); XCTAssertEqual(ClientTools.csv(clients), c["csv"] as? String); XCTAssertEqual(ClientTools.csv([]), c["csvEmpty"] as? String)

        let evs = (j["prepEvents"] as! [[String: Any]]).map { PlanEvent(id: l($0["id"]), title: $0["title"] as! String, timeMillis: l($0["timeMillis"]), notes: $0["notes"] as! String, clientId: ol($0["clientId"])) }; let now = l(j["prepNow"])
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = tz("UTC"); f.dateFormat = "d MMM yyyy"; let fmt: (Int64) -> String = { f.string(from: Date(timeIntervalSince1970: Double($0) / 1000)) }
        let cases: [(Client?, PlanEvent, [PlanEvent])] = [(clients[0], evs[0], evs), (clients[1], PlanEvent(id: 20, title: "M2", timeMillis: now, clientId: 2), [PlanEvent(id: 20, title: "M2", timeMillis: now, clientId: 2)]), (nil, evs[0], evs), (clients[2], PlanEvent(id: 30, title: "M3", timeMillis: now, clientId: 3), [PlanEvent(id: 30, title: "M3", timeMillis: now, clientId: 3)])]
        for (k, v) in (j["prep"] as! [[String: Any]]).enumerated() { XCTAssertEqual(ClientTools.prepCard(client: cases[k].0, meeting: cases[k].1, all: cases[k].2, now: now, format: fmt), strs(v["lines"]), "prep \(k)") }
        for v in j["cards"] as! [[String: Any]] { XCTAssertEqual(CardParser.parse(strs(v["lines"])), CardParser.Parsed(name: v["name"] as! String, company: v["company"] as! String, role: v["role"] as! String, phone: v["phone"] as! String, email: v["email"] as! String), "\(v["lines"]!)") }

        let ts = j["tripSheet"] as! [String: Any]
        let docs = (ts["docs"] as! [[String: Any]]).map { DocumentItem(id: l($0["id"]), type: $0["type"] as! String, title: $0["title"] as! String, expiryDay: ol($0["expiryDay"])) }
        let contacts = [EmergencyContact(id: 1, name: "Mum", phone: "+91 98", note: "home"), EmergencyContact(id: 2, name: "Dad", phone: "+91 99")]
        let events = [PlanEvent(id: 1, title: "Past", timeMillis: now - 10 * 3_600_000), PlanEvent(id: 2, title: "Dinner", timeMillis: now + 3_600_000, notes: "Table\nby window"), PlanEvent(id: 3, title: "Flight", timeMillis: now + 90_000_000, notes: String(repeating: "x", count: 200))]
        func secs(_ a: Any?) -> [TripSheet.Section] { (a as! [[String: Any]]).map { TripSheet.Section(title: $0["title"] as! String, lines: strs($0["lines"])) } }
        XCTAssertEqual(TripSheet.sections(countryName: "Vietnam", hotel: .init(name: "Hotel Lotus", address: "12 Lake St", phone: "+84 24 111"), events: events, docs: docs, contacts: contacts, emergency: EmergencyData.forCountry("vn"), now: now, zone: tz("UTC"), today: 20784, noteLines: 3), secs(ts["full"]))
        XCTAssertEqual(TripSheet.sections(countryName: nil, hotel: .init(name: "", address: "", phone: ""), events: [], docs: [], contacts: [], emergency: EmergencyData.forCountry(nil), now: now, zone: tz("UTC"), today: 20784, noteLines: 2), secs(ts["minimal"]))
        for v in ts["wrap"] as! [[String: Any]] { XCTAssertEqual(TripSheet.wrap(v["text"] as! String, width: i(v["width"])), strs(v["lines"]), "'\(v["text"]!)' \(v["width"]!)") }

        let t = j["travels"] as! [String: Any]
        let stays = (t["stays"] as! [[String: Any]]).map { Stay(country: $0["country"] as! String, startDay: l($0["start"]), endDay: l($0["end"])) }
        for v in t["plan"] as! [[String: Any]] {
            let last = (v["last"] as? [String: Any]).map { Stay(country: $0["country"] as! String, startDay: l($0["start"]), endDay: l($0["end"])) }
            let m = Travels.plan(last: last, country: s(v["country"]), today: l(v["today"])); let tag = "\(v)"
            switch s(v["kind"])! {
            case "nothing": XCTAssertEqual(m, .nothing, tag)
            case "extend": if case .extend(_, let to) = m { XCTAssertEqual(to, l(v["toDay"]), tag) } else { XCTFail(tag) }
            default: if case .create(let x) = m { let w = v["create"] as! [String: Any]; XCTAssertEqual([x.country, "\(x.startDay)", "\(x.endDay)", "\(x.auto)"], [w["country"] as! String, "\(l(w["start"]))", "\(l(w["end"]))", "\(b(w["auto"]))"], tag) } else { XCTFail(tag) }
            }
        }
        for v in t["abroad"] as! [[String: Any]] { XCTAssertEqual(Travels.daysAbroad(stays, home: s(v["home"]), yearStart: 100, yearEnd: 400), i(v["days"]), "\(v)"); XCTAssertEqual(Travels.daysAbroad(stays, home: s(v["home"]), yearStart: 110, yearEnd: 140), i(v["daysNarrow"]), "\(v)") }
        for v in t["schengen"] as! [[String: Any]] { let td = l(v["today"]); XCTAssertEqual(Travels.schengenUsed(stays, today: td), i(v["used"]), "\(v)"); XCTAssertEqual(Travels.schengenLeft(stays, today: td), i(v["left"]), "\(v)"); XCTAssertEqual(Travels.schengenNextRelief(stays, today: td), ol(v["relief"]), "\(v)") }
        let none = t["none"] as! [String: Any]; XCTAssertEqual(Travels.schengenUsed([], today: 100), i(none["used"])); XCTAssertEqual(Travels.schengenLeft([], today: 100), i(none["left"])); XCTAssertNil(Travels.schengenNextRelief([], today: 100)); XCTAssertNil(ol(none["relief"]))
        XCTAssertEqual(Travels.history(stays).map { "\($0.country)|\($0.days)|\($0.visits)|\($0.lastDay)" }, (t["history"] as! [[String: Any]]).map { "\($0["country"]!)|\(i($0["days"]))|\(i($0["visits"]))|\(l($0["last"]))" })
        XCTAssertEqual(Travels.schengen.sorted(), strs(t["schengenSet"]))
    }
}
