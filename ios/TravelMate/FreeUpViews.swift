import SwiftUI
import TravelMateCore

// Free up storage (Android FreeUpCard): after a trip, a calm card offers to delete what that trip's Get ready downloaded. Rules are in Core FreeUp.
// iPhone differences: only saved map areas can be deleted by the app (iOS keeps the translation languages itself: Settings > Apps > Translate), "back home"
// is judged by the trip's end date or archive only (the app cannot read the mobile network country), and there is no notification: iOS has no daily job.

struct FreeUpCard: View {
    @Environment(TripsModel.self) private var trips
    @Environment(PackageModel.self) private var packages
    var always = false          // the Offline Center lists every past trip, whether "Later" was pressed or not
    @State private var confirm: FreeUp.Plan?
    @MainActor private var maps: OfflineMaps { SharedMaps.instance }

    private var homeCountry: String {
        let saved = UserDefaults.standard.string(forKey: "tm_home_country") ?? ""
        return saved.isEmpty ? (Locale.current.region?.identifier.lowercased() ?? "") : saved
    }

    private func plans() -> [FreeUp.Plan] {
        let today = DocumentReminders.localToday()
        let names = Set(maps.areas.map { $0.name })
        let all = FreeUp.plans(packages: packages.packages, trips: trips.trips, today: today, homeCountry: homeCountry, networkSaysHome: false,
                               langOnPhone: { _ in false }, speechOnPhone: { _ in false }, areaOnPhone: { names.contains($0) })
        return always ? all : all.filter { FreeUp.due(packages.freeUpState($0.trip.id), today: today) }
    }

    var body: some View {
        let list = plans()
        if let p = (always ? nil : list.first) { card(p) }
        else if always {
            BrandCard(title: "Packages of past trips") {
                if list.isEmpty { Text("Nothing to free up. Maps that Get ready saved for a finished trip show here.").font(.footnote).foregroundStyle(Brand.muted) }
                ForEach(list, id: \.trip.id) { p in
                    VStack(alignment: .leading, spacing: Space.xs) {
                        Text(p.trip.name + ": " + OfflineLogic.size(p.bytes)).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                        Button("Delete the package of \(p.trip.name)") { confirm = p }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("freeup-delete-" + p.trip.id)
                    }
                }
            }
            .confirmationDialog(confirm.map { FreeUp.question($0) } ?? "", isPresented: Binding(get: { confirm != nil }, set: { if !$0 { confirm = nil } }), titleVisibility: .visible) { dialogButtons }
        }
    }

    private func card(_ p: FreeUp.Plan) -> some View {
        BrandCard(title: FreeUp.title(p)) {
            Text(FreeUp.question(p)).font(.subheadline).foregroundStyle(Brand.ivory)
            ForEach(p.items, id: \.key) { it in Text("\(it.title): \(OfflineLogic.size(it.bytes))").font(.footnote).foregroundStyle(Brand.muted) }
            if !p.kept.isEmpty { Text("Kept: " + p.kept.joined(separator: "; ")).font(.footnote).foregroundStyle(Brand.muted) }
            Text("Only what Get ready saved for this trip. Your trip, notes, expenses and documents are never touched. Translation languages are kept by iOS: Settings > Apps > Translate.").font(.caption).foregroundStyle(Brand.muted)
            HStack {
                Button("Delete") { confirm = p }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("freeup-delete")
                Button("Later") { packages.later(p.trip.id, today: DocumentReminders.localToday()) }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("freeup-later")
            }
        }
        .confirmationDialog(confirm.map { FreeUp.question($0) } ?? "", isPresented: Binding(get: { confirm != nil }, set: { if !$0 { confirm = nil } }), titleVisibility: .visible) { dialogButtons }
    }

    @ViewBuilder private var dialogButtons: some View {
        Button("Delete", role: .destructive) { if let p = confirm { delete(p) }; confirm = nil }
        Button("Cancel", role: .cancel) { confirm = nil }
    }

    private func delete(_ p: FreeUp.Plan) {
        var gone = Set<String>()
        for it in p.items where it.kind == .map {
            if let a = maps.areas.first(where: { $0.name == it.key }) { maps.delete(a); gone.insert(it.key) }
        }
        packages.forget(tripId: p.trip.id, maps: gone)
    }
}
