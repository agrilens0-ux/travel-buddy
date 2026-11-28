package com.travelmate.app.speech

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import com.travelmate.app.logic.AutoGain
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer

/**
 * Turns microphone sound into text on the phone, with no internet. Only text comes out; the sound is never kept.
 *
 * Reads the microphone itself (the "voice recognition" source, which the phone tunes for speech), switches on the phone's
 * automatic gain, noise suppression and echo cancelling where the phone has them, and lifts quiet speech in software.
 */
class VoskSession private constructor(
    private val model: Model, private val recognizer: Recognizer, private val audio: AudioRecord,
    private val effects: List<android.media.audiofx.AudioEffect>,
) {
    @Volatile private var running = true
    private var worker: Thread? = null

    /** Plain words about what the microphone is doing, e.g. "automatic gain, noise suppression", for the screen. */
    val audioNote: String = effects.joinToString(", ") {
        when (it) { is AutomaticGainControl -> "automatic gain"; is NoiseSuppressor -> "noise suppression"; else -> "echo cancelling" }
    }

    internal fun begin(code: String, onFinal: (String) -> Unit, onPartial: (String) -> Unit, onLevel: (Float) -> Unit, onError: (String) -> Unit) {
        val t = Thread {
            val gain = AutoGain()
            val buf = ShortArray(2048)
            var lastPartial = ""
            try {
                audio.startRecording()
                while (running) {
                    val n = audio.read(buf, 0, buf.size)
                    if (n < 0) { if (running) onError("The microphone could not be used. Is another app using it?"); break }
                    if (n == 0) continue
                    val peak = gain.apply(buf, n)
                    onLevel(AutoGain.level(peak))
                    if (recognizer.acceptWaveForm(buf, n)) {
                        lastPartial = ""
                        words(recognizer.result).takeIf { it.isNotBlank() }?.let { onFinal(tidy(code, it)) }
                    } else {
                        val p = words(recognizer.partialResult, "partial")
                        if (p.isNotBlank() && p != lastPartial) { lastPartial = p; onPartial(tidy(code, p)) }
                    }
                }
            } catch (e: Throwable) {
                if (running) onError(e.message ?: "Offline speech stopped.")
            } finally {
                runCatching { audio.stop() }
                runCatching { effects.forEach { it.release() } }
                runCatching { audio.release() }
                runCatching { recognizer.close() }
                runCatching { model.close() }
            }
        }
        worker = t
        t.isDaemon = true
        t.start()
    }

    /** Stops listening. The worker thread releases the microphone and the model itself when it ends. */
    fun stop() { running = false }

    companion object {
        private const val RATE = 16000

        /** Chinese and Japanese models put spaces between words, which the translator does not want. */
        fun tidy(code: String, text: String): String = (if (code == "zh" || code == "ja") text.replace(" ", "") else text).trim()

        /** Pulls the words out of the model's JSON reply ({"text": "..."}, or {"partial": "..."}). */
        fun words(json: String?, key: String = "text"): String =
            runCatching { JSONObject(json ?: "").optString(key) }.getOrDefault("")

        /**
         * Loads the model for [code] and starts listening. Loading takes a second or two, so call this off the main
         * thread. Returns null (after calling [onError]) if the model cannot be opened.
         */
        @SuppressLint("MissingPermission")
        fun start(
            ctx: Context, code: String,
            onFinal: (String) -> Unit, onPartial: (String) -> Unit, onError: (String) -> Unit,
            onLevel: (Float) -> Unit = {},
        ): VoskSession? {
            var model: Model? = null
            var audio: AudioRecord? = null
            return try {
                LibVosk.setLogLevel(LogLevel.WARNINGS)
                model = Model(VoskModels.dir(ctx, code).absolutePath)
                val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                audio = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 4, 16384))
                if (audio.state != AudioRecord.STATE_INITIALIZED) throw IllegalStateException("The microphone could not be opened.")
                val fx = buildList<android.media.audiofx.AudioEffect> {
                    val id = audio.audioSessionId
                    if (AutomaticGainControl.isAvailable()) runCatching { AutomaticGainControl.create(id)?.also { it.enabled = true } }.getOrNull()?.let(::add)
                    if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(id)?.also { it.enabled = true } }.getOrNull()?.let(::add)
                    if (AcousticEchoCanceler.isAvailable()) runCatching { AcousticEchoCanceler.create(id)?.also { it.enabled = true } }.getOrNull()?.let(::add)
                }
                val session = VoskSession(model, Recognizer(model, RATE.toFloat()), audio, fx)
                session.begin(code, onFinal, onPartial, onLevel, onError)
                session
            } catch (e: Throwable) {
                runCatching { audio?.release() }
                runCatching { model?.close() }
                onError("Could not start offline speech: ${e.message ?: e.javaClass.simpleName}")
                null
            }
        }
    }
}
