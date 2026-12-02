import SwiftUI
import UIKit
import TravelMateCore

/// The "My hotel" card at the top of Take me back (Android HotelBackCard.kt): hotel name, address in English and in the local language, directions, a distance
/// ESTIMATE with the age of the position, a Call button, the offline location pin (copy, share), "Show to taxi driver", and two honest status lines:
/// offline MAP (saved or not) and offline TURN-BY-TURN (not available in this app). Nothing is sent anywhere.
/// iPhone difference: the offline translator button for the local address is not offered (Apple's translator only runs inside its own sheet), so the address is typed or imported.
struct HotelBackSections: View {
    let loc: LocationService
    @Environment(AppModel.self) private var model
    @Environment(TripsModel.self) private var trips
    @Environment(PlacesStore.self) private var places
    @MainActor private var maps: OfflineMaps { SharedMaps.instance }
    @State private var local = ""
    @State private var showTaxi = false
    @State private var copied = false
    @AppStorage("tm_hotel_phone") private var phone = ""

    private var ready: TripReadyStore? { model.stores?.readyKV.map { TripReadyStore($0) } }
    private var trip: Trip? { trips.active(today: tripToday()) }
    private var key: String { trip?.id ?? "none" }

    /// The trip's hotel place, else the place marked as my hotel.
    private var hotel: Pin? {
        if let id = trip?.hotelPinId, let p = places.pins.first(where: { $0.id == id }) { return p }
        return places.pins.first { $0.home }
    }

    var body: some View {
        if let h = hotel {
            let here = loc.here
            let at = LatLon(h.lat, h.lon)
            let english = h.note.components(separatedBy: "\n").first { !$0.trimmingCharacters(in: .whitespaces).isEmpty } ?? ""
            Section("My hotel") {
                VStack(alignment: .leading, spacing: 4) {
                    Text(h.name).font(.title3.weight(.semibold)).foregroundStyle(Brand.goldBright)
                    if !english.isEmpty { Text(english).font(.subheadline).foregroundStyle(Brand.ivory) }
                }
                TextField("Address in the local language (for the driver)", text: $local, axis: .vertical).onChange(of: local) { _, v in saveLocal(v) }
                if !local.isEmpty { Text(LocalSource.typed.label).font(.caption).foregroundStyle(Brand.muted) }
                if let here = here {
                    Text(HotelBack.distanceText(meters: Nav.distanceM(here, at), ageMinutes: loc.location.map { Int64(max(0, Date().timeIntervalSince($0.timestamp)) / 60) })).font(.footnote).foregroundStyle(Brand.ivory)
                } else { Text(loc.denied ? "Location is off for Travel Buddy, so no distance can be shown." : "Waiting for your position...").font(.footnote).foregroundStyle(Brand.muted) }
                TextField("Hotel phone", text: $phone).keyboardType(.phonePad)
                HStack {
                    Button { openMaps(at, h.name) } label: { Label("Directions", systemImage: "arrow.triangle.turn.up.right.diamond.fill") }.buttonStyle(.borderless)
                    Spacer()
                    if !HotelBack.dialable(phone).isEmpty { Button { if let u = URL(string: "tel:" + HotelBack.dialable(phone)) { UIApplication.shared.open(u) } } label: { Label("Call", systemImage: "phone.fill") }.buttonStyle(.borderless) }
                }
                Text("Offline location pin: \(JFormat.fixed(h.lat, 6)), \(JFormat.fixed(h.lon, 6))").font(.footnote).foregroundStyle(Brand.ivory).textSelection(.enabled)
                HStack {
                    Button(copied ? "Copied" : "Copy") { UIPasteboard.general.string = shareText(h, english); copied = true }.buttonStyle(.borderless)
                    Spacer()
                    ShareLink("Share", item: shareText(h, english))
                }
                Button { showTaxi = true } label: { Label("Show to taxi driver", systemImage: "car.fill").frame(maxWidth: .infinity, minHeight: 44) }
                    .buttonStyle(GoldButtonStyle()).accessibilityIdentifier("show-taxi")
                Text(HotelBack.mapStatus(areaSaved: maps.areas.contains { $0.complete }, placesOnly: !maps.areas.contains { $0.complete })).font(.footnote).foregroundStyle(Brand.ivory)
                Text(HotelBack.navStatus).font(.footnote).foregroundStyle(Brand.muted)
            }
            .onAppear { local = HotelBack.decodeLocal(ready?.text(TripReadyStore.kLocal))[key]?.text ?? ""; maps.refresh() }
            .fullScreenCover(isPresented: $showTaxi) { taxi(h, english) }
        }
    }

    private func saveLocal(_ v: String) {
        guard let r = ready else { return }
        var m = HotelBack.decodeLocal(r.text(TripReadyStore.kLocal))
        m[key] = HotelLocal(text: String(v.prefix(400)), source: .typed)
        r.setText(TripReadyStore.kLocal, HotelBack.encodeLocal(m))
    }

    private func shareText(_ h: Pin, _ english: String) -> String { HotelBack.shareText(name: h.name, local: local, english: english, phone: phone, at: LatLon(h.lat, h.lon)) }

    private func openMaps(_ p: LatLon, _ name: String) {
        if let u = URL(string: "http://maps.apple.com/?daddr=\(JFormat.fixed(p.lat, 6)),\(JFormat.fixed(p.lon, 6))&q=\(Geo.urlEncode(name))&dirflg=w") { UIApplication.shared.open(u) }
    }

    /// The full-screen card for a taxi driver: the request, the hotel name, the local address as large as fits, the English address and the phone.
    private func taxi(_ h: Pin, _ english: String) -> some View {
        let t = HotelBack.taxiLines(request: "Please take me to this hotel", name: h.name, localAddress: local, englishAddress: english, phone: phone)
        return VStack(spacing: 16) {
            Text(t.request).font(.title2).multilineTextAlignment(.center)
            Text(t.name).font(.system(size: 40, weight: .bold)).multilineTextAlignment(.center).minimumScaleFactor(0.5)
            if !t.local.isEmpty { Text(t.local).font(.system(size: 36, weight: .semibold)).multilineTextAlignment(.center).minimumScaleFactor(0.4) }
            if !t.english.isEmpty { Text(t.english).font(.title3).multilineTextAlignment(.center) }
            if !t.phone.isEmpty { Text(t.phone).font(.title3) }
            Spacer()
            Button("Close") { showTaxi = false }.buttonStyle(.borderedProminent)
        }
        .padding().frame(maxWidth: .infinity, maxHeight: .infinity).foregroundStyle(.black).background(Color.white.ignoresSafeArea())
    }
}
