import SwiftUI
import Observation
import TravelMateCore

/// A page opened on top of a tab (it shows a Back arrow). `page` is the Android page name (see docs/NAVIGATION.md).
struct PageRoute: Hashable { let page: String }

/// Where the app is: the bottom tab, the second-level choice in each tab and the pages opened on top. Every button, tile, search result and
/// old link goes through `open(group, sub)`, which uses the same `NavData.resolve` table as Android.
@Observable
final class AppNav {
    var tab = NavData.HOME
    private(set) var subs: [String: String] = [:]
    var paths: [String: NavigationPath] = [:]
    /// Small details a request can carry to the page it opens (read by the page, then cleared).
    var nearbyCategory: String?
    var nearbyOpenId: Int64?
    var focusAddExpense = false
    var plannerCountry: String?
    /// A search to fill in on the Flights and hotels page (from a Place or the Trip planner); read by the page, then cleared.
    var compareRequest: CompareRequest?
    /// Switches the Places page between "All places" and "This month", and Chat between typing and Phrases.
    var placesThisMonth = false
    var chatPhrases = false

    func sub(_ tab: String) -> String { subs[tab].flatMap { NavData.subsOf(tab).contains($0) ? $0 : nil } ?? NavData.subsOf(tab).first ?? tab }
    func pick(_ tab: String, _ sub: String) { subs[tab] = sub; chatPhrases = false; placesThisMonth = false }

    func pathBinding(_ tab: String) -> Binding<NavigationPath> {
        Binding(get: { self.paths[tab] ?? NavigationPath() }, set: { self.paths[tab] = $0 })
    }

    /// Tapping the tab you are on returns to its first page.
    func reselect(_ tab: String) { paths[tab] = NavigationPath(); subs[tab] = nil }

    func push(_ page: String) { var p = paths[tab] ?? NavigationPath(); p.append(PageRoute(page: page)); paths[tab] = p }

    func open(_ group: String, _ sub: String, arg: String? = nil, id: Int64? = nil) {
        nearbyCategory = nil; nearbyOpenId = nil; focusAddExpense = false
        if sub == "Nearby" { nearbyCategory = arg; nearbyOpenId = id }
        if sub == "Expenses" && arg == "add" { focusAddExpense = true }
        placesThisMonth = sub == "Seasons"
        chatPhrases = sub == "Phrases"
        switch NavData.resolve(group, sub) {
        case .tab(let t, let s):
            tab = t; paths[t] = NavigationPath()
            if t != NavData.HOME { subs[t] = s }
        case .page(let page, let g):
            if let g { tab = g; paths[g] = NavigationPath() }
            push(page)
        case .search:
            push("Search")
        }
    }

    func open(_ s: Shortcut) { open(s.group, s.sub, arg: s.arg) }
}
