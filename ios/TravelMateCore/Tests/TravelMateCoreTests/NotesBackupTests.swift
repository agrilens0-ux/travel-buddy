import XCTest
@testable import TravelMateCore

/// Notes travel in the backup under the same "notes" key as Android (id, title, body, kind, at).
final class NotesBackupTests: XCTestCase {
    func testNotesRoundTripThroughTheBackupFile() throws {
        var f = BackupFile()
        f.notes = [Note(id: 2, title: "Taxi", body: "40 euros", kind: .talk, createdAt: 200), Note(id: 1, title: "Menu", body: "Fish", kind: .camera, createdAt: 100)]
        f.passthrough["vault"] = [["id": 1]]
        let again = try BackupFile.parse(try f.toJSON())
        XCTAssertEqual(again.notes, f.notes)
        XCTAssertEqual((again.passthrough["vault"] as? [Any])?.count, 1)          // other kept sections still pass through
    }

    func testAnAndroidStyleNotesKeyIsReadAndAnOldBackupLeavesNotesAlone() throws {
        let android = #"{"version":7,"exportedAt":1,"notes":[{"id":3,"title":"A","body":"b","kind":"SPEAK","at":5},{"id":4,"title":"B","body":"c","kind":"NOPE","at":9}]}"#
        let f = try BackupFile.parse(Data(android.utf8))
        XCTAssertEqual(f.notes?.map { $0.id }, [4, 3]); XCTAssertEqual(f.notes?.first?.kind, .manual)        // newest first, unknown kind becomes MANUAL
        XCTAssertNil(try BackupFile.parse(Data(#"{"version":6}"#.utf8)).notes)                               // no key: current notes are kept on restore
        let json = try JSONSerialization.jsonObject(with: try f.toJSON()) as! [String: Any]
        XCTAssertEqual((json["notes"] as? [[String: Any]])?.first?["at"] as? Int, 9)
    }
}
