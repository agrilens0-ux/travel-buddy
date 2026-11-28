import Foundation
import CryptoKit

// Swift port of the Android group logic (GroupLogic.kt, GroupPacket.kt). The rules are written in docs/GROUP_FORMAT.md and proven by
// docs/ios/test-vectors.json. NOT yet run on a Mac when first written: the CI build is the first real check.

public struct GroupError: Error, Equatable { public let message: String; public init(_ m: String) { message = m } }

/// Kotlin compares strings by UTF-16 units; we do the same so every ordering matches Android exactly.
func kLess(_ a: String, _ b: String) -> Bool { a.utf16.lexicographicallyPrecedes(b.utf16) }

enum B64 {
    static func urlEncode(_ d: Data) -> String {
        d.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
    }
    static func urlDecode(_ s: String) -> Data? {
        var t = s.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        while t.count % 4 != 0 { t += "=" }
        return Data(base64Encoded: t)
    }
}

public enum GroupIds {
    static let alphabet = Array("0123456789ABCDEFGHJKMNPQRSTVWXYZ")
    static func chunk(_ n: Int) -> String { String((0..<n).map { _ in alphabet.randomElement()! }) }
    public static func newUserId() -> String { "TM-\(chunk(4))-\(chunk(4))-\(chunk(4))" }
    public static func newGroupId() -> String { "G-" + chunk(12) }
    public static func newKey() -> String { B64.urlEncode(Data(SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) })) }

    static func matches(_ pattern: String, _ s: String) -> Bool { s.range(of: "^(?:\(pattern))$", options: .regularExpression) != nil }
    static let c = "[0-9A-HJKMNP-TV-Z]"
    public static func validUser(_ s: String) -> Bool { matches("TM-\(c){4}-\(c){4}-\(c){4}", s) }
    public static func validGroup(_ s: String) -> Bool { matches("G-\(c){12}", s) }
    public static func itemId(_ userId: String, _ seq: Int64) -> String { "\(userId)/\(seq)" }
    public static func validItem(_ s: String) -> Bool { matches("TM-\(c){4}-\(c){4}-\(c){4}/[0-9]{1,9}", s) }
    public static func ownerOfItem(_ s: String) -> String { s.components(separatedBy: "/").first ?? s }
    public static func keyBytes(_ key: String) -> Data? { B64.urlDecode(key).flatMap { $0.count == 32 ? $0 : nil } }
}

public struct GroupMeta: Equatable, Codable {
    public static let small = 12, large = 50
    public var groupId: String, name: String, leaderId: String, maxMembers: Int
    public init(groupId: String, name: String, leaderId: String, maxMembers: Int) { self.groupId = groupId; self.name = name; self.leaderId = leaderId; self.maxMembers = maxMembers }
}

public struct GMember: Equatable, Codable {
    public var userId: String, name: String, family: String, phone: String?, joinedAt: Int64, updatedAt: Int64, removed: Bool, removedBy: String?
    public init(userId: String, name: String, family: String = "", phone: String? = nil, joinedAt: Int64, updatedAt: Int64, removed: Bool = false, removedBy: String? = nil) {
        self.userId = userId; self.name = name; self.family = family; self.phone = phone; self.joinedAt = joinedAt; self.updatedAt = updatedAt; self.removed = removed; self.removedBy = removedBy
    }
}

public struct GExpense: Equatable, Codable {
    public var id: String, ownerId: String, title: String, amountMinor: Int64, currency: String, category: String, payerId: String, sharedWith: [String], dateMillis: Int64, updatedAt: Int64, deleted: Bool
    public init(id: String, ownerId: String, title: String, amountMinor: Int64, currency: String, category: String, payerId: String, sharedWith: [String], dateMillis: Int64, updatedAt: Int64, deleted: Bool = false) {
        self.id = id; self.ownerId = ownerId; self.title = title; self.amountMinor = amountMinor; self.currency = currency; self.category = category; self.payerId = payerId; self.sharedWith = sharedWith; self.dateMillis = dateMillis; self.updatedAt = updatedAt; self.deleted = deleted
    }
}

public struct GNotice: Equatable, Codable {
    public static let notice = "NOTICE", meet = "MEET"
    public var id: String, kind: String, text: String, lat: Double?, lon: Double?, authorId: String, atMillis: Int64, updatedAt: Int64, deleted: Bool
    public init(id: String, kind: String, text: String, lat: Double? = nil, lon: Double? = nil, authorId: String, atMillis: Int64, updatedAt: Int64, deleted: Bool = false) {
        self.id = id; self.kind = kind; self.text = text; self.lat = lat; self.lon = lon; self.authorId = authorId; self.atMillis = atMillis; self.updatedAt = updatedAt; self.deleted = deleted
    }
}

public struct GroupState: Equatable, Codable {
    public var members: [String: GMember], expenses: [String: GExpense], notices: [String: GNotice]
    public init(members: [String: GMember] = [:], expenses: [String: GExpense] = [:], notices: [String: GNotice] = [:]) { self.members = members; self.expenses = expenses; self.notices = notices }
}

public struct Invite: Equatable {
    public var groupId: String, name: String, key: String, leaderId: String, leaderName: String, maxMembers: Int
    public init(groupId: String, name: String, key: String, leaderId: String, leaderName: String, maxMembers: Int) { self.groupId = groupId; self.name = name; self.key = key; self.leaderId = leaderId; self.leaderName = leaderName; self.maxMembers = maxMembers }
}

public enum GroupInvite {
    public static func encode(_ i: Invite) -> String {
        let obj: [String: Any] = ["g": i.groupId, "n": i.name, "k": i.key, "l": i.leaderId, "ln": i.leaderName, "m": i.maxMembers]
        let data = (try? JSONSerialization.data(withJSONObject: obj, options: [.sortedKeys])) ?? Data()
        return "TMG1." + B64.urlEncode(data)
    }

    public static func decode(_ text: String) -> Invite? {
        guard let r = text.range(of: "TMG1\\.[A-Za-z0-9_-]{20,4000}", options: .regularExpression) else { return nil }
        let t = String(text[r]).dropFirst(5)
        guard let data = B64.urlDecode(String(t)), let j = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let g = j["g"] as? String, let n = j["n"] as? String, let k = j["k"] as? String, let l = j["l"] as? String, let ln = j["ln"] as? String, let m = (j["m"] as? NSNumber)?.intValue else { return nil }
        let i = Invite(groupId: g, name: GroupSanitize.text(n, 60), key: k, leaderId: l, leaderName: GroupSanitize.text(ln, 40), maxMembers: m)
        guard GroupIds.validGroup(i.groupId), GroupIds.validUser(i.leaderId), GroupIds.keyBytes(i.key) != nil, (2...GroupMeta.large).contains(i.maxMembers), !i.name.isEmpty else { return nil }
        return i
    }
}

public enum GroupSanitize {
    public static let maxAmount: Int64 = 1_000_000_000_000
    public static let maxExpenses = 20_000, maxNotices = 200
    static let year2000: Int64 = 946_684_800_000, year2100: Int64 = 4_102_444_800_000
    static func time(_ t: Int64) -> Bool { t >= year2000 && t <= year2100 }

    /// Control characters removed, trimmed, at most `max` UTF-16 units (as on Android).
    public static func text(_ s: String, _ max: Int) -> String {
        let kept = s.unicodeScalars.filter { u in !((u.value <= 0x1F) || (0x7F...0x9F).contains(u.value)) }
        var str = String(String.UnicodeScalarView(kept)).trimmingCharacters(in: .whitespacesAndNewlines)
        while str.utf16.count > max { str.unicodeScalars.removeLast() }
        return str
    }
    static func currency(_ s: String) -> String? { let u = s.uppercased(); return GroupIds.matches("[A-Z]{3}", u) ? u : nil }

    static func member(_ m: GMember) -> GMember? {
        guard GroupIds.validUser(m.userId) else { return nil }
        let name = text(m.name, 40); if name.isEmpty { return nil }
        var phone: String? = m.phone.map { text($0, 24) }
        if let p = phone, !p.unicodeScalars.contains(where: { CharacterSet.decimalDigits.contains($0) }) { phone = nil }
        let rb = m.removedBy.flatMap { GroupIds.validUser($0) ? $0 : nil }
        var out = m; out.name = name; out.family = text(m.family, 30); out.phone = phone; out.removedBy = rb; out.removed = m.removed && rb != nil
        return out
    }

    static func expense(_ e: GExpense) -> GExpense? {
        guard GroupIds.validItem(e.id), GroupIds.validUser(e.ownerId), GroupIds.ownerOfItem(e.id) == e.ownerId, GroupIds.validUser(e.payerId) else { return nil }
        guard e.amountMinor >= 1 && e.amountMinor <= maxAmount, let cur = currency(e.currency) else { return nil }
        var seen = Set<String>(); var shared: [String] = []
        for s in e.sharedWith where GroupIds.validUser(s) && seen.insert(s).inserted { shared.append(s) }
        shared = Array(shared.prefix(GroupMeta.large))
        guard !shared.isEmpty, time(e.dateMillis), e.updatedAt >= 0 else { return nil }
        let title = text(e.title, 100); if title.isEmpty { return nil }
        var out = e; out.title = title; out.currency = cur; out.category = text(e.category, 20); out.sharedWith = shared
        return out
    }

    static func notice(_ n: GNotice) -> GNotice? {
        guard GroupIds.validItem(n.id), GroupIds.validUser(n.authorId), GroupIds.ownerOfItem(n.id) == n.authorId else { return nil }
        guard n.kind == GNotice.notice || n.kind == GNotice.meet else { return nil }
        let t = text(n.text, 300); if t.isEmpty && !n.deleted { return nil }
        var out = n; out.text = t
        let ok = n.lat != nil && n.lon != nil && (-90.0...90.0).contains(n.lat!) && (-180.0...180.0).contains(n.lon!)
        if !ok { out.lat = nil; out.lon = nil }
        return out
    }
}

public struct MergeResult { public let state: GroupState; public let newMembers, newExpenses, changedExpenses, newNotices, rejected: Int }

public enum GroupMerge {
    static func sha(_ s: String) -> String { SHA256.hash(data: Data(s.utf8)).map { String(format: "%02x", $0) }.joined() }
    static let sep = "\u{01}"
    static func f6(_ d: Double?) -> String { d.map { JFormat.fixed($0, 6) } ?? "" }
    static func b(_ v: Bool) -> String { v ? "true" : "false" }

    static func tieText(_ m: GMember) -> String { [m.userId, m.name, m.family, m.phone ?? "", String(m.joinedAt), String(m.updatedAt), b(m.removed), m.removedBy ?? ""].joined(separator: sep) }
    static func tieText(_ e: GExpense) -> String { [e.id, e.ownerId, e.title, String(e.amountMinor), e.currency, e.category, e.payerId, e.sharedWith.sorted(by: kLess).joined(separator: ","), String(e.dateMillis), String(e.updatedAt), b(e.deleted)].joined(separator: sep) }
    static func tieText(_ n: GNotice) -> String { [n.id, n.kind, n.text, f6(n.lat), f6(n.lon), n.authorId, String(n.atMillis), String(n.updatedAt), b(n.deleted)].joined(separator: sep) }

    static func pick<T>(_ a: T, _ b: T, _ stamp: (T) -> Int64, _ tie: (T) -> String) -> T {
        let ta = stamp(a), tb = stamp(b)
        if ta != tb { return ta > tb ? a : b }
        return sha(tie(a)) >= sha(tie(b)) ? a : b
    }

    public static func merge(_ local: GroupState, _ incoming: GroupState, _ meta: GroupMeta) -> MergeResult {
        var rejected = 0
        var members = local.members; var newMembers = 0
        for key in incoming.members.keys.sorted(by: kLess) {
            guard let m = GroupSanitize.member(incoming.members[key]!) else { rejected += 1; continue }
            if let have = members[m.userId] {
                if have.removed { continue }
                if m.removed && m.removedBy != meta.leaderId { rejected += 1; continue }
                members[m.userId] = pick(have, m, { $0.updatedAt }, tieText)
            } else {
                if members.values.filter({ !$0.removed }).count >= meta.maxMembers && !m.removed { rejected += 1; continue }
                if m.removed && m.removedBy != meta.leaderId { rejected += 1; continue }
                members[m.userId] = m; newMembers += 1
            }
        }
        var expenses = local.expenses; var newExp = 0, changed = 0
        for key in incoming.expenses.keys.sorted(by: kLess) {
            guard let e = GroupSanitize.expense(incoming.expenses[key]!) else { rejected += 1; continue }
            if let have = expenses[e.id] {
                if have.ownerId != e.ownerId { rejected += 1 }
                else { let chosen = pick(have, e, { $0.updatedAt }, tieText); if chosen != have { expenses[e.id] = chosen; changed += 1 } }
            } else {
                if expenses.count >= GroupSanitize.maxExpenses { rejected += 1; continue }
                expenses[e.id] = e; newExp += 1
            }
        }
        var notices = local.notices; var newNot = 0
        for key in incoming.notices.keys.sorted(by: kLess) {
            guard let n = GroupSanitize.notice(incoming.notices[key]!) else { rejected += 1; continue }
            if n.authorId != meta.leaderId { rejected += 1; continue }
            if let have = notices[n.id] { notices[n.id] = pick(have, n, { $0.updatedAt }, tieText) } else { notices[n.id] = n; newNot += 1 }
        }
        let sorted = notices.values.sorted { $0.updatedAt != $1.updatedAt ? $0.updatedAt > $1.updatedAt : kLess($0.id, $1.id) }.prefix(GroupSanitize.maxNotices)
        var kept: [String: GNotice] = [:]; for n in sorted { kept[n.id] = n }
        return MergeResult(state: GroupState(members: members, expenses: expenses, notices: kept), newMembers: newMembers, newExpenses: newExp, changedExpenses: changed, newNotices: newNot, rejected: rejected)
    }
}

public enum GroupSplit {
    public struct Transfer: Equatable { public let fromKey, fromLabel, toKey, toLabel: String; public let amountMinor: Int64; public let currency: String }

    public static func unitKey(_ m: GMember?, _ userId: String) -> String {
        guard let m = m, !m.family.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return userId }
        return "F:" + m.family.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    }
    public static func unitLabel(_ m: GMember?, _ userId: String) -> String {
        guard let m = m else { return userId }
        let f = m.family.trimmingCharacters(in: .whitespacesAndNewlines)
        return f.isEmpty ? m.name : f
    }

    public static func personBalances(_ expenses: [GExpense], _ currency: String) -> [String: Int64] {
        var net: [String: Int64] = [:]
        for e in expenses.filter({ !$0.deleted && $0.currency == currency }).sorted(by: { kLess($0.id, $1.id) }) {
            var seen = Set<String>(); let people = e.sharedWith.filter { seen.insert($0).inserted }.sorted(by: kLess)
            let n = Int64(people.count); let base = e.amountMinor / n; let extra = Int(e.amountMinor % n)
            net[e.payerId, default: 0] += e.amountMinor
            for (i, p) in people.enumerated() { net[p, default: 0] -= base + (i < extra ? 1 : 0) }
        }
        return net
    }

    public static func settle(_ state: GroupState) -> [Transfer] {
        var out: [Transfer] = []
        let currencies = Set(state.expenses.values.filter { !$0.deleted }.map { $0.currency }).sorted(by: kLess)
        for cur in currencies {
            var units: [String: Int64] = [:]; var labels: [String: String] = [:]
            let balances = personBalances(Array(state.expenses.values), cur)
            for id in balances.keys.sorted(by: kLess) {
                let m = state.members[id]; let k = unitKey(m, id)
                units[k, default: 0] += balances[id]!
                if labels[k] == nil { labels[k] = unitLabel(m, id) }
            }
            let order: ((String, Int64), (String, Int64)) -> Bool = { $0.1 != $1.1 ? $0.1 > $1.1 : kLess($0.0, $1.0) }
            var debtors = units.filter { $0.value < 0 }.map { ($0.key, -$0.value) }.sorted(by: order)
            var creditors = units.filter { $0.value > 0 }.map { ($0.key, $0.value) }.sorted(by: order)
            var d = 0, c = 0
            while d < debtors.count && c < creditors.count {
                let pay = min(debtors[d].1, creditors[c].1)
                out.append(Transfer(fromKey: debtors[d].0, fromLabel: labels[debtors[d].0] ?? "", toKey: creditors[c].0, toLabel: labels[creditors[c].0] ?? "", amountMinor: pay, currency: cur))
                debtors[d].1 -= pay; creditors[c].1 -= pay
                if debtors[d].1 == 0 { d += 1 }
                if creditors[c].1 == 0 { c += 1 }
            }
        }
        return out
    }

    public static func totals(_ state: GroupState, _ userId: String, _ currency: String) -> (paid: Int64, share: Int64) {
        let paid = state.expenses.values.filter { !$0.deleted && $0.currency == currency && $0.payerId == userId }.reduce(Int64(0)) { $0 + $1.amountMinor }
        let bal = personBalances(Array(state.expenses.values), currency)[userId] ?? 0
        return (paid, paid - bal)
    }
}

// MARK: - encrypted file and packet

public enum GroupCrypto {
    static let magic = "TMG1"; static let idLen = 14, ivLen = 12; public static let maxFileBytes = 8 * 1024 * 1024

    public static func encrypt(_ plain: Data, groupId: String, key: Data) throws -> Data {
        guard groupId.utf8.count == idLen, key.count == 32 else { throw GroupError("bad group id or key") }
        let aad = Data((magic + groupId).utf8)
        let box = try AES.GCM.seal(plain, using: SymmetricKey(data: key), nonce: AES.GCM.Nonce(), authenticating: aad)
        return aad + Data(box.nonce) + box.ciphertext + box.tag
    }

    public static func peekGroup(_ blob: Data) -> String? {
        if blob.count < magic.utf8.count + idLen + ivLen + 16 || blob.count > maxFileBytes { return nil }
        let b = [UInt8](blob)
        guard String(decoding: b[0..<4], as: UTF8.self) == magic else { return nil }
        let g = String(decoding: b[4..<18], as: UTF8.self)
        return GroupIds.validGroup(g) ? g : nil
    }

    public static func decrypt(_ blob: Data, key: Data) throws -> Data {
        guard let gid = peekGroup(blob) else { throw GroupError("This is not a Travel Buddy group file.") }
        let b = [UInt8](blob); let head = 4 + idLen
        do {
            let nonce = try AES.GCM.Nonce(data: Data(b[head..<head + ivLen]))
            let box = try AES.GCM.SealedBox(nonce: nonce, ciphertext: Data(b[(head + ivLen)..<(b.count - 16)]), tag: Data(b[(b.count - 16)...]))
            return try AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: Data((magic + gid).utf8))
        } catch { throw GroupError("This file could not be opened. It may be damaged, or from a different group code.") }
    }
}

public enum GroupPacket {
    public static let version = 1
    public struct Decoded { public let groupId, senderId: String; public let sentAt: Int64; public let state: GroupState; public let skipped: Int }

    static func jnull<T>(_ v: T?) -> Any { v.map { $0 as Any } ?? NSNull() }

    public static func encode(_ meta: GroupMeta, senderId: String, state: GroupState, now: Int64) -> Data {
        let members = state.members.keys.sorted(by: kLess).map { k -> [String: Any] in let m = state.members[k]!
            return ["u": m.userId, "n": m.name, "f": m.family, "p": jnull(m.phone), "j": m.joinedAt, "t": m.updatedAt, "r": m.removed, "rb": jnull(m.removedBy)] }
        let expenses = state.expenses.keys.sorted(by: kLess).map { k -> [String: Any] in let e = state.expenses[k]!
            return ["i": e.id, "o": e.ownerId, "ti": e.title, "a": e.amountMinor, "c": e.currency, "ca": e.category, "p": e.payerId, "s": e.sharedWith, "d": e.dateMillis, "t": e.updatedAt, "x": e.deleted] }
        let notices = state.notices.keys.sorted(by: kLess).map { k -> [String: Any] in let n = state.notices[k]!
            return ["i": n.id, "k": n.kind, "tx": n.text, "la": jnull(n.lat), "lo": jnull(n.lon), "au": n.authorId, "at": n.atMillis, "t": n.updatedAt, "x": n.deleted] }
        let root: [String: Any] = ["v": version, "g": meta.groupId, "from": senderId, "at": now, "members": members, "expenses": expenses, "notices": notices]
        return (try? JSONSerialization.data(withJSONObject: root, options: [.sortedKeys])) ?? Data()
    }

    static func str(_ o: [String: Any], _ k: String) throws -> String { guard let s = o[k] as? String else { throw GroupError("x") }; return s }
    static func num(_ o: [String: Any], _ k: String) throws -> Int64 { guard let n = o[k] as? NSNumber else { throw GroupError("x") }; return n.int64Value }
    static func opt(_ o: [String: Any], _ k: String) -> String? { o[k] as? String }
    static func flag(_ o: [String: Any], _ k: String) -> Bool { (o[k] as? NSNumber)?.boolValue ?? false }
    static func optStr(_ o: [String: Any], _ k: String) throws -> String? { if o[k] == nil || o[k] is NSNull { return nil }; return try str(o, k) }
    static func optDbl(_ o: [String: Any], _ k: String) throws -> Double? { if o[k] == nil || o[k] is NSNull { return nil }; guard let n = o[k] as? NSNumber else { throw GroupError("x") }; return n.doubleValue }

    public static func decode(_ plain: Data) throws -> Decoded {
        guard let j = (try? JSONSerialization.jsonObject(with: plain)) as? [String: Any] else { throw GroupError("The file is damaged.") }
        if (j["v"] as? NSNumber)?.intValue != version { throw GroupError("This file is from a newer version of the app.") }
        guard let gid = j["g"] as? String, let from = j["from"] as? String, GroupIds.validGroup(gid), GroupIds.validUser(from) else { throw GroupError("The file is damaged.") }
        var skipped = 0
        func items<T>(_ key: String, _ cap: Int, _ f: ([String: Any]) throws -> T) -> [T] {
            guard let arr = j[key] as? [Any] else { return [] }
            var out: [T] = []
            for x in arr.prefix(cap) { guard let o = x as? [String: Any] else { skipped += 1; continue }; if let v = try? f(o) { out.append(v) } else { skipped += 1 } }
            if arr.count > cap { skipped += arr.count - cap }
            return out
        }
        let members = items("members", GroupMeta.large * 2) { o in
            GMember(userId: try str(o, "u"), name: try str(o, "n"), family: opt(o, "f") ?? "", phone: try optStr(o, "p"), joinedAt: try num(o, "j"), updatedAt: try num(o, "t"), removed: flag(o, "r"), removedBy: try optStr(o, "rb")) }
        let expenses = items("expenses", GroupSanitize.maxExpenses) { o in
            guard let s = o["s"] as? [Any] else { throw GroupError("x") }
            let shared = try s.prefix(GroupMeta.large * 2).map { (x: Any) -> String in guard let t = x as? String else { throw GroupError("x") }; return t }
            return GExpense(id: try str(o, "i"), ownerId: try str(o, "o"), title: try str(o, "ti"), amountMinor: try num(o, "a"), currency: try str(o, "c"), category: opt(o, "ca") ?? "", payerId: try str(o, "p"), sharedWith: shared, dateMillis: try num(o, "d"), updatedAt: try num(o, "t"), deleted: flag(o, "x")) }
        let notices = items("notices", GroupSanitize.maxNotices) { o in
            GNotice(id: try str(o, "i"), kind: try str(o, "k"), text: opt(o, "tx") ?? "", lat: try optDbl(o, "la"), lon: try optDbl(o, "lo"), authorId: try str(o, "au"), atMillis: try num(o, "at"), updatedAt: try num(o, "t"), deleted: flag(o, "x")) }
        var ms: [String: GMember] = [:]; members.forEach { ms[$0.userId] = $0 }
        var es: [String: GExpense] = [:]; expenses.forEach { es[$0.id] = $0 }
        var ns: [String: GNotice] = [:]; notices.forEach { ns[$0.id] = $0 }
        return Decoded(groupId: gid, senderId: from, sentAt: (j["at"] as? NSNumber)?.int64Value ?? 0, state: GroupState(members: ms, expenses: es, notices: ns), skipped: skipped)
    }
}
