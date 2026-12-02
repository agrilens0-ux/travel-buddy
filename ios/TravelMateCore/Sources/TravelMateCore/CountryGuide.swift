import Foundation

/// The free, offline Country guide (port of Android logic/CountryGuide.kt). Everything here ships inside the app: nothing is downloaded and no AI key is needed.
/// A section is returned only when there is real data for the country. Sections with no checked data are left out, never padded.
public enum CountryGuide {
    public static let CHECKED_ON = "2026-12-01"

    public enum Id: String, CaseIterable {
        case GLANCE, CUSTOMS, TRANSPORT, FOOD, SAFETY, SCAMS, PHRASES, CONTACTS, VISA
        public var title: String {
            switch self {
            case .GLANCE: return "At a glance"; case .CUSTOMS: return "Local customs and etiquette"; case .TRANSPORT: return "Transport and getting around"
            case .FOOD: return "Food and must try"; case .SAFETY: return "Safety and emergency numbers"; case .SCAMS: return "Common scams"
            case .PHRASES: return "Useful phrases"; case .CONTACTS: return "Important contacts"; case .VISA: return "Visa and entry requirements"
            }
        }
    }

    public struct Link: Equatable { public let title: String, url: String }
    public struct Section: Equatable { public let id: Id; public let lines: [String]; public let source: String?; public let links: [Link]
        init(_ id: Id, _ lines: [String], _ source: String? = nil, _ links: [Link] = []) { self.id = id; self.lines = lines; self.source = source; self.links = links } }

    /// Written tips, from Wikivoyage (read on CHECKED_ON). Each list is only what that page says.
    struct Tips { var customs: [String] = [], transport: [String] = [], food: [String] = [], safety: [String] = [], scams: [String] = []; var gov: String? = nil }

    static let tips: [String: Tips] = [
        "jp": Tips(customs: ["Take your shoes off before entering a private home, and often in traditional accommodation and temples.",
                             "Never stand chopsticks upright in a bowl of rice, and do not pass food from chopsticks to chopsticks.",
                             "Tipping is not customary. Pay at the counter when you leave.",
                             "Do not criticise the chef or ask for changes, especially in fine dining."],
                   transport: ["Trains are the most popular way to travel and are generally very punctual.",
                               "Buy a transport IC card early in your trip: you tap on and off and the fare is worked out for you.",
                               "The Japan Rail Pass covers JR services but now only pays off if you travel a lot. Check the maths first.",
                               "On the Shinkansen (bullet train) you can reserve a seat."],
                   food: ["Try fresh sashimi and crab in Hokkaido, and okonomiyaki and takoyaki in Osaka."],
                   safety: ["Carry your passport at all times. Random checks happen.",
                            "Drug laws are strict, and some common medicines (for example pseudoephedrine products) cannot be brought in.",
                            "If you are by the sea and feel a strong earthquake, go to high ground at once without waiting for a warning."],
                   scams: ["Fake monks may ask for money outside touristy temples. Donate only at the temple's own offering box or office.",
                           "Some backstreet bars in areas such as Roppongi and Kabukicho have overcharged or drugged foreigners. Do not follow someone you just met into a bar."],
                   gov: "japan"),
        "th": Tips(customs: ["Do not say or do anything that could seem disrespectful to the Royal Family.",
                             "Women should not touch a monk.",
                             "Dress neatly: personal appearance is a sign of respect.",
                             "Tipping is not common, though it is now expected in many high-end hotels and tourist restaurants."],
                   transport: ["Domestic flights can be cheap. Budget airline fares are best bought directly from the airline.",
                               "Long-distance buses reach every sizeable city. Trains are slower and more often late, but described as safer."],
                   food: ["Thai food is for sharing, with dishes in the middle of the table, eaten with a fork and spoon.",
                          "Try green curry, som tam (papaya salad), larb (meat salad), sticky rice and pad Thai.",
                          "Vegetarian: ask for no fish sauce (\"karunaa mai sai naam plaa\")."],
                   safety: ["Tourist Police: 1155."],
                   scams: ["A driver says a site is closed and offers to take you elsewhere. Check at the front gate yourself.",
                           "Tuk-tuk drivers may demand far more than agreed. A metered taxi is usually cheaper for a foreigner.",
                           "Well-dressed friendly strangers in tourist areas who steer you to a gem shop: the \"gem scam\".",
                           "Do not buy sightseeing tours at the airport, and always get a receipt in airport duty-free shops.",
                           "Vehicle rental: owners may keep the deposit by blaming you for old damage."],
                   gov: "thailand"),
        "in": Tips(customs: ["Take your shoes off before entering temples, mosques and homes.",
                             "Use your right hand to eat and to handle sacred objects. The left hand is seen as unclean.",
                             "Avoid touching people's heads, and avoid touching people or objects with your feet.",
                             "Outside the big cities avoid physical contact between unrelated men and women, and do not offer a handshake to the opposite sex first."],
                   food: ["A thali is a full plate with dal, vegetables, raita and roti or rice.",
                          "Southern meals are rice-based with sambar, rasam or avial, traditionally on a banana leaf.",
                          "Hygiene can be an issue in some roadside dhabas. Try another if one does not look right."],
                   safety: ["India is described as quite safe for foreigners apart from petty crime and theft. Women should take care alone at night.",
                            "Check your government's advice before going to Jammu and Kashmir, Ladakh, north-eastern states or the Pakistan border area.",
                            "Keep passport and cards in a money belt and only a few hours of cash in your wallet."],
                   scams: ["Be ready to walk away from pressured \"donations\" at temples.",
                           "A stranger who invites you to a relative's shop almost always means you pay far more.",
                           "Agree the taxi fare before you get in, and count your change."],
                   gov: "india"),
        "fr": Tips(customs: ["Say \"bonjour\" or \"bonsoir\" when you enter a shop or restaurant, before you ask for anything.",
                             "Use \"Monsieur\" or \"Madame\", and \"vous\" unless you are invited to say \"tu\".",
                             "Keep your voice down indoors, in museums and restaurants.",
                             "Avoid politics, immigration and religion with people you do not know well."],
                   transport: ["Most motorways are toll roads. Keep your entry ticket or you can be charged for the longest possible distance.",
                               "Most cars are manual. Book an automatic early if you need one.",
                               "Town centres are hard for cars. Public transport is often easier."],
                   food: ["Regional classics: cassoulet (south-west), choucroute (Alsace), tartiflette (Savoie), boeuf bourguignon (Burgundy).",
                          "A real bouillabaisse is expensive (at least 30 euros a head). Very cheap ones are likely poor.",
                          "Eat where locals eat. Restaurants in tourist areas often serve ordinary food."],
                   safety: ["Pickpocketing and bag snatching are common in busy places. Take the usual precautions.",
                            "Carry an official ID. You may be asked for it, for example on public transport.",
                            "Protests can turn violent. Avoid demonstration areas."],
                   gov: "france"),
        "it": Tips(transport: ["Stamp most train tickets in the white validation box before boarding. Tickets with a set day and time do not need it.",
                               "If you drive, watch for ZTL (limited traffic) zones: many tourists are fined about 100 euros for entering one by mistake.",
                               "From 15 November to 15 April you must carry snow chains in your car by law.",
                               "Buy local transport tickets before boarding."], gov: "italy"),
        "es": Tips(transport: ["Long-distance train tickets (mostly Renfe) must be bought ahead, and prices move like airline fares.",
                               "Buses are the cheapest way to get around most of Spain. You can often take the next bus without booking.",
                               "Autopistas have tolls. Autovias are generally free.",
                               "Most taxi drivers do not speak English. Have your destination written in Spanish."], gov: "spain"),
    ]

    /// One time zone per country only. Countries with several zones are left out, so "time zone" is never a guess.
    static let zone: [String: String] = [
        "in": "Asia/Kolkata", "th": "Asia/Bangkok", "jp": "Asia/Tokyo", "vn": "Asia/Ho_Chi_Minh", "sg": "Asia/Singapore",
        "kr": "Asia/Seoul", "my": "Asia/Kuala_Lumpur", "ph": "Asia/Manila", "hk": "Asia/Hong_Kong", "tw": "Asia/Taipei",
        "cn": "Asia/Shanghai", "lk": "Asia/Colombo", "pk": "Asia/Karachi", "bd": "Asia/Dhaka", "ae": "Asia/Dubai",
        "sa": "Asia/Riyadh", "tr": "Europe/Istanbul", "gb": "Europe/London", "ie": "Europe/Dublin", "fr": "Europe/Paris",
        "de": "Europe/Berlin", "it": "Europe/Rome", "nl": "Europe/Amsterdam", "ch": "Europe/Zurich", "gr": "Europe/Athens",
        "eg": "Africa/Cairo", "ke": "Africa/Nairobi",
    ]

    public static func timeZoneText(_ iso: String, now: Date = Date()) -> String? {
        guard let id = zone[iso.lowercased()], let tz = TimeZone(identifier: id) else { return nil }
        let secs = tz.secondsFromGMT(for: now), h = abs(secs) / 3600, m = abs(secs) % 3600 / 60
        let off = "UTC" + (secs < 0 ? "-" : "+") + String(h) + (m != 0 ? ":" + (m < 10 ? "0" : "") + String(m) : "")
        let city = id.split(separator: "/").last.map(String.init)?.replacingOccurrences(of: "_", with: " ") ?? id
        return "\(off) (\(city))"
    }

    /// The countries the picker offers: every country the app already carries essentials for (codes, sorted).
    public static func countries() -> [String] { Essentials.byCountry.keys.sorted() }

    public static func hasWrittenTips(_ iso: String) -> Bool { tips[iso.lowercased()] != nil }

    static func govLink(_ slug: String) -> String { "https://www.gov.uk/foreign-travel-advice/\(slug)" }

    public static func sections(iso: String?, currency: String?, now: Date = Date()) -> [Section] {
        let c = (iso ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard let e = Essentials.forCountry(c) else { return [] }
        let t = tips[c]
        let wv = "Wikivoyage, read \(CHECKED_ON) (a community source, not an official one)"
        var out: [Section] = []

        var glance: [String] = []
        if let cur = currency { glance.append("Currency: \(cur)") }
        glance.append("Plugs: type \(e.plugs), \(e.volts)V, \(e.hz)Hz")
        glance.append("Driving: on the \(e.drive.lowercased())")
        glance.append("Dialling code: \(e.dial)")
        if let z = timeZoneText(c, now: now) { glance.append("Time zone: \(z)") }
        out.append(Section(.GLANCE, glance, "Bundled in the app. Plug list may be incomplete."))

        var customs = ["Tipping: \(e.tipping)"]
        customs += t?.customs ?? []
        let tipSrc = Essentials.tippingChecked.contains(c) ? "cross-checked \(Essentials.tippingCheckedOn) against Wikipedia" : "not cross-checked"
        out.append(Section(.CUSTOMS, customs, (t?.customs.isEmpty == false) ? wv : "Tipping: bundled in the app, \(tipSrc)"))

        if let tr = t?.transport, !tr.isEmpty { out.append(Section(.TRANSPORT, tr, wv)) }
        if let f = t?.food, !f.isEmpty { out.append(Section(.FOOD, f, wv)) }

        var safety: [String] = []
        if EmergencyData.isKnown(c) { for n in EmergencyData.forCountry(c) { safety.append("\(n.label): \(n.number)") } }
        safety += t?.safety ?? []
        if !safety.isEmpty { out.append(Section(.SAFETY, safety, ((t?.safety.isEmpty == false) ? "Tips: \(wv). " : "") + "Numbers: bundled in the app. Confirm locally, numbers can change.")) }

        if let s = t?.scams, !s.isEmpty { out.append(Section(.SCAMS, s, wv)) }

        out.append(Section(.PHRASES, ["Ready-made phrases for food, getting around, hotel, shopping, health and emergencies. They work offline once the language pack is downloaded."]))

        var links: [Link] = []
        if let g = t?.gov { links.append(Link(title: "UK government travel advice", url: govLink(g))) }
        links += Intel.officialLinks.map { Link(title: $0.0, url: $0.1) }
        var contacts: [String] = []
        if EmergencyData.isKnown(c), let first = EmergencyData.forCountry(c).first { contacts.append("Emergency: \(first.number) (see Safety for all numbers)") }
        contacts.append("Your own embassy or consulate is the right contact for a lost passport. Save its number before you travel.")
        out.append(Section(.CONTACTS, contacts, nil, links))

        var visa: [Link] = []
        if let g = t?.gov { visa.append(Link(title: "Entry requirements (UK government)", url: govLink(g) + "/entry-requirements")) }
        out.append(Section(.VISA, ["Visa rules depend on your passport and change often, so this app does not list them. Check the official embassy or government site for the country before you travel."], nil, visa))
        return out
    }
}
