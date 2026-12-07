import Foundation

/// When one position reading is good enough to stop listening (SOS and Nearby need one fix, not a stream). Port of logic/FixPolicy.kt.
public enum FixPolicy {
    public static let goodEnoughM: Double = 150

    /// True for a reading with a known accuracy of 150 m or better. No accuracy, or a vague reading, keeps the listener running.
    public static func settled(_ accuracyM: Double?) -> Bool {
        guard let a = accuracyM else { return false }
        return a >= 0 && a <= goodEnoughM
    }
}
