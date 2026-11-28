package com.travelmate.app.lang

import java.util.Locale

/** Pure logic (no Android): which language packs make sense for a country. */
object LangData {
    /** Home language. Its model is always present on the device, so we never download or delete it. */
    const val BASE = "en"

    /** ISO country code (lowercase) -> language codes people there actually speak, most common first. */
    private val byCountry: Map<String, List<String>> = mapOf(
        "in" to listOf("hi", "bn", "ta", "te", "mr", "gu", "kn", "ur"),
        "vn" to listOf("vi"), "th" to listOf("th"), "id" to listOf("id"), "my" to listOf("ms"),
        "sg" to listOf("zh", "ms", "ta"), "ph" to listOf("tl"),
        "jp" to listOf("ja"), "kr" to listOf("ko"), "cn" to listOf("zh"), "tw" to listOf("zh"), "hk" to listOf("zh"),
        "fr" to listOf("fr"), "de" to listOf("de"), "at" to listOf("de"), "ch" to listOf("de", "fr", "it"),
        "es" to listOf("es"), "mx" to listOf("es"), "ar" to listOf("es"), "co" to listOf("es"), "cl" to listOf("es"),
        "pe" to listOf("es"), "pt" to listOf("pt"), "br" to listOf("pt"), "it" to listOf("it"),
        "nl" to listOf("nl"), "be" to listOf("nl", "fr"), "pl" to listOf("pl"), "cz" to listOf("cs"),
        "hu" to listOf("hu"), "ro" to listOf("ro"), "gr" to listOf("el"), "tr" to listOf("tr"),
        "ru" to listOf("ru"), "ua" to listOf("uk"), "se" to listOf("sv"), "dk" to listOf("da"),
        "no" to listOf("no"), "fi" to listOf("fi"),
        "ae" to listOf("ar"), "sa" to listOf("ar"), "eg" to listOf("ar"), "qa" to listOf("ar"), "kw" to listOf("ar"),
        "ma" to listOf("ar", "fr"), "jo" to listOf("ar"), "il" to listOf("he"), "ir" to listOf("fa"),
        "pk" to listOf("ur"), "bd" to listOf("bn"), "lk" to listOf("ta"),
        "ke" to listOf("sw"), "tz" to listOf("sw"), "za" to listOf("af"),
    )

    /** Countries where English already works, so no pack is suggested. */
    private val englishSpeaking = setOf("us", "gb", "ie", "au", "nz", "ca", "ng", "gh")

    fun suggest(countryIso: String?): List<String> {
        val c = countryIso?.trim()?.lowercase().orEmpty()
        if (c.isEmpty() || c in englishSpeaking) return emptyList()
        return byCountry[c].orEmpty()
    }

    /** Fixed English names, so the same code reads the same on every phone and every Android version (Android and iPhone share this list). */
    private val names = mapOf(
        "hi" to "Hindi", "bn" to "Bangla", "ta" to "Tamil", "te" to "Telugu", "mr" to "Marathi", "gu" to "Gujarati", "kn" to "Kannada", "ur" to "Urdu", "vi" to "Vietnamese",
        "th" to "Thai", "id" to "Indonesian", "ms" to "Malay", "zh" to "Chinese", "tl" to "Tagalog", "ja" to "Japanese", "ko" to "Korean", "fr" to "French", "de" to "German",
        "it" to "Italian", "es" to "Spanish", "pt" to "Portuguese", "nl" to "Dutch", "pl" to "Polish", "cs" to "Czech", "hu" to "Hungarian", "ro" to "Romanian", "el" to "Greek",
        "tr" to "Turkish", "ru" to "Russian", "uk" to "Ukrainian", "sv" to "Swedish", "da" to "Danish", "no" to "Norwegian", "fi" to "Finnish", "ar" to "Arabic", "he" to "Hebrew",
        "fa" to "Persian", "sw" to "Swahili", "af" to "Afrikaans", "en" to "English",
    )

    fun name(code: String): String = names[code]
        ?: Locale(code).getDisplayLanguage(Locale.ENGLISH).replaceFirstChar { it.uppercase() }.ifEmpty { code }

    fun countryName(iso: String): String =
        Locale("", iso).getDisplayCountry(Locale.ENGLISH).ifEmpty { iso.uppercase() }

    /**
     * Packs the user has but does not need in the current country. These are offered for deletion,
     * never deleted silently, so a short trip over a border can't wipe a language you still want.
     */
    fun unused(downloaded: Set<String>, countryIso: String?): List<String> {
        val needed = suggest(countryIso).toSet() + BASE
        return downloaded.filter { it !in needed }.sorted()
    }
}
