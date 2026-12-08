import Foundation

/// Everything "Erase all data" clears besides the "real" data folder, in one list (the iPhone twin of Android's data/WipeList.kt), so a test can prove
/// that every settings key and Keychain item the app creates is either erased or deliberately kept.
public enum WipeList {
    /// Settings (UserDefaults) keys that hold personal data or trip choices, emptied on erase.
    public static let defaultsKeys = [
        "tm_home_cards", "tm_offline_wifi_only",                          // Home card order, Wi-Fi only
        "tm_hotel_phone", "tm_doclock_wallet", "tm_doclock_reveal",       // hotel phone, wallet lock switches
        "tm_allowance", "tm_budget",                                      // daily allowance and trip budget
        "tm_taxi_name", "tm_taxi_address",                                // the hotel name card for taxis
        "tm_home", "tm_home_country", "tm_home_zone", "tm_world",         // home currency, home country, home and world-clock zones
        "tm_mode", "tm_shortcuts", "tm_shortcuts_use", "tm_shortcut_use", // travel mode and which shortcuts you use
        "tm_chat_days",                                                   // conversation retention
        "tm_last_backup",                                                 // when the last backup was made
        "tm_pin_delay",                                                   // the PIN wait (also reset by a right PIN)
        "placeFilter",                                                    // the Places filter choices
        "tm_wayback_km",                                                  // Way back distance
        "tm_country_pick", "tm_maps_last_view", "tm_last_currency", "tm_recent_pairs",                           // the countries picked lately, where the map was left (a position)
        "tr_cam_hist",                                                // the camera translation history (holds the text that was read)
    ]
    /// Settings key prefixes erased as a group (the AI choices and counters).
    public static let defaultsPrefixes = ["ai_"]
    /// Translate settings (languages, listening and quality choices, Gemini consent) hold no personal data and stay, like Android's tm_translate and tm_speech.
    public static let keptDefaultsPrefixes = ["tr_"]

    /// Settings keys that stay on purpose. The PIN guard must survive an erase (Android keeps tm_pin), the welcome flag holds no personal data.
    public static let keptDefaults: Set<String> = ["tm_pin_failures", "tm_wipe_limit", "tm_welcome_done", "tm_decoy_ai"]

    /// Names that are files or backup-section names inside the "real" folder (erased with the folder), not UserDefaults keys.
    public static let insideRealFolder: Set<String> = ["tm_trips", "tm_tready", "tm_plan", "tm_trip", "tm_ledgers", "tm_offline", "tm_compare", "tm_compare_live", "tm_compare_unlock", "tm_packages", "tm_freeup", "tm_ekit", "tm_wayback"]

    /// Keychain services emptied on erase (document vault key, medical key). The AI keys are erased by the AI settings; the PINs stay.
    public static let keychainServices = ["com.travelbuddy.app.vault", "com.travelbuddy.app.medical"]
    /// Keychain services kept on purpose (the PIN hashes).
    public static let keptKeychainServices: Set<String> = ["com.travelbuddy.app.pin", "com.travelbuddy.app.ai"]

    /// The app folders (inside Application Support) erased on a wipe. Everything the stores write (notes, conversations, documents, receipts, photos,
    /// places, plans, trips, offline place lists, caches) lives under "real". The decoy folder holds only fake data and is kept.
    public static let folders = ["real"]
    public static let keptFolders: Set<String> = ["decoy"]

    /// Local notifications scheduled by the app (reminders, document alerts, check-in) are removed too.
    public static let removesPendingNotifications = true
}
