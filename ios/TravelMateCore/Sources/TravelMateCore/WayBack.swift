import Foundation

// Swift port of logic/WayBack.kt: when the phone is OFFLINE and far from the saved hotel, the app offers the offline map with a line to the hotel,
// the distance, an arrow and the trail of where you came from. Pure rules only. GPS needs no internet; the position never leaves the phone.

public enum WayBack {
    /// The choices in Settings, in km. 0 = off.
    public static let choices = [0, 2, 5, 10, 30]
    public static let defaultKm = 5
    /// Back within this distance of the hotel = arrived, the watching stops.
    public static let arrivedM = 300.0
    /// A position older than this is not trusted to say "you are far away".
    public static let maxFixAgeMs: Int64 = 30 * 60_000
    /// An alert dismissed with "Later" stays quiet this long.
    public static let quietMs: Int64 = 60 * 60_000

    public static func label(_ km: Int) -> String { km <= 0 ? "Off" : "\(km) km" }
    public static func valid(_ km: Int) -> Bool { choices.contains(km) }

    public struct Check: Equatable { public let distanceM: Double; public let alert, arrived: Bool; public let reason: String }

    /// Should the calm "way back" offer show now? Only when the phone is offline, the switch is on, a hotel with a position is saved, the position is
    /// recent and clearly beyond the chosen distance (the position error is added to the distance so a rough fix cannot cause a false alarm).
    public static func check(online: Bool, thresholdKm: Int, hotel: LatLon?, here: LatLon?, accuracyM: Double?, fixAgeMs: Int64, quietUntilMs: Int64 = 0, nowMs: Int64 = 0) -> Check {
        if thresholdKm <= 0 { return Check(distanceM: 0, alert: false, arrived: false, reason: "off") }
        guard let hotel = hotel else { return Check(distanceM: 0, alert: false, arrived: false, reason: "no hotel") }
        guard let here = here else { return Check(distanceM: 0, alert: false, arrived: false, reason: "no position") }
        let d = Nav.distanceM(here, hotel)
        let arrived = d <= arrivedM
        if fixAgeMs > maxFixAgeMs { return Check(distanceM: d, alert: false, arrived: arrived, reason: "old position") }
        if online { return Check(distanceM: d, alert: false, arrived: arrived, reason: "online") }
        if nowMs < quietUntilMs { return Check(distanceM: d, alert: false, arrived: arrived, reason: "later") }
        let margin = min(max(accuracyM ?? 0, 0), 500)
        let far = d - margin > Double(thresholdKm) * 1000.0
        return Check(distanceM: d, alert: far, arrived: arrived, reason: far ? "far and offline" : "near")
    }

    /// The line shown once the phone is unlocked.
    public static func bannerText(_ distanceM: Double) -> String { "You are \(distanceText(distanceM)) from your hotel. Open the way back" }

    public static func distanceText(_ m: Double) -> String {
        if m < 1000 { return "\(Int((m / 10.0 + 0.5).rounded(.down)) * 10) m" }
        if m < 10_000 { return JFormat.fixed(m / 1000.0, 1) + " km" }
        return "\(Int((m / 1000.0 + 0.5).rounded(.down))) km"
    }

    /// The sentence on the Way back screen about the map, honest about what is saved.
    public static func coverageText(hereCovered: Bool, hotelCovered: Bool, online: Bool) -> String {
        if hereCovered && hotelCovered { return "Map saved on this phone." }
        if online { return "Part of this map is not saved, so it loads from the internet while you are online." }
        if hotelCovered { return "No map is saved where you are now, so the map around you is blank. The arrow, distance and your trail still work." }
        return "No map is saved for this area. Get ready for this trip saves one while you have Wi-Fi. The arrow, distance and your trail still work."
    }

    /// The camera box [south, west, north, east] that shows both points with a margin, or just the hotel when the position is unknown.
    public static func fitBox(hotel: LatLon, here: LatLon?, marginFraction: Double = 0.25) -> [Double] {
        guard let here = here else { return [hotel.lat - 0.01, hotel.lon - 0.01, hotel.lat + 0.01, hotel.lon + 0.01] }
        var s = min(hotel.lat, here.lat), n = max(hotel.lat, here.lat)
        var w = min(hotel.lon, here.lon), e = max(hotel.lon, here.lon)
        let minSpan = 0.004
        if n - s < minSpan { let c = (n + s) / 2; s = c - minSpan / 2; n = c + minSpan / 2 }
        if e - w < minSpan { let c = (e + w) / 2; w = c - minSpan / 2; e = c + minSpan / 2 }
        let dLat = (n - s) * marginFraction, dLon = (e - w) * marginFraction
        return [s - dLat, w - dLon, n + dLat, e + dLon]
    }

    /// True when a box [south, west, north, east] covers the point.
    public static func inside(_ box: [Double], lat: Double, lon: Double) -> Bool { box.count == 4 && lat >= box[0] && lat <= box[2] && lon >= box[1] && lon <= box[3] }
    public static func covers(_ boxes: [[Double]], _ p: LatLon) -> Bool { boxes.contains { inside($0, lat: p.lat, lon: p.lon) } }

    /// Drawing without a map: projects points around `centre` into a square of `size` units (x right, y down, north up). Flat local scale.
    public static func project(_ points: [LatLon], centre: LatLon, metersPerUnit: Double, size: Double) -> [(Double, Double)] {
        let kLat = 111_320.0
        let kLon = 111_320.0 * cos(min(max(centre.lat, -80), 80) * Double.pi / 180)
        return points.map { p in (size / 2 + (p.lon - centre.lon) * kLon / metersPerUnit, size / 2 - (p.lat - centre.lat) * kLat / metersPerUnit) }
    }

    /// Metres per drawing unit that fits every point inside the square with a margin.
    public static func scaleFor(_ points: [LatLon], centre: LatLon, size: Double) -> Double {
        let kLat = 111_320.0
        let kLon = 111_320.0 * cos(min(max(centre.lat, -80), 80) * Double.pi / 180)
        let far = points.map { max(abs($0.lat - centre.lat) * kLat, abs($0.lon - centre.lon) * kLon) }.max() ?? 100.0
        return max(far, 50.0) * 2 * 1.2 / size
    }

    /// Thins a long trail to at most `max` points (keeps first and last) so drawing stays fast.
    public static func thin(_ trail: [LatLon], max m: Int = 300) -> [LatLon] {
        if trail.count <= m || m < 2 { return trail }
        let step = Double(trail.count - 1) / Double(m - 1)
        return (0..<m).map { trail[min(Int((Double($0) * step + 0.5).rounded(.down)), trail.count - 1)] }
    }

    public static let straightLineNote = "The line is straight, as the crow flies. Roads may differ, so follow real roads and your trail."
}
