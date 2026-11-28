import Foundation

/// Pure helpers for the "Pickup name card": the big card you hold up at the airport. Same as Android's PickupCard.kt.
public enum PickupCard {
    public static func title(_ guestName: String?) -> String {
        let g = (guestName ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        return g.isEmpty ? "Welcome" : "Welcome \(g)"
    }

    /// Name size in points for the big card. Long names get smaller so they still fit in two or three lines.
    public static func nameSize(_ guestName: String?) -> Int {
        let n = (guestName ?? "").trimmingCharacters(in: .whitespacesAndNewlines).utf16.count
        switch n {
        case ...10: return 64
        case ...18: return 52
        case ...28: return 42
        case ...40: return 34
        default: return 28
        }
    }
}
