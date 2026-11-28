import SwiftUI
import PhotosUI
import Translation
import TravelMateCore

struct Needs18: View {
    var body: some View {
        ContentUnavailableView("Needs iOS 18", systemImage: "iphone.gen3", description: Text("Translation on iPhone uses Apple's own translator, which is part of iOS 18 and later. Please update iOS."))
    }
}

struct TranslateHubView: View {
    var body: some View {
        NavigationStack {
            List {
                Section("Translate") {
                    NavigationLink("Text") { if #available(iOS 18.0, *) { TextTranslateView() } else { Needs18() } }
                    NavigationLink("Camera (menus, signs)") { if #available(iOS 18.0, *) { CameraTranslateView() } else { Needs18() } }
                    NavigationLink("Phrasebook") { if #available(iOS 18.0, *) { PhrasebookView() } else { Needs18() } }
                    NavigationLink("Talk (conversation)") { if #available(iOS 18.0, *) { TalkView() } else { Needs18() } }
                }
                Section { Text("Translation uses Apple's translator on this phone. It works offline once a language is downloaded (iOS asks the first time). It does not cover every language Android does, such as Bengali or Tamil, and the same sentence can read slightly differently.").font(.footnote).foregroundStyle(.secondary) }
            }.navigationTitle("Translate")
        }
    }
}

struct LanguagePicker: View {
    let title: String; @Binding var code: String
    var body: some View { Picker(title, selection: $code) { ForEach(AppleLang.codes, id: \.self) { Text(LangData.name($0)).tag($0) } } }
}

/// Shows a phrase very large, for holding the phone up to someone.
struct FullScreenPhrase: View {
    let text: String; let language: String
    @Environment(\.dismiss) private var dismiss; @State private var speech = SpeechService()
    var body: some View {
        VStack(spacing: 24) {
            Text(text).font(.system(size: 48, weight: .bold)).multilineTextAlignment(.center).minimumScaleFactor(0.4).frame(maxWidth: .infinity, maxHeight: .infinity)
            HStack { Button { speech.speak(text, language: language) } label: { Label("Speak", systemImage: "speaker.wave.2") }.buttonStyle(.borderedProminent); Button("Close") { dismiss() }.buttonStyle(.bordered) }
        }.padding()
    }
}

@available(iOS 18.0, *)
struct TextTranslateView: View {
    @Environment(ChatStore.self) private var chat
    @State private var bridge = TranslateBridge()
    @State private var speech = SpeechService()
    @State private var from = "en"; @State private var to = "vi"
    @State private var text = ""; @State private var result = ""; @State private var problem = ""; @State private var busy = false; @State private var big = false

    var body: some View {
        Form {
            Section { LanguagePicker(title: "From", code: $from); LanguagePicker(title: "To", code: $to)
                Button("Swap languages") { swap(&from, &to); text = result; result = "" } }
            Section("Text") { TextEditor(text: $text).frame(minHeight: 100)
                Button(busy ? "Translating…" : "Translate") { go() }.disabled(busy || text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) }
            if !result.isEmpty { Section("Translation") { Text(result).font(.title2.bold()).textSelection(.enabled)
                HStack { Button { speech.speak(result, language: to) } label: { Label("Speak", systemImage: "speaker.wave.2") }; Spacer(); Button("Show large") { big = true } } } }
            if !problem.isEmpty { Text(problem).foregroundStyle(.red).font(.footnote) }
        }
        .navigationTitle("Text").translationTask(bridge.configuration) { session in await bridge.run(session) }
        .fullScreenCover(isPresented: $big) { FullScreenPhrase(text: result, language: to) }
    }

    private func go() {
        busy = true; problem = ""; result = ""
        bridge.translate([text], from: from, to: to, done: { r in result = r.first ?? ""; busy = false }, failed: { problem = $0; busy = false })
    }
}

@available(iOS 18.0, *)
struct CameraTranslateView: View {
    @State private var bridge = TranslateBridge()
    @State private var from = "vi"; @State private var to = "en"
    @State private var picked: PhotosPickerItem?
    @State private var showCamera = false
    @State private var read = ""; @State private var result = ""; @State private var problem = ""; @State private var busy = false

    var body: some View {
        Form {
            Section { LanguagePicker(title: "Text is in", code: $from); LanguagePicker(title: "Translate to", code: $to) }
            Section {
                if UIImagePickerController.isSourceTypeAvailable(.camera) { Button("Take a photo") { showCamera = true } }
                PhotosPicker("Choose a photo", selection: $picked, matching: .images)
                Text("The photo is read on this phone and not saved.").font(.footnote).foregroundStyle(.secondary)
            }
            if busy { ProgressView() }
            if !read.isEmpty { Section("Text found") { Text(read).font(.footnote) } }
            if !result.isEmpty { Section("Translation") { Text(result).font(.title3.bold()).textSelection(.enabled) } }
            if !problem.isEmpty { Text(problem).foregroundStyle(.red).font(.footnote) }
        }
        .navigationTitle("Camera").translationTask(bridge.configuration) { session in await bridge.run(session) }
        .onChange(of: picked) { _, item in Task { if let d = try? await item?.loadTransferable(type: Data.self), let img = UIImage(data: d) { await process(img) } } }
        .sheet(isPresented: $showCamera) { CameraPicker { img in showCamera = false; Task { await process(img) } } }
    }

    private func process(_ img: UIImage) async {
        busy = true; problem = ""; read = ""; result = ""
        let t = await TextReader.read(img); read = t
        if t.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { problem = "No text was found. Try again closer, with more light."; busy = false; return }
        bridge.translate([t], from: from, to: to, done: { r in result = r.first ?? ""; busy = false }, failed: { problem = $0; busy = false })
    }
}

struct CameraPicker: UIViewControllerRepresentable {
    let onImage: (UIImage) -> Void
    func makeUIViewController(context: Context) -> UIImagePickerController { let p = UIImagePickerController(); p.sourceType = .camera; p.delegate = context.coordinator; return p }
    func updateUIViewController(_ u: UIImagePickerController, context: Context) {}
    func makeCoordinator() -> Coord { Coord(onImage) }
    final class Coord: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let f: (UIImage) -> Void; init(_ f: @escaping (UIImage) -> Void) { self.f = f }
        func imagePickerController(_ p: UIImagePickerController, didFinishPickingMediaWithInfo i: [UIImagePickerController.InfoKey: Any]) { if let img = i[.originalImage] as? UIImage { f(img) } else { p.dismiss(animated: true) } }
        func imagePickerControllerDidCancel(_ p: UIImagePickerController) { p.dismiss(animated: true) }
    }
}

@available(iOS 18.0, *)
struct PhrasebookView: View {
    @Environment(ChatStore.self) private var chat
    @Environment(PhraseCacheBox.self) private var cacheBox
    @State private var bridge = TranslateBridge()
    @State private var lang = "vi"
    @State private var category = PhrasebookData.categories[0].0
    @State private var shown: String?
    @State private var draft = ""; @State private var note = ""; @State private var busy = false; @State private var problem = ""

    private var phrases: [String] {
        if category == PhrasebookData.favourites { return PhrasebookData.all().filter { chat.starred.contains($0) } + chat.own.filter { chat.starred.contains($0) } }
        if category == PhrasebookData.own { return chat.own }
        return PhrasebookData.categories.first { $0.0 == category }?.1 ?? []
    }

    var body: some View {
        List {
            Section { LanguagePicker(title: "Translate into", code: $lang)
                ScrollView(.horizontal, showsIndicators: false) { HStack { ForEach([PhrasebookData.favourites, PhrasebookData.own] + PhrasebookData.categories.map { $0.0 }, id: \.self) { c in
                    Button(c) { category = c }.buttonStyle(.bordered).tint(c == category ? .accentColor : .gray) } } } }
            if busy { ProgressView() }
            if !problem.isEmpty { Text(problem).font(.footnote).foregroundStyle(.red) }
            Section {
                ForEach(phrases, id: \.self) { p in
                    HStack {
                        VStack(alignment: .leading) { Text(cacheBox.cache.get(lang, p) ?? "…").font(.headline); Text(p).font(.footnote).foregroundStyle(.secondary) }
                        Spacer()
                        Button { chat.toggleStar(p) } label: { Image(systemName: chat.starred.contains(p) ? "star.fill" : "star") }.buttonStyle(.borderless)
                    }.contentShape(Rectangle()).onTapGesture { shown = cacheBox.cache.get(lang, p) ?? p }
                    .swipeActions { if category == PhrasebookData.own { Button("Delete", role: .destructive) { chat.removeOwn(p) } } }
                }
                if phrases.isEmpty { Text(category == PhrasebookData.favourites ? "Tap a star to keep a phrase here." : "Nothing here yet.").foregroundStyle(.secondary) }
            }
            Section("Add your own phrase") { TextField("Type a phrase in English", text: $draft); Button("Add") { note = chat.addOwn(draft) ?? "Added."; if note == "Added." { draft = ""; category = PhrasebookData.own; load() } }
                if !note.isEmpty { Text(note).font(.footnote) } }
        }
        .navigationTitle("Phrasebook")
        .translationTask(bridge.configuration) { session in await bridge.run(session) }
        .onAppear { load() }.onChange(of: lang) { load() }.onChange(of: category) { load() }
        .fullScreenCover(item: Binding(get: { shown.map { Shown(text: $0) } }, set: { if $0 == nil { shown = nil } })) { FullScreenPhrase(text: $0.text, language: lang) }
    }

    private struct Shown: Identifiable { let text: String; var id: String { text } }

    /// Translates the phrases on screen that are not remembered yet, and remembers them.
    private func load() {
        let missing = phrases.filter { cacheBox.cache.get(lang, $0) == nil }
        guard !missing.isEmpty else { return }
        busy = true; problem = ""
        bridge.translate(missing, from: "en", to: lang, done: { r in cacheBox.cache.set(lang, missing, r); busy = false; cacheBox.touch() }, failed: { problem = $0; busy = false })
    }
}

/// Lets the phrasebook redraw when the remembered translations change.
@Observable final class PhraseCacheBox { let cache: PhraseCache; private(set) var version = 0; init(_ c: PhraseCache) { cache = c }; func touch() { version += 1 } }

@available(iOS 18.0, *)
struct TalkView: View {
    @Environment(ChatStore.self) private var chat
    @State private var bridge = TranslateBridge()
    @State private var speech = SpeechService()
    @State private var mine = "en"; @State private var theirs = "vi"
    @State private var turn: Bool?                                   // true: I am speaking, false: they are
    @State private var problem = ""; @State private var query = ""; @State private var busy = false; @State private var shown: String?

    var body: some View {
        List {
            Section { LanguagePicker(title: "I speak", code: $mine); LanguagePicker(title: "They speak", code: $theirs) }
            Section("Tap, speak, tap again") {
                Button { toggle(true) } label: { Label(turn == true ? "Stop and translate" : "I speak (\(LangData.name(mine)))", systemImage: turn == true ? "stop.circle.fill" : "mic.fill").frame(maxWidth: .infinity) }.buttonStyle(.borderedProminent).disabled(turn == false || busy)
                Button { toggle(false) } label: { Label(turn == false ? "Stop and translate" : "They speak (\(LangData.name(theirs)))", systemImage: turn == false ? "stop.circle.fill" : "mic").frame(maxWidth: .infinity) }.buttonStyle(.bordered).disabled(turn == true || busy)
                if speech.listening { Text(speech.heard.isEmpty ? "Listening…" : speech.heard).font(.title3) }
                if busy { ProgressView() }
                if !problem.isEmpty || !speech.problem.isEmpty { Text(problem.isEmpty ? speech.problem : problem).foregroundStyle(.red).font(.footnote) }
                Text("The microphone is on only between the two taps.").font(.footnote).foregroundStyle(.secondary)
            }
            Section("Conversation") {
                TextField("Search", text: $query)
                ForEach(Array(chat.search(query).reversed())) { l in
                    VStack(alignment: l.mine ? .trailing : .leading) { Text(l.big).font(.headline); if !l.small.isEmpty { Text(l.small).font(.footnote).foregroundStyle(.secondary) } }
                        .frame(maxWidth: .infinity, alignment: l.mine ? .trailing : .leading).contentShape(Rectangle()).onTapGesture { shown = l.mine ? l.big : l.small.isEmpty ? l.big : l.small }
                }
                if chat.lines.isEmpty { Text("Nothing yet.").foregroundStyle(.secondary) }
            }
            Section("Saved conversation") {
                Picker("Keep for", selection: Binding(get: { chat.retentionDays }, set: { chat.retentionDays = $0 })) { Text("Do not save").tag(-1); Text("1 day").tag(1); Text("7 days").tag(7); Text("30 days").tag(30) }
                if !chat.lines.isEmpty { ShareLink("Share as text", item: ChatLog.export(chat.lines, dateFormat: { fmt("d MMM yyyy").string(from: Date(timeIntervalSince1970: Double($0) / 1000)) }, timeFormat: { fmt("HH:mm").string(from: Date(timeIntervalSince1970: Double($0) / 1000)) }))
                    Button("Delete the conversation", role: .destructive) { chat.clear() } }
            }
        }
        .navigationTitle("Talk")
        .translationTask(bridge.configuration) { session in await bridge.run(session) }
        .fullScreenCover(item: Binding(get: { shown.map { ShownLine(text: $0) } }, set: { if $0 == nil { shown = nil } })) { FullScreenPhrase(text: $0.text, language: turn == false ? mine : theirs) }
    }

    private struct ShownLine: Identifiable { let text: String; var id: String { text } }
    private func fmt(_ p: String) -> DateFormatter { let f = DateFormatter(); f.dateFormat = p; return f }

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
            chat.add(mine: mineSpoke, big: mineSpoke ? t : said, small: mineSpoke ? said : t)
            if mineSpoke { speech.speak(t, language: to); shown = t } else { shown = t }
        }, failed: { problem = $0; busy = false })
    }
}
