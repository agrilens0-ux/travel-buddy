import Foundation
import Observation
import Translation
import AVFoundation
import Speech
import Vision
import UIKit
import TravelMateCore

/// A loudness number the audio thread writes and the screen reads.
final class LevelBox: @unchecked Sendable {
    private var v: Float = 0; private let l = NSLock()
    func set(_ x: Float) { l.lock(); v = x; l.unlock() }
    var value: Float { l.lock(); defer { l.unlock() }; return v }
    /// A 0...1 loudness from one audio buffer.
    static func peak(_ buf: AVAudioPCMBuffer) -> Float {
        guard let ch = buf.floatChannelData?[0] else { return 0 }
        var m: Float = 0; for i in 0..<Int(buf.frameLength) { m = max(m, abs(ch[i])) }
        return min(m * 3, 1)
    }
}

/// Languages the iPhone's own translator can do (iOS 18). Android's offline translator covers more (for example Bengali, Tamil, Telugu): that is a platform difference, not a bug.
enum AppleLang {
    static let codes = ["en", "ar", "zh", "nl", "fr", "de", "hi", "id", "it", "ja", "ko", "pl", "pt", "ru", "es", "th", "tr", "uk", "vi"]

    /// Our two-letter code as Apple names the language.
    static func code(_ c: String) -> String {
        switch c { case "zh": return "zh-Hans"; case "pt": return "pt-BR"; case "no": return "nb"; case "tl": return "fil"; default: return c }
    }
    /// The speech/voice locale for a language.
    static func locale(_ c: String) -> String {
        switch c { case "zh": return "zh-CN"; case "pt": return "pt-BR"; case "no": return "nb-NO"; case "en": return "en-US"; case "ar": return "ar-SA"; case "hi": return "hi-IN"; case "ja": return "ja-JP"; case "ko": return "ko-KR"
        case "vi": return "vi-VN"; case "th": return "th-TH"; case "de": return "de-DE"; case "fr": return "fr-FR"; case "es": return "es-ES"; case "it": return "it-IT"; case "ru": return "ru-RU"; case "tr": return "tr-TR"
        case "nl": return "nl-NL"; case "pl": return "pl-PL"; case "id": return "id-ID"; case "uk": return "uk-UA"; default: return c }
    }
    static func supported(_ c: String) -> Bool { codes.contains(c) }
}

/// Runs one translation at a time through the iPhone's own translator. iOS only hands out a translation session to a screen, so the screen
/// attaches `.translationTask(bridge.configuration) { await bridge.run($0) }` and the bridge feeds it the waiting job.
@available(iOS 18.0, *)
@MainActor @Observable
final class TranslateBridge {
    struct Job { let texts: [String]; let source: String; let target: String; let done: ([String]) -> Void; let failed: (String) -> Void }
    var configuration: TranslationSession.Configuration?
    private var job: Job?

    func translate(_ texts: [String], from: String, to: String, done: @escaping ([String]) -> Void, failed: @escaping (String) -> Void) {
        guard from != to else { done(texts); return }
        job = Job(texts: texts, source: from, target: to, done: done, failed: failed)
        let s = Locale.Language(identifier: AppleLang.code(from)), t = Locale.Language(identifier: AppleLang.code(to))
        if let c = configuration, c.source == s, c.target == t { configuration?.invalidate() } else { configuration = .init(source: s, target: t) }
    }

    func run(_ session: TranslationSession) async {
        guard let j = job else { return }
        job = nil
        do {
            try await session.prepareTranslation()                                    // asks to download the language once, then it works offline
            let reqs = j.texts.enumerated().map { TranslationSession.Request(sourceText: $0.element, clientIdentifier: "\($0.offset)") }
            let out = try await session.translations(from: reqs)
            var byId: [String: String] = [:]; for r in out { if let id = r.clientIdentifier { byId[id] = r.targetText } }
            j.done(j.texts.indices.map { byId["\($0)"] ?? "" })
        } catch {
            j.failed("The phone could not translate this. Check that the language is downloaded (Settings > Apps > Translate) and try again.")
        }
    }
}

/// Reading text from a photo with the iPhone's own text recognition. Nothing leaves the phone.
enum TextReader {
    static func read(_ image: UIImage) async -> String {
        guard let cg = image.cgImage else { return "" }
        return await withCheckedContinuation { cont in
            let req = VNRecognizeTextRequest { r, _ in
                let lines = (r.results as? [VNRecognizedTextObservation])?.compactMap { $0.topCandidates(1).first?.string } ?? []
                cont.resume(returning: lines.joined(separator: "\n"))
            }
            req.recognitionLevel = .accurate; req.usesLanguageCorrection = true; req.automaticallyDetectsLanguage = true
            DispatchQueue.global(qos: .userInitiated).async { do { try VNImageRequestHandler(cgImage: cg, orientation: .init(image.imageOrientation), options: [:]).perform([req]) } catch { cont.resume(returning: "") } }
        }
    }
}

extension CGImagePropertyOrientation { init(_ o: UIImage.Orientation) {
    switch o { case .up: self = .up; case .upMirrored: self = .upMirrored; case .down: self = .down; case .downMirrored: self = .downMirrored; case .left: self = .left; case .leftMirrored: self = .leftMirrored; case .right: self = .right; case .rightMirrored: self = .rightMirrored; @unknown default: self = .up }
} }

/// Listening (push to talk) and speaking aloud. The microphone is only on between the two taps, and recognition stays on the phone when the phone can do it.
@MainActor @Observable
final class SpeechService: NSObject {
    private(set) var listening = false
    private(set) var heard = ""
    private(set) var problem = ""
    private let engine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private let synth = AVSpeechSynthesizer()

    /// How loud the last moment was (0...1), for the orb. Written from the audio thread.
    nonisolated let level = LevelBox()

    /// `onDevice`: true keeps the sound on the phone and fails if the phone cannot do that language; false allows Apple's online recognition;
    /// nil (the old behaviour) uses the phone when it can.
    func start(language: String, onDevice: Bool? = nil) async {
        problem = ""; heard = ""
        guard await Self.authorised() else { problem = "Allow the microphone and speech recognition for Travel Buddy in Settings."; return }
        guard let rec = SFSpeechRecognizer(locale: Locale(identifier: AppleLang.locale(language))), rec.isAvailable else { problem = "This phone has no speech recognition for that language yet."; return }
        let req = SFSpeechAudioBufferRecognitionRequest(); req.shouldReportPartialResults = true; 
        if onDevice == true && !rec.supportsOnDeviceRecognition { problem = ListenChoice.noOffline; return }
        req.requiresOnDeviceRecognition = onDevice ?? rec.supportsOnDeviceRecognition
        do {
            let s = AVAudioSession.sharedInstance(); try s.setCategory(.playAndRecord, mode: .measurement, options: [.duckOthers, .defaultToSpeaker]); try s.setActive(true, options: .notifyOthersOnDeactivation)
            let input = engine.inputNode; input.removeTap(onBus: 0)
            let lv = level
            input.installTap(onBus: 0, bufferSize: 1024, format: input.outputFormat(forBus: 0)) { buf, _ in req.append(buf); lv.set(LevelBox.peak(buf)) }
            engine.prepare(); try engine.start()
        } catch { problem = "The microphone could not be used. Is another app using it?"; return }
        request = req; listening = true
        task = rec.recognitionTask(with: req) { [weak self] result, err in
            Task { @MainActor in
                guard let self else { return }
                if let r = result { self.heard = r.bestTranscription.formattedString }
                if err != nil && self.heard.isEmpty && self.listening { self.problem = "I did not hear anything. Tap again and speak a little closer."; self.stop() }
            }
        }
    }

    func stop() {
        guard listening else { return }
        engine.stop(); engine.inputNode.removeTap(onBus: 0); request?.endAudio(); task?.finish(); request = nil; listening = false; level.set(0)
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    func speak(_ text: String, language: String, slow: Bool = false) {
        let u = AVSpeechUtterance(string: text); u.voice = AVSpeechSynthesisVoice(language: AppleLang.locale(language)); u.rate = AVSpeechUtteranceDefaultSpeechRate * (slow ? 0.55 : 0.9)
        synth.stopSpeaking(at: .immediate); synth.speak(u)
    }

    private static func authorised() async -> Bool {
        let speech = await withCheckedContinuation { c in SFSpeechRecognizer.requestAuthorization { c.resume(returning: $0 == .authorized) } }
        let mic = await AVAudioApplication.requestRecordPermission()
        return speech && mic
    }
}
