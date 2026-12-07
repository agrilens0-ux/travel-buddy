import Foundation

// Swift port of logic/GetReady.kt: "Get ready for this trip". Pure part only (no UIKit, no map engine): what to download, the honest size shown
// before, and the one overall progress number. Map rules (3,000 tiles and 50 MB per user-started download) come from MapMath.

public enum GetReady {
    /// Measured on Android: the Hindi pack was 45 MB. The iPhone gives no size for an Apple language, so every pack is shown as this "about" value.
    public static let langPackBytes: Int64 = 45 * 1024 * 1024
    public static let speechDefaultBytes: Int64 = 50 * 1024 * 1024

    public static let coreRadiusKm = 2.0
    public static let wideMinRadiusKm = 40.0
    /// The wide area stays coarse on purpose: detail beyond this adds megabytes but little when you only need to find the way back.
    public static let wideMaxZoom = 13
    public static let wideBytesBudget: Int64 = 30 * 1024 * 1024

    /// The wide area reaches 10 km further than the alert distance (never less than 40 km), so you still see map around you when the alert fires.
    public static func wideRadiusKm(_ wayBackKm: Int) -> Double { max(wideMinRadiusKm, Double(wayBackKm) + 10.0) }

    public enum Kind: Equatable { case language, mapCore, mapWide, mapWorld, speech }

    /// A map box [west, south, east, north] with the zoom range to save.
    public struct MapPart: Equatable {
        public let name: String
        public let box: [Double]
        public let minZoom, maxZoom: Int
        public let tiles, estBytes: Int64
    }

    public struct Item: Equatable {
        public let key: String
        public let kind: Kind
        public let title, detail: String
        public let estBytes: Int64
        public let code: String
        public let map: MapPart?
        init(_ key: String, _ kind: Kind, _ title: String, _ detail: String, _ estBytes: Int64, code: String = "", map: MapPart? = nil) {
            self.key = key; self.kind = kind; self.title = title; self.detail = detail; self.estBytes = estBytes; self.code = code; self.map = map
        }
    }

    public static func coreArea(_ name: String, lat: Double, lon: Double) -> MapPart {
        let b = MapMath.boxAround(lat: lat, lon: lon, radiusKm: coreRadiusKm)
        let z = MapMath.bestMaxZoom(west: b[0], south: b[1], east: b[2], north: b[3]) ?? 12
        let tiles = MapMath.tileCount(west: b[0], south: b[1], east: b[2], north: b[3], minZoom: MapMath.minZoom, maxZoom: z)
        return MapPart(name: name, box: b, minZoom: MapMath.minZoom, maxZoom: z, tiles: tiles, estBytes: MapMath.estimateBytes(tiles))
    }

    /// The widest zoom (up to wideMaxZoom) whose estimated size fits the budget and the tile rule.
    public static func wideArea(_ name: String, lat: Double, lon: Double, radiusKm: Double) -> MapPart {
        let b = MapMath.boxAround(lat: lat, lon: lon, radiusKm: radiusKm)
        var best = 8
        for z in 8...wideMaxZoom {
            let t = MapMath.tileCount(west: b[0], south: b[1], east: b[2], north: b[3], minZoom: MapMath.minZoom, maxZoom: z)
            if t <= MapMath.safeTileLimit && MapMath.estimateWideBytes(t) <= wideBytesBudget { best = z } else { break }
        }
        let tiles = MapMath.tileCount(west: b[0], south: b[1], east: b[2], north: b[3], minZoom: MapMath.minZoom, maxZoom: best)
        return MapPart(name: name, box: b, minZoom: MapMath.minZoom, maxZoom: best, tiles: tiles, estBytes: MapMath.estimateWideBytes(tiles))
    }

    public static let worldName = "World overview"
    /// Off, as on Android: zoom 0-5 of the world measured over 50 MB, so Get ready does not save a world map.
    public static let includeWorld = false
    public static let worldMaxZoom = 3
    public static func worldArea() -> MapPart {
        let tiles = MapMath.tileCount(west: -180, south: -85, east: 180, north: 85, minZoom: 0, maxZoom: worldMaxZoom)
        return MapPart(name: worldName, box: [-180, -85, 180, 85], minZoom: 0, maxZoom: worldMaxZoom, tiles: tiles, estBytes: MapMath.estimateWorldBytes(tiles))
    }

    /// Names the saved map areas get, so Get ready can tell what it already saved and the free-up step can find it again.
    public static func coreName(_ tripName: String) -> String { "\(tripName): hotel streets" }
    public static func wideName(_ tripName: String) -> String { "\(tripName): wide area" }

    /// Everything the trip is missing. `havePacks` are the language packs on the phone, `haveAreaNames` the complete saved map areas (by name).
    /// `hotel` and `airport` are saved places with coordinates (either may be nil). `speech` are the optional speech packs the user ticked (code, bytes).
    public static func plan(tripName: String, country: String, havePacks: Set<String>, haveAreaNames: Set<String>, hotel: LatLon?, airport: LatLon?, wayBackKm: Int,
                            speech: [(String, Int64)] = [], haveWorld: Bool = false) -> [Item] {
        var out: [Item] = []
        for code in LangData.suggest(country) where !havePacks.contains(code) {
            out.append(Item("lang-\(code)", .language, "\(LangData.name(code)) language pack", "Translation with no internet", langPackBytes, code: code))
        }
        for (code, bytes) in speech { out.append(Item("speech-\(code)", .speech, "\(LangData.name(code)) speech pack", "Listening with no internet", bytes, code: code)) }
        if let h = hotel {
            let core = coreName(tripName)
            if !haveAreaNames.contains(core) {
                let m = coreArea(core, lat: h.lat, lon: h.lon)
                out.append(Item("map-core", .mapCore, "Map: streets around your hotel", "Street detail, about 2 km around", m.estBytes, map: m))
            }
            let wide = wideName(tripName)
            if !haveAreaNames.contains(wide) {
                let m = wideArea(wide, lat: h.lat, lon: h.lon, radiusKm: wideRadiusKm(wayBackKm))
                out.append(Item("map-wide", .mapWide, "Map: wider area around your hotel", "About \(Int(wideRadiusKm(wayBackKm))) km, simple detail, for the way back", m.estBytes, map: m))
            }
        }
        if let a = airport, hotel == nil || Nav.distanceM(a, hotel!) > 4_000.0 {
            let name = "\(tripName): airport"
            if !haveAreaNames.contains(name) {
                let m = coreArea(name, lat: a.lat, lon: a.lon)
                out.append(Item("map-airport", .mapCore, "Map: streets around the airport", "Street detail, about 2 km around", m.estBytes, map: m))
            }
        }
        if includeWorld && !haveWorld {
            let m = worldArea()
            out.append(Item("map-world", .mapWorld, "Map: world overview", "Very simple, so the map is never blank", m.estBytes, map: m))
        }
        return out
    }

    public static func totalBytes(_ items: [Item]) -> Int64 { items.reduce(0) { $0 + $1.estBytes } }
    /// Number of separate map downloads in the plan (each is its own user-started download under the 3,000 tile / 50 MB rule).
    public static func mapDownloads(_ items: [Item]) -> Int { items.filter { $0.map != nil }.count }

    /// "About 120 MB in total (3 map downloads, ...)": the line shown before pressing the button.
    public static func sizeLine(_ items: [Item]) -> String {
        if items.isEmpty { return "Nothing to download." }
        let maps = mapDownloads(items)
        return "About \(OfflineLogic.size(totalBytes(items))) in total" + (maps > 1 ? " (\(maps) map downloads, each within the free map provider's limits)" : "")
    }

    public enum Status: Equatable { case waiting, running, done, failed, skipped }

    public struct ItemState: Equatable {
        public var item: Item
        public var status: Status = .waiting
        public var doneBytes: Int64 = 0
        public var reason: String = ""
        public var packsDone: Int = 0
        public var totalBytes: Int64 = 0
        public init(_ item: Item, status: Status = .waiting, doneBytes: Int64 = 0, reason: String = "", packsDone: Int = 0, totalBytes: Int64 = 0) {
            self.item = item; self.status = status; self.doneBytes = doneBytes; self.reason = reason; self.packsDone = packsDone; self.totalBytes = totalBytes
        }
        /// Share of this item done, 0..1. A finished item counts as 1 whatever its real size turned out to be.
        public var fraction: Double {
            switch status {
            case .done, .skipped: return 1
            case .running:
                let whole = totalBytes > 0 ? totalBytes : item.estBytes
                return whole <= 0 ? 0 : min(0.99, Double(doneBytes) / Double(whole))
            default: return 0
            }
        }
        public var mark: String { switch status { case .done: return "✓"; case .failed: return "✗"; case .running: return "…"; case .skipped: return "✓"; case .waiting: return "·" } }
    }

    /// One overall number from the rows, weighted by each row's estimated size. Rows that failed count as not done, so the bar never lies.
    public static func overall(_ states: [ItemState]) -> Double {
        let total = states.reduce(0.0) { $0 + Double(max($1.item.estBytes, 1)) }
        if total <= 0 { return 0 }
        return min(1, max(0, states.reduce(0.0) { $0 + $1.fraction * Double(max($1.item.estBytes, 1)) } / total))
    }
    public static func percent(_ states: [ItemState]) -> Int { Int(overall(states) * 100) }
    public static func finished(_ states: [ItemState]) -> Bool { !states.contains { $0.status == .waiting || $0.status == .running } }
    public static func allGood(_ states: [ItemState]) -> Bool { !states.isEmpty && states.allSatisfy { $0.status == .done || $0.status == .skipped } }

    /// What the Ready check needs to be green again (used by the Home card and the button label).
    public static func needsWork(_ items: [Item]) -> Bool { items.contains { $0.kind != .mapWorld && $0.kind != .speech } }

    /// Wi-Fi only: a metered connection is refused for the whole job. Also refused when there is not enough free space.
    public static func blocked(wifiOnly: Bool, online: Bool, unmetered: Bool, freeBytes: Int64, needBytes: Int64) -> String? {
        if let r = OfflineLogic.blockedReason(wifiOnly: wifiOnly, online: online, unmetered: unmetered) { return r }
        if freeBytes < needBytes + 100 * 1024 * 1024 { return "Not enough free space: about \(OfflineLogic.size(needBytes)) is needed plus room to work, and \(OfflineLogic.size(freeBytes)) is free." }
        return nil
    }
}

extension MapMath {
    /// A wide, coarse area (zoom up to 13, mostly open land): 479 tiles over 80 km took 25.1 MB on Android, about 46 KB per tile after the base.
    public static let estWideTileBytes: Int64 = 46 * 1024
    public static func estimateWideBytes(_ tiles: Int64) -> Int64 { min(maxBytes, estBaseBytes + tiles * estWideTileBytes) }
    /// World overview: small, mostly sea tiles.
    public static let estWorldTileBytes: Int64 = 20 * 1024
    public static func estimateWorldBytes(_ tiles: Int64) -> Int64 { min(maxBytes, estBaseBytes + tiles * estWorldTileBytes) }
}
