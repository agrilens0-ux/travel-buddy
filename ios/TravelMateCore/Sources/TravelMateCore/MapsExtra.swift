import Foundation

// Ports of Android logic/PlaceFile.kt (GPX/KML and the saved-place search), logic/OfflineStatus.kt, the MapMath additions and nearby/AreaPlaces.kt.
// The cases of PlaceFileTest, OfflineStatusTest, MapMathTest and AreaPlacesTest are repeated in MapsExtraTests.

/// One saved place as written in or read from a GPX or KML file.
public struct PlacePoint: Equatable { public var name: String, note: String; public var lat: Double, lon: Double
    public init(name: String, lat: Double, lon: Double, note: String = "") { self.name = name; self.lat = lat; self.lon = lon; self.note = note } }

public enum PlaceFile {
    public static let MAX_POINTS = 2000, MAX_BYTES = 2_000_000

    static func esc(_ s: String) -> String { s.replacingOccurrences(of: "&", with: "&amp;").replacingOccurrences(of: "<", with: "&lt;").replacingOccurrences(of: ">", with: "&gt;").replacingOccurrences(of: "\"", with: "&quot;") }
    static func unesc(_ s: String) -> String {
        var t = s.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.hasPrefix("<![CDATA[") && t.hasSuffix("]]>") { t = String(t.dropFirst(9).dropLast(3)) }
        return t.replacingOccurrences(of: "&lt;", with: "<").replacingOccurrences(of: "&gt;", with: ">").replacingOccurrences(of: "&quot;", with: "\"").replacingOccurrences(of: "&apos;", with: "'")
            .replacingOccurrences(of: "&amp;", with: "&").trimmingCharacters(in: .whitespacesAndNewlines)
    }
    static func num(_ d: Double) -> String { JFormat.fixed(d, 6) }
    static func valid(_ p: PlacePoint) -> Bool { Geo.validLat(p.lat) && Geo.validLon(p.lon) && !(p.lat == 0 && p.lon == 0 && Nearby.blank(p.name)) }

    public static func gpx(_ points: [PlacePoint]) -> String {
        var s = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"TravelMate\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n"
        for p in points where valid(p) {
            s += "  <wpt lat=\"\(num(p.lat))\" lon=\"\(num(p.lon))\"><name>\(esc(p.name))</name>"
            if !Nearby.blank(p.note) { s += "<desc>\(esc(p.note))</desc>" }
            s += "</wpt>\n"
        }
        return s + "</gpx>\n"
    }

    public static func kml(_ points: [PlacePoint], title: String = "Travel Buddy places") -> String {
        var s = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document><name>\(esc(title))</name>\n"
        for p in points where valid(p) {
            s += "  <Placemark><name>\(esc(p.name))</name>"
            if !Nearby.blank(p.note) { s += "<description>\(esc(p.note))</description>" }
            s += "<Point><coordinates>\(num(p.lon)),\(num(p.lat)),0</coordinates></Point></Placemark>\n"
        }
        return s + "</Document></kml>\n"
    }

    private static func re(_ p: String) -> NSRegularExpression { try! NSRegularExpression(pattern: p, options: [.dotMatchesLineSeparators]) }
    private static let wpt = re("<wpt\\b([^>]*?)(/>|>(.*?)</wpt>)"), placemark = re("<Placemark\\b[^>]*>(.*?)</Placemark>"), pointRe = re("<Point\\b[^>]*>(.*?)</Point>")
    private static func group(_ s: NSString, _ m: NSTextCheckingResult, _ i: Int) -> String? { m.range(at: i).location == NSNotFound ? nil : s.substring(with: m.range(at: i)) }
    private static func attr(_ attrs: String, _ n: String) -> Double? {
        let r = try! NSRegularExpression(pattern: "\\b\(n)\\s*=\\s*[\"']([^\"']*)[\"']"), ns = attrs as NSString
        guard let m = r.firstMatch(in: attrs, range: NSRange(location: 0, length: ns.length)), let g = group(ns, m, 1) else { return nil }
        return Double(g.trimmingCharacters(in: .whitespacesAndNewlines))
    }
    private static func tag(_ body: String, _ t: String) -> String {
        let r = re("<\(t)\\b[^>]*>(.*?)</\(t)>"), ns = body as NSString
        guard let m = r.firstMatch(in: body, range: NSRange(location: 0, length: ns.length)), let g = group(ns, m, 1) else { return "" }
        return unesc(g)
    }
    private static func all(_ r: NSRegularExpression, _ s: String) -> [(NSString, NSTextCheckingResult)] { let ns = s as NSString; return r.matches(in: s, range: NSRange(location: 0, length: ns.length)).map { (ns, $0) } }

    /// Waypoints of a GPX file. Tracks and routes are ignored.
    public static func parseGpx(_ xml: String) -> [PlacePoint] {
        if xml.utf16.count > MAX_BYTES { return [] }
        var out: [PlacePoint] = []
        for (ns, m) in all(wpt, xml) {
            let attrs = group(ns, m, 1) ?? ""
            guard let lat = attr(attrs, "lat"), let lon = attr(attrs, "lon") else { continue }
            let body = group(ns, m, 3) ?? ""
            let name = Nearby.take(tag(body, "name"), 80)
            let p = PlacePoint(name: Nearby.blank(name) ? "Imported place" : name, lat: lat, lon: lon, note: Nearby.take(tag(body, "desc"), 240))
            if valid(p) { out.append(p) }
            if out.count >= MAX_POINTS { break }
        }
        return out
    }

    /// Point placemarks of a KML file (lines and areas are ignored). KML writes longitude first.
    public static func parseKml(_ xml: String) -> [PlacePoint] {
        if xml.utf16.count > MAX_BYTES { return [] }
        var out: [PlacePoint] = []
        for (ns, m) in all(placemark, xml) {
            let body = group(ns, m, 1) ?? ""
            let bns = body as NSString
            guard let pm = pointRe.firstMatch(in: body, range: NSRange(location: 0, length: bns.length)), let point = group(bns, pm, 1) else { continue }
            let c = tag(point, "coordinates").split(whereSeparator: { $0 == "," || $0 == " " || $0 == "\n" || $0 == "\t" }).compactMap { Double($0) }
            if c.count < 2 { continue }
            let name = Nearby.take(tag(body, "name"), 80)
            let p = PlacePoint(name: Nearby.blank(name) ? "Imported place" : name, lat: c[1], lon: c[0], note: Nearby.take(tag(body, "description"), 240))
            if valid(p) { out.append(p) }
            if out.count >= MAX_POINTS { break }
        }
        return out
    }

    /// Reads either format, decided by what the file contains. Empty list if it is neither.
    public static func parseAny(_ text: String) -> [PlacePoint] {
        let head = String(text.prefix(2000)).lowercased()
        if head.contains("<kml") || text.contains("<Placemark") { return parseKml(text) }
        if head.contains("<gpx") { return parseGpx(text) }
        return []
    }

    /// Drops points already saved (same name within 30 m) so importing the same file twice adds nothing.
    public static func newOnly(_ incoming: [PlacePoint], _ existing: [PlacePoint]) -> [PlacePoint] {
        var seen = Set<String>()
        return incoming.filter { n in !existing.contains { $0.name.caseInsensitiveCompare(n.name) == .orderedSame && Geo.distanceKm($0.lat, $0.lon, n.lat, n.lon) < 0.03 } }
            .filter { seen.insert($0.name.lowercased() + "|" + num($0.lat) + "|" + num($0.lon)).inserted }
    }
}

/// Finds saved places by name for the search box on the Maps page. Works with no internet.
public enum PlaceSearch {
    /// Places whose name contains every word of `query` (ignoring case), best first: names that start with the query come before the rest.
    public static func filter(_ points: [PlacePoint], _ query: String, limit: Int = 6) -> [PlacePoint] {
        let words = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased().components(separatedBy: .whitespacesAndNewlines).filter { !$0.isEmpty }
        guard let first = words.first else { return [] }
        let hits = points.filter { p in let n = p.name.lowercased(); return words.allSatisfy { n.contains($0) } }
        let ranked = hits.enumerated().sorted { let a = $0.element.name.lowercased().hasPrefix(first) ? 0 : 1, b = $1.element.name.lowercased().hasPrefix(first) ? 0 : 1; return a != b ? a < b : $0.offset < $1.offset }.map { $0.element }
        return Array(ranked.prefix(limit))
    }
}

/// Plain, honest lines about what works with no signal right now. Shown when the status chip on the Maps screen is opened.
public enum OfflineStatus {
    /// The short text of the chip: "Online" or "Offline", then whether a saved map exists.
    public static func chip(online: Bool, readyAreas: Int) -> String {
        (online ? "Online" : "Offline") + (readyAreas > 0 ? " · \(readyAreas) saved \(readyAreas == 1 ? "map" : "maps")" : (online ? " · no saved map yet" : " · no saved map"))
    }

    public static func lines(online: Bool, readyAreas: Int, areasWithPlaces: Int, savedPlaces: Int) -> [String] {
        var l: [String] = []
        l.append(readyAreas > 0 ? "Map: works offline in your \(readyAreas) saved \(readyAreas == 1 ? "area" : "areas"). Elsewhere it needs internet." : "Map: needs internet. Save an area with Offline Map to use it offline.")
        l.append(areasWithPlaces > 0 ? "Nearby places: work offline in saved areas." : "Nearby places: only the last list you updated works offline.")
        l.append("Your saved places: always work offline (\(savedPlaces) saved).")
        l.append("Search: finds your saved places offline. Searching other places needs internet and is not built in yet.")
        l.append("Directions: need internet. For turn-by-turn with no signal, open the spot in an offline maps app such as Organic Maps.")
        if !online { l.append("You are offline now.") }
        return l
    }
}

extension MapMath {
    /// Rough size of one saved tile in a dense city (measured on Android 2026-12-06: about 420 KB per tile). An estimate only: real size is shown after the download.
    public static let estTileBytes: Int64 = 450 * 1024
    /// Fixed part of the estimate (style, fonts, labels), same as Android EST_BASE_BYTES.
    public static let estBaseBytes: Int64 = 3 * 1024 * 1024
    /// Estimated download size for `tiles` map tiles, never above the 50 MB rule.
    public static func estimateBytes(_ tiles: Int64) -> Int64 { min(maxBytes, estBaseBytes + tiles * estTileBytes) }
    /// Metres on the ground for one screen pixel at `zoom` and `lat` (512 px map tiles, as MapLibre uses).
    public static func metersPerPixel(lat: Double, zoom: Double) -> Double { 78271.517 * cos(min(max(lat, -85.0), 85.0) * Double.pi / 180.0) / pow(2.0, zoom) }
    /// A round scale-bar length (1, 2, 5 x 10^n metres) that fits in `maxMeters`, and its label ("500 m", "2 km").
    public static func niceScale(_ maxMeters: Double) -> (meters: Double, label: String) {
        if maxMeters <= 0 || maxMeters.isNaN || maxMeters.isInfinite { return (0, "") }
        let p = pow(10.0, floor(log10(maxMeters)))
        let m = [5.0, 2.0, 1.0].map { $0 * p }.first { $0 <= maxMeters } ?? p
        return (m, m >= 1000 ? "\(Int64(m / 1000)) km" : "\(Int64(m)) m")
    }
}

/// The places (food, hospitals, ATMs...) saved together with one offline map area, so Nearby works there with no signal.
public struct AreaPlaceSet: Equatable {
    public var name: String; public var south: Double, west: Double, north: Double, east: Double; public var savedAt: Int64; public var places: [Place]
    public init(name: String, south: Double, west: Double, north: Double, east: Double, savedAt: Int64, places: [Place]) { self.name = name; self.south = south; self.west = west; self.north = north; self.east = east; self.savedAt = savedAt; self.places = places }
    public func contains(_ lat: Double, _ lon: Double) -> Bool { lat >= south && lat <= north && lon >= west && lon <= east }
}

/// Pure logic for AreaPlaceSet: choosing what to ask for, reading and writing the saved file, finding the sets that cover a spot.
public enum AreaPlaces {
    /// Biggest circle asked of the free places service for one area.
    public static let MAX_RADIUS_M = 5000

    /// Centre and radius (metres) of a circle that covers the box, capped at MAX_RADIUS_M.
    public static func circleFor(south: Double, west: Double, north: Double, east: Double) -> (lat: Double, lon: Double, radiusM: Int) {
        let half = Geo.distanceKm(south, west, north, east) * 1000.0 / 2
        return ((south + north) / 2, (west + east) / 2, min(max(Int(half), 500), MAX_RADIUS_M))
    }

    /// Only the places that lie inside the saved box: the circle is wider than the box in the corners.
    public static func inside(_ places: [Place], south: Double, west: Double, north: Double, east: Double) -> [Place] {
        places.filter { $0.lat >= south && $0.lat <= north && $0.lon >= west && $0.lon <= east }
    }

    public static func encode(_ s: AreaPlaceSet) -> String {
        let p: [[Any]] = s.places.map { [$0.id, $0.name, $0.category, $0.lat, $0.lon, $0.extra] }
        let o: [String: Any] = ["v": 1, "name": s.name, "s": s.south, "w": s.west, "n": s.north, "e": s.east, "at": s.savedAt, "p": p]
        guard let d = try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys]) else { return "{}" }
        return String(decoding: d, as: UTF8.self)
    }

    /// Nil when the text is damaged, so a bad file is simply ignored.
    public static func decode(_ text: String) -> AreaPlaceSet? {
        guard let o = (try? JSONSerialization.jsonObject(with: Data(text.utf8))) as? [String: Any], let arr = o["p"] as? [Any], let name = o["name"] as? String,
              let s = (o["s"] as? NSNumber)?.doubleValue, let w = (o["w"] as? NSNumber)?.doubleValue, let n = (o["n"] as? NSNumber)?.doubleValue, let e = (o["e"] as? NSNumber)?.doubleValue else { return nil }
        let at = (o["at"] as? NSNumber)?.int64Value ?? 0
        let list: [Place] = arr.compactMap { x in
            guard let a = x as? [Any], a.count >= 5, let id = (a[0] as? NSNumber)?.int64Value, let nm = a[1] as? String, let cat = a[2] as? String, let la = (a[3] as? NSNumber)?.doubleValue, let lo = (a[4] as? NSNumber)?.doubleValue else { return nil }
            return Place(id: id, name: nm, category: cat, lat: la, lon: lo, extra: a.count > 5 ? (a[5] as? String ?? "") : "", savedAt: at)
        }
        return AreaPlaceSet(name: name, south: s, west: w, north: n, east: e, savedAt: at, places: list)
    }

    /// All places of every set whose box holds this spot, newest set first, each place once.
    public static func placesAt(_ sets: [AreaPlaceSet], lat: Double, lon: Double) -> [Place] {
        var seen = Set<Int64>()
        let ordered = sets.enumerated().filter { $0.element.contains(lat, lon) }.sorted { $0.element.savedAt != $1.element.savedAt ? $0.element.savedAt > $1.element.savedAt : $0.offset < $1.offset }.map { $0.element }
        return ordered.flatMap { $0.places }.filter { seen.insert($0.id).inserted }
    }

    /// A safe file name for one area, built from its name.
    public static func fileName(_ name: String) -> String {
        var slug = ""
        var lastUnderscore = true
        for ch in name.lowercased().unicodeScalars {
            if (ch.value >= 97 && ch.value <= 122) || (ch.value >= 48 && ch.value <= 57) { slug.unicodeScalars.append(ch); lastUnderscore = false } else if !lastUnderscore { slug += "_"; lastUnderscore = true }
        }
        while slug.hasSuffix("_") { slug.removeLast() }
        slug = String(slug.prefix(40)); if slug.isEmpty { slug = "area" }
        var h: Int32 = 0
        for u in name.utf16 { h = 31 &* h &+ Int32(u) }                     // Java's String.hashCode
        return slug + "_" + String(UInt32(bitPattern: h), radix: 16) + ".json"
    }
}
