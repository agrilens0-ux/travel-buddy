import SwiftUI

struct LanSyncView: View {
    let groupId: String
    @Environment(GroupStore.self) private var store
    @Environment(ProfileStore.self) private var profile
    @Environment(\.dismiss) private var dismiss
    @State private var sync: LanSync?

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Text(sync?.status ?? "Starting…")
                    if let s = sync, s.running { HStack { ProgressView(); Text("Searching").foregroundStyle(.secondary) } }
                }
                if let s = sync, !s.results.isEmpty { Section("Synced") { ForEach(Array(s.results.enumerated()), id: \.offset) { _, r in Text(r).font(.footnote) } } }
                Section { Text("Sync on Wi-Fi swaps updates with friends on the same Wi-Fi, or on one friend's hotspot, including friends with an Android phone. Everything is encrypted with the group's key and nothing goes over the internet. Both of you open it in this group. It stops after 5 minutes.").font(.footnote).foregroundStyle(.secondary) }
            }
            .navigationTitle("Sync on Wi-Fi")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
            .task {
                let s = LanSync(store: store); sync = s
                await s.start(groupId: groupId, myId: profile.profile.userId)
            }
            .onDisappear { sync?.stop(nil) }
        }
        .interactiveDismissDisabled(false)
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }
}
