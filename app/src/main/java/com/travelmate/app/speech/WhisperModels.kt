package com.travelmate.app.speech

import android.content.Context
import com.travelmate.app.logic.FreeSpace
import com.travelmate.app.logic.ModelVerify
import com.travelmate.app.ui.Net
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/**
 * The optional "High accuracy listening" speech models (OpenAI Whisper, MIT licence). They are NOT part of the app: each is
 * downloaded only when the user asks, checked against a fixed SHA-256, and can be deleted at any time. Hosted free on Hugging Face
 * (csukuangfj/sherpa-onnx-whisper-*, pinned revisions: the ONNX int8 conversion of the official OpenAI weights).
 */
object WhisperModels {
    data class FileSpec(val name: String, val size: Long, val sha256: String)

    data class Entry(val id: String, val label: String, val note: String, val repo: String, val revision: String, val files: List<FileSpec>) {
        val totalBytes get() = files.sumOf { it.size }
        val mb get() = (totalBytes / 1_048_576L).toInt()
        fun url(f: FileSpec) = "https://huggingface.co/$repo/resolve/$revision/${f.name}"
        val encoder get() = files[0].name
        val decoder get() = files[1].name
        val tokens get() = files[2].name
    }

    val catalog: List<Entry> = listOf(
        Entry(
            "small", "Standard", "Best accuracy here, and better with accents. Needs a fairly recent phone.",
            "csukuangfj/sherpa-onnx-whisper-small", "8f3c18b358db4d1f2fc1eae49d75cd20989e4309",
            listOf(
                FileSpec("small-encoder.int8.onnx", 112_442_483, "4cbe7b22fa9026b843b60a68640c747de05bafb1a11b57edc0e66c232d9f33a9"),
                FileSpec("small-decoder.int8.onnx", 262_226_114, "acad50b5c782696e91b55914cc5ab4f756f1532f76e22aa6fc615f39fb69a8ee"),
                FileSpec("small-tokens.txt", 816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
            ),
        ),
        Entry(
            "base", "Light", "Smaller and faster, but clearly weaker, especially for Hindi. Use it only if the phone is slow.",
            "csukuangfj/sherpa-onnx-whisper-base", "bb53ee204431c90d314c1cc08d28d23e5b7927cc",
            listOf(
                FileSpec("base-encoder.int8.onnx", 29_120_534, "0b8fb1304b6109976038efff5ace81720e00386f3ff6b54ee8c75291ca0a1e11"),
                FileSpec("base-decoder.int8.onnx", 130_672_026, "9759d217388a01b3a4c7c15533201067b48ae819c4daafc8624e64b9409dc02d"),
                FileSpec("base-tokens.txt", 816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
            ),
        ),
    )

    /** A part-way file can be continued only while it is shorter than the whole file. */
    fun resumable(partBytes: Long, totalBytes: Long) = partBytes < totalBytes

    fun entry(id: String?): Entry? = catalog.firstOrNull { it.id == id }

    /** Download progress 0..100 of the model being fetched (by id), or -1 while checking it. Absent when idle. */
    val progress = MutableStateFlow<Map<String, Int>>(emptyMap())

    private fun setProgress(id: String, p: Int?) { progress.value = if (p == null) progress.value - id else progress.value + (id to p) }

    fun dir(ctx: Context, id: String) = File(File(ctx.filesDir, "whisper"), id)

    /** The model's files are present with the right size (the hash was checked at download time). */
    fun filesPresent(ctx: Context, id: String): Boolean {
        val e = entry(id) ?: return false
        return e.files.all { ModelVerify.quick(File(dir(ctx, id), it.name), it.size) == ModelVerify.Result.OK }
    }

    /** Ready to use: the model files AND the downloaded listening engine (see [WhisperNative]) are both there. Checked before every load. */
    fun isInstalled(ctx: Context, id: String): Boolean = filesPresent(ctx, id) && WhisperNative.isReady(ctx)

    fun installed(ctx: Context): List<String> = catalog.map { it.id }.filter { isInstalled(ctx, it) }

    /** Bytes of the model files plus the engine file, as they are on the phone now. */
    fun sizeOnDisk(ctx: Context, id: String): Long = dir(ctx, id).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Deletes the model. When no other model is left the engine file goes too, so the app's size returns to normal. */
    fun delete(ctx: Context, id: String) {
        WhisperEngines.release()
        dir(ctx, id).deleteRecursively(); File(ctx.filesDir, "whisper/$id.part").deleteRecursively()
        if (catalog.none { filesPresent(ctx, it.id) }) WhisperNative.delete(ctx)
    }

    /**
     * Downloads and verifies model [id]. Checks the free space first, shows progress through [progress], continues an interrupted
     * download, and throws [SpeechException] with plain words on any problem. Cancelling the coroutine stops it (the part is kept).
     */
    suspend fun download(ctx: Context, id: String, onlyUnmetered: Boolean = true) = withContext(Dispatchers.IO) {
        val e = entry(id) ?: throw SpeechException("Unknown speech model.")
        if (isInstalled(ctx, id)) return@withContext
        if (!WhisperNative.isSupported()) throw SpeechException("Clearer listening needs a 64-bit phone, so it is not available on this one.")
        val modelPresent = filesPresent(ctx, id)
        val engineBytes = WhisperNative.bytesToDownload(ctx)                 // 0 when the engine is already on the phone
        val modelBytes = if (modelPresent) 0L else e.totalBytes
        if (onlyUnmetered && !Net.unmetered(ctx)) throw SpeechException("Connect to Wi-Fi to download ${(engineBytes + modelBytes) / 1_000_000} MB, or allow mobile data.")
        if (!Net.online(ctx)) throw SpeechException("No internet connection.")
        val staging = File(ctx.filesDir, "whisper/$id.part").also { if (!modelPresent) it.mkdirs() }
        val have = if (modelPresent) e.totalBytes else e.files.sumOf { f -> File(staging, f.name).takeIf { it.isFile }?.length() ?: 0L }
        try {
            FreeSpace.require(ctx, e.totalBytes - have, "the ${e.label} speech model")
        } catch (ex: com.travelmate.app.logic.DownloadException) { throw SpeechException(ex.message ?: "Not enough free space.") }
        try {
            setProgress(id, 0)
            val grand = (engineBytes + modelBytes).coerceAtLeast(1L)       // progress covers the engine first, then the model
            if (engineBytes > 0) {
                var got = 0L
                WhisperNative.download(ctx, onlyUnmetered) { n -> got += n; setProgress(id, (got * 100 / grand).toInt()) }
            }
            if (modelPresent) return@withContext
            var done = engineBytes
            for (f in e.files) {
                val part = File(staging, f.name)
                if (ModelVerify.full(part, f.size, f.sha256) == ModelVerify.Result.OK) { done += f.size; continue }       // finished earlier
                if (!resumable(part.length(), f.size)) part.delete()       // full size but wrong checksum (or too big): start again, a Range past the end would answer 416 forever
                var from = part.length()
                val c = URL(e.url(f)).openConnection() as HttpURLConnection
                c.connectTimeout = 20_000; c.readTimeout = 60_000; c.instanceFollowRedirects = true
                if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
                val code = c.responseCode
                if (code == 200 && from > 0) { part.delete(); from = 0 }                      // the server ignored the resume request
                else if (code != 200 && code != 206) throw SpeechException("The speech model server answered $code. Try again later.")
                c.inputStream.use { input ->
                    java.io.FileOutputStream(part, from > 0).use { out ->
                        val buf = ByteArray(128 * 1024); var last = -1; var got = from
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); got += n
                            val pct = ((done + got) * 100 / grand).toInt()
                            if (pct != last) { last = pct; setProgress(id, pct) }
                        }
                    }
                }
                setProgress(id, -1)
                when (ModelVerify.full(part, f.size, f.sha256)) {
                    ModelVerify.Result.OK -> done += f.size
                    else -> { part.delete(); throw SpeechException("A downloaded speech file did not match its checksum and was removed. Try again.") }
                }
            }
            val target = dir(ctx, id)
            target.deleteRecursively()
            if (!staging.renameTo(target)) throw SpeechException("Could not save the speech model.")
        } catch (ex: SpeechException) { throw ex
        } catch (ex: IOException) { throw SpeechException("The download was interrupted (${ex.javaClass.simpleName}). Try again and it will continue.")
        } finally { setProgress(id, null) }
    }
}

/** The user's choices for High accuracy listening. Off by default; the existing engines stay the default and the fallback. */
object WhisperPrefs {
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences("tm_speech", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = com.travelmate.app.BuildConfig.CLEARER_LISTENING && p(ctx).getBoolean("whisper_on", false)
    fun setEnabled(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("whisper_on", on).apply() }
    fun model(ctx: Context): String = p(ctx).getString("whisper_model", "small") ?: "small"
    fun setModel(ctx: Context, id: String) { p(ctx).edit().putString("whisper_model", id).apply() }

    /** The model to use now: switched on and downloaded. Null means "use the normal engines". */
    fun activeModel(ctx: Context): WhisperModels.Entry? {
        if (!enabled(ctx)) return null
        return WhisperModels.entry(model(ctx))?.takeIf { WhisperModels.isInstalled(ctx, it.id) }
    }
}
