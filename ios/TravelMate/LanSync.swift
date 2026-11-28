import Foundation
import Network
import Observation
import TravelMateCore

/// Sync on Wi-Fi (docs/LAN_SYNC.md): friends of this group on the same Wi-Fi, or on one phone's hotspot, find each other through Bonjour and swap the
/// group's encrypted update file directly. An Android phone speaks the same thing. A stranger who connects gets no answer, and everything is protected
/// by the group's secret key. It stops by itself after five minutes.
@MainActor @Observable
final class LanSync {
    private(set) var running = false
    private(set) var status = ""
    private(set) var results: [String] = []

    private let store: GroupStore
    private var groupId = ""
    private var me = ""
    private var server: LanServer?
    private var browser: NWBrowser?
    private var timer: Task<Void, Never>?
    private var hint: Task<Void, Never>?
    private var recent: [String: Date] = [:]
    private var busy = Set<String>()
    private var seenAny = false
    private let queue = DispatchQueue(label: "tm.lan.browser")

    init(store: GroupStore) { self.store = store }

    func start(groupId: String, myId: String) async {
        stop(nil)
        guard store.group(groupId) != nil else { return }
        self.groupId = groupId; me = myId; results = []; recent = [:]; busy = []; seenAny = false
        do {
            let name = "tm-" + UUID().uuidString.prefix(8).lowercased()
            let s = try LanServer(announce: (name, GroupLan.txt(groupIds: [groupId], userId: myId)), handler: { [weak self] blob in await self?.answer(blob) })
            _ = try await s.start(); server = s
        } catch { status = GroupLan.explain("other"); return }
        let b = NWBrowser(for: .bonjourWithTXTRecord(type: GroupLan.serviceType, domain: nil), using: .tcp)
        b.stateUpdateHandler = { [weak self] st in
            if case .failed = st { Task { @MainActor in self?.fail("permission") } }
            if case .waiting(let e) = st, "\(e)".contains("NoAuth") || "\(e)".contains("-65570") { Task { @MainActor in self?.fail("permission") } }
        }
        b.browseResultsChangedHandler = { [weak self] found, _ in Task { @MainActor in self?.found(Array(found)) } }
        browser = b; b.start(queue: queue)
        running = true; status = "Looking for friends of this group on the same Wi-Fi. Ask them to open \"Sync on Wi-Fi\" in the same group, and keep this screen open."
        timer = Task { try? await Task.sleep(nanoseconds: UInt64(GroupLan.sessionMs) * 1_000_000); if !Task.isCancelled { stop("Stopped after 5 minutes to save battery. Open Sync on Wi-Fi again to search.") } }
        hint = Task { try? await Task.sleep(nanoseconds: 25_000_000_000); if !Task.isCancelled, running, !seenAny { status = GroupLan.explain("isolated") } }
    }

    func stop(_ message: String?) {
        timer?.cancel(); hint?.cancel(); browser?.cancel(); browser = nil; server?.stop(); server = nil
        if running || message != nil { running = false; if let m = message { status = m } else if results.isEmpty { status = "" } }
    }

    private func fail(_ reason: String) { stop(nil); status = GroupLan.explain(reason) }

    // MARK: finding friends
    private func found(_ list: [NWBrowser.Result]) {
        for r in list {
            guard case .bonjour(let txt) = r.metadata, let peer = GroupLan.parseTxt(txt.dictionary), peer.userId != me, GroupLan.shared([groupId], peer).contains(groupId) else { continue }   // other groups, and ourselves, are ignored
            seenAny = true
            guard GroupLan.shouldInitiate(me: me, other: peer.userId), !busy.contains(peer.userId), (recent[peer.userId] ?? .distantPast) < Date().addingTimeInterval(-Double(GroupLan.againAfterMs) / 1000) else { continue }
            busy.insert(peer.userId)
            Task { await connect(r.endpoint, friend: peer.userId) }
        }
    }

    // MARK: talking
    private func connect(_ endpoint: NWEndpoint, friend: String) async {
        defer { busy.remove(friend) }
        guard let mine = try? store.exportFile(groupId) else { return }
        status = "Found a friend's phone. Exchanging updates…"
        do {
            guard let reply = try await LanExchange.ask(to: endpoint, mine: mine) else { status = "That phone did not answer. It may not be in this group."; return }
            let summary = store.importFile(reply)
            recent[friend] = Date(); report(friend, summary)
        } catch let e as LanError { status = e.message } catch { status = "The exchange failed. Stay on the same Wi-Fi and it will try again." }
    }

    /// What this phone does when a friend connects: open the file, and answer with its own (after merging). A stranger or another group learns nothing.
    private func answer(_ blob: Data) async -> Data? {
        guard GroupCrypto.peekGroup(blob) == groupId, let out = store.exchange(blob, groupId: groupId) else { return nil }
        report(out.friend, out.summary)
        return out.reply
    }

    private func report(_ friendId: String, _ summary: String) {
        let name = store.group(groupId)?.state.members[friendId]?.name ?? "a friend"
        results.append("Synced with \(name): \(summary)"); status = "Synced with \(name). Still looking for others."
    }
}

extension GroupStore {
    /// This phone's encrypted update for a group.
    func exportFile(_ id: String) throws -> Data { guard let g = group(id) else { throw GroupError("This group is no longer on this phone.") }; return try GroupEngine.export(g) }

    /// Opens a friend's file for this group, merges it, and returns the answer to send back, who it was from, and what changed. Nil when it does not open.
    func exchange(_ blob: Data, groupId: String) -> (reply: Data, friend: String, summary: String)? {
        guard let i = groups.firstIndex(where: { $0.meta.groupId == groupId }), let key = GroupIds.keyBytes(groups[i].key),
              let packet = try? GroupPacket.decode(GroupCrypto.decrypt(blob, key: key)), packet.groupId == groupId else { return nil }
        let summary = importFile(blob)
        guard let g = group(groupId), let reply = try? GroupEngine.export(g) else { return nil }
        return (reply, packet.senderId, summary)
    }
}
