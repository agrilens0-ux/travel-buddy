import SwiftUI
import MapLibre
import UniformTypeIdentifiers
import TravelMateCore

// Explore > Maps, the same as Android (docs/NAVIGATION.md "Explore > Maps"): header, search of saved places, a large map with floating buttons,
// the route preview card, four tiles (Save Place, Offline Map, My Places, Map Tools), the offline map panel, my places and the saved maps.

/// Where a route can go.
private struct MapTarget: Identifiable, Equatable { let id: String; let name: String; let at: LatLon }

/// A place being saved or edited (name and type).
private struct PlaceDraft: Identifiable { let id = UUID(); var editing: Int64?; var name: String; var kind: String; var at: LatLon }

private enum MapPanel { case offline, places }

struct ExploreMapsView: View {
    @Environment(PlacesStore.self) private var places
    @Environment(NearbyStore.self) private var nearby
    @Environment(\.dynamicTypeSize) private var type
    @Environment(AppNav.self) private var nav
    @State private var loc = LocationService()
    @State private var offline = OfflineMaps()
    @State private var net = PlannerOnline()
    @State private var style = MapStyleChoice.standard
    @State private var command = MapCommand()
    @State private var center = CLLocationCoordinate2D(latitude: 21.0285, longitude: 105.8542)
    @State private var zoom = 2.0
    @State private var bounds: MLNCoordinateBounds?
    @State private var dropped: LatLon?
    @State private var query = ""
    @State private var destination: MapTarget?
    @State private var mode = Routing.walk
    @State private var busy = false
    @State private var problem = ""
    @State private var info = ""
    @State private var panel: MapPanel?
    @State private var showStatus = false
    @State private var draft: PlaceDraft?
    @State private var areaName = "Map area"
    @State private var share: ShareItems?
    @State private var importing = false
    @State private var stepsOpen = false
    @State private var startedView = false
    @State private var deleting: OfflineMaps.Area?

    private struct ShareItems: Identifiable { let id = UUID(); let items: [Any] }

    // MARK: derived

    private var hotel: Pin? { places.pins.first { $0.home } ?? places.pins.first { $0.kind == "hotel" } }
    private var allPoints: [PlacePoint] {
        places.pins.map { PlacePoint(name: $0.name, lat: $0.lat, lon: $0.lon, note: $0.note) } + nearby.areaSets.flatMap { $0.places.map { PlacePoint(name: $0.name, lat: $0.lat, lon: $0.lon) } }
    }
    private var targets: [MapTarget] {
        var t: [MapTarget] = []
        let sorted = places.pins.sorted { ($0.home ? 0 : 1) < ($1.home ? 0 : 1) }
        for p in sorted { t.append(MapTarget(id: "pin\(p.id)", name: p.name, at: p.at)) }
        if let d = dropped { t.append(MapTarget(id: "drop", name: "Dropped marker", at: d)) }
        return t
    }
    private var spot: LatLon { dropped ?? LatLon(center.latitude, center.longitude) }
    private func go(_ lat: Double, _ lon: Double, zoom z: Double = 15) { command = MapCommand(id: command.id + 1, kind: .center(lat: lat, lon: lon, zoom: z)) }

    // MARK: body

    var body: some View {
        let hits = PlaceSearch.filter(allPoints, query)
        ScrollView {
            VStack(alignment: .leading, spacing: Space.between) {
                BrandHeader(title: "Maps & Navigation", subtitle: "Search, navigate, save & use offline", icon: "map")
                if let h = hotel, MapsLayout.showTakeMeBack(true) {
                    Button { nav.open("Trip", "Back") } label: { Text(MapsLayout.takeMeBackLabel(h.name)).lineLimit(2).multilineTextAlignment(.center) }
                        .buttonStyle(GoldButtonStyle()).accessibilityIdentifier("maps-take-me-back")
                }
                searchBox(hits)
                mapBlock
                routeCard
                tiles
                if panel == .offline { offlinePanel }
                if panel == .places { placesPanel }
                savedMaps
                if !info.isEmpty { Text(info).font(.footnote).foregroundStyle(Brand.ivory).accessibilityIdentifier("maps-info") }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(Brand.obsidian.ignoresSafeArea())
        .onAppear { loc.start(); openStartView() }
        .onDisappear { loc.stop(); saveView() }
        .onChange(of: loc.here?.lat) { _, _ in if !startedView { openStartView() } }
        .confirmationDialog("Delete this map?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }), titleVisibility: .visible) {
            Button("Delete it", role: .destructive) { if let a = deleting { nearby.deleteArea(named: a.name); offline.delete(a) }; deleting = nil }
            Button("Keep it", role: .cancel) { deleting = nil }
        } message: { Text(deleting.map { "\($0.name), " + MapMath.mb($0.bytes) + "." } ?? "") }
        .sheet(isPresented: $showStatus) { StatusSheet(lines: OfflineStatus.lines(online: net.online, readyAreas: readyAreas, areasWithPlaces: nearby.areaSets.count, savedPlaces: places.pins.count)) }
        .sheet(item: $draft) { d in PlaceDraftSheet(draft: d) { name, kind in saveDraft(d, name, kind) } }
        .sheet(item: $share) { s in ActivityView(items: s.items) }
        .fileImporter(isPresented: $importing, allowedContentTypes: importTypes, allowsMultipleSelection: false) { r in importFile(r) }
    }

    /// Where Maps opens: where it was left, else the hotel (zoom 12), else the last known position, else the first saved area, else the world.
    private func openStartView() {
        if startedView { return }
        let d = UserDefaults.standard
        if let raw = d.string(forKey: "tm_maps_last_view") {
            let p = raw.split(separator: ",").compactMap { Double($0) }
            if p.count == 3 { startedView = true; go(p[0], p[1], zoom: p[2]); return }
        }
        let boxes: [[Double]] = offline.areas.filter { $0.complete }.compactMap { a in a.box.map { [$0[1], $0[0], $0[3], $0[2]] } }       // box is west, south, east, north; the rule wants south, west, north, east
        let v = MapStart.startView(hotel: hotel.map { ($0.lat, $0.lon) }, lastKnown: loc.here.map { ($0.lat, $0.lon) }, savedBoxes: boxes)
        if let v { startedView = true; go(v.lat, v.lon, zoom: v.zoom) }
    }
    private func saveView() {
        guard startedView, zoom > 1 else { return }
        UserDefaults.standard.set("\(center.latitude),\(center.longitude),\(zoom)", forKey: "tm_maps_last_view")
    }

    private var readyAreas: Int { offline.areas.filter { $0.complete }.count }
    private var importTypes: [UTType] { [UTType(filenameExtension: "gpx"), UTType(filenameExtension: "kml"), .xml, .plainText].compactMap { $0 } }

    // MARK: search

    private func searchBox(_ hits: [PlacePoint]) -> some View {
        VStack(alignment: .leading, spacing: Space.s) {
            HStack(spacing: 10) {
                Image(systemName: "magnifyingglass").foregroundStyle(Brand.gold)
                TextField("", text: $query, prompt: Text("Search your saved places").foregroundStyle(Brand.ivory.opacity(0.5))).foregroundStyle(Brand.ivory).tint(Brand.goldBright).autocorrectionDisabled().submitLabel(.search).accessibilityIdentifier("maps-search")
                if !query.isEmpty { Button { query = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(Brand.muted) }.accessibilityLabel("Clear search") }
            }.padding(.horizontal, 16).frame(minHeight: 52).background(Capsule().fill(Brand.card)).overlay(Capsule().stroke(Brand.gold.opacity(0.35), lineWidth: 1))
            if !query.trimmingCharacters(in: .whitespaces).isEmpty {
                if hits.isEmpty {
                    Text("No saved place matches. Searching other places is not built in yet (there is no geocoder in the app, and no paid service is used).").font(.footnote).foregroundStyle(Brand.muted)
                }
                ForEach(Array(hits.enumerated()), id: \.offset) { _, h in
                    HStack(spacing: Space.s) {
                        Button { dropped = LatLon(h.lat, h.lon); go(h.lat, h.lon); query = "" } label: {
                            VStack(alignment: .leading, spacing: 2) { Text(h.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).multilineTextAlignment(.leading); Text("Show on the map").font(.caption).foregroundStyle(Brand.muted) }
                                .frame(maxWidth: .infinity, minHeight: Space.minTouch, alignment: .leading).contentShape(Rectangle())
                        }.buttonStyle(.plain)
                        Button { destination = MapTarget(id: "hit", name: h.name, at: LatLon(h.lat, h.lon)); query = ""; Task { await directions() } } label: {
                            Image(systemName: "arrow.triangle.turn.up.right.diamond").foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch)
                        }.accessibilityLabel("Directions to \(h.name)")
                    }.padding(.horizontal, Space.m).background(Brand.card, in: RoundedRectangle(cornerRadius: 16))
                }
            }
        }
    }

    // MARK: the map

    private var mapBlock: some View {
        ZStack {
            ExploreMapView(style: style, pins: places.pins, route: places.route?.points ?? [], dropped: dropped, command: command,
                           onCamera: { c, z, b in DispatchQueue.main.async { center = c; zoom = z; bounds = b } },
                           onTap: { dropped = $0 })
                .accessibilityIdentifier("maps-map")
            Image(systemName: "plus").font(.title2.weight(.bold)).foregroundStyle(Color.red).allowsHitTesting(false)
            VStack {
                HStack(alignment: .top) {
                    Button { showStatus = true } label: {
                        HStack(spacing: 6) {
                            Circle().fill(net.online ? Color.green : Color.red).frame(width: 9, height: 9)
                            Text(OfflineStatus.chip(online: net.online, readyAreas: readyAreas)).font(.caption.weight(.semibold)).foregroundStyle(Brand.ivory).lineLimit(1)
                        }.padding(.horizontal, 12).frame(minHeight: 36).background(Brand.card.opacity(0.92), in: Capsule()).overlay(Capsule().stroke(Brand.gold.opacity(0.4), lineWidth: 1))
                    }.buttonStyle(.plain).accessibilityIdentifier("maps-status-chip")
                    Spacer(minLength: 0)
                    VStack(spacing: Space.s) {
                        Menu {
                            ForEach(MapStyleChoice.allCases) { s in Button { style = s } label: { Label(s.rawValue, systemImage: s == style ? "checkmark" : "map") } }
                            Text("All free. Offline areas are always saved in Standard.")
                        } label: {
                            Image(systemName: "square.3.layers.3d").font(.headline).foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch)
                                .background(Brand.card.opacity(0.92), in: Circle()).overlay(Circle().stroke(Brand.gold.opacity(0.4), lineWidth: 1))
                        }.accessibilityLabel("Map layers").accessibilityIdentifier("maps-layers")
                        RoundMapButton(icon: "location", label: "My location") { if let h = loc.here { go(h.lat, h.lon) } else { loc.start(); info = loc.denied ? "Location is off for Travel Buddy. Turn it on in Settings." : "Waiting for your position." } }.accessibilityIdentifier("maps-mylocation")
                        RoundMapButton(icon: "plus", label: "Zoom in") { command = MapCommand(id: command.id + 1, kind: .zoomIn) }.accessibilityIdentifier("maps-zoom-in")
                        RoundMapButton(icon: "minus", label: "Zoom out") { command = MapCommand(id: command.id + 1, kind: .zoomOut) }.accessibilityIdentifier("maps-zoom-out")
                    }
                }
                Spacer(minLength: 0)
                HStack { scaleBar; Spacer(minLength: 0) }
            }.padding(Space.s)
        }
        .frame(height: type >= .xxLarge ? 380 : 340).clipShape(RoundedRectangle(cornerRadius: Space.corner)).overlay(RoundedRectangle(cornerRadius: Space.corner).stroke(Brand.gold.opacity(0.3), lineWidth: 1))
    }

    /// Drawn from the zoom and the latitude (MapLibre has no ready-made scale bar here).
    private var scaleBar: some View {
        let mpp = MapMath.metersPerPixel(lat: center.latitude, zoom: zoom)
        let nice = MapMath.niceScale(mpp * 110)
        let w = mpp > 0 ? min(CGFloat(nice.meters / mpp), 140) : 0
        return Group {
            if nice.meters > 0 {
                VStack(alignment: .leading, spacing: 2) {
                    Text(nice.label).font(.caption2.weight(.semibold)).foregroundStyle(Brand.ink)
                    Rectangle().fill(Brand.ink).frame(width: w, height: 2)
                }.padding(.horizontal, 8).padding(.vertical, 4).background(Brand.ivory.opacity(0.85), in: RoundedRectangle(cornerRadius: 6)).accessibilityIdentifier("maps-scale")
            }
        }
    }

    // MARK: route

    private var routeCard: some View {
        BrandCard(title: "Directions") {
            if let r = places.route {
                routeResult(r)
            } else {
                if targets.isEmpty { Text("Save your hotel or tap the map to drop a marker, then pick where to go.").font(.footnote).foregroundStyle(Brand.muted) }
                else {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: Space.s) { ForEach(targets) { t in ExploreChip(label: t.name, on: destination?.id == t.id) { destination = t }.accessibilityIdentifier("maps-dest-" + t.id) } }
                    }
                }
                HStack(spacing: Space.s) {
                    ExploreChip(label: "Walking", on: mode == Routing.walk, icon: "figure.walk") { mode = Routing.walk }.accessibilityIdentifier("maps-mode-walk")
                    ExploreChip(label: "Driving", on: mode == Routing.drive, icon: "car") { mode = Routing.drive }.accessibilityIdentifier("maps-mode-drive")
                }
                Button(busy ? "Asking…" : "Directions") { Task { await directions() } }.buttonStyle(GoldButtonStyle()).disabled(busy || destination == nil).opacity(destination == nil ? 0.5 : 1).accessibilityIdentifier("maps-directions")
                if loc.here == nil { Text("Waiting for your position.").font(.footnote).foregroundStyle(Brand.muted) }
            }
            if !problem.isEmpty { Text(problem).font(.footnote).foregroundStyle(Brand.danger) }
            Text("Routes come from the free routing.openstreetmap.de service and need internet. A saved route works offline.").font(.caption2).foregroundStyle(Brand.muted)
        }
    }

    @ViewBuilder private func routeResult(_ r: Route) -> some View {
        Text(r.name).font(Brand.display(20)).foregroundStyle(Brand.ivory)
        Text(Routing.distanceText(r.distanceM)).font(.headline).foregroundStyle(Brand.goldBright)
        Text("about \(Routing.durationText(r.durationS)) \(r.mode == Routing.walk ? "on foot" : "by car") (estimate)").font(.subheadline).foregroundStyle(Brand.ivory).accessibilityIdentifier("maps-route-time")
        HStack(spacing: Space.s) {
            ExploreChip(label: "Walking", on: r.mode == Routing.walk, icon: "figure.walk") { Task { await reroute(r, Routing.walk) } }
            ExploreChip(label: "Driving", on: r.mode == Routing.drive, icon: "car") { Task { await reroute(r, Routing.drive) } }
        }
        if let s = r.steps.first { Text("First: \(s.text)").font(.footnote).foregroundStyle(Brand.ivory) }
        HStack(spacing: Space.s) {
            Button("Open in Apple Maps") { if let p = r.points.last { openURLString("http://maps.apple.com/?daddr=\(JFormat.fixed(p.lat, 6)),\(JFormat.fixed(p.lon, 6))&dirflg=\(r.mode == Routing.walk ? "w" : "d")") } }.buttonStyle(SoftButtonStyle())
            Button("Clear route") { places.saveRoute(nil); destination = nil }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("maps-clear-route")
        }
        DisclosureGroup(isExpanded: $stepsOpen) {
            ForEach(Array(r.steps.enumerated()), id: \.offset) { _, s in
                HStack(alignment: .top) { Text(s.text).font(.footnote).foregroundStyle(Brand.ivory); Spacer(); Text(Routing.distanceText(s.distanceM)).font(.footnote).foregroundStyle(Brand.muted) }.padding(.vertical, 2)
            }
        } label: { Text("All steps").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold) }.tint(Brand.gold)
        Text("Live following with voice is not available on iPhone yet. Use Open in Apple Maps for turn-by-turn.").font(.caption2).foregroundStyle(Brand.muted)
    }

    private func directions() async {
        guard let h = loc.here, let d = destination else { problem = loc.here == nil ? "Waiting for your position." : ""; return }
        busy = true; problem = ""; defer { busy = false }
        do { places.saveRoute(try await RouteFetcher.fetch(from: h, to: d.at, mode: mode, name: "To \(d.name)")) }
        catch let e as RoutingError { problem = e.message } catch { problem = "The route could not be asked for." }
    }

    private func reroute(_ r: Route, _ m: String) async {
        guard m != r.mode, let h = loc.here, let to = r.points.last else { return }
        busy = true; problem = ""; defer { busy = false }
        do { places.saveRoute(try await RouteFetcher.fetch(from: h, to: to, mode: m, name: r.name)); mode = m }
        catch let e as RoutingError { problem = e.message } catch { problem = "The route could not be asked for." }
    }

    // MARK: tiles

    private var tiles: some View {
        // three tiles: Save Place | Offline Map | More (My Places and all the old Map Tools)
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: Space.s), count: 3), spacing: Space.s) {
            tile("mappin.and.ellipse", "Save Place", id: "save") { draft = PlaceDraft(editing: nil, name: "", kind: places.pins.isEmpty ? "hotel" : "other", at: spot) }
            tile("arrow.down.circle", "Offline Map", id: "offline", on: panel == .offline) { panel = panel == .offline ? nil : .offline }
            Menu {
                Button { panel = panel == .places ? nil : .places } label: { Label("My Places", systemImage: "star") }
                Divider()
                Button { importing = true } label: { Label("Import GPX or KML", systemImage: "square.and.arrow.down") }
                Button { exportFile(gpx: true) } label: { Label("Export GPX", systemImage: "square.and.arrow.up") }
                Button { exportFile(gpx: false) } label: { Label("Export KML", systemImage: "square.and.arrow.up") }
                Button { openSpot("https://www.google.com/maps/search/?api=1&query=\(JFormat.fixed(spot.lat, 6)),\(JFormat.fixed(spot.lon, 6))") } label: { Label("Open this spot in Google Maps", systemImage: "map") }
                Button { openOrganic() } label: { Label("Open this spot in Organic Maps", systemImage: "map") }
                Button { openSpot("http://maps.apple.com/?ll=\(JFormat.fixed(spot.lat, 6)),\(JFormat.fixed(spot.lon, 6))&q=Marked%20spot") } label: { Label("Open this spot in Apple Maps", systemImage: "map") }
                Button { openURLString("https://apps.apple.com/app/organic-maps-offline-map/id1567437057") } label: { Label("Get Organic Maps", systemImage: "arrow.down.app") }
            } label: { tileLabel("ellipsis.circle", "More", on: panel == .places) }.accessibilityIdentifier("maps-tile-tools")
        }
    }

    private func tile(_ icon: String, _ title: String, id: String, on: Bool = false, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { tileLabel(icon, title, on: on) }.buttonStyle(.plain).accessibilityIdentifier("maps-tile-" + id).accessibilityAddTraits(on ? .isSelected : [])
    }
    private func tileLabel(_ icon: String, _ title: String, on: Bool) -> some View {
        VStack(spacing: 4) {
            Image(systemName: icon).font(.title3)
            Text(title).font(.caption.weight(.semibold)).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.8)
        }.foregroundStyle(on ? Brand.ink : Brand.ivory).frame(maxWidth: .infinity, minHeight: 72).padding(.horizontal, 2)
            .background(on ? AnyShapeStyle(Brand.goldGradient) : AnyShapeStyle(Brand.card), in: RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(Brand.gold.opacity(on ? 0 : 0.18), lineWidth: 1))
    }

    // MARK: offline map panel

    private var estimate: (text: String, ok: Bool) {
        guard let b = bounds else { return ("Move the map to the area you want.", false) }
        let w = b.sw.longitude, s = b.sw.latitude, e = b.ne.longitude, n = b.ne.latitude
        guard let z = MapMath.bestMaxZoom(west: w, south: s, east: e, north: n) else { return ("This area is too large. Zoom in on one city or district.", false) }
        let tiles = MapMath.tileCount(west: w, south: s, east: e, north: n, minZoom: MapMath.minZoom, maxZoom: z)
        return ("Estimated size about \(MapMath.mb(MapMath.estimateBytes(tiles))) (an estimate; the real size shows after the download).", true)
    }
    private var freeBytes: Int64 { (try? URL(fileURLWithPath: NSHomeDirectory()).resourceValues(forKeys: [.volumeAvailableCapacityForImportantUsageKey]).volumeAvailableCapacityForImportantUsage) ?? 0 }

    private var offlinePanel: some View {
        BrandCard(title: "Offline Map") {
            if let h = hotel {
                Button("Save area around \(h.name)") { downloadBox(MapMath.boxAround(lat: h.lat, lon: h.lon, radiusKm: 2), "Around \(h.name)") }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("maps-save-hotel-area")
                Text("One tap, about 4 km wide. Or choose another area below.").font(.footnote).foregroundStyle(Brand.muted)
            }
            Text("Works offline once saved. Saving needs internet.").font(.caption2).foregroundStyle(Brand.muted)
            TextField("Name", text: $areaName).brandField().foregroundStyle(Brand.ivory).accessibilityIdentifier("maps-area-name")
            Text(estimate.text).font(.footnote).foregroundStyle(Brand.ivory).accessibilityIdentifier("maps-estimate")
            Text("Free space on this phone: \(MapMath.mb(freeBytes))").font(.footnote).foregroundStyle(Brand.muted)
            downloadButton
            if let a = offline.areas.first(where: { !$0.complete }) { ProgressView(value: Double(a.percent), total: 100).tint(Brand.gold); Text("Downloading \"\(a.name)\": \(a.percent)%").font(.footnote).foregroundStyle(Brand.ivory) }
            if !offline.message.isEmpty { Text(offline.message).font(.footnote).foregroundStyle(Brand.ivory) }
            Text("Up to 3,000 tiles and 50 MB per download, only when you ask. The map data is free (OpenFreeMap). iOS decides whether downloads may use mobile data.").font(.caption2).foregroundStyle(Brand.muted)
        }
    }

    @ViewBuilder private var downloadButton: some View {
        let b = Button("Download this area") { downloadVisible() }.disabled(!estimate.ok).opacity(estimate.ok ? 1 : 0.5).accessibilityIdentifier("maps-download")
        if hotel == nil { b.buttonStyle(GoldButtonStyle()) } else { b.buttonStyle(SoftButtonStyle()) }
    }

    private func downloadVisible() {
        guard let b = bounds else { return }
        downloadBox([b.sw.longitude, b.sw.latitude, b.ne.longitude, b.ne.latitude], areaName.trimmingCharacters(in: .whitespaces).isEmpty ? "Map area" : areaName)
    }
    private func downloadBox(_ b: [Double], _ name: String) {
        if offline.save(name: name, west: b[0], south: b[1], east: b[2], north: b[3]) {
            Task { await nearby.fetchAreaPlaces(name: name, south: b[1], west: b[0], north: b[3], east: b[2]) }          // the places around it work offline too
        }
    }

    // MARK: my places

    private var placesPanel: some View {
        BrandCard(title: "My Places") {
            HStack(spacing: Space.s) {
                ForEach([("hotel", "Hotel"), ("airport", "Airport"), ("parking", "Parking")], id: \.0) { k, l in
                    ExploreChip(label: l) {
                        if let p = places.pins.first(where: { $0.kind == k }) { dropped = nil; go(p.lat, p.lon); info = "" } else { info = "No \(l.lowercased()) is saved yet. Tap Save Place to add one." }
                    }.accessibilityIdentifier("maps-chip-" + k)
                }
            }
            if places.pins.isEmpty { Text("Nothing saved yet. Tap Save Place. The first place you save becomes your hotel.").font(.footnote).foregroundStyle(Brand.muted) }
            ForEach(places.pins) { p in placeCard(p) }
        }
    }

    private func placeCard(_ p: Pin) -> some View {
        HStack(spacing: Space.s) {
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) { Text(p.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).lineLimit(2); if p.home { Text("my hotel").font(.caption2).foregroundStyle(Brand.gold) } }
                Text(SafePlaces.kindLabel(p.kind) + (loc.here.map { " · " + Geo.format(Nav.distanceM($0, p.at) / 1000) } ?? "")).font(.caption).foregroundStyle(Brand.muted)
            }
            Spacer(minLength: 0)
            Button { destination = MapTarget(id: "pin\(p.id)", name: p.name, at: p.at); Task { await directions() } } label: { Image(systemName: "arrow.triangle.turn.up.right.diamond").foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch) }.accessibilityLabel("Directions to \(p.name)")
            Menu {
                Button("Show") { dropped = nil; go(p.lat, p.lon) }
                Button("Rename or change type") { draft = PlaceDraft(editing: p.id, name: p.name, kind: p.kind, at: p.at) }
                if !p.home { Button("Set as my hotel") { places.setPrimary(p.id) } }
                Button("Save map around it") { downloadBox(MapMath.boxAround(lat: p.lat, lon: p.lon, radiusKm: 3), "Around \(p.name)") }
                Button("Delete", role: .destructive) { places.delete(p.id) }
            } label: { Image(systemName: "ellipsis.circle").font(.title3).foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch) }.accessibilityLabel("More for \(p.name)")
        }.padding(.horizontal, Space.m).background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 16))
    }

    private func saveDraft(_ d: PlaceDraft, _ name: String, _ kind: String) {
        if let id = d.editing { places.update(id, name: name, kind: kind) }
        else { places.add(name: name, at: d.at, kind: kind, primary: kind == "hotel" && (places.pins.isEmpty || !places.pins.contains { $0.home })) }
        dropped = nil
    }

    // MARK: saved maps

    private var savedMaps: some View {
        let total = offline.areas.reduce(Int64(0)) { $0 + $1.bytes }
        return BrandCard(title: "Saved Maps (Offline)") {
            Text(offline.areas.isEmpty ? "None yet" : "\(offline.areas.count) saved · \(MapMath.mb(total))").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).accessibilityIdentifier("maps-saved-count")
            ForEach(offline.areas) { a in
                HStack(spacing: Space.s) {
                    Image(systemName: a.complete ? "checkmark.circle.fill" : "arrow.down.circle").foregroundStyle(a.complete ? Color.green : Brand.gold)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(a.name).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                        let n = nearby.areaSets.first { $0.name == a.name }?.places.count ?? 0
                        Text((a.complete ? MapMath.mb(a.bytes) : "Downloading \(a.percent)%") + (n > 0 ? " · \(n) places work offline" : "") + countryText(a)).font(.caption).foregroundStyle(Brand.muted)
                    }
                    Spacer(minLength: 0)
                    if let b = a.box { Button { go((b[1] + b[3]) / 2, (b[0] + b[2]) / 2, zoom: 12) } label: { Image(systemName: "scope").foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch) }.accessibilityLabel("Show \(a.name)") }
                    Button { deleting = a } label: { Image(systemName: "trash").foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch) }.accessibilityLabel("Delete \(a.name)")
                }
            }
            Text("Offline areas are saved in the Standard style. The Bright and Light styles need internet.").font(.caption2).foregroundStyle(Brand.muted)
        }
    }

    /// The country of the CENTRE of a saved map (nearest bundled city, an approximation), as " · Vietnam". Nothing when unknown.
    private func countryText(_ a: OfflineMaps.Area) -> String {
        guard let b = a.box, b.count == 4 else { return "" }
        let iso = CountryAt.forSavedMap(box: [b[1], b[0], b[3], b[2]], fallback: "")
        if iso.isEmpty { return "" }
        return Locale(identifier: "en").localizedString(forRegionCode: iso.uppercased()).map { " · " + $0 } ?? ""
    }

    // MARK: map tools

    private func openSpot(_ url: String) { openURLString(url) }
    private func openOrganic() {
        let s = spot
        guard let u = URL(string: "om://map?v=1&ll=\(JFormat.fixed(s.lat, 6)),\(JFormat.fixed(s.lon, 6))&n=Marked%20spot") else { return }
        UIApplication.shared.open(u) { ok in if !ok { DispatchQueue.main.async { info = "Organic Maps is not installed. Use Get Organic Maps in Map Tools." } } }
    }

    private func exportFile(gpx: Bool) {
        let pts = places.pins.map { PlacePoint(name: $0.name, lat: $0.lat, lon: $0.lon, note: $0.note) }
        if pts.isEmpty { info = "There are no saved places to export yet."; return }
        let text = gpx ? PlaceFile.gpx(pts) : PlaceFile.kml(pts)
        let f = FileManager.default.temporaryDirectory.appendingPathComponent(gpx ? "Travel Buddy places.gpx" : "Travel Buddy places.kml")
        do { try text.write(to: f, atomically: true, encoding: .utf8); share = ShareItems(items: [f]) } catch { info = "The file could not be made." }
    }

    private func importFile(_ r: Result<[URL], Error>) {
        guard case .success(let urls) = r, let u = urls.first else { info = "The file could not be opened."; return }
        let scoped = u.startAccessingSecurityScopedResource(); defer { if scoped { u.stopAccessingSecurityScopedResource() } }
        guard let data = try? Data(contentsOf: u), data.count <= PlaceFile.MAX_BYTES, let text = String(data: data, encoding: .utf8) else { info = "That file is too big or cannot be read."; return }
        let found = PlaceFile.parseAny(text)
        if found.isEmpty { info = "No places were found in that file (only GPX waypoints and KML points are read)."; return }
        let existing = places.pins.map { PlacePoint(name: $0.name, lat: $0.lat, lon: $0.lon) }
        let fresh = PlaceFile.newOnly(found, existing)
        var added = 0
        for p in fresh where places.add(name: p.name, at: LatLon(p.lat, p.lon), kind: "other", note: p.note) { added += 1 }
        info = added == 0 ? "Those \(found.count) places are already saved." : "Imported \(added) place\(added == 1 ? "" : "s")."
        if added > 0, let p = fresh.first { go(p.lat, p.lon, zoom: 12) }
    }
}

/// What works with no signal right now (the status chip, opened).
private struct StatusSheet: View {
    let lines: [String]
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        VStack(alignment: .leading, spacing: Space.m) {
            Text("What works offline").font(Brand.display(24, weight: .bold)).foregroundStyle(Brand.ivory)
            ForEach(lines, id: \.self) { Text($0).font(.subheadline).foregroundStyle(Brand.ivory) }
            Spacer(minLength: 0)
            Button("Got it") { dismiss() }.buttonStyle(GoldButtonStyle())
        }.padding(Space.xl).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading).background(Brand.obsidian.ignoresSafeArea()).presentationDetents([.medium, .large])
    }
}

/// Name and type of a place being saved or edited.
private struct PlaceDraftSheet: View {
    let draft: PlaceDraft
    let onSave: (String, String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var name: String
    @State private var kind: String
    init(draft: PlaceDraft, onSave: @escaping (String, String) -> Void) { self.draft = draft; self.onSave = onSave; _name = State(initialValue: draft.name); _kind = State(initialValue: draft.kind) }
    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: Space.m) {
                Text(draft.editing == nil ? "Name this place" : "Rename or change type").font(Brand.display(22, weight: .bold)).foregroundStyle(Brand.ivory)
                TextField("Name (for example Hotel Lotus)", text: $name).brandField().foregroundStyle(Brand.ivory).accessibilityIdentifier("place-name")
                FlowLayout(spacing: 8) {
                    ForEach([("hotel", "Hotel"), ("airport", "Airport"), ("parking", "Parking"), ("other", "Other")], id: \.0) { k, l in BrandChip(text: l, selected: kind == k) { kind = k } }
                }
                if draft.editing == nil { Text("The first place you save as Hotel becomes your main hotel.").font(.footnote).foregroundStyle(Brand.muted) }
                Spacer(minLength: 0)
                Button("Save") { onSave(name, kind); dismiss() }.buttonStyle(GoldButtonStyle()).disabled(name.trimmingCharacters(in: .whitespaces).isEmpty).accessibilityIdentifier("place-save")
            }.padding(Space.screen).background(Brand.obsidian.ignoresSafeArea())
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }.preferredColorScheme(.dark).presentationDetents([.medium])
    }
}
