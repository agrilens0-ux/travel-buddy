import Foundation

// Swift port of logic/HotelBack.kt: the honest text of "Take me back to my hotel" (map and turn-by-turn status, distance estimate, taxi card lines).

public enum LocalSource: String {
    case typed = "TYPED", translated = "TRANSLATED"
    public var label: String { self == .typed ? "Typed or imported by you" : "Machine translation: check it with the hotel" }
}

public struct HotelLocal: Equatable {
    public var text: String, source: LocalSource
    public init(text: String = "", source: LocalSource = .typed) { self.text = text; self.source = source }
}

public enum HotelBack {
    public static func mapStatus(areaSaved: Bool, placesOnly: Bool) -> String {
        if areaSaved { return "Offline MAP: available. A map area is saved on this phone, so the map picture shows with no signal." }
        if placesOnly { return "Offline MAP: only the list of places is saved, not the map pictures. Save the area on the map first." }
        return "Offline MAP: not saved. Save the area around your hotel on the map while you have signal."
    }

    /// iPhone wording: this app has no turn-by-turn engine here either. Always shown, whatever the map status is.
    public static let navStatus = "Offline TURN-BY-TURN: not available in this app. Use the compass arrow and the straight-line distance at the top of this page, or open Organic Maps (free) which can navigate with no signal once its map is downloaded."

    public static func distanceText(meters: Double, ageMinutes: Int64?) -> String {
        let d: String
        if meters < 1000 { d = "\(max(Int((meters / 10.0).rounded()) * 10, 10)) m" } else { d = JFormat.fixed(meters / 1000, 1) + " km" }
        var age = ""
        if let a = ageMinutes {
            if a < 1 { age = ", from your position just now" }
            else if a < 120 { age = ", from your last known position (\(a) min old)" }
            else { age = ", from your last known position (\(a / 60) h old)" }
        }
        return meters < 25 ? "You are at the hotel." : "About \(d) in a straight line\(age). This is an estimate: the walking or driving route is longer."
    }

    public struct TaxiLines: Equatable { public let request, name, local, english, phone: String }

    public static func taxiLines(request: String, name: String, localAddress: String, englishAddress: String, phone: String) -> TaxiLines {
        func t(_ s: String) -> String { s.trimmingCharacters(in: .whitespacesAndNewlines) }
        return TaxiLines(request: t(request), name: t(name), local: t(localAddress), english: t(englishAddress), phone: t(phone))
    }

    public static func shareText(name: String, local: String, english: String, phone: String, at: LatLon?) -> String {
        func blank(_ s: String) -> Bool { s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        func t(_ s: String) -> String { s.trimmingCharacters(in: .whitespacesAndNewlines) }
        var l: [String] = []
        if !blank(name) { l.append(t(name)) }
        if !blank(local) { l.append(t(local)) }
        if !blank(english) { l.append(t(english)) }
        if !blank(phone) { l.append("Phone: " + t(phone)) }
        if let a = at { l.append(Nav.shareText(blank(name) ? "My hotel" : name, a)) }
        return l.joined(separator: "\n")
    }

    public static func dialable(_ phone: String) -> String {
        let p = phone.trimmingCharacters(in: .whitespacesAndNewlines)
        return (p.hasPrefix("+") ? "+" : "") + p.filter { $0 >= "0" && $0 <= "9" }
    }

    /// The language to offer for translating the address: the first language of the trip's country that is not English, or nil.
    public static func localLanguage(_ country: String) -> String? { LangData.suggest(country).first.flatMap { $0 == "en" ? nil : $0 } }

    // MARK: storage of the local-language address, per trip (settings tm_tready key `hotellocal`)
    public static func encodeLocal(_ m: [String: HotelLocal]) -> String {
        var o: [String: [String: String]] = [:]
        for (k, v) in m where !v.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { o[k] = ["t": v.text, "s": v.source.rawValue] }
        let d = try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys]); return d.flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
    }

    public static func decodeLocal(_ json: String?) -> [String: HotelLocal] {
        guard let s = json, let d = s.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] else { return [:] }
        var m: [String: HotelLocal] = [:]
        for (k, v) in o { if let x = v as? [String: Any] { m[k] = HotelLocal(text: String(((x["t"] as? String) ?? "").prefix(400)), source: LocalSource(rawValue: (x["s"] as? String) ?? "") ?? .typed) } }
        return m
    }
}
