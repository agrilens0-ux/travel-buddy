package com.travelmate.app.diag

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Why Android last stopped this app. The crash reporter only catches ordinary app errors; Android itself records the other
 * endings too: killed for low memory, a crash inside a native engine (speech, maps), not responding, too much resource use.
 * Needs Android 11 or newer; on older phones it simply reports nothing. Stays on the phone like the crash report.
 */
object ExitReasons {
    data class Exit(val whenMillis: Long, val reason: String, val description: String, val memoryMb: Long, val importance: Int = 0)

    private const val PREFS = "tm_diag"
    private const val KEY_DISMISSED = "exits_dismissed_at"

    /** The endings worth reporting. Normal ones (you closed it, the system swapped it out) are left out. */
    internal val interesting = setOf("CRASH", "CRASH_NATIVE", "ANR", "LOW_MEMORY", "EXCESSIVE_RESOURCE_USAGE", "INITIALIZATION_FAILURE", "SIGNALED", "FREEZER")

    internal fun format(exits: List<Exit>, nowMillis: Long = System.currentTimeMillis()): String {
        if (exits.isEmpty()) return ""
        val fmt = SimpleDateFormat("EEE d MMM HH:mm", Locale.US)
        return buildString {
            append("Android's record of why Travel Buddy stopped:\n")
            exits.forEach { e ->
                append("• ").append(fmt.format(Date(e.whenMillis))).append(": ").append(explain(e.reason))
                if (e.memoryMb > 0) append(" (using ").append(e.memoryMb).append(" MB)")
                if (e.description.isNotBlank()) append(" - ").append(e.description.take(160))
                append('\n')
            }
        }.trimEnd()
    }

    internal fun explain(reason: String) = when (reason) {
        "CRASH" -> "the app crashed"
        "CRASH_NATIVE" -> "a crash inside a built-in engine (speech, maps or translation)"
        "ANR" -> "the app stopped responding"
        "LOW_MEMORY" -> "the phone ran low on memory and closed the app"
        "EXCESSIVE_RESOURCE_USAGE" -> "Android closed it for using too much battery or memory"
        "INITIALIZATION_FAILURE" -> "the app failed to start"
        "SIGNALED" -> "the app was killed by the system"
        "FREEZER" -> "Android froze and closed the app in the background"
        else -> reason.lowercase().replace('_', ' ')
    }

    private fun name(reason: Int) = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        else -> if (Build.VERSION.SDK_INT >= 31 && reason == ApplicationExitInfo.REASON_FREEZER) "FREEZER" else "OTHER"
    }

    /** Unexpected endings in the last 3 days that you have not dismissed, newest first. */
    fun recent(ctx: Context, nowMillis: Long = System.currentTimeMillis()): List<Exit> {
        if (Build.VERSION.SDK_INT < 30) return emptyList()
        val since = maxOf(nowMillis - 3L * 86_400_000L, ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_DISMISSED, 0L))
        return runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.getHistoricalProcessExitReasons(ctx.packageName, 0, 8)
                .filter { it.timestamp > since }
                .map { Exit(it.timestamp, name(it.reason), it.description.orEmpty(), it.rss / 1024, it.importance) }
                .filter { it.reason in interesting }
                .filter { !isSystemSideBroadcastKill(it) }
                .filter { !isIdleMemoryReclaim(it) }
        }.getOrDefault(emptyList())
    }

    /** Android's own note "can't deliver broadcast" means the process was already being stopped (for example while the app was being updated or force-stopped), not an error inside the app. */
    internal fun isSystemSideBroadcastKill(e: Exit) = e.reason == "CRASH" && e.description.contains("deliver broadcast", ignoreCase = true)

    /** Android clearing an idle, cached app out of memory is normal on every phone (nobody was using it), not a problem to report. */
    internal fun isIdleMemoryReclaim(e: Exit) = e.reason == "LOW_MEMORY" && e.importance >= ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED

    fun report(ctx: Context): String = format(recent(ctx))

    /** The traveller has seen it: do not show these endings again. */
    fun dismiss(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_DISMISSED, System.currentTimeMillis()).apply()
    }
}
