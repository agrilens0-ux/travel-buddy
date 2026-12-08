import SwiftUI
import Translation
import AVFoundation
import TravelMateCore

// Speak (listen to a person, show and say the translation) and Talk (two people, two microphones). Same idea and texts as Android
// (TalkHub.kt, TalkPage.kt). On iPhone both listen one phrase per tap: tap, speak, tap again.

/// The raised dark-bronze panel the Translate pages sit in.
struct HeroPanel<Content: View>: View {
    @ViewBuilder var content: () -> Content
    var body: some View {
        VStack(spacing: Space.m) { content() }
            .padding(Space.l).frame(maxWidth: .infinity)
            .background(Brand.heroGradient, in: RoundedRectangle(cornerRadius: 28))
            .overlay(RoundedRectangle(cornerRadius: 28).stroke(Brand.gold.opacity(0.35), lineWidth: 1))
    }
}

@available(iOS 18.0, *)
struct SpeakView: View {
    @Environment(ChatStore.self) private var chat
    @Environment(ConversationStore.self) private var convs
    @Environment(TalkChat.self) private var talk
    @Environment(AiSettingsStore.self) private var ai
    @State private var prefs = TranslatePrefs.shared
    @State private var pt = PageTranslator()
    @State private var listener = Listener()
    @State private var orig = ""; @State private var trans = ""; @State private var partialTrans = ""; @State private var lastPartial = ""
    @State private var badge: String?; @State private var problem = ""; @State private var message = ""; @State private var busy = false
    @State private var partialTask: Task<Void, Never>?
    @State private var detectedName: String?; @State private var shownFrom = "en"; @State private var shownTo = "hi"
    @State private var showSettings = false; @State private var big = false
    @State private var query = ""
    @State private var sessionLines: [ChatLog.Line] = []
    @State private var ended: PastConversation?
    @State private var confirmClear = false

    private var lines: [ChatLog.Line] { chat.retentionDays > 0 ? chat.lines : sessionLines }
    private var steps: [ListenChoice.Step] { listener.plan(language: prefs.from, ai: ai) }

    var body: some View {
        let ad = AutoDetect.state(toggleOn: prefs.autoDetect, steps: steps)
        let shown = LiveText.merge(finalOriginal: orig, finalTranslated: trans, partialOriginal: listener.listening ? listener.heard : "", partialTranslated: partialTrans)
        let list = Array(lines.filter { ChatLog.matches(query, $0) }.sorted { $0.time > $1.time }.prefix(40))
        ScrollView {
            VStack(alignment: .leading, spacing: Space.between) {
                HeroPanel {
                    HStack(spacing: 6) {
                        Circle().fill(listener.listening ? Color.green : Brand.muted).frame(width: 10, height: 10)
                        Text(listener.listening ? "Listening..." : busy ? "Translating..." : "Ready").font(.subheadline.weight(.semibold)).foregroundStyle(listener.listening ? Color.green : Brand.muted)
                    }.accessibilityIdentifier("speak-status")
                    HStack(spacing: 0) {
                        WaveBars(listening: listener.listening, level: { listener.level })
                        Button { toggle(ad) } label: { MicOrb(listening: listener.listening, size: 112, level: { listener.level }) }
                            .frame(width: 150, height: 150).accessibilityLabel(listener.listening ? "Stop and translate" : "Tap to speak").accessibilityIdentifier("speak-orb")
                        WaveBars(listening: listener.listening, level: { listener.level })
                    }
                    VStack(spacing: 2) {
                        Text(listener.listening ? "Tap to stop" : "Tap to Speak").font(.title3.weight(.semibold)).foregroundStyle(Brand.ivory)
                        Text(listener.listening ? "Microphone ON. Tell people you are using a translator." : (ad == .active ? "Speak in any language" : "Speak in \(LangData.name(prefs.from))")).font(.footnote).foregroundStyle(listener.listening ? Brand.danger : Brand.muted).multilineTextAlignment(.center)
                        if !listener.engineLine.isEmpty && listener.listening { Text(listener.engineLine).font(.footnote).foregroundStyle(Brand.muted).multilineTextAlignment(.center) }
                    }
                    HStack(spacing: Space.xs) {
                        LangPill(code: $prefs.from, id: "speak-from"); SwapButton { prefs.swap(); orig = ""; trans = ""; partialTrans = "" }; LangPill(code: $prefs.to, id: "speak-to")
                    }
                    translationCard(shown)
                    HStack(spacing: Space.s) {
                        ActionCircle(icon: "speaker.wave.2.fill", label: "Play", enabled: !trans.isEmpty) { listener.speech.speak(trans, language: shownTo) }
                        ActionCircle(icon: "doc.on.doc", label: "Copy", enabled: !trans.isEmpty) { TranslateClip.copy(trans); message = "Copied." }
                        if trans.isEmpty { ActionCircle(icon: "square.and.arrow.up", label: "Share", enabled: false) {} }
                        else { ShareLink(item: orig + "\n" + trans) { shareLabel } }
                        ActionCircle(icon: "bookmark", label: "Save", enabled: !trans.isEmpty) { savePhrase() }
                    }
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: Space.s) {
                            ChipButton(title: "Slow voice", icon: "tortoise") { listener.speech.speak(trans, language: shownTo, slow: true) }.disabled(trans.isEmpty)
                            ChipButton(title: "Read aloud", icon: "arrow.up.left.and.arrow.down.right") { big = true }.disabled(trans.isEmpty)
                            if let u = URL(string: GoogleTranslateLink.web(from: shownFrom, to: shownTo, text: orig)), !orig.isEmpty, NetState.shared.up { Link(destination: u) { Text("Open in Google Translate").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).padding(.horizontal, Space.m).frame(minHeight: Space.minTouch).background(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1)) } }
                        }
                    }
                    autoDetectRow(ad)
                    if let b = badge { Text(b).font(.footnote).foregroundStyle(Brand.muted) }
                    let note = problem.isEmpty ? listener.problem : problem
                    if !note.isEmpty { Text(note).font(.footnote).foregroundStyle(Brand.danger).multilineTextAlignment(.center) }
                    if !message.isEmpty { Text(message).font(.footnote).foregroundStyle(Brand.muted) }
                    Text("iOS asks you to download a language the first time you translate into it. After that it works offline. Listening is one phrase per tap on iPhone.").font(.caption).foregroundStyle(Brand.muted).multilineTextAlignment(.center)
                }
                BrandCard(title: "This Speak conversation") {
                    if lines.isEmpty { Text("Press the microphone. What people say near you is translated here.").foregroundStyle(Brand.muted) }
                    ForEach(list) { l in ConvLineBubble(line: ConvLine(mine: false, spoken: l.big, translated: l.small, timeMillis: l.time), langName: LangData.name(prefs.to)) }
                    EndConversationButton(enabled: listener.listening || !lines.isEmpty, action: endConversation)
                }
                PastConversationsCard(kind: .speak, onMessage: { message = $0 })
                BrandCard(title: "History") {
                    if !lines.isEmpty {
                        NotesField(label: "Search the conversation", text: $query)
                        ShareLink("Export", item: ChatLog.export(lines, dateFormat: { Self.fmt("d MMM yyyy").string(from: Date(timeIntervalSince1970: Double($0) / 1000)) }, timeFormat: { Self.fmt("HH:mm").string(from: Date(timeIntervalSince1970: Double($0) / 1000)) })).foregroundStyle(Brand.gold)
                    }
                    Text("Saved on this phone: \(chat.lines.count)").foregroundStyle(Brand.ivory)
                    Button("Clear all (also past Speak, Talk and Type conversations)") { confirmClear = true }.buttonStyle(NotesLinkStyle(danger: true)).disabled(lines.isEmpty && convs.all.isEmpty)
                    Picker("Delete saved text after", selection: Binding(get: { chat.retentionDays }, set: { chat.retentionDays = $0 })) {
                        Text("Do not save").tag(-1); Text("1 day").tag(1); Text("7 days").tag(7); Text("30 days").tag(30)
                    }.tint(Brand.gold).foregroundStyle(Brand.ivory)
                }
            }.padding(Space.screen)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .translationTask(pt.bridge.configuration) { session in await pt.bridge.run(session) }
        .onChange(of: listener.heard) { _, v in schedulePartial(v) }
        .sheet(isPresented: $showSettings) { ListeningSettingsSheet() }
        .confirmationDialog("Clear all history?", isPresented: $confirmClear, titleVisibility: .visible) {
            Button("Delete everything", role: .destructive) { chat.clear(); sessionLines = []; convs.clearAll(); talk.clear() }
            Button("Keep it", role: .cancel) {}
        } message: { Text("This clears the saved history of Speak, Talk and Type.") }
        .sheet(item: $ended) { c in SummarySheet(conv: c, ended: true, onMessage: { message = $0 }, onClose: { ended = nil }) }
        .fullScreenCover(isPresented: $big) { FullScreenPhrase(text: trans, language: shownTo) }
    }

    private var shareLabel: some View {
        VStack(spacing: 4) {
            Image(systemName: "square.and.arrow.up").font(.title3).foregroundStyle(Brand.gold).frame(width: 56, height: 56).background(Brand.cardRaised, in: Circle()).overlay(Circle().stroke(Brand.gold.opacity(0.3), lineWidth: 1))
            Text("Share").font(.footnote).foregroundStyle(Brand.ivory)
        }.frame(maxWidth: .infinity, minHeight: Space.minTouch)
    }

    private func translationCard(_ shown: LiveText.Shown?) -> some View {
        HStack(alignment: .top, spacing: Space.m) {
            Image(systemName: "speaker.wave.2.fill").foregroundStyle(Brand.muted).padding(.top, 2)
            VStack(alignment: .leading, spacing: 4) {
                if let s = shown {
                    if !s.original.isEmpty { Text(s.original).font(.footnote).foregroundStyle(Brand.muted) }
                    Text(s.translated.isEmpty ? (s.live ? "..." : "") : s.translated).font(.title3.weight(.semibold)).foregroundStyle(s.live ? Brand.muted : Brand.ivory)
                } else { Text("Your translation will appear here").font(.title3).foregroundStyle(Brand.muted) }
                if let d = detectedName { Text("Detected: \(d)").font(.footnote).foregroundStyle(Brand.gold) }
            }
            Spacer(minLength: 0)
        }
        .padding(Space.m).frame(maxWidth: .infinity, minHeight: 72, alignment: .leading).background(Brand.card, in: RoundedRectangle(cornerRadius: 20)).accessibilityIdentifier("speak-translation")
    }

    private func autoDetectRow(_ ad: AutoDetect.State) -> some View {
        VStack(spacing: Space.xs) {
            Toggle(isOn: $prefs.autoDetect) { Label("Auto Detect Language", systemImage: "bolt.fill").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory) }
                .tint(Brand.gold).padding(.horizontal, Space.m).frame(minHeight: Space.minTouch + 8)
                .background(Capsule().stroke(Brand.gold.opacity(0.4), lineWidth: 1)).accessibilityIdentifier("auto-detect")
            if prefs.autoDetect {
                Text(ad == .needsEngine ? AutoDetect.needsEngineTextIphone : AutoDetect.hint(ad, detectedName: detectedName)).font(.footnote).foregroundStyle(ad == .needsEngine ? Brand.danger : Brand.muted).multilineTextAlignment(.center)
                if ad == .needsEngine { Button("Choose Gemini listening") { showSettings = true }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("choose-gemini") }
            }
        }
    }

    private static func fmt(_ p: String) -> DateFormatter { let f = DateFormatter(); f.dateFormat = p; return f }

    private func toggle(_ ad: AutoDetect.State) {
        if listener.listening { Task { await finish(ad) } }
        else { Task { orig = ""; trans = ""; partialTrans = ""; lastPartial = ""; problem = ""; message = ""; badge = nil; detectedName = nil; await listener.start(language: prefs.from, ai: ai); problem = listener.problem } }
    }

    /// While words come in, the live line is translated again after a short pause, only when it really changed (the phone's translator only).
    private func schedulePartial(_ v: String) {
        partialTask?.cancel()
        guard listener.listening else { return }
        let f = prefs.from, t = prefs.to
        partialTask = Task {
            try? await Task.sleep(nanoseconds: UInt64(LiveText.debounceMs) * 1_000_000)
            guard !Task.isCancelled, LiveText.shouldTranslate(partial: v, lastTranslated: lastPartial) else { return }
            lastPartial = v
            let r = await pt.translate(v, from: f, to: t, ai: ai, forceOffline: true)
            if !Task.isCancelled, let x = r.0 { partialTrans = x.text }
        }
    }

    private func finish(_ ad: AutoDetect.State) async {
        partialTask?.cancel()
        let text = await listener.stop(language: prefs.from, autoDetect: ad == .active, ai: ai)
        partialTrans = ""
        guard !text.isEmpty else { problem = listener.problem; return }
        orig = text; busy = true; problem = ""
        let det = ad == .active ? listener.detected : nil
        detectedName = det.map { LangData.name($0) }
        let (src, dst) = AutoDetect.direction(detected: det, from: prefs.from, to: prefs.to)
        shownFrom = src; shownTo = dst
        let (r, prob) = await pt.translate(text, from: src, to: dst, ai: ai)
        busy = false
        if let r {
            trans = r.text; badge = engineBadge(r)
            chat.add(mine: false, big: text, small: r.text)
            if chat.retentionDays <= 0 { sessionLines.append(ChatLog.Line(mine: false, big: text, small: r.text, time: TranslateClip.now)) }
            listener.speech.speak(r.text, language: dst)
        } else { problem = prob }
    }

    private func savePhrase() { message = TranslateClip.save(english: Favourites.englishSide(original: orig, translated: trans, from: shownFrom, to: shownTo), chat: chat) }

    private func endConversation() {
        if listener.listening { listener.cancel() }
        let rows = lines.sorted { $0.time < $1.time }.map { ConvLine(mine: false, spoken: $0.big, translated: $0.small, timeMillis: $0.time) }
        guard let c = convs.add(kind: .speak, lang: prefs.from, lines: rows) else { message = "Nothing was said yet, so there is nothing to save."; return }
        chat.clear(); sessionLines = []; orig = ""; trans = ""; ended = c
    }
}

// MARK: - Talk

/// One live two-person conversation: who is speaking, the translator and the listener. Shared by the Talk page and its full-screen mode.
@available(iOS 18.0, *)
@MainActor @Observable
final class TalkModel {
    let listener = Listener()
    let pt = PageTranslator()
    var turn: Bool?                      // true: I am speaking, false: the other person
    var problem = ""; var busy = false
    var last: ConvLine?

    func toggle(_ iSpeak: Bool, ai: AiSettingsStore, talk: TalkChat) async {
        let p = TranslatePrefs.shared
        if turn == nil {
            turn = iSpeak; problem = ""
            await listener.start(language: iSpeak ? p.from : p.to, ai: ai)
            if !listener.listening { problem = listener.problem; turn = nil }
        } else if turn == iSpeak {
            turn = nil
            let from = iSpeak ? p.from : p.to, to = iSpeak ? p.to : p.from
            let said = await listener.stop(language: from, autoDetect: false, ai: ai)
            guard !said.isEmpty else { problem = listener.problem; return }
            busy = true
            let ctx = talk.lines.suffix(4).map { Turn(who: $0.mine ? "Me" : "Them", text: $0.spoken) }
            let (r, prob) = await pt.translate(said, from: from, to: to, context: Array(ctx), ai: ai)
            busy = false
            if let r { let l = ConvLine(mine: iSpeak, spoken: said, translated: r.text, timeMillis: TranslateClip.now); talk.add(l); last = l; listener.speech.speak(r.text, language: to) }
            else { problem = prob }
        }
    }
}

@available(iOS 18.0, *)
struct TalkOrbs: View {
    let model: TalkModel; let talk: TalkChat
    @Environment(AiSettingsStore.self) private var ai
    @State private var prefs = TranslatePrefs.shared
    var size: CGFloat = 96
    var body: some View {
        HStack(alignment: .top, spacing: 0) {
            side(true)
            SwapButton { prefs.swap() }.padding(.top, size * 0.4)
            side(false)
        }
    }
    private func side(_ me: Bool) -> some View {
        VStack(spacing: Space.xs) {
            Button { Task { await model.toggle(me, ai: ai, talk: talk) } } label: { MicOrb(listening: model.turn == me && model.listener.listening, gold: me, size: size, level: { model.listener.level }) }
                .disabled(model.busy || (model.turn != nil && model.turn != me)).opacity(model.turn != nil && model.turn != me ? 0.4 : 1)
                .frame(width: size * 1.5, height: size * 1.5).accessibilityLabel(me ? "You speak" : "Other person speaks").accessibilityIdentifier(me ? "talk-orb-me" : "talk-orb-them")
            LangPill(code: me ? $prefs.from : $prefs.to, id: me ? "talk-from" : "talk-to")
            Text(me ? "(You)" : "(Them)").font(.footnote).foregroundStyle(Brand.muted)
        }.frame(maxWidth: .infinity)
    }
}

@available(iOS 18.0, *)
struct TalkView: View {
    @Environment(TalkChat.self) private var talk
    @Environment(ConversationStore.self) private var convs
    @Environment(AiSettingsStore.self) private var ai
    @State private var prefs = TranslatePrefs.shared
    @State private var model = TalkModel()
    @State private var message = ""; @State private var ended: PastConversation?; @State private var full = false; @State private var shown: String?

    private func canSpeak(_ c: String) -> Bool { AVSpeechSynthesisVoice(language: AppleLang.locale(c)) != nil }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Space.between) {
                HeroPanel {
                    HStack(spacing: Space.s) { Image(systemName: "person.2.fill").foregroundStyle(Brand.gold); Text("Talk to someone").font(Brand.display(26, weight: .bold)).foregroundStyle(Brand.ivory) }
                    Text("Tap a mic and speak, the translation is shown and spoken").font(.subheadline).foregroundStyle(Brand.ivory).multilineTextAlignment(.center)
                    TalkOrbs(model: model, talk: talk)
                    VStack(alignment: .leading, spacing: Space.s) {
                        check("Translation as you speak", "Tap, speak, tap again. The words are written down and translated.")
                        check("Spoken translation", canSpeak(prefs.from) && canSpeak(prefs.to) ? "This phone can speak \(LangData.name(prefs.from)) and \(LangData.name(prefs.to))." : "This phone has no voice for one of these languages: the translation is shown only. Add one in iOS Settings > Accessibility > Spoken Content.")
                        check(LanguageCount.lineIphone(AppleLang.codes.count), "Apple's translator covers these. Some languages Android has, such as Bengali or Tamil, are not in it.")
                    }.padding(Space.m).background(RoundedRectangle(cornerRadius: 20).stroke(Brand.gold.opacity(0.25), lineWidth: 1))
                    if model.listener.listening { Text(model.listener.heard.isEmpty ? "Listening..." : model.listener.heard).font(.title3).foregroundStyle(Brand.ivory).multilineTextAlignment(.center) }
                    if model.busy { ProgressView().tint(Brand.gold) }
                    let note = model.problem.isEmpty ? model.listener.problem : model.problem
                    if !note.isEmpty && !model.listener.listening { Text(note).font(.footnote).foregroundStyle(Brand.danger).multilineTextAlignment(.center) }
                    Button { full = true } label: { Label("Start Conversation", systemImage: "play.fill") }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("talk-start")
                }
                BrandCard(title: "This Talk conversation") {
                    if talk.lines.isEmpty { Text("Nothing yet. Tap a microphone above and speak.").foregroundStyle(Brand.muted) }
                    ForEach(Array(talk.lines.reversed())) { l in
                        ConvLineBubble(line: l, langName: LangData.name(prefs.to), onSpeak: { model.listener.speech.speak(l.translated, language: l.mine ? prefs.to : prefs.from) })
                            .onTapGesture { shown = l.translated.isEmpty ? l.spoken : l.translated }
                    }
                    EndConversationButton(enabled: !model.busy && !talk.lines.isEmpty, action: endConversation)
                    if !message.isEmpty { Text(message).font(.footnote).foregroundStyle(Brand.muted) }
                }
                PastConversationsCard(kind: .talk, onMessage: { message = $0 }, onSpeak: { t, code in model.listener.speech.speak(t, language: code) })
            }.padding(Space.screen)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .translationTask(model.pt.bridge.configuration) { session in await model.pt.bridge.run(session) }
        .sheet(item: $ended) { c in SummarySheet(conv: c, ended: true, onMessage: { message = $0 }, onClose: { ended = nil }) }
        .fullScreenCover(isPresented: $full) { TalkFullScreen(model: model, talk: talk) }
        .fullScreenCover(item: Binding(get: { shown.map { ShownLine(text: $0) } }, set: { if $0 == nil { shown = nil } })) { FullScreenPhrase(text: $0.text, language: prefs.to) }
    }

    private struct ShownLine: Identifiable { let text: String; var id: String { text } }

    private func check(_ title: String, _ sub: String) -> some View {
        HStack(alignment: .top, spacing: Space.s) {
            Image(systemName: "checkmark.circle.fill").foregroundStyle(Brand.gold).font(.title3)
            VStack(alignment: .leading, spacing: 2) { Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory); Text(sub).font(.footnote).foregroundStyle(Brand.muted) }
        }
    }

    private func endConversation() {
        if model.listener.listening { model.listener.cancel(); model.turn = nil }
        guard let c = convs.add(kind: .talk, lang: prefs.to, lines: talk.lines) else { message = "Nothing was said yet, so there is nothing to save."; return }
        talk.clear(); model.last = nil; ended = c
    }
}

/// Full-screen conversation mode: the last translation very large for holding the phone up, and the two microphones.
@available(iOS 18.0, *)
struct TalkFullScreen: View {
    let model: TalkModel; let talk: TalkChat
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        VStack(spacing: Space.l) {
            HStack { Spacer(); Button { dismiss() } label: { Image(systemName: "xmark.circle.fill").font(.title).foregroundStyle(Brand.muted).frame(width: Space.minTouch, height: Space.minTouch) }.accessibilityLabel("Close").accessibilityIdentifier("talk-close") }
            Spacer(minLength: 0)
            if model.listener.listening { Text(model.listener.heard.isEmpty ? "Listening..." : model.listener.heard).font(.title2).foregroundStyle(Brand.ivory).multilineTextAlignment(.center) }
            else if let l = model.last {
                Text(l.spoken).font(.callout).foregroundStyle(Brand.muted).multilineTextAlignment(.center)
                Text(l.translated).font(.system(size: 44, weight: .bold)).foregroundStyle(Brand.ivory).multilineTextAlignment(.center).minimumScaleFactor(0.4)
            } else { Text("Tap a microphone and speak").font(.title2).foregroundStyle(Brand.muted) }
            if model.busy { ProgressView().tint(Brand.gold) }
            if !model.problem.isEmpty { Text(model.problem).font(.footnote).foregroundStyle(Brand.danger).multilineTextAlignment(.center) }
            Spacer(minLength: 0)
            TalkOrbs(model: model, talk: talk, size: 104)
        }
        .padding(Space.screen).frame(maxWidth: .infinity, maxHeight: .infinity).background(Brand.obsidian.ignoresSafeArea()).preferredColorScheme(.dark)
    }
}
