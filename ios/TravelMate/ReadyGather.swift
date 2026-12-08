import Foundation
import Translation
import TravelMateCore

/// The per-trip facts of Ready to go, Packing and Pickup kept in the settings file `tm_tready` (keys `manual`, `packmeta`, `templates`, `limits`, `pickup`,
/// `hotellocal`, the same as Android). Only the parts the pages need are read here; the others pass through untouched.
final class TripReadyStore {
    private let kv: KeyValue
    init(_ kv: KeyValue) { self.kv = kv }

    static let kManual = "manual", kMeta = "packmeta", kTemplates = "templates", kLimits = "limits", kPickup = "pickup", kLocal = "hotellocal"

    func manual(_ tripId: String) -> Set<String> { ReadyGo.parseManual(kv.get(Self.kManual))[tripId] ?? [] }
    func setTick(_ tripId: String, _ key: String, _ on: Bool) {
        kv.put(Self.kManual, ReadyGo.encodeManual(ReadyGo.withTick(ReadyGo.parseManual(kv.get(Self.kManual)), tripId: tripId, key: key, on: on)))
    }

    /// One text per key, for the pages that keep their own JSON in it (packing facts, pickup card, hotel address).
    func text(_ key: String) -> String? { kv.get(key) }
    func setText(_ key: String, _ value: String?) { kv.put(key, value) }
}

/// What ReadyGather needs from the app, read only. Looks at the phone for the 16 Ready-to-go checks.
struct ReadyEnv {
    let rates: RateStore, docs: DocumentStore, plan: PlanStore, places: PlacesStore, checkIn: CheckInStore, medical: MedicalStore
    let trips: TripsModel, ready: TripReadyStore?, country: CountryService, maps: OfflineMaps
}

/// One OfflineMaps for the Trip pages. Making one starts the map library's offline storage and watches its progress, so it is made once, the first time a page
/// needs it, and not every time a SwiftUI view is rebuilt (that made the Trip tab slow to answer).
@MainActor
enum SharedMaps {
    private static var made: OfflineMaps?
    static var instance: OfflineMaps { if let m = made { return m }; let m = OfflineMaps(); made = m; return m }
}

enum ReadyGather {
    /// The facts for one trip. Honest differences from Android: on iPhone speech uses the phone's own service (no download to check), and the offline map list
    /// does not say which country an area is in, so any finished area counts.
    @MainActor
    static func facts(_ trip: Trip, today: Int64, env e: ReadyEnv) async -> ReadyFacts {
        var f = ReadyFacts()
        let iso = trip.country.isEmpty ? (e.country.current ?? "") : trip.country
        f.country = iso.lowercased()
        f.countryName = iso.isEmpty ? "" : (Locale(identifier: "en").localizedString(forRegionCode: iso.uppercased()) ?? "")
        let langs = LangData.suggest(iso.isEmpty ? nil : iso).filter { AppleLang.supported($0) }
        f.languageNeeded = !langs.isEmpty
        if let l = langs.first {
            f.languageName = Locale(identifier: "en").localizedString(forLanguageCode: AppleLang.code(l)) ?? l
            if #available(iOS 18.0, *) {
                let s = await LanguageAvailability().status(from: Locale.Language(identifier: "en"), to: Locale.Language(identifier: AppleLang.code(l)))
                f.languageReady = s == .installed
            }
        }
        f.speechApplicable = false; f.speechReady = false
        e.maps.refresh()
        f.mapSaved = e.maps.areas.contains { $0.complete }
        let hotelPin = trip.hotelPinId.flatMap { id in e.places.pins.first { $0.id == id } }
        f.mapPlacesOnly = !f.mapSaved && hotelPin != nil
        let links = e.trips.links
        let myEvents = TripMath.eventsFor(trip, e.plan.events, links)
        f.planCount = myEvents.count
        f.currencyNeeded = CurrencyLogic.currencyOf(iso).map { $0 != e.rates.homeCurrency } ?? false
        f.ratesAgeDays = e.rates.fetchedAt.map { Int64(max(0, Date().timeIntervalSince($0)) / 86_400) }
        let mine = TripMath.documentsFor(trip, e.docs.live, links)
        func has(_ type: String) -> Bool { mine.contains { $0.type.caseInsensitiveCompare(type) == .orderedSame } }
        func titled(_ words: [String]) -> Bool { mine.contains { d in words.contains { d.title.range(of: $0, options: .caseInsensitive) != nil } } }
        f.hasPassportDoc = mine.contains { $0.type.caseInsensitiveCompare("Passport") == .orderedSame }
        f.passportExpiry = mine.filter { $0.type.caseInsensitiveCompare("Passport") == .orderedSame }.compactMap { $0.expiryDay }.max()
        f.hasVisaDoc = has("Visa")
        f.hasInsuranceDoc = has("Insurance") || titled(["insurance"])
        f.hasFlightBooking = has("Ticket") || titled(["flight", "boarding"]) || myEvents.contains { $0.title.range(of: "flight", options: .caseInsensitive) != nil || $0.title.range(of: "fly ", options: .caseInsensitive) != nil }
        f.hasHotelDoc = titled(["hotel", "booking.com", "reservation", "accommodation"]) || myEvents.contains { $0.title.range(of: "hotel", options: .caseInsensitive) != nil && $0.title.range(of: "check", options: .caseInsensitive) != nil }
        f.hasHotelPin = hotelPin != nil
        f.contacts = e.checkIn.state.contactPhone.isEmpty ? 0 : 1
        f.medicalFilled = !e.medical.card.isEmpty
        let t = UserDefaults.standard.double(forKey: "tm_last_backup")
        f.backupDaysAgo = t > 0 ? Int64(max(0, Date().timeIntervalSince1970 - t) / 86_400) : nil
        f.notificationsOn = await NotificationState.allowed()
        f.manual = e.ready?.manual(trip.id) ?? []
        return f
    }

    /// The Ready-to-go list for a trip: the same 16 checks on the Trip dashboard and on the Ready page, so the number is the same everywhere.
    @MainActor
    static func checks(_ trip: Trip, today: Int64, env: ReadyEnv) async -> [ReadyCheck] {
        ReadyGo.evaluate(await facts(trip, today: today, env: env), trip, today: today)
    }
}
