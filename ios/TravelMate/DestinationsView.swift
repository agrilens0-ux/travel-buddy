import SwiftUI
import ImageIO
import UIKit
import TravelMateCore

// Destinations (places to browse and dream about) and "Where to go this month". The same screens as Android's DestinationsScreen.kt.
// The places, moods and photos are the Android asset folder app/src/main/assets/destinations, added to the app by project.yml (not copied).

// MARK: data and photos

/// Finds a file of the bundled destinations folder.
func destinationResourceURL(_ path: String) -> URL? {
    if let u = Bundle.main.resourceURL?.appendingPathComponent("destinations/\(path)"), FileManager.default.fileExists(atPath: u.path) { return u }
    let name = (path as NSString).lastPathComponent
    return Bundle.main.url(forResource: (name as NSString).deletingPathExtension, withExtension: (name as NSString).pathExtension)
}

private func destinationText(_ file: String) -> String {
    destinationResourceURL(file).flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? ""
}

/// The bundled list and the seven moods, loaded once per run, off the main thread.
@MainActor @Observable
final class DestinationCatalog {
    static let shared = DestinationCatalog()
    private(set) var all: [Destination] = []
    private(set) var moods: [DestinationMood] = []
    private(set) var loaded = false

    func load() async {
        if loaded { return }
        let result = await Task.detached(priority: .userInitiated) { () -> ([Destination], [DestinationMood]) in
            let tags = Destinations.parseTags(destinationText(Destinations.tagsFile))
            return (Destinations.withTags(Destinations.parse(destinationText(Destinations.destinationsFile)), tags), Destinations.parseMoods(destinationText(Destinations.moodsFile)))
        }.value
        all = result.0; moods = result.1
        loaded = !result.0.isEmpty
    }
}

/// Small memory cache for the photos. Decoded no larger than needed, never on the main thread.
enum DestinationImages {
    private static let cache: NSCache<NSString, UIImage> = { let c = NSCache<NSString, UIImage>(); c.totalCostLimit = 48 * 1024 * 1024; return c }()
    /// Few sizes only, so the same photo is reused instead of decoded again and again.
    static func bucket(_ px: Int) -> Int { px <= 240 ? 240 : px <= 480 ? 480 : px <= 960 ? 960 : 1440 }
    private static func key(_ id: String, _ b: Int) -> NSString { "\(id)@\(b)" as NSString }
    static func peek(_ id: String, _ px: Int) -> UIImage? { cache.object(forKey: key(id, bucket(px))) }

    static func load(_ id: String, px: Int) async -> UIImage? {
        let b = bucket(px)
        if let c = cache.object(forKey: key(id, b)) { return c }
        let img = await Task.detached(priority: .utility) { () -> UIImage? in
            guard let url = destinationResourceURL("img/\(id).jpg"), let src = CGImageSourceCreateWithURL(url as CFURL, nil) else { return nil }
            let opts: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceCreateThumbnailWithTransform: true,
                                         kCGImageSourceShouldCacheImmediately: true, kCGImageSourceThumbnailMaxPixelSize: b]
            return CGImageSourceCreateThumbnailAtIndex(src, 0, opts as CFDictionary).map { UIImage(cgImage: $0) }
        }.value
        if let img { cache.setObject(img, forKey: key(id, b), cost: Int(img.size.width * img.size.height * 4)) }
        return img
    }
}

private let fallbackGradient = LinearGradient(colors: [Color(brandHex: 0x3A2E12), Color(brandHex: 0x1B1608), Color(brandHex: 0x0B0B0D)], startPoint: .topLeading, endPoint: .bottomTrailing)
private let chipGradient = LinearGradient(colors: [Brand.gold, Brand.goldBright], startPoint: .leading, endPoint: .trailing)
private let shadeBottom = LinearGradient(colors: [.clear, Color.black.opacity(0.6), Color.black.opacity(0.93)], startPoint: .top, endPoint: .bottom)

private func currentMonth() -> Int { Calendar.current.component(.month, from: Date()) }

/// Where a tap on a place leads (a type of its own so it cannot clash with other screens' links).
struct DestinationRoute: Hashable { let id: String }

/// The photo, or a gold-dark card with the compass mark when there is no photo. Fills the space it is given.
struct DestinationPhoto: View {
    let place: Destination
    /// Rough width on screen in points, to decode the picture no bigger than needed.
    let width: CGFloat
    @Environment(\.displayScale) private var scale
    @State private var image: UIImage?

    var body: some View {
        let px = Int(width * scale)
        Color.clear.overlay {
            ZStack {
                fallbackGradient
                Image(systemName: "safari").font(.system(size: 44)).foregroundStyle(Brand.gold).opacity(0.6)
                if let img = image ?? DestinationImages.peek(place.id, px) { Image(uiImage: img).resizable().scaledToFill() }
            }
        }
        .clipped()
        .task(id: place.id) { if image == nil { image = await DestinationImages.load(place.id, px: px) } }
        .accessibilityHidden(true)
    }
}

// MARK: small pieces

struct BrandChip: View {
    let text: String, selected: Bool, action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(text).font(.system(size: 14, weight: selected ? .semibold : .regular)).foregroundStyle(selected ? Brand.ink : Brand.ivory)
                .padding(.horizontal, 16).frame(height: 38)
                .background { if selected { Capsule().fill(chipGradient) } else { Capsule().fill(Brand.card) } }
                .overlay { if !selected { Capsule().stroke(Brand.gold.opacity(0.35), lineWidth: 1) } }
        }
        .buttonStyle(.plain).accessibilityAddTraits(selected ? .isSelected : [])
    }
}

private struct HeartButton: View {
    let on: Bool, name: String, action: () -> Void
    var body: some View {
        Button(action: action) {
            Image(systemName: on ? "heart.fill" : "heart").font(.system(size: 20)).foregroundStyle(on ? Brand.gold : Brand.ivory)
                .frame(width: 40, height: 40).background(Circle().fill(Color.black.opacity(0.53)))
        }
        .buttonStyle(.plain).accessibilityLabel(on ? "Remove \(name) from my wishlist" : "Add \(name) to my wishlist")
    }
}

private struct DestinationFooter: View {
    var body: some View {
        VStack(spacing: 0) {
            Text("A general guide. Seasons, prices and opening times change, so check before you go.").font(.system(size: 12)).foregroundStyle(Brand.ivory.opacity(0.5))
                .multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.top, 12)
            BrandFooter()
        }
    }
}

/// The page frame every screen here uses: obsidian, dark.
private struct DestinationsBackdrop: ViewModifier {
    func body(content: Content) -> some View {
        content.background(Brand.obsidian.ignoresSafeArea()).preferredColorScheme(.dark).toolbarColorScheme(.dark, for: .navigationBar)
    }
}

private struct PageHeader: View {
    let title: String, subtitle: String
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(Brand.display(32, weight: .bold)).foregroundStyle(Brand.goldBright)
            Text(subtitle).font(.system(size: 14)).foregroundStyle(Brand.muted)
        }.frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
    }
}

// MARK: Destinations

/// The Places page, the same as Android: header, search, one chip row (All, India, International, This month, Wishlist, Filters), the match count,
/// and the Filters sheet. The last filter (not the typed search) is remembered.
struct DestinationsView: View {
    @Environment(AppModel.self) private var model
    @Environment(TripsModel.self) private var trips
    /// Opens the Trip planner for a country code. Places show the planner buttons only when this is given.
    var onOpenPlanner: ((String) -> Void)? = nil
    /// Opened from the old Seasons link: start on the This month chip.
    var thisMonth = false
    private var catalog: DestinationCatalog { DestinationCatalog.shared }
    static let filterKey = "placeFilter"
    @State private var query = ""
    @State private var filter = Destinations.PlaceFilter.fromJson(UserDefaults.standard.string(forKey: DestinationsView.filterKey))
    @State private var showFilters = false
    @FocusState private var searching: Bool

    var body: some View {
        let all = catalog.all, month = currentMonth()
        let wish = WishlistStore.shared(directory: model.stores?.root ?? FileManager.default.temporaryDirectory)
        let known = Set(all.map { $0.id })
        let hearted = wish.ids.filter { known.contains($0) }                 // places that still exist, in the order they were added
        let browsed = Destinations.browse(all, filter, nowMonth: month, query: query, wishIds: hearted)
        // with an active trip, the places of the trip's country come first (only when nothing is typed or filtered)
        let shown = (query.trimmingCharacters(in: .whitespaces).isEmpty && filter.activeCount == 0 && !filter.wishlistOnly) ? Destinations.countryFirst(browsed, trips.active()?.country) : browsed
        let names = hearted.compactMap { Destinations.byId(all, $0)?.name }
        ScrollView {
            LazyVStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 10) {
                    BrandHeader(title: "Places", subtitle: "Explore places, plan & get travel ideas", icon: "globe.europe.africa")
                    Text("Works offline. Photos and text are on your phone.").font(.footnote).foregroundStyle(Brand.muted)
                    searchField
                    chipRow(heartedCount: hearted.count)
                    if filter.activeCount > 0 || !query.isEmpty {
                        HStack {
                            Text(shown.count == 1 ? "1 place matches" : "\(shown.count) places match").font(.system(size: 13)).foregroundStyle(Brand.ivory.opacity(0.7)).accessibilityIdentifier("places-count")
                            Spacer()
                            if filter.activeCount > 0 { Button("Clear filters") { filter = Destinations.PlaceFilter() }.font(.system(size: 13, weight: .semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("places-clear") }
                        }
                    } else if !shown.isEmpty {
                        Text("\(shown.count) places").font(.system(size: 13)).foregroundStyle(Brand.ivory.opacity(0.6))
                    }
                }
                if shown.isEmpty {
                    Text(emptyLine(all: all, hearted: hearted)).foregroundStyle(Brand.ivory.opacity(0.7)).frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, 24)
                }
                ForEach(shown) { s in
                    ZStack(alignment: .topTrailing) {
                        NavigationLink(value: DestinationRoute(id: s.id)) { DestinationCard(place: s) }.buttonStyle(.plain)
                        HeartButton(on: wish.contains(s.id), name: s.name) { wish.toggle(s.id) }.padding(10)
                    }
                }
                // the old "Where to go, month by month" screen is not reachable any more: the Filters sheet picks any month
                DestinationFooter().padding(.top, 8)
            }
            .padding(16)
        }
        .scrollDismissesKeyboard(.interactively)
        .safeAreaInset(edge: .bottom) {
            if filter.wishlistOnly && !hearted.isEmpty && !searching {
                ShareLink(item: Destinations.wishlistShareText(names), subject: Text("Share my wishlist")) { Text("Share my wishlist (\(names.count))") }
                    .buttonStyle(GoldButtonStyle()).padding(.horizontal, 16).padding(.vertical, 12)
                    .background(LinearGradient(colors: [.clear, Brand.obsidian], startPoint: .top, endPoint: .bottom))
            }
        }
        .navigationTitle("").navigationBarTitleDisplayMode(.inline)
        .navigationDestination(for: DestinationRoute.self) { DestinationDetailView(id: $0.id, onOpenPlanner: onOpenPlanner) }
        .modifier(DestinationsBackdrop())
        .onAppear { if thisMonth { filter.quick = .thisMonth } }
        .onChange(of: filter) { _, f in UserDefaults.standard.set(f.toJson(), forKey: DestinationsView.filterKey) }
        .sheet(isPresented: $showFilters) { PlaceFiltersSheet(filter: $filter, all: all, moods: catalog.moods, hearted: hearted, month: month) }
        .task { await catalog.load() }
    }

    private func chipRow(heartedCount: Int) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                BrandChip(text: "All", selected: filter.quick == .all && !filter.wishlistOnly) { filter.quick = .all; filter.wishlistOnly = false }.accessibilityIdentifier("places-chip-all")
                BrandChip(text: "India", selected: filter.quick == .india) { filter.quick = filter.quick == .india ? .all : .india }.accessibilityIdentifier("places-chip-india")
                BrandChip(text: "International", selected: filter.quick == .international) { filter.quick = filter.quick == .international ? .all : .international }.accessibilityIdentifier("places-chip-international")
                BrandChip(text: "This month", selected: filter.quick == .thisMonth) { filter.quick = filter.quick == .thisMonth ? .all : .thisMonth }.accessibilityIdentifier("places-chip-month")
                BrandChip(text: "Wishlist (\(heartedCount))", selected: filter.wishlistOnly) { filter.wishlistOnly.toggle() }.accessibilityIdentifier("places-chip-wishlist")
                BrandChip(text: filter.sheetCount > 0 ? "Filters (\(filter.sheetCount))" : "Filters", selected: filter.sheetCount > 0) { showFilters = true }.accessibilityIdentifier("places-chip-filters")
            }
        }
    }

    private func emptyLine(all: [Destination], hearted: [String]) -> String {
        if all.isEmpty { return "Loading the places..." }
        if filter.wishlistOnly && hearted.isEmpty { return "Your wishlist is empty. Tap the heart on any place to save it here, then share the list." }
        if filter.wishlistOnly { return "None of your hearted places match these filters. Try clearing some filters." }
        return "No place matches that. Try a shorter word, or clear the filters."
    }

    private var searchField: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(Brand.gold)
            TextField("", text: $query, prompt: Text("Search a place or country").foregroundStyle(Brand.ivory.opacity(0.5)))
                .focused($searching).foregroundStyle(Brand.ivory).tint(Brand.goldBright).submitLabel(.search).autocorrectionDisabled().accessibilityIdentifier("places-search")
            if !query.isEmpty { Button { query = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(Brand.muted) }.accessibilityLabel("Clear search") }
        }
        .padding(.horizontal, 16).frame(height: 52).background(Capsule().fill(Brand.card))
        .overlay(Capsule().stroke(searching ? Brand.gold : Brand.gold.opacity(0.35), lineWidth: 1))
    }
}

/// The Filters sheet: choices apply at once and the button shows how many places match. Choices inside a group are OR, groups are AND.
struct PlaceFiltersSheet: View {
    @Binding var filter: Destinations.PlaceFilter
    let all: [Destination]
    let moods: [DestinationMood]
    let hearted: [String]
    let month: Int
    @Environment(\.dismiss) private var dismiss

    private func flip<T: Hashable>(_ s: Set<T>, _ v: T) -> Set<T> { var c = s; if c.contains(v) { c.remove(v) } else { c.insert(v) }; return c }

    private func group<C: View>(_ title: String, note: String? = nil, @ViewBuilder _ chips: () -> C) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title).font(Brand.display(16, weight: .bold)).foregroundStyle(Brand.gold)
            if let note { Text(note).font(.system(size: 12)).foregroundStyle(Brand.ivory.opacity(0.5)) }
            FlowLayout(spacing: 8) { chips() }
        }.frame(maxWidth: .infinity, alignment: .leading)
    }

    var body: some View {
        let count = Destinations.browse(all, filter, nowMonth: month, wishIds: hearted).count
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    group("Travel type") { ForEach(Destinations.TravelType.allCases, id: \.self) { t in BrandChip(text: t.label, selected: filter.travel.contains(t)) { filter.travel = flip(filter.travel, t) }.accessibilityIdentifier("filter-" + t.rawValue) } }
                    group("Budget", note: "Only places with a trip guide have a budget band.") { ForEach(Destinations.BudgetBand.allCases, id: \.self) { t in BrandChip(text: t.label, selected: filter.budget.contains(t)) { filter.budget = flip(filter.budget, t) } } }
                    group("Duration", note: "Only places with a trip guide have a suggested stay.") { ForEach(Destinations.Stay.allCases, id: \.self) { t in BrandChip(text: t.label, selected: filter.duration.contains(t)) { filter.duration = flip(filter.duration, t) } } }
                    group("Experience") { ForEach(Destinations.Experience.allCases, id: \.self) { t in BrandChip(text: t.label, selected: filter.experience.contains(t)) { filter.experience = flip(filter.experience, t) }.accessibilityIdentifier("filter-" + t.rawValue) } }
                    group("Season (best month)") { ForEach(1...12, id: \.self) { m in BrandChip(text: Destinations.shortMonth(m), selected: filter.month == m) { filter.month = filter.month == m ? 0 : m } } }
                    group("Region") { ForEach(Destinations.continents, id: \.self) { c in BrandChip(text: c, selected: filter.area == c) { filter.area = filter.area == c ? "" : c } } }
                    if !moods.isEmpty { group("Mood") { ForEach(moods) { m in BrandChip(text: m.label, selected: filter.moods.contains(m.id)) { filter.moods = flip(filter.moods, m.id) } } } }
                    group("Country") { ForEach(Destinations.countries(all), id: \.0) { c in BrandChip(text: c.name, selected: filter.countries.contains(c.code)) { filter.countries = flip(filter.countries, c.code) } } }
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Visa").font(Brand.display(16, weight: .bold)).foregroundStyle(Brand.gold)
                        Text("Visa rules change often and depend on your passport, so the app shows none. Check the official embassy site of the country.").font(.system(size: 13)).foregroundStyle(Brand.ivory.opacity(0.6))
                        Button { openVisaSearch("") } label: { Text(Destinations.visaNote).font(.system(size: 14, weight: .semibold)).foregroundStyle(Brand.goldBright).frame(minHeight: Space.minTouch) }
                    }
                }.padding(16)
            }
            .background(Brand.obsidian.ignoresSafeArea())
            .safeAreaInset(edge: .bottom) {
                Button(count == 1 ? "Show 1 place" : "Show \(count) places") { dismiss() }.buttonStyle(GoldButtonStyle()).padding(.horizontal, 16).padding(.vertical, 10).background(Brand.obsidian).accessibilityIdentifier("filters-show")
            }
            .navigationTitle("Filters").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Clear") { filter = Destinations.PlaceFilter() }.foregroundStyle(Brand.gold).disabled(filter.activeCount == 0) } }
        }
        .preferredColorScheme(.dark).presentationDetents([.large])
    }
}

/// Opens a web search for the official embassy visa page. No visa facts are stored in the app.
func openVisaSearch(_ country: String) {
    let q = (country.isEmpty ? "" : country + " ") + "embassy visa requirements official"
    openURLString("https://duckduckgo.com/?q=" + Geo.urlEncode(q))
}

private struct DestinationCard: View {
    let place: Destination
    var body: some View {
        Color.clear.frame(height: 200).overlay {
            ZStack(alignment: .bottomLeading) {
                DestinationPhoto(place: place, width: 380)
                shadeBottom
                VStack(alignment: .leading, spacing: 3) {
                    Text(place.name).font(Brand.display(24, weight: .bold)).foregroundStyle(Brand.ivory).lineLimit(1)
                    Text(place.tagline).font(.system(size: 13)).foregroundStyle(Brand.ivory.opacity(0.85)).lineLimit(2).multilineTextAlignment(.leading)
                    HStack(spacing: 10) {
                        Text(place.country).font(.system(size: 12, weight: .medium)).foregroundStyle(Brand.goldBright)
                        if !place.months.isEmpty { Text("Best: \(Destinations.bestLabel(place))").font(.system(size: 12)).foregroundStyle(Brand.ivory.opacity(0.75)) }
                    }
                }.padding(16)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 20))
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(Brand.gold.opacity(0.25), lineWidth: 1))
        .contentShape(RoundedRectangle(cornerRadius: 20))
        .accessibilityElement(children: .combine)
    }
}

// MARK: one place

struct DestinationDetailView: View {
    let id: String
    var onOpenPlanner: ((String) -> Void)? = nil
    @Environment(AppModel.self) private var model
    @Environment(AppNav.self) private var nav
    private var catalog: DestinationCatalog { DestinationCatalog.shared }

    var body: some View {
        let wish = WishlistStore.shared(directory: model.stores?.root ?? FileManager.default.temporaryDirectory)
        Group {
            if let s = Destinations.byId(catalog.all, id) { detail(s, wish: wish) } else { ProgressView().tint(Brand.gold).frame(maxWidth: .infinity, maxHeight: .infinity) }
        }
        .modifier(DestinationsBackdrop())
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(.hidden, for: .navigationBar)
        .task { await catalog.load() }
    }

    /// Three facts in one strip: Duration, Best season, Budget. A fact with no data is left out.
    @ViewBuilder private func summaryStrip(_ s: Destination) -> some View {
        let cells = [("Duration", Destinations.stayLabel(s.guide.bestDays)), ("Best season", Destinations.bestLabel(s)), ("Budget", Destinations.budgetLabel(Destinations.budgetBands(s.guide.budget)))].filter { !$0.1.isEmpty }
        if !cells.isEmpty {
            HStack(alignment: .top, spacing: 4) {
                ForEach(cells, id: \.0) { c in
                    VStack(spacing: 4) {
                        Text(c.0).font(.system(size: 12)).foregroundStyle(Brand.ivory.opacity(0.55))
                        Text(c.1).font(Brand.display(15, weight: .bold)).foregroundStyle(Brand.goldBright).multilineTextAlignment(.center)
                    }.frame(maxWidth: .infinity)
                }
            }.padding(.vertical, 14).padding(.horizontal, 8).background(Brand.card, in: RoundedRectangle(cornerRadius: 20)).accessibilityIdentifier("place-summary")
        }
    }

    private func bullets(_ items: [String]) -> some View {
        VStack(alignment: .leading, spacing: 6) { ForEach(Array(items.enumerated()), id: \.offset) { _, t in Text("\u{2022}  " + t).font(.system(size: 14)).foregroundStyle(Brand.ivory.opacity(0.85)).lineSpacing(3) } }
    }
    private func plain(_ t: String) -> some View { Text(t).font(.system(size: 14)).foregroundStyle(Brand.ivory.opacity(0.85)).lineSpacing(3) }

    /// The trip guide as expandable sections, closed when the page opens. Only sections that have data are shown; nothing is written for the rest
    /// (no data yet for: Best areas to stay, Safety and travel advice, Shopping and local markets).
    @ViewBuilder private func guideSections(_ s: Destination, month: Int) -> some View {
        let g = s.guide
        if !g.highlights.isEmpty { ExpandSection(title: "Top attractions") { bullets(g.highlights) } }
        if !g.itinerary.isEmpty || !g.routes.isEmpty {
            ExpandSection(title: "Day-by-day itinerary") {
                ForEach(Array(g.itinerary.enumerated()), id: \.offset) { i, d in
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Day \(i + 1)" + (d.title.isEmpty ? "" : ": \(d.title)")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Brand.goldBright)
                        plain(d.text)
                    }
                }
                if !g.routes.isEmpty { Text("Classic routes and tours").font(.system(size: 15, weight: .semibold)).foregroundStyle(Brand.goldBright); bullets(g.routes) }
            }
        }
        if !g.budget.isEmpty {
            ExpandSection(title: "Estimated trip expenses") {
                Text("Estimate").font(.system(size: 12, weight: .semibold)).foregroundStyle(Brand.gold)
                plain(g.budget)
                Text("A general band, not a price quote. No exact prices are shown.").font(.system(size: 12)).foregroundStyle(Brand.ivory.opacity(0.45))
            }
        }
        if !g.gettingAround.isEmpty { ExpandSection(title: "Transport and getting around") { plain(g.gettingAround) } }
        if !g.food.isEmpty { ExpandSection(title: "Local food and restaurants") { bullets(g.food) } }
        if !g.bookAhead.isEmpty { ExpandSection(title: "Tickets and advance bookings") { bullets(g.bookAhead) } }
        ExpandSection(title: "Weather and best time to visit") {
            ForEach([Array(1...6), Array(7...12)], id: \.self) { r in
                HStack(spacing: 6) { ForEach(r, id: \.self) { m in MonthBox(month: m, good: s.months.contains(m), now: m == month) } }
            }
            if !s.bestSeason.isEmpty { Text(s.bestSeason).font(.system(size: 13)).foregroundStyle(Brand.ivory.opacity(0.7)) }
            Text("Gold months are the best ones. The ring marks this month.").font(.system(size: 12)).foregroundStyle(Brand.ivory.opacity(0.45))
        }
        Button { openVisaSearch(s.country) } label: { Text(Destinations.visaNote).font(.system(size: 14, weight: .semibold)).foregroundStyle(Brand.goldBright).frame(minHeight: Space.minTouch, alignment: .leading) }
            .accessibilityIdentifier("place-visa")
        if !s.photoCredit.isEmpty { Text("Photo: \(s.photoCredit)").font(.system(size: 11)).foregroundStyle(Brand.ivory.opacity(0.4)) }
    }

    private func detail(_ s: Destination, wish: WishlistStore) -> some View {
        let month = currentMonth(), iso = Destinations.plannerIso(s)
        let moodLabels = s.moods.compactMap { m in catalog.moods.first { $0.id == m }?.label }
        return ScrollView {
            VStack(spacing: 0) {
                Color.clear.frame(height: 320).overlay {
                    ZStack(alignment: .bottomLeading) {
                        DestinationPhoto(place: s, width: 430)
                        shadeBottom
                        VStack(alignment: .leading, spacing: 2) {
                            Text(s.name).font(Brand.display(32, weight: .bold)).foregroundStyle(Brand.ivory)
                            Text([s.city, s.country].filter { !$0.isEmpty && $0 != s.name }.joined(separator: ", ").nonEmpty ?? s.country).font(.system(size: 14)).foregroundStyle(Brand.goldBright)
                        }.padding(16).frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                VStack(alignment: .leading, spacing: 14) {
                    if !s.tagline.isEmpty { Text(s.tagline).font(Brand.display(19, weight: .regular)).foregroundStyle(Brand.ivory).lineSpacing(5) }
                    if !moodLabels.isEmpty { Text(moodLabels.joined(separator: "  |  ")).font(.system(size: 13)).foregroundStyle(Brand.gold) }
                    Text(s.longDescription.isEmpty ? s.description : s.longDescription).font(.system(size: 15)).foregroundStyle(Brand.ivory.opacity(0.85)).lineSpacing(5)

                    summaryStrip(s)
                    guideSections(s, month: month)

                    if let iso, let open = onOpenPlanner {
                        Button(s.guide.itinerary.isEmpty ? "See a sample itinerary" : "Open the Trip planner for \(s.country)") { open(iso) }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("place-sample-itinerary")
                        Button { open(iso) } label: {
                            Text("+ Add to my trip planner").font(.system(size: 15, weight: .medium)).foregroundStyle(Brand.goldBright)
                                .frame(maxWidth: .infinity, minHeight: 48).overlay(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1))
                        }.buttonStyle(.plain)
                    }
                    if let p = CompareStores.data()?.place(s.id) {
                        Button("Hotels in \(p.hotelText)") { nav.compareRequest = .hotelsInPlace(id: s.id, name: s.name); nav.push("Compare") }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("place-hotels")
                        if !p.iata.isEmpty { Button("Flights to \(p.hotelText)") { nav.compareRequest = .flightsToPlace(id: s.id, name: s.name); nav.push("Compare") }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("place-flights") }
                    }
                    ShareLink(item: Destinations.shareText(s), subject: Text("Share \(s.name)")) {
                        HStack(spacing: 8) { Image(systemName: "square.and.arrow.up").foregroundStyle(Brand.gold); Text("Share").font(.system(size: 15)).foregroundStyle(Brand.goldBright) }
                            .frame(maxWidth: .infinity).padding(.vertical, 10)
                    }
                    DestinationFooter()
                }.padding(16)
            }
        }
        .ignoresSafeArea(edges: .top)
        .toolbar { ToolbarItem(placement: .topBarTrailing) { HeartButton(on: wish.contains(s.id), name: s.name) { wish.toggle(s.id) } } }
    }
}

private extension String { var nonEmpty: String? { isEmpty ? nil : self } }

private struct MonthBox: View {
    let month: Int, good: Bool, now: Bool
    var body: some View {
        Text(Destinations.shortMonth(month)).font(.system(size: 13, weight: good ? .bold : .regular)).foregroundStyle(good ? Brand.ink : Brand.ivory.opacity(0.55))
            .frame(maxWidth: .infinity).frame(height: 40)
            .background { if good { RoundedRectangle(cornerRadius: 12).fill(chipGradient) } else { RoundedRectangle(cornerRadius: 12).fill(Color(brandHex: 0x1F1F25)) } }
            .overlay { if now { RoundedRectangle(cornerRadius: 12).stroke(Brand.ivory, lineWidth: 2) } }
            .accessibilityLabel("\(Destinations.monthName(month))\(good ? ", a best month" : "")\(now ? ", this month" : "")")
    }
}

// MARK: Where to go this month

struct MonthGuideView: View {
    @Environment(AppModel.self) private var model
    var onOpenPlanner: ((String) -> Void)? = nil
    private var catalog: DestinationCatalog { DestinationCatalog.shared }
    @State private var month = currentMonth()

    var body: some View {
        let now = currentMonth()
        let wish = WishlistStore.shared(directory: model.stores?.root ?? FileManager.default.temporaryDirectory)
        let here = Destinations.bestIn(catalog.all, month)
        let india = here.filter { $0.isIndia }, abroad = here.filter { !$0.isIndia }
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 10) {
                PageHeader(title: "Where to go", subtitle: "Pick a month to see the best places.")
                ScrollViewReader { proxy in
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) { ForEach(1...12, id: \.self) { m in BrandChip(text: Destinations.monthName(m), selected: m == month) { month = m }.id(m) } }
                    }.onAppear { proxy.scrollTo(max(now - 1, 1), anchor: .leading) }
                }
                Text("Where to go in \(Destinations.monthName(month))").font(Brand.display(24, weight: .bold)).foregroundStyle(Brand.ivory)
                Text(Destinations.monthNote(month)).font(.system(size: 14)).foregroundStyle(Brand.ivory.opacity(0.7))
                Text(here.isEmpty ? "No places listed for this month." : here.count == 1 ? "1 place is at its best." : "\(here.count) places are at their best.").font(.system(size: 13)).foregroundStyle(Brand.gold)
                if !india.isEmpty {
                    Text("India").font(Brand.display(20, weight: .bold)).foregroundStyle(Brand.gold).padding(.top, 6)
                    ForEach(india) { s in smallCard(s, wish) }
                }
                if !abroad.isEmpty {
                    Text("International").font(Brand.display(20, weight: .bold)).foregroundStyle(Brand.gold).padding(.top, 6)
                    ForEach(abroad) { s in smallCard(s, wish) }
                }
                DestinationFooter().padding(.top, 8)
            }.padding(16)
        }
        .navigationTitle("").navigationBarTitleDisplayMode(.inline)
        .navigationDestination(for: DestinationRoute.self) { DestinationDetailView(id: $0.id, onOpenPlanner: onOpenPlanner) }
        .modifier(DestinationsBackdrop())
        .task { await catalog.load() }
    }

    private func smallCard(_ s: Destination, _ wish: WishlistStore) -> some View {
        HStack(spacing: 12) {
            NavigationLink(value: DestinationRoute(id: s.id)) {
                HStack(spacing: 12) {
                    DestinationPhoto(place: s, width: 88).frame(width: 88, height: 68).clipShape(RoundedRectangle(cornerRadius: 12))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(s.name).font(Brand.display(17, weight: .bold)).foregroundStyle(Brand.ivory).lineLimit(1)
                        Text(s.country).font(.system(size: 12)).foregroundStyle(Brand.goldBright).lineLimit(1)
                        Text("Best: \(Destinations.bestLabel(s))").font(.system(size: 12)).foregroundStyle(Brand.ivory.opacity(0.65)).lineLimit(1)
                    }
                    Spacer(minLength: 0)
                }.contentShape(Rectangle())
            }.buttonStyle(.plain)
            HeartButton(on: wish.contains(s.id), name: s.name) { wish.toggle(s.id) }
        }
        .padding(8).background(Brand.card, in: RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Brand.gold.opacity(0.2), lineWidth: 1))
    }
}

/// One section that opens with a single tap and is closed when the page opens. Nothing is remembered.
struct ExpandSection<Content: View>: View {
    let title: String
    var startOpen = false
    @ViewBuilder var content: () -> Content
    @State private var open = false
    @State private var seeded = false
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Button { withAnimation(.easeInOut(duration: 0.15)) { open.toggle() } } label: {
                HStack {
                    Text(title).font(Brand.display(17, weight: .bold)).foregroundStyle(Brand.gold).multilineTextAlignment(.leading)
                    Spacer(minLength: 8)
                    Image(systemName: open ? "chevron.up" : "chevron.down").foregroundStyle(Brand.gold)
                }.padding(.horizontal, 16).frame(minHeight: Space.minTouch).contentShape(Rectangle())
            }.buttonStyle(.plain).accessibilityLabel(open ? "Close \(title)" : "Open \(title)").accessibilityIdentifier("section-" + title)
            if open { VStack(alignment: .leading, spacing: 8) { content() }.padding(.horizontal, 16).padding(.bottom, 16) }
        }.frame(maxWidth: .infinity, alignment: .leading).background(Brand.card, in: RoundedRectangle(cornerRadius: 20))
        .onAppear { if startOpen && !seeded { open = true }; seeded = true }
    }
}
