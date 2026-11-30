package com.travelmate.app.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.travelmate.app.ai.GeminiListen
import com.travelmate.app.logic.BestResult
import com.travelmate.app.logic.ListenChoice
import com.travelmate.app.logic.ListenChoice.Step
import com.travelmate.app.logic.SpeechErrors
import com.travelmate.app.logic.SpeechPlan
import com.travelmate.app.logic.SpeechRetry
import com.travelmate.app.logic.SpeechTuning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * One spoken turn at a time, started and ended by a button press. The microphone is on only while a turn is running, the
 * screen is open, and the phone's microphone indicator shows. Audio is never kept: only text comes out.
 *
 * Which engine listens is decided by [ListenChoice] (the same for Speak, Talk and Chat): the best online engine when the internet
 * works, the phone's own engines when it does not, and the next engine in the list whenever one fails.
 * The phone's speech recogniser is kept ready between turns while the screen is open, so the first word is not lost to start-up.
 * Every callback arrives on the main thread. Create it and call it from the main thread.
 */
class PushToTalk(private val ctx: Context) {
    class Listener(
        val onPartial: (String) -> Unit,
        val onFinal: (String) -> Unit,
        val onError: (String) -> Unit,
        val onLevel: (Float) -> Unit = {},
        /** Plain words saying which recogniser is in use (online or on the phone). */
        val onEngine: (String) -> Unit = {},
        /** Called when nothing was caught and listening quietly starts again by itself (show "I did not catch that, listening again"). */
        val onRetry: (String) -> Unit = {},
    )

    /** True when the last error can only be fixed in the phone's speech or Google app settings (show an "Open speech settings" button). */
    var needsSettings = false
        private set

    /** Everything one turn needs, so a step can hand over to the next one. */
    private class Turn(val id: Int, val lang: String, val steps: List<Step>, val l: Listener, val deliver: (String) -> Unit, val fail: (String) -> Unit)

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var recognizer: SpeechRecognizer? = null     // the one listening now
    private var warm: SpeechRecognizer? = null           // kept alive between turns (same object as [recognizer] while listening)
    private var warmStep: Step? = null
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

    /** Gets the phone's speech recogniser ready before the first tap (screen opened, microphone allowed). Safe to call often. */
    fun prepare(lang: String) {
        if (listening || warm != null) return
        val step = ListenPlan.steps(ctx, lang).firstOrNull() ?: return
        if (step == Step.GOOGLE_ONLINE || step == Step.ON_DEVICE) warm = createRecognizer(step)?.also { warmStep = step }
    }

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

        val facts = ListenPlan.facts(ctx, lang)
        val steps = ListenChoice.steps(facts)
        if (steps.isEmpty()) { needsSettings = facts.mode != ListenChoice.Mode.OFFLINE; fail(ListenChoice.emptyMessage(facts)); return }
        val t = Turn(id, lang, steps, l, ::deliver, ::fail)
        runStep(t, 0, ListenChoice.offlineNote(facts))
    }

    /** Starts engine [i] of the turn's list. [note] (for example "No internet…") is added to the first line shown. */
    private fun runStep(t: Turn, i: Int, note: String? = null) {
        when (t.steps[i]) {
            Step.WHISPER -> startWhisper(t, i, WhisperPrefs.activeModel(ctx) ?: return next(t, i, "Clearer listening is not ready.", SpeechPlan.NO_SERVICE))
            Step.GEMINI -> startGemini(t, i)
            Step.VOSK -> startOffline(t, i, note)
            Step.GOOGLE_ONLINE, Step.ON_DEVICE -> startRecognizer(t, i, t.steps[i], note)
        }
    }

    /** Engine [i] could not be used: tell the user in one line and move to the next one, or give up with [finalMessage]. */
    private fun next(t: Turn, i: Int, why: String, finalMessage: String) {
        main.post {
            if (t.id != session || delivered) return@post
            release()
            if (i + 1 < t.steps.size) {
                t.l.onEngine("$why Now using ${ListenChoice.name(t.steps[i + 1])}.")
                runStep(t, i + 1)
            } else t.fail(finalMessage)
        }
    }

    // ---------------------------------------------------------------- Gemini listening (online, the user's own key)
    private var whisper: WhisperSession? = null

    private fun startGemini(t: Turn, i: Int) {
        var handled = false
        fun skip(why: String) { if (!handled) { handled = true; next(t, i, GeminiListen.fallbackNote(why), why) } }
        main.post { if (t.id == session && !delivered) t.l.onEngine("Online (Gemini): speak, then pause. The words appear when you finish. Your recording is sent to your Gemini key.") }
        scope.launch {
            val s = WhisperSession.start(
                ctx, null, t.lang, continuous = false,
                onText = { text -> if (text.isNotBlank()) ListenState.misses.reset(); t.deliver(text) },
                onLevel = { v -> main.post { if (t.id == session && !delivered) t.l.onLevel(v) } },
                onBusy = { busy -> if (busy) main.post { if (t.id == session && !delivered) t.l.onEngine("Writing down what you said…") } },
                onError = { skip(it) },
                engineOverride = GeminiEngine.forLanguage(ctx, t.lang),
                failPrefix = "",
            )
            main.post { if (t.id != session || delivered) s?.cancel() else if (s != null) whisper = s else skip("the microphone could not start") }
        }
    }

    // ---------------------------------------------------------------- clearer listening (Whisper, on the phone)
    private fun startWhisper(t: Turn, i: Int, model: WhisperModels.Entry) {
        var handled = false
        fun skip(why: String) { if (!handled) { handled = true; next(t, i, "High accuracy listening did not work ($why).", why) } }
        main.post { if (t.id == session && !delivered) t.l.onEngine("High accuracy listening (${model.label}): speak, then pause. The words appear when you finish. Nothing leaves this phone.") }
        scope.launch {
            val s = WhisperSession.start(
                ctx, model, t.lang, continuous = false,
                onText = { text -> t.deliver(text) },
                onLevel = { v -> main.post { if (t.id == session && !delivered) t.l.onLevel(v) } },
                onBusy = { busy -> if (busy) main.post { if (t.id == session && !delivered) t.l.onEngine("Reading what you said…") } },
                onError = { skip(it) },
            )
            main.post { if (t.id != session || delivered) s?.cancel() else if (s != null) whisper = s else skip("the model could not start") }
        }
    }

    /** Finish the turn now (a second tap): whatever has been heard is used. */
    fun stopNow() {
        if (!listening) return
        whisper?.let { it.finishNow(); return }                                    // Gemini and high accuracy: they read what was said so far
        val rec = recognizer
        if (rec != null) { runCatching { rec.stopListening() }; return }           // the results arrive through the listener
        // offline engine: use what we have
        pendingDeliver?.invoke((heardSoFar + " " + latest).trim())
    }

    /** Throw the turn away (leaving the screen, starting another turn). The phone's recogniser stays ready for the next turn. */
    fun cancel() {
        session++; delivered = true; listening = false
        main.removeCallbacksAndMessages(null)
        release()
    }

    fun shutdown() { cancel(); dropWarm(); scope.cancel(); WhisperEngines.release() }

    // ---------------------------------------------------------------- offline model
    private var pendingDeliver: ((String) -> Unit)? = null

    private fun startOffline(t: Turn, i: Int, note: String?) {
        pendingDeliver = t.deliver
        main.post { if (t.id == session && !delivered) t.l.onEngine(ListenChoice.label(Step.VOSK, langName) + (note?.let { " $it" } ?: "")) }
        scope.launch {
            val s = VoskSession.start(
                ctx, t.lang,
                onFinal = { text ->
                    main.post {
                        if (t.id != session || delivered) return@post
                        heardSoFar = (heardSoFar + " " + text).trim(); latest = ""
                        t.l.onPartial(heardSoFar)
                        // a pause is not the end: wait a moment for more before finishing the turn
                        finish?.let(main::removeCallbacks)
                        finish = Runnable { t.deliver(heardSoFar) }.also { main.postDelayed(it, END_PAUSE_MS) }
                    }
                },
                onPartial = { text ->
                    main.post {
                        if (t.id != session || delivered) return@post
                        finish?.let(main::removeCallbacks); finish = null          // still talking
                        latest = text; t.l.onPartial((heardSoFar + " " + text).trim())
                    }
                },
                onError = { next(t, i, "The offline model did not work.", it) },
                onLevel = { v -> main.post { if (t.id == session && !delivered) t.l.onLevel(v) } },
            )
            main.post { if (t.id != session || delivered) s?.stop() else vosk = s }
        }
    }

    // ---------------------------------------------------------------- the phone's speech service (online Google, or its own offline pack)
    private fun createRecognizer(step: Step): SpeechRecognizer? = runCatching {
        if (step == Step.ON_DEVICE) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) else SpeechRecognizer.createSpeechRecognizer(ctx)
    }.getOrNull()

    private fun dropWarm() {
        runCatching { warm?.destroy() }; warm = null; warmStep = null; recognizer = null
    }

    private fun startRecognizer(t: Turn, i: Int, step: Step, note: String?) {
        val rec = (if (warm != null && warmStep == step) warm else null) ?: run {
            dropWarm()
            createRecognizer(step)?.also { warm = it; warmStep = step }
        }
        if (rec == null) {
            if (i + 1 < t.steps.size) next(t, i, "${ListenChoice.name(step)} is not available on this phone.", SpeechPlan.NO_SERVICE)
            else { needsSettings = true; t.fail(SpeechPlan.NO_SERVICE) }
            return
        }
        main.post { if (t.id == session && !delivered) t.l.onEngine(ListenChoice.label(step, langName) + (note?.let { " $it" } ?: "")) }
        pendingDeliver = null
        recognizer = rec
        val google = step == Step.GOOGLE_ONLINE
        fun done(text: String) { if (google) ListenState.misses.heard(text.isNotBlank()); t.deliver(text) }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, t.lang)                                        // the language picked on screen, never the phone's default
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, step == Step.ON_DEVICE)                  // online Google: explicitly NOT offline (the phone's offline pack is smaller)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, SpeechTuning.MAX_RESULTS)                   // several guesses; the most confident is used
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SpeechTuning.COMPLETE_SILENCE_MS)   // slow speakers: wait through longer pauses
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, SpeechTuning.POSSIBLY_COMPLETE_SILENCE_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, SpeechTuning.MINIMUM_LENGTH_MS)
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                done(BestResult.pick(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION), results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)) ?: latest)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                latest = text; main.post { if (t.id == session && !delivered) t.l.onPartial(text) }
            }
            override fun onError(error: Int) {
                // if something was already heard, use it rather than complaining
                val silent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                val network = error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER
                val hasNext = i + 1 < t.steps.size
                if (latest.isNotBlank() && silent) done(latest)
                else if (SpeechRetry.shouldRetry(silent, latest.isNotBlank(), retries)) {
                    // nothing caught: quietly listen again instead of failing
                    retries++
                    main.post { if (t.id == session && !delivered) t.l.onRetry(SpeechRetry.RETRYING) }
                    main.postDelayed({ if (t.id == session && !delivered && recognizer === rec) runCatching { rec.startListening(intent) }.onFailure { t.fail(SpeechRetry.CATCH_FAIL) } }, SpeechRetry.DELAY_MS)
                }
                else if ((SpeechPlan.fallbackAfter(error) || network) && hasNext) {
                    // no pack for this language, or no internet: use the next engine (on the phone)
                    main.post { dropWarm() }
                    next(t, i, if (network) "The online listening could not connect." else "${ListenChoice.name(step)} does not know $langName.", SpeechErrors.explain(error, langName, hint))
                } else {
                    if (silent && google) ListenState.misses.heard(false)
                    if (!silent) main.post { dropWarm() }                    // a broken recogniser is rebuilt next time
                    needsSettings = SpeechErrors.needsSettings(error); t.fail(SpeechErrors.explain(error, langName, hint))
                }
            }
            override fun onRmsChanged(rmsdB: Float) { main.post { if (t.id == session && !delivered) t.l.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) } }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        runCatching { rec.startListening(intent) }.onFailure { dropWarm(); t.fail("Could not start listening: ${it.message}") }
    }

    /** Ends this turn's listening. The phone's recogniser is only cancelled, not destroyed, so it is ready for the next tap. */
    private fun release() {
        recognizer?.let { r -> runCatching { r.cancel() } }; recognizer = null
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
