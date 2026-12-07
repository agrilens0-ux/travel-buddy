import SwiftUI
import MessageUI
import Translation
import CoreLocation
import TravelMateCore

// Emergency kit (Android EmergencyKitScreen): one page, four big buttons. Rules are in Core EmergencyKit.
// iPhone differences, said plainly on the page: iOS cannot show an app's text on the lock screen, so the card is an in-app page, and Apple's own
// Medical ID (Health app) is the way to show details on a locked iPhone. Messages opens with the text filled in; you press Send.

struct EmergencyKitView: View {
    @Environment(AppNav.self) private var nav
    @State private var view = "home"

    var body: some View {
        ScrollView {
            VStack(spacing: Space.between) {
                if view == "home" {
                    BrandHeader(title: "Emergency kit", subtitle: "Four things to use in a bad moment. All work with no internet.", icon: "cross.case.fill")
                    big("My emergency card", "Your medical details, for a doctor.", "kit-card", "card")
                    big("Send my location", "A text to your trusted contact with where you are.", "kit-where", "where")
                    big("Say it in local language", "Big words to show: I need a doctor, call the police...", "kit-say", "say")
                    big("If something is lost", "Short steps for a lost passport, phone, wallet and more.", "kit-lost", "lost")
                    Button("Emergency numbers and SOS") { nav.open("More", "SOS") }.buttonStyle(SoftButtonStyle())
                } else {
                    Button { view = "home" } label: { Label("Emergency kit", systemImage: "chevron.left").foregroundStyle(Brand.gold).frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading) }.accessibilityIdentifier("kit-back")
                    switch view {
                    case "card": KitCardView()
                    case "where": KitWhereView()
                    case "say": KitSayView()
                    default: KitLostView()
                    }
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
    }

    private func big(_ title: String, _ hint: String, _ id: String, _ to: String) -> some View {
        Button { view = to } label: {
            VStack(alignment: .leading, spacing: 4) {
                Text(title).font(.title3.weight(.bold)).foregroundStyle(Brand.ink)
                Text(hint).font(.footnote).foregroundStyle(Brand.ink.opacity(0.8))
            }.frame(maxWidth: .infinity, minHeight: 84, alignment: .leading).padding(.horizontal, Space.m)
                .background(Brand.gold, in: RoundedRectangle(cornerRadius: 20))
        }.buttonStyle(.plain).accessibilityIdentifier(id)
    }
}

/// What the kit knows, read from the medical card, the contact, the active trip and the traveller's own text.
@MainActor private func kitSource(profile: ProfileStore, medical: MedicalStore, checkIn: CheckInStore, trips: TripsModel, places: PlacesStore, kit: KitModel) -> KitSource {
    let m = medical.card
    let hotelPin = trips.active()?.hotelPinId.flatMap { id in places.pins.first { $0.id == id } } ?? places.pins.first { $0.home }
    let hotel = hotelPin.map { $0.name + ($0.note.isEmpty ? "" : ", " + $0.note) } ?? ""
    let name = m.fullName.isEmpty ? profile.profile.name : m.fullName
    return KitSource(name: name, blood: m.bloodGroup, allergies: m.allergies, conditions: m.conditions, medicines: m.medications,
                     contacts: checkIn.state.contactPhone.isEmpty ? [] : [(checkIn.state.contactName.isEmpty ? "Contact" : checkIn.state.contactName, checkIn.state.contactPhone)],
                     language: kit.language, hotel: hotel)
}

private struct KitCardView: View {
    @Environment(ProfileStore.self) private var profile
    @Environment(MedicalStore.self) private var medical
    @Environment(CheckInStore.self) private var checkIn
    @Environment(TripsModel.self) private var trips
    @Environment(PlacesStore.self) private var places
    @Environment(KitModel.self) private var kit
    @Environment(AppNav.self) private var nav
    @State private var lang = ""

    var body: some View {
        let src = kitSource(profile: profile, medical: medical, checkIn: checkIn, trips: trips, places: places, kit: kit)
        let lines = EmergencyKit.visibleLines(src, kit.visible)
        BrandCard(title: "On a locked iPhone") {
            Text("iOS does not let an app show its own text on the lock screen, so this card lives inside Travel Buddy. To show details to a paramedic on a locked iPhone, set up Apple's Medical ID: Health app, your picture, Medical ID, and turn on Show When Locked. Travel Buddy cannot do that for you.").font(.subheadline).foregroundStyle(Brand.ivory)
            Button("Open the Health app") { if let u = URL(string: "x-apple-health://") { UIApplication.shared.open(u) } }.buttonStyle(SoftButtonStyle())
        }
        BrandCard(title: "What is shown") {
            ForEach(KitField.allCases, id: \.self) { f in
                Toggle(f.label, isOn: Binding(get: { kit.visible.contains(f) }, set: { kit.setVisible(f, $0) })).tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch).accessibilityIdentifier("kit-field-" + f.rawValue)
            }
            TextField("Language I speak", text: $lang).textFieldStyle(.roundedBorder).onSubmit { kit.setLanguage(lang) }.onAppear { lang = kit.language }
            Button("Edit my medical card and contacts") { nav.push(IosPages.medical) }.buttonStyle(SoftButtonStyle())
            Text("The hotel comes from your active trip. The contact comes from Menu > Safety and backup > SOS > Safety check-in.").font(.footnote).foregroundStyle(Brand.muted)
        }
        BrandCard(title: "My emergency card") {
            if lines.isEmpty { Text(EmergencyKit.genericText).foregroundStyle(Brand.ivory) }
            else { ForEach(lines, id: \.label) { l in Text("\(l.label): \(l.value)").font(.title3).foregroundStyle(Brand.ivory).accessibilityIdentifier("kit-line-" + l.label) } }
            Text("Show this to a doctor or ambulance crew. If no field has a value, only the generic text shows.").font(.footnote).foregroundStyle(Brand.muted)
        }
    }
}

private struct Composed: Identifiable { let text: String; var id: String { text } }

private struct KitWhereView: View {
    @Environment(ProfileStore.self) private var profile
    @Environment(MedicalStore.self) private var medical
    @Environment(CheckInStore.self) private var checkIn
    @Environment(TripsModel.self) private var trips
    @Environment(PlacesStore.self) private var places
    @Environment(KitModel.self) private var kit
    @Environment(AppNav.self) private var nav
    @State private var locator = OneShotLocation()
    @State private var working = false
    @State private var composing: Composed?
    @State private var note = ""

    var body: some View {
        let src = kitSource(profile: profile, medical: medical, checkIn: checkIn, trips: trips, places: places, kit: kit)
        BrandCard(title: "Send") {
            if checkIn.state.contactPhone.isEmpty {
                Text("No trusted contact yet. Add one so one tap opens a text to them.").foregroundStyle(Brand.ivory)
                Button("Add a trusted contact") { nav.push("Safety") }.buttonStyle(SoftButtonStyle())
            } else {
                Button(working ? "Finding my position…" : "Send my location to \(checkIn.state.contactName.isEmpty ? checkIn.state.contactPhone : checkIn.state.contactName)") { go(src, share: false) }
                    .buttonStyle(GoldButtonStyle()).disabled(working).accessibilityIdentifier("kit-send")
            }
            Button("Share where I am (other apps)") { go(src, share: true) }.buttonStyle(SoftButtonStyle()).disabled(working).accessibilityIdentifier("kit-share")
            if !note.isEmpty { Text(note).font(.footnote).foregroundStyle(Brand.danger) }
            Text("A text needs a SIM with signal. GPS works with no internet. The numbers in the text are right even if the map link cannot open offline. Travel Buddy cannot send it for you or see that it arrived: you press Send.").font(.footnote).foregroundStyle(Brand.muted)
        }
        BrandCard(title: "Remember my last position") {
            Toggle("Remember my last position", isOn: Binding(get: { kit.rememberFix }, set: { kit.setRememberFix($0) })).tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch)
            Text("Off by default. When on, the phone keeps ONE position, the last good one, saved only when you use Send my location. It lets the text say \"last known place, 2 h ago\" if GPS cannot find you. No history, no tracking in the background. Switching off deletes it.").font(.footnote).foregroundStyle(Brand.muted)
        }
        .sheet(item: $composing) { c in
            if MFMessageComposeViewController.canSendText() && !c.text.hasPrefix("\u{0}") { MessageComposer(recipient: checkIn.state.contactPhone, body: c.text) { composing = nil } }
            else { NavigationStack { VStack(spacing: 16) { Text("This device cannot send text messages. Share it another way:"); ShareLink("Share the message", item: c.text); Text(c.text).font(.footnote) }.padding() } }
        }
    }

    private func go(_ src: KitSource, share: Bool) {
        working = true; note = ""
        locator.request { loc in
            working = false
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            var place: EmergencyKit.Place?
            if let l = loc, l.horizontalAccuracy >= 0 { place = EmergencyKit.Place(lat: l.coordinate.latitude, lon: l.coordinate.longitude, accuracyM: l.horizontalAccuracy, timeMillis: Int64(l.timestamp.timeIntervalSince1970 * 1000)); kit.saveFix(place!) }
            if place == nil { place = kit.lastFix() }
            let f = DateFormatter(); f.dateFormat = "HH:mm"
            let text = place.map { EmergencyKit.locationMessage($0, nowMillis: now, timeText: f.string(from: Date(timeIntervalSince1970: Double($0.timeMillis) / 1000)), name: src.name, hotel: src.hotel) } ?? EmergencyKit.noPositionMessage(name: src.name, hotel: src.hotel)
            if place == nil { note = "The phone could not find your position, so the text has no position. Please call as well." }
            composing = Composed(text: share ? "\u{0}" + text : text)
        }
    }
}

private struct KitSayView: View {
    var body: some View { if #available(iOS 18.0, *) { KitSay18() } else { BrandCard(title: "Local language") { Text("Translated phrases need iOS 18. The English phrases are in Emergency numbers and SOS.").foregroundStyle(Brand.ivory) } } }
}

@available(iOS 18.0, *)
private struct KitSay18: View {
    @Environment(MedicalStore.self) private var medical
    @Environment(CheckInStore.self) private var checkIn
    @Environment(TripsModel.self) private var trips
    @Environment(CountryService.self) private var country
    @State private var code = ""
    @State private var done: [String: String] = [:]
    @State private var shown: Shown?
    @State private var turned = false
    @State private var problem = ""
    @State private var pt = PageTranslator()
    private struct Shown: Identifiable { let text: String; var id: String { text } }

    private var codes: [String] { LangData.suggest(trips.active()?.country ?? country.current).filter { AppleLang.supported($0) } }

    var body: some View {
        let phrases = EmergencyKit.phrases(allergies: medical.card.allergies, phone: checkIn.state.contactPhone)
        BrandCard(title: "Local language") {
            if codes.isEmpty { Text("Apple's translator has no language for this country, so the phrases are shown in English.").font(.footnote).foregroundStyle(Brand.muted) }
            else {
                Picker("Language", selection: $code) { ForEach(codes, id: \.self) { Text(LangData.name($0)).tag($0) } }.tint(Brand.gold)
            }
            if !problem.isEmpty { Text(problem).font(.footnote).foregroundStyle(Brand.danger) }
        }
        ForEach(phrases, id: \.english) { p in
            let local = done[p.english]
            Button { shown = Shown(text: (local ?? p.english) + (p.extra.isEmpty ? "" : "\n" + p.extra)) } label: {
                VStack(alignment: .leading, spacing: 4) {
                    Text(local ?? p.english).font(.title3.weight(.bold)).foregroundStyle(Brand.ivory).multilineTextAlignment(.leading)
                    if local != nil { Text(p.english).font(.footnote).foregroundStyle(Brand.muted) }
                    if !p.extra.isEmpty { Text(p.extra).font(.headline).foregroundStyle(Brand.gold) }
                }.padding(Space.m).frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading).background(Brand.card, in: RoundedRectangle(cornerRadius: 20))
            }.buttonStyle(.plain)
        }
        Text(done.isEmpty ? "English only until the language is downloaded (iOS asks the first time)." : "Translated on this phone by Apple's translator. It is a machine translation and can be imperfect, so show the English too. \"I am allergic to\" uses the allergies from your medical card.").font(.footnote).foregroundStyle(Brand.muted)
        .translationTask(pt.bridge.configuration) { s in await pt.bridge.run(s) }
        .task(id: code) { await translate(phrases) }
        .onAppear { if code.isEmpty { code = codes.first ?? "" } }
        .fullScreenCover(item: $shown) { s in
            VStack(spacing: 24) {
                Text(s.text).font(.system(size: 48, weight: .bold)).multilineTextAlignment(.center).minimumScaleFactor(0.4).frame(maxWidth: .infinity, maxHeight: .infinity).rotationEffect(.degrees(turned ? 180 : 0))
                HStack { Button("Turn around") { turned.toggle() }.buttonStyle(.bordered); Button("Close") { shown = nil; turned = false }.buttonStyle(.borderedProminent) }
            }.padding().background(Brand.obsidian.ignoresSafeArea()).foregroundStyle(Brand.ivory)
        }
    }

    private func translate(_ phrases: [EmergencyKit.Phrase]) async {
        done = [:]; problem = ""
        guard !code.isEmpty, AppleLang.supported(code) else { return }
        if #available(iOS 18.0, *) {
            for p in phrases where done[p.english] == nil {
                do { done[p.english] = try await pt.offline(p.english, "en", code) } catch { problem = "The phone could not translate. The English is shown."; break }
            }
        }
    }
}

private struct KitLostView: View {
    @Environment(TripsModel.self) private var trips
    @Environment(CountryService.self) private var country
    @Environment(DocumentStore.self) private var docs
    @Environment(MedicalStore.self) private var medical
    @Environment(AppNav.self) private var nav
    @State private var open = ""
    @State private var shownIds: Set<Int64> = []

    var body: some View {
        let iso = (trips.active()?.country.isEmpty == false ? trips.active()?.country : nil) ?? country.current ?? ""
        let name = iso.isEmpty ? "" : (Locale(identifier: "en").localizedString(forRegionCode: iso.uppercased()) ?? "")
        let nums = EmergencyData.forCountry(iso)
        let mission = IndiaMissions.forCountry(iso)
        let mine = docs.live.filter { ["Passport", "Visa", "Insurance"].contains($0.type) || EmergencyKit.isCardBlockDoc(type: $0.type, title: $0.title) }
        let hasIns = mine.contains { $0.type == "Insurance" }
        let ctx = EmergencyKit.Context(countryName: name, numbers: nums, insurer: "", insurancePhone: "", hasPolicy: hasIns, cardNotes: mine.filter { EmergencyKit.isCardBlockDoc(type: $0.type, title: $0.title) }.map { $0.title }, hotel: "", mission: mission)
        BrandCard(title: "If something is lost") {
            ForEach(EmergencyKit.situations, id: \.key) { s in
                Button { open = open == s.key ? "" : s.key } label: { Text(s.title).font(.title3.weight(.semibold)).foregroundStyle(Brand.ivory).frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading) }
                    .buttonStyle(.plain).accessibilityIdentifier("kit-situation-" + s.key)
                if open == s.key { ForEach(Array(EmergencyKit.steps(s.key, ctx).enumerated()), id: \.offset) { i, t in Text("\(i + 1). \(t)").foregroundStyle(Brand.ivory) } }
            }
        }
        BrandCard(title: "Numbers for \(name.isEmpty ? "here" : name)") {
            ForEach(nums, id: \.number) { n in
                if let u = URL(string: "tel:\(n.number.filter { !$0.isWhitespace })") { Link(destination: u) { Label("\(n.label): \(n.number)", systemImage: "phone.fill").foregroundStyle(Brand.gold).frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading) } }
            }
            Text("Confirm numbers with your hotel.").font(.footnote).foregroundStyle(Brand.muted)
        }
        BrandCard(title: "Embassy or consulate") {
            if let m = mission {
                Text("\(m.name), \(m.city)").font(.headline).foregroundStyle(Brand.ivory)
                Text(m.address).foregroundStyle(Brand.ivory)
                Text("\(m.phone) (\(m.phoneNote))").foregroundStyle(Brand.ivory)
                if let u = URL(string: "tel:\(m.phone.filter { !$0.isWhitespace })") { Link("Call \(m.phone)", destination: u).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
                Text("Indian mission. Read on its official page \(IndiaMissions.checkedOn): \(m.url). Phone numbers and addresses can change, so check the page before relying on it.").font(.footnote).foregroundStyle(Brand.muted)
                if let u = URL(string: m.url) { Link("Open the official page (needs internet)", destination: u).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
            } else {
                Text("I do not have a checked address for this country. Check your government's official travel advice site.").foregroundStyle(Brand.ivory)
                if let u = URL(string: IndiaMissions.meaUrl) { Link("India: \(IndiaMissions.meaUrl)", destination: u).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
            }
            Text(IndiaMissions.otherNationalityTemplate).font(.footnote).foregroundStyle(Brand.muted)
        }
        BrandCard(title: "My saved details") {
            if mine.isEmpty { Text("No documents saved. Save your passport and insurance in Trip > Documents so they are here.").foregroundStyle(Brand.ivory) }
            ForEach(mine) { d in
                HStack {
                    Text("\(d.title) (\(d.type))").foregroundStyle(Brand.ivory)
                    Spacer()
                    if !d.number.isEmpty { Button(shownIds.contains(d.id) ? d.number : "Show number") { if shownIds.contains(d.id) { shownIds.remove(d.id) } else { shownIds.insert(d.id) } }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
                }
            }
            Button("Open documents") { nav.open("Trip", "Docs") }.buttonStyle(SoftButtonStyle())
            Text("Numbers show only when you tap. The photo of a document stays in Documents.").font(.footnote).foregroundStyle(Brand.muted)
        }
    }
}
