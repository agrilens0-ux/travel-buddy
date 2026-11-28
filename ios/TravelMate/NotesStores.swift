import Foundation
import Observation
import TravelMateCore

/// Notes kept in one private file inside the app (nothing leaves the phone unless you share a note or make a backup).
@Observable
final class NotesStore {
    private(set) var notes: [Note] = []
    private let url: URL

    init(directory: URL) {
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        url = directory.appendingPathComponent("notes.json")
        if let d = try? Data(contentsOf: url), let o = try? JSONSerialization.jsonObject(with: d) { notes = NotesLogic.fromJSON(o) }
    }

    private func save() {
        guard let d = try? JSONSerialization.data(withJSONObject: NotesLogic.toJSON(notes), options: [.sortedKeys]) else { return }
        try? d.write(to: url, options: [.atomic, .completeFileProtection])
    }

    @discardableResult
    func add(title: String, body: String, kind: NoteKind, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> Note {
        let r = NotesLogic.add(notes, title: title, body: body, kind: kind, now: now)
        notes = r.list; save(); return r.note
    }
    func delete(_ id: Int64) { notes = NotesLogic.delete(notes, id: id); save() }
    func get(_ id: Int64) -> Note? { NotesLogic.get(notes, id: id) }
    func search(_ q: String) -> [Note] { NotesLogic.search(notes, query: q) }

    /// For backups: putting the notes back (replaces the current notes).
    func replaceAll(_ list: [Note]) { notes = NotesLogic.newestFirst(list); save() }
}

/// Finished Speak and Talk conversations, in one private file inside the app. Like the live conversation text they follow the
/// "keep for N days" choice and "Clear all". Audio is never stored.
@Observable
final class ConversationStore {
    private(set) var all: [PastConversation] = []
    private let url: URL

    init(directory: URL) {
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        url = directory.appendingPathComponent("conversations.json")
        if let d = try? Data(contentsOf: url), let o = try? JSONSerialization.jsonObject(with: d) { all = ConvLogic.fromJSON(o) }
    }

    private func save() {
        guard let d = try? JSONSerialization.data(withJSONObject: ConvLogic.toJSON(all), options: [.sortedKeys]) else { return }
        try? d.write(to: url, options: [.atomic, .completeFileProtection])
    }

    func list(_ kind: ConvKind) -> [PastConversation] { ConvLogic.of(all, kind: kind) }

    /// Files the lines as a finished conversation. Nothing is saved (and nil returned) when there are no lines.
    @discardableResult
    func add(kind: ConvKind, lang: String, lines: [ConvLine], now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> PastConversation? {
        let r = ConvLogic.add(all, kind: kind, lang: lang, lines: lines, now: now)
        guard r.added != nil else { return nil }
        all = r.list; save(); return r.added
    }
    func delete(_ id: Int64) { all = all.filter { $0.id != id }; save() }
    func clear(_ kind: ConvKind) { all = all.filter { $0.kind != kind }; save() }
    func clearAll() { all = []; save() }
    func purgeOlderThan(_ before: Int64) { let kept = ConvLogic.purge(all, before: before); if kept.count != all.count { all = kept; save() } }
}

/// The live Talk conversation: both sides, in memory only, separate from Speak's. It is written to disk only when you press "End conversation",
/// and it is gone whenever the app locks.
@Observable
final class TalkChat {
    private(set) var lines: [ConvLine] = []
    func add(_ l: ConvLine) { lines.append(l) }
    func clear() { lines = [] }
}
