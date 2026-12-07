import Foundation
import Observation
import TravelMateCore

/// What each trip's "Get ready" downloaded (file `tm_packages`) and the per-trip "Later" memory of the storage suggestion (file `tm_freeup`).
/// Both live in the private "real" folder, so "Erase all data" removes them, and neither is in a backup (downloads are not). The decoy gets in-memory stores.
@Observable
final class PackageModel {
    private let pkgKV: KeyValue, freeKV: KeyValue
    private(set) var packages: [TripPackage]

    init(directory: URL, decoy: Bool) {
        if decoy { pkgKV = MemoryKeyValue(); freeKV = MemoryKeyValue() }
        else { pkgKV = FileKeyValue(url: directory.appendingPathComponent("tm_packages.json")); freeKV = FileKeyValue(url: directory.appendingPathComponent("tm_freeup.json")) }
        packages = TripPackage.listFromJson(pkgKV.get("list"))
    }

    /// Adds what Get ready just downloaded for one trip, merged with what it downloaded before.
    func record(_ p: TripPackage) {
        if let i = packages.firstIndex(where: { $0.tripId == p.tripId }) { packages[i] = packages[i].merge(p) } else { packages.append(p) }
        pkgKV.put("list", TripPackage.listToJson(packages))
    }

    /// Forgets what was deleted (`maps`: names of areas, `langs`: language codes) for one trip; the whole record goes when nothing is left.
    func forget(tripId: String, maps: Set<String>, langs: Set<String> = [], dropRoute: Bool = true) {
        guard let i = packages.firstIndex(where: { $0.tripId == tripId }) else { return }
        var p = packages[i]
        p.areas.removeAll { maps.contains($0.name) }; p.langs.removeAll { langs.contains($0) }
        if dropRoute { p.routeBytes = 0 }
        if p.areas.isEmpty && p.langs.isEmpty && p.speech.isEmpty { packages.remove(at: i) } else { packages[i] = p }
        pkgKV.put("list", TripPackage.listToJson(packages))
    }

    func freeUpState(_ tripId: String) -> FreeUp.State {
        let later = Int64(freeKV.get("later." + tripId) ?? "") ?? 0
        return FreeUp.State(laterUntilDay: later, dismissed: freeKV.get("dismissed." + tripId) == "1", notified: false)
    }
    func later(_ tripId: String, today: Int64) { freeKV.put("later." + tripId, String(FreeUp.laterUntil(today))) }
    func dismiss(_ tripId: String) { freeKV.put("dismissed." + tripId, "1") }
}

/// The Emergency kit settings (file `tm_ekit`, never in a backup). The decoy gets an empty in-memory store: no card choices, no position.
@Observable
final class KitModel {
    let store: KitStore
    private(set) var tick = 0

    init(directory: URL, decoy: Bool) {
        store = KitStore(decoy ? MemoryKeyValue() : FileKeyValue(url: directory.appendingPathComponent("tm_ekit.json")))
    }

    var visible: Set<KitField> { _ = tick; return store.visible }
    func setVisible(_ f: KitField, _ on: Bool) { var v = store.visible; if on { v.insert(f) } else { v.remove(f) }; store.visible = v; tick += 1 }
    var language: String { _ = tick; return store.language }
    func setLanguage(_ t: String) { store.language = t; tick += 1 }
    var rememberFix: Bool { _ = tick; return store.rememberFix }
    func setRememberFix(_ on: Bool) { store.rememberFix = on; tick += 1 }
    func saveFix(_ p: EmergencyKit.Place) { store.saveFix(p); tick += 1 }
    func lastFix() -> EmergencyKit.Place? { _ = tick; return store.lastFix() }
}
