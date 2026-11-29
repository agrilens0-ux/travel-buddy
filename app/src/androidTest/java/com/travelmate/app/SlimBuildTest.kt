package com.travelmate.app

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.travelmate.app.speech.WhisperNative
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The things the size work changed, checked on a real (shrunk) build: WebP photos, no JPEGs, and the downloaded listening engine. */
@RunWith(AndroidJUnit4::class)
class SlimBuildTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun photosAreWebpAndDecode() {
        val names = ctx.assets.list("destinations/img")!!.toList()
        assertTrue("photos packaged: ${names.size}", names.size >= 70)
        assertTrue("no jpg in the app", names.none { it.endsWith(".jpg") })
        for (n in listOf("rome.webp", "paris.webp")) {
            val b = ctx.assets.open("destinations/img/$n").use { BitmapFactory.decodeStream(it) }
            assertNotNull(n, b)
            assertTrue(n, b.width in 400..800)
        }
    }

    /** Absent engine is harmless; download from the pinned release, verify, read-only, load by path, and a JNI function is found. */
    @Test fun listeningEngineDownloadsAndLoads() {
        assertTrue("64-bit phone", WhisperNative.isSupported())
        WhisperNative.delete(ctx)
        assertFalse(WhisperNative.isReady(ctx))
        assertFalse("absent engine must not load", WhisperNative.load(ctx))
        val progress = java.util.concurrent.atomic.AtomicLong()
        runBlocking { WhisperNative.download(ctx, onlyUnmetered = false) { progress.addAndGet(it) } }
        val l = WhisperNative.lib()!!
        assertEquals(l.compressedBytes, progress.get())
        assertTrue(WhisperNative.isReady(ctx))
        val f = WhisperNative.file(ctx, l)
        assertEquals(l.bytes, f.length())
        assertFalse("read-only", f.canWrite())
        assertTrue(WhisperNative.load(ctx))
        // the sherpa classes load through the empty placeholder library in the APK, and their native functions come from the downloaded one
        val c = Class.forName("com.k2fsa.sherpa.onnx.OfflineRecognizer")
        val companion = c.getField("Companion").get(null)
        companion!!.javaClass.getMethod("prependAdspLibraryPath", String::class.java).invoke(companion, "/data/local/tmp")
        // delete returns the space
        WhisperNative.delete(ctx)
        assertFalse(WhisperNative.isReady(ctx))
        assertFalse(File(ctx.filesDir, "whisper-engine").walkTopDown().any { it.isFile })
    }
}
