package com.travelmate.app.data

/**
 * Everything "erase all data" (AppDb.wipeReal) clears besides the database itself. One list, so a test can prove that every
 * settings file and private folder the app creates is either erased here or deliberately kept (see [keptPrefs] and [keptFiles]).
 */
internal object WipeList {
    /** Settings files that can hold personal data (trip details, names, places, phrases, plans) and are emptied on wipe. */
    val prefs = listOf(
        "tm_trip", "tm_intel", "tm_backup", "tm_nearby", "tm_weather", "tm_route", "tm_routes", "tm_checkin", "tm_lostphone", "tm_ledgers", "tm_country_pick", "tm_trips",
        "tm_liveshare", "tm_childcard",         // your child's name and your phone for the lost-child card
                             // the end time of "Keep my trail"
        "tm_tready", "tm_plan", "tm_offline", "tm_packages", "tm_freeup", "tm_wayback",
        "tm_ekit",                          // emergency kit: lock-screen card copy, last known position
        "tm_people", "tm_gxlinks",          // saved names of travelling companions, links between personal and group expenses
        "tm_place_notes",                   // your own notes on places
        "tm_rates",                         // home currency, favourite pairs, cached rates
        "tm_prefs",                         // saved and own phrases, conversation retention
        "tm_expiry",                        // which document-expiry alerts were already shown (holds document ids)
        "destination_wishlist", "destination_filter",   // saved destinations
        "tm_shortcut_use",                  // which shortcuts you use most
        "tm_compare",                       // the last 5 flight and hotel searches
        "tm_compare_live",                  // live price comparison: consent, mobile data choice, switched-off sources
        "tm_compare_unlock",                // one-time unlocks of travel sites: their own cookies (never in the backup, erased here)
        "tm_ledgers_decoy", "tm_people_decoy", "tm_gxlinks_decoy",   // the decoy mode's own headings, names and links (fake data, erased too)
    )

    /** Settings files that stay on purpose. tm_pin: the lock must survive a wipe. tm_keys: handled by DbKey.forget. tm_ai: AiSettings.wipe. The rest hold no personal data. */
    val keptPrefs = setOf(
        "tm_pin", "tm_look" /* dark, light or follow the phone: a look setting, no personal data */, "tm_widget" /* whether the Next plan widget may show details: a setting, no personal data */, "tm_lock" /* how long before the app re-locks: a lock setting, no personal data */, "tm_keys", "tm_ai", "tm_doclock", "tm_welcome", "tm_diag", "tm_speech", "tm_translate", "tm_pairs", "camera_translate", "tm_back", "tm_debug",
        "tm_compare_polite",        // when each travel site was last requested or refused: kept on purpose so a wipe never resets the politeness limits
    )

    /** Files and folders in the app's private files folder that are deleted on wipe. */
    val files = listOf("conversations.json", "notes.json", "trip_plans.json", "last_crash.txt", "compare_live",
        // where you stayed: the saved map areas (names, boxes and their tiles live in ONE database, so they go together) and the places found around them
        "area_places", "mbgl-offline.db", "mbgl-offline.db-journal", "mbgl-offline.db-wal", "mbgl-offline.db-shm")      // compare_live: the last live price results (routes and dates)

    /** Folders in files/ erased by their own store (snapshots, receipts, docs, trips, pickup) or kept on purpose (downloaded language, speech and map data). */
    val keptFiles = setOf("snapshots", "receipts", "docs", "docs_decoy", "trips", "pickup", "vosk", "whisper", "whisper-engine")
}
