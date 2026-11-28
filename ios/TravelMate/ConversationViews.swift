import SwiftUI
import Translation
import TravelMateCore

// Speak (listen to people, English text) and Talk (two-way) each keep their OWN conversation, shown as bubbles, with "End conversation",
// the summary dialog and a list of past conversations. Same idea and texts as Android (TalkHub.kt, TalkScreen.kt). On iPhone both are push to talk.

@available(iOS 18.0, *)
struct SpeakView: View {
    @Environment(ChatStore.self) private var chat
    @Environment(ConversationStore.self) private var convs
    @Environment(TalkChat.self) private var talk
    @State private var bridge = TranslateBridge()
    @State private var speech = SpeechService()
    @State private var theirs = "vi"
    @State private var problem = ""; @State private var message = ""; @State private var busy = false
    @State private var query = ""
    @State private var sessionLines: [ChatLog.Line] = []               // used only while "Do not save" is chosen, so Speak still works
    @State private var ended: PastConversation?

    private var lines: [ChatLog.Line] { chat.retentionDays > 0 ? chat.lines : sessionLines }
    private var langName: String { LangData.name(theirs) }

    var body: some View {
        let shown = Array(lines.filter { ChatLog.matches(query, $0) }.sorted { $0.time > $1.time }.prefix(40))
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                BrandCard {
                    LanguagePicker(title: "They speak", code: $theirs).tint(Brand.gold).foregroundStyle(Brand.ivory)
                    Text("Understanding \(langName) with the phone's speech service. It uses its own offline speech if the phone has it, otherwise the online service (needs internet).").font(.footnote).foregroundStyle(Brand.muted)
                    Button { toggle() } label: { Label(speech.listening ? "Listening… tap to stop" : "Start listening", systemImage: speech.listening ? "stop.fill" : "mic.fill") }
                        .buttonStyle(GoldButtonStyle()).disabled(busy)
                    if speech.listening { Text(speech.heard.isEmpty ? "Listening…" : speech.heard).font(.title3).foregroundStyle(Brand.ivory) }
                    if speech.listening { Text("● Microphone ON. Tell people you are using a translator.").font(.footnote).foregroundStyle(Brand.danger) }
                    if busy { ProgressView().tint(Brand.gold) }
                    if !problem.isEmpty || !speech.problem.isEmpty { Text(problem.isEmpty ? speech.problem : problem).font(.footnote).foregroundStyle(Brand.danger) }
                    EndConversationButton(enabled: speech.listening || !lines.isEmpty, action: endConversation)
                    if !message.isEmpty { Text(message).font(.footnote).foregroundStyle(Brand.muted) }
                }
                BrandCard(title: "This Speak conversation") {
                    if lines.isEmpty { Text(speech.listening ? "Listening… what people say will appear here in English." : "Press Start listening. What people say near you is translated here, in English.").foregroundStyle(Brand.muted) }
                    ForEach(shown) { l in ConvLineBubble(line: ConvLine(mine: false, spoken: l.big, translated: l.small, timeMillis: l.time), langName: langName) }
                }
                PastConversationsCard(kind: .speak, onMessage: { message = $0 })
                BrandCard(title: "History") {
                    if !lines.isEmpty {
                        NotesField(label: "Search the conversation", text: $query)
                        ShareLink("Export", item: ChatLog.export(lines, dateFormat: { Self.fmt("d MMM yyyy").string(from: Date(timeIntervalSince1970: Double($0) / 1000)) }, timeFormat: { Self.fmt("HH:mm").string(from: Date(timeIntervalSince1970: Double($0) / 1000)) })).foregroundStyle(Brand.gold)
                    }
                    Text("Saved on this phone: \(chat.lines.count)").foregroundStyle(Brand.ivory)
                    Button("Clear all (also past Speak and Talk conversations)") { clearAll() }.buttonStyle(NotesLinkStyle(danger: true)).disabled(lines.isEmpty && convs.all.isEmpty)
                    Picker("Delete saved text after", selection: Binding(get: { chat.retentionDays }, set: { chat.retentionDays = $0 })) {
                        Text("Do not save").tag(-1); Text("1 day").tag(1); Text("7 days").tag(7); Text("30 days").tag(30)
                    }.tint(Brand.gold).foregroundStyle(Brand.ivory)
                }
            }.padding(16)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .navigationTitle("Speak").preferredColorScheme(.dark)
        .translationTask(bridge.configuration) { session in await bridge.run(session) }
        .sheet(item: $ended) { c in SummarySheet(conv: c, ended: true, onMessage: { message = $0 }, onClose: { ended = nil }) }
    }

    private static func fmt(_ p: String) -> DateFormatter { let f = DateFormatter(); f.dateFormat = p; return f }

    private func toggle() {
        if !speech.listening { Task { await speech.start(language: theirs) } }
        else { speech.stop(); translate(speech.heard) }
    }

    private func translate(_ said: String) {
        guard !said.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { problem = "I did not hear anything. Tap again and speak a little closer."; return }
        busy = true; problem = ""
        bridge.translate([said], from: theirs, to: "en", done: { r in
            let t = r.first ?? ""; busy = false
            chat.add(mine: false, big: said, small: t)
            if chat.retentionDays <= 0 { sessionLines.append(ChatLog.Line(mine: false, big: said, small: t, time: Int64(Date().timeIntervalSince1970 * 1000))) }
        }, failed: { problem = $0; busy = false })
    }

    /// Stops listening, files the lines under Past Speak conversations and offers a summary for Notes.
    private func endConversation() {
        if speech.listening { speech.stop() }
        let rows = lines.sorted { $0.time < $1.time }.map { l in l.mine ? ConvLine(mine: true, spoken: l.small, translated: l.big, timeMillis: l.time) : ConvLine(mine: false, spoken: l.big, translated: l.small, timeMillis: l.time) }
        guard let c = convs.add(kind: .speak, lang: theirs, lines: rows) else { message = "Nothing was said yet, so there is nothing to save."; return }
        chat.clear(); sessionLines = []; ended = c
    }

    private func clearAll() { chat.clear(); sessionLines = []; convs.clearAll(); talk.clear() }
}

@available(iOS 18.0, *)
struct TalkView: View {
    @Environment(TalkChat.self) private var talk
    @Environment(ConversationStore.self) private var convs
    @State private var bridge = TranslateBridge()
    @State private var speech = SpeechService()
    @State private var mine = "en"; @State private var theirs = "vi"
    @State private var turn: Bool?                                   // true: I am speaking, false: they are
    @State private var problem = ""; @State private var message = ""; @State private var busy = false; @State private var shown: String?
    @State private var ended: PastConversation?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                BrandCard {
                    LanguagePicker(title: "I speak", code: $mine).tint(Brand.gold).foregroundStyle(Brand.ivory)
                    LanguagePicker(title: "They speak", code: $theirs).tint(Brand.gold).foregroundStyle(Brand.ivory)
                }
                BrandCard(title: "Tap, speak, tap again") {
                    Button { toggle(true) } label: { Label(turn == true ? "Stop and translate" : "I speak (\(LangData.name(mine)))", systemImage: turn == true ? "stop.circle.fill" : "mic.fill") }
                        .buttonStyle(GoldButtonStyle()).disabled(turn == false || busy).opacity(turn == false || busy ? 0.45 : 1)
                    Button { toggle(false) } label: { Label(turn == false ? "Stop and translate" : "They speak (\(LangData.name(theirs)))", systemImage: turn == false ? "stop.circle.fill" : "mic") }
                        .buttonStyle(.bordered).tint(Brand.gold).frame(maxWidth: .infinity).disabled(turn == true || busy)
                    if speech.listening { Text(speech.heard.isEmpty ? "Listening…" : speech.heard).font(.title3).foregroundStyle(Brand.ivory) }
                    if busy { ProgressView().tint(Brand.gold) }
                    if !problem.isEmpty || !speech.problem.isEmpty { Text(problem.isEmpty ? speech.problem : problem).font(.footnote).foregroundStyle(Brand.danger) }
                    Text("The microphone is on only between the two taps.").font(.footnote).foregroundStyle(Brand.muted)
                    EndConversationButton(enabled: !busy && !talk.lines.isEmpty, action: endConversation)
                    if !message.isEmpty { Text(message).font(.footnote).foregroundStyle(Brand.muted) }
                }
                BrandCard(title: "This Talk conversation") {
                    if talk.lines.isEmpty { Text("Nothing yet. Tap a button above and speak.").foregroundStyle(Brand.muted) }
                    ForEach(Array(talk.lines.reversed())) { l in
                        bubble(l)
                            .onTapGesture { shown = l.mine ? l.translated : l.translated.isEmpty ? l.spoken : l.translated }
                    }
                }
                PastConversationsCard(kind: .talk, onMessage: { message = $0 }, onSpeak: { t, code in speech.speak(t, language: code) })
            }.padding(16)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .navigationTitle("Talk").preferredColorScheme(.dark)
        .translationTask(bridge.configuration) { session in await bridge.run(session) }
        .sheet(item: $ended) { c in SummarySheet(conv: c, ended: true, onMessage: { message = $0 }, onClose: { ended = nil }) }
        .fullScreenCover(item: Binding(get: { shown.map { ShownLine(text: $0) } }, set: { if $0 == nil { shown = nil } })) { FullScreenPhrase(text: $0.text, language: turn == false ? mine : theirs) }
    }

    private struct ShownLine: Identifiable { let text: String; var id: String { text } }

    @ViewBuilder private func bubble(_ l: ConvLine) -> some View {
        if l.mine { ConvLineBubble(line: l, langName: LangData.name(theirs), onSpeak: { speech.speak(l.translated, language: theirs) }) }
        else { ConvLineBubble(line: l, langName: LangData.name(theirs)) }
    }

    private func toggle(_ iSpeak: Bool) {
        if turn == nil { turn = iSpeak; Task { await speech.start(language: iSpeak ? mine : theirs); if !speech.listening { turn = nil } } }
        else { speech.stop(); let said = speech.heard; let wasMine = turn == true; turn = nil; translate(said, mineSpoke: wasMine) }
    }

    private func translate(_ said: String, mineSpoke: Bool) {
        guard !said.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { problem = "I did not hear anything. Tap again and speak a little closer."; return }
        busy = true; problem = ""
        let from = mineSpoke ? mine : theirs, to = mineSpoke ? theirs : mine
        bridge.translate([said], from: from, to: to, done: { r in
            let t = r.first ?? ""; busy = false
            talk.add(ConvLine(mine: mineSpoke, spoken: said, translated: t, timeMillis: Int64(Date().timeIntervalSince1970 * 1000)))
            if mineSpoke { speech.speak(t, language: to); shown = t } else { shown = t }
        }, failed: { problem = $0; busy = false })
    }

    /// Files the lines under Past Talk conversations and offers a summary for Notes. The live list is cleared.
    private func endConversation() {
        if speech.listening { speech.stop(); turn = nil }
        guard let c = convs.add(kind: .talk, lang: theirs, lines: talk.lines) else { message = "Nothing was said yet, so there is nothing to save."; return }
        talk.clear(); ended = c
    }
}
