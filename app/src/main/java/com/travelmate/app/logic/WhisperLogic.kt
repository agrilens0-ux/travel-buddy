package com.travelmate.app.logic

import java.io.File
import java.security.MessageDigest
import kotlin.math.sqrt

/**
 * Pure helpers for "High accuracy listening" (Whisper). No Android here, so all of it is unit-tested on the PC.
 * Audio is 16 kHz, mono, 16-bit.
 */
object Vad {
    const val RATE = 16_000
    const val FRAME = 320                       // 20 ms
    const val MIN_LEVEL = 100.0                 // below this loudness (RMS, about -50 dBFS) a frame is never speech
    const val MIN_SPEECH_FRAMES = 8             // 160 ms of speech in total, or the clip is treated as silence
    const val PAD_FRAMES = 15                   // 300 ms kept before and after the speech

    fun rms(p: ShortArray, from: Int, len: Int): Double {
        if (len <= 0) return 0.0
        var s = 0.0
        for (i in from until from + len) { val v = p[i].toDouble(); s += v * v }
        return sqrt(s / len)
    }

    /** The loudness (RMS) of each 20 ms frame; a last short frame is included. */
    fun frameLevels(p: ShortArray): DoubleArray {
        val n = (p.size + FRAME - 1) / FRAME
        return DoubleArray(n) { rms(p, it * FRAME, minOf(FRAME, p.size - it * FRAME)) }
    }

    /** Speech threshold: well above the room noise (the quietest tenth of the clip), and never below [MIN_LEVEL]. */
    fun threshold(levels: DoubleArray): Double {
        if (levels.isEmpty()) return Double.MAX_VALUE
        val sorted = levels.sortedArray()
        val floor = sorted[(sorted.size * 0.1).toInt().coerceAtMost(sorted.size - 1)]
        return maxOf(MIN_LEVEL, floor * 3.0)
    }

    /**
     * The part of [pcm] that holds speech (with a little room before and after), or null when there is no real speech.
     * Near-silent audio must never reach Whisper: it invents sentences from silence.
     */
    fun trim(pcm: ShortArray): ShortArray? {
        val levels = frameLevels(pcm)
        val th = threshold(levels)
        val loud = levels.indices.filter { levels[it] >= th }
        if (loud.size < MIN_SPEECH_FRAMES) return null
        val from = (loud.first() - PAD_FRAMES).coerceAtLeast(0) * FRAME
        val to = minOf(pcm.size, (loud.last() + 1 + PAD_FRAMES) * FRAME)
        return pcm.copyOfRange(from, to)
    }

    fun toFloat(pcm: ShortArray): FloatArray = FloatArray(pcm.size) { pcm[it] / 32768f }
}

/**
 * Decides, while recording, when a spoken turn is over: speech has been heard and then a long enough pause follows.
 * A slow speaker gets a long pause ([endSilenceMs]). Feed it one 20 ms loudness at a time.
 */
class EndpointDetector(private val endSilenceMs: Int = 1_800, private val minSpeechMs: Int = 200, private val calibrationMs: Int = 300) {
    private var frames = 0
    private var calibSum = 0.0
    private var calibN = 0
    private var threshold = Vad.MIN_LEVEL
    private var speechFrames = 0
    private var quietRun = 0

    var heardSpeech = false
        private set

    /** True when speech started (real speech, not a click) at some point. */
    fun speechStarted() = heardSpeech

    /** True while the current frame is above the speech threshold. */
    var speaking = false
        private set

    /** Returns true when the turn has ended. */
    fun feed(level: Double): Boolean {
        frames++
        val calibFrames = calibrationMs / 20
        if (frames <= calibFrames) {                     // the first moments set the room-noise level
            calibSum += level; calibN++
            threshold = maxOf(Vad.MIN_LEVEL, calibSum / calibN * 3.0)
            // loud right from the start means the person is already talking: do not treat it as room noise
            if (level < threshold) return false
        }
        speaking = level >= threshold
        if (speaking) { speechFrames++; quietRun = 0; if (speechFrames * 20 >= minSpeechMs) heardSpeech = true }
        else quietRun++
        return heardSpeech && quietRun * 20 >= endSilenceMs
    }
}

/** Whisper listens to at most 30 seconds at a time: longer audio is cut into pieces, at a quiet moment where possible. */
object Segmenter {
    const val MAX_SAMPLES = 30 * Vad.RATE
    private const val SEARCH_SAMPLES = 5 * Vad.RATE      // look for the quietest moment in the last 5 s of a piece

    /** Splits [total] samples into consecutive ranges of at most [maxSamples]; [pcm] (optional) is used to cut at the quietest frame. */
    fun split(total: Int, pcm: ShortArray? = null, maxSamples: Int = MAX_SAMPLES): List<IntRange> {
        if (total <= 0) return emptyList()
        val out = ArrayList<IntRange>()
        var start = 0
        while (total - start > maxSamples) {
            var end = start + maxSamples
            if (pcm != null) {
                var best = Double.MAX_VALUE
                var at = end
                var f = end - Vad.FRAME
                val lowest = maxOf(start + maxSamples / 2, end - SEARCH_SAMPLES)
                while (f >= lowest) {
                    val r = Vad.rms(pcm, f, Vad.FRAME)
                    if (r < best) { best = r; at = f + Vad.FRAME }
                    f -= Vad.FRAME
                }
                end = at
            }
            out += start until end
            start = end
        }
        out += start until total
        return out
    }
}

/** Whisper's well-known inventions on silence or noise ("Thanks for watching", "[MUSIC]"...). They are dropped. */
object WhisperHallucinations {
    private val phrases = listOf(
        "thanks for watching", "thank you for watching", "thanks for watching and see you next time",
        "please subscribe", "like and subscribe", "subscribe to my channel", "subscribe to the channel", "see you in the next video",
        "subtitles by the amaraorg community", "subtitles by the amara org community",
        "transcribed by", "subtitles by", "wwwmoojiorg", "blank audio", "blankaudio",
        "you", "uh", "um", "hmm", "mm",
        "अगले वीडियो में मिलते हैं", "अगली वीडियो में मिलते हैं", "सब्सक्राइब करें", "चैनल को सब्सक्राइब करें", "वीडियो देखने के लिए धन्यवाद",
        "देखने के लिए धन्यवाद", "आपका बहुत बहुत धन्यवाद", "उपशीर्षक", "संगीत",
    )

    /** Letters and digits only, lower case: ignores punctuation, brackets and spacing so "[BLANK_AUDIO]" and "(Music)" match. */
    private fun plain(s: String) = buildString { for (c in s.lowercase()) if (c.isLetterOrDigit() || c == ' ' || (c in 'ऀ'..'ॿ' && c != '।' && c != '॥')) append(c) }.replace(Regex("\\s+"), " ").trim()

    /** Text with invented phrases removed: "" when nothing real was said. Runaway repeats ("no no no no no ...") are cut short. */
    fun clean(text: String): String {
        val t = text.trim()
        if (t.isEmpty()) return ""
        val whole = plain(t)
        if (whole.isEmpty() || whole in phrases.map(::plain)) return ""
        // a bracketed note on its own: "[Music]", "(applause)", "♪ ... ♪"
        if (Regex("^[\\[(♪*\\s].*[\\])♪*\\s]$").matches(t) && plain(t).split(' ').size <= 3) return ""
        return collapseRepeats(t)
    }

    /** Keeps at most 3 repeats in a row of the same word, or of the same short phrase repeated to the end. */
    internal fun collapseRepeats(t: String): String {
        val w = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        var run = 0
        for (i in w.indices) {
            if (i > 0 && plain(w[i]) == plain(w[i - 1])) run++ else run = 1
            if (run <= 3) out += w[i]
        }
        var r = out
        // a phrase of 2..6 words looped 4+ times at the end
        for (n in 2..6) {
            while (r.size >= n * 4 && (1..3).all { k -> (0 until n).all { j -> plain(r[r.size - 1 - j]) == plain(r[r.size - 1 - j - k * n]) } }) {
                r = ArrayList(r.subList(0, r.size - n))
            }
        }
        return r.joinToString(" ")
    }
}

/** Checking a downloaded model file against the size and SHA-256 it is meant to have. */
object ModelVerify {
    enum class Result { OK, MISSING, WRONG_SIZE, WRONG_CHECKSUM }

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { i ->
            val buf = ByteArray(256 * 1024)
            while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Cheap check (no hashing): used every time the model is about to be loaded. */
    fun quick(file: File, size: Long): Result = when {
        !file.isFile -> Result.MISSING
        file.length() != size -> Result.WRONG_SIZE
        else -> Result.OK
    }

    /** Full check: size, then SHA-256. Used once after a download. */
    fun full(file: File, size: Long, sha256: String): Result {
        val q = quick(file, size)
        if (q != Result.OK) return q
        return if (sha256(file).equals(sha256, ignoreCase = true)) Result.OK else Result.WRONG_CHECKSUM
    }
}
