import Foundation
import Observation
import Network
import WebKit
import TravelMateCore

/// The form of the Flights and hotels page, kept for the whole time the app is open: it survives switching tabs. Real and decoy have their own.
@Observable
final class CompareForm {
    var kind: CompareKind = .flights
    var flights = CompareQuery(.flights)
    var hotels = CompareQuery(.hotels, adults: 2)
    /// Names of the sites already opened for the current search (reset whenever the search changes).
    var opened: Set<String> = []
    var initialised = false
    var query: CompareQuery { kind == .flights ? flights : hotels }
    func set(_ q: CompareQuery) { if q.kind == .flights { flights = q } else { hotels = q }; kind = q.kind; opened = [] }
}

/// A request to open the Flights and hotels page with a search filled in (from a Place or the Trip planner), like Android's CompareBus.
enum CompareRequest {
    case hotelsInPlace(id: String, name: String)
    case flightsToPlace(id: String, name: String)
    /// From a Trip planner result: the country (ISO code), its cities, the dates and the number of adults the planner used.
    case fromPlanner(kind: CompareKind, cc: String, cities: [String], start: Int64?, end: Int64?, adults: Int)
}

/// Everything the Flights and hotels page keeps for one side of the app. Real: files in the private folder (erased with "Erase all data", except the
/// politeness memory, which stays on purpose like on Android). Decoy: memory only, so the decoy never shows or writes a real search.
@Observable
final class CompareStores {
    let decoy: Bool
    let history: CompareHistory
    let settings: LiveSettings
    let unlock: UnlockStore
    let polite: Politeness
    let form = CompareForm()
    /// The last live results (inside the private folder), nil in the decoy.
    let resultsFile: URL?

    init(root: URL, decoy: Bool) {
        self.decoy = decoy
        if decoy {
            history = CompareHistory(MemoryKeyValue()); settings = LiveSettings(MemoryKeyValue()); unlock = UnlockStore(MemoryKeyValue()); polite = Politeness(MemoryKeyValue()); resultsFile = nil
        } else {
            history = CompareHistory(FileKeyValue(url: root.appendingPathComponent("tm_compare.json")))
            settings = LiveSettings(FileKeyValue(url: root.appendingPathComponent("tm_compare_live.json")))
            unlock = UnlockStore(FileKeyValue(url: root.appendingPathComponent("tm_compare_unlock.json")))
            polite = Politeness(FileKeyValue(url: root.deletingLastPathComponent().appendingPathComponent("compare_polite.json")))
            resultsFile = root.appendingPathComponent("compare_live").appendingPathComponent("last.json")
        }
    }

    private static var cachedData: CompareData?
    private static var cachedSites: [CompareKind: [CompareSite]]?
    private static func text(_ name: String) -> String? {
        guard let dir = Bundle.main.resourceURL?.appendingPathComponent("compare") else { return nil }
        return try? String(contentsOf: dir.appendingPathComponent(name), encoding: .utf8)
    }
    /// The airport, city and place lists from the shared assets/compare folder (read once, about 100 KB).
    static func data() -> CompareData? {
        if let d = cachedData { return d }
        guard let a = text("airports.json"), let c = text("cities.json"), let p = text("places.json"), let d = CompareData.fromJson(airports: a, cities: c, places: p) else { return nil }
        cachedData = d; return d
    }
    static func sites() -> [CompareKind: [CompareSite]] {
        if let s = cachedSites { return s }
        guard let t = text("sites.json") else { return [:] }
        let s = CompareLinks.parseSites(t); cachedSites = s; return s
    }
}

/// Is the phone online, and on a connection that is not metered (Wi-Fi)? Watched for the whole run of the app.
final class Net {
    static let shared = Net()
    private let monitor = NWPathMonitor()
    private(set) var online = true
    private(set) var unmetered = true
    private init() {
        monitor.pathUpdateHandler = { [weak self] p in self?.online = p.status == .satisfied; self?.unmetered = !p.isExpensive && !p.isConstrained }
        monitor.start(queue: DispatchQueue(label: "compare.net"))
    }
}

extension StoredCookie {
    init(_ c: HTTPCookie) { self.init(name: c.name, value: c.value, domain: c.domain, path: c.path, secure: c.isSecure, expires: c.expiresDate?.timeIntervalSince1970) }
    var http: HTTPCookie? {
        var p: [HTTPCookiePropertyKey: Any] = [.name: name, .value: value, .domain: domain, .path: path]
        if secure { p[.secure] = "TRUE" }
        if let e = expires { p[.expires] = Date(timeIntervalSince1970: e) }
        return HTTPCookie(properties: p)
    }
}

/// The user agent of the reader and of the visible unlock browser (a pass belongs to the browser that earned it): Safari on a Mac, which is what the
/// iPhone's own WebKit engine really is. Nothing is spoofed beyond asking sites for their desktop page.
let compareDesktopUserAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15"

/// Milliseconds since 1970.
func nowMs() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
