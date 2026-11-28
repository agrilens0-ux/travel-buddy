import Foundation
import Observation
import TravelMateCore

/// The person using this phone. The unique ID is made once and never changed. Stored in the app's private folder, protected by iOS while the phone is locked.
struct Profile: Codable, Equatable {
    var userId: String
    var name: String = ""
    var phone: String = ""
    var email: String = ""
}

@Observable
final class ProfileStore {
    private(set) var profile: Profile
    private let url: URL

    init(directory: URL? = nil) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        url = dir.appendingPathComponent("profile.json")
        if let d = try? Data(contentsOf: url), let p = try? JSONDecoder().decode(Profile.self, from: d), GroupIds.validUser(p.userId) {
            profile = p
        } else {
            profile = Profile(userId: GroupIds.newUserId())
            save()
        }
    }

    /// Used only when restoring a backup: the person's own ID comes back with it, so their groups still know them.
    func restore(_ p: Profile) { if GroupIds.validUser(p.userId) { profile = p; save() } }

    /// Saves details; the ID is never changed.
    func update(name: String, phone: String, email: String) {
        profile.name = GroupSanitize.text(name, 40)
        profile.phone = GroupSanitize.text(phone, 24)
        profile.email = GroupSanitize.text(email, 80)
        save()
    }

    private func save() {
        guard let d = try? JSONEncoder().encode(profile) else { return }
        try? d.write(to: url, options: [.atomic, .completeFileProtection])
    }
}
