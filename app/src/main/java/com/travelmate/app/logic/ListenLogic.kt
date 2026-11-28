package com.travelmate.app.logic

import kotlin.math.abs

/**
 * The numbers used to make listening more patient. They are hints: the phone's own speech service is free to ignore some of
 * them (many versions of Google's service do), so they help but never guarantee anything.
 */
object SpeechTuning {
    /** How long a pause may last before the phone's service decides you are done. Slow speakers need a long one. */
    const val COMPLETE_SILENCE_MS = 3_000L
    /** How long a pause may last when what was heard already looks like a full sentence. */
    const val POSSIBLY_COMPLETE_SILENCE_MS = 2_500L
    /** The shortest turn the service should accept before it may stop (stops very short cut-offs). */
    const val MINIMUM_LENGTH_MS = 2_500L
    /** How many guesses to ask for, so the most confident one can be chosen. */
    const val MAX_RESULTS = 5
    /** Offline model: how long to wait after a finished phrase before closing the turn (a pause is not the end). */
    const val OFFLINE_END_PAUSE_MS = 2_200L
}

/** Chooses the best guess out of the several the recogniser returns. */
object BestResult {
    /**
     * The guess with the highest confidence. Blank guesses are ignored. When the service gave no scores (or scores that do not
     * match the guesses, or all -1/0 meaning "unknown"), the first non-blank guess is used, because services list their best first.
     */
    fun pick(candidates: List<String>?, scores: FloatArray?): String? {
        val list = candidates.orEmpty()
        if (list.none { it.isNotBlank() }) return null
        if (scores != null && scores.size == list.size && scores.any { it > 0f }) {
            var best = -1
            for (i in list.indices) {
                if (list[i].isBlank()) continue
                if (best == -1 || scores[i] > scores[best]) best = i
            }
            if (best >= 0) return list[best].trim()
        }
        return list.first { it.isNotBlank() }.trim()
    }
}

/** When to quietly listen again instead of telling you it failed. */
object SpeechRetry {
    /** After the first listen fails to catch anything, this many more tries are made automatically. */
    const val MAX_RETRIES = 2
    const val DELAY_MS = 350L

    const val CATCH_FAIL = "I did not catch that. Please say it again, a little closer to the microphone."
    const val RETRYING = "I did not catch that, listening again…"

    /**
     * True when the service heard nothing ([noMatchOrTimeout]) and nothing was heard earlier this turn, and we still have tries
     * left. [attempt] is how many automatic retries were already made.
     */
    fun shouldRetry(noMatchOrTimeout: Boolean, heardAnything: Boolean, attempt: Int): Boolean =
        noMatchOrTimeout && !heardAnything && attempt < MAX_RETRIES
}

/**
 * Lifts quiet speech (slow talkers, whispers) before the offline model hears it, and leaves normal speech alone. The gain
 * eases up slowly and drops at once when it gets loud, so it never clips a sudden shout or pumps up silence. Raising a very quiet
 * voice also raises the room noise, so this helps near a microphone and cannot rescue a whisper from across a room.
 */
class AutoGain(private val target: Int = 12_000, private val maxGain: Float = 8f, private val noiseFloor: Int = 120) {
    var gain = 1f
        private set

    /** Applies the gain to the first [n] samples of [buf] in place, and returns the peak of the input (before the gain). */
    fun apply(buf: ShortArray, n: Int): Int {
        var peak = 0
        for (i in 0 until n) { val a = abs(buf[i].toInt()); if (a > peak) peak = a }
        if (peak >= noiseFloor) {
            val wanted = (target.toFloat() / peak).coerceIn(1f, maxGain)
            gain = if (wanted < gain) wanted else minOf(wanted, gain * 1.1f)      // louder: drop at once; quieter: ease up
        }
        if (gain > 1.001f) for (i in 0 until n) buf[i] = (buf[i] * gain).toInt().coerceIn(-32768, 32767).toShort()
        return peak
    }

    companion object {
        /** A 0..1 loudness for the on-screen orb from a peak sample value. */
        fun level(peak: Int): Float = (peak / 8_000f).coerceIn(0f, 1f)
    }
}
