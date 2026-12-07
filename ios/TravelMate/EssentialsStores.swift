import Foundation
import Observation
import TravelMateCore

/// Small settings: the kind of trip, the home time zone, and the extra cities. Kept on the phone only.
@Observable
final class TripSettings {
    private let defaults: UserDefaults
    var mode: TravelMode { didSet { defaults.set(mode.rawValue, forKey: "tm_mode") } }
    var homeZoneId: String { didSet { defaults.set(homeZoneId, forKey: "tm_home_zone") } }
    private(set) var worldZones: [String]
    /// The Home shortcut tiles the traveller chose (comma separated keys, see Shortcuts). Empty = the suggestion for the kind of trip. In the backup as tm_trip "shortcuts".
    var shortcuts: String { didSet { defaults.set(shortcuts, forKey: "tm_shortcuts") } }
    /// True when the most tapped shortcut tiles should come first. In the backup as tm_trip "shortcuts_use".
    var shortcutsUse: Bool { didSet { defaults.set(shortcutsUse, forKey: "tm_shortcuts_use") } }
    /// Which Home cards show and in which order (see HomeCards). Empty = the default. In the backup as tm_trip "home_cards".
    var homeCards: String { didSet { defaults.set(homeCards, forKey: "tm_home_cards") } }
    /// Offline Center: only start downloads on Wi-Fi (not mobile data or Low Data Mode). Default on. In the backup as tm_offline "wifi_only".
    var wifiOnly: Bool { didSet { defaults.set(wifiOnly, forKey: "tm_offline_wifi_only") } }
    /// Way back: how far from the hotel (offline) before the app offers the way back. 0 = off, default 5 km. In the backup as tm_wayback "km".
    var wayBackKm: Int { didSet { defaults.set(wayBackKm, forKey: "tm_wayback_km") } }
    /// Trip budget in the home currency. 0 = none set.
    var budget: Double { didSet { defaults.set(budget, forKey: "tm_budget") } }
    /// How often each shortcut was tapped, for "most used first". Stays on the phone (not in the backup), like Android.
    private(set) var useCounts: [String: Int]

    func bumpShortcut(_ key: String) { useCounts = Shortcuts.bump(useCounts, key); defaults.set(Shortcuts.encodeCounts(useCounts), forKey: "tm_shortcut_use") }

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        shortcuts = defaults.string(forKey: "tm_shortcuts") ?? ""
        shortcutsUse = defaults.bool(forKey: "tm_shortcuts_use")
        homeCards = defaults.string(forKey: "tm_home_cards") ?? ""
        wifiOnly = defaults.object(forKey: "tm_offline_wifi_only") as? Bool ?? true
        budget = defaults.double(forKey: "tm_budget")
        wayBackKm = (defaults.object(forKey: "tm_wayback_km") as? Int).flatMap { WayBack.valid($0) ? $0 : nil } ?? WayBack.defaultKm
        useCounts = Shortcuts.parseCounts(defaults.string(forKey: "tm_shortcut_use"))
        mode = TravelMode.from(defaults.string(forKey: "tm_mode"))
        homeZoneId = defaults.string(forKey: "tm_home_zone") ?? TimeZone.current.identifier
        worldZones = WorldClock.parse(defaults.string(forKey: "tm_world"))
    }

    func addWorld(_ id: String) { worldZones = WorldClock.add(worldZones, id); defaults.set(WorldClock.encode(worldZones), forKey: "tm_world") }
    func removeWorld(_ id: String) { worldZones.removeAll { $0 == id }; defaults.set(WorldClock.encode(worldZones), forKey: "tm_world") }
    var homeZone: TimeZone { HomeClock.parse(homeZoneId) ?? .current }
}

/// The packing and "before you leave" checklists.
@Observable
final class PackingStore {
    private(set) var items: [PackingItem] = []
    private let url: URL
    private var nextId: Int64 = 1

    init(directory: URL? = nil) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        url = dir.appendingPathComponent("packing.json")
        if let d = try? Data(contentsOf: url), let v = try? JSONDecoder().decode([PackingItem].self, from: d) { items = v; nextId = (v.map { $0.id }.max() ?? 0) + 1 }
    }

    private func save() { if let d = try? JSONEncoder().encode(items) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) } }
    func list(_ kind: String) -> [PackingItem] { items.filter { $0.kind == kind } }

    /// Adds the ready-made list for the trip type; things already on the list are not added twice.
    @discardableResult
    func addTemplate(kind: String, mode: TravelMode) -> Int {
        let template = kind == Packing.pack ? Packing.packingTemplate(mode) : Packing.homeTemplate(mode)
        var fresh = Packing.items(kind: kind, template: template, existing: list(kind).map { $0.text })
        for i in fresh.indices { fresh[i].id = nextId; nextId += 1 }
        items += fresh; save(); return fresh.count
    }

    func addCustom(kind: String, category: String, text: String) {
        let t = GroupSanitize.text(text, 100); guard !t.isEmpty, !list(kind).contains(where: { $0.text.lowercased() == t.lowercased() }) else { return }
        items.append(PackingItem(id: nextId, kind: kind, category: category, text: t)); nextId += 1; save()
    }

    func replaceAll(_ list: [PackingItem]) { items = list; nextId = (list.map { $0.id }.max() ?? 0) + 1; save() }

    func toggle(_ id: Int64) { if let i = items.firstIndex(where: { $0.id == id }) { items[i].done.toggle(); save() } }
    func delete(_ id: Int64) { items.removeAll { $0.id == id }; save() }
}

/// The medical card a paramedic or doctor may need. Stored encrypted with the Keychain key.
@Observable
final class MedicalStore {
    private(set) var card = MedicalCard()
    private let url: URL
    private let key: Data

    init(directory: URL? = nil, key: Data? = nil) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        url = dir.appendingPathComponent("medical.bin"); self.key = key ?? VaultKey.load(service: "com.travelbuddy.app.medical")
        if let blob = try? Data(contentsOf: url), let plain = try? CryptoBox.open(blob, key: self.key), let c = try? JSONDecoder().decode(MedicalCard.self, from: plain) { card = c }
    }

    func save(_ c: MedicalCard) {
        var clean = c
        clean.fullName = GroupSanitize.text(c.fullName, 80); clean.bloodGroup = GroupSanitize.text(c.bloodGroup, 10); clean.allergies = GroupSanitize.text(c.allergies, 300)
        clean.conditions = GroupSanitize.text(c.conditions, 300); clean.medications = GroupSanitize.text(c.medications, 300); clean.insurance = GroupSanitize.text(c.insurance, 200); clean.embassy = GroupSanitize.text(c.embassy, 200)
        card = clean
        if let plain = try? JSONEncoder().encode(clean), let blob = try? CryptoBox.seal(plain, key: key) { try? blob.write(to: url, options: [.atomic, .completeFileProtection]) }
    }
}
