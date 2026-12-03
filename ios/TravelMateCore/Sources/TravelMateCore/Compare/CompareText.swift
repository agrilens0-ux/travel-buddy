import Foundation

/// A small wrapper over NSRegularExpression so the Kotlin parsers can be ported line by line. Patterns are the same ICU/Java patterns as on Android.
/// `matches` is a whole-text match (Kotlin `Regex.matches`), `has` is `containsMatchIn`, `find` returns the groups of the first match (group 0 first).
final class CRx {
    private let re: NSRegularExpression
    private let whole: NSRegularExpression
    init(_ pattern: String, ci: Bool = false) {
        let o: NSRegularExpression.Options = ci ? [.caseInsensitive] : []
        re = try! NSRegularExpression(pattern: pattern, options: o)
        whole = try! NSRegularExpression(pattern: "^(?:" + pattern + ")$", options: o)
    }
    static func literal(_ s: String, ci: Bool = false) -> CRx { CRx(NSRegularExpression.escapedPattern(for: s), ci: ci) }

    func matches(_ s: String) -> Bool { whole.firstMatch(in: s, range: NSRange(location: 0, length: (s as NSString).length)) != nil }
    func has(_ s: String) -> Bool { re.firstMatch(in: s, range: NSRange(location: 0, length: (s as NSString).length)) != nil }

    private func groups(_ m: NSTextCheckingResult, _ ns: NSString) -> [String] {
        (0..<m.numberOfRanges).map { let r = m.range(at: $0); return r.location == NSNotFound ? "" : ns.substring(with: r) }
    }
    func find(_ s: String) -> [String]? {
        let ns = s as NSString
        guard let m = re.firstMatch(in: s, range: NSRange(location: 0, length: ns.length)) else { return nil }
        return groups(m, ns)
    }
    /// All matches with the UTF-16 offset where each starts.
    func findAll(_ s: String) -> [(start: Int, groups: [String])] {
        let ns = s as NSString
        return re.matches(in: s, range: NSRange(location: 0, length: ns.length)).map { ($0.range.location, groups($0, ns)) }
    }
    func count(in s: String) -> Int { re.numberOfMatches(in: s, range: NSRange(location: 0, length: (s as NSString).length)) }
    func replace(_ s: String, _ f: ([String]) -> String) -> String {
        let ns = s as NSString
        var out = ""; var last = 0
        for m in re.matches(in: s, range: NSRange(location: 0, length: ns.length)) {
            out += ns.substring(with: NSRange(location: last, length: m.range.location - last))
            out += f(groups(m, ns)); last = m.range.location + m.range.length
        }
        return out + ns.substring(from: last)
    }
    func replace(_ s: String, with t: String) -> String { replace(s) { _ in t } }
    func split(_ s: String) -> [String] {
        let ns = s as NSString
        var out: [String] = []; var last = 0
        for m in re.matches(in: s, range: NSRange(location: 0, length: ns.length)) {
            out.append(ns.substring(with: NSRange(location: last, length: m.range.location - last))); last = m.range.location + m.range.length
        }
        out.append(ns.substring(from: last)); return out
    }
}

extension String {
    public func substringBefore(_ d: String) -> String { if let r = range(of: d) { return String(self[..<r.lowerBound]) }; return self }
    public func substringAfter(_ d: String, missing: String) -> String { if let r = range(of: d) { return String(self[r.upperBound...]) }; return missing }
    public var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
    public func take(_ n: Int) -> String { String(prefix(n)) }
}

extension Array {
    /// Kotlin `getOrNull`.
    func at(_ i: Int) -> Element? { i >= 0 && i < count ? self[i] : nil }
}

/// Dates of the compare page are whole days since 1970-01-01 (the same as the trips), written "2026-12-20" in files and links.
public enum CDate {
    public static func make(_ y: Int, _ m: Int, _ d: Int) -> Int64 { ExpiryLogic.epochDay(year: y, month: m, day: d) ?? 0 }
    public static func iso(_ day: Int64) -> String { let c = ExpiryLogic.civil(fromEpochDay: day); return String(format: "%04d-%02d-%02d", c.year, c.month, c.day) }
    public static func parse(_ s: String) -> Int64? {
        let p = s.split(separator: "-").map { Int($0) }
        guard p.count == 3, let y = p[0], let m = p[1], let d = p[2] else { return nil }
        return ExpiryLogic.epochDay(year: y, month: m, day: d)
    }
    public static func today(_ now: Date = Date()) -> Int64 {
        let c = Calendar.current.dateComponents([.year, .month, .day], from: now)
        return make(c.year ?? 1970, c.month ?? 1, c.day ?? 1)
    }
    public static func ymd(_ day: Int64) -> (year: Int, month: Int, day: Int) { ExpiryLogic.civil(fromEpochDay: day) }
}
