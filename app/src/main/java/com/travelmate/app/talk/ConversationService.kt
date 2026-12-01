package com.travelmate.app.talk

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.travelmate.app.ai.GeminiListen
import com.travelmate.app.logic.ListenChoice
import com.travelmate.app.logic.ListenChoice.Step
import com.travelmate.app.logic.SpeechPlan
import com.travelmate.app.logic.TalkFilter
import com.travelmate.app.logic.TalkIdle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.travelmate.app.MainActivity
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Transcript
import com.travelmate.app.lang.LangManager
import com.travelmate.app.speech.GeminiEngine
import com.travelmate.app.speech.ListenPlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** What the UI shows about the running conversation. */
object ConvState {
    val running = MutableStateFlow(false)
    val status = MutableStateFlow("")
    /** How loud the room is right now, 0 to 1. Only a number: the sound itself is never kept. */
    val level = MutableStateFlow(0f)
    /** Which engine is listening, as [ListenChoice.key]: "google", "gemini", "on-device", "offline" or "whisper". */
    val engine = MutableStateFlow("")
    /** The words heard so far in the sentence being spoken (not final yet). Empty between sentences. */
    val partial = MutableStateFlow("")
    /** The language code found by auto detect for the newest sentence, or "" when none (auto detect off or nothing found). */
    val detected = MutableStateFlow("")
}

/**
 * Open (never hidden) Conversation Mode: listens, turns speech into English text, saves the text.
 * Android shows a permanent notification and the mic indicator the whole time it runs.
 * Audio is never stored; only the English translation is saved.
 * The engine is chosen by [ListenChoice], the same as Talk and Chat: online first when the internet works, the phone's own engines otherwise.
 */
class ConversationService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recognizer: SpeechRecognizer? = null
    private var lang = ""
    private var to = "en"            // the language the translation is made into
    private var auto = false         // Auto Detect Language was asked for
    private var active = false
    private var vosk: com.travelmate.app.speech.VoskSession? = null
    private lateinit var langManager: LangManager
    private var startedAt = 0L
    private var lastActivity = 0L
    private var lastText = ""
    private var lastTextAt = 0L

    /** Stops listening by itself after 2 minutes of silence or 15 minutes in total, so the microphone is never left on by accident. */
    private fun beginIdleWatch() {
        startedAt = SystemClock.elapsedRealtime(); lastActivity = startedAt; lastText = ""; lastTextAt = 0L
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (!active) return
                TalkIdle.reason(SystemClock.elapsedRealtime(), startedAt, lastActivity)?.let { shutdown(it); return }
                handler.postDelayed(this, 15_000)
            }
        }, 15_000)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { shutdown("Stopped."); return START_NOT_STICKY }
        // startForeground throws when the microphone permission is missing or Android refuses a background start: say so instead of crashing.
        if (!enterForeground()) { ConvState.running.value = false; stopSelf(); return START_NOT_STICKY }
        val code = intent?.getStringExtra(EXTRA_LANG)
        if (code.isNullOrBlank()) { stopSelf(); return START_NOT_STICKY }
        if (active) return START_NOT_STICKY
        lang = code
        to = intent.getStringExtra(EXTRA_TO)?.takeIf { it.isNotBlank() } ?: "en"
        auto = intent.getBooleanExtra(EXTRA_AUTO, false)
        ConvState.partial.value = ""; ConvState.detected.value = ""
        langManager = LangManager(this)

        val facts = ListenPlan.facts(this, code)
        steps = ListenChoice.steps(facts)
        stepIndex = 0
        if (steps.isEmpty()) { shutdown(ListenChoice.emptyMessage(facts)); return START_NOT_STICKY }
        active = true
        ConvState.running.value = true
        beginIdleWatch()
        startStep(ListenChoice.offlineNote(facts))
        return START_NOT_STICKY
    }

    private fun enterForeground(): Boolean = try {
        ServiceCompat.startForeground(this, NOTIF_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE); true
    } catch (e: Exception) {
        ConvState.status.value = "Could not start the microphone. Allow the microphone for Travel Buddy in the phone's settings and open the app, then try again."
        false
    }

    private var steps: List<Step> = emptyList()
    private var stepIndex = 0

    /** Starts the engine at [stepIndex]. */
    private fun startStep(note: String? = null) {
        if (!active) return
        val step = steps[stepIndex]
        ConvState.engine.value = ListenChoice.key(step)
        val tail = note?.let { " $it" } ?: ""
        when (step) {
            Step.WHISPER -> com.travelmate.app.speech.WhisperPrefs.activeModel(this)?.let { startWhisper(it) } ?: advance("Clearer listening is not ready.")
            Step.GEMINI -> startGemini()
            Step.VOSK -> startOffline(tail)
            Step.GOOGLE_ONLINE, Step.ON_DEVICE -> {
                if (!createRecognizer(step)) { advance("${ListenChoice.name(step)} is not available on this phone."); return }
                ConvState.status.value = "Listening… (${ListenChoice.name(step)})$tail"
                listen()
            }
        }
    }

    /** The current engine failed: say so in one line and use the next one, or stop with [why] if there is none. */
    private fun advance(why: String) {
        handler.post {
            if (!active) return@post
            stopEngines()
            if (stepIndex + 1 < steps.size) {
                stepIndex++
                ConvState.status.value = "$why Now using ${ListenChoice.name(steps[stepIndex])}."
                startStep()
            } else shutdown(why)
        }
    }

    private fun stopEngines() {
        runCatching { recognizer?.destroy() }; recognizer = null
        vosk?.stop(); vosk = null
        whisper?.cancel(); whisper = null
        handler.removeCallbacks(listenAgain)
    }

    private var whisper: com.travelmate.app.speech.WhisperSession? = null

    /** The language told to Whisper or Gemini: "" lets them decide, but only when Auto Detect is on (Google's speech service cannot decide). */
    private fun hint(): String = if (auto) "" else lang

    /** High accuracy listening: loads the model off the main thread, then reads each spoken piece on the phone. */
    private fun startWhisper(model: com.travelmate.app.speech.WhisperModels.Entry) {
        ConvState.status.value = "Loading high accuracy listening…"
        var handled = false
        fun skip(why: String) { if (!handled) { handled = true; advance("High accuracy listening did not work ($why).") } }
        scope.launch(Dispatchers.Default) {
            val session = com.travelmate.app.speech.WhisperSession.start(
                this@ConversationService, model, hint(), continuous = true,
                onText = { text -> handler.post { if (active) save(text) } },
                onLevel = { v -> ConvState.level.value = v; if (v > 0.25f) handler.post { lastActivity = SystemClock.elapsedRealtime() } },
                onBusy = { busy -> handler.post { if (active) ConvState.status.value = if (busy) "Reading what you said…" else "Listening (high accuracy, nothing leaves this phone)…" } },
                onError = { skip(it) },
            )
            handler.post {
                if (!active) session?.cancel()
                else if (session != null) { whisper = session; ConvState.status.value = "Listening (high accuracy, nothing leaves this phone)…" }
                else skip("the model could not start")
            }
        }
    }

    /** Gemini listening: each spoken piece is sent to the user's own Gemini key and written down. Only used when the user chose it. */
    private fun startGemini() {
        ConvState.status.value = "Starting Gemini listening…"
        var handled = false
        fun skip(why: String) { if (!handled) { handled = true; advance(GeminiListen.fallbackNote(why)) } }
        scope.launch(Dispatchers.Default) {
            val session = com.travelmate.app.speech.WhisperSession.start(
                this@ConversationService, null, hint(), continuous = true,
                onText = { text -> handler.post { if (active) save(text) } },
                onLevel = { v -> ConvState.level.value = v; if (v > 0.25f) handler.post { lastActivity = SystemClock.elapsedRealtime() } },
                onBusy = { busy -> handler.post { if (active) ConvState.status.value = if (busy) "Writing down what you said…" else "Listening (online, Gemini)…" } },
                onError = { skip(it) },
                engineOverride = GeminiEngine.forLanguage(this@ConversationService, hint()),
                failPrefix = "",
            )
            handler.post {
                if (!active) session?.cancel()
                else if (session != null) { whisper = session; ConvState.status.value = "Listening (online, Gemini)…" }
                else skip("the microphone could not start")
            }
        }
    }

    /** Creates the phone's recogniser for [step] (online Google, or its own offline pack). */
    private fun createRecognizer(step: Step): Boolean {
        runCatching { recognizer?.destroy() }
        val r = runCatching {
            if (step == Step.ON_DEVICE) SpeechRecognizer.createOnDeviceSpeechRecognizer(this) else SpeechRecognizer.createSpeechRecognizer(this)
        }.getOrNull()
        recognizer = r
        r?.setRecognitionListener(listener)
        return r != null
    }

    /** Offline listening: loads the model off the main thread, then turns speech into text on the phone. */
    private fun startOffline(tail: String = "") {
        ConvState.status.value = "Loading offline speech…"
        scope.launch(Dispatchers.Default) {
            val session = com.travelmate.app.speech.VoskSession.start(
                this@ConversationService, lang,
                onFinal = { text -> handler.post { if (active) save(text) } },
                onPartial = { p -> handler.post { lastActivity = SystemClock.elapsedRealtime(); if (active) ConvState.partial.value = p } },
                onLevel = { v -> ConvState.level.value = v; if (v > 0.25f) handler.post { lastActivity = SystemClock.elapsedRealtime() } },
                onError = { msg -> advance(msg) },
            )
            handler.post {
                if (!active) session?.stop()
                else if (session != null) { vosk = session; ConvState.status.value = "Listening (offline model, no internet needed)…$tail" }
            }
        }
    }

    private fun listen() {
        if (!active) return
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, steps.getOrNull(stepIndex) == Step.ON_DEVICE)   // online Google is explicitly not "offline"
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, com.travelmate.app.logic.SpeechTuning.MAX_RESULTS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, com.travelmate.app.logic.SpeechTuning.COMPLETE_SILENCE_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, com.travelmate.app.logic.SpeechTuning.POSSIBLY_COMPLETE_SILENCE_MS)
        runCatching { recognizer?.startListening(i) }
    }

    private val listenAgain = Runnable { listen() }
    private fun again(delayMs: Long) { if (active) { handler.removeCallbacks(listenAgain); handler.postDelayed(listenAgain, delayMs) } }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            val heard = com.travelmate.app.logic.BestResult.pick(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION), results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES))
            if (!heard.isNullOrBlank()) save(heard)
            again(150)
        }

        override fun onError(error: Int) {
            val hasNext = stepIndex + 1 < steps.size
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> again(150)   // just silence
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> again(1000)
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_SERVER ->
                    if (hasNext) advance("The online listening could not connect.")                  // no internet: the phone's own engines take over
                    else { ConvState.status.value = "Speech service unavailable, retrying…"; again(3000) }
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    advance("The phone's speech service could not understand this language.")
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    shutdown("Microphone permission was removed.")
                else -> again(1000)
            }
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { if (rmsdB > 4f) lastActivity = SystemClock.elapsedRealtime(); ConvState.level.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {
            val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (p.isNotBlank() && active) { ConvState.partial.value = p; lastActivity = SystemClock.elapsedRealtime() }
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun save(original: String) {
        // continuous listening hears everything in the room: drop filler sounds, tiny fragments and echoes of the last sentence
        val now = SystemClock.elapsedRealtime()
        ConvState.partial.value = ""
        if (!TalkFilter.usable(original, lastText.ifEmpty { null }, now - lastTextAt)) return
        lastText = original; lastTextAt = now; lastActivity = now
        scope.launch {
            // Auto Detect: only Gemini and Whisper listening were left free to decide the language. Name the language of what was written.
            var detected: String? = null
            if (auto && com.travelmate.app.logic.AutoDetect.canDetect(steps.getOrNull(stepIndex))) {
                val known = runCatching { langManager.allLanguages().toSet() + "en" }.getOrDefault(setOf("en"))
                val id = runCatching {
                    val client = com.google.mlkit.nl.languageid.LanguageIdentification.getClient(
                        com.google.mlkit.nl.languageid.LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.4f).build())
                    try { client.identifyLanguage(original).await() } finally { client.close() }
                }.getOrNull()
                detected = com.travelmate.app.logic.AutoDetect.fromIdentified(id, known)
                ConvState.detected.value = detected.orEmpty()
            }
            val (src, dst) = com.travelmate.app.logic.AutoDetect.direction(detected, lang, to)
            val translated = if (src == dst) original else runCatching { com.travelmate.app.lang.Translations.translate(applicationContext, original, src, dst).text }.getOrNull()
            if (translated == null) {
                ConvState.status.value = "Could not translate. Is the language pack downloaded?"
                return@launch
            }
            // (the column is still called "english": it holds the translation, whatever the target language is)
            AppDb.get(applicationContext).transcripts()
                .insert(Transcript(english = translated, lang = if (src == "en") dst else src, timeMillis = System.currentTimeMillis(), original = original))
            ConvState.status.value = "Listening…"
        }
    }

    private fun shutdown(message: String) {
        active = false
        handler.removeCallbacksAndMessages(null)
        stopEngines()
        com.travelmate.app.speech.WhisperEngines.release()
        ConvState.running.value = false
        ConvState.level.value = 0f
        ConvState.engine.value = ""
        ConvState.partial.value = ""
        ConvState.status.value = message
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        active = false
        handler.removeCallbacksAndMessages(null)
        stopEngines()
        com.travelmate.app.speech.WhisperEngines.release()
        scope.cancel()
        ConvState.running.value = false
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        com.travelmate.app.docs.PrivateNotif.ensureChannel(this, CHANNEL, "Conversation mode", NotificationManager.IMPORTANCE_LOW)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, ConversationService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return com.travelmate.app.docs.PrivateNotif.builder(this, CHANNEL, android.R.drawable.ic_btn_speak_now, com.travelmate.app.docs.PrivateNotif.TEXT_CONVERSATION)
            .setContentTitle("Conversation mode: microphone is ON")
            .setContentText("Listening and translating. Tap Stop to end.")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.travelmate.app.STOP_CONVERSATION"
        const val EXTRA_LANG = "lang"
        /** The language to translate into (default English), and whether Auto Detect Language is on. */
        const val EXTRA_TO = "to"
        const val EXTRA_AUTO = "auto"
        private const val CHANNEL = "conversation_p"
        private const val NOTIF_ID = 42
    }
}
