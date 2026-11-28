import Foundation
import CryptoKit

/// Simple authenticated encryption for local files (document photos, saved data): AES-256-GCM, nonce + ciphertext + tag in one blob.
public enum CryptoBox {
    public static func newKey() -> Data { SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) } }

    public static func seal(_ plain: Data, key: Data) throws -> Data {
        guard key.count == 32 else { throw GroupError("bad key") }
        guard let c = try AES.GCM.seal(plain, using: SymmetricKey(data: key)).combined else { throw GroupError("seal failed") }
        return c
    }

    public static func open(_ blob: Data, key: Data) throws -> Data {
        guard key.count == 32 else { throw GroupError("bad key") }
        do { return try AES.GCM.open(AES.GCM.SealedBox(combined: blob), using: SymmetricKey(data: key)) }
        catch { throw GroupError("This could not be opened. The key is wrong or the file is damaged.") }
    }
}
