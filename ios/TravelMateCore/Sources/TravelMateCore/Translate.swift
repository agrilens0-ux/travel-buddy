import Foundation

// Swift port of the translate-side logic: phrasebook, language suggestions, listening limits, saved conversation.
// Proven by docs/ios/translate-vectors.json (made by the Android code). The translating itself is done by the phone's own engine and can differ between phones.

public enum PhrasebookData {
    public static let favourites = "★ Saved", own = "My phrases"
    public static let maxOwn = 60, maxLen = 140

    public static let categories: [(String, [String])] = [
        ("Basics", ["Hello", "Thank you", "Please", "Excuse me", "Sorry", "Yes", "No", "I don't understand", "Do you speak English?", "Please speak slowly"]),
        ("Food", ["A table for two, please", "The menu, please", "What do you recommend?", "I am vegetarian", "No meat, please", "I am allergic to peanuts", "Water, please", "The bill, please", "It is delicious", "Is this spicy?"]),
        ("Getting around", ["Where is the bathroom?", "Where is the train station?", "How much to this address?", "Please use the meter", "Stop here, please", "Is this the right bus?", "How far is it?", "Can you show me on the map?", "One ticket, please", "Where is the airport?"]),
        ("Hotel", ["I have a reservation", "Do you have a room?", "What time is check-out?", "Is breakfast included?", "The Wi-Fi password, please", "The air conditioning is not working", "I need an extra towel", "Can you call a taxi?", "Can I leave my luggage here?", "I lost my key"]),
        ("Shopping", ["How much is this?", "That is too expensive", "Can you give a discount?", "I will take it", "Do you take cards?", "Do you have a smaller size?", "Can I try this on?", "Where can I find a pharmacy?", "I am just looking", "Can I have a bag?"]),
        ("Emergency", ["I need help", "Please call the police", "Please call an ambulance", "I need a doctor", "I am lost", "I lost my passport", "I have been robbed", "I feel sick", "Where is the nearest hospital?", "I need to go to the embassy"]),
        ("Health", ["I have a fever", "I have a headache", "My stomach hurts", "It hurts here", "I am allergic to penicillin", "I take this medicine every day", "I am diabetic", "I need a pharmacy", "I feel dizzy", "Do you have something for pain?"]),
        ("Business", ["Nice to meet you", "Here is my business card", "Thank you for your time", "Could you repeat that, please?", "We would like to propose a meeting", "What is the price per unit?", "Can we sign tomorrow?", "I will send you an email", "Let me think about it", "That works for us"]),
    ]

    public static func all() -> [String] { categories.flatMap { $0.1 } }

    static func trim(_ s: String) -> String { s.trimmingCharacters(in: .whitespacesAndNewlines) }
    static func distinct(_ a: [String]) -> [String] { var seen = Set<String>(); return a.filter { seen.insert($0).inserted } }

    /// Your own phrases are kept one per line.
    public static func parseOwn(_ raw: String?) -> [String] {
        Array(distinct((raw ?? "").components(separatedBy: .newlines).map(trim).filter { !$0.isEmpty }).prefix(maxOwn))
    }
    public static func encodeOwn(_ list: [String]) -> String { list.joined(separator: "\n") }

    /// Adds `text` to `own`. Returns the new list and, if it was refused, the reason.
    public static func addOwn(_ own: [String], _ text: String) -> (list: [String], reason: String?) {
        let t = trim(text).replacingOccurrences(of: "[ \\t\\n\\x{0B}\\x{0C}\\r]+", with: " ", options: .regularExpression)
        let lower = t.lowercased()
        if t.utf16.count < 2 { return (own, "Type a phrase first.") }
        if t.utf16.count > maxLen { return (own, "Keep it under \(maxLen) letters.") }
        if own.contains(where: { $0.lowercased() == lower }) || all().contains(where: { $0.lowercased() == lower }) { return (own, "That phrase is already in your list.") }
        if own.count >= maxOwn { return (own, "You can keep up to \(maxOwn) of your own phrases.") }
        return (own + [t], nil)
    }

    /// The one-tap phrases on Speak: your own first, then the ones you starred, then everyday ones.
    public static func quick(own: [String], starred: Set<String>, limit: Int = 12) -> [String] {
        let basics = categories.first { $0.0 == "Basics" }?.1.prefix(4).map { $0 } ?? []
        return Array(distinct(own + all().filter { starred.contains($0) } + basics + ["How much is this?", "Where is the bathroom?", "Water, please", "I need help"]).prefix(limit))
    }
}

public enum LangData {
    public static let base = "en"

    static let byCountry: [String: [String]] = [
        "in": ["hi", "bn", "ta", "te", "mr", "gu", "kn", "ur"], "vn": ["vi"], "th": ["th"], "id": ["id"], "my": ["ms"], "sg": ["zh", "ms", "ta"], "ph": ["tl"],
        "jp": ["ja"], "kr": ["ko"], "cn": ["zh"], "tw": ["zh"], "hk": ["zh"], "fr": ["fr"], "de": ["de"], "at": ["de"], "ch": ["de", "fr", "it"],
        "es": ["es"], "mx": ["es"], "ar": ["es"], "co": ["es"], "cl": ["es"], "pe": ["es"], "pt": ["pt"], "br": ["pt"], "it": ["it"],
        "nl": ["nl"], "be": ["nl", "fr"], "pl": ["pl"], "cz": ["cs"], "hu": ["hu"], "ro": ["ro"], "gr": ["el"], "tr": ["tr"],
        "ru": ["ru"], "ua": ["uk"], "se": ["sv"], "dk": ["da"], "no": ["no"], "fi": ["fi"],
        "ae": ["ar"], "sa": ["ar"], "eg": ["ar"], "qa": ["ar"], "kw": ["ar"], "ma": ["ar", "fr"], "jo": ["ar"], "il": ["he"], "ir": ["fa"],
        "pk": ["ur"], "bd": ["bn"], "lk": ["ta"], "ke": ["sw"], "tz": ["sw"], "za": ["af"],
    ]
    static let englishSpeaking: Set<String> = ["us", "gb", "ie", "au", "nz", "ca", "ng", "gh"]

    /// Language codes that make sense for a country, most common first. English-speaking countries need none.
    public static func suggest(_ countryIso: String?) -> [String] {
        let c = (countryIso ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if c.isEmpty || englishSpeaking.contains(c) { return [] }
        return byCountry[c] ?? []
    }

    /// Fixed English names, the same list Android uses, so a code reads the same on both phones.
    static let names: [String: String] = [
        "hi": "Hindi", "bn": "Bangla", "ta": "Tamil", "te": "Telugu", "mr": "Marathi", "gu": "Gujarati", "kn": "Kannada", "ur": "Urdu", "vi": "Vietnamese",
        "th": "Thai", "id": "Indonesian", "ms": "Malay", "zh": "Chinese", "tl": "Tagalog", "ja": "Japanese", "ko": "Korean", "fr": "French", "de": "German",
        "it": "Italian", "es": "Spanish", "pt": "Portuguese", "nl": "Dutch", "pl": "Polish", "cs": "Czech", "hu": "Hungarian", "ro": "Romanian", "el": "Greek",
        "tr": "Turkish", "ru": "Russian", "uk": "Ukrainian", "sv": "Swedish", "da": "Danish", "no": "Norwegian", "fi": "Finnish", "ar": "Arabic", "he": "Hebrew",
        "fa": "Persian", "sw": "Swahili", "af": "Afrikaans", "en": "English",
    ]
    public static func name(_ code: String) -> String {
        if let n = names[code] { return n }
        let d = Locale(identifier: "en").localizedString(forLanguageCode: code) ?? ""
        return d.isEmpty ? code : d.prefix(1).uppercased() + d.dropFirst()
    }

    /// Packs the user has but does not need in the current country. Offered for deletion, never deleted silently.
    public static func unused(downloaded: Set<String>, countryIso: String?) -> [String] {
        let needed = Set(suggest(countryIso)).union([base])
        return downloaded.filter { !needed.contains($0) }.sorted()
    }
}

/// Decides which heard fragments are worth translating while the phone listens continuously.
public enum TalkFilter {
    static let fillers: Set<String> = ["uh", "um", "umm", "uhh", "hmm", "mm", "mmm", "ah", "oh", "eh", "the", "a", "and", "so"]

    static func isCjk(_ u: UInt16) -> Bool {
        switch u {
        case 0x3400...0x4DBF, 0x4E00...0x9FFF, 0xF900...0xFAFF, 0x2E80...0x2FDF, 0x3005, 0x3007, 0x3021...0x3029, 0x3038...0x303B: return true      // Han
        case 0x3041...0x3096, 0x309D...0x309F: return true                                                                                       // Hiragana
        case 0x30A1...0x30FA, 0x30FD...0x30FF, 0x31F0...0x31FF, 0x32D0...0x32FE, 0x3300...0x3357, 0xFF66...0xFF6F, 0xFF71...0xFF9D: return true     // Katakana
        case 0x1100...0x11FF, 0x3131...0x318E, 0xAC00...0xD7A3, 0xFFA0...0xFFDC: return true                                                      // Hangul
        default: return false
        }
    }
    static func isSpace(_ u: UInt16) -> Bool { u == 0x20 || (0x09...0x0D).contains(u) || (0x1C...0x1F).contains(u) || u == 0x1680 || (0x2000...0x2006).contains(u) || (0x2008...0x200A).contains(u) || u == 0x2028 || u == 0x2029 || u == 0x205F || u == 0x3000 }

    /// True when `text` looks like real speech: not empty or tiny, not a filler sound, not the same sentence again within a few seconds.
    public static func usable(_ text: String, previous: String?, sincePreviousMs: Int64) -> Bool {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.isEmpty { return false }
        let u = Array(t.utf16)
        let chars = u.filter { !isSpace($0) }.count
        if chars < (u.contains(where: isCjk) ? 2 : 3) { return false }
        if fillers.contains(t.lowercased().trimmingCharacters(in: CharacterSet(charactersIn: ".,!? "))) { return false }
        if let p = previous, (0...8_000).contains(sincePreviousMs), p.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == t.lowercased() { return false }
        return true
    }
}

/// When continuous listening should stop by itself, to save battery and keep the microphone on no longer than needed.
public enum TalkIdle {
    public static let silenceMs: Int64 = 2 * 60_000, maxMs: Int64 = 15 * 60_000
    public static func reason(now: Int64, startedAt: Int64, lastActivity: Int64) -> String? {
        if now - lastActivity > silenceMs { return "Stopped after 2 minutes of silence to save battery. Tap to listen again." }
        if now - startedAt > maxMs { return "Stopped after 15 minutes. Tap to listen again." }
        return nil
    }
}

/// Searching, day headings and export for the saved conversation.
public enum ChatLog {
    public struct Line: Codable, Equatable, Identifiable {
        public var mine: Bool, big: String, small: String, time: Int64
        public var id: String { "\(time)|\(mine)|\(big)" }
        public init(mine: Bool, big: String, small: String, time: Int64) { self.mine = mine; self.big = big; self.small = small; self.time = time }
    }

    /// Lower case without accents, so "xin chao" finds "Xin chào" and "ga tau" finds "ga tàu".
    static func plain(_ s: String) -> String {
        let marks: Set<Unicode.GeneralCategory> = [.nonspacingMark, .spacingMark, .enclosingMark]
        let stripped = String(String.UnicodeScalarView(s.lowercased().decomposedStringWithCanonicalMapping.unicodeScalars.filter { !marks.contains($0.properties.generalCategory) }))
        return stripped.replacingOccurrences(of: "đ", with: "d")
    }

    /// Every word typed must appear in either language of the line. Blank search matches everything.
    public static func matches(_ query: String, _ line: Line) -> Bool {
        let words = plain(query.trimmingCharacters(in: .whitespacesAndNewlines)).components(separatedBy: CharacterSet(charactersIn: " \t\n\r\u{0B}\u{0C}")).filter { !$0.isEmpty }
        let big = plain(line.big), small = plain(line.small)
        return words.allSatisfy { big.contains($0) || small.contains($0) }
    }

    public static func day(_ millis: Int64, zone: TimeZone = .current) -> Int64 { Zones.day(zone, Date(timeIntervalSince1970: Double(millis) / 1000)) }

    /// "Today", "Yesterday" or the date.
    public static func dayLabel(_ d: Int64, today: Int64, zone: TimeZone = .current, format: (Int64) -> String) -> String {
        if d == today { return "Today" }
        if d == today - 1 { return "Yesterday" }
        let c = ExpiryLogic.civil(fromEpochDay: d)
        var cal = Calendar(identifier: .gregorian); cal.timeZone = zone
        let start = cal.date(from: DateComponents(year: c.year, month: c.month, day: c.day)) ?? Date(timeIntervalSince1970: Double(d) * 86_400)
        return format(Int64((start.timeIntervalSince1970 * 1000).rounded()))
    }

    /// Plain text, oldest first: "[10:32] Them: ..." and "[10:33] Me: ...", with the translation on the next line.
    public static func export(_ lines: [Line], dateFormat: (Int64) -> String, timeFormat: (Int64) -> String) -> String {
        var s = ""; var last: String? = nil
        for l in lines.enumerated().sorted(by: { $0.element.time != $1.element.time ? $0.element.time < $1.element.time : $0.offset < $1.offset }).map({ $0.element }) {
            let d = dateFormat(l.time)
            if d != last { if last != nil { s += "\n" }; s += d + "\n"; last = d }
            s += "[" + timeFormat(l.time) + "] " + (l.mine ? "Me" : "Them") + ": " + l.big.replacingOccurrences(of: "\n", with: " ") + "\n"
            if !l.small.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += "    " + l.small.replacingOccurrences(of: "\n", with: " ") + "\n" }
        }
        return s
    }
}
