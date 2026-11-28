import Foundation

/// Number text exactly as Java/Kotlin writes it ("%.2f"): the digits the number is printed with are rounded half UP, where Swift's own formatting
/// rounds exact halves to even (0.125 gives "0.13" on Android and "0.12" in plain Swift). Used wherever the two apps must print the same text.
public enum JFormat {
    public static func fixed(_ v: Double, _ digits: Int) -> String {
        if v.isNaN { return "NaN" }
        if v.isInfinite { return v < 0 ? "-Infinity" : "Infinity" }
        let sign = v.sign == .minus ? "-" : ""
        guard var d = Decimal(string: "\(abs(v))") else { return sign + String(format: "%.\(digits)f", abs(v)) }
        var r = Decimal()
        NSDecimalRound(&r, &d, digits, .plain)                         // .plain = half away from zero = half up for positive numbers
        let f = NumberFormatter()
        f.locale = Locale(identifier: "en_US_POSIX"); f.numberStyle = .decimal; f.usesGroupingSeparator = false
        f.minimumFractionDigits = digits; f.maximumFractionDigits = digits; f.minimumIntegerDigits = 1
        return sign + (f.string(from: r as NSDecimalNumber) ?? "")
    }

    /// Zero padded to a minimum width ("%04.1f").
    public static func padded(_ v: Double, _ digits: Int, width: Int) -> String {
        var s = fixed(v, digits)
        while s.count < width { s = "0" + s }
        return s
    }

    /// Java's Math.round: halves round up (toward positive infinity).
    public static func round(_ x: Double) -> Int64 { Int64((x + 0.5).rounded(.down)) }
}
