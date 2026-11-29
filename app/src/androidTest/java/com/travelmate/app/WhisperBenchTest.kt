package com.travelmate.app

import android.content.Context
import android.os.Debug
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.logic.Vad
import com.travelmate.app.logic.WhisperHallucinations
import com.travelmate.app.speech.SherpaWhisperEngine
import com.travelmate.app.speech.WhisperModels
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import org.junit.Test

/**
 * Measurement harness (not a pass/fail test). Looks in <app external files>/bench/ for:
 *   models/<small|base>/<model files>   (adb push from a PC copy, or the same files the app downloads)
 *   wav folder with cases.txt           (name|lang|expected text), plus speech made by the phone's own Text-to-speech
 * and writes bench/results.txt. Run: gradlew connectedDebugAndroidTest -Pwithx86 -Pandroid.testInstrumentationRunnerArguments.class=com.travelmate.app.WhisperBenchTest
 */
class WhisperBenchTest {
    private val ctx: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(ctx.filesDir, "bench")          // fill it with: adb push to /data/local/tmp, then run-as com.travelbuddy.app cp -r ... files/bench
    private val out = StringBuilder()
    private fun say(s: String) { Log.i("WhisperBench", s); out.appendLine(s) }

    private class Clip(val name: String, val lang: String, val expected: String, val pcm: ShortArray)

    private val tts = listOf(
        Triple("tts_en", "en", "Where is the nearest railway station, and how much is a ticket to the airport?"),
        Triple("tts_hi1", "hi", "मुझे स्टेशन जाना है, टिकट कितने का है?"),
        Triple("tts_hi2", "hi", "कृपया मुझे एक गिलास पानी और मेन्यू दीजिए।"),
    )

    @Test fun bench() {
        val clips = ArrayList<Clip>()
        // 1. real recorded public-domain speech
        File(root, "wav/cases.txt").takeIf { it.exists() }?.readLines()?.filter { it.contains('|') }?.forEach { line ->
            val (name, lang, exp) = line.split('|', limit = 3)
            File(root, "wav/$name.wav").takeIf { it.exists() }?.let { clips += Clip(name, lang, exp, readWav(it)) }
        }
        // 2. speech made by the phone's Text-to-speech (NOT real human speech)
        val synth = synthesize()
        for ((name, lang, text) in tts) for (speed in listOf(1.0f, 0.6f)) {
            val key = if (speed == 1.0f) name else name + "_slow"
            synth[key]?.let { clips += Clip(key, lang, text, it) }
        }
        say("device: ${android.os.Build.MODEL} abi=${android.os.Build.SUPPORTED_ABIS.first()} api=${android.os.Build.VERSION.SDK_INT} cpus=${Runtime.getRuntime().availableProcessors()}")
        say("clips: " + clips.joinToString { "${it.name}(${it.pcm.size / 16000.0}s)" })

        for (m in WhisperModels.catalog) {
            val dir = File(root, "models/${m.id}")
            if (!m.files.all { File(dir, it.name).length() == it.size }) { say("model ${m.id}: not on the device, skipped"); continue }
            val peak = PeakPss(); peak.start()
            val pssBefore = Debug.getPss()
            val t0 = System.nanoTime()
            val engine = SherpaWhisperEngine(dir, m)
            val loadMs = (System.nanoTime() - t0) / 1_000_000
            say("== model ${m.id} (${m.label}, ${m.mb} MB files): load ${loadMs} ms, PSS after load +${(Debug.getPss() - pssBefore) / 1024} MB")
            // first run warms up the native code; it is reported but marked
            var first = true
            for (c in clips) {
                for (variant in listOf("normal", "quiet")) {
                    val pcm = if (variant == "normal") c.pcm else quiet(c.pcm)
                    val gate = Vad.trim(pcm)
                    val t1 = System.nanoTime()
                    val raw = if (gate != null) engine.transcribe(gate, c.lang) else ""
                    val ms = (System.nanoTime() - t1) / 1_000_000
                    val text = WhisperHallucinations.clean(raw)
                    val wer = wer(c.expected, text)
                    say("${c.name} [${c.lang}] $variant: ${ms} ms${if (first) " (first run)" else ""}, WER ${"%.0f".format(wer * 100)}%, gate=${if (gate == null) "dropped as silence" else "${gate.size / 16} ms kept"}\n    expected: ${c.expected}\n    heard:    $text")
                    first = false
                }
            }
            // silence and noise: the gate must stop these, and show what Whisper alone would invent
            for ((label, pcm) in listOf("silence 5 s" to ShortArray(80000), "room noise 5 s" to noise(80000, 60))) {
                val gate = Vad.trim(pcm)
                val rawUngated = engine.transcribe(pcm, "en")
                say("$label: gate=${if (gate == null) "dropped (never sent to Whisper)" else "SENT"}; Whisper alone on it would say: \"$rawUngated\" -> after filter \"${WhisperHallucinations.clean(rawUngated)}\"")
            }
            peak.finish()
            say("peak PSS during ${m.id}: ${peak.max / 1024} MB")
            engine.release()
        }
        File(ctx.filesDir, "bench_results.txt").writeText(out.toString())      // read with: adb shell run-as com.travelbuddy.app cat files/bench_results.txt
    }

    private class PeakPss : Thread() {
        @Volatile var max = 0L
        @Volatile private var go = true
        override fun run() { while (go) { max = maxOf(max, Debug.getPss()); try { sleep(150) } catch (_: InterruptedException) {} } }
        fun finish() { go = false; join() }
    }

    private fun noise(n: Int, amp: Int, seed: Int = 7): ShortArray { val r = Random(seed); return ShortArray(n) { r.nextInt(-amp, amp + 1).toShort() } }

    /** The same speech at a tenth of the volume with light room noise: a whisper-like level. */
    private fun quiet(p: ShortArray): ShortArray {
        val r = Random(3)
        return ShortArray(p.size) { (p[it] * 0.1 + r.nextInt(-12, 13)).toInt().coerceIn(-32768, 32767).toShort() }
    }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() || it == ' ' || it in 'ऀ'..'ॿ' && it != '।' }.split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** Word error rate: edits needed / words expected. */
    private fun wer(expected: String, heard: String): Double {
        val a = norm(expected); val b = norm(heard)
        if (a.isEmpty()) return if (b.isEmpty()) 0.0 else 1.0
        val d = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in 0..a.size) d[i][0] = i
        for (j in 0..b.size) d[0][j] = j
        for (i in 1..a.size) for (j in 1..b.size) d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        return d[a.size][b.size].toDouble() / a.size
    }

    /** Makes speech with the phone's Text-to-speech, cached as 16 kHz wav files; returns what could be made. */
    private fun synthesize(): Map<String, ShortArray> {
        val res = HashMap<String, ShortArray>()
        val wavDir = File(ctx.cacheDir, "bench_wav").also { it.mkdirs() }       // the pushed folders belong to the shell user and are read-only to the app
        val needed = tts.flatMap { (n, _, _) -> listOf(n, n + "_slow") }
        if (needed.all { File(wavDir, "$it.wav").exists() }) { needed.forEach { res[it] = readWav(File(wavDir, "$it.wav")) }; return res }
        val ready = CountDownLatch(1)
        var engine: TextToSpeech? = null
        engine = TextToSpeech(ctx) { ready.countDown() }
        if (!ready.await(20, TimeUnit.SECONDS)) { say("TTS did not start"); return res }
        val e = engine!!
        say("TTS engine: ${e.defaultEngine}; voices: " + runCatching { e.voices.map { it.locale.toLanguageTag() }.distinct().sorted().joinToString() }.getOrDefault("?"))
        for ((name, lang, text) in tts) {
            val loc = if (lang == "hi") Locale("hi", "IN") else Locale("en", "IN")
            val r = e.setLanguage(loc)
            if (r < TextToSpeech.LANG_AVAILABLE) { say("TTS has no voice for ${loc.toLanguageTag()} (code $r): skipped $name"); continue }
            for (speed in listOf(1.0f, 0.6f)) {
                e.setSpeechRate(speed)
                val key = if (speed == 1.0f) name else name + "_slow"
                val f = File(ctx.cacheDir, "$key.raw.wav"); f.delete()
                val done = CountDownLatch(1)
                e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { done.countDown() }
                    @Deprecated("x") override fun onError(id: String?) { done.countDown() }
                })
                e.synthesizeToFile(text, null, f, key)
                done.await(30, TimeUnit.SECONDS)
                if (f.length() > 1000) {
                    val pcm = readWav(f)
                    writeWav16k(File(wavDir, "$key.wav"), pcm)
                    res[key] = pcm
                } else say("TTS produced nothing for $key")
            }
        }
        e.shutdown()
        return res
    }

    /** Reads a PCM16 wav (any rate, mono or stereo) and returns 16 kHz mono. */
    private fun readWav(f: File): ShortArray {
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        var rate = 16000; var ch = 1; var bits = 16; var dataAt = -1; var dataLen = 0
        var p = 12
        while (p + 8 <= b.limit()) {
            val id = String(ByteArray(4) { b.get(p + it) }); val len = b.getInt(p + 4)
            if (id == "fmt ") { ch = b.getShort(p + 10).toInt(); rate = b.getInt(p + 12); bits = b.getShort(p + 22).toInt() }
            if (id == "data") { dataAt = p + 8; dataLen = minOf(len.toLong() and 0xffffffffL, (b.limit() - dataAt).toLong()).toInt(); break }
            p += 8 + len + (len and 1)
        }
        require(dataAt >= 0 && bits == 16) { "unsupported wav ${f.name}" }
        val n = dataLen / 2 / ch
        val mono = ShortArray(n) { i -> var s = 0; for (c in 0 until ch) s += b.getShort(dataAt + (i * ch + c) * 2); (s / ch).toShort() }
        if (rate == 16000) return mono
        val outN = (n.toLong() * 16000 / rate).toInt()
        return ShortArray(outN) { i -> val x = i.toDouble() * rate / 16000; val i0 = x.toInt().coerceAtMost(n - 1); val i1 = (i0 + 1).coerceAtMost(n - 1); (mono[i0] + (mono[i1] - mono[i0]) * (x - i0)).toInt().toShort() }
    }

    private fun writeWav16k(f: File, p: ShortArray) {
        val b = ByteBuffer.allocate(44 + p.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + p.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(p.size * 2); p.forEach { b.putShort(it) }
        f.writeBytes(b.array())
    }
}
