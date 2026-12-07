import SwiftUI
import Translation
import TravelMateCore

// Chat: WhatsApp-style bubbles (your words grey on the left, the translation gold on the right), typed or spoken, with Phrases, SOS, History and
// "End and save". Same idea as Android (ChatPage.kt).

struct ChatMsg: Identifiable, Equatable {
    let id = UUID()
    var orig: String, trans: String, roman: String?, from: String, to: String, time: Int64, badge: String?
}

/// The messages stay while you switch between Speak, Talk, Chat and Camera.
@Observable final class ChatSession {
    static let shared = ChatSession()
    var msgs: [ChatMsg] = []
}

@available(iOS 18.0, *)
struct ChatView: View {
    @Environment(ChatStore.self) private var chat
    @Environment(ConversationStore.self) private var convs
    @Environment(AiSettingsStore.self) private var ai
    @State private var prefs = TranslatePrefs.shared
    @State private var session = ChatSession.shared
    @State private var pt = PageTranslator()
    @State private var listener = Listener()
    @State private var draft = ""; @State private var busy = false; @State private var problem = ""; @State private var note = ""
    @State private var sheet: Sheet?
    @State private var ended: PastConversation?
    @FocusState private var focused: Bool

    private enum Sheet: String, Identifiable { case phrases, sos, history; var id: String { rawValue } }

    var body: some View {
        VStack(spacing: Space.s) {
            header
            messages
            if !problem.isEmpty || !listener.problem.isEmpty { Text(problem.isEmpty ? listener.problem : problem).font(.footnote).foregroundStyle(Brand.danger).padding(.horizontal, Space.screen) }
            if !note.isEmpty { Text(note).font(.footnote).foregroundStyle(Brand.muted) }
            chips
            inputBar
            actions
        }
        .padding(.bottom, Space.s)
        .translationTask(pt.bridge.configuration) { s in await pt.bridge.run(s) }
        .sheet(item: $sheet) { s in
            switch s {
            case .phrases: NavigationStack { PhrasebookView().toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Done") { sheet = nil }.accessibilityIdentifier("chat-sheet-done") } } }.preferredColorScheme(.dark)
            case .sos: SosPhrasesSheet(to: prefs.to) { sheet = nil }
            case .history: NavigationStack { ScrollView { PastConversationsCard(kind: .chat, onMessage: { note = $0 }, onSpeak: { t, c in listener.speech.speak(t, language: c) }).padding(Space.screen) }.background(Brand.obsidian.ignoresSafeArea()).navigationTitle("History").navigationBarTitleDisplayMode(.inline).toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Done") { sheet = nil } } } }.preferredColorScheme(.dark)
            }
        }
        .sheet(item: $ended) { c in SummarySheet(conv: c, ended: true, onMessage: { note = $0 }, onClose: { ended = nil }) }
    }

    private var header: some View {
        HStack(spacing: Space.xs) {
            Image(systemName: "globe").font(.title3).foregroundStyle(Brand.muted).frame(width: 32)
            LangPill(code: $prefs.from, id: "chat-from"); SwapButton { prefs.swap() }; LangPill(code: $prefs.to, id: "chat-to")
            Button { session.msgs = []; problem = ""; note = "" } label: { Image(systemName: "trash").foregroundStyle(Brand.muted).frame(width: Space.minTouch, height: Space.minTouch) }.accessibilityLabel("Clear the chat").accessibilityIdentifier("chat-trash")
        }
        .padding(Space.xs).background(Brand.card, in: RoundedRectangle(cornerRadius: 24)).overlay(RoundedRectangle(cornerRadius: 24).stroke(Brand.gold.opacity(0.2), lineWidth: 1))
        .padding(.horizontal, Space.screen)
    }

    private var messages: some View {
        ScrollViewReader { proxy in
            ScrollView {
                VStack(spacing: Space.s) {
                    if session.msgs.isEmpty {
                        VStack(spacing: 4) {
                            Text("Write a message in \(LangData.name(prefs.from)).").font(.title3.weight(.semibold)).foregroundStyle(Brand.ivory)
                            Text("You get a grey bubble with your words and a gold bubble with the \(LangData.name(prefs.to)) translation. Tap the swap arrows to write the other person's reply.").font(.subheadline).foregroundStyle(Brand.muted).multilineTextAlignment(.center)
                        }.padding(.top, 60).padding(.horizontal, Space.l)
                    }
                    ForEach(session.msgs) { m in bubbles(m).id(m.id) }
                    if busy { ProgressView().tint(Brand.gold) }
                    Color.clear.frame(height: 1).id("end")
                }.padding(.horizontal, Space.screen)
            }
            .onChange(of: session.msgs.count) { _, _ in withAnimation { proxy.scrollTo("end") } }
        }
    }

    private func bubbles(_ m: ChatMsg) -> some View {
        VStack(spacing: 6) {
            HStack {
                bubble(m.orig, "\(LangData.name(m.from)) \u{2022} \(TranslateClip.time(m.time))", gold: false) { listener.speech.speak(m.orig, language: m.from) }
                Spacer(minLength: 48)
            }
            HStack {
                Spacer(minLength: 48)
                VStack(alignment: .trailing, spacing: 2) {
                    bubble(m.trans, "\(LangData.name(m.to)) \u{2022} \(TranslateClip.time(m.time))", gold: true) { listener.speech.speak(m.trans, language: m.to) }
                    if let r = m.roman { Text(r).font(.footnote).foregroundStyle(Brand.muted) }
                    if let b = m.badge { Text(b).font(.caption).foregroundStyle(Brand.muted) }
                }
            }
        }
    }

    private func bubble(_ text: String, _ sub: String, gold: Bool, speak: @escaping () -> Void) -> some View {
        HStack(alignment: .center, spacing: Space.s) {
            VStack(alignment: .leading, spacing: 2) {
                Text(text).font(.body).foregroundStyle(gold ? Brand.ink : Brand.ivory).textSelection(.enabled)
                Text(sub).font(.caption).foregroundStyle(gold ? Brand.ink.opacity(0.7) : Brand.muted)
            }
            Button(action: speak) { Image(systemName: "speaker.wave.2.fill").foregroundStyle(gold ? Brand.ink : Brand.ivory).frame(width: Space.minTouch, height: Space.minTouch) }.accessibilityLabel("Speak")
        }
        .padding(.leading, Space.m).padding(.vertical, 4)
        .background(gold ? Brand.gold : Brand.cardRaised, in: RoundedRectangle(cornerRadius: 20))
    }

    private var chips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: Space.s) {
                ChipButton(title: "Phrases", icon: "text.bubble") { focused = false; sheet = .phrases }.accessibilityIdentifier("chat-phrases")
                ChipButton(title: "Emergency phrases", icon: "exclamationmark.triangle.fill", danger: true) { focused = false; sheet = .sos }.accessibilityIdentifier("chat-sos")
                ChipButton(title: "History", icon: "clock.arrow.circlepath") { focused = false; sheet = .history }.accessibilityIdentifier("chat-history")
                ChipButton(title: "End and save", icon: "square.and.arrow.down") { endAndSave() }.disabled(session.msgs.isEmpty).accessibilityIdentifier("chat-end")
            }.padding(.horizontal, Space.screen)
        }
    }

    private var inputBar: some View {
        HStack(spacing: Space.s) {
            HStack {
                Image(systemName: "keyboard").foregroundStyle(Brand.muted)
                TextField("Type a message...", text: $draft, axis: .vertical).lineLimit(1...3).focused($focused).foregroundStyle(Brand.ivory).submitLabel(.send).onSubmit { send() }.accessibilityIdentifier("chat-input")
            }
            .padding(.horizontal, Space.m).frame(minHeight: 52).background(Capsule().stroke(Brand.gold.opacity(0.35), lineWidth: 1))
            Button { send() } label: { Image(systemName: "paperplane.fill").font(.title3).foregroundStyle(Brand.ink).frame(width: 52, height: 52).background(Brand.goldGradient, in: Circle()) }
                .disabled(draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || busy).opacity(draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? 0.5 : 1).accessibilityLabel("Send").accessibilityIdentifier("chat-send")
        }.padding(.horizontal, Space.screen)
    }

    private var actions: some View {
        let last = session.msgs.last
        return HStack(spacing: Space.s) {
            HStack(spacing: 0) {
                Button { speakToggle() } label: {
                    VStack(spacing: 2) { Image(systemName: listener.listening ? "stop.fill" : "mic.fill").foregroundStyle(listener.listening ? Brand.danger : Brand.gold); Text(listener.listening ? "Stop" : "Speak").font(.footnote).foregroundStyle(Brand.ivory) }.frame(maxWidth: .infinity, minHeight: 56)
                }.accessibilityIdentifier("chat-speak")
                Menu {
                    Picker("Listening quality", selection: $prefs.listenMode) { ForEach(ListenChoice.Mode.allCases, id: \.self) { Text($0.label).tag($0) } }
                    Toggle("Gemini listening", isOn: Binding(get: { prefs.geminiListening && prefs.geminiConsent }, set: { prefs.geminiListening = $0 && prefs.geminiConsent }))
                    Text(prefs.geminiConsent ? "Gemini needs your key in AI settings." : "Turn on Gemini listening once from the HQ microphone at the top.")
                } label: { Image(systemName: "chevron.down").foregroundStyle(Brand.gold).frame(width: 32, height: 56) }.accessibilityLabel("Listening engine").accessibilityIdentifier("chat-engine")
            }.background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 20)).overlay(RoundedRectangle(cornerRadius: 20).stroke(Brand.gold.opacity(0.25), lineWidth: 1))
            smallAction("doc.on.doc", "Copy", enabled: last != nil) { if let l = last { TranslateClip.copy(l.trans); note = "Copied." } }
            if let l = last { ShareLink(item: l.orig + "\n" + l.trans) { smallLabel("square.and.arrow.up", "Share") } } else { smallAction("square.and.arrow.up", "Share", enabled: false) {} }
            smallAction("trash", "Clear", enabled: !session.msgs.isEmpty) { session.msgs = []; note = "" }
        }.padding(.horizontal, Space.screen)
    }

    private func smallLabel(_ icon: String, _ title: String) -> some View {
        VStack(spacing: 2) { Image(systemName: icon).foregroundStyle(Brand.gold); Text(title).font(.footnote).foregroundStyle(Brand.ivory) }
            .frame(maxWidth: .infinity, minHeight: 56).background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 20)).overlay(RoundedRectangle(cornerRadius: 20).stroke(Brand.gold.opacity(0.25), lineWidth: 1))
    }
    private func smallAction(_ icon: String, _ title: String, enabled: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { smallLabel(icon, title) }.disabled(!enabled).opacity(enabled ? 1 : 0.5).accessibilityIdentifier("chat-\(title)")
    }

    private func send(_ spoken: String? = nil) {
        let text = (spoken ?? draft).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, !busy else { return }
        focused = false; busy = true; problem = ""; note = ""
        let f = prefs.from, t = prefs.to
        let ctx = session.msgs.suffix(4).flatMap { m -> [Turn] in [Turn(who: "Me", text: m.orig)] }
        Task {
            let (r, prob) = await pt.translate(text, from: f, to: t, context: Array(ctx), ai: ai)
            busy = false
            if let r { draft = ""; session.msgs.append(ChatMsg(orig: text, trans: r.text, roman: r.romanized, from: f, to: t, time: TranslateClip.now, badge: engineBadge(r))) }
            else { problem = prob }
        }
    }

    private func speakToggle() {
        if listener.listening {
            Task { let text = await listener.stop(language: prefs.from, autoDetect: false, ai: ai); if text.isEmpty { problem = listener.problem } else { send(text) } }
        } else { focused = false; problem = ""; Task { await listener.start(language: prefs.from, ai: ai) } }
    }

    private func endAndSave() {
        let rows = session.msgs.map { ConvLine(mine: true, spoken: $0.orig, translated: $0.trans, timeMillis: $0.time) }
        guard let c = convs.add(kind: .chat, lang: prefs.to, lines: rows) else { note = "Nothing was said yet, so there is nothing to save."; return }
        session.msgs = []; ended = c
    }
}

/// SOS translation: big emergency phrases in the other language. Uses the phone's translator, so it works with no internet once the language is downloaded.
@available(iOS 18.0, *)
struct SosPhrasesSheet: View {
    let to: String; let close: () -> Void
    @State private var pt = PageTranslator()
    @State private var done: [String: String] = [:]
    @State private var shown: String?
    @State private var speech = SpeechService()
    @State private var problem = ""
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: Space.m) {
                    Text("Emergency phrases in \(LangData.name(to)). Tap one to show it very large to the person.").font(.subheadline).foregroundStyle(Brand.muted)
                    if !problem.isEmpty { Text(problem).font(.footnote).foregroundStyle(Brand.danger) }
                    ForEach(Sos.phrases(), id: \.self) { p in
                        let row = Sos.rows(done.mapValues { Optional($0) }, packReady: problem.isEmpty).first { $0.english == p }!
                        Button { shown = Sos.bigText(row) } label: {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(Sos.bigText(row)).font(.title3.weight(.bold)).foregroundStyle(Brand.ivory).multilineTextAlignment(.leading)
                                if row.translated != nil { Text(p).font(.footnote).foregroundStyle(Brand.muted) }
                            }.padding(Space.m).frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading).background(Brand.card, in: RoundedRectangle(cornerRadius: 20))
                        }.buttonStyle(.plain)
                    }
                }.padding(Space.screen)
            }
            .background(Brand.obsidian.ignoresSafeArea()).navigationTitle("Emergency phrases").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Done", action: close) } }
        }
        .preferredColorScheme(.dark)
        .translationTask(pt.bridge.configuration) { s in await pt.bridge.run(s) }
        .fullScreenCover(item: Binding(get: { shown.map { SosShown(text: $0) } }, set: { if $0 == nil { shown = nil } })) { FullScreenPhrase(text: $0.text, language: to) }
        .task {
            guard AppleLang.supported(to) else { problem = "The phone's translator does not cover \(LangData.name(to)), so the English is shown."; return }
            for p in Sos.phrases() where done[p] == nil {
                do { done[p] = try await pt.offline(p, "en", to) } catch { problem = (error as? AiError)?.message ?? "The phone could not translate. The English is shown."; break }
            }
        }
    }
    private struct SosShown: Identifiable { let text: String; var id: String { text } }
}
