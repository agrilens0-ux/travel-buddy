package com.travelmate.app.speech

import android.content.Context
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService

/** Turns microphone sound into text on the phone, with no internet. Only text comes out; the sound is never kept. */
class VoskSession private constructor(private val model: Model, private val service: SpeechService) {

    fun stop() {
        runCatching { service.stop() }
        runCatching { service.shutdown() }
        runCatching { model.close() }
    }

    companion object {
        private const val RATE = 16000f

        /** Chinese and Japanese models put spaces between words, which the translator does not want. */
        fun tidy(code: String, text: String): String = (if (code == "zh" || code == "ja") text.replace(" ", "") else text).trim()

        /** Pulls the words out of the model's JSON reply ({"text": "..."}, or {"partial": "..."}). */
        fun words(json: String?, key: String = "text"): String =
            runCatching { JSONObject(json ?: "").optString(key) }.getOrDefault("")

        /**
         * Loads the model for [code] and starts listening. Loading takes a second or two, so call this off the main
         * thread. Returns null (after calling [onError]) if the model cannot be opened.
         */
        fun start(
            ctx: Context, code: String,
            onFinal: (String) -> Unit, onPartial: (String) -> Unit, onError: (String) -> Unit,
        ): VoskSession? {
            return try {
                LibVosk.setLogLevel(LogLevel.WARNINGS)
                val model = Model(VoskModels.dir(ctx, code).absolutePath)
                val service = SpeechService(Recognizer(model, RATE), RATE)
                service.startListening(object : RecognitionListener {
                    override fun onPartialResult(hypothesis: String?) { words(hypothesis, "partial").takeIf { it.isNotBlank() }?.let { onPartial(tidy(code, it)) } }
                    override fun onResult(hypothesis: String?) { words(hypothesis).takeIf { it.isNotBlank() }?.let { onFinal(tidy(code, it)) } }
                    override fun onFinalResult(hypothesis: String?) { words(hypothesis).takeIf { it.isNotBlank() }?.let { onFinal(tidy(code, it)) } }
                    override fun onError(exception: Exception?) { onError(exception?.message ?: "Offline speech stopped.") }
                    override fun onTimeout() {}
                })
                VoskSession(model, service)
            } catch (e: Throwable) {
                onError("Could not start offline speech: ${e.message ?: e.javaClass.simpleName}")
                null
            }
        }
    }
}
