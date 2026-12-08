package com.travelmate.app.logic

/**
 * The one decision about which listening engine to use, shared by Speak, Talk and Chat. Pure logic, no Android.
 *
 * Auto (the default): when the internet works, the best ONLINE engine first (Google's online speech, which is what Google Translate
 * uses); when it does not, the engines that work on the phone. The offline engines are also the fallback if an online one fails.
 */
object ListenChoice {
    enum class Mode { AUTO, ONLINE, OFFLINE;
        companion object {
            /** The stored value. The old "system" value (phone service only) now means Online. */
            fun fromPref(v: String?): Mode = when (v) { "system", "online" -> ONLINE; "offline" -> OFFLINE; else -> AUTO }
        }
    }

    /** Which online engine is preferred when the internet works. */
    enum class OnlineEngine { GOOGLE, GEMINI }

    enum class Step { WHISPER, GEMINI, GOOGLE_ONLINE, ON_DEVICE, VOSK }

    /** After this many empty results in a row from Google online, Gemini may help (only if the user switched that on). */
    const val MISSES_BEFORE_GEMINI = 2

    data class Facts(
        val mode: Mode = Mode.AUTO,
        val networkUp: Boolean = true,
        val onlineEngine: OnlineEngine = OnlineEngine.GOOGLE,
        /** The AI service is Gemini, switched on, with a saved key. */
        val geminiReady: Boolean = false,
        /** The user has seen and accepted the one-time notice that audio goes to their Gemini key. */
        val geminiConsent: Boolean = false,
        /** The user asked for Gemini to help when Google online keeps hearing nothing. */
        val helpWithGemini: Boolean = false,
        val googleMisses: Int = 0,
        val whisperReady: Boolean = false,
        val voskInstalled: Boolean = false,
        /** Android 13 or newer and the phone offers its own offline recogniser. */
        val onDeviceAvailable: Boolean = false,
        /** The phone has a speech recognition service at all. */
        val systemAvailable: Boolean = true,
    )

    const val NO_OFFLINE = "No offline speech for this language yet. Download it in Menu > Language packs > Offline speech (listening with no internet)."

    private fun geminiUsable(f: Facts) = f.geminiReady && f.geminiConsent

    /** True when Gemini should be the first online engine for this turn. */
    fun geminiFirst(f: Facts): Boolean =
        f.mode != Mode.OFFLINE && f.networkUp && geminiUsable(f) &&
            (f.onlineEngine == OnlineEngine.GEMINI || (f.helpWithGemini && f.googleMisses >= MISSES_BEFORE_GEMINI))

    /** The engines to try, in order. Each next one is used only when the one before could not start or failed. May be empty. */
    fun steps(f: Facts): List<Step> {
        val offline = buildList {
            if (f.voskInstalled) add(Step.VOSK)
            if (f.onDeviceAvailable) add(Step.ON_DEVICE)
        }
        if (f.mode == Mode.OFFLINE) return buildList { if (f.whisperReady) add(Step.WHISPER); addAll(offline) }
        if (!f.networkUp) {
            // no internet: the engines on the phone. Google's service stays as a last resort (it may still have its own offline pack).
            return buildList {
                if (f.whisperReady) add(Step.WHISPER)
                addAll(offline)
                if (isEmpty() && f.systemAvailable) add(Step.GOOGLE_ONLINE)
            }
        }
        val gemini = geminiFirst(f)
        return buildList {
            if (f.mode == Mode.AUTO && f.whisperReady && !gemini) add(Step.WHISPER)         // "clearer listening" was switched on on purpose
            if (gemini) add(Step.GEMINI)
            if (f.systemAvailable) add(Step.GOOGLE_ONLINE)
            if (f.whisperReady && f.mode == Mode.AUTO && Step.WHISPER !in this) add(Step.WHISPER)
            addAll(offline)
        }
    }

    /** A one-line note when the plan had to leave the online engines because there is no internet; null otherwise. */
    fun offlineNote(f: Facts): String? =
        if (f.mode != Mode.OFFLINE && !f.networkUp) "No internet, so listening is done on this phone." else null

    /** What to tell the user when the plan is empty. */
    fun emptyMessage(f: Facts): String = if (f.mode == Mode.OFFLINE) NO_OFFLINE else SpeechPlan.NO_SERVICE

    /** Plain words for the screen: which engine is listening. */
    fun name(s: Step): String = when (s) {
        Step.GOOGLE_ONLINE -> "Online (Google)"
        Step.GEMINI -> "Online (Gemini)"
        Step.ON_DEVICE -> "On this phone"
        Step.VOSK -> "On this phone, works offline"
        Step.WHISPER -> "On this phone, clearer listening"
    }

    fun label(s: Step, language: String): String = "Understanding $language: ${name(s)}."

    /** Short word kept by the conversation service so the screens can show the same line while it runs. */
    fun key(s: Step): String = when (s) { Step.GOOGLE_ONLINE -> "google"; Step.GEMINI -> "gemini"; Step.ON_DEVICE -> "on-device"; Step.VOSK -> "offline"; Step.WHISPER -> "whisper" }

    fun fromKey(k: String): Step? = Step.entries.firstOrNull { key(it) == k }

    /** The one-time notice rule: show it only if Gemini listening is being chosen and the user has not accepted it before. */
    fun noticeNeeded(alreadyAccepted: Boolean) = !alreadyAccepted

    /** What each mode means, in plain words, for the settings dialog. */
    fun modeHelp(m: Mode): String = when (m) {
        Mode.AUTO -> "Automatic uses the best online listening when you have internet, and the listening on this phone when you do not."
        Mode.ONLINE -> "Online uses the best online listening. If the internet fails, it switches to this phone."
        Mode.OFFLINE -> "On this phone never uses the internet. Words are understood only on this phone, which can be less accurate."
    }
}

/** Counts empty results from Google online in a row, to decide when Gemini may help. Held in memory only. */
class ListenMisses {
    var count = 0
        private set
    fun heard(gotText: Boolean) { count = if (gotText) 0 else count + 1 }
    fun reset() { count = 0 }
}
