package com.travelmate.app.speech

import android.content.Context
import android.os.Build
import android.speech.SpeechRecognizer
import com.travelmate.app.ai.AiGateway
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.ai.GeminiListen
import com.travelmate.app.ai.Provider
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.ListenChoice
import com.travelmate.app.logic.ListenMisses
import com.travelmate.app.ui.Net
import kotlinx.coroutines.runBlocking


/** The saved "Listening quality" choices, and the facts that feed [ListenChoice]. */
object ListenPrefs {
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences("tm_speech", Context.MODE_PRIVATE)

    /** Auto (default), Online or Offline. Stored under the old "mode" key, where "system" now means Online. */
    fun mode(ctx: Context): ListenChoice.Mode = ListenChoice.Mode.fromPref(SpeechPrefs.mode(ctx))
    /** Goes up whenever a listening choice changes, so open screens can refresh the engine line. */
    val changed = kotlinx.coroutines.flow.MutableStateFlow(0)
    private fun bump() { changed.value++ }

    fun setMode(ctx: Context, m: ListenChoice.Mode) {
        SpeechPrefs.setMode(ctx, when (m) {
            ListenChoice.Mode.AUTO -> SpeechPrefs.AUTO; ListenChoice.Mode.ONLINE -> SpeechPrefs.ONLINE; ListenChoice.Mode.OFFLINE -> SpeechPrefs.OFFLINE
        })
        bump()
    }

    fun onlineEngine(ctx: Context) = if (p(ctx).getString("online_engine", "google") == "gemini") ListenChoice.OnlineEngine.GEMINI else ListenChoice.OnlineEngine.GOOGLE
    fun setOnlineEngine(ctx: Context, e: ListenChoice.OnlineEngine) {
        p(ctx).edit().putString("online_engine", if (e == ListenChoice.OnlineEngine.GEMINI) "gemini" else "google").apply(); bump()
    }

    /** True once the user accepted the one-time notice that Gemini listening sends audio to their own key. */
    fun geminiConsent(ctx: Context) = p(ctx).getBoolean("gemini_notice_seen", false)
    fun setGeminiConsent(ctx: Context) { p(ctx).edit().putBoolean("gemini_notice_seen", true).apply(); bump() }

    fun helpWithGemini(ctx: Context) = p(ctx).getBoolean("gemini_help", false)
    fun setHelpWithGemini(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("gemini_help", on).apply(); bump() }

    /** Gemini is the chosen AI service, AI is on, and a key is saved. */
    fun geminiReady(ctx: Context): Boolean = AiSettings(ctx).let { it.enabled && it.provider == Provider.GEMINI && it.hasKey(Provider.GEMINI) }
}

/** Held in memory only: how often Google online heard nothing in a row. */
object ListenState { val misses = ListenMisses() }

/** Builds the facts about this phone, this language and the saved choices, then asks [ListenChoice]. */
object ListenPlan {
    fun facts(ctx: Context, lang: String): ListenChoice.Facts = ListenChoice.Facts(
        mode = ListenPrefs.mode(ctx),
        networkUp = Net.online(ctx),
        onlineEngine = ListenPrefs.onlineEngine(ctx),
        geminiReady = ListenPrefs.geminiReady(ctx),
        geminiConsent = ListenPrefs.geminiConsent(ctx),
        helpWithGemini = ListenPrefs.helpWithGemini(ctx),
        googleMisses = ListenState.misses.count,
        whisperReady = WhisperPrefs.activeModel(ctx) != null,
        voskInstalled = VoskModels.isInstalled(ctx, lang),
        onDeviceAvailable = Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx),
        systemAvailable = SpeechRecognizer.isRecognitionAvailable(ctx),
    )

    fun steps(ctx: Context, lang: String) = ListenChoice.steps(facts(ctx, lang))

    /** The line shown on Speak, Talk and Chat while nothing is listening: the engine that would be used now. */
    fun idleLabel(ctx: Context, lang: String, languageName: String): String {
        val f = facts(ctx, lang)
        val first = ListenChoice.steps(f).firstOrNull() ?: return ListenChoice.emptyMessage(f)
        return ListenChoice.label(first, languageName) + (ListenChoice.offlineNote(f)?.let { " $it" } ?: "")
    }
}

/**
 * Gemini listening as a [WhisperEngine], so it reuses the recording, pause detection, silence gating and 30-second cap of
 * [WhisperSession]. Each finished phrase is wrapped as a WAV and sent to the user's own Gemini key; only text comes back.
 */
class GeminiEngine(ctx: Context, private val languageName: String) : WhisperEngine {
    private val gateway = AiGateway(ctx, AiSettings(ctx))
    override val isReady = true

    override fun transcribe(pcm16k: ShortArray, languageHint: String): String {
        val reply = runBlocking { gateway.askAudio(GeminiListen.SYSTEM, GeminiListen.prompt(languageHint, languageName), GeminiListen.wav(pcm16k)) }
        return if (reply.refused) "" else GeminiListen.clean(reply.text)
    }

    override fun release() {}

    companion object {
        fun forLanguage(ctx: Context, code: String) = GeminiEngine(ctx, LangData.name(code))
    }
}
