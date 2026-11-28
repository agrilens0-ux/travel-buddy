import SwiftUI
import PhotosUI
import UIKit
import TravelMateCore
import Translation

// MARK: opening a screen from an assistant answer or a search result

struct ToolDestination: View {
    let target: Target; let arg: String?
    var body: some View {
        switch target {
        case .CAMERA: if #available(iOS 18.0, *) { CameraTranslateView() } else { Needs18() }
        case .CHAT, .TALK: if #available(iOS 18.0, *) { TalkView() } else { Needs18() }
        case .PHRASES, .LANGUAGES: if #available(iOS 18.0, *) { PhrasebookView() } else { Needs18() }
        case .HOTEL_DIRECTIONS: TakeMeBackView()
        case .MAPS: MapScreen()
        case .NEARBY: NearbyView(initial: arg)
        case .CURRENCY: CurrencyView()
        case .EXPENSES: ExpensesView()
        case .SOS, .SAFETY: SosView()
        case .PLAN, .MEETINGS: PlanView()
        case .DOCS: DocumentsView()
        case .READY: ReadinessView()
        case .ESSENTIALS, .INTEL: CountryGuideView()
        case .TIME: TimeView()
        case .SETTINGS, .BACKUP: SecurityView()
        case .PLANNER: PlanDayView()
        case .SEARCH: SearchView()
        case .CLIENTS: ClientsView()
        case .PACKING: PackingView()
        case .TAXI: TaxiCardView()
        case .TRAVELS: TravelsView()
        case .CALL_EMERGENCY: Color.clear.onAppear { if let a = arg, let u = URL(string: "tel:\(a)") { UIApplication.shared.open(u) } }
        }
    }
}

struct Opened: Identifiable { let target: Target; let arg: String?; var id: String { target.rawValue + (arg ?? "") } }

// MARK: the offline assistant ("Ask for help")

struct AssistantView: View {
    @Environment(PlacesStore.self) private var places
    @Environment(PlanStore.self) private var plan
    @Environment(RateStore.self) private var rates
    @Environment(MedicalStore.self) private var medical
    @Environment(CountryService.self) private var country
    @Environment(AiSettingsStore.self) private var ai
    @State private var loc = LocationService()
    @State private var speech = SpeechService()
    @State private var text = ""
    @State private var reply: Reply?
    @State private var heard = ""
    @State private var opened: Opened?
    @State private var listening = false

    var body: some View {
        Form {
            Section("Tell me what you need") {
                TextField("For example: I lost my passport", text: $text).submitLabel(.send).onSubmit { ask() }
                HStack {
                    Button("Ask") { ask() }.buttonStyle(.borderedProminent).disabled(text.trimmingCharacters(in: .whitespaces).isEmpty)
                    Spacer()
                    Button { Task { await toggleMic() } } label: { Label(listening ? "Done" : "Speak", systemImage: listening ? "stop.circle.fill" : "mic.fill") }.buttonStyle(.bordered)
                }
                if listening { Text(speech.heard.isEmpty ? "Listening…" : speech.heard).foregroundStyle(.secondary) }
                if !speech.problem.isEmpty { Text(speech.problem).font(.footnote).foregroundStyle(.red) }
                Text("This works on the phone, with no internet and no AI. Try: \"take me to my hotel\", \"find a pharmacy\", \"50000 dong in usd\", \"lunch 500 dong split with Raj\".").font(.footnote).foregroundStyle(.secondary)
            }
            if let r = reply {
                Section("Answer") {
                    Text(r.text)
                    ForEach(Array(r.actions.enumerated()), id: \.offset) { _, a in Button(a.label) { opened = Opened(target: a.target, arg: a.arg) } }
                }
            } else if !heard.isEmpty { Section { Text("I did not understand that yet. Try different words, or ask the AI guide.").foregroundStyle(.secondary) } }
        }
        .navigationTitle("Ask for help").onAppear { loc.start() }.onDisappear { loc.stop() }
        .sheet(item: $opened) { o in NavigationStack { ToolDestination(target: o.target, arg: o.arg).toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { opened = nil } } } } }
    }

    private func toggleMic() async {
        if listening { speech.stop(); listening = false; if !speech.heard.isEmpty { text = speech.heard; ask() } }
        else { await speech.start(language: "en"); listening = speech.listening }
    }

    private func ask() {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines); guard !t.isEmpty else { return }
        heard = t; reply = Assistant.reply(Assistant.classify(t), t, context())
    }

    private func context() -> AssistantContext {
        var c = AssistantContext()
        let here = loc.here; let iso = country.current
        c.country = iso.flatMap { Locale(identifier: "en").localizedString(forRegionCode: $0.uppercased()) }
        if let h = SafePlaces.choose(places.safePlaces, here: here) { c.hotelName = h.name; if let me = here { c.hotelKm = Nav.distanceM(me, h.at) / 1000 } }
        if let n = plan.sorted.first(where: { $0.timeMillis >= Int64(Date().timeIntervalSince1970 * 1000) - 30 * 60_000 }) { c.nextPlanTitle = n.title; c.nextPlanWhen = Date(timeIntervalSince1970: Double(n.timeMillis) / 1000).formatted(date: .abbreviated, time: .shortened) }
        c.ratesAgeDays = rates.fetchedAt.map { Int64(max(0, Date().timeIntervalSince($0)) / 86_400) }
        c.embassyNote = medical.card.embassy.isEmpty ? nil : medical.card.embassy
        c.emergencyNumber = EmergencyData.forCountry(iso).first?.number
        let r = rates.rates; c.convert = { a, f, t in CurrencyLogic.convert(a, from: f, to: t, rates: r) }
        c.homeCurrency = rates.homeCurrency; c.localCurrency = CurrencyLogic.currencyOf(iso)
        c.backupDaysAgo = { let t = UserDefaults.standard.double(forKey: "tm_last_backup"); return t > 0 ? Int64(max(0, Date().timeIntervalSince1970 - t) / 86_400) : nil }()
        c.batteryPercent = { UIDevice.current.isBatteryMonitoringEnabled = true; let l = UIDevice.current.batteryLevel; return l < 0 ? nil : Int(l * 100) }()
        return c
    }
}

// MARK: search everything

struct SearchView: View {
    @Environment(ExpenseStore.self) private var expenses
    @Environment(PlanStore.self) private var plan
    @Environment(DocumentStore.self) private var docs
    @Environment(ClientStore.self) private var clients
    @Environment(PlacesStore.self) private var places
    @State private var query = ""
    @State private var opened: Opened?

    var body: some View {
        let items = expenses.expenses.map { SearchItem(kind: "Expense", title: $0.title, subtitle: "\(Splitter.format($0.amountMinor)) \($0.currency)", target: .EXPENSES) }
            + plan.events.map { SearchItem(kind: "Plan", title: $0.title, subtitle: ($0.placeName ?? "") + " " + $0.notes, target: .PLAN) }
            + docs.live.map { SearchItem(kind: "Document", title: $0.title, subtitle: $0.type + " " + $0.holder, target: .DOCS) }
            + clients.clients.map { SearchItem(kind: "Client", title: $0.name, subtitle: [$0.company, $0.role, $0.tags].joined(separator: " "), target: .CLIENTS) }
            + places.pins.map { SearchItem(kind: "Place", title: $0.name, subtitle: $0.note, target: .MAPS) }
        let found = UniversalSearch.search(query, items)
        List {
            if query.trimmingCharacters(in: .whitespaces).count < 2 { Text("Type at least two letters to search your expenses, plans, documents, clients and places.").foregroundStyle(.secondary) }
            else if found.isEmpty { Text("Nothing found.").foregroundStyle(.secondary) }
            ForEach(found, id: \.title) { i in Button { opened = Opened(target: i.target, arg: i.arg) } label: { VStack(alignment: .leading) { Text(i.title).font(.headline); Text(i.kind + (i.subtitle.trimmingCharacters(in: .whitespaces).isEmpty ? "" : " · " + i.subtitle)).font(.footnote).foregroundStyle(.secondary) } }.foregroundStyle(.primary) }
        }
        .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always)).navigationTitle("Search")
        .sheet(item: $opened) { o in NavigationStack { ToolDestination(target: o.target, arg: o.arg).toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { opened = nil } } } } }
    }
}

// MARK: ready check

struct ReadinessView: View {
    @Environment(RateStore.self) private var rates
    @Environment(DocumentStore.self) private var docs
    @Environment(CheckInStore.self) private var checkIn
    @Environment(CountryService.self) private var country
    @State private var offline = OfflineMaps()
    @State private var languageReady = false
    @State private var notificationsOn = true

    var body: some View {
        let iso = country.current; let today = DocumentReminders.localToday()
        let langs = LangData.suggest(iso).filter { AppleLang.supported($0) }
        let passport = docs.live.filter { $0.type == "Passport" }.compactMap { $0.expiryDay }.max()
        let input = ReadinessInput(needsLanguage: !langs.isEmpty, languageReady: languageReady, speechApplicable: false, speechReady: false, mapSaved: offline.areas.contains { $0.complete },
            currencyNeeded: CurrencyLogic.currencyOf(iso).map { $0 != rates.homeCurrency } ?? false, ratesAgeDays: rates.fetchedAt.map { Int64(max(0, Date().timeIntervalSince($0)) / 86_400) },
            passportDaysLeft: passport.map { $0 - today }, contacts: checkIn.state.contactPhone.isEmpty ? 0 : 1,
            backupDaysAgo: { let t = UserDefaults.standard.double(forKey: "tm_last_backup"); return t > 0 ? Int64(max(0, Date().timeIntervalSince1970 - t) / 86_400) : nil }(), notificationsOn: notificationsOn)
        let items = Readiness.evaluate(input)
        List {
            Section { Text("\(Readiness.percent(items))% ready").font(.title2.bold()); ProgressView(value: Double(Readiness.percent(items)), total: 100) }
            Section("Checklist") {
                ForEach(items, id: \.title) { it in
                    HStack(alignment: .top) { Image(systemName: it.ok ? "checkmark.circle.fill" : "exclamationmark.circle.fill").foregroundStyle(it.ok ? .green : .orange)
                        VStack(alignment: .leading) { Text(it.title).font(.subheadline.bold()); Text(it.detail).font(.footnote).foregroundStyle(.secondary) } }
                }
            }
            Section { Text("Speech works through the phone's own service on iPhone, so there is no separate speech download to check.").font(.footnote).foregroundStyle(.secondary) }
        }
        .navigationTitle("Am I ready?")
        .task {
            notificationsOn = await NotificationState.allowed()
            if #available(iOS 18.0, *), let l = langs.first { let s = await LanguageAvailability().status(from: Locale.Language(identifier: "en"), to: Locale.Language(identifier: AppleLang.code(l))); languageReady = s == .installed }
        }
    }
}

// MARK: country guide

struct CountryGuideView: View {
    @Environment(CountryService.self) private var countryService
    @Environment(RateStore.self) private var rates
    @Environment(FactsStore.self) private var facts
    @Environment(PackingStore.self) private var packing
    @State private var loc = LocationService()
    @State private var chosen = ""
    @State private var home = UserDefaults.standard.string(forKey: "tm_home_country") ?? (Locale.current.region?.identifier.lowercased() ?? "in")
    @State private var note = ""

    private var iso: String { chosen.isEmpty ? (countryService.current ?? "") : chosen }
    private var codes: [String] { Array(Essentials.byCountry.keys).sorted { name($0) < name($1) } }
    private func name(_ c: String) -> String { Locale(identifier: "en").localizedString(forRegionCode: c.uppercased()) ?? c.uppercased() }

    var body: some View {
        let e = Essentials.forCountry(iso); let langs = LangData.suggest(iso); let cur = CurrencyLogic.currencyOf(iso)
        List {
            Section("Country") {
                Picker("Country", selection: Binding(get: { iso }, set: { chosen = $0 })) { if !codes.contains(iso) { Text(iso.isEmpty ? "—" : name(iso)).tag(iso) }; ForEach(codes, id: \.self) { Text(name($0)).tag($0) } }
                Picker("My home country", selection: $home) { ForEach(codes, id: \.self) { Text(name($0)).tag($0) } }.onChange(of: home) { _, v in UserDefaults.standard.set(v, forKey: "tm_home_country") }
            }
            if let e = e {
                Section("Plugs and power") { Text("Plug types \(e.plugs) · \(e.volts)V, \(e.hz)Hz"); if let h = Essentials.forCountry(home) { Text(Essentials.powerAdvice(home: h, dest: e)).font(.footnote) } }
                Section("Daily life") { LabeledContent("Driving", value: e.drive); LabeledContent("Dial code", value: e.dial); if let c = cur { LabeledContent("Currency", value: c) }; Text("Tipping: \(e.tipping)").font(.footnote) }
            } else { Section { Text("No bundled facts for this country yet.").foregroundStyle(.secondary) } }
            Section("Emergency numbers") { ForEach(EmergencyData.forCountry(iso), id: \.number) { n in HStack { Text(n.label); Spacer(); Text(n.number).bold() } } }
            Section("Weather") {
                let days = facts.forecast
                if days.isEmpty { Text("No forecast saved yet.").foregroundStyle(.secondary) } else {
                    Text(WeatherLogic.summary(days)).font(.headline)
                    ForEach(days, id: \.date) { d in HStack { Text(WeatherLogic.dayLabel(d.date)); Spacer(); Text("\(WeatherLogic.describe(d.code)) · \(Int(d.minC))–\(Int(d.maxC)) °C") }.font(.footnote) }
                    let extras = WeatherLogic.packingExtras(days); if !extras.isEmpty { Text("Worth packing: " + extras.joined(separator: ", ")).font(.footnote); Button("Add these to my packing list") { for x in extras { packing.addCustom(kind: Packing.pack, category: "Weather", text: x) }; note = "Added." } }
                    if WeatherLogic.isStale(fetchedAtMillis: facts.saved.forecastAt, nowMillis: Int64(Date().timeIntervalSince1970 * 1000)) { Text("This forecast is more than 6 hours old.").font(.footnote).foregroundStyle(.orange) }
                }
                Button("Update the forecast for where I am") { Task { await loadWeather() } }
                Text("Only your position rounded to about 1 km is sent to Open-Meteo (no account).").font(.footnote).foregroundStyle(.secondary)
            }
            Section("Public holidays") {
                let hs = Intel.upcoming(facts.holidays(holidayKey), today: ExpiryLogic.format(DocumentReminders.localToday()))
                if hs.isEmpty { Text("None saved. Update while online.").foregroundStyle(.secondary) }
                ForEach(hs, id: \.date) { Text("\($0.date)  \($0.name)").font(.footnote) }
                Button("Update holidays") { Task { await loadHolidays() } }
                Text("From Nager.Date. Regional and religious holidays can differ, so confirm opening hours with your hotel.").font(.footnote).foregroundStyle(.secondary)
            }
            let recs = Intel.bundled(country: iso, languages: langs.map { LangData.name($0) }, currency: cur)
            Section("Facts, with where each came from") {
                ForEach(recs, id: \.title) { r in VStack(alignment: .leading, spacing: 2) { Text(r.title).font(.subheadline.bold()); Text(r.body).font(.footnote); Text((r.lastVerified.map { "Checked \($0). " } ?? "Not verified. ") + r.source).font(.caption2).foregroundStyle(.secondary) } }
            }
            Section("Official sources") { ForEach(Intel.officialLinks, id: \.1) { l in if let u = URL(string: l.1) { Link(l.0, destination: u) } } }
            if !note.isEmpty { Text(note).font(.footnote) }
        }
        .navigationTitle("Country guide").onAppear { loc.start() }.onDisappear { loc.stop() }.onChange(of: loc.location) { _, l in countryService.update(from: l) }
    }

    private var holidayKey: String { "\(iso)-\(Calendar.current.component(.year, from: Date()))" }
    private func loadWeather() async {
        guard let h = loc.here, let u = URL(string: WeatherLogic.url(lat: h.lat, lon: h.lon)) else { note = "Waiting for GPS."; return }
        do { let (d, r) = try await URLSession.shared.data(from: u); guard (r as? HTTPURLResponse)?.statusCode == 200 else { note = "The forecast service did not answer."; return }
            let s = String(decoding: d, as: UTF8.self); if WeatherLogic.parse(s).isEmpty { note = "The forecast could not be read." } else { facts.saveForecast(s, now: Int64(Date().timeIntervalSince1970 * 1000)); note = "Forecast saved." } }
        catch { note = "No internet, so the saved forecast is kept." }
    }
    private func loadHolidays() async {
        let y = Calendar.current.component(.year, from: Date()); guard iso.count == 2, let u = URL(string: "https://date.nager.at/api/v3/PublicHolidays/\(y)/\(iso.uppercased())") else { return }
        do { let (d, r) = try await URLSession.shared.data(from: u); guard (r as? HTTPURLResponse)?.statusCode == 200 else { note = "The holiday service has no list for this country."; return }
            facts.saveHolidays(holidayKey, String(decoding: d, as: UTF8.self), now: Int64(Date().timeIntervalSince1970 * 1000)); note = "Holidays saved." }
        catch { note = "No internet, so the saved list is kept." }
    }
}

// MARK: my travels

struct TravelsView: View {
    @Environment(StayStore.self) private var stays
    @Environment(CountryService.self) private var country
    @State private var loc = LocationService()
    @State private var home = UserDefaults.standard.string(forKey: "tm_home_country") ?? ""
    @State private var adding = false
    @State private var cc = ""; @State private var from = Date(); @State private var to = Date()

    var body: some View {
        let today = DocumentReminders.localToday()
        let year = Calendar.current.component(.year, from: Date())
        let ys = ExpiryLogic.epochDay(year: year, month: 1, day: 1)!, ye = ExpiryLogic.epochDay(year: year, month: 12, day: 31)!
        List {
            Section("This year") { LabeledContent("Days abroad", value: "\(Travels.daysAbroad(stays.stays, home: home, yearStart: ys, yearEnd: ye))"); TextField("My home country code (for example in)", text: $home).textInputAutocapitalization(.never).onChange(of: home) { _, v in UserDefaults.standard.set(v, forKey: "tm_home_country") } }
            Section("Schengen area (90 days in any 180)") {
                LabeledContent("Used", value: "\(Travels.schengenUsed(stays.stays, today: today)) of \(Travels.schengenLimit)"); LabeledContent("Left", value: "\(Travels.schengenLeft(stays.stays, today: today))")
                if let r = Travels.schengenNextRelief(stays.stays, today: today) { Text("The first day comes back on \(ExpiryLogic.format(r)).").font(.footnote) }
                Text("A guide only. Check the official rules for anything that matters.").font(.footnote).foregroundStyle(.secondary)
            }
            Section("Countries") { if stays.stays.isEmpty { Text("Nothing yet. Open this screen while abroad and today is written down.").foregroundStyle(.secondary) }
                ForEach(Travels.history(stays.stays), id: \.country) { h in HStack { Text(Locale(identifier: "en").localizedString(forRegionCode: h.country.uppercased()) ?? h.country.uppercased()); Spacer(); Text("\(h.days) days · \(h.visits) stay\(h.visits == 1 ? "" : "s")").font(.footnote).foregroundStyle(.secondary) } } }
            Section("Stays") { ForEach(stays.stays.reversed()) { s in VStack(alignment: .leading) { Text("\(s.country.uppercased())  \(ExpiryLogic.format(s.startDay)) to \(ExpiryLogic.format(s.endDay))"); if s.auto { Text("written down by the app").font(.caption).foregroundStyle(.secondary) } }.swipeActions { Button("Delete", role: .destructive) { stays.delete(s.id) } } }
                Button("Add a stay by hand") { adding = true } }
        }
        .navigationTitle("My travels").onAppear { loc.start() }.onDisappear { loc.stop() }
        .onChange(of: loc.location) { _, l in country.update(from: l) }
        .onChange(of: country.iso) { _, c in stays.autoLog(country: c, today: today) }
        .sheet(isPresented: $adding) { NavigationStack { Form { TextField("Country code (for example fr)", text: $cc).textInputAutocapitalization(.never); DatePicker("From", selection: $from, displayedComponents: .date); DatePicker("To", selection: $to, displayedComponents: .date) }
            .navigationTitle("Add a stay").toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { adding = false } }; ToolbarItem(placement: .confirmationAction) { Button("Save") { if stays.add(country: cc, start: DocumentReminders.localToday(from), end: DocumentReminders.localToday(to)) { adding = false } } } } } }
    }
}

// MARK: clients and meetings

struct ClientsView: View {
    @Environment(ClientStore.self) private var store
    @State private var query = ""; @State private var tag: String?
    @State private var adding = false

    var body: some View {
        let list = ClientTools.filter(store.clients, query: query, tag: tag)
        List {
            let tags = ClientTools.allTags(store.clients)
            if !tags.isEmpty { ScrollView(.horizontal, showsIndicators: false) { HStack { Button("All") { tag = nil }.buttonStyle(.bordered).tint(tag == nil ? .accentColor : .gray); ForEach(tags, id: \.self) { t in Button(t) { tag = t }.buttonStyle(.bordered).tint(tag == t ? .accentColor : .gray) } } } }
            if list.isEmpty { Text(store.clients.isEmpty ? "No clients yet. Tap + to add one, or scan a business card." : "No match.").foregroundStyle(.secondary) }
            ForEach(list) { c in NavigationLink { ClientDetailView(clientId: c.id) } label: { VStack(alignment: .leading) { Text(c.name).font(.headline); Text([c.role, c.company].filter { !$0.isEmpty }.joined(separator: " · ")).font(.footnote).foregroundStyle(.secondary) } } }
            if !store.clients.isEmpty { Section { ShareLink("Export all as contacts (vCard)", item: file("TravelMate clients.vcf", ClientTools.vCard(store.clients))); ShareLink("Export all as a spreadsheet (CSV)", item: file("TravelMate clients.csv", ClientTools.csv(store.clients))) } }
        }
        .searchable(text: $query).navigationTitle("Clients").toolbar { Button { adding = true } label: { Image(systemName: "plus") }.accessibilityLabel("Add client") }
        .sheet(isPresented: $adding) { ClientForm(existing: nil) }
    }
    private func file(_ name: String, _ text: String) -> URL { let f = FileManager.default.temporaryDirectory.appendingPathComponent(name); try? text.write(to: f, atomically: true, encoding: .utf8); return f }
}

struct ClientForm: View {
    let existing: Client?
    @Environment(\.dismiss) private var dismiss
    @Environment(ClientStore.self) private var store
    @State private var c = Client(name: "")
    @State private var picked: PhotosPickerItem?; @State private var showCamera = false; @State private var note = ""

    var body: some View {
        NavigationStack {
            Form {
                Section("Scan a business card") {
                    if UIImagePickerController.isSourceTypeAvailable(.camera) { Button("Take a photo of the card") { showCamera = true } }
                    PhotosPicker("Choose a photo of the card", selection: $picked, matching: .images)
                    Text("The card is read on this phone and the photo is not kept. Check every field.").font(.footnote).foregroundStyle(.secondary)
                }
                Section { TextField("Name", text: $c.name); TextField("Company", text: $c.company); TextField("Role", text: $c.role); TextField("Phone", text: $c.phone).keyboardType(.phonePad); TextField("Email", text: $c.email).keyboardType(.emailAddress).textInputAutocapitalization(.never)
                    TextField("Tags (for example supplier, hanoi)", text: $c.tags); TextField("Notes", text: $c.notes, axis: .vertical) }
                if !note.isEmpty { Text(note).font(.footnote).foregroundStyle(.orange) }
            }
            .navigationTitle(existing == nil ? "New client" : "Edit client")
            .onAppear { if let e = existing { c = e } }
            .onChange(of: picked) { _, item in Task { if let d = try? await item?.loadTransferable(type: Data.self), let img = UIImage(data: d) { await scan(img) } } }
            .sheet(isPresented: $showCamera) { CameraPicker { img in showCamera = false; Task { await scan(img) } } }
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { if existing == nil { if store.add(c) { dismiss() } else { note = "Add a name." } } else { store.update(c); dismiss() } } } }
        }
    }
    private func scan(_ img: UIImage) async {
        let t = await TextReader.read(img); let p = CardParser.parse([t])
        if p.name.isEmpty && p.email.isEmpty && p.phone.isEmpty { note = "No card details were found. Try again closer, with more light." } else { note = "Filled in from the card. Please check."; if !p.name.isEmpty { c.name = p.name }; if !p.company.isEmpty { c.company = p.company }; if !p.role.isEmpty { c.role = p.role }; if !p.phone.isEmpty { c.phone = p.phone }; if !p.email.isEmpty { c.email = p.email } }
    }
}

struct ClientDetailView: View {
    let clientId: Int64
    @Environment(ClientStore.self) private var store
    @Environment(PlanStore.self) private var plan
    @Environment(\.dismiss) private var dismiss
    @State private var editing = false; @State private var meetTitle = ""; @State private var meetDate = Date().addingTimeInterval(86_400); @State private var meetTime = "10:00"; @State private var msg = ""

    var body: some View {
        if let c = store.clients.first(where: { $0.id == clientId }) {
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let mine = plan.sorted.filter { $0.clientId == c.id }
            List {
                Section { Text([c.role, c.company].filter { !$0.isEmpty }.joined(separator: " · ")); if !c.phone.isEmpty, let u = URL(string: "tel:" + c.phone.filter { $0.isNumber || $0 == "+" }) { Link(c.phone, destination: u) }
                    if !c.email.isEmpty, let u = URL(string: "mailto:" + c.email) { Link(c.email, destination: u) }; if !c.tags.isEmpty { Text("Tags: " + c.tags).font(.footnote) }; if !c.notes.isEmpty { Text(c.notes) } }
                Section("Before you walk in") {
                    let next = mine.first { $0.timeMillis >= now } ?? mine.last
                    if let m = next { ForEach(ClientTools.prepCard(client: c, meeting: m, all: plan.events, now: now, format: Self.dateText), id: \.self) { Text($0).font(.footnote) } }
                    else { Text("No meetings with them yet.").foregroundStyle(.secondary) }
                }
                Section("Plan a meeting") { TextField("What is it about?", text: $meetTitle); DatePicker("Day", selection: $meetDate, displayedComponents: .date); TextField("Time (14:30 or 2:30pm)", text: $meetTime)
                    Button("Add to my plan") { addMeeting(c) }; if !msg.isEmpty { Text(msg).font(.footnote) } }
                Section("Meetings") { ForEach(mine) { m in VStack(alignment: .leading) { Text(m.title); Text(Date(timeIntervalSince1970: Double(m.timeMillis) / 1000).formatted(date: .abbreviated, time: .shortened)).font(.footnote).foregroundStyle(.secondary) } } }
                Section { ShareLink("Share as a contact (vCard)", item: { let f = FileManager.default.temporaryDirectory.appendingPathComponent("\(c.name).vcf"); try? ClientTools.vCard([c]).write(to: f, atomically: true, encoding: .utf8); return f }()); Button("Edit this client") { editing = true }; Button("Delete this client", role: .destructive) { store.delete(c.id); dismiss() } }
            }
            .navigationTitle(c.name).sheet(isPresented: $editing) { ClientForm(existing: c) }
        } else { Text("This client is gone.") }
    }
    private func addMeeting(_ c: Client) {
        guard let ms = PlanTime.toMillis(epochDay: DocumentReminders.localToday(meetDate), time: meetTime) else { msg = "Write the time like 14:30 or 2:30pm."; return }
        msg = plan.add(title: meetTitle.isEmpty ? "Meeting with \(c.name)" : meetTitle, timeMillis: ms, clientId: c.id) ? "Added. You will get a reminder 15 minutes before." : "Could not add it."
    }
}

// MARK: paying: card, ATM or exchange desk

struct PaymentCompareView: View {
    @Environment(RateStore.self) private var rates
    @Environment(CountryService.self) private var country
    @State private var amount = ""; @State private var local = ""
    @State private var cardFx = "3"; @State private var atmFlat = "0"; @State private var atmFx = "3"; @State private var desk = "6"
    private func num(_ t: String) -> Double { Double(t.replacingOccurrences(of: ",", with: ".")) ?? 0 }

    var body: some View {
        let loc = local.isEmpty ? (CurrencyLogic.currencyOf(country.current) ?? "USD") : local.uppercased()
        let value = Double(amount.replacingOccurrences(of: ",", with: "."))
        Form {
            Section("What are you buying?") {
                LabeledContent("Price in \(loc)") { TextField("Price in \(loc)", text: $amount).keyboardType(.decimalPad).multilineTextAlignment(.trailing) }
                LabeledContent("Local currency") { TextField("Local currency", text: $local, prompt: Text(loc)).textInputAutocapitalization(.characters).multilineTextAlignment(.trailing) }
                Text("Your home currency: \(rates.homeCurrency)").font(.footnote) }
            Section("Fees (change them to match your card and bank)") {
                LabeledContent("Card foreign charge %") { TextField("Card foreign charge %", text: $cardFx).keyboardType(.decimalPad).multilineTextAlignment(.trailing) }
                LabeledContent("ATM flat fee (\(loc))") { TextField("ATM flat fee", text: $atmFlat).keyboardType(.decimalPad).multilineTextAlignment(.trailing) }
                LabeledContent("Bank charge on ATM cash %") { TextField("Bank charge on ATM cash %", text: $atmFx).keyboardType(.decimalPad).multilineTextAlignment(.trailing) }
                LabeledContent("Exchange desk margin %") { TextField("Exchange desk margin %", text: $desk).keyboardType(.decimalPad).multilineTextAlignment(.trailing) } }
            Section("Cheapest first") {
                if let v = value, v > 0, let opts = PaymentCompare.compare(amountLocal: v, local: loc, home: rates.homeCurrency, rates: rates.rates, cardFxPct: num(cardFx), atmFlatLocal: num(atmFlat), atmFxPct: num(atmFx), deskMarginPct: num(desk)) {
                    ForEach(Array(opts.enumerated()), id: \.offset) { i, o in VStack(alignment: .leading) { HStack { Text((i == 0 ? "★ " : "") + o.name).font(.headline); Spacer(); Text("\(CurrencyLogic.format(o.totalHome, code: rates.homeCurrency)) \(rates.homeCurrency)") }; Text("About \(CurrencyLogic.format(o.extraHome, code: rates.homeCurrency)) \(rates.homeCurrency) extra. \(o.note)").font(.footnote).foregroundStyle(.secondary) } }
                } else if value == nil { Text("Type an amount to compare.").foregroundStyle(.secondary) } else { Text("No saved rate for \(loc). Update rates once while online.").foregroundStyle(.orange) }
            }
        }.navigationTitle("Card, ATM or desk?")
    }
}

// MARK: taxi card

struct TaxiCardView: View {
    @Environment(PlacesStore.self) private var places
    @AppStorage("tm_taxi_name") private var name = ""
    @AppStorage("tm_taxi_address") private var address = ""
    @State private var show = false
    var body: some View {
        Form {
            Section("Where are you staying?") { TextField("Hotel name", text: $name); TextField("Address (in the local language if you can)", text: $address, axis: .vertical)
                if let h = SafePlaces.choose(places.safePlaces, here: nil), name.isEmpty { Button("Use \(h.name)") { name = h.name } } }
            Section { Button("Show the driver") { show = true }.disabled(name.isEmpty && address.isEmpty); Text("Shows a big card: \"Please take me to this address\", the name and the address. It needs no signal.").font(.footnote).foregroundStyle(.secondary) }
        }
        .navigationTitle("Taxi card")
        .fullScreenCover(isPresented: $show) { VStack(spacing: 20) { Text("Please take me to this address").font(.title2).multilineTextAlignment(.center); Text(name).font(.system(size: 40, weight: .bold)).multilineTextAlignment(.center); Text(address).font(.system(size: 32)).multilineTextAlignment(.center); Spacer(); Button("Close") { show = false }.buttonStyle(.borderedProminent) }.padding().minimumScaleFactor(0.5) }
    }
}

// MARK: trip sheet (PDF to print or keep)

struct TripSheetView: View {
    @Environment(PlacesStore.self) private var places
    @Environment(PlanStore.self) private var plan
    @Environment(DocumentStore.self) private var docs
    @Environment(CountryService.self) private var country
    @AppStorage("tm_taxi_name") private var hotelName = ""
    @AppStorage("tm_taxi_address") private var hotelAddress = ""
    @State private var hotelPhone = ""
    @State private var url: URL?

    var body: some View {
        Form {
            Section("Where I am staying") { TextField("Hotel name", text: $hotelName); TextField("Address", text: $hotelAddress); TextField("Hotel phone", text: $hotelPhone).keyboardType(.phonePad) }
            Section { Button("Make the sheet") { url = make() }; if let u = url { ShareLink("Save, print or send the PDF", item: u) }
                Text("Passport and document numbers are left out on purpose: a printed sheet is easy to lose.").font(.footnote).foregroundStyle(.secondary) }
        }.navigationTitle("Trip sheet")
    }

    private func make() -> URL? {
        let iso = country.current; let now = Int64(Date().timeIntervalSince1970 * 1000)
        let secs = TripSheet.sections(countryName: iso.flatMap { Locale(identifier: "en").localizedString(forRegionCode: $0.uppercased()) }, hotel: .init(name: hotelName, address: hotelAddress, phone: hotelPhone), events: plan.events, docs: docs.live, contacts: [], emergency: EmergencyData.forCountry(iso), now: now, today: DocumentReminders.localToday())
        let f = FileManager.default.temporaryDirectory.appendingPathComponent("TravelMate trip sheet.pdf")
        let page = CGRect(x: 0, y: 0, width: 595, height: 842); let r = UIGraphicsPDFRenderer(bounds: page)
        let data = r.pdfData { ctx in
            var y: CGFloat = 50; ctx.beginPage()
            func draw(_ s: String, _ font: UIFont) { let h = font.lineHeight + 2; if y + h > page.height - 50 { ctx.beginPage(); y = 50 }; (s as NSString).draw(at: CGPoint(x: 50, y: y), withAttributes: [.font: font]); y += h }
            draw("TravelMate trip sheet", .boldSystemFont(ofSize: 20)); y += 6
            for s in secs { y += 8; draw(s.title, .boldSystemFont(ofSize: 14)); for l in s.lines { for w in TripSheet.wrap(l, width: 85) { draw(w, .systemFont(ofSize: 11)) } } }
        }
        try? data.write(to: f); return f
    }
}

// MARK: nearby places and sights

struct NearbyView: View {
    var initial: String? = nil
    @Environment(NearbyStore.self) private var store
    @State private var loc = LocationService()
    @State private var category = Nearby.FOOD
    @State private var busy = false

    var body: some View {
        let here = loc.here
        let list = store.saved.places.filter { p in category == Nearby.VEG ? (p.category == Nearby.FOOD && p.extra == "veg") : p.category == category }
            .map { p in (p, here.map { Nav.distanceM($0, LatLon(p.lat, p.lon)) } ?? 0) }.sorted { $0.1 < $1.1 }
        List {
            Section { ScrollView(.horizontal, showsIndicators: false) { HStack { ForEach(Nearby.labels, id: \.0) { k, l in Button(l) { category = k }.buttonStyle(.bordered).tint(k == category ? .accentColor : .gray) } } }
                Button(busy ? "Updating…" : "Update places near me") { Task { await update() } }.disabled(busy || here == nil)
                if here == nil { Text("Waiting for GPS…").font(.footnote).foregroundStyle(.secondary) }
                if !store.message.isEmpty { Text(store.message).font(.footnote) }
                if store.saved.at > 0 { Text("Saved \(Date(timeIntervalSince1970: Double(store.saved.at) / 1000).formatted(date: .abbreviated, time: .shortened)). Works offline.").font(.footnote).foregroundStyle(.secondary) } }
            Section(Nearby.labels.first { $0.0 == category }?.1 ?? "Places") {
                if list.isEmpty { Text(store.saved.places.isEmpty ? "Nothing saved yet. Update while online." : "None of this kind nearby.").foregroundStyle(.secondary) }
                ForEach(list, id: \.0.id) { p, m in HStack { VStack(alignment: .leading) { Text(p.name).font(.headline); if here != nil { Text(Geo.format(m / 1000)).font(.footnote).foregroundStyle(.secondary) } }; Spacer()
                    Button { open(p) } label: { Image(systemName: "location.north.line") }.buttonStyle(.borderless) } }
            }
            Section("What is around here (Wikipedia)") {
                Button("Update sights") { Task { if let h = here { await store.fetchWiki(lat: h.lat, lon: h.lon) } } }.disabled(here == nil)
                ForEach(here.map { h in Wiki.sortByDistance(store.saved.wiki, lat: h.lat, lon: h.lon) } ?? store.saved.wiki.map { ($0, 0) }, id: \.0.pageId) { w, m in
                    VStack(alignment: .leading) { Text(w.title).font(.headline); Text(w.summary).font(.footnote); HStack { if here != nil { Text(Geo.format(m / 1000)).font(.caption) }; if let u = URL(string: Wiki.pageUrl(w)) { Link("Read more", destination: u).font(.caption) }; if let t = URL(string: Wiki.transitUrl(lat: w.lat, lon: w.lon)) { Link("Transit directions", destination: t).font(.caption) } } } }
            }
        }
        .navigationTitle("Nearby").onAppear { loc.start(); if let i = initial, Nearby.labels.contains(where: { $0.0 == i }) { category = i } }.onDisappear { loc.stop() }
    }
    private func update() async { guard let h = loc.here else { return }; busy = true; await store.fetch(lat: h.lat, lon: h.lon); busy = false }
    private func open(_ p: Place) { if let u = URL(string: "http://maps.apple.com/?daddr=\(JFormat.fixed(p.lat, 6)),\(JFormat.fixed(p.lon, 6))&q=\(Geo.urlEncode(p.name))&dirflg=w") { UIApplication.shared.open(u) } }
}

// MARK: privacy and storage

struct PrivacyStorageView: View {
    @Environment(AppModel.self) private var model
    @Environment(AiSettingsStore.self) private var ai
    @State private var sizes: [StorageLogic.Bucket: Int64] = [:]
    @State private var cleared = ""

    var body: some View {
        let days = { () -> Int64? in let t = UserDefaults.standard.double(forKey: "tm_last_backup"); return t > 0 ? Int64(max(0, Date().timeIntervalSince1970 - t) / 86_400) : nil }()
        let items = PrivacyScore.items(appPin: model.pins.hasMain, duressPin: model.pins.hasDuress, backupDaysAgo: days, aiOn: ai.enabled && ai.hasKey()); let score = PrivacyScore.score(items); let total = sizes.values.reduce(0, +)
        List {
            Section("Protection score") { Text("\(score)").font(.largeTitle.bold()); Text(score >= 90 ? "Excellent. Your data is well protected." : score >= 70 ? "Good. A couple of easy improvements below." : "Needs attention. Fix the items marked below.").font(.footnote)
                ForEach(items, id: \.title) { it in HStack(alignment: .top) { Image(systemName: it.ok ? "checkmark.circle.fill" : "exclamationmark.circle.fill").foregroundStyle(it.ok ? .green : .orange); VStack(alignment: .leading) { Text(it.title).font(.subheadline.bold()); Text(it.detail).font(.footnote).foregroundStyle(.secondary) } } } }
            Section("Storage used by TravelMate: \(StorageLogic.mb(total))") { ForEach(StorageLogic.Bucket.allCases.filter { (sizes[$0] ?? 0) > 0 }, id: \.self) { b in LabeledContent(b.label, value: StorageLogic.mb(sizes[b] ?? 0)) }
                Button("Clear temporary files") { cleared = "Cleared \(StorageLogic.mb(clearTemp()))."; measure() }; if !cleared.isEmpty { Text(cleared).font(.footnote) } }
            Section("What this app can access") {
                Text("• Microphone and speech: only while Talk or Ask for help is listening, and only between your taps.").font(.footnote)
                Text("• Location: only when you use it (Take me back, Directions, Nearby, SOS, Country guide). A route request sends its start and end points; the weather forecast sends your position rounded to about 1 km; nearby places send the coordinates.").font(.footnote)
                Text("• Local network: only while Sync on Wi-Fi is open in a group.").font(.footnote)
                Text("• Camera and photos: only to read a card, ticket, receipt or sign, or to scan an invitation. Nothing is kept.").font(.footnote)
                Text("• No ads, no analytics, no accounts, no tracking.").font(.footnote)
            }
        }.navigationTitle("Privacy and storage").onAppear { measure() }
    }

    private func roots() -> [URL] { [FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0], FileManager.default.temporaryDirectory, FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]] }
    private func measure() {
        var out: [StorageLogic.Bucket: Int64] = [:]
        for r in roots() { if let e = FileManager.default.enumerator(at: r, includingPropertiesForKeys: [.fileSizeKey, .isRegularFileKey]) { for case let u as URL in e { let v = try? u.resourceValues(forKeys: [.fileSizeKey, .isRegularFileKey]); if v?.isRegularFile == true { out[StorageLogic.classify(u.path), default: 0] += Int64(v?.fileSize ?? 0) } } } }
        sizes = out
    }
    private func clearTemp() -> Int64 {
        var n: Int64 = 0; let t = FileManager.default.temporaryDirectory
        for u in (try? FileManager.default.contentsOfDirectory(at: t, includingPropertiesForKeys: [.fileSizeKey])) ?? [] { n += Int64((try? u.resourceValues(forKeys: [.fileSizeKey]))?.fileSize ?? 0); try? FileManager.default.removeItem(at: u) }
        return n
    }
}

extension ClientDetailView {
    static func dateText(_ ms: Int64) -> String { let f = DateFormatter(); f.dateStyle = .medium; return f.string(from: Date(timeIntervalSince1970: Double(ms) / 1000)) }
}
