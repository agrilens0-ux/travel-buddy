import Foundation
import Observation
import TravelMateCore

/// The saved conversation, phrase stars and your own phrases. Kept in the private folder. Conversation lines are removed after the number of days you choose (7 by default).
@Observable
final class ChatStore {
    private(set) var lines: [ChatLog.Line] = []
    private(set) var starred: Set<String> = []
    private(set) var own: [String] = []
    private let url: URL
    private let defaults: UserDefaults
    /// Called with the oldest time worth keeping, so finished conversations can be purged by the same rule.
    var onPurge: ((Int64) -> Void)?
    var retentionDays: Int { didSet { defaults.set(retentionDays, forKey: "tm_chat_days"); purge() } }

    init(directory: URL, defaults: UserDefaults = .standard) {
        self.defaults = defaults
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        url = directory.appendingPathComponent("chat.json")
        let d = defaults.integer(forKey: "tm_chat_days"); retentionDays = d == 0 ? 7 : d
        if let data = try? Data(contentsOf: url), let s = try? JSONDecoder().decode(Saved.self, from: data) { lines = s.lines; starred = Set(s.starred); own = s.own }
        purge()
    }

    private struct Saved: Codable { var lines: [ChatLog.Line]; var starred: [String]; var own: [String] }
    private func save() { if let d = try? JSONEncoder().encode(Saved(lines: lines, starred: starred.sorted(), own: own)) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) } }

    /// Removes lines older than the chosen number of days. 0 days (never save) keeps nothing.
    func purge(now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) {
        let keepFrom = now - Int64(max(retentionDays, 0)) * 86_400_000
        // finished conversations (Notes package) follow the same days; "Do not save" does not erase ones you ended on purpose
        if retentionDays > 0 { onPurge?(keepFrom) }
        let kept = lines.filter { $0.time >= keepFrom }
        if kept.count != lines.count { lines = kept; save() }
    }

    func add(mine: Bool, big: String, small: String, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) {
        guard !big.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, retentionDays > 0 else { return }
        lines.append(ChatLog.Line(mine: mine, big: big, small: small, time: now)); save()
    }
    func clear() { lines = []; save() }
    func search(_ q: String) -> [ChatLog.Line] { lines.filter { ChatLog.matches(q, $0) } }

    func toggleStar(_ phrase: String) { if starred.contains(phrase) { starred.remove(phrase) } else { starred.insert(phrase) }; save() }

    /// Returns the reason when refused.
    @discardableResult
    func addOwn(_ text: String) -> String? { let r = PhrasebookData.addOwn(own, text); if r.reason == nil { own = r.list; save() }; return r.reason }
    func removeOwn(_ phrase: String) { own.removeAll { $0 == phrase }; save() }
}

/// Phrases already translated into a language are remembered, so the phrasebook works with no signal after the first time.
final class PhraseCache {
    private let url: URL
    private var data: [String: [String: String]] = [:]
    init(directory: URL) {
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        url = directory.appendingPathComponent("phrases-translated.json")
        if let d = try? Data(contentsOf: url), let v = try? JSONDecoder().decode([String: [String: String]].self, from: d) { data = v }
    }
    func get(_ lang: String, _ phrase: String) -> String? { data[lang]?[phrase] }
    func set(_ lang: String, _ phrases: [String], _ translated: [String]) {
        for (p, t) in zip(phrases, translated) where !t.isEmpty { data[lang, default: [:]][p] = t }
        if let d = try? JSONEncoder().encode(data) { try? d.write(to: url, options: .atomic) }
    }
}
