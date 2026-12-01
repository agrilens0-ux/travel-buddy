import Foundation

// Swift port of logic/PickupLayout.kt: the lines, settings and sizes of the customisable Pickup name card. Pure.

public struct PickupText: Equatable {
    public var welcome = "Welcome", name = "", company = "", subtitle = "", welcomeT = "", subtitleT = ""
    public init(welcome: String = "Welcome", name: String = "", company: String = "", subtitle: String = "", welcomeT: String = "", subtitleT: String = "") {
        self.welcome = welcome; self.name = name; self.company = company; self.subtitle = subtitle; self.welcomeT = welcomeT; self.subtitleT = subtitleT
    }
}

public enum PickupSize: String, CaseIterable {
    case small = "SMALL", medium = "MEDIUM", auto = "AUTO"
    public var label: String { switch self { case .small: return "Small"; case .medium: return "Medium"; case .auto: return "Largest that fits" } }
    public var factor: Float { switch self { case .small: return 0.6; case .medium: return 0.8; case .auto: return 1 } }
}

public struct PickupSettings: Equatable {
    public var text = PickupText(), size = PickupSize.auto, white = true, langCode = "", hasLogo = false, maxBrightness = true
    public init(text: PickupText = PickupText(), size: PickupSize = .auto, white: Bool = true, langCode: String = "", hasLogo: Bool = false, maxBrightness: Bool = true) {
        self.text = text; self.size = size; self.white = white; self.langCode = langCode; self.hasLogo = hasLogo; self.maxBrightness = maxBrightness
    }

    public static func toJson(_ s: PickupSettings) -> String {
        let o: [String: Any] = ["welcome": s.text.welcome, "name": s.text.name, "company": s.text.company, "subtitle": s.text.subtitle, "welcomeT": s.text.welcomeT, "subtitleT": s.text.subtitleT,
                                "size": s.size.rawValue, "white": s.white, "lang": s.langCode, "logo": s.hasLogo, "bright": s.maxBrightness]
        let d = try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys]); return d.flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
    }

    public static func fromJson(_ json: String?) -> PickupSettings? {
        guard let s = json, let d = s.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] else { return nil }
        func str(_ k: String, _ n: Int, _ def: String = "") -> String { String(((o[k] as? String) ?? def).prefix(n)) }
        func bool(_ k: String, _ def: Bool) -> Bool { (o[k] as? NSNumber)?.boolValue ?? def }
        return PickupSettings(text: PickupText(welcome: str("welcome", 60, "Welcome"), name: str("name", 120), company: str("company", 80), subtitle: str("subtitle", 100), welcomeT: str("welcomeT", 120), subtitleT: str("subtitleT", 200)),
                              size: PickupSize(rawValue: (o["size"] as? String) ?? "") ?? .auto, white: bool("white", true), langCode: (o["lang"] as? String) ?? "", hasLogo: bool("logo", false), maxBrightness: bool("bright", true))
    }

    /// One card per trip, kept as one JSON object in the settings (`pickup`): trip id to the card's own JSON text.
    public static func decodeAll(_ json: String?) -> [String: String] {
        guard let s = json, let d = s.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] else { return [:] }
        return o.compactMapValues { $0 as? String }
    }
    public static func encodeAll(_ m: [String: String]) -> String {
        let d = try? JSONSerialization.data(withJSONObject: m, options: [.sortedKeys]); return d.flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
    }
}

public struct PickupSizes: Equatable { public let welcome, name, company, subtitle, logoDp: Int }

public enum PickupLayout {
    public static func defaultName(travellers: [String], profileName: String?) -> String {
        if let t = travellers.first(where: { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }) { return t.trimmingCharacters(in: .whitespacesAndNewlines) }
        return (profileName ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    public static func bilingual(_ t: PickupText) -> Bool {
        !t.welcomeT.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && t.welcomeT.caseInsensitiveCompare(t.welcome) != .orderedSame
    }

    public static func fitSp(_ text: String, widthDp: Float, heightDp: Float, maxSp: Int, minSp: Int = 12) -> Int {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.isEmpty || widthDp <= 0 || heightDp <= 0 { return minSp }
        var sp = maxSp
        while sp > minSp {
            if Float(linesNeeded(t, widthDp: widthDp, sp: sp)) * Float(sp) * 1.15 <= heightDp { return sp }
            sp -= 1
        }
        return minSp
    }

    public static func linesNeeded(_ text: String, widthDp: Float, sp: Int) -> Int {
        let perLine = max(1, Int(widthDp / (Float(sp) * 0.55)))
        var lines = 1, cur = 0
        for w in text.trimmingCharacters(in: .whitespacesAndNewlines).split(whereSeparator: { $0 == " " || $0 == "\t" || $0 == "\n" || $0 == "\r" }).map(String.init) {
            let n = w.utf16.count
            if n > perLine {
                if cur > 0 { lines += 1 }
                let chunks = Int((Double(n) / Double(perLine)).rounded(.up))
                lines += chunks - 1
                cur = n - (chunks - 1) * perLine
            } else if cur == 0 { cur = n }
            else if cur + 1 + n <= perLine { cur += 1 + n }
            else { lines += 1; cur = n }
        }
        return lines
    }

    public static func sizes(_ t: PickupText, hasLogo: Bool, size: PickupSize, widthDp: Float, heightDp: Float, landscape: Bool? = nil) -> PickupSizes {
        let land = landscape ?? (widthDp > heightDp)
        let showT = bilingual(t)
        func has(_ s: String) -> Bool { !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        var parts: [String: Float] = [:]
        if has(t.welcome) { parts["welcome"] = showT ? 1.6 : 1 }
        parts["name"] = 3
        if has(t.company) { parts["company"] = 1.3 }
        if has(t.subtitle) { parts["subtitle"] = showT ? 1.6 : 1 }
        let logoDp = !hasLogo ? 0 : Int(land ? min(heightDp * 0.3, widthDp * 0.2) : heightDp * 0.18)
        let room = max(heightDp - Float(hasLogo && !land ? logoDp : 0) - 24, 40)
        let total = parts.values.reduce(0, +)
        let usableW = max(widthDp - 32 - Float(hasLogo && land ? logoDp : 0), 40)
        func sized(_ k: String, _ text: String, _ maxSp: Int, _ extra: String = "") -> Int {
            guard let weight = parts[k] else { return 0 }
            let fit = fitSp((text + " " + extra).trimmingCharacters(in: .whitespacesAndNewlines), widthDp: usableW, heightDp: room * weight / total, maxSp: maxSp)
            return max(12, Int(Float(fit) * size.factor))
        }
        return PickupSizes(welcome: sized("welcome", t.welcome, land ? 40 : 56, showT ? t.welcomeT : ""),
                           name: sized("name", has(t.name) ? t.name : " ", land ? 80 : 110),
                           company: sized("company", t.company, land ? 32 : 44),
                           subtitle: sized("subtitle", t.subtitle, land ? 28 : 36, showT ? t.subtitleT : ""),
                           logoDp: logoDp)
    }
}
