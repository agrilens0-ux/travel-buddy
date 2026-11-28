import Foundation

/// The safety check-in: "I will be fine for the next 2 hours". If the time passes without "I'm okay", the app notifies, and one tap prepares a text to the trusted contact.
/// The app cannot send the text by itself, and cannot act if the phone is lost, off or without signal. Port of CheckInLogic.kt, proven by docs/ios/safety-vectors.json.
public enum CheckInLogic {
    public static let choices = [30, 60, 120, 240, 480]
    public static let followUpMin: Int64 = 15
    public static let minMinutes = 15, maxMinutes = 24 * 60

    public static func clamp(_ m: Int) -> Int { min(max(m, minMinutes), maxMinutes) }
    public static func stepUp(_ m: Int) -> Int { clamp(m + (m < 120 ? 15 : m < 480 ? 30 : 60)) }
    public static func stepDown(_ m: Int) -> Int { clamp(m - (m <= 120 ? 15 : m <= 480 ? 30 : 60)) }

    static func duration(_ m: Int64) -> String { m < 60 ? "\(m) min" : "\(m / 60) h" + (m % 60 != 0 ? " \(m % 60) min" : "") }
    public static func choiceLabel(_ m: Int) -> String { duration(Int64(m)) }

    /// "1 h 20 min left" before the deadline, "time is up 12 min ago" after it.
    public static func remainingText(deadline: Int64, now: Int64) -> String {
        let minutes = Int64((Double(deadline - now) / 60_000.0).rounded(.up))
        return minutes > 0 ? "\(duration(minutes)) left" : minutes < 0 ? "time is up \(duration(-minutes)) ago" : "time is up"
    }

    public static func isDue(deadline: Int64, now: Int64) -> Bool { now >= deadline }

    /// Adds time counting from the later of the old deadline and now, so extending an overdue check-in gives a full new period.
    public static func extended(deadline: Int64, now: Int64, addMinutes: Int) -> Int64 { max(deadline, now) + Int64(addMinutes) * 60_000 }

    public static func alertText(timeText: String, name: String, lat: Double?, lon: Double?, accuracyM: Float?, ageMinutes: Int64) -> String {
        let who = name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "" : " This is \(name)."
        var whereText: String
        if let la = lat, let lo = lon {
            let a = JFormat.fixed(la, 5), b = JFormat.fixed(lo, 5)
            let acc = accuracyM.map { ", accurate to about \(Int($0)) m" } ?? ""
            let old = ageMinutes >= 5 ? " (position from \(ageMinutes) minutes ago)" : ""
            whereText = " My last known location: https://www.openstreetmap.org/?mlat=\(a)&mlon=\(b)#map=17/\(a)/\(b) (\(a), \(b)\(acc))\(old)."
        } else { whereText = " I could not read my position." }
        return "I set a safety check-in for \(timeText) and have not confirmed that I am okay.\(who)\(whereText) Please try to call me. Sent from Travel Buddy."
    }

    public static let lostPhoneSteps = [
        "From another phone or a computer, open Apple's Find My (icloud.com/find). Play a sound, put it in Lost Mode, and if it is gone for good, erase it.",
        "Call your mobile provider and ask them to block the SIM. Ask about a replacement SIM or eSIM.",
        "From a safe device, change the password of your Apple ID and email first, then banking and other important accounts.",
        "Call your bank or card company to freeze the cards that were on the phone or in its wallet app.",
        "Report it to the local police and keep the written report. Your insurance will ask for it.",
        "Tell your hotel and your trusted contact, and tell your employer if it holds work data.",
        "On a new phone, install Travel Buddy and restore your encrypted backup. The data on the lost phone is protected by your passcode.",
    ]

    public static let prepSteps = [
        "Find My iPhone is switched on (Settings > your name > Find My).",
        "A passcode is set, and Travel Buddy has its own PIN.",
        "My phone's IMEI number is written down somewhere safe (dial *#06# to see it).",
        "My bank's and cards' emergency phone numbers are saved outside the phone (on paper or with a friend).",
        "I have made a recent encrypted backup in Travel Buddy.",
    ]
}

public struct EmergencyNumber: Equatable { public let label: String, number: String }

/// Offline emergency numbers. Numbers can change, so the screen always tells the user to confirm locally. Unknown countries fall back to 112.
public enum EmergencyData {
    static let universal = EmergencyNumber(label: "General emergency (works on most mobile networks)", number: "112")
    static func e(_ p: (String, String)...) -> [EmergencyNumber] { p.map { EmergencyNumber(label: $0.0, number: $0.1) } }
    static let eu112 = e(("General emergency", "112"))

    static let byCountry: [String: [EmergencyNumber]] = [
        "us": e(("Police / Ambulance / Fire", "911")), "ca": e(("Police / Ambulance / Fire", "911")),
        "mx": e(("Emergency", "911")), "ph": e(("Emergency", "911")),
        "gb": e(("Police / Ambulance / Fire", "999"), ("Also works", "112")),
        "ie": e(("Police / Ambulance / Fire", "112"), ("Also works", "999")),
        "au": e(("Police / Ambulance / Fire", "000"), ("From a mobile", "112")),
        "nz": e(("Police / Ambulance / Fire", "111")),
        "in": e(("Emergency (all services)", "112"), ("Police", "100"), ("Fire", "101"), ("Ambulance", "102"), ("Ambulance (most states)", "108")),
        "vn": e(("Police", "113"), ("Fire", "114"), ("Ambulance", "115")),
        "th": e(("Police", "191"), ("Ambulance / Medical", "1669"), ("Fire", "199"), ("Tourist police", "1155")),
        "id": e(("Emergency", "112"), ("Police", "110")),
        "my": e(("Police / Ambulance / Fire", "999"), ("From a mobile", "112")),
        "sg": e(("Police", "999"), ("Ambulance / Fire", "995")),
        "jp": e(("Police", "110"), ("Ambulance / Fire", "119")),
        "kr": e(("Police", "112"), ("Ambulance / Fire", "119")),
        "cn": e(("Police", "110"), ("Ambulance", "120"), ("Fire", "119")),
        "hk": e(("Police / Ambulance / Fire", "999")),
        "tw": e(("Police", "110"), ("Ambulance / Fire", "119")),
        "ae": e(("Police", "999"), ("Ambulance", "998"), ("Fire", "997")),
        "sa": e(("Emergency", "911"), ("Police", "999"), ("Ambulance", "997"), ("Fire", "998")),
        "qa": e(("Police / Ambulance / Fire", "999")), "kw": e(("Emergency", "112")),
        "il": e(("Police", "100"), ("Ambulance", "101"), ("Fire", "102")),
        "tr": e(("Emergency", "112")), "ua": e(("Emergency", "112")),
        "ru": e(("Emergency", "112"), ("Police", "102"), ("Ambulance", "103"), ("Fire", "101")),
        "fr": e(("Emergency", "112"), ("Police", "17"), ("Ambulance", "15"), ("Fire", "18")),
        "de": e(("Fire / Ambulance", "112"), ("Police", "110")),
        "ch": e(("Police", "117"), ("Fire", "118"), ("Ambulance", "144"), ("Also works", "112")),
        "no": e(("Police", "112"), ("Fire", "110"), ("Ambulance", "113")),
        "br": e(("Police", "190"), ("Ambulance", "192"), ("Fire", "193")),
        "cl": e(("Police", "133"), ("Ambulance", "131"), ("Fire", "132")),
        "co": e(("Emergency", "123")), "ar": e(("Emergency", "911")),
        "za": e(("Police", "10111"), ("Ambulance", "10177"), ("From a mobile", "112")),
        "ke": e(("Police / Ambulance / Fire", "999"), ("Also works", "112")),
        "ng": e(("Emergency", "112")), "tz": e(("Emergency", "112")),
        "pk": e(("Police", "15"), ("Rescue", "1122")), "bd": e(("Police / Ambulance / Fire", "999")),
        "lk": e(("Police", "119"), ("Ambulance", "1990")),
        "es": eu112, "it": eu112, "nl": eu112, "be": eu112, "at": eu112, "pl": eu112,
        "cz": eu112, "hu": eu112, "ro": eu112, "gr": eu112, "se": eu112, "dk": eu112,
        "fi": eu112, "pt": eu112,
    ]

    static func key(_ iso: String?) -> String { (iso ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
    public static func forCountry(_ iso: String?) -> [EmergencyNumber] { byCountry[key(iso)] ?? [universal] }
    public static func isKnown(_ iso: String?) -> Bool { byCountry[key(iso)] != nil }

    public static let helpPhrases = [
        "I need help.", "I need a doctor.", "Please call an ambulance.", "Please call the police.",
        "I am lost. Please help me get to a safe place.", "I have lost my passport.",
        "I am allergic to certain medicine. Please take me to a hospital.",
    ]
}
