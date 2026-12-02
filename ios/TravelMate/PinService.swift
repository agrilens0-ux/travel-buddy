import Foundation
import Security
import TravelMateCore

/// Where secrets are kept. The iPhone Keychain in the app; a plain dictionary in tests.
protocol SecretStore: AnyObject {
    func get(_ account: String) -> Data?
    @discardableResult func set(_ account: String, _ value: Data) -> Bool
    func remove(_ account: String)
}

final class KeychainSecretStore: SecretStore {
    private let service: String
    init(service: String = "com.travelbuddy.app.pin") { self.service = service }
    private func query(_ account: String) -> [String: Any] { [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: account] }
    func get(_ account: String) -> Data? {
        var q = query(account); q[kSecReturnData as String] = true
        var out: CFTypeRef?; return SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess ? out as? Data : nil
    }
    @discardableResult func set(_ account: String, _ value: Data) -> Bool {
        remove(account)
        var q = query(account); q[kSecValueData as String] = value; q[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        return SecItemAdd(q as CFDictionary, nil) == errSecSuccess
    }
    func remove(_ account: String) { SecItemDelete(query(account) as CFDictionary) }
}

final class MemorySecretStore: SecretStore {
    private var d: [String: Data] = [:]
    func get(_ a: String) -> Data? { d[a] }
    @discardableResult func set(_ a: String, _ v: Data) -> Bool { d[a] = v; return true }
    func remove(_ a: String) { d[a] = nil }
}

/// Two PINs: the real one opens your data; the duress PIN opens a harmless empty decoy instead. Only salted hashes are stored.
final class PinService {
    private let store: SecretStore
    private let defaults: UserDefaults

    init(store: SecretStore = KeychainSecretStore(), defaults: UserDefaults = .standard) { self.store = store; self.defaults = defaults }

    var hasMain: Bool { store.get("main.hash") != nil }
    var hasDuress: Bool { store.get("duress.hash") != nil }

    private func save(_ prefix: String, _ pin: String) {
        let salt = PinLogic.newSalt()
        store.set("\(prefix).salt", salt); store.set("\(prefix).hash", PinLogic.hash(pin, salt: salt))
    }
    private func matches(_ prefix: String, _ pin: String) -> Bool {
        guard let s = store.get("\(prefix).salt"), let h = store.get("\(prefix).hash") else { return false }
        return PinLogic.matches(pin, salt: s, expected: h)
    }

    @discardableResult func setMain(_ pin: String) -> Bool {
        guard PinLogic.isValid(pin) else { return false }
        if hasDuress && matches("duress", pin) { return false }          // the two PINs must differ
        save("main", pin); return true
    }
    @discardableResult func setDuress(_ pin: String) -> Bool {
        guard PinLogic.isValid(pin), hasMain, !matches("main", pin) else { return false }
        save("duress", pin); return true
    }
    /// Removing the main PIN also removes the duress PIN.
    func removeMain() { for k in ["main.salt", "main.hash", "duress.salt", "duress.hash"] { store.remove(k) }; defaults.removeObject(forKey: "tm_wipe_limit"); defaults.removeObject(forKey: "tm_pin_failures"); defaults.removeObject(forKey: "tm_pin_delay") }
    func removeDuress() { store.remove("duress.salt"); store.remove("duress.hash") }

    func check(_ pin: String) -> PinResult {
        let main = matches("main", pin); let duress = matches("duress", pin)       // both always computed, so timing does not reveal which exists
        return main ? .main : duress ? .duress : .wrong
    }

    /// 0 = never erase. Otherwise real data is erased after this many wrong PINs in a row.
    var wipeLimit: Int { get { defaults.integer(forKey: "tm_wipe_limit") } set { defaults.set(newValue, forKey: "tm_wipe_limit") } }
    var failures: Int { defaults.integer(forKey: "tm_pin_failures") }
    /// True when the limit was reached and real data must now be erased.
    func recordFailure() -> Bool { defaults.set(failures + 1, forKey: "tm_pin_failures"); return wipeLimit > 0 && failures >= wipeLimit }
    func resetFailures() { defaults.set(0, forKey: "tm_pin_failures"); defaults.removeObject(forKey: "tm_pin_delay") }

    // MARK: wrong-try delay (Android security/PinDelay.kt): after 5 wrong tries in a row, wait 30 s, 1, 5, 15, then 30 min; kept across restarts
    static func wallNowMs() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
    /// Milliseconds since boot, including the time the phone slept; goes back to a small number after a restart.
    static func elapsedNowMs() -> Int64 { Int64(clock_gettime_nsec_np(CLOCK_MONOTONIC) / 1_000_000) }

    var delayState: PinDelay.State {
        get { (defaults.data(forKey: "tm_pin_delay").flatMap { try? JSONDecoder().decode(PinDelay.State.self, from: $0) }) ?? PinDelay.State() }
        set { if let d = try? JSONEncoder().encode(newValue) { defaults.set(d, forKey: "tm_pin_delay") } }
    }
    /// Milliseconds the lock screen must still wait before it takes another try (0 = open).
    func delayRemainingMs(wall: Int64 = PinService.wallNowMs(), elapsed: Int64 = PinService.elapsedNowMs()) -> Int64 { PinDelay.remainingMs(delayState, wallNow: wall, elapsedNow: elapsed) }
    func noteWrongForDelay(wall: Int64 = PinService.wallNowMs(), elapsed: Int64 = PinService.elapsedNowMs()) { delayState = PinDelay.afterWrong(delayState, wallNow: wall, elapsedNow: elapsed) }
}
