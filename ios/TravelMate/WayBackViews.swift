import SwiftUI
import MapLibre
import CoreLocation
import TravelMateCore

// Way back (Android WayBackScreen + banner). The map is the main view, fitted to show you and the hotel, with a line to the hotel, the walked trail,
// the distance and an arrow. Rules are in Core WayBack. iPhone differences: the position comes from the last known fix plus at most one fresh fix every
// 8 minutes, only while the app is open and the phone is offline; nothing runs in the background, and the line to the hotel is solid (not dashed).

/// The calm banner at the top of every screen: only when OFFLINE, a hotel with a position is saved and the last position is further than the chosen distance.
struct WayBackBanner: View {
    @Environment(PlacesStore.self) private var places
    @Environment(TripSettings.self) private var settings
    @Environment(AppNav.self) private var nav
    @State private var distance: Double?
    @State private var quietUntil = Date.distantPast
    @State private var lastFresh = Date.distantPast
    @State private var locator = OneShotLocation()
    @State private var online = NetworkGate.shared.online

    private var hotel: LatLon? { places.pins.first { $0.home }.map { LatLon($0.lat, $0.lon) } }

    var body: some View {
        Group {
            if let d = distance, Date() >= quietUntil {
                VStack(spacing: Space.xs) {
                    Button { nav.push("WayBack") } label: {
                        HStack(spacing: Space.s) {
                            Image(systemName: "location.north.circle.fill").foregroundStyle(Brand.gold)
                            Text(WayBack.bannerText(d)).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).multilineTextAlignment(.leading)
                            Spacer(minLength: 0)
                            Image(systemName: "chevron.right").foregroundStyle(Brand.gold)
                        }.frame(minHeight: Space.minTouch)
                    }.buttonStyle(.plain).accessibilityIdentifier("wayback-banner")
                    Button("Later") { quietUntil = Date().addingTimeInterval(Double(WayBack.quietMs) / 1000); distance = nil }
                        .font(.footnote.weight(.semibold)).foregroundStyle(Brand.muted).frame(minHeight: Space.minTouch).accessibilityIdentifier("wayback-later")
                }
                .padding(.horizontal, Space.screen).padding(.vertical, Space.xs)
                .background(Brand.card).overlay(alignment: .bottom) { Rectangle().fill(Brand.gold.opacity(0.4)).frame(height: 1) }
            }
        }
        .task(id: "\(settings.wayBackKm)|\(hotel?.lat ?? 0)|\(hotel?.lon ?? 0)") {
            while !Task.isCancelled {
                evaluate()
                try? await Task.sleep(nanoseconds: 60_000_000_000)
            }
        }
    }

    @MainActor private func evaluate() {
        online = NetworkGate.shared.online
        guard settings.wayBackKm > 0, let h = hotel else { distance = nil; return }
        let last = CLLocationManager().location      // one free look at the last position the phone already has
        apply(last, h)
        // one fresh fix at most every 8 minutes, only while offline, only if location is already allowed (this never asks)
        let st = CLLocationManager().authorizationStatus
        if !online, st == .authorizedWhenInUse || st == .authorizedAlways, Date().timeIntervalSince(lastFresh) > 8 * 60 {
            lastFresh = Date()
            locator.request { loc in apply(loc, h) }
        }
    }

    @MainActor private func apply(_ loc: CLLocation?, _ h: LatLon) {
        let here = loc.map { LatLon($0.coordinate.latitude, $0.coordinate.longitude) }
        let age = loc.map { Int64(max(0, -$0.timestamp.timeIntervalSinceNow) * 1000) } ?? 0
        let c = WayBack.check(online: NetworkGate.shared.online, thresholdKm: settings.wayBackKm, hotel: h, here: here, accuracyM: loc.map { $0.horizontalAccuracy }, fixAgeMs: age)
        distance = c.alert && !c.arrived ? c.distanceM : nil
    }
}

struct WayBackView: View {
    @Environment(PlacesStore.self) private var places
    @Environment(AppNav.self) private var nav
    @Environment(\.dismiss) private var dismiss
    @State private var loc = LocationService()
    @State private var focus = 0
    @State private var online = NetworkGate.shared.online
    @MainActor private var maps: OfflineMaps { SharedMaps.instance }

    private var hotelPin: Pin? { places.pins.first { $0.home } }

    var body: some View {
        if let h = hotelPin { page(h) }
        else {
            VStack(spacing: Space.m) {
                Image(systemName: "mappin.slash").font(.largeTitle).foregroundStyle(Brand.gold)
                Text("No hotel saved yet. Save your hotel once and the way back to it works with no internet.").foregroundStyle(Brand.ivory).multilineTextAlignment(.center)
                Button("Save my hotel") { nav.open("Trip", "Back") }.buttonStyle(GoldButtonStyle())
            }.padding(Space.screen).frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    @ViewBuilder private func page(_ h: Pin) -> some View {
        let hotel = LatLon(h.lat, h.lon)
        let here = loc.here
        let boxes: [[Double]] = maps.areas.filter { $0.complete }.compactMap { a in a.box.map { [$0[1], $0[0], $0[3], $0[2]] } }      // south, west, north, east
        let hotelCovered = WayBack.covers(boxes, hotel)
        let hereCovered = here.map { WayBack.covers(boxes, $0) } ?? false
        let d = here.map { Nav.distanceM($0, hotel) }
        let blank = !online && !hotelCovered && !hereCovered
        ZStack(alignment: .top) {
            if blank { PlainWay(hotel: hotel, here: here, trail: places.trailPoints) }
            else { WayBackMap(hotel: hotel, here: here, trail: WayBack.thin(places.trailPoints), fit: WayBack.fitBox(hotel: hotel, here: here), fitKey: (here == nil ? 0 : 1) + focus * 2, hotelOnly: focus > 0).ignoresSafeArea(edges: .bottom) }
            VStack(spacing: Space.s) {
                HStack(spacing: Space.m) {
                    if let here = here {
                        let turn = Nav.turnAngle(heading: loc.heading ?? 0, bearingToTarget: Nav.bearing(here, hotel))
                        Image(systemName: "location.north.fill").font(.system(size: 34)).foregroundStyle(Brand.gold).rotationEffect(.degrees(turn))
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(d.map { "\(WayBack.distanceText($0)) to \(h.name)" } ?? "Looking for your position…").font(.headline).foregroundStyle(Brand.ivory).accessibilityIdentifier("wayback-distance")
                        Text(WayBack.coverageText(hereCovered: hereCovered, hotelCovered: hotelCovered, online: online)).font(.footnote).foregroundStyle(Brand.muted)
                    }
                    Spacer(minLength: 0)
                }
                .padding(Space.m).background(Brand.card.opacity(0.95), in: RoundedRectangle(cornerRadius: 16))
                if here != nil && !hereCovered && hotelCovered {
                    Button("Go to hotel on the map") { focus += 1 }.buttonStyle(SoftButtonStyle()).background(Brand.card.opacity(0.95), in: Capsule()).accessibilityIdentifier("wayback-go-hotel")
                }
                Text(WayBack.straightLineNote).font(.caption2).foregroundStyle(Brand.muted).padding(Space.xs).background(Brand.card.opacity(0.9), in: RoundedRectangle(cornerRadius: 8))
                Spacer()
                Button("Done") { dismiss() }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("wayback-done")
            }.padding(Space.m)
        }
        .onAppear { loc.start(); online = NetworkGate.shared.online }
        .onDisappear { loc.stop() }
        .onChange(of: loc.location) { _, new in
            // stops listening once you are back within 300 m of the hotel
            if let l = new, Nav.distanceM(LatLon(l.coordinate.latitude, l.coordinate.longitude), hotel) <= WayBack.arrivedM { loc.stop() }
        }
        .background(Brand.obsidian.ignoresSafeArea())
    }
}

/// The offline map fitted to show the position and the hotel, with the trail and a line between them.
private struct WayBackMap: UIViewRepresentable {
    let hotel: LatLon
    let here: LatLon?
    let trail: [LatLon]
    let fit: [Double]      // south, west, north, east
    let fitKey: Int
    let hotelOnly: Bool

    final class HomeLine: MLNPolyline {}
    final class WalkLine: MLNPolyline {}

    func makeUIView(context: Context) -> MLNMapView {
        let m = MLNMapView(frame: .zero, styleURL: mapStyleURL)
        m.delegate = context.coordinator; m.showsUserLocation = true
        return m
    }

    func updateUIView(_ m: MLNMapView, context: Context) {
        if let old = m.annotations { m.removeAnnotations(old) }
        let pin = MLNPointAnnotation(); pin.coordinate = CLLocationCoordinate2D(latitude: hotel.lat, longitude: hotel.lon); pin.title = "My hotel"; m.addAnnotation(pin)
        if trail.count >= 2 { var cs = trail.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }; m.addAnnotation(WalkLine(coordinates: &cs, count: UInt(cs.count))) }
        if let u = here { var cs = [CLLocationCoordinate2D(latitude: u.lat, longitude: u.lon), CLLocationCoordinate2D(latitude: hotel.lat, longitude: hotel.lon)]; m.addAnnotation(HomeLine(coordinates: &cs, count: 2)) }
        let c = context.coordinator
        if !c.didFit || c.fitKey != fitKey {
            c.didFit = true; c.fitKey = fitKey
            let f = (here == nil || hotelOnly) ? WayBack.fitBox(hotel: hotel, here: nil) : fit
            m.setVisibleCoordinateBounds(MLNCoordinateBounds(sw: CLLocationCoordinate2D(latitude: f[0], longitude: f[1]), ne: CLLocationCoordinate2D(latitude: f[2], longitude: f[3])),
                                         edgePadding: UIEdgeInsets(top: 170, left: 30, bottom: 110, right: 30), animated: false)
        }
    }

    func makeCoordinator() -> Coordinator { Coordinator() }
    final class Coordinator: NSObject, MLNMapViewDelegate {
        var didFit = false, fitKey = 0
        func mapView(_ mapView: MLNMapView, annotationCanShowCallout annotation: MLNAnnotation) -> Bool { true }
        func mapView(_ mapView: MLNMapView, strokeColorForShapeAnnotation annotation: MLNShape) -> UIColor { annotation is HomeLine ? .systemOrange : .systemBlue }
        func mapView(_ mapView: MLNMapView, lineWidthForPolylineAnnotation annotation: MLNPolyline) -> CGFloat { annotation is HomeLine ? 3 : 4 }
        func mapView(_ mapView: MLNMapView, alphaForShapeAnnotation annotation: MLNShape) -> CGFloat { 0.9 }
    }
}

/// Plain dark drawing (dots, line, trail) for when no map at all can be drawn: offline with no saved map here or at the hotel.
private struct PlainWay: View {
    let hotel: LatLon
    let here: LatLon?
    let trail: [LatLon]
    var body: some View {
        GeometryReader { g in
            let size = Double(min(g.size.width, g.size.height))
            let pts = WayBack.thin(trail) + [hotel] + (here.map { [$0] } ?? [])
            let scale = WayBack.scaleFor(pts, centre: hotel, size: size)
            let proj = { (p: LatLon) -> CGPoint in let r = WayBack.project([p], centre: hotel, metersPerUnit: scale, size: size)[0]; return CGPoint(x: r.0 + (g.size.width - size) / 2, y: r.1 + (g.size.height - size) / 2) }
            Canvas { ctx, _ in
                var t = Path(); for (i, p) in WayBack.thin(trail).enumerated() { i == 0 ? t.move(to: proj(p)) : t.addLine(to: proj(p)) }
                ctx.stroke(t, with: .color(.blue), lineWidth: 3)
                if let h = here { var l = Path(); l.move(to: proj(h)); l.addLine(to: proj(hotel)); ctx.stroke(l, with: .color(.orange), style: StrokeStyle(lineWidth: 2, dash: [8, 6])) }
                let hp = proj(hotel); ctx.fill(Path(ellipseIn: CGRect(x: hp.x - 9, y: hp.y - 9, width: 18, height: 18)), with: .color(Color(red: 0.9, green: 0.7, blue: 0.2)))
                if let h = here { let p = proj(h); ctx.fill(Path(ellipseIn: CGRect(x: p.x - 7, y: p.y - 7, width: 14, height: 14)), with: .color(.cyan)) }
            }
        }.background(Color.black).accessibilityLabel("Plain drawing of your position, the hotel and the trail")
    }
}
