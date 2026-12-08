import XCTest
@testable import TravelMateCore

/// The Android tab-pass tests (ProposalsOneTest, ExploreTabTest, TripTabTest, TripProposalsTest, MoneyEditTest, MoneyFastTest, PageSearchTest, HomeCardsTest) for the Swift ports.
final class TabPassTests: XCTestCase {
    // ---- Translate ----
    func testTabsAreSpeakTalkTypeCameraAndTheRowIsOnAll() {
        XCTAssertEqual(NavData.translateSubs, ["Speak", "Talk", "Type", "Camera"])
        XCTAssertEqual(NavData.resolve("Translate", "Chat"), .tab("Translate", "Type"))
        XCTAssertEqual(NavData.resolve("Translate", "Phrases"), .tab("Translate", "Type"))
        XCTAssertEqual(NavData.resolve("Translate", "Type"), .tab("Translate", "Type"))
        for s in NavData.translateSubs { XCTAssertTrue(TranslateQuick.shownOn(s)) }
        for s in ["Maps", "Home", "Languages", "Expenses"] { XCTAssertFalse(TranslateQuick.shownOn(s)) }
        XCTAssertEqual(TranslateQuick.historyOrder("Talk").first, .talk); XCTAssertEqual(TranslateQuick.historyOrder("Type").first, .chat); XCTAssertEqual(TranslateQuick.historyOrder("Camera").first, .speak)
        XCTAssertEqual(Shortcuts.find("chat")?.sub, "Type"); XCTAssertEqual(Shortcuts.find("chat")?.label, "Type")
        XCTAssertEqual(NavData.tabLabel("Group"), "Split")
    }

    func testLanguagePickerOrderAndRecents() {
        let names = ["en": "English", "hi": "Hindi", "fr": "French", "vi": "Vietnamese", "de": "German", "ja": "Japanese"]
        let all = names.keys.sorted()
        let nm: (String) -> String = { names[$0]! }
        let none = LangPick.order(all: all, recent: ["ja", "xx"], packs: ["vi", "fr"], query: "", base: "en", name: nm)
        XCTAssertEqual(none, ["ja", "en", "fr", "vi", "de", "hi"])
        XCTAssertEqual(LangPick.order(all: all, recent: [], packs: [], query: "h", base: "en", name: nm), ["hi", "en", "fr"])
        var r: [String] = []; for c in ["a", "b", "c", "a", "d", "e"] { r = LangPick.rememberUse(r, c) }
        XCTAssertEqual(r, ["e", "d", "a", "c"]); XCTAssertEqual(LangPick.decode(LangPick.encode(r)), r); XCTAssertEqual(LangPick.decode(nil), [])
        XCTAssertEqual(LangPick.neededCodes(["hi", "en", "hi", "fr", ""], have: ["fr"]), ["hi"])
        XCTAssertEqual(ChatRules.needPackMessage(["Hindi"]), "Download Hindi first (tap Download), then send again. After that it works with no internet.")
        XCTAssertEqual(ChatRules.needPackMessage([]), "")
        XCTAssertEqual(PhrasebookStart.category(requested: "Saved", savedCount: 0, ownCount: 0, first: "Basics"), "Basics")
        XCTAssertEqual(PhrasebookStart.category(requested: "Saved", savedCount: 2, ownCount: 0, first: "Basics"), "Saved")
        XCTAssertEqual(PhrasebookStart.category(requested: nil, savedCount: 2, ownCount: 0, first: "Basics"), "Basics")
        XCTAssertEqual(PackProgress.percent(soFarBytes: 0, totalBytes: 0), nil)
        XCTAssertEqual(PackProgress.percent(soFarBytes: 15 * 1024 * 1024, totalBytes: 0), 50)
        XCTAssertEqual(PackProgress.percent(soFarBytes: 1 << 40, totalBytes: 100), 99)
        XCTAssertEqual(PackProgress.label(name: "Japanese", percent: 40, online: true), "Downloading Japanese 40%… tap to cancel")
        XCTAssertEqual(PackProgress.label(name: "Japanese", percent: nil, online: false), "Waiting for internet… tap to cancel")
    }

    func testFirstPair() {
        XCTAssertEqual(FirstPair.decide(alreadyAnswered: false, hasStoredPair: false, existingInstall: false, tripCountry: nil), .ask)
        XCTAssertEqual(FirstPair.decide(alreadyAnswered: true, hasStoredPair: false, existingInstall: false, tripCountry: nil), .nothing)
        XCTAssertEqual(FirstPair.decide(alreadyAnswered: false, hasStoredPair: true, existingInstall: false, tripCountry: "vn"), .nothing)
        XCTAssertEqual(FirstPair.decide(alreadyAnswered: false, hasStoredPair: false, existingInstall: true, tripCountry: "vn"), .nothing)
        XCTAssertTrue(FirstPair.isExistingInstall(firstInstallMillis: 1000, lastUpdateMillis: 1000 + 86_400_000)); XCTAssertFalse(FirstPair.isExistingInstall(firstInstallMillis: 1000, lastUpdateMillis: 5000))
        XCTAssertEqual(FirstPair.decide(alreadyAnswered: false, hasStoredPair: false, existingInstall: false, tripCountry: "vn"), .useTripLanguage)
        XCTAssertEqual(FirstPair.tripLanguage("VN"), "vi")
        XCTAssertEqual(FirstPair.decide(alreadyAnswered: false, hasStoredPair: false, existingInstall: false, tripCountry: "gb"), .ask)
        XCTAssertEqual(FirstPair.suggestion(tripCountry: "vn", phoneCountry: "jp"), "vi"); XCTAssertEqual(FirstPair.suggestion(tripCountry: nil, phoneCountry: "jp"), "ja"); XCTAssertEqual(FirstPair.suggestion(tripCountry: nil, phoneCountry: nil), "hi")
    }

    // ---- Explore ----
    func testMapStartCountryFirstAndLayout() {
        let box = [10.0, 100.0, 12.0, 102.0]
        XCTAssertEqual(MapStart.startView(hotel: (1, 2), lastKnown: (3, 4), savedBoxes: [box]), MapStart.View(lat: 1, lon: 2, zoom: 12))
        XCTAssertEqual(MapStart.startView(hotel: nil, lastKnown: (3, 4), savedBoxes: [box])?.lat, 3)
        XCTAssertEqual(MapStart.startView(hotel: nil, lastKnown: nil, savedBoxes: [box]), MapStart.View(lat: 11, lon: 101, zoom: 11))
        XCTAssertNil(MapStart.startView(hotel: nil, lastKnown: nil, savedBoxes: []))
        func dest(_ id: String, _ cc: String) -> Destination { Destination(id: id, name: id, country: cc, countryCode: cc) }
        let l = [dest("a", "IN"), dest("b", "JP"), dest("c", "IN"), dest("d", "JP")]
        XCTAssertEqual(Destinations.countryFirst(l, "jp").map { $0.id }, ["b", "d", "a", "c"])
        for c in [nil, "", "xx"] as [String?] { XCTAssertEqual(Destinations.countryFirst(l, c).map { $0.id }, ["a", "b", "c", "d"]) }
        XCTAssertEqual(MapsLayout.tiles, ["Save Place", "Offline Map", "More"]); XCTAssertEqual(MapsLayout.moreItems.count, 8)
        XCTAssertEqual(MapsLayout.takeMeBackLabel("Hanoi Inn"), "Take me back to Hanoi Inn"); XCTAssertEqual(MapsLayout.takeMeBackLabel("  "), "Take me back to your hotel")
        XCTAssertTrue(MapsLayout.showTakeMeBack(true)); XCTAssertFalse(MapsLayout.showTakeMeBack(false))
    }

    func testCountryAt() {
        XCTAssertEqual(CountryAt.of(21.03, 105.85), "vn")
        XCTAssertEqual(CountryAt.forSavedMap(box: [20.99, 105.80, 21.07, 105.90], fallback: "in"), "vn")
        XCTAssertEqual(CountryAt.of(35.01, 135.77), "jp"); XCTAssertEqual(CountryAt.of(48.86, 2.35), "fr"); XCTAssertEqual(CountryAt.of(40.7, -74.0), "us"); XCTAssertEqual(CountryAt.of(-33.9, 151.2), "au")
        XCTAssertNil(CountryAt.of(-45.0, -130.0))
        XCTAssertEqual(CountryAt.forSavedMap(box: [-46, -131, -44, -129], fallback: "in"), "in"); XCTAssertEqual(CountryAt.forSavedMap(box: nil, fallback: "in"), "in")
        XCTAssertNil(CountryAt.of(Double.nan, 0)); XCTAssertNotNil(CountryAt.ofBox(20, 105, 22, 106))
    }

    func testNearbyToiletAndTaxi() {
        for k in [Nearby.FOOD, Nearby.PHARMACY, Nearby.ATM, Nearby.HOSPITAL, Nearby.TOILET, Nearby.TAXI] { XCTAssertTrue(Nearby.tiles.contains { $0.0 == k }, k); XCTAssertTrue(Nearby.allKeys.contains(k), k) }
        XCTAssertEqual(Nearby.moreNeeded(Nearby.TOILET), [Nearby.TOILET])
        XCTAssertTrue(Nearby.queryMore(Nearby.TOILET, lat: 1, lon: 2, radiusM: 1000).contains("amenity=toilets"))
        func place(_ id: Int64, _ cat: String, _ extra: String) -> Place { Place(id: id, name: "p\(id)", category: cat, lat: 0, lon: 0, extra: extra, savedAt: 0) }
        let taxi = place(1, Nearby.TRANSPORT, "{\"k\":\"taxi\"}"), bus = place(2, Nearby.TRANSPORT, "{\"k\":\"bus\"}"), toilet = place(3, Nearby.TOILET, "{\"k\":\"toilets\"}")
        XCTAssertEqual(Nearby.select(Nearby.TAXI, [taxi, bus, toilet]).map { $0.id }, [1])
        XCTAssertEqual(Nearby.select(Nearby.TOILET, [taxi, bus, toilet]).map { $0.id }, [3])
        XCTAssertEqual(Nearby.select(Nearby.TRANSPORT, [taxi, bus, toilet]).map { $0.id }, [1, 2])
    }

    // ---- Trip ----
    func testPlanFormRulesAndPassport() {
        let d = [PlanLogic.defaultLead]
        XCTAssertFalse(PlanLogic.hasMoreOptions(repeats: false, leads: d, confirmation: "", hasDocsOrFiles: false, notes: "  ", leaveAlert: false))
        XCTAssertTrue(PlanLogic.hasMoreOptions(repeats: true, leads: d, confirmation: "", hasDocsOrFiles: false, notes: "", leaveAlert: false))
        XCTAssertTrue(PlanLogic.hasMoreOptions(repeats: false, leads: [], confirmation: "", hasDocsOrFiles: false, notes: "", leaveAlert: false))
        XCTAssertTrue(PlanLogic.hasMoreOptions(repeats: false, leads: [30], confirmation: "", hasDocsOrFiles: false, notes: "", leaveAlert: false))
        XCTAssertTrue(PlanLogic.hasMoreOptions(repeats: false, leads: d, confirmation: "ABC", hasDocsOrFiles: false, notes: "", leaveAlert: false))
        XCTAssertTrue(PlanLogic.hasMoreOptions(repeats: false, leads: d, confirmation: "", hasDocsOrFiles: true, notes: "", leaveAlert: false))
        XCTAssertTrue(PlanLogic.hasMoreOptions(repeats: false, leads: d, confirmation: "", hasDocsOrFiles: false, notes: "cash", leaveAlert: false))
        XCTAssertTrue(PlanLogic.hasMoreOptions(repeats: false, leads: d, confirmation: "", hasDocsOrFiles: false, notes: "", leaveAlert: true))
        XCTAssertEqual(PlanLogic.typedOverSuggestion(old: "21:00", new: "21:001", fresh: true), "1")
        XCTAssertEqual(PlanLogic.typedOverSuggestion(old: "21:00", new: "21:001530", fresh: true), "1530")
        XCTAssertEqual(PlanLogic.typedOverSuggestion(old: "21:00", new: "21:001", fresh: false), "21:001")
        XCTAssertEqual(PlanLogic.typedOverSuggestion(old: "21:00", new: "21:0", fresh: true), "21:0")
        XCTAssertEqual(PlanLogic.typedOverSuggestion(old: "", new: "", fresh: true), "")
        XCTAssertEqual(PlanLogic.autoColon("1430"), "14:30"); XCTAssertEqual(PlanLogic.autoColon("0905"), "09:05"); XCTAssertEqual(PlanLogic.autoColon("14:3"), "14:3"); XCTAssertEqual(PlanLogic.autoColon("930"), "930")

        // default start is the next full hour on the destination clock
        let now = Date(timeIntervalSince1970: 1_796_725_200)               // 2026-12-08T10:20:00Z
        let paris = TimeZone(identifier: "Europe/Paris")!, hcm = TimeZone(identifier: "Asia/Ho_Chi_Minh")!, utc = TimeZone(identifier: "UTC")!
        let today = Zones.day(utc, now)
        XCTAssertEqual(PlanLogic.defaultStart(now: now, zone: paris).minutes, 12 * 60); XCTAssertEqual(PlanLogic.defaultStart(now: now, zone: paris).day, today)
        XCTAssertEqual(PlanLogic.defaultStart(now: now, zone: hcm).minutes, 18 * 60)
        let late = now.addingTimeInterval(6 * 3600 + 20 * 60)               // 16:40Z = 23:40 in Ho Chi Minh
        let r = PlanLogic.defaultStart(now: late, zone: hcm); XCTAssertEqual(r.minutes, 0); XCTAssertEqual(r.day, today + 1)
        let f = PlanLogic.defaultStart(now: late, zone: utc, wantedDay: today + 4); XCTAssertEqual(f.minutes, 9 * 60); XCTAssertEqual(f.day, today + 4)

        // passport with a saved document but no date
        let t = Trip(id: "t1", name: "Vietnam", country: "vn")
        XCTAssertTrue(ReadyGo.passportCheck(nil, t, today: today).detail.hasPrefix("No passport saved"))
        let c = ReadyGo.passportCheck(nil, t, today: today, hasDoc: true)
        XCTAssertFalse(c.ok); XCTAssertTrue(c.detail.contains("no expiry date")); XCTAssertFalse(c.detail.contains("No passport saved"))
        var facts = ReadyFacts(); facts.hasPassportDoc = true
        XCTAssertTrue(ReadyGo.evaluate(facts, t, today: today).first { $0.key == ReadyGo.passport }!.detail.contains("no expiry date"))
    }

    func testCountryPicker() {
        let names = ["vn": "Vietnam", "us": "United States", "gb": "United Kingdom", "tr": "Türkiye", "ie": "Ireland", "jp": "Japan", "fr": "France"]
        let all = names.keys.sorted { names[$0]! < names[$1]! }
        let nm: (String) -> String = { names[$0]! }
        XCTAssertEqual(CountryChoices.shown(all: all, name: nm, query: "viet", recent: []).rest, ["vn"])
        XCTAssertEqual(CountryChoices.shown(all: all, name: nm, query: "TURKIYE", recent: []).rest, ["tr"])
        XCTAssertEqual(CountryChoices.shown(all: all, name: nm, query: "jp", recent: []).rest, ["jp"])
        XCTAssertEqual(CountryChoices.shown(all: all, name: nm, query: "an", recent: []).rest.sorted(), ["fr", "ie", "jp"])
        XCTAssertEqual(CountryChoices.shown(all: all, name: nm, query: "ire", recent: []).rest.first, "ie")
        let r = CountryChoices.shown(all: all, name: nm, query: "", recent: ["vn", "ie"])
        XCTAssertEqual(r.first, ["vn", "ie", "us", "gb", "fr", "jp", "tr"]); XCTAssertEqual(r.first.count + r.rest.count, all.count)
        var l: [String] = []; for c in ["a1", "b2", "c3", "a1", "d4", "e5", "f6"] { l = CountryChoices.pushRecent(l, c) }
        XCTAssertEqual(l, ["f6", "e5", "d4", "a1", "c3"]); XCTAssertEqual(CountryChoices.parse(CountryChoices.encode(l)), l); XCTAssertEqual(CountryChoices.parse(nil), [])
    }

    // ---- Money ----
    private let rates = ["USD": 1.0, "EUR": 0.5, "GBP": 0.8]
    private func old() -> Expense { Expense(id: 7, title: "Lunch", amountMinor: 1000, currency: "EUR", category: "Food", paidBy: "Me", participants: "Me", dateMillis: 123, business: false, payment: "Cash", homeMinor: 2000, homeCurrency: "USD", ledger: "") }

    func testExpenseEdit() {
        let u = ExpenseEdit.updated(old(), title: " Dinner ", amountMinor: 1000, currency: "EUR", categoryLabel: "Food", paidBy: "Anna", participants: "Me, Anna", business: true, payment: "Card", ledgerStored: "Business", home: "USD", rates: rates)
        XCTAssertEqual(u.id, 7); XCTAssertEqual(u.dateMillis, 123); XCTAssertEqual(u.title, "Dinner"); XCTAssertEqual(u.paidBy, "Anna"); XCTAssertEqual(u.payment, "Card"); XCTAssertEqual(u.ledger, "Business"); XCTAssertTrue(u.business)
        XCTAssertEqual(ExpenseEdit.updated(old(), title: "Lunch", amountMinor: 1000, currency: "EUR", categoryLabel: "Food", paidBy: "Me", participants: "Me", business: false, payment: "Cash", ledgerStored: "", home: "USD", rates: rates).homeMinor, 2000)
        let a = ExpenseEdit.updated(old(), title: "Lunch", amountMinor: 3000, currency: "EUR", categoryLabel: "Food", paidBy: "Me", participants: "Me", business: false, payment: "Cash", ledgerStored: "", home: "USD", rates: rates)
        XCTAssertEqual(a.homeMinor, Insights.freeze(amountMinor: 3000, currency: "EUR", home: "USD", rates: rates)); XCTAssertEqual(a.homeMinor, 6000)
        let c = ExpenseEdit.updated(old(), title: "Lunch", amountMinor: 1000, currency: "GBP", categoryLabel: "Food", paidBy: "Me", participants: "Me", business: false, payment: "Cash", ledgerStored: "", home: "USD", rates: rates)
        XCTAssertEqual(c.currency, "GBP"); XCTAssertEqual(c.homeMinor, Insights.freeze(amountMinor: 1000, currency: "GBP", home: "USD", rates: rates))
        XCTAssertEqual(ExpenseEdit.updated(old(), title: "  ", amountMinor: 1000, currency: "EUR", categoryLabel: "Food", paidBy: " ", participants: "Me", business: false, payment: "", ledgerStored: "", home: "USD", rates: rates).title, "Expense")
        XCTAssertEqual(ExpenseEdit.updated(old(), title: "x", amountMinor: 1000, currency: "EUR", categoryLabel: "Food", paidBy: " ", participants: "Me", business: false, payment: "", ledgerStored: "", home: "USD", rates: rates).paidBy, "Me")
        var s = old(); s.category = Insights.settlement
        XCTAssertEqual(ExpenseEdit.keepCategory(s, picked: nil), Insights.settlement); XCTAssertNil(ExpenseEdit.keepCategory(old(), picked: nil)); XCTAssertEqual(ExpenseEdit.keepCategory(old(), picked: .transport), Cat.transport.rawValue)
        let day: Int64 = 86_400_000, now = 10 * day
        XCTAssertTrue(RateAge.shouldAutoUpdate(fetchedAtMillis: 0, nowMillis: now, online: true)); XCTAssertFalse(RateAge.shouldAutoUpdate(fetchedAtMillis: 0, nowMillis: now, online: false))
        XCTAssertTrue(RateAge.shouldAutoUpdate(fetchedAtMillis: now - day - 1, nowMillis: now, online: true)); XCTAssertFalse(RateAge.shouldAutoUpdate(fetchedAtMillis: now - day, nowMillis: now, online: true))
        XCTAssertEqual(RateAge.text(1), "Rates from yesterday")
    }

    func testCurrencyPickRecentPairsAndSplitBill() {
        XCTAssertEqual(CurrencyPick.initial(trip: "vnd", lastUsed: "EUR", phone: "INR", home: "USD"), "VND")
        XCTAssertEqual(CurrencyPick.initial(trip: nil, lastUsed: "EUR", phone: "INR", home: "USD"), "EUR")
        XCTAssertEqual(CurrencyPick.initial(trip: nil, lastUsed: nil, phone: "INR", home: "USD"), "INR")
        XCTAssertEqual(CurrencyPick.initial(trip: nil, lastUsed: "", phone: "", home: "USD"), "USD")
        XCTAssertEqual(CurrencyPick.initial(trip: nil, lastUsed: nil, phone: nil, home: "??"), "USD")
        func p(_ a: String, _ b: String) -> RateTrend.Pair { RateTrend.Pair(a, b) }
        var l: [RateTrend.Pair] = []
        l = RecentPairs.push(l, p("VND", "USD")); l = RecentPairs.push(l, p("EUR", "USD")); l = RecentPairs.push(l, p("VND", "USD"))
        XCTAssertEqual(l, [p("VND", "USD"), p("EUR", "USD")])
        l = RecentPairs.push(l, p("THB", "USD")); l = RecentPairs.push(l, p("JPY", "USD"))
        XCTAssertEqual(l, [p("JPY", "USD"), p("THB", "USD"), p("VND", "USD")]); XCTAssertEqual(RecentPairs.push(l, p("USD", "USD")), l)

        typealias P = SplitBill.Person
        let four = [P("Me", 12000), P("Raj", 0), P("Mia", 0), P("Tom", 0)]
        XCTAssertEqual(SplitBill.share(four), 3000)
        let t = SplitBill.transfers(four, currency: "EUR")
        XCTAssertEqual(t.count, 3); XCTAssertTrue(t.allSatisfy { $0.to == "Me" && $0.amountMinor == 3000 && $0.currency == "EUR" }); XCTAssertEqual(Set(t.map { $0.from }), ["Raj", "Mia", "Tom"])
        let two = SplitBill.transfers([P("Me", 6000), P("Raj", 3000), P("Mia", 0)], currency: "USD")
        XCTAssertEqual(two.count, 1); XCTAssertEqual(two[0].from, "Mia"); XCTAssertEqual(two[0].to, "Me"); XCTAssertEqual(two[0].amountMinor, 3000)
        XCTAssertEqual(SplitBill.transfers([P("A", 1000), P("B", 0), P("C", 0)], currency: "USD").reduce(0) { $0 + $1.amountMinor }, 666)
        XCTAssertTrue(SplitBill.transfers([P("Me", 0), P("Raj", 0)], currency: "USD").isEmpty)
        XCTAssertTrue(SplitBill.transfers([P("Me", 500)], currency: "USD").isEmpty)
        XCTAssertTrue(SplitBill.transfers([P("Me", 500), P("  ", 0)], currency: "USD").isEmpty)
        XCTAssertTrue(SplitBill.transfers([P("Me", 1000), P("Raj", 1000)], currency: "USD").isEmpty)
        XCTAssertEqual(SplitBill.cleanName("  Raj,   K "), "Raj K")
        XCTAssertEqual(SplitBill.transfers([P("Me", 2000), P("Raj, Jr", 0)], currency: "USD").first?.from, "Raj Jr")
        let lines = SplitBill.message(title: "Dinner", people: four, currency: "EUR").components(separatedBy: "\n")
        XCTAssertEqual(lines[0], "Splitting Dinner: 120.00 EUR between 4 people, 30.00 EUR each.")
        XCTAssertEqual(Array(lines[1...3]), ["- Raj pays Me 30.00 EUR", "- Mia pays Me 30.00 EUR", "- Tom pays Me 30.00 EUR"]); XCTAssertEqual(lines[4], "Sent from Travel Buddy.")
        let even = SplitBill.message(title: "", people: [P("Me", 0), P("Raj", 0)], currency: "USD")
        XCTAssertTrue(even.contains("Everyone is even")); XCTAssertTrue(even.hasPrefix("Splitting our bill"))
        XCTAssertEqual(SplitBill.defaultNames(3), ["Me", "Friend 2", "Friend 3"]); XCTAssertEqual(SplitBill.defaultNames(0).count, 2); XCTAssertEqual(SplitBill.defaultNames(99).count, 12)
    }

    // ---- Home ----
    func testHeroPrimaryActionTileSetsAndSearch() {
        let part = ReadySummary(done: 3, total: 10), full = ReadySummary(done: 10, total: 10)
        XCTAssertEqual(HomeCards.primaryLabel(.before, part), "Get ready for this trip"); XCTAssertEqual(HomeCards.primaryLabel(.before, nil), "Get ready for this trip")
        XCTAssertNil(HomeCards.primaryLabel(.before, full)); XCTAssertEqual(HomeCards.primaryLabel(.on, part), "Take me back to my hotel"); XCTAssertEqual(HomeCards.primaryLabel(.after, full), "Start a new trip")
        XCTAssertEqual(Shortcuts.defaults(.holiday, .before, hasTrip: false), ["speak", "camera", "phrases", "currency", "maps", "docs", "compare", "languages"])
        for m in TravelMode.allCases { XCTAssertEqual(Shortcuts.defaults(m, .before, hasTrip: false).count, 8); XCTAssertTrue(Shortcuts.defaults(m, .before).contains("speak")) }
        XCTAssertEqual(Shortcuts.current("maps", .holiday, phase: .before, hasTrip: false), ["maps"])

        XCTAssertEqual(PageSearch.find("passport").first?.key, "docs"); XCTAssertEqual(PageSearch.find("weather").first?.key, "weather"); XCTAssertEqual(PageSearch.find("flight").first?.key, "compare")
        XCTAssertTrue(PageSearch.find("split").map { $0.key }.contains("group")); XCTAssertTrue(PageSearch.find("lost").map { $0.key }.contains("back"))
        XCTAssertEqual(PageSearch.find("currency").first?.key, "currency"); XCTAssertEqual(PageSearch.find("sos").first?.key, "sos")
        XCTAssertTrue(PageSearch.find("").isEmpty); XCTAssertTrue(PageSearch.find("p").isEmpty); XCTAssertTrue(PageSearch.find("qqzzxx").isEmpty)
        XCTAssertTrue(PageSearch.find("passport zzz").isEmpty); XCTAssertTrue(PageSearch.find("pass visa").map { $0.key }.contains("docs"))
        for s in Shortcuts.all { XCTAssertTrue(PageSearch.find(s.label, limit: 40).contains { $0.sub == s.sub && $0.group == s.group }, s.label) }
        XCTAssertTrue(PageSearch.find("ready to go?").map { $0.key }.contains("ready"))
    }
}
