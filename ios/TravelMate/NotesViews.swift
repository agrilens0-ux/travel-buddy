import SwiftUI
import TravelMateCore

// Notes screen, conversation bubbles, the summary dialog and the "Past conversations" lists. Same texts as Android (NotesScreen.kt, ConversationEnd.kt).

enum NotesFmt {
    /// Like Android's DateFormat MEDIUM date with SHORT time.
    static func dateTime(_ ms: Int64) -> String {
        let f = DateFormatter(); f.dateStyle = .medium; f.timeStyle = .short
        return f.string(from: Date(timeIntervalSince1970: Double(ms) / 1000))
    }
    static func time(_ ms: Int64) -> String {
        let f = DateFormatter(); f.dateStyle = .none; f.timeStyle = .short
        return f.string(from: Date(timeIntervalSince1970: Double(ms) / 1000))
    }
    static func lines(_ n: Int) -> String { "\(n) line\(n == 1 ? "" : "s")" }
}

/// A small gold text button (Android's TextButton).
struct NotesLinkStyle: ButtonStyle {
    var danger = false
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.font(.subheadline.weight(.semibold)).foregroundStyle(danger ? Brand.danger : Brand.gold).padding(.vertical, 6).padding(.trailing, 6)
            .opacity(configuration.isPressed ? 0.6 : 1)
    }
}

/// A text box in the dark card style.
struct NotesField: View {
    let label: String; @Binding var text: String; var lines = 1
    var body: some View {
        Group {
            if lines > 1 { TextField(label, text: $text, axis: .vertical).lineLimit(lines...(lines + 8)) } else { TextField(label, text: $text) }
        }
        .textFieldStyle(.plain).foregroundStyle(Brand.ivory).padding(12)
        .background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Brand.gold.opacity(0.16), lineWidth: 1))
    }
}

/// One chat bubble of a conversation line: the translation big, the original words small.
struct ConvLineBubble: View {
    let line: ConvLine; let langName: String; var onSpeak: (() -> Void)? = nil
    var body: some View {
        let big = line.translated.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? line.spoken : line.translated
        HStack {
            if line.mine { Spacer(minLength: 40) }
            VStack(alignment: .leading, spacing: 4) {
                Text(big).font(.headline).foregroundStyle(Brand.ivory)
                if !line.spoken.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && line.spoken != big { Text(line.spoken).font(.footnote).foregroundStyle(Brand.muted) }
                HStack {
                    Text(line.mine ? "You · \(NotesFmt.time(line.timeMillis))" : "Them · \(NotesFmt.time(line.timeMillis)) · \(langName)").font(.caption2).foregroundStyle(Brand.muted)
                    if let onSpeak { Button(action: onSpeak) { Image(systemName: "speaker.wave.2") }.buttonStyle(NotesLinkStyle()).accessibilityLabel("Speak again") }
                }
            }
            .padding(.horizontal, 14).padding(.vertical, 10)
            .background(line.mine ? Brand.gold.opacity(0.22) : Brand.cardRaised, in: UnevenRoundedRectangle(topLeadingRadius: 20, bottomLeadingRadius: line.mine ? 20 : 4, bottomTrailingRadius: line.mine ? 4 : 20, topTrailingRadius: 20))
            if !line.mine { Spacer(minLength: 40) }
        }
    }
}

/// The "End conversation" button, shown while a conversation has lines or the microphone is on.
struct EndConversationButton: View {
    let enabled: Bool; let action: () -> Void
    var body: some View {
        Button("End conversation", action: action).buttonStyle(GoldButtonStyle()).disabled(!enabled).opacity(enabled ? 1 : 0.45)
    }
}

/// Shown after "End conversation" (and when you open a past one): save a summary to Notes. The plain summary needs no internet and sends nothing anywhere.
/// The AI summary is offered only if the AI is on and a key is saved, and first shows exactly what will be sent.
struct SummarySheet: View {
    let conv: PastConversation; let ended: Bool; let onMessage: (String) -> Void; let onClose: () -> Void
    @Environment(NotesStore.self) private var notes
    @Environment(AiSettingsStore.self) private var ai
    @Environment(AiGatewayBox.self) private var box
    @State private var stage = 0                        // 0 choose, 1 confirm AI, 2 AI result
    @State private var sending = false
    @State private var result = ""
    @State private var status = ""

    private var langName: String { LangData.name(conv.lang) }
    private var aiReady: Bool { ai.enabled && ai.hasKey() }
    private var sent: Scrubber.Result { Scrubber.scrub(ConvSummary.aiText(conv)) }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    if stage == 0 {
                        if ended { Text("\(NotesFmt.lines(conv.lines.count)) kept under Past conversations on this phone.").foregroundStyle(Brand.ivory) }
                        Text("A plain summary has the date, the languages, the number of lines and the translated lines. It is made on this phone and sends nothing anywhere.").font(.footnote).foregroundStyle(Brand.muted)
                        if aiReady { Text("Or let your AI service write a short summary. That sends the English text of this conversation to \(ai.provider.label).").font(.footnote).foregroundStyle(Brand.muted) }
                    } else if stage == 1 {
                        Text("This will be sent to \(ai.provider.label) (personal details removed automatically):").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                        Text(sent.text).foregroundStyle(Brand.ivory)
                        if !sent.removed.isEmpty { Text("Removed: \(sent.removed.joined(separator: ", "))").font(.footnote).foregroundStyle(Brand.danger) }
                        Text("Never any audio. Up to \(AiGateway.effectiveMax(.insight, requested: ConvSummary.aiMaxTokens, economy: ai.economy)) tokens of answer.").font(.footnote).foregroundStyle(Brand.muted)
                    } else {
                        Text(result).foregroundStyle(Brand.ivory).textSelection(.enabled)
                        Text("An AI wrote this from machine translations. It can be wrong.").font(.footnote).foregroundStyle(Brand.muted)
                    }
                    if !status.isEmpty { Text(status).foregroundStyle(sending ? Brand.ivory : Brand.danger) }
                    VStack(spacing: 8) {
                        if stage == 0 {
                            Button("Save summary to Notes") { save(nil) }.buttonStyle(GoldButtonStyle())
                            if aiReady && !conv.lines.isEmpty { Button("AI summary…") { stage = 1 }.buttonStyle(NotesLinkStyle()) }
                            Button(ended ? "No thanks" : "Cancel") { onClose() }.buttonStyle(NotesLinkStyle())
                        } else if stage == 1 {
                            Button(sending ? "Working…" : "Send and summarise") { summarise() }.buttonStyle(GoldButtonStyle()).disabled(sending)
                            Button("Back") { stage = 0; status = "" }.buttonStyle(NotesLinkStyle()).disabled(sending)
                        } else {
                            Button("Save to Notes") { save(result) }.buttonStyle(GoldButtonStyle())
                            Button("Back") { stage = 0; status = "" }.buttonStyle(NotesLinkStyle())
                        }
                    }.frame(maxWidth: .infinity).padding(.top, 8)
                }.padding(16).frame(maxWidth: .infinity, alignment: .leading)
            }
            .background(Brand.obsidian.ignoresSafeArea())
            .navigationTitle(ended ? "Conversation ended" : "Save a summary").navigationBarTitleDisplayMode(.inline)
        }
        .preferredColorScheme(.dark).interactiveDismissDisabled(sending)
    }

    private func save(_ aiSummary: String?) {
        let d: (Int64) -> String = { NotesFmt.dateTime($0) }
        notes.add(title: ConvSummary.title(kind: conv.kind, langName: langName, endedAt: conv.endedAt, fmt: d),
                  body: ConvSummary.noteBody(conv, langName: langName, fmt: d, aiSummary: aiSummary), kind: conv.kind == .speak ? .speak : .talk)
        onMessage("Saved to Notes (Menu > Notes).")
        onClose()
    }

    private func summarise() {
        sending = true; status = "Asking \(ai.provider.label)…"
        let text = sent.text
        Task {
            do {
                let r = try await box.service.ask(.insight, system: ConvSummary.aiSystem, user: text, maxTokens: ConvSummary.aiMaxTokens, effort: .low)
                if r.refused || r.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { status = "The service declined to answer. You can still save the plain summary." }
                else { result = r.text.trimmingCharacters(in: .whitespacesAndNewlines); status = ""; stage = 2 }
            } catch let e as AiError { status = e.message } catch { status = "Something went wrong." }
            sending = false
        }
    }
}

/// The list of finished conversations for one tab (Speak or Talk), each opening into its bubbles, with delete and "Save summary".
struct PastConversationsCard: View {
    let kind: ConvKind; let onMessage: (String) -> Void; var onSpeak: ((String, String) -> Void)? = nil
    @Environment(ConversationStore.self) private var convs
    @State private var open: Int64?
    @State private var summarise: PastConversation?

    var body: some View {
        let list = convs.list(kind)
        BrandCard(title: kind == .speak ? "Past Speak conversations" : kind == .talk ? "Past Talk conversations" : "Past Type conversations") {
            if list.isEmpty { Text("None yet. When you press End conversation, it is kept here.").font(.footnote).foregroundStyle(Brand.muted) }
            ForEach(list) { c in
                VStack(alignment: .leading, spacing: 4) {
                    Text("\(NotesFmt.dateTime(c.endedAt)) · \(LangData.name(c.lang)) · \(NotesFmt.lines(c.lines.count))").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                    HStack {
                        Button(open == c.id ? "Hide" : "Open") { open = open == c.id ? nil : c.id }.buttonStyle(NotesLinkStyle())
                        Button("Save summary") { summarise = c }.buttonStyle(NotesLinkStyle())
                        Button("Delete") { convs.delete(c.id); if open == c.id { open = nil } }.buttonStyle(NotesLinkStyle(danger: true))
                    }
                    if open == c.id {
                        ForEach(c.lines) { l in
                            if l.mine, let speak = onSpeak { ConvLineBubble(line: l, langName: LangData.name(c.lang), onSpeak: { speak(l.translated, c.lang) }) }
                            else { ConvLineBubble(line: l, langName: LangData.name(c.lang)) }
                        }
                    }
                }.padding(.vertical, 4)
            }
        }
        .sheet(item: $summarise) { c in SummarySheet(conv: c, ended: false, onMessage: onMessage, onClose: { summarise = nil }) }
    }
}

// MARK: Notes screen

/// Notes saved from Speak, Talk and Camera (and your own): search, open, share as text, delete. Stored only on this phone.
struct NotesView: View {
    @Environment(NotesStore.self) private var store
    @State private var query = ""
    @State private var opened: Note?
    @State private var confirmDelete: Note?
    @State private var writing = false
    @State private var message = ""

    var body: some View {
        let shown = store.search(query)
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 10) {
                Text("Summaries and camera translations you saved").font(.subheadline).foregroundStyle(Brand.muted)
                HStack(spacing: 8) {
                    NotesField(label: "Search notes", text: Binding(get: { query }, set: { query = String($0.prefix(60)) }))
                    Button("New") { writing = true }.buttonStyle(GoldButtonStyle()).frame(width: 90)
                }
                if !message.isEmpty { Text(message).font(.footnote).foregroundStyle(Brand.muted) }
                if store.notes.isEmpty { Text("No notes yet. Press End conversation in Speak or Talk, or Save to Notes in Camera, and they appear here.").foregroundStyle(Brand.ivory).padding(8) }
                else if shown.isEmpty { Text("Nothing matches.").foregroundStyle(Brand.ivory).padding(8) }
                ForEach(shown) { n in
                    BrandCard {
                        Text(n.title).font(.headline).foregroundStyle(Brand.ivory)
                        Text("\(n.kind.label) · \(NotesFmt.dateTime(n.createdAt))").font(.caption2).foregroundStyle(Brand.muted)
                        let p = ConvSummary.preview(n)
                        if !p.isEmpty { Text(p).font(.footnote).foregroundStyle(Brand.muted).lineLimit(2) }
                        HStack {
                            Button("Open") { opened = n }.buttonStyle(NotesLinkStyle())
                            ShareLink(item: NotesLogic.asText(n, dateText: NotesFmt.dateTime(n.createdAt)), subject: Text(n.title)) { Text("Share") }.buttonStyle(NotesLinkStyle())
                            Button("Delete") { confirmDelete = n }.buttonStyle(NotesLinkStyle(danger: true))
                        }
                    }
                }
            }.padding(16)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .navigationTitle("Notes").preferredColorScheme(.dark)
        .sheet(item: $opened) { n in
            NoteDetail(note: n, onDelete: { opened = nil; DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { confirmDelete = n } }, onClose: { opened = nil })
        }
        .sheet(isPresented: $writing) { NoteWriteSheet(onClose: { writing = false }) }
        .alert("Delete this note?", isPresented: Binding(get: { confirmDelete != nil }, set: { if !$0 { confirmDelete = nil } }), presenting: confirmDelete) { n in
            Button("Delete", role: .destructive) { store.delete(n.id); confirmDelete = nil }
            Button("Keep", role: .cancel) { confirmDelete = nil }
        } message: { n in Text("\"\(n.title)\" will be deleted from this phone. This cannot be undone.") }
    }
}

private struct NoteDetail: View {
    let note: Note; let onDelete: () -> Void; let onClose: () -> Void
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 8) {
                    Text("\(note.kind.label) · \(NotesFmt.dateTime(note.createdAt))").font(.footnote).foregroundStyle(Brand.muted)
                    Text(note.body).foregroundStyle(Brand.ivory).textSelection(.enabled)
                    HStack {
                        ShareLink(item: NotesLogic.asText(note, dateText: NotesFmt.dateTime(note.createdAt)), subject: Text(note.title)) { Text("Share") }.buttonStyle(NotesLinkStyle())
                        Button("Delete", action: onDelete).buttonStyle(NotesLinkStyle(danger: true))
                        Button("Close", action: onClose).buttonStyle(NotesLinkStyle())
                    }.padding(.top, 8)
                }.padding(16).frame(maxWidth: .infinity, alignment: .leading)
            }
            .background(Brand.obsidian.ignoresSafeArea())
            .navigationTitle(note.title).navigationBarTitleDisplayMode(.inline)
        }.preferredColorScheme(.dark)
    }
}

private struct NoteWriteSheet: View {
    let onClose: () -> Void
    @Environment(NotesStore.self) private var store
    @State private var title = ""; @State private var body_ = ""
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    NotesField(label: "Title (optional)", text: Binding(get: { title }, set: { title = String($0.prefix(NotesLogic.maxTitle)) }))
                    NotesField(label: "Note", text: Binding(get: { body_ }, set: { body_ = String($0.prefix(NotesLogic.maxBody)) }), lines: 4)
                    Button("Save") { store.add(title: title, body: body_, kind: .manual); onClose() }.buttonStyle(GoldButtonStyle())
                        .disabled(body_.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty).opacity(body_.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? 0.45 : 1)
                    Button("Cancel", action: onClose).buttonStyle(NotesLinkStyle())
                }.padding(16)
            }
            .background(Brand.obsidian.ignoresSafeArea())
            .navigationTitle("New note").navigationBarTitleDisplayMode(.inline)
        }.preferredColorScheme(.dark)
    }
}
