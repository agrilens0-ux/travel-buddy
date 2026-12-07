import Foundation

/// Indian missions for the destinations in the app. ONLY items read on the mission's own official page on 2026-12-06 are here
/// (see docs/factcheck/emergency.md). A country not listed shows the "check official travel advice" link instead. Never add an entry from memory.
/// `phone` is the number the mission itself labels for emergencies or its main line; `phoneNote` says which. Same table as Android's IndiaMissions.
public enum IndiaMissions {
    public struct Mission: Equatable { public let iso, name, city, address, phone, phoneNote, url: String }

    public static let checkedOn = "2026-12-06"
    public static let meaUrl = "https://www.mea.gov.in"

    private static func m(_ iso: String, _ name: String, _ city: String, _ address: String, _ phone: String, _ note: String, _ url: String) -> Mission {
        Mission(iso: iso, name: name, city: city, address: address, phone: phone, phoneNote: note, url: url)
    }

    public static let all: [Mission] = [
        m("th", "Embassy of India", "Bangkok", "46, Prasarnmitr, Sukhumvit Soi 23, Bangkok 10110", "+66 61 881 9218", "emergency, Indian nationals in distress, after hours", "https://embassyofindiabangkok.gov.in/eoibk_pages/OTM"),
        m("vn", "Embassy of India", "Hanoi", "58-60 Tran Hung Dao Street, Cua Nam Ward, Hanoi", "+84 913 089 165", "emergency: passport theft, death, medical", "https://www.indembassyhanoi.gov.in/page/contact-us/"),
        m("jp", "Embassy of India", "Tokyo", "2-2-11 Kudan-Minami, Chiyoda-ku, Tokyo 102-0074", "+81 80 3301 5242", "24x7 emergency, Indian nationals in distress", "https://www.indembassy-tokyo.gov.in/"),
        m("my", "High Commission of India", "Kuala Lumpur", "Level 1, Wisma HRIH Lotus, No. 442 Jalan Pahang, Setapak, 53000 Kuala Lumpur", "+60 12 602 0360", "WhatsApp only, off-hours emergencies", "https://www.hcikl.gov.in/"),
        m("ph", "Embassy of India", "Manila", "Chancery: 2190 Paraiso St., Dasmarinas Village, Makati, Metro Manila", "(02) 8843-0101", "chancery main line", "https://www.eoimanila.gov.in/contact-us"),
        m("hk", "Consulate General of India", "Hong Kong", "Unit A, 16th Floor, United Centre, 95 Queensway, Admiralty, Hong Kong", "+852 9077 1083", "24/7 emergency, Indian nationals", "https://cgihk.gov.in/"),
        m("kr", "Embassy of India", "Seoul", "101, Hannam Dong, Dokseodang-ro, Yongsan-gu, Seoul 04419", "010-9356-4188", "the only number on the page", "https://www.indembassyseoul.gov.in/"),
        m("np", "Embassy of India", "Kathmandu", "Kapurdhara Marg 336, Kathmandu 44600", "+977 9851316807", "24x7 emergency", "https://www.indembkathmandu.gov.in/contacts"),
        m("kh", "Embassy of India", "Phnom Penh", "No. 50, Street No. 214, Samdech Pan Avenue, Sangkat Boeung Raing, Khan Daun Penh, Phnom Penh", "+855 92 881 676", "24-hour helpline, Indian nationals in distress", "https://www.embindpp.gov.in/"),
        m("ae", "Embassy of India", "Abu Dhabi", "Plot No. 10, Sector W-59/02, Diplomatic Area, off Sheikh Rashid bin Saeed Street, Abu Dhabi", "800 46342", "24x7 hotline, toll free inside the UAE", "https://www.indembassyuae.gov.in/page/hotlines-24x7/"),
        m("om", "Embassy of India", "Muscat", "Jami'at Al-Dowal Al-Arabiya Street, Diplomatic Area, Al Khuwair, P.O. Box 1727, PC 112", "+968 80071234", "emergency contact", "https://www.indemb-oman.gov.in/page/emergency-contacts/"),
        m("jo", "Embassy of India", "Amman", "No. 24, Al-Hidhab Street, Abdoun, Amman", "+962 770 422 276", "emergency consular mobile", "https://indembassy-amman.gov.in/Contactus.html"),
        m("eg", "Embassy of India", "Cairo", "5, Aziz Abaza Street, Zamalek, Cairo", "+20 2 2736 0052", "main line", "https://www.eoicairo.gov.in/page/contact-us/"),
        m("tr", "Embassy of India", "Ankara", "77, Cinnah Caddesi, Cankaya 06680, Ankara", "+90 535 490 4071", "emergency, Indian nationals in distress, after hours", "https://www.indembassyankara.gov.in/"),
        m("ke", "High Commission of India", "Nairobi", "UN Crescent, Gigiri, Nairobi", "+254 734 916 532", "emergency helpline, Indian nationals in distress", "https://www.hcinairobi.gov.in/eoinrb_pages/MjY4"),
        m("za", "High Commission of India", "Pretoria", "852, Francis Baard Street, Arcadia 0083, Pretoria", "+27 82 867 6851", "24/7 emergency line, call or WhatsApp", "https://www.hcipretoria.gov.in/page/emergency-cases-and-contacts/"),
        m("na", "High Commission of India", "Windhoek", "97, Nelson Mandela Avenue, Klein Windhoek", "+264 61 226037", "main line", "https://www.hciwindhoek.gov.in/contact.php"),
        m("sc", "High Commission of India", "Victoria, Mahe", "3rd floor, Maison Esplanade, Francis Rachel Street, Victoria, Mahe", "+248 2815777", "emergency contact", "https://www.hciseychelles.gov.in/page/contact-us/"),
        m("au", "High Commission of India", "Canberra", "15 Tench Street, Kingston ACT 2604", "+61 2 6225 4900", "general enquiries", "https://www.hcicanberra.gov.in/page/contact-us/"),
        m("nz", "High Commission of India", "Wellington", "72 Pipitea Street, Thorndon, Wellington 6011", "+64 21 539817", "after-hours emergency mobile, death and medical emergencies only", "https://www.hciwellington.gov.in/page/contact/"),
        m("fj", "High Commission of India", "Suva", "LICI Building, Level 5 and 7, Butt Street, Suva", "+679 9921474", "consular emergency mobile", "https://www.indiainfiji.gov.in/page/contact-us/"),
        m("gb", "High Commission of India", "London", "India House, Aldwych, London WC2B 4NA", "+44 7768 765 035", "emergency, outside working hours", "https://www.hcilondon.gov.in/page/contact-us-sub/"),
        m("ie", "Embassy of India", "Dublin", "69 Merrion Road, Ballsbridge, Dublin 4", "+353 1 260 4806", "main line (emails preferred)", "https://www.indianembassydublin.gov.in/page/contact-us/"),
        m("fr", "Embassy of India (France and Monaco)", "Paris", "Chancery: 13-15 rue Alfred Dehodencq, 75016 Paris", "+33 6 48 34 00 63", "emergency outside office hours, Indian nationals", "https://www.eoiparis.gov.in/page/contact-details"),
        m("it", "Embassy of India", "Rome", "Via Sicilia 136, 00187 Rome", "+39 331 614 2085", "emergency", "https://www.indianembassyrome.gov.in/page/contact-number-for-emergencies/"),
        m("es", "Embassy of India", "Madrid", "Avenida Pio XII, 30-32, 28016 Madrid", "+34 650 339 008", "emergency: lost passport, death, serious illness", "https://www.eoimadrid.gov.in/contact-us.php"),
        m("pt", "Embassy of India", "Lisbon", "Rua Pero da Covilha 16, Restelo, 1400-297 Lisbon", "+351 911 991 939", "emergency: medical, lost passport, death", "https://eoilisbon.gov.in/pages/ODI"),
        m("at", "Embassy of India", "Vienna", "Karntnerring 2 (2nd Floor), 1010 Vienna", "+43 1 505 8666", "main reception", "https://www.eoivienna.gov.in/pages/MjY"),
        m("ch", "Embassy of India", "Berne", "Kirchenfeldstrasse 28, CH-3005 Berne", "+41 76 699 6224", "after office hours, emergencies only", "https://www.indembassybern.gov.in/page/contact-us/"),
        m("nl", "Embassy of India", "The Hague", "Oranjestraat 12, 2514 JB The Hague", "+31 6 4374 3800", "emergency, after hours, distress cases only", "https://www.indianembassynetherlands.gov.in/page/contact-us/"),
        m("be", "Embassy of India (Belgium, Luxembourg, EU)", "Brussels", "217, Chaussee de Vleurgat, 1050 Brussels", "+32 476 748 575", "emergency outside office hours, passports and consular", "https://www.indianembassybrussels.gov.in/contacts.php"),
        m("se", "Embassy of India", "Stockholm", "Kornhamnstorg 4, 111 27 Stockholm (visiting address)", "+46 73 484 4992", "emergency only: lost passport or death", "https://www.indembassysweden.gov.in/page/contact-us/"),
        m("no", "Embassy of India", "Oslo", "Niels Juels Gate 30, 0272 Oslo", "+47 973 46 211", "emergency, Indian nationals in distress", "https://www.indianembassyoslo.gov.in/page/contact-us/"),
        m("dk", "Embassy of India", "Copenhagen", "Vangehusvej 15, 2100 Copenhagen", "+45 61 59 88 16", "emergency helpline", "https://www.indianembassycopenhagen.gov.in/"),
        m("is", "Embassy of India", "Reykjavik", "Tungata 7, Reykjavik", "+354 768 9955", "emergency: lost passport, Indians in distress", "https://indianembassyreykjavik.gov.in/"),
        m("pl", "Embassy of India", "Warsaw", "2 Mysliwiecka Street, 00-459 Warsaw", "+48 606 700 105", "emergency helpline, Indian nationals", "https://www.indianembassywarsaw.gov.in/page/contact-us/"),
        m("cz", "Embassy of India", "Prague", "Milady Horakove 60/93, 170 00 Praha 7 (postal address)", "+420 257 533 490", "main line", "https://www.eoiprague.gov.in/page/contact/"),
        m("hu", "Embassy of India", "Budapest", "1025 Budapest, Buzavirag utca 14", "+36 30 515 4192", "emergency, after hours and holidays", "https://www.eoibudapest.gov.in/page/contact-us/"),
        m("hr", "Embassy of India", "Zagreb", "Bijenik 152B, 10000 Zagreb", "+385 1 487 3240", "emergency contact", "https://www.indianembassyzagreb.gov.in/page/contact-us/"),
        m("gr", "Embassy of India", "Athens", "3, Kleanthous Str., Athens 10674", "+30 694 355 6770", "24x7 emergency call service for Indians", "https://www.indiaingreece.gov.in/page/emergency-cases-and-contacts/"),
        m("us", "Embassy of India", "Washington DC", "Chancery: 2107 Massachusetts Avenue NW, Washington DC 20008", "+1 202 939 7000", "main line for all enquiries", "https://www.indianembassyusa.gov.in/"),
        m("ca", "High Commission of India", "Ottawa", "10 Springfield Road, Ottawa, Ontario K1M 1C9", "+1 613 899 4622", "emergencies and death cases only", "https://www.hciottawa.gov.in/"),
        m("mx", "Embassy of India", "Mexico City", "Musset 325, Col. Polanco, Mexico City 11550", "+52 55 4847 7539", "24/7 emergency, Indian nationals", "https://www.indiainmexico.gov.in/eoimx_pages/MTE1"),
        m("br", "Embassy of India", "Brasilia", "SES 805, Lote 24, Asa Sul, Brasilia DF, CEP 70452-901", "+55 61 98139 1127", "24x7 emergency, Indian nationals living in Brazil", "https://www.eoibrasilia.gov.in/"),
        m("ar", "Embassy of India", "Buenos Aires", "Torre Madero, 19th Floor, Avenida Eduardo Madero 942, Buenos Aires C1106ACW", "+54 9 11 6330 5703", "emergency mobile", "https://www.indembarg.gov.in/"),
        m("cl", "Embassy of India", "Santiago", "971 Alcantara, Las Condes, Santiago 7550427", "+56 9 3215 4035", "24x7 helpline, Indians only", "https://www.indianembassysantiago.gov.in/"),
        m("pe", "Embassy of India", "Lima", "Av. Salaverry 3006, San Isidro, Lima 15076", "+51 943 510 962", "emergency, Indian nationals", "https://eoilima.gov.in/page/contact-us/"),
        m("co", "Embassy of India", "Bogota", "Calle 116 No. 7-15 Int. 2 of 301, Torre Cusezar, Centro Empresarial Santa Barbara, Bogota", "+57 315 665 9184", "emergency, Indian nationals (also serves Ecuador)", "https://www.eoibogota.gov.in/page/contact-details/"),
    ]

    private static let byIso: [String: Mission] = Dictionary(uniqueKeysWithValues: all.map { ($0.iso, $0) })
    public static func forCountry(_ iso: String?) -> Mission? { byIso[(iso ?? "").trimmingCharacters(in: .whitespaces).lowercased()] }

    /// For a destination with no entry (or a traveller of another nationality): the words and the link to show instead.
    public static let otherNationalityTemplate = "Not from India? Search your own government's official travel advice for the country you are in. It lists your nearest embassy or consulate with its address and an emergency phone. Write the details in Notes before you travel."
}
