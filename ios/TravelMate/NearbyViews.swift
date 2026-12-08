import SwiftUI
import MapLibre
import TravelMateCore

// The Nearby page, the same as Android's NearbyScreen.kt (docs/NAVIGATION.md "Explore > Nearby"): a grid of tiles, distance chips, list or map,
// real data only (hours, phone, website, cuisine, vegetarian mark, wheelchair; never ratings), directions / call / save / share.

private func distanceText(_ d: Double) -> String { d < 1000 ? "\(Int(d)) m" : Geo.format(d / 1000) }

private func tileIcon(_ key: String) -> String {
    switch key {
    case Nearby.FOOD: return "fork.knife"
    case Nearby.VEG: return "leaf"
    case Nearby.INDIAN: return "flame"
    case Nearby.SUPERMARKET: return "cart"
    case Nearby.HOTEL: return "bed.double"
    case Nearby.ATTRACTION: return "camera"
    case Nearby.ATM: return "banknote"
    case Nearby.EXCHANGE: return "dollarsign.arrow.circlepath"
    case Nearby.BANK: return "building.columns"
    case Nearby.HOSPITAL: return "cross.case"
    case Nearby.PHARMACY: return "pills"
    case Nearby.POLICE: return "shield"
    case Nearby.EMERGENCY: return "light.beacon.max"
    case Nearby.TRANSPORT: return "bus"
    case Nearby.SHOPPING: return "bag"
    case Nearby.NIGHTLIFE: return "moon.stars"
    case Nearby.MORE: return "ellipsis"
    case Nearby.CLUB: return "party.popper"
    case Nearby.BAR: return "wineglass"
    case Nearby.FIRE: return "flame.fill"
    case Nearby.TOILET: return "toilet"
    case Nearby.TAXI: return "car"
    default: return "mappin"
    }
}

/// Where the list is measured from: the phone, the hotel, or a saved offline area.
private enum NearChoice: Hashable { case here, hotel, area(String) }

/// Useful places near you, near your hotel or inside a saved area. The list is saved on the phone, so it still works with no internet.
struct NearbyView: View {
    var initial: String? = nil
    /// A saved place to open at once (from Around you now on Home).
    var openId: Int64? = nil
    @Environment(NearbyStore.self) private var store
    @Environment(PlacesStore.self) private var pinsStore
    @State private var loc = LocationService()
    @State private var key = Nearby.FOOD
    @State private var transportKind = ""
    @State private var moreOpen = false
    @State private var radius = 1000
    @State private var near = NearChoice.here
    @State private var mapView = false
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
        return items.prefix(60).map { ($0.place, $0.metres) }
    }

    /// The spot the list is measured from and its name.
    private func reference() -> (LatLon?, String) {
        let hotel = pinsStore.pins.first { $0.home }
        switch near {
        case .hotel: if let h = hotel { return (LatLon(h.lat, h.lon), h.name) }
        case .area(let n): if let a = store.areaSets.first(where: { $0.name == n }) { return (LatLon((a.south + a.north) / 2, (a.west + a.east) / 2), n) }
        case .here: break
        }
        if let h = loc.here { return (h, "you") }
        if let h = hotel { return (LatLon(h.lat, h.lon), h.name) }
        return (nil, "")
    }

    private var nearLabel: String {
        switch near { case .here: return "My location"; case .hotel: return pinsStore.pins.first { $0.home }?.name ?? "Hotel"; case .area(let n): return n }
    }

    var body: some View {
        let (ref, refName) = reference()
        // saved list plus the places saved with offline areas that cover this spot (they work with no signal)
        let fromAreas: [Place] = ref.map { AreaPlaces.placesAt(store.areaSets, lat: $0.lat, lon: $0.lon) } ?? []
        var seen = Set<Int64>(); let places = (store.saved.places + fromAreas).filter { seen.insert($0.id).inserted }
        let vegView = key == Nearby.VEG ? Nearby.vegetarianView(places) : nil
        let shown = vegView != nil ? byDistance(vegView!.marked, ref) : byDistance(Nearby.select(key, places, transportKind: transportKind), ref)
        let unknownVeg = vegView != nil ? byDistance(vegView!.unknown, ref) : []
        ScrollView {
            VStack(alignment: .leading, spacing: Space.between) {
                BrandHeader(title: "Nearby Places", subtitle: "Find food, transport, services & more", icon: "mappin.and.ellipse")
                nearLine()
                tileGrid()
                if key == Nearby.TRANSPORT {
                    ChipRow(items: Nearby.transportKinds.map { (key: $0.0.isEmpty ? "all" : $0.0, label: $0.1) }, selected: transportKind.isEmpty ? "all" : transportKind, idPrefix: "nearby-transport-") { transportKind = $0 == "all" ? "" : $0 }
                }
                ChipRow(items: Nearby.radii.map { (key: String($0), label: Nearby.radiusText($0)) }, selected: String(radius), idPrefix: "nearby-radius-") { radius = Int($0) ?? 1000 }
                SegmentedTabs(labels: ["List view", "Map view"], selected: mapView ? "Map view" : "List view") { mapView = $0 == "Map view" }
                updateBlock(ref: ref, refName: refName, hasAreaPlaces: !fromAreas.isEmpty, count: places.count)
                moreBlock(ref: ref)
                if key == Nearby.VEG {
                    Text("This shows only what people have written on the OpenStreetMap map (diet tags or a vegetarian/vegan cuisine). A place with nothing written may still serve vegetarian food: it is listed lower down as not marked. Always check with the staff.").font(.footnote).foregroundStyle(Brand.muted)
                }
                if mapView {
                    NearbyMap(places: (shown + unknownVeg).map { $0.0 }, center: ref) { selected = $0 }.frame(height: 340).clipShape(RoundedRectangle(cornerRadius: Space.corner)).accessibilityIdentifier("nearby-map")
                }
                if shown.isEmpty && unknownVeg.isEmpty {
                    BrandCard(title: "Nothing saved") { Text(emptyText(places.isEmpty)).foregroundStyle(Brand.ivory) }
                } else if shown.isEmpty && key == Nearby.VEG {
                    BrandCard(title: "None marked vegetarian") { Text("No food place nearby is marked vegetarian or vegan on the map. The places below have nothing marked; ask the staff.").foregroundStyle(Brand.ivory) }
                }
                if !mapView {
                    ForEach(shown, id: \.0.id) { p, d in row(p, d, ref != nil ? refName : nil) }
                    if !unknownVeg.isEmpty {
                        Text("Food places with nothing marked about vegetarian food").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                        ForEach(unknownVeg, id: \.0.id) { p, d in row(p, d, ref != nil ? refName : nil) }
                    }
                }
                wikiCard(ref: ref)
            }.padding(Space.screen)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .navigationTitle("Nearby").navigationBarTitleDisplayMode(.inline)
        .onAppear {
            loc.stopAfterFix = true; loc.start()
            if let i = initial, Nearby.allKeys.contains(i) { openKey(i) }
            if let id = openId, let p = store.saved.places.first(where: { $0.id == id }) { key = Nearby.tiles.first { Nearby.select($0.0, [p]).count == 1 }?.0 ?? Nearby.FOOD; if !Self.quick.contains(key) { moreOpen = true }; selected = p }
        }.onDisappear { loc.stop() }
        .sheet(item: $selected) { p in
            let d = ref.map { Nav.distanceM($0, LatLon(p.lat, p.lon)) }
            PlaceSheet(place: p, distance: d, refName: refName)
        }
    }

    private func openKey(_ k: String) {
        if !Self.quick.contains(k) { moreOpen = true }       // a tile that is not one of the six big buttons lives under "More places"
        key = k; transportKind = ""
    }

    private func emptyText(_ none: Bool) -> String {
        if !Nearby.moreNeeded(key).isEmpty && !none && !store.saved.places.contains(where: { Nearby.moreNeeded(key).contains($0.category) }) { return "Not downloaded yet. Use the button above to download this kind of place near you." }
        if none { return NetState.shared.up ? "Tap \"Update places\" above. The list is then saved on your phone and works with no internet." : "Connect to the internet, then tap \"Update places\". The list is then saved and works offline." }
        if key == Nearby.VEG { return "No food place nearby is marked vegetarian or vegan on the map, and no other food places are saved. Try a wider distance." }
        return "No place of this kind in the saved list. Try a wider distance."
    }

    // MARK: pieces

    private func nearLine() -> some View {
        HStack(spacing: Space.s) {
            Text("Near:").font(.subheadline).foregroundStyle(Brand.muted)
            Menu {
                Button("My location") { near = .here }
                if let h = pinsStore.pins.first(where: { $0.home }) { Button("Hotel: \(h.name)") { near = .hotel } }
                ForEach(store.areaSets, id: \.name) { a in Button("Saved area: \(a.name)") { near = .area(a.name) } }
            } label: {
                HStack(spacing: 4) { Text(nearLabel).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).lineLimit(1); Text("Change").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold) }
                    .frame(minHeight: Space.minTouch)
            }.accessibilityIdentifier("nearby-near")
            Spacer(minLength: 0)
        }
    }

    /// The six big buttons first (Food, Pharmacy, ATM, Hospital, Toilet, Taxi). Every other tile opens under "More places".
    private static let quick = [Nearby.FOOD, Nearby.PHARMACY, Nearby.ATM, Nearby.HOSPITAL, Nearby.TOILET, Nearby.TAXI]

    private func tileGrid() -> some View {
        let labels = Dictionary((Nearby.tiles + Nearby.moreTiles).map { ($0.0, $0.1) }, uniquingKeysWith: { a, _ in a })
        let others = Nearby.tiles.map { $0.0 }.filter { !Self.quick.contains($0) && $0 != Nearby.MORE } + Nearby.moreTiles.map { $0.0 }
        return VStack(spacing: Space.s) {
            tileRows(Self.quick, labels)
            Button { moreOpen.toggle() } label: {
                HStack { Image(systemName: moreOpen ? "chevron.up" : "ellipsis"); Text(moreOpen ? "Fewer places" : "More places: hotels, sights, veg food, bars...").lineLimit(2).multilineTextAlignment(.leading) }
                    .font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).frame(maxWidth: .infinity, minHeight: Space.minTouch)
                    .background(RoundedRectangle(cornerRadius: 16).stroke(Brand.gold.opacity(0.5), lineWidth: 1))
            }.buttonStyle(.plain).accessibilityIdentifier("nearby-tile-MORE")
            if moreOpen { tileRows(others, labels) }
        }
    }

    private func tileRows(_ keys: [String], _ labels: [String: String]) -> some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: Space.s), count: 3), spacing: Space.s) {
            ForEach(keys, id: \.self) { k in
                let on = k == key
                Button { key = k; transportKind = "" } label: {
                    VStack(spacing: 4) {
                        Image(systemName: tileIcon(k)).font(.title3)
                        Text(labels[k] ?? k).font(.caption.weight(.semibold)).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.8)
                    }
                    .foregroundStyle(on ? Brand.ink : Brand.ivory).frame(maxWidth: .infinity, minHeight: 72).padding(.horizontal, 4)
                    .background(on ? AnyShapeStyle(Brand.goldGradient) : AnyShapeStyle(Brand.card), in: RoundedRectangle(cornerRadius: 16))
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(Brand.gold.opacity(on ? 0 : 0.18), lineWidth: 1))
                }.buttonStyle(.plain).accessibilityIdentifier("nearby-tile-" + k).accessibilityAddTraits(on ? .isSelected : [])
            }
        }
    }

    private func updateBlock(ref: LatLon?, refName: String, hasAreaPlaces: Bool, count: Int) -> some View {
        VStack(alignment: .leading, spacing: Space.s) {
            Button(store.busy ? "Updating… tap to cancel" : "Update places around \(refName.isEmpty ? "me" : refName)") {
                if store.busy { job?.cancel() } else if let r = ref { job = Task { await store.update(lat: r.lat, lon: r.lon, radius: radius, refName: refName, force: false) } }
            }.buttonStyle(GoldButtonStyle()).disabled(ref == nil).opacity(ref == nil ? 0.5 : 1).accessibilityIdentifier("nearby-update")
            if store.saved.at > 0 || hasAreaPlaces {
                let line = statusLine(hasAreaPlaces: hasAreaPlaces, count: count)
                HStack {
                    Text(line).font(.footnote).foregroundStyle(Brand.muted)
                    Spacer(minLength: 0)
                    Button("Refresh anyway") { if let r = ref { job = Task { await store.update(lat: r.lat, lon: r.lon, radius: radius, refName: refName, force: true) } } }
                        .font(.footnote.weight(.semibold)).foregroundStyle(Brand.gold).disabled(store.busy || ref == nil)
                }
            }
            if ref == nil {
                Button("Allow location") { loc.start() }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                Text("Waiting for your position, or pin your hotel on the map.").font(.footnote).foregroundStyle(Brand.muted)
            }
            if !store.message.isEmpty {
                Text(store.message).font(.footnote).foregroundStyle(store.failedBusy ? Brand.danger : Brand.ivory).accessibilityIdentifier("nearby-message")
            }
            if store.failedBusy, let r = ref {
                Button("Retry") { job = Task { await store.update(lat: r.lat, lon: r.lon, radius: radius, refName: refName, force: true) } }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("nearby-retry")
            }
        }
    }

    private func statusLine(hasAreaPlaces: Bool, count: Int) -> String {
        var s = store.saved.at > 0 ? "Last updated (stampText(store.saved.at))" : "Not updated yet"
        var offline: [String] = []
        if store.saved.at > 0 { offline.append("saved list") }
        if hasAreaPlaces { offline.append("saved area ((count) places)") }
        if !offline.isEmpty { s += "  ·  Works offline: " + offline.joined(separator: " / ") }
        return s
    }

    /// "Download hotels within 2 km": the extra kinds are never fetched by themselves.
    @ViewBuilder private func moreBlock(ref: LatLon?) -> some View {
        let needed = Nearby.moreNeeded(key)
        if let r = ref, let kind = needed.first(where: { !store.isMoreFresh($0, lat: r.lat, lon: r.lon, radius: radius) }) {
            let label = (Nearby.moreLabels.first { $0.0 == kind }?.1 ?? kind).lowercased()
            Button(store.busy ? "Working… tap to cancel" : "Download \(label) within \(Nearby.radiusText(radius))") {
                if store.busy { job?.cancel() } else { job = Task { await store.downloadMore(kind, lat: r.lat, lon: r.lon, radius: radius) } }
            }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("nearby-download-more")
        }
    }

    private func noteLine(_ n: PlaceNote) -> String {
        var parts: [String] = []
        if n.stars > 0 { parts.append("My rating " + PlaceNotes.stars(n.stars)) }
        if !Nearby.blank(n.note) { let cut = n.note.count > 60 ? "…" : ""; parts.append("“" + Nearby.take(n.note, 60) + cut + "”") }
        return parts.joined(separator: "  ")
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
                if !wiki.isEmpty { Button(wikiOpen ? "Hide" : "Show \(wiki.count)") { wikiOpen.toggle() }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
            }
            if !store.wikiMessage.isEmpty { Text(store.wikiMessage).font(.footnote).foregroundStyle(Brand.ivory) }
            if wikiOpen {
                ForEach(Array(sorted.prefix(12)), id: \.0.pageId) { w, d in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(w.title + (ref != nil ? "  ·  \(distanceText(d))" : "")).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                        Text(w.summary).font(.footnote).foregroundStyle(Brand.muted)
                    }.padding(.vertical, 4).frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle())
                    .onTapGesture { openURLString(Wiki.pageUrl(w)) }
                }
            }
            if !wiki.isEmpty { Text("Source: Wikipedia (CC BY-SA). Tap a note to read the full article.").font(.caption2).foregroundStyle(Brand.muted) }
        }
    }

    /// One card: name, distance and walking time, then ONLY what the map has (open now, cuisine, vegetarian mark, wheelchair, emergency, kind), and icon buttons.
    private func row(_ p: Place, _ d: Double, _ from: String?) -> some View {
        let info = Nearby.info(p.extra)
        let open = Nearby.openNow(info.openingHours, at: Date())
        var bits: [String] = []
        if from != nil { bits.append("\(distanceText(d)) · \(Nearby.walkMinutes(d)) min walk") }
        if let o = open { bits.append(o ? "Open now" : "Closed now") }
        if !info.cuisine.isEmpty && p.category == Nearby.FOOD { bits.append(info.cuisine) }
        if p.category == Nearby.FOOD && info.veg.marked { bits.append(info.veg.label) }
        if info.wheelchair == "yes" { bits.append("Wheelchair: yes") } else if info.wheelchair == "limited" { bits.append("Wheelchair: limited") }
        if p.category == Nearby.ATM { bits.append(info.kind == "bank" ? "bank" : "cash machine") }
        if p.category == Nearby.HOSPITAL && info.kind == "emergency" { bits.append("emergency") }
        if p.category == Nearby.TRANSPORT || p.category == Nearby.AIRPORT, !info.kind.isEmpty { bits.append(info.kind == "rail" ? "railway" : info.kind == "bus" ? "bus stop" : info.kind) }
        let note = store.notes[p.id]
        let phone = info.phone.filter { $0.isNumber || $0 == "+" }
        return BrandCard {
            Button { selected = p } label: {
                VStack(alignment: .leading, spacing: 4) {
                    Text(p.name).font(Brand.display(21)).foregroundStyle(Brand.ivory).multilineTextAlignment(.leading)
                    let line = bits.joined(separator: " · ")
                    if !line.isEmpty { Text(line).font(.footnote).foregroundStyle(Brand.ivory).multilineTextAlignment(.leading) }
                    if let n = note { Text(noteLine(n)).font(.footnote).foregroundStyle(Brand.gold) }
                }.frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle())
            }.buttonStyle(.plain)
            HStack(spacing: Space.s) {
                iconButton("arrow.triangle.turn.up.right.diamond", "Directions") { openURLString("http://maps.apple.com/?daddr=\(JFormat.fixed(p.lat, 6)),\(JFormat.fixed(p.lon, 6))&q=\(Geo.urlEncode(p.name))&dirflg=w") }
                if !phone.isEmpty { iconButton("phone", "Call") { openURLString("tel://" + phone) } }
                if info.website.hasPrefix("http") { iconButton("globe", "Website") { openURLString(info.website) } }
                iconButton(pinsStore.pins.contains { $0.name == p.name && Nav.distanceM(LatLon($0.lat, $0.lon), LatLon(p.lat, p.lon)) < 30 } ? "bookmark.fill" : "bookmark", "Save") {
                    pinsStore.add(name: p.name, at: LatLon(p.lat, p.lon), kind: "other", note: Nearby.describe(p.name, p.category, info))
                }
                ShareLink(item: Nearby.shareText(p.name, lat: p.lat, lon: p.lon)) {
                    Image(systemName: "square.and.arrow.up").font(.headline).foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch).contentShape(Rectangle())
                }.accessibilityLabel("Share")
                Spacer(minLength: 0)
            }
        }
    }

    private func iconButton(_ icon: String, _ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { Image(systemName: icon).font(.headline).foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch).contentShape(Rectangle()) }
            .buttonStyle(.plain).accessibilityLabel(label)
    }
}

/// The same free MapLibre map as the Maps page, with gold pins for the places (nearest 60) and a blue dot for the "Near" spot. Tap a pin to open the details.
struct NearbyMap: UIViewRepresentable {
    let places: [Place]
    let center: LatLon?
    let onSelect: (Place) -> Void

    final class PlacePin: MLNPointAnnotation { var place: Place? }
    final class CenterPin: MLNPointAnnotation {}

    func makeUIView(context: Context) -> MLNMapView {
        let m = MLNMapView(frame: .zero, styleURL: MapStyleChoice.standard.url)
        m.delegate = context.coordinator; m.logoView.isHidden = false
        m.setCenter(CLLocationCoordinate2D(latitude: center?.lat ?? 21.0285, longitude: center?.lon ?? 105.8542), zoomLevel: center == nil ? 2 : 14, animated: false)
        return m
    }

    func updateUIView(_ m: MLNMapView, context: Context) {
        context.coordinator.onSelect = onSelect
        if let old = m.annotations { m.removeAnnotations(old) }
        for p in places.prefix(60) { let a = PlacePin(); a.coordinate = CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon); a.title = p.name; a.place = p; m.addAnnotation(a) }
        if let c = center { let a = CenterPin(); a.coordinate = CLLocationCoordinate2D(latitude: c.lat, longitude: c.lon); a.title = "Near here"; m.addAnnotation(a) }
        let key = "\(center?.lat ?? 0),\(center?.lon ?? 0)"
        if context.coordinator.lastCenter != key, let c = center { context.coordinator.lastCenter = key; m.setCenter(CLLocationCoordinate2D(latitude: c.lat, longitude: c.lon), zoomLevel: 14, animated: false) }
    }

    func makeCoordinator() -> Coordinator { Coordinator(onSelect) }

    final class Coordinator: NSObject, MLNMapViewDelegate {
        var onSelect: (Place) -> Void; var lastCenter = ""
        init(_ f: @escaping (Place) -> Void) { onSelect = f }
        func mapView(_ mapView: MLNMapView, imageFor annotation: MLNAnnotation) -> MLNAnnotationImage? {
            let isCenter = annotation is CenterPin, id = isCenter ? "center" : "place"
            if let img = mapView.dequeueReusableAnnotationImage(withIdentifier: id) { return img }
            return MLNAnnotationImage(image: dotImage(isCenter ? UIColor.systemBlue : UIColor(red: 0.85, green: 0.72, blue: 0.41, alpha: 1), size: isCenter ? 22 : 20), reuseIdentifier: id)
        }
        func mapView(_ mapView: MLNMapView, annotationCanShowCallout annotation: MLNAnnotation) -> Bool { true }
        func mapView(_ mapView: MLNMapView, didSelect annotation: MLNAnnotation) { if let p = (annotation as? PlacePin)?.place { mapView.deselectAnnotation(annotation, animated: false); onSelect(p) } }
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
                            Button(wikiBusy ? "Loading…" : (NetState.shared.up ? "Read the Wikipedia summary" : "Read the Wikipedia summary (needs internet)")) {
                                wikiBusy = true; wikiMsg = ""
                                Task {
                                    do { wikiText = try await store.fetchWikiSummary(lang: r.0, title: r.1); if wikiText == nil { wikiMsg = "No Wikipedia text found." } }
                                    catch let e as NearbyError { wikiMsg = e.message } catch { wikiMsg = "Could not load." }
                                    wikiBusy = false
                                }
                            }.foregroundStyle(Brand.gold).disabled(wikiBusy || !NetState.shared.up)
                        }
                        if !wikiMsg.isEmpty { Text(wikiMsg).font(.footnote).foregroundStyle(Brand.muted) }
                        if wikiText != nil { Text("Source: Wikipedia (CC BY-SA).").font(.caption2).foregroundStyle(Brand.muted) }
                    }

                    HStack(spacing: 8) {
                        Button("Directions") { openLink("http://maps.apple.com/?daddr=\(JFormat.fixed(p.lat, 6)),\(JFormat.fixed(p.lon, 6))&q=\(Geo.urlEncode(p.name))&dirflg=w", "Apple Maps could not be opened.") }.buttonStyle(GoldButtonStyle())
                        if !info.phone.isEmpty { Button("Call") { openLink("tel://" + info.phone.filter { $0.isNumber || $0 == "+" }, "This phone cannot make calls.") }.buttonStyle(outlined) }
                        if info.website.hasPrefix("http") { Button("Website") { openLink(info.website, "No browser is installed.") }.buttonStyle(outlined) }
                    }
                    Button(NetState.shared.up ? "See reviews on Google Maps" : "See reviews on Google Maps (needs internet)") { openLink(Nearby.googleMapsUrl(p.name, lat: p.lat, lon: p.lon), "No browser or maps app is installed.") }.buttonStyle(outlined).disabled(!NetState.shared.up)
                    Text("Travel Buddy has no Google reviews of its own and sends nothing to Google. This button opens Google Maps in your browser or Maps app, and only then Google sees the place name and spot.").font(.caption2).foregroundStyle(Brand.muted)
                    Button(pinned ? "Saved in My places" : "Save to my places") {
                        if pinsStore.add(name: p.name, at: LatLon(p.lat, p.lon), kind: "other", note: Nearby.describe(p.name, p.category, info)) { pinned = true }
                    }.buttonStyle(outlined).disabled(pinned)
                    Button(NetState.shared.up ? "Public transport there" : "Public transport there (needs internet)") { openLink(Wiki.transitUrl(lat: p.lat, lon: p.lon), "No app can open public transport directions.") }.foregroundStyle(Brand.gold).disabled(!NetState.shared.up)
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
