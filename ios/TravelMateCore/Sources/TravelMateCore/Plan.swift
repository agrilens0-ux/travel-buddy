import Foundation

/// A plan item (meeting, flight, dinner...). Port of the Android Event; proven by docs/ios/plan-vectors.json.
public struct PlanEvent: Codable, Equatable, Identifiable {
    public var id: Int64
    public var title: String
    public var timeMillis: Int64
    public var notes: String
    public var placeName: String?
    public var lat: Double?
    public var lon: Double?
    /// The client this meeting is with (a business contact), if chosen. Kept so a backup from Android restores without losing it.
    public var clientId: Int64?
    public init(id: Int64 = 0, title: String, timeMillis: Int64, notes: String = "", placeName: String? = nil, lat: Double? = nil, lon: Double? = nil, clientId: Int64? = nil) {
        self.clientId = clientId
        self.id = id; self.title = title; self.timeMillis = timeMillis; self.notes = notes; self.placeName = placeName; self.lat = lat; self.lon = lon
    }
}

public enum PlanTime {
    /// The time of day in `text` as minutes after midnight, or nil if it is not a clear time.
    /// Accepts 14:30, 9:05, 9.30, 2:30pm, 2:30 PM, 9am, 12 am. A bare "9" or "930" is ambiguous and refused.
    public static func parse(_ text: String) -> Int? {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let re = try? NSRegularExpression(pattern: "^([0-9]{1,2})(?:[:.]([0-9]{2}))?[ \\t\\n\\r\\f]*([ap]\\.?m\\.?)?$", options: [.caseInsensitive]),
              let m = re.firstMatch(in: t, range: NSRange(t.startIndex..., in: t)) else { return nil }
        func g(_ i: Int) -> String? { Range(m.range(at: i), in: t).map { String(t[$0]) } }
        let h = Int(g(1)!)!; let min = g(2).flatMap { Int($0) }; let ap = g(3)?.lowercased().first
        if let mi = min, !(0...59).contains(mi) { return nil }
        if let ap = ap {
            if !(1...12).contains(h) { return nil }
            return (h % 12 + (ap == "p" ? 12 : 0)) * 60 + (min ?? 0)
        }
        guard let mi = min, (0...23).contains(h) else { return nil }
        return h * 60 + mi
    }

    public static func valid(_ text: String) -> Bool { parse(text) != nil }

    /// The moment (milliseconds) of `time` on the given calendar day in `zone`.
    public static func toMillis(epochDay: Int64, time: String, zone: TimeZone = .current) -> Int64? {
        guard let mins = parse(time) else { return nil }
        let c = ExpiryLogic.civil(fromEpochDay: epochDay)
        var cal = Calendar(identifier: .gregorian); cal.timeZone = zone
        var comps = DateComponents(); comps.year = c.year; comps.month = c.month; comps.day = c.day; comps.hour = mins / 60; comps.minute = mins % 60
        guard let d = cal.date(from: comps) else { return nil }
        return Int64((d.timeIntervalSince1970 * 1000).rounded())
    }
}

public enum Reminders {
    public static let leadMinutes: Int64 = 15

    /// Milliseconds from now until the reminder: 15 minutes before the event, but never sooner than 5 seconds. Nil if the event has begun.
    public static func delayMillis(event: Int64, now: Int64, leadMinutes: Int64 = leadMinutes) -> Int64? {
        if event <= now { return nil }
        return max(event - leadMinutes * 60_000 - now, 5_000)
    }

    public static func describeLead(event: Int64, now: Int64) -> String {
        let mins = (event - now) / 60_000
        if mins <= 0 { return "now" }
        if mins < 60 { return "in \(mins) min" }
        if mins < 24 * 60 { return "in \(mins / 60) h \(mins % 60) min" }
        return "in \(mins / (24 * 60)) days"
    }
}

/// Turns plans into an iCalendar (.ics) file that Google Calendar, Outlook and Apple Calendar can import.
public enum Ics {
    static func esc(_ s: String) -> String {
        var r = s.replacingOccurrences(of: "\\", with: "\\\\", options: .literal)
        r = r.replacingOccurrences(of: "\r\n", with: "\\n", options: .literal).replacingOccurrences(of: "\r", with: "\\n", options: .literal).replacingOccurrences(of: "\n", with: "\\n", options: .literal)
        return r.replacingOccurrences(of: ";", with: "\\;", options: .literal).replacingOccurrences(of: ",", with: "\\,", options: .literal)
    }

    /// Lines over 75 characters (UTF-16 units, as the standard counts) go on the next line, which starts with a space. An emoji is never cut in two.
    static func fold(_ line: String) -> String {
        let u = Array(line.utf16)
        if u.count <= 75 { return line }
        func isLow(_ x: UInt16) -> Bool { (0xDC00...0xDFFF).contains(x) }
        var end = 75; if isLow(u[end]) { end -= 1 }
        var out = String(decoding: u[0..<end], as: UTF16.self)
        var i = end
        while i < u.count {
            var e = min(i + 74, u.count); if e < u.count && isLow(u[e]) { e -= 1 }
            out += "\r\n " + String(decoding: u[i..<e], as: UTF16.self); i = e
        }
        return out
    }

    static func stamp(_ ms: Int64) -> String {
        let sec = Int64((Double(ms) / 1000).rounded(.down)); let day = Int64((Double(sec) / 86_400).rounded(.down)); let rem = sec - day * 86_400
        let c = ExpiryLogic.civil(fromEpochDay: day)
        return String(format: "%04d%02d%02dT%02d%02d%02dZ", c.year, c.month, c.day, rem / 3600, (rem % 3600) / 60, rem % 60)
    }

    public static func build(_ events: [PlanEvent], now: Int64, minutes: Int64 = 60) -> String {
        var s = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//TravelMate//Plan//EN\r\nCALSCALE:GREGORIAN\r\n"
        for e in events.enumerated().sorted(by: { $0.element.timeMillis != $1.element.timeMillis ? $0.element.timeMillis < $1.element.timeMillis : $0.offset < $1.offset }).map({ $0.element }) {
            s += "BEGIN:VEVENT\r\n"
            s += "UID:travelmate-\(e.id)-\(e.timeMillis)@travelmate.local\r\n"
            s += "DTSTAMP:\(stamp(now))\r\nDTSTART:\(stamp(e.timeMillis))\r\nDTEND:\(stamp(e.timeMillis + minutes * 60_000))\r\n"
            s += fold("SUMMARY:" + esc(e.title)) + "\r\n"
            if !e.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += fold("DESCRIPTION:" + esc(e.notes)) + "\r\n" }
            if let p = e.placeName, !p.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += fold("LOCATION:" + esc(p)) + "\r\n" }
            if let la = e.lat, let lo = e.lon { s += "GEO:" + JFormat.fixed(la, 6) + ";" + JFormat.fixed(lo, 6) + "\r\n" }
            s += "BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:Reminder\r\nTRIGGER:-PT15M\r\nEND:VALARM\r\n"
            s += "END:VEVENT\r\n"
        }
        return s + "END:VCALENDAR\r\n"
    }
}
