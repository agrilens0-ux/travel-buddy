import SwiftUI
import TravelMateCore

/// The app shell, laid out like the Android app (docs/NAVIGATION.md): five tabs (Home, Translate, Explore, Trip, Money), a top bar on every
/// page with Search, SOS and Menu, one block of big second-level choices, and everything else opens on top with a Back arrow.
/// The duress (decoy) PIN opens a smaller shell that keeps its own plain layout.
struct RootView: View {
    var decoy = false
    @AppStorage(Welcome.key) private var welcomeDone = false
    @State private var nav = AppNav()
    var body: some View {
        Group {
            if !decoy && !welcomeDone {
                WelcomeView { welcomeDone = true }
            } else if decoy {
                TabView {
                    DecoyHomeView().tabItem { Label("Home", systemImage: "house.fill") }
                    DecoyMoneyTab().tabItem { Label("Money", systemImage: "wallet.pass.fill") }
                    DecoyTripTab().tabItem { Label("Trip", systemImage: "safari.fill") }
                    DecoyMoreView().tabItem { Label("More", systemImage: "ellipsis") }
                }
            } else {
                TabView(selection: Binding(get: { nav.tab }, set: { new in if new == nav.tab { nav.reselect(new) }; nav.tab = new })) {
                    MainTab(tab: NavData.HOME).tabItem { Label("Home", systemImage: "house.fill") }.tag(NavData.HOME)
                    MainTab(tab: NavData.TRANSLATE).tabItem { Label("Translate", systemImage: "character.bubble.fill") }.tag(NavData.TRANSLATE)
                    MainTab(tab: NavData.EXPLORE).tabItem { Label("Explore", systemImage: "safari.fill") }.tag(NavData.EXPLORE)
                    MainTab(tab: NavData.TRIP).tabItem { Label("Trip", systemImage: "suitcase.fill") }.tag(NavData.TRIP)
                    MainTab(tab: NavData.MONEY).tabItem { Label("Money", systemImage: "wallet.pass.fill") }.tag(NavData.MONEY)
                }
                .environment(nav)
                .modifier(TripLinkHandler())     // destinations package: imports a trip opened from a travelbuddy:// link or a shared trip file
            }
        }
        .brandRoot()
    }
}

// MARK: - Top bar

/// Search, a small outlined SOS and the Menu button: on every page, so help is always one tap away.
struct TopActions: View {
    @Environment(AppNav.self) private var nav
    var showSearch = true
    var showMenu = true
    var body: some View {
        HStack(spacing: 0) {
            if showSearch {
                Button { nav.open("Home", "Search") } label: { Image(systemName: "magnifyingglass").font(.title3).foregroundStyle(Brand.ivory).frame(width: Space.minTouch, height: Space.minTouch) }
                    .accessibilityLabel("Search").accessibilityIdentifier("top-search")
            }
            Button { nav.open("More", "SOS") } label: {
                Text("SOS").font(.subheadline.weight(.bold)).foregroundStyle(Brand.danger).padding(.horizontal, Space.m).frame(minHeight: 36)
                    .overlay(Capsule().stroke(Brand.danger.opacity(0.8), lineWidth: 1.5)).frame(minHeight: Space.minTouch).contentShape(Rectangle())
            }
            .accessibilityLabel("SOS").accessibilityHint("Emergency numbers and help").accessibilityIdentifier("top-sos")
            if showMenu {
                Button { nav.open("More", "Menu") } label: { Image(systemName: "line.3.horizontal").font(.title3).foregroundStyle(Brand.ivory).frame(width: Space.minTouch, height: Space.minTouch) }
                    .accessibilityLabel("Menu").accessibilityIdentifier("top-menu")
            }
        }
    }
}

/// The top bar of a main page: the title (and "Ask" on Explore, the clearer-listening microphone on Translate), then Search, SOS and Menu.
struct TopBar: View {
    let title: String
    @Environment(AppNav.self) private var nav
    @State private var hqInfo = false
    var body: some View {
        HStack(spacing: Space.s) {
            Text(title).font(Brand.display(30, weight: .bold)).foregroundStyle(Brand.ivory).lineLimit(1).minimumScaleFactor(0.7).accessibilityAddTraits(.isHeader)
            if title == NavData.EXPLORE {
                Button { nav.open("Explore", "Assistant") } label: {
                    HStack(spacing: 4) { Image(systemName: "brain.head.profile"); Text("Ask").font(.subheadline.weight(.semibold)) }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                }.accessibilityLabel("Ask").accessibilityHint("Opens the assistant").accessibilityIdentifier("top-ask")
            }
            Spacer(minLength: 0)
            if title == NavData.TRANSLATE {
                Button { hqInfo = true } label: {
                    ZStack(alignment: .topTrailing) {
                        Image(systemName: "mic.fill").font(.title3).foregroundStyle(Brand.muted).frame(width: Space.minTouch, height: Space.minTouch)
                        Text("HQ").font(.system(size: 9, weight: .bold)).foregroundStyle(Brand.muted).padding(.horizontal, 3).overlay(Capsule().stroke(Brand.muted, lineWidth: 1)).offset(x: -4, y: 8)
                    }
                }
                .accessibilityLabel("Clearer listening, off").accessibilityHint("Not available on iPhone yet").accessibilityIdentifier("top-hq")
            }
            TopActions()
        }
        .padding(.leading, Space.screen).padding(.trailing, Space.xs)
        .sheet(isPresented: $hqInfo) { HqInfoSheet() }
    }
}

/// What the "HQ" microphone says on iPhone. Honest: the clearer-listening model is Android-only for now.
struct HqInfoSheet: View {
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        VStack(alignment: .leading, spacing: Space.m) {
            Text("Clearer listening is Android-only for now").font(Brand.display(26, weight: .bold)).foregroundStyle(Brand.ivory)
            Text("On Android this is an optional speech model you can download for clearer listening in Speak and Talk.").font(.body).foregroundStyle(Brand.ivory)
            Text("On iPhone, Speak and Talk use Apple's own speech recognition, which is built in. It can work offline for many languages once the language is downloaded in iOS Settings. Nothing is switched on or downloaded here.").font(.body).foregroundStyle(Brand.muted)
            Spacer(minLength: 0)
            Button("Got it") { dismiss() }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("hq-close")
        }
        .padding(Space.xl).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading).background(Brand.obsidian.ignoresSafeArea()).presentationDetents([.medium])
    }
}

extension View {
    /// The top bar of a page opened on top of a tab: Back and the title from the system bar, then Search, SOS and Menu.
    func pageBar(title: String, showSearch: Bool = true, showMenu: Bool = true) -> some View {
        self.navigationTitle(title).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { TopActions(showSearch: showSearch, showMenu: showMenu) } }
    }
}

// MARK: - A main tab

struct MainTab: View {
    let tab: String
    @Environment(AppNav.self) private var nav

    var body: some View {
        let subs = NavData.subsOf(tab)
        let cur = nav.sub(tab)
        NavigationStack(path: nav.pathBinding(tab)) {
            VStack(spacing: 0) {
                TopBar(title: tab)
                if subs.count > 1 {
                    SegmentedTabs(labels: subs, selected: cur) { nav.pick(tab, $0) }
                        .padding(.horizontal, Space.screen).padding(.top, Space.xs).padding(.bottom, Space.s)
                }
                content(cur).id(cur).frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .toolbar(.hidden, for: .navigationBar).brandPage()
            .navigationDestination(for: PageRoute.self) { PageScreen(page: $0.page) }
        }
    }

    @ViewBuilder private func content(_ sub: String) -> some View {
        switch tab {
        case NavData.HOME: HomeView()
        case NavData.TRANSLATE: TranslateContent(sub: sub)
        case NavData.EXPLORE: ExploreContent(sub: sub)
        case NavData.TRIP: TripDashboardView()
        default: MoneyContent(sub: sub)
        }
    }
}

struct TranslateContent: View {
    let sub: String
    var body: some View {
        if #available(iOS 18.0, *) {
            switch sub {
            case "Talk": TalkView()
            case "Chat": ChatTab()
            case "Camera": CameraTranslateView()
            default: SpeakView()
            }
        } else { Needs18() }
    }
}

/// Chat: type a sentence to translate it, or pick a ready-made phrase (Phrases lives inside Chat, as on Android).
@available(iOS 18.0, *)
struct ChatTab: View {
    @Environment(AppNav.self) private var nav
    var body: some View {
        VStack(spacing: Space.s) {
            SegmentedTabs(labels: ["Type", "Phrases"], selected: nav.chatPhrases ? "Phrases" : "Type") { nav.chatPhrases = $0 == "Phrases" }
                .padding(.horizontal, Space.screen)
            Group { if nav.chatPhrases { PhrasebookView() } else { TextTranslateView() } }.frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }
}

struct ExploreContent: View {
    let sub: String
    @Environment(AppNav.self) private var nav
    var body: some View {
        switch sub {
        case "Nearby": NearbyHost(category: nav.nearbyCategory, openId: nav.nearbyOpenId)
        case "Places": PlacesTab()
        case "Guide": AskGuideView(kind: .guide)
        case "Planner": PlannerTab()
        default: MapScreen()
        }
    }
}

/// Nearby, opened on a category (a Home tile) or on one saved place (Around you now). The request is used once.
struct NearbyHost: View {
    let category: String?
    let openId: Int64?
    @Environment(AppNav.self) private var nav
    var body: some View {
        NearbyView(initial: category, openId: openId).task { nav.nearbyCategory = nil; nav.nearbyOpenId = nil }
    }
}

/// Places: one page with a switch, "All places" (Destinations) or "This month" (Seasons).
struct PlacesTab: View {
    @Environment(AppNav.self) private var nav
    var body: some View {
        VStack(spacing: Space.s) {
            SegmentedTabs(labels: ["All places", "This month"], selected: nav.placesThisMonth ? "This month" : "All places") { nav.placesThisMonth = $0 == "This month" }
                .padding(.horizontal, Space.screen)
            Group {
                if nav.placesThisMonth { MonthGuideView(onOpenPlanner: openPlanner) } else { DestinationsView(onOpenPlanner: openPlanner) }
            }.frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }
    /// "See a sample itinerary" and "Add to my trip planner" open the Planner on that country.
    private func openPlanner(_ iso: String) { nav.plannerCountry = iso; nav.open("Explore", "Planner") }
}

/// The trip planner, with the two AI helpers that used to sit in the AI tab.
struct PlannerTab: View {
    @Environment(AppNav.self) private var nav
    var body: some View {
        VStack(spacing: Space.s) {
            HStack(spacing: Space.s) {
                NavigationLink { PlanDayView() } label: { Text("Plan my day").frame(maxWidth: .infinity) }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("planner-day")
                NavigationLink { InsightView() } label: { Text("What might they mean?").lineLimit(1).minimumScaleFactor(0.8).frame(maxWidth: .infinity) }.buttonStyle(SoftButtonStyle())
            }.padding(.horizontal, Space.screen)
            TripPlannerView(initialCountry: nav.plannerCountry).frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }
}

struct MoneyContent: View {
    let sub: String
    @Environment(AppNav.self) private var nav
    var body: some View {
        switch sub {
        case "Group": GroupListView()
        case "Currency": CurrencyView()
        case "Insights": InsightsView()
        default: ExpensesView(focusAdd: nav.focusAddExpense)
        }
    }
}

// MARK: - Pages opened on top of a tab

struct PageScreen: View {
    let page: String
    var body: some View {
        content.pageBar(title: IosPages.title(page), showSearch: page != "Search", showMenu: page != "Menu").brandPage()
    }

    @ViewBuilder private var content: some View {
        switch page {
        case "Plan": PlanView()
        case "Docs": DocumentsView()
        case "Ready": ReadinessView()
        case "Packing": PackingView()
        case "Trips": MyTripsView()
        case "Back": TakeMeBackView()
        case "PickupCard": PickupCardView()
        case "Meetings", "Clients": ClientsView()
        case "Menu": MenuView()
        case "Assistant": AssistantView()
        case "Search": SearchView()
        case "SOS": SosView()
        case "Safety": SecurityView()
        case "Vault": PasswordsInfoView()
        case "Privacy": PrivacyStorageView()
        case "Notes": NotesView()
        case "Languages": LanguagePacksView()
        case "Essentials", "Intel": CountryGuideView()
        case "Time": TimeView()
        case "Travels": TravelsView()
        case "MyDetails": MyDetailsView()
        case "Settings": AiSettingsView()
        case "Offline": OfflineCenterView()
        case "AllSettings": AllSettingsView()
        case "Help": HelpView()
        case "HelpHowTo": HelpDocView(file: "howto")
        case "HelpPrivacy": HelpDocView(file: "privacy")
        case "HelpTerms": HelpDocView(file: "terms")
        case "HelpCredits": HelpDocView(file: "credits")
        case "HelpAbout": AboutView()
        case "HelpReport": ReportProblemView()
        case IosPages.savedPlaces: PlacesView()
        case IosPages.directions: DirectionsView()
        case IosPages.medical: MedicalCardView()
        case IosPages.tripSheet: TripSheetView()
        case IosPages.allowance: AllowanceView()
        case IosPages.payCompare: PaymentCompareView()
        default: EmptyView()
        }
    }
}

/// Pages that exist only on iPhone (they are not in the Android navigation table), opened from the Trip list and Money pages.
enum IosPages {
    static let savedPlaces = "SavedPlaces", directions = "Directions", medical = "Medical", tripSheet = "TripSheet", allowance = "Allowance", payCompare = "PayCompare"
    static func title(_ page: String) -> String {
        switch page {
        case savedPlaces: return "Saved places"
        case directions: return "Directions"
        case medical: return "Medical card"
        case tripSheet: return "Trip sheet (PDF)"
        case allowance: return "Daily allowance"
        case payCompare: return "Card, ATM or desk?"
        default: return NavData.pageTitle(page)
        }
    }
}

/// The Menu (top bar, right): three headings, then About.
struct MenuView: View {
    @Environment(AppNav.self) private var nav
    var body: some View {
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "Menu", subtitle: "Everything else, in one place", icon: "line.3.horizontal")
                ForEach(Array(MoreMenuData.sections.enumerated()), id: \.offset) { _, section in
                    BrandCard(title: section.0) {
                        ForEach(section.1, id: \.sub) { it in NavRow(icon: it.icon, title: it.title, hint: it.hint) { nav.open("More", it.sub) } }
                    }
                }
                BrandCard(title: "About") {
                    let v = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
                    Text("Travel Buddy \(v)").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                    Text("Made for travellers. Your data stays on this phone.").font(.footnote).foregroundStyle(Brand.muted)
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
    }
}

/// The Trip tab: one page that lists everything about your own trip. A gold "Take me back" button, then one line each.
struct TripHubView: View {
    @Environment(AppNav.self) private var nav
    @Environment(TripSettings.self) private var settings
    var body: some View {
        ScrollView {
            VStack(spacing: Space.between) {
                Button { nav.open("Trip", "Back") } label: { Label("Take me back to my hotel", systemImage: "location.north.fill") }
                    .buttonStyle(GoldButtonStyle()).accessibilityIdentifier("take-me-back")
                BrandCard(title: "My trip") {
                    ForEach(TripHubData.items + (settings.mode == .business ? TripHubData.business : []), id: \.sub) { it in
                        NavRow(icon: it.icon, title: it.title, hint: it.hint) { nav.open("Trip", it.sub) }
                    }
                }
                BrandCard(title: "More for your trip") {
                    NavRow(icon: "mappin.circle.fill", title: "Saved places", hint: "Your pins on the map") { nav.push(IosPages.savedPlaces) }
                    NavRow(icon: "arrow.triangle.turn.up.right.diamond.fill", title: "Directions", hint: "A route to a saved place") { nav.push(IosPages.directions) }
                    NavRow(icon: "cross.case.fill", title: "Medical card", hint: "Allergies and conditions, for a doctor") { nav.push(IosPages.medical) }
                    NavRow(icon: "doc.richtext.fill", title: "Trip sheet (PDF)", hint: "One page to print or share") { nav.push(IosPages.tripSheet) }
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
    }
}

/// Passwords are kept in the backup but there is no passwords screen on iPhone yet. Says so plainly.
struct PasswordsInfoView: View {
    var body: some View {
        ContentUnavailableView("Passwords are not on iPhone yet", systemImage: "key.fill", description: Text("Saved passwords from an Android backup are kept inside your backup, encrypted, and go back into the next backup you make here. A screen to read them is coming in a later version."))
    }
}

/// Language packs: on iPhone, Apple's translator downloads a language the first time you use it.
struct LanguagePacksView: View {
    var body: some View {
        List {
            Section("Languages on this iPhone") {
                Text("Translation uses Apple's translator. iOS asks to download a language the first time you translate into it, and after that it works offline.").foregroundStyle(Brand.ivory)
                Text("You can also manage downloaded languages in iOS Settings, under Apps, Translate.").font(.footnote).foregroundStyle(Brand.muted)
            }
            Section { NavigationLink("Open the phrasebook") { if #available(iOS 18.0, *) { PhrasebookView() } else { Needs18() } } }
        }.scrollContentBackground(.hidden)
    }
}

// MARK: - The decoy shell (its own small layout, unchanged in spirit)

/// The row of sub-tab names under the top bar, with a gold underline on the open one. Used only by the decoy.
struct SubTabBar: View {
    let names: [String]
    let selected: String
    let pick: (String) -> Void

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                ForEach(names, id: \.self) { n in
                    let on = n == selected
                    Button { pick(n) } label: {
                        VStack(spacing: 8) {
                            Text(n).font(.subheadline.weight(on ? .semibold : .regular)).foregroundStyle(on ? Brand.gold : Brand.muted).lineLimit(1).padding(.top, 12)
                            Rectangle().fill(on ? Brand.gold : Color.clear).frame(height: 2)
                        }.frame(maxWidth: .infinity).contentShape(Rectangle())
                    }
                    .buttonStyle(.plain).accessibilityIdentifier("sub-" + n).accessibilityLabel(n).accessibilityAddTraits(on ? .isSelected : [])
                }
            }
            Rectangle().fill(Brand.gold.opacity(0.18)).frame(height: 1)
        }
        .background(Brand.obsidian)
    }
}

struct SubTabHost<Content: View>: View {
    let title: String
    let names: [String]
    @ViewBuilder var content: (String) -> Content
    @State private var selected = ""

    var body: some View {
        let cur = names.contains(selected) ? selected : (names.first ?? "")
        NavigationStack {
            VStack(spacing: 0) {
                SubTabBar(names: names, selected: cur) { selected = $0 }
                content(cur).id(cur).frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .navigationTitle(title).navigationBarTitleDisplayMode(.inline).brandPage()
        }
    }
}

struct DecoyMoneyTab: View {
    var body: some View {
        SubTabHost(title: "Money", names: ["Expenses", "Currency"]) { name in
            if name == "Currency" { CurrencyView() } else { ExpensesView() }
        }
    }
}

struct DecoyTripTab: View {
    var body: some View {
        SubTabHost(title: "Trip", names: ["Plan", "Docs"]) { name in
            if name == "Docs" { DocumentsView() } else { PlanView() }
        }
    }
}

struct DecoyMoreView: View {
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: Space.between) {
                    BrandHeader(title: "More", subtitle: "Money, papers, safety and settings", icon: "square.grid.2x2.fill")
                    BrandCard(title: "Safety") {
                        NavigationLink { SosView() } label: {
                            HStack(spacing: 14) {
                                Image(systemName: "phone.fill").font(.title3).foregroundStyle(Brand.gold).frame(width: 30)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("SOS").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                                    Text("Emergency numbers, medical card, tell someone").font(.footnote).foregroundStyle(Brand.muted)
                                }
                                Spacer(minLength: 0)
                            }.padding(.vertical, 8)
                        }.buttonStyle(.plain)
                    }
                    BrandFooter()
                }
                .padding(.horizontal, 16).padding(.top, 4)
            }
            .brandPage().navigationTitle("More").navigationBarTitleDisplayMode(.inline).toolbar(.hidden, for: .navigationBar)
        }
    }
}
