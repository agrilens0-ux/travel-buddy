package com.travelmate.app.speech

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.travelmate.app.logic.Vad
import java.io.File

/** Turns a finished spoken clip into text, on the phone. */
interface WhisperEngine {
    val isReady: Boolean

    /** [pcm16k] is 16 kHz mono speech, at most 30 s. [languageHint] is a language code such as "hi" or "en", or "" to let the model decide. */
    fun transcribe(pcm16k: ShortArray, languageHint: String): String

    fun release()
}

/** Whisper through sherpa-onnx (Apache-2.0, runs ONNX Runtime). Create it off the main thread: loading takes seconds. */
class SherpaWhisperEngine(modelDir: File, entry: WhisperModels.Entry, threads: Int = defaultThreads()) : WhisperEngine {
    private var recognizer: OfflineRecognizer? = null
    private var language = "\u0000"            // not yet set

    private val config = OfflineRecognizerConfig().apply {
        featConfig = FeatureConfig(16_000, 80, 0f)
        modelConfig = OfflineModelConfig().apply {
            whisper = OfflineWhisperModelConfig().apply {
                encoder = File(modelDir, entry.encoder).absolutePath
                decoder = File(modelDir, entry.decoder).absolutePath
                this.language = ""
                task = "transcribe"
            }
            tokens = File(modelDir, entry.tokens).absolutePath
            numThreads = threads
            debug = false
            provider = "cpu"
            modelType = "whisper"
        }
        decodingMethod = "greedy_search"
    }

    init { recognizer = OfflineRecognizer(null, config) }

    override val isReady get() = recognizer != null

    @Synchronized
    override fun transcribe(pcm16k: ShortArray, languageHint: String): String {
        val r = recognizer ?: return ""
        if (languageHint != language) {
            config.modelConfig.whisper.language = languageHint
            r.setConfig(config)
            language = languageHint
        }
        val stream = r.createStream()
        return try {
            stream.acceptWaveform(Vad.toFloat(pcm16k), Vad.RATE)
            r.decode(stream)
            r.getResult(stream).text.trim()
        } finally { stream.release() }
    }

    @Synchronized
    override fun release() { recognizer?.release(); recognizer = null }

    companion object {
        fun defaultThreads() = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
    }
}

/** Keeps the loaded model in memory while a screen is listening, and frees the memory when it is done. */
object WhisperEngines {
    private var engine: WhisperEngine? = null
    private var loadedId: String? = null

    /** Loads (or reuses) the engine for [entry]. Throws if the model cannot be loaded; the caller then falls back to the normal engines. */
    @Synchronized
    fun get(ctx: Context, entry: WhisperModels.Entry): WhisperEngine {
        engine?.let { if (loadedId == entry.id && it.isReady) return it }
        release()
        // The native library is not in the app: it is downloaded with the model. Nothing from sherpa-onnx may be touched before it is loaded.
        if (!WhisperNative.load(ctx)) throw SpeechException("The listening engine is not on this phone. Switch Clearer listening on again to download it.")
        val e =SherpaWhisperEngine(WhisperModels.dir(ctx, entry.id), entry)
        engine = e; loadedId = entry.id
        return e
    }

    @Synchronized
    fun release() { runCatching { engine?.release() }; engine = null; loadedId = null }
}
