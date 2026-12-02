import Foundation

// Swift port of logic/People.kt, logic/GroupBridge.kt and the heading edit helpers of logic/Ledgers.kt.
// Proven by the cases of Android's ExpensesGroupLinkTest (see ExpensesGroupLinkTests.swift).

extension Ledgers {
    /// Personal and Business have a fixed meaning, so they cannot be renamed or deleted.
    public static func isFixed(_ name: String) -> Bool { name.lowercased() == defaultName.lowercased() || name.lowercased() == business.lowercased() }

    /// nil when `from` may be renamed to `to`; otherwise a short plain sentence saying why not.
    public static func renameProblem(_ from: String, _ to: String) -> String? {
        guard let n = clean(to) else { return "Type a name for the heading." }
        if isFixed(from) { return "\"\(from)\" is a built-in heading and keeps its name." }
        if n == from { return "That is already its name." }
        if isFixed(n) { return "\"\(n)\" is a built-in heading. To move expenses there, delete this heading and choose Personal." }
        return nil
    }

    /// The expenses that must change when heading `from` is renamed to `to`: all of them are re-filed under the new name. If `to` is another
    /// heading that already exists, the two simply become one. Returns only the expenses that change.
    public static func renamed(_ expenses: [Expense], from: String, to: String, known: [String]? = nil) -> [Expense] {
        let k = known ?? names(expenses)
        guard let target = canonical(to, known: k.filter { $0.lowercased() != from.lowercased() }) else { return [] }
        return filter(expenses, ledger: from).map { var e = $0; e.ledger = stored(target); return e }
    }

    /// What deleting heading `name` does: its expenses move to Personal (nothing is ever lost). Returns only the expenses that change.
    public static func movedToPersonal(_ expenses: [Expense], name: String) -> [Expense] {
        isFixed(name) ? [] : filter(expenses, ledger: name).map { var e = $0; e.ledger = ""; return e }
    }

    /// The list of created (still empty) headings after `from` became `to`.
    public static func renameInList(_ list: [String], from: String, to: String) -> [String] {
        guard let n = clean(to) else { return list }
        let others = list.filter { $0.lowercased() != from.lowercased() }
        // renaming onto a heading that is already listed just merges into it (its spelling stays)
        if others.contains(where: { $0.lowercased() == n.lowercased() }) { return others }
        return list.map { $0.lowercased() == from.lowercased() ? n : $0 }
    }

    public static func removeFromList(_ list: [String], name: String) -> [String] { list.filter { $0.lowercased() != name.lowercased() } }
}

/// The saved list of names used by "Paid by" and "Shared by" in Expenses. "Me" is always first. Names are matched ignoring case.
public enum People {
    public static let me = "Me"
    public static let max = 60
    public static let maxLen = 30

    /// A typed name made tidy: single spaces, no commas (commas separate people), at most `maxLen` characters. Blank gives nil.
    public static func clean(_ raw: String) -> String? {
        let single = raw.replacingOccurrences(of: ",", with: " ").replacingOccurrences(of: "[ \\t\\n\\x{0B}\\f\\r]+", with: " ", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines)
        let units = Array(single.utf16)
        let cut = units.count > maxLen ? String(decoding: units.prefix(maxLen), as: UTF16.self) : single
        let t = cut.trimmingCharacters(in: .whitespacesAndNewlines)
        return t.isEmpty ? nil : t
    }

    static func same(_ a: String, _ b: String) -> Bool { a.lowercased() == b.lowercased() }

    /// Everything to offer in the drop-downs: Me, the saved names, then any `extra` (like group members), then anyone already used in an expense.
    public static func known(_ saved: [String], expenses: [Expense] = [], extra: [String] = []) -> [String] {
        var order: [String] = [me.lowercased()]; var seen: [String: String] = [me.lowercased(): me]
        func put(_ n: String?) { if let c = clean(n ?? ""), seen[c.lowercased()] == nil { seen[c.lowercased()] = c; order.append(c.lowercased()) } }
        saved.forEach(put); extra.forEach(put)
        for e in expenses { put(e.paidBy); Splitter.names(e.participants).forEach(put) }
        return order.prefix(max).map { seen[$0]! }
    }

    /// Adds a new name to a list (no duplicates ignoring case). Returns the list unchanged for a blank name.
    public static func add(_ list: [String], _ raw: String) -> [String] {
        guard let n = clean(raw) else { return list }
        if list.contains(where: { same($0, n) }) { return list }
        return Array((list + [n]).prefix(max))
    }

    /// The spelling already in `list` for `raw` (so "raj" gives "Raj"), or the cleaned text itself.
    public static func canonical(_ raw: String, _ list: [String]) -> String? {
        guard let n = clean(raw) else { return nil }
        return list.first { same($0, n) } ?? n
    }

    /// Ticks or unticks `name` in a selection. Case-insensitive; keeps order.
    public static func toggle(_ selected: [String], _ name: String) -> [String] {
        selected.contains(where: { same($0, name) }) ? selected.filter { !same($0, name) } : selected + [name]
    }

    static func distinctNames(_ l: [String]) -> [String] { var s = Set<String>(); return l.filter { s.insert($0.lowercased()).inserted } }

    public static func parse(_ csv: String) -> [String] { distinctNames(Splitter.names(csv).compactMap { clean($0) }) }
    public static func join(_ list: [String]) -> String { list.joined(separator: ", ") }

    /// What to store in the settings: only the saved names the user added (not "Me").
    public static func encode(_ list: [String]) -> String {
        var out: [String] = []; var len = 0
        for n in distinctNames(list.compactMap { clean($0) }.filter { !same($0, me) }).prefix(max) {
            let l = n.utf16.count
            // the Kotlin builder counts the separator before it is added
            if len + l + 1 > 3900 { break }
            len += l + (out.isEmpty ? 0 : 1)
            out.append(n)
        }
        return out.joined(separator: "\n")
    }

    public static func decode(_ raw: String?) -> [String] {
        Array(distinctNames((raw ?? "").components(separatedBy: "\n").compactMap { clean($0) }.filter { !same($0, me) }).prefix(max))
    }
}

/// The link between the personal Expenses tab (people are typed names) and the Group tab (people are members with an ID).
public enum GroupBridge {
    static let meWords: Set<String> = ["me", "i", "myself"]

    /// The member a typed name means: "Me" is you, a full name (any case) matches, and a first name matches only when it is unambiguous. nil if none.
    public static func matchMember(_ name: String, members: [GMember], meId: String) -> String? {
        let n = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if n.isEmpty { return nil }
        if meWords.contains(n) { return meId }
        let live = members.filter { !$0.removed }
        let exact = live.filter { $0.name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == n }
        if exact.count == 1 { return exact[0].userId }
        if exact.count > 1 { return nil }
        let byFirst = live.filter { $0.name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased().hasPrefix(n + " ") }
        return byFirst.count == 1 ? byFirst[0].userId : nil
    }

    /// The result of turning typed names into group members. `payerId` is nil when the payer could not be matched.
    public struct Resolved: Equatable { public var payerId: String?; public var sharedIds: [String]; public var unmatched: [String] }

    /// `overrides` holds the user's own choices for names that did not match: name (lower case) to a member ID, or to nil (NSNull-like) for "leave this person out".
    public static func resolve(payerName: String, participantNames: [String], members: [GMember], meId: String, overrides: [String: String?] = [:]) -> Resolved {
        var missing: [String] = []
        func idOf(_ name: String) -> String? {
            let key = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            if let o = overrides[key] { return o }
            let m = matchMember(name, members: members, meId: meId)
            if m == nil { let t = name.trimmingCharacters(in: .whitespacesAndNewlines); if !missing.contains(t) { missing.append(t) } }
            return m
        }
        let payer = idOf(payerName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? People.me : payerName)
        var shared: [String] = []
        for n in participantNames { if let id = idOf(n), !shared.contains(id) { shared.append(id) } }
        return Resolved(payerId: payer, sharedIds: shared, unmatched: missing)
    }

    // MARK: which personal expense went to which group expense (kept in the settings)

    public struct Link: Equatable { public let expenseId: Int64; public let groupId: String; public let groupExpenseId: String
        public init(_ expenseId: Int64, _ groupId: String, _ groupExpenseId: String) { self.expenseId = expenseId; self.groupId = groupId; self.groupExpenseId = groupExpenseId } }

    static let maxChars = 3900

    public static func encode(_ list: [Link]) -> String {
        // keep the newest ones when the settings value would be too long
        var total = 0; var keep: [String] = []
        for l in list.reversed() {
            let line = "\(l.expenseId)|\(l.groupId)|\(l.groupExpenseId)"
            if total + line.utf16.count + 1 > maxChars { break }
            total += line.utf16.count + 1; keep.append(line)
        }
        return keep.reversed().joined(separator: "\n")
    }

    public static func decode(_ raw: String?) -> [Link] {
        (raw ?? "").components(separatedBy: "\n").compactMap { line in
            let p = line.components(separatedBy: "|")
            guard p.count == 3, let id = Int64(p[0]), GroupIds.validGroup(p[1]), GroupIds.validItem(p[2]) else { return nil }
            return Link(id, p[1], p[2])
        }
    }

    public static func alreadySent(_ links: [Link], expenseId: Int64, groupId: String) -> Bool { links.contains { $0.expenseId == expenseId && $0.groupId == groupId } }
    public static func forExpense(_ links: [Link], expenseId: Int64) -> [Link] { links.filter { $0.expenseId == expenseId } }
    public static func forGroup(_ links: [Link], groupId: String) -> [Link] { links.filter { $0.groupId == groupId } }
    public static func add(_ links: [Link], _ link: Link) -> [Link] { links.filter { !($0.expenseId == link.expenseId && $0.groupId == link.groupId) } + [link] }
    public static func forget(_ links: [Link], expenseId: Int64) -> [Link] { links.filter { $0.expenseId != expenseId } }
    /// A group was left or got a new code: its links no longer point anywhere.
    public static func forgetGroup(_ links: [Link], groupId: String) -> [Link] { links.filter { $0.groupId != groupId } }

    /// Fills the group form from a spoken sentence. An empty shared list means everyone; names that did not match are listed.
    public static func fromVoice(_ d: ExpenseDraft, members: [GMember], meId: String) -> Resolved {
        var r = resolve(payerName: d.paidBy, participantNames: d.people, members: members, meId: meId)
        // only "Me" in the sentence means nobody was named: leave it as "everyone"
        if !d.people.contains(where: { $0.lowercased() != People.me.lowercased() }) { r.sharedIds = [] }
        return r
    }
}
