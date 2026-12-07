import SwiftUI
import MessageUI
import CoreLocation
import TravelMateCore

struct SosView: View {
    @State private var country = Locale.current.region?.identifier.lowercased() ?? ""
    private let codes = ["us", "ca", "gb", "ie", "au", "nz", "in", "vn", "th", "id", "my", "sg", "jp", "kr", "cn", "hk", "tw", "ae", "sa", "qa", "kw", "il", "tr", "ua", "ru", "fr", "de", "ch", "no", "es", "it", "nl", "be", "at", "pl", "cz", "hu", "ro", "gr", "se", "dk", "fi", "pt", "mx", "ph", "br", "cl", "co", "ar", "za", "ke", "ng", "tz", "pk", "bd", "lk"]

    var body: some View {
        List {
            Section("Emergency numbers") {
                Picker("Country", selection: $country) {
                    if !codes.contains(country) { Text("Other (112)").tag(country) }
                    ForEach(codes, id: \.self) { Text(Locale.current.localizedString(forRegionCode: $0.uppercased()) ?? $0.uppercased()).tag($0) }
                }
                ForEach(EmergencyData.forCountry(country), id: \.number) { n in
                    if let url = URL(string: "tel:\(n.number)") { Link(destination: url) { HStack { Text(n.label); Spacer(); Text(n.number).bold() } } }
                }
                Text("Numbers can change. Confirm locally. This works offline.").font(.footnote).foregroundStyle(.secondary)
            }
            Section { NavigationLink("Emergency kit: card, location, phrases, lost items") { EmergencyKitView() } }
            Section("Show someone nearby") {
                ForEach(EmergencyData.helpPhrases, id: \.self) { p in NavigationLink(p) { BigPhrase(text: p) } }
            }
            Section { NavigationLink("Safety check-in") { CheckInView() }; NavigationLink("If my phone is lost") { LostPhoneView() } }
        }.navigationTitle("SOS")
    }
}

struct BigPhrase: View {
    let text: String
    var body: some View { Text(text).font(.system(size: 44, weight: .bold)).multilineTextAlignment(.center).padding().frame(maxWidth: .infinity, maxHeight: .infinity) }
}

struct LostPhoneView: View {
    @State private var done: Set<Int> = []
    var body: some View {
        List {
            Section("Before the trip") { ForEach(Array(CheckInLogic.prepSteps.enumerated()), id: \.offset) { i, s in check(i, s) } }
            Section("If it is lost or stolen, in this order") { ForEach(Array(CheckInLogic.lostPhoneSteps.enumerated()), id: \.offset) { i, s in check(100 + i, s) } }
        }.navigationTitle("Lost phone")
    }
    private func check(_ id: Int, _ s: String) -> some View {
        Button { if done.contains(id) { done.remove(id) } else { done.insert(id) } } label: {
            HStack(alignment: .top) { Image(systemName: done.contains(id) ? "checkmark.circle.fill" : "circle"); Text(s).foregroundStyle(.primary).multilineTextAlignment(.leading) }
        }
    }
}

struct CheckInView: View {
    @Environment(CheckInStore.self) private var store
    @Environment(ProfileStore.self) private var profile
    @State private var contactName = ""
    @State private var contactPhone = ""
    @State private var composing: String?
    @State private var locator = OneShotLocation()
    @State private var preparing = false
    @State private var note = ""

    var body: some View {
        TimelineView(.periodic(from: .now, by: 30)) { _ in
            Form {
                Section { Toggle("Safety check-in", isOn: Binding(get: { store.state.enabled }, set: { store.setEnabled($0) })) }
                if store.state.enabled {
                    if store.active {
                        Section("Running") {
                            Text(store.remaining()).font(.title2.bold()).foregroundStyle(store.isDue() ? .red : .primary)
                            Button("I'm okay") { store.imOkay() }.buttonStyle(.borderedProminent)
                            Button("Add 1 hour") { store.extend(minutes: 60) }
                            if store.isDue() { Button(preparing ? "Getting my position…" : "Prepare a message to my contact") { prepare() }.disabled(preparing || store.state.contactPhone.isEmpty) }
                        }
                    } else {
                        Section("I will be fine for…") {
                            HStack { Button("−") { store.setMinutes(CheckInLogic.stepDown(store.state.minutes)) }.buttonStyle(.bordered); Spacer(); Text(CheckInLogic.choiceLabel(store.state.minutes)).font(.title2.bold()); Spacer(); Button("+") { store.setMinutes(CheckInLogic.stepUp(store.state.minutes)) }.buttonStyle(.bordered) }
                            ForEach(CheckInLogic.choices, id: \.self) { m in Button(CheckInLogic.choiceLabel(m)) { store.setMinutes(m) } }
                            Toggle("Start again after I tap I'm okay", isOn: Binding(get: { store.state.repeatAfter }, set: { store.setRepeat($0) }))
                            Button("Start check-in") { store.start() }.buttonStyle(.borderedProminent)
                        }
                    }
                    Section("Trusted contact") {
                        TextField("Name", text: $contactName); TextField("Phone number", text: $contactPhone).keyboardType(.phonePad)
                        Button("Save contact") { store.setContact(name: contactName, phone: contactPhone) }
                    }
                }
                Section { Text("Travel Buddy cannot send the message by itself. When time is up it prepares the text with your last known position, and you tap Send. It cannot help if the phone is lost, off or has no signal.").font(.footnote).foregroundStyle(.secondary); if !note.isEmpty { Text(note).font(.footnote) } }
            }
        }
        .navigationTitle("Safety check-in")
        .onAppear { contactName = store.state.contactName; contactPhone = store.state.contactPhone }
        .sheet(item: Binding(get: { composing.map { Composed(text: $0) } }, set: { if $0 == nil { composing = nil } })) { c in
            if MFMessageComposeViewController.canSendText() { MessageComposer(recipient: store.state.contactPhone, body: c.text) { composing = nil } }
            else { NavigationStack { VStack(spacing: 16) { Text("This device cannot send text messages. Share it another way:"); ShareLink("Share the message", item: c.text); Text(c.text).font(.footnote) }.padding() } }
        }
    }

    private struct Composed: Identifiable { let text: String; var id: String { text } }

    private func prepare() {
        preparing = true
        locator.request { loc in
            preparing = false
            let age = loc.map { Int64(max(0, -$0.timestamp.timeIntervalSinceNow) / 60) } ?? 0
            let text = CheckInLogic.alertText(timeText: CheckInLogic.choiceLabel(store.state.minutes), name: profile.profile.name, lat: loc?.coordinate.latitude, lon: loc?.coordinate.longitude,
                                              accuracyM: loc.map { Float($0.horizontalAccuracy) }, ageMinutes: age)
            composing = text
        }
    }
}

struct MessageComposer: UIViewControllerRepresentable {
    let recipient: String; let body: String; let done: () -> Void
    func makeUIViewController(context: Context) -> MFMessageComposeViewController {
        let c = MFMessageComposeViewController(); c.recipients = [recipient]; c.body = body; c.messageComposeDelegate = context.coordinator; return c
    }
    func updateUIViewController(_ u: MFMessageComposeViewController, context: Context) {}
    func makeCoordinator() -> Coord { Coord(done) }
    final class Coord: NSObject, MFMessageComposeViewControllerDelegate {
        let done: () -> Void; init(_ d: @escaping () -> Void) { done = d }
        func messageComposeViewController(_ c: MFMessageComposeViewController, didFinishWith r: MessageComposeResult) { c.dismiss(animated: true); done() }
    }
}
