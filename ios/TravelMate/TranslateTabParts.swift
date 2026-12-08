import SwiftUI
import Translation
import TravelMateCore

// The parts of the Translate tab pass (Android android/tab-translate and android/proposals-1): the language list with search and recents, the one
// fixed row under the tabs (Phrases | History | Emergency), the one-line "Works offline / Needs download" status and the first-run language question.
// The pure rules are in TravelMateCore (LangPick, FirstPair, TranslateQuick). All of this is UNVERIFIED on a device.

/// Which languages are already on the phone. Apple's translator keeps them; iOS asks before the first download of a language.
@Observable
final class PackStatus: @unchecked Sendable {
    static let shared = PackStatus()
    private(set) var installed: Set<String> = ["en"]
    private(set) var checked = false

    func refresh() async {
        guard #available(iOS 18.0, *) else { return }
        var have: Set<String> = ["en"]
        for c in AppleLang.codes where c != "en" {
            let s = await LanguageAvailability().status(from: Locale.Language(identifier: "en"), to: Locale.Language(identifier: AppleLang.code(c)))
            if s == .installed { have.insert(c) }
        }
        await MainActor.run { installed = have; checked = true }
    }
    func works(_ code: String) -> Bool { code == "en" || installed.contains(code) }
}

/// The languages used lately (newest first, at most 4), kept in the settings.
enum RecentLangs {
    private static let key = "tr_recent"
    static var list: [String] { LangPick.decode(UserDefaults.standard.string(forKey: key)) }
    static func use(_ code: String) { UserDefaults.standard.set(LangPick.encode(LangPick.rememberUse(list, code)), forKey: key) }
}

/// The language list: a search box, the languages used lately first, then English, the ones already on the phone, the rest by name.
/// Every row says "Works offline" or "Needs download".
struct LanguageListSheet: View {
    let title: String; let allowAuto: Bool; let current: String; let pick: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""
    @State private var status = PackStatus.shared

    var body: some View {
        let order = LangPick.order(all: AppleLang.codes, recent: RecentLangs.list, packs: status.installed, query: query, base: LangData.base, name: { LangData.name($0) })
        NavigationStack {
            List {
                if allowAuto && query.isEmpty {
                    Button { pick(CameraLang.auto); dismiss() } label: { row("Auto detect", offline: nil, on: current == CameraLang.auto) }.accessibilityIdentifier("lang-auto")
                }
                ForEach(order, id: \.self) { c in
                    Button { RecentLangs.use(c); pick(c); dismiss() } label: { row(LangData.name(c), offline: status.works(c), on: c == current) }.accessibilityIdentifier("lang-" + c)
                }
                if order.isEmpty { Text("No language with that name.").foregroundStyle(Brand.muted) }
            }
            .listStyle(.plain).scrollContentBackground(.hidden).background(Brand.obsidian.ignoresSafeArea())
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search languages")
            .navigationTitle(title).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Done") { dismiss() } } }
        }
        .preferredColorScheme(.dark).presentationDetents([.large])
        .task { await status.refresh() }
    }

    private func row(_ name: String, offline: Bool?, on: Bool) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(name).font(.headline).foregroundStyle(Brand.ivory)
                if let o = offline { Text(o ? "Works offline" : "Needs download").font(.footnote).foregroundStyle(o ? Brand.muted : Brand.gold) }
            }
            Spacer()
            if on { Image(systemName: "checkmark").foregroundStyle(Brand.gold) }
        }.frame(minHeight: Space.minTouch).contentShape(Rectangle())
    }
}

/// One line under the pair: "Works offline" or "Needs download: Hindi".
struct PairStatusLine: View {
    @State private var prefs = TranslatePrefs.shared
    @State private var status = PackStatus.shared
    var body: some View {
        let need = [prefs.from, prefs.to].filter { $0 != CameraLang.auto && AppleLang.supported($0) && !status.works($0) }.map { LangData.name($0) }
        Text(need.isEmpty ? "Works offline" : "Needs download: " + need.joined(separator: ", "))
            .font(.footnote).foregroundStyle(need.isEmpty ? Brand.muted : Brand.gold).frame(maxWidth: .infinity)
            .task { await status.refresh() }.accessibilityIdentifier("pair-status")
    }
}

/// The Translate tab body: the pair status line, the fixed row (Phrases | History | Emergency) and the page of the chosen tab.
@available(iOS 18.0, *)
struct TranslateShell: View {
    let sub: String
    @State private var prefs = TranslatePrefs.shared
    @State private var sheet: Sheet?
    @Environment(TripsModel.self) private var trips
    @State private var asked = false
    @State private var question = false
    @State private var pickCode = "hi"

    private enum Sheet: String, Identifiable { case phrases, history, emergency; var id: String { rawValue } }

    var body: some View {
        VStack(spacing: Space.xs) {
            HStack(spacing: Space.s) {
                quick("Phrases", "text.bubble", id: "quick-phrases") { sheet = .phrases }
                quick("History", "clock.arrow.circlepath", id: "quick-history") { sheet = .history }
                quick("Emergency", "exclamationmark.triangle.fill", id: "quick-emergency", danger: true) { sheet = .emergency }
            }.padding(.horizontal, Space.screen)
            PairStatusLine()
            page.frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .sheet(item: $sheet) { s in
            switch s {
            case .phrases: NavigationStack { PhrasebookView().toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Done") { sheet = nil }.accessibilityIdentifier("chat-sheet-done") } } }.preferredColorScheme(.dark)
            case .emergency: SosPhrasesSheet(to: prefs.to) { sheet = nil }
            case .history: HistorySheet(current: sub) { sheet = nil }
            }
        }
        .sheet(isPresented: $question) { firstPairSheet }
        .task { checkFirstPair() }
    }

    @ViewBuilder private var page: some View {
        switch sub {
        case "Talk": TalkView()
        case "Type": ChatView()
        case "Camera": CameraTranslateView()
        default: SpeakView()
        }
    }

    private func quick(_ title: String, _ icon: String, id: String, danger: Bool = false, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 6) { Image(systemName: icon); Text(title).lineLimit(1).minimumScaleFactor(0.8) }
                .font(.subheadline.weight(.semibold)).foregroundStyle(danger ? Brand.danger : Brand.ivory)
                .frame(maxWidth: .infinity, minHeight: Space.minTouch)
                .background(Capsule().stroke((danger ? Brand.danger : Brand.gold).opacity(0.5), lineWidth: 1))
        }.accessibilityIdentifier(id)
    }

    // MARK: first-run language question (FirstPair)

    private func checkFirstPair() {
        guard !asked else { return }; asked = true
        let d = UserDefaults.standard
        let country = trips.active()?.country
        let action = FirstPair.decide(alreadyAnswered: d.bool(forKey: "tr_first_done"), hasStoredPair: d.string(forKey: "tr_to") != nil, existingInstall: false, tripCountry: country)
        switch action {
        case .nothing: break
        case .useTripLanguage:
            if let l = FirstPair.tripLanguage(country), AppleLang.supported(l) { prefs.from = "en"; prefs.to = l }
            d.set(true, forKey: "tr_first_done")
        case .ask:
            let s = FirstPair.suggestion(tripCountry: country, phoneCountry: Locale.current.region?.identifier)
            pickCode = AppleLang.supported(s) && s != "en" ? s : "hi"; question = true
        }
    }

    private var firstPairSheet: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: Space.m) {
                Text("Which language will you hear most?").font(Brand.display(26, weight: .bold)).foregroundStyle(Brand.ivory)
                Text("Speak, Talk and Type will translate between English and this language. You can change it any time.").font(.subheadline).foregroundStyle(Brand.muted)
                Picker("Language", selection: $pickCode) { ForEach(AppleLang.codes.filter { $0 != "en" }, id: \.self) { Text(LangData.name($0)).tag($0) } }
                    .pickerStyle(.wheel).accessibilityIdentifier("first-pair-picker")
                Button("Use it") { prefs.from = "en"; prefs.to = pickCode; RecentLangs.use(pickCode); UserDefaults.standard.set(true, forKey: "tr_first_done"); question = false }
                    .buttonStyle(GoldButtonStyle()).accessibilityIdentifier("first-pair-use")
                Button("Skip") { UserDefaults.standard.set(true, forKey: "tr_first_done"); question = false }.frame(maxWidth: .infinity, minHeight: Space.minTouch).accessibilityIdentifier("first-pair-skip")
                Spacer()
            }.padding(Space.xl).background(Brand.obsidian.ignoresSafeArea())
        }.preferredColorScheme(.dark).presentationDetents([.medium, .large])
    }
}

/// History of Speak, Talk and Type in one place; the page you are on comes first.
@available(iOS 18.0, *)
struct HistorySheet: View {
    let current: String; let close: () -> Void
    @State private var note = ""
    @State private var listener = Listener()
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: Space.m) {
                    if !note.isEmpty { Text(note).font(.footnote).foregroundStyle(Brand.muted) }
                    ForEach(TranslateQuick.historyOrder(current), id: \.self) { k in
                        PastConversationsCard(kind: k, onMessage: { note = $0 }, onSpeak: { t, c in listener.speech.speak(t, language: c) })
                    }
                }.padding(Space.screen)
            }
            .background(Brand.obsidian.ignoresSafeArea()).navigationTitle("History").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Done", action: close).accessibilityIdentifier("history-done") } }
        }.preferredColorScheme(.dark)
    }
}
