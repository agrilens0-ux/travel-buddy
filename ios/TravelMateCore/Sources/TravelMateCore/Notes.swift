import Foundation

// Notes, finished conversations and the summary texts. Same rules and same words as Android (NotesStore.kt, ConversationStore.kt, ConvSummary.kt),
// proven by docs/ios/convsummary-vectors.json.

enum JText {
    /// Kotlin's String.take(n): the first n UTF-16 units.
    static func take(_ s: String, _ n: Int) -> String {
        let u = Array(s.utf16)
        return u.count <= n ? s : String(decoding: u.prefix(n), as: UTF16.self)
    }
    static func trim(_ s: String) -> String { s.trimmingCharacters(in: .whitespacesAndNewlines) }
    static func trimEnd(_ s: String) -> String {
        var t = Substring(s)
        while let l = t.last, l.isWhitespace || l.isNewline { t = t.dropLast() }
        return String(t)
    }
    /// Kotlin's lineSequence().firstOrNull().orEmpty().
    static func firstLine(_ s: String) -> String { s.split(omittingEmptySubsequences: false, whereSeparator: { $0.isNewline }).first.map(String.init) ?? "" }
    /// A stable sort (equal items keep their order), like Kotlin's sortedBy.
    static func stableSorted<T>(_ a: [T], by less: (T, T) -> Bool) -> [T] {
        a.enumerated().sorted { x, y in less(x.element, y.element) ? true : (less(y.element, x.element) ? false : x.offset < y.offset) }.map { $0.element }
    }
}

public enum NoteKind: String, CaseIterable {
    case speak = "SPEAK", talk = "TALK", camera = "CAMERA", manual = "MANUAL"
    /// The label shown in the Notes list.
    public var label: String { switch self { case .speak: return "Speak"; case .talk: return "Talk"; case .camera: return "Camera"; case .manual: return "Written by me" } }
}

/// One saved note. Notes are only ever created when you press a save button, and stay until you delete them.
public struct Note: Equatable, Identifiable {
    public var id: Int64, title: String, body: String, kind: NoteKind, createdAt: Int64
    public init(id: Int64, title: String, body: String, kind: NoteKind, createdAt: Int64) { self.id = id; self.title = title; self.body = body; self.kind = kind; self.createdAt = createdAt }
}

public enum NotesLogic {
    public static let maxTitle = 120
    public static let maxBody = 20_000

    public static func newestFirst(_ list: [Note]) -> [Note] { JText.stableSorted(list) { $0.createdAt != $1.createdAt ? $0.createdAt > $1.createdAt : $0.id > $1.id } }

    /// Adds a note. A blank title becomes the first line of the body, or "Note". Returns the new list and the new note.
    public static func add(_ list: [Note], title: String, body: String, kind: NoteKind, now: Int64) -> (list: [Note], note: Note) {
        let b = JText.take(JText.trim(body), maxBody)
        var t = JText.trim(title)
        if t.isEmpty { t = JText.trim(JText.firstLine(b)) }
        if t.isEmpty { t = "Note" }
        t = JText.take(t, maxTitle)
        let id = (list.map { $0.id }.max() ?? 0) + 1
        let n = Note(id: id, title: t, body: b, kind: kind, createdAt: now)
        return (newestFirst(list + [n]), n)
    }

    public static func delete(_ list: [Note], id: Int64) -> [Note] { list.filter { $0.id != id } }
    public static func get(_ list: [Note], id: Int64) -> Note? { list.first { $0.id == id } }

    /// Notes whose title or text contains every word typed (not case sensitive).
    public static func search(_ list: [Note], query: String) -> [Note] {
        let words = JText.trim(query).lowercased().split(whereSeparator: { $0.isWhitespace || $0.isNewline }).map(String.init)
        if words.isEmpty { return list }
        return list.filter { n in let hay = (n.title + "\n" + n.body).lowercased(); return words.allSatisfy { hay.contains($0) } }
    }

    /// The text to share: title, date line, then the body.
    public static func asText(_ n: Note, dateText: String) -> String { JText.trim("\(n.title)\n\(dateText)\n\n\(n.body)") }

    /// The same JSON items Android keeps in its notes file and in backups (id, title, body, kind, at).
    public static func toJSON(_ list: [Note]) -> [[String: Any]] { list.map { ["id": $0.id, "title": $0.title, "body": $0.body, "kind": $0.kind.rawValue, "at": $0.createdAt] } }

    /// Reads a saved list; unknown kinds become MANUAL and damaged items are skipped, so one bad note never hides the rest.
    public static func fromJSON(_ a: Any?) -> [Note] {
        guard let arr = a as? [Any] else { return [] }
        var out: [Note] = []
        for x in arr {
            guard let o = x as? [String: Any], let id = (o["id"] as? NSNumber)?.int64Value, id >= 0 else { continue }
            let kind = NoteKind(rawValue: o["kind"] as? String ?? "") ?? .manual
            out.append(Note(id: id, title: o["title"] as? String ?? "", body: o["body"] as? String ?? "", kind: kind, createdAt: (o["at"] as? NSNumber)?.int64Value ?? 0))
        }
        return newestFirst(out)
    }
}

// MARK: finished conversations

/// Which tab a conversation belongs to. Speak and Talk each keep their own.
public enum ConvKind: String { case speak = "SPEAK", talk = "TALK", chat = "CHAT" }

/// One line of a conversation. `spoken` is what was said in its own language, `translated` is the other language.
public struct ConvLine: Equatable, Identifiable {
    public var mine: Bool, spoken: String, translated: String, timeMillis: Int64
    public var id: String { "\(timeMillis)|\(mine)|\(spoken)" }
    public init(mine: Bool, spoken: String, translated: String, timeMillis: Int64) { self.mine = mine; self.spoken = spoken; self.translated = translated; self.timeMillis = timeMillis }
}

/// A finished conversation, kept so you can look at it later. `lang` is the other person's language code.
public struct PastConversation: Equatable, Identifiable {
    public var id: Int64, kind: ConvKind, lang: String, startedAt: Int64, endedAt: Int64, lines: [ConvLine]
    public init(id: Int64, kind: ConvKind, lang: String, startedAt: Int64, endedAt: Int64, lines: [ConvLine]) { self.id = id; self.kind = kind; self.lang = lang; self.startedAt = startedAt; self.endedAt = endedAt; self.lines = lines }
}

public enum ConvLogic {
    public static func newestFirst(_ list: [PastConversation]) -> [PastConversation] { JText.stableSorted(list) { $0.endedAt > $1.endedAt } }

    public static func add(_ list: [PastConversation], kind: ConvKind, lang: String, lines: [ConvLine], now: Int64) -> (list: [PastConversation], added: PastConversation?) {
        if lines.isEmpty { return (list, nil) }
        let id = (list.map { $0.id }.max() ?? 0) + 1
        let c = PastConversation(id: id, kind: kind, lang: lang, startedAt: lines.map { $0.timeMillis }.min() ?? 0, endedAt: now, lines: JText.stableSorted(lines) { $0.timeMillis < $1.timeMillis })
        return (newestFirst(list + [c]), c)
    }

    public static func of(_ list: [PastConversation], kind: ConvKind) -> [PastConversation] { list.filter { $0.kind == kind } }

    /// Drops finished conversations that ended before `before` (the "delete saved text after N days" rule).
    public static func purge(_ list: [PastConversation], before: Int64) -> [PastConversation] { list.filter { $0.endedAt >= before } }

    public static func toJSON(_ list: [PastConversation]) -> [[String: Any]] {
        list.map { c in ["id": c.id, "kind": c.kind.rawValue, "lang": c.lang, "start": c.startedAt, "end": c.endedAt,
                         "lines": c.lines.map { ["m": $0.mine, "s": $0.spoken, "t": $0.translated, "at": $0.timeMillis] as [String: Any] }] }
    }

    public static func fromJSON(_ a: Any?) -> [PastConversation] {
        guard let arr = a as? [Any] else { return [] }
        var out: [PastConversation] = []
        for x in arr {
            guard let o = x as? [String: Any], let kind = ConvKind(rawValue: o["kind"] as? String ?? ""), let la = o["lines"] as? [Any] else { continue }
            let lines = la.compactMap { y -> ConvLine? in
                guard let l = y as? [String: Any] else { return nil }
                return ConvLine(mine: (l["m"] as? NSNumber)?.boolValue ?? false, spoken: l["s"] as? String ?? "", translated: l["t"] as? String ?? "", timeMillis: (l["at"] as? NSNumber)?.int64Value ?? 0)
            }
            out.append(PastConversation(id: (o["id"] as? NSNumber)?.int64Value ?? 0, kind: kind, lang: o["lang"] as? String ?? "", startedAt: (o["start"] as? NSNumber)?.int64Value ?? 0, endedAt: (o["end"] as? NSNumber)?.int64Value ?? 0, lines: lines))
        }
        return newestFirst(out)
    }
}

// MARK: summaries

/// Builds the plain summary of a finished conversation (no AI, no internet) and the text an optional AI summary would send.
public enum ConvSummary {
    public static let maxLines = 300
    public static let maxAiChars = 6_000
    public static let aiSystem = "You summarise a short conversation between a business traveller and a local person, translated by an app. " +
        "Write 3 to 6 short bullet points in plain simple English: what was asked, what was agreed or decided, prices or times mentioned, and anything the traveller still has to do. " +
        "The text may contain translation mistakes; do not invent details that are not in it."
    public static let aiMaxTokens: Int64 = 700

    private static func kindName(_ k: ConvKind) -> String { switch k { case .speak: return "Speak"; case .talk: return "Talk"; case .chat: return "Type" } }

    public static func title(kind: ConvKind, langName: String, endedAt: Int64, fmt: (Int64) -> String) -> String { "\(kindName(kind)) conversation, \(langName), \(fmt(endedAt))" }

    private static func blank(_ s: String) -> Bool { JText.trim(s).isEmpty }

    /// One line as plain text: the English version first, the original words in brackets.
    public static func lineText(_ l: ConvLine, langName: String) -> String {
        if l.mine { return "You: \(l.spoken)" + (blank(l.translated) ? "" : "  (said in \(langName): \(l.translated))") }
        return "Them: \(l.translated)" + (!blank(l.spoken) && l.spoken != l.translated ? "  (original: \(l.spoken))" : "")
    }

    /// The offline summary: when, languages, how many lines, then the lines.
    public static func offline(_ c: PastConversation, langName: String, fmt: (Int64) -> String) -> String {
        let theirs = c.lines.filter { !$0.mine }.count, yours = c.lines.count - theirs
        var s = "When: \(fmt(c.startedAt)) to \(fmt(c.endedAt))\n"
        s += "Languages: \(langName) and English\n"
        s += "Lines: \(c.lines.count)"
        if c.kind != .speak { s += " (them \(theirs), you \(yours))" }
        s += "\n\n"
        for l in c.lines.prefix(maxLines) { s += lineText(l, langName: langName) + "\n" }
        if c.lines.count > maxLines { s += "…and \(c.lines.count - maxLines) more lines not shown here.\n" }
        return JText.trimEnd(s)
    }

    /// The note for a conversation, with the offline summary as its body, or the AI summary on top when there is one.
    public static func noteBody(_ c: PastConversation, langName: String, fmt: (Int64) -> String, aiSummary: String? = nil) -> String {
        let base = offline(c, langName: langName, fmt: fmt)
        guard let ai = aiSummary, !blank(ai) else { return base }
        return "AI summary (can contain mistakes):\n\(JText.trim(ai))\n\n\(base)"
    }

    /// The text an AI summary would send: only the English side of each line, newest last, cut to a safe length.
    public static func aiText(_ c: PastConversation) -> String {
        var sb = ""; var len = 0
        for l in c.lines {
            let line = l.mine ? "Traveller: \(l.spoken)" : "Local person: \(l.translated)"
            let n = line.utf16.count
            if len + n + 1 > maxAiChars { sb += "…(the rest is not sent)"; break }
            sb += line + "\n"; len += n + 1
        }
        return JText.trimEnd(sb)
    }

    /// A note saved from a camera translation: its title and body.
    public static func cameraNote(original: String, english: String, langName: String, whenText: String, place: String?) -> (title: String, body: String) {
        let first = JText.trim(JText.take(JText.firstLine(JText.trim(english)), 50))
        let title = "Camera: " + (first.isEmpty ? JText.take(JText.trim(original), 50) : first)
        var body = "Translation (English):\n\(JText.trim(english))\n\nOriginal (\(langName)):\n\(JText.trim(original))\n\nDate: \(whenText)"
        if let p = place, !blank(p) { body += "\nPlace: \(JText.trim(p))" }
        return (title, body)
    }

    /// Short preview of a note for lists.
    public static func preview(_ n: Note) -> String {
        let line = n.body.split(omittingEmptySubsequences: false, whereSeparator: { $0.isNewline }).map { JText.trim(String($0)) }.first { !$0.isEmpty && !$0.hasSuffix(":") } ?? ""
        return JText.take(line, 100)
    }
}
