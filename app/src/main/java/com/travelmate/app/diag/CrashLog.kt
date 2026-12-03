package com.travelmate.app.diag

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves the technical details of a crash on the phone, so a problem can be diagnosed without the traveller having a computer.
 * The report never leaves the phone by itself; the traveller can look at it, copy it or share it, and delete it.
 * It holds only the app version, phone model, Android version and the error's stack trace, not your data.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"
    private const val MAX_CHARS = 9000

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, thread, error) }
            previous?.uncaughtException(thread, error)       // let Android close the app as usual
        }
    }

    internal fun format(version: String, thread: String, error: Throwable, nowMillis: Long = System.currentTimeMillis()): String {
        val whenText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(nowMillis))
        val head = "Travel Buddy crash report\nTime: $whenText\nApp: $version\nPhone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\nThread: $thread\n\n"
        return redact(head + trace(error)).take(MAX_CHARS)
    }

    /** Error messages can quote what the traveller typed or saved (a bad number, a JSON or SQL snippet), so only structural ones are kept. */
    private val safeMessageTypes = setOf(
        "java.lang.NullPointerException", "java.lang.IndexOutOfBoundsException", "java.lang.ArrayIndexOutOfBoundsException",
        "java.lang.StringIndexOutOfBoundsException", "java.lang.ClassCastException", "java.lang.OutOfMemoryError", "java.lang.UnsatisfiedLinkError",
        "java.lang.NoSuchMethodError", "java.lang.NoClassDefFoundError", "java.lang.ClassNotFoundException", "java.util.ConcurrentModificationException",
        "java.lang.StackOverflowError", "java.lang.ArithmeticException",
    )

    /** The stack trace with every cause, class names and code lines only; messages of other errors are replaced by a note. */
    internal fun trace(error: Throwable): String = buildString {
        var t: Throwable? = error
        var depth = 0
        val seen = HashSet<Throwable>()
        while (t != null && seen.add(t) && depth < 6) {
            if (depth > 0) append("Caused by: ")
            append(t.javaClass.name)
            val m = t.message
            if (!m.isNullOrEmpty()) append(if (t.javaClass.name in safeMessageTypes) ": $m" else ": (message withheld)")
            append('\n')
            t.stackTrace.take(40).forEach { append("\tat ").append(it).append('\n') }
            t = t.cause; depth++
        }
    }

    /** An error message can quote what was being processed. API keys (sk-..., AIza...) and bearer tokens are blanked, so a shared report never holds one. */
    internal fun redact(text: String): String = text
        .replace(Regex("(?i)bearer\\s+\\S+"), "Bearer [key]")
        .replace(Regex("AIza[\\w-]{10,}|\\bsk-[\\w-]{10,}|\\bgsk_[\\w-]{10,}"), "[key]")

    private fun version(ctx: Context): String = runCatching {
        val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        "${p.versionName} (code ${if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode})"
    }.getOrDefault("unknown")

    private fun write(ctx: Context, thread: Thread, error: Throwable) {
        File(ctx.filesDir, FILE).writeText(format(version(ctx), thread.name, error))
    }

    /** The saved report, or null if the app has not crashed since it was last cleared. */
    fun read(ctx: Context): String? = File(ctx.filesDir, FILE).takeIf { it.isFile && it.length() > 0 }?.let { runCatching { it.readText() }.getOrNull() }

    fun clear(ctx: Context) { File(ctx.filesDir, FILE).delete() }
}

/** Installs the crash reporter before anything else runs. */
class TravelMateApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        com.travelmate.app.compare.AppVisibility.install(this)
        // Layer 2 of the Flights and hotels page: the live price card (compare/SearchManager does the work; nothing starts until the user taps)
        com.travelmate.app.ui.CompareLiveSlot.content = { q -> com.travelmate.app.ui.CompareLiveCard(q) }
    }
}
