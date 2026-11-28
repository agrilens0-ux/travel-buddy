import SwiftUI

/// Remembers that the welcome page was answered or skipped, so it never nags. Holds no personal detail (the name goes to ProfileStore).
enum Welcome {
    static let key = "tm_welcome_done"
    /// The first word of a name, for "Good morning, Ninad".
    static func firstName(_ full: String?) -> String { (full ?? "").split(whereSeparator: { $0.isWhitespace }).first.map(String.init) ?? "" }
}

/// The first page a new user sees: the symbol, three reasons to trust the app, and a form on a card that floats over the hero.
/// Name is enough to continue; phone and email are optional. "Skip for now" is always possible.
struct WelcomeView: View {
    var onDone: () -> Void
    @Environment(ProfileStore.self) private var profile
    @State private var name = ""
    @State private var phone = ""
    @State private var email = ""

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                VStack(alignment: .leading, spacing: 14) {
                    BuddyMark(size: 84)
                    Text("Welcome to Travel Buddy").font(Brand.display(36, weight: .bold)).foregroundStyle(Brand.ivory)
                    Text("Your travel helper that works with no signal.").font(.subheadline).foregroundStyle(Brand.ivory.opacity(0.8))
                    perk("wifi.slash", "Works offline", "Maps, phrases and your papers, with no internet")
                    perk("character.bubble", "Talk to anyone", "Speak, scan menus and signs, and translate")
                    perk("lock.fill", "Private by design", "Everything stays on this phone, encrypted")
                    perk("person.3.fill", "Travel together", "Share expenses with friends, no server")
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 24).padding(.top, 56).padding(.bottom, 72)
                .background(Brand.heroGradient)

                VStack(alignment: .leading, spacing: 12) {
                    Text("Let's get you set up").font(Brand.display(22, weight: .bold)).foregroundStyle(Brand.ivory)
                    Text("Just your name to start. It takes five seconds.").font(.subheadline).foregroundStyle(Brand.muted)
                    TextField("Your name", text: $name).textContentType(.name).brandField()
                    TextField("Phone (optional)", text: $phone).keyboardType(.phonePad).textContentType(.telephoneNumber).brandField()
                    TextField("Email (optional)", text: $email).keyboardType(.emailAddress).textInputAutocapitalization(.never).autocorrectionDisabled().textContentType(.emailAddress).brandField()
                    Button("Continue") { profile.update(name: name, phone: phone, email: email); finish() }.buttonStyle(GoldButtonStyle()).padding(.top, 4)
                    Button("Skip for now") { finish() }.frame(maxWidth: .infinity, minHeight: 40).foregroundStyle(Brand.gold)
                    Text("Saved on this phone only, in the private app folder. A travel group sees them only if you join one, and you choose what it sees. You can change them later from your name on Home.")
                        .font(.footnote).foregroundStyle(Brand.muted)
                }
                .padding(20)
                .background(Brand.card, in: RoundedRectangle(cornerRadius: 28))
                .overlay(RoundedRectangle(cornerRadius: 28).stroke(Brand.gold.opacity(0.2), lineWidth: 1))
                .shadow(color: .black.opacity(0.5), radius: 12, y: 6)
                .padding(.horizontal, 16).offset(y: -40)

                BrandFooter().offset(y: -24)
            }
        }
        .scrollDismissesKeyboard(.interactively)
        .background(Brand.obsidian.ignoresSafeArea())
    }

    private func finish() { UserDefaults.standard.set(true, forKey: Welcome.key); onDone() }

    private func perk(_ icon: String, _ title: String, _ line: String) -> some View {
        HStack(spacing: 14) {
            Image(systemName: icon).font(.body).foregroundStyle(Brand.gold).frame(width: 40, height: 40).background(Brand.gold.opacity(0.15), in: Circle())
            VStack(alignment: .leading) {
                Text(title).font(.body.weight(.semibold)).foregroundStyle(Brand.ivory)
                Text(line).font(.footnote).foregroundStyle(.white.opacity(0.8))
            }
        }
    }
}
