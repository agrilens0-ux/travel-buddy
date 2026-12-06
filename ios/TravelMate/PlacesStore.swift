import Foundation
import Observation
import CoreLocation
import TravelMateCore

/// Saved places (hotel, airport, safe meeting point), the walking trail and the saved route. Kept in the private folder.
@Observable
final class PlacesStore {
    private(set) var pins: [Pin] = []
    private(set) var crumbs: [Crumb] = []
    private(set) var route: Route?
    private let dir: URL
    private var nextPin: Int64 = 1

    init(directory: URL) {
        dir = directory
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        if let d = try? Data(contentsOf: dir.appendingPathComponent("pins.json")), let v = try? JSONDecoder().decode([Pin].self, from: d) { pins = v; nextPin = (v.map { $0.id }.max() ?? 0) + 1 }
        if let d = try? Data(contentsOf: dir.appendingPathComponent("trail.json")), let v = try? JSONDecoder().decode([Crumb].self, from: d) { crumbs = v }
        route = (try? String(contentsOf: dir.appendingPathComponent("route.json"), encoding: .utf8)).flatMap { Routing.decode($0) }
    }

    private func write(_ name: String, _ data: Data?) { if let d = data { try? d.write(to: dir.appendingPathComponent(name), options: [.atomic, .completeFileProtection]) } }
    private func savePins() { write("pins.json", try? JSONEncoder().encode(pins)) }

    var safePlaces: [SafePlace] { pins.map { $0.safePlace } }

    @discardableResult
    func add(name: String, at: LatLon, kind: String, note: String = "", primary: Bool = false) -> Bool {
        let n = GroupSanitize.text(name, 60); guard !n.isEmpty, Geo.validLat(at.lat), Geo.validLon(at.lon), SafePlaces.kinds.contains(kind) else { return false }
        if primary { for i in pins.indices { pins[i].home = false } }              // only one main hotel
        pins.append(Pin(id: nextPin, name: n, lat: at.lat, lon: at.lon, note: GroupSanitize.text(note, 200), home: primary, kind: kind)); nextPin += 1; savePins(); return true
    }
    func setPrimary(_ id: Int64) { for i in pins.indices { pins[i].home = pins[i].id == id }; savePins() }
    func delete(_ id: Int64) { pins.removeAll { $0.id == id }; savePins() }
    /// Renames a place and/or changes its type (My Places > Rename or change type).
    func update(_ id: Int64, name: String, kind: String) {
        let n = GroupSanitize.text(name, 60)
        guard !n.isEmpty, SafePlaces.kinds.contains(kind), let i = pins.firstIndex(where: { $0.id == id }) else { return }
        pins[i].name = n; pins[i].kind = kind; savePins()
    }
    func replaceAll(_ list: [Pin]) { pins = list; nextPin = (list.map { $0.id }.max() ?? 0) + 1; savePins() }

    /// Adds a breadcrumb if it is far enough from the last one and the fix is good enough to trust. The trail never grows past its limit.
    @discardableResult
    func record(_ p: LatLon, accuracyM: Float?, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> Bool {
        guard Trail.shouldRecord(last: crumbs.last.map { LatLon($0.lat, $0.lon) }, now: p, accuracyM: accuracyM) else { return false }
        crumbs.append(Crumb(id: Int64(crumbs.count + 1), lat: p.lat, lon: p.lon, timeMillis: now))
        if crumbs.count > Trail.maxPoints { crumbs.removeFirst(crumbs.count - Trail.maxPoints) }
        write("trail.json", try? JSONEncoder().encode(crumbs)); return true
    }
    func clearTrail() { crumbs = []; write("trail.json", try? JSONEncoder().encode(crumbs)) }
    var trailPoints: [LatLon] { crumbs.map { LatLon($0.lat, $0.lon) } }

    func saveRoute(_ r: Route?) {
        route = r
        if let r = r { try? Routing.encode(r).write(to: dir.appendingPathComponent("route.json"), atomically: true, encoding: .utf8) } else { try? FileManager.default.removeItem(at: dir.appendingPathComponent("route.json")) }
    }
}

/// Position and compass heading, only while a screen that needs them is open. Nothing is tracked in the background.
@Observable
final class LocationService: NSObject, CLLocationManagerDelegate {
    private(set) var location: CLLocation?
    private(set) var heading: Double?
    private(set) var denied = false
    private let manager = CLLocationManager()

    override init() { super.init(); manager.delegate = self; manager.desiredAccuracy = kCLLocationAccuracyBest; manager.distanceFilter = 5 }

    func start() {
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .denied, .restricted: denied = true
        default: begin()
        }
    }
    func stop() { manager.stopUpdatingLocation(); manager.stopUpdatingHeading() }
    private func begin() { denied = false; manager.startUpdatingLocation(); if CLLocationManager.headingAvailable() { manager.startUpdatingHeading() } }

    func locationManagerDidChangeAuthorization(_ m: CLLocationManager) {
        switch m.authorizationStatus { case .authorizedAlways, .authorizedWhenInUse: begin(); case .denied, .restricted: denied = true; default: break }
    }
    /// One good fix is enough for Nearby (and SOS): with `stopAfterFix` the listener stops after the first reading of 150 m or better.
    var stopAfterFix = false
    func locationManager(_ m: CLLocationManager, didUpdateLocations l: [CLLocation]) {
        location = l.last
        if stopAfterFix, let a = l.last?.horizontalAccuracy, FixPolicy.settled(a) { m.stopUpdatingLocation(); m.stopUpdatingHeading() }
    }
    func locationManager(_ m: CLLocationManager, didUpdateHeading h: CLHeading) { heading = h.trueHeading >= 0 ? h.trueHeading : h.magneticHeading }
    func locationManager(_ m: CLLocationManager, didFailWithError e: Error) {}

    var here: LatLon? { location.map { LatLon($0.coordinate.latitude, $0.coordinate.longitude) } }
}

/// Asks the free OpenStreetMap routing service for a route. Only the start and end points are sent.
enum RouteFetcher {
    static func fetch(from: LatLon, to: LatLon, mode: String, name: String) async throws -> Route {
        guard let url = URL(string: Routing.url(mode, from: from, to: to)) else { throw RoutingError(message: "The route could not be asked for.") }
        var req = URLRequest(url: url, timeoutInterval: 20); req.setValue("TravelMate/0.1 (iOS)", forHTTPHeaderField: "User-Agent")
        let (data, resp): (Data, URLResponse)
        do { (data, resp) = try await URLSession.shared.data(for: req) } catch { throw RoutingError(message: "No internet, so a new route cannot be asked for. A saved route still works.") }
        guard (resp as? HTTPURLResponse)?.statusCode == 200 || (resp as? HTTPURLResponse)?.statusCode == 400 else { throw RoutingError(message: "The routing service is not available right now. Try again later.") }
        return try Routing.parse(String(decoding: data, as: UTF8.self), name: name, mode: mode, now: Int64(Date().timeIntervalSince1970 * 1000))
    }
}
