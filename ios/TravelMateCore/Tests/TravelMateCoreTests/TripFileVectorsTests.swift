import XCTest
@testable import TravelMateCore

final class TripFileVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/trips-vectors.json"))) as! [String: Any]
    }
    private func day(_ s: String) -> Int64 { TripFile.date(s)! }
    private func pack(_ json: String, sig: String = "c2ln") -> String {
        TripFile.prefix + Data(json.utf8).base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "") + "." + sig
    }
    private func trip(_ j: [String: Any]) throws -> SharedTrip {
        guard case .valid(let t) = TripFile.read(j["trip"] as! String, today: day(j["today"] as! String)) else { XCTFail("trip not valid"); throw NSError(domain: "x", code: 1) }
        return t
    }
    private func json(id: String = "T1", days: String = #"[{"date":"2027-02-12","title":"One","items":[{"time":"10:00","kind":"FLIGHT","title":"Fly","place":"Airport","lat":47.4,"lon":8.5,"confirmation":"ABC123"}]}]"#,
                      extra: String = "", start: String = "2027-02-12", end: String = "2027-02-14") -> String {
        #"{"v":1,"id":"\#(id)","title":"Test trip","startDay":"\#(start)","endDay":"\#(end)","days":\#(days)\#(extra)}"#
    }
    private var t0: Int64 { day("2027-02-01") }

    func testExampleTripReadsTheSameAsAndroid() throws {
        let j = try vectors(), t = try trip(j)
        XCTAssertEqual(t.title, j["title"] as! String)
        XCTAssertEqual(t.days.count, (j["days"] as! NSNumber).intValue)
        XCTAssertEqual(t.zone.identifier, "Europe/Zurich")
        XCTAssertEqual(t.driver()?.name, "Marco Keller")
    }

    func testPlanEventsAreIdentical() throws {
        let j = try vectors(), t = try trip(j)
        let ev = TripFile.planEvents(t), want = j["events"] as! [[String: Any]]
        XCTAssertEqual(ev.count, want.count)
        for (a, b) in zip(ev, want) {
            XCTAssertEqual(a.title, b["title"] as! String)
            XCTAssertEqual(a.timeMillis, (b["timeMillis"] as! NSNumber).int64Value, a.title)
            XCTAssertEqual(a.notes, b["notes"] as! String, a.title)
            XCTAssertEqual(a.lat, (b["lat"] as? NSNumber)?.doubleValue, a.title)
            XCTAssertEqual(a.lon, (b["lon"] as? NSNumber)?.doubleValue, a.title)
        }
    }

    func testStatusVerdictsAndGeo() throws {
        let j = try vectors(), t = try trip(j)
        for v in j["status"] as! [[String: Any]] { XCTAssertEqual(TripFile.status(t, today: day(v["today"] as! String)).text, v["text"] as! String, "\(v)") }
        let today = day(j["today"] as! String)
        for v in j["verdicts"] as! [[String: Any]] { XCTAssertEqual(TripFile.read(v["input"] as! String, today: today).kind, v["result"] as! String, "\(v["input"]!)") }
        XCTAssertEqual(TripFile.geoUri(lat: 46.0207, lon: 7.7491, label: "Chalet Edelweiss, Zermatt"), j["geo"] as! String)
    }

    func testOldPackagedFilesAndMessages() throws {
        let j = try vectors(), text = j["trip"] as! String, today = day(j["today"] as! String)
        guard case .valid(let a) = TripFile.read(pack(text), today: today) else { return XCTFail("packed trip") }
        XCTAssertTrue(a.packageText.hasPrefix("XPT1-"))
        XCTAssertEqual(a.title, j["title"] as! String)
        if case .valid = TripFile.read(String(pack(text).split(separator: ".")[0]), today: today) {} else { XCTFail("no signature") }
        let wrapped = pack(text).enumerated().map { ($0.offset % 60 == 59) ? "\($0.element)\r\n  " : String($0.element) }.joined()
        if case .valid = TripFile.read(wrapped, today: today) {} else { XCTFail("wrapped") }
        if case .valid = TripFile.readFromText("Hello Asha, here is your trip:\n\(text)\nEnjoy the mountains! Meera", today: today) {} else { XCTFail("json in message") }
        if case .valid = TripFile.readFromText("Hello, your code:\n\(pack(text))\nEnjoy the mountains! Meera", today: today) {} else { XCTFail("code in message") }
        XCTAssertEqual(TripFile.readFromText("no code here", today: today).kind, "Malformed")
        XCTAssertEqual(TripFile.readFromText("", today: today).kind, "Malformed")
    }

    func testMalformedNeverThrowsAndSaysWhy() {
        let bad: [String] = ["", "   ", "hello", "XPT1-", "XPT1-.", "XPT1-!!!.???", "XB1-abc.def", "XPT1-a.b.c", "{", "{\"v\":", "}{", "not json", "[]", "{}", #"{"v":2,"id":"x"}"#,
                             json(days: "[]", start: "bad"), json(start: "2027-02-14", end: "2027-02-12"), json(extra: #","tz":"Mars/Base""#), json(id: ""), json(days: #"[{"date":"nope","items":[]}]"#)]
        for s in bad {
            let r = TripFile.read(s, today: t0)
            XCTAssertEqual(r.kind, "Malformed", "'\(s)'")
            XCTAssertFalse(r.message.isEmpty)
        }
        XCTAssertEqual(TripCheck.malformed("").message, "That does not look like a trip file. Please paste the whole text or choose the trip file.")
        XCTAssertEqual(TripCheck.malformed("bad start day").message, "That does not look like a trip file. Please paste the whole text or choose the trip file. (bad start day)")
    }

    func testLimitsAndAge() {
        let day1 = #"{"date":"2027-02-12","items":[]}"#
        XCTAssertEqual(TripFile.read(json(days: "[" + Array(repeating: day1, count: 61).joined(separator: ",") + "]"), today: t0).kind, "Malformed")
        XCTAssertEqual(TripFile.read(json(days: "[" + Array(repeating: day1, count: 60).joined(separator: ",") + "]"), today: t0).kind, "Valid")
        let big = String(repeating: "x", count: 210 * 1024)
        XCTAssertEqual(TripFile.read(json(extra: #","notes":""# + big + "\""), today: t0).kind, "Malformed")
        XCTAssertEqual(TripFile.read(json(), today: day("2027-03-16")).kind, "Valid")
        XCTAssertEqual(TripFile.read(json(), today: day("2027-03-17")), .tooOld)
        XCTAssertFalse(TripCheck.tooOld.message.isEmpty)
    }

    func testOddValuesAndDayCounts() throws {
        let days = #"[{"date":"2027-02-12","items":[{"title":"No time at all"},{"time":"25:99","kind":"banana","title":"Odd","lat":"46.5","lon":"7.25","contactIndex":9},{"time":"07:05","kind":"dining","title":"Café crème ☕ 東京","lat":"abc","lon":500,"contactIndex":0},{"time":"09:00"},"junk"]}]"#
        let extra = #","contacts":[{"role":"Driver","name":"Marco","phone":"+41 79"}],"travellers":["A",3,"  "],"hotel":{"name":"H"}"#
        let r = TripFile.read(json(days: days, extra: extra), today: t0)
        guard case .valid(let t) = r else { return XCTFail("\(r)") }
        let items = t.days[0].items
        XCTAssertEqual(items.count, 3)
        XCTAssertNil(items[0].time); XCTAssertEqual(items[0].kind, .note)
        let odd = try XCTUnwrap(items.first { $0.title == "Odd" })
        XCTAssertNil(odd.time); XCTAssertEqual(odd.lat, 46.5); XCTAssertEqual(odd.lon, 7.25); XCTAssertNil(odd.contactIndex)
        let cafe = try XCTUnwrap(items.first { $0.title.hasPrefix("Caf") })
        XCTAssertEqual(cafe.title, "Café crème ☕ 東京"); XCTAssertNil(cafe.lat); XCTAssertNil(cafe.lon); XCTAssertEqual(cafe.contactIndex, 0); XCTAssertEqual(cafe.timeText, "07:05")
        XCTAssertEqual(t.travellers, ["A"]); XCTAssertEqual(t.driver()?.name, "Marco"); XCTAssertNil(t.hotel?.lat)
        guard case .valid(let t2) = TripFile.read(json(), today: t0) else { return XCTFail("plain") }
        XCTAssertEqual(TripFile.status(t2, today: day("2027-01-31")).text, "12 days to go")
        XCTAssertEqual(TripFile.status(t2, today: day("2027-02-11")).text, "Starts tomorrow")
        XCTAssertEqual(TripFile.status(t2, today: day("2027-02-14")).text, "Day 3 of 3")
        XCTAssertEqual(TripFile.focusDay(t2, today: day("2027-02-01")), 0); XCTAssertNil(TripFile.focusDay(t2, today: day("2027-03-01")))
    }

    func testJavaNumbersAndPickupCard() {
        XCTAssertEqual(JavaNumber.string(46.0207), "46.0207"); XCTAssertEqual(JavaNumber.string(5), "5.0"); XCTAssertEqual(JavaNumber.string(-7.7491), "-7.7491")
        XCTAssertEqual(JavaNumber.string(0.0001), "1.0E-4"); XCTAssertEqual(JavaNumber.string(1.5e-5), "1.5E-5"); XCTAssertEqual(JavaNumber.string(12345678), "1.2345678E7")
        XCTAssertEqual(PickupCard.title(" Asha Rao "), "Welcome Asha Rao"); XCTAssertEqual(PickupCard.title(nil), "Welcome"); XCTAssertEqual(PickupCard.title("  "), "Welcome")
        XCTAssertEqual(PickupCard.nameSize("Asha"), 64); XCTAssertEqual(PickupCard.nameSize(String(repeating: "x", count: 80)), 28)
        XCTAssertLessThan(PickupCard.nameSize("Mr and Mrs Alexander Rao-Menon"), PickupCard.nameSize("Asha Rao Menon"))
        XCTAssertEqual(PickupCard.nameSize(String(repeating: "x", count: 18)), 52); XCTAssertEqual(PickupCard.nameSize(String(repeating: "x", count: 28)), 42); XCTAssertEqual(PickupCard.nameSize(String(repeating: "x", count: 40)), 34)
    }
}
