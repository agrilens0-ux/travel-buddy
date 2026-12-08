package com.travelmate.app.logic

import com.travelmate.app.lang.LangData

/** One permission moment: the first tap on the mic asks for the microphone only; the notification permission is asked later. */
object ListenPermissions {
    /** What the first mic tap asks for (never the notification permission). */
    fun atFirstMicTap(sdk: Int): List<String> = listOf("microphone")

    /**
     * Ask for notifications once, and only after listening really went on in the background (the screen went off, or the app was left,
     * while listening). Android 13 and later only; never again after one ask.
     */
    fun askNotificationsNow(sdk: Int, granted: Boolean, leftWhileListening: Boolean, alreadyAsked: Boolean): Boolean =
        sdk >= 33 && !granted && leftWhileListening && !alreadyAsked
}

/**
 * The language pair a brand new user starts with. Before: English to Hindi for everyone. Now: the language of the trip country when a
 * trip exists, otherwise ask once (short, skippable). People who already use the app keep what they have. Pure rules, no Android.
 */
object FirstPair {
    enum class Action { NOTHING, USE_TRIP_LANGUAGE, ASK }

    /** An app that was updated long after it was installed belongs to someone who already uses it. */
    fun isExistingInstall(firstInstallMillis: Long, lastUpdateMillis: Long): Boolean = lastUpdateMillis - firstInstallMillis > 60_000L

    /** The first language people speak in the trip country (null for English-speaking countries, or no trip). */
    fun tripLanguage(tripCountry: String?): String? = LangData.suggest(tripCountry).firstOrNull()

    fun decide(alreadyAnswered: Boolean, hasStoredPair: Boolean, existingInstall: Boolean, tripCountry: String?): Action = when {
        alreadyAnswered || hasStoredPair || existingInstall -> Action.NOTHING
        tripLanguage(tripCountry) != null -> Action.USE_TRIP_LANGUAGE
        else -> Action.ASK
    }

    /** What the question starts on: the language of the trip or phone country, otherwise Hindi (the old default). */
    fun suggestion(tripCountry: String?, phoneCountry: String?): String = tripLanguage(tripCountry) ?: LangData.suggest(phoneCountry).firstOrNull() ?: "hi"

    /** The pair keys that Speak, Talk and Type each save under. */
    val keys = listOf("speak", "talk", "chat")
}
