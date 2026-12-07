import Foundation

// Backup settings added with Money, Home round 2 and the Offline Center. Same files and keys as Android's BackupSettings:
//   tm_ledgers: budgets (text lines `heading TAB currency TAB amount`; names and last are handled in BackupFile.swift)
//   tm_trip:    home_cards (card keys in order, a leading "-" = hidden)
//   tm_offline: wifi_only (true/false)
extension BackupFile {
    public static let offlineSettingsFile = "tm_offline"

    private func settingsPart(_ file: String) -> [String: Any]? { (passthrough["settings"] as? [String: Any])?[file] as? [String: Any] }

    private mutating func putSetting(_ file: String, _ key: String, _ value: Any?) {
        var settings = (passthrough["settings"] as? [String: Any]) ?? [:]
        var part = (settings[file] as? [String: Any]) ?? [:]
        if let v = value { part[key] = v } else { part.removeValue(forKey: key) }
        if part.isEmpty { settings.removeValue(forKey: file) } else { settings[file] = part }
        if settings.isEmpty { passthrough.removeValue(forKey: "settings") } else { passthrough["settings"] = settings }
    }

    /// The budgets text of this backup (text up to 4000 characters, else ignored).
    public func ledgerBudgets() -> String? { (settingsPart(Self.ledgerSettingsFile)?["budgets"] as? String).flatMap { $0.count <= 4000 ? $0 : nil } }
    public mutating func setLedgerBudgets(_ text: String?) { putSetting(Self.ledgerSettingsFile, "budgets", text?.isEmpty == false ? text : nil) }

    /// The saved Home card order and visibility text.
    public func homeCards() -> String? { (settingsPart(Self.tripSettingsFile)?["home_cards"] as? String).flatMap { $0.count <= 4000 ? $0 : nil } }
    public mutating func setHomeCards(_ text: String?) { putSetting(Self.tripSettingsFile, "home_cards", text?.isEmpty == false ? text : nil) }

    /// The Wi-Fi only choice of the Offline Center (a real true/false, like Android; a wrong type is refused).
    public func offlineWifiOnly() -> Bool? {
        if let n = settingsPart(Self.offlineSettingsFile)?["wifi_only"] as? NSNumber, CFGetTypeID(n) == CFBooleanGetTypeID() { return n.boolValue }
        return nil
    }
    public mutating func setOfflineWifiOnly(_ v: Bool?) { putSetting(Self.offlineSettingsFile, "wifi_only", v) }

    /// The Way back distance (tm_wayback "km": 0, 2, 5, 10 or 30; any other value is refused).
    public static let wayBackFile = "tm_wayback"
    public func wayBackKm() -> Int? {
        if let n = settingsPart(Self.wayBackFile)?["km"] as? NSNumber, CFGetTypeID(n) != CFBooleanGetTypeID(), WayBack.valid(n.intValue) { return n.intValue }
        return nil
    }
    public mutating func setWayBackKm(_ v: Int?) { putSetting(Self.wayBackFile, "km", v) }
}
