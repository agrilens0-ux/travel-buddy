package com.travelmate.app.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognizer
import com.travelmate.app.logic.CameraOverlay
import com.travelmate.app.logic.Det
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlinx.coroutines.tasks.await

/** What one analysed frame found. [w] x [h] is the size of the upright picture the blocks are measured in. */
class LiveFrame(val dets: List<Det>, val w: Int, val h: Int, val script: Ocr.Script, val millis: Long)

/**
 * Reads text in camera frames, a few times a second, on a background thread. Frames that arrive while a reading is still running
 * (or too soon after the last one) are dropped and closed straight away; no frame is kept after it was read.
 * The camera frames stay on the phone: this uses only the on-device reader.
 */
class LiveScan(private val onFrame: (LiveFrame) -> Unit, private val onError: (Ocr.Script, Throwable) -> Unit) : ImageAnalysis.Analyzer {
    companion object {
        /** About 2.8 readings per second at most. */
        const val MIN_GAP_MS = 350L
        /** Frames are asked at about this size on the long edge: enough for signs, light on memory and battery. */
        const val LONG_EDGE = 1280
        /** The thread the camera hands frames to (never the main thread). */
        val executor: ExecutorService get() = worker
        private val worker: ExecutorService by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "live-scan").apply { isDaemon = true } } }
    }

    // one shared worker thread for the whole app (it sleeps when idle); a running reading can always finish and close its frame
    private val exec: ExecutorService get() = worker
    private val main = Handler(Looper.getMainLooper())
    private val readers = HashMap<Ocr.Script, TextRecognizer>()
    @Volatile var script: Ocr.Script = Ocr.Script.LATIN
    @Volatile private var busy = false
    @Volatile private var closed = false
    private var lastStart = 0L

    /** Average reading time of the last frames, for the speed report. */
    @Volatile var avgMillis = 0L

    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val media = image.image
        if (closed || busy || media == null || now - lastStart < MIN_GAP_MS) { image.close(); return }
        busy = true; lastStart = now
        val sc = script
        val rot = image.imageInfo.rotationDegrees
        val upW = if (rot % 180 == 0) image.width else image.height
        val upH = if (rot % 180 == 0) image.height else image.width
        val reader = synchronized(readers) { if (closed) null else readers.getOrPut(sc) { Ocr.recognizer(sc) } }
        if (reader == null) { busy = false; image.close(); return }
        try {
            reader.process(InputImage.fromMediaImage(media, rot)).addOnCompleteListener(exec) { t ->
                try {
                    if (t.isSuccessful && !closed) {
                        val raw = Ocr.detections(t.result)
                        val dets = raw.map { d -> d.copy(bg = CameraOverlay.sampleBackground(d, upW, upH) { x, y -> yuvPixel(image, x, y, upW, upH, rot) }) }
                        val ms = SystemClock.elapsedRealtime() - now
                        avgMillis = if (avgMillis == 0L) ms else (avgMillis * 3 + ms) / 4
                        val f = LiveFrame(dets, upW, upH, sc, ms)
                        main.post { if (!closed) onFrame(f) }
                    } else if (!t.isSuccessful) {
                        val e = t.exception ?: RuntimeException("read failed")
                        main.post { if (!closed) onError(sc, e) }
                    }
                } finally { image.close(); busy = false }
            }
        } catch (e: Throwable) { image.close(); busy = false; main.post { onError(sc, e) } }
    }

    /** Stops reading and releases every reader. Safe to call more than once. */
    fun close() {
        closed = true
        synchronized(readers) { readers.values.forEach { runCatching { it.close() } }; readers.clear() }
    }

    private fun yuvPixel(img: ImageProxy, x: Int, y: Int, upW: Int, upH: Int, rot: Int): Int? {
        val (rx, ry) = CameraOverlay.uprightToRaw(x, y, upW, upH, rot)
        if (rx < 0 || ry < 0 || rx >= img.width || ry >= img.height) return null
        return try {
            val p = img.planes
            val yy = p[0].buffer.get(ry * p[0].rowStride + rx).toInt() and 0xFF
            val u = p[1].buffer.get((ry / 2) * p[1].rowStride + (rx / 2) * p[1].pixelStride).toInt() and 0xFF
            val v = p[2].buffer.get((ry / 2) * p[2].rowStride + (rx / 2) * p[2].pixelStride).toInt() and 0xFF
            CameraOverlay.yuvToArgb(yy, u, v)
        } catch (e: Exception) { null }
    }
}

/** Reading one still picture (a capture or a gallery photo) at a higher size than the live frames. */
object StillScan {
    /** The most pixels kept on the long edge for a still: sharp enough to read small print, bounded for memory. */
    const val LONG_EDGE = 2000

    suspend fun detect(bitmap: Bitmap, script: Ocr.Script): List<Det> {
        val rec = Ocr.recognizer(script)
        return try {
            val res = rec.process(InputImage.fromBitmap(bitmap, 0)).await()
            Ocr.detections(res).map { d -> d.copy(bg = CameraOverlay.sampleBackground(d, bitmap.width, bitmap.height) { x, y -> bitmap.getPixel(x, y) }) }
        } finally { rec.close() }
    }

    fun rotated(src: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return src
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }

    /** Loads a picked picture, scaled down to [LONG_EDGE] and turned upright using its EXIF tag. Null if it cannot be read. */
    fun load(ctx: android.content.Context, uri: Uri): Bitmap? = try {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= LONG_EDGE) sample *= 2
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        val deg = cr.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90; ExifInterface.ORIENTATION_ROTATE_180 -> 180; ExifInterface.ORIENTATION_ROTATE_270 -> 270; else -> 0
            }
        } ?: 0
        bmp?.let { scaleDown(rotated(it, deg)) }
    } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }

    fun scaleDown(b: Bitmap): Bitmap {
        val long = maxOf(b.width, b.height)
        if (long <= LONG_EDGE) return b
        val k = LONG_EDGE.toFloat() / long
        val out = Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)
        if (out !== b) b.recycle()
        return out
    }
}
