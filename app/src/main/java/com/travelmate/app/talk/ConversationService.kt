package com.travelmate.app.talk

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What the UI shows about the running conversation. */
object ConvState {
    val running = MutableStateFlow(false)
    val status = MutableStateFlow("")
    /** How loud the room is right now, 0 to 1. Only a number: the sound itself is never kept. */
    val level = MutableStateFlow(0f)
    /** Which engine is listening: "offline" (a downloaded model, no internet) or "system" (the phone's speech service). */
    val engine = MutableStateFlow("")
}

/**
 * Open (never hidden) Conversation Mode: listens, turns speech into English text, saves the text.
 * Android shows a permanent notification and the mic indicator the whole time it runs.
 * Audio is never stored; only the English translation is saved.
 */
class ConversationService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recognizer: SpeechRecognizer? = null
    private var lang = ""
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
        val code = intent?.getStringExtra(EXTRA_LANG)
        if (code.isNullOrBlank()) { stopSelf(); return START_NOT_STICKY }
        if (active) return START_NOT_STICKY
        lang = code
        langManager = LangManager(this)

        ServiceCompat.startForeground(this, NOTIF_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)

        // "High accuracy listening" (Whisper) when switched on and downloaded; it falls back to the normal engines below if it cannot start
        val whisperModel = com.travelmate.app.speech.WhisperPrefs.activeModel(this)
        if (whisperModel != null) { startWhisper(whisperModel); return START_NOT_STICKY }
        startNormal(code)
        return START_NOT_STICKY
    }

    private fun startNormal(code: String) {
        // A downloaded offline model works anywhere, with no internet and no dependence on Google's offline pack.
        if (com.travelmate.app.speech.SpeechPrefs.useOffline(this, code)) { startOffline(); return }
        if (com.travelmate.app.speech.SpeechPrefs.mode(this) == com.travelmate.app.speech.SpeechPrefs.OFFLINE) {
            shutdown("No offline speech for this language yet. Download it in More > Language packs > Offline speech.")
            return
        }

        plan = SpeechPlan.engines(
            Build.VERSION.SDK_INT,
            Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this),
            SpeechRecognizer.isRecognitionAvailable(this),
        )
        planIndex = 0
        if (plan.isEmpty() || !createRecognizer()) { shutdown(SpeechPlan.NO_SERVICE); return }

        active = true
        ConvState.running.value = true
        beginIdleWatch()
        ConvState.status.value = "Listening…"
        listen()
    }

    private var whisper: com.travelmate.app.speech.WhisperSession? = null

    /** High accuracy listening: loads the model off the main thread, then reads each spoken piece on the phone. Falls back to the normal engines. */
    private fun startWhisper(model: com.travelmate.app.speech.WhisperModels.Entry) {
        active = true
        ConvState.running.value = true
        ConvState.engine.value = "whisper"
        beginIdleWatch()
        ConvState.status.value = "Loading high accuracy listening…"
        var fellBack = false
        fun useNormal(why: String) {
            handler.post {
                if (!active || fellBack) return@post
                fellBack = true
                whisper?.cancel(); whisper = null
                active = false; handler.removeCallbacksAndMessages(null)
                ConvState.engine.value = ""
                ConvState.status.value = "High accuracy listening did not work ($why). Using the normal listening instead."
                startNormal(lang)
            }
        }
        scope.launch(Dispatchers.Default) {
            val session = com.travelmate.app.speech.WhisperSession.start(
                this@ConversationService, model, lang, continuous = true,
                onText = { text -> handler.post { if (active) save(text) } },
                onLevel = { v -> ConvState.level.value = v; if (v > 0.25f) handler.post { lastActivity = SystemClock.elapsedRealtime() } },
                onBusy = { busy -> handler.post { if (active) ConvState.status.value = if (busy) "Reading what you said…" else "Listening (high accuracy, nothing leaves this phone)…" } },
                onError = { useNormal(it) },
            )
            handler.post {
                if (!active) session?.cancel()
                else if (session != null) { whisper = session; ConvState.status.value = "Listening (high accuracy, nothing leaves this phone)…" }
                else useNormal("the model could not start")
            }
        }
    }

    private var plan: List<SpeechPlan.Engine> = emptyList()
    private var planIndex = 0

    /** Creates the recogniser for the current step of the plan (the online service is the fallback), and tells the screen which one. */
    private fun createRecognizer(): Boolean {
        runCatching { recognizer?.destroy() }
        while (planIndex < plan.size) {
            val e = plan[planIndex]
            val r = runCatching {
                if (e == SpeechPlan.Engine.ON_DEVICE) SpeechRecognizer.createOnDeviceSpeechRecognizer(this) else SpeechRecognizer.createSpeechRecognizer(this)
            }.getOrNull()
            if (r != null) {
                r.setRecognitionListener(listener)
                recognizer = r
                ConvState.engine.value = if (e == SpeechPlan.Engine.ON_DEVICE) "on-device" else "system"
                return true
            }
            planIndex++
        }
        recognizer = null
        return false
    }

    /** Offline listening: loads the model off the main thread, then turns speech into text on the phone. */
    private fun startOffline() {
        active = true
        ConvState.running.value = true
        ConvState.engine.value = "offline"
        beginIdleWatch()
        ConvState.status.value = "Loading offline speech…"
        scope.launch(Dispatchers.Default) {
            val session = com.travelmate.app.speech.VoskSession.start(
                this@ConversationService, lang,
                onFinal = { text -> handler.post { if (active) save(text) } },
                onPartial = { handler.post { lastActivity = SystemClock.elapsedRealtime() } },
                onLevel = { v -> ConvState.level.value = v; if (v > 0.25f) handler.post { lastActivity = SystemClock.elapsedRealtime() } },
                onError = { msg -> handler.post { shutdown(msg) } },
            )
            handler.post {
                if (!active) session?.stop()
                else if (session != null) { vosk = session; ConvState.status.value = "Listening (offline speech, no internet needed)…" }
            }
        }
    }

    private fun listen() {
        if (!active) return
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, plan.getOrNull(planIndex) == SpeechPlan.Engine.ON_DEVICE)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, com.travelmate.app.logic.SpeechTuning.MAX_RESULTS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, com.travelmate.app.logic.SpeechTuning.COMPLETE_SILENCE_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, com.travelmate.app.logic.SpeechTuning.POSSIBLY_COMPLETE_SILENCE_MS)
        runCatching { recognizer?.startListening(i) }
    }

    private fun again(delayMs: Long) { if (active) handler.postDelayed({ listen() }, delayMs) }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            val heard = com.travelmate.app.logic.BestResult.pick(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION), results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES))
            if (!heard.isNullOrBlank()) save(heard)
            again(150)
        }

        override fun onError(error: Int) {
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> again(150)   // just silence
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> again(1000)
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_SERVER -> { ConvState.status.value = "Speech service unavailable, retrying…"; again(3000) }
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                    planIndex++
                    if (planIndex < plan.size && createRecognizer()) again(150)      // try the normal online service next
                    else shutdown("The phone's speech service could not understand this language, offline or online. Update the Google app, or get offline speech in More > Language packs.")
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    shutdown("Microphone permission was removed.")
                else -> again(1000)
            }
        }

        override fun onReadyForSpeech(params: Bundle?) { ConvState.status.value = "Listening…" }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { if (rmsdB > 4f) lastActivity = SystemClock.elapsedRealtime(); ConvState.level.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun save(original: String) {
        // continuous listening hears everything in the room: drop filler sounds, tiny fragments and echoes of the last sentence
        val now = SystemClock.elapsedRealtime()
        if (!TalkFilter.usable(original, lastText.ifEmpty { null }, now - lastTextAt)) return
        lastText = original; lastTextAt = now; lastActivity = now
        scope.launch {
            val english = runCatching { langManager.translate(original, lang, "en") }.getOrNull()
            if (english == null) {
                ConvState.status.value = "Could not translate. Is the language pack downloaded?"
                return@launch
            }
            AppDb.get(applicationContext).transcripts()
                .insert(Transcript(english = english, lang = lang, timeMillis = System.currentTimeMillis(), original = original))
            ConvState.status.value = "Listening…"
        }
    }

    private fun shutdown(message: String) {
        active = false
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.destroy() }
        recognizer = null
        vosk?.stop(); vosk = null
        whisper?.cancel(); whisper = null; com.travelmate.app.speech.WhisperEngines.release()
        ConvState.running.value = false
        ConvState.level.value = 0f
        ConvState.status.value = message
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        active = false
        handler.removeCallbacksAndMessages(null)
        vosk?.stop(); vosk = null
        whisper?.cancel(); whisper = null; com.travelmate.app.speech.WhisperEngines.release()
        runCatching { recognizer?.destroy() }
        scope.cancel()
        ConvState.running.value = false
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Conversation mode", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, ConversationService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Conversation mode: microphone is ON")
            .setContentText("Turning speech into English text. Tap Stop to end.")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.travelmate.app.STOP_CONVERSATION"
        const val EXTRA_LANG = "lang"
        private const val CHANNEL = "conversation"
        private const val NOTIF_ID = 42
    }
}
