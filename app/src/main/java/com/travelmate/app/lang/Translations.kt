package com.travelmate.app.lang

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.travelmate.app.ai.AiGateway
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.ai.Effort
import com.travelmate.app.ai.Kind
import com.travelmate.app.logic.AiAsk
import com.travelmate.app.logic.AiTranslator
import com.travelmate.app.logic.GoogleTranslateLink
import com.travelmate.app.logic.SmartTranslator
import com.travelmate.app.logic.TransMode
import com.travelmate.app.logic.Translation
import com.travelmate.app.logic.Translator
import com.travelmate.app.logic.Turn
import com.travelmate.app.ui.Net

/** Saved choices for "Translation quality". */
object TransPrefs {
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences("tm_translate", Context.MODE_PRIVATE)
    /** Starts Offline: nothing is sent anywhere until the user chooses Better or Auto. */
    fun mode(ctx: Context) = TransMode.fromId(p(ctx).getString("mode", null))
    fun setMode(ctx: Context, m: TransMode) { p(ctx).edit().putString("mode", m.id).apply(); changed.value++ }
    /** True once the user accepted the one-time notice that text goes to their own AI service. */
    fun consent(ctx: Context) = p(ctx).getBoolean("notice_seen", false)
    fun setConsent(ctx: Context) { p(ctx).edit().putBoolean("notice_seen", true).apply(); changed.value++ }
    fun hindiRoman(ctx: Context) = p(ctx).getBoolean("hindi_roman", false)
    fun setHindiRoman(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("hindi_roman", on).apply() }
    /** Goes up whenever a translation choice changes, so open screens can refresh. */
    val changed = kotlinx.coroutines.flow.MutableStateFlow(0)

    fun notice(providerLabel: String) =
        "Better translation sends the text you translate (and the last few lines of the conversation, so he and she come out right) to $providerLabel, using your own key. " +
            "Travel Buddy has no server and keeps no copy. It uses some of your monthly limit. Camera photos are never sent, only the words read from them. " +
            "If it is slow or fails, the phone translates by itself. In Offline mode nothing is ever sent."

    /** The AI is on, a key is saved, and the notice was accepted. */
    fun aiReady(ctx: Context): Boolean = AiSettings(ctx).let { it.enabled && it.hasKey() } && consent(ctx)
}

/**
 * The simple API for every translating screen:
 * `Translations.translate(ctx, text, from, to, context)` returns the text and which engine made it (offline, AI, or offline after
 * the AI failed). Offline mode never touches the network. Language packs are still needed for the offline path.
 */
object Translations {
    @Volatile private var smart: SmartTranslator? = null
    @Volatile private var smartFor: Context? = null

    private fun engine(ctx: Context): SmartTranslator {
        val app = ctx.applicationContext
        smart?.let { if (smartFor === app) return it }
        val settings = AiSettings(app)
        val gateway = AiGateway(app, settings)
        val offline = LangManager(app).let { lm -> Translator { t, f, to, _ -> Translation(lm.translate(t, f, to), com.travelmate.app.logic.Engine.OFFLINE) } }
        val ai = AiTranslator(
            ask = AiAsk { system, user, max -> gateway.ask(Kind.TRANSLATE, system, user, max, Effort.LOW).let { if (it.refused) "" else it.text } },
            modelId = { settings.provider.id + "/" + settings.model() },
            hindiRoman = { TransPrefs.hindiRoman(app) },
        )
        return SmartTranslator(offline, ai, { TransPrefs.mode(app) }, { TransPrefs.aiReady(app) }, { Net.online(app) }).also { smart = it; smartFor = app }
    }

    suspend fun translate(ctx: Context, text: String, from: String, to: String, context: List<Turn> = emptyList()): Translation =
        engine(ctx).translate(text, from, to, context)

    /** Plain label for a result: which engine, for a small badge. Empty for the normal offline result. */
    fun badge(t: Translation, providerLabel: String = "AI"): String = when {
        t.isAi -> "Better translation ($providerLabel)"
        t.fellBack -> "Offline translation" + (t.note?.let { " · $it" } ?: "")
        else -> ""
    }

    /**
     * Opens the Google Translate app with the text, or the web page if the app is missing. This is the user's own tap.
     * Returns a friendly message if nothing could open it, otherwise null.
     */
    fun openInGoogleTranslate(ctx: Context, text: String, from: String, to: String): String? {
        val new = { i: Intent -> i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val app = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(GoogleTranslateLink.PACKAGE).putExtra(Intent.EXTRA_TEXT, text).let(new)
        try { ctx.startActivity(app); return null } catch (_: ActivityNotFoundException) {} catch (_: SecurityException) {}
        val web = Intent(Intent.ACTION_VIEW, Uri.parse(GoogleTranslateLink.web(from, to, text))).let(new)
        return try { ctx.startActivity(web); null } catch (_: ActivityNotFoundException) {
            "Nothing on this phone can open Google Translate. Install the Google Translate app or a web browser."
        }
    }
}
