import SwiftUI
import UIKit
import UserNotifications
import MapLibre
import TravelMateCore

// The Menu pages added with the five-heading Menu (docs/NAVIGATION.md "Menu pages"): Offline Center, All settings, Help and support.
// Page names are the Android ones: Offline, AllSettings, Help, HelpHowTo, HelpPrivacy, HelpTerms, HelpAbout, HelpCredits, HelpReport.

enum DeviceInfo {
    static var model: String { var s = utsname(); uname(&s); return withUnsafePointer(to: &s.machine) { $0.withMemoryRebound(to: CChar.self, capacity: 1) { String(cString: $0) } } }
    static var version: String { Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "" }
    static var build: Int64 { Int64(Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "") ?? 0 }
    static var os: String { UIDevice.current.systemVersion }
    static var kind: String {
        #if DEBUG
        return "Test build"
        #else
        return "Release build"
        #endif
    }
}

/// A small card heading plus content, used by the settings page.
private struct SettingsRow: View {
    let title: String, detail: String
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
            Text(detail).font(.footnote).foregroundStyle(Brand.muted)
        }.frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, Space.xs)
    }
}

// MARK: - Offline Center

struct OfflineCenterView: View {
    @Environment(AppNav.self) private var nav
    @Environment(AppModel.self) private var model
    @Environment(TripSettings.self) private var settings
    @Environment(NearbyStore.self) private var nearby
    @Environment(ExpenseStore.self) private var expenses
    @MainActor private var maps: OfflineMaps { SharedMaps.instance }
    @State private var gate = NetworkGate.shared
    @State private var deleting: OfflineLogic.Item?
    @State private var deletingReceipts = false
    @State private var note = ""

    private var root: URL { model.stores?.root ?? FileManager.default.temporaryDirectory }

    private var items: [OfflineLogic.Item] {
        var out: [OfflineLogic.Item] = maps.areas.map { OfflineLogic.Item(kind: .map, key: "\($0.id)", title: $0.name, detail: $0.complete ? "Saved for offline use" : "\($0.percent)% downloaded", bytes: $0.bytes) }
        if !nearby.saved.places.isEmpty || !nearby.saved.wiki.isEmpty {
            out.append(OfflineLogic.Item(kind: .places, key: "nearby", title: "Nearby places and sights", detail: "\(nearby.saved.places.count) places, \(nearby.saved.wiki.count) Wikipedia notes", bytes: DiskUsage.bytes(of: root.appendingPathComponent("nearby.json"))))
        }
        let tripBytes = DiskUsage.bytes(of: root.appendingPathComponent("trips"))
        if tripBytes > 0 { out.append(OfflineLogic.Item(kind: .tripFiles, key: "trips", title: "Imported trip files", detail: "Delete them from My trips", bytes: tripBytes, deletable: false)) }
        return out
    }

    var body: some View {
        let all = items
        let receiptBytes = expenses.receipts.bytes
        let used = OfflineLogic.total(all) + receiptBytes
        let free = DiskUsage.freeBytes()
        let trip = ActiveTripBridge.source.active(today: DocumentReminders.localToday())
        let suggestions = OfflineLogic.suggestions(countryIso: trip?.countryIso ?? "", haveLanguages: [], areaCountries: maps.areas.map { $0.name }, whisperReady: true, whisperMb: 0)
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "Offline Center", subtitle: "Everything downloaded, its real size, and what to get for your trip", icon: "icloud.and.arrow.down.fill")
                BrandCard(title: "Storage") {
                    Text(OfflineLogic.summary(usedBytes: used, freeBytes: free)).font(.subheadline).foregroundStyle(Brand.ivory).accessibilityIdentifier("offline-summary")
                    ProgressView(value: Double(OfflineLogic.usedFraction(usedBytes: used, freeBytes: free))).tint(Brand.gold)
                    Toggle("Wi-Fi only", isOn: Binding(get: { settings.wifiOnly }, set: { settings.wifiOnly = $0 })).tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch).accessibilityIdentifier("wifi-only")
                    Text(settings.wifiOnly ? "Downloads of maps and places start only on Wi-Fi (not on mobile data or in Low Data Mode)." : "Downloads may use mobile data.").font(.footnote).foregroundStyle(Brand.muted)
                    Text(!gate.online ? "This phone is offline right now." : gate.unmetered ? "Now on a connection with no data cost (Wi-Fi)." : "Now on mobile data or Low Data Mode.").font(.footnote).foregroundStyle(Brand.muted)
                    if !note.isEmpty { Text(note).font(.footnote).foregroundStyle(Brand.danger) }
                }
                BrandCard(title: "Get ready for this trip") {
                    Text("One button: the maps around your hotel and the trip's languages. You see the size first, and nothing starts by itself.").font(.footnote).foregroundStyle(Brand.muted)
                    Button("Get ready for this trip") { nav.push("GetReady") }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("offline-get-ready")
                }
                FreeUpCard(always: true)
                BrandCard(title: "Suggested for my trip") {
                    if trip == nil { Text("Start a trip with a country and suggestions show here. Nothing is ever downloaded by itself.").font(.footnote).foregroundStyle(Brand.muted) }
                    else if suggestions.isEmpty { Text("Nothing more to get for \(trip?.name ?? "your trip").").font(.subheadline).foregroundStyle(Brand.ivory) }
                    ForEach(Array(suggestions.enumerated()), id: \.element.id) { i, s in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(s.title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                            Text(s.detail + " About \(s.approxMb) MB.").font(.footnote).foregroundStyle(Brand.muted)
                            if i == 0 { Button("Get it") { act(s) }.buttonStyle(GoldButtonStyle()) } else { Button("Get it") { act(s) }.buttonStyle(SoftButtonStyle()) }
                        }.padding(.vertical, Space.xs)
                    }
                }
                kindCard("Offline maps", all.filter { $0.kind == .map }, empty: "No saved map areas. Open Maps, choose the area and save it.", action: ("Open Maps", { nav.open("Explore", "Maps") }))
                BrandCard(title: "Language packs") {
                    Text("iOS keeps the translation languages itself, so this app cannot read their size. Manage them in Settings > Apps > Translate.").font(.footnote).foregroundStyle(Brand.muted)
                    Button("Open iOS Settings") { if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) } }.buttonStyle(SoftButtonStyle())
                    Button("Language packs page") { nav.open("More", "Languages") }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                }
                BrandCard(title: "Offline speech and clearer listening") {
                    Text("Android only. The iPhone uses Apple's own speech recognition, which works offline for the languages iOS has downloaded.").font(.footnote).foregroundStyle(Brand.muted)
                }
                kindCard("Saved places lists", all.filter { $0.kind == .places }, empty: "Nothing saved. Press Update in Nearby while online.", action: ("Open Nearby", { nav.open("Explore", "Nearby") }))
                BrandCard(title: "Trip files and receipt photos") {
                    ForEach(all.filter { $0.kind == .tripFiles }) { it in row(it) }
                    if receiptBytes > 0 || expenses.receipts.count > 0 {
                        HStack {
                            SettingsRow(title: "Receipt photos", detail: "\(expenses.receipts.count) kept privately, not in backups")
                            Text(OfflineLogic.size(receiptBytes)).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                            Button("Delete") { deletingReceipts = true }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                        }
                    } else if all.allSatisfy({ $0.kind != .tripFiles }) { Text("No imported trip files or receipt photos.").font(.footnote).foregroundStyle(Brand.muted) }
                    Text("Pickup card logos are not used on iPhone.").font(.footnote).foregroundStyle(Brand.muted)
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .confirmationDialog("Delete?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }), titleVisibility: .visible, presenting: deleting) { it in
            Button("Delete", role: .destructive) { delete(it) }
            Button("Cancel", role: .cancel) {}
        } message: { it in Text(OfflineLogic.deleteWarning(it.kind, it.title)) }
        .alert("Delete the receipt photos?", isPresented: $deletingReceipts) {
            Button("Delete", role: .destructive) { expenses.receipts.removeAll() }
            Button("Cancel", role: .cancel) {}
        } message: { Text("The expenses stay. Only the photos kept with them are removed from this phone.") }
        .onAppear { maps.refresh() }
    }

    @ViewBuilder private func kindCard(_ title: String, _ list: [OfflineLogic.Item], empty: String, action: (String, () -> Void)) -> some View {
        BrandCard(title: title) {
            if list.isEmpty { Text(empty).font(.footnote).foregroundStyle(Brand.muted) }
            ForEach(list) { it in row(it) }
            Button(action.0, action: action.1).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
        }
    }

    private func row(_ it: OfflineLogic.Item) -> some View {
        HStack {
            SettingsRow(title: it.title, detail: it.detail)
            Text(OfflineLogic.size(it.bytes)).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
            if it.deletable { Button("Delete") { deleting = it }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("delete-" + it.key) }
        }
    }

    private func delete(_ it: OfflineLogic.Item) {
        switch it.kind {
        case .map: if let a = maps.areas.first(where: { "\($0.id)" == it.key }) { maps.delete(a) }
        case .places: nearby.clearSaved()
        default: break
        }
    }

    /// A suggestion is only ever a button. Downloads are refused with a plain message when Wi-Fi only is on and the phone is on mobile data.
    private func act(_ s: OfflineLogic.Suggestion) {
        note = ""
        switch s.action {
        case .openMaps: nav.open("Explore", "Maps")
        case .downloadLanguage:
            if let why = gate.blockedReason(wifiOnly: settings.wifiOnly) { note = why; return }
            nav.open("More", "Languages")
        case .downloadWhisper: note = "Clearer listening is Android-only."
        }
    }
}

// MARK: - All settings

struct AllSettingsView: View {
    @Environment(AppNav.self) private var nav
    @Environment(TripSettings.self) private var settings
    @Environment(RateStore.self) private var rates
    @Environment(AiSettingsStore.self) private var ai
    @AppStorage("tm_home_country") private var homeCountry = ""
    @State private var pickingCurrency = false
    @State private var notificationsOn = true

    private var regionCodes: [String] {
        let en = Locale(identifier: "en")
        return Locale.isoRegionCodes.filter { en.localizedString(forRegionCode: $0) != nil }.sorted { (en.localizedString(forRegionCode: $0) ?? $0) < (en.localizedString(forRegionCode: $1) ?? $1) }
    }

    var body: some View {
        let country = homeCountry.isEmpty ? (Locale.current.region?.identifier.lowercased() ?? "") : homeCountry
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "All settings", subtitle: "Listening, translation, home, notifications, text size, lock", icon: "slider.horizontal.3")
                BrandCard(title: "AI") {
                    Text(ai.enabled && ai.hasKey() ? "AI guide is on, using your own key." : "AI guide is off. Add your own key to use it.").font(.subheadline).foregroundStyle(Brand.ivory)
                    NavRow(icon: "gearshape.fill", title: "AI settings", hint: "Key, service and economy mode") { nav.push("Settings") }
                }
                BrandCard(title: "Listening and translation quality") {
                    Text("Coming from Translate").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                    Text("These controls sit in the Translate tab. They show here too once the Translate pages are built on iPhone. Until then the phone's own speech recognition and Apple Translation are used.").font(.footnote).foregroundStyle(Brand.muted)
                    Button("Open Translate") { nav.open("Translate", "Speak") }.buttonStyle(SoftButtonStyle())
                }
                BrandCard(title: "Home country and currency") {
                    Picker("Home country", selection: Binding(get: { country }, set: { c in homeCountry = c; if let cur = CurrencyLogic.currencyOf(c) { rates.homeCurrency = cur } })) {
                        ForEach(regionCodes, id: \.self) { c in Text(Locale(identifier: "en").localizedString(forRegionCode: c) ?? c).tag(c.lowercased()) }
                    }.pickerStyle(.menu).tint(Brand.gold).frame(minHeight: Space.minTouch)
                    Button { pickingCurrency = true } label: { Text("Home currency: \(rates.homeCurrency)").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading) }.buttonStyle(.plain)
                    Text("Used for totals in Money and for Home and Away times.").font(.footnote).foregroundStyle(Brand.muted)
                }
                BrandCard(title: "Way back") {
                    Picker("Offer the way back when I am this far from my hotel and offline", selection: Binding(get: { settings.wayBackKm }, set: { settings.wayBackKm = $0 })) {
                        ForEach(WayBack.choices, id: \.self) { Text(WayBack.label($0)).tag($0) }
                    }.tint(Brand.gold).foregroundStyle(Brand.ivory).accessibilityIdentifier("wayback-km")
                    Text("Only while the app is open. It needs a saved hotel and the phone offline. No tracking in the background.").font(.footnote).foregroundStyle(Brand.muted)
                }
                BrandCard(title: "Units") {
                    Text("Metric (kilometres, metres, degrees Celsius). Fixed for now.").font(.subheadline).foregroundStyle(Brand.ivory)
                }
                BrandCard(title: "Notifications") {
                    Text(notificationsOn ? "Reminders are allowed." : "Notifications are off, so reminders cannot show.").font(.subheadline).foregroundStyle(Brand.ivory)
                    Button("Open iOS notification settings") { if let u = URL(string: UIApplication.openNotificationSettingsURLString) { UIApplication.shared.open(u) } }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("open-notification-settings")
                }
                BrandCard(title: "Text size") {
                    Toggle("Senior mode (bigger, simpler)", isOn: Binding(get: { settings.mode == .senior }, set: { settings.mode = $0 ? .senior : .holiday })).tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch)
                    Text("The app also follows iOS: Settings > Display and Brightness > Text Size.").font(.footnote).foregroundStyle(Brand.muted)
                }
                BrandCard(title: "App language") {
                    Text("English only today. The look is fixed black and gold.").font(.subheadline).foregroundStyle(Brand.ivory)
                }
                BrandCard(title: "Lock") {
                    Text("The app locks 30 seconds after you leave it (longer while you share a file or open a link).").font(.subheadline).foregroundStyle(Brand.ivory)
                    NavRow(icon: "lock.shield.fill", title: "Backup and security", hint: "PIN, decoy PIN, wipe limit, backup") { nav.push("Safety") }
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .task { notificationsOn = await NotificationState.allowed() }
        .sheet(isPresented: $pickingCurrency) {
            CurrencyPickerSheet(label: "home", codes: CurrencyPairs.codes(rates.rates), prefer: [rates.homeCurrency]) { rates.homeCurrency = $0 }
        }
    }
}

// MARK: - Help and support

struct HelpView: View {
    @Environment(AppNav.self) private var nav
    var body: some View {
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "Help and support", subtitle: "How-to steps, privacy, terms, about, report a problem", icon: "lifepreserver.fill")
                BrandCard {
                    NavRow(icon: "questionmark.circle.fill", title: "How to use the app", hint: "Short steps for the main features, works offline") { nav.push("HelpHowTo") }
                    NavRow(icon: "exclamationmark.bubble.fill", title: "Report a problem", hint: "Build a note to copy or share. Nothing is sent by itself") { nav.push("HelpReport") }
                    NavRow(icon: "info.circle.fill", title: "About", hint: "Version and build") { nav.push("HelpAbout") }
                    NavRow(icon: "hand.raised.fill", title: "Privacy policy", hint: "What is kept, where, and what is never sent") { nav.push("HelpPrivacy") }
                    NavRow(icon: "doc.text.fill", title: "Terms of use", hint: "The rules for using the app") { nav.push("HelpTerms") }
                    NavRow(icon: "heart.text.square.fill", title: "Credits and licences", hint: "Open-source parts and data sources") { nav.push("HelpCredits") }
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
    }
}

/// A bundled text (Markdown subset) drawn with plain Text, no web view. The files are the Android ones (assets/help).
struct HelpDocView: View {
    let file: String
    var body: some View {
        let raw = Self.load(file)
        let blocks = HelpDoc.parse(HelpDoc.fillPlaceholders(raw))
        ScrollView {
            VStack(alignment: .leading, spacing: Space.s) {
                if HelpDoc.hasPlaceholders(raw) {
                    Text("Draft: the owner still has to fill in the details marked \"to be filled in by the owner\".").font(.footnote.weight(.semibold)).foregroundStyle(Brand.gold)
                        .padding(Space.m).frame(maxWidth: .infinity, alignment: .leading).background(Brand.gold.opacity(0.12), in: RoundedRectangle(cornerRadius: 12))
                }
                if blocks.isEmpty { Text("This text is not available.").foregroundStyle(Brand.ivory) }
                ForEach(Array(blocks.enumerated()), id: \.offset) { _, b in
                    switch b {
                    case .h1(let t): Text(t).font(Brand.display(28, weight: .bold)).foregroundStyle(Brand.gold).padding(.top, Space.s).accessibilityAddTraits(.isHeader)
                    case .h2(let t): Text(t).font(.headline).foregroundStyle(Brand.gold).padding(.top, Space.s).accessibilityAddTraits(.isHeader)
                    case .bullet(let t): Text("•  " + t).font(.subheadline).foregroundStyle(Brand.ivory).frame(maxWidth: .infinity, alignment: .leading)
                    case .para(let t): Text(t).font(.subheadline).foregroundStyle(Brand.ivory).frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }.accessibilityIdentifier("help-doc-" + file)
    }

    static func load(_ file: String) -> String {
        guard let u = Bundle.main.url(forResource: file, withExtension: "md", subdirectory: "help") ?? Bundle.main.url(forResource: file, withExtension: "md"),
              let s = try? String(contentsOf: u, encoding: .utf8) else { return "" }
        return s
    }
}

struct AboutView: View {
    var body: some View {
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "About", subtitle: "Travel Buddy for iPhone", icon: "info.circle.fill")
                BrandCard {
                    SettingsRow(title: "Version", detail: DeviceInfo.version.isEmpty ? "unknown" : DeviceInfo.version)
                    SettingsRow(title: "Build", detail: DeviceInfo.build == 0 ? "unknown" : "\(DeviceInfo.build)")
                    SettingsRow(title: "Kind of build", detail: DeviceInfo.kind)
                    SettingsRow(title: "Your data", detail: "Stays on this phone. Nothing is uploaded by the app on its own.")
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
    }
}

struct ReportProblemView: View {
    @Environment(AppModel.self) private var model
    @Environment(AppNav.self) private var nav
    @Environment(ExpenseStore.self) private var expenses
    @State private var text = ""
    @State private var copied = false

    private func build() -> String {
        let root = model.stores?.root ?? FileManager.default.temporaryDirectory
        let maps = (MLNOfflineStorage.shared.packs ?? []).reduce(Int64(0)) { $0 + Int64($1.progress.countOfBytesCompleted) }
        let parts: [(String, Int64)] = [("Offline maps", maps), ("Saved places", DiskUsage.bytes(of: root.appendingPathComponent("nearby.json"))), ("Receipt photos", expenses.receipts.bytes), ("Your data", DiskUsage.bytes(of: root))]
        return Diagnostics.build(appVersion: DeviceInfo.version, versionCode: DeviceInfo.build, phoneModel: DeviceInfo.model, osName: "iOS", osVersion: DeviceInfo.os,
                                 usedBytes: parts.reduce(0) { $0 + $1.1 }, freeBytes: DiskUsage.freeBytes(), parts: parts,
                                 exitReport: "Why the app last stopped: iOS does not give the app a reason, so nothing is recorded.", crashFirstLine: nil)
    }

    var body: some View {
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "Report a problem", subtitle: "Build a note and send it yourself", icon: "exclamationmark.bubble.fill")
                BrandCard(title: "The note") {
                    if text.isEmpty { Text("Tap Build the note. It holds only technical numbers: app version, phone model, iOS version and storage sizes. No names, trips, documents or expenses.").font(.footnote).foregroundStyle(Brand.muted) }
                    else { Text(text).font(.footnote.monospaced()).foregroundStyle(Brand.ivory).textSelection(.enabled).accessibilityIdentifier("diagnostics-text") }
                    Button(text.isEmpty ? "Build the note" : "Build it again") { text = build(); copied = false }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("build-diagnostics")
                    if !text.isEmpty {
                        HStack(spacing: Space.s) {
                            Button(copied ? "Copied" : "Copy") { UIPasteboard.general.string = text; copied = true }.buttonStyle(SoftButtonStyle())
                            ShareLink(item: text) { Text("Share").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(maxWidth: .infinity, minHeight: Space.minTouch) }
                        }
                    }
                    Text("Nothing is uploaded. You choose where the note goes.").font(.footnote).foregroundStyle(Brand.muted)
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
    }
}
