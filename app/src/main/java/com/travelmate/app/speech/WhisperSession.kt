package com.travelmate.app.speech

import android.content.Context
import com.travelmate.app.logic.AutoGain
import com.travelmate.app.logic.EndpointDetector
import com.travelmate.app.logic.Segmenter
import com.travelmate.app.logic.Vad
import com.travelmate.app.logic.WhisperHallucinations
import java.util.concurrent.Executors

/**
 * Listening for High accuracy mode: records from the microphone, finds where speech starts and ends, and gives each spoken piece
 * to Whisper once it is finished. Everything happens on the phone; the sound is only held in memory until it has been read.
 *
 * [continuous] false: one spoken turn, then it stops by itself (after a pause, after [finishNow], or at the length cap).
 * [continuous] true: keeps listening and delivers one text per spoken piece (Conversation mode).
 * Quiet or silent audio is never given to Whisper, and its known inventions on silence are dropped.
 */
class WhisperSession private constructor(
    private val mic: Mic, private val engine: WhisperEngine, private val hint: String, private val continuous: Boolean,
    private val endSilenceMs: Int,
    private val onText: (String) -> Unit, private val onLevel: (Float) -> Unit, private val onBusy: (Boolean) -> Unit, private val onError: (String) -> Unit,
    private val failPrefix: String = "High accuracy listening failed: ",
) {
    @Volatile private var running = true
    @Volatile private var finishRequested = false
    private val decoder = Executors.newSingleThreadExecutor { Thread(it, "whisper-decode").also { t -> t.isDaemon = true } }
    private val pending = java.util.concurrent.atomic.AtomicInteger(0)

    val audioNote: String get() = mic.note

    /** Ends the turn now and reads what was said so far (a second tap). In continuous mode this just stops. */
    fun finishNow() { if (continuous) cancel() else finishRequested = true }

    /** Stops listening and throws away any sound not yet read. */
    fun cancel() { running = false; finishRequested = false }

    private fun begin() {
        val t = Thread {
            val gain = AutoGain()
            var det = EndpointDetector(endSilenceMs)
            val frame = ShortArray(Vad.FRAME)
            var utter = ShortArray(Vad.RATE * 32)
            var len = 0
            try {
                mic.audio.startRecording()
                while (running) {
                    // read exactly one 20 ms frame
                    var got = 0
                    while (got < frame.size && running) {
                        val n = mic.audio.read(frame, got, frame.size - got)
                        if (n < 0) { if (running) onError("The microphone could not be used. Is another app using it?"); running = false; break }
                        got += n
                    }
                    if (!running) break
                    val peak = gain.apply(frame, frame.size)
                    onLevel(AutoGain.level(peak))
                    if (len + frame.size > utter.size) utter = utter.copyOf(utter.size * 2)
                    System.arraycopy(frame, 0, utter, len, frame.size); len += frame.size

                    val ended = det.feed(Vad.rms(frame, 0, frame.size))
                    val full = len >= Segmenter.MAX_SAMPLES - Vad.RATE            // nearly 30 s: cut here
                    // before any speech, only keep the last half second (room to catch the start of the first word)
                    if (!det.heardSpeech && !det.speaking && len > Vad.RATE * 2) {
                        val keep = Vad.RATE / 2
                        System.arraycopy(utter, len - keep, utter, 0, keep); len = keep
                    }
                    if (ended || full || finishRequested) {
                        val piece = utter.copyOf(len)
                        if (continuous) {
                            submit(piece); len = 0; det = EndpointDetector(endSilenceMs)
                            if (finishRequested) finishRequested = false
                        } else {
                            running = false
                            mic.close()
                            onLevel(0f)
                            submit(piece)
                        }
                    }
                }
            } catch (e: Throwable) {
                if (running) onError("Listening stopped: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                running = false
                mic.close()
                decoder.shutdown()          // pieces already handed over are still read; the callers ignore results of a cancelled turn
            }
        }
        t.isDaemon = true
        t.start()
    }

    /** Hands a finished piece to the decoder thread, so recording carries on while Whisper reads it. */
    private fun submit(pcm: ShortArray) {
        pending.incrementAndGet()
        onBusy(true)
        decoder.execute {
            try {
                val text = transcribePiece(pcm)
                if (!continuous || text.isNotBlank()) onText(text)
            } catch (e: Throwable) {
                onError("$failPrefix${e.message ?: e.javaClass.simpleName}")
            } finally {
                if (pending.decrementAndGet() == 0) onBusy(false)
            }
        }
    }

    private fun transcribePiece(pcm: ShortArray): String {
        val speech = Vad.trim(pcm) ?: return ""                      // near-silence: never sent to Whisper
        val out = ArrayList<String>()
        for (r in Segmenter.split(speech.size, speech)) {
            val part = speech.copyOfRange(r.first, r.last + 1)
            if (Vad.trim(part) == null) continue
            val t = WhisperHallucinations.clean(engine.transcribe(part, hint))
            if (t.isNotBlank()) out += t
        }
        return out.joinToString(" ").trim()
    }

    companion object {
        /**
         * Loads the model and starts listening. Loading takes a few seconds, so call this off the main thread. Returns null (after
         * calling [onError]) if the model or the microphone cannot be opened, so the caller can fall back to the normal engines.
         * Callbacks arrive on background threads.
         */
        fun start(
            ctx: Context, entry: WhisperModels.Entry?, languageHint: String, continuous: Boolean,
            onText: (String) -> Unit, onLevel: (Float) -> Unit, onBusy: (Boolean) -> Unit, onError: (String) -> Unit,
            endSilenceMs: Int = if (continuous) 1_200 else 1_800,
            engineOverride: WhisperEngine? = null,
            failPrefix: String = "High accuracy listening failed: ",
        ): WhisperSession? {
            val engine = try { engineOverride ?: WhisperEngines.get(ctx, entry!!) } catch (e: Throwable) {
                onError("Could not load the high accuracy model: ${e.message ?: e.javaClass.simpleName}"); return null
            }
            val mic = try { Mic.open() } catch (e: Throwable) { onError(e.message ?: "The microphone could not be opened."); return null }
            return WhisperSession(mic, engine, languageHint, continuous, endSilenceMs, onText, onLevel, onBusy, onError, failPrefix).also { it.begin() }
        }
    }
}
