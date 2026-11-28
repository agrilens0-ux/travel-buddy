import Foundation

// Swift port of logic/ListenLogic.kt: patient listening numbers, picking the best guess, quiet retries, and auto gain.
// Proven by the cases of Android's ListenLogicTest (see ListenLogicTests.swift).

/// The numbers used to make listening more patient. They are hints: the phone's own speech service may ignore some of them.
public enum SpeechTuning {
    /// How long a pause may last before the service decides you are done. Slow speakers need a long one.
    public static let completeSilenceMs: Int64 = 3_000
    /// How long a pause may last when what was heard already looks like a full sentence.
    public static let possiblyCompleteSilenceMs: Int64 = 2_500
    /// The shortest turn the service should accept before it may stop (stops very short cut-offs).
    public static let minimumLengthMs: Int64 = 2_500
    /// How many guesses to ask for, so the most confident one can be chosen.
    public static let maxResults = 5
    /// Offline model: how long to wait after a finished phrase before closing the turn (a pause is not the end).
    public static let offlineEndPauseMs: Int64 = 2_200
}

/// Chooses the best guess out of the several the recogniser returns.
public enum BestResult {
    static func blank(_ s: String) -> Bool { s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    /// The guess with the highest confidence. Blank guesses are ignored. When the service gave no scores (or scores that do not match the guesses,
    /// or all -1/0 meaning "unknown"), the first non-blank guess is used, because services list their best first.
    public static func pick(_ candidates: [String]?, scores: [Float]?) -> String? {
        let list = candidates ?? []
        if !list.contains(where: { !blank($0) }) { return nil }
        if let sc = scores, sc.count == list.count, sc.contains(where: { $0 > 0 }) {
            var best = -1
            for i in list.indices {
                if blank(list[i]) { continue }
                if best == -1 || sc[i] > sc[best] { best = i }
            }
            if best >= 0 { return list[best].trimmingCharacters(in: .whitespacesAndNewlines) }
        }
        return list.first { !blank($0) }!.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

/// When to quietly listen again instead of telling you it failed.
public enum SpeechRetry {
    /// After the first listen fails to catch anything, this many more tries are made automatically.
    public static let maxRetries = 2
    public static let delayMs: Int64 = 350
    public static let catchFail = "I did not catch that. Please say it again, a little closer to the microphone."
    public static let retrying = "I did not catch that, listening again…"

    /// True when the service heard nothing (`noMatchOrTimeout`) and nothing was heard earlier this turn, and we still have tries left.
    /// `attempt` is how many automatic retries were already made.
    public static func shouldRetry(noMatchOrTimeout: Bool, heardAnything: Bool, attempt: Int) -> Bool { noMatchOrTimeout && !heardAnything && attempt < maxRetries }
}

/// Lifts quiet speech (slow talkers, whispers) before the speech model hears it, and leaves normal speech alone. The gain eases up slowly
/// and drops at once when it gets loud, so it never clips a sudden shout or pumps up silence.
public final class AutoGain {
    private let target: Int, maxGain: Float, noiseFloor: Int
    public private(set) var gain: Float = 1
    public init(target: Int = 12_000, maxGain: Float = 8, noiseFloor: Int = 120) { self.target = target; self.maxGain = maxGain; self.noiseFloor = noiseFloor }

    /// Applies the gain to the first `n` samples of `buf` in place, and returns the peak of the input (before the gain).
    @discardableResult
    public func apply(_ buf: inout [Int16], _ n: Int) -> Int {
        var peak = 0
        for i in 0..<n { let a = abs(Int(buf[i])); if a > peak { peak = a } }
        if peak >= noiseFloor {
            let wanted = min(max(Float(target) / Float(peak), 1), maxGain)
            gain = wanted < gain ? wanted : min(wanted, gain * 1.1)      // louder: drop at once; quieter: ease up
        }
        if gain > 1.001 { for i in 0..<n { buf[i] = Int16(min(max(Int(Float(buf[i]) * gain), -32768), 32767)) } }
        return peak
    }

    /// A 0..1 loudness for the on-screen orb from a peak sample value.
    public static func level(_ peak: Int) -> Float { min(max(Float(peak) / 8_000, 0), 1) }
}
