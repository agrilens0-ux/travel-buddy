import SwiftUI
import UIKit
import PhotosUI
import TravelMateCore

/// The Pickup name card (Android PickupCardScreen.kt): a big card to hold up at the airport. Lines (top line, name, company, small line), a company logo from
/// the photo library (shrunk to 512 px and kept in the app's private folder, never uploaded), a text size (Small, Medium, Largest that fits), a white or dark card,
/// an optional second-language copy of the top and small lines, and a brightness switch. Settings are per trip, kept in `tm_tready` (key `pickup`).
/// iPhone differences: the second-language lines are typed (Apple's translator only runs inside its own sheet), and the card turns with the phone (no forced orientation).
struct PickupCardView: View {
    @Environment(\.scenePhase) private var phase
    @Environment(AppModel.self) private var model
    @Environment(TripsModel.self) private var trips
    @Environment(ProfileStore.self) private var profile
    @State private var s = PickupSettings()
    @State private var loaded = false
    @State private var editing = false
    @State private var savedBrightness: CGFloat?
    @State private var logo: UIImage?
    private let initialName: String?

    init(guestName: String? = nil) { initialName = guestName }

    private let teal = Color(brandHex: 0x053F3C)
    private var trip: Trip? { trips.active(today: tripToday()) }
    private var key: String { trip?.id ?? "none" }
    private var ready: TripReadyStore? { model.stores?.readyKV.map { TripReadyStore($0) } }
    private var logoURL: URL {
        let dir = (model.stores?.root ?? FileManager.default.temporaryDirectory).appendingPathComponent("pickup")
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("logo_\(key.filter { $0.isLetter || $0.isNumber }.prefix(20)).png")
    }

    private var fg: Color { s.white ? teal : .white }
    private var bg: Color { s.white ? .white : Color(brandHex: 0x111111) }

    var body: some View {
        GeometryReader { geo in
            let landscape = geo.size.width > geo.size.height
            let cardW = Float(landscape ? (geo.size.width - 12) * 0.615 : geo.size.width - 24), cardH = Float(landscape ? geo.size.height - 24 : (geo.size.height - 24) * 0.8)
            let sz = PickupLayout.sizes(s.text, hasLogo: s.hasLogo && logo != nil, size: s.size, widthDp: cardW, heightDp: cardH, landscape: landscape)
            let card = cardView(sz, landscape: landscape)
            if landscape { HStack(spacing: 12) { card.frame(width: (geo.size.width - 12) * 0.615); controls } }
            else { VStack(spacing: 10) { card; controls } }
        }
        .padding(12)
        .background(teal.ignoresSafeArea())
        .navigationTitle("Pickup name card").navigationBarTitleDisplayMode(.inline)
        .toolbarColorScheme(.dark, for: .navigationBar).toolbarBackground(teal, for: .navigationBar).toolbarBackground(.visible, for: .navigationBar)
        .onAppear { load(); hold() }
        .onDisappear { release() }
        .onChange(of: phase) { _, p in if p == .active { hold() } else { release() } }
        .sheet(isPresented: $editing) { PickupEditor(s: $s, logo: $logo, logoURL: logoURL, onChange: save) }
    }

    @ViewBuilder
    private func cardView(_ sz: PickupSizes, landscape: Bool) -> some View {
        let t = s.text, showT = PickupLayout.bilingual(t)
        let lines = VStack(spacing: 6) {
            if !t.welcome.isEmpty { Text(t.welcome).font(.system(size: CGFloat(sz.welcome), weight: .semibold)) }
            if showT { Text(t.welcomeT).font(.system(size: CGFloat(sz.welcome) * 0.8)) }
            Text(t.name.isEmpty ? " " : t.name).font(.system(size: CGFloat(sz.name), weight: .bold)).minimumScaleFactor(0.4).lineLimit(3)
            if !t.company.isEmpty { Text(t.company).font(.system(size: CGFloat(sz.company), weight: .medium)) }
            if !t.subtitle.isEmpty { Text(t.subtitle).font(.system(size: CGFloat(sz.subtitle))) }
            if showT && !t.subtitleT.isEmpty { Text(t.subtitleT).font(.system(size: CGFloat(sz.subtitle) * 0.8)) }
        }.multilineTextAlignment(.center).foregroundStyle(fg)
        let logoView = Group { if s.hasLogo, let l = logo { Image(uiImage: l).resizable().scaledToFit().frame(width: CGFloat(sz.logoDp), height: CGFloat(sz.logoDp)) } }
        Group {
            if landscape { HStack(spacing: 12) { logoView; lines } } else { VStack(spacing: 8) { logoView; lines } }
        }
        .padding(16).frame(maxWidth: .infinity, maxHeight: .infinity).background(bg, in: RoundedRectangle(cornerRadius: 28))
        .accessibilityElement(children: .combine).accessibilityIdentifier("pickup-card")
    }

    private var controls: some View {
        VStack(spacing: 8) {
            Button("Customise card") { editing = true }.buttonStyle(.bordered).tint(.white).accessibilityIdentifier("pickup-customise")
            Text(s.maxBrightness ? "Screen stays on and bright while this card is open." : "Screen stays on while this card is open.").font(.system(size: 11)).foregroundStyle(Color.white.opacity(0.8)).multilineTextAlignment(.center)
        }.frame(maxWidth: .infinity)
    }

    private func load() {
        guard !loaded else { return }
        loaded = true
        if let json = PickupSettings.decodeAll(ready?.text(TripReadyStore.kPickup))[key], let saved = PickupSettings.fromJson(json) { s = saved }
        else { s.text.name = PickupLayout.defaultName(travellers: trip?.travellers ?? [], profileName: profile.profile.name) }
        if let n = initialName, !n.trimmingCharacters(in: .whitespaces).isEmpty { s.text.name = n }
        if s.hasLogo, let d = try? Data(contentsOf: logoURL) { logo = UIImage(data: d) }
        if s.hasLogo && logo == nil { s.hasLogo = false }
    }

    private func save() {
        guard let r = ready else { return }
        var all = PickupSettings.decodeAll(r.text(TripReadyStore.kPickup))
        all[key] = PickupSettings.toJson(s)
        r.setText(TripReadyStore.kPickup, PickupSettings.encodeAll(all))
        if s.maxBrightness { hold() } else { restoreBrightness() }
    }

    private var screen: UIScreen? {
        (UIApplication.shared.connectedScenes.first { $0.activationState == .foregroundActive } as? UIWindowScene)?.screen
            ?? (UIApplication.shared.connectedScenes.first as? UIWindowScene)?.screen
    }

    /// Screen stays on, brightness at full when chosen. The old brightness is remembered once.
    private func hold() {
        UIApplication.shared.isIdleTimerDisabled = true
        if s.maxBrightness, let sc = screen {
            if savedBrightness == nil { savedBrightness = sc.brightness }
            sc.brightness = 1
        }
    }

    private func restoreBrightness() { if let sc = screen, let b = savedBrightness { sc.brightness = b }; savedBrightness = nil }

    /// Everything back as it was.
    private func release() { UIApplication.shared.isIdleTimerDisabled = false; restoreBrightness() }
}

/// The settings sheet of the card.
private struct PickupEditor: View {
    @Environment(\.dismiss) private var dismiss
    @Binding var s: PickupSettings
    @Binding var logo: UIImage?
    let logoURL: URL
    let onChange: () -> Void
    @State private var photo: PhotosPickerItem?

    var body: some View {
        NavigationStack {
            Form {
                Section("Lines on the card") {
                    TextField("Top line (for example Welcome)", text: $s.text.welcome)
                    TextField("Name", text: $s.text.name).accessibilityIdentifier("pickup-name")
                    TextField("Company", text: $s.text.company)
                    TextField("Small line (for example Mr Rao, Hotel Sun)", text: $s.text.subtitle)
                }
                Section("Second language") {
                    TextField("Language name (for your own note)", text: $s.langCode)
                    TextField("Top line in that language", text: $s.text.welcomeT)
                    TextField("Small line in that language", text: $s.text.subtitleT)
                    Text("Type these yourself or ask a friend. This app cannot translate them for you on iPhone. Names and company are never translated.").font(.footnote).foregroundStyle(Brand.muted)
                }
                Section("Look") {
                    Picker("Text size", selection: $s.size) { ForEach(PickupSize.allCases, id: \.self) { Text($0.label).tag($0) } }
                    Picker("Card", selection: $s.white) { Text("White card").tag(true); Text("Dark card").tag(false) }.pickerStyle(.segmented)
                    Toggle("Full brightness", isOn: $s.maxBrightness)
                }
                Section("Company logo") {
                    PhotosPicker(selection: $photo, matching: .images) { Label(s.hasLogo ? "Choose another logo" : "Choose a logo from my photos", systemImage: "photo") }
                    if s.hasLogo { Button("Remove the logo", role: .destructive) { s.hasLogo = false; logo = nil; try? FileManager.default.removeItem(at: logoURL) } }
                    Text("The logo is shrunk and kept only on this phone. It is never uploaded.").font(.footnote).foregroundStyle(Brand.muted)
                }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian)
            .navigationTitle("Customise card").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
            .onChange(of: s) { _, _ in onChange() }
            .onChange(of: photo) { _, item in
                Task {
                    guard let d = try? await item?.loadTransferable(type: Data.self), let img = UIImage(data: d) else { return }
                    let small = Self.shrink(img, 512)
                    if let png = small.pngData() { try? png.write(to: logoURL, options: [.atomic, .completeFileProtection]); logo = small; s.hasLogo = true }
                }
            }
        }.preferredColorScheme(.dark)
    }

    /// The picture scaled so its longest side is at most `max` pixels.
    static func shrink(_ i: UIImage, _ max: CGFloat) -> UIImage {
        let longest = Swift.max(i.size.width, i.size.height)
        guard longest > max else { return i }
        let k = max / longest; let size = CGSize(width: i.size.width * k, height: i.size.height * k)
        let f = UIGraphicsImageRendererFormat(); f.scale = 1
        return UIGraphicsImageRenderer(size: size, format: f).image { _ in i.draw(in: CGRect(origin: .zero, size: size)) }
    }
}
