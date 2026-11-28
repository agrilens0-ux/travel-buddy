import XCTest
@testable import TravelMateCore

final class ConvSummaryVectorsTests: XCTestCase {
    private func vectors() throws -> [String: Any] {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return try JSONSerialization.jsonObject(with: Data(contentsOf: url.appendingPathComponent("docs/ios/convsummary-vectors.json"))) as! [String: Any]
    }
    private func s(_ v: Any?) -> String? { v is NSNull || v == nil ? nil : v as? String }
    private func l(_ v: Any?) -> Int64 { (v as! NSNumber).int64Value }
    private func b(_ v: Any?) -> Bool { (v as! NSNumber).boolValue }
    private func fmt(_ t: Int64) -> String { "D\(t)" }

    private func line(_ o: [String: Any]) -> ConvLine { ConvLine(mine: b(o["m"]), spoken: o["s"] as! String, translated: o["t"] as! String, timeMillis: l(o["at"])) }
    private func conv(_ o: [String: Any]) -> PastConversation {
        PastConversation(id: l(o["id"]), kind: ConvKind(rawValue: o["kind"] as! String)!, lang: o["lang"] as! String, startedAt: l(o["start"]), endedAt: l(o["end"]), lines: (o["lines"] as! [[String: Any]]).map(line))
    }
    private func note(_ o: [String: Any]) -> Note { Note(id: l(o["id"]), title: o["title"] as! String, body: o["body"] as! String, kind: NoteKind(rawValue: o["kind"] as! String)!, createdAt: l(o["at"])) }

    func testLimits() throws {
        let j = (try vectors())["limits"] as! [String: Any]
        XCTAssertEqual(NotesLogic.maxTitle, (j["maxTitle"] as! NSNumber).intValue); XCTAssertEqual(NotesLogic.maxBody, (j["maxBody"] as! NSNumber).intValue)
        XCTAssertEqual(ConvSummary.maxLines, (j["maxLines"] as! NSNumber).intValue); XCTAssertEqual(ConvSummary.maxAiChars, (j["maxAiChars"] as! NSNumber).intValue)
        XCTAssertEqual(ConvSummary.aiMaxTokens, l(j["aiMaxTokens"])); XCTAssertEqual(ConvSummary.aiSystem, j["aiSystem"] as? String)
    }

    func testNotes() throws {
        let n = (try vectors())["notes"] as! [String: Any]
        var list: [Note] = []
        let steps = n["steps"] as! [[String: Any]], counts = (n["afterEachCount"] as! [NSNumber]).map { $0.intValue }
        for (i, st) in steps.enumerated() {
            list = NotesLogic.add(list, title: st["title"] as! String, body: st["body"] as! String, kind: NoteKind(rawValue: st["kind"] as! String)!, now: l(st["now"])).list
            XCTAssertEqual(list.count, counts[i])
        }
        list = NotesLogic.delete(list, id: 2)
        let want = n["result"] as! [[String: Any]]
        XCTAssertEqual(list.map { $0.id }, want.map { l($0["id"]) })
        for (g, w) in zip(list, want) {
            XCTAssertEqual(g.title, w["title"] as? String, "id \(g.id)"); XCTAssertEqual(g.kind.rawValue, w["kind"] as? String); XCTAssertEqual(g.createdAt, l(w["at"]))
            XCTAssertEqual(g.body.utf16.count, (w["bodyLength"] as! NSNumber).intValue, "id \(g.id)"); XCTAssertEqual(JText.take(g.body, 20), w["bodyStart"] as? String)
        }
        for v in n["searches"] as! [[String: Any]] { XCTAssertEqual(NotesLogic.search(list, query: v["query"] as! String).map { $0.id }, (v["ids"] as! [NSNumber]).map { $0.int64Value }, "'\(v["query"]!)'") }
        for v in n["asText"] as! [[String: Any]] { let x = NotesLogic.get(list, id: l(v["id"]))!; XCTAssertEqual(NotesLogic.asText(x, dateText: fmt(x.createdAt)), v["text"] as? String) }
        for v in n["previews"] as! [[String: Any]] { XCTAssertEqual(ConvSummary.preview(NotesLogic.get(list, id: l(v["id"]))!), v["preview"] as? String) }
    }

    func testNotesFromDamagedJson() throws {
        let j = (try vectors())["notesFromJson"] as! [String: Any]
        let parsed = NotesLogic.fromJSON(try JSONSerialization.jsonObject(with: Data((j["raw"] as! String).utf8)))
        XCTAssertEqual(parsed, (j["parsed"] as! [[String: Any]]).map(note))
        XCTAssertEqual(NotesLogic.fromJSON(NotesLogic.toJSON(parsed)), parsed)                    // backup round trip
        XCTAssertEqual(NotesLogic.fromJSON(nil), [])
    }

    func testSummaries() throws {
        for v in (try vectors())["conversations"] as! [[String: Any]] {
            let c = conv(v["conv"] as! [String: Any]), name = v["langName"] as! String, ai = s(v["ai"])
            XCTAssertEqual(ConvSummary.title(kind: c.kind, langName: name, endedAt: c.endedAt, fmt: fmt), v["title"] as? String)
            XCTAssertEqual(ConvSummary.offline(c, langName: name, fmt: fmt), v["offline"] as? String, "offline \(c.id)")
            XCTAssertEqual(ConvSummary.noteBody(c, langName: name, fmt: fmt, aiSummary: ai), v["noteBody"] as? String, "noteBody \(c.id)")
            XCTAssertEqual(ConvSummary.aiText(c), v["aiText"] as? String, "aiText \(c.id)")
        }
        for v in (try vectors())["lineTexts"] as! [[String: Any]] { XCTAssertEqual(ConvSummary.lineText(line(v["line"] as! [String: Any]), langName: "French"), v["text"] as? String, "\(v["line"]!)") }
        for v in (try vectors())["cameraNotes"] as! [[String: Any]] {
            let r = ConvSummary.cameraNote(original: v["original"] as! String, english: v["english"] as! String, langName: v["langName"] as! String, whenText: v["when"] as! String, place: s(v["place"]))
            XCTAssertEqual(r.title, v["title"] as? String); XCTAssertEqual(r.body, v["body"] as? String)
        }
    }

    func testConversationList() throws {
        let c = (try vectors())["convList"] as! [String: Any]
        var past: [PastConversation] = []
        for op in c["ops"] as! [[String: Any]] {
            let r = ConvLogic.add(past, kind: ConvKind(rawValue: op["kind"] as! String)!, lang: op["lang"] as! String, lines: (op["lines"] as! [[String: Any]]).map(line), now: l(op["now"]))
            past = r.list
            XCTAssertEqual(r.added != nil, b(op["added"])); XCTAssertEqual(past.map { $0.id }, (op["ids"] as! [NSNumber]).map { $0.int64Value })
        }
        XCTAssertEqual(past, (c["all"] as! [[String: Any]]).map(conv))
        XCTAssertEqual(ConvLogic.of(past, kind: .speak).map { $0.id }, (c["speakIds"] as! [NSNumber]).map { $0.int64Value })
        XCTAssertEqual(ConvLogic.of(past, kind: .talk).map { $0.id }, (c["talkIds"] as! [NSNumber]).map { $0.int64Value })
        for p in c["purge"] as! [[String: Any]] { XCTAssertEqual(ConvLogic.purge(past, before: l(p["before"])).map { $0.id }, (p["ids"] as! [NSNumber]).map { $0.int64Value }) }
        let j = (try vectors())["convFromJson"] as! [String: Any]
        let parsed = ConvLogic.fromJSON(try JSONSerialization.jsonObject(with: Data((j["raw"] as! String).utf8)))
        XCTAssertEqual(parsed, (j["parsed"] as! [[String: Any]]).map(conv))
        XCTAssertEqual(ConvLogic.fromJSON(ConvLogic.toJSON(parsed)), parsed)
    }
}
