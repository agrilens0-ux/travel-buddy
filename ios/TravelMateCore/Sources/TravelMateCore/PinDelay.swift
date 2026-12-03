import Foundation

/// Brute-force delay for the app PIN, same rules as Android's security/PinDelay.kt. After 5 wrong tries in a row, PIN input is locked for an
/// escalating time: 30 s, 1 min, 5 min, 15 min, then 30 min for every further wrong try. A correct PIN resets it. A delay never counts as a wrong try.
/// The wait is measured with the phone's uptime clock; after a restart (uptime goes back) the wall clock is used, and a wall clock set backwards
/// never shortens the wait.
public enum PinDelay {
    public static let freeTries = 5
    public static let scheduleMs: [Int64] = [30_000, 60_000, 300_000, 900_000, 1_800_000]

    /// The wait that starts after the `attempts`-th wrong try in a row (0 = none).
    public static func delayFor(_ attempts: Int) -> Int64 {
        attempts < freeTries ? 0 : scheduleMs[min(attempts - freeTries, scheduleMs.count - 1)]
    }

    /// What is saved: the wrong tries so far, how long the current wait is and the two clocks (milliseconds) when it began.
    public struct State: Equatable, Codable {
        public var attempts: Int, durationMs: Int64, wallAt: Int64, elapsedAt: Int64
        public init(attempts: Int = 0, durationMs: Int64 = 0, wallAt: Int64 = 0, elapsedAt: Int64 = 0) {
            self.attempts = attempts; self.durationMs = durationMs; self.wallAt = wallAt; self.elapsedAt = elapsedAt
        }
    }

    public static func afterWrong(_ s: State, wallNow: Int64, elapsedNow: Int64) -> State {
        let n = s.attempts + 1
        return State(attempts: n, durationMs: delayFor(n), wallAt: wallNow, elapsedAt: elapsedNow)
    }

    public static func afterCorrect() -> State { State() }

    /// Milliseconds still to wait (0 = input is open).
    public static func remainingMs(_ s: State, wallNow: Int64, elapsedNow: Int64) -> Int64 {
        if s.durationMs <= 0 { return 0 }
        let passed: Int64
        if elapsedNow >= s.elapsedAt { passed = elapsedNow - s.elapsedAt }      // same boot: the uptime clock cannot be changed by the user
        else if wallNow >= s.wallAt { passed = wallNow - s.wallAt }              // restarted: fall back to the wall clock
        else { passed = 0 }                                                      // restarted and the clock moved back: wait in full
        return min(max(s.durationMs - passed, 0), s.durationMs)
    }

    /// "30 seconds", "4 minutes 10 seconds" for the lock screen.
    public static func describe(_ ms: Int64) -> String {
        let total = (ms + 999) / 1000
        if total <= 0 { return "0 seconds" }
        let m = total / 60, sec = total % 60
        func u(_ n: Int64, _ w: String) -> String { "\(n) \(w)" + (n == 1 ? "" : "s") }
        if m == 0 { return u(sec, "second") }
        return sec == 0 ? u(m, "minute") : u(m, "minute") + " " + u(sec, "second")
    }
}
