import Foundation

// Swift port of the trip tools: receipts, prices, ticket reading, payment comparison, readiness, country guide, time, destination facts, weather,
// rate trends, clients, trip sheet and stays. Proven by docs/ios/tools-vectors.json (made by the Android code).

enum Lines {
    static let nl = Rx.make("\r\n|\r|\n")
    static func clean(_ raw: [String]) -> [String] { raw.flatMap { Txt.split($0, nl) }.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty } }
    static func hit(_ re: NSRegularExpression, _ s: String) -> Bool { re.firstMatch(in: s, range: NSRange(location: 0, length: (s as NSString).length)) != nil }
    static func all(_ re: NSRegularExpression, _ s: String) -> [NSTextCheckingResult] { re.matches(in: s, range: NSRange(location: 0, length: (s as NSString).length)) }
    static func g(_ m: NSTextCheckingResult, _ i: Int, _ s: String) -> String { m.range(at: i).location == NSNotFound ? "" : (s as NSString).substring(with: m.range(at: i)) }
    static func digits(_ s: String) -> Int { s.filter { Txt.isDigit($0) }.count }
}

// MARK: receipts
public enum ReceiptParser {
    public struct Result: Equatable { public let total: String?, merchant: String?, currency: String? }
    static let number = Rx.make("[0-9]{1,3}(?:[.,\\x{20}\\t\\n\\x{0B}\\x{0C}\\r][0-9]{3})+(?:[.,][0-9]{1,2})?|[0-9]+(?:[.,][0-9]{1,2})?")
    static let strong = Rx.make("grand\(Txt.ws)*total|total\(Txt.ws)*due|amount\(Txt.ws)*due|balance\(Txt.ws)*due|thanh\(Txt.ws)*to[áa]n|t[ổo]ng\(Txt.ws)*c[ộo]ng|t[ổo]ng\(Txt.ws)*ti[ềe]n", .caseInsensitive)
    static let weak = Rx.make("\\btotal\\b|\\bsum\\b|t[ổo]ng|gesamt|summe|importe|montant|\\btotale\\b|合計|合计|합계|รวม", .caseInsensitive)
    static let skip = Rx.make("sub\(Txt.ws)*total|tax|vat|change|cash|tip", .caseInsensitive)

    /// Reads "1,234.56", "1.234,56", "135.000", "12,50" and "45000" into a plain number string.
    public static func normalize(_ raw: String) -> String? {
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: " ", with: "")
        if s.isEmpty || !s.contains(where: { Txt.isDigit($0) }) { return nil }
        let u = Array(s.utf16)
        let lastDot = u.lastIndex(of: 46) ?? -1, lastComma = u.lastIndex(of: 44) ?? -1
        let dec: Int
        if lastDot >= 0 && lastComma >= 0 { dec = max(lastDot, lastComma) }
        else if lastDot >= 0 { dec = (u.count - lastDot - 1 == 3) ? -1 : lastDot }
        else if lastComma >= 0 { dec = (u.count - lastComma - 1 == 3) ? -1 : lastComma }
        else { dec = -1 }
        func strip(_ x: String) -> String { x.replacingOccurrences(of: ".", with: "").replacingOccurrences(of: ",", with: "") }
        if dec >= 0 { s = strip(String(decoding: u[0..<dec], as: UTF16.self)) + "." + String(decoding: u[(dec + 1)...], as: UTF16.self) } else { s = strip(s) }
        guard let v = Double(s), v > 0 else { return nil }
        return v.truncatingRemainder(dividingBy: 1.0) == 0.0 ? String(Int64(v)) : JFormat.fixed(v, 2)
    }

    static func numbersIn(_ line: String) -> [String] { Lines.all(number, line).map { Lines.g($0, 0, line) }.filter { Lines.digits($0) <= 12 } }

    public static func parse(_ rawLines: [String]) -> Result {
        let lines = Lines.clean(rawLines)
        func pick(_ rx: NSRegularExpression) -> String? {
            for i in lines.indices.reversed() {
                let l = lines[i]
                if !Lines.hit(rx, l) || (Lines.hit(skip, l) && !Lines.hit(strong, l)) { continue }
                guard let n = numbersIn(l).last ?? (i + 1 < lines.count ? numbersIn(lines[i + 1]).first : nil) else { continue }
                if let v = normalize(n) { return v }
            }
            return nil
        }
        var total = pick(strong) ?? pick(weak)
        if total == nil {
            var best: (String, Double)? = nil
            for n in lines.flatMap({ numbersIn($0) }).compactMap({ normalize($0) }) { if let d = Double(n), best == nil || d > best!.1 { best = (n, d) } }
            total = best?.0
        }
        let all = lines.joined(separator: " ")
        func has(_ p: String) -> Bool { Lines.hit(Rx.make(p, .caseInsensitive), all) }
        let low = all.lowercased()
        let currency: String?
        if all.contains("₫") || low.contains("đ") || low.contains("vnd") || low.contains("dong") { currency = "VND" }
        else if all.contains("€") || has("\\beur\\b") { currency = "EUR" }
        else if all.contains("£") || has("\\bgbp\\b") { currency = "GBP" }
        else if all.contains("฿") || has("\\bthb\\b|\\bbaht\\b") { currency = "THB" }
        else if all.contains("₹") || has("\\binr\\b|\\brs\\.?\\b") { currency = "INR" }
        else if all.contains("₩") { currency = "KRW" }
        else if all.contains("$") || has("\\busd\\b") { currency = "USD" }
        else { currency = nil }
        let merchant = lines.first { l in (3...40).contains(l.utf16.count) && l.contains(where: { $0.isLetter }) && !l.contains(where: { Txt.isDigit($0) }) && !Lines.hit(strong, l) && !Lines.hit(weak, l) }
        return Result(total: total, merchant: merchant, currency: currency)
    }
}

// MARK: prices in text
public enum Prices {
    public struct Converted: Equatable { public let original: Double, inHome: Double }
    static let number = Rx.make("(?<![0-9:.,])[0-9]{1,3}(?:\(Txt.ws)[0-9]{3}){2,}(?:[.,][0-9]{1,2})?(?![0-9:%])|(?<![0-9:.,])[0-9]{1,3}(?:[.,][0-9]{3})+(?:[.,][0-9]{1,2})?(?![0-9:%])|(?<![0-9:.,])[0-9]+(?:[.,][0-9]{1,2})?(?![0-9:%])")

    /// The amounts in `text`, in order. Small whole numbers (under 10) are skipped (a quantity or list number), and numbers of 10 or more digits (phone numbers).
    public static func extract(_ text: String, max: Int = 4) -> [Double] {
        var out: [Double] = []
        for m in Lines.all(number, text) {
            let raw = Lines.g(m, 0, text)
            if Lines.digits(raw) >= 10 { continue }
            guard let v = ReceiptParser.normalize(raw).flatMap({ Double($0) }) else { continue }
            if v < 10.0 && !raw.contains(".") && !raw.contains(",") { continue }
            out.append(v); if out.count >= max { break }
        }
        return out
    }

    public static func convertAll(_ text: String, from: String?, to: String, rates: [String: Double]) -> [Converted] {
        guard let f = from, f != to, !rates.isEmpty else { return [] }
        return extract(text).compactMap { v in CurrencyLogic.convert(v, from: f, to: to, rates: rates).map { Converted(original: v, inHome: $0) } }
    }
}

// MARK: tickets and bookings
public enum DocParser {
    public struct Result: Equatable { public let type: String?, title: String?, reference: String?, dateIso: String?, notes: String }
    static let months = ["jan": 1, "feb": 2, "mar": 3, "apr": 4, "may": 5, "jun": 6, "jul": 7, "aug": 8, "sep": 9, "oct": 10, "nov": 11, "dec": 12]
    static let d1 = Rx.make("\\b([0-9]{4})-([0-9]{1,2})-([0-9]{1,2})\\b"), d2 = Rx.make("\\b([0-9]{1,2})[/.]([0-9]{1,2})[/.]([0-9]{4})\\b")
    static let d3 = Rx.make("\\b([0-9]{1,2})(?:st|nd|rd|th)?\(Txt.ws)+([A-Za-z]{3,9})\\.?,?\(Txt.ws)+([0-9]{4})\\b", .caseInsensitive)
    static let d4 = Rx.make("\\b([A-Za-z]{3,9})\\.?\(Txt.ws)+([0-9]{1,2})(?:st|nd|rd|th)?,?\(Txt.ws)+([0-9]{4})\\b", .caseInsensitive)

    /// Every date in the text (as day numbers), in the order they appear.
    public static func dates(_ text: String) -> [Int64] {
        var found: [(Int, Int64)] = []
        func add(_ i: Int, _ y: Int, _ m: Int, _ d: Int) { if let e = ExpiryLogic.epochDay(year: y, month: m, day: d) { found.append((i, e)) } }
        for m in Lines.all(d1, text) { add(m.range.location, Int(Lines.g(m, 1, text))!, Int(Lines.g(m, 2, text))!, Int(Lines.g(m, 3, text))!) }
        for m in Lines.all(d2, text) { add(m.range.location, Int(Lines.g(m, 3, text))!, Int(Lines.g(m, 2, text))!, Int(Lines.g(m, 1, text))!) }
        for m in Lines.all(d3, text) { if let mo = months[String(Lines.g(m, 2, text).prefix(3)).lowercased()] { add(m.range.location, Int(Lines.g(m, 3, text))!, mo, Int(Lines.g(m, 1, text))!) } }
        for m in Lines.all(d4, text) { if let mo = months[String(Lines.g(m, 1, text).prefix(3)).lowercased()] { add(m.range.location, Int(Lines.g(m, 3, text))!, mo, Int(Lines.g(m, 2, text))!) } }
        let sorted = found.enumerated().sorted { $0.element.0 != $1.element.0 ? $0.element.0 < $1.element.0 : $0.offset < $1.offset }.map { $0.element.1 }
        var out: [Int64] = []; for d in sorted where !out.contains(d) { out.append(d) }; return out
    }

    static func r(_ p: String, _ o: NSRegularExpression.Options = [.caseInsensitive]) -> NSRegularExpression { Rx.make(p, o) }
    static let refRx = Rx.make("(?i:booking|confirmation|reservation|reference|ref|pnr|record locator|order)(?i:\(Txt.ws)*(?:no\\.?|number|code|id|#))*\(Txt.ws)*[:#\\-]?\(Txt.ws)*([A-Z0-9]{5,12})\\b")
    static let flightRx = Rx.make("\\b([A-Z]{2}|[A-Z][0-9]|[0-9][A-Z])\(Txt.ws)?([0-9]{2,4})\\b")

    public static func parse(_ rawLines: [String]) -> Result {
        let lines = Lines.clean(rawLines); let text = lines.joined(separator: "\n"); let low = text.lowercased()
        let type: String?
        if Lines.hit(r("boarding pass|e-?ticket|flight|airline|departure|gate\\b|seat\\b"), text) { type = "Ticket" }
        else if Lines.hit(r("hotel|resort|check-?in|check-?out|nights?\\b|reservation|guest"), text) { type = "Hotel" }
        else if Lines.hit(r("\\bvisa\\b"), text) { type = "Visa" }
        else if Lines.hit(r("insurance|policy"), text) { type = "Insurance" }
        else if Lines.hit(r("passport|P<"), text) { type = "Passport" }
        else { type = nil }
        let ref = Lines.all(refRx, text).map { Lines.g($0, 1, text).uppercased() }.first { x in x.contains(where: { Txt.isDigit($0) }) || x.utf16.count == 6 }
        let up = text.uppercased()
        let flight = Lines.all(flightRx, up).map { Lines.g($0, 0, up).replacingOccurrences(of: " ", with: "") }.first { x in
            (x.contains(where: { $0.isLetter }) && x.contains(where: { Txt.isDigit($0) }) && !Rx.full(Rx.make("[0-9]{4}"), x) && low.contains("FLIGHT")) || (Rx.full(Rx.make("[A-Z]{2}[0-9]{2,4}"), x) && low.contains("flight"))
        }
        let ds = dates(text)
        func iso(_ d: Int64) -> String { ExpiryLogic.format(d) }
        let title: String?
        switch type {
        case "Ticket": title = "Flight" + (flight.map { " \($0)" } ?? "") + (ds.first.map { " \(iso($0))" } ?? "")
        case "Hotel":
            let h = lines.first { l in (4...48).contains(l.utf16.count) && l.contains(where: { $0.isLetter }) && !l.contains(where: { Txt.isDigit($0) }) && !Lines.hit(r("booking|confirm|reservation|guest|check|nights|room"), l) }
            title = h.map { "Hotel: \($0)" } ?? "Hotel booking"
        default: title = nil
        }
        let key: Int64? = type == "Ticket" ? ds.first : ds.last
        var notes = ""
        if type == "Hotel" && ds.count >= 2 { notes += "Check-in \(iso(ds.first!)), check-out \(iso(ds.last!)). " }
        if type == "Ticket" && ds.count >= 2 { notes += "Dates \(ds.map(iso).joined(separator: ", ")). " }
        if let rf = ref { notes += "Reference \(rf). " }
        return Result(type: type, title: title, reference: ref, dateIso: key.map(iso), notes: notes.trimmingCharacters(in: .whitespacesAndNewlines))
    }
}

// MARK: paying
public enum PaymentCompare {
    public struct Option: Equatable { public let name: String; public let totalHome: Double; public let extraHome: Double; public let note: String }
    /// How much a purchase really costs in your home currency by card, ATM cash, or an exchange desk. Cheapest first.
    public static func compare(amountLocal: Double, local: String, home: String, rates: [String: Double], cardFxPct: Double, atmFlatLocal: Double, atmFxPct: Double, deskMarginPct: Double) -> [Option]? {
        guard let fair = CurrencyLogic.convert(amountLocal, from: local, to: home, rates: rates), let atmBase = CurrencyLogic.convert(amountLocal + atmFlatLocal, from: local, to: home, rates: rates) else { return nil }
        let list = [
            Option(name: "Card", totalHome: fair * (1 + cardFxPct / 100), extraHome: fair * cardFxPct / 100, note: "Pay in \(local). If asked to pay in \(home) instead, say no: that rate is usually worse."),
            Option(name: "Cash from an ATM", totalHome: atmBase * (1 + atmFxPct / 100), extraHome: atmBase * (1 + atmFxPct / 100) - fair, note: "Take out larger amounts less often, to pay the flat fee fewer times."),
            Option(name: "Cash from an exchange desk", totalHome: fair * (1 + deskMarginPct / 100), extraHome: fair * deskMarginPct / 100, note: "Airport and hotel desks are usually the most expensive."),
        ]
        return list.enumerated().sorted { $0.element.totalHome != $1.element.totalHome ? $0.element.totalHome < $1.element.totalHome : $0.offset < $1.offset }.map { $0.element }
    }
}

public enum LowPowerLogic {
    public static let auto = "auto", on = "on", off = "off"; public static let thresholdPercent = 20
    public static func effective(mode: String, levelPercent: Int, charging: Bool) -> Bool { mode == on ? true : mode == off ? false : ((0...thresholdPercent).contains(levelPercent) && !charging) }
    public static func label(_ mode: String) -> String { guard let f = mode.first else { return mode }; return String(f).uppercased() + mode.dropFirst() }
}

// MARK: readiness
public struct ReadinessInput {
    public var needsLanguage: Bool, languageReady: Bool, speechApplicable: Bool, speechReady: Bool, mapSaved: Bool, currencyNeeded: Bool
    public var ratesAgeDays: Int64?, passportDaysLeft: Int64?; public var contacts: Int; public var backupDaysAgo: Int64?; public var notificationsOn: Bool
    public init(needsLanguage: Bool, languageReady: Bool, speechApplicable: Bool, speechReady: Bool, mapSaved: Bool, currencyNeeded: Bool, ratesAgeDays: Int64?, passportDaysLeft: Int64?, contacts: Int, backupDaysAgo: Int64?, notificationsOn: Bool) {
        self.needsLanguage = needsLanguage; self.languageReady = languageReady; self.speechApplicable = speechApplicable; self.speechReady = speechReady; self.mapSaved = mapSaved; self.currencyNeeded = currencyNeeded
        self.ratesAgeDays = ratesAgeDays; self.passportDaysLeft = passportDaysLeft; self.contacts = contacts; self.backupDaysAgo = backupDaysAgo; self.notificationsOn = notificationsOn
    }
}

public enum Readiness {
    public struct Item: Equatable { public let ok: Bool; public let title, detail: String; public let fixGroup, fixSub: String? }
    static func item(_ ok: Bool, _ t: String, _ d: String, _ g: String? = nil, _ s: String? = nil) -> Item { Item(ok: ok, title: t, detail: d, fixGroup: g, fixSub: s) }

    public static func evaluate(_ i: ReadinessInput) -> [Item] {
        let rd = i.ratesAgeDays, pd = i.passportDaysLeft, bd = i.backupDaysAgo
        func plural(_ n: Int64) -> String { n == 1 ? "" : "s" }
        let passportDetail: String
        if let p = pd { passportDetail = p <= 0 ? "Your passport has expired." : p <= 183 ? "Only \(p) days left. Many countries refuse entry under 6 months." : "Valid for \(p / 30) more months." } else { passportDetail = "No passport saved. Add it in Trip > Documents, with its expiry date." }
        return [
            item(!i.needsLanguage || i.languageReady, "Language pack", !i.needsLanguage ? "English is widely used here, no pack needed." : i.languageReady ? "Downloaded. Translation works offline." : "Download the language so translation works with no signal.", "Translate", "Languages"),
            item(!i.speechApplicable || i.speechReady, "Offline speech", !i.speechApplicable ? "Not needed, or no offline model exists for this language (the phone's speech service is used)." : i.speechReady ? "Installed. Speak and Talk can listen with no internet." : "Download it so Speak and Talk work with no internet.", "Translate", "Languages"),
            item(i.mapSaved, "Offline map", i.mapSaved ? "An area is saved for this country." : "Save the city or the area around your hotel so you can navigate with no signal.", "Trip", "Maps"),
            item(!i.currencyNeeded || (rd != nil && rd! <= 3), "Exchange rates", !i.currencyNeeded ? "Same currency as home." : rd == nil ? "No rates saved yet. Update once while online." : rd! <= 3 ? "Fresh (\(rd!) day\(plural(rd!)) old)." : "Saved \(rd!) days ago. Update while online.", "Money", "Currency"),
            item(pd != nil && pd! > 183, "Passport valid for 6+ months", passportDetail, "Trip", "Docs"),
            item(i.contacts > 0, "Emergency contact and medical note", i.contacts > 0 ? "\(i.contacts) saved." : "Add a contact, blood group and allergies in Menu > Backup and security.", "More", "Safety"),
            item(bd != nil && bd! <= 30, "Encrypted backup", bd == nil ? "No backup yet. If the phone is lost, you would lose everything." : bd! <= 30 ? "Last backup \(bd!) days ago." : "Last backup was \(bd!) days ago.", "More", "Safety"),
            item(i.notificationsOn, "Notifications allowed", i.notificationsOn ? "Plan and document reminders will reach you." : "Turn notifications on in phone Settings so reminders can reach you.", "System", "Notifications"),
        ]
    }
    public static func percent(_ items: [Item]) -> Int { items.isEmpty ? 0 : items.filter { $0.ok }.count * 100 / items.count }
}

// MARK: country essentials and time
public struct Essential: Equatable { public let plugs: String; public let volts: Int; public let hz: Int; public let drive: String; public let tipping: String; public let dial: String }

public enum Essentials {
    static func e(_ p: String, _ v: Int, _ hz: Int, _ d: String, _ t: String, _ dial: String) -> Essential { Essential(plugs: p, volts: v, hz: hz, drive: d, tipping: t, dial: dial) }
    static let L = "Left", R = "Right"
    public static let byCountry: [String: Essential] = [
        "in": e("C, D, M", 230, 50, L, "Not usual in hotels and restaurants, but appreciated. Round up the bill or add 5-10%", "+91"), "vn": e("A, C, F", 220, 50, R, "Not expected. Rounding up is appreciated", "+84"),
        "th": e("A, B, C, F, O", 230, 50, L, "Small tips (20-50 baht) appreciated, not required", "+66"), "id": e("C, F", 230, 50, L, "5-10% if no service charge is added", "+62"),
        "my": e("G", 230, 50, L, "Not expected", "+60"), "sg": e("G", 230, 50, L, "Not expected, service charge is usually included", "+65"), "ph": e("A, B, C", 220, 60, R, "About 10% if no service charge is added", "+63"),
        "jp": e("A, B", 100, 50, L, "Do not tip. It can cause confusion", "+81"), "kr": e("C, F", 220, 60, R, "Not expected", "+82"), "cn": e("A, C, I", 220, 50, R, "Not expected", "+86"),
        "tw": e("A, B", 110, 60, R, "Not expected", "+886"), "hk": e("G", 220, 50, L, "Often a 10% service charge is already added", "+852"), "gb": e("G", 230, 50, L, "10-12.5% if service is not included", "+44"),
        "ie": e("G", 230, 50, L, "10-15% for good service", "+353"), "fr": e("C, E", 230, 50, R, "Service is included. A little extra is optional", "+33"), "de": e("C, F", 230, 50, R, "Round up or add about 5-10%", "+49"),
        "es": e("C, F", 230, 50, R, "Small change is enough", "+34"), "it": e("C, F, L", 230, 50, R, "A cover charge is common. Extra tip is optional", "+39"), "nl": e("C, F", 230, 50, R, "Round up or about 5-10%", "+31"),
        "ch": e("C, J", 230, 50, R, "Service is included. Rounding up is common", "+41"), "pt": e("C, F", 230, 50, R, "About 5-10%", "+351"), "gr": e("C, F", 230, 50, R, "About 5-10%", "+30"),
        "tr": e("C, F", 230, 50, R, "5-10% is appreciated in restaurants", "+90"), "ae": e("C, D, G", 230, 50, R, "10-15% if no service charge is added", "+971"), "sa": e("G", 230, 60, R, "About 10%", "+966"),
        "eg": e("C, F", 220, 50, R, "10-15%, and small tips for many services", "+20"), "za": e("C, M, N", 230, 50, L, "10-15%", "+27"), "ke": e("G", 240, 50, L, "About 10% if no service charge is added", "+254"),
        "us": e("A, B", 120, 60, R, "15-20% in restaurants. Tipping is expected", "+1"), "ca": e("A, B", 120, 60, R, "15-20% in restaurants", "+1"), "mx": e("A, B", 127, 60, R, "10-15%", "+52"),
        "br": e("C, N", 127, 60, R, "10% is often added to the bill", "+55"), "au": e("I", 230, 50, L, "Not expected. Round up for good service", "+61"), "nz": e("I", 230, 50, L, "Not expected", "+64"),
        "ru": e("C, F", 230, 50, R, "About 10%", "+7"), "pk": e("C, D, G, M", 230, 50, L, "Round up the bill. A 10% service charge is common in formal restaurants", "+92"), "bd": e("A, C, D, G, K", 220, 50, L, "5-10%", "+880"),
        "lk": e("D, G, M", 230, 50, L, "10% service charge is usually added", "+94"),
    ]
    public static func forCountry(_ iso: String?) -> Essential? { byCountry[(iso ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()] }
    public static let tippingCheckedOn = "2026-11-27"
    public static let tippingChecked: Set<String> = ["my", "jp", "kr", "cn", "fr", "es", "it", "us", "mx", "ru", "in", "tr", "pk"]
    static func plugSet(_ s: String) -> Set<String> { Set(s.components(separatedBy: ",").map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }) }

    /// Plain advice for taking a device from `home` to `dest`. Standards vary, so it always says to check the device label.
    public static func powerAdvice(home: Essential, dest: Essential) -> String {
        let fit = !plugSet(home.plugs).intersection(plugSet(dest.plugs)).isEmpty
        let volt = (home.volts <= 127) == (dest.volts <= 127) ? "The voltage is similar (\(home.volts)V and \(dest.volts)V)."
            : "The voltage is very different (\(home.volts)V at home, \(dest.volts)V here). Check each device's label for 100-240V. Phone and laptop chargers usually accept both. Hair dryers and shavers may not."
        return (fit ? "Your plugs should fit here. " : "You will probably need a plug adapter (here: type \(dest.plugs)). ") + volt
    }
}

public enum TimeLogic {
    public static func diffHours(home: TimeZone, away: TimeZone, at: Date) -> Double { Double(Zones.offset(away, at) - Zones.offset(home, at)) / 3600.0 }
    /// For each hour 0-23 of the day on the AWAY clock: is it working time in both places? Those are the hours when a call suits both sides.
    public static func overlap(home: TimeZone, away: TimeZone, epochDay: Int64, from: Int = 9, to: Int = 18) -> [Bool] {
        let c = ExpiryLogic.civil(fromEpochDay: epochDay); var cal = Calendar(identifier: .gregorian); cal.timeZone = away
        return (0..<24).map { k in
            let d = cal.date(from: DateComponents(year: c.year, month: c.month, day: c.day, hour: k, minute: 30)) ?? Date()
            let homeHour = Zones.hour(home, d)
            return k >= from && k < to && homeHour >= from && homeHour < to
        }
    }
    public static func jetLagDays(_ diff: Double) -> Int { abs(diff) < 2.0 ? 0 : Int((abs(diff) * (diff > 0 ? 1.0 : 0.7)).rounded(.up)) }
}

// MARK: destination facts
public struct IntelRecord: Equatable { public let category, title, body, source: String; public let lastVerified: String?; public let validity: String; public let live: Bool }

public enum Intel {
    public static let EMERGENCY = "Emergency", POWER = "Power and plugs", TRANSPORT = "Transport", MONEY = "Money and tipping", CONNECT = "Phone and connectivity", LANGUAGE = "Language", HOLIDAYS = "Public holidays", ADVISORY = "Official travel advice"
    public static let HEALTH = "Health", ENTRY = "Entry and visa", SAFETY = "Safe and unsafe areas", SCAMS = "Common scams", ETIQUETTE = "Etiquette and culture", BUSINESS = "Business customs", FOOD = "Food and water", WEATHER = "Weather and seasons"
    public static let all = [EMERGENCY, ADVISORY, ENTRY, HEALTH, SAFETY, SCAMS, MONEY, TRANSPORT, CONNECT, POWER, LANGUAGE, ETIQUETTE, BUSINESS, FOOD, WEATHER, HOLIDAYS]
    static let bundledSource = "Bundled in the app (compiled from public information); not checked against any source"
    public static let checkedOn = "2026-11-25"
    static let crossChecked = "Bundled in the app; cross-checked on \(checkedOn) against Wikipedia (a secondary source, not an official one)"
    static let notChecked = "Check with your hotel or an official source; can change"

    public static func bundled(country: String?, languages: [String], currency: String?) -> [IntelRecord] {
        var out: [IntelRecord] = []
        guard let country = country, !country.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return out }
        let nums = EmergencyData.forCountry(country)
        if !nums.isEmpty { out.append(IntelRecord(category: EMERGENCY, title: "Emergency numbers", body: nums.map { "\($0.label): \($0.number)" }.joined(separator: "\n"), source: crossChecked, lastVerified: checkedOn, validity: notChecked, live: false)) }
        if let e = Essentials.forCountry(country) {
            let hz = country.lowercased() == "jp" ? "50 Hz in eastern Japan, 60 Hz in western Japan" : "\(e.hz)Hz"
            out.append(IntelRecord(category: POWER, title: "Plugs and voltage", body: "Plug types \(e.plugs) (the list may be incomplete). \(e.volts)V, \(hz).", source: crossChecked, lastVerified: checkedOn, validity: notChecked, live: false))
            out.append(IntelRecord(category: TRANSPORT, title: "Driving side", body: "They drive on the \(e.drive.lowercased()).", source: crossChecked, lastVerified: checkedOn, validity: "Rarely changes", live: false))
            let tipOk = Essentials.tippingChecked.contains(country.trimmingCharacters(in: .whitespacesAndNewlines).lowercased())
            out.append(IntelRecord(category: MONEY, title: "Tipping", body: e.tipping + (currency.map { "\nCurrency: \($0)." } ?? ""),
                                   source: tipOk ? "Bundled in the app; cross-checked on \(Essentials.tippingCheckedOn) against Wikipedia's list of tipping customs (a secondary source, not an official one)" : bundledSource,
                                   lastVerified: tipOk ? Essentials.tippingCheckedOn : nil, validity: notChecked, live: false))
            out.append(IntelRecord(category: CONNECT, title: "Calling code", body: "Dial code \(e.dial).", source: crossChecked, lastVerified: checkedOn, validity: "Rarely changes", live: false))
        }
        if !languages.isEmpty { out.append(IntelRecord(category: LANGUAGE, title: "Languages to prepare", body: languages.joined(separator: ", "), source: bundledSource, lastVerified: nil, validity: "Rarely changes", live: false)) }
        return out
    }

    public static let officialLinks = [("UK government: foreign travel advice", "https://www.gov.uk/foreign-travel-advice"), ("US State Department: travel advisories", "https://travel.state.gov/content/travel/en/traveladvisories/traveladvisories.html"), ("World Health Organization: travel and health", "https://www.who.int/travel-advice")]

    public struct Holiday: Equatable { public let date, name: String }
    /// Reads the Nager.Date reply. Skips malformed entries and holidays only some regions keep.
    public static func parseHolidays(_ json: String) -> [Holiday] {
        guard let arr = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [Any] else { return [] }
        var out: [Holiday] = []
        for x in arr {
            guard let o = x as? [String: Any] else { continue }
            if let g = o["global"] as? NSNumber, !g.boolValue { continue }
            let d = o["date"] as? String ?? ""; var n = o["name"] as? String ?? ""; if n.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { n = o["localName"] as? String ?? "" }
            if Rx.full(Rx.make("[0-9]{4}-[0-9]{2}-[0-9]{2}"), d) && !n.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { let h = Holiday(date: d, name: n); if !out.contains(h) { out.append(h) } }
        }
        return out.enumerated().sorted { $0.element.date != $1.element.date ? kLess($0.element.date, $1.element.date) : $0.offset < $1.offset }.map { $0.element }
    }
    public static func upcoming(_ h: [Holiday], today: String, limit: Int = 8) -> [Holiday] { Array(h.filter { !kLess($0.date, today) }.prefix(limit)) }
}

// MARK: weather
public struct WeatherDay: Equatable { public let date: String; public let maxC, minC, rainMm: Double; public let rainChance, code: Int }

public enum WeatherLogic {
    public static func url(lat: Double, lon: Double) -> String {
        "https://api.open-meteo.com/v1/forecast?latitude=\(JFormat.fixed(lat, 2))&longitude=\(JFormat.fixed(lon, 2))&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max&timezone=auto&forecast_days=7"
    }

    public static func parse(_ json: String) -> [WeatherDay] {
        guard let daily = ((try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any])?["daily"] as? [String: Any], let time = daily["time"] as? [Any],
              let mx = daily["temperature_2m_max"] as? [Any], let mn = daily["temperature_2m_min"] as? [Any] else { return [] }
        let rain = daily["precipitation_sum"] as? [Any], chance = daily["precipitation_probability_max"] as? [Any], code = daily["weather_code"] as? [Any]
        func num(_ a: [Any]?, _ i: Int) -> NSNumber? { guard let a = a, i < a.count else { return nil }; return a[i] as? NSNumber }
        var out: [WeatherDay] = []
        for i in 0..<time.count {
            guard let hi = num(mx, i), let lo = num(mn, i) else { continue }
            out.append(WeatherDay(date: time[i] as? String ?? "", maxC: hi.doubleValue, minC: lo.doubleValue, rainMm: num(rain, i)?.doubleValue ?? 0, rainChance: num(chance, i)?.intValue ?? 0, code: num(code, i)?.intValue ?? -1))
        }
        return out
    }

    public static func describe(_ code: Int) -> String {
        switch code {
        case 0: return "Clear sky"; case 1: return "Mostly clear"; case 2: return "Partly cloudy"; case 3: return "Overcast"; case 45, 48: return "Fog"
        case 51, 53, 55: return "Drizzle"; case 56, 57: return "Freezing drizzle"; case 61: return "Light rain"; case 63: return "Rain"; case 65: return "Heavy rain"; case 66, 67: return "Freezing rain"
        case 71, 73, 75, 77: return "Snow"; case 80, 81, 82: return "Rain showers"; case 85, 86: return "Snow showers"; case 95: return "Thunderstorm"; case 96, 99: return "Thunderstorm with hail"
        default: return "Unknown"
        }
    }

    static func wet(_ d: WeatherDay) -> Bool { d.rainChance >= 50 || d.rainMm >= 3.0 }

    public static func summary(_ days: [WeatherDay]) -> String {
        if days.isEmpty { return "" }
        let lo = Int(days.map { $0.minC }.min()!), hi = Int(days.map { $0.maxC }.max()!); let w = days.filter(wet).count
        return "\(lo) to \(hi) °C, " + (w == 0 ? "no rain expected" : "rain likely on \(w) of \(days.count) days") + "."
    }

    public static func packingExtras(_ days: [WeatherDay]) -> [String] {
        if days.isEmpty { return [] }
        var out: [String] = []; let hi = days.map { $0.maxC }.max()!, lo = days.map { $0.minC }.min()!
        if days.contains(where: wet) { out += ["Umbrella or rain jacket", "Waterproof cover for your bag"] }
        if hi >= 30 { out += ["Sunscreen", "Hat and sunglasses", "Water bottle"] }
        if lo <= 10 { out.append("Warm jacket") }
        if lo <= 3 { out += ["Gloves and a hat", "Thermal layers"] }
        if hi - lo >= 15 { out.append("Layers for big temperature changes") }
        if days.contains(where: { (71...77).contains($0.code) || (85...86).contains($0.code) }) { out.append("Waterproof shoes for snow") }
        var seen = Set<String>(); return out.filter { seen.insert($0).inserted }
    }

    public static func isStale(fetchedAtMillis: Int64, nowMillis: Int64, hours: Int = 6) -> Bool { fetchedAtMillis <= 0 || nowMillis - fetchedAtMillis > Int64(hours) * 3_600_000 }

    /// "Tue 27 Nov" for a forecast date, or the text unchanged if it cannot be read.
    public static func dayLabel(_ date: String) -> String {
        guard Rx.full(Rx.make("[0-9]{4}-[0-9]{2}-[0-9]{2}"), date) else { return date }
        let p = date.split(separator: "-").map { Int($0)! }
        guard let e = ExpiryLogic.epochDay(year: p[0], month: p[1], day: p[2]) else { return date }
        let wd = ["Thu", "Fri", "Sat", "Sun", "Mon", "Tue", "Wed"][Int(((e % 7) + 7) % 7)]
        return "\(wd) \(p[2]) \(["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"][p[1] - 1])"
    }
}

// MARK: rate trends
public enum RateTrend {
    public static let maxFavourites = 6, maxDays = 30
    public struct Pair: Equatable { public let from, to: String; public init(_ f: String, _ t: String) { from = f; to = t }; public var key: String { "\(from)>\(to)" } }
    public typealias History = [Int64: [String: Double]]

    public static func parseFavourites(_ raw: String?) -> [Pair] {
        var out: [Pair] = []
        for p in (raw ?? "").components(separatedBy: ",") {
            let parts = p.trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: ">")
            if parts.count == 2, CurrencyLogic.isCode(parts[0]), CurrencyLogic.isCode(parts[1]), parts[0] != parts[1] { let x = Pair(parts[0].uppercased(), parts[1].uppercased()); if !out.contains(x) { out.append(x) } }
        }
        return Array(out.prefix(maxFavourites))
    }
    public static func encodeFavourites(_ l: [Pair]) -> String { l.map { $0.key }.joined(separator: ",") }
    public static func add(_ list: [Pair], _ p: Pair) -> [Pair] { p.from == p.to ? list : Array(([p] + list.filter { $0 != p }).prefix(maxFavourites)) }

    public static func decodeHistory(_ raw: String?) -> History {
        guard let raw = raw, let j = (try? JSONSerialization.jsonObject(with: Data(raw.utf8))) as? [String: Any] else { return [:] }
        var out: History = [:]
        for (k, v) in j {
            guard let day = Int64(k) else { continue }
            guard let o = v as? [String: Any] else { return [:] }
            var m: [String: Double] = [:]
            for (c, x) in o { guard let n = x as? NSNumber else { return [:] }; if n.doubleValue.isFinite && n.doubleValue > 0 { m[c] = n.doubleValue } }
            out[day] = m
        }
        return out
    }
    public static func encodeHistory(_ h: History) -> String {
        let j = Dictionary(uniqueKeysWithValues: h.map { (String($0.key), $0.value) })
        return String(decoding: (try? JSONSerialization.data(withJSONObject: j, options: [.sortedKeys])) ?? Data(), as: UTF8.self)
    }
    public static func record(_ h: History, today: Int64, rates: [String: Double], tracked: Set<String>) -> History {
        var snap: [String: Double] = [:]; for c in tracked { if let v = rates[c] { snap[c] = v } }
        if snap.isEmpty { return h }
        var n = h; n[today] = snap; return n.filter { $0.key > today - Int64(maxDays) }
    }
    public static func series(_ h: History, from: String, to: String) -> [Double] { h.keys.sorted().compactMap { CurrencyLogic.convert(1.0, from: from, to: to, rates: h[$0]!) } }

    public static func unitFor(_ one: Double?) -> Double {
        var u = 1.0; while u <= 1_000_000.0 { if (one ?? 1.0) * u >= 0.1 { return u }; u *= 10 }; return 1.0
    }
    public static func widgetLines(from: String?, to: String?, rates: [String: Double], ageDays: Int64?) -> (String, String) {
        if rates.isEmpty { return ("No rates yet", "Open the app and tap Update rates") }
        guard let f = from, let t = to else { return ("Save a pair", "Currency tab: Save a pair") }
        guard let one = CurrencyLogic.convert(1.0, from: f, to: t, rates: rates) else { return ("\(f) to \(t)", "Rate not found") }
        let unit = unitFor(one)
        return ("\(CurrencyLogic.format(unit, code: f)) \(f) = \(CurrencyLogic.format(one * unit, code: t)) \(t)", badge(freshness(ageDays, hasRates: true), ageDays))
    }
    public static func changePercent(_ s: [Double]) -> Double? { s.count < 2 || s.first! == 0.0 ? nil : (s.last! - s.first!) / s.first! * 100.0 }
    public static func describeChange(_ pct: Double?) -> String {
        guard let p = pct else { return "Trend needs a few days of saved rates." }
        if abs(p) < 0.1 { return "Steady over the saved days." }
        return p > 0 ? "Up \(JFormat.fixed(p, 1))% over the saved days." : "Down \(JFormat.fixed(-p, 1))% over the saved days."
    }
    public enum Freshness: String { case NONE, FRESH, OKAY, OLD }
    public static func freshness(_ age: Int64?, hasRates: Bool) -> Freshness { guard hasRates, let a = age else { return .NONE }; return a <= 1 ? .FRESH : a <= 7 ? .OKAY : .OLD }
    public static func badge(_ f: Freshness, _ age: Int64?) -> String {
        switch f { case .NONE: return "No rates yet"; case .FRESH: return "Rates up to date"; case .OKAY: return "Rates \(age.map(String.init) ?? "null") days old"; case .OLD: return "Rates \(age.map(String.init) ?? "null") days old: update when online" }
    }
}

// MARK: clients
public struct Client: Codable, Equatable, Identifiable {
    public var id: Int64; public var name: String, company: String, role: String, phone: String, email: String, notes: String; public var metMillis: Int64; public var tags: String
    public init(id: Int64 = 0, name: String, company: String = "", role: String = "", phone: String = "", email: String = "", notes: String = "", metMillis: Int64 = 0, tags: String = "") {
        self.id = id; self.name = name; self.company = company; self.role = role; self.phone = phone; self.email = email; self.notes = notes; self.metMillis = metMillis; self.tags = tags
    }
}

public enum ClientTools {
    public static func tags(_ raw: String) -> [String] {
        var seen = Set<String>(); var out: [String] = []
        for p in raw.split(omittingEmptySubsequences: false, whereSeparator: { $0 == "," || $0 == ";" }) {
            var t = p.trimmingCharacters(in: .whitespacesAndNewlines); while t.utf16.count > 24 { t.unicodeScalars.removeLast() }
            if !t.isEmpty && seen.insert(t.lowercased()).inserted { out.append(t) }
        }
        return Array(out.prefix(8))
    }
    public static func encodeTags(_ l: [String]) -> String { l.joined(separator: ", ") }

    public static func allTags(_ clients: [Client]) -> [String] {
        var order: [String] = []; var first: [String: String] = [:]; var count: [String: Int] = [:]
        for t in clients.flatMap({ tags($0.tags) }) { let k = t.lowercased(); if first[k] == nil { order.append(k); first[k] = t }; count[k, default: 0] += 1 }
        return order.enumerated().sorted { count[$0.element]! != count[$1.element]! ? count[$0.element]! > count[$1.element]! : ($0.element != $1.element ? kLess(first[$0.element]!.lowercased(), first[$1.element]!.lowercased()) : $0.offset < $1.offset) }.map { first[$0.element]! }
    }

    public static func filter(_ clients: [Client], query: String, tag: String? = nil) -> [Client] {
        let words = Txt.split(query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(), VoiceParser.spaces).filter { !$0.isEmpty }
        return clients.filter { c in
            (tag == nil || tags(c.tags).contains { $0.lowercased() == tag!.lowercased() }) && words.allSatisfy { w in [c.name, c.company, c.role, c.notes, c.phone, c.email, c.tags].contains { $0.lowercased().contains(w) } }
        }
    }

    /// A vCard 3.0 file that phones and mail programs can import.
    public static func vCard(_ clients: [Client]) -> String {
        var s = ""
        for c in clients {
            s += "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:\(Ics.esc(c.name))\r\nN:\(Ics.esc(c.name));;;;\r\n"
            if !c.company.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += "ORG:\(Ics.esc(c.company))\r\n" }
            if !c.role.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += "TITLE:\(Ics.esc(c.role))\r\n" }
            if !c.phone.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += "TEL;TYPE=WORK:\(Ics.esc(c.phone))\r\n" }
            if !c.email.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { s += "EMAIL;TYPE=WORK:\(Ics.esc(c.email))\r\n" }
            let note = [c.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : c.notes, c.tags.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : "Tags: \(c.tags)"].compactMap { $0 }.joined(separator: "\n")
            if !note.isEmpty { s += "NOTE:\(Ics.esc(note))\r\n" }
            s += "END:VCARD\r\n"
        }
        return s
    }

    static let phoneLike = Rx.make("\\+?[0-9 \\t\\n\\x{0B}\\x{0C}\\r().-]{5,}")
    static func cell(_ s: String) -> String {
        let c = s.replacingOccurrences(of: "\r", with: " ").replacingOccurrences(of: "\n", with: " ")
        let pl = Rx.full(phoneLike, c) && c.contains(where: { Txt.isDigit($0) }) && !c.contains(where: { $0 == "=" || $0 == "@" })
        let g = (c.first.map { "=+-@\t".contains($0) } ?? false) && !pl ? "'" + c : c
        return g.contains(where: { $0 == "," || $0 == "\"" }) ? "\"" + g.replacingOccurrences(of: "\"", with: "\"\"") + "\"" : g
    }
    public static func csv(_ clients: [Client]) -> String {
        var s = "name,company,role,phone,email,tags,notes\r\n"
        for c in clients { s += [c.name, c.company, c.role, c.phone, c.email, c.tags, c.notes].map(cell).joined(separator: ",") + "\r\n" }
        return s
    }

    /// What to read before walking in: who they are, what you noted last time, and your other plans with them.
    public static func prepCard(client: Client?, meeting: PlanEvent, all: [PlanEvent], now: Int64, format: (Int64) -> String) -> [String] {
        guard let client = client else { return ["No client linked. Choose one when you plan the meeting to see their notes here."] }
        var lines = [[client.name, client.role, client.company].filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }.joined(separator: " · ")]
        if !client.phone.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { lines.append("Phone: \(client.phone)") }
        if !client.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { lines.append("About them: \(client.notes.trimmingCharacters(in: .whitespacesAndNewlines))") }
        let earlier = all.enumerated().filter { $0.element.clientId == client.id && $0.element.id != meeting.id && $0.element.timeMillis < meeting.timeMillis }.sorted { $0.element.timeMillis != $1.element.timeMillis ? $0.element.timeMillis > $1.element.timeMillis : $0.offset < $1.offset }.map { $0.element }
        if let e = earlier.first(where: { !$0.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }) {
            var n = e.notes.trimmingCharacters(in: .whitespacesAndNewlines); while n.utf16.count > 300 { n.unicodeScalars.removeLast() }
            lines.append("Last notes (\(format(e.timeMillis))): \(n)")
        }
        let later = all.filter { $0.clientId == client.id && $0.id != meeting.id && $0.timeMillis >= now && $0.timeMillis > meeting.timeMillis }.count
        if later > 0 { lines.append("\(later) more planned with them after this.") }
        if earlier.isEmpty { lines.append("First recorded meeting with them.") }
        return lines
    }
}

public enum CardParser {
    public struct Parsed: Equatable { public let name, company, role, phone, email: String }
    static let email = Rx.make("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    static let phone = Rx.make("(?:\\+|00)?[0-9][0-9 \\t\\n\\x{0B}\\x{0C}\\r().\\-]{6,}[0-9]")
    static let roleWords = Rx.make("\\b(manager|director|ceo|cto|cfo|coo|engineer|sales|founder|co-?founder|president|vice|head|officer|executive|consultant|partner|owner|chairman|representative|buyer|supervisor)\\b", .caseInsensitive)
    static let companyWords = Rx.make("\\b(ltd|limited|inc|corp|corporation|co\\.|company|llc|gmbh|pvt|plc|jsc|group|trading|industries|international|enterprises|holdings|solutions|technologies|bv|ag|sa|sdn bhd)\\b", .caseInsensitive)

    /// Picks the likely fields out of the lines of text read from a card. It is a best guess; the user can correct every field.
    public static func parse(_ lines: [String]) -> Parsed {
        let all = Lines.clean(lines)
        let mail = all.compactMap { l in Lines.all(email, l).first.map { Lines.g($0, 0, l) } }.first ?? ""
        let tel = all.filter { !Lines.hit(email, $0) }.compactMap { l -> String? in
            guard let m = Lines.all(phone, l).first else { return nil }; let v = Lines.g(m, 0, l); return (8...15).contains(Lines.digits(v)) ? v.trimmingCharacters(in: .whitespacesAndNewlines) : nil
        }.first ?? ""
        let role = all.first { Lines.hit(roleWords, $0) && !$0.contains(where: { Txt.isDigit($0) }) && !Lines.hit(email, $0) } ?? ""
        let company = all.first { Lines.hit(companyWords, $0) && !Lines.hit(email, $0) && $0 != role } ?? ""
        let name = all.first { l in
            l != role && l != company && !Lines.hit(email, l) && !l.contains(where: { Txt.isDigit($0) }) && !l.lowercased().contains("www.") && (2...4).contains(l.components(separatedBy: " ").count) && l.allSatisfy { $0.isLetter || $0 == " " || $0 == "." || $0 == "-" || $0 == "'" }
        } ?? ""
        return Parsed(name: name, company: company, role: role, phone: tel, email: mail)
    }
}

// MARK: trip sheet
public struct EmergencyContact: Codable, Equatable, Identifiable { public var id: Int64; public var name: String, phone: String, note: String
    public init(id: Int64 = 0, name: String, phone: String, note: String = "") { self.id = id; self.name = name; self.phone = phone; self.note = note } }

public enum TripSheet {
    public struct Section: Equatable { public let title: String; public let lines: [String] }
    public struct Hotel { public let name, address, phone: String; public init(name: String, address: String, phone: String) { self.name = name; self.address = address; self.phone = phone } }
    static func blank(_ s: String) -> Bool { s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    /// Passport and document numbers are left out on purpose: a printed sheet is easy to lose. Past plans are left out.
    public static func sections(countryName: String?, hotel: Hotel, events: [PlanEvent], docs: [DocumentItem], contacts: [EmergencyContact], emergency: [EmergencyNumber], now: Int64, zone: TimeZone = .current, today: Int64, noteLines: Int = 10) -> [Section] {
        var out: [Section] = []
        if !blank(hotel.name) || !blank(hotel.address) || !blank(hotel.phone) { out.append(Section(title: "Where I am staying", lines: [hotel.name, hotel.address, blank(hotel.phone) ? "" : "Phone: \(hotel.phone)"].filter { !blank($0) })) }
        let upcoming = events.enumerated().filter { $0.element.timeMillis >= now - 3_600_000 }.sorted { $0.element.timeMillis != $1.element.timeMillis ? $0.element.timeMillis < $1.element.timeMillis : $0.offset < $1.offset }.map { $0.element }
        if !upcoming.isEmpty {
            var lines: [String] = []; var lastDay: Int64? = nil
            let dayF = DateFormatter(); dayF.locale = Locale(identifier: "en_US_POSIX"); dayF.timeZone = zone; dayF.dateFormat = "EEE d MMM"
            let timeF = DateFormatter(); timeF.locale = Locale(identifier: "en_US_POSIX"); timeF.timeZone = zone; timeF.dateFormat = "HH:mm"
            for e in upcoming {
                let date = Date(timeIntervalSince1970: Double(e.timeMillis) / 1000); let d = Zones.day(zone, date)
                if d != lastDay { lines.append(dayF.string(from: date)); lastDay = d }
                var note = ""; if !blank(e.notes) { var n = e.notes.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "\n", with: " "); while n.utf16.count > 80 { n.unicodeScalars.removeLast() }; note = " (\(n))" }
                lines.append("  \(timeF.string(from: date))  \(e.title)\(note)")
            }
            out.append(Section(title: "My plans", lines: lines))
        }
        out.append(Section(title: "Emergency numbers" + (countryName.map { " (\($0))" } ?? ""), lines: emergency.map { "\($0.label): \($0.number)" }))
        if !contacts.isEmpty { out.append(Section(title: "My emergency contacts", lines: contacts.map { "\($0.name): \($0.phone)" + (blank($0.note) ? "" : " (\($0.note))") })) }
        if !docs.isEmpty {
            out.append(Section(title: "My documents (numbers not printed)", lines: docs.enumerated().sorted { ($0.element.expiryDay ?? Int64.max) != ($1.element.expiryDay ?? Int64.max) ? ($0.element.expiryDay ?? Int64.max) < ($1.element.expiryDay ?? Int64.max) : $0.offset < $1.offset }.map { $0.element }.map { d in
                "\(d.type): \(d.title)" + (d.expiryDay.map { ", expires \(ExpiryLogic.format($0))" + ($0 < today ? " (EXPIRED)" : "") } ?? "") }))
        }
        out.append(Section(title: "Notes", lines: Array(repeating: "________________________________________________________________", count: noteLines)))
        return out
    }

    /// Breaks `text` into lines of at most `width` characters, at spaces where possible. Very long words are cut.
    public static func wrap(_ text: String, width: Int) -> [String] {
        if text.isEmpty { return [""] }
        var out: [String] = []
        for para in text.components(separatedBy: "\n") {
            var line = ""
            for w0 in para.components(separatedBy: " ") {
                var w = Array(w0)
                while w.count > width { if !line.isEmpty { out.append(line); line = "" }; out.append(String(w.prefix(width))); w = Array(w.dropFirst(width)) }
                let ws = String(w)
                if line.isEmpty { line = ws } else if line.count + 1 + ws.count <= width { line += " " + ws } else { out.append(line); line = ws }
            }
            out.append(line)
        }
        return out
    }
}

// MARK: stays
public struct Stay: Codable, Equatable, Identifiable { public var id: Int64; public var country: String; public var startDay: Int64, endDay: Int64; public var note: String; public var auto: Bool
    public init(id: Int64 = 0, country: String, startDay: Int64, endDay: Int64, note: String = "", auto: Bool = false) { self.id = id; self.country = country; self.startDay = startDay; self.endDay = endDay; self.note = note; self.auto = auto } }

/// Where you have been and for how many days, including the Schengen 90 days in any 180 rule. Works on days, never on times.
public enum Travels {
    public static let schengen: Set<String> = ["at", "be", "bg", "hr", "cz", "dk", "ee", "fi", "fr", "de", "gr", "hu", "is", "it", "lv", "li", "lt", "lu", "mt", "nl", "no", "pl", "pt", "ro", "sk", "si", "es", "se", "ch"]
    public static let schengenLimit = 90, schengenWindow = 180
    public enum Move: Equatable { case nothing, extend(Stay, toDay: Int64), create(Stay) }

    /// What to write down when the phone says it is in `country` today.
    public static func plan(last: Stay?, country: String?, today: Int64) -> Move {
        let c = (country ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if c.utf16.count != 2 { return .nothing }
        if let l = last, l.country == c {
            if l.endDay >= today { return .nothing }
            if today - l.endDay <= 30 { return .extend(l, toDay: today) }
        }
        return .create(Stay(country: c, startDay: today, endDay: today, auto: true))
    }

    static func daysOf(_ stays: [Stay], _ from: Int64, _ to: Int64, _ keep: (Stay) -> Bool) -> Set<Int64> {
        var out = Set<Int64>()
        for s in stays where keep(s) { let a = max(s.startDay, from), b = min(s.endDay, to); if a <= b { for d in a...b { out.insert(d) } } }
        return out
    }
    public static func daysAbroad(_ stays: [Stay], home: String?, yearStart: Int64, yearEnd: Int64) -> Int {
        let h = (home ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return daysOf(stays, yearStart, yearEnd) { h.isEmpty || $0.country != h }.count
    }
    public static func schengenUsed(_ stays: [Stay], today: Int64) -> Int { daysOf(stays, today - Int64(schengenWindow) + 1, today) { schengen.contains($0.country) }.count }
    public static func schengenLeft(_ stays: [Stay], today: Int64) -> Int { max(schengenLimit - schengenUsed(stays, today: today), 0) }
    public static func schengenNextRelief(_ stays: [Stay], today: Int64) -> Int64? { daysOf(stays, today - Int64(schengenWindow) + 1, today) { schengen.contains($0.country) }.min().map { $0 + Int64(schengenWindow) } }

    public struct CountrySummary: Equatable { public let country: String; public let days: Int; public let visits: Int; public let lastDay: Int64 }
    public static func history(_ stays: [Stay]) -> [CountrySummary] {
        var order: [String] = []; var groups: [String: [Stay]] = [:]
        for s in stays { if groups[s.country] == nil { order.append(s.country) }; groups[s.country, default: []].append(s) }
        let list = order.map { c -> CountrySummary in let l = groups[c]!; return CountrySummary(country: c, days: daysOf(l, Int64.min / 2, Int64.max / 2) { _ in true }.count, visits: l.count, lastDay: l.map { $0.endDay }.max()!) }
        return list.enumerated().sorted { $0.element.lastDay != $1.element.lastDay ? $0.element.lastDay > $1.element.lastDay : $0.offset < $1.offset }.map { $0.element }
    }
}
