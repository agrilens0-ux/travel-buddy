import SwiftUI
import Observation
import Network
import AVFoundation
import Speech
import NaturalLanguage
import Translation
import TravelMateCore

// The shared parts of the Translate pages (Speak, Talk, Chat, Camera): saved choices, the listening plan, the translator that can use
// the user's own AI key, and the small views every page uses. Rules live in TravelMateCore (ListenChoice, TranslateRules, SmartTranslator...).

/// The saved Translate choices. Shared by every page so a language picked on Speak is still there on Chat and Camera.
@Observable final class TranslatePrefs {
    static let shared = TranslatePrefs()
    private let d = UserDefaults.standard
    var from: String { didSet { d.set(from, forKey: "tr_from") } }
    var to: String { didSet { d.set(to, forKey: "tr_to") } }
    var autoDetect: Bool { didSet { d.set(autoDetect, forKey: "tr_auto") } }
    var listenMode: ListenChoice.Mode { didSet { d.set(listenMode.pref, forKey: "tr_listen") } }
    var transMode: TransMode { didSet { d.set(transMode.id, forKey: "tr_quality") } }
    /// Use Gemini (the user's own key) to write down speech.
    var geminiListening: Bool { didSet { d.set(geminiListening, forKey: "tr_gemini") } }
    var geminiConsent: Bool { didSet { d.set(geminiConsent, forKey: "tr_gemini_ok") } }
    var helpWithGemini: Bool { didSet { d.set(helpWithGemini, forKey: "tr_gemini_help") } }
    var hindiRoman: Bool { didSet { d.set(hindiRoman, forKey: "tr_hindi_roman") } }
    private init() {
        from = d.string(forKey: "tr_from") ?? "en"; to = d.string(forKey: "tr_to") ?? "hi"
        autoDetect = d.bool(forKey: "tr_auto")
        listenMode = ListenChoice.Mode.fromPref(d.string(forKey: "tr_listen")); transMode = TransMode.fromId(d.string(forKey: "tr_quality"))
        geminiListening = d.bool(forKey: "tr_gemini"); geminiConsent = d.bool(forKey: "tr_gemini_ok"); helpWithGemini = d.bool(forKey: "tr_gemini_help"); hindiRoman = d.bool(forKey: "tr_hindi_roman")
    }
    func swap() { let a = from; from = to; to = a }
}

/// Whether the internet is reachable right now.
final class NetState: @unchecked Sendable {
    static let shared = NetState()
    private let monitor = NWPathMonitor(); private var _up = true; private let l = NSLock()
    var up: Bool { l.lock(); defer { l.unlock() }; return _up }
    private init() { monitor.pathUpdateHandler = { [weak self] p in self?.l.lock(); self?._up = p.status == .satisfied; self?.l.unlock() }; monitor.start(queue: DispatchQueue(label: "tm.net")) }
}

// MARK: - Talking to the user's own AI key (text for better translation, audio for Gemini listening)

enum TranslateAi {
    static func ready(_ ai: AiSettingsStore) -> Bool { ai.enabled && ai.hasKey() }
    static func geminiReady(_ ai: AiSettingsStore) -> Bool { ai.enabled && ai.provider == .gemini && ai.hasKey(.gemini) }

    /// One translation request straight to the user's service. Nothing is written to the saved-answers file: translated text stays in memory only.
    static func ask(_ ai: AiSettingsStore, system: String, user: String, maxTokens: Int64) async throws -> String {
        let p = ai.provider
        guard let key = ai.apiKey(p) else { throw AiError("No API key saved for \(p.label). Add it in AI settings.") }
        let model = ai.model(p)
        if model.isEmpty { throw AiError("Choose a model for \(p.label) in AI settings.") }
        if p == .custom && !p.validBase(ai.customBase) { throw AiError("Enter the service's web address in AI settings.") }
        if ai.usedTokensTotal() + Pricing.estimateTokens(system + user) + maxTokens > ai.tokenCap { throw AiError("This could pass your monthly AI limit. Raise it in AI settings.") }
        let r = try await AiBackend(provider: p, base: ai.baseUrl(p), send: urlSessionSend).ask(key: key, model: model, system: system, user: user, maxTokens: maxTokens, effort: .low, economy: ai.economy)
        ai.record(p, r.inputTokens, r.outputTokens)
        if r.refused { throw AiError("The AI service declined this text.") }
        return r.text
    }

    /// Gemini listening: the recording goes to the user's own Gemini key, only text comes back.
    static func transcribe(_ ai: AiSettingsStore, wav: Data, code: String) async throws -> String {
        guard ai.enabled, ai.provider == .gemini, let key = ai.apiKey(.gemini) else { throw AiError(GeminiListen.notGemini) }
        let model = ai.model(.gemini)
        if ai.usedTokensTotal() + GeminiListen.estimateTokens(wavBytes: wav.count) + GeminiListen.maxOutTokens > ai.tokenCap { throw AiError("This could pass your monthly AI limit. Raise it in AI settings.") }
        let b = AiBackend(provider: .gemini, base: ai.baseUrl(.gemini), send: urlSessionSend)
        let path = "/models/" + (model.hasPrefix("models/") ? String(model.dropFirst(7)) : model) + ":generateContent"
        func make(_ noThinking: Bool) -> URLRequest {
            var r = b.request("POST", path, key: key)
            r.timeoutInterval = TimeInterval(GeminiListen.timeoutMs) / 1000
            r.setValue("application/json", forHTTPHeaderField: "Content-Type")
            r.httpBody = Data(AiRequests.geminiAudioBody(system: GeminiListen.system, user: GeminiListen.prompt(code: code, languageName: code.isEmpty ? "" : LangData.name(code)), wav: wav, maxTokens: GeminiListen.maxOutTokens, noThinking: noThinking).utf8)
            return r
        }
        let canSkip = AiRequests.geminiCanSkipThinking(model: model, economy: true, low: true)
        var (d, s) = try await b.call(make(canSkip))
        if s == 400, canSkip, String(decoding: d, as: UTF8.self).lowercased().contains("thinking") { (d, s) = try await b.call(make(false)) }
        let body = String(decoding: d, as: UTF8.self)
        guard (200...299).contains(s) else { throw AiReplies.failure(status: s, body: body) }
        let r = try AiReplies.parseGemini(body)
        ai.record(.gemini, r.inputTokens, r.outputTokens)
        return GeminiListen.clean(r.text)
    }
}

// MARK: - Translating (the phone's translator, or the user's AI key, with the 8 second fallback)

/// One page's translator. The page attaches `.translationTask(pt.bridge.configuration) { await pt.bridge.run($0) }`.
@available(iOS 18.0, *)
@MainActor @Observable
final class PageTranslator {
    let bridge = TranslateBridge()
    private let cache = TranslationCache()
    private var locked = false
    private var waiters: [CheckedContinuation<Void, Never>] = []

    private func lock() async { if locked { await withCheckedContinuation { waiters.append($0) } } else { locked = true } }
    private func unlock() { if waiters.isEmpty { locked = false } else { waiters.removeFirst().resume() } }

    /// The phone's own translator (Apple, works offline once the language is downloaded). Throws a plain message.
    func offline(_ text: String, _ from: String, _ to: String) async throws -> String {
        await lock(); defer { unlock() }
        return try await withCheckedThrowingContinuation { c in
            bridge.translate([text], from: from, to: to, done: { c.resume(returning: $0.first ?? "") }, failed: { c.resume(throwing: AiError($0)) })
        }
    }

    /// Translates with the saved quality choice. Never throws: when everything fails `problem` says why and the text is empty.
    func translate(_ text: String, from: String, to: String, context: [Turn] = [], ai: AiSettingsStore, forceOffline: Bool = false) async -> (Translated?, problem: String) {
        let p = TranslatePrefs.shared
        let unsupported = !AppleLang.supported(from) || !AppleLang.supported(to)
        if unsupported && !(TranslateAi.ready(ai) && !forceOffline) {
            return (nil, "The phone's translator does not cover \(LangData.name(AppleLang.supported(from) ? to : from)). Turn on an AI key in AI settings and choose Better translation to use it.")
        }
        let aiT = AiTranslator(ask: { sys, user, max in try await TranslateAi.ask(ai, system: sys, user: user, maxTokens: max) },
                               modelId: { ai.provider.id + "/" + ai.model() }, hindiRoman: { p.hindiRoman }, romanize: { true }, cache: cache)
        let mode: TransMode = unsupported ? .better : (forceOffline ? .offline : p.transMode)
        let smart = SmartTranslator(
            offline: { [unowned self] t, f, to, _ in Translated(text: try await self.offline(t, f, to), engine: .offline) },
            ai: { t, f, to, c in try await aiT.translate(t, from: f, to: to, context: c) },
            mode: { mode }, aiReady: { TranslateAi.ready(ai) }, networkUp: { NetState.shared.up })
        do { return (try await smart.translate(text, from: from, to: to, context: context), "") }
        catch let e as AiError { return (nil, e.message) }
        catch { return (nil, "The phone could not translate this. Check that the language is downloaded (Settings > Apps > Translate) and try again.") }
    }
}

/// Small badge text for how a translation was made.
func engineBadge(_ t: Translated?) -> String? {
    guard let t else { return nil }
    if t.isAi { return "Better translation (your AI key)" }
    if t.fellBack { return "Offline translation" + (t.note.map { ". " + $0 } ?? "") }
    return nil
}

// MARK: - Listening (the plan, Apple recognition, Gemini audio)

/// Records 16 kHz mono 16-bit sound for Gemini listening. The sound stays in memory, is never saved, and is gone after the request.
final class PcmRecorder {
    private let engine = AVAudioEngine()
    private var samples: [Int16] = []; private let lock = NSLock()
    let level = LevelBox()
    static let maxSamples = 16_000 * 60

    func start() throws {
        samples = []
        let s = AVAudioSession.sharedInstance(); try s.setCategory(.playAndRecord, mode: .measurement, options: [.duckOthers, .defaultToSpeaker]); try s.setActive(true, options: .notifyOthersOnDeactivation)
        let input = engine.inputNode; let inFmt = input.outputFormat(forBus: 0)
        guard let outFmt = AVAudioFormat(commonFormat: .pcmFormatInt16, sampleRate: 16_000, channels: 1, interleaved: true), let conv = AVAudioConverter(from: inFmt, to: outFmt) else { throw AiError("The microphone could not be used.") }
        input.removeTap(onBus: 0)
        input.installTap(onBus: 0, bufferSize: 4096, format: inFmt) { [weak self] buf, _ in
            guard let self else { return }
            self.level.set(LevelBox.peak(buf))
            let cap = AVAudioFrameCount(Double(buf.frameLength) * 16_000 / inFmt.sampleRate) + 32
            guard let out = AVAudioPCMBuffer(pcmFormat: outFmt, frameCapacity: cap) else { return }
            var given = false; var err: NSError?
            conv.convert(to: out, error: &err) { _, status in
                if given { status.pointee = .noDataNow; return nil }
                given = true; status.pointee = .haveData; return buf
            }
            guard err == nil, let ch = out.int16ChannelData else { return }
            let arr = Array(UnsafeBufferPointer(start: ch[0], count: Int(out.frameLength)))
            self.lock.lock(); if self.samples.count < Self.maxSamples { self.samples.append(contentsOf: arr) }; self.lock.unlock()
        }
        engine.prepare(); try engine.start()
    }

    func stop() -> [Int16] {
        engine.stop(); engine.inputNode.removeTap(onBus: 0); level.set(0)
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        lock.lock(); defer { lock.unlock() }; return samples
    }
}

/// Push-to-talk listening for the Translate pages: picks the engine with ListenChoice, then uses Apple's recognition or Gemini audio.
@MainActor @Observable
final class Listener {
    let speech = SpeechService()
    private let recorder = PcmRecorder()
    private let misses = ListenMisses()
    private(set) var geminiOn = false
    private(set) var step: ListenChoice.Step?
    private(set) var engineLine = ""
    private(set) var problem = ""
    private(set) var detected: String?
    var listening: Bool { geminiOn || speech.listening }
    /// What has been heard so far (live text). Gemini returns text only at the end.
    var heard: String { geminiOn ? "" : speech.heard }
    var level: Float { geminiOn ? recorder.level.value : speech.level.value }

    func facts(language: String, ai: AiSettingsStore) -> ListenChoice.Facts {
        let p = TranslatePrefs.shared
        let rec = SFSpeechRecognizer(locale: Locale(identifier: AppleLang.locale(language)))
        return ListenChoice.Facts(mode: p.listenMode, networkUp: NetState.shared.up, onlineEngine: p.geminiListening ? .gemini : .google,
                                  geminiReady: TranslateAi.geminiReady(ai), geminiConsent: p.geminiConsent, helpWithGemini: p.helpWithGemini, googleMisses: misses.count,
                                  onDeviceAvailable: rec?.supportsOnDeviceRecognition ?? false, systemAvailable: rec?.isAvailable ?? false)
    }

    /// The plan for this language, for the Auto Detect row.
    func plan(language: String, ai: AiSettingsStore) -> [ListenChoice.Step] { ListenChoice.steps(facts(language: language, ai: ai)) }

    func start(language: String, ai: AiSettingsStore) async {
        problem = ""; detected = nil
        let f = facts(language: language, ai: ai)
        guard let first = ListenChoice.steps(f).first else { problem = ListenChoice.emptyMessage(f); return }
        step = first; engineLine = ListenChoice.label(first, language: LangData.name(language))
        if let n = ListenChoice.offlineNote(f) { engineLine += " " + n }
        if first == .gemini {
            guard await Self.micAllowed() else { problem = "Allow the microphone for Travel Buddy in Settings."; return }
            do { try recorder.start(); geminiOn = true } catch { problem = "The microphone could not be used. Is another app using it?" }
        } else {
            await speech.start(language: language, onDevice: first == .onDevice ? true : false)
            if !speech.listening { problem = speech.problem }
        }
    }

    /// Stops and returns the words heard ("" when nothing was caught; `problem` then says why).
    func stop(language: String, autoDetect: Bool, ai: AiSettingsStore) async -> String {
        if geminiOn {
            geminiOn = false
            let pcm = recorder.stop()
            guard pcm.count > 3_200 else { problem = SpeechRetry.catchFail; return "" }
            do {
                let text = try await TranslateAi.transcribe(ai, wav: GeminiListen.wav(pcm), code: autoDetect ? "" : language)
                misses.heard(gotText: !text.isEmpty)
                if text.isEmpty { problem = SpeechRetry.catchFail; return "" }
                if autoDetect { let r = NLLanguageRecognizer(); r.processString(text); detected = AutoDetect.fromIdentified(r.dominantLanguage?.rawValue, known: Set(AppleLang.codes)) }
                return text
            } catch let e as AiError { problem = GeminiListen.fallbackNote(e.message); return "" }
            catch { problem = GeminiListen.fallbackNote("The online listening failed"); return "" }
        }
        let text = speech.heard.trimmingCharacters(in: .whitespacesAndNewlines)
        speech.stop()
        misses.heard(gotText: !text.isEmpty)
        if text.isEmpty { problem = SpeechRetry.catchFail }
        return text
    }

    func cancel() { if geminiOn { geminiOn = false; _ = recorder.stop() } else { speech.stop() } }

    private static func micAllowed() async -> Bool { await AVAudioApplication.requestRecordPermission() }
}

// MARK: - Small views

/// A language chip: the language name and a small arrow, opens the list. `allowAuto` adds "Auto detect" (Camera).
struct LangPill: View {
    @Binding var code: String
    var allowAuto = false
    var id = "lang"
    @State private var open = false
    var body: some View {
        Button { open = true } label: {
            HStack(spacing: 6) {
                Text(code == CameraLang.auto ? "Auto" : LangData.name(code)).font(.headline).foregroundStyle(Brand.ivory).lineLimit(1).minimumScaleFactor(0.7)
                Image(systemName: "chevron.down").font(.caption.weight(.bold)).foregroundStyle(Brand.gold)
            }
            .padding(.horizontal, Space.m).frame(maxWidth: .infinity, minHeight: Space.minTouch)
            .background(Brand.cardRaised, in: Capsule()).overlay(Capsule().stroke(Brand.gold.opacity(0.35), lineWidth: 1))
        }.accessibilityLabel("Language \(code == CameraLang.auto ? "Auto detect" : LangData.name(code))").accessibilityIdentifier(id)
        // the list has a search box, the languages used lately first, and says "Works offline" or "Needs download" on every row
        .sheet(isPresented: $open) { LanguageListSheet(title: "Choose a language", allowAuto: allowAuto, current: code) { code = $0 } }
    }
}

struct SwapButton: View {
    let action: () -> Void
    var body: some View {
        Button(action: action) { Image(systemName: "arrow.left.arrow.right").font(.headline).foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch) }
            .accessibilityLabel("Swap languages").accessibilityIdentifier("swap-languages")
    }
}

/// The big gold (or grey) microphone orb. Rings follow the loudness while listening.
struct MicOrb: View {
    let listening: Bool; var gold = true; var size: CGFloat = 132; let level: () -> Float
    var body: some View {
        let tint = gold ? Brand.gold : Color(white: 0.82)
        TimelineView(.animation(minimumInterval: 1.0 / 20, paused: !listening)) { _ in
            let l = CGFloat(listening ? level() : 0)
            ZStack {
                Circle().fill(RadialGradient(colors: [tint.opacity(listening ? 0.28 + 0.3 * l : 0.12), .clear], center: .center, startRadius: size * 0.3, endRadius: size * (0.75 + 0.25 * l))).frame(width: size * 1.5, height: size * 1.5)
                Circle().fill(Color.black).frame(width: size, height: size)
                Circle().stroke(tint, lineWidth: 4).frame(width: size, height: size)
                Image(systemName: listening ? "stop.fill" : "mic.fill").font(.system(size: size * 0.38)).foregroundStyle(tint)
            }.frame(width: size * 1.5, height: size * 1.5)
        }
    }
}

/// Sound bars either side of the orb.
struct WaveBars: View {
    let listening: Bool; let level: () -> Float
    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 15, paused: !listening)) { ctx in
            let t = ctx.date.timeIntervalSinceReferenceDate
            let l = CGFloat(listening ? max(level(), 0.15) : 0)
            HStack(spacing: 3) {
                ForEach(0..<14, id: \.self) { i in
                    let wave = (sin(t * 6 + Double(i) * 0.9) + 1) / 2
                    Capsule().fill(Brand.gold.opacity(listening ? 0.9 : 0.35)).frame(width: 3, height: 6 + (listening ? 40 * l * CGFloat(wave) : CGFloat(i % 3) * 3))
                }
            }.frame(height: 56)
        }.accessibilityHidden(true)
    }
}

/// A round action with a word under it (Play, Copy, Share, Save).
struct ActionCircle: View {
    let icon: String; let label: String; var enabled = true; let action: () -> Void
    var body: some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Image(systemName: icon).font(.title3).foregroundStyle(enabled ? Brand.gold : Brand.muted).frame(width: 56, height: 56)
                    .background(Brand.cardRaised, in: Circle()).overlay(Circle().stroke(Brand.gold.opacity(0.3), lineWidth: 1))
                Text(label).font(.footnote).foregroundStyle(Brand.ivory)
            }.frame(maxWidth: .infinity, minHeight: Space.minTouch)
        }.disabled(!enabled).opacity(enabled ? 1 : 0.5).accessibilityIdentifier("act-\(label)")
    }
}

/// A small outlined chip button.
struct ChipButton: View {
    let title: String; var icon: String? = nil; var danger = false; let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) { if let icon { Image(systemName: icon) }; Text(title).lineLimit(1) }
                .font(.subheadline.weight(.semibold)).foregroundStyle(danger ? Brand.danger : Brand.ivory)
                .padding(.horizontal, Space.m).frame(minHeight: Space.minTouch)
                .background(Capsule().stroke((danger ? Brand.danger : Brand.gold).opacity(0.5), lineWidth: 1))
        }
    }
}

enum TranslateClip {
    static func copy(_ s: String) { UIPasteboard.general.string = s }
    static func time(_ ms: Int64) -> String { let f = DateFormatter(); f.dateFormat = "h:mm a"; return f.string(from: Date(timeIntervalSince1970: Double(ms) / 1000)) }
    static var now: Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
    /// Saves an English phrase to Phrases > Saved with the shared rules.
    static func save(english: String?, chat: ChatStore) -> String {
        let r = Favourites.save(favs: chat.starred, own: chat.own, english: english)
        for p in r.favs where !chat.starred.contains(p) {
            if !PhrasebookData.all().contains(p) && !chat.own.contains(p) { chat.addOwn(p) }
            chat.toggleStar(p)
        }
        return r.message
    }
}

// MARK: - The Listening quality and Translation quality sheet (the "HQ" microphone)

/// Opened by the "HQ" microphone. Whisper (clearer listening) is Android-only: said plainly. The two quality controls do exist here.
struct ListeningSettingsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(AiSettingsStore.self) private var ai
    @State private var p = TranslatePrefs.shared
    @State private var showNotice = false; @State private var pendingHelp = false
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Space.m) {
                Text("Clearer listening is Android-only for now").font(Brand.display(26, weight: .bold)).foregroundStyle(Brand.ivory).accessibilityAddTraits(.isHeader)
                Text("Whisper clearer listening is Android-only for now. On iPhone, Speak, Talk and Type use Apple's own speech recognition, which is built in, and optionally Gemini listening with your own key.").font(.body).foregroundStyle(Brand.muted)

                BrandCard(title: "Listening") {
                    SegmentedTabs(labels: ListenChoice.Mode.allCases.map { $0.label }, selected: p.listenMode.label) { l in if let m = ListenChoice.Mode.allCases.first(where: { $0.label == l }) { p.listenMode = m } }
                    Text(ListenChoice.modeHelp(p.listenMode)).font(.footnote).foregroundStyle(Brand.muted)
                    Toggle(isOn: Binding(get: { p.geminiListening }, set: { on in if on && !p.geminiConsent { pendingHelp = false; showNotice = true } else { p.geminiListening = on } })) {
                        Text("Gemini listening (your own key)").foregroundStyle(Brand.ivory)
                    }.tint(Brand.gold).frame(minHeight: Space.minTouch)
                    if p.geminiListening && !TranslateAi.geminiReady(ai) {
                        Text("Gemini listening also needs AI switched on with a Gemini key (Menu > AI settings). Until then Apple's listening is used.").font(.footnote).foregroundStyle(Brand.danger)
                    }
                    Toggle(isOn: Binding(get: { p.helpWithGemini }, set: { on in if on && !p.geminiConsent { pendingHelp = true; showNotice = true } else { p.helpWithGemini = on } })) {
                        Text("Let Gemini help when Apple hears nothing twice").foregroundStyle(Brand.ivory)
                    }.tint(Brand.gold).frame(minHeight: Space.minTouch)
                }
                BrandCard(title: "Translation") {
                    SegmentedTabs(labels: TransMode.allCases.map { $0.label }, selected: p.transMode.label) { l in if let m = TransMode.allCases.first(where: { $0.label == l }) { p.transMode = m } }
                    Text(p.transMode.help).font(.footnote).foregroundStyle(Brand.muted)
                    if p.transMode != .offline && !TranslateAi.ready(ai) { Text("No AI key is switched on yet (Menu > AI settings), so the phone's translator is used.").font(.footnote).foregroundStyle(Brand.danger) }
                    Toggle(isOn: Binding(get: { p.hindiRoman }, set: { p.hindiRoman = $0 })) { Text("Write Hindi in Roman letters (Better translation)").foregroundStyle(Brand.ivory) }.tint(Brand.gold).frame(minHeight: Space.minTouch)
                }
                Button("Got it") { dismiss() }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("hq-close")
            }.padding(Space.xl)
        }
        .background(Brand.obsidian.ignoresSafeArea()).presentationDetents([.large])
        .alert("Gemini listening", isPresented: $showNotice) {
            Button("I understand") { p.geminiConsent = true; if pendingHelp { p.helpWithGemini = true } else { p.geminiListening = true } }
            Button("Cancel", role: .cancel) {}
        } message: { Text(GeminiListen.notice()) }
    }
}
