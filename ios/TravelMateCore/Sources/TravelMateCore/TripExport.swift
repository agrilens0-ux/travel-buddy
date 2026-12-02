import Foundation

// Swift port of logic/TripExport.kt: one trip as text, PDF sections, a calendar file and the trip-file format (docs/TRIPS.md). Pure.

/// What goes in a shared text. The traveller picks; nothing is sent anywhere by the app itself.
public enum ShareField: CaseIterable {
    case summary, travellers, hotel, plan, notes
    public var label: String {
        switch self { case .summary: return "Name, dates and cities"; case .travellers: return "Travellers"; case .hotel: return "Hotel"; case .plan: return "Plan, day by day"; case .notes: return "Notes" }
    }
}

public enum TripExport {
    static let dayNames = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"]
    static let monthShort = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]

    /// "Thu 10 Dec 2026" (English, like Android's Locale.ENGLISH pattern "EEE d MMM yyyy").
    public static func dateText(_ d: Int64?) -> String {
        guard let d = d else { return "" }
        let c = ExpiryLogic.civil(fromEpochDay: d)
        let dow = Int(((d % 7) + 11) % 7)            // 1970-01-01 was a Thursday (index 4)
        return "\(dayNames[dow]) \(c.day) \(monthShort[c.month - 1]) \(c.year)"
    }

    public static func datesLine(_ t: Trip) -> String {
        if t.hasDates { return "\(dateText(t.startDay)) to \(dateText(t.endDay)) (\(t.dayCount) day\(t.dayCount == 1 ? "" : "s"))" }
        if t.dayCount > 0 { return "\(t.dayCount) days, dates not set" }
        return "Dates not set"
    }

    public static func clock(_ ms: Int64, _ zone: TimeZone) -> String {
        var cal = Calendar(identifier: .gregorian); cal.timeZone = zone
        let c = cal.dateComponents([.hour, .minute], from: Date(timeIntervalSince1970: Double(ms) / 1000))
        return String(format: "%02d:%02d", c.hour ?? 0, c.minute ?? 0)
    }

    static func planLines(_ t: Trip, _ events: [PlanEvent]) -> [(String, [String])] {
        let zone = t.zone
        var order: [Int64] = []; var by: [Int64: [PlanEvent]] = [:]
        for e in events.sorted(by: { $0.timeMillis < $1.timeMillis }) {
            let d = TripMath.dayOf(e.timeMillis, zone: zone)
            if by[d] == nil { order.append(d) }
            by[d, default: []].append(e)
        }
        return order.map { d in
            let n = t.hasDates ? " (day \(d - t.startDay! + 1))" : ""
            return (dateText(d) + n, by[d]!.map { e in
                "\(clock(e.timeMillis, zone))  \(e.title)" + (e.placeName.flatMap { $0.trimmingCharacters(in: .whitespaces).isEmpty ? nil : " (\($0))" } ?? "")
            })
        }
    }

    /// Plain text to paste in a message. Only the chosen fields are included. Never contains document numbers or expenses.
    public static func shareText(_ t: Trip, _ events: [PlanEvent], hotel: Pin?, fields: Set<ShareField>) -> String {
        var s = t.name
        if fields.contains(.summary) {
            s += "\n" + datesLine(t)
            if !t.cities.isEmpty { s += "\n" + t.cities.joined(separator: " - ") }
        }
        if fields.contains(.travellers) && !t.travellers.isEmpty { s += "\nTravellers: " + t.travellers.joined(separator: ", ") }
        if fields.contains(.hotel), let h = hotel {
            s += "\nHotel: " + h.name
            if let first = h.note.components(separatedBy: "\n").first(where: { !$0.trimmingCharacters(in: .whitespaces).isEmpty }) { s += ", " + first }
        }
        if fields.contains(.plan) {
            let plan = planLines(t, events)
            if !plan.isEmpty { s += "\n\nPlan"; for (d, ls) in plan { s += "\n" + d; for l in ls { s += "\n  " + l } } }
        }
        if fields.contains(.notes) && !t.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += "\n\nNotes: " + t.notes.trimmingCharacters(in: .whitespacesAndNewlines) }
        s += "\n\nMade with Travel Buddy"
        return s
    }

    /// The pages of the PDF.
    public static func pdfSections(_ t: Trip, _ events: [PlanEvent], hotel: Pin?) -> [TripSheet.Section] {
        var out: [TripSheet.Section] = []
        var head = [datesLine(t)]
        if !t.cities.isEmpty { head.append("Cities: " + t.cities.joined(separator: ", ")) }
        if !t.country.isEmpty { head.append("Country: " + t.country.uppercased()) }
        head.append("Purpose: " + t.purpose.label)
        head.append(t.travellers.isEmpty ? "Travellers: \(t.adults) adult\(t.adults == 1 ? "" : "s")" + (t.children > 0 ? ", \(t.children) children" : "") : "Travellers: " + t.travellers.joined(separator: ", "))
        out.append(TripSheet.Section(title: "Trip", lines: head))
        if let h = hotel { out.append(TripSheet.Section(title: "Hotel", lines: [h.name] + (h.note.trimmingCharacters(in: .whitespaces).isEmpty ? [] : [h.note]))) }
        for (d, ls) in planLines(t, events) { out.append(TripSheet.Section(title: d, lines: ls)) }
        if !t.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { out.append(TripSheet.Section(title: "Notes", lines: t.notes.components(separatedBy: "\n"))) }
        return out
    }

    public static func ics(_ events: [PlanEvent], now: Int64) -> String { Ics.build(events, now: now) }

    /// The trip in the existing trip-file format, or nil when the trip has no dates (the format needs them) or is longer than 60 days.
    public static func tripFileJson(_ t: Trip, _ events: [PlanEvent], hotel: Pin?) -> String? {
        guard t.hasDates, t.dayCount <= TripFile.maxDays else { return nil }
        let zone = t.zone
        var byDay: [Int64: [PlanEvent]] = [:]
        for e in events { byDay[TripMath.dayOf(e.timeMillis, zone: zone), default: []].append(e) }
        var days: [[String: Any]] = []
        for d in TripMath.dayList(t) {
            var items: [[String: Any]] = []
            for e in (byDay[d.date!] ?? []).sorted(by: { $0.timeMillis < $1.timeMillis }).prefix(TripFile.maxItemsPerDay) {
                var o: [String: Any] = ["time": clock(e.timeMillis, zone), "kind": "ACTIVITY", "title": e.title.isEmpty ? "Plan item" : e.title]
                if let p = e.placeName, !p.trimmingCharacters(in: .whitespaces).isEmpty { o["place"] = p }
                if let la = e.lat, let lo = e.lon { o["lat"] = la; o["lon"] = lo }
                if !e.notes.trimmingCharacters(in: .whitespaces).isEmpty { o["notes"] = e.notes }
                items.append(o)
            }
            days.append(["date": ExpiryLogic.format(d.date!), "title": "Day \(d.number)", "items": items])
        }
        var o: [String: Any] = ["v": 1, "id": String((t.fileId ?? "TRIP-" + t.id).prefix(64)), "title": t.name, "startDay": ExpiryLogic.format(t.startDay!), "endDay": ExpiryLogic.format(t.endDay!),
                                "tz": zone.identifier, "travellers": t.travellers, "notes": t.notes, "days": days]
        if let h = hotel {
            var ho: [String: Any] = ["name": h.name, "lat": h.lat, "lon": h.lon]
            if !h.note.trimmingCharacters(in: .whitespaces).isEmpty { ho["notes"] = h.note }
            o["hotel"] = ho
        }
        guard let d = try? JSONSerialization.data(withJSONObject: o, options: [.prettyPrinted, .sortedKeys]) else { return nil }
        return String(data: d, encoding: .utf8)
    }

    /// A file name safe on every phone: "Vietnam trip" gives "Vietnam-trip".
    public static func fileStem(_ t: Trip) -> String {
        let r = t.name.replacingOccurrences(of: "[^A-Za-z0-9]+", with: "-", options: .regularExpression).trimmingCharacters(in: CharacterSet(charactersIn: "-"))
        let s = String(r.prefix(40)); return s.isEmpty ? "trip" : s
    }
}
