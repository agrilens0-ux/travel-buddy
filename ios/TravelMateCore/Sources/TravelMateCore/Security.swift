import Foundation
import CryptoKit
import CommonCrypto

/// PBKDF2-HMAC-SHA256 (what Android uses for PINs and backups).
enum PBKDF2 {
    static func derive(password: String, salt: Data, iterations: Int, length: Int = 32) -> Data {
        let pw = Array(password.utf8)
        var out = [UInt8](repeating: 0, count: length)
        let status = salt.withUnsafeBytes { s in
            pw.withUnsafeBufferPointer { p in
                CCKeyDerivationPBKDF(CCPBKDFAlgorithm(kCCPBKDF2), UnsafeRawPointer(p.baseAddress).map { $0.assumingMemoryBound(to: CChar.self) }, pw.count,
                                     s.bindMemory(to: UInt8.self).baseAddress, salt.count, CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256), UInt32(iterations), &out, length)
            }
        }
        precondition(status == kCCSuccess)
        return Data(out)
    }
}

/// PIN rules. Only salted hashes are stored, never the PINs. Same maths as Android's PinLogic, proven by docs/ios/security-vectors.json.
public enum PinLogic {
    public static let iterations = 120_000
    public static func isValid(_ pin: String) -> Bool {
        let n = pin.unicodeScalars.count
        return (4...12).contains(n) && pin.unicodeScalars.allSatisfy { $0.properties.generalCategory == .decimalNumber }
    }
    public static func newSalt() -> Data { Data((0..<16).map { _ in UInt8.random(in: 0...255) }) }
    public static func hash(_ pin: String, salt: Data) -> Data { PBKDF2.derive(password: pin, salt: salt, iterations: iterations) }
    public static func matches(_ pin: String, salt: Data, expected: Data) -> Bool {
        let h = hash(pin, salt: salt)
        guard h.count == expected.count else { return false }
        var diff: UInt8 = 0; for (a, b) in zip(h, expected) { diff |= a ^ b }     // takes the same time wherever they differ
        return diff == 0
    }
}

public enum PinResult { case main, duress, wrong }

/// When the app re-locks after you leave it: 30 seconds normally, 5 minutes after handing you to the camera, a picker or another app.
public enum LockGrace {
    public static let normalMs: Int64 = 30_000, externalMs: Int64 = 5 * 60_000
    public static func shouldLock(awayMs: Int64, externalActive: Bool) -> Bool { awayMs > (externalActive ? externalMs : normalMs) }
}

public struct BackupError: Error, Equatable { public let message: String; public init(_ m: String) { message = m } }

/// Password-protected backup file, same bytes as Android: "TMB1" + salt(16) + IV(12) + AES-256-GCM(ciphertext+tag), key = PBKDF2-SHA256(210,000 rounds), AAD = "TMB1".
public enum BackupCrypto {
    static let magic = Data("TMB1".utf8); static let saltLen = 16, ivLen = 12, iterations = 210_000
    public static let minPassword = 8

    public static func encrypt(_ plain: Data, password: String) throws -> Data {
        let salt = Data((0..<saltLen).map { _ in UInt8.random(in: 0...255) })
        let key = SymmetricKey(data: PBKDF2.derive(password: password, salt: salt, iterations: iterations))
        let box = try AES.GCM.seal(plain, using: key, nonce: AES.GCM.Nonce(), authenticating: magic)
        return magic + salt + Data(box.nonce) + box.ciphertext + box.tag
    }

    public static func decrypt(_ blob: Data, password: String) throws -> Data {
        let b = [UInt8](blob)
        guard b.count >= 4 + saltLen + ivLen + 16, Array(b[0..<4]) == [UInt8](magic) else { throw BackupError("This is not a Travel Buddy backup file.") }
        let salt = Data(b[4..<(4 + saltLen)])
        do {
            let key = SymmetricKey(data: PBKDF2.derive(password: password, salt: salt, iterations: iterations))
            let nonce = try AES.GCM.Nonce(data: Data(b[(4 + saltLen)..<(4 + saltLen + ivLen)]))
            let box = try AES.GCM.SealedBox(nonce: nonce, ciphertext: Data(b[(4 + saltLen + ivLen)..<(b.count - 16)]), tag: Data(b[(b.count - 16)...]))
            return try AES.GCM.open(box, using: key, authenticating: magic)
        } catch { throw BackupError("Wrong password, or the file is damaged.") }
    }
}
