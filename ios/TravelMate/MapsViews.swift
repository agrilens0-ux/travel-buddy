import SwiftUI
import UIKit
import TravelMateCore

struct PlacesView: View {
    @Environment(PlacesStore.self) private var places
    @State private var loc = LocationService()
    @State private var name = ""
    @State private var kind = "hotel"
    @State private var primary = true
    @State private var manual = ""
    @State private var note = ""

    var body: some View {
        List {
            Section("Saved places") {
                if places.pins.isEmpty { Text("No places yet. Save your hotel so Take me back can bring you home.").foregroundStyle(.secondary) }
                ForEach(places.pins) { p in
                    VStack(alignment: .leading, spacing: 2) {
                        HStack { Text(p.name).font(.headline); if p.home { Text("main").font(.caption).padding(.horizontal, 6).background(.tint.opacity(0.2), in: Capsule()) }; Spacer(); Text(SafePlaces.kindLabel(p.kind)).font(.caption).foregroundStyle(.secondary) }
                        Text(Nav.decimal(p.at)).font(.footnote.monospaced()).foregroundStyle(.secondary)
                        if let here = loc.here { Text(Geo.format(Nav.distanceM(here, p.at) / 1000) + " from you").font(.footnote) }
                    }
                    .swipeActions { Button("Delete", role: .destructive) { places.delete(p.id) } }
                    .swipeActions(edge: .leading) { if !p.home { Button("Make main") { places.setPrimary(p.id) }.tint(.blue) } }
                }
            }
            Section("Save a place") {
                TextField("Name (for example Hotel Lotus)", text: $name)
                Picker("Kind", selection: $kind) { ForEach(SafePlaces.kinds, id: \.self) { Text(SafePlaces.kindLabel($0)).tag($0) } }
                Toggle("Make it my main place", isOn: $primary)
                Button("Save where I am now") { if let h = loc.here { save(h) } else { msg = "Waiting for GPS. Try again in a moment." } }
                TextField("Or type latitude, longitude", text: $manual).keyboardType(.numbersAndPunctuation)
                Button("Save these coordinates") { if let p = parse(manual) { save(p) } else { msg = "Write it like 21.0285, 105.8542." } }
                if !msg.isEmpty { Text(msg).font(.footnote).foregroundStyle(.orange) }
                if loc.denied { Text("Location is off for Travel Buddy. Turn it on in Settings, or type the coordinates.").font(.footnote).foregroundStyle(.red) }
            }
        }
        .navigationTitle("Saved places").onAppear { loc.start() }.onDisappear { loc.stop() }
    }

    @State private var msg = ""
    private func save(_ p: LatLon) { msg = places.add(name: name, at: p, kind: kind, primary: primary && kind != "other") ? "" : "Give the place a name."; if msg.isEmpty { name = ""; manual = "" } }
    private func parse(_ t: String) -> LatLon? {
        let n = t.replacingOccurrences(of: ";", with: ",").split(separator: ",").map { Double($0.trimmingCharacters(in: .whitespaces)) }
        guard n.count == 2, let a = n[0], let b = n[1], Geo.validLat(a), Geo.validLon(b) else { return nil }
        return LatLon(a, b)
    }
}

struct TakeMeBackView: View {
    @Environment(PlacesStore.self) private var places
    @State private var loc = LocationService()
    @State private var retrace = false
    @State private var recording = false
    @State private var moreOpen = false

    var body: some View {
        let here = loc.here
        let target = SafePlaces.choose(places.safePlaces, here: here)
        List {
            if places.pins.isEmpty { Section { Text("Save your hotel first in Saved places.").foregroundStyle(.orange); NavigationLink("Saved places") { PlacesView() } } }
            if let t = target {
                Section(retrace ? "Retracing your steps" : "Back to \(t.name)") {
                    let goal: LatLon? = retrace ? here.flatMap { Trail.retraceTarget(places.trailPoints, here: $0) } : t.at
                    if let h = here, let g = goal {
                        let bearing = Nav.bearing(h, g); let dist = Nav.distanceM(h, g)
                        let turn = loc.heading.map { Nav.turnAngle(heading: $0, bearingToTarget: bearing) }
                        VStack(spacing: 8) {
                            Image(systemName: "location.north.fill").font(.system(size: 80)).rotationEffect(.degrees(turn ?? bearing)).foregroundStyle(.tint)
                            Text(Geo.format(dist / 1000)).font(.largeTitle.bold())
                            Text(turn.map { Nav.hint($0) } ?? "Head \(Nav.cardinal(bearing))").font(.title3)
                            if loc.heading == nil { Text("No compass reading yet: hold the phone flat and move it in a figure of eight.").font(.footnote).foregroundStyle(.secondary) }
                        }.frame(maxWidth: .infinity)
                    } else if loc.denied { Text("Location is off for Travel Buddy. Turn it on in Settings.").foregroundStyle(.red) }
                    else { Text("Waiting for GPS…").foregroundStyle(.secondary) }
                    Toggle("Retrace my steps instead", isOn: $retrace).disabled(places.crumbs.isEmpty)
                }
                Section {
                    Button("Open in Maps") { open(t.at, t.name) }
                }
            }
            // the arrow and the distance come first, then the hotel card, then "More"
            HotelBackSections(loc: loc)
            Section {
                Button { moreOpen.toggle() } label: { Label(moreOpen ? "Hide: steps I walked, where I am, turn off" : "More: steps I walked, where I am, turn off", systemImage: moreOpen ? "chevron.up" : "ellipsis") }
                    .accessibilityIdentifier("back-more")
            }
            if moreOpen, let t = target {
                Section("Where I am") { ShareLink("Share where I am", item: here.map { Nav.shareText("My position", $0) } ?? "Position not known yet"); Text("Back to \(t.name)").font(.footnote).foregroundStyle(.secondary) }
            }
            if moreOpen { Section("Steps I walked") {
                Toggle("Record my walk (so I can retrace it)", isOn: $recording)
                Text("\(places.crumbs.count) points saved · \(Geo.format(Trail.length(places.trailPoints) / 1000)) walked").font(.footnote)
                if !places.crumbs.isEmpty {
                    if let gpx = Gpx.build(places.crumbs, waypoint: target.map { ($0.name, $0.at) }), let f = try? gpxFile(gpx) { ShareLink("Share the trail as a GPX file", item: f) }
                    Button("Clear the trail", role: .destructive) { places.clearTrail() }
                }
            } }
            Section { NavigationLink("Show address (taxi card)") { TaxiCardView() }; NavigationLink("Saved places") { PlacesView() }; NavigationLink("Directions") { DirectionsView() } }
        }
        .navigationTitle("Take me back")
        .onAppear { loc.start() }.onDisappear { loc.stop() }
        .onChange(of: loc.location) { _, l in if recording, let l = l { places.record(LatLon(l.coordinate.latitude, l.coordinate.longitude), accuracyM: Float(l.horizontalAccuracy)) } }
    }

    private func open(_ p: LatLon, _ name: String) {
        if let u = URL(string: "http://maps.apple.com/?daddr=\(JFormat.fixed(p.lat, 6)),\(JFormat.fixed(p.lon, 6))&q=\(Geo.urlEncode(name))&dirflg=w") { UIApplication.shared.open(u) }
    }
    private func gpxFile(_ s: String) throws -> URL { let f = FileManager.default.temporaryDirectory.appendingPathComponent("Travel Buddy walk.gpx"); try s.write(to: f, atomically: true, encoding: .utf8); return f }
}

struct DirectionsView: View {
    @Environment(PlacesStore.self) private var places
    @State private var loc = LocationService()
    @State private var destination: Int64?
    @State private var mode = ""
    @State private var busy = false
    @State private var problem = ""

    var body: some View {
        let here = loc.here
        List {
            Section("Where to") {
                if places.pins.isEmpty { Text("Save a place first.").foregroundStyle(.secondary) }
                Picker("Destination", selection: $destination) { Text("Choose…").tag(Int64?.none); ForEach(places.pins) { Text($0.name).tag(Int64?.some($0.id)) } }
                Picker("How", selection: $mode) { Text("Automatic").tag(""); Text("Walking").tag(Routing.walk); Text("Driving").tag(Routing.drive) }.pickerStyle(.segmented)
                Button(busy ? "Asking…" : "Get directions") { Task { await ask() } }.disabled(busy || destination == nil || here == nil)
                if here == nil { Text("Waiting for GPS…").font(.footnote).foregroundStyle(.secondary) }
                if !problem.isEmpty { Text(problem).font(.footnote).foregroundStyle(.red) }
                Text("The free OpenStreetMap routing service gets only the start and end points. Once saved, the route works with no internet. A new route needs internet.").font(.footnote).foregroundStyle(.secondary)
            }
            if let r = places.route {
                let pr = here.map { Guidance.progress(r, here: $0) }
                Section("\(r.name) · \(Routing.distanceText(r.distanceM)) · \(Routing.durationText(r.durationS))") {
                    if let pr = pr {
                        if pr.arrived { Text("You have arrived.").font(.title3.bold()) }
                        else if pr.offRoute { Text("You have left the route. Ask again when you have internet.").foregroundStyle(.orange) }
                        else if r.steps.indices.contains(pr.stepIndex) { VStack(alignment: .leading) { Text("In \(Routing.distanceText(pr.toNextM))").font(.footnote).foregroundStyle(.secondary); Text(r.steps[pr.stepIndex].text).font(.title3.bold()); Text("\(Routing.distanceText(pr.remainingM)) left").font(.footnote) } }
                    }
                    ForEach(Array(r.steps.enumerated()), id: \.offset) { i, s in HStack { Text(s.text); Spacer(); Text(Routing.distanceText(s.distanceM)).font(.footnote).foregroundStyle(.secondary) }.fontWeight(pr?.stepIndex == i ? .bold : .regular) }
                    Button("Forget this route", role: .destructive) { places.saveRoute(nil) }
                }
            }
        }
        .navigationTitle("Directions").onAppear { loc.start() }.onDisappear { loc.stop() }
    }

    private func ask() async {
        guard let h = loc.here, let id = destination, let p = places.pins.first(where: { $0.id == id }) else { return }
        busy = true; problem = ""; defer { busy = false }
        let m = mode.isEmpty ? Routing.defaultMode(straightLineM: Nav.distanceM(h, p.at)) : mode
        do { places.saveRoute(try await RouteFetcher.fetch(from: h, to: p.at, mode: m, name: "To \(p.name)")) }
        catch let e as RoutingError { problem = e.message } catch { problem = "The route could not be asked for." }
    }
}

/// The Trip tab: everything for getting around and keeping the trip in order.
struct TripView: View {
    var body: some View {
        NavigationStack {
            List {
                Section("Getting around") {
                    NavigationLink("Take me back") { TakeMeBackView() }
                    NavigationLink("Map") { MapScreen() }
                    NavigationLink("Directions") { DirectionsView() }
                    NavigationLink("Saved places") { PlacesView() }
                }
                Section("Trip") {
                    NavigationLink("Plan") { PlanView() }
                    NavigationLink("Documents") { DocumentsView() }
                    NavigationLink("Packing") { PackingView() }
                    NavigationLink("Time") { TimeView() }
                }
                Section("Around me") { NavigationLink("Nearby places and sights") { NearbyView() }; NavigationLink("Ask for help") { AssistantView() }; NavigationLink("Country guide") { CountryGuideView() } }
            }.navigationTitle("Trip")
        }
    }
}
