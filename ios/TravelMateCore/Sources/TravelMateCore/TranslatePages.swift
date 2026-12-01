import Foundation

// Swift port of logic/TranslatePages.kt: the pure rules of the Speak, Talk and Chat pages.

/// "Auto Detect Language". Apple's speech recognition always needs to be told the language; only Gemini (and Whisper on Android) can decide.
public enum AutoDetect {
    public enum State { case off, active, needsEngine }

    public static func state(toggleOn: Bool, steps: [ListenChoice.Step]) -> State {
        if !toggleOn { return .off }
        return canDetect(steps.first) ? .active : .needsEngine
    }
    public static func canDetect(_ first: ListenChoice.Step?) -> Bool { first == .gemini || first == .whisper }

    public static let needsEngineText = "Auto detect needs Gemini or Whisper listening"
    /// The iPhone wording: there is no Whisper here.
    public static let needsEngineTextIphone = "Auto detect needs Gemini listening (add your Gemini key in AI settings)"

    public static func hint(_ s: State, detectedName: String?) -> String {
        switch s {
        case .off: return "Off: the language you pick under From is what the phone listens for."
        case .needsEngine: return needsEngineText
        case .active: return detectedName.map { "Detected: \($0)" } ?? "Listening for any language. The language is shown here once you speak."
        }
    }

    /// The language-recogniser answer ("und" or a long tag means unknown) as a plain code the app knows, or nil.
    public static func fromIdentified(_ tag: String?, known: Set<String>) -> String? {
        guard let tag = tag else { return nil }
        let t = String(tag.lowercased().split(separator: "-", omittingEmptySubsequences: false).first ?? "")
        if t.trimmingCharacters(in: .whitespaces).isEmpty || t == "und" { return nil }
        return known.contains(t) ? t : nil
    }

    /// Which way to translate a detected phrase: (source, target). If the person spoke the target language, translate it back into `from`.
    public static func direction(detected: String?, from: String, to: String) -> (String, String) {
        guard let d = detected else { return (from, to) }
        if d == to { return (to, from) }
        return (d, to)
    }
}

/// Live translated text while words are still coming in.
public enum LiveText {
    public static let debounceMs: Int64 = 450
    public static let minChars = 3

    public static func shouldTranslate(partial: String, lastTranslated: String) -> Bool {
        let p = partial.trimmingCharacters(in: .whitespacesAndNewlines)
        return p.utf16.count >= minChars && p.lowercased() != lastTranslated.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    }

    public struct Shown: Equatable {
        public let original: String, translated: String, live: Bool
        public init(original: String, translated: String, live: Bool) { self.original = original; self.translated = translated; self.live = live }
    }

    /// What the card shows: the live line while words come in, then the final line, then nothing.
    public static func merge(finalOriginal: String?, finalTranslated: String?, partialOriginal: String, partialTranslated: String) -> Shown? {
        let blank = { (s: String?) in (s ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        if !blank(partialOriginal) { return Shown(original: partialOriginal.trimmingCharacters(in: .whitespacesAndNewlines), translated: partialTranslated.trimmingCharacters(in: .whitespacesAndNewlines), live: true) }
        if !blank(finalOriginal) || !blank(finalTranslated) { return Shown(original: finalOriginal ?? "", translated: finalTranslated ?? "", live: false) }
        return nil
    }
}

/// The Save button: favourite phrases are kept in English.
public enum Favourites {
    public struct Saved: Equatable { public let favs: Set<String>, own: [String], message: String }

    public static func englishSide(original: String, translated: String, from: String, to: String, base: String = "en") -> String? {
        let s: String? = from == base ? original.trimmingCharacters(in: .whitespacesAndNewlines) : to == base ? translated.trimmingCharacters(in: .whitespacesAndNewlines) : nil
        guard let t = s, !t.isEmpty else { return nil }
        return t
    }

    public static func save(favs: Set<String>, own: [String], english: String?) -> Saved {
        let t = (english ?? "").trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "[ \\t\\n\\x{0B}\\x{0C}\\r]+", with: " ", options: .regularExpression)
        if t.isEmpty { return Saved(favs: favs, own: own, message: "Phrases are saved in English. Pick English as one of the two languages to save this one.") }
        if let known = (PhrasebookData.all() + own).first(where: { $0.lowercased() == t.lowercased() }) {
            return favs.contains(known) ? Saved(favs: favs, own: own, message: "Already in your saved phrases.") : Saved(favs: favs.union([known]), own: own, message: "Saved. Find it in Phrases > Saved.")
        }
        let r = PhrasebookData.addOwn(own, t)
        if let e = r.reason { return Saved(favs: favs, own: own, message: e) }
        return Saved(favs: favs.union([t]), own: r.list, message: "Saved. Find it in Phrases > Saved.")
    }
}

/// SOS translation: big emergency phrases in the other language.
public enum Sos {
    public static func phrases() -> [String] {
        let all = ["I need help.", "Please call an ambulance.", "I need a doctor.", "Please call the police."] + EmergencyData.helpPhrases + ["I am allergic to penicillin.", "I am lost."]
        var seen = Set<String>()
        return all.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { p in
            var k = p.lowercased(); while k.hasSuffix(".") { k.removeLast() }
            return seen.insert(k).inserted
        }
    }
    public struct Row: Equatable { public let english: String, translated: String?, offlineMissing: Bool }
    public static func rows(_ translations: [String: String?], packReady: Bool) -> [Row] {
        phrases().map { p in
            let t = (translations[p] ?? nil).flatMap { $0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : $0 }
            return Row(english: p, translated: t, offlineMissing: !packReady)
        }
    }
    public static func bigText(_ r: Row) -> String { r.translated ?? r.english }
}

/// Honest numbers for the Talk checklist.
public enum LanguageCount {
    public static func total(packable: Int) -> Int { packable + 1 }
    public static func line(_ total: Int) -> String { "\(total) languages (download each once to use it with no internet)" }
    /// iPhone: Apple's translator knows a fixed list, downloaded once by iOS.
    public static func lineIphone(_ total: Int) -> String { "\(total) languages (iOS downloads each once, then it works with no internet)" }
}
