import Foundation

// A trip sent by a travel agent, friend or family member. Same rules as Android's TripFile.kt.
// Calendar days are "epoch days" (days since 1970-01-01, see ExpiryLogic); times of day are seconds after midnight.

public enum SharedKind: String, CaseIterable {
    case flight = "FLIGHT", stay = "STAY", transfer = "TRANSFER", dining = "DINING", activity = "ACTIVITY", note = "NOTE"
    public var label: String {
        switch self { case .flight: return "Flight"; case .stay: return "Stay"; case .transfer: return "Transfer"; case .dining: return "Dining"; case .activity: return "Activity"; case .note: return "Note" }
    }
    public static func of(_ s: String) -> SharedKind { allCases.first { $0.rawValue.lowercased() == s.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() } ?? .note }
}

public struct SharedHotel: Equatable { public var name, address, phone: String; public var lat, lon: Double?; public var notes: String }
public struct SharedContact: Equatable { public var role, name, phone: String
    public init(role: String, name: String, phone: String) { self.role = role; self.name = name; self.phone = phone } }
public struct SharedItem: Equatable {
    /// nil = no set time (shown first; the Plan gets it at 09:00). Seconds after midnight.
    public var time: Int?
    public var kind: SharedKind
    public var title, place: String
    public var lat, lon: Double?
    public var notes, confirmation: String
    public var contactIndex: Int?
    /// "14:30" (or "14:30:15" when there are seconds), or nil.
    public var timeText: String? { time.map { String(format: "%02d:%02d", $0 / 3600, ($0 / 60) % 60) + ($0 % 60 == 0 ? "" : String(format: ":%02d", $0 % 60)) } }
}
public struct SharedDay: Equatable { public var date: Int64; public var title: String; public var items: [SharedItem] }

/// One trip. `packageText` is the trip file text it was read from (kept so it can be read again).
public struct SharedTrip: Equatable {
    public var id, title, client: String
    public var startDay, endDay: Int64
    public var tz: String
    public var travellers: [String]
    public var hotel: SharedHotel?
    public var contacts: [SharedContact]
    public var days: [SharedDay]
    public var notes: String
    public var packageText: String = ""

    public var zone: TimeZone { TripFile.zone(tz) ?? TimeZone(identifier: "Asia/Kolkata")! }
    public func contactFor(_ item: SharedItem) -> SharedContact? { item.contactIndex.flatMap { contacts.indices.contains($0) ? contacts[$0] : nil } }
    public func driver() -> SharedContact? { contacts.first { $0.role.range(of: "driver", options: .caseInsensitive) != nil } }
}

/// What happened when a trip file was read. The plain-English `message` is safe to show.
public enum TripCheck: Equatable {
    case valid(SharedTrip)
    case malformed(String)
    case tooOld

    public var message: String {
        switch self {
        case .valid: return "Trip file read."
        case .malformed(let why): return "That does not look like a trip file. Please paste the whole text or choose the trip file." + (why.isEmpty ? "" : " (\(why))")
        case .tooOld: return "This trip finished a while ago, so it was not added."
        }
    }
    /// The same name Android's test vectors use.
    public var kind: String { switch self { case .valid: return "Valid"; case .malformed: return "Malformed"; case .tooOld: return "TooOld" } }
}

/// Day-count words shown on the trip screen.
public enum TripStatus: Equatable {
    case upcoming(days: Int64), running(day: Int, of: Int), done
    public var text: String {
        switch self {
        case .upcoming(let d): return d == 1 ? "Starts tomorrow" : "\(d) days to go"
        case .running(let day, let of): return "Day \(day) of \(of)"
        case .done: return "Trip completed"
        }
    }
}

public struct TripPlanEvent: Equatable { public var title: String; public var timeMillis: Int64; public var notes: String; public var placeName: String?; public var lat, lon: Double? }

public enum TripFile {
    /// Old packaged files start with this. The text after it is the trip, encoded; any trailing signature part is ignored.
    public static let prefix = "XPT1-"
    public static let maxPayloadBytes = 200 * 1024
    public static let maxPackageChars = 300 * 1024
    public static let maxDays = 60, maxItemsPerDay = 60, maxContacts = 20
    /// A trip that ended more than this many days ago is refused.
    public static let oldAfterDays: Int64 = 30
    private static let maxText = 4000

    // MARK: reading

    /// Reads a trip from plain trip-file JSON, or from an old "XPT1-..." package. Never throws.
    public static func read(_ text: String, today: Int64) -> TripCheck { check(text, today) }

    private static func check(_ raw: String, _ today: Int64) -> TripCheck {
        if raw.utf16.count > maxPackageChars * 2 { return .malformed("too big") }
        var trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.hasPrefix("\u{FEFF}") { trimmed.removeFirst(); trimmed = trimmed.trimmingCharacters(in: .whitespacesAndNewlines) }
        let json: String, code: String
        if trimmed.hasPrefix("{") {
            if trimmed.utf8.count > maxPayloadBytes { return .malformed("too big") }
            json = trimmed; code = trimmed
        } else {
            code = String(String.UnicodeScalarView(trimmed.unicodeScalars.filter { !$0.properties.isWhitespace }))
            if code.utf16.count > maxPackageChars { return .malformed("too big") }
            if !code.hasPrefix(prefix) { return .malformed("") }
            let parts = String(code.dropFirst(prefix.count)).components(separatedBy: ".")
            if parts.isEmpty || parts.count > 2 || parts[0].isEmpty { return .malformed("") }
            guard let payload = decodeBase64Url(parts[0]) else { return .malformed("") }
            if payload.count > maxPayloadBytes { return .malformed("too big") }
            json = String(decoding: payload, as: UTF8.self)
        }
        switch parse(json) {
        case .failure(let e): return .malformed(e.why)
        case .success(var trip):
            trip.packageText = code
            if today - trip.endDay > oldAfterDays { return .tooOld }
            return .valid(trip)
        }
    }

    /// Java's URL-safe Base64 decoder (padding optional, no other characters allowed).
    static func decodeBase64Url(_ s: String) -> Data? {
        let allowed = CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_")
        guard s.unicodeScalars.allSatisfy({ allowed.contains($0) }), s.count % 4 != 1 else { return nil }
        var b = s.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        while b.count % 4 != 0 { b += "=" }
        return Data(base64Encoded: b)
    }

    /// Finds a trip inside a longer text (a message around a code, or a pasted file) and reads it. Never throws.
    public static func readFromText(_ text: String, today: Int64) -> TripCheck {
        var first: TripCheck?
        let u = Array(text.utf16)
        func slice(_ a: Int, _ b: Int) -> String { String(decoding: u[a..<b], as: UTF16.self) }
        // 1) plain JSON: the first balanced { ... } block that reads as a trip
        var from = u.firstIndex(of: 0x7B) ?? -1
        var tries = 0
        while from >= 0 && tries < 5 {
            let end = balancedEnd(u, from)
            if end > from {
                let r = read(slice(from, end + 1), today: today)
                switch r { case .valid, .tooOld: return r; default: break }
                if first == nil { first = r }
            }
            from = (from + 1 < u.count ? u[(from + 1)...].firstIndex(of: 0x7B) : nil) ?? -1
            tries += 1
        }
        // 2) an old XPT1- package, possibly with words around it
        let pre = Array(prefix.utf16)
        var at = -1
        if u.count >= pre.count { for i in 0...(u.count - pre.count) where Array(u[i..<(i + pre.count)]) == pre { at = i; break } }
        if at >= 0 {
            let tokens = slice(at, u.count).components(separatedBy: .whitespacesAndNewlines).filter { !$0.isEmpty }
            let ok = CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-.")
            var run: [String] = []
            for t in tokens { if t.unicodeScalars.allSatisfy({ ok.contains($0) }) { run.append(t) } else { break } }
            // Trailing words of the message can look like code, so drop them one by one until it reads.
            var n = run.count, k = 0
            while n >= 1 && k < 12 {
                let r = read(run.prefix(n).joined(), today: today)
                switch r { case .valid, .tooOld: return r; default: break }
                if first == nil { first = r }
                n -= 1; k += 1
            }
        }
        return first ?? .malformed("")
    }

    /// Index of the } that closes the { at `start`, or -1. Quotes and escapes are respected.
    private static func balancedEnd(_ s: [UInt16], _ start: Int) -> Int {
        var depth = 0, inStr = false, esc = false
        for i in start..<s.count {
            let c = s[i]
            if inStr { if esc { esc = false } else if c == 0x5C { esc = true } else if c == 0x22 { inStr = false }; continue }
            switch c { case 0x22: inStr = true; case 0x7B: depth += 1; case 0x7D: depth -= 1; if depth == 0 { return i }; default: break }
        }
        return -1
    }

    // MARK: reading the JSON

    struct Bad: Error { let why: String }

    private static func take(_ s: String, _ n: Int) -> String {
        if s.utf16.count <= n { return s }
        var t = s; while t.utf16.count > n { t.unicodeScalars.removeLast() }
        return t
    }
    private static func isBool(_ n: NSNumber) -> Bool { CFGetTypeID(n) == CFBooleanGetTypeID() }
    private static func trim(_ s: String) -> String { s.trimmingCharacters(in: .whitespacesAndNewlines) }

    private static func str(_ o: [String: Any], _ k: String) -> String {
        switch o[k] {
        case let v as String: return take(trim(v), maxText)
        case let v as NSNumber:
            if isBool(v) { return v.boolValue ? "true" : "false" }
            let t = String(cString: v.objCType)
            return t == "d" || t == "f" ? JavaNumber.string(v.doubleValue) : v.stringValue
        default: return ""
        }
    }

    private static func num(_ o: [String: Any], _ k: String, _ lo: Double, _ hi: Double) -> Double? {
        var d: Double?
        switch o[k] {
        case let v as NSNumber: d = isBool(v) ? nil : v.doubleValue
        case let v as String: d = Double(trim(v))
        default: d = nil
        }
        guard let x = d, !x.isNaN, x >= lo, x <= hi else { return nil }
        return x
    }
    private static func lat(_ o: [String: Any]) -> Double? { num(o, "lat", -90, 90) }
    private static func lon(_ o: [String: Any]) -> Double? { num(o, "lon", -180, 180) }

    private static func matches(_ s: String, _ pattern: String) -> [String]? {
        guard let re = try? NSRegularExpression(pattern: pattern), let m = re.firstMatch(in: s, range: NSRange(s.startIndex..., in: s)) else { return nil }
        return (1..<m.numberOfRanges).map { Range(m.range(at: $0), in: s).map { String(s[$0]) } ?? "" }
    }

    /// ISO date "2027-02-12" as an epoch day. A day that does not exist gives nil.
    static func date(_ s: String) -> Int64? {
        guard let g = matches(trim(s), "^([0-9]{4})-([0-9]{2})-([0-9]{2})$") else { return nil }
        return ExpiryLogic.epochDay(year: Int(g[0])!, month: Int(g[1])!, day: Int(g[2])!)
    }
    /// "09:30" or "09:30:15" as seconds after midnight.
    static func time(_ s: String) -> Int? {
        guard let g = matches(trim(s), "^([0-9]{2}):([0-9]{2})(?::([0-9]{2})(?:\\.[0-9]{1,9})?)?$") else { return nil }
        let h = Int(g[0])!, m = Int(g[1])!, sec = g[2].isEmpty ? 0 : Int(g[2])!
        return h < 24 && m < 60 && sec < 60 ? h * 3600 + m * 60 + sec : nil
    }

    /// A time zone from a name such as "Europe/Zurich", "UTC" or "+05:30". nil when unknown.
    static func zone(_ name: String) -> TimeZone? {
        if name == "Z" { return TimeZone(secondsFromGMT: 0) }
        if let g = matches(name, "^([+-])([0-9]{1,2})(?::?([0-9]{2}))?$") {
            let h = Int(g[1])!, m = g[2].isEmpty ? 0 : Int(g[2])!
            if h > 18 || m > 59 { return nil }
            return TimeZone(secondsFromGMT: (g[0] == "-" ? -1 : 1) * (h * 3600 + m * 60))
        }
        if name.isEmpty || name.contains(" ") { return nil }
        return TimeZone(identifier: name)
    }

    private static func intValue(_ v: Any?) -> Int? {
        guard let n = v as? NSNumber, !isBool(n) else { return nil }
        let d = n.doubleValue
        return d.isNaN || d.isInfinite ? nil : Int(clamping: Int64(max(min(d, 9e18), -9e18)))
    }

    static func parse(_ json: String) -> Result<SharedTrip, Bad> {
        guard let o = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any] else { return .failure(Bad(why: "not readable")) }
        let version: Int = { if let n = o["v"] as? NSNumber, !isBool(n) { return intValue(n) ?? -1 }; if let s = o["v"] as? String, let i = Int(trim(s)) { return i }; return -1 }()
        if version != 1 { return .failure(Bad(why: "unknown version")) }
        let id = take(str(o, "id"), 64)
        if id.isEmpty { return .failure(Bad(why: "no trip id")) }
        let title = str(o, "title")
        if title.isEmpty { return .failure(Bad(why: "no title")) }
        guard let start = date(str(o, "startDay")) else { return .failure(Bad(why: "bad start day")) }
        guard let end = date(str(o, "endDay")) else { return .failure(Bad(why: "bad end day")) }
        if end < start { return .failure(Bad(why: "end day is before start day")) }
        let tzRaw = str(o, "tz"); let tz = tzRaw.isEmpty ? "Asia/Kolkata" : tzRaw
        if zone(tz) == nil { return .failure(Bad(why: "unknown time zone")) }

        let travellers: [String] = ((o["travellers"] as? [Any]) ?? []).compactMap { v in
            guard let s = v as? String else { return nil }
            let t = take(trim(s), 120); return t.isEmpty ? nil : t
        }
        var hotel: SharedHotel?
        if let h = o["hotel"] as? [String: Any] {
            let name = str(h, "name")
            if !name.isEmpty { hotel = SharedHotel(name: name, address: str(h, "address"), phone: str(h, "phone"), lat: lat(h), lon: lon(h), notes: str(h, "notes")) }
        }
        let ca = (o["contacts"] as? [Any]) ?? []
        if ca.count > maxContacts { return .failure(Bad(why: "too many contacts")) }
        // Keep positions: a bad contact becomes an empty slot so contactIndex numbers still line up.
        let contacts: [SharedContact] = ca.map { v in
            if let c = v as? [String: Any] { return SharedContact(role: str(c, "role"), name: str(c, "name"), phone: str(c, "phone")) }
            return SharedContact(role: "", name: "", phone: "")
        }
        guard let da = o["days"] as? [Any] else { return .failure(Bad(why: "no days")) }
        if da.count > maxDays { return .failure(Bad(why: "more than \(maxDays) days")) }
        var days: [SharedDay] = []
        for (i, dv) in da.enumerated() {
            guard let d = dv as? [String: Any] else { return .failure(Bad(why: "day \(i + 1) is damaged")) }
            guard let dd = date(str(d, "date")) else { return .failure(Bad(why: "day \(i + 1) has a bad date")) }
            let ia = (d["items"] as? [Any]) ?? []
            if ia.count > maxItemsPerDay { return .failure(Bad(why: "too many items on day \(i + 1)")) }
            var items: [SharedItem] = []
            for iv in ia {
                guard let it = iv as? [String: Any] else { continue }
                let t = str(it, "title"); if t.isEmpty { continue }
                let ci = intValue(it["contactIndex"]).flatMap { contacts.indices.contains($0) ? $0 : nil }
                items.append(SharedItem(time: time(str(it, "time")), kind: SharedKind.of(str(it, "kind")), title: t, place: str(it, "place"), lat: lat(it), lon: lon(it),
                                        notes: str(it, "notes"), confirmation: str(it, "confirmation"), contactIndex: ci))
            }
            let sorted = items.enumerated().sorted { a, b in
                let x = a.element.time ?? 0, y = b.element.time ?? 0
                return x != y ? x < y : a.offset < b.offset
            }.map { $0.element }
            days.append(SharedDay(date: dd, title: str(d, "title"), items: sorted))
        }
        days = days.enumerated().sorted { a, b in a.element.date != b.element.date ? a.element.date < b.element.date : a.offset < b.offset }.map { $0.element }
        return .success(SharedTrip(id: id, title: title, client: str(o, "client"), startDay: start, endDay: end, tz: tz, travellers: travellers, hotel: hotel,
                                   contacts: contacts, days: days, notes: str(o, "notes")))
    }

    // MARK: day counts

    public static func status(_ trip: SharedTrip, today: Int64) -> TripStatus {
        if today < trip.startDay { return .upcoming(days: trip.startDay - today) }
        if today > trip.endDay { return .done }
        return .running(day: Int(today - trip.startDay) + 1, of: Int(trip.endDay - trip.startDay) + 1)
    }

    /// Index of the day to open: today's, else the first one still to come, else nil.
    public static func focusDay(_ trip: SharedTrip, today: Int64) -> Int? {
        trip.days.firstIndex { $0.date == today } ?? trip.days.firstIndex { $0.date > today }
    }

    // MARK: Plan events

    /// The Plan items an import creates: one per dated item. An item with no time goes at 09:00. Times are in the trip's own time zone.
    public static func planEvents(_ trip: SharedTrip) -> [TripPlanEvent] {
        var cal = Calendar(identifier: .gregorian); cal.timeZone = trip.zone
        var out: [TripPlanEvent] = []
        for day in trip.days {
            for it in day.items {
                let secs = it.time ?? 9 * 3600
                let c = ExpiryLogic.civil(fromEpochDay: day.date)
                var comps = DateComponents(); comps.year = c.year; comps.month = c.month; comps.day = c.day
                comps.hour = secs / 3600; comps.minute = (secs / 60) % 60; comps.second = secs % 60
                let ms = cal.date(from: comps).map { Int64(($0.timeIntervalSince1970 * 1000).rounded()) } ?? 0
                var lines = ["\(trip.title)\(day.title.isEmpty ? "" : " \u{00B7} " + day.title)"]
                if !it.place.isEmpty { lines.append("Place: \(it.place)") }
                if !it.confirmation.isEmpty { lines.append("Confirmation: \(it.confirmation)") }
                if let k = trip.contactFor(it) { lines.append(trim("Contact: \(k.name) \(k.phone)")) }
                if !it.notes.isEmpty { lines.append(it.notes) }
                out.append(TripPlanEvent(title: it.title, timeMillis: ms, notes: lines.joined(separator: "\n"), placeName: it.place.isEmpty ? nil : it.place,
                                         lat: it.lon != nil ? it.lat : nil, lon: it.lat != nil ? it.lon : nil))
            }
        }
        return out
    }

    /// "geo:" link for Directions.
    public static func geoUri(lat: Double, lon: Double, label: String) -> String {
        let l = label.replacingOccurrences(of: "(", with: " ").replacingOccurrences(of: ")", with: " ").replacingOccurrences(of: "&", with: " ")
            .replacingOccurrences(of: "#", with: " ").replacingOccurrences(of: " ", with: "%20")
        return "geo:\(JavaNumber.string(lat)),\(JavaNumber.string(lon))?q=\(JavaNumber.string(lat)),\(JavaNumber.string(lon))(\(l))"
    }

    public static func whatsAppDigits(_ phone: String) -> String {
        String(String.UnicodeScalarView(phone.unicodeScalars.filter { $0.properties.generalCategory == .decimalNumber }))
    }
}

/// Number text as Java writes it (Double.toString): "46.0207", "5.0", "1.0E-4".
public enum JavaNumber {
    public static func string(_ v: Double) -> String {
        if v.isNaN { return "NaN" }
        if v.isInfinite { return v < 0 ? "-Infinity" : "Infinity" }
        let sign = v.sign == .minus ? "-" : ""
        let a = abs(v)
        if a == 0 { return sign + "0.0" }
        let d = "\(a)"
        if a >= 1e-3 && a < 1e7 && !d.contains("e") { return sign + d }
        var mant = d, exp10 = 0
        if let e = d.firstIndex(where: { $0 == "e" || $0 == "E" }) { mant = String(d[..<e]); exp10 = Int(d[d.index(after: e)...]) ?? 0 }
        let parts = mant.split(separator: ".", omittingEmptySubsequences: false)
        let intPart = String(parts[0]), frac = parts.count > 1 ? String(parts[1]) : ""
        var digits = intPart + frac
        var point = intPart.count + exp10
        while digits.hasPrefix("0") && digits.count > 1 { digits.removeFirst(); point -= 1 }
        while digits.hasSuffix("0") && digits.count > 1 { digits.removeLast() }
        let rest = String(digits.dropFirst())
        return sign + String(digits.first!) + "." + (rest.isEmpty ? "0" : rest) + "E" + String(point - 1)
    }
}
