import Foundation

// Swift port of nearby places (OpenStreetMap Overpass), Wikipedia sights, storage groups, the privacy score and reminder reliability.
// Proven by docs/ios/nearby-vectors.json (made by the Android code).

public struct Place: Codable, Equatable, Identifiable { public var id: Int64; public var name, category: String; public var lat, lon: Double; public var extra: String; public var savedAt: Int64
    public init(id: Int64, name: String, category: String, lat: Double, lon: Double, extra: String, savedAt: Int64) { self.id = id; self.name = name; self.category = category; self.lat = lat; self.lon = lon; self.extra = extra; self.savedAt = savedAt } }

public struct NearbyError: Error, Equatable { public let message: String; public init(_ m: String) { message = m } }


public struct WikiPlace: Codable, Equatable { public let pageId: Int64; public let title, summary: String; public let lat, lon: Double
    public init(pageId: Int64, title: String, summary: String, lat: Double, lon: Double) { self.pageId = pageId; self.title = title; self.summary = summary; self.lat = lat; self.lon = lon } }

/// "What is around here": short Wikipedia summaries of sights near a point, from the free Wikipedia API (no account, no key).
public enum Wiki {
    public static func url(lat: Double, lon: Double, radiusM: Int = 1500, limit: Int = 12, lang: String = "en") -> String {
        let c = Geo.urlEncode(JFormat.fixed(lat, 3) + "|" + JFormat.fixed(lon, 3))
        return "https://\(lang).wikipedia.org/w/api.php?action=query&generator=geosearch&ggscoord=\(c)&ggsradius=\(min(max(radiusM, 100), 10_000))&ggslimit=\(min(max(limit, 1), 20))&prop=extracts%7Ccoordinates&exintro=1&explaintext=1&exsentences=2&exlimit=max&colimit=max&format=json&formatversion=2"
    }

    public static func parse(_ json: String) throws -> [WikiPlace] {
        guard let root = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any] else { throw NearbyError("Wikipedia sent a reply the app could not read.") }
        guard let pages = (root["query"] as? [String: Any])?["pages"] as? [Any] else { return [] }
        var out: [WikiPlace] = []
        for x in pages {
            guard let p = x as? [String: Any], let c = (p["coordinates"] as? [Any])?.first as? [String: Any], let la = (c["lat"] as? NSNumber)?.doubleValue, let lo = (c["lon"] as? NSNumber)?.doubleValue else { continue }
            let text = (p["extract"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines), title = (p["title"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if text.isEmpty || title.isEmpty { continue }
            out.append(WikiPlace(pageId: (p["pageid"] as? NSNumber)?.int64Value ?? 0, title: Nearby.take(title, 100), summary: Nearby.take(text, 400), lat: la, lon: lo))
        }
        return out
    }

    /// Closest first from the given point.
    public static func sortByDistance(_ list: [WikiPlace], lat: Double, lon: Double) -> [(WikiPlace, Double)] {
        list.map { ($0, Geo.distanceKm(lat, lon, $0.lat, $0.lon) * 1000.0) }.enumerated().sorted { $0.element.1 != $1.element.1 ? $0.element.1 < $1.element.1 : $0.offset < $1.offset }.map { $0.element }
    }
    public static func encode(_ l: [WikiPlace]) -> String { String(decoding: (try? JSONEncoder().encode(l)) ?? Data(), as: UTF8.self) }
    public static func decode(_ raw: String?) -> [WikiPlace] { raw.flatMap { try? JSONDecoder().decode([WikiPlace].self, from: Data($0.utf8)) } ?? [] }
    public static func pageUrl(_ p: WikiPlace, lang: String = "en") -> String { "https://\(lang).wikipedia.org/?curid=\(p.pageId)" }
    /// One request: the first three sentences of one named article (a place's own "wikipedia" tag). Only the article title is sent, not the user's position.
    public static func summaryUrl(lang: String, title: String) -> String {
        "https://\(lang).wikipedia.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1&exsentences=3&redirects=1&titles=" + Nearby.formEncode(title) + "&format=json&formatversion=2"
    }
    /// The text of the article, or nil if the article is missing or has no text.
    public static func parseSummary(_ json: String) throws -> String? {
        guard let root = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any] else { throw NearbyError("Wikipedia sent a reply the app could not read.") }
        guard let p = ((root["query"] as? [String: Any])?["pages"] as? [Any])?.first as? [String: Any] else { return nil }
        if (p["missing"] as? NSNumber)?.boolValue == true { return nil }
        let t = (p["extract"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        return t.isEmpty ? nil : Nearby.take(t, 500)
    }
    public static let userAgent = "TravelMate/0.7 (iOS; offline travel app)"
    public static func transitUrl(lat: Double, lon: Double) -> String { "https://www.google.com/maps/dir/?api=1&destination=\(JFormat.fixed(lat, 5)),\(JFormat.fixed(lon, 5))&travelmode=transit" }
}

/// Splits the app's stored files into the groups shown on the storage screen.
public enum StorageLogic {
    public enum Bucket: String, CaseIterable {
        case DATA, TRANSLATION, SPEECH, MAPS, DOCUMENTS, SNAPSHOTS, OTHER
        public var label: String { switch self { case .DATA: return "Your data"; case .TRANSLATION: return "Language packs"; case .SPEECH: return "Offline speech"; case .MAPS: return "Offline maps"; case .DOCUMENTS: return "Document photos"; case .SNAPSHOTS: return "Safety copies"; case .OTHER: return "Other" } }
    }
    public static func classify(_ path: String) -> Bucket {
        let p = path.replacingOccurrences(of: "\\", with: "/").lowercased()
        if p.contains("/vosk/") { return .SPEECH }
        if p.contains("mbgl") || p.contains("maplibre") { return .MAPS }
        if p.contains("mlkit") || p.contains("translate") || p.contains("/mlkit") { return .TRANSLATION }
        if p.contains("/snapshots/") { return .SNAPSHOTS }
        if p.contains("/docs/") || p.contains("/docs_decoy/") { return .DOCUMENTS }
        if p.contains("/databases/") || p.hasSuffix(".db") || p.hasSuffix(".db-wal") || p.hasSuffix(".db-shm") { return .DATA }
        return .OTHER
    }
    public static func mb(_ bytes: Int64) -> String { bytes < 1024 * 1024 ? JFormat.fixed(Double(bytes) / 1024.0, 0) + " KB" : JFormat.fixed(Double(bytes) / 1048576.0, 1) + " MB" }
}

/// A simple 0-100 score and checklist so the user can see how well the phone side is protected.
public enum PrivacyScore {
    public struct Item: Equatable { public let ok: Bool; public let title, detail: String; public let points: Int }
    public static func items(appPin: Bool, duressPin: Bool, backupDaysAgo: Int64?, aiOn: Bool) -> [Item] {
        let backupDetail: String
        if let d = backupDaysAgo { backupDetail = d > 30 ? "Last backup was \(d) days ago." : "Last backup \(d) days ago." } else { backupDetail = "No backup yet. Create one in More > Backup and security in case the phone is lost." }
        return [
            Item(ok: true, title: "Data is encrypted on this phone", detail: "Expenses, passwords, documents and notes are stored with AES-256 encryption.", points: 30),
            Item(ok: appPin, title: "App PIN set", detail: appPin ? "Only your PIN opens the app." : "Set an app PIN in More > Backup and security so a forced fingerprint cannot open it.", points: 20),
            Item(ok: duressPin, title: "Duress PIN set", detail: duressPin ? "A second PIN opens a harmless decoy." : "Optional: a second PIN that opens a decoy if you are pressured.", points: 10),
            Item(ok: backupDaysAgo != nil && backupDaysAgo! <= 30, title: "Recent encrypted backup", detail: backupDetail, points: 25),
            Item(ok: true, title: "Screenshots and recents are blocked", detail: "The app hides its content from screenshots and the recent-apps view.", points: 10),
            Item(ok: !aiOn, title: aiOn ? "AI assistant is on" : "AI assistant is off", detail: aiOn ? "Only text you approve is sent, with personal details removed. Turn it off any time in Settings." : "Nothing is sent to any AI service.", points: 5),
        ]
    }
    /// The AI being on does not lower the score: it is the user's choice and is filtered, so it only counts when it is off.
    public static func score(_ items: [Item]) -> Int { min(max(items.filter { $0.ok || $0.title.hasPrefix("AI assistant is on") }.reduce(0) { $0 + $1.points }, 0), 100) }
}

public enum Reliability {
    public struct Check: Equatable { public let title: String; public let ok: Bool; public let fix: String }
    public static func evaluate(notificationsOn: Bool, ignoringBatteryOptimisation: Bool) -> [Check] { [
        Check(title: "Notifications allowed", ok: notificationsOn, fix: "Allow notifications for Travel Buddy in the phone settings, or no reminder can show."),
        Check(title: "Not limited by battery saver", ok: ignoringBatteryOptimisation, fix: "Some phones delay or stop reminders to save battery. Set Travel Buddy to \"Unrestricted\" or \"Don't optimise\"."),
    ] }
}
