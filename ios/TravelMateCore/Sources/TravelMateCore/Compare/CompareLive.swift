import Foundation

// Swift port of compare/Sources.kt, UnlockSources.kt, Politeness.kt, LiveSettings.kt and LiveState.kt: everything of the live price search that is not
// the web view itself (the web view and the search manager are in the app target).

public struct LiveSource: Equatable {
    public let id, name: String
    public let kind: CompareKind
    public let defaultOn: Bool
    public let linkName: String
    /// Rows needed before the page counts as "results are here".
    public let readyRows: Int
    public var scrolls = 0, scrollPx = 2500
    public var clicks: [String] = []
    public var timeoutMs: Int64 = 40_000, settleMs: Int64 = 1_200
    public var retryOnEmpty = false
    /// Measured download per search in MB (spike, one site at a time, images and fonts blocked).
    public let mb: Double
    /// One short line for the Sources sheet.
    public let about: String
    /// Heavy or best-effort page: runs after the light sites and may use the extra time of the search budget.
    public var late = false
}

/// Why a source was not run for this query.
public struct Skip: Equatable { public let reason: String }

public enum LiveSources {
    public static let GOOGLE = LiveSource(id: "gf", name: FlightParsers.GOOGLE, kind: .flights, defaultOn: true, linkName: "Google Flights", readyRows: 4, mb: 1.4, about: "Many airlines, fast")
    public static let SKIPLAGGED = LiveSource(id: "sk", name: FlightParsers.SKIPLAGGED, kind: .flights, defaultOn: true, linkName: "Skiplagged", readyRows: 3, scrolls: 3, mb: 1.2, about: "Cheap fares; tricky hidden-city tickets are left out")
    public static let BOOKING_FLIGHTS = LiveSource(id: "bkf", name: FlightParsers.BOOKING, kind: .flights, defaultOn: true, linkName: "Booking.com Flights", readyRows: 3, mb: 3.2, about: "Prices in rupees")
    public static let HAPPY = LiveSource(id: "hf", name: FlightParsers.HAPPY, kind: .flights, defaultOn: true, linkName: "HappyFares", readyRows: 3, mb: 3.0, about: "Domestic India flights only")
    public static let TRIP = LiveSource(id: "trip", name: FlightParsers.TRIP, kind: .flights, defaultOn: true, linkName: "Trip.com", readyRows: 3, mb: 6.9, about: "Heavier page, about 7 MB")
    public static let OYO = LiveSource(id: "oyo", name: HotelParsers.OYO, kind: .hotels, defaultOn: true, linkName: "OYO", readyRows: 3, scrolls: 2, scrollPx: 3000, mb: 1.4, about: "OYO hotels only, India only")
    public static let FAB = LiveSource(id: "fab", name: HotelParsers.FAB, kind: .hotels, defaultOn: true, linkName: "FabHotels", readyRows: 3, scrolls: 2, scrollPx: 3000, mb: 0.9, about: "FabHotels only, India only")
    public static let TREEBO = LiveSource(id: "treebo", name: HotelParsers.TREEBO, kind: .hotels, defaultOn: true, linkName: "Treebo", readyRows: 3, scrolls: 2, scrollPx: 3000, mb: 2.3, about: "Treebo hotels only, India only")
    public static let BOOKING = LiveSource(id: "bk", name: HotelParsers.BOOKING, kind: .hotels, defaultOn: true, linkName: "Booking.com", readyRows: 3, scrolls: 2, scrollPx: 3000, clicks: ["load more results"], retryOnEmpty: true, mb: 3.6, about: "Many hotels, most countries")
    public static let AIRBNB = LiveSource(id: "abb", name: HotelParsers.AIRBNB, kind: .hotels, defaultOn: false, linkName: "Airbnb", readyRows: 5, mb: 5.5, about: "Homes and apartments, not hotels; off unless you switch it on")
    public static let CLEARTRIP = LiveSource(id: "ct", name: FlightParsers.CLEARTRIP, kind: .flights, defaultOn: false, linkName: "Cleartrip", readyRows: 3, scrolls: 2, mb: 3.7, about: "Best effort, off unless you switch it on: often shows too few flights", late: true)
    public static let EDREAMS = LiveSource(id: "ed", name: FlightParsers.EDREAMS, kind: .flights, defaultOn: false, linkName: "eDreams", readyRows: 3, scrolls: 3, timeoutMs: 45_000, mb: 14.5, about: "Heavy: about 15 MB, read last; off unless you switch it on; prices often higher than other sites", late: true)
    public static let GOOGLE_HOTELS = LiveSource(id: "gh", name: HotelParsers.GOOGLE_HOTELS, kind: .hotels, defaultOn: false, linkName: "Google Hotels", readyRows: 3, scrolls: 1, mb: 6.9, about: "Best effort, off unless you switch it on: nightly price, rupees only, Google sometimes shows no results", late: true)
    public static let KAYAK = LiveSource(id: "kayak", name: UnlockParsers.KAYAK, kind: .flights, defaultOn: true, linkName: "Kayak", readyRows: 3, mb: 7.1, about: "Many airlines. Needs a one-time unlock when it shows a robot check")
    public static let MOMONDO = LiveSource(id: "momondo", name: UnlockParsers.MOMONDO, kind: .flights, defaultOn: false, linkName: "Momondo", readyRows: 3, mb: 6.7, about: "Same company as Kayak, so off unless you switch it on. Needs a one-time unlock when it shows a robot check")

    public static let all: [LiveSource] = [GOOGLE, SKIPLAGGED, BOOKING_FLIGHTS, HAPPY, TRIP, CLEARTRIP, EDREAMS, OYO, FAB, TREEBO, BOOKING, GOOGLE_HOTELS, AIRBNB, KAYAK, MOMONDO]
    public static func of(_ kind: CompareKind) -> [LiveSource] { all.filter { $0.kind == kind } }
    public static func byId(_ id: String) -> LiveSource? { all.first { $0.id == id } }
    public static func indexOf(_ id: String) -> Int { all.firstIndex { $0.id == id } ?? Int.max }

    /// Flights are always read for ONE adult, outbound leg only.
    public static func flightNote(_ q: CompareQuery) -> String {
        q.ret != nil ? "Prices are for the outbound flight only, one adult, one way. Add the return on the site." : "Prices are for one adult, one way."
    }

    private static let indiaWord = CRx(#"\bindia\b"#, ci: true)
    /// Is the destination in India (for the India-only chains)? nil = cannot tell (free text without a country).
    public static func hotelInIndia(_ q: CompareQuery) -> Bool? {
        let full = q.destinationFull.trimmed.isEmpty ? q.destination : q.destinationFull
        if indiaWord.has(full) { return true }
        return full.contains(",") ? false : nil
    }

    /// nil = the source can run for this query; otherwise the reason it is skipped.
    public static func skip(_ src: LiveSource, _ q: CompareQuery) -> Skip? {
        switch src.id {
        case "hf": return q.fromCc.caseInsensitiveCompare("IN") == .orderedSame && q.toCc.caseInsensitiveCompare("IN") == .orderedSame ? nil : Skip(reason: "domestic India flights only")
        case "oyo", "fab", "treebo":
            switch hotelInIndia(q) { case .some(true): return nil; case .some(false): return Skip(reason: "India only"); case .none: return Skip(reason: "India only: pick the city from the list") }
        default: return nil
        }
    }

    private static let formSafe = Set("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789.-*_".utf8)
    /// URLEncoder style with %20 for a space (the Android reader's `enc`).
    static func enc(_ s: String) -> String {
        var out = ""
        for b in s.utf8 { if formSafe.contains(b) { out.unicodeScalars.append(Unicode.Scalar(b)) } else { out += String(format: "%%%02X", b) } }
        return out
    }
    private static func dmy(_ d: Int64) -> String { let c = CDate.ymd(d); return String(format: "%02d/%02d/%04d", c.day, c.month, c.year) }
    private static func dmyDash(_ d: Int64) -> String { let c = CDate.ymd(d); return String(format: "%02d-%02d-%04d", c.day, c.month, c.year) }

    /// The address of the search page. Same templates as the spike and Android.
    public static func url(_ src: LiveSource, _ q: CompareQuery) -> String {
        let dep = q.depart.map { CDate.iso($0) } ?? "", inD = q.checkIn.map { CDate.iso($0) } ?? "", outD = q.checkOut.map { CDate.iso($0) } ?? ""
        let place = q.destinationFull.trimmed.isEmpty ? q.destination : q.destinationFull
        let domestic = q.fromCc.caseInsensitiveCompare("IN") == .orderedSame && q.toCc.caseInsensitiveCompare("IN") == .orderedSame
        switch src.id {
        case "gf": return "https://www.google.com/travel/flights?hl=en&curr=INR&q=" + enc("One way flights from \(q.from) to \(q.to) on \(dep)")
        case "sk": return "https://skiplagged.com/flights/\(q.from)/\(q.to)/\(dep)"
        case "bkf": return "https://flights.booking.com/flights/\(q.from).AIRPORT-\(q.to).AIRPORT/?type=ONEWAY&adults=1&cabinClass=ECONOMY&from=\(q.from).AIRPORT&to=\(q.to).AIRPORT&depart=\(dep)&currency=INR"
        case "hf": return "https://www.happyfares.in/flights/origin=\(q.from)&destination=\(q.to)&onward=\(q.depart.map { dmyDash($0) } ?? "")&return=&type=DOMESTIC&class=ECONOMY&adult=1&child=0&infant=0&direct=&discount=&nocache=&defence=&originName=&destinationName=&BType=&student=&senior=&doctor=&ccode=IN"
        case "ct": return "https://www.cleartrip.com/flights/results?adults=1&childs=0&infants=0&class=Economy&depart_date=\(q.depart.map { dmy($0) } ?? "")&from=\(q.from)&to=\(q.to)&intl=\(domestic ? "n" : "y")"
        case "ed": return "https://www.edreams.in/travel/#results/type=O;dep=\(dep);from=\(q.from);to=\(q.to);internal=false;adults=1;children=0;infants=0;cabin=ECONOMY"
        case "gh": return "https://www.google.com/travel/search?hl=en&curr=INR&q=" + enc("hotels in \(place) from \(q.checkIn.map { CompareLinks.longDate($0) } ?? "") to \(q.checkOut.map { CompareLinks.longDate($0) } ?? "") for \(q.adults) adults")
        case "trip": return "https://in.trip.com/flights/showfarefirst?dcity=\(q.from.lowercased())&acity=\(q.to.lowercased())&ddate=\(dep)&triptype=ow&class=y&quantity=1"
        case "oyo": return "https://www.oyorooms.com/hotels-in-\(CompareLinks.slug(q.destination))/?checkin=\(q.checkIn.map { dmy($0) } ?? "")&checkout=\(q.checkOut.map { dmy($0) } ?? "")&guests=\(q.adults)&roomConfig[]=\(q.adults)"
        case "fab": return "https://www.fabhotels.com/hotels-in-\(CompareLinks.slug(q.destination))?checkIn=\(inD)&checkOut=\(outD)&adults=\(q.adults)"
        case "treebo": return "https://www.treebo.com/hotels-in-\(CompareLinks.slug(q.destination))/?checkin=\(inD)&checkout=\(outD)&roomconfig=\(q.adults)-0"
        case "bk": return "https://www.booking.com/searchresults.html?ss=\(enc(place))&checkin=\(inD)&checkout=\(outD)&group_adults=\(q.adults)&no_rooms=1&selected_currency=INR&order=price"
        case "abb": return "https://www.airbnb.co.in/s/\(enc(place))/homes?checkin=\(inD)&checkout=\(outD)&adults=\(q.adults)"
        case "kayak": return "https://www.kayak.co.in/flights/\(q.from)-\(q.to)/\(dep)?sort=price_a"
        case "momondo": return "https://www.momondo.in/flight-search/\(q.from)-\(q.to)/\(dep)/1adults?sort=price_a"
        default: return ""
        }
    }

    /// What the visible unlock browser opens: the reader's address, else the page's own link for the site, else the site's home page.
    public static func unlockUrl(_ site: UnlockSite, _ q: CompareQuery, links: [CompareLink]) -> String {
        if let src = byId(site.id), src.kind == q.kind, !url(src, q).isEmpty { return url(src, q) }
        let names = q.kind == .hotels ? ["\(site.name) Hotels", site.name] : [site.name]
        for n in names { if let l = links.first(where: { $0.name == n }) { return l.url } }
        return site.home
    }

    /// Parses ONE page text (lines) into rows for `src` without guards: used while polling to see whether results are there yet.
    public static func parseFlights(_ src: LiveSource, _ lines: [String]) -> [FlightRow] {
        switch src.id {
        case "gf": return FlightParsers.googleFlights(lines)
        case "sk": return FlightParsers.skiplagged(lines)
        case "bkf": return FlightParsers.bookingFlights(lines)
        case "hf": return FlightParsers.happyFares(lines)
        case "trip": return FlightParsers.tripCom(lines)
        case "kayak", "momondo": return UnlockParsers.flights(src.id, lines)
        case "ct": return FlightParsers.cleartrip(lines)
        case "ed": return FlightParsers.eDreams(lines)
        default: return []
        }
    }

    public static func parseHotels(_ src: LiveSource, _ lines: [String], nights: Int) -> [HotelRow] {
        switch src.id {
        case "oyo": return HotelParsers.oyo(lines)
        case "fab": return HotelParsers.fabHotels(lines)
        case "treebo": return HotelParsers.treebo(lines)
        case "bk": return HotelParsers.bookingHotels(lines)
        case "gh": return HotelParsers.googleHotels(lines)
        case "abb": return HotelParsers.airbnb(lines, nights: nights)
        default: return []
        }
    }

    /// Number of rows a snapshot of the page has right now (any kind).
    public static func rowCount(_ src: LiveSource, text: String, nights: Int) -> Int {
        let l = CTxt.lines(text)
        return src.kind == .flights ? parseFlights(src, l).count : parseHotels(src, l, nights: nights).count
    }

    private static func longest(_ texts: [String]) -> String {
        var best = ""; for t in texts where t.utf16.count > best.utf16.count { best = t }; return best
    }

    /// All snapshots of a page (after each scroll) -> one checked list: rows of every snapshot are united (virtualised lists lose cards when scrolled past).
    public static func readFlights(_ src: LiveSource, _ texts: [String], fromTerms: [String], toTerms: [String]) -> Guards.Checked<FlightRow> {
        let rows = CTxt.uniqueBy(texts.flatMap { parseFlights(src, CTxt.lines($0)) }) { "\($0.airline)|\($0.depart)|\($0.arrive)|\($0.priceNum)" }
        return Guards.checkFlights(longest(texts), rows, from: fromTerms, to: toTerms)
    }

    public static func readHotels(_ src: LiveSource, _ texts: [String], destTerms: [String], nights: Int) -> Guards.Checked<HotelRow> {
        let rows = CTxt.uniqueBy(texts.flatMap { parseHotels(src, CTxt.lines($0), nights: nights) }) { "\($0.name)|\($0.priceNum)" }
        return Guards.checkHotels(longest(texts), rows, destinationTerms: destTerms)
    }

    /// Cache key of a search: the query and the sources that will run. Same key within 30 minutes = same results.
    public static func cacheKey(_ q: CompareQuery, _ sourceIds: [String]) -> String {
        var n = q
        if q.kind == .flights { n.adults = 1 } else { n.ret = nil }
        let d = (try? JSONSerialization.data(withJSONObject: n.toJson(), options: [.sortedKeys])) ?? Data()
        return String(decoding: d, as: UTF8.self) + "|" + sourceIds.sorted().joined(separator: ",")
    }

    public static func nights(_ q: CompareQuery) -> Int { q.kind == .hotels ? CompareLinks.nights(q) : 0 }

    /// Words that must appear on a flight page for a place: its airport code and city names.
    public static func terms(_ code: String, data: CompareData?) -> [String] {
        [code] + (data?.airport(code).map { [$0.city.substringBefore("(").trimmed, $0.city.substringBefore(",").trimmed] } ?? [])
    }
}

/// The politeness rules of the live comparison, remembered across app restarts (no evasion, ever): at most 3 requests per site per hour, a site that
/// showed a robot or block page is left alone for 30 minutes and is never retried, at least 1.5 s between the start of two sites.
public final class Politeness {
    public static let maxPerHour = 3
    public static let hourMs: Int64 = 3_600_000, blockPauseMs: Int64 = 30 * 60_000, minGapMs: Int64 = 1_500

    public enum Gate: Equatable { case open, rateLimited(retryAtMs: Int64), blocked(untilMs: Int64) }

    private let kv: KeyValue
    private let now: () -> Int64
    private let lock = NSLock()
    public init(_ kv: KeyValue, now: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) }) { self.kv = kv; self.now = now }
    private func reqKey(_ s: String) -> String { "req_" + s }
    private func blockKey(_ s: String) -> String { "block_" + s }

    private func recent(_ site: String, _ t: Int64) -> [Int64] {
        (kv.get(reqKey(site)) ?? "").split(separator: ",").compactMap { Int64($0) }.filter { t - $0 >= 0 && t - $0 < Self.hourMs }
    }

    private func gateLocked(_ site: String) -> Gate {
        let t = now()
        let until = kv.get(blockKey(site)).flatMap { Int64($0) } ?? 0
        if until > t { return .blocked(untilMs: until) }
        let r = recent(site, t)
        if r.count >= Self.maxPerHour { return .rateLimited(retryAtMs: r.min()! + Self.hourMs) }
        return .open
    }
    public func gate(_ site: String) -> Gate { lock.lock(); defer { lock.unlock() }; return gateLocked(site) }

    /// Records one request to `site` (call right before the page is opened).
    public func noteRequest(_ site: String) {
        lock.lock(); defer { lock.unlock() }
        let t = now()
        kv.put(reqKey(site), (recent(site, t) + [t]).map { String($0) }.joined(separator: ","))
    }
    /// The site showed a block page: leave it alone for 30 minutes. Remembered after a restart.
    public func noteBlocked(_ site: String) { lock.lock(); defer { lock.unlock() }; kv.put(blockKey(site), String(now() + Self.blockPauseMs)) }
    /// A person just passed the site's check in the visible browser: the pause of the block before is lifted. The 3 per hour limit is NOT touched.
    public func liftBlock(_ site: String) { lock.lock(); defer { lock.unlock() }; kv.put(blockKey(site), nil) }
    public func requestsInLastHour(_ site: String) -> Int { lock.lock(); defer { lock.unlock() }; return recent(site, now()).count }

    /// Minutes (rounded up) until the site may be requested again, 0 when it may be now.
    public func minutesUntilOpen(_ site: String) -> Int {
        lock.lock(); defer { lock.unlock() }
        switch gateLocked(site) {
        case .open: return 0
        case .rateLimited(let at): return max(Int((at - now() + 59_999) / 60_000), 1)
        case .blocked(let until): return max(Int((until - now() + 59_999) / 60_000), 1)
        }
    }
    public func clear(_ sites: [String]) { lock.lock(); defer { lock.unlock() }; for s in sites { kv.put(reqKey(s), nil); kv.put(blockKey(s), nil) } }
}

/// Spaces the start of two sites by at least `Politeness.minGapMs`. Pure: the caller does the waiting.
public final class StartGate {
    private var last = Int64.min / 2
    private let gap: Int64
    private let lock = NSLock()
    public init(gapMs: Int64 = Politeness.minGapMs) { gap = gapMs }
    /// Milliseconds to wait before a site may start at time `t`; the start is recorded as happening after that wait.
    public func reserve(_ t: Int64) -> Int64 { lock.lock(); defer { lock.unlock() }; let start = max(t, last + gap); last = start; return start - t }
}

/// The choices of the live comparison: consent (never in a backup), mobile data (default off = Wi-Fi only), which sources are switched on or off when
/// different from their default, and the "tell me when done" note.
public final class LiveSettings {
    private let kv: KeyValue
    public init(_ kv: KeyValue) { self.kv = kv }
    public func consented() -> Bool { kv.get("consent") == "1" }
    public func setConsented(_ on: Bool) { kv.put("consent", on ? "1" : nil) }
    public func mobileDataAllowed() -> Bool { kv.get("mobile") == "1" }
    public func setMobileDataAllowed(_ on: Bool) { kv.put("mobile", on ? "1" : "0") }
    public func notifyWhenDone() -> Bool { kv.get("notify") == "1" }
    public func setNotifyWhenDone(_ on: Bool) { kv.put("notify", on ? "1" : "0") }
    private func overrides() -> [String: Bool] { ((kv.get("srcs")).flatMap { try? JSONSerialization.jsonObject(with: Data($0.utf8)) } as? [String: Bool]) ?? [:] }
    public func enabled(_ src: LiveSource) -> Bool { overrides()[src.id] ?? src.defaultOn }
    public func setEnabled(_ src: LiveSource, _ on: Bool) {
        var o = overrides()
        if on == src.defaultOn { o.removeValue(forKey: src.id) } else { o[src.id] = on }
        kv.put("srcs", o.isEmpty ? nil : (try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys])).map { String(decoding: $0, as: UTF8.self) })
    }
}

// ---- state of a search ----

public enum SiteStatus: String {
    case queued = "QUEUED", running = "RUNNING", ok = "OK", empty = "EMPTY", blocked = "BLOCKED", skipped = "SKIPPED", paused = "PAUSED", failed = "FAILED", stopped = "STOPPED"
    public var label: String {
        switch self {
        case .queued: return "waiting"; case .running: return "reading"; case .ok: return "ok"; case .empty: return "no prices"; case .blocked: return "blocked"
        case .skipped: return "skipped"; case .paused: return "paused"; case .failed: return "failed"; case .stopped: return "stopped"
        }
    }
    public var finished: Bool { self != .queued && self != .running }
}

public struct SiteState: Equatable {
    public let id, name, linkName: String
    public var status: SiteStatus
    public var rows = 0
    public var note = ""
    public var seconds = 0.0
    public init(id: String, name: String, linkName: String, status: SiteStatus, rows: Int = 0, note: String = "", seconds: Double = 0) {
        self.id = id; self.name = name; self.linkName = linkName; self.status = status; self.rows = rows; self.note = note; self.seconds = seconds
    }
}

public enum Phase: String { case idle, running, done }

/// Everything the screens show about the search. A new one is published after every change.
public struct LiveState {
    public var phase = Phase.idle
    public var query: CompareQuery? = nil
    public var key = ""
    public var sites: [SiteState] = []
    public var flights: [FlightMerged] = []
    public var hotels: [HotelMerged] = []
    public var message = ""
    public var startedAtMs: Int64 = 0
    /// When the newest prices were read from the websites.
    public var readAtMs: Int64 = 0
    public var finishedAtMs: Int64 = 0
    /// True when these results come from the 30 minute memory or the saved file, not from a search that just ran.
    public var fromCache = false
    public var cancelled = false
    public var megabytes = 0.0
    public var rawFlights: [String: [FlightRow]] = [:]
    public var rawHotels: [String: [HotelRow]] = [:]
    public init() {}

    public var running: Bool { phase == .running }
    public var total: Int { sites.filter { $0.status != .skipped }.count }
    public var finishedCount: Int { sites.filter { $0.status != .skipped && $0.status.finished }.count }
    public var answered: Int { sites.filter { $0.status == .ok }.count }
    public var hasResults: Bool { !flights.isEmpty || !hotels.isEmpty }
    /// Fewer than 4 flight or 2 hotel sources answered: say that the list may be incomplete.
    public var incomplete: Bool { phase != .running && query != nil && answered < (query!.kind == .flights ? Self.incompleteFlights : Self.incompleteHotels) }
    /// 0..100, capped at 97 until every site has finished.
    public var percent: Int { sites.isEmpty ? 0 : phase != .running ? 100 : min(97, 100 * finishedCount / max(1, total)) }

    public static let incompleteFlights = 4, incompleteHotels = 2
    public static let flightOrder = [FlightParsers.GOOGLE, FlightParsers.SKIPLAGGED, FlightParsers.BOOKING, FlightParsers.HAPPY, FlightParsers.TRIP, UnlockParsers.KAYAK, UnlockParsers.MOMONDO]
    public static let hotelOrder = ["Booking.com", "OYO", "FabHotels", "Treebo", "Airbnb"]

    /// The merged lists for the raw rows (flights: the base source is reduced to its cheapest flight per airline first).
    public func remerged() -> LiveState {
        var s = self
        var m: [String: [FlightRow]] = [:]
        for (k, v) in rawFlights { m[k] = k == Self.flightOrder[0] ? Merge.cheapestPerAirline(v) : v }
        s.flights = Merge.mergeFlights(m, order: Self.flightOrder)
        s.hotels = Merge.mergeHotels(rawHotels, order: Self.hotelOrder)
        return s
    }
}

/// The saved form of a search (autosaved after every finished site, so a killed process can still show what it had).
public enum LiveCache {
    public static let maxAgeMs: Int64 = 30 * 60_000

    public static func toJson(_ s: LiveState) -> String {
        var o: [String: Any] = ["v": 1, "key": s.key, "start": s.startedAtMs, "read": s.readAtMs, "end": s.finishedAtMs, "cancelled": s.cancelled, "mb": s.megabytes, "message": s.message]
        if let q = s.query { o["q"] = q.toJson() }
        o["sites"] = s.sites.map { ["id": $0.id, "st": $0.status.rawValue, "rows": $0.rows, "note": $0.note, "sec": $0.seconds] as [String: Any] }
        var fl: [String: Any] = [:]
        for (k, v) in s.rawFlights { fl[k] = v.map { ["s": $0.site, "a": $0.airline, "d": $0.depart, "r": $0.arrive, "u": $0.duration, "t": $0.stops, "p": $0.price, "n": $0.priceNum] as [String: Any] } }
        var ho: [String: Any] = [:]
        for (k, v) in s.rawHotels { ho[k] = v.map { ["s": $0.site, "n": $0.name, "r": $0.rating, "c": $0.ratingScale, "p": $0.price, "v": $0.priceNum, "t": $0.total, "g": $0.nights, "y": $0.type, "a": $0.area, "k": $0.stars] as [String: Any] } }
        o["flights"] = fl; o["hotels"] = ho
        return String(decoding: (try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys])) ?? Data(), as: UTF8.self)
    }

    /// The state saved by `toJson`, or nil when the text is not one. A site that was still reading when the app stopped becomes "stopped".
    public static func fromJson(_ text: String?) -> LiveState? {
        guard let text, !text.trimmed.isEmpty, let o = (try? JSONSerialization.jsonObject(with: Data(text.utf8))) as? [String: Any],
              let q = (o["q"] as? [String: Any]).flatMap({ CompareQuery.fromJson($0) }), let key = o["key"] as? String, let sj = o["sites"] as? [[String: Any]] else { return nil }
        func i(_ d: [String: Any], _ k: String) -> Int { (d[k] as? NSNumber)?.intValue ?? 0 }
        func s(_ d: [String: Any], _ k: String) -> String { (d[k] as? String) ?? "" }
        var st = LiveState()
        st.phase = .done; st.query = q; st.key = key; st.fromCache = true
        st.sites = sj.compactMap { j in
            guard let src = LiveSources.byId(s(j, "id")) else { return nil }
            var status = SiteStatus(rawValue: s(j, "st")) ?? .failed
            var note = s(j, "note")
            if !status.finished { status = .stopped; note = "the app was closed before this site finished" }
            return SiteState(id: src.id, name: src.name, linkName: src.linkName, status: status, rows: i(j, "rows"), note: note, seconds: (j["sec"] as? NSNumber)?.doubleValue ?? 0)
        }
        st.message = s(o, "message"); st.startedAtMs = (o["start"] as? NSNumber)?.int64Value ?? 0; st.readAtMs = (o["read"] as? NSNumber)?.int64Value ?? 0
        st.finishedAtMs = (o["end"] as? NSNumber)?.int64Value ?? 0; st.cancelled = (o["cancelled"] as? Bool) ?? false; st.megabytes = (o["mb"] as? NSNumber)?.doubleValue ?? 0
        for (k, v) in (o["flights"] as? [String: [[String: Any]]]) ?? [:] {
            st.rawFlights[k] = v.map { FlightRow(site: s($0, "s"), airline: s($0, "a"), depart: s($0, "d"), arrive: s($0, "r"), duration: s($0, "u"), stops: s($0, "t"), price: s($0, "p"), priceNum: i($0, "n")) }
        }
        for (k, v) in (o["hotels"] as? [String: [[String: Any]]]) ?? [:] {
            st.rawHotels[k] = v.map { HotelRow(site: s($0, "s"), name: s($0, "n"), rating: s($0, "r"), ratingScale: i($0, "c"), price: s($0, "p"), priceNum: i($0, "v"), total: i($0, "t"), nights: i($0, "g"), type: s($0, "y").isEmpty ? "hotel" : s($0, "y"), area: s($0, "a"), stars: i($0, "k")) }
        }
        return st.remerged()
    }

    /// May a saved search stand in for a new search with `key` at `now`? Same key and read less than 30 minutes ago.
    public static func fresh(_ saved: LiveState?, key: String, now: Int64) -> Bool {
        guard let s = saved else { return false }
        return s.key == key && s.readAtMs > 0 && now - s.readAtMs >= 0 && now - s.readAtMs < maxAgeMs && s.hasResults
    }
}
