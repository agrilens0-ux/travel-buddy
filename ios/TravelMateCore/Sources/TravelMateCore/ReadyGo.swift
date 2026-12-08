import Foundation

// Swift port of logic/ReadyGo.kt: "Ready to go?", the 16 checks of a trip in four groups. The screen gathers ReadyFacts, this file judges them.
// Days are day numbers (ExpiryLogic.epochDay).

public struct ReadyFacts: Equatable {
    public var country = "", countryName = ""
    public var languageNeeded = false, languageReady = false; public var languageName = ""
    public var speechApplicable = false, speechReady = false
    public var mapSaved = false, mapPlacesOnly = false
    public var planCount = 0
    public var currencyNeeded = false; public var ratesAgeDays: Int64? = nil
    /// Latest expiry day of a saved passport, or nil.
    public var passportExpiry: Int64? = nil
    /// A passport is saved (with or without an expiry date).
    public var hasPassportDoc = false
    public var hasVisaDoc = false, hasInsuranceDoc = false, hasFlightBooking = false, hasHotelDoc = false, hasHotelPin = false
    public var contacts = 0; public var medicalFilled = false
    public var backupDaysAgo: Int64? = nil; public var notificationsOn = false
    /// Keys of the checks the traveller ticked by hand for this trip.
    public var manual: Set<String> = []
    public init() {}
}

public enum ReadyGo {
    public static let gDocs = "Documents", gOffline = "Offline preparation", gMoney = "Money and connectivity", gSafety = "Safety"
    public static let groups = [gDocs, gOffline, gMoney, gSafety]

    public static let passport = "docs.passport", visa = "docs.visa", insurance = "docs.insurance", flight = "docs.flight", hotel = "docs.hotel"
    public static let language = "offline.language", speech = "offline.speech", maps = "offline.maps", itinerary = "offline.itinerary"
    public static let rates = "money.rates", forex = "money.forex", connect = "money.connect"
    public static let contacts = "safety.contacts", medical = "safety.medical", backup = "safety.backup", notify = "safety.notifications", kit = "safety.kit"

    /// Checks the traveller may tick by hand. For visa and insurance a saved document counts too.
    public static let manualKeys: Set<String> = [visa, insurance, forex, connect]
    public static func isManual(_ key: String) -> Bool { manualKeys.contains(key) }

    /// Passport rules the app has VERIFIED (country code to months needed after leaving). Deliberately empty, like Android.
    public static let verifiedPassportMonths: [String: Int] = [:]

    /// Where "Fix this" goes: (group, sub page) for the app's navigation, or nil.
    public static func fixFor(_ key: String) -> (String, String)? {
        switch key {
        case passport, visa, insurance, flight, hotel: return ("Trip", "Docs")
        case language, speech: return ("Translate", "Languages")
        case maps: return ("Trip", "Maps")
        case itinerary: return ("Trip", "Plan")
        case rates: return ("Money", "Currency")
        case contacts, medical, backup: return ("More", "Safety")
        case kit: return ("More", "Kit")
        case notify: return ("System", "Notifications")
        default: return nil
        }
    }

    /// The trip's last day: its end date, else today plus the planned days, else nil.
    public static func tripEnd(_ trip: Trip, today: Int64) -> Int64? {
        if trip.hasDates { return trip.endDay }
        return trip.plannedDays > 0 ? today + Int64(trip.plannedDays) - 1 : nil
    }

    static func plusMonths(_ day: Int64, _ months: Int) -> Int64 {
        let c = ExpiryLogic.civil(fromEpochDay: day)
        let total = c.year * 12 + (c.month - 1) + months
        let y = total / 12, m = total % 12 + 1
        var d = c.day
        while ExpiryLogic.epochDay(year: y, month: m, day: d) == nil { d -= 1 }
        return ExpiryLogic.epochDay(year: y, month: m, day: d)!
    }

    private static func days(_ n: Int64) -> String { n == 1 ? "day" : "days" }
    private static func countryLabel(_ t: Trip) -> String { t.country.isEmpty ? "This country" : t.country.uppercased() }

    public static func passportCheck(_ expiry: Int64?, _ trip: Trip, today: Int64, rules: [String: Int] = verifiedPassportMonths, hasDoc: Bool = false) -> ReadyCheck {
        let title = "Passport valid for this trip"
        guard let e = expiry else { return ReadyCheck(key: passport, title: title, ok: false, group: gDocs, detail: hasDoc ? "Your passport is saved, but it has no expiry date. Open it in Documents and add the date." : "No passport saved. Add it in Documents with its expiry date.") }
        let fmt = ExpiryLogic.format(e)
        if e <= today { return ReadyCheck(key: passport, title: title, ok: false, group: gDocs, detail: "Your passport expired on \(fmt).") }
        guard let end = tripEnd(trip, today: today) else {
            return ReadyCheck(key: passport, title: title, ok: false, group: gDocs, detail: "Expires \(fmt). Add the trip dates so I can compare it with your last day, and check this country's rule.")
        }
        if let months = rules[trip.country.lowercased()] {
            let need = plusMonths(end, months)
            return e >= need
                ? ReadyCheck(key: passport, title: title, ok: true, group: gDocs, detail: "Expires \(fmt). \(countryLabel(trip)) asks for \(months) months after you leave (until \(ExpiryLogic.format(need))): you have that.")
                : ReadyCheck(key: passport, title: title, ok: false, group: gDocs, detail: "Expires \(fmt), but \(countryLabel(trip)) asks for \(months) months after you leave (until \(ExpiryLogic.format(need))).")
        }
        let left = e - end
        return left > 0
            ? ReadyCheck(key: passport, title: title, ok: true, group: gDocs, detail: "Expires \(fmt), \(left) \(days(left)) after your trip ends on \(ExpiryLogic.format(end)). Check this country's rule: many want extra validity after you leave, and this app does not know it.")
            : ReadyCheck(key: passport, title: title, ok: false, group: gDocs, detail: "Expires \(fmt), which is before your trip ends on \(ExpiryLogic.format(end)). You could not travel on it for the whole trip.")
    }

    public static func evaluate(_ f: ReadyFacts, _ trip: Trip, today: Int64) -> [ReadyCheck] {
        let place = f.countryName.isEmpty ? "this trip" : f.countryName
        var out: [ReadyCheck] = []
        func add(_ k: String, _ t: String, _ ok: Bool, _ g: String, _ d: String) { out.append(ReadyCheck(key: k, title: t, ok: ok, group: g, detail: d)) }
        out.append(passportCheck(f.passportExpiry, trip, today: today, hasDoc: f.hasPassportDoc))
        let visaOk = f.hasVisaDoc || f.manual.contains(visa)
        add(visa, "Visa and entry requirements checked", visaOk, gDocs, f.hasVisaDoc ? "A visa is saved in Documents." : f.manual.contains(visa) ? "You ticked this as checked." : "Check the entry rules for \(place) on the official government site, then tick this or save the visa.")
        let insOk = f.hasInsuranceDoc || f.manual.contains(insurance)
        add(insurance, "Travel insurance", insOk, gDocs, f.hasInsuranceDoc ? "Insurance is saved in Documents." : f.manual.contains(insurance) ? "You ticked this as bought." : "Save the policy in Documents, or tick this once you have bought it.")
        add(flight, "Flight booking saved", f.hasFlightBooking, gDocs, f.hasFlightBooking ? "A ticket or flight is saved." : "Save your ticket in Documents, or add the flight to My plan.")
        add(hotel, "Hotel booking saved", f.hasHotelDoc || f.hasHotelPin, gDocs, f.hasHotelDoc ? "A hotel booking is saved in Documents." : f.hasHotelPin ? "Your hotel place is saved on the map." : "Save the hotel place (and its booking) so Take me back can find it.")

        add(language, "Language pack", !f.languageNeeded || f.languageReady, gOffline,
            !f.languageNeeded ? "English is widely used here, no pack needed." : f.languageReady ? "\(f.languageName) is downloaded. Translation works offline." : "Download \(f.languageName.isEmpty ? "the language" : f.languageName) so translation works with no signal.")
        add(speech, "Offline speech", !f.speechApplicable || f.speechReady, gOffline,
            !f.speechApplicable ? "Not needed, or no offline model exists for this language (the phone's speech service is used)." : f.speechReady ? "Installed. Speak and Talk can listen with no internet." : "Download it so Speak and Talk work with no internet.")
        add(maps, "Offline maps", f.mapSaved, gOffline,
            f.mapSaved ? "A map area is saved on this phone." : f.mapPlacesOnly ? "Only the list of places is saved, not the map pictures. Save the area again on the map." : "Save the city or the area around your hotel so the map shows with no signal.")
        add(itinerary, "Offline itinerary", f.planCount > 0, gOffline,
            f.planCount > 0 ? "\(f.planCount) \(f.planCount == 1 ? "item" : "items") in My plan, kept on this phone." : "Nothing in My plan yet. Add your flights, hotel and meetings.")

        let ratesOk = !f.currencyNeeded || (f.ratesAgeDays != nil && f.ratesAgeDays! <= 3)
        add(rates, "Exchange rates saved", ratesOk, gMoney,
            !f.currencyNeeded ? "Same currency as home." : f.ratesAgeDays == nil ? "No rates saved yet. Update once while online." : f.ratesAgeDays! <= 3 ? "Fresh (\(f.ratesAgeDays!) \(days(f.ratesAgeDays!)) old)." : "Saved \(f.ratesAgeDays!) days ago. Update while online.")
        add(forex, "Forex card or cash", f.manual.contains(forex), gMoney, f.manual.contains(forex) ? "You ticked this as sorted." : "The app cannot see this. Tick it once you have a card that works abroad or some cash.")
        add(connect, "Roaming or eSIM", f.manual.contains(connect), gMoney, f.manual.contains(connect) ? "You ticked this as sorted." : "The app cannot see this. Tick it once your roaming plan or eSIM is ready.")

        add(contacts, "Emergency contacts", f.contacts > 0, gSafety, f.contacts > 0 ? "\(f.contacts) saved." : "Add at least one person to call, in Menu > Backup and security.")
        add(medical, "Medical information", f.medicalFilled, gSafety, f.medicalFilled ? "Your medical card is filled in." : "Fill in blood group, allergies and medicines on your medical card.")
        let kitMissing = EmergencyKit.kitMissing(medicalFilled: f.medicalFilled, contacts: f.contacts, hasInsurance: f.hasInsuranceDoc || f.manual.contains(insurance))
        add(kit, "Emergency kit set up", kitMissing.isEmpty, gSafety, kitMissing.isEmpty ? "Medical card, emergency contact and insurance are all saved." : "Still missing: \(kitMissing.joined(separator: ", ")). Open Menu > Emergency kit.")
        add(backup, "Encrypted backup", f.backupDaysAgo != nil && f.backupDaysAgo! <= 30, gSafety,
            f.backupDaysAgo == nil ? "No backup yet. If the phone is lost, you would lose everything." : f.backupDaysAgo! <= 30 ? "Last backup \(f.backupDaysAgo!) \(days(f.backupDaysAgo!)) ago." : "Last backup was \(f.backupDaysAgo!) days ago.")
        add(notify, "Notifications enabled", f.notificationsOn, gSafety, f.notificationsOn ? "Plan and task reminders will reach you." : "Turn notifications on in phone Settings so reminders can reach you.")
        return out
    }

    public static func groupSummary(_ checks: [ReadyCheck], _ group: String) -> ReadySummary {
        let g = checks.filter { $0.group == group }; return ReadySummary(done: g.filter { $0.ok }.count, total: g.count)
    }
    public static func checksText(_ s: ReadySummary) -> String { "\(s.done) of \(s.total) \(s.total == 1 ? "check" : "checks")" }

    /// Manual ticks as one text: trip id to a set of keys. Only keys of `manualKeys` are ever kept.
    public static func parseManual(_ json: String?) -> [String: Set<String>] {
        guard let s = json, let d = s.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] else { return [:] }
        var m: [String: Set<String>] = [:]
        for (k, v) in o { if let a = v as? [Any] { m[k] = Set(a.compactMap { $0 as? String }.filter { manualKeys.contains($0) }) } }
        return m
    }
    public static func encodeManual(_ m: [String: Set<String>]) -> String {
        var o: [String: [String]] = [:]
        for (k, v) in m where !v.isEmpty { o[k] = v.sorted() }
        let d = try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys]); return d.flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
    }
    public static func withTick(_ m: [String: Set<String>], tripId: String, key: String, on: Bool) -> [String: Set<String>] {
        guard manualKeys.contains(key) else { return m }
        var r = m; var cur = m[tripId] ?? []
        if on { cur.insert(key) } else { cur.remove(key) }
        r[tripId] = cur; return r
    }
}
