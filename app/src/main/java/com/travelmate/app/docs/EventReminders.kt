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
import com.travelmate.app.data.PlanExtraStore
import com.travelmate.app.logic.PlanExtra
import com.travelmate.app.logic.PlanLogic
import com.travelmate.app.logic.Reminders
import java.text.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Reminders for plan items. An item may have several (3 hours, 45 minutes, 1 day before...), a repeating item gets its next few
 * occurrences scheduled and the rest as each one passes, and an optional "time to leave" alert (an estimate). All are one-time background jobs
 * set for an absolute instant (start minus the lead), so they fire at the right moment in any time zone and across a clock change.
 * Only the event's number and times are handed to the scheduler; the title is read from the encrypted database when a reminder fires, so
 * nothing about your plans is stored in the scheduler's own (unencrypted) storage. A cancelled item has no reminders.
 */
object EventReminders {
    private const val CHANNEL = "reminders"
    const val KIND_START = "start"
    const val KIND_LEAVE = "leave"
    private fun tag(id: Long) = "evp_$id"
    /** The first start with the old 15-minute reminder keeps the original job name, so older code and tests still find it. */
    private fun name(id: Long, first: Long, occ: Long, lead: Int, kind: String) =
        if (kind == KIND_LEAVE) "ev_${id}_${occ}_leave" else if (lead == PlanLogic.DEFAULT_LEAD && occ == first) "ev_$id" else "ev_${id}_${occ}_$lead"

    private fun enqueue(ctx: Context, name: String, id: Long, occ: Long, lead: Int, kind: String, fireAt: Long, now: Long, policy: ExistingWorkPolicy) {
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(
            name, policy,
            OneTimeWorkRequestBuilder<EventReminderWorker>()
                .setInitialDelay((fireAt - now).coerceAtLeast(0L), TimeUnit.MILLISECONDS)
                .addTag(tag(id))
                .setInputData(workDataOf("id" to id, "t" to occ, "lead" to lead, "kind" to kind))
                .build(),
        )
    }

    /** One reminder set (the old way): [leads] minutes before [eventMillis]. */
    fun schedule(ctx: Context, id: Long, eventMillis: Long, now: Long = System.currentTimeMillis(), leads: List<Int> = listOf(PlanLogic.DEFAULT_LEAD)) {
        // an older version's job (before this had several) is replaced, not doubled
        WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork("ev_$id")
        PlanLogic.reminderTimes(eventMillis, leads, now).forEach { (lead, at) ->
            enqueue(ctx, name(id, eventMillis, eventMillis, lead, KIND_START), id, eventMillis, lead, KIND_START, at, now, ExistingWorkPolicy.REPLACE)
        }
    }

    /**
     * Sets every reminder of a Plan item: each lead for its next few occurrences, plus the leave alert. Cancelled items get none.
     * [replace] true clears the item's old jobs first (after an edit); false keeps jobs already waiting (a restart, or the next occurrence after one fired).
     */
    fun scheduleItem(ctx: Context, e: Event, x: PlanExtra, now: Long = System.currentTimeMillis(), replace: Boolean = true) {
        if (replace) cancel(ctx, e.id)
        if (x.status != null) return                                       // cancelled or marked done: no reminders
        val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        for (occ in PlanLogic.nextStarts(e.timeMillis, x, now)) {
            for ((lead, at) in PlanLogic.reminderTimes(occ, x.effectiveLeads, now, allowImmediate = replace)) enqueue(ctx, name(e.id, e.timeMillis, occ, lead, KIND_START), e.id, occ, lead, KIND_START, at, now, policy)
            if (x.leaveAlert && !x.repeat.active && x.leaveAtMillis > now && x.leaveAtMillis < occ)
                enqueue(ctx, name(e.id, e.timeMillis, occ, 0, KIND_LEAVE), e.id, occ, 0, KIND_LEAVE, x.leaveAtMillis, now, policy)
        }
    }

    fun cancel(ctx: Context, id: Long) {
        val wm = WorkManager.getInstance(ctx.applicationContext)
        wm.cancelUniqueWork("ev_$id"); wm.cancelAllWorkByTag(tag(id))
    }

    /** Saves the event and sets its reminder in one step (15 minutes before, or the item's own list). */
    suspend fun add(ctx: Context, dao: EventDao, e: Event, remind: Boolean = true, extra: PlanExtra = PlanExtra()): Long {
        val id = dao.insert(e)
        if (!extra.isPlain) PlanExtraStore(ctx).put(id, extra)
        if (remind) scheduleItem(ctx, e.copy(id = id), extra)
        return id
    }

    suspend fun delete(ctx: Context, dao: EventDao, e: Event) { cancel(ctx, e.id); PlanExtraStore(ctx).remove(e.id); dao.delete(e) }

    /** Re-creates every upcoming reminder (e.g. after a restart or restoring a backup). Jobs already waiting are kept. */
    suspend fun rescheduleAll(ctx: Context, dao: EventDao, events: List<Event>) {
        val now = System.currentTimeMillis()
        val extras = PlanExtraStore(ctx).all()
        events.forEach { e ->
            val x = extras[e.id] ?: PlanExtra()
            if (PlanLogic.nextStarts(e.timeMillis, x, now).isNotEmpty() || x.leaveAtMillis > now) scheduleItem(ctx, e, x, now, replace = false)
        }
    }

    /** After a restore the plan items are new rows: clears any job left under the same numbers and sets every upcoming reminder again. */
    fun rescheduleAfterRestore(ctx: Context, events: List<Event>) {
        val now = System.currentTimeMillis()
        val extras = PlanExtraStore(ctx).all()
        events.forEach { e -> scheduleItem(ctx, e, extras[e.id] ?: PlanExtra(), now, replace = true) }
    }

    /** The text of a reminder: "Starts at 09:30 (in 3 h 0 min)", the time in the item's own zone, with the zone named when it is not the phone's. */
    fun startText(e: Event, x: PlanExtra, startMillis: Long, now: Long): String {
        val zone = x.zone
        val f = DateFormat.getTimeInstance(DateFormat.SHORT).also { it.timeZone = TimeZone.getTimeZone(zone) }
        val away = !PlanLogic.sameClock(zone, ZoneId.systemDefault(), Instant.ofEpochMilli(startMillis))
        val time = f.format(Date(startMillis)) + if (away) " (${zone.id.substringAfter('/').replace('_', ' ')} time)" else ""
        return "Starts at $time (${Reminders.describeLead(startMillis, now)})" + if (e.notes.isNotBlank()) " · ${e.notes}" else ""
    }

    /** Posts the reminder for one event. Returns true if a notification was shown. */
    suspend fun fire(ctx: Context, id: Long, now: Long = System.currentTimeMillis(), expectedMillis: Long? = null, lead: Int = PlanLogic.DEFAULT_LEAD, kind: String = KIND_START): Boolean {
        val app = ctx.applicationContext
        val e = AppDb.get(app).events().byId(id) ?: return false          // deleted since: nothing to say
        val x = PlanExtraStore(app).get(id)
        if (x.status != null) return false                                 // cancelled or done: no reminders
        // a leftover job from before the data was erased or restored may point at a NEW event that reuses the number: stay silent then
        if (expectedMillis != null && e.timeMillis != expectedMillis && !PlanLogic.isOccurrence(e.timeMillis, x, expectedMillis)) return false
        val start = expectedMillis ?: e.timeMillis
        if (kind == KIND_START && x.leads != null && lead !in x.leads) return false     // that reminder was removed since
        if (x.repeat.active && java.time.Instant.ofEpochMilli(start).atZone(x.zone).toLocalDate().toEpochDay() in x.skipDays) return false
        // a repeating item must keep lining up its next occurrences even when this one is stale or notifications are off,
        // or one late job (phone off, Doze) would end the chain until the app is opened again
        if (start < now - 10 * 60_000L) { if (x.repeat.active) scheduleItem(app, e, x, now, replace = false); return false }   // long past: stale
        val nm = NotificationManagerCompat.from(app)
        if (!nm.areNotificationsEnabled()) { if (x.repeat.active) scheduleItem(app, e, x, now, replace = false); return false }
        app.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Plan reminders", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val public = NotificationCompat.Builder(app, CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle("Plan reminder").build()
        val leave = kind == KIND_LEAVE
        nm.notify(
            "plan", 3000 + ((id * 31 + (if (leave) 99 else lead)) % 5000).toInt(),
            NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(if (leave) "Time to leave: ${e.title}" else e.title)
                .setContentText(if (leave) "Leave about now to arrive on time (an estimate, no live traffic). " + startText(e, x, start, now) else startText(e, x, start, now))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
                .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open).build(),
        )
        // a repeating item: line up the occurrences that come after this one
        if (x.repeat.active) scheduleItem(app, e, x, now, replace = false)
        return true
    }
}

class EventReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        EventReminders.fire(
            applicationContext, inputData.getLong("id", -1), expectedMillis = inputData.getLong("t", -1L).takeIf { it >= 0 },
            lead = inputData.getInt("lead", PlanLogic.DEFAULT_LEAD), kind = inputData.getString("kind") ?: EventReminders.KIND_START,
        ); Result.success()
    } catch (e: Exception) { Result.retry() }
}
