import Foundation
import Observation
import TravelMateCore

/// All the groups this phone knows. Kept in the app's private folder (protected by iOS while the phone is locked); the logic is in TravelMateCore.
@Observable
final class GroupStore {
    private(set) var groups: [StoredGroup] = []
    var lastMessage = ""
    private let url: URL

    init(directory: URL? = nil) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        url = dir.appendingPathComponent("groups.json")
        if let d = try? Data(contentsOf: url), let g = try? JSONDecoder().decode([StoredGroup].self, from: d) { groups = g }
    }

    private func save() {
        guard let d = try? JSONEncoder().encode(groups) else { return }
        try? d.write(to: url, options: [.atomic, .completeFileProtection])
    }

    func replaceAll(_ g: [StoredGroup]) { groups = g; save() }

    func group(_ id: String) -> StoredGroup? { groups.first { $0.meta.groupId == id } }

    /// Runs a change on one group, saves, and reports an error in plain words.
    @discardableResult
    func change(_ id: String, _ f: (inout StoredGroup) throws -> Void) -> Bool {
        guard let i = groups.firstIndex(where: { $0.meta.groupId == id }) else { return false }
        var g = groups[i]
        do { try f(&g); groups[i] = g; save(); lastMessage = ""; return true }
        catch let e as GroupError { lastMessage = e.message; return false }
        catch { lastMessage = "Something went wrong."; return false }
    }

    func create(name: String, maxMembers: Int, profile: Profile) -> String? {
        do {
            let g = try GroupEngine.create(name: name, maxMembers: maxMembers, myId: profile.userId, myName: profile.name, myPhone: profile.phone.isEmpty ? nil : profile.phone)
            groups.append(g); save(); lastMessage = ""; return g.meta.groupId
        } catch let e as GroupError { lastMessage = e.message; return nil } catch { return nil }
    }

    func join(invite: String, profile: Profile) -> String? {
        do {
            let g = try GroupEngine.join(invite: invite, myId: profile.userId, myName: profile.name, myPhone: profile.phone.isEmpty ? nil : profile.phone)
            if let have = group(g.meta.groupId) { lastMessage = "You are already in this group."; return have.meta.groupId }
            groups.append(g); save(); lastMessage = ""; return g.meta.groupId
        } catch let e as GroupError { lastMessage = e.message; return nil } catch { return nil }
    }

    func leave(_ id: String) { groups.removeAll { $0.meta.groupId == id }; save() }

    /// Opens a friend's update file: finds the group by the ID in the clear, then decrypts with that group's key.
    func importFile(_ blob: Data) -> String {
        guard let i = GroupEngine.groupIndex(for: blob, in: groups) else {
            return GroupCrypto.peekGroup(blob) == nil ? "This is not a Travel Buddy group file." : "You are not in the group this file is for. Join it first with its invitation."
        }
        var g = groups[i]
        do {
            let r = try GroupEngine.importFile(&g, blob: blob)
            groups[i] = g; save()
            return "Added \(r.newMembers) people, \(r.newExpenses) new and \(r.changedExpenses) changed expenses, \(r.newNotices) notices." + (r.rejected > 0 ? " \(r.rejected) entries were refused." : "")
        } catch let e as GroupError { return e.message } catch { return "Something went wrong." }
    }
}
