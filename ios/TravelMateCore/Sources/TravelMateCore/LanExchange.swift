import Foundation
import Network

public struct LanError: Error, Equatable { public let message: String; public init(_ m: String) { message = m } }

/// One TCP connection, with async send and receive and a timer that cancels it if the other phone goes quiet.
final class LanConn: @unchecked Sendable {
    let c: NWConnection
    private let q = DispatchQueue(label: "tm.lan.conn")
    private var timer: DispatchWorkItem?
    private(set) var timedOut = false
    init(_ c: NWConnection) { self.c = c }

    func arm(_ seconds: Double) {
        timer?.cancel(); timedOut = false
        let w = DispatchWorkItem { [weak self] in self?.timedOut = true; self?.c.cancel() }
        timer = w; q.asyncAfter(deadline: .now() + seconds, execute: w)
    }
    func disarm() { timer?.cancel(); timer = nil }
    func cancel() { disarm(); c.cancel() }

    func start(timeout: Double) async throws {
        arm(timeout); defer { disarm() }
        try await withCheckedThrowingContinuation { (cont: CheckedContinuation<Void, Error>) in
            var done = false
            c.stateUpdateHandler = { [weak self] s in
                guard !done else { return }
                switch s {
                case .ready: done = true; cont.resume()
                case .failed, .cancelled: done = true; cont.resume(throwing: LanError(self?.timedOut == true ? "The other phone could not be reached in time." : "The other phone could not be reached."))
                case .waiting: break
                default: break
                }
            }
            c.start(queue: q)
        }
    }

    func send(_ d: Data) async throws {
        try await withCheckedThrowingContinuation { (cont: CheckedContinuation<Void, Error>) in
            c.send(content: d, completion: .contentProcessed { e in if e != nil { cont.resume(throwing: LanError("The connection to the other phone failed.")) } else { cont.resume() } })
        }
    }

    /// Up to `max` bytes; nil when the other side has closed.
    func receive(max: Int) async throws -> Data? {
        try await withCheckedThrowingContinuation { (cont: CheckedContinuation<Data?, Error>) in
            c.receive(minimumIncompleteLength: 1, maximumLength: max) { [weak self] data, _, complete, error in
                if error != nil { cont.resume(throwing: LanError(self?.timedOut == true ? "The other phone took too long." : "The connection to the other phone failed.")) }
                else if let d = data, !d.isEmpty { cont.resume(returning: d) }
                else if complete { cont.resume(returning: nil) }
                else { cont.resume(returning: Data()) }
            }
        }
    }

    func receiveExact(_ n: Int) async throws -> Data {
        var out = Data()
        while out.count < n {
            guard let d = try await receive(max: n - out.count) else { throw LanError("The other phone stopped in the middle of sending.") }
            out += d
        }
        return out
    }
}

/// One exchange over TCP, as described in docs/LAN_SYNC.md. The one who connects calls `ask`; the one who accepts is a `LanServer`.
public enum LanExchange {
    /// Reads exactly one frame. Returns nil if the other side closed before sending anything. Throws `LanError` for anything wrong.
    static func readFrame(_ conn: LanConn, readSeconds: Double) async throws -> Data? {
        conn.arm(readSeconds); defer { conn.disarm() }
        var head = Data()
        while head.count < 4 { guard let d = try await conn.receive(max: 4 - head.count) else { if head.isEmpty { return nil }; throw LanError("The other phone stopped in the middle of sending.") }; head += d }
        if case .bad = GroupLan.parse(head) { throw LanError("That was not a Travel Buddy Wi-Fi message.") }
        head += try await conn.receiveExact(GroupLan.header - 4)
        switch GroupLan.parse(head) {
        case .bad: throw LanError("That message had a bad size.")
        case .frame: throw LanError("That message was incomplete.")
        case .needMore(let missing): guard let m = missing else { throw LanError("That message was incomplete.") }; return try await conn.receiveExact(m)
        }
    }

    /// The side that connects: sends `mine` and returns the other phone's answer, or nil if it answered nothing (it is not in this group).
    public static func ask(to endpoint: NWEndpoint, mine: Data, connectSeconds: Double = Double(GroupLan.connectMs) / 1000, readSeconds: Double = Double(GroupLan.readMs) / 1000) async throws -> Data? {
        let conn = LanConn(NWConnection(to: endpoint, using: .tcp)); defer { conn.cancel() }
        try await conn.start(timeout: connectSeconds)
        try await conn.send(try GroupLan.frame(mine))
        return try await readFrame(conn, readSeconds: readSeconds)
    }

    public static func ask(host: String, port: UInt16, mine: Data, connectSeconds: Double = Double(GroupLan.connectMs) / 1000, readSeconds: Double = Double(GroupLan.readMs) / 1000) async throws -> Data? {
        try await ask(to: .hostPort(host: NWEndpoint.Host(host), port: NWEndpoint.Port(rawValue: port)!), mine: mine, connectSeconds: connectSeconds, readSeconds: readSeconds)
    }

    /// The side that accepts: reads one frame and gives it to `handler`. The handler returns the answer, or nil to say nothing at all (a stranger or
    /// a file that does not open learns nothing, not even a refusal).
    static func answer(_ conn: LanConn, readSeconds: Double, handler: @Sendable (Data) async -> Data?) async {
        defer { conn.cancel() }
        do { try await conn.start(timeout: readSeconds) } catch { return }
        guard let frame = (try? await readFrame(conn, readSeconds: readSeconds)) ?? nil else { return }
        guard let reply = await handler(frame), let out = try? GroupLan.frame(reply) else { return }
        try? await conn.send(out)
    }
}

/// Listens for friends. Optionally announces itself over Bonjour so friends' phones (Android or iPhone) can find it.
public final class LanServer: @unchecked Sendable {
    private let listener: NWListener
    private let q = DispatchQueue(label: "tm.lan.server")
    private let handler: @Sendable (Data) async -> Data?
    private let readSeconds: Double
    public private(set) var port: UInt16 = 0

    public init(readSeconds: Double = Double(GroupLan.readMs) / 1000, announce: (name: String, txt: [String: String])? = nil, handler: @escaping @Sendable (Data) async -> Data?) throws {
        listener = try NWListener(using: .tcp)
        self.handler = handler; self.readSeconds = readSeconds
        if let a = announce { listener.service = NWListener.Service(name: a.name, type: GroupLan.serviceType, domain: nil, txtRecord: NWTXTRecord(a.txt)) }
        listener.newConnectionHandler = { [handler, readSeconds] c in Task { await LanExchange.answer(LanConn(c), readSeconds: readSeconds, handler: handler) } }
    }

    /// Starts listening and returns the port it got.
    public func start() async throws -> UInt16 {
        try await withCheckedThrowingContinuation { (cont: CheckedContinuation<UInt16, Error>) in
            var done = false
            listener.stateUpdateHandler = { [weak self] s in
                guard !done, let self else { return }
                switch s {
                case .ready: done = true; self.port = self.listener.port?.rawValue ?? 0; cont.resume(returning: self.port)
                case .failed(let e): done = true; cont.resume(throwing: LanError("Could not listen on this network: \(e)"))
                default: break
                }
            }
            listener.start(queue: q)
        }
    }

    public func stop() { listener.cancel() }
}
