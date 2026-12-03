import Foundation

/// Swift port of compare/parsers/Guards.kt: sanity checks run on every page before its rows are shown, so a soft refusal (empty page, "no results",
/// another city, another currency) is never shown as real prices.
public enum Guards {
    public enum Verdict: String { case ok, blocked, noResults, wrongPlace, wrongCurrency, tooFew, formatChanged, blank }
    public struct Checked<T> { public let verdict: Verdict; public let rows: [T]; public let note: String
        public init(_ verdict: Verdict, _ rows: [T], _ note: String = "") { self.verdict = verdict; self.rows = rows; self.note = note } }

    public static let minFlightRows = 2, minHotelRows = 2
    /// INR price ranges that are believable for one adult one way / one room per night.
    public static let flightInr = 500...1_000_000, hotelNightInr = 150...1_000_000

    private static let block = CRx(
        "access denied|are you a robot|not a robot|captcha|just a moment|bot or not|unusual traffic|verify you are (a )?human|press (&|and) hold|" +
            "pardon our interruption|request blocked|automated (access|queries)|too many requests|attention required|checking your browser|security check|" +
            #"you have been blocked|human verification|confirm you are a human|person or a robot|challenge validation|show us your human side|\brobot\b"#, ci: true)
    private static let noResults = CRx(
        #"no (flights|results|hotels|properties|stays|rooms) (were )?(found|available)|no flights? (match|available)|we couldn.t find|0 results|sold out for|nothing matches|there are no (flights|hotels)|no availability"#, ci: true)

    public enum PageKind { case results, blocked, noResults, error, blank, other }
    private static let errorPage = CRx(#"oops|something went wrong|page not found|\b404\b|no longer available|error occurred|try again later|service unavailable|temporarily unavailable|not available in your"#, ci: true)

    /// What kind of page is this? Result rows win; a page that says "no flights found" is an honest empty page; a robot check is a block; an error page is an error; short text is blank.
    public static func classify(_ text: String, rowCount: Int, http: Int = 0) -> PageKind {
        if rowCount >= 2 { return .results }
        if text.trimmed.utf16.count < 40 { return http == 403 || http == 429 ? .blocked : .blank }
        if noResults.has(text.take(8000)) { return .noResults }
        if block.has(text.take(6000)) || http == 403 || http == 429 { return .blocked }
        if errorPage.has(text.take(3000)) { return .error }
        return .other
    }

    /// Is this page a robot / rate-limit wall? Only meaningful when it has no result rows (a real list that mentions "robot" in a footer is fine).
    public static func looksBlocked(_ text: String, rowCount: Int) -> Bool { rowCount < 2 && block.has(text.take(6000)) }
    public static func looksEmpty(_ text: String) -> Bool { noResults.has(text.take(8000)) }

    private static let rupeeAny = CRx(#"₹|\bINR\s?\d|\bRs\.?\s?\d"#), usd = CRx(#"US\$\s?\d|\$\s?\d{2,}"#), eur = CRx(#"€\s?\d"#), gbp = CRx(#"£\s?\d"#), aed = CRx(#"\bAED\s?\d"#)

    /// Money written in a currency that is not rupees, while no rupee price is on the page: "USD", "EUR", ... (nil when the page is rupees or has none).
    public static func foreignCurrency(_ text: String) -> String? {
        if rupeeAny.has(text) { return nil }
        if usd.has(text) { return "USD" }
        if eur.has(text) { return "EUR" }
        if gbp.has(text) { return "GBP" }
        if aed.has(text) { return "AED" }
        return nil
    }

    /// The page must name the place: any of `terms` (airport codes, city names) found as a word, ignoring case.
    public static func mentionsAny(_ text: String, _ terms: [String]) -> Bool {
        let t = terms.map { $0.trimmed }.filter { $0.count >= 2 }
        if t.isEmpty { return true }
        return t.contains { CRx("(?<![A-Za-z])" + NSRegularExpression.escapedPattern(for: $0) + "(?![A-Za-z])", ci: true).has(text) }
    }

    public static func checkFlights(_ text: String, _ rows: [FlightRow], from fromTerms: [String], to toTerms: [String], minRows: Int = minFlightRows) -> Checked<FlightRow> {
        let sane = rows.filter { flightInr.contains($0.priceNum) }
        let dropped = rows.count - sane.count
        if text.utf16.count < 40 { return Checked(.blank, [], "the page stayed empty") }
        if sane.isEmpty {
            if looksEmpty(text) { return Checked(.noResults, [], "the site says there are no flights") }
            if looksBlocked(text, rowCount: 0) { return Checked(.blocked, [], "the site showed a robot check") }
            if let c = foreignCurrency(text) { return Checked(.wrongCurrency, [], "prices are in \(c), not rupees: not shown") }
            return Checked(.formatChanged, [], "no prices could be read (the page may have changed)")
        }
        if !mentionsAny(text, fromTerms) || !mentionsAny(text, toTerms) { return Checked(.wrongPlace, [], "the page does not mention your airports") }
        if sane.count < minRows { return Checked(.tooFew, [], "only \(sane.count) price read: too few to trust") }
        return Checked(.ok, sane, dropped > 0 ? "\(dropped) implausible price(s) ignored" : "")
    }

    public static func checkHotels(_ text: String, _ rows: [HotelRow], destinationTerms: [String], minRows: Int = minHotelRows) -> Checked<HotelRow> {
        let sane = rows.filter { hotelNightInr.contains($0.priceNum) }
        let dropped = rows.count - sane.count
        if text.utf16.count < 40 { return Checked(.blank, [], "the page stayed empty") }
        if sane.isEmpty {
            if looksEmpty(text) { return Checked(.noResults, [], "the site has no stays for these dates") }
            if looksBlocked(text, rowCount: 0) { return Checked(.blocked, [], "the site showed a robot check") }
            if let c = foreignCurrency(text) { return Checked(.wrongCurrency, [], "prices are in \(c), not rupees: not shown") }
            return Checked(.formatChanged, [], "no prices could be read (the page may have changed)")
        }
        // the city must be on the page at least twice (heading and cards); a link that is not honoured shows another city
        let usable = destinationTerms.filter { $0.trimmed.count >= 2 }
        let hits = usable.reduce(0) { $0 + CRx.literal($1.trimmed, ci: true).count(in: text) }
        if !usable.isEmpty && hits < 2 { return Checked(.wrongPlace, [], "the page does not show \(destinationTerms.first ?? "")") }
        if sane.count < minRows { return Checked(.tooFew, [], "only \(sane.count) price read: too few to trust") }
        return Checked(.ok, sane, dropped > 0 ? "\(dropped) implausible price(s) ignored" : "")
    }
}
