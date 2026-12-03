import Foundation

/// Swift port of compare/parsers/FlightParsers.kt: flight page text (lines) -> rows. Same patterns, same order of checks. When a site changes its
/// page: record the page text as a new fixture first, then fix (the Android test resources are shared with the Swift tests).
public enum FlightParsers {
    public static let GOOGLE = "Google Flights", SKIPLAGGED = "Skiplagged", BOOKING = "Booking.com Flights", HAPPY = "HappyFares", TRIP = "Trip.com", CLEARTRIP = "Cleartrip", EDREAMS = "eDreams"

    private static let gTime = CRx(#"^\d{1,2}:\d{2} ?[AP]M(\+\d)?$"#), gIata = CRx(#"^[A-Z]{3}$"#), gPrice = CRx(#"^₹\s?\d[\d,]*$"#)
    private static let gDetail = CRx(#"^(Nonstop|\d+ stops?)(\d+ hr)?(?: ?(\d+ min))?(.*)$"#)
    private static let notAnAirline = CRx(#"AM|PM|\bhr\b|\bmin\b|stop|\bkg\b|CO2|emission|Separate|Avoids|trees|layover"#, ci: true)
    private static let letters3 = CRx(#"[A-Za-z]{3,}"#)

    /// Google Flights result list. A row: `6:00 AM | BOM | 8:10 AM | DEL | ₹6,584 | Nonstop2 hr 10 minIndiGo | -17% emissions`.
    public static func googleFlights(_ lines: [String]) -> [FlightRow] {
        var out: [FlightRow] = []
        var i = 0
        while i < lines.count - 5 {
            if gTime.matches(lines[i]) && gIata.matches(lines[i + 1]) && gTime.matches(lines[i + 2]) && gIata.matches(lines[i + 3]) {
                let dep = lines[i], arr = lines[i + 2]
                var price = ""; var detail: [String]? = nil; var detailAt = -1
                var j = i + 4
                while j < min(lines.count, i + 12) {
                    let l = lines[j]
                    if gTime.matches(l) && j + 1 < lines.count && gIata.matches(lines[j + 1]) { break }
                    if price.isEmpty && gPrice.matches(l) { price = l }
                    else if detail == nil, let m = gDetail.find(l) { detail = m; detailAt = j }
                    if !price.isEmpty && detail != nil { break }
                    j += 1
                }
                if !price.isEmpty, let d = detail {
                    let rest = d[4].trimmed
                    let airline = cleanGoogleAirline((rest.isEmpty ? (lines.at(detailAt + 1) ?? "") : rest).trimmed)
                    let dur = (d[2] + (d[3].trimmed.isEmpty ? "" : " " + d[3])).trimmed
                    if letters3.has(airline) && !notAnAirline.has(airline) {
                        out.append(FlightRow(site: GOOGLE, airline: airline, depart: dep, arrive: arr, duration: dur, stops: d[1] == "Nonstop" ? "Nonstop" : d[1],
                                             price: price.replacingOccurrences(of: " ", with: ""), priceNum: CTxt.num(price)))
                    }
                }
                i += 4
            } else { i += 1 }
        }
        return out.filter { $0.priceNum > 0 }
    }

    private static let glued = CRx(#"^(.+?[a-z])(Air India Express|Air India|IndiGo|SpiceJet|Akasa Air|Vistara|Alliance Air)$"#)
    /// Google writes a code-share as two names with no space ("Air India ExpressAir India"): the first is the airline sold.
    public static func cleanGoogleAirline(_ a: String) -> String { glued.find(a)?[1] ?? a }
    /// Booking.com says "Air India, operated by Air India Express": the airline sold is the part before the comma.
    public static func cleanOperatedBy(_ a: String) -> String { a.substringBefore(", operated by").trimmed }

    private static let skSelect = CRx(#"^Select flight from ([A-Z]{3}) at (\d{1,2}:\d{2} ?[AP]M) to ([A-Z]{3}) at (\d{1,2}:\d{2} ?[AP]M)$"#)
    private static let skDur = CRx(#"^\d+h(\s?\d+\s?min)?$"#), skStops = CRx(#"^(Nonstop|\d+ Stops?)$"#, ci: true), skTime = CRx(#"^\d{1,2}:\d{2}\s?[AP]M$"#)
    private static let minWord = CRx(#"\s+min"#), wsRun = CRx(#"\s+"#)

    /// Number of "hidden city" cards (flagged "Skiplagging") left out by the last `skiplagged` call.
    public static var hiddenCityLeftOut = 0

    /// Skiplagged. Cards flagged "Skiplagging" are hidden-city tickets (the plane really goes elsewhere): they are left out, never mixed into the list.
    public static func skiplagged(_ lines: [String]) -> [FlightRow] {
        hiddenCityLeftOut = 0
        let starts = lines.indices.filter { skSelect.matches(lines[$0]) }
        if starts.isEmpty { return skiplaggedLegacy(lines) }
        var out: [FlightRow] = []
        var hidden = 0
        for (n, s) in starts.enumerated() {
            let e = n + 1 < starts.count ? starts[n + 1] : lines.count
            let m = skSelect.find(lines[s])!
            let full = Array(lines[(s + 1)..<e])
            guard let priceIdx = full.firstIndex(where: { CTxt.isRupee($0) }), priceIdx >= 1 else { continue }
            let block = Array(full[0...priceIdx])
            if block.contains("Skiplagging") { hidden += 1; continue }
            let stops = block.first(where: { skStops.matches($0) }) ?? ""
            let dur = block.first(where: { skDur.matches($0) }) ?? ""
            let airline = block[priceIdx - 1]
            if stops.isEmpty || dur.isEmpty { continue }
            if skTime.matches(airline) || skDur.matches(airline) || skStops.matches(airline) || airline == "Select" { continue }
            let price = block[priceIdx]
            out.append(FlightRow(site: SKIPLAGGED, airline: airline, depart: m[2], arrive: m[4], duration: wsRun.replace(minWord.replace(dur, with: "m"), with: " "), stops: stops,
                                 price: price.replacingOccurrences(of: " ", with: ""), priceNum: CTxt.num(price)))
        }
        hiddenCityLeftOut = hidden
        return out
    }

    private static let skChoose = CRx(#"^Choose (departing|returning) flight"#, ci: true)
    private static func skiplaggedLegacy(_ lines: [String]) -> [FlightRow] {
        var out: [FlightRow] = []
        var prev = lines.firstIndex(where: { skChoose.has($0) }) ?? -1
        var s = prev + 1
        while s < lines.count {
            if lines[s] != "Select" { s += 1; continue }
            let price = lines.at(s - 1) ?? "", duration = lines.at(s - 2) ?? "", stops = lines.at(s - 3) ?? ""
            let airline = lines.at(s + 1)
            let times = lines[min(max(prev + 1, 0), s)..<s].filter { skTime.matches($0) }
            prev = s + 1
            if CTxt.isRupee(price), let a = airline, !skTime.matches(a), a != "Select" {
                out.append(FlightRow(site: SKIPLAGGED, airline: a, depart: times.at(0) ?? "", arrive: times.at(1) ?? "", duration: wsRun.replace(minWord.replace(duration, with: "m"), with: " "), stops: stops,
                                     price: price.replacingOccurrences(of: " ", with: ""), priceNum: CTxt.num(price)))
            }
            s += 1
        }
        return out
    }

    private static let bkOption = CRx(#"^Flight option \d+ of \d+$"#), bkTime = CRx(#"^\d{1,2}:\d{2} ?[AP]M$"#), bkDate = CRx(#"^[A-Z][a-z]{2} \d{1,2}$"#)
    private static let bkPrice = CRx(#"^INR\s?(\d[\d,]*)$"#), bkStops = CRx(#"^(Direct|\d+ stops?)$"#, ci: true), bkDur = CRx(#"^\d+h(\s?\d+m)?$"#)
    private static let bkFare = CRx(#"^(Saver|Standard|Flex|Basic|Light|Economy|Classic|Value|Comfort|Flexible)( .*)?$"#, ci: true)

    /// Booking.com Flights: `Flight option 2 of 15 | ... | 6:00 AM | BOM | · | Dec 17 | Direct | 2h 10m | 2 hours 10 minutes | 8:10 AM | DEL | · | Dec 17 | IndiGo | Saver | INR6,940 | View details`.
    public static func bookingFlights(_ lines: [String]) -> [FlightRow] {
        let starts = lines.indices.filter { bkOption.matches(lines[$0]) }
        var out: [FlightRow] = []
        for (n, s) in starts.enumerated() {
            let e = n + 1 < starts.count ? starts[n + 1] : lines.count
            let block = Array(lines[(s + 1)..<e])
            guard let priceIdx = block.firstIndex(where: { bkPrice.matches($0) }) else { continue }
            let times = block.filter { bkTime.matches($0) }
            if times.count < 2 { continue }
            let arrIdx = block.firstIndex(of: times[1]) ?? -1
            var airline = ""
            var k = arrIdx + 1
            while k < priceIdx {
                let l = block[k]
                if !l.trimmed.isEmpty && l != "·" && !bkDate.matches(l) && !bkFare.matches(l) && !bkTime.matches(l) && !gIata.matches(l) && letters3.has(l) { airline = cleanOperatedBy(l); break }
                k += 1
            }
            if airline.trimmed.isEmpty { continue }
            let stops = block.first(where: { bkStops.matches($0) }) ?? ""
            let dur = block.first(where: { bkDur.matches($0) }) ?? ""
            let amount = bkPrice.find(block[priceIdx])![1]
            out.append(FlightRow(site: BOOKING, airline: airline, depart: times[0], arrive: times[1], duration: dur, stops: stops.caseInsensitiveCompare("Direct") == .orderedSame ? "Non-stop" : stops,
                                 price: "INR" + amount, priceNum: CTxt.num(amount)))
        }
        return out
    }

    private static let hfCode = CRx(#"^[A-Z0-9]{2}-\d{1,4}$"#), hfTime = CRx(#"^\d{2}:\d{2}$"#), hfDur = CRx(#"^(\d+)h\s?:\s?(\d+)m$"#)
    private static let hfStops = CRx(#"^(Non-?stop|\d+ (Stops?|changes?))$"#, ci: true), changeRx = CRx("change", ci: true)

    /// HappyFares (domestic India). A card: `Air India | AI-2928 | 06:30 | BOM (T: 2) | 02h : 15m | 08:45 | DEL (T: 3) | Non-stop | Airbus A320neo | ₹7,427 | ₹7,227 | Lock this fare | ₹200 instant off`.
    public static func happyFares(_ lines: [String]) -> [FlightRow] {
        let codes = lines.indices.filter { i in i > 0 && hfCode.matches(lines[i]) && (1...3).contains(where: { k in hfTime.matches(lines.at(i + k) ?? "") }) }
        var out: [FlightRow] = []
        for (n, c) in codes.enumerated() {
            let e = n + 1 < codes.count ? codes[n + 1] - 1 : lines.count
            let block = Array(lines[(c + 1)..<max(c + 1, e)])
            let times = block.filter { hfTime.matches($0) }
            let dm = block.compactMap { hfDur.find($0) }.first
            let stops = block.first(where: { hfStops.matches($0) }) ?? ""
            let prices = Array(block.filter { CTxt.isRupee($0) }.prefix(2))
            if prices.isEmpty || times.count < 2 { continue }
            let charged = prices.count == 2 && CTxt.num(prices[1]) < CTxt.num(prices[0]) ? prices[1] : prices[0]
            let dur = dm.map { "\(Int($0[1]) ?? 0)h \($0[2])m" } ?? ""
            out.append(FlightRow(site: HAPPY, airline: lines[c - 1], depart: times[0], arrive: times[1], duration: dur,
                                 stops: stops.caseInsensitiveCompare("Nonstop") == .orderedSame ? "Non-stop" : changeRx.replace(stops, with: "stop"),
                                 price: charged.replacingOccurrences(of: " ", with: ""), priceNum: CTxt.num(charged)))
        }
        return CTxt.uniqueBy(out) { "\($0.airline)|\($0.depart)|\($0.priceNum)" }
    }

    private static let trTime = CRx(#"^\d{1,2}:\d{2}$"#), trDur = CRx(#"^\d+h(\s?\d+m)?$"#)
    private static let trSkip = CRx(#"^(Discounted fare|Included|Carry-on|Checked|Direct|Select|Student|International Student|Youth|Senior|Country|Group|Trip\.com|Sign in|Continue|More Options|By signing|Submit|Airbus|Boeing|ATR|Embraer|Bombardier|-?\d+%|\+\d$|Free|Not included|\d+ (kg|pcs)|Download|Get the|Get our|Scan |Install|Open in|Offer|Coupon|Save |Book |Price|Flight details|Baggage|Refund|Show |Hide |View |Details)"#, ci: true)
    private static let tripOffers = CRx(#"^Trip\.com offers"#), cabin = CRx(#"^(Business|Economy|Premium|First)\b"#, ci: false)
    private static let layoverRx = CRx(#"^\d+[hm].*\sin\s"#), explicitStops = CRx(#"^(non-?stop|direct|\d+ stops?)$"#, ci: true)

    /// Trip.com as the phone shows it: `06:00 | 2h 10m | 08:10 | BOM T2 | DEL T1 | ₹ 7,469 | ₹ 7,657 | IndiGo | Airbus A321neo`. The lower of the two prices is taken.
    public static func tripCom(_ lines: [String]) -> [FlightRow] {
        let starts = lines.indices.filter { $0 + 2 < lines.count && trTime.matches(lines[$0]) && trDur.matches(lines[$0 + 1]) && trTime.matches(lines[$0 + 2]) }
        var out: [FlightRow] = []
        for (n, s) in starts.enumerated() {
            let e = n + 1 < starts.count ? starts[n + 1] : lines.count
            let block = Array(lines[s..<e])
            let prices = block.filter { CTxt.isRupee($0) }.map { CTxt.num($0) }
            if prices.isEmpty { continue }
            let lastPrice = block.lastIndex(where: { CTxt.isRupee($0) }) ?? -1
            var airline = ""
            var k = lastPrice + 1
            while k < block.count {
                let l = block[k]
                if tripOffers.has(l) { break }
                if trSkip.has(l) || l.contains("₹") || l == "-" || cabin.has(l) { k += 1; continue }
                if letters3.has(l) && l.count < 45 { airline = l; break }
                k += 1
            }
            if airline.trimmed.isEmpty { continue }
            let layovers = block.filter { layoverRx.has($0) }.count
            let explicit = block.first(where: { explicitStops.matches($0) })
            let stops = explicit ?? (layovers == 0 ? "Non-stop" : "\(layovers) \(layovers == 1 ? "stop" : "stops")")
            let low = prices.min()!
            out.append(FlightRow(site: TRIP, airline: airline, depart: block[0], arrive: block[2], duration: block[1], stops: stops, price: CTxt.rupees(low), priceNum: low))
        }
        return CTxt.uniqueBy(out) { "\($0.airline)|\($0.depart)|\($0.arrive)|\($0.priceNum)" }
    }

    private static let edTime = CRx(#"^\d{1,2}:\d{2}$"#), edDur = CRx(#"^(\d+h)?\s?(\d+')?$"#), edPlace = CRx(#"^.+\(([A-Z]{3})\)$"#), edStops = CRx(#"^(Direct|\d+ stops?)$"#, ci: true)

    /// eDreams. A card: `DEPARTURE | · Akasa Air | 18:35 | 2h 25' | Direct | 21:00 | Mumbai (BOM) | Delhi (DEL) | Hand luggage | ... | ₹8,853 | Per passenger | Select`.
    /// Cards of nearby airports are dropped: only the airport pair most cards have is kept.
    public static func eDreams(_ lines: [String]) -> [FlightRow] {
        let starts = lines.indices.filter { lines[$0].hasPrefix("· ") && $0 + 5 < lines.count && edTime.matches(lines[$0 + 1]) }
        var cards: [(row: FlightRow, route: String)] = []
        for (n, s) in starts.enumerated() {
            let e = n + 1 < starts.count ? starts[n + 1] : lines.count
            let b = Array(lines[s..<e])
            let dur = b.at(2) ?? "", stops = b.at(3) ?? ""
            if dur.isEmpty || !edDur.matches(dur) || !edStops.matches(stops) || !edTime.matches(b.at(4) ?? "") { continue }
            guard let from = edPlace.find(b.at(5) ?? "")?[1], let to = edPlace.find(b.at(6) ?? "")?[1] else { continue }
            guard let priceAt = b.firstIndex(where: { CTxt.isRupee($0) }) else { continue }
            let airline = String(b[0].dropFirst(2)).trimmed
            if airline.isEmpty { continue }
            let price = b[priceAt]
            cards.append((FlightRow(site: EDREAMS, airline: airline, depart: b[1], arrive: b[4], duration: dur.replacingOccurrences(of: "'", with: "m").trimmed,
                                    stops: stops.caseInsensitiveCompare("Direct") == .orderedSame ? "Non-stop" : stops, price: price.replacingOccurrences(of: " ", with: ""), priceNum: CTxt.num(price)), "\(from)-\(to)"))
        }
        var order: [String] = []; var counts: [String: Int] = [:]
        for c in cards { if counts[c.route] == nil { order.append(c.route) }; counts[c.route, default: 0] += 1 }
        var main: String? = nil
        for r in order where main == nil || counts[r]! > counts[main!]! { main = r }
        guard let m = main else { return [] }
        return CTxt.uniqueBy(cards.filter { $0.route == m }.map { $0.row }) { "\($0.airline)|\($0.depart)|\($0.arrive)|\($0.priceNum)" }
    }

    private static let ctCode = CRx(#"^[A-Z0-9]{2}[ -]\d{1,4}$"#), ctTime = CRx(#"^\d{2}:\d{2}$"#), ctDur = CRx(#"^\d+h( \d+m)?$"#), ctStops = CRx(#"^(Non[ -]?stop|\d+ Stops?)$"#, ci: true)
    private static let placeCode = CRx(#"\([A-Z]{3}\)$"#)

    /// Cleartrip. Two layouts were seen: (A) `SpiceJet | SG 613 | 22:30 | Mumbai | 2h 20m | Non stop | 00:50 | 18 Dec | New Delhi | ₹6,911 | Book` and (B) `Air India Express | IX-1464 | 05:30 | 2h 5m | Non-stop | 07:35 | ₹7,213 | Book`.
    public static func cleartrip(_ lines: [String]) -> [FlightRow] {
        let starts = lines.indices.filter { $0 > 0 && ctCode.matches(lines[$0]) && ctTime.matches(lines.at($0 + 1) ?? "") }
        var out: [FlightRow] = []
        for (n, s) in starts.enumerated() {
            let e = n + 1 < starts.count ? starts[n + 1] - 1 : lines.count
            let b = Array(lines[(s + 1)..<max(s + 1, e)])
            if lines[max(0, s - 6)..<s].contains(where: { $0.range(of: "nearby airport", options: .caseInsensitive) != nil }) { continue }
            guard let priceAt = b.firstIndex(where: { CTxt.isRupee($0) }), priceAt >= 3 else { continue }
            let card = Array(b[0..<priceAt])
            if card.contains(where: { placeCode.has($0) }) { continue }
            let times = card.filter { ctTime.matches($0) }
            guard let dur = card.first(where: { ctDur.matches($0) }), let stops = card.first(where: { ctStops.matches($0) }), times.count >= 2 else { continue }
            let airline = lines[s - 1]
            if airline.trimmed.isEmpty || ctTime.matches(airline) || airline == "Book" || airline.range(of: "nearby airport", options: .caseInsensitive) != nil || airline.hasPrefix("Partial") { continue }
            let st = stops.lowercased().hasPrefix("non") ? "Non-stop" : stops.replacingOccurrences(of: "Stops", with: "stops").replacingOccurrences(of: "Stop", with: "stop")
            out.append(FlightRow(site: CLEARTRIP, airline: airline, depart: times[0], arrive: times[1], duration: dur, stops: st, price: b[priceAt].replacingOccurrences(of: " ", with: ""), priceNum: CTxt.num(b[priceAt])))
        }
        return CTxt.uniqueBy(out) { "\($0.airline)|\($0.depart)|\($0.arrive)|\($0.priceNum)" }
    }

    /// A card of the COMPARE reference layout (kind "trip"): the card ends at its `Select` line; used by the shared fixture.
    public struct TripCard: Equatable { public let airline, depart, arrive, duration, stops: String; public let priceNum: Int; public let prices: [Int] }

    public static func tripCardsReference(_ lines: [String]) -> [TripCard] {
        var cards: [TripCard] = []
        var prev = -1
        for (e, l) in lines.enumerated() {
            if l != "Select" { continue }
            let block = Array(lines[(prev + 1)..<e])
            prev = e
            let times = block.enumerated().filter { trTime.matches($0.element) }
            if times.count < 2 { continue }
            let t = times[0].offset
            let duration = block.first(where: { trDur.matches($0) }) ?? ""
            var stops = block.first(where: { explicitStops.matches($0) }) ?? ""
            if stops.isEmpty {
                let n = block.filter { layoverRx.has($0) }.count
                stops = n == 0 ? "Non-stop" : "\(n) \(n == 1 ? "stop" : "stops")"
            }
            guard let airline = block.at(t - 1) else { continue }
            let prices = block[t...].filter { CTxt.isRupee($0) }.map { CTxt.num($0) }
            if airline.trimmed.isEmpty || prices.isEmpty { continue }
            cards.append(TripCard(airline: airline.trimmed, depart: times[0].element, arrive: times[1].element, duration: duration, stops: stops, priceNum: prices[0], prices: prices))
        }
        return cards
    }

    private static let months: [String: Int] = ["Jan": 0, "Feb": 1, "Mar": 2, "Apr": 3, "May": 4, "Jun": 5, "Jul": 6, "Aug": 7, "Sep": 8, "Oct": 9, "Nov": 10, "Dec": 11]
    private static let dayRx = CRx(#"^(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun),\s(\w{3})\s(\d{1,2})$"#), anySpace = CRx(#"\s"#)

    /// The Trip.com strip of nearby days: `Wed, Dec 2` then `₹ 16,796`. Port of COMPARE parseCalendar.
    public static func tripCalendar(_ lines: [String], dep: String) -> [DayPrice] {
        let p = dep.split(separator: "-").compactMap { Int($0) }
        guard p.count >= 2 else { return [] }
        let dy = p[0], dm = p[1]
        var out: [DayPrice] = []
        if lines.count < 2 { return out }
        for i in 0..<(lines.count - 1) {
            guard let m = dayRx.find(lines[i]), let mon = months[m[1]] else { continue }
            if !CTxt.isRupee(lines[i + 1]) { continue }
            var year = dy
            if mon < dm - 1 - 6 { year += 1 } else if mon > dm - 1 + 6 { year -= 1 }
            let date = String(format: "%04d-%02d-%02d", year, mon + 1, Int(m[2]) ?? 0)
            if !out.contains(where: { $0.date == date }) { out.append(DayPrice(date: date, label: lines[i], price: anySpace.replace(lines[i + 1], with: ""), priceNum: CTxt.num(lines[i + 1]))) }
        }
        return out
    }
}
