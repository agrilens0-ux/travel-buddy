import Foundation
import CryptoKit

/// "Sync on Wi-Fi": the rules both phones follow (docs/LAN_SYNC.md). Port of GroupLan.kt, proven by docs/ios/lan-vectors.json.
public enum GroupLan {
    public static let serviceType = "_travelmate._tcp"
    public static let version = "1"
    public static let sessionMs: Int64 = 5 * 60_000, againAfterMs: Int64 = 60_000
    public static let connectMs = 10_000, readMs = 15_000
    public static let maxTags = 20
    static let magic: [UInt8] = [0x54, 0x4D, 0x4C, 0x31]                    // "TML1"
    public static let header = 8
    public static var maxFrame: Int { GroupCrypto.maxFileBytes }

    /// The same short tag as Sync nearby: the first four bytes of the group ID's SHA-256, as hex.
    public static func tag(_ groupId: String) -> String { SHA256.hash(data: Data(groupId.utf8)).prefix(4).map { String(format: "%02x", $0) }.joined() }

    // MARK: frames
    /// Wraps a payload in a frame. A payload must not be empty or bigger than `maxFrame`.
    public static func frame(_ payload: Data) throws -> Data {
        guard !payload.isEmpty, payload.count <= maxFrame else { throw GroupError("bad payload size") }
        let n = UInt32(payload.count)
        return Data(magic) + Data([UInt8(n >> 24 & 0xFF), UInt8(n >> 16 & 0xFF), UInt8(n >> 8 & 0xFF), UInt8(n & 0xFF)]) + payload
    }

    public enum Parsed: Equatable { case needMore(missing: Int?), frame(payload: Data, consumed: Int), bad(String) }

    /// Looks at the start of what has been received so far. A wrong beginning or a size that is zero or too big is bad at once.
    public static func parse(_ buf: Data) -> Parsed {
        let b = [UInt8](buf)
        for i in 0..<min(b.count, 4) where b[i] != magic[i] { return .bad("not a Travel Buddy Wi-Fi message") }
        if b.count < header { return .needMore(missing: nil) }
        let n = Int(Int32(bitPattern: UInt32(b[4]) << 24 | UInt32(b[5]) << 16 | UInt32(b[6]) << 8 | UInt32(b[7])))
        if n <= 0 || n > maxFrame { return .bad("bad size") }
        if b.count < header + n { return .needMore(missing: header + n - b.count) }
        return .frame(payload: Data(b[header..<(header + n)]), consumed: header + n)
    }

    // MARK: announcements
    public struct Peer: Equatable { public let tags: [String]; public let userId: String }

    /// What a phone announces for the groups it is syncing now.
    public static func txt(groupIds: [String], userId: String) -> [String: String] {
        var seen = Set<String>(); var tags: [String] = []
        for g in groupIds { let t = tag(g); if seen.insert(t).inserted { tags.append(t) } }
        return ["v": version, "t": tags.prefix(maxTags).joined(separator: ","), "u": userId]
    }

    /// Reads what another phone announced. Anything wrong with it (another version, bad ID, bad tags) means it is ignored.
    public static func parseTxt(_ m: [String: String]) -> Peer? {
        guard m["v"] == version, let u = m["u"], GroupIds.validUser(u), let t = m["t"] else { return nil }
        let tags = t.components(separatedBy: ",")
        if tags.isEmpty || tags.count > maxTags || tags.contains(where: { !GroupIds.matches("[0-9a-f]{8}", $0) }) { return nil }
        return Peer(tags: tags, userId: u)
    }

    /// Which of my groups the other phone is also in (by tag), in the order given.
    public static func shared(_ myGroupIds: [String], _ peer: Peer) -> [String] { myGroupIds.filter { peer.tags.contains(tag($0)) } }

    /// Of any two phones exactly one connects (the one with the smaller ID).
    public static func shouldInitiate(me: String, other: String) -> Bool { kLess(me, other) }

    public static func explain(_ reason: String) -> String {
        switch reason {
        case "no-wifi": return "This phone is not on Wi-Fi. Join the same Wi-Fi as your friends, or ask one of them to switch on a hotspot and join it."
        case "isolated": return "No friends were found. Some hotel and airport Wi-Fi stops phones from seeing each other. Ask one friend to share a hotspot and join it."
        case "permission": return "Allow Travel Buddy to find devices on the local network, then try again."
        default: return "Sync on Wi-Fi could not start. Check that Wi-Fi is on, then try again."
        }
    }
}
