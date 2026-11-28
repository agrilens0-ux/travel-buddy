import Foundation

// Swift port of NumberWords, VoiceParser, ArrivalLogic, the offline Assistant and UniversalSearch.
// Proven by docs/ios/assistant-vectors.json (made by the Android code).

enum Txt {
    static func isDigit(_ c: Character) -> Bool { c.unicodeScalars.allSatisfy { $0.properties.generalCategory == .decimalNumber } }
    static func cap(_ s: String) -> String { let t = s.trimmingCharacters(in: .whitespacesAndNewlines); guard let f = t.first else { return t }; return String(f).uppercased() + t.dropFirst() }
    static func trimChars(_ s: String, _ set: String) -> String {
        var a = Substring(s); while let f = a.first, set.contains(f) { a = a.dropFirst() }; while let l = a.last, set.contains(l) { a = a.dropLast() }; return String(a)
    }
    static func split(_ s: String, _ re: NSRegularExpression) -> [String] {
        let ns = s as NSString; var out: [String] = []; var last = 0
        for m in re.matches(in: s, range: NSRange(location: 0, length: ns.length)) { out.append(ns.substring(with: NSRange(location: last, length: m.range.location - last))); last = m.range.location + m.range.length }
        out.append(ns.substring(from: last)); return out
    }
    static let ws = "[ \\t\\n\\x{0B}\\x{0C}\\r]"
}

/// Turns English number words into digits, so a spoken "twenty five thousand dong" is read like "25000 dong".
public enum NumberWords {
    static let small: [String: Int64] = ["one": 1, "two": 2, "three": 3, "four": 4, "five": 5, "six": 6, "seven": 7, "eight": 8, "nine": 9, "ten": 10, "eleven": 11, "twelve": 12, "thirteen": 13, "fourteen": 14, "fifteen": 15, "sixteen": 16, "seventeen": 17, "eighteen": 18, "nineteen": 19]
    static let tens: [String: Int64] = ["twenty": 20, "thirty": 30, "forty": 40, "fourty": 40, "fifty": 50, "sixty": 60, "seventy": 70, "eighty": 80, "ninety": 90]
    static let scales: [String: Int64] = ["thousand": 1_000, "million": 1_000_000, "billion": 1_000_000_000]
    static func isNumberWord(_ w: String) -> Bool { small[w] != nil || tens[w] != nil || w == "hundred" || scales[w] != nil }
    static let token = Rx.make("[A-Za-z']+|[^A-Za-z']+")
    static func joins(_ sep: String) -> Bool { !sep.isEmpty && sep.allSatisfy { $0 == " " || $0 == "-" } }

    static func fits(_ w: String, _ cur: Int64, _ first: Bool) -> Bool {
        let low = cur % 100
        if scales[w] != nil { return first || cur > 0 }
        if w == "hundred" { return first || (1...99).contains(cur) }
        if tens[w] != nil || (small[w] != nil && small[w]! >= 10) { return low == 0 }
        return low == 0 || (low >= 20 && low % 10 == 0)
    }

    public static func replace(_ text: String) -> String {
        let ns = text as NSString
        let parts = token.matches(in: text, range: NSRange(location: 0, length: ns.length)).map { ns.substring(with: $0.range) }
        var out = ""; var i = 0
        while i < parts.count { if let r = readRun(parts, i) { out += String(r.0); i = r.1 } else { out += parts[i]; i += 1 } }
        return out
    }

    static func readRun(_ parts: [String], _ start: Int) -> (Int64, Int)? {
        let firstWord = parts[start].lowercased()
        if (firstWord == "hundred" || scales[firstWord] != nil), start > 0, let l = Txt.trimChars(parts[start - 1], " -").last, Txt.isDigit(l) { return nil }    // "2 million" already has its digits
        var j = start; var total: Int64 = 0, cur: Int64 = 0; var any = false; var end = start
        if parts[j].lowercased() == "a" {
            let sep = j + 1 < parts.count ? parts[j + 1] : nil; let nxt = j + 2 < parts.count ? parts[j + 2].lowercased() : nil
            guard let s = sep, let n = nxt, joins(s), n == "hundred" || scales[n] != nil else { return nil }
            cur = 1; j += 2
        }
        var first = cur == 0
        while j < parts.count {
            let w = parts[j].lowercased()
            if !isNumberWord(w) || !fits(w, cur, first) { break }
            if let v = small[w] { cur += v } else if let v = tens[w] { cur += v } else if w == "hundred" { cur = (cur == 0 ? 1 : cur) * 100 } else { total += (cur == 0 ? 1 : cur) * scales[w]!; cur = 0 }
            any = true; first = false; end = j + 1
            guard j + 1 < parts.count, joins(parts[j + 1]), j + 2 < parts.count else { break }
            let nxt = parts[j + 2].lowercased()
            if isNumberWord(nxt) { j += 2; continue }
            if nxt == "and", j + 3 < parts.count, joins(parts[j + 3]), j + 4 < parts.count, isNumberWord(parts[j + 4].lowercased()) { j += 4; continue }
            break
        }
        let value = total + cur
        return any && value > 0 ? (value, end) : nil
    }
}

public struct ExpenseDraft: Equatable { public let title: String; public let amountMinor: Int64; public let currency: String; public let paidBy: String; public let people: [String] }

/// What a spoken sentence like "lunch 500 dong split with Raj" turns into. The user always confirms it.
public enum VoiceParser {
    static let currencyWords: [String: String] = [
        "dong": "VND", "vnd": "VND", "dollar": "USD", "dollars": "USD", "usd": "USD", "bucks": "USD", "rupee": "INR", "rupees": "INR", "inr": "INR", "euro": "EUR", "euros": "EUR", "eur": "EUR",
        "baht": "THB", "thb": "THB", "yen": "JPY", "jpy": "JPY", "pound": "GBP", "pounds": "GBP", "gbp": "GBP", "ringgit": "MYR", "myr": "MYR", "rupiah": "IDR", "idr": "IDR", "won": "KRW", "krw": "KRW",
        "yuan": "CNY", "rmb": "CNY", "cny": "CNY", "dirham": "AED", "dirhams": "AED", "aed": "AED", "sgd": "SGD", "aud": "AUD", "cad": "CAD", "chf": "CHF", "franc": "CHF", "francs": "CHF",
    ]
    public static func currencyCode(for w: String) -> String? { currencyWords[w.lowercased()] }

    static let amount = Rx.make("([0-9][0-9,]*(?:\\.[0-9]+)?)\(Txt.ws)*(k|thousand|million|m)?\\b", .caseInsensitive)
    static let people = Rx.make("\\b(?:split(?:\(Txt.ws)+it)?(?:\(Txt.ws)+with)?|shared?\(Txt.ws)+with|with)\(Txt.ws)+([a-z][a-z' ,&-]*)", .caseInsensitive)
    static let paidBy = Rx.make("\\bpaid\(Txt.ws)+by\(Txt.ws)+([a-z]+)", .caseInsensitive)
    static let namePaid = Rx.make("^\(Txt.ws)*([a-z]+)\(Txt.ws)+paid\\b", .caseInsensitive)
    static let filler: Set<String> = ["spent", "spend", "paid", "pay", "for", "on", "at", "a", "an", "the", "i", "my", "was", "cost", "costs", "it", "and", "split", "with", "of"]
    static let spaces = Rx.make("\(Txt.ws)+"), nonWord = Rx.make("[^A-Za-z0-9_]+"), nonLetter = Rx.make("[^A-Za-z']+"), sepRx = Rx.make("\(Txt.ws)*(?:,|&|\\band\\b)\(Txt.ws)*")

    static func firstWord(_ s: String) -> String? { Txt.split(s.trimmingCharacters(in: .whitespacesAndNewlines), spaces).first.map { Txt.trimChars($0.lowercased(), ",.") } }

    /// Returns nil if no amount could be found.
    public static func parse(_ text: String, defaultCurrency: String) -> ExpenseDraft? {
        let raw = NumberWords.replace(text.trimmingCharacters(in: .whitespacesAndNewlines))
        if raw.isEmpty { return nil }
        let ns = raw as NSString
        func valueOf(_ m: NSTextCheckingResult) -> Double? {
            guard var v = Double(ns.substring(with: m.range(at: 1)).replacingOccurrences(of: ",", with: "")) else { return nil }
            let unit = m.range(at: 2).location == NSNotFound ? "" : ns.substring(with: m.range(at: 2)).lowercased()
            if unit == "k" || unit == "thousand" { v *= 1_000 } else if unit == "million" || unit == "m" { v *= 1_000_000 }
            return v > 0 && v.isFinite && v <= 1_000_000_000_000.0 ? v : nil
        }
        func wordAfter(_ m: NSTextCheckingResult) -> String? { let s = m.range.location + m.range.length; return firstWord(ns.substring(with: NSRange(location: s, length: min(ns.length - s, 24)))) }
        let found = Array(amount.matches(in: raw, range: NSRange(location: 0, length: ns.length)).prefix(60)).filter { valueOf($0) != nil }
        var pick: NSTextCheckingResult? = found.first { m in wordAfter(m).map { currencyWords[$0] != nil } ?? false }
        if pick == nil { for m in found { if pick == nil || valueOf(m)! > valueOf(pick!)! { pick = m } } }
        guard let a = pick else { return nil }
        let value = valueOf(a)!; let minor = JFormat.round(value * 100)
        let aEnd = a.range.location + a.range.length
        let after = firstWord(ns.substring(from: aEnd))
        let currency = after.flatMap { currencyWords[$0] } ?? Txt.split(raw, nonWord).compactMap { currencyWords[$0.lowercased()] }.first ?? defaultCurrency

        var others: [String] = []; var rest = raw
        if let m = people.firstMatch(in: raw, range: NSRange(location: 0, length: ns.length)) {
            others = Txt.split(ns.substring(with: m.range(at: 1)), sepRx).map { Txt.trimChars($0.trimmingCharacters(in: .whitespacesAndNewlines), ".,") }
                .filter { !$0.isEmpty && !["me", "myself", "us", "everyone"].contains($0.lowercased()) && $0.utf16.count <= 20 }.map(Txt.cap)
            rest = ns.replacingCharacters(in: m.range, with: "")
        }
        var payer = "Me"
        let rns = rest as NSString
        if let m = paidBy.firstMatch(in: rest, range: NSRange(location: 0, length: rns.length)) ?? namePaid.firstMatch(in: rest, range: NSRange(location: 0, length: rns.length)) {
            let who = rns.substring(with: m.range(at: 1))
            if !filler.contains(who.lowercased()) && who.lowercased() != "i" && !["me", "myself"].contains(who.lowercased()) { payer = Txt.cap(who) }
            rest = rns.replacingCharacters(in: m.range, with: "")
        }
        let aValue = ns.substring(with: a.range)
        if let r = rest.range(of: aValue) { rest.replaceSubrange(r, with: " ") }
        let words = Txt.split(rest, nonLetter).filter { !$0.isEmpty }.filter { !filler.contains($0.lowercased()) && currencyWords[$0.lowercased()] == nil }
        let joined = words.joined(separator: " ")
        let title = Txt.cap(joined.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Expense" : joined)
        var seen = Set<String>(); let all = (["Me"] + others + (payer != "Me" ? [payer] : [])).filter { seen.insert($0).inserted }
        return ExpenseDraft(title: title, amountMinor: minor, currency: currency, paidBy: payer, people: all)
    }
}

/// Decides when to offer "set everything up for the country you just arrived in".
public enum ArrivalLogic {
    public static func needsSetup(last: String?, current: String?) -> Bool {
        let c = (current ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if c.isEmpty { return false }
        return c != (last ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased() || last == nil
    }
    public static func flag(_ iso: String?) -> String {
        let c = Array((iso ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased().unicodeScalars)
        guard c.count == 2, c.allSatisfy({ $0.value >= 65 && $0.value <= 90 }) else { return "" }
        return String(String.UnicodeScalarView(c.map { Unicode.Scalar(0x1F1E6 + $0.value - 65)! }))
    }
}

public enum Target: String, CaseIterable {
    case CAMERA, CHAT, PHRASES, LANGUAGES, HOTEL_DIRECTIONS, MAPS, NEARBY, CURRENCY, EXPENSES, SOS, SAFETY, PLAN, DOCS, READY, ESSENTIALS, TIME, SETTINGS, PLANNER, CALL_EMERGENCY, SEARCH, CLIENTS, MEETINGS, INTEL, BACKUP, TALK, PACKING, TAXI, TRAVELS
}
public enum Intent: String, CaseIterable {
    case LOST_PASSPORT, THEFT, EMERGENCY, MEDICAL, NO_INTERNET, SIGN_OR_MENU, HOTEL, NEARBY, BUSINESS, CURRENCY, EXPENSE, NEXT_STEP, TIME, ESSENTIALS, TRANSLATE, BACKUP, CLIENT, MEETING, REMINDER, HOLIDAY, BATTERY, DOCUMENTS, TAXI, PACKING, TRAVELS, UNKNOWN
}
public struct Action: Equatable { public let label: String; public let target: Target; public let arg: String?
    public init(_ label: String, _ target: Target, _ arg: String? = nil) { self.label = label; self.target = target; self.arg = arg } }
public struct Reply: Equatable { public let text: String; public let actions: [Action]; public let local: Bool
    public init(_ text: String, _ actions: [Action], local: Bool = true) { self.text = text; self.actions = actions; self.local = local } }

public struct AssistantContext {
    public var online = true; public var country: String? = nil; public var hotelName: String? = nil; public var hotelKm: Double? = nil
    public var nextPlanTitle: String? = nil; public var nextPlanWhen: String? = nil; public var languageName: String? = nil; public var languageReady = false
    public var mapAreas = 0; public var savedAnswers = 0; public var ratesAgeDays: Int64? = nil; public var embassyNote: String? = nil; public var emergencyNumber: String? = nil
    public var convert: ((Double, String, String) -> Double?)? = nil
    public var homeCurrency = "USD"; public var localCurrency: String? = nil; public var notificationsOn = true; public var backupDaysAgo: Int64? = nil; public var batteryPercent: Int? = nil
    public init() {}
}

/// Reads what the traveller typed or said and decides what they want. Works offline, in milliseconds, using no AI tokens.
public enum Assistant {
    static func has(_ t: String, _ words: String...) -> Bool { words.contains { t.contains($0) } }
    static func hasDigit(_ t: String) -> Bool { t.contains { $0 >= "0" && $0 <= "9" } }

    /// Category word for "find ... nearby": FOOD, VEG, HOSPITAL, PHARMACY, ATM, TRANSPORT, POLICE or nil for "anything".
    public static func nearbyCategory(_ t: String) -> String? {
        if has(t, "vegetarian", "vegan", "veggie", " veg ") { return "VEG" }
        if has(t, "hospital", "doctor", "clinic", "emergency room") { return "HOSPITAL" }
        if has(t, "pharmacy", "chemist", "medicine", "drugstore") { return "PHARMACY" }
        if has(t, " atm ", " atms ", "cash machine", " bank ", " banks ", "withdraw") { return "ATM" }
        if has(t, " bus ", " buses ", " train ", " trains ", "metro", "subway", "station", " taxi ", " taxis ", "transport", " tram ") { return "TRANSPORT" }
        if has(t, "police") { return "POLICE" }
        if has(t, "restaurant", "food", " eat ", "lunch", "dinner", "breakfast", " cafe ", "coffee", "hungry") { return "FOOD" }
        return nil
    }

    static let notWord = Rx.make("[^\\p{L}\\p{N}' ]"), manySpaces = Rx.make("\(Txt.ws)+")
    /// Lower case, punctuation turned into spaces, one space between words and a space at both ends, so whole-word checks like " atm " work at the edges.
    public static func norm(_ text: String) -> String {
        let a = Rx.replace(notWord, in: text.lowercased()) { _ in " " }
        return " " + Rx.replace(manySpaces, in: a) { _ in " " }.trimmingCharacters(in: .whitespacesAndNewlines) + " "
    }

    public static func classify(_ text: String) -> Intent {
        let t = norm(text)
        if has(t, "lost my passport", "passport lost", "passport stolen", "stolen passport", "lost passport", "lost the passport", "passport is gone", "passport missing") { return .LOST_PASSPORT }
        if has(t, "robbed", "stolen", " stole ", "theft", "pickpocket", "lost my wallet", "lost my phone", "scammed", "mugged", "snatched", "wallet is gone", "phone is gone", "bag is gone", "wallet was taken", "phone was taken", "bag was taken") { return .THEFT }
        if ["help", "help me", "help me please", "please help", "please help me", "help help"].contains(t.trimmingCharacters(in: .whitespacesAndNewlines)) ||
            has(t, "emergency", " sos ", "in danger", "being attacked", "accident", "on fire", "ambulance", "call the police", "following me", "being followed", "feel unsafe", "i am scared", "i'm scared", "threatening me", "someone is chasing") { return .EMERGENCY }
        if has(t, " sick ", "i feel ill", " fever", "food poisoning", "allergic reaction", "i am injured", "chest pain", "can't breathe", "medical") { return .MEDICAL }
        if has(t, "no internet", "no signal", "no wifi", "no wi-fi", "no data", "no network", "offline", "can't connect", "cannot connect") { return .NO_INTERNET }
        if has(t, "taxi card", "show the driver", "show my driver", "tell the driver", "tell my driver", "need a taxi", "get a taxi", "take a taxi", "taxi driver") { return .TAXI }
        if has(t, "what should i pack", "what to pack", "packing list", "pack for", "what to bring", "before i leave", "before we leave", "checklist before", "before leaving") { return .PACKING }
        if has(t, "days abroad", "schengen", "how many days have i", "countries i have", "countries i visited", "my travels", "days left in europe", "days in europe") { return .TRAVELS }
        if has(t, "what does this sign", "this sign", "read this", "this menu", "what does this say", "scan this", "this label", "this board", "translate this photo") { return .SIGN_OR_MENU }
        if has(t, "my hotel", "to the hotel", "back to hotel", "way back", "hotel direction", "reach my hotel", "take me home", "go back to my", "i am lost", "i'm lost", "im lost", "i got lost", "where am i") { return .HOTEL }
        if has(t, "nearby", "near me", "around me", "closest", "nearest", "find a ", "find me", "where can i eat", "where is the nearest", "any ") && nearbyCategory(t) != nil { return .NEARBY }
        if has(t, "need a doctor", "see a doctor", "headache", "stomach ache", "stomachache", " vomit", "diarrh", "feel dizzy", " bleeding", "i am hurt", "i'm hurt", " unwell ", " allergy ", " pain ", "i hurt my", "twisted my ankle", " sprained ") { return .MEDICAL }
        if has(t, "schedule a meeting", "plan a meeting", "set up a meeting", "book a meeting", "new meeting", "add a meeting", "schedule a call", "meeting notes") { return .MEETING }
        if has(t, "business card", "scan a card", "scan card", "add a client", "new client", "add a contact", "my clients", "client list") { return .CLIENT }
        if has(t, "remind me", "set a reminder", "set reminder", "reminder for", "don't let me forget", "alarm for") { return .REMINDER }
        if has(t, "public holiday", "bank holiday", "is it a holiday", "holiday tomorrow", "holidays here", "shops closed", "shops open") { return .HOLIDAY }
        if has(t, "back up my", "backup", "back up", "export my data", "restore my data", "save my data", "check my backup") { return .BACKUP }
        if has(t, "battery", "phone is dying", "phone dying", "charge my phone", "power bank", "running out of power") { return .BATTERY }
        if has(t, "scan my ticket", "scan my booking", "scan a booking", "scan the booking", "my documents", "my tickets", "passport expire", "passport expiry", "visa expire", "my visa", "boarding pass") { return .DOCUMENTS }
        if has(t, "supplier", "my meeting", "negotiat", "contract", "my client", "buyer", "business conversation", "business meeting", "business talk") { return .BUSINESS }
        if (has(t, "convert", "exchange rate", "currency", " worth in", " in usd", " in inr", " in eur", "how much is") && hasDigit(t)) || has(t, "exchange rate", "convert") { return .CURRENCY }
        if has(t, "i spent", "add expense", "i paid", "expense", "split the", "split with") { return .EXPENSE }
        if has(t, "what next", "what should i do next", "next step", "what now", "my itinerary", "my plan", "what's next", "what is next", "plan for today") { return .NEXT_STEP }
        if has(t, "time difference", "jet lag", "jetlag", "call home", "time at home", "what time is it at home") { return .TIME }
        if has(t, "adapter", "plug", "voltage", "tipping", "how much to tip", "should i tip", "do i tip", "need to tip", "drive on", "dial code", "calling code") { return .ESSENTIALS }
        if has(t, "translate", "how do i say", "how to say", "say in", "how would i say") { return .TRANSLATE }
        return .UNKNOWN
    }

    public struct CurrencyAsk: Equatable { public let amount: Double; public let from: String; public let to: String }
    static let amt = Rx.make("([0-9][0-9,]*(?:\\.[0-9]+)?)\(Txt.ws)*(k|thousand|million)?"), nonLetterRun = Rx.make("[^\\p{L}]+")

    /// Pulls "50000 dong in usd", "how much is 20 usd in vnd" or "100 euros to rupees" out of a sentence.
    public static func currencyAsk(_ text: String, defaultFrom: String?, defaultTo: String) -> CurrencyAsk? {
        let t = NumberWords.replace(text.lowercased()); let ns = t as NSString
        guard let m = amt.firstMatch(in: t, range: NSRange(location: 0, length: ns.length)), var amount = Double(ns.substring(with: m.range(at: 1)).replacingOccurrences(of: ",", with: "")) else { return nil }
        let unit = m.range(at: 2).location == NSNotFound ? "" : ns.substring(with: m.range(at: 2))
        if unit == "k" || unit == "thousand" { amount *= 1_000 } else if unit == "million" { amount *= 1_000_000 }
        let codes = Txt.split(t, nonLetterRun).filter { !$0.isEmpty }.compactMap { VoiceParser.currencyCode(for: $0) }
        guard let from = codes.first ?? defaultFrom else { return nil }
        let to: String? = codes.dropFirst().first { $0 != from } ?? (from == defaultTo ? defaultFrom : defaultTo)
        guard let target = to, target != from else { return nil }
        return CurrencyAsk(amount: amount, from: from, to: target)
    }

    static func km(_ d: Double) -> String { Geo.format(d) }
    static func ago(_ d: Int64) -> String { d == 0 ? "today" : "\(d) day\(d == 1 ? "" : "s") ago" }

    public static func reply(_ intent: Intent, _ text: String, _ c: AssistantContext) -> Reply? {
        switch intent {
        case .UNKNOWN: return nil
        case .LOST_PASSPORT:
            return Reply("Stay calm. Do this, in order:\n1. Report it to the local police and ask for a written police report. You need it for everything after.\n2. Contact your embassy or consulate" + (c.embassyNote.map { " (you saved: \($0))" } ?? " (save its details in Safety so you have them offline)") + " for an emergency travel document.\n3. Bring passport photos and your passport copy or photo. Check Docs: if you saved a photo of your passport, it is there, offline.\n4. Tell your hotel, and your airline if you fly soon.\n5. If a visa was inside it, ask the embassy how to replace that too.",
                         [Action("Find police nearby", .NEARBY, "POLICE"), Action("Open my documents", .DOCS), Action("Emergency numbers", .SOS)])
        case .THEFT:
            return Reply("If you are in danger, get to a safe, public place first.\n1. Report it to the police and get a report number (insurers need it).\n2. Block stolen cards at once. Use your bank's emergency line.\n3. If your phone is gone, lock or erase it from another device.\n4. Tell your embassy if your passport was taken.\nYour Travel Buddy data is encrypted, and a backup file can restore it on a new phone.",
                         [Action("Emergency numbers", .SOS), Action("Find police nearby", .NEARBY, "POLICE"), Action("Safety", .SAFETY)])
        case .EMERGENCY:
            return Reply("Call for help now" + (c.emergencyNumber.map { ": the emergency number here is \($0)" } ?? "") + ". The SOS screen has the numbers, a one-tap way to send your location to a contact, and your medical information.",
                         [Action("Open SOS", .SOS)] + (c.emergencyNumber.map { [Action("Call \($0)", .CALL_EMERGENCY, $0)] } ?? []))
        case .MEDICAL:
            return Reply("If it is serious, call the emergency number now" + (c.emergencyNumber.map { " (\($0))" } ?? "") + ". Otherwise I can find a hospital, clinic or pharmacy near you, and show your medical information and a help message in the local language.\nI cannot diagnose illness. A doctor should.",
                         [Action("Hospitals nearby", .NEARBY, "HOSPITAL"), Action("Pharmacies nearby", .NEARBY, "PHARMACY"), Action("Open SOS", .SOS)])
        case .NO_INTERNET:
            var s = c.online ? "You are online right now. If it drops, this still works offline:\n" : "No internet. Here is what still works:\n"
            s += "• Translation: " + (c.languageReady && c.languageName != nil ? "\(c.languageName!) is downloaded" : "no language downloaded yet, so only text you already saved") + "\n"
            s += "• Maps: " + (c.mapAreas > 0 ? "\(c.mapAreas) saved area\(c.mapAreas == 1 ? "" : "s")" : "nothing saved yet, only places you looked at earlier") + "\n"
            s += "• Currency: " + (c.ratesAgeDays.map { "saved rates from \(ago($0))" } ?? "no rates saved yet") + "\n"
            s += "• My Trip, documents, emergency information and your phrasebook: always available\n"
            s += "• AI: " + (c.savedAnswers > 0 ? "\(c.savedAnswers) saved answers, but new questions need internet" : "new questions need internet")
            return Reply(s, [Action("Check what is ready", .READY), Action("Translate", .CHAT), Action("Phrasebook", .PHRASES)])
        case .SIGN_OR_MENU: return Reply("Point your camera at it. I will read the text on your phone and translate it to English, even with no internet.", [Action("Open camera translate", .CAMERA)])
        case .HOTEL:
            if let h = c.hotelName { return Reply("Your hotel is \(h)" + (c.hotelKm.map { ", about \(km($0)) from you" } ?? "") + ". I will open directions in your maps app.", [Action("Directions to \(h)", .HOTEL_DIRECTIONS), Action("Show on my map", .MAPS)]) }
            return Reply("You have not pinned your hotel yet. Open the map, move it to your hotel, and tap \"Pin the centre of the map\". After that I can take you back in one tap, even with no signal.", [Action("Open the map", .MAPS)])
        case .NEARBY:
            let cat = nearbyCategory(norm(text))
            let label: String
            switch cat { case "VEG": label = "vegetarian places"; case "HOSPITAL": label = "hospitals and clinics"; case "PHARMACY": label = "pharmacies"; case "ATM": label = "ATMs and banks"; case "TRANSPORT": label = "transport"; case "POLICE": label = "police stations"; case "FOOD": label = "restaurants and cafes"; default: label = "places" }
            let food = cat == "VEG" || cat == "FOOD"
            return Reply("I will show \(label) near \(c.hotelName != nil ? "your hotel" : "you"). They are saved on the phone, so the list works offline once loaded." + (food ? "\nI can also prepare phrases for the menu in \(c.languageName ?? "the local language")." : ""),
                         [Action("Show \(label)", .NEARBY, cat ?? "FOOD")] + (food ? [Action("Food phrases", .PHRASES, "Food")] : []))
        case .BUSINESS: return Reply("The Talk tab is a live two-way conversation: press They speak to translate what your supplier says, and I speak to answer in their language. It tells them you are using a translator. The Business phrases help with meetings.", [Action("Start a live conversation", .TALK), Action("Business phrases", .PHRASES, "Business")])
        case .CURRENCY:
            let ask = currencyAsk(text, defaultFrom: c.localCurrency, defaultTo: c.homeCurrency)
            if let a = ask, let v = c.convert?(a.amount, a.from, a.to) {
                return Reply("\(CurrencyLogic.format(a.amount, code: a.from)) \(a.from) is about \(CurrencyLogic.format(v, code: a.to)) \(a.to)" + (c.ratesAgeDays.map { " (rates saved \(ago($0)))" } ?? "") + ".\nI cannot know local prices or taxi fares offline, so compare with what you would pay at home.", [Action("Open currency", .CURRENCY)])
            }
            return Reply("I can convert money using the rates saved on your phone. Try \"50000 dong in USD\". If no rates are saved yet, update them once while online.", [Action("Open currency", .CURRENCY)])
        case .EXPENSE:
            let d = VoiceParser.parse(text, defaultCurrency: c.localCurrency ?? c.homeCurrency)
            if let d = d { return Reply("Got it: \(d.title), \(Splitter.format(d.amountMinor)) \(d.currency)" + (d.people.count > 1 ? ", shared with \(d.people.filter { $0 != "Me" }.joined(separator: ", "))" : "") + ". Open Expenses and tap \"Speak it\" to save it.", [Action("Open expenses", .EXPENSES)]) }
            return Reply("Tell me what you spent, for example \"lunch 500 dong split with Raj\", and I will add it.", [Action("Open expenses", .EXPENSES)])
        case .NEXT_STEP:
            if let p = c.nextPlanTitle { return Reply("Next: \(p)" + (c.nextPlanWhen.map { " (\($0))" } ?? "") + "." + (c.hotelKm.map { " Your hotel is \(km($0)) away." } ?? ""), [Action("Open my plan", .PLAN)] + (c.hotelName != nil ? [Action("Directions to hotel", .HOTEL_DIRECTIONS)] : [])) }
            return Reply("Nothing is planned. I can suggest a full day for \(c.country ?? "where you are"), or you can add something yourself.", [Action("Plan my day", .PLANNER), Action("Open my plan", .PLAN)])
        case .TIME: return Reply("Open Time to see home versus local time, the hours when a call suits both of you, and a jet-lag guide.", [Action("Open time and calls", .TIME)])
        case .ESSENTIALS: return Reply("The country guide has plug types, voltage, driving side, tipping and the dialling code, and says whether your plugs will fit. It works offline.", [Action("Open country guide", .ESSENTIALS)])
        case .MEETING: return Reply("Meetings lets you plan one in two taps, keep notes against it, and set a follow-up reminder. Reminders work with no internet.", [Action("Plan a meeting", .MEETINGS), Action("Business phrases", .PHRASES, "Business")])
        case .CLIENT: return Reply("Clients keeps the people you meet. Scan a business card with the camera (it is read on your phone and the photo is not kept), then add notes and a follow-up.", [Action("Open clients", .CLIENTS)])
        case .TAXI: return Reply("Save your hotel's name and address once in the Taxi card. Then one tap shows the driver a big card with \"Please take me to this address\" in the local language, with no signal needed.", [Action("Open the taxi card", .TAXI), Action("Take me back to my hotel", .HOTEL_DIRECTIONS)])
        case .PACKING: return Reply("Make a packing list for your kind of trip, tick things off as you pack, and use \"Before you leave\" for the home, money and phone jobs. If you have a saved forecast, it adds things like an umbrella.", [Action("Open packing lists", .PACKING), Action("Check I am ready", .READY)])
        case .TRAVELS: return Reply("My travels keeps a private log of the countries you stay in, counts your days abroad this year and your days in the Schengen area (90 in any 180). It is a guide only, so check the official rules for anything that matters.", [Action("Open my travels", .TRAVELS)])
        case .REMINDER: return Reply("Add it in Plan with a title and time. You will get a reminder 15 minutes before, even with no internet" + (!c.notificationsOn ? ". Notifications are switched off right now, so turn them on first" : "") + ".", [Action("Open my plan", .PLAN)] + (!c.notificationsOn ? [Action("Check reminders", .BACKUP)] : []))
        case .HOLIDAY: return Reply("Destination facts lists the next public holidays for \(c.country ?? "the country you are in"), with where the list came from. Regional and religious holidays can differ, so confirm opening hours with your hotel.", [Action("Open destination facts", .INTEL)])
        case .BACKUP: return Reply("Back up your data to a password-protected file in Safety, and use \"Check a backup\" there to prove it opens, before you need it." + (c.backupDaysAgo.map { "\nYour last backup was \($0 == 0 ? "today" : "\($0) days ago")." } ?? "\nYou have not made a backup yet."), [Action("Open backup", .BACKUP)])
        case .BATTERY: return Reply((c.batteryPercent.map { "Battery is at \($0)%. " } ?? "") + "To save power: Battery saver (on Home) stops animations; keep the screen off while walking and use Take me back only when needed. Your hotel is saved, so you can find it with GPS even if you cannot load a map. Save the hotel address and booking as a screenshot too.", [Action("Take me back", .HOTEL_DIRECTIONS), Action("Open documents", .DOCS)])
        case .DOCUMENTS: return Reply("Documents keeps your passport, visa, tickets and bookings encrypted on the phone and reminds you before they expire. You can scan a booking or ticket from a photo or screenshot and I fill the form in for you to check.", [Action("Open documents", .DOCS)])
        case .TRANSLATE: return Reply("Type or say it in Conversation and I will translate it and speak it aloud. The Phrasebook has the common ones ready.", [Action("Open conversation", .CHAT), Action("Phrasebook", .PHRASES)])
        }
    }
}

public struct SearchItem: Equatable { public let kind: String, title: String, subtitle: String; public let target: Target; public let arg: String?
    public init(kind: String, title: String, subtitle: String, target: Target, arg: String? = nil) { self.kind = kind; self.title = title; self.subtitle = subtitle; self.target = target; self.arg = arg } }

public enum UniversalSearch {
    /// Case-insensitive match on the title or the details. Titles that start with the words rank first.
    public static func search(_ query: String, _ items: [SearchItem], limit: Int = 30) -> [SearchItem] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.utf16.count < 2 { return [] }
        let words = Txt.split(q, VoiceParser.spaces)
        func score(_ i: SearchItem) -> Int {
            let t = i.title.lowercased(), s = i.subtitle.lowercased()
            if !words.allSatisfy({ t.contains($0) || s.contains($0) }) { return 0 }
            if t == q { return 100 }; if t.hasPrefix(q) { return 80 }; if words.allSatisfy({ t.contains($0) }) { return 60 }; return 30
        }
        let scored = items.enumerated().map { ($0.element, score($0.element), $0.offset) }.filter { $0.1 > 0 }.sorted { $0.1 != $1.1 ? $0.1 > $1.1 : $0.2 < $1.2 }.map { $0.0 }
        var out: [SearchItem] = []; for i in scored where !out.contains(i) { out.append(i) }
        return Array(out.prefix(limit))
    }
}
