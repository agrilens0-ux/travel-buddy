package com.travelmate.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.speech.SpeechException
import com.travelmate.app.speech.SpeechPrefs
import com.travelmate.app.speech.VoskModels
import com.travelmate.app.speech.VoskSession
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer

@RunWith(AndroidJUnit4::class)
class OfflineSpeechTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val testCtx get() = InstrumentationRegistry.getInstrumentation().context

    private fun zipOf(vararg entries: Pair<String, String>): File {
        val f = File(ctx.cacheDir, "t-${System.nanoTime()}.zip")
        ZipOutputStream(f.outputStream()).use { z -> entries.forEach { (n, c) -> z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() } }
        return f
    }

    @Test fun anUnsafeDownloadCannotWriteOutsideItsFolder() {
        val target = File(ctx.cacheDir, "slip-target").apply { deleteRecursively(); mkdirs() }
        val evil = File(ctx.cacheDir, "evil.txt").apply { delete() }
        val zip = zipOf("model/ok.txt" to "fine", "model/../../evil.txt" to "pwned")
        try { VoskModels.unzipSafely(zip, target); fail("must refuse a zip that escapes its folder") } catch (e: SpeechException) { assertTrue(e.message!!.contains("unsafe")) }
        assertFalse("nothing was written outside the folder", evil.exists())
    }

    @Test fun theTopFolderIsDroppedAndFilesLandInPlace() {
        val target = File(ctx.cacheDir, "ok-target").apply { deleteRecursively(); mkdirs() }
        VoskModels.unzipSafely(zipOf("vosk-model-x/am/final.mdl" to "A", "vosk-model-x/conf/model.conf" to "B"), target)
        assertEquals("A", File(target, "am/final.mdl").readText()); assertEquals("B", File(target, "conf/model.conf").readText())
    }

    @Test fun anUnreasonablyLargeUnpackIsRefused() {
        val target = File(ctx.cacheDir, "big-target").apply { deleteRecursively(); mkdirs() }
        try { VoskModels.unzipSafely(zipOf("m/a.bin" to "x".repeat(5000)), target, maxBytes = 1000); fail("should refuse") } catch (e: SpeechException) { assertTrue(e.message!!.contains("larger than expected")) }
    }

    @Test fun catalogIsConsistent() {
        assertEquals("no duplicate languages", VoskModels.catalog.size, VoskModels.catalog.map { it.code }.toSet().size)
        assertTrue(VoskModels.catalog.all { it.url.startsWith("https://") && it.zipMb in 20..200 })
        assertTrue(listOf("en", "vi", "hi", "zh", "ja", "ko", "es", "fr", "de").all { VoskModels.entry(it) != null })
        assertEquals(null, VoskModels.entry("th"))          // no small Thai model exists: the phone's speech service is used instead
        assertEquals("zhongwen", VoskSession.tidy("zh", "zhong wen"))
        assertEquals("tôi muốn đi", VoskSession.tidy("vi", "tôi muốn đi"))
        assertEquals("hello world", VoskSession.words("""{"text": "hello world"}"""))
        assertEquals("", VoskSession.words("not json"))
    }

    @Test fun speechChoosesOfflineOnlyWhenAModelIsInstalled() {
        SpeechPrefs.setMode(ctx, SpeechPrefs.AUTO)
        assertFalse(SpeechPrefs.useOffline(ctx, "th"))
        SpeechPrefs.setMode(ctx, SpeechPrefs.SYSTEM)
        assertFalse("'phone service' mode never uses the offline model", SpeechPrefs.useOffline(ctx, "en"))
        SpeechPrefs.setMode(ctx, SpeechPrefs.AUTO)
    }

    /** The real thing: download a model, then turn a spoken sentence into text with the recognition done on the phone. */
    @Test fun englishModelInstallsAndTranscribesSpeech() = runBlocking {
        VoskModels.delete(ctx, "en")
        assertFalse(VoskModels.isInstalled(ctx, "en"))
        val t0 = System.currentTimeMillis()
        withTimeout(420_000) { VoskModels.download(ctx, "en", onlyUnmetered = false) }
        println("SPEECH download+install took ${(System.currentTimeMillis() - t0) / 1000}s, on phone ${VoskModels.sizeOnDisk(ctx, "en") / 1048576} MB")
        assertTrue(VoskModels.isInstalled(ctx, "en"))
        assertTrue("progress is cleared afterwards", VoskModels.progress.value.isEmpty())
        assertTrue(File(ctx.cacheDir, "vosk-en.zip").exists().not())         // the zip is not left behind

        LibVosk.setLogLevel(LogLevel.WARNINGS)
        val wav = testCtx.assets.open("sample_en.wav").readBytes()
        val pcm = wav.copyOfRange(44, wav.size)
        val t1 = System.currentTimeMillis()
        val model = Model(VoskModels.dir(ctx, "en").absolutePath)
        val rec = Recognizer(model, 16000f)
        var i = 0
        while (i < pcm.size) { val n = minOf(4000, pcm.size - i); rec.acceptWaveForm(pcm.copyOfRange(i, i + n), n); i += n }
        val text = JSONObject(rec.finalResult).optString("text")
        rec.close(); model.close()
        println("SPEECH heard: '$text' (${(System.currentTimeMillis() - t1)} ms for ${pcm.size / 32000.0} s of audio)")
        val low = text.lowercase()
        assertTrue("did not hear 'bathroom': $text", "bathroom" in low)
        assertTrue("did not hear 'left': $text", "left" in low)

        VoskModels.delete(ctx, "en")
        assertFalse(VoskModels.isInstalled(ctx, "en"))
    }
}
