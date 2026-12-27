import SwiftUI
import MapLibre
import TravelMateCore

let mapStyleURL = URL(string: "https://tiles.openfreemap.org/styles/liberty")!

/// The map (MapLibre, with the free OpenFreeMap style): saved places, the saved route and the walking trail drawn on it.
struct MapLibreView: UIViewRepresentable {
    var pins: [Pin]
    var route: [LatLon]
    var trail: [LatLon]
    var centerRequest: Int
    var userAt: LatLon?
    var onRegion: (MLNCoordinateBounds) -> Void

    func makeUIView(context: Context) -> MLNMapView {
        let m = MLNMapView(frame: .zero, styleURL: mapStyleURL)
        m.delegate = context.coordinator; m.showsUserLocation = true; m.logoView.isHidden = false
        m.setCenter(CLLocationCoordinate2D(latitude: 21.0285, longitude: 105.8542), zoomLevel: 2, animated: false)
        return m
    }

    func updateUIView(_ m: MLNMapView, context: Context) {
        let c = context.coordinator; c.onRegion = onRegion
        if let old = m.annotations { m.removeAnnotations(old) }
        for p in pins { let a = MLNPointAnnotation(); a.coordinate = CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon); a.title = p.name; a.subtitle = SafePlaces.kindLabel(p.kind); m.addAnnotation(a) }
        if route.count >= 2 { var cs = route.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }; let l = RouteLine(coordinates: &cs, count: UInt(cs.count)); m.addAnnotation(l) }
        if trail.count >= 2 { var cs = trail.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }; let l = TrailLine(coordinates: &cs, count: UInt(cs.count)); m.addAnnotation(l) }
        if c.lastCenter != centerRequest, let u = userAt { c.lastCenter = centerRequest; m.setCenter(CLLocationCoordinate2D(latitude: u.lat, longitude: u.lon), zoomLevel: 15, animated: true) }
    }

    func makeCoordinator() -> Coordinator { Coordinator(onRegion) }

    final class RouteLine: MLNPolyline {}
    final class TrailLine: MLNPolyline {}

    final class Coordinator: NSObject, MLNMapViewDelegate {
        var onRegion: (MLNCoordinateBounds) -> Void; var lastCenter = 0
        init(_ f: @escaping (MLNCoordinateBounds) -> Void) { onRegion = f }
        func mapView(_ mapView: MLNMapView, regionDidChangeAnimated animated: Bool) { onRegion(mapView.visibleCoordinateBounds) }
        func mapView(_ mapView: MLNMapView, annotationCanShowCallout annotation: MLNAnnotation) -> Bool { true }
        func mapView(_ mapView: MLNMapView, strokeColorForShapeAnnotation annotation: MLNShape) -> UIColor { annotation is RouteLine ? .systemBlue : .systemOrange }
        func mapView(_ mapView: MLNMapView, lineWidthForPolylineAnnotation annotation: MLNPolyline) -> CGFloat { annotation is RouteLine ? 5 : 3 }
        func mapView(_ mapView: MLNMapView, alphaForShapeAnnotation annotation: MLNShape) -> CGFloat { 0.9 }
    }
}

/// Offline map areas kept on the phone by the map library. Each download is started by the user.
@MainActor @Observable
final class OfflineMaps {
    struct Area: Identifiable { let id: Int; let pack: MLNOfflinePack; let name: String; let bytes: Int64; let complete: Bool; let percent: Int; var box: [Double]? = nil }
    private(set) var areas: [Area] = []
    var message = ""
    private var observer: NSObjectProtocol?
    private var stopped = Set<ObjectIdentifier>()          // packs already thrown away for being over 50 MB: later progress messages for them are ignored

    init() {
        MLNOfflineStorage.shared.setMaximumAmbientCacheSize(30 * 1024 * 1024, withCompletionHandler: { _ in })      // places you look at while online still show with no signal
        observer = NotificationCenter.default.addObserver(forName: NSNotification.Name.MLNOfflinePackProgressChanged, object: nil, queue: .main) { [weak self] n in
            MainActor.assumeIsolated { self?.progress(n) }
        }
        refresh()
    }

    private static func name(of pack: MLNOfflinePack) -> String { (try? JSONSerialization.jsonObject(with: pack.context) as? [String: Any])?["name"] as? String ?? "Area" }

    func refresh() {
        let packs = MLNOfflineStorage.shared.packs ?? []
        areas = packs.enumerated().map { i, p in
            let pr = p.progress
            return Area(id: i, pack: p, name: Self.name(of: p), bytes: Int64(pr.countOfBytesCompleted), complete: p.state == .complete,
                        percent: pr.countOfResourcesExpected == 0 ? 0 : Int(pr.countOfResourcesCompleted * 100 / pr.countOfResourcesExpected), box: Self.box(of: p))
        }
    }

    private func progress(_ n: Notification) {
        guard let pack = n.object as? MLNOfflinePack else { return }
        if stopped.contains(ObjectIdentifier(pack)) { return }
        let pr = pack.progress; let name = Self.name(of: pack)
        if OfflinePlan.overLimit(bytes: Int64(pr.countOfBytesCompleted)) {                       // over the 50 MB rule: stop and throw the partial download away
            stopped.insert(ObjectIdentifier(pack))
            pack.suspend(); MLNOfflineStorage.shared.removePack(pack) { _ in }
            message = "Stopped: area exceeded 50 MB. Choose a smaller area."
        } else {
            let done = pack.state == .complete || (pr.countOfResourcesExpected > 0 && pr.countOfResourcesCompleted >= pr.countOfResourcesExpected)
            message = OfflinePlan.progressText(name: name, completed: Int64(pr.countOfResourcesCompleted), expected: Int64(pr.countOfResourcesExpected), bytes: Int64(pr.countOfBytesCompleted), complete: done)
        }
        refresh()
    }

    /// The box saved in the pack's context: west, south, east, north (older packs have none).
    private static func box(of pack: MLNOfflinePack) -> [Double]? {
        guard let o = try? JSONSerialization.jsonObject(with: pack.context) as? [String: Any], let b = o["box"] as? [Double], b.count == 4 else { return nil }
        return b
    }

    /// Starts the download. Returns false when it was refused (too big, no space); `message` then says why.
    @discardableResult
    func save(name: String, west: Double, south: Double, east: Double, north: Double) -> Bool {
        if let why = NetworkGate.shared.blockedReason(wifiOnly: OfflinePrefs.wifiOnly) { message = why; return false }      // Offline Center: Wi-Fi only
        let free = (try? URL(fileURLWithPath: NSHomeDirectory()).resourceValues(forKeys: [.volumeAvailableCapacityForImportantUsageKey]).volumeAvailableCapacityForImportantUsage) ?? 0
        switch OfflinePlan.decide(west: west, south: south, east: east, north: north, name: name, freeBytes: free) {
        case .refuse(let m): message = m; return false
        case .go(let z, _, let m):
            message = m
            let bounds = MLNCoordinateBounds(sw: CLLocationCoordinate2D(latitude: south, longitude: west), ne: CLLocationCoordinate2D(latitude: north, longitude: east))
            let region = MLNTilePyramidOfflineRegion(styleURL: mapStyleURL, bounds: bounds, fromZoomLevel: Double(MapMath.minZoom), toZoomLevel: Double(z))
            let ctx = (try? JSONSerialization.data(withJSONObject: ["name": name, "box": [west, south, east, north]])) ?? Data()
            MLNOfflineStorage.shared.addPack(for: region, withContext: ctx) { [weak self] pack, error in
                DispatchQueue.main.async { if let pack = pack { pack.resume() } else { self?.message = "The area could not be saved: \(error?.localizedDescription ?? "unknown problem")." }; self?.refresh() }
            }
            return true
        }
    }

    func delete(_ a: Area) { MLNOfflineStorage.shared.removePack(a.pack) { [weak self] _ in DispatchQueue.main.async { self?.refresh() } } }
}

struct MapScreen: View {
    @Environment(PlacesStore.self) private var places
    @State private var loc = LocationService()
    @State private var offline = OfflineMaps()
    @State private var bounds: MLNCoordinateBounds?
    @State private var center = 0
    @State private var naming = false
    @State private var name = ""
    @State private var showAreas = false

    var body: some View {
        ZStack(alignment: .bottom) {
            MapLibreView(pins: places.pins, route: places.route?.points ?? [], trail: places.trailPoints, centerRequest: center, userAt: loc.here) { bounds = $0 }.ignoresSafeArea(edges: .bottom)
            VStack(spacing: 8) {
                if !offline.message.isEmpty { Text(offline.message).font(.footnote).padding(8).background(.thinMaterial, in: RoundedRectangle(cornerRadius: 8)) }
                HStack {
                    Button { center += 1 } label: { Label("Where am I", systemImage: "location") }.buttonStyle(.borderedProminent)
                    Button { naming = true } label: { Label("Save this area", systemImage: "arrow.down.circle") }.buttonStyle(.bordered).background(.thinMaterial, in: Capsule())
                    Button { showAreas = true } label: { Label("Saved areas", systemImage: "square.stack") }.buttonStyle(.bordered).background(.thinMaterial, in: Capsule())
                }
            }.padding()
        }
        .navigationTitle("Map").navigationBarTitleDisplayMode(.inline)
        .onAppear { loc.start() }.onDisappear { loc.stop() }
        .alert("Save this area for offline use", isPresented: $naming) {
            TextField("Name (for example Hanoi centre)", text: $name)
            Button("Save") { if let b = bounds, !name.trimmingCharacters(in: .whitespaces).isEmpty { offline.save(name: name, west: b.sw.longitude, south: b.sw.latitude, east: b.ne.longitude, north: b.ne.latitude); name = "" } }
            Button("Cancel", role: .cancel) {}
        } message: { Text("Zoom in on one city or district first. Up to 50 MB, only when you ask.") }
        .sheet(isPresented: $showAreas) { SavedAreasSheet(offline: offline, aroundHere: loc.here) }
    }
}

struct SavedAreasSheet: View {
    @Environment(\.dismiss) private var dismiss
    let offline: OfflineMaps
    let aroundHere: LatLon?
    @Environment(PlacesStore.self) private var places

    var body: some View {
        NavigationStack {
            List {
                Section("Saved areas (work with no internet)") {
                    if offline.areas.isEmpty { Text("None yet. Zoom in on the map and tap Save this area.").foregroundStyle(.secondary) }
                    ForEach(offline.areas) { a in
                        HStack { VStack(alignment: .leading) { Text(a.name).font(.headline); Text(a.complete ? "Saved · \(MapMath.mb(a.bytes))" : "Downloading \(a.percent)%").font(.footnote).foregroundStyle(.secondary) }; Spacer(); Button("Delete", role: .destructive) { offline.delete(a) }.buttonStyle(.borderless) }
                    }
                }
                Section("Quick save (about 3 km around)") {
                    if let h = aroundHere { Button("Around where I am") { save("Around me", h) } }
                    if let hotel = SafePlaces.choose(places.safePlaces, here: aroundHere) { Button("Around \(hotel.name)") { save("Around \(hotel.name)", hotel.at) } }
                }
                if !offline.message.isEmpty { Section { Text(offline.message).font(.footnote) } }
            }
            .navigationTitle("Offline maps").toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
    }
    private func save(_ name: String, _ p: LatLon) { let b = MapMath.boxAround(lat: p.lat, lon: p.lon, radiusKm: 3); offline.save(name: name, west: b[0], south: b[1], east: b[2], north: b[3]) }
}
