import Foundation
import CryptoKit
import Observation
import TravelMateCore

/// A saved trip plus what the import created for it, so a re-import or delete removes exactly those.
struct TripEntry: Equatable {
    var trip: SharedTrip
    var eventIds: [Int64]
    var pinId: Int64?
    var importedAt: Int64
}

/// Private file store for imported trips (one small file per trip in the app's own folder, with file protection).
/// The trip file text is kept and read again every time, so a damaged file simply stops showing. Same as Android's TripFileStore.
final class TripFileStore {
    private let dir: URL
    init(directory: URL) { dir = directory }

    private func fileFor(_ id: String) -> URL {
        let h = SHA256.hash(data: Data(id.utf8)).map { String(format: "%02x", $0) }.joined().prefix(24)
        return dir.appendingPathComponent("trip_\(h).json")
    }

    private func read(_ f: URL) -> TripEntry? {
        guard let d = try? Data(contentsOf: f), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any], let code = o["code"] as? String else { return nil }
        // A far-past "today" so a finished trip is still shown; only the shape matters here.
        guard case .valid(let trip) = TripFile.read(code, today: ExpiryLogic.epochDay(year: 2000, month: 1, day: 1)!) else { return nil }
        let ids = ((o["events"] as? [Any]) ?? []).compactMap { ($0 as? NSNumber)?.int64Value }
        return TripEntry(trip: trip, eventIds: ids, pinId: (o["pin"] as? NSNumber)?.int64Value, importedAt: (o["at"] as? NSNumber)?.int64Value ?? 0)
    }

    /// All saved trips, soonest start first. Damaged or changed files are skipped.
    func list() -> [TripEntry] {
        let files = (try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? []
        let entries = files.filter { $0.lastPathComponent.hasPrefix("trip_") && $0.pathExtension == "json" }.compactMap { read($0) }
        return entries.enumerated().sorted { a, b in a.element.trip.startDay != b.element.trip.startDay ? a.element.trip.startDay < b.element.trip.startDay : a.offset < b.offset }.map { $0.element }
    }

    func get(_ id: String) -> TripEntry? { FileManager.default.fileExists(atPath: fileFor(id).path) ? read(fileFor(id)) : nil }

    /// Saves the trip. A trip with the same id is replaced.
    func put(_ e: TripEntry) {
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        var o: [String: Any] = ["code": e.trip.packageText, "events": e.eventIds, "at": e.importedAt]
        if let p = e.pinId { o["pin"] = p }
        if let d = try? JSONSerialization.data(withJSONObject: o) { try? d.write(to: fileFor(e.trip.id), options: [.atomic, .completeFileProtection]) }
    }

    /// Removes the trip's file. Returns what was saved so the caller can clean up its Plan items.
    @discardableResult
    func remove(_ id: String) -> TripEntry? {
        let f = fileFor(id)
        let e = FileManager.default.fileExists(atPath: f.path) ? read(f) : nil
        try? FileManager.default.removeItem(at: f)
        return e
    }
}

struct ImportCounts: Equatable {
    var events: Int, hotelSaved: Bool, contacts: Int, replaced: Bool
    func sentence() -> String {
        (replaced ? "Trip updated. " : "Trip added. ") + "\(events) Plan items" + (hotelSaved ? ", hotel saved as a place" : "") + ", \(contacts) contacts."
    }
}

/// Puts a trip everywhere: the store, the Plan (with reminders), My places and the contact list.
final class TripImporter {
    private let plan: PlanStore, places: PlacesStore, store: TripFileStore
    private let now: () -> Int64
    init(plan: PlanStore, places: PlacesStore, store: TripFileStore, now: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) }) {
        self.plan = plan; self.places = places; self.store = store; self.now = now
    }

    @discardableResult
    func importTrip(_ trip: SharedTrip) -> ImportCounts {
        let old = store.get(trip.id)
        var events = plan.events
        if let old {
            events.removeAll { old.eventIds.contains($0.id) }
            if let pid = old.pinId { places.delete(pid) }
        }
        var next = (events.map { $0.id }.max() ?? 0) + 1
        var ids: [Int64] = []
        for p in TripFile.planEvents(trip) {
            events.append(PlanEvent(id: next, title: p.title, timeMillis: p.timeMillis, notes: p.notes, placeName: p.placeName, lat: p.lat, lon: p.lon))
            ids.append(next); next += 1
        }
        plan.replaceAll(events)                                       // one save, so the reminders are set once for all of them

        var pinId: Int64?
        if let h = trip.hotel, let lat = h.lat, let lon = h.lon {
            // "Back to my hotel" goes to the pin marked home, so the trip hotel becomes it.
            var pins = places.pins.map { p -> Pin in var q = p; q.home = false; return q }
            let id = (pins.map { $0.id }.max() ?? 0) + 1
            let note = [h.address, h.phone, h.notes].filter { !$0.isEmpty }.joined(separator: "\n")
            pins.append(Pin(id: id, name: GroupSanitize.text(h.name, 60), lat: lat, lon: lon, note: note, home: true, kind: "hotel"))
            places.replaceAll(pins); pinId = id
        }
        store.put(TripEntry(trip: trip, eventIds: ids, pinId: pinId, importedAt: now()))
        return ImportCounts(events: ids.count, hotelSaved: pinId != nil, contacts: trip.contacts.filter { !$0.phone.isEmpty || !$0.name.isEmpty }.count, replaced: old != nil)
    }

    /// Deletes the trip and exactly the Plan items and place it made.
    func delete(_ id: String) {
        guard let e = store.remove(id) else { return }
        plan.replaceAll(plan.events.filter { !e.eventIds.contains($0.id) })
        if let pid = e.pinId { places.delete(pid) }
    }
}

/// Reads text and imports it. Returns the plain-English message to show.
func importTripText(_ text: String, importer: TripImporter, today: Int64 = tripToday()) -> String {
    switch TripFile.readFromText(text, today: today) {
    case .valid(let t): return importer.importTrip(t).sentence()
    case let r: return r.message
    }
}

/// Trips that arrive from outside the app: a `travelbuddy://trip?code=...` link, or a shared trip file opened with this app.
/// The text is only read and imported into the app (Plan, hotel place, contacts). Nothing is sent anywhere.
@Observable
final class TripLink {
    static let shared = TripLink()
    /// Trip text waiting to be imported.
    var pending: String?
    /// The plain-English result of an import, shown once.
    var note: String?

    /// Picks trip text out of an opened link or file, if there is any. Never throws.
    func take(_ url: URL) {
        if url.scheme == "travelbuddy" {
            guard url.host == "trip", let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems,
                  let code = items.first(where: { $0.name == "code" })?.value?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !code.isEmpty, code.utf16.count <= TripFile.maxPackageChars else { return }
            pending = code
        } else if url.isFileURL {
            if let t = Self.readText(url), !t.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { pending = t }
        }
    }

    /// The text of a chosen or opened file, at most the size a trip may have. nil when it cannot be read.
    static func readText(_ url: URL) -> String? {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        guard let h = try? FileHandle(forReadingFrom: url) else { return nil }
        defer { try? h.close() }
        guard let d = try? h.read(upToCount: TripFile.maxPackageChars * 2 + 1) else { return nil }
        return String(decoding: d, as: UTF8.self)
    }
}

/// Today as the day number the trip logic uses, in the phone's own time zone.
func tripToday(_ date: Date = Date()) -> Int64 {
    let c = Calendar.current.dateComponents([.year, .month, .day], from: date)
    return ExpiryLogic.epochDay(year: c.year ?? 1970, month: c.month ?? 1, day: c.day ?? 1) ?? 0
}
