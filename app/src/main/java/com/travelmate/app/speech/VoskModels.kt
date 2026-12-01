package com.travelmate.app.speech

import android.content.Context
import com.travelmate.app.ui.Net
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

class SpeechException(message: String) : Exception(message)

/**
 * Offline speech recognition models. Each is downloaded once for the languages you choose and then works with no
 * internet at all. They are open-source models (Vosk) hosted at alphacephei.com. A model is only kept while you want it.
 */
object VoskModels {
    /** [zipMb] is the download size. The model takes roughly twice that once unpacked. */
    data class Entry(val code: String, val model: String, val zipMb: Int) {
        val url get() = "https://alphacephei.com/vosk/models/$model.zip"
        val onPhoneMb get() = zipMb * 2
    }

    /** Language codes match the translation packs (ISO 639-1). */
    val catalog: List<Entry> = listOf(
        Entry("en", "vosk-model-small-en-us-0.15", 39), Entry("vi", "vosk-model-small-vn-0.4", 32), Entry("hi", "vosk-model-small-hi-0.22", 42),
        Entry("zh", "vosk-model-small-cn-0.22", 42), Entry("ja", "vosk-model-small-ja-0.22", 47), Entry("ko", "vosk-model-small-ko-0.22", 83),
        Entry("es", "vosk-model-small-es-0.42", 38), Entry("fr", "vosk-model-small-fr-0.22", 40), Entry("de", "vosk-model-small-de-0.15", 44),
        Entry("ru", "vosk-model-small-ru-0.22", 44), Entry("pt", "vosk-model-small-pt-0.3", 31), Entry("tr", "vosk-model-small-tr-0.3", 35),
        Entry("it", "vosk-model-small-it-0.22", 47), Entry("nl", "vosk-model-small-nl-0.22", 39), Entry("pl", "vosk-model-small-pl-0.22", 51),
        Entry("ar", "vosk-model-small-ar-0.3", 100), Entry("fa", "vosk-model-small-fa-0.42", 51), Entry("uk", "vosk-model-small-uk-v3-small", 137),
        Entry("te", "vosk-model-small-te-0.42", 58), Entry("gu", "vosk-model-small-gu-0.42", 103), Entry("ca", "vosk-model-small-ca-0.4", 41),
        Entry("cs", "vosk-model-small-cs-0.4-rhasspy", 44),
    )

    fun entry(code: String): Entry? = catalog.firstOrNull { it.code == code }

    /** download progress per language: 0-100, or -1 while unpacking */
    val progress = MutableStateFlow<Map<String, Int>>(emptyMap())

    private fun root(ctx: Context) = File(ctx.filesDir, "vosk")
    fun dir(ctx: Context, code: String) = File(root(ctx), code)

    fun isInstalled(ctx: Context, code: String): Boolean =
        dir(ctx, code).let { File(it, "am/final.mdl").exists() && File(it, "conf/model.conf").exists() }

    fun installed(ctx: Context): Set<String> = catalog.map { it.code }.filter { isInstalled(ctx, it) }.toSet()

    fun sizeOnDisk(ctx: Context, code: String): Long = dir(ctx, code).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun delete(ctx: Context, code: String) { dir(ctx, code).deleteRecursively() }

    private fun setProgress(code: String, value: Int?) {
        progress.value = if (value == null) progress.value - code else progress.value + (code to value)
    }

    /**
     * Downloads and installs the model for [code]. Throws [SpeechException] with a plain message on any problem,
     * and leaves nothing half-installed behind.
     */
    suspend fun download(ctx: Context, code: String, onlyUnmetered: Boolean) = withContext(Dispatchers.IO) {
        val e = entry(code) ?: throw SpeechException("Offline speech is not available for this language yet. The phone's own speech service will be used.")
        if (isInstalled(ctx, code)) return@withContext
        if (onlyUnmetered && !Net.unmetered(ctx)) throw SpeechException("Connect to Wi-Fi to download ${e.zipMb} MB, or allow mobile data.")
        if (!Net.online(ctx)) throw SpeechException("No internet connection.")
        val needed = e.zipMb * 3L * 1024 * 1024
        if (ctx.filesDir.usableSpace < needed) throw SpeechException("Not enough free space. About ${e.zipMb * 3} MB is needed while installing.")

        val zip = File(ctx.cacheDir, "vosk-$code.zip")
        val staging = File(root(ctx), "$code.tmp")
        try {
            setProgress(code, 0)
            val c = URL(e.url).openConnection() as HttpURLConnection
            c.connectTimeout = 20_000; c.readTimeout = 60_000; c.instanceFollowRedirects = true
            if (c.responseCode !in 200..299) throw SpeechException("The speech model server answered ${c.responseCode}. Try again later.")
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                zip.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024); var done = 0L; var last = -1
                    while (true) {
                        currentCoroutineContext().ensureActive()           // leaving the screen or pressing Cancel really stops the download
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        val pct = if (total > 0) (done * 100 / total).toInt() else 0
                        if (pct != last) { last = pct; setProgress(code, pct) }
                    }
                }
            }
            setProgress(code, -1)
            staging.deleteRecursively(); staging.mkdirs()
            unzipSafely(zip, staging)
            if (!File(staging, "am/final.mdl").exists() || !File(staging, "conf/model.conf").exists())
                throw SpeechException("The downloaded speech model was incomplete. Try again.")
            dir(ctx, code).deleteRecursively()
            if (!staging.renameTo(dir(ctx, code))) throw SpeechException("Could not save the speech model.")
        } catch (ex: SpeechException) { throw ex
        } catch (ex: IOException) { throw SpeechException("The download was interrupted (${ex.javaClass.simpleName}). Try again.")
        } finally {
            zip.delete(); staging.deleteRecursively(); setProgress(code, null)
        }
    }

    /**
     * Unpacks a model zip into [target], dropping the zip's top folder. Refuses any entry that would be written
     * outside [target] (a "zip slip" attack) and any zip that unpacks to an unreasonable size.
     */
    internal fun unzipSafely(zip: File, target: File, maxBytes: Long = 700L * 1024 * 1024) {
        val base = target.canonicalPath + File.separator
        var written = 0L
        try { unzipInto(zip, target, base, maxBytes) { written += it; written } }
        catch (e: java.util.zip.ZipException) { throw SpeechException("The download contained an unsafe or damaged file and was rejected.") }
    }

    private fun unzipInto(zip: File, target: File, base: String, maxBytes: Long, count: (Int) -> Long) {
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                val rel = entry.name.replace('\\', '/').substringAfter('/', "")
                if (rel.isEmpty()) continue
                val out = File(target, rel)
                if (!out.canonicalPath.startsWith(base)) throw SpeechException("The download contained an unsafe file and was rejected.")
                if (entry.isDirectory) { out.mkdirs(); continue }
                out.parentFile?.mkdirs()
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = zin.read(buf); if (n < 0) break
                        if (count(n) > maxBytes) throw SpeechException("The download was larger than expected and was rejected.")
                        o.write(buf, 0, n)
                    }
                }
            }
        }
    }
}

/** How listening picks its engine. */
object SpeechPrefs {
    const val AUTO = "auto"       // offline model if installed, otherwise the phone's speech service
    const val OFFLINE = "offline" // only the offline model
    const val SYSTEM = "system"   // Online: the best online listening first, offline engines only as the fallback
    const val ONLINE = SYSTEM

    fun mode(ctx: Context): String = ctx.applicationContext.getSharedPreferences("tm_speech", Context.MODE_PRIVATE).getString("mode", AUTO) ?: AUTO
    fun setMode(ctx: Context, m: String) { ctx.applicationContext.getSharedPreferences("tm_speech", Context.MODE_PRIVATE).edit().putString("mode", m).apply() }

    /** True if listening in [code] should use the offline model. */
    fun useOffline(ctx: Context, code: String): Boolean = mode(ctx) != SYSTEM && VoskModels.isInstalled(ctx, code)
}
