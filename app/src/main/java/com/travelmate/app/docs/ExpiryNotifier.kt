package com.travelmate.app.docs

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.travelmate.app.MainActivity
import com.travelmate.app.data.AppDb
import com.travelmate.app.logic.ExpiryLogic
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Sends a reminder as each document gets close to expiry (180, 90, 30 and 7 days, on the day, and once
 * after). Each stage is sent once. The notification never shows the document number, and on the lock
 * screen it only says "Document reminder".
 */
object ExpiryNotifier {
    private const val CHANNEL = "documents"
    private const val PREFS = "tm_expiry"

    /** Returns how many reminders were posted. Always uses the real database, never the decoy. */
    suspend fun run(ctx: Context, today: LocalDate = LocalDate.now()): Int {
        val app = ctx.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val docs = AppDb.get(app).documents().all().first()
        val nm = NotificationManagerCompat.from(app)
        var sent = 0

        // forget reminder history for documents that no longer exist
        val live = docs.map { "doc_${it.id}" }.toSet()
        prefs.all.keys.filter { it.startsWith("doc_") && it !in live }.forEach { prefs.edit().remove(it).apply() }

        for (d in docs) {
            val expiry = d.expiryDay ?: continue
            val days = ExpiryLogic.daysLeft(expiry, today)
            val last = if (prefs.contains("doc_${d.id}")) prefs.getInt("doc_${d.id}", Int.MAX_VALUE) else null
            val stage = ExpiryLogic.thresholdToNotify(days, ExpiryLogic.announcedStage(days, last)) ?: continue
            if (!nm.areNotificationsEnabled()) continue     // try again on the next run, once allowed

            ensureChannel(app)
            nm.notify("doc", 2000 + (d.id % 5000).toInt(), build(app, "${d.title}: ${ExpiryLogic.describe(expiry, today).lowercase()}"))
            prefs.edit().putInt("doc_${d.id}", stage).apply()
            sent++
        }
        sent += runTripPassportAlerts(app, docs, prefs, nm, today)
        return sent
    }

    /**
     * A passport that expires before a trip ends, or soon after it ("trip dates + 6 months"), is announced once per trip. The text only
     * compares dates and says to check the destination's own rule; it never states a universal rule.
     */
    private fun runTripPassportAlerts(
        app: Context, docs: List<com.travelmate.app.data.DocumentItem>, prefs: android.content.SharedPreferences,
        nm: NotificationManagerCompat, today: LocalDate,
    ): Int {
        val store = com.travelmate.app.data.TripStore(app)
        val links = store.links()
        val trips = store.list().filter { t -> !t.archived && t.endDay?.isBefore(today) == false && t.startDay?.isBefore(today.plusDays(366)) != false }
        val liveKeys = HashSet<String>()
        var sent = 0
        for (t in trips) for (d in com.travelmate.app.logic.TripMath.documentsFor(t, docs, links)) {
            val key = "pp_${d.id}_${t.id}_${d.expiryDay}"
            liveKeys += key
            val text = com.travelmate.app.logic.DocFields.passportTripAlert(d, t, today) ?: continue
            if (prefs.getBoolean(key, false) || !nm.areNotificationsEnabled()) continue
            ensureChannel(app)
            nm.notify("trippass", 7000 + ((d.id * 31 + t.id.hashCode()) and 0xFFF).toInt(), build(app, "$text (${t.name})"))
            prefs.edit().putBoolean(key, true).apply()
            sent++
        }
        prefs.all.keys.filter { it.startsWith("pp_") && it !in liveKeys }.forEach { prefs.edit().remove(it).apply() }
        return sent
    }

    private fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Document reminders", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun build(ctx: Context, text: String): Notification {
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val publicVersion = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Document reminder").build()
        return NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Document reminder")
            .setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
    }

    fun schedule(ctx: Context) {
        WorkManager.getInstance(ctx.applicationContext).enqueueUniquePeriodicWork(
            "doc_expiry", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DocExpiryWorker>(1, TimeUnit.DAYS).build(),
        )
    }
}

class DocExpiryWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        ExpiryNotifier.run(applicationContext)
        runCatching { BackupNudger.run(applicationContext) }           // a problem with the backup reminder must never block the document reminders
        Result.success()
    }
    catch (e: Exception) { Result.retry() }
}
