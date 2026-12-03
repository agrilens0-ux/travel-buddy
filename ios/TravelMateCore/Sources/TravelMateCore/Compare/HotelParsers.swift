import Foundation

/// Swift port of compare/parsers/HotelParsers.kt: hotel page text (lines) -> rows (price per night, taxes included where the page shows them).
public enum HotelParsers {
    public static let OYO = "OYO", OYO_MEMBER = "OYO (member price)", FAB = "FabHotels", TREEBO = "Treebo", BOOKING = "Booking.com", AIRBNB = "Airbnb", GOOGLE_HOTELS = "Google Hotels"

    private static let rupeeNum = CRx(#"^₹\s?\d[\d,]*$"#)
    private static let ratedRx = CRx(#"^\d(\.\d)?$"#), oyoTag = CRx(#"^(OYO-Serviced|Partner|OYO Partner)$"#, ci: true), oyoTax = CRx(#"^\+\s?₹\s?([\d,]+)\s+taxes"#, ci: true), digitStart = CRx(#"^\d"#)

    /// OYO. A card ends at its `Book Now` line. The name is the line after the `OYO-Serviced` tag. Per night = price + taxes. Ratings are out of 5.
    public static func oyo(_ lines: [String]) -> [HotelRow] {
        var out: [HotelRow] = []
        var prev = -1
        for (e, l) in lines.enumerated() {
            if l != "Book Now" { continue }
            let block = Array(lines[(prev + 1)..<e])
            prev = e
            let rated = block.firstIndex(where: { ratedRx.matches($0) }) ?? -1
            let tag = block.firstIndex(where: { oyoTag.matches($0) }) ?? -1
            let name = tag >= 0 ? (block.at(tag + 1) ?? "") : (rated >= 2 ? block[rated - 2] : "")
            // the first card's block also holds the page's price slider: only amounts after the card's own tag count
            guard let priceIdx = block.enumerated().first(where: { $0.offset > max(tag, -1) && rupeeNum.matches($0.element) })?.offset, !name.trimmed.isEmpty else { continue }
            let price = CTxt.num(block[priceIdx])
            let tax = block.compactMap { oyoTax.find($0) }.first
            let perNight = price + (tax.map { CTxt.num($0[1]) } ?? 0)
            let area = tag >= 0 ? (block.at(tag + 2) ?? "") : ""
            out.append(HotelRow(site: block.contains("WIZARD MEMBER") ? OYO_MEMBER : OYO, name: name.trimmed, rating: rated >= 0 ? block[rated] : "", ratingScale: 5, price: CTxt.rupees(perNight), priceNum: perNight,
                                area: digitStart.has(area) ? "" : area))
        }
        return out
    }

    private static let fabNight = CRx(#"^\d+ nights?, \d+ guests?$"#, ci: true), fabDist = CRx(#"^•\s?[\d.]+\s?km from"#, ci: true)

    /// FabHotels. A card ends at `Select rooms`. First amount struck through (when discounted), the last one before `+` is charged, taxes follow `+`. A `Sold out!` card has no button and is not read.
    public static func fabHotels(_ lines: [String]) -> [HotelRow] {
        var out: [HotelRow] = []
        var prev = -1
        for (e, l) in lines.enumerated() {
            if l != "Select rooms" { continue }
            let block = Array(lines[(prev + 1)..<e])
            prev = e
            guard let night = block.firstIndex(where: { fabNight.matches($0) }) else { continue }
            guard let dist = block[0..<night].lastIndex(where: { fabDist.has($0) }), dist >= 2 else { continue }
            let plus = block[night...].firstIndex(of: "+") ?? -1
            let upTo = plus > 0 ? plus : block.count
            let amounts = block[(night + 1)..<upTo].filter { rupeeNum.matches($0) }.map { CTxt.num($0) }
            guard let price = amounts.last else { continue }
            let taxes = plus > 0 && rupeeNum.matches(block.at(plus + 1) ?? "") ? CTxt.num(block[plus + 1]) : 0
            let slash = block[0..<night].lastIndex(of: "/5") ?? -1
            let perNight = price + taxes
            out.append(HotelRow(site: FAB, name: block[dist - 2].trimmed, rating: slash > 0 ? block[slash - 1] : "", ratingScale: 5, price: CTxt.rupees(perNight), priceNum: perNight, area: block[dist - 1].trimmed))
        }
        return out
    }

    private static let treeStop = CRx(#"^(Hotels in .+: |Nearby Getaways$|NEARBY CITIES$|POPULAR CITIES$)"#, ci: true), treeIncl = CRx(#"^Incl\. tax for (\d+) nights?$"#, ci: true)
    private static let treeRated = CRx(#"^\d(\.\d)?\s?✭$"#), star = CRx(#"\s?✭"#)

    /// Treebo. A card (the `Incl. tax for 3 nights` line marks it). The price is the TOTAL for the stay, so it is divided by the nights.
    public static func treebo(_ allLines: [String]) -> [HotelRow] {
        var lines = allLines
        if let stop = lines.enumerated().first(where: { $0.offset > 15 && treeStop.has($0.element) })?.offset, stop > 0 { lines = Array(lines[0..<stop]) }
        var out: [HotelRow] = []
        for (e, l) in lines.enumerated() {
            guard let m = treeIncl.find(l) else { continue }
            let nights = Int(m[1]).flatMap { $0 > 0 ? $0 : nil } ?? 1
            let back = Array(lines[max(0, e - 9)..<e])
            var priceIdx = -1, ratedIdx = -1
            for (i, x) in back.enumerated() { if rupeeNum.matches(x) { priceIdx = i }; if treeRated.matches(x) { ratedIdx = i } }
            if priceIdx < 0 || ratedIdx < 2 { continue }
            let total = CTxt.num(back[priceIdx])
            let perNight = Int((Double(total) / Double(nights)).rounded(.toNearestOrAwayFromZero))
            out.append(HotelRow(site: TREEBO, name: back[ratedIdx - 2].trimmed, rating: star.replace(back[ratedIdx], with: ""), ratingScale: 5, price: CTxt.rupees(perNight), priceNum: perNight, total: total, nights: nights, area: back[ratedIdx - 1].trimmed))
        }
        return out
    }

    private static let bkScored = CRx(#"^Scored ([\d.]+)$"#), bkNights = CRx(#"^(\d+) nights?, (\d+) adults?"#), bkCur = CRx(#"Current price ₹\s?([\d,]+)"#), bkPriceLine = CRx(#"^Price ₹\s?([\d,]+)"#)
    private static let bkTax = CRx(#"^\+₹\s?([\d,]+) taxes"#), bkNew = CRx(#"^(Scored|New to)"#)

    /// Booking.com. A card ends at `See availability`. The price is for the whole stay: per night = (price + taxes) / nights.
    public static func bookingHotels(_ lines: [String]) -> [HotelRow] {
        var out: [HotelRow] = []
        var prev = -1
        for (e, l) in lines.enumerated() {
            if l != "See availability" { continue }
            let block = Array(lines[(prev + 1)..<e])
            prev = e
            guard let o = block.lastIndex(of: "Opens in new window"), o >= 1 else { continue }
            func find(_ rx: CRx) -> [String]? { block.compactMap { rx.find($0) }.first }
            let scored = find(bkScored)
            let nightsM = find(bkNights)
            let cur = find(bkCur) ?? find(bkPriceLine)
            let tax = find(bkTax)
            guard let c = cur, let nm = nightsM else { continue }
            let nights = Int(nm[1]).flatMap { $0 > 0 ? $0 : nil } ?? 1
            let total = CTxt.num(c[1]) + (tax.map { CTxt.num($0[1]) } ?? 0)
            let perNight = Int((Double(total) / Double(nights)).rounded(.toNearestOrAwayFromZero))
            let a = (block.at(o + 1) ?? "").substringBefore("Show on map").trimmed
            out.append(HotelRow(site: BOOKING, name: block[o - 1].trimmed, rating: scored?[1] ?? "", ratingScale: 10, price: CTxt.rupees(perNight), priceNum: perNight, total: total, nights: nights, area: bkNew.has(a) ? "" : a))
        }
        return out
    }

    private static let photo = CRx(#"^Photo 1 of \d+$"#), abTotal = CRx(#"^₹\s?([\d,]+) for (\d+) nights?"#), abIn = CRx(#"^.+ in .+$"#), abNot = CRx(#"rating|bedroom|bed\b|bath"#)
    private static let abRating = CRx(#"^([\d.]+) out of 5 average rating"#), abSummary = CRx(#"^(.+ in .+), ₹\s?([\d,]+)$"#)

    /// Airbnb: homes, not hotels (type "home"). The page puts a `Photo 1 of N` line at the start of every card, so the text between two of them is one card.
    public static func airbnb(_ lines: [String], nights: Int = 0) -> [HotelRow] {
        var out: [HotelRow] = []
        let marks = lines.indices.filter { photo.matches(lines[$0]) }
        var bounds: [Int] = []
        for b in [-1] + marks + [lines.count] where !bounds.contains(b) { bounds.append(b) }
        if bounds.count >= 2 {
            for b in 0..<(bounds.count - 1) {
                let lo = bounds[b] + 1, hi = bounds[b + 1]
                if lo > hi { continue }
                let block = Array(lines[lo..<hi])
                func find(_ rx: CRx) -> [String]? { block.compactMap { rx.find($0) }.first }
                guard let total = find(abTotal) else { continue }
                let rated = block.firstIndex(where: { $0.contains("out of 5 average rating") }) ?? -1
                let typeLine = block.first(where: { abIn.matches($0) && !abNot.has($0) && !$0.contains("₹") })
                let title = rated >= 0 ? (block.at(rated + 2) ?? "") : ""
                let name = (!title.trimmed.isEmpty && !digitStart.has(title) ? title : (typeLine ?? "")).trimmed
                if name.isEmpty { continue }
                let n = Int(total[2]).flatMap { $0 > 0 ? $0 : nil } ?? 1
                let perNight = Int((Double(CTxt.num(total[1])) / Double(n)).rounded(.toNearestOrAwayFromZero))
                let rating = find(abRating)
                let disp = (typeLine != nil && !title.trimmed.isEmpty && typeLine! != name) ? "\(name) (\(typeLine!))" : name
                out.append(HotelRow(site: AIRBNB, name: disp, rating: rating?[1] ?? "", ratingScale: 5, price: CTxt.rupees(perNight), priceNum: perNight, total: CTxt.num(total[1]), nights: n, type: "home",
                                    area: typeLine?.substringAfter(" in ", missing: "") ?? ""))
            }
        }
        if out.isEmpty && nights > 0 {
            for l in lines {
                guard let m = abSummary.find(l) else { continue }
                let total = CTxt.num(m[2])
                let perNight = Int((Double(total) / Double(nights)).rounded(.toNearestOrAwayFromZero))
                out.append(HotelRow(site: AIRBNB, name: m[1].trimmed, rating: "", ratingScale: 5, price: CTxt.rupees(perNight), priceNum: perNight, total: total, nights: nights, type: "home", area: m[1].substringAfter(" in ", missing: "")))
            }
        }
        return CTxt.uniqueBy(out) { "\($0.name)|\($0.priceNum)" }
    }

    private static let ghRating = CRx(#"^\d(\.\d)?$"#), ghCount = CRx(#"^\(\d[\d.,]*K?\)$"#), ghStars = CRx(#"(\d)-star hotel"#)

    /// Google Hotels (best effort). Main list card: `Falcon Resorts Goa by Dia Hotels | GREAT DEAL | ₹2,560 | 4.1 | (896) | ... | 3-star hotel | ... | View prices`.
    /// The sponsored block at the top is advertising and is not read. Only rupee amounts are ever read: a page in dollars gives no rows.
    public static func googleHotels(_ lines: [String]) -> [HotelRow] {
        var out: [HotelRow] = []
        if lines.count < 4 { return out }
        for i in 1..<(lines.count - 2) {
            if !rupeeNum.matches(lines[i]) || !ghRating.matches(lines[i + 1]) || !ghCount.matches(lines[i + 2]) { continue }
            var n = i - 1
            if lines[n] == "GREAT DEAL" && n > 0 { n -= 1 }
            let name = lines[n].trimmed
            if name.isEmpty || name == "GREAT DEAL" || name.hasPrefix("₹") { continue }
            let end = min(lines.count, i + 40)
            var j = i + 3; var view = -1
            while j < end {
                if lines[j] == "View prices" { view = j; break }
                if rupeeNum.matches(lines[j]) && j + 1 < lines.count && ghRating.matches(lines[j + 1]) { break }
                j += 1
            }
            if view < 0 { continue }
            let price = CTxt.num(lines[i])
            let stars = lines[(i + 3)..<view].compactMap { ghStars.find($0).flatMap { Int($0[1]) } }.first ?? 0
            out.append(HotelRow(site: GOOGLE_HOTELS, name: name, rating: lines[i + 1], ratingScale: 5, price: CTxt.rupees(price), priceNum: price, stars: stars))
        }
        return CTxt.uniqueBy(out) { "\($0.name)|\($0.priceNum)" }
    }
}
