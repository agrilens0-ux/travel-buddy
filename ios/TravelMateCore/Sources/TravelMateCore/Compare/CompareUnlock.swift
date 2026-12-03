import Foundation

// Swift port of compare/UnlockStore.kt: the one-time unlock of a site.

/// One travel website that may show a robot check to the hidden reader and that a person can "unlock" once in a visible browser.
/// `domains` are the ONLY domains whose cookies are ever kept or given back for it (the site and its sub-domains).
public struct UnlockSite: Equatable {
    public let id, name: String
    public let domains: [String]
    public let home: String
    /// Is `host` the site's own domain or one of its sub-domains? (The only test that decides whether a cookie or a page belongs to the site.)
    public func owns(_ host: String?) -> Bool {
        guard var h = host?.lowercased() else { return false }
        while h.hasPrefix(".") { h.removeFirst() }
        while h.hasSuffix(".") { h.removeLast() }
        return domains.contains { h == $0 || h.hasSuffix("." + $0) }
    }
}

public enum UnlockSites {
    public static let all: [UnlockSite] = [
        UnlockSite(id: "kayak", name: "Kayak", domains: ["kayak.co.in", "kayak.com"], home: "https://www.kayak.co.in/flights"),
        UnlockSite(id: "momondo", name: "Momondo", domains: ["momondo.in", "momondo.com"], home: "https://www.momondo.in/flights"),
        UnlockSite(id: "skyscanner", name: "Skyscanner", domains: ["skyscanner.co.in", "skyscanner.net", "skyscanner.com"], home: "https://www.skyscanner.co.in/"),
        UnlockSite(id: "ixigo", name: "ixigo", domains: ["ixigo.com"], home: "https://www.ixigo.com/flights"),
        UnlockSite(id: "yatra", name: "Yatra", domains: ["yatra.com"], home: "https://www.yatra.com/flights"),
        UnlockSite(id: "emt", name: "EaseMyTrip", domains: ["easemytrip.com"], home: "https://www.easemytrip.com/flights.html"),
        UnlockSite(id: "ct", name: "Cleartrip", domains: ["cleartrip.com"], home: "https://www.cleartrip.com/flights"),
        UnlockSite(id: "gb", name: "Goibibo", domains: ["goibibo.com"], home: "https://www.goibibo.com/flights/"),
        UnlockSite(id: "mmt", name: "MakeMyTrip", domains: ["makemytrip.com"], home: "https://www.makemytrip.com/flights/"),
        UnlockSite(id: "gh", name: "Google Hotels", domains: ["google.com"], home: "https://www.google.com/travel/hotels?hl=en"),
        UnlockSite(id: "agoda", name: "Agoda", domains: ["agoda.com"], home: "https://www.agoda.com/"),
    ]
    public static func byId(_ id: String) -> UnlockSite? { all.first { $0.id == id } }
}

/// A cookie as kept on the phone (plain values, so it can be tested without WebKit; the app converts to and from HTTPCookie).
public struct StoredCookie: Equatable {
    public let name, value, domain, path: String
    public let secure: Bool
    public let expires: Double?          // seconds since 1970, nil = a session cookie
    public init(name: String, value: String, domain: String, path: String = "/", secure: Bool = true, expires: Double? = nil) {
        self.name = name; self.value = value; self.domain = domain; self.path = path; self.secure = secure; self.expires = expires
    }
    var json: [String: Any] { var o: [String: Any] = ["n": name, "v": value, "d": domain, "p": path, "s": secure]; if let e = expires { o["e"] = e }; return o }
    init?(_ o: [String: Any]) {
        guard let n = o["n"] as? String, let v = o["v"] as? String, let d = o["d"] as? String else { return nil }
        self.init(name: n, value: v, domain: d, path: (o["p"] as? String) ?? "/", secure: (o["s"] as? Bool) ?? true, expires: (o["e"] as? NSNumber)?.doubleValue)
    }
}

/// The one-time unlock of a site: the cookies the site gave to a REAL person who passed its robot check in the visible browser, kept for that site only.
/// Rules (no evasion): only cookies of the site's own domains are kept or given back (never another site's, never a third party's); a pass that stops
/// working is dropped ("Unlock again"); `forget` removes one site; erase-all removes everything. Nothing here solves, clicks or hides anything.
public final class UnlockStore {
    public static let oldMs: Int64 = 30 * 24 * 3_600_000
    private let kv: KeyValue
    private let now: () -> Int64
    public init(_ kv: KeyValue, now: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) }) { self.kv = kv; self.now = now }

    private func key(_ id: String) -> String { "ck_" + id }
    private func atKey(_ id: String) -> String { "at_" + id }
    private func againKey(_ id: String) -> String { "again_" + id }

    /// Keeps the cookies of `siteId` found in `all` (own domains only; the rest is ignored). Returns how many were kept; 0 keeps nothing and leaves the site locked.
    @discardableResult
    public func capture(_ siteId: String, from all: [StoredCookie]) -> Int {
        guard let site = UnlockSites.byId(siteId) else { return 0 }
        let own = all.filter { site.owns($0.domain) && !$0.name.isEmpty }
        if own.isEmpty { return 0 }
        guard let d = try? JSONSerialization.data(withJSONObject: own.map { $0.json }) else { return 0 }
        kv.put(key(siteId), String(decoding: d, as: UTF8.self)); kv.put(atKey(siteId), String(now())); kv.put(againKey(siteId), nil)
        return own.count
    }

    /// The kept cookies of `siteId` to put back into the reader's private store. A cookie of a foreign host is never given back.
    public func cookies(_ siteId: String) -> [StoredCookie] {
        guard let site = UnlockSites.byId(siteId), let t = kv.get(key(siteId)), let a = (try? JSONSerialization.jsonObject(with: Data(t.utf8))) as? [[String: Any]] else { return [] }
        let nowSec = Double(now()) / 1000
        return a.compactMap { StoredCookie($0) }.filter { site.owns($0.domain) && !$0.name.contains(";") && !$0.name.contains(" ") && ($0.expires ?? Double.infinity) > nowSec }
    }

    public func hasPass(_ id: String) -> Bool { kv.get(key(id)) != nil }
    /// True when a pass is kept and the site did not refuse it since.
    public func isUnlocked(_ id: String) -> Bool { hasPass(id) && kv.get(againKey(id)) == nil }
    /// True when a pass was kept but the site refused it: the row says "Unlock again".
    public func needsUnlockAgain(_ id: String) -> Bool { kv.get(againKey(id)) != nil }
    public func unlockedAt(_ id: String) -> Int64 { kv.get(atKey(id)).flatMap { Int64($0) } ?? 0 }
    public func isOld(_ id: String) -> Bool { hasPass(id) && now() - unlockedAt(id) > Self.oldMs }

    /// The site refused the kept pass (robot check again): remember it, so the button reads "Unlock again". The cookies are dropped.
    public func markRefused(_ id: String) { if isUnlocked(id) { kv.put(key(id), nil); kv.put(againKey(id), String(now())) } }

    /// The site accepted the pass: keep whatever fresh cookies it handed out (the pass slides along). Only when the site is unlocked.
    public func refresh(_ id: String, from all: [StoredCookie]) {
        if isUnlocked(id) { let at = unlockedAt(id); if capture(id, from: all) > 0 { kv.put(atKey(id), String(at)) } }
    }

    public func forget(_ id: String) { kv.put(key(id), nil); kv.put(atKey(id), nil); kv.put(againKey(id), nil) }
    public func forgetAll() { UnlockSites.all.forEach { forget($0.id) } }

    /// Short phrase for the Sources sheet.
    public func label(_ id: String) -> String {
        if isUnlocked(id) { return "Unlocked" + ageText(id) }
        if needsUnlockAgain(id) { return "Unlock expired: unlock again" }
        return "Needs a one-time unlock"
    }
    private func ageText(_ id: String) -> String {
        let d = Int((now() - unlockedAt(id)) / 86_400_000)
        return d <= 0 ? " today" : d == 1 ? " 1 day ago" : " \(d) days ago"
    }
}
