import SwiftUI

@main
struct TravelMateApp: App {
    @State private var model = AppModel()
    @State private var settings = TripSettings()
    @Environment(\.scenePhase) private var phase

    init() { Brand.applyAppearance() }

    var body: some Scene {
        WindowGroup {
            ZStack {
                if let s = model.stores, model.mode != .locked {
                    RootView(decoy: model.mode == .decoy)
                        .environment(s.profile).environment(s.groups).environment(s.expenses).environment(s.rates).environment(s.documents)
                        .environment(s.plan).environment(s.checkIn).environment(s.packing).environment(s.medical).environment(s.places).environment(s.chat).environment(s.phrases).environment(s.ai).environment(s.aiBox).environment(s.clients).environment(s.stays).environment(s.facts).environment(s.rateWatch).environment(s.nearby).environment(s.country)
                        .environment(s.savedPlans)   // planner package
                        .environment(s.trips)   // trip package
                        .environment(s.compare)   // compare package
                        .environment(s.packages).environment(s.kit)      // Get ready, Free up storage, Emergency kit
                        .environment(settings)
                        .environment(s.notes).environment(s.convs).environment(s.talk)      // notes package
                        .id(model.generation)
                } else {
                    LockView()
                }
                // the screen preview in the app switcher stays hidden whenever the app is not in front
                if phase != .active { Rectangle().fill(Brand.obsidian).ignoresSafeArea().overlay(Image(systemName: "lock.fill").font(.largeTitle).foregroundStyle(.secondary)) }
            }
            .environment(model)
            .brandRoot()
            .onChange(of: model.erasedGeneration) { _, _ in settings = TripSettings() }          // after Erase all data nothing old stays in memory
            .onOpenURL { TripLink.shared.take($0) }          // destinations package: travelbuddy://trip?code=... links and shared trip files
            .onChange(of: phase) { _, p in if p == .background { model.didLeave() } else if p == .active { model.didReturn() } }
        }
    }
}
