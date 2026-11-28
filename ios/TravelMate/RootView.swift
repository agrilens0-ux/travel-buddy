import SwiftUI
import TravelMateCore

/// The app shell, laid out like the Android app: five tabs (Home, Money, Translate, Trip, More). Money, Translate, AI and Trip have
/// a row of sub-tabs under the top bar, the same names as on Android. The duress (decoy) PIN opens a smaller shell.
struct RootView: View {
    var decoy = false
    @AppStorage(Welcome.key) private var welcomeDone = false
    var body: some View {
        Group {
            if !decoy && !welcomeDone {
                WelcomeView { welcomeDone = true }
            } else if decoy {
                TabView {
                    HomeView(decoy: true).tabItem { Label("Home", systemImage: "house.fill") }
                    MoneyTab(decoy: true).tabItem { Label("Money", systemImage: "wallet.pass.fill") }
                    TripTab(decoy: true).tabItem { Label("Trip", systemImage: "safari.fill") }
                    MoreView(decoy: true).tabItem { Label("More", systemImage: "ellipsis") }
                }
            } else {
                TabView {
                    HomeView().tabItem { Label("Home", systemImage: "house.fill") }
                    MoneyTab().tabItem { Label("Money", systemImage: "wallet.pass.fill") }
                    TranslateTab().tabItem { Label("Translate", systemImage: "character.bubble.fill") }
                    TripTab().tabItem { Label("Trip", systemImage: "safari.fill") }
                    MoreView().tabItem { Label("More", systemImage: "ellipsis") }
                }
            }
        }
        .brandRoot()
    }
}

// MARK: - Sub-tabs

/// The row of sub-tab names under the top bar, with a gold underline on the open one (the Android TabRow).
struct SubTabBar: View {
    let names: [String]
    let selected: String
    let pick: (String) -> Void

    var body: some View {
        VStack(spacing: 0) {
            if names.count <= 3 { HStack(spacing: 0) { items(fill: true) } }
            else { ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 0) { items(fill: false) }.padding(.horizontal, 6) } }
            Rectangle().fill(Brand.gold.opacity(0.18)).frame(height: 1)
        }
        .background(Brand.obsidian)
    }

    @ViewBuilder private func items(fill: Bool) -> some View {
        ForEach(names, id: \.self) { n in
            let on = n == selected
            Button { pick(n) } label: {
                VStack(spacing: 8) {
                    Text(n).font(.subheadline.weight(on ? .semibold : .regular)).foregroundStyle(on ? Brand.gold : Brand.muted).lineLimit(1).padding(.top, 12)
                    Rectangle().fill(on ? Brand.gold : Color.clear).frame(height: 2)
                }
                .padding(.horizontal, fill ? 0 : 16).frame(maxWidth: fill ? .infinity : nil).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityIdentifier("sub-" + n).accessibilityLabel(n).accessibilityAddTraits(on ? .isSelected : [])
        }
        .modifier(TripLinkHandler())     // destinations package: imports a trip opened from a travelbuddy:// link or a shared trip file
    }
}

/// One bottom tab with its own navigation and a row of sub-tabs.
struct SubTabHost<Content: View>: View {
    let title: String
    let names: [String]
    @ViewBuilder var content: (String) -> Content
    @State private var selected = ""

    var body: some View {
        let cur = names.contains(selected) ? selected : (names.first ?? "")
        NavigationStack {
            VStack(spacing: 0) {
                if names.count > 1 { SubTabBar(names: names, selected: cur) { selected = $0 } }
                content(cur).id(cur).frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .navigationTitle(title).navigationBarTitleDisplayMode(.inline).brandPage()
        }
    }
}

// MARK: - The tabs

struct MoneyTab: View {
    var decoy = false
    var body: some View {
        SubTabHost(title: "Money", names: decoy ? ["Expenses", "Currency"] : ["Expenses", "Group", "Currency" /* MONEY-AGENT: add "Insights" here and in the switch */]) { name in
            switch name {
            case "Group": GroupListView()
            case "Currency": CurrencyView()
            default: ExpensesView()
            }
        }
    }
}

struct TranslateTab: View {
    var body: some View {
        SubTabHost(title: "Translate", names: ["Speak", "Talk", "Camera", "Phrases"]) { name in
            if #available(iOS 18.0, *) {
                switch name {
                case "Talk": TalkView()
                case "Camera": CameraTranslateView()
                case "Phrases": PhrasebookView()
                default: TextTranslateView()
                }
            } else { Needs18() }
        }
    }
}


struct TripTab: View {
    var decoy = false
    @Environment(TripSettings.self) private var settings
    // Meetings and Clients are business tools: they are tabs only in Business mode (as on Android)
    private var names: [String] {
        if decoy { return ["Plan", "Docs"] }
        return ["Maps", "Nearby", "Back", "Plan"] + (settings.mode == .business ? ["Meetings", "Clients"] : []) + ["Ready", "Packing"]
    }
    var body: some View {
        SubTabHost(title: "Trip", names: names) { name in
            switch name {
            case "Maps": MapScreen()
            case "Nearby": NearbyView()
            case "Back": TakeMeBackView()
            case "Meetings", "Clients": ClientsView()
            case "Ready": ReadinessView()
            case "Packing": PackingView()
            case "Docs": DocumentsView()
            default: PlanView()
            }
        }
    }
}

// MARK: - More

/// A tab that is not built yet. Says so plainly.
struct Placeholder: View {
    let title: String
    var body: some View {
        NavigationStack {
            ContentUnavailableView("\(title) is not built on iPhone yet", systemImage: "hammer", description: Text("It exists in the Android app and is coming in a later stage."))
                .navigationTitle(title)
        }
    }
}

/// One row of the More menu: a gold icon, the name, one line of explanation. Add a screen with one `MoreRow` line inside its section.
struct MoreRow<Dest: View>: View {
    let title: String
    let hint: String
    let icon: String
    @ViewBuilder var dest: () -> Dest
    var body: some View {
        NavigationLink { dest() } label: {
            HStack(spacing: 14) {
                Image(systemName: icon).font(.title3).foregroundStyle(Brand.gold).frame(width: 30)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                    Text(hint).font(.footnote).foregroundStyle(Brand.muted).multilineTextAlignment(.leading)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right").font(.footnote).foregroundStyle(Brand.muted)
            }
            .padding(.vertical, 8).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityIdentifier("more-" + title).accessibilityLabel(title)
    }
}

struct MoreView: View {
    var decoy = false
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    BrandHeader(title: "More", subtitle: "Money, papers, safety and settings", icon: "square.grid.2x2.fill")
                    if decoy {
                        BrandCard(title: "Safety") {
                            MoreRow(title: "SOS", hint: "Emergency numbers, medical card, tell someone", icon: "phone.fill") { SosView() }
                        }
                    } else {
                        // ---- SECTION: AI helpers (on iPhone these live here because the tab bar holds at most five tabs; on Android they are the AI tab) ----
                        BrandCard(title: "AI and planning") {
                            MoreRow(title: "Assistant", hint: "Ask in plain words, works with no internet", icon: "sparkles") { AssistantView() }
                            MoreRow(title: "Guide", hint: "Ask the AI guide (needs your own key)", icon: "brain.head.profile") { AskGuideView(kind: .guide) }
                            MoreRow(title: "Trip planner", hint: "A day-by-day plan with the estimated spending", icon: "map.fill") { TripPlannerView() }
                            MoreRow(title: "Plan my day", hint: "A relaxed day around your hotel", icon: "sun.max.fill") { PlanDayView() }
                            MoreRow(title: "What might they mean?", hint: "Understand a sign or a message", icon: "questionmark.bubble.fill") { InsightView() }
                        }
                        // ---- SECTION: Places and trips (Destinations, Where to go this month, My trips: added by their agents) ----
                        BrandCard(title: "Places and trips") {
                            MoreRow(title: "Destinations", hint: "Handpicked places around the world, with their best months", icon: "globe.europe.africa.fill") { DestinationsView() }
                            MoreRow(title: "Where to go this month", hint: "The best places for every month", icon: "calendar") { MonthGuideView() }
                            MoreRow(title: "My trips", hint: "A trip file from an agent, friend or family, day by day", icon: "suitcase.fill") { MyTripsView() }
                            MoreRow(title: "Pickup name card", hint: "A big card to hold up at the airport", icon: "person.text.rectangle.fill") { PickupCardView() }
                        }
                        // ---- SECTION: Papers and travel info ----
                        BrandCard(title: "Papers and travel info") {
                            MoreRow(title: "Documents", hint: "Passport, visa, tickets, insurance and cards", icon: "doc.text.fill") { DocumentsView() }
                            MoreRow(title: "Notes", hint: "Saved conversations, camera translations and your own notes", icon: "note.text") { NotesView() }
                            MoreRow(title: "Country essentials", hint: "Plugs, driving side, tipping, dialling", icon: "powerplug.fill") { CountryGuideView() }
                            MoreRow(title: "Time and calls", hint: "Home time, other cities, jet lag", icon: "clock.fill") { TimeView() }
                            MoreRow(title: "My travels", hint: "Days abroad and Schengen days", icon: "airplane") { TravelsView() }
                        }
                        // ---- SECTION: Safety ----
                        BrandCard(title: "Safety") {
                            MoreRow(title: "SOS", hint: "Emergency numbers, medical card, tell someone", icon: "phone.fill") { SosView() }
                            MoreRow(title: "Backup and security", hint: "Backup, safety copies, PIN, emergency contacts", icon: "lock.shield.fill") { SecurityView() }
                            MoreRow(title: "Privacy and storage", hint: "What is protected and what takes space", icon: "hand.raised.fill") { PrivacyStorageView() }
                        }
                        // ---- SECTION: App ----
                        BrandCard(title: "App") {
                            MoreRow(title: "AI settings", hint: "Your own AI key, if you want the AI guide", icon: "gearshape.fill") { AiSettingsView() }
                        }
                        // ---- SECTION: iPhone tools (screens that exist on iPhone and are not in the Android menu; each moves when it gets its proper home) ----
                        BrandCard(title: "More tools") {
                            MoreRow(title: "Search everything", hint: "Find anything saved on this phone", icon: "magnifyingglass") { SearchView() }
                            MoreRow(title: "Saved places", hint: "Your pins on the map", icon: "mappin.circle.fill") { PlacesView() }
                            MoreRow(title: "Directions", hint: "A route to a saved place", icon: "arrow.triangle.turn.up.right.diamond.fill") { DirectionsView() }
                            MoreRow(title: "Taxi card", hint: "Show the driver where to go", icon: "car.fill") { TaxiCardView() }
                            MoreRow(title: "Medical card", hint: "Allergies and conditions, for a doctor", icon: "cross.case.fill") { MedicalCardView() }
                            MoreRow(title: "Daily allowance", hint: "What you may spend each day", icon: "banknote.fill") { AllowanceView() }
                            MoreRow(title: "Card, ATM or desk?", hint: "Where money costs least", icon: "creditcard.fill") { PaymentCompareView() }
                            MoreRow(title: "Trip sheet (PDF)", hint: "One page to print or share", icon: "doc.richtext.fill") { TripSheetView() }
                        }
                    }
                    BrandFooter()
                }
                .padding(.horizontal, 16).padding(.top, 4)
            }
            .brandPage().navigationTitle("More").navigationBarTitleDisplayMode(.inline).toolbar(.hidden, for: .navigationBar)
        }
    }
}
