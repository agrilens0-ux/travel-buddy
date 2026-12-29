package com.travelmate.app.speech

import android.content.Context
import android.os.Build
import android.os.Process
import com.travelmate.app.logic.DownloadException
import com.travelmate.app.logic.FreeSpace
import com.travelmate.app.ui.Net
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.Inflater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The native engine of "Clearer listening" (sherpa-onnx, Apache-2.0). It is NOT inside the app: the app ships only the small Kotlin
 * classes and an empty placeholder library (see app/tools/make_stub_so.py). The real library is fetched when the user switches the
 * feature on, from the official sherpa-onnx release (an Android library file of the pinned version 2.0.3). Only the one file for this
 * phone is fetched (a ranged download of that file inside the release archive, about 9 MB), unpacked, checked against the SHA-256
 * pinned below, made read-only (Android 14 refuses to load writable code files) and loaded with System.load from the app's private folder.
 *
 * Every entry point is safe to call when the engine is absent: [isReady] is false and [load] returns false, so callers fall back to
 * the normal listening instead of crashing.
 */
object WhisperNative {
    /** One library file inside the release archive. [dataOffset] is where its (deflate-compressed) bytes start in the archive. */
    data class Lib(val abi: String, val dataOffset: Long, val compressedBytes: Long, val bytes: Long, val sha256: String)

    const val VERSION = "2.0.3"
    const val ARCHIVE_URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-static-link-onnxruntime-2.0.3.aar"
    private const val FILE_NAME = "libsherpa-onnx-jni.so"

    val libs = listOf(
        Lib("arm64-v8a", 242_406, 9_307_383, 24_914_464, "ef745a6a58fb5c4825aa636ce1f976166da09f85026ccddefedc5423186fa1b5"),
        Lib("x86_64", 29_642_884, 10_355_204, 28_177_728, "62cb846f66d0f1945c7d9378bae6443e0c8c7b459bf3bc0c53ec49e5787ab9e4"),        // PC emulator only
    )

    /** The library for this phone, or null when this phone cannot use it (32-bit phones). */
    fun lib(): Lib? {
        if (!Process.is64Bit()) return null
        val abi = Build.SUPPORTED_64_BIT_ABIS.firstOrNull() ?: return null
        return libs.firstOrNull { it.abi == abi }
    }

    /** False in a build made for Google Play, which may not download native code (see build.gradle.kts, CLEARER_LISTENING). */
    fun isSupported() = com.travelmate.app.BuildConfig.CLEARER_LISTENING && lib() != null

    /** What switching the feature on adds to the phone, in whole MB (1 MB = 1,000,000 bytes), from the real file sizes. */
    fun installedMb(l: Lib? = lib()): Int = if (l == null) 0 else ((l.bytes + 500_000) / 1_000_000).toInt()
    fun downloadMb(l: Lib? = lib()): Int = if (l == null) 0 else ((l.compressedBytes + 500_000) / 1_000_000).toInt()

    private fun dir(ctx: Context, l: Lib) = File(File(ctx.filesDir, "whisper-engine"), l.abi)
    fun file(ctx: Context, l: Lib) = File(dir(ctx, l), FILE_NAME)
    private fun part(ctx: Context, l: Lib) = File(File(ctx.filesDir, "whisper-engine"), "${l.abi}.part")

    /** Cheap check (size only; the hash was checked when it was unpacked). */
    fun isReady(ctx: Context): Boolean {
        val l = lib() ?: return false
        val f = file(ctx, l)
        return f.isFile && f.length() == l.bytes
    }

    /** Bytes still to download for the engine (0 when it is ready or cannot be used here); counts a part-way download. */
    fun bytesToDownload(ctx: Context): Long {
        val l = lib() ?: return 0
        if (isReady(ctx)) return 0
        return l.compressedBytes - part(ctx, l).length().coerceIn(0, l.compressedBytes)
    }

    @Volatile private var loaded = false

    /**
     * Loads the downloaded library into this process. Call it before the first use of any com.k2fsa.sherpa class. False means the engine
     * is absent or refused to load (the caller then uses the normal listening); it never throws.
     */
    @Synchronized
    fun load(ctx: Context): Boolean {
        if (loaded) return true
        val l = lib() ?: return false
        if (!isReady(ctx)) return false
        return try {
            val f = file(ctx, l)
            // A native library cannot be caught if it is damaged (the app would just die), so check the pinned hash again right before loading
            if (!sha256Matches(f, l.sha256)) { delete(ctx); return false }
            if (f.canWrite()) f.setReadOnly()
            System.load(f.absolutePath)
            loaded = true
            true
        } catch (t: Throwable) { false }
    }

    /** Removes the engine file. (A copy already loaded stays in memory until the app is closed, which is harmless.) */
    fun delete(ctx: Context) {
        for (l in libs) { dir(ctx, l).deleteRecursively(); part(ctx, l).delete() }
    }

    /**
     * Fetches, unpacks and verifies the engine; does nothing when it is ready. [onBytes] gets the number of bytes just downloaded.
     * Continues a part-way download. Throws [SpeechException] with plain words on any problem.
     */
    suspend fun download(ctx: Context, onlyUnmetered: Boolean = true, onBytes: (Long) -> Unit = {}) = withContext(Dispatchers.IO) {
        val l = lib() ?: throw SpeechException("Clearer listening needs a 64-bit phone, so it is not available on this one.")
        if (isReady(ctx)) return@withContext
        if (onlyUnmetered && !Net.unmetered(ctx)) throw SpeechException("Connect to Wi-Fi to download ${downloadMb(l)} MB, or allow mobile data.")
        if (!Net.online(ctx)) throw SpeechException("No internet connection.")
        val part = part(ctx, l).also { it.parentFile?.mkdirs() }
        if (part.length() > l.compressedBytes) part.delete()
        try {
            FreeSpace.require(ctx, (l.compressedBytes - part.length()) + l.bytes, "the listening engine")
        } catch (ex: DownloadException) { throw SpeechException(ex.message ?: "Not enough free space.") }
        try {
            var from = part.length()
            if (from < l.compressedBytes) {
                val c = URL(ARCHIVE_URL).openConnection() as HttpURLConnection
                c.connectTimeout = 20_000; c.readTimeout = 60_000; c.instanceFollowRedirects = true
                c.setRequestProperty("Range", "bytes=${l.dataOffset + from}-${l.dataOffset + l.compressedBytes - 1}")
                val code = c.responseCode
                if (code != 206) throw SpeechException(if (code == 200) "The download server does not support partial downloads. Try again later." else "The download server answered $code. Try again later.")
                c.inputStream.use { input ->
                    FileOutputStream(part, from > 0).use { out ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); onBytes(n.toLong())
                        }
                    }
                }
            }
            if (part.length() != l.compressedBytes) throw SpeechException("The download was interrupted. Try again and it will continue.")
            val target = file(ctx, l)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "$FILE_NAME.tmp")
            if (!inflateVerified(part, tmp, l.bytes, l.sha256)) {
                tmp.delete(); part.delete()
                throw SpeechException("The downloaded listening engine did not match its checksum and was removed. Try again.")
            }
            tmp.setReadOnly()
            target.delete()
            if (!tmp.renameTo(target)) { tmp.delete(); throw SpeechException("Could not save the listening engine.") }
            part.delete()
        } catch (ex: SpeechException) { throw ex
        } catch (ex: IOException) { throw SpeechException("The download was interrupted (${ex.javaClass.simpleName}). Try again and it will continue.") }
    }

    /** True when [f] has exactly the SHA-256 [sha256]. */
    fun sha256Matches(f: File, sha256: String): Boolean = try {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input -> val buf = ByteArray(256 * 1024); while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        md.digest().joinToString("") { "%02x".format(it) }.equals(sha256, ignoreCase = true)
    } catch (e: IOException) { false }

    /** Unpacks a raw-deflate file into [dst] and returns true only if it has exactly [size] bytes and the SHA-256 [sha256]. */
    fun inflateVerified(src: File, dst: File, size: Long, sha256: String): Boolean {
        val inf = Inflater(true)
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        try {
            src.inputStream().use { input ->
                FileOutputStream(dst).use { out ->
                    val inBuf = ByteArray(64 * 1024); val outBuf = ByteArray(256 * 1024)
                    while (!inf.finished()) {
                        if (inf.needsInput()) { val n = input.read(inBuf); if (n < 0) return false; inf.setInput(inBuf, 0, n) }
                        val got = inf.inflate(outBuf)
                        if (got > 0) { out.write(outBuf, 0, got); md.update(outBuf, 0, got); total += got }
                        else if (inf.needsDictionary()) return false
                        if (total > size) return false
                    }
                }
            }
        } catch (e: java.util.zip.DataFormatException) { return false
        } finally { inf.end() }
        return total == size && md.digest().joinToString("") { "%02x".format(it) }.equals(sha256, ignoreCase = true)
    }
}
