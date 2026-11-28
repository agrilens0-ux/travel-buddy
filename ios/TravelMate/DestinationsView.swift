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
            (Destinations.parse(destinationText(Destinations.destinationsFile)), Destinations.parseMoods(destinationText(Destinations.moodsFile)))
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

struct DestinationsView: View {
    @Environment(AppModel.self) private var model
    /// Opens the Trip planner for a country code. Places show the planner buttons only when this is given.
    var onOpenPlanner: ((String) -> Void)? = nil
    private var catalog: DestinationCatalog { DestinationCatalog.shared }
    @State private var query = ""
    @State private var filter: Destinations.Filter = .all
    @State private var area = ""
    @State private var moodId = ""
    @State private var onlyWish = false
    @FocusState private var searching: Bool

    var body: some View {
        let all = catalog.all, month = currentMonth()
        let wish = WishlistStore.shared(directory: model.stores?.root ?? FileManager.default.temporaryDirectory)
        let known = Set(all.map { $0.id })
        let hearted = wish.ids.filter { known.contains($0) }                 // places that still exist, in the order they were added
        let shown = Destinations.browse(all, filter: filter, month: month, area: area, mood: moodId, query: query, onlyIds: onlyWish ? hearted : nil)
        let mood = catalog.moods.first { $0.id == moodId }
        let names = hearted.compactMap { Destinations.byId(all, $0)?.name }
        ScrollView {
            LazyVStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 10) {
                    PageHeader(title: "Destinations", subtitle: "Places to browse and dream about.")
                    searchField
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            BrandChip(text: hearted.isEmpty ? "My wishlist" : "My wishlist (\(hearted.count))", selected: onlyWish) { onlyWish.toggle() }
                            ForEach(Destinations.Filter.allCases, id: \.self) { f in
                                BrandChip(text: f.label, selected: area.isEmpty && filter == f) { filter = f; area = "" }
                            }
                            ForEach(Destinations.continents, id: \.self) { c in
                                BrandChip(text: c, selected: area == c) { area = c; filter = .all }
                            }
                        }
                    }
                    if !catalog.moods.isEmpty {
                        Text("What kind of trip?").font(Brand.display(15)).foregroundStyle(Brand.gold)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                BrandChip(text: "Any mood", selected: moodId.isEmpty) { moodId = "" }
                                ForEach(catalog.moods) { m in BrandChip(text: m.label, selected: moodId == m.id) { moodId = moodId == m.id ? "" : m.id } }
                            }
                        }
                        if let mood, !mood.description.isEmpty { Text(mood.description).font(.system(size: 14)).foregroundStyle(Brand.ivory.opacity(0.75)) }
                    }
                    Text(countLine(shown.count, month: month)).font(.system(size: 13)).foregroundStyle(Brand.ivory.opacity(0.6))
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
                DestinationFooter().padding(.top, 8)
            }
            .padding(16)
        }
        .scrollDismissesKeyboard(.interactively)
        .safeAreaInset(edge: .bottom) {
            if !hearted.isEmpty && !searching {
                ShareLink(item: Destinations.wishlistShareText(names), subject: Text("Share my wishlist")) { Text("Share my wishlist (\(names.count))") }
                    .buttonStyle(GoldButtonStyle()).padding(.horizontal, 16).padding(.vertical, 12)
                    .background(LinearGradient(colors: [.clear, Brand.obsidian], startPoint: .top, endPoint: .bottom))
            }
        }
        .navigationTitle("").navigationBarTitleDisplayMode(.inline)
        .navigationDestination(for: DestinationRoute.self) { DestinationDetailView(id: $0.id, onOpenPlanner: onOpenPlanner) }
        .modifier(DestinationsBackdrop())
        .task { await catalog.load() }
    }

    private func countLine(_ n: Int, month: Int) -> String {
        if n == 0 { return "" }
        if filter == .thisMonth && area.isEmpty { return "\(n) places at their best in \(Destinations.monthName(month))" }
        return n == 1 ? "1 place" : "\(n) places"
    }

    private func emptyLine(all: [Destination], hearted: [String]) -> String {
        if all.isEmpty { return "Loading the places..." }
        if onlyWish && hearted.isEmpty { return "Your wishlist is empty. Tap the heart on any place to save it here, then share the list." }
        if onlyWish { return "None of your hearted places match these filters. Try clearing the mood or the area." }
        return "No place matches that. Try a shorter word, or clear the filter."
    }

    private var searchField: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(Brand.gold)
            TextField("", text: $query, prompt: Text("Search a place or country").foregroundStyle(Brand.ivory.opacity(0.5)))
                .focused($searching).foregroundStyle(Brand.ivory).tint(Brand.goldBright).submitLabel(.search).autocorrectionDisabled()
            if !query.isEmpty { Button { query = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(Brand.muted) }.accessibilityLabel("Clear search") }
        }
        .padding(.horizontal, 16).frame(height: 52).background(Capsule().fill(Brand.card))
        .overlay(Capsule().stroke(searching ? Brand.gold : Brand.gold.opacity(0.35), lineWidth: 1))
    }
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

                    VStack(alignment: .leading, spacing: 10) {
                        Text("Best time to go").font(Brand.display(18, weight: .bold)).foregroundStyle(Brand.gold)
                        ForEach([Array(1...6), Array(7...12)], id: \.self) { r in
                            HStack(spacing: 6) { ForEach(r, id: \.self) { m in MonthBox(month: m, good: s.months.contains(m), now: m == month) } }
                        }
                        if !s.bestSeason.isEmpty { Text(s.bestSeason).font(.system(size: 13)).foregroundStyle(Brand.ivory.opacity(0.7)) }
                        Text("Gold months are the best ones. The ring marks this month.").font(.system(size: 12)).foregroundStyle(Brand.ivory.opacity(0.45))
                    }
                    .padding(16).frame(maxWidth: .infinity, alignment: .leading).background(Brand.card, in: RoundedRectangle(cornerRadius: 20))

                    if let iso, let open = onOpenPlanner {
                        Button("See a sample itinerary") { open(iso) }.buttonStyle(GoldButtonStyle())
                        Button { open(iso) } label: {
                            Text("Add to my trip planner").font(.system(size: 15, weight: .medium)).foregroundStyle(Brand.goldBright)
                                .frame(maxWidth: .infinity, minHeight: 48).overlay(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1))
                        }.buttonStyle(.plain)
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
