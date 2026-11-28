package com.travelmate.app.logic

data class EmergencyNumber(val label: String, val number: String)

/**
 * Offline emergency numbers. Numbers can change, so the screen always tells the user to confirm
 * locally. Only numbers that are well established are listed; unknown countries fall back to 112,
 * which is routed to the local emergency service on most mobile networks worldwide.
 */
object EmergencyData {
    private val universal = EmergencyNumber("General emergency (works on most mobile networks)", "112")

    private fun e(vararg p: Pair<String, String>) = p.map { EmergencyNumber(it.first, it.second) }

    private val eu112 = e("General emergency" to "112")

    private val byCountry: Map<String, List<EmergencyNumber>> = mapOf(
        "us" to e("Police / Ambulance / Fire" to "911"), "ca" to e("Police / Ambulance / Fire" to "911"),
        "mx" to e("Emergency" to "911"), "ph" to e("Emergency" to "911"),
        "gb" to e("Police / Ambulance / Fire" to "999", "Also works" to "112"),
        "ie" to e("Police / Ambulance / Fire" to "112", "Also works" to "999"),
        "au" to e("Police / Ambulance / Fire" to "000", "From a mobile" to "112"),
        "nz" to e("Police / Ambulance / Fire" to "111"),
        "in" to e("Emergency (all services)" to "112", "Police" to "100", "Fire" to "101", "Ambulance" to "102", "Ambulance (most states)" to "108"),
        "vn" to e("Police" to "113", "Fire" to "114", "Ambulance" to "115"),
        "th" to e("Police" to "191", "Ambulance / Medical" to "1669", "Fire" to "199", "Tourist police" to "1155"),
        "id" to e("Emergency" to "112", "Police" to "110"),
        "my" to e("Police / Ambulance / Fire" to "999", "From a mobile" to "112"),
        "sg" to e("Police" to "999", "Ambulance / Fire" to "995"),
        "jp" to e("Police" to "110", "Ambulance / Fire" to "119"),
        "kr" to e("Police" to "112", "Ambulance / Fire" to "119"),
        "cn" to e("Police" to "110", "Ambulance" to "120", "Fire" to "119"),
        "hk" to e("Police / Ambulance / Fire" to "999"),
        "tw" to e("Police" to "110", "Ambulance / Fire" to "119"),
        "ae" to e("Police" to "999", "Ambulance" to "998", "Fire" to "997"),
        "sa" to e("Emergency" to "911", "Police" to "999", "Ambulance" to "997", "Fire" to "998"),
        "qa" to e("Police / Ambulance / Fire" to "999"), "kw" to e("Emergency" to "112"),
        "il" to e("Police" to "100", "Ambulance" to "101", "Fire" to "102"),
        "tr" to e("Emergency" to "112"), "ua" to e("Emergency" to "112"),
        "ru" to e("Emergency" to "112", "Police" to "102", "Ambulance" to "103", "Fire" to "101"),
        "fr" to e("Emergency" to "112", "Police" to "17", "Ambulance" to "15", "Fire" to "18"),
        "de" to e("Fire / Ambulance" to "112", "Police" to "110"),
        "ch" to e("Police" to "117", "Fire" to "118", "Ambulance" to "144", "Also works" to "112"),
        "no" to e("Police" to "112", "Fire" to "110", "Ambulance" to "113"),
        "br" to e("Police" to "190", "Ambulance" to "192", "Fire" to "193"),
        "cl" to e("Police" to "133", "Ambulance" to "131", "Fire" to "132"),
        "co" to e("Emergency" to "123"), "ar" to e("Emergency" to "911"),
        "za" to e("Police" to "10111", "Ambulance" to "10177", "From a mobile" to "112"),
        "ke" to e("Police / Ambulance / Fire" to "999", "Also works" to "112"),
        "ng" to e("Emergency" to "112"), "tz" to e("Emergency" to "112"),
        "pk" to e("Police" to "15", "Rescue" to "1122"), "bd" to e("Police / Ambulance / Fire" to "999"),
        "lk" to e("Police" to "119", "Ambulance" to "1990"),
        // European Union: 112 works everywhere
        "es" to eu112, "it" to eu112, "nl" to eu112, "be" to eu112, "at" to eu112, "pl" to eu112,
        "cz" to eu112, "hu" to eu112, "ro" to eu112, "gr" to eu112, "se" to eu112, "dk" to eu112,
        "fi" to eu112, "pt" to eu112,
    )

    fun forCountry(iso: String?): List<EmergencyNumber> =
        byCountry[iso?.trim()?.lowercase().orEmpty()] ?: listOf(universal)

    fun isKnown(iso: String?) = byCountry.containsKey(iso?.trim()?.lowercase().orEmpty())

    /** Short phrases for the help card, translated on the phone into the local language. */
    val helpPhrases = listOf(
        "I need help.",
        "I need a doctor.",
        "Please call an ambulance.",
        "Please call the police.",
        "I am lost. Please help me get to a safe place.",
        "I have lost my passport.",
        "I am allergic to certain medicine. Please take me to a hospital.",
    )
}
