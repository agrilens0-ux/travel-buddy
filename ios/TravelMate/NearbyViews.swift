import SwiftUI
import Observation
import TravelMateCore

// The Nearby screen, the same as Android's NearbyScreen.kt: places around you from OpenStreetMap, saved for offline use, with details, own stars and notes.

/// Places near the traveller (restaurants, clubs, hospitals...) and Wikipedia sights, saved for offline use. Also the private stars and notes.
@Observable
final class NearbyStore {
    struct Saved: Codable { var places: [Place] = []; var lat = 0.0; var lon = 0.0; var at: Int64 = 0; var radius = 0; var wiki: [WikiPlace] = []; var wikiAt: Int64 = 0 }
    private(set) var saved = Saved()
    private(set) var notes: [Int64: PlaceNote] = [:]
    private let file: JSONFile<Saved>
    private let notesURL: URL
    private var lastFetch: Date = .distantPast
    var message = ""
    var wikiMessage = ""
    var busy = false
    var wikiBusy = false

    init(directory: URL) {
        file = JSONFile(directory, "nearby.json"); saved = file.load() ?? Saved()
        notesURL = directory.appendingPathComponent("placenotes.json")
        notes = PlaceNotes.decode(try? String(contentsOf: notesURL, encoding: .utf8))
    }

    private static func nowMillis() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
    func isFresh(lat: Double, lon: Double, radius: Int) -> Bool { Nearby.isFresh(savedLat: saved.lat, savedLon: saved.lon, savedAtMillis: saved.at, savedRadiusM: saved.radius, lat: lat, lon: lon, radiusM: radius, now: Self.nowMillis()) }

    /// Saves the user's own stars and note for a place (private, only on this phone). No stars and no text removes it.
    func saveNote(id: Int64, name: String, stars: Int, text: String) {
        notes = PlaceNotes.put(notes, placeId: id, name: name, stars: stars, note: text, now: Self.nowMillis())
        try? PlaceNotes.encode(notes).write(to: notesURL, atomically: true, encoding: .utf8)
    }

    private func store(_ found: [Place], lat: Double, lon: Double, radius: Int) {
        saved.places = found; saved.lat = lat; saved.lon = lon; saved.at = Self.nowMillis(); saved.radius = radius; file.save(saved)
    }

    /// Downloads places near a point. At most one request a minute, to be fair to the free service.
    private func fetchPlaces(lat: Double, lon: Double, radius: Int) async throws -> [Place] {
        let wait = 60 - Date().timeIntervalSince(lastFetch); if wait > 0 { throw NearbyError("Please wait \(Int(wait) + 1) seconds before updating again.") }
        let body = "data=" + Nearby.formEncode(Nearby.query(lat: lat, lon: lon, radiusM: radius))
        var last: NearbyError?
        for server in Nearby.servers {
            guard let url = URL(string: server) else { continue }
            var r = URLRequest(url: url, timeoutInterval: 15); r.httpMethod = "POST"; r.httpBody = Data(body.utf8)
            r.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type"); r.setValue(Nearby.userAgent, forHTTPHeaderField: "User-Agent")
            do {
                let (d, resp) = try await URLSession.shared.data(for: r); let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
                if (200...299).contains(code) {
                    do { let places = try Nearby.parse(String(decoding: d, as: UTF8.self), now: Self.nowMillis()); lastFetch = Date(); return places }
                    catch let e as NearbyError { last = e; continue }                    // a damaged reply: try the next server
                }
                last = NearbyError([429, 502, 503, 504].contains(code) ? "The places service is busy. Try again in a minute." : "The places service answered \(code).")
            } catch let e as URLError where e.code == .cancelled { throw CancellationError()
            } catch is CancellationError { throw CancellationError()
            } catch { last = NearbyError("The places service did not answer: there is no internet, or the free service is busy. Try again in a minute.") }
        }
        throw last ?? NearbyError("The places service is not available.")
    }

    /// A small fast search first so something useful shows quickly, then the distance chosen (or a wider one if nothing was close). Same steps and texts as Android.
    func update(lat: Double, lon: Double, radius: Int, refName: String, force: Bool) async {
        if !force && isFresh(lat: lat, lon: lon, radius: radius) { message = "Your saved list already covers this spot and is under 6 hours old, so nothing was downloaded."; return }
        if let why = NetworkGate.shared.blockedReason(wifiOnly: OfflinePrefs.wifiOnly) { message = why; return }      // Offline Center: Wi-Fi only
        busy = true; message = ""
        defer { busy = false }
        do {
            let quick = min(500, radius); var used = quick; var wideError: String?
            var found = try await fetchPlaces(lat: lat, lon: lon, radius: quick)
            if !found.isEmpty { store(found, lat: lat, lon: lon, radius: used); message = "Saved \(found.count) places within \(quick) m. Looking wider…" }
            let wide = radius > quick ? radius : (found.isEmpty && quick < 2000 ? 2000 : 0)
            if wide > 0 {
                lastFetch = .distantPast
                do {
                    let more = try await fetchPlaces(lat: lat, lon: lon, radius: wide)
                    if !more.isEmpty { found = more; used = wide; store(more, lat: lat, lon: lon, radius: used) }      // replaced only after a good answer, never wiped by an empty one
                } catch let e as NearbyError { if found.isEmpty { throw e } else { wideError = e.message } }
            }
            let dist = used >= 1000 ? "\(used / 1000) km" : "\(used) m"
            if found.isEmpty { message = "No places were found here. Your saved list was kept." }
            else if let w = wideError { message = "Saved \(found.count) places within \(dist) of \(refName). The wider search did not finish: \(w)" }
            else { message = "Saved \(found.count) places within \(dist) of \(refName)." }
        } catch is CancellationError { message = "Cancelled. Your saved list was kept."
        } catch let e as NearbyError { message = e.message + (saved.places.isEmpty ? "" : " Your saved list is still here.")
        } catch { message = "Could not update." }
    }

    /// Offline Center: forgets the saved places and Wikipedia notes (they come back when Update is pressed).
    func clearSaved() { saved = Saved(); file.save(saved) }

    /// "What is around here": short Wikipedia notes near the point.
    func fetchWiki(lat: Double, lon: Double) async -> Bool {
        wikiBusy = true; wikiMessage = ""; defer { wikiBusy = false }
        do {
            let found = try await wikiGet(Wiki.url(lat: lat, lon: lon)) { try Wiki.parse($0) }
            if found.isEmpty { wikiMessage = "Nothing on Wikipedia within 1.5 km of here."; return false }
            saved.wiki = found; saved.wikiAt = Self.nowMillis(); file.save(saved); wikiMessage = "Saved \(found.count) notes."; return true
        } catch let e as NearbyError { wikiMessage = e.message } catch { wikiMessage = "No internet connection, or Wikipedia could not be reached." }
        return false
    }

    /// The first sentences of a place's own Wikipedia article. Called only when the user taps; only the article title is sent.
    func fetchWikiSummary(lang: String, title: String) async throws -> String? {
        do { return try await wikiGet(Wiki.summaryUrl(lang: lang, title: title)) { try Wiki.parseSummary($0) } }
        catch let e as NearbyError { throw e } catch { throw NearbyError("No internet connection, or Wikipedia could not be reached.") }
    }

    private func wikiGet<T>(_ u: String, _ parse: (String) throws -> T) async throws -> T {
        guard let url = URL(string: u) else { throw NearbyError("No internet connection, or Wikipedia could not be reached.") }
        var r = URLRequest(url: url, timeoutInterval: 15); r.setValue(Wiki.userAgent, forHTTPHeaderField: "User-Agent"); r.setValue("application/json", forHTTPHeaderField: "Accept")
        let (d, resp) = try await URLSession.shared.data(for: r)
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        if !(200...299).contains(code) { throw NearbyError("Wikipedia answered \(code). Try again later.") }
        return try parse(String(decoding: d, as: UTF8.self))
    }
}

// MARK: screen

private func distanceText(_ d: Double) -> String { d < 1000 ? "\(Int(d)) m" : Geo.format(d / 1000) }

private func categoryIcon(_ key: String) -> String {
    switch key {
    case Nearby.FOOD: return "fork.knife"
    case Nearby.VEG: return "leaf"
    case Nearby.CLUB: return "party.popper"
    case Nearby.BAR: return "wineglass"
    case Nearby.HOSPITAL: return "cross.case"
    case Nearby.PHARMACY: return "pills"
    case Nearby.ATM: return "banknote"
    case Nearby.TRANSPORT: return "bus"
    default: return "shield"
    }
}

/// Useful places near you or near your hotel. The list is saved on the phone, so it still works with no internet.
struct NearbyView: View {
    var initial: String? = nil
    /// A saved place to open at once (from Around you now on Home).
    var openId: Int64? = nil
    @Environment(NearbyStore.self) private var store
    @Environment(PlacesStore.self) private var pinsStore
    @State private var loc = LocationService()
    @State private var category = Nearby.FOOD
    @State private var radius = 1000
    @State private var job: Task<Void, Never>?
    @State private var selected: Place?
    @State private var wikiOpen = false

    private func byDistance(_ l: [Place], _ ref: LatLon?) -> [(Place, Double)] {
        var items: [(index: Int, place: Place, metres: Double)] = []
        for (i, p) in l.enumerated() {
            var m = 0.0
            if let r = ref { m = Nav.distanceM(r, LatLon(p.lat, p.lon)) }
            items.append((i, p, m))
        }
        items.sort { a, b in a.metres != b.metres ? a.metres < b.metres : a.index < b.index }      // closest first, ties keep the saved order
        return items.prefix(30).map { ($0.place, $0.metres) }
    }

    var body: some View {
        let hotel = pinsStore.pins.first { $0.home }
        let here = loc.here
        // measure from where you are; if the phone has no position, from the hotel
        let ref: LatLon? = here ?? hotel.map { LatLon($0.lat, $0.lon) }
        let refName = here != nil ? "you" : (hotel?.name ?? "")
        let places = store.saved.places
        let vegView = category == Nearby.VEG ? Nearby.vegetarianView(places) : nil
        let shown = vegView != nil ? byDistance(vegView!.marked, ref) : byDistance(places.filter { $0.category == category }, ref)
        let unknownVeg = vegView != nil ? byDistance(vegView!.unknown, ref) : []
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Nearby").font(Brand.display(34)).foregroundStyle(Brand.ivory)
                    Text("Food, clubs, bars, hospitals, ATMs, transport and police").font(.subheadline).foregroundStyle(Brand.muted)
                    Text("From OpenStreetMap. Only your coordinates are sent when you press update; the list is then saved for offline use.").font(.footnote).foregroundStyle(Brand.muted)
                }
                updateBlock(ref: ref, refName: refName)
                wikiCard(ref: ref)
                chips(Nearby.labels.map { (k: String, l: String) -> (String, String, String?) in (k, l, categoryIcon(k)) }, selection: category) { category = $0 }
                if category == Nearby.VEG {
                    Text("This shows only what people have written on the OpenStreetMap map (diet tags or a vegetarian/vegan cuisine). A place with nothing written may still serve vegetarian food: it is listed lower down as not marked. Always check with the staff.").font(.footnote).foregroundStyle(Brand.muted)
                }
                if shown.isEmpty && unknownVeg.isEmpty {
                    BrandCard(title: "Nothing saved") { Text(places.isEmpty ? "Press update while online to save places in this category." : category == Nearby.VEG ? "No food place nearby is marked vegetarian or vegan on the map, and no other food places are saved. Try a wider distance." : "No place of this kind in the saved list. Try a wider distance.").foregroundStyle(Brand.ivory) }
                } else if shown.isEmpty && category == Nearby.VEG {
                    BrandCard(title: "None marked vegetarian") { Text("No food place nearby is marked vegetarian or vegan on the map. The places below have nothing marked; ask the staff.").foregroundStyle(Brand.ivory) }
                }
                ForEach(shown, id: \.0.id) { p, d in row(p, d, ref != nil ? refName : nil) }
                if !unknownVeg.isEmpty {
                    Text("Food places with nothing marked about vegetarian food").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                    ForEach(unknownVeg, id: \.0.id) { p, d in row(p, d, ref != nil ? refName : nil) }
                }
            }.padding(16)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .navigationTitle("Nearby").navigationBarTitleDisplayMode(.inline)
        .onAppear { loc.start(); if let i = initial, Nearby.labels.contains(where: { $0.0 == i }) { category = i }; if let id = openId, let p = store.saved.places.first(where: { $0.id == id }) { category = p.category; selected = p } }.onDisappear { loc.stop() }
        .sheet(item: $selected) { p in
            let d = ref.map { Nav.distanceM($0, LatLon(p.lat, p.lon)) }
            PlaceSheet(place: p, distance: d, refName: refName)
        }
    }

    // MARK: pieces

    private func chips(_ items: [(String, String, String?)], selection: String, pick: @escaping (String) -> Void) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(items, id: \.0) { k, label, icon in
                    Button { pick(k) } label: {
                        HStack(spacing: 6) { if let icon { Image(systemName: icon).font(.caption) }; Text(label).font(.subheadline) }
                            .padding(.horizontal, 14).padding(.vertical, 8)
                            .foregroundStyle(k == selection ? Brand.ink : Brand.ivory)
                            .background(k == selection ? AnyShapeStyle(Brand.goldGradient) : AnyShapeStyle(Brand.cardRaised), in: Capsule())
                    }.buttonStyle(.plain)
                }
            }
        }
    }

    private func updateBlock(ref: LatLon?, refName: String) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            chips([(500.description, "500 m", nil), (1000.description, "1 km", nil), (2000.description, "2 km", nil)], selection: radius.description) { radius = Int($0) ?? 1000 }
            Button(store.busy ? "Updating… tap to cancel" : "Update places around \(refName)") {
                if store.busy { job?.cancel() } else if let r = ref { job = Task { await store.update(lat: r.lat, lon: r.lon, radius: radius, refName: refName, force: false) } }
            }.buttonStyle(GoldButtonStyle()).disabled(ref == nil).opacity(ref == nil ? 0.5 : 1)
            if store.saved.at > 0 {
                HStack {
                    Text("Saved list: \(store.saved.places.count) places, \(ageText(store.saved.at)) old").font(.footnote).foregroundStyle(Brand.muted)
                    Spacer()
                    Button("Refresh anyway") { if let r = ref { job = Task { await store.update(lat: r.lat, lon: r.lon, radius: radius, refName: refName, force: true) } } }
                        .font(.footnote.weight(.semibold)).foregroundStyle(Brand.gold).disabled(store.busy || ref == nil)
                }
            }
            if ref == nil {
                Button("Allow location") { loc.start() }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                Text("Waiting for your position, or pin your hotel on the map.").font(.footnote).foregroundStyle(Brand.muted)
            }
            if !store.message.isEmpty { Text(store.message).font(.footnote).foregroundStyle(Brand.ivory) }
        }
    }

    private func noteLine(_ n: PlaceNote) -> String {
        var parts: [String] = []
        if n.stars > 0 { parts.append("My rating " + PlaceNotes.stars(n.stars)) }
        if !Nearby.blank(n.note) { let cut = n.note.count > 60 ? "…" : ""; parts.append("“" + Nearby.take(n.note, 60) + cut + "”") }
        return parts.joined(separator: "  ")
    }

    private func ageText(_ at: Int64) -> String {
        let h = (Int64(Date().timeIntervalSince1970 * 1000) - at) / 3_600_000
        return h < 1 ? "under an hour" : (h < 48 ? "\(h) h" : "\(h / 24) days")
    }

    private func wikiCard(ref: LatLon?) -> some View {
        let wiki = store.saved.wiki
        let sorted: [(WikiPlace, Double)] = ref.map { Wiki.sortByDistance(wiki, lat: $0.lat, lon: $0.lon) } ?? wiki.map { ($0, 0.0) }
        return BrandCard(title: "Worth knowing nearby") {
            Text("Short Wikipedia notes about sights and landmarks close to you. Saved on the phone once loaded.").font(.footnote).foregroundStyle(Brand.muted)
            HStack(spacing: 12) {
                Button(store.wikiBusy ? "Loading…" : "Learn about this area") {
                    if let r = ref { Task { if await store.fetchWiki(lat: r.lat, lon: r.lon) { wikiOpen = true } } }
                }.buttonStyle(GoldButtonStyle()).disabled(ref == nil || store.wikiBusy).opacity(ref == nil ? 0.5 : 1)
                if !wiki.isEmpty { Button(wikiOpen ? "Hide" : "Show \(wiki.count)") { wikiOpen.toggle() }.foregroundStyle(Brand.gold) }
            }
            if !store.wikiMessage.isEmpty { Text(store.wikiMessage).font(.footnote).foregroundStyle(Brand.ivory) }
            if wikiOpen {
                ForEach(Array(sorted.prefix(12)), id: \.0.pageId) { w, d in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(w.title + (ref != nil ? "  ·  \(distanceText(d))" : "")).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                        Text(w.summary).font(.footnote).foregroundStyle(Brand.muted)
                    }.padding(.vertical, 4).frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle())
                    .onTapGesture { if let u = URL(string: Wiki.pageUrl(w)) { UIApplication.shared.open(u) } }
                }
            }
            if !wiki.isEmpty { Text("Source: Wikipedia (CC BY-SA). Tap a note to read the full article.").font(.caption2).foregroundStyle(Brand.muted) }
        }
    }

    /// One short card: name, distance, what the map says about diet, open now, and the user's own stars. Tap for details.
    private func row(_ p: Place, _ d: Double, _ from: String?) -> some View {
        let info = Nearby.info(p.extra)
        let open = Nearby.openNow(info.openingHours, at: Date())
        var bits: [String] = []
        if from != nil { bits.append("\(distanceText(d)) · \(Nearby.walkMinutes(d)) min walk") }
        if !info.cuisine.isEmpty && p.category == Nearby.FOOD { bits.append(info.cuisine) }
        if p.category == Nearby.FOOD && info.veg.marked { bits.append(info.veg.label) }
        if let o = open { bits.append(o ? "Open now (by phone clock)" : "Closed now (by phone clock)") }
        if p.category == Nearby.ATM { bits.append(info.kind == "bank" ? "bank" : "cash machine") }
        if p.category == Nearby.HOSPITAL && info.kind == "emergency" { bits.append("emergency") }
        let note = store.notes[p.id]
        return Button { selected = p } label: {
            BrandCard {
                Text(p.name).font(Brand.display(21)).foregroundStyle(Brand.ivory)
                let line = bits.joined(separator: " · ")
                if !line.isEmpty { Text(line).font(.footnote).foregroundStyle(Brand.ivory) }
                if p.category == Nearby.FOOD && info.veg == .UNKNOWN { Text(Nearby.Veg.UNKNOWN.label).font(.caption2).foregroundStyle(Brand.muted) }
                if info.veg == .NO { Text(Nearby.Veg.NO.label).font(.caption2).foregroundStyle(Brand.muted) }
                if let n = note {
                    Text(noteLine(n)).font(.footnote).foregroundStyle(Brand.gold)
                }
                Text("Details, call, website, reviews").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
            }
        }.buttonStyle(.plain)
    }
}

// MARK: details sheet

/// The details of one place: everything free that OpenStreetMap says, buttons, and the user's own private stars and note.
struct PlaceSheet: View {
    let place: Place
    let distance: Double?
    let refName: String
    @Environment(NearbyStore.self) private var store
    @Environment(PlacesStore.self) private var pinsStore
    @Environment(\.dismiss) private var dismiss
    @State private var stars = 0
    @State private var text = ""
    @State private var saved = false
    @State private var pinned = false
    @State private var wikiText: String?
    @State private var wikiBusy = false
    @State private var wikiMsg = ""
    @State private var fail = ""

    private func openLink(_ u: String, _ missing: String) {
        guard let url = URL(string: u) else { fail = missing; return }
        UIApplication.shared.open(url) { ok in if !ok { fail = missing } }
    }

    var body: some View {
        let p = place
        let info = Nearby.info(p.extra)
        let open = Nearby.openNow(info.openingHours, at: Date())
        let wref = Nearby.wikipediaRef(info.wikipedia)
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text(p.name).font(Brand.display(30)).foregroundStyle(Brand.ivory)
                    Group {
                        Text(Nearby.describe(p.name, p.category, info))
                        if let d = distance { Text("\(distanceText(d)) from \(refName), about \(Nearby.walkMinutes(d)) min on foot") }
                        if p.category == Nearby.FOOD { Text(info.veg.label) }
                        if !info.openingHours.isEmpty {
                            Text("Opening hours: \(info.openingHours)" + (open == true ? "\nOpen now by your phone's clock." : open == false ? "\nClosed now by your phone's clock." : "\nCould not work out if it is open now."))
                        } else { Text("Opening hours: not on the map.") }
                        if !info.address.isEmpty { Text("Address: \(info.address)") }
                        if !info.phone.isEmpty { Text("Phone: \(info.phone)") }
                        if !info.website.isEmpty { Text("Website: \(info.website)") }
                    }.foregroundStyle(Brand.ivory)
                    Text("Facts come from OpenStreetMap, written by volunteers, so they can be out of date or missing.").font(.caption2).foregroundStyle(Brand.muted)

                    if let r = wref {
                        if let t = wikiText { Text(t).foregroundStyle(Brand.ivory) }
                        else {
                            Button(wikiBusy ? "Loading…" : "Read the Wikipedia summary") {
                                wikiBusy = true; wikiMsg = ""
                                Task {
                                    do { wikiText = try await store.fetchWikiSummary(lang: r.0, title: r.1); if wikiText == nil { wikiMsg = "No Wikipedia text found." } }
                                    catch let e as NearbyError { wikiMsg = e.message } catch { wikiMsg = "Could not load." }
                                    wikiBusy = false
                                }
                            }.foregroundStyle(Brand.gold).disabled(wikiBusy)
                        }
                        if !wikiMsg.isEmpty { Text(wikiMsg).font(.footnote).foregroundStyle(Brand.muted) }
                        if wikiText != nil { Text("Source: Wikipedia (CC BY-SA).").font(.caption2).foregroundStyle(Brand.muted) }
                    }

                    HStack(spacing: 8) {
                        Button("Directions") { openLink("http://maps.apple.com/?daddr=\(JFormat.fixed(p.lat, 6)),\(JFormat.fixed(p.lon, 6))&q=\(Geo.urlEncode(p.name))&dirflg=w", "Apple Maps could not be opened.") }.buttonStyle(GoldButtonStyle())
                        if !info.phone.isEmpty { Button("Call") { openLink("tel://" + info.phone.filter { $0.isNumber || $0 == "+" }, "This phone cannot make calls.") }.buttonStyle(outlined) }
                        if info.website.hasPrefix("http") { Button("Website") { openLink(info.website, "No browser is installed.") }.buttonStyle(outlined) }
                    }
                    Button("See reviews on Google Maps") { openLink(Nearby.googleMapsUrl(p.name, lat: p.lat, lon: p.lon), "No browser or maps app is installed.") }.buttonStyle(outlined)
                    Text("Travel Buddy has no Google reviews of its own and sends nothing to Google. This button opens Google Maps in your browser or Maps app, and only then Google sees the place name and spot.").font(.caption2).foregroundStyle(Brand.muted)
                    Button(pinned ? "Saved in My places" : "Save to my places") {
                        if pinsStore.add(name: p.name, at: LatLon(p.lat, p.lon), kind: "other", note: Nearby.describe(p.name, p.category, info)) { pinned = true }
                    }.buttonStyle(outlined).disabled(pinned)
                    Button("Public transport there") { openLink(Wiki.transitUrl(lat: p.lat, lon: p.lon), "No app can open public transport directions.") }.foregroundStyle(Brand.gold)
                    if !fail.isEmpty { Text(fail).font(.footnote).foregroundStyle(Brand.danger) }

                    Text("My rating and note").font(Brand.display(22)).foregroundStyle(Brand.ivory).padding(.top, 8)
                    Text("Only on this phone. Use it to remember how the place was.").font(.caption2).foregroundStyle(Brand.muted)
                    HStack(spacing: 4) {
                        ForEach(1...5, id: \.self) { n in
                            Button { stars = stars == n ? 0 : n; saved = false } label: { Text(n <= stars ? "★" : "☆").font(.title).foregroundStyle(Brand.gold).padding(.horizontal, 6) }
                        }
                    }
                    TextField("My note", text: $text, axis: .vertical).lineLimit(2...6).padding(10).foregroundStyle(Brand.ivory)
                        .background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 12))
                        .onChange(of: text) { _, v in if v.count > PlaceNotes.MAX_NOTE { text = String(v.prefix(PlaceNotes.MAX_NOTE)) }; saved = false }
                    Button(saved ? "Saved" : "Save my note") { store.saveNote(id: p.id, name: p.name, stars: stars, text: text); saved = true }.buttonStyle(GoldButtonStyle())
                }.padding(16)
            }
            .background(Brand.obsidian.ignoresSafeArea())
            .navigationTitle("Place").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Close") { dismiss() }.foregroundStyle(Brand.gold) } }
        }
        .presentationDetents([.large])
        .onAppear {
            let n = store.notes[p.id]; stars = n?.stars ?? 0; text = n?.note ?? ""
            pinned = pinsStore.pins.contains { $0.name == p.name && Nav.distanceM(LatLon($0.lat, $0.lon), LatLon(p.lat, p.lon)) < 30 }
            saved = false
        }
    }

    private var outlined: NearbyOutlinedButtonStyle { NearbyOutlinedButtonStyle() }
}

/// A quieter button with a gold outline, for the second-line actions.
struct NearbyOutlinedButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
            .frame(maxWidth: .infinity, minHeight: 44)
            .overlay(Capsule().stroke(Brand.gold.opacity(0.6), lineWidth: 1))
            .opacity(configuration.isPressed ? 0.7 : 1)
    }
}
