import Foundation

// Swift port of ui/MoreMenu.kt (NavData, TripHubData, MoreMenuData): the whole structure of the app in one place. See docs/NAVIGATION.md.
// Page names are the Android ones, so links, widgets and tests line up. `icon` is an SF Symbol name.

public struct MoreItem: Equatable {
    public let sub, title, hint, icon: String
    public init(_ sub: String, _ title: String, _ hint: String, _ icon: String) { self.sub = sub; self.title = title; self.hint = hint; self.icon = icon }
}

/// Where a request to open a page ends up.
public enum Dest: Equatable {
    /// A page shown inside a main tab (Translate > Chat, Explore > Maps, ...).
    case tab(String, String)
    /// A page opened on top of a tab. `group` is the main tab to switch to first, or nil to stay where you are.
    case page(String, String?)
    case search
}

public enum NavData {
    public static let HOME = "Home", TRANSLATE = "Translate", EXPLORE = "Explore", TRIP = "Trip", MONEY = "Money"
    public static let tabNames = [HOME, TRANSLATE, EXPLORE, TRIP, MONEY]
    public static let translateSubs = ["Speak", "Talk", "Type", "Camera"]
    public static let exploreSubs = ["Maps", "Nearby", "Places", "Guide", "Planner"]
    public static let moneySubs = ["Expenses", "Group", "Currency", "Insights"]
    public static let TRIP_HUB = "TripHub"
    public static let tripSubs = [TRIP_HUB]
    public static let tripPages = ["Plan", "Docs", "Ready", "Packing", "Trips", "Back", "PickupCard", "Compare", "Meetings", "Clients"]

    public static func subsOf(_ group: String) -> [String] {
        switch group {
        case HOME: return [HOME]
        case TRANSLATE: return translateSubs
        case EXPLORE: return exploreSubs
        case TRIP: return tripSubs
        case MONEY: return moneySubs
        default: return []
        }
    }

    public static func tabLabel(_ sub: String) -> String {
        switch sub { case "Destinations": return "Places"; case "Seasons": return "This month"; case "Trips": return "My trips"; case "Docs": return "Documents"; case "Group": return "Split"; default: return sub }
    }

    public static func pageTitle(_ page: String) -> String {
        switch page {
        case "Menu": return "Menu"
        case "Search": return "Search"
        case "Assistant": return "Ask"
        case "TripHub": return "Trip"
        case "Plan": return "My plan"
        case "Docs": return "Documents"
        case "Ready": return "Ready to go?"
        case "Packing": return "Packing"
        case "Trips": return "My trips"
        case "Back": return "Take me back"
        case "PickupCard": return "Pickup card"
        case "Compare": return "Flights and hotels"
        case "Meetings": return "Meetings"
        case "Clients": return "Clients"
        default: return MoreMenuData.title(page)
        }
    }

    /// Turns any old or new page name (and the old group name it came with) into where it lives now.
    public static func resolve(_ requestedGroup: String, _ sub: String) -> Dest {
        if sub == "Search" { return .search }
        let s: String
        switch sub {
        case "Phrases", "Chat": s = "Type"
        case "Taxi": s = "Back"
        case "Destinations", "Seasons": s = "Places"
        default: s = sub
        }
        if s == HOME { return .tab(HOME, HOME) }
        if let t = tabNames.first(where: { $0 != HOME && subsOf($0).contains(s) }) { return .tab(t, s) }
        if tripPages.contains(s) { return .page(s, TRIP) }
        if s == "Assistant" || s == "Menu" || MoreMenuData.subs.contains(s) { return .page(s, nil) }
        switch requestedGroup {
        case "AI": return .page("Assistant", nil)
        case "More": return .page("Menu", nil)
        case TRANSLATE, EXPLORE, TRIP, MONEY: return .tab(requestedGroup, subsOf(requestedGroup)[0])
        default: return .tab(HOME, HOME)
        }
    }
}

public enum TripHubData {
    public static let items: [MoreItem] = [
        MoreItem("Plan", "My plan", "Flights, hotels and things booked, with reminders", "calendar"),
        MoreItem("Docs", "Documents", "Passport, visa, tickets, insurance and cards", "doc.text.fill"),
        MoreItem("Ready", "Ready to go?", "A check of language packs, maps, money and documents", "checkmark.circle.fill"),
        MoreItem("Packing", "Packing and to-do", "What to take, and things to do before you go", "suitcase.cart.fill"),
        MoreItem("Trips", "My trips", "Trips saved or shared with you", "suitcase.fill"),
        MoreItem("PickupCard", "Pickup name card", "A big card to hold up at the airport", "person.text.rectangle.fill"),
        MoreItem("Compare", "Flights and hotels", "Open travel sites with your search filled in", "airplane"),
    ]
    public static let business: [MoreItem] = [
        MoreItem("Meetings", "Meetings", "Who you meet, notes and follow-ups", "person.3.fill"),
        MoreItem("Clients", "Clients", "People and companies you work with", "building.2.fill"),
    ]
}

public enum MoreMenuData {
    public static let sections: [(String, [MoreItem])] = [
        ("Me", [
            MoreItem("MyDetails", "My details", "Your name and contact, used on cards and groups", "person.crop.circle.fill"),
            MoreItem("Notes", "Notes", "Saved conversations, camera translations and your own notes", "note.text"),
            MoreItem("Travels", "My travels", "Days abroad and Schengen days", "airplane"),
        ]),
        ("Safety and backup", [
            MoreItem("SOS", "SOS", "Emergency numbers, medical card, tell someone", "phone.fill"),
            MoreItem("Kit", "Emergency kit", "Emergency card, send my location, local phrases, if something is lost", "cross.case.fill"),
            MoreItem("Safety", "Backup and security", "Backup, safety copies, PIN, emergency contacts", "lock.shield.fill"),
            MoreItem("Vault", "Passwords", "Saved passwords, encrypted", "key.fill"),
            MoreItem("Privacy", "Privacy and storage", "What is protected and what takes space", "hand.raised.fill"),
        ]),
        ("Offline Center", [
            MoreItem("Offline", "Offline Center", "Everything downloaded, its size, and what to get for your trip", "icloud.and.arrow.down.fill"),
            MoreItem("Languages", "Language packs", "Download languages so translation works offline", "character.book.closed.fill"),
            MoreItem("Essentials", "Country essentials", "Plugs, driving side, tipping, dialling", "powerplug.fill"),
            MoreItem("Time", "Time and calls", "Home time, other cities, jet lag", "clock.fill"),
            MoreItem("Intel", "Destination facts", "Holidays and local facts, with their source", "info.circle.fill"),
        ]),
        ("Settings", [
            MoreItem("AllSettings", "All settings", "Listening, translation, home, notifications, text size, lock", "slider.horizontal.3"),
            MoreItem("Settings", "AI settings", "Your own AI key, if you want the AI guide", "gearshape.fill"),
        ]),
        ("Help and support", [
            MoreItem("Help", "Help and support", "How-to steps, privacy, terms, about, report a problem", "lifepreserver.fill"),
        ]),
    ]

    /// Pages that open from the Help page (not listed in the Menu itself).
    public static let subPages: [(String, String)] = [
        ("HelpHowTo", "How to use the app"), ("HelpPrivacy", "Privacy policy"), ("HelpTerms", "Terms of use"),
        ("HelpAbout", "About"), ("HelpCredits", "Credits and licences"), ("HelpReport", "Report a problem"),
    ]

    /// Every page that lives in the Menu, including the pages opened from the Help page.
    public static var subs: Set<String> { Set(sections.flatMap { $0.1 }.map { $0.sub } + subPages.map { $0.0 }) }
    public static func title(_ sub: String) -> String { sections.flatMap { $0.1 }.first { $0.sub == sub }?.title ?? subPages.first { $0.0 == sub }?.1 ?? sub }
}
