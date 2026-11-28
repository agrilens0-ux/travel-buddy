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
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Event
import com.travelmate.app.data.EventDao
import com.travelmate.app.logic.Reminders
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Reminders for plan items, 15 minutes before they start. Only the event's number is handed to the
 * background scheduler; the title is read from the encrypted database when the reminder fires, so
 * nothing about your plans is stored in the scheduler's own (unencrypted) storage.
 */
object EventReminders {
    private const val CHANNEL = "reminders"
    private fun name(id: Long) = "ev_$id"

    fun schedule(ctx: Context, id: Long, eventMillis: Long, now: Long = System.currentTimeMillis()) {
        val delay = Reminders.delayMillis(eventMillis, now) ?: return
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(
            name(id), ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<EventReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("id" to id, "t" to eventMillis))
                .build(),
        )
    }

    fun cancel(ctx: Context, id: Long) { WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork(name(id)) }

    /** Saves the event and sets its reminder in one step. */
    suspend fun add(ctx: Context, dao: EventDao, e: Event, remind: Boolean = true): Long {
        val id = dao.insert(e)
        if (remind) schedule(ctx, id, e.timeMillis)
        return id
    }

    suspend fun delete(ctx: Context, dao: EventDao, e: Event) { cancel(ctx, e.id); dao.delete(e) }

    /** Re-creates every upcoming reminder (e.g. after a restart or restoring a backup). */
    suspend fun rescheduleAll(ctx: Context, dao: EventDao, events: List<Event>) {
        val now = System.currentTimeMillis()
        events.filter { it.timeMillis > now }.forEach { schedule(ctx, it.id, it.timeMillis, now) }
    }

    /** Posts the reminder for one event. Returns true if a notification was shown. */
    suspend fun fire(ctx: Context, id: Long, now: Long = System.currentTimeMillis(), expectedMillis: Long? = null): Boolean {
        val app = ctx.applicationContext
        val e = AppDb.get(app).events().byId(id) ?: return false          // deleted since: nothing to say
        // a leftover job from before the data was erased or restored may point at a NEW event that reuses the number: stay silent then
        if (expectedMillis != null && e.timeMillis != expectedMillis) return false
        if (e.timeMillis < now - 10 * 60_000L) return false                // long past: stale
        val nm = NotificationManagerCompat.from(app)
        if (!nm.areNotificationsEnabled()) return false
        app.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Plan reminders", NotificationManager.IMPORTANCE_HIGH))
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(e.timeMillis))
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val public = NotificationCompat.Builder(app, CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle("Plan reminder").build()
        nm.notify(
            3000 + (id % 5000).toInt(),
            NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(e.title)
                .setContentText("Starts at $time (${Reminders.describeLead(e.timeMillis, now)})" + if (e.notes.isNotBlank()) " · ${e.notes}" else "")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
                .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open).build(),
        )
        return true
    }
}

class EventReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        EventReminders.fire(applicationContext, inputData.getLong("id", -1), expectedMillis = inputData.getLong("t", -1L).takeIf { it >= 0 }); Result.success()
    } catch (e: Exception) { Result.retry() }
}
