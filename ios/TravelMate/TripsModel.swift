import Foundation
import Observation
import TravelMateCore

/// The trips of the phone: the Core `TripStore` kept in the private folder as the settings file `tm_trips` (keys `trips`, `active`, `links`,
/// the same as Android, so a backup moves between the phones), plus the few actions that touch other data (Plan items, the expense heading,
/// the hotel place). Views read `trips`, `links` and `activeId`, which are refreshed after every change. The decoy gets an empty in-memory store.
@Observable
final class TripsModel {
    private(set) var trips: [Trip] = []
    private(set) var links = TripLinks()
    private(set) var activeId: String?
    /// The file that backup reads and writes (nil in decoy mode).
    let settings: FileKeyValue?
    let store: TripStore

    init(directory: URL, decoy: Bool) {
        if decoy { settings = nil; store = TripStore(MemoryKeyValue()) }
        else { let f = FileKeyValue(url: directory.appendingPathComponent("tm_trips.json")); settings = f; store = TripStore(f) }
        reload()
    }

    func reload() { trips = store.list(); links = store.links(); activeId = store.activeId }

    func active(today: Int64 = tripToday()) -> Trip? { TripMath.effectiveActive(trips, activeId: activeId, today: today) }
    func get(_ id: String) -> Trip? { trips.first { $0.id == id } }
    var live: [Trip] { trips.filter { !$0.archived } }

    func setActive(_ id: String?) { store.activeId = id; reload() }
    func link(_ kind: LinkKind, _ id: Int64, _ tripId: String) { store.link(kind, id, tripId); reload() }
    func unlink(_ kind: LinkKind, _ id: Int64) { store.unlink(kind, id); reload() }

    /// Gives the trip its expense heading in Money when it has none. The heading is created empty. There is no expense system of its own.
    func ensureLedger(_ t: Trip, ledgers: LedgerStore, expenses: [Expense]) -> Trip {
        guard t.ledger.trimmingCharacters(in: .whitespaces).isEmpty else { return t }
        let name = TripMath.ledgerName(t, otherTripLedgers: trips.filter { $0.id != t.id }.map { $0.ledger })
        var c = t
        c.ledger = ledgers.create(name, known: Ledgers.names(expenses, extra: ledgers.created)) ?? name
        return c
    }

    /// Saves a trip, creates its expense heading, adds `newEvents` to the Plan (with reminders) and links them to it. The first trip, or `makeActive`, becomes active.
    @discardableResult
    func save(_ trip: Trip, newEvents: [PlanEvent] = [], makeActive: Bool = false, plan: PlanStore, ledgers: LedgerStore, expenses: [Expense], now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> Trip {
        var t = ensureLedger(trip, ledgers: ledgers, expenses: expenses)
        t.updatedAt = now; if trip.createdAt == 0 { t.createdAt = now }
        let ids = newEvents.map { plan.insert($0) }
        if !ids.isEmpty { t.ownedEvents += ids }
        store.put(t)
        for id in ids { store.link(.event, id, t.id) }
        if makeActive || store.list().filter({ !$0.archived }).count == 1 || store.active(today: tripToday()) == nil { store.activeId = t.id }
        reload(); return t
    }

    /// Deletes a trip and exactly what it added itself (its own Plan items, an imported trip's hotel place). Expenses, documents and packing stay.
    func delete(_ id: String, plan: PlanStore, places: PlacesStore, files: TripFileStore) {
        guard let t = store.get(id) else { return }
        if let f = t.fileId, let e = files.remove(f) {
            plan.replaceAll(plan.events.filter { !e.eventIds.contains($0.id) })
            if let pid = e.pinId { places.delete(pid) }
        }
        if !t.ownedEvents.isEmpty { plan.replaceAll(plan.events.filter { !t.ownedEvents.contains($0.id) }) }
        store.delete(id); reload()
    }

    func archive(_ id: String, _ archived: Bool, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) {
        guard var t = store.get(id) else { return }
        t.archived = archived; t.updatedAt = now; store.put(t)
        if archived && store.activeId == id { store.activeId = nil }
        reload()
    }

    /// A Trip for every imported trip file that has none yet (also an import done by a link). Safe to call often.
    func adoptImports(files: TripFileStore, ledgers: LedgerStore, expenses: [Expense]) {
        let have = Set(store.list().compactMap { $0.fileId })
        for e in files.list() where !have.contains(e.trip.id) { adopt(e, ledgers: ledgers, expenses: expenses) }
        reload()
    }

    /// Makes (or updates) the Trip for an imported trip file and links its Plan items. Called after every import.
    @discardableResult
    func adopt(_ e: TripEntry, ledgers: LedgerStore, expenses: [Expense], now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> Trip {
        let existing = store.list().first { $0.fileId == e.trip.id }
        var t = TripMath.fromShared(e.trip, pinId: e.pinId, ownedEvents: e.eventIds, existing: existing, newId: store.newId(), now: e.importedAt > 0 ? e.importedAt : now)
        if existing != nil { t.updatedAt = now }
        t = ensureLedger(t, ledgers: ledgers, expenses: expenses)
        store.put(t)
        for id in e.eventIds { store.link(.event, id, t.id) }
        if store.active(today: tripToday()) == nil { store.activeId = t.id }
        reload(); return t
    }

    /// Makes the trip's hotel place "my hotel", so Take me back goes there. Does nothing when there is no hotel or it already is.
    func applyHotel(_ t: Trip, places: PlacesStore) {
        guard let id = t.hotelPinId, let pin = places.pins.first(where: { $0.id == id }), !pin.home else { return }
        places.setPrimary(id)
    }

    /// Puts back what came from a backup. A restore replaces everything, so a backup without trips leaves none.
    func restore(_ part: [String: String]) {
        guard let s = settings else { return }
        s.replaceAll(part); reload()
    }
}
