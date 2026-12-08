import Foundation

// Swift port of logic/ListenChoice.kt: the one decision about which listening engine to use, shared by Speak, Talk and Chat.
// iPhone has no Whisper and no Vosk (the cases stay so the table is the same as Android's); the engines here are Apple's online
// recognition (the .googleOnline case, shown as "Online (Apple)"), Apple's on-device recognition (.onDevice) and Gemini audio listening.

public enum ListenChoice {
    public enum Mode: String, CaseIterable {
        case auto, online, offline
        /// The stored value. The old "system" value (phone service only) now means Online.
        public static func fromPref(_ v: String?) -> Mode { switch v { case "system", "online": return .online; case "offline": return .offline; default: return .auto } }
        public var pref: String { rawValue }
        public var label: String { switch self { case .auto: return "Automatic"; case .online: return "Online"; case .offline: return "On this phone" } }
    }
    public enum OnlineEngine: String { case google, gemini }
    public enum Step: Equatable, CaseIterable { case whisper, gemini, googleOnline, onDevice, vosk }

    /// After this many empty results in a row from the online recogniser, Gemini may help (only if the user switched that on).
    public static let missesBeforeGemini = 2

    public struct Facts: Equatable {
        public var mode: Mode = .auto
        public var networkUp = true
        public var onlineEngine: OnlineEngine = .google
        public var geminiReady = false
        public var geminiConsent = false
        public var helpWithGemini = false
        public var googleMisses = 0
        public var whisperReady = false
        public var voskInstalled = false
        public var onDeviceAvailable = false
        public var systemAvailable = true
        public init(mode: Mode = .auto, networkUp: Bool = true, onlineEngine: OnlineEngine = .google, geminiReady: Bool = false, geminiConsent: Bool = false, helpWithGemini: Bool = false,
                    googleMisses: Int = 0, whisperReady: Bool = false, voskInstalled: Bool = false, onDeviceAvailable: Bool = false, systemAvailable: Bool = true) {
            self.mode = mode; self.networkUp = networkUp; self.onlineEngine = onlineEngine; self.geminiReady = geminiReady; self.geminiConsent = geminiConsent
            self.helpWithGemini = helpWithGemini; self.googleMisses = googleMisses; self.whisperReady = whisperReady; self.voskInstalled = voskInstalled
            self.onDeviceAvailable = onDeviceAvailable; self.systemAvailable = systemAvailable
        }
    }

    public static let noOffline = "No offline speech for this language yet. Download it in iOS Settings > General > Keyboard > Dictation, or pick Online."
    public static let noService = "This phone has no speech recognition for that language right now. Check Settings > Privacy > Speech Recognition."

    static func geminiUsable(_ f: Facts) -> Bool { f.geminiReady && f.geminiConsent }

    /// True when Gemini should be the first online engine for this turn.
    public static func geminiFirst(_ f: Facts) -> Bool {
        f.mode != .offline && f.networkUp && geminiUsable(f) && (f.onlineEngine == .gemini || (f.helpWithGemini && f.googleMisses >= missesBeforeGemini))
    }

    /// The engines to try, in order. Each next one is used only when the one before could not start or failed. May be empty.
    public static func steps(_ f: Facts) -> [Step] {
        var offline: [Step] = []
        if f.voskInstalled { offline.append(.vosk) }
        if f.onDeviceAvailable { offline.append(.onDevice) }
        if f.mode == .offline { return (f.whisperReady ? [.whisper] : []) + offline }
        if !f.networkUp {
            var out: [Step] = []
            if f.whisperReady { out.append(.whisper) }
            out += offline
            if out.isEmpty && f.systemAvailable { out.append(.googleOnline) }
            return out
        }
        let gemini = geminiFirst(f)
        var out: [Step] = []
        if f.mode == .auto && f.whisperReady && !gemini { out.append(.whisper) }
        if gemini { out.append(.gemini) }
        if f.systemAvailable { out.append(.googleOnline) }
        if f.whisperReady && f.mode == .auto && !out.contains(.whisper) { out.append(.whisper) }
        out += offline
        return out
    }

    public static func offlineNote(_ f: Facts) -> String? { f.mode != .offline && !f.networkUp ? "No internet, so listening is done on this phone." : nil }
    public static func emptyMessage(_ f: Facts) -> String { f.mode == .offline ? noOffline : noService }

    /// Plain words for the Android screen.
    public static func name(_ s: Step) -> String {
        switch s { case .googleOnline: return "Online (Google)"; case .gemini: return "Online (Gemini)"; case .onDevice: return "On this phone"; case .vosk: return "On this phone, works offline"; case .whisper: return "On this phone, clearer listening" }
    }
    /// Plain words for the iPhone screen: the online recogniser is Apple's.
    public static func iphoneName(_ s: Step) -> String {
        switch s { case .googleOnline: return "Online (Apple)"; case .gemini: return "Online (Gemini)"; case .onDevice: return "On this phone"; case .vosk: return "On this phone, works offline"; case .whisper: return "On this phone, clearer listening" }
    }
    public static func label(_ s: Step, language: String) -> String { "Understanding \(language) with \(iphoneName(s))." }

    public static func key(_ s: Step) -> String {
        switch s { case .googleOnline: return "google"; case .gemini: return "gemini"; case .onDevice: return "on-device"; case .vosk: return "offline"; case .whisper: return "whisper" }
    }
    public static func fromKey(_ k: String) -> Step? { Step.allCases.first { key($0) == k } }

    public static func noticeNeeded(alreadyAccepted: Bool) -> Bool { !alreadyAccepted }

    public static func modeHelp(_ m: Mode) -> String {
        switch m {
        case .auto: return "Automatic uses the best online listening when you have internet, and the listening on this phone when you do not."
        case .online: return "Online uses the best online listening. If the internet fails, it switches to this phone."
        case .offline: return "On this phone never uses the internet. Words are understood only on this phone, which can be less accurate."
        }
    }
}

/// Counts empty results from the online recogniser in a row, to decide when Gemini may help. Held in memory only.
public final class ListenMisses {
    public private(set) var count = 0
    public init() {}
    public func heard(gotText: Bool) { count = gotText ? 0 : count + 1 }
    public func reset() { count = 0 }
}
