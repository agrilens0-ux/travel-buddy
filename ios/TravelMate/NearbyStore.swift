import Foundation
import Observation
import TravelMateCore

/// Places near the traveller (restaurants, clubs, hospitals, hotels...) and Wikipedia sights, saved for offline use. Also the private stars and notes,
/// and the places saved together with each offline map area. Same steps and texts as Android's Nearby page.
@Observable
final class NearbyStore {
    /// Where, when and how wide one extra kind (hotels, attractions...) was last downloaded.
    struct Kind: Codable { var lat = 0.0; var lon = 0.0; var at: Int64 = 0; var radius = 0 }
    struct Saved: Codable {
        var places: [Place] = []; var lat = 0.0; var lon = 0.0; var at: Int64 = 0; var radius = 0; var wiki: [WikiPlace] = []; var wikiAt: Int64 = 0
        var kinds: [String: Kind]? = nil
    }
    private(set) var saved = Saved()
    private(set) var notes: [Int64: PlaceNote] = [:]
    private(set) var areaSets: [AreaPlaceSet] = []
    private let file: JSONFile<Saved>
    private let notesURL: URL
    private let areaDir: URL
    private var lastFetch: Date = .distantPast
    private var lastMore: Date = .distantPast
    var message = ""
    var wikiMessage = ""
    var busy = false
    var wikiBusy = false
    /// True when the last update failed because the free service was busy: the page then offers Retry.
    var failedBusy = false

    init(directory: URL) {
        file = JSONFile(directory, "nearby.json"); saved = file.load() ?? Saved()
        notesURL = directory.appendingPathComponent("placenotes.json")
        notes = PlaceNotes.decode(try? String(contentsOf: notesURL, encoding: .utf8))
        areaDir = directory.appendingPathComponent("area_places")
        try? FileManager.default.createDirectory(at: areaDir, withIntermediateDirectories: true)
        reloadAreas()
    }

    private static func nowMillis() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
    func isFresh(lat: Double, lon: Double, radius: Int) -> Bool { Nearby.isFresh(savedLat: saved.lat, savedLon: saved.lon, savedAtMillis: saved.at, savedRadiusM: saved.radius, lat: lat, lon: lon, radiusM: radius, now: Self.nowMillis()) }
    func isMoreFresh(_ kind: String, lat: Double, lon: Double, radius: Int) -> Bool {
        guard let k = saved.kinds?[kind] else { return false }
        return Nearby.isFresh(savedLat: k.lat, savedLon: k.lon, savedAtMillis: k.at, savedRadiusM: k.radius, lat: lat, lon: lon, radiusM: radius, now: Self.nowMillis())
    }

    /// Saves the user's own stars and note for a place (private, only on this phone). No stars and no text removes it.
    func saveNote(id: Int64, name: String, stars: Int, text: String) {
        notes = PlaceNotes.put(notes, placeId: id, name: name, stars: stars, note: text, now: Self.nowMillis())
        try? PlaceNotes.encode(notes).write(to: notesURL, atomically: true, encoding: .utf8)
    }

    // MARK: places saved with offline areas

    func reloadAreas() {
        let files = (try? FileManager.default.contentsOfDirectory(at: areaDir, includingPropertiesForKeys: nil)) ?? []
        areaSets = files.filter { $0.pathExtension == "json" }.compactMap { (try? String(contentsOf: $0, encoding: .utf8)).flatMap { AreaPlaces.decode($0) } }.sorted { $0.savedAt > $1.savedAt }
    }
    func saveArea(_ s: AreaPlaceSet) {
        try? AreaPlaces.encode(s).write(to: areaDir.appendingPathComponent(AreaPlaces.fileName(s.name)), atomically: true, encoding: .utf8); reloadAreas()
    }
    func deleteArea(named name: String) { try? FileManager.default.removeItem(at: areaDir.appendingPathComponent(AreaPlaces.fileName(name))); reloadAreas() }

    /// Saves the places around an offline map area with it, so Nearby works there with no signal. Best effort: the map is already saved either way.
    func fetchAreaPlaces(name: String, south: Double, west: Double, north: Double, east: Double) async {
        let c = AreaPlaces.circleFor(south: south, west: west, north: north, east: east)
        guard let found = try? await post(Nearby.query(lat: c.lat, lon: c.lon, radiusM: c.radiusM), lat: c.lat, lon: c.lon, radius: c.radiusM) else { return }
        let inside = AreaPlaces.inside(found, south: south, west: west, north: north, east: east)
        if !inside.isEmpty { saveArea(AreaPlaceSet(name: name, south: south, west: west, north: north, east: east, savedAt: Self.nowMillis(), places: inside)) }
    }

    // MARK: downloading

    private func storeBase(_ found: [Place], lat: Double, lon: Double, radius: Int) {
        let base = Set(Nearby.labels.map { $0.0 }.filter { $0 != Nearby.VEG })
        let moved = saved.at == 0 || Geo.distanceKm(saved.lat, saved.lon, lat, lon) * 1000 > 150
        let keep = moved ? [] : saved.places.filter { !base.contains($0.category) }          // downloaded extra kinds survive a refresh at the same spot
        if moved { saved.kinds = nil }
        saved.places = Nearby.capNearest(found + keep, lat: lat, lon: lon)
        saved.lat = lat; saved.lon = lon; saved.at = Self.nowMillis(); saved.radius = radius; file.save(saved)
    }

    /// Asks the servers in turn and returns the nearest places of each kind. Throws when none answered well.
    private func post(_ question: String, lat: Double, lon: Double, radius: Int) async throws -> [Place] {
        let body = "data=" + Nearby.formEncode(question)
        var last: NearbyError?
        for server in Nearby.servers {
            guard let url = URL(string: server) else { continue }
            var r = URLRequest(url: url, timeoutInterval: Double(Nearby.readTimeoutMs(radius)) / 1000); r.httpMethod = "POST"; r.httpBody = Data(body.utf8)
            r.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type"); r.setValue(Nearby.userAgent, forHTTPHeaderField: "User-Agent")
            do {
                let (d, resp) = try await URLSession.shared.data(for: r); let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
                if (200...299).contains(code) {
                    let text = String(decoding: d, as: UTF8.self)
                    if Nearby.isBusyReply(text) { last = NearbyError("The places service is busy. Try again in a minute."); continue }      // it ran out of time: try the next server
                    do { return Nearby.capNearest(try Nearby.parse(text, now: Self.nowMillis()), lat: lat, lon: lon) }
                    catch let e as NearbyError { last = e; continue }                                                                         // a damaged reply: try the next server
                }
                last = NearbyError([429, 502, 503, 504].contains(code) ? "The places service is busy. Try again in a minute." : "The places service answered \(code).")
            } catch let e as URLError where e.code == .cancelled { throw CancellationError()
            } catch is CancellationError { throw CancellationError()
            } catch { last = NearbyError("The places service did not answer: there is no internet, or the free service is busy. Try again in a minute.") }
        }
        throw last ?? NearbyError("The places service is not available.")
    }

    /// Downloads the base kinds near a point. At most one request a minute, to be fair to the free service.
    private func fetchPlaces(lat: Double, lon: Double, radius: Int) async throws -> [Place] {
        let wait = 60 - Date().timeIntervalSince(lastFetch); if wait > 0 { throw NearbyError("Please wait \(Int(wait) + 1) seconds before updating again.") }
        let places = try await post(Nearby.query(lat: lat, lon: lon, radiusM: radius), lat: lat, lon: lon, radius: radius)
        lastFetch = Date(); return places
    }

    private func fail(_ e: NearbyError) { message = e.message + (saved.places.isEmpty ? "" : " Your saved list is still here."); failedBusy = e.message.contains("busy") }

    /// A quick 500 m search first so something useful shows quickly, then the distance chosen (or a wider one if nothing was close). Same steps and texts as Android.
    func update(lat: Double, lon: Double, radius: Int, refName: String, force: Bool) async {
        if !force && isFresh(lat: lat, lon: lon, radius: radius) { message = "Your saved list already covers this spot and is under 6 hours old, so nothing was downloaded."; return }
        if let why = NetworkGate.shared.blockedReason(wifiOnly: OfflinePrefs.wifiOnly) { message = why; return }      // Offline Center: Wi-Fi only
        busy = true; message = ""; failedBusy = false
        defer { busy = false }
        do {
            let quick = min(500, radius); var used = quick; var wideError: String?
            var found = try await fetchPlaces(lat: lat, lon: lon, radius: quick)
            if !found.isEmpty { storeBase(found, lat: lat, lon: lon, radius: used); message = "Saved \(found.count) places within \(quick) m. Looking wider…" }
            let wide = radius > quick ? radius : (found.isEmpty && quick < 2000 ? 2000 : 0)
            if wide > 0 {
                lastFetch = .distantPast
                do {
                    let more = try await fetchPlaces(lat: lat, lon: lon, radius: wide)
                    if !more.isEmpty { found = Nearby.capNearest(Nearby.merge(found, more), lat: lat, lon: lon); used = wide; storeBase(found, lat: lat, lon: lon, radius: used) }      // replaced only after a good answer
                } catch let e as NearbyError { if found.isEmpty { throw e } else { wideError = e.message } }
            }
            let dist = Nearby.radiusText(used)
            if found.isEmpty { message = "No places were found here. Your saved list was kept." }
            else if let w = wideError { message = "Saved \(found.count) places within \(dist) of \(refName). The wider search did not finish: \(w)" }
            else { message = "Saved \(found.count) places within \(dist) of \(refName)." }
        } catch is CancellationError { message = "Cancelled. Your saved list was kept."
        } catch let e as NearbyError { fail(e)
        } catch { message = "Could not update." }
    }

    /// Downloads ONE extra kind (hotels, attractions...) near a point. Only when the user taps its button. A short pause between these requests.
    func downloadMore(_ kind: String, lat: Double, lon: Double, radius: Int) async {
        let wait = 8 - Date().timeIntervalSince(lastMore); if wait > 0 { message = "Please wait \(Int(wait) + 1) seconds before asking again."; return }
        if let why = NetworkGate.shared.blockedReason(wifiOnly: OfflinePrefs.wifiOnly) { message = why; return }      // Offline Center: Wi-Fi only
        busy = true; message = ""; failedBusy = false
        defer { busy = false }
        let label = (Nearby.moreLabels.first { $0.0 == kind }?.1 ?? kind).lowercased()
        do {
            let found = try await post(Nearby.queryMore(kind, lat: lat, lon: lon, radiusM: radius), lat: lat, lon: lon, radius: radius)
            lastMore = Date()
            // replaced only after a good answer; an empty answer is still a real answer for this kind, so it is remembered
            saved.places = Nearby.capNearest(saved.places.filter { $0.category != kind } + found, lat: lat, lon: lon)
            var k = saved.kinds ?? [:]; k[kind] = Kind(lat: lat, lon: lon, at: Self.nowMillis(), radius: radius); saved.kinds = k; file.save(saved)
            message = found.isEmpty ? "No \(label) were found within \(Nearby.radiusText(radius))." : "Saved \(found.count) \(label) within \(Nearby.radiusText(radius))."
        } catch is CancellationError { message = "Cancelled. Your saved list was kept."
        } catch let e as NearbyError { fail(e)
        } catch { message = "Could not download." }
    }

    /// Offline Center: forgets the saved places and Wikipedia notes (they come back when Update is pressed).
    func clearSaved() { saved = Saved(); file.save(saved) }

    // MARK: Wikipedia

    /// "What is around here": short Wikipedia notes near the point.
    func fetchWiki(lat: Double, lon: Double) async -> Bool {
        wikiBusy = true; wikiMessage = ""; defer { wikiBusy = false }
        do {
            let found = try await wikiGet(Wiki.url(lat: lat, lon: lon)) { try Wiki.parse($0) }
            if found.isEmpty { wikiMessage = "Nothing on Wikipedia within 1.5 km of here."; return false }
            saved.wiki = found; saved.wikiAt = Self.nowMillis(); file.save(saved); wikiMessage = "Saved \(found.count) notes."; return true
        } catch let e as NearbyError { wikiMessage = e.message } catch { wikiMessage = "No internet connection, or Wikipedia could not be reached." }
        return false
    }

    /// The first sentences of a place's own Wikipedia article. Called only when the user taps; only the article title is sent.
    func fetchWikiSummary(lang: String, title: String) async throws -> String? {
        do { return try await wikiGet(Wiki.summaryUrl(lang: lang, title: title)) { try Wiki.parseSummary($0) } }
        catch let e as NearbyError { throw e } catch { throw NearbyError("No internet connection, or Wikipedia could not be reached.") }
    }

    private func wikiGet<T>(_ u: String, _ parse: (String) throws -> T) async throws -> T {
        guard let url = URL(string: u) else { throw NearbyError("No internet connection, or Wikipedia could not be reached.") }
        var r = URLRequest(url: url, timeoutInterval: 15); r.setValue(Wiki.userAgent, forHTTPHeaderField: "User-Agent"); r.setValue("application/json", forHTTPHeaderField: "Accept")
        let (d, resp) = try await URLSession.shared.data(for: r)
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        if !(200...299).contains(code) { throw NearbyError("Wikipedia answered \(code). Try again later.") }
        return try parse(String(decoding: d, as: UTF8.self))
    }
}
