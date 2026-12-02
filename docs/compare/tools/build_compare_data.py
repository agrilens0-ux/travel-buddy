#!/usr/bin/env python3
"""
Builds the small data files for the "Flights and hotels" page (assets/compare/).

  python docs/compare/tools/build_compare_data.py <COMPARE-project-folder> <app assets folder>

Input  (read only, from the COMPARE reference project):
  src/data/airports.json   9,054 airports with an IATA code (OurAirports, public domain). Rows: code, name, city, country, cc, rank (0..4).
                           The data was already reduced to airports with an IATA code; "rank" is the OurAirports size class
                           (4 = large, 3 = medium, 2 = small with scheduled flights, 1 = small, 0 = other), so it stands in for
                           "scheduled_service = yes and type large/medium".
  src/data/places.json     GeoNames towns of 5,000+ people (CC BY 4.0). Rows: kind, name, admin area, country, cc, population, alternate names.
  <assets>/destinations/destinations.json   the 102 Places (used to link a Place to a hotel search and an airport).
Output (minified, short rows, UTF-8):
  compare/airports.json   {"v":1,"a":[[iata,name,city,country,cc,rank,aliases],...]}   all India (scheduled) + about 600 world airports
  compare/cities.json     {"v":1,"c":[[name,area,country,cc,aliases,population],...]}  about 600 Indian and world cities for hotel searches
  compare/places.json     {"v":1,"p":{destinationId:[hotelSearchText, iata or ""]}}   the 102 Places mapped to a hotel text and an airport
Run it again to rebuild. Nothing is downloaded.
"""
import json
import math
import sys
import unicodedata

WORLD_AIRPORTS = 600
INDIA_FORCE = {"SLV", "PYG", "COH"}          # rank 1 in the data but used by scheduled (UDAN) flights

# names people type that differ from the data's city name (lower case key = the data's city, value = other names)
ALIASES = {
    "mumbai": "Bombay", "bengaluru": "Bangalore", "kolkata": "Calcutta", "chennai": "Madras", "new delhi": "Delhi",
    "delhi": "New Delhi", "kochi": "Cochin Ernakulam", "thiruvananthapuram": "Trivandrum", "pune": "Poona",
    "varanasi": "Benares Banaras Kashi", "vadodara": "Baroda", "mysuru": "Mysore", "mysore": "Mysuru", "mangaluru": "Mangalore",
    "puducherry": "Pondicherry", "visakhapatnam": "Vizag Vishakhapatnam", "gurugram": "Gurgaon", "shimla": "Simla",
    "prayagraj": "Allahabad", "allahabad": "Prayagraj", "kozhikode": "Calicut", "calicut": "Kozhikode", "panaji": "Panjim Goa",
    "goa": "Dabolim Mopa Panaji Panjim", "udhagamandalam": "Ooty", "ooty": "Udhagamandalam", "leh": "Ladakh", "srinagar": "Kashmir",
    "port blair": "Andaman", "belgaum": "Belagavi", "belagavi": "Belgaum", "hubballi": "Hubli", "tiruchirappalli": "Trichy Tiruchi",
    "kanpur": "Cawnpore", "thrissur": "Trichur", "alappuzha": "Alleppey", "alleppey": "Alappuzha", "bhubaneswar": "Bhubaneshwar",
    "siliguri": "Bagdogra", "guwahati": "Gauhati", "jaipur": "Pink City", "dehradun": "Jolly Grant", "kullu": "Manali Bhuntar",
    "hyderabad": "Secunderabad", "ho chi minh city": "Saigon", "bangkok": "Krung Thep", "beijing": "Peking", "istanbul": "Constantinople",
    "kyiv": "Kiev", "yangon": "Rangoon", "dhaka": "Dacca", "mexico city": "Ciudad de Mexico", "munich": "Munchen", "cologne": "Koln",
    "vienna": "Wien", "rome": "Roma", "prague": "Praha", "warsaw": "Warszawa", "lisbon": "Lisboa", "copenhagen": "Kobenhavn",
    "athens": "Athina", "geneva": "Geneve", "florence": "Firenze", "venice": "Venezia", "milan": "Milano", "naples": "Napoli",
    "moscow": "Moskva", "new york": "NYC", "los angeles": "LA", "denpasar": "Bali", "kuala lumpur": "KL", "colombo": "Sri Lanka",
    "kathmandu": "Nepal", "dubai": "UAE", "abu dhabi": "UAE", "gothenburg": "Goteborg", "zurich": "Zuerich", "brussels": "Bruxelles",
    "seville": "Sevilla", "seoul": "Korea", "tokyo": "Japan", "osaka": "Kansai", "nice": "Cote d Azur", "doha": "Qatar",
    "hanoi": "Ha Noi", "da nang": "Danang", "phuket": "Thailand", "taipei": "Taiwan", "krakow": "Cracow", "porto": "Oporto",
}
# airports whose city in the data is not the name travellers use
CITY_OVERRIDE = {
    "GOI": "Goa (Dabolim)", "GOX": "Goa (Mopa)", "SLV": "Shimla", "KUU": "Kullu Manali (Bhuntar)", "IXB": "Bagdogra (Siliguri)",
    "SAG": "Shirdi", "DXN": "Noida (Jewar)", "NMI": "Navi Mumbai", "SDW": "Sindhudurg", "HGI": "Itanagar (Hollongi)",
    "AYJ": "Ayodhya", "DED": "Dehradun", "KQH": "Ajmer (Kishangarh)", "PNY": "Puducherry", "IXD": "Prayagraj", "CCJ": "Kozhikode",
    "HDO": "Ghaziabad (Hindon)", "BPM": "Hyderabad (Begumpet)", "IXQ": "Kamalpur", "TCR": "Thoothukudi", "AJL": "Aizawl",
}

# the 102 Places -> (text for a hotel search, IATA of the nearest big airport or "")
PLACE_MAP = {
    "paris": ("Paris", "CDG"), "amalfi-coast": ("Positano", "NAP"), "swiss-alps": ("Zermatt", "ZRH"), "spain-barcelona-seville": ("Barcelona", "BCN"),
    "maldives-private-atolls": ("Maldives", "MLE"), "ubud-royal-palace-bali": ("Ubud", "DPS"), "imperial-city-hue": ("Hue", "HUI"),
    "australia-sydney-whitsundays": ("Sydney", "SYD"), "new-zealand-queenstown-fiordland": ("Queenstown", "ZQN"), "prague": ("Prague", "PRG"),
    "hallstatt": ("Hallstatt", "SZG"), "lake-como": ("Bellagio", "MXP"), "versailles": ("Versailles", "CDG"), "venice": ("Venice", "VCE"),
    "dolomites": ("Cortina d'Ampezzo", "VCE"), "seychelles": ("Mahe", "SEZ"), "kandy-royal-palace": ("Kandy", "CMB"),
    "grand-palace-bangkok": ("Bangkok", "BKK"), "forbidden-city-beijing": ("Beijing", "PEK"), "kyoto-imperial-palace": ("Kyoto", "KIX"),
    "national-palace-museum-taipei": ("Taipei", "TPE"), "al-alam-palace-muscat": ("Muscat", "MCT"), "bora-bora": ("Bora Bora", "BOB"),
    "palawan": ("El Nido", "PPS"), "algarve": ("Lagos Portugal", "FAO"), "mauritius": ("Mauritius", "MRU"), "annapurna": ("Pokhara", "PKR"),
    "gulmarg": ("Gulmarg", "SXR"), "banff": ("Banff", "YYC"), "austrian-alps": ("Innsbruck", "INN"), "udaipur": ("Udaipur", "UDR"),
    "istanbul": ("Istanbul", "IST"), "kyoto": ("Kyoto", "KIX"), "jaipur": ("Jaipur", "JAI"), "sintra": ("Sintra", "LIS"),
    "costa-rica": ("Manuel Antonio", "SJO"), "amazon-rainforest": ("Manaus", "MAO"), "raja-ampat": ("Waisai", "SOQ"),
    "iguazu": ("Puerto Iguazu", "IGR"), "borneo": ("Kota Kinabalu", "BKI"), "wadi-rum": ("Wadi Rum", "AQJ"), "namib-desert": ("Sossusvlei", "WDH"),
    "sahara-desert": ("Merzouga", "RAK"), "wahiba-sands": ("Wahiba Sands", "MCT"), "atacama-desert": ("San Pedro de Atacama", "CJC"),
    "liwa-desert": ("Liwa Oasis", "AUH"), "bruges": ("Bruges", "BRU"), "uk-buckingham-windsor": ("London", "LHR"), "monaco-princes-palace": ("Monaco", "NCE"),
    "greece-rhodes-palace": ("Rhodes", "RHO"), "egypt-abdeen-palace": ("Cairo", "CAI"), "bhutan-punakha-dzong": ("Paro", "PBH"),
    "south-korea-gyeongbokgung": ("Seoul", "ICN"), "netherlands-royal-palace": ("Amsterdam", "AMS"), "sweden-drottningholm-palace": ("Stockholm", "ARN"),
    "denmark-frederiksborg-castle": ("Copenhagen", "CPH"), "norway-royal-palace-fjords": ("Oslo", "OSL"), "south-africa-cape-town": ("Cape Town", "CPT"),
    "singapore-raffles": ("Singapore", "SIN"), "goa-coast": ("Goa", "GOI"), "iceland-retreat-bessastadir": ("Reykjavik", "KEF"),
    "poland-wawel-royal-castle": ("Krakow", "KRK"), "machu-picchu-cusco": ("Cusco", "CUZ"), "mexico-city-yucatan": ("Mexico City", "MEX"),
    "new-york-city": ("New York", "JFK"), "yosemite-san-francisco": ("San Francisco", "SFO"), "rio-de-janeiro": ("Rio de Janeiro", "GIG"),
    "patagonia-torres-del-paine": ("Puerto Natales", "PNT"), "cartagena-colombia": ("Cartagena", "CTG"), "galapagos": ("Galapagos", "GPS"),
    "rome": ("Rome", "FCO"), "florence-tuscany": ("Florence", "FLR"), "london": ("London", "LHR"), "edinburgh-highlands": ("Edinburgh", "EDI"),
    "santorini-athens": ("Athens", "ATH"), "dubrovnik-croatian-coast": ("Dubrovnik", "DBV"), "budapest": ("Budapest", "BUD"),
    "ireland-dublin-west": ("Dublin", "DUB"), "lisbon": ("Lisbon", "LIS"), "munich-bavaria": ("Munich", "MUC"), "vienna": ("Vienna", "VIE"),
    "tokyo": ("Tokyo", "HND"), "hong-kong": ("Hong Kong", "HKG"), "angkor-siem-reap": ("Siem Reap", "SAI"), "hanoi-ha-long": ("Hanoi", "HAN"),
    "chiang-mai": ("Chiang Mai", "CNX"), "golden-triangle-india": ("Delhi", "DEL"), "varanasi": ("Varanasi", "VNS"), "ladakh": ("Leh", "IXL"),
    "petra-jordan": ("Petra", "AMM"), "dubai": ("Dubai", "DXB"), "cappadocia": ("Goreme", "NAV"), "marrakech": ("Marrakech", "RAK"),
    "cairo-giza": ("Cairo", "CAI"), "serengeti": ("Arusha", "JRO"), "masai-mara": ("Nairobi", "NBO"), "victoria-falls": ("Livingstone", "LVI"),
    "zanzibar": ("Zanzibar", "ZNZ"), "kruger-park": ("Hazyview", "MQP"), "great-ocean-road": ("Melbourne", "MEL"), "fiji": ("Nadi", "NAN"), "kerala-backwaters": ("Alleppey", "COK"),
}
# well-liked Indian holiday towns that are not big enough for the population cut
INDIA_TOURIST = ["Manali", "Munnar", "Ooty", "Rishikesh", "Haridwar", "Pushkar", "Hampi", "Darjeeling", "Gangtok", "Shimla", "Mussoorie", "Nainital",
                 "Kodaikanal", "Alappuzha", "Varkala", "Kovalam", "Gokarna", "Mahabaleshwar", "Lonavala", "Khajuraho", "Jaisalmer", "Mount Abu",
                 "Dharamshala", "McLeod Ganj", "Kasol", "Coorg", "Madikeri", "Pondicherry", "Puducherry", "Mahabalipuram", "Rameswaram", "Kanyakumari",
                 "Leh", "Kargil", "Gulmarg", "Pahalgam", "Auli", "Almora", "Ranikhet", "Panaji", "Candolim", "Calangute", "Anjuna", "Pachmarhi",
                 "Orchha", "Bodh Gaya", "Puri", "Konark", "Shillong", "Kaziranga", "Tawang", "Havelock Island", "Port Blair", "Digha", "Matheran",
                 "Alibag", "Shirdi", "Nashik", "Tirupati", "Madurai", "Thekkady", "Wayanad", "Kumarakom", "Vagamon", "Chikmagalur", "Hospet"]


def fold(s):
    return "".join(c for c in unicodedata.normalize("NFD", s) if unicodedata.category(c) != "Mn").lower()


def main(compare_dir, assets_dir):
    air = json.load(open(compare_dir + "/src/data/airports.json", encoding="utf-8"))
    places = json.load(open(compare_dir + "/src/data/places.json", encoding="utf-8"))
    dests = json.load(open(assets_dir + "/destinations/destinations.json", encoding="utf-8"))

    # city population by (folded name, country code), to rank airports of the same size class
    pop = {}
    for kind, name, admin, country, cc, p, alts in places:
        if kind != 0:
            continue
        k = (fold(name), cc)
        pop[k] = max(pop.get(k, 0), p)

    def airport_pop(a):
        return pop.get((fold(a["city"]), a["cc"]), 0)

    by_code = {a["code"]: a for a in air}
    chosen = {}
    for a in air:
        if a["cc"] == "IN" and (a["rank"] >= 2 or a["code"] in INDIA_FORCE):
            chosen[a["code"]] = a
    # every Place's airport, then the best airport of each country, then the biggest by size class and city population
    for dest, code in PLACE_MAP.values():
        if code and code in by_code:
            chosen[code] = by_code[code]
    best_in_country = {}
    for a in air:
        if a["cc"] == "IN":
            continue
        key = (a["rank"], airport_pop(a))
        if a["cc"] not in best_in_country or key > best_in_country[a["cc"]][0]:
            best_in_country[a["cc"]] = (key, a)
    for _, a in best_in_country.values():
        chosen.setdefault(a["code"], a)
    rest = sorted((a for a in air if a["cc"] != "IN" and a["code"] not in chosen and a["rank"] >= 3),
                  key=lambda a: (-a["rank"], -airport_pop(a)))
    world = sum(1 for a in chosen.values() if a["cc"] != "IN")
    for a in rest:
        if world >= WORLD_AIRPORTS:
            break
        chosen[a["code"]] = a
        world += 1

    def alias_for(city):
        base = city.split(" (")[0]
        return ALIASES.get(fold(base), "")

    rows = []
    for a in sorted(chosen.values(), key=lambda a: (a["cc"] != "IN", a["cc"], a["city"], a["code"])):
        city = CITY_OVERRIDE.get(a["code"], a["city"])
        nm = " ".join(a["name"].split())
        rows.append([a["code"], nm, city, a["country"], a["cc"], a["rank"], alias_for(city)])

    # cities for hotel searches
    ncity = {}
    for kind, name, admin, country, cc, p, alts in places:
        if kind != 0 or p <= 0:
            continue
        ncity.setdefault(cc, []).append((p, name, admin, country, cc))
    cities = {}

    def add(t):
        p, name, admin, country, cc = t
        cities.setdefault((fold(name), cc), t)

    for t in sorted(ncity.get("IN", []), reverse=True)[:260]:
        add(t)
    wanted = {fold(n) for n in INDIA_TOURIST}
    for t in ncity.get("IN", []):
        if fold(t[1]) in wanted:
            add(t)
    taken = {}
    for t in sorted((t for cc, l in ncity.items() if cc != "IN" for t in l), reverse=True):
        if taken.get(t[4], 0) >= 5:
            continue
        taken[t[4]] = taken.get(t[4], 0) + 1
        add(t)
        if sum(1 for k in cities if k[1] != "IN") >= 340:
            break
    for a in rows:
        # every airport city is also a hotel city
        key = (fold(a[2].split(" (")[0]), a[4])
        if key not in cities:
            cities[key] = (0, a[2].split(" (")[0], "", a[3], a[4])
    for d in dests:
        # every Place is also a hotel destination (its own search text, e.g. "Ubud")
        text = PLACE_MAP.get(d["id"], (d["city"].split(" & ")[0].split(",")[0], ""))[0]
        key = (fold(text), d["countryCode"])
        if key not in cities:
            cities[key] = (0, text, d["region"], d["country"], d["countryCode"])
    crow = []
    for t in sorted(cities.values(), key=lambda t: (t[4] != "IN", -t[0], t[1])):
        crow.append([t[1], t[2], t[3], t[4], ALIASES.get(fold(t[1]), ""), int(t[0] / 1000)])

    pmap = {}
    for d in dests:
        text, code = PLACE_MAP.get(d["id"], (d["city"].split(" & ")[0].split(",")[0], ""))
        pmap[d["id"]] = [text, code if code in chosen else ""]
    missing = [d["id"] for d in dests if d["id"] not in PLACE_MAP]
    if missing:
        print("not in PLACE_MAP:", missing)

    def dump(path, obj):
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            json.dump(obj, f, ensure_ascii=False, separators=(",", ":"))
        return len(open(path, "rb").read())

    s1 = dump(assets_dir + "/compare/airports.json", {"v": 1, "a": rows})
    s2 = dump(assets_dir + "/compare/cities.json", {"v": 1, "c": crow})
    s3 = dump(assets_dir + "/compare/places.json", {"v": 1, "p": pmap})
    print("airports", len(rows), "(India %d)" % sum(1 for r in rows if r[4] == "IN"), s1, "bytes")
    print("cities", len(crow), s2, "bytes")
    print("places", len(pmap), s3, "bytes; without airport:", [k for k, v in pmap.items() if not v[1]])


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
