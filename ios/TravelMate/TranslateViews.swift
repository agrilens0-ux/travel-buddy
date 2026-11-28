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
                    NavigationLink("Speak (listen to people)") { if #available(iOS 18.0, *) { SpeakView() } else { Needs18() } }      // notes package: Speak keeps its own conversation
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
    @Environment(NotesStore.self) private var notes
    @State private var place = ""; @State private var savedKey = ""          // notes package: "Save to Notes" with an optional place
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
            if !result.isEmpty { Section("Translation") { Text(result).font(.title3.bold()).textSelection(.enabled)
                TextField("Place for notes (optional), e.g. Hotel Sol restaurant", text: Binding(get: { place }, set: { place = String($0.prefix(80)) }))
                Button(savedKey == read + "\u{0}" + result ? "Saved to Notes (More > Notes)" : "Save to Notes") { saveNote() }.disabled(savedKey == read + "\u{0}" + result) } }
            if !problem.isEmpty { Text(problem).foregroundStyle(.red).font(.footnote) }
        }
        .navigationTitle("Camera").translationTask(bridge.configuration) { session in await bridge.run(session) }
        .onChange(of: picked) { _, item in Task { if let d = try? await item?.loadTransferable(type: Data.self), let img = UIImage(data: d) { await process(img) } } }
        .sheet(isPresented: $showCamera) { CameraPicker { img in showCamera = false; Task { await process(img) } } }
    }

    /// Saves this camera translation to Notes (original and English side by side, date, optional place), like Android.
    /// Android always translates the photo to English; here the "Translate to" choice is used, and the text says English only when it is.
    private func saveNote() {
        let n = ConvSummary.cameraNote(original: read, english: result, langName: LangData.name(from), whenText: NotesFmt.dateTime(Int64(Date().timeIntervalSince1970 * 1000)), place: place)
        notes.add(title: n.title, body: n.body, kind: .camera)
        savedKey = read + "\u{0}" + result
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
