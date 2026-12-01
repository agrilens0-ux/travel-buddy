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
import java.util.concurrent.TimeUnit

/**
 * Reminders for "Before you leave" tasks, sent through the same scheduler and notification channel as Plan reminders. Only the task's number
 * goes to the scheduler; its text is read from the encrypted database when the reminder fires, and a task that is already ticked stays silent.
 */
object TaskReminders {
    private const val CHANNEL = "reminders"
    private fun name(id: Long) = "task_$id"

    fun schedule(ctx: Context, id: Long, atMillis: Long, now: Long = System.currentTimeMillis()) {
        val delay = atMillis - now
        if (delay <= 0) return
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(
            name(id), ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<TaskReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).setInputData(workDataOf("id" to id)).build(),
        )
    }

    fun cancel(ctx: Context, id: Long) { WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork(name(id)) }

    suspend fun fire(ctx: Context, id: Long): Boolean {
        val app = ctx.applicationContext
        val item = AppDb.get(app).packing().list().firstOrNull { it.id == id } ?: return false
        if (item.done) return false
        val nm = NotificationManagerCompat.from(app)
        if (!nm.areNotificationsEnabled()) return false
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Plan reminders", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val public = NotificationCompat.Builder(app, CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle("Trip reminder").build()
        nm.notify(
            "task", 9000 + (id % 5000).toInt(),
            NotificationCompat.Builder(app, CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Before you leave").setContentText(item.text)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
                .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open).build(),
        )
        return true
    }
}

class TaskReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try { TaskReminders.fire(applicationContext, inputData.getLong("id", -1)); Result.success() } catch (e: Exception) { Result.retry() }
}
