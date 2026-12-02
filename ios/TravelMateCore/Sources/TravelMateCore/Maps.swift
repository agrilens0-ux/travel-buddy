import Foundation

// Swift port of Geo, Nav, SafePlaces, Trail, MapMath, Gpx, Routing, Guidance, StillWatch, FollowGuard.
// Proven by docs/ios/maps-vectors.json (made by the Android code).

public struct LatLon: Codable, Equatable { public var lat: Double, lon: Double; public init(_ lat: Double, _ lon: Double) { self.lat = lat; self.lon = lon } }

enum Rad {
    static func toRadians(_ d: Double) -> Double { d * 0.017453292519943295 }       // the constants Java uses
    static func toDegrees(_ r: Double) -> Double { r * 57.29577951308232 }
}

public enum Geo {
    /// Straight-line distance over the earth's surface (haversine), in kilometres.
    public static func distanceKm(_ lat1: Double, _ lon1: Double, _ lat2: Double, _ lon2: Double) -> Double {
        let r = 6371.0088
        let p1 = Rad.toRadians(lat1), p2 = Rad.toRadians(lat2), dLat = p2 - p1, dLon = Rad.toRadians(lon2 - lon1)
        let a = pow(sin(dLat / 2), 2) + cos(p1) * cos(p2) * pow(sin(dLon / 2), 2)
        return 2 * r * asin(sqrt(a))
    }

    public static func format(_ km: Double) -> String {
        if km < 1.0 && JFormat.round(km * 100) < 100 { return "\(max(JFormat.round(km * 100) * 10, 10)) m" }
        if km < 1.0 { return "1.0 km" }                                        // 0.9996 km must not read "1000 m"
        if km < 10.0 { return JFormat.fixed(km, 1) + " km" }
        return "\(Int(km)) km"
    }

    public static func validLat(_ v: Double) -> Bool { v >= -90 && v <= 90 }
    public static func validLon(_ v: Double) -> Bool { v >= -180 && v <= 180 }

    /// Java's URLEncoder (everything but letters, digits and . - * _ is %XX), with spaces as %20.
    public static func urlEncode(_ s: String) -> String {
        var out = ""
        for b in s.utf8 {
            let c = Character(UnicodeScalar(b))
            if (b >= 48 && b <= 57) || (b >= 65 && b <= 90) || (b >= 97 && b <= 122) || c == "." || c == "-" || c == "*" || c == "_" { out.append(c) }
            else if b == 32 { out += "%20" } else { out += String(format: "%%%02X", b) }
        }
        return out
    }

    /// Opens in any installed maps app with a labelled pin.
    public static func geoUri(_ lat: Double, _ lon: Double, _ name: String) -> String {
        let la = JFormat.fixed(lat, 6), lo = JFormat.fixed(lon, 6)
        return "geo:\(la),\(lo)?q=\(la),\(lo)(\(urlEncode(name)))"
    }
}

public enum Nav {
    /// The compass bearing from one point to another, 0 to 360 degrees clockwise from north.
    public static func bearing(_ from: LatLon, _ to: LatLon) -> Double {
        let p1 = Rad.toRadians(from.lat), p2 = Rad.toRadians(to.lat), dl = Rad.toRadians(to.lon - from.lon)
        let y = sin(dl) * cos(p2), x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Rad.toDegrees(atan2(y, x)) + 360.0).truncatingRemainder(dividingBy: 360.0)
    }

    public static func distanceM(_ a: LatLon, _ b: LatLon) -> Double { Geo.distanceKm(a.lat, a.lon, b.lat, b.lon) * 1000.0 }

    /// How far to turn to face the target: -180 to 180, positive means turn right.
    public static func turnAngle(heading: Double, bearingToTarget: Double) -> Double {
        var d = (bearingToTarget - heading).truncatingRemainder(dividingBy: 360.0)
        if d > 180 { d -= 360 }; if d < -180 { d += 360 }
        return d
    }

    static let points = ["N", "NE", "E", "SE", "S", "SW", "W", "NW"]
    public static func cardinal(_ bearing: Double) -> String {
        let b = (bearing.truncatingRemainder(dividingBy: 360) + 360).truncatingRemainder(dividingBy: 360)
        return points[Int((b + 22.5) / 45) % 8]
    }

    public static func hint(_ turn: Double) -> String {
        if abs(turn) < 15 { return "Keep going straight" }
        if abs(turn) > 150 { return "Turn around" }
        if turn > 0 { return turn < 60 ? "Bear right" : "Turn right" }
        return turn > -60 ? "Bear left" : "Turn left"
    }

    public static func decimal(_ p: LatLon) -> String { JFormat.fixed(p.lat, 6) + ", " + JFormat.fixed(p.lon, 6) }

    /// 21° 01' 42.6" N, 105° 51' 15.1" E
    public static func dms(_ p: LatLon) -> String {
        func part(_ v: Double, _ pos: String, _ neg: String) -> String {
            let tenths = JFormat.round(abs(v) * 3600.0 * 10.0)               // counted in tenths of a second so rounding never prints 60.0 seconds
            let d = tenths / 36000, m = (tenths % 36000) / 600, s = Double((tenths % 600)) / 10.0
            return "\(d)° " + String(format: "%02d", m) + "' " + JFormat.padded(s, 1, width: 4) + "\" " + (v >= 0 ? pos : neg)
        }
        return part(p.lat, "N", "S") + ", " + part(p.lon, "E", "W")
    }

    public static func shareText(_ name: String, _ p: LatLon) -> String {
        "\(name): \(decimal(p))\nhttps://www.openstreetmap.org/?mlat=\(JFormat.fixed(p.lat, 6))&mlon=\(JFormat.fixed(p.lon, 6))#map=17/\(JFormat.fixed(p.lat, 5))/\(JFormat.fixed(p.lon, 5))"
    }
}

public struct SafePlace: Codable, Equatable {
    public var name: String, kind: String, at: LatLon, primary: Bool
    public init(name: String, kind: String, at: LatLon, primary: Bool = false) { self.name = name; self.kind = kind; self.at = at; self.primary = primary }
}

public enum SafePlaces {
    public static let kinds = ["hotel", "airport", "safe", "parking", "other"]
    public static func kindLabel(_ k: String) -> String { switch k { case "hotel": return "Hotel"; case "airport": return "Airport"; case "safe": return "Safe place"; case "parking": return "Parking"; default: return "Place" } }

    /// The place "Take me back" should aim for: the main hotel, else the nearest hotel/airport/safe place, else the nearest of anything saved.
    public static func choose(_ places: [SafePlace], here: LatLon?) -> SafePlace? {
        if let p = places.first(where: { $0.primary }) { return p }
        var safe = places.filter { ["hotel", "airport", "safe"].contains($0.kind) }
        if safe.isEmpty { safe = places }
        if safe.isEmpty { return nil }
        guard let h = here else { return safe.first }
        var best = safe[0]; var bd = Nav.distanceM(h, best.at)
        for p in safe.dropFirst() { let d = Nav.distanceM(h, p.at); if d < bd { bd = d; best = p } }
        return best
    }
}

public enum Trail {
    public static let maxPoints = 3000
    public static let minStepM = 10.0

    /// Whether a new GPS fix is far enough from the last crumb to keep (and good enough to trust).
    public static func shouldRecord(last: LatLon?, now: LatLon, accuracyM: Float?) -> Bool {
        if let a = accuracyM, a > 40 { return false }
        guard let l = last else { return true }
        return Nav.distanceM(l, now) >= minStepM
    }

    /// The next point to walk to when retracing your steps: the crumb nearest to you, then back along the trail to the first one at least `minStepM` away.
    public static func retraceTarget(_ crumbs: [LatLon], here: LatLon, minStepM: Double = 25.0) -> LatLon? {
        if crumbs.isEmpty { return nil }
        var nearest = 0; var bd = Nav.distanceM(here, crumbs[0])
        for i in 1..<max(crumbs.count, 1) where i < crumbs.count { let d = Nav.distanceM(here, crumbs[i]); if d < bd { bd = d; nearest = i } }
        var i = nearest
        while i > 0 && Nav.distanceM(here, crumbs[i]) < minStepM { i -= 1 }
        return crumbs[i]
    }

    public static func length(_ crumbs: [LatLon]) -> Double { zip(crumbs, crumbs.dropFirst()).reduce(0.0) { $0 + Nav.distanceM($1.0, $1.1) } }
}

public enum MapMath {
    public static let providerTileLimit: Int64 = 3000, safeTileLimit: Int64 = 2400
    public static let maxBytes: Int64 = 50 * 1024 * 1024
    public static let maxZoom = 15, minZoom = 0

    static func tileX(_ lon: Double, _ z: Int) -> Int { min(max(Int(((lon + 180.0) / 360.0 * Double(1 << z)).rounded(.down)), 0), (1 << z) - 1) }
    static func tileY(_ lat: Double, _ z: Int) -> Int {
        let l = min(max(lat, -85.0511), 85.0511) * Double.pi / 180.0
        let y = (1.0 - log(tan(l) + 1.0 / cos(l)) / Double.pi) / 2.0 * Double(1 << z)
        return min(max(Int(y.rounded(.down)), 0), (1 << z) - 1)
    }

    /// Number of map tiles needed to cover a box from minZoom to maxZoom (web-mercator tiles).
    public static func tileCount(west: Double, south: Double, east: Double, north: Double, minZoom: Int, maxZoom: Int) -> Int64 {
        var total: Int64 = 0
        if minZoom > maxZoom { return 0 }
        for z in minZoom...maxZoom {
            let x0 = tileX(west, z), x1 = tileX(east, z), y0 = tileY(north, z), y1 = tileY(south, z)
            total += (Int64(abs(x1 - x0)) + 1) * (Int64(abs(y1 - y0)) + 1)
        }
        return total
    }

    /// Highest zoom (up to 15) whose tile count fits the safe limit, or nil if even the lowest useful zoom is too big.
    public static func bestMaxZoom(west: Double, south: Double, east: Double, north: Double, floorZoom: Int = 8) -> Int? {
        var best: Int? = nil
        for z in max(minZoom, floorZoom)...maxZoom { if tileCount(west: west, south: south, east: east, north: north, minZoom: minZoom, maxZoom: z) <= safeTileLimit { best = z } else { break } }
        return best
    }

    public static func fitsAtAll(west: Double, south: Double, east: Double, north: Double) -> Bool { bestMaxZoom(west: west, south: south, east: east, north: north) != nil }

    /// A box of roughly `radiusKm` around a point: west, south, east, north.
    public static func boxAround(lat: Double, lon: Double, radiusKm: Double) -> [Double] {
        let la = min(max(lat, -85.0), 85.0)
        let dLat = radiusKm / 111.32
        let dLon = radiusKm / (111.32 * cos(Rad.toRadians(min(max(la, -80.0), 80.0))))
        return [max(lon - dLon, -180.0), min(max(la - dLat, -85.0), 85.0), min(lon + dLon, 180.0), min(max(la + dLat, -85.0), 85.0)]
    }

    public static func mb(_ bytes: Int64) -> String { JFormat.fixed(Double(bytes) / 1048576.0, 1) + " MB" }
    public static func clampZoom(_ z: Double) -> Int { min(maxZoom, max(minZoom, Int(z.rounded(.down)))) }
}

public struct Crumb: Codable, Equatable { public var id: Int64, lat: Double, lon: Double, timeMillis: Int64
    public init(id: Int64 = 0, lat: Double, lon: Double, timeMillis: Int64) { self.id = id; self.lat = lat; self.lon = lon; self.timeMillis = timeMillis } }

/// Turns the walking trail into a GPX file (Organic Maps, Google Earth and most hiking apps open it).
public enum Gpx {
    static func esc(_ s: String) -> String { s.replacingOccurrences(of: "&", with: "&amp;").replacingOccurrences(of: "<", with: "&lt;").replacingOccurrences(of: ">", with: "&gt;").replacingOccurrences(of: "\"", with: "&quot;") }
    static func iso(_ ms: Int64) -> String {
        let sec = Int64((Double(ms) / 1000).rounded(.down)); let day = Int64((Double(sec) / 86_400).rounded(.down)); let rem = sec - day * 86_400
        let c = ExpiryLogic.civil(fromEpochDay: day)
        return String(format: "%04d-%02d-%02dT%02d:%02d:%02dZ", c.year, c.month, c.day, rem / 3600, (rem % 3600) / 60, rem % 60)
    }

    public static func build(_ crumbs: [Crumb], name: String = "Travel Buddy walk", waypoint: (String, LatLon)? = nil) -> String? {
        let pts = crumbs.enumerated().filter { Geo.validLat($0.element.lat) && Geo.validLon($0.element.lon) }
            .sorted { $0.element.timeMillis != $1.element.timeMillis ? $0.element.timeMillis < $1.element.timeMillis : $0.offset < $1.offset }.map { $0.element }
        if pts.isEmpty { return nil }
        var s = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        s += "<gpx version=\"1.1\" creator=\"TravelMate\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n"
        if let (n, p) = waypoint { s += "  <wpt lat=\"\(JFormat.fixed(p.lat, 6))\" lon=\"\(JFormat.fixed(p.lon, 6))\"><name>\(esc(n))</name></wpt>\n" }
        s += "  <trk><name>\(esc(name))</name><trkseg>\n"
        for p in pts { s += "    <trkpt lat=\"\(JFormat.fixed(p.lat, 6))\" lon=\"\(JFormat.fixed(p.lon, 6))\"><time>\(iso(p.timeMillis))</time></trkpt>\n" }
        s += "  </trkseg></trk>\n</gpx>\n"
        return s
    }
}

public struct RoutingError: Error, Equatable { public let message: String; public init(message: String) { self.message = message } }
public struct RouteStep: Codable, Equatable { public var text: String, distanceM: Double, at: LatLon
    public init(text: String, distanceM: Double, at: LatLon) { self.text = text; self.distanceM = distanceM; self.at = at } }

/// A route kept on the phone: the line to draw, the turn-by-turn steps and the totals. Once saved it works with no internet.
public struct Route: Equatable {
    public var name: String, mode: String, distanceM: Double, durationS: Double, points: [LatLon], steps: [RouteStep], savedAt: Int64
    public init(name: String, mode: String, distanceM: Double, durationS: Double, points: [LatLon], steps: [RouteStep], savedAt: Int64) {
        self.name = name; self.mode = mode; self.distanceM = distanceM; self.durationS = durationS; self.points = points; self.steps = steps; self.savedAt = savedAt
    }
}

public enum Routing {
    public static let walk = "walk", drive = "drive"
    public static let maxPoints = 1500

    public static func url(_ mode: String, from: LatLon, to: LatLon) -> String {
        let base = mode == walk ? "https://routing.openstreetmap.de/routed-foot/route/v1/foot/" : "https://routing.openstreetmap.de/routed-car/route/v1/driving/"
        return base + "\(JFormat.fixed(from.lon, 6)),\(JFormat.fixed(from.lat, 6));\(JFormat.fixed(to.lon, 6)),\(JFormat.fixed(to.lat, 6))" + "?overview=full&geometries=geojson&steps=true"
    }

    public static func defaultMode(straightLineM: Double) -> String { straightLineM <= 2500.0 ? walk : drive }

    static func turn(_ m: String?) -> String {
        switch m {
        case "left": return "Turn left"; case "right": return "Turn right"; case "slight left": return "Bear left"; case "slight right": return "Bear right"
        case "sharp left": return "Turn sharp left"; case "sharp right": return "Turn sharp right"; case "straight": return "Continue straight"; case "uturn": return "Make a U-turn"
        default: return "Continue"
        }
    }

    static func compass(_ bearing: Double?) -> String? {
        guard let b = bearing else { return nil }
        let names = ["north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"]
        let n = ((b.truncatingRemainder(dividingBy: 360)) + 360).truncatingRemainder(dividingBy: 360) / 45.0 + 0.5
        return names[Int(n) % 8]
    }

    /// One plain sentence for a step, from the maneuver the routing service describes.
    public static func instruction(type: String, modifier: String?, street: String, exit: Int?, bearing: Double? = nil) -> String {
        let name = street.trimmingCharacters(in: .whitespacesAndNewlines)
        let onto = name.isEmpty ? "" : " onto \(name)", on = name.isEmpty ? "" : " on \(name)"
        switch type {
        case "depart": return (compass(bearing).map { "Head \($0)" } ?? "Start") + on
        case "arrive": return modifier == "left" ? "Your destination is on the left" : modifier == "right" ? "Your destination is on the right" : "You have arrived"
        case "roundabout", "rotary", "roundabout turn": return exit != nil ? "At the roundabout, take exit \(exit!)\(onto)" : "Go around the roundabout and leave it\(onto)"
        case "continue": return (modifier == nil || modifier == "straight") ? "Continue straight\(on)" : turn(modifier) + onto
        case "new name": return "Continue\(on)"
        case "merge": return "Merge\(onto)"
        case "on ramp": return "Take the ramp\(onto)"
        case "off ramp": return "Take the exit\(onto)"
        case "fork": return ((modifier?.contains("left") == true) ? "Keep left" : (modifier?.contains("right") == true) ? "Keep right" : "Keep straight") + onto
        case "end of road": return turn(modifier) + " at the end of the road" + onto
        default: return turn(modifier) + onto
        }
    }

    /// Reads the routing answer. Throws a `RoutingError` with a plain message when there is no route.
    public static func parse(_ json: String, name: String, mode: String, now: Int64) throws -> Route {
        guard let root = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any] else { throw RoutingError(message: "The routing service sent a reply the app could not read.") }
        let code = root["code"] as? String ?? ""
        if code != "Ok" { throw RoutingError(message: code == "NoRoute" ? "No route was found between these two places." : "The routing service could not find a route.") }
        guard let r = (root["routes"] as? [Any])?.first as? [String: Any] else { throw RoutingError(message: "No route was found between these two places.") }
        guard let coords = (r["geometry"] as? [String: Any])?["coordinates"] as? [Any] else { throw RoutingError(message: "The route had no line to draw.") }
        var points: [LatLon] = []
        for c in coords { if let a = c as? [Any], a.count >= 2, let lo = (a[0] as? NSNumber)?.doubleValue, let la = (a[1] as? NSNumber)?.doubleValue { points.append(LatLon(la, lo)) } }
        if points.count < 2 { throw RoutingError(message: "The route was too short to follow.") }
        let line = simplify(points)
        var steps: [RouteStep] = []
        for leg in (r["legs"] as? [Any]) ?? [] {
            for s in ((leg as? [String: Any])?["steps"] as? [Any]) ?? [] {
                guard let st = s as? [String: Any], let m = st["maneuver"] as? [String: Any], let loc = m["location"] as? [Any], loc.count >= 2,
                      let lo = (loc[0] as? NSNumber)?.doubleValue, let la = (loc[1] as? NSNumber)?.doubleValue else { continue }
                let exit = (m["exit"] as? NSNumber)?.intValue; let bearing = (m["bearing_after"] as? NSNumber)?.doubleValue
                let mod = (m["modifier"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                steps.append(RouteStep(text: instruction(type: m["type"] as? String ?? "", modifier: mod, street: st["name"] as? String ?? "", exit: exit, bearing: bearing),
                                       distanceM: (st["distance"] as? NSNumber)?.doubleValue ?? 0, at: LatLon(la, lo)))
            }
        }
        return Route(name: name, mode: mode, distanceM: (r["distance"] as? NSNumber)?.doubleValue ?? 0, durationS: (r["duration"] as? NSNumber)?.doubleValue ?? 0, points: line, steps: steps, savedAt: now)
    }

    public static func distanceText(_ m: Double) -> String {
        let rounded = JFormat.round(m / 10.0) * 10
        return (m < 1000 && rounded < 1000) ? "\(max(rounded, 0)) m" : JFormat.fixed(m / 1000.0, 1) + " km"
    }

    public static func durationText(_ s: Double) -> String {
        let min = max(Int(JFormat.round(s / 60.0)), 1)
        return min < 60 ? "\(min) min" : min % 60 == 0 ? "\(min / 60) h" : "\(min / 60) h \(min % 60) min"
    }

    /// Fewer points, same road: Douglas-Peucker with a growing tolerance (2 m, 4 m, 8 m...) until at most `maxPoints` remain. First and last are always kept.
    public static func simplify(_ points: [LatLon], maxPoints: Int = maxPoints) -> [LatLon] {
        let n = points.count
        if n <= maxPoints || n < 3 { return points }
        let kx = cos(Rad.toRadians(points[0].lat)) * 111_320.0, ky = 110_540.0
        let xs = points.map { ($0.lon - points[0].lon) * kx }, ys = points.map { ($0.lat - points[0].lat) * ky }
        var tolerance = 2.0
        while true {
            var keep = [Bool](repeating: false, count: n); keep[0] = true; keep[n - 1] = true
            var stack: [(Int, Int)] = [(0, n - 1)]
            while let (a, b) = stack.popLast() {
                if b - a < 2 { continue }
                let dx = xs[b] - xs[a], dy = ys[b] - ys[a], len2 = dx * dx + dy * dy
                var far = -1; var farD = tolerance
                for i in (a + 1)..<b {
                    let t = len2 == 0.0 ? 0.0 : min(max(((xs[i] - xs[a]) * dx + (ys[i] - ys[a]) * dy) / len2, 0.0), 1.0)
                    let d = hypot(xs[i] - (xs[a] + t * dx), ys[i] - (ys[a] + t * dy))
                    if d > farD { farD = d; far = i }
                }
                if far >= 0 { keep[far] = true; stack.append((a, far)); stack.append((far, b)) }
            }
            if keep.filter({ $0 }).count <= maxPoints || tolerance > 10_000.0 { return points.enumerated().filter { keep[$0.offset] }.map { $0.element } }
            tolerance *= 2
        }
    }

    // MARK: saving
    public static func encode(_ r: Route) -> String {
        let j: [String: Any] = ["name": r.name, "mode": r.mode, "d": r.distanceM, "t": r.durationS, "at": r.savedAt, "p": r.points.map { [$0.lat, $0.lon] },
                                "s": r.steps.map { ["x": $0.text, "d": $0.distanceM, "la": $0.at.lat, "lo": $0.at.lon] as [String: Any] }]
        return String(decoding: (try? JSONSerialization.data(withJSONObject: j, options: [.sortedKeys])) ?? Data(), as: UTF8.self)
    }

    public static func decode(_ raw: String?) -> Route? {
        guard let raw = raw, let j = (try? JSONSerialization.jsonObject(with: Data(raw.utf8))) as? [String: Any], let p = j["p"] as? [[NSNumber]], let s = j["s"] as? [[String: Any]],
              let name = j["name"] as? String, let mode = j["mode"] as? String, let d = (j["d"] as? NSNumber)?.doubleValue, let t = (j["t"] as? NSNumber)?.doubleValue, let at = (j["at"] as? NSNumber)?.int64Value else { return nil }
        if p.count < 2 { return nil }                 // a line needs two points; anything less is damage and must never reach the map
        guard p.allSatisfy({ $0.count >= 2 }) else { return nil }
        var steps: [RouteStep] = []
        for o in s {
            guard let x = o["x"] as? String, let dd = (o["d"] as? NSNumber)?.doubleValue, let la = (o["la"] as? NSNumber)?.doubleValue, let lo = (o["lo"] as? NSNumber)?.doubleValue else { return nil }
            steps.append(RouteStep(text: x, distanceM: dd, at: LatLon(la, lo)))
        }
        return Route(name: name, mode: mode, distanceM: d, durationS: t, points: p.map { LatLon($0[0].doubleValue, $0[1].doubleValue) }, steps: steps, savedAt: at)
    }
}

/// Where you are on a saved route: the next turn, how far to it, and how much is left. Uses only the saved route and a GPS position.
public enum Guidance {
    public struct Progress: Equatable {
        public let stepIndex: Int, toNextM: Double, remainingM: Double, offRouteM: Double, arrived: Bool
        public var offRoute: Bool { offRouteM > Guidance.offRouteM }
    }
    public static let offRouteM = 60.0

    static func dist(_ a: LatLon, _ b: LatLon) -> Double { Geo.distanceKm(a.lat, a.lon, b.lat, b.lon) * 1000.0 }

    static func snap(_ pts: [LatLon], _ cum: [Double], _ p: LatLon) -> (Double, Double) {
        var bestAlong = 0.0, bestOff = Double.greatestFiniteMagnitude
        let kx = cos(Rad.toRadians(p.lat)) * 111_320.0, ky = 110_540.0
        for i in 0..<(pts.count - 1) {
            let ax = (pts[i].lon - p.lon) * kx, ay = (pts[i].lat - p.lat) * ky, bx = (pts[i + 1].lon - p.lon) * kx, by = (pts[i + 1].lat - p.lat) * ky
            let dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy
            let t = len2 == 0.0 ? 0.0 : min(max((-ax * dx - ay * dy) / len2, 0.0), 1.0)
            let off = hypot(ax + t * dx, ay + t * dy)
            if off < bestOff { bestOff = off; bestAlong = cum[i] + t * (cum[i + 1] - cum[i]) }
        }
        return (bestAlong, bestOff)
    }

    public static func progress(_ route: Route, here: LatLon) -> Progress {
        let pts = route.points
        if pts.count < 2 || route.steps.isEmpty { return Progress(stepIndex: 0, toNextM: 0, remainingM: 0, offRouteM: 0, arrived: false) }
        var cum = [Double](repeating: 0, count: pts.count)
        for i in 1..<pts.count { cum[i] = cum[i - 1] + dist(pts[i - 1], pts[i]) }
        let (along, off) = snap(pts, cum, here)
        let total = cum[cum.count - 1]
        let stepAlong = route.steps.map { snap(pts, cum, $0.at).0 }
        var next = stepAlong.firstIndex { $0 > along + 8.0 } ?? -1
        if next == -1 { next = route.steps.count - 1 }
        let remaining = max(total - along, 0.0)
        return Progress(stepIndex: next, toNextM: max(stepAlong[next] - along, 0.0), remainingM: remaining, offRouteM: off, arrived: remaining < 25.0)
    }
}

/// Notices you have stopped (a coffee, a shop, a taxi that never came) so "Follow me" can stop draining the battery.
public final class StillWatch {
    private var anchor: LatLon? = nil
    private var since: Int64 = 0
    private let radiusM: Double, stillAfterMs: Int64
    public static let radiusM = 25.0, stillAfterMs: Int64 = 10 * 60_000
    public init(radiusM: Double = StillWatch.radiusM, stillAfterMs: Int64 = StillWatch.stillAfterMs) { self.radiusM = radiusM; self.stillAfterMs = stillAfterMs }

    /// Call with every new position. A move of more than the radius from the resting spot starts the clock again.
    public func update(_ p: LatLon, nowMs: Int64) { if let a = anchor, Nav.distanceM(a, p) <= radiusM { return }; anchor = p; since = nowMs }
    /// True once you have stayed within the radius for the whole waiting time. Asked on a timer, as a still phone often sends no new positions.
    public func isStill(nowMs: Int64) -> Bool { anchor != nil && nowMs - since >= stillAfterMs }
    public func reset() { anchor = nil; since = 0 }
}

/// The on/off switch of "Take me back". When it is off nothing runs: no GPS, no compass, no breadcrumbs, no screen-awake lock.
public struct BackState: Equatable {
    public var enabled = true, recording = false, retrace = false
    public init(enabled: Bool = true, recording: Bool = false, retrace: Bool = false) { self.enabled = enabled; self.recording = recording; self.retrace = retrace }
    /// Whether the live position and compass should be listened to.
    public var liveGps: Bool { enabled }
    /// Whether a new breadcrumb may be saved. Needs the feature on AND the user's own breadcrumb switch on.
    public var mayRecord: Bool { enabled && recording }
    /// Everything stops: guidance, breadcrumbs and retracing.
    public func turnedOff() -> BackState { BackState(enabled: false, recording: false, retrace: false) }
    public func turnedOn() -> BackState { var s = self; s.enabled = true; return s }
}

public enum FollowGuard {
    public enum Battery: String { case ok = "OK", save = "SAVE", stop = "STOP" }
    public static let saveAt = 15, stopAt = 5
    public static func battery(percent: Int?, charging: Bool) -> Battery {
        if charging { return .ok }
        guard let p = percent, p >= 0 else { return .ok }
        return p <= stopAt ? .stop : p <= saveAt ? .save : .ok
    }
}

/// A saved place: the hotel, the airport, a safe meeting point. Same fields as Android's pin, so a backup moves between the two.
public struct Pin: Codable, Equatable, Identifiable {
    public var id: Int64
    public var name: String, note: String
    public var lat: Double, lon: Double
    public var home: Bool
    /// hotel, airport, safe, parking or other
    public var kind: String
    public init(id: Int64 = 0, name: String, lat: Double, lon: Double, note: String = "", home: Bool = false, kind: String = "other") {
        self.id = id; self.name = name; self.lat = lat; self.lon = lon; self.note = note; self.home = home; self.kind = kind
    }
    public var at: LatLon { LatLon(lat, lon) }
    public var safePlace: SafePlace { SafePlace(name: name, kind: kind, at: at, primary: home) }
}

public enum FreeSpace {
    /// True when `free` covers `needed` plus a safety margin (the phone needs room to work).
    public static func enough(free: Int64, needed: Int64, margin: Int64 = 50 * 1024 * 1024) -> Bool { free >= needed + margin }
}

/// Deciding whether, and how, an offline map area may be saved. Follows the free map provider's rules: started by the user, under 3,000 tiles and 50 MB.
public enum OfflinePlan {
    public enum Decision: Equatable {
        case go(maxZoom: Int, tiles: Int64, message: String)
        case refuse(String)
    }

    public static func decide(west: Double, south: Double, east: Double, north: Double, name: String, freeBytes: Int64) -> Decision {
        guard let z = MapMath.bestMaxZoom(west: west, south: south, east: east, north: north) else { return .refuse("That area is too large. Zoom in on one city or district and try again.") }
        let tiles = MapMath.tileCount(west: west, south: south, east: east, north: north, minZoom: MapMath.minZoom, maxZoom: z)
        if !FreeSpace.enough(free: freeBytes, needed: MapMath.maxBytes) { return .refuse("Not enough free storage to save a map area (it can use up to 50 MB plus room to work). Free some space and try again.") }
        return .go(maxZoom: z, tiles: tiles, message: "Saving \"\(name)\" up to detail level \(z) (about \(tiles) map tiles)…")
    }

    /// True when a download has gone past the 50 MB rule and must be stopped and thrown away.
    public static func overLimit(bytes: Int64) -> Bool { bytes > MapMath.maxBytes }

    public static func progressText(name: String, completed: Int64, expected: Int64, bytes: Int64, complete: Bool) -> String {
        if complete { return "Saved \"\(name)\" (\(MapMath.mb(bytes)))." }
        let pct = expected > 0 ? completed * 100 / expected : 0
        return "Downloading \"\(name)\": \(pct)%  (\(MapMath.mb(bytes)))"
    }
}
