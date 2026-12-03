import Foundation

// Swift port of compare/parsers/Rows.kt: the row types the parsers produce and the small text helpers (COMPARE src/lib/text.js).

public struct SiteEntry: Equatable {
    public let site, price: String
    public let priceNum: Int
    public var taxesExcluded = false
    public init(_ site: String, _ price: String, _ priceNum: Int, taxesExcluded: Bool = false) { self.site = site; self.price = price; self.priceNum = priceNum; self.taxesExcluded = taxesExcluded }
}

public struct FlightRow: Equatable {
    public var site: String, airline: String
    public var depart = "", arrive = "", duration = "", stops = "", price = ""
    public var priceNum = 0
    public var currency = "INR", bookWith = ""
    public var sites: [SiteEntry] = []
    public init(site: String, airline: String, depart: String = "", arrive: String = "", duration: String = "", stops: String = "", price: String = "", priceNum: Int = 0,
                currency: String = "INR", bookWith: String = "", sites: [SiteEntry] = []) {
        self.site = site; self.airline = airline; self.depart = depart; self.arrive = arrive; self.duration = duration; self.stops = stops; self.price = price
        self.priceNum = priceNum; self.currency = currency; self.bookWith = bookWith; self.sites = sites
    }
}

public struct HotelRow: Equatable {
    public var site: String, name: String
    public var rating = ""
    public var ratingScale = 0
    public var price = ""
    public var priceNum = 0, total = 0, nights = 0
    public var type = "hotel", area = ""
    public var stars = 0
    public var currency = "INR"
    public var taxesExcluded = false
    public var sites: [SiteEntry] = []
    public init(site: String, name: String, rating: String = "", ratingScale: Int = 0, price: String = "", priceNum: Int = 0, total: Int = 0, nights: Int = 0,
                type: String = "hotel", area: String = "", stars: Int = 0, currency: String = "INR", taxesExcluded: Bool = false, sites: [SiteEntry] = []) {
        self.site = site; self.name = name; self.rating = rating; self.ratingScale = ratingScale; self.price = price; self.priceNum = priceNum; self.total = total
        self.nights = nights; self.type = type; self.area = area; self.stars = stars; self.currency = currency; self.taxesExcluded = taxesExcluded; self.sites = sites
    }
}

public struct DayPrice: Equatable { public let date, label, price: String; public let priceNum: Int }

public enum CTxt {
    private static let rupeeLine = CRx(#"^₹\s?[\d,]+$"#)

    /// The page text as lines: no-break spaces become plain spaces, each line is trimmed and empty lines are dropped.
    public static func lines(_ text: String) -> [String] {
        text.replacingOccurrences(of: "\u{00A0}", with: " ").replacingOccurrences(of: "\u{202F}", with: " ").replacingOccurrences(of: "\u{2009}", with: " ")
            .components(separatedBy: "\n").map { $0.trimmed }.filter { !$0.isEmpty }
    }

    /// "₹ 1,23,456" -> 123456 (0 when there is no digit).
    public static func num(_ s: String) -> Int { Int(String(s.filter { $0.isASCII && $0.isNumber }.prefix(9))) ?? 0 }
    public static func isRupee(_ s: String) -> Bool { rupeeLine.matches(s) }

    /// 123456 -> "₹1,23,456" (Indian grouping).
    public static func rupees(_ n: Int) -> String {
        let s = String(n)
        if s.count <= 3 { return "₹" + s }
        let head = Array(s.dropLast(3)), tail = String(s.suffix(3))
        var groups: [String] = []
        var i = head.count
        while i > 0 { groups.insert(String(head[max(0, i - 2)..<i]), at: 0); i -= 2 }
        return "₹" + groups.joined(separator: ",") + "," + tail
    }

    private static let airlineEnd = CRx("(international|airlines|airways|air)$")
    /// Airline name -> comparison key, so "VietJet Air", "Vietjet" and "VietJet" match.
    public static func normAirline(_ a: String) -> String {
        var t = String(a.lowercased().filter { $0.isASCII && $0.isLetter })
        for _ in 0..<3 {
            let s = airlineEnd.replace(t, with: "")
            if s == t || s.count <= 3 { break }
            t = s
        }
        return t
    }

    private static let hotelWords = CRx(#"\b(hotel|the|resort|and|by|a)\b"#)
    /// Hotel name -> comparison key, so "The Grand Hotel & Resort" and "Grand Hotel Resort" match.
    public static func normHotel(_ n: String) -> String {
        let folded = String(String.UnicodeScalarView(n.lowercased().decomposedStringWithCanonicalMapping.unicodeScalars.filter { $0.properties.generalCategory != .nonspacingMark }))
        return String(hotelWords.replace(folded, with: " ").filter { ($0 >= "a" && $0 <= "z") || ($0 >= "0" && $0 <= "9") })
    }

    private static let hrRx = CRx(#"(\d+)\s*(?:hr|h)\b"#), minRx = CRx(#"(\d+)\s*(?:min|m)\b"#)
    /// Minutes of "2 hr 10 min", "2h 10m", "02h : 15m" (nil when there is no duration).
    public static func minutes(_ d: String) -> Int? {
        let h = hrRx.find(d).flatMap { Int($0[1]) }, m = minRx.find(d).flatMap { Int($0[1]) }
        if h == nil && m == nil { return nil }
        return (h ?? 0) * 60 + (m ?? 0)
    }

    private static let timeRx = CRx(#"(\d{1,2}):(\d{2})\s?([AP]M)?"#, ci: true)
    /// Hour of day (0..23) of "6:00 AM", "18:35" or "12:50 AM+1" (nil when there is no time).
    public static func hour24(_ t: String) -> Int? {
        guard let m = timeRx.find(t), var h = Int(m[1]) else { return nil }
        let ap = m[3].uppercased()
        if ap == "AM" && h == 12 { h = 0 }
        if ap == "PM" && h < 12 { h += 12 }
        return (0...23).contains(h) ? h : nil
    }

    public static func uniqueBy<T>(_ l: [T], _ key: (T) -> String) -> [T] { var seen = Set<String>(); return l.filter { seen.insert(key($0)).inserted } }
}
