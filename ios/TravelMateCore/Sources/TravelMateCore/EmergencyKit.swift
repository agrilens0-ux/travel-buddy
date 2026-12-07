import Foundation

// Swift port of logic/EmergencyKit.kt (pure rules) and data/KitStore.kt. Four jobs: what the emergency card may show, the "where I am" text,
// the big-text phrases, and the "if something is lost" steps. Facts about embassies are in IndiaMissions (docs/factcheck/emergency.md).
// iPhone difference: iOS cannot show app text on a locked screen, so the card is an in-app page (and Apple's Medical ID is pointed to).

public enum KitField: String, CaseIterable {
    case name = "NAME", blood = "BLOOD", allergies = "ALLERGIES", conditions = "CONDITIONS", medicines = "MEDICINES", contacts = "CONTACTS", language = "LANGUAGE", hotel = "HOTEL"
    public var label: String {
        switch self {
        case .name: return "Name"; case .blood: return "Blood group"; case .allergies: return "Allergies"; case .conditions: return "Medical conditions"
        case .medicines: return "Medicines"; case .contacts: return "Emergency contacts"; case .language: return "Language I speak"; case .hotel: return "Hotel name and address"
        }
    }
}

/// The real values, taken from the medical card, contacts, the active trip and the traveller's own text.
public struct KitSource {
    public var name = "", blood = "", allergies = "", conditions = "", medicines = ""
    public var contacts: [(String, String)] = []      // name, phone
    public var language = "", hotel = ""
    public init(name: String = "", blood: String = "", allergies: String = "", conditions: String = "", medicines: String = "", contacts: [(String, String)] = [], language: String = "", hotel: String = "") {
        self.name = name; self.blood = blood; self.allergies = allergies; self.conditions = conditions; self.medicines = medicines; self.contacts = contacts; self.language = language; self.hotel = hotel
    }
}

public enum EmergencyKit {
    /// What a paramedic needs first. Conditions, language and hotel stay off until the traveller ticks them.
    public static let defaultVisible: Set<KitField> = [.name, .blood, .allergies, .medicines, .contacts]

    public static let genericTitle = "Emergency information"
    public static let genericText = "No personal details are shown on this screen. If you found this phone and someone needs help, call the local emergency number."
    public static let notifText = "Tap for emergency information"

    public struct Line: Equatable { public let label, value: String }

    /// Only the ticked fields, only the ones that have a value, in a fixed order.
    public static func visibleLines(_ src: KitSource, _ visible: Set<KitField>) -> [Line] {
        var out: [Line] = []
        for f in KitField.allCases where visible.contains(f) {
            let v: String
            switch f {
            case .name: v = src.name; case .blood: v = src.blood; case .allergies: v = src.allergies
            case .conditions: v = src.conditions; case .medicines: v = src.medicines
            case .contacts: v = src.contacts.filter { !$0.1.trimmingCharacters(in: .whitespaces).isEmpty }.map { "\($0.0): \($0.1)" }.joined(separator: "\n")
            case .language: v = src.language; case .hotel: v = src.hotel
            }
            let t = v.trimmingCharacters(in: .whitespacesAndNewlines)
            if !t.isEmpty { out.append(Line(label: f.label, value: t)) }
        }
        return out
    }

    public static func encodeFields(_ s: Set<KitField>) -> String { KitField.allCases.filter { s.contains($0) }.map { $0.rawValue }.joined(separator: ",") }
    public static func decodeFields(_ t: String?) -> Set<KitField> {
        guard let t = t else { return defaultVisible }
        return Set(t.split(separator: ",", omittingEmptySubsequences: false).compactMap { n in KitField.allCases.first { $0.rawValue == n } })
    }

    // ---- last known place ----

    /// A position and when the phone saw it (milliseconds since 1970).
    public struct Place: Equatable {
        public let lat, lon: Double; public let accuracyM: Double?; public let timeMillis: Int64
        public init(lat: Double, lon: Double, accuracyM: Double?, timeMillis: Int64) { self.lat = lat; self.lon = lon; self.accuracyM = accuracyM; self.timeMillis = timeMillis }
    }

    /// "just now", "12 min ago", "2 h ago", "3 days ago".
    public static func ageText(_ ageMs: Int64) -> String {
        let m = max(ageMs / 60_000, 0)
        if m < 2 { return "just now" }
        if m < 60 { return "\(m) min ago" }
        if m < 48 * 60 { return "\(m / 60) h ago" }
        return "\(m / (24 * 60)) days ago"
    }

    public static func coords(_ lat: Double, _ lon: Double) -> String { String(format: "%.5f, %.5f", locale: Locale(identifier: "en_US_POSIX"), lat, lon) }
    /// A link that opens in any maps app or browser and still carries the right numbers as text when there is no internet.
    public static func mapsLink(_ lat: Double, _ lon: Double) -> String { String(format: "https://maps.google.com/?q=%.5f,%.5f", locale: Locale(identifier: "en_US_POSIX"), lat, lon) }

    /// The text sent to a trusted contact. `timeText` is the clock time already formatted for the phone's zone.
    public static func locationMessage(_ p: Place, nowMillis: Int64, timeText: String, name: String = "", hotel: String = "", live: Bool = false) -> String {
        let who = name.trimmingCharacters(in: .whitespaces).isEmpty ? "" : " This is \(name.trimmingCharacters(in: .whitespaces))."
        let acc = p.accuracyM.map { ", accurate to about \(Int($0)) m" } ?? ""
        let age = max(nowMillis - p.timeMillis, 0)
        let when = (live || age < 2 * 60_000) ? "at \(timeText)" : "last known place, seen at \(timeText) (\(ageText(age)))"
        let stay = hotel.trimmingCharacters(in: .whitespaces).isEmpty ? "" : " I am staying at: \(hotel.trimmingCharacters(in: .whitespaces))."
        return "I need help.\(who) My position \(when): \(mapsLink(p.lat, p.lon)) (\(coords(p.lat, p.lon))\(acc)).\(stay) Sent from Travel Buddy."
    }

    /// Message with no position at all, so the contact at least knows to call back.
    public static func noPositionMessage(name: String = "", hotel: String = "") -> String {
        let who = name.trimmingCharacters(in: .whitespaces).isEmpty ? "" : " This is \(name.trimmingCharacters(in: .whitespaces))."
        let stay = hotel.trimmingCharacters(in: .whitespaces).isEmpty ? "" : " I am staying at: \(hotel.trimmingCharacters(in: .whitespaces))."
        return "I need help.\(who) My phone could not find my position.\(stay) Please call me. Sent from Travel Buddy."
    }

    // ---- big-text phrases ----

    public struct Phrase: Equatable { public let english: String; public let extra: String
        init(_ english: String, _ extra: String = "") { self.english = english; self.extra = extra } }

    /// The phrases, in English. `allergies` and `phone` are the traveller's own words.
    public static func phrases(allergies: String, phone: String) -> [Phrase] {
        var out: [Phrase] = []
        out.append(Phrase("I need a doctor."))
        out.append(Phrase("Please call the police."))
        var a = allergies.trimmingCharacters(in: .whitespacesAndNewlines)
        if !a.isEmpty { while a.hasSuffix(".") { a.removeLast() }; out.append(Phrase("I am allergic to \(a).")) }
        out.append(Phrase("I am lost."))
        out.append(Phrase("Please call this number.", phone.trimmingCharacters(in: .whitespacesAndNewlines)))
        out.append(Phrase("Where is the hospital?"))
        out.append(Phrase("Where is the pharmacy?"))
        out.append(Phrase("Where is the embassy?"))
        return out
    }

    // ---- if something is lost ----

    public struct Situation: Equatable { public let key, title: String }

    public static let situations = [
        Situation(key: "passport", title: "Lost passport"), Situation(key: "phone", title: "Lost phone"), Situation(key: "wallet", title: "Lost wallet or cards"),
        Situation(key: "bag", title: "Stolen bag"), Situation(key: "medical", title: "Medical emergency abroad"), Situation(key: "detained", title: "Arrested or detained"),
        Situation(key: "disaster", title: "Natural disaster"),
    ]

    /// What the app already knows for the active trip. Every field may be empty; steps never invent a value.
    public struct Context {
        public var countryName = "", insurer = "", insurancePhone = "", hotel = ""
        public var numbers: [EmergencyNumber] = []
        public var hasPolicy = false
        public var cardNotes: [String] = []
        public var mission: IndiaMissions.Mission? = nil
        public init(countryName: String = "", numbers: [EmergencyNumber] = [], insurer: String = "", insurancePhone: String = "", hasPolicy: Bool = false, cardNotes: [String] = [], hotel: String = "", mission: IndiaMissions.Mission? = nil) {
            self.countryName = countryName; self.numbers = numbers; self.insurer = insurer; self.insurancePhone = insurancePhone; self.hasPolicy = hasPolicy; self.cardNotes = cardNotes; self.hotel = hotel; self.mission = mission
        }
    }

    static func numberText(_ c: Context) -> String { c.numbers.isEmpty ? "the local emergency number" : c.numbers.map { "\($0.label) \($0.number)" }.joined(separator: ", ") }

    static func embassyStep(_ c: Context, _ forWhat: String) -> String {
        if let m = c.mission { return "Contact the \(m.name), \(m.city), \(forWhat). Address and phone are below." }
        return "Contact your own country's embassy or consulate \(forWhat). Use your government's official travel advice site to find it (a template for other nationalities is below)."
    }

    /// Short, numbered, at most 6 steps each.
    public static func steps(_ key: String, _ c: Context) -> [String] {
        let whereText = c.countryName.isEmpty ? "here" : "in \(c.countryName)"
        let ins: String
        if !c.insurancePhone.isEmpty { ins = "Call your insurer\(c.insurer.isEmpty ? "" : " (\(c.insurer))") on \(c.insurancePhone)." }
        else if c.hasPolicy { ins = "Call your insurer: the policy is in Documents." }
        else { ins = "If you have travel insurance, call its 24 hour helpline." }
        let hotelPart = c.hotel.isEmpty ? "" : " (\(c.hotel))"
        switch key {
        case "passport": return [
            "Report it to the local police \(whereText) and ask for a written report. Police: \(numberText(c)).",
            embassyStep(c, "for an emergency travel document"),
            "Bring the police report, any copy or photo of the passport (see My documents below) and passport photos.",
            "Tell your hotel\(hotelPart), and your airline if you fly soon.",
            "If a visa was inside it, ask the embassy how to replace that too.",
        ]
        case "phone": return [
            "From another phone, call your own number and ask whoever answers to keep it safe.",
            "Use the phone's find-my-device website on another device to lock or erase it.",
            "Call your mobile company to block the SIM.",
            "Change the password of your email and of your payment apps.",
            "Report it to the police \(whereText) if it was stolen. You need the report for insurance.",
            "Your Travel Buddy data is protected by its PIN. Restore it from your backup on a new phone.",
        ]
        case "wallet": return [
            "Call your bank or card company at once to block every card." + (c.cardNotes.isEmpty ? " Use the number on their website or app." : " Your saved numbers are below."),
            "Write down which cards were in it and when you last used them.",
            "Report it to the local police \(whereText) and get a written report.",
            "Check your bank app for payments you did not make.",
            "Ask your hotel or a nearby bank how to get cash sent to you.",
        ]
        case "bag":
            let e = embassyStep(c, "for an emergency travel document")
            return [
                "Go somewhere safe and public. Do not follow the thief.",
                "Report it to the police \(whereText). Police: \(numberText(c)). Get a written report.",
                "Block cards and lock the phone if they were inside (see Lost phone and Lost wallet).",
                "If the passport was inside, " + e.prefix(1).lowercased() + e.dropFirst(),
                "Tell your hotel and your insurer. Keep the report for the claim.",
            ]
        case "medical": return [
            "Call the local emergency number: \(numberText(c)).",
            "Show your emergency card (button on the Emergency kit page) to the doctor or ambulance crew.",
            ins,
            "Keep every bill and report for the insurance claim.",
            "Tell your emergency contact. Use Send my location if you need help to find you.",
        ]
        case "detained": return [
            "Stay calm. Do not resist or argue.",
            "Say clearly that you want to contact your embassy or consulate. " + (c.mission.map { "The \($0.name) is below." } ?? "Use your government's official travel advice site to find it."),
            "Ask for a lawyer and an interpreter. Do not sign anything you do not understand.",
            "Give your passport name and your hotel\(hotelPart). Ask that someone you trust is told.",
            "Write down names, times and places as soon as you can.",
        ]
        case "disaster": return [
            "Get to a safe place first. Follow local police and official instructions. Emergency: \(numberText(c)).",
            "Send a short text to your contact (Send my location). Texts often work when calls do not.",
            "Save phone battery: lower the brightness and close other apps.",
            "Keep your passport and phone with you. Fill a bottle with water if you can.",
            embassyStep(c, "to say you are safe"),
        ]
        default: return []
        }
    }

    /// Documents that may be shown in the checklist: titles only. Numbers appear only after the traveller taps.
    public static func isCardBlockDoc(type: String, title: String) -> Bool {
        let t = title.lowercased()
        return type != "Loyalty card" && (t.contains("card") || t.contains("bank") || t.contains("block"))
    }

    /// "Emergency kit set up" for the Ready check: medical card, a contact and insurance.
    public static func kitMissing(medicalFilled: Bool, contacts: Int, hasInsurance: Bool) -> [String] {
        var out: [String] = []
        if !medicalFilled { out.append("medical card") }
        if contacts <= 0 { out.append("an emergency contact") }
        if !hasInsurance { out.append("insurance") }
        return out
    }
}

/// Settings of the Emergency kit, in the settings file `tm_ekit` (erased by Erase all data, never in a backup, see WipeList).
/// The decoy gets an empty in-memory store, so decoy mode never reads or writes the real card.
public final class KitStore {
    public static let prefs = "tm_ekit"
    private let kv: KeyValue
    public init(_ kv: KeyValue) { self.kv = kv }

    /// The card copy shown by the kit page on or off. Off by default.
    public var cardOn: Bool { get { kv.get("card_on") == "1" } set { kv.put("card_on", newValue ? "1" : nil) } }
    public var visible: Set<KitField> { get { EmergencyKit.decodeFields(kv.get("fields")) } set { kv.put("fields", EmergencyKit.encodeFields(newValue)) } }
    /// Free text: the language the traveller speaks (not in the medical card).
    public var language: String {
        get { kv.get("language") ?? "" }
        set { let t = newValue.trimmingCharacters(in: .whitespacesAndNewlines); kv.put("language", t.isEmpty ? nil : t) }
    }
    /// Remember the last good position while the traveller has location open. Off by default. Switching off deletes the position.
    public var rememberFix: Bool {
        get { kv.get("remember_fix") == "1" }
        set { kv.put("remember_fix", newValue ? "1" : nil); if !newValue { kv.put("fix", nil) } }
    }

    public func lastFix() -> EmergencyKit.Place? {
        guard let s = kv.get("fix"), let d = s.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any],
              let lat = o["lat"] as? Double, let lon = o["lon"] as? Double, let t = (o["t"] as? NSNumber)?.int64Value else { return nil }
        return EmergencyKit.Place(lat: lat, lon: lon, accuracyM: o["acc"] as? Double, timeMillis: t)
    }

    /// Saves `p` only when the feature is on and `p` is newer than what is saved. Returns true when it saved.
    @discardableResult public func saveFix(_ p: EmergencyKit.Place) -> Bool {
        if !rememberFix { return false }
        if let old = lastFix(), old.timeMillis >= p.timeMillis { return false }
        var o: [String: Any] = ["lat": p.lat, "lon": p.lon, "t": p.timeMillis]
        if let a = p.accuracyM { o["acc"] = a }
        guard let d = try? JSONSerialization.data(withJSONObject: o), let s = String(data: d, encoding: .utf8) else { return false }
        kv.put("fix", s)
        return true
    }

    /// The saved copy of the ticked card fields.
    public func card() -> [EmergencyKit.Line] {
        guard let s = kv.get("card"), let d = s.data(using: .utf8), let a = (try? JSONSerialization.jsonObject(with: d)) as? [[String]] else { return [] }
        return a.compactMap { $0.count == 2 ? EmergencyKit.Line(label: $0[0], value: $0[1]) : nil }
    }
    public func saveCard(_ lines: [EmergencyKit.Line]) {
        if lines.isEmpty { kv.put("card", nil); return }
        if let d = try? JSONSerialization.data(withJSONObject: lines.map { [$0.label, $0.value] }), let s = String(data: d, encoding: .utf8) { kv.put("card", s) }
    }
    /// Switching the card off removes the copy at once.
    public func clearCard() { saveCard([]) }
}
