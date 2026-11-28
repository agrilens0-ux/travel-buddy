import Foundation


/// What one phone stores about one group.
public struct StoredGroup: Codable, Equatable {
    public var meta: GroupMeta
    public var key: String
    public var leaderName: String
    public var state: GroupState
    public var nextSeq: Int64
    public var myId: String
    // kept only so a backup from Android restores and re-saves without losing them
    public var createdAt: Int64? = nil
    public var sharePhone: Bool? = nil
    public var lastImportAt: Int64? = nil
    public var lastExportAt: Int64? = nil
}

public enum GroupEngine {
    public static func now() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    /// A new group; the creator is the leader and its first member.
    public static func create(name: String, maxMembers: Int, myId: String, myName: String, myFamily: String = "", myPhone: String? = nil, at: Int64 = now()) throws -> StoredGroup {
        guard maxMembers == GroupMeta.small || maxMembers == GroupMeta.large else { throw GroupError("A group has 12 or 50 people.") }
        let n = GroupSanitize.text(name, 60); guard !n.isEmpty else { throw GroupError("Give the group a name.") }
        let meta = GroupMeta(groupId: GroupIds.newGroupId(), name: n, leaderId: myId, maxMembers: maxMembers)
        let me = GMember(userId: myId, name: myName, family: myFamily, phone: myPhone, joinedAt: at, updatedAt: at)
        return StoredGroup(meta: meta, key: GroupIds.newKey(), leaderName: GroupSanitize.text(myName, 40), state: GroupState(members: [myId: me]), nextSeq: 1, myId: myId)
    }

    public static func invite(_ g: StoredGroup) -> String {
        GroupInvite.encode(Invite(groupId: g.meta.groupId, name: g.meta.name, key: g.key, leaderId: g.meta.leaderId, leaderName: g.leaderName, maxMembers: g.meta.maxMembers))
    }

    /// Joins from an invitation text. The leader is added by name from the invitation; everyone else arrives with the first update file.
    public static func join(invite text: String, myId: String, myName: String, myFamily: String = "", myPhone: String? = nil, at: Int64 = now()) throws -> StoredGroup {
        guard let i = GroupInvite.decode(text) else { throw GroupError("That is not a Travel Buddy invitation.") }
        let meta = GroupMeta(groupId: i.groupId, name: i.name, leaderId: i.leaderId, maxMembers: i.maxMembers)
        var members: [String: GMember] = [:]
        if i.leaderId != myId { members[i.leaderId] = GMember(userId: i.leaderId, name: i.leaderName, joinedAt: at, updatedAt: 0) }
        members[myId] = GMember(userId: myId, name: myName, family: myFamily, phone: myPhone, joinedAt: at, updatedAt: at)
        return StoredGroup(meta: meta, key: i.key, leaderName: i.leaderName, state: GroupState(members: members), nextSeq: 1, myId: myId)
    }

    public static func addExpense(_ g: inout StoredGroup, title: String, amountMinor: Int64, currency: String, category: String, payerId: String, sharedWith: [String], dateMillis: Int64, at: Int64 = now()) throws -> GExpense {
        let e = GExpense(id: GroupIds.itemId(g.myId, g.nextSeq), ownerId: g.myId, title: title, amountMinor: amountMinor, currency: currency, category: category, payerId: payerId, sharedWith: sharedWith, dateMillis: dateMillis, updatedAt: at)
        guard let clean = GroupSanitize.expense(e) else { throw GroupError("Check the title, amount, currency and who shares it.") }
        g.state.expenses[clean.id] = clean; g.nextSeq += 1
        return clean
    }

    /// Only the owner's phone can edit or delete an entry.
    public static func editExpense(_ g: inout StoredGroup, id: String, _ change: (inout GExpense) -> Void, at: Int64 = now()) throws {
        guard var e = g.state.expenses[id] else { throw GroupError("That entry is not here.") }
        guard e.ownerId == g.myId else { throw GroupError("You can only change your own entries.") }
        change(&e); e.updatedAt = max(at, e.updatedAt + 1)
        guard let clean = GroupSanitize.expense(e) else { throw GroupError("Check the title, amount, currency and who shares it.") }
        g.state.expenses[id] = clean
    }

    public static func deleteExpense(_ g: inout StoredGroup, id: String, at: Int64 = now()) throws { try editExpense(&g, id: id, { $0.deleted = true }, at: at) }

    public static func postNotice(_ g: inout StoredGroup, kind: String, text: String, lat: Double? = nil, lon: Double? = nil, at: Int64 = now()) throws {
        guard g.myId == g.meta.leaderId else { throw GroupError("Only the leader can post notices.") }
        let n = GNotice(id: GroupIds.itemId(g.myId, g.nextSeq), kind: kind, text: text, lat: lat, lon: lon, authorId: g.myId, atMillis: at, updatedAt: at)
        guard let clean = GroupSanitize.notice(n) else { throw GroupError("Write the notice text.") }
        g.state.notices[clean.id] = clean; g.nextSeq += 1
    }

    public static func removeMember(_ g: inout StoredGroup, userId: String, at: Int64 = now()) throws {
        guard g.myId == g.meta.leaderId else { throw GroupError("Only the leader can remove people.") }
        guard userId != g.meta.leaderId, var m = g.state.members[userId] else { throw GroupError("That person cannot be removed.") }
        m.removed = true; m.removedBy = g.myId; m.updatedAt = max(at, m.updatedAt + 1)
        g.state.members[userId] = m
    }

    /// Changes this person's own family/room and phone sharing.
    public static func updateMe(_ g: inout StoredGroup, name: String, family: String, phone: String?, at: Int64 = now()) {
        guard var m = g.state.members[g.myId] else { return }
        m.name = name; m.family = family; m.phone = phone; m.updatedAt = max(at, m.updatedAt + 1)
        if let clean = GroupSanitize.member(m) { g.state.members[g.myId] = clean }
    }

    /// The encrypted update file to send to friends.
    public static func export(_ g: StoredGroup, at: Int64 = now()) throws -> Data {
        guard let key = GroupIds.keyBytes(g.key) else { throw GroupError("The group key is damaged.") }
        return try GroupCrypto.encrypt(GroupPacket.encode(g.meta, senderId: g.myId, state: g.state, now: at), groupId: g.meta.groupId, key: key)
    }

    /// Which of my groups a file belongs to, without opening it.
    public static func groupIndex(for blob: Data, in groups: [StoredGroup]) -> Int? {
        guard let id = GroupCrypto.peekGroup(blob) else { return nil }
        return groups.firstIndex { $0.meta.groupId == id }
    }

    public static func importFile(_ g: inout StoredGroup, blob: Data) throws -> MergeResult {
        guard let key = GroupIds.keyBytes(g.key) else { throw GroupError("The group key is damaged.") }
        let d = try GroupPacket.decode(GroupCrypto.decrypt(blob, key: key))
        guard d.groupId == g.meta.groupId else { throw GroupError("This file is for a different group.") }
        let r = GroupMerge.merge(g.state, d.state, g.meta)
        g.state = r.state
        return r
    }
}
