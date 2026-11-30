package com.travelmate.app.logic

import com.travelmate.app.logic.ListenChoice.Step

/**
 * Pure rules for the redesigned Speak, Talk and Chat pages (no Android, so they are unit tested).
 */

/**
 * "Auto Detect Language". Google's speech service always needs to be told the language, it never works it out. Only Gemini and
 * Whisper listening can be told "decide yourself". So the toggle is honest: it works only when one of those two is the engine
 * that will listen, and otherwise the page says so and offers the Listening settings.
 */
object AutoDetect {
    enum class State { OFF, ACTIVE, NEEDS_ENGINE }

    /** [steps] is the listening plan from [ListenChoice.steps]: the first one is what listens first. */
    fun state(toggleOn: Boolean, steps: List<Step>): State = when {
        !toggleOn -> State.OFF
        canDetect(steps.firstOrNull()) -> State.ACTIVE
        else -> State.NEEDS_ENGINE
    }

    fun canDetect(first: Step?): Boolean = first == Step.GEMINI || first == Step.WHISPER

    const val NEEDS_ENGINE_TEXT = "Auto detect needs Gemini or Whisper listening"

    fun hint(s: State, detectedName: String?): String = when (s) {
        State.OFF -> "Off: the language you pick under From is what the phone listens for."
        State.NEEDS_ENGINE -> NEEDS_ENGINE_TEXT
        State.ACTIVE -> if (detectedName != null) "Detected: $detectedName" else "Listening for any language. The language is shown here once you speak."
    }

    /** The ML Kit language-id answer ("und" or a long tag means unknown) as a plain code the app knows, or null. */
    fun fromIdentified(tag: String?, known: Set<String>): String? {
        val t = tag?.lowercase()?.substringBefore('-')?.takeIf { it.isNotBlank() && it != "und" } ?: return null
        return t.takeIf { it in known }
    }

    /**
     * Which way to translate a detected phrase. Normally from the detected language into [to]. If the person spoke the target
     * language itself, translate it back into [from], so the same toggle works for both people of a conversation.
     * Returns (source, target).
     */
    fun direction(detected: String?, from: String, to: String): Pair<String, String> = when {
        detected == null -> from to to
        detected == to -> to to from
        else -> detected to to
    }
}

/**
 * Live translated text while words are still coming in. The partial text is translated again only after a short pause, and
 * only when it really changed; the final result then replaces the live line.
 */
object LiveText {
    const val DEBOUNCE_MS = 450L
    const val MIN_CHARS = 3

    fun shouldTranslate(partial: String, lastTranslated: String): Boolean {
        val p = partial.trim()
        return p.length >= MIN_CHARS && !p.equals(lastTranslated.trim(), ignoreCase = true)
    }

    /** What the card shows: the final line wins once it exists, then the live line, then nothing. */
    data class Shown(val original: String, val translated: String, val live: Boolean)

    fun merge(finalOriginal: String?, finalTranslated: String?, partialOriginal: String, partialTranslated: String): Shown? = when {
        partialOriginal.isNotBlank() -> Shown(partialOriginal.trim(), partialTranslated.trim(), true)
        !finalOriginal.isNullOrBlank() || !finalTranslated.isNullOrBlank() -> Shown(finalOriginal.orEmpty(), finalTranslated.orEmpty(), false)
        else -> null
    }
}

/**
 * The Save button: favourite phrases are kept in English (the phrasebook translates them into whatever language you pick).
 * So a pair can be saved only when one side is English.
 */
object Favourites {
    data class Saved(val favs: Set<String>, val own: List<String>, val message: String)

    /** The English side of a translated pair, or null when neither side is English. */
    fun englishSide(original: String, translated: String, from: String, to: String, base: String = "en"): String? = when {
        from == base -> original.trim()
        to == base -> translated.trim()
        else -> null
    }?.takeIf { it.isNotBlank() }

    fun save(favs: Set<String>, own: List<String>, english: String?): Saved {
        val t = english?.trim().orEmpty().replace(Regex("\\s+"), " ")
        if (t.isEmpty()) return Saved(favs, own, "Phrases are saved in English. Pick English as one of the two languages to save this one.")
        val known = (PhrasebookData.all() + own).firstOrNull { it.equals(t, ignoreCase = true) }
        if (known != null) {
            return if (known in favs) Saved(favs, own, "Already in your saved phrases.") else Saved(favs + known, own, "Saved. Find it in Phrases > Saved.")
        }
        val (list, error) = PhrasebookData.addOwn(own, t)
        if (error != null) return Saved(favs, own, error)
        return Saved(favs + t, list, "Saved. Find it in Phrases > Saved.")
    }
}

/** SOS translation: big emergency phrases in the other language, with the phrasebook / emergency data, offline-capable. */
object Sos {
    /** The phrases, in the order a person in trouble needs them. Always includes help, doctor, police, ambulance, lost and allergic. */
    fun phrases(): List<String> = (listOf("I need help.", "Please call an ambulance.", "I need a doctor.", "Please call the police.") +
        EmergencyData.helpPhrases + listOf("I am allergic to penicillin.", "I am lost."))
        .map { it.trim() }.distinctBy { it.lowercase().trimEnd('.') }

    /** One row of the SOS sheet: the translated phrase big, the English small. When the translation failed the English stays. */
    data class Row(val english: String, val translated: String?, val offlineMissing: Boolean)

    fun rows(translations: Map<String, String?>, packReady: Boolean): List<Row> =
        phrases().map { p -> Row(p, translations[p]?.takeIf { it.isNotBlank() }, offlineMissing = !packReady) }

    fun bigText(r: Row): String = r.translated ?: r.english
}

/** Honest numbers for the Talk checklist. */
object LanguageCount {
    /** [packable] is what ML Kit can translate besides the home language. */
    fun total(packable: Int): Int = packable + 1

    fun line(total: Int) = "$total languages (download each once to use it with no internet)"
}
