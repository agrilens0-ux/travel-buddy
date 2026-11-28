import Foundation
import Observation

/// The places a person has hearted, in the order they were added. Private to this phone (a small file in the private folder).
/// `knownIds` (when given) drops ids that no longer exist when the list is loaded. Same rules as Android's WishlistStore.
@Observable
final class WishlistStore {
    private(set) var ids: [String] = []
    private let url: URL?
    private let knownIds: Set<String>?

    /// `directory` nil keeps the list in memory only (tests).
    init(directory: URL? = nil, knownIds: Set<String>? = nil, initialText: String? = nil) {
        self.knownIds = knownIds
        url = directory?.appendingPathComponent("wishlist.json")
        if let d = directory { try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true) }
        let text = initialText ?? url.flatMap { try? String(contentsOf: $0, encoding: .utf8) }
        for raw in ((text.flatMap { try? JSONSerialization.jsonObject(with: Data($0.utf8)) }) as? [Any]) ?? [] {
            var id = ""
            if let s = raw as? String { id = s } else if let n = raw as? NSNumber, CFGetTypeID(n) != CFBooleanGetTypeID() { id = n.stringValue }
            id = id.trimmingCharacters(in: .whitespacesAndNewlines)
            if !id.isEmpty, knownIds?.contains(id) ?? true, !ids.contains(id) { ids.append(id) }
        }
    }

    /// One shared store per private folder, so every screen sees the same hearts.
    private static var cache: [String: WishlistStore] = [:]
    static func shared(directory: URL) -> WishlistStore {
        if let s = cache[directory.path] { return s }
        let s = WishlistStore(directory: directory); cache[directory.path] = s; return s
    }

    func list() -> [String] { ids }
    func contains(_ id: String) -> Bool { ids.contains(id) }
    var size: Int { ids.count }

    /// Returns true when the id was added now, false when it was already there or blank.
    @discardableResult
    func add(_ id: String) -> Bool {
        let k = id.trimmingCharacters(in: .whitespacesAndNewlines)
        if k.isEmpty || (knownIds.map { !$0.contains(k) } ?? false) || ids.contains(k) { return false }
        ids.append(k); save(); return true
    }

    @discardableResult
    func remove(_ id: String) -> Bool {
        let k = id.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let i = ids.firstIndex(of: k) else { return false }
        ids.remove(at: i); save(); return true
    }

    /// Adds when missing, removes when present. Returns true when the place is hearted afterwards.
    @discardableResult
    func toggle(_ id: String) -> Bool {
        let k = id.trimmingCharacters(in: .whitespacesAndNewlines)
        if contains(k) { remove(k); return false }
        return add(k)
    }

    /// The saved text (a JSON list of ids), the same shape Android keeps.
    var text: String { String(data: (try? JSONSerialization.data(withJSONObject: ids)) ?? Data("[]".utf8), encoding: .utf8) ?? "[]" }

    private func save() { if let url { try? Data(text.utf8).write(to: url, options: [.atomic, .completeFileProtection]) } }
}
