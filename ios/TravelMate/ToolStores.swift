import Foundation
import Observation
import CoreLocation
import TravelMateCore

/// A small saved list in the private folder, shared by the tool stores.
final class JSONFile<T: Codable> {
    private let url: URL
    init(_ directory: URL, _ name: String) { try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true); url = directory.appendingPathComponent(name) }
    func load() -> T? { (try? Data(contentsOf: url)).flatMap { try? JSONDecoder().decode(T.self, from: $0) } }
    func save(_ v: T) { if let d = try? JSONEncoder().encode(v) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) } }
}

/// The people met on business trips. Stays on the phone.
@Observable
final class ClientStore {
    private(set) var clients: [Client] = []
    private let file: JSONFile<[Client]>
    private var nextId: Int64 = 1
    init(directory: URL) { file = JSONFile(directory, "clients.json"); clients = file.load() ?? []; nextId = (clients.map { $0.id }.max() ?? 0) + 1 }

    @discardableResult
    func add(_ c: Client, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> Bool {
        let name = GroupSanitize.text(c.name, 80); guard !name.isEmpty else { return false }
        var n = c; n.id = nextId; nextId += 1; n.name = name; n.company = GroupSanitize.text(c.company, 80); n.role = GroupSanitize.text(c.role, 80); n.phone = GroupSanitize.text(c.phone, 40); n.email = GroupSanitize.text(c.email, 100)
        n.notes = c.notes.trimmingCharacters(in: .whitespacesAndNewlines); n.tags = ClientTools.encodeTags(ClientTools.tags(c.tags)); if n.metMillis == 0 { n.metMillis = now }
        clients.append(n); file.save(clients); return true
    }
    func update(_ c: Client) { if let i = clients.firstIndex(where: { $0.id == c.id }) { clients[i] = c; clients[i].tags = ClientTools.encodeTags(ClientTools.tags(c.tags)); file.save(clients) } }
    func delete(_ id: Int64) { clients.removeAll { $0.id == id }; file.save(clients) }
    func replaceAll(_ l: [Client]) { clients = l; nextId = (l.map { $0.id }.max() ?? 0) + 1; file.save(clients) }
}

/// Where the traveller has been, day by day. Private, on the phone.
@Observable
final class StayStore {
    private(set) var stays: [Stay] = []
    private let file: JSONFile<[Stay]>
    private var nextId: Int64 = 1
    init(directory: URL) { file = JSONFile(directory, "stays.json"); stays = file.load() ?? []; nextId = (stays.map { $0.id }.max() ?? 0) + 1 }

    /// Writes down today in `country` (see `Travels.plan`): extends the last stay or starts a new one.
    func autoLog(country: String?, today: Int64) {
        switch Travels.plan(last: stays.last, country: country, today: today) {
        case .nothing: break
        case .extend(let s, let to): if let i = stays.firstIndex(where: { $0.id == s.id }) { stays[i].endDay = to; file.save(stays) }
        case .create(var s): s.id = nextId; nextId += 1; stays.append(s); file.save(stays)
        }
    }
    @discardableResult
    func add(country: String, start: Int64, end: Int64, note: String = "") -> Bool {
        let c = country.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(); guard c.utf16.count == 2, end >= start else { return false }
        stays.append(Stay(id: nextId, country: c, startDay: start, endDay: end, note: GroupSanitize.text(note, 100), auto: false)); nextId += 1; file.save(stays); return true
    }
    func delete(_ id: Int64) { stays.removeAll { $0.id == id }; file.save(stays) }
    func replaceAll(_ l: [Stay]) { stays = l; nextId = (l.map { $0.id }.max() ?? 0) + 1; file.save(stays) }
}

/// Saved weather forecast and public holidays, so they can be read with no internet.
@Observable
final class FactsStore {
    struct Saved: Codable { var forecastJSON = ""; var forecastAt: Int64 = 0; var holidaysJSON: [String: String] = [:]; var holidaysAt: [String: Int64] = [:] }
    private(set) var saved = Saved()
    private let file: JSONFile<Saved>
    init(directory: URL) { file = JSONFile(directory, "facts.json"); saved = file.load() ?? Saved() }
    var forecast: [WeatherDay] { WeatherLogic.parse(saved.forecastJSON) }
    func saveForecast(_ json: String, now: Int64) { saved.forecastJSON = json; saved.forecastAt = now; file.save(saved) }
    func holidays(_ key: String) -> [Intel.Holiday] { Intel.parseHolidays(saved.holidaysJSON[key] ?? "") }
    func saveHolidays(_ key: String, _ json: String, now: Int64) { saved.holidaysJSON[key] = json; saved.holidaysAt[key] = now; file.save(saved) }
    func clearForecast() { saved.forecastJSON = ""; saved.forecastAt = 0; file.save(saved) }
}

/// Saved currency pairs and a short history of rates for them.
@Observable
final class RateWatch {
    struct Saved: Codable { var favourites = ""; var history = "" }
    private(set) var favourites: [RateTrend.Pair] = []
    private(set) var history: RateTrend.History = [:]
    private let file: JSONFile<Saved>
    init(directory: URL) { file = JSONFile(directory, "ratewatch.json"); let s = file.load() ?? Saved(); favourites = RateTrend.parseFavourites(s.favourites); history = RateTrend.decodeHistory(s.history) }
    private func save() { file.save(Saved(favourites: RateTrend.encodeFavourites(favourites), history: RateTrend.encodeHistory(history))) }
    func add(_ p: RateTrend.Pair, rates: [String: Double], today: Int64) { favourites = RateTrend.add(favourites, p); record(rates: rates, today: today) }
    func remove(_ p: RateTrend.Pair) { favourites.removeAll { $0 == p }; save() }
    /// Today's value of the saved pairs goes into the history (once a day, and after every download).
    func record(rates: [String: Double], today: Int64, extra: [String] = []) {
        let tracked = Set((favourites.flatMap { [$0.from, $0.to] } + extra).filter { $0.count == 3 })
        history = RateTrend.record(history, today: today, rates: rates, tracked: tracked); save()
    }
}

/// Places near the traveller (restaurants, hospitals...) and Wikipedia sights, saved for offline use.
@Observable
final class NearbyStore {
    struct Saved: Codable { var places: [Place] = []; var lat = 0.0; var lon = 0.0; var at: Int64 = 0; var radius = 0; var wiki: [WikiPlace] = []; var wikiAt: Int64 = 0 }
    private(set) var saved = Saved()
    private let file: JSONFile<Saved>
    private var lastFetch: Date = .distantPast
    var message = ""
    init(directory: URL) { file = JSONFile(directory, "nearby.json"); saved = file.load() ?? Saved() }

    func isFresh(lat: Double, lon: Double, radius: Int) -> Bool { Nearby.isFresh(savedLat: saved.lat, savedLon: saved.lon, savedAtMillis: saved.at, savedRadiusM: saved.radius, lat: lat, lon: lon, radiusM: radius, now: Int64(Date().timeIntervalSince1970 * 1000)) }

    /// Downloads places near a point. At most one request a minute, to be fair to the free service.
    func fetch(lat: Double, lon: Double, radius: Int = 1000) async {
        let wait = 60 - Date().timeIntervalSince(lastFetch); if wait > 0 { message = "Please wait \(Int(wait) + 1) seconds before updating again."; return }
        let body = "data=" + (Nearby.query(lat: lat, lon: lon, radiusM: radius).addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? "")
        var last = "The places service is not available."
        for server in Nearby.servers {
            guard let url = URL(string: server) else { continue }
            var r = URLRequest(url: url, timeoutInterval: 15); r.httpMethod = "POST"; r.httpBody = Data(body.utf8)
            r.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type"); r.setValue("TravelMate/0.1 (iOS; nearby places)", forHTTPHeaderField: "User-Agent")
            do {
                let (d, resp) = try await URLSession.shared.data(for: r); let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
                if (200...299).contains(code) {
                    let now = Int64(Date().timeIntervalSince1970 * 1000)
                    if let places = try? Nearby.parse(String(decoding: d, as: UTF8.self), now: now) { saved.places = places; saved.lat = lat; saved.lon = lon; saved.at = now; saved.radius = radius; file.save(saved); lastFetch = Date(); message = "Saved \(places.count) places for offline use."; return }
                    continue                                                           // a damaged reply: try the next server
                }
                last = [429, 502, 503, 504].contains(code) ? "The places service is busy. Try again in a minute." : "The places service answered \(code)."
            } catch { last = "The places service did not answer: there is no internet, or the free service is busy. Try again in a minute." }
        }
        message = last
    }

    func fetchWiki(lat: Double, lon: Double) async {
        guard let url = URL(string: Wiki.url(lat: lat, lon: lon)) else { return }
        var r = URLRequest(url: url, timeoutInterval: 15); r.setValue("TravelMate/0.7 (iOS; offline travel app)", forHTTPHeaderField: "User-Agent"); r.setValue("application/json", forHTTPHeaderField: "Accept")
        do {
            let (d, resp) = try await URLSession.shared.data(for: r)
            guard (resp as? HTTPURLResponse)?.statusCode == 200 else { message = "Wikipedia answered \((resp as? HTTPURLResponse)?.statusCode ?? 0). Try again later."; return }
            saved.wiki = try Wiki.parse(String(decoding: d, as: UTF8.self)); saved.wikiAt = Int64(Date().timeIntervalSince1970 * 1000); file.save(saved); message = "Saved \(saved.wiki.count) sights."
        } catch let e as NearbyError { message = e.message } catch { message = "No internet connection, or Wikipedia could not be reached." }
    }
}

/// The country the traveller is in. The iPhone has no offline country lookup, so it asks the system once for the place name of the position.
@Observable
final class CountryService {
    private(set) var iso: String?
    private let geocoder = CLGeocoder()
    var current: String? { iso ?? Locale.current.region?.identifier.lowercased() }
    func update(from location: CLLocation?) {
        guard let l = location else { return }
        geocoder.reverseGeocodeLocation(l) { [weak self] marks, _ in
            if let c = marks?.first?.isoCountryCode?.lowercased() { DispatchQueue.main.async { self?.iso = c } }
        }
    }
}
