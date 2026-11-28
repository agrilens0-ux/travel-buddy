package com.travelmate.app.docs

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.travelmate.app.MainActivity
import com.travelmate.app.logic.CheckInLogic
import java.util.concurrent.TimeUnit

/**
 * The safety check-in clock. Only the deadline and which contact it is for are kept (in the app's private settings); the contact's name and
 * number are read from the encrypted database when needed, and no position is stored. When time is up a notification appears, and again
 * [CheckInLogic.FOLLOW_UP_MIN] minutes later if you have still not checked in. Like plan reminders it relies on the phone's scheduler, so it
 * can be a few minutes late on phones that save battery aggressively. The app never sends the message by itself.
 */
object CheckIn {
    private const val PREFS = "tm_checkin"
    private const val CHANNEL = "checkin"
    private const val FIRST = "checkin_1"
    private const val FOLLOW = "checkin_2"

    data class Active(val deadlineMillis: Long, val contactId: Long)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun active(ctx: Context): Active? {
        val p = prefs(ctx)
        val d = p.getLong("deadline", 0L)
        return if (d > 0L) Active(d, p.getLong("contact", 0L)) else null
    }

    fun start(ctx: Context, minutes: Int, contactId: Long, now: Long = System.currentTimeMillis()) {
        val m = CheckInLogic.clamp(minutes)
        setLastMinutes(ctx, m)
        setDeadline(ctx, now + m * 60_000L, contactId, now)
    }

    fun extend(ctx: Context, addMinutes: Int, now: Long = System.currentTimeMillis()) {
        val a = active(ctx) ?: return
        setDeadline(ctx, CheckInLogic.extended(a.deadlineMillis, now, addMinutes), a.contactId, now)
    }

    // ---- settings that stay when a check-in ends: on/off, the length you last chose, and whether it repeats ----

    /** The whole feature can be switched off; it is on by default. */
    fun enabled(ctx: Context): Boolean = prefs(ctx).getBoolean("enabled", true)

    /** Switching off also ends any running check-in, so nothing can notify you after you turned it off. */
    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("enabled", on).apply()
        if (!on) cancel(ctx)
    }

    /** Minutes of the last chosen check-in length (default 2 hours). */
    fun lastMinutes(ctx: Context): Int = CheckInLogic.clamp(prefs(ctx).getInt("minutes", 120))
    fun setLastMinutes(ctx: Context, minutes: Int) { prefs(ctx).edit().putInt("minutes", CheckInLogic.clamp(minutes)).apply() }

    /** When on, tapping "I'm okay" starts the same period again, until you stop it. */
    fun repeat(ctx: Context): Boolean = prefs(ctx).getBoolean("repeat", false)
    fun setRepeat(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("repeat", on).apply() }

    /**
     * "I'm okay". Ends this period; with repeat on, a new period of the same length begins at once. Returns the new deadline, or null when it ended.
     */
    fun confirm(ctx: Context, now: Long = System.currentTimeMillis()): Long? {
        val a = active(ctx) ?: return null
        if (!repeat(ctx) || !enabled(ctx)) { cancel(ctx); return null }
        start(ctx, lastMinutes(ctx), a.contactId, now)
        return active(ctx)?.deadlineMillis
    }

    /** "Stop": ends the check-in for good, including any repeat, and removes its notifications. */
    fun cancel(ctx: Context) {
        val app = ctx.applicationContext
        prefs(app).edit().remove("deadline").remove("contact").apply()
        WorkManager.getInstance(app).cancelUniqueWork(FIRST); WorkManager.getInstance(app).cancelUniqueWork(FOLLOW)
        NotificationManagerCompat.from(app).cancel(NOTIF_FIRST); NotificationManagerCompat.from(app).cancel(NOTIF_FOLLOW)
    }

    /** After a restart the scheduler can lose its list, so the check-in is set up again from the saved deadline. */
    fun reschedule(ctx: Context, now: Long = System.currentTimeMillis()) {
        val a = active(ctx) ?: return
        schedule(ctx, a.deadlineMillis, now)
    }

    private fun setDeadline(ctx: Context, deadline: Long, contactId: Long, now: Long) {
        prefs(ctx).edit().putLong("deadline", deadline).putLong("contact", contactId).apply()
        NotificationManagerCompat.from(ctx.applicationContext).cancel(NOTIF_FIRST); NotificationManagerCompat.from(ctx.applicationContext).cancel(NOTIF_FOLLOW)
        schedule(ctx, deadline, now)
    }

    private fun schedule(ctx: Context, deadline: Long, now: Long) {
        val wm = WorkManager.getInstance(ctx.applicationContext)
        fun one(name: String, at: Long, kind: Int) = wm.enqueueUniqueWork(
            name, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<CheckInWorker>()
                .setInitialDelay((at - now).coerceAtLeast(0L), TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("t" to deadline, "kind" to kind)).build(),
        )
        one(FIRST, deadline, 1)
        one(FOLLOW, deadline + CheckInLogic.FOLLOW_UP_MIN * 60_000L, 2)
    }

    const val NOTIF_FIRST = 4001
    const val NOTIF_FOLLOW = 4002

    /** Posts the notification for [kind] (1 = time is up, 2 = still nothing). Silent if the check-in was ended or changed meanwhile. */
    fun fire(ctx: Context, deadline: Long, kind: Int): Boolean {
        val app = ctx.applicationContext
        if (!enabled(app)) return false                       // switched off: a leftover job stays silent
        val a = active(app) ?: return false
        if (a.deadlineMillis != deadline) return false
        val nm = NotificationManagerCompat.from(app)
        if (!nm.areNotificationsEnabled()) return false
        app.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Safety check-in", NotificationManager.IMPORTANCE_HIGH))
        // opens straight to the SOS page, where "I'm okay" and the prepared text are
        val open = PendingIntent.getActivity(
            app, 41,
            Intent(app, MainActivity::class.java).setAction("com.travelmate.app.OPEN").putExtra("tm_group", "More").putExtra("tm_sub", "SOS")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val public = NotificationCompat.Builder(app, CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("Safety check-in").build()
        nm.notify(
            if (kind == 1) NOTIF_FIRST else NOTIF_FOLLOW,
            NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(if (kind == 1) "Safety check-in: time is up" else "Safety check-in: still no answer")
                .setContentText(if (kind == 1) "Tap to say you are okay, or to text your contact." else "Tap to text your contact now, or to say you are okay.")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
                .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true).setContentIntent(open).build(),
        )
        return true
    }
}

class CheckInWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { CheckIn.fire(applicationContext, inputData.getLong("t", 0L), inputData.getInt("kind", 1)) }
        return Result.success()
    }
}
