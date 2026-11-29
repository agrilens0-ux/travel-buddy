package com.travelmate.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.travelmate.app.logic.BestResult
import com.travelmate.app.logic.SpeechErrors
import com.travelmate.app.logic.SpeechRetry
import com.travelmate.app.logic.SpeechTuning
import com.travelmate.app.logic.SpeechPlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * One spoken turn at a time, started and ended by a button press. The microphone is on only while a turn is running, the
 * screen is open, and the phone's microphone indicator shows. Audio is never kept: only text comes out.
 *
 * Uses the downloaded offline model when there is one for the language, otherwise the phone's own speech service.
 * Every callback arrives on the main thread. Create it and call it from the main thread.
 */
class PushToTalk(private val ctx: Context) {
    class Listener(
        val onPartial: (String) -> Unit,
        val onFinal: (String) -> Unit,
        val onError: (String) -> Unit,
        val onLevel: (Float) -> Unit = {},
        /** Plain words saying which recogniser is in use (offline or online). */
        val onEngine: (String) -> Unit = {},
        /** Called when nothing was caught and listening quietly starts again by itself (show "I did not catch that, listening again"). */
        val onRetry: (String) -> Unit = {},
    )

    /** True when the last error can only be fixed in the phone's speech or Google app settings (show an "Open speech settings" button). */
    var needsSettings = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var recognizer: SpeechRecognizer? = null
    private var vosk: VoskSession? = null
    private var session = 0                 // a new number per turn, so a late callback from an old turn is ignored
    private var delivered = true
    private var heardSoFar = ""             // offline engine: finished phrases of this turn
    private var latest = ""                 // the newest partial text, used if you finish early
    private var finish: Runnable? = null
    private var retries = 0                 // automatic "listen again" tries used this turn

    var listening = false
        private set

    private var langName = ""
    private var hint = SpeechErrors.DEFAULT_HINT

    /** [languageName] is used in plain-language error messages, e.g. "Spanish" or "English". */
    fun start(lang: String, l: Listener, languageName: String = lang) {
        cancel()
        langName = languageName
        hint = if (lang == "en") SpeechErrors.GOOGLE_HINT else SpeechErrors.DEFAULT_HINT
        val id = ++session
        delivered = false; heardSoFar = ""; latest = ""; listening = true; needsSettings = false; retries = 0

        fun deliver(text: String) {
            main.post {
                if (id != session || delivered) return@post
                delivered = true; listening = false; release()
                val t = text.trim()
                if (t.isEmpty()) l.onError(SpeechErrors.NOTHING_HEARD) else l.onFinal(t)
            }
        }
        fun fail(message: String) {
            main.post {
                if (id != session || delivered) return@post
                delivered = true; listening = false; release(); l.onError(message)
            }
        }

        // never wait forever: after 25 seconds finish with whatever was heard
        main.postDelayed({ if (id == session && !delivered) stopNow() }, MAX_TURN_MS)

        fun normalEngines() { if (SpeechPrefs.useOffline(ctx, lang)) startOffline(lang, id, l, ::deliver, ::fail) else startSystem(lang, id, l, ::deliver, ::fail) }
        // "High accuracy listening" (Whisper), only when switched on and downloaded; the normal engines stay the default and the fallback
        val whisperModel = WhisperPrefs.activeModel(ctx)
        if (whisperModel != null) startWhisper(whisperModel, lang, id, l, ::deliver, ::normalEngines) else normalEngines()
    }

    // ---------------------------------------------------------------- high accuracy (Whisper, on the phone)
    private var whisper: WhisperSession? = null

    private fun startWhisper(model: WhisperModels.Entry, lang: String, id: Int, l: Listener, deliver: (String) -> Unit, fallBack: () -> Unit) {
        var fellBack = false
        fun useNormal(why: String) {
            main.post {
                if (id != session || delivered || fellBack) return@post
                fellBack = true; release()
                l.onEngine("High accuracy listening did not work ($why). Using the normal listening instead.")
                fallBack()
            }
        }
        main.post { if (id == session && !delivered) l.onEngine("High accuracy listening (${model.label}): speak, then pause. The words appear when you finish. Nothing leaves this phone.") }
        scope.launch {
            val s = WhisperSession.start(
                ctx, model, lang, continuous = false,
                onText = { text -> deliver(text) },
                onLevel = { v -> main.post { if (id == session && !delivered) l.onLevel(v) } },
                onBusy = { busy -> if (busy) main.post { if (id == session && !delivered) l.onEngine("Reading what you said…") } },
                onError = { useNormal(it) },
            )
            main.post { if (id != session || delivered) s?.cancel() else if (s != null) whisper = s else useNormal("the model could not start") }
        }
    }

    /** Finish the turn now (a second tap): whatever has been heard is used. */
    fun stopNow() {
        if (!listening) return
        whisper?.let { it.finishNow(); return }                                    // High accuracy: it reads what was said so far
        val rec = recognizer
        if (rec != null) { runCatching { rec.stopListening() }; return }           // the results arrive through the listener
        // offline engine: use what we have
        pendingDeliver?.invoke((heardSoFar + " " + latest).trim())
    }

    /** Throw the turn away (leaving the screen, starting another turn). */
    fun cancel() {
        session++; delivered = true; listening = false
        main.removeCallbacksAndMessages(null)
        release()
    }

    fun shutdown() { cancel(); scope.cancel(); WhisperEngines.release() }

    // ---------------------------------------------------------------- offline model
    private var pendingDeliver: ((String) -> Unit)? = null

    private fun startOffline(lang: String, id: Int, l: Listener, deliver: (String) -> Unit, fail: (String) -> Unit) {
        pendingDeliver = deliver
        main.post { if (id == session && !delivered) l.onEngine("Understanding $langName with the downloaded offline model (no internet needed).") }
        scope.launch {
            val s = VoskSession.start(
                ctx, lang,
                onFinal = { text ->
                    main.post {
                        if (id != session || delivered) return@post
                        heardSoFar = (heardSoFar + " " + text).trim(); latest = ""
                        l.onPartial(heardSoFar)
                        // a pause is not the end: wait a moment for more before finishing the turn
                        finish?.let(main::removeCallbacks)
                        finish = Runnable { deliver(heardSoFar) }.also { main.postDelayed(it, END_PAUSE_MS) }
                    }
                },
                onPartial = { text ->
                    main.post {
                        if (id != session || delivered) return@post
                        finish?.let(main::removeCallbacks); finish = null          // still talking
                        latest = text; l.onPartial((heardSoFar + " " + text).trim())
                    }
                },
                onError = { fail(it) },
                onLevel = { v -> main.post { if (id == session && !delivered) l.onLevel(v) } },
            )
            main.post { if (id != session || delivered) s?.stop() else vosk = s }
        }
    }

    // ---------------------------------------------------------------- the phone's speech service
    private fun startSystem(lang: String, id: Int, l: Listener, deliver: (String) -> Unit, fail: (String) -> Unit) {
        val plan = SpeechPlan.engines(
            Build.VERSION.SDK_INT,
            Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx),
            SpeechRecognizer.isRecognitionAvailable(ctx),
        )
        if (plan.isEmpty()) { needsSettings = true; fail(SpeechPlan.NO_SERVICE); return }
        runEngine(plan, 0, lang, id, l, deliver, fail)
    }

    /** Tries engine [index] of [plan]; if it has no pack for the language, the next one (the online service) is tried. */
    private fun runEngine(plan: List<SpeechPlan.Engine>, index: Int, lang: String, id: Int, l: Listener, deliver: (String) -> Unit, fail: (String) -> Unit) {
        val engine = plan[index]
        val rec = runCatching {
            if (engine == SpeechPlan.Engine.ON_DEVICE) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) else SpeechRecognizer.createSpeechRecognizer(ctx)
        }.getOrNull()
        if (rec == null) {
            if (index + 1 < plan.size) { runEngine(plan, index + 1, lang, id, l, deliver, fail) } else { needsSettings = true; fail(SpeechPlan.NO_SERVICE) }
            return
        }
        main.post { if (id == session && !delivered) l.onEngine(SpeechPlan.label(engine, langName)) }
        pendingDeliver = deliver
        runCatching { recognizer?.destroy() }
        recognizer = rec
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)                                          // the language picked on screen, never the phone's default
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, engine == SpeechPlan.Engine.ON_DEVICE)   // asking the online service for "offline" is what made English fail on phones without an offline pack
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, SpeechTuning.MAX_RESULTS)                   // several guesses; the most confident is used
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SpeechTuning.COMPLETE_SILENCE_MS)   // slow speakers: wait through longer pauses
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, SpeechTuning.POSSIBLY_COMPLETE_SILENCE_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, SpeechTuning.MINIMUM_LENGTH_MS)
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                deliver(BestResult.pick(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION), results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)) ?: latest)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                latest = t; main.post { if (id == session && !delivered) l.onPartial(t) }
            }
            override fun onError(error: Int) {
                // if something was already heard, use it rather than complaining
                val silent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                if (latest.isNotBlank() && silent) deliver(latest)
                else if (SpeechRetry.shouldRetry(silent, latest.isNotBlank(), retries)) {
                    // nothing caught: quietly listen again instead of failing
                    retries++
                    main.post { if (id == session && !delivered) l.onRetry(SpeechRetry.RETRYING) }
                    main.postDelayed({ if (id == session && !delivered && recognizer === rec) runCatching { rec.startListening(i) }.onFailure { fail(SpeechRetry.CATCH_FAIL) } }, SpeechRetry.DELAY_MS)
                }
                else if (SpeechPlan.fallbackAfter(error) && index + 1 < plan.size) {
                    // no pack for this language in this recogniser: use the next one (the normal online service)
                    main.post { if (id == session && !delivered) runEngine(plan, index + 1, lang, id, l, deliver, fail) }
                } else { needsSettings = SpeechErrors.needsSettings(error); fail(SpeechErrors.explain(error, langName, hint)) }
            }
            override fun onRmsChanged(rmsdB: Float) { main.post { if (id == session && !delivered) l.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) } }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        runCatching { rec.startListening(i) }.onFailure { fail("Could not start listening: ${it.message}") }
    }

    private fun release() {
        runCatching { recognizer?.destroy() }; recognizer = null
        vosk?.stop(); vosk = null
        whisper?.cancel(); whisper = null
        finish?.let(main::removeCallbacks); finish = null
        pendingDeliver = null
    }

    private companion object {
        const val MAX_TURN_MS = 25_000L
        const val END_PAUSE_MS = SpeechTuning.OFFLINE_END_PAUSE_MS
    }
}
