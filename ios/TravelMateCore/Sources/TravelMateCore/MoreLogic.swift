import Foundation

// Swift port of logic/MoreLogic.kt: the rules behind the Offline Center, Settings and Help pages. Nothing here reads a file or the network.

public enum OfflineLogic {
    /// The iPhone app has no Vosk or Whisper engine, so those kinds exist only to mirror Android; the iPhone screens never list them.
    public enum Kind: CaseIterable { case map, language, speech, whisperEngine, whisperModel, places, tripFiles, logos }

    /// One thing stored on the phone for offline use. `bytes` is what it really takes on disk.
    public struct Item: Equatable, Identifiable {
        public let kind: Kind
        public let key, title, detail: String
        public let bytes: Int64
        public let deletable: Bool
        public var id: String { "\(kind)-\(key)" }
        public init(kind: Kind, key: String, title: String, detail: String, bytes: Int64, deletable: Bool = true) { self.kind = kind; self.key = key; self.title = title; self.detail = detail; self.bytes = bytes; self.deletable = deletable }
    }

    /// "0 KB", "812 KB", "3.4 MB", "1.25 GB". Always the same on every phone (dot as decimal mark).
    public static func size(_ bytes: Int64) -> String {
        let b = max(0, bytes)
        if b < 1024 * 1024 { return "\(b / 1024) KB" }
        if b < 1024 * 1024 * 1024 { return JFormat.fixed(Double(b) / 1048576.0, 1) + " MB" }
        return JFormat.fixed(Double(b) / 1073741824.0, 2) + " GB"
    }

    public static func total(_ items: [Item]) -> Int64 { items.reduce(0) { $0 + max(0, $1.bytes) } }

    /// The fixed order of the groups on the page, so it does not jump around.
    public static func order(_ kind: Kind) -> Int { Kind.allCases.firstIndex(of: kind) ?? 0 }

    public static func share(_ total: Int64, _ n: Int) -> Int64 { n <= 0 ? 0 : max(0, total) / Int64(n) }

    public static func summary(usedBytes: Int64, freeBytes: Int64) -> String { "\(size(usedBytes)) used for offline use. \(size(freeBytes)) free on this phone." }

    public static func usedFraction(usedBytes: Int64, freeBytes: Int64) -> Float {
        let u = max(0, usedBytes), f = max(0, freeBytes)
        return u + f == 0 ? 0 : min(1, max(0, Float(Double(u) / Double(u + f))))
    }

    /// Why a download must not start now, or nil when it may. Wi-Fi only means a metered (mobile data) connection is refused.
    public static func blockedReason(wifiOnly: Bool, online: Bool, unmetered: Bool) -> String? {
        if !online { return "No internet connection right now." }
        if wifiOnly && !unmetered { return "Wi-Fi only is on and this phone is not on Wi-Fi. Connect to Wi-Fi, or turn Wi-Fi only off." }
        return nil
    }

    public enum Action { case downloadLanguage, downloadWhisper, openMaps }

    /// A suggestion for the active trip. It is only ever shown; a person has to tap the button.
    public struct Suggestion: Equatable, Identifiable {
        public let id, title, detail: String
        public let approxMb: Int
        public let action: Action
        public let code: String
        public init(id: String, title: String, detail: String, approxMb: Int, action: Action, code: String = "") { self.id = id; self.title = title; self.detail = detail; self.approxMb = approxMb; self.action = action; self.code = code }
    }

    static func countryName(_ iso: String) -> String {
        let n = Locale(identifier: "en").localizedString(forRegionCode: iso.uppercased()) ?? ""
        return n.isEmpty ? iso.uppercased() : n
    }

    public static func suggestions(countryIso: String, haveLanguages: Set<String>, areaCountries: [String], whisperReady: Bool, whisperMb: Int) -> [Suggestion] {
        let iso = countryIso.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if iso.isEmpty { return [] }
        let place = countryName(iso)
        var out: [Suggestion] = []
        for code in LangData.suggest(iso) where !haveLanguages.contains(code) {
            out.append(Suggestion(id: "lang-\(code)", title: "\(LangData.name(code)) language pack", detail: "So translation works offline in \(place).", approxMb: 30, action: .downloadLanguage, code: code))
        }
        let areas = areaCountries.map { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
        if !areas.contains(where: { $0 == iso || $0 == place.lowercased() }) {
            out.append(Suggestion(id: "map-\(iso)", title: "A map of \(place)", detail: "Open Maps, choose the area you will be in and save it. You pick the area.", approxMb: 50, action: .openMaps))
        }
        if !whisperReady && whisperMb > 0 {
            out.append(Suggestion(id: "whisper", title: "Clearer listening", detail: "Better speech recognition without internet. Best on Wi-Fi.", approxMb: whisperMb, action: .downloadWhisper, code: "base"))
        }
        return out
    }

    /// The warning before deleting, saying plainly what stops working.
    public static func deleteWarning(_ kind: Kind, _ name: String) -> String {
        switch kind {
        case .map: return "Delete the saved map \"\(name)\"? The map of that area will not show without internet until you save it again."
        case .language: return "Delete the \(name) language pack? Translation to and from \(name) will not work offline until you download it again."
        case .speech: return "Delete the offline speech model for \(name)? Listening to \(name) will need internet (or the phone's own recogniser) until you download it again."
        case .whisperModel: return "Delete the clearer-listening model \"\(name)\"? The normal listening is used instead until you download it again."
        case .whisperEngine: return "Delete the clearer-listening engine? Clearer listening stops working until it is downloaded again."
        case .places: return "Delete the saved places list for \"\(name)\"? Nearby places in that area will need internet until you update them again."
        case .tripFiles: return "Delete the imported trip files? Trips stay, but the original files you imported are removed from this phone."
        case .logos: return "Delete the pickup card logos? The pickup cards stay, without the logo."
        }
    }
}

/// Builds the text of "Report a problem". Only technical numbers go in: no names, no trip, document or expense contents.
public enum Diagnostics {
    /// `osName` is "Android" or "iOS"; `sdk` is the Android API level (nil on iPhone).
    public static func build(appVersion: String, versionCode: Int64, phoneModel: String, osName: String = "Android", osVersion: String, sdk: Int? = nil,
                             usedBytes: Int64, freeBytes: Int64, parts: [(String, Int64)], exitReport: String, crashFirstLine: String?) -> String {
        var s = "Travel Buddy problem report\n"
        s += "App: \(appVersion) (code \(versionCode))\n"
        s += "Phone: \(phoneModel)\n"
        s += "\(osName): \(osVersion)" + (sdk.map { " (API \($0))" } ?? "") + "\n"
        s += "Offline files: \(OfflineLogic.size(usedBytes)), free space: \(OfflineLogic.size(freeBytes))\n"
        for p in parts where p.1 > 0 { s += "  \(p.0): \(OfflineLogic.size(p.1))\n" }
        if let c = crashFirstLine, !c.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += "Last error: \(String(c.trimmingCharacters(in: .whitespacesAndNewlines).prefix(200)))\n" }
        let ex = exitReport.trimmingCharacters(in: .whitespacesAndNewlines)
        s += (ex.isEmpty ? "Why the app last stopped: nothing unusual recorded." : ex) + "\n"
        return s + "No personal data, trips, documents or expenses are included."
    }
}

/// A tiny reader for the bundled help and legal texts (headings, bullets, paragraphs).
public enum HelpDoc {
    public enum Block: Equatable { case h1(String), h2(String), bullet(String), para(String) }

    public static let ownerPlaceholder = "[OWNER NAME]"
    public static let emailPlaceholder = "[CONTACT EMAIL]"

    /// Placeholders the owner has not filled in yet are shown honestly, not as brackets that look like a mistake.
    public static func fillPlaceholders(_ text: String) -> String {
        text.replacingOccurrences(of: ownerPlaceholder, with: "(owner name: to be filled in by the owner)").replacingOccurrences(of: emailPlaceholder, with: "(contact email: to be filled in by the owner)")
    }

    public static func hasPlaceholders(_ text: String) -> Bool { text.contains(ownerPlaceholder) || text.contains(emailPlaceholder) }

    private static func clean(_ s: String) -> String {
        var t = s.replacingOccurrences(of: "**", with: "").replacingOccurrences(of: "__", with: "").replacingOccurrences(of: "`", with: "")
        t = t.replacingOccurrences(of: "\\[([^\\]]+)\\]\\(([^)]+)\\)", with: "$1 ($2)", options: .regularExpression)
        return t.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static func trimStart(_ s: String, _ c: Character) -> String { String(s.drop { $0 == c }) }
    private static func isBlank(_ s: String) -> Bool { s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    public static func parse(_ text: String) -> [Block] {
        var out: [Block] = []
        var para = ""
        func flush() { if !isBlank(para) { out.append(.para(clean(para))) }; para = "" }
        let lines = text.replacingOccurrences(of: "\r\n", with: "\n").replacingOccurrences(of: "\r", with: "\n").components(separatedBy: "\n")
        for raw in lines {
            var line = raw
            while let l = line.last, l.isWhitespace { line.removeLast() }
            let lead = String(line.drop { $0.isWhitespace })
            if isBlank(line) { flush() }
            else if line.hasPrefix("## ") || line.hasPrefix("### ") { flush(); out.append(.h2(clean(trimStart(line, "#")))) }
            else if line.hasPrefix("# ") { flush(); out.append(.h1(clean(trimStart(line, "#")))) }
            else if lead.hasPrefix("- ") || lead.hasPrefix("* ") { flush(); out.append(.bullet(clean(String(lead.dropFirst(2))))) }
            else if lead.range(of: "^\\d+[.)] .*", options: .regularExpression) != nil { flush(); out.append(.bullet(clean(lead))) }
            else if line.trimmingCharacters(in: .whitespacesAndNewlines) == "---" { flush() }
            else if lead.hasPrefix("|") {
                flush()
                var t = line.trimmingCharacters(in: .whitespacesAndNewlines)
                while t.hasPrefix("|") { t.removeFirst() }
                while t.hasSuffix("|") { t.removeLast() }
                let cells = t.split(separator: "|", omittingEmptySubsequences: false).map { clean(String($0)) }
                if !cells.allSatisfy({ $0.isEmpty || $0.allSatisfy { $0 == "-" || $0 == ":" } }) { out.append(.bullet(cells.filter { !$0.isEmpty }.joined(separator: "  ·  "))) }
            }
            else if line.hasPrefix(">") { if !para.isEmpty { para += " " }; para += trimStart(line, ">").trimmingCharacters(in: .whitespacesAndNewlines) }
            else { if !para.isEmpty { para += " " }; para += line.trimmingCharacters(in: .whitespacesAndNewlines) }
        }
        flush()
        return out
    }
}
