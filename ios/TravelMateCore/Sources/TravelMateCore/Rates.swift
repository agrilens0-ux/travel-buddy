import Foundation

/// Reading the public exchange-rate table (open.er-api.com, no account). Same checks as Android.
public enum Rates {
    public static let url = URL(string: "https://open.er-api.com/v6/latest/USD")!
    public static let credit = "Rates By Exchange Rate API (exchangerate-api.com)"

    public struct Table: Equatable { public let rates: [String: Double]; public let nextUpdateMillis: Int64 }

    /// Nil when the data looks wrong (not a success, fewer than 50 currencies, or USD is not 1).
    public static func parse(_ body: Data) -> Table? {
        guard let j = (try? JSONSerialization.jsonObject(with: body)) as? [String: Any], (j["result"] as? String) == "success", let r = j["rates"] as? [String: Any] else { return nil }
        var out: [String: Double] = [:]
        for (k, v) in r { if let d = (v as? NSNumber)?.doubleValue, d.isFinite, d > 0 { out[k] = d } }
        guard out.count >= 50, out["USD"] == 1.0 else { return nil }
        let next = (j["time_next_update_unix"] as? NSNumber)?.int64Value ?? 0
        return Table(rates: out, nextUpdateMillis: next * 1000)
    }
}
