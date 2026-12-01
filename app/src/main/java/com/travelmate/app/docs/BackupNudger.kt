package com.travelmate.app.docs

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.travelmate.app.MainActivity
import com.travelmate.app.backup.BackupInfo
import com.travelmate.app.data.AppDb
import com.travelmate.app.logic.BackupNudge
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * Posts the gentle "make a backup" reminder when [BackupNudge.due] says so. Runs once a day from the same background job as the document
 * reminders. It can be switched off in Menu > Backup and security. The notification says nothing about what is stored, and on the lock
 * screen it only says "Travel Buddy".
 */
object BackupNudger {
    private const val CHANNEL = "backup_p"
    const val NOTIF_ID = 4101

    /** Returns true when a reminder was posted. Always uses the real database, never the decoy. */
    suspend fun run(ctx: Context, today: LocalDate = LocalDate.now()): Boolean {
        val app = ctx.applicationContext
        if (!BackupInfo.remindersOn(app)) return false
        val day = today.toEpochDay()
        // the first run only starts the clock, so a brand new install is never nagged
        val installDay = BackupInfo.installDay(app) ?: run { BackupInfo.setInstallDay(app, day); return false }
        val db = AppDb.get(app)
        val hasData = db.expenses().all().first().isNotEmpty() || db.documents().all().first().isNotEmpty() || db.events().all().first().isNotEmpty() ||
            db.vault().all().first().isNotEmpty() || db.contacts().all().first().isNotEmpty()
        val lastBackup = BackupInfo.lastBackupDay(app)
        if (!BackupNudge.due(hasData, installDay, lastBackup, BackupInfo.lastNudgeDay(app), day)) return false
        val nm = NotificationManagerCompat.from(app)
        if (!nm.areNotificationsEnabled()) return false                 // try again tomorrow, once allowed
        PrivateNotif.ensureChannel(app, CHANNEL, "Backup reminder", NotificationManager.IMPORTANCE_DEFAULT)
        val open = PendingIntent.getActivity(
            app, 42,
            Intent(app, MainActivity::class.java).setAction("com.travelmate.app.OPEN").putExtra("tm_group", "More").putExtra("tm_sub", "Safety")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            NOTIF_ID,
            PrivateNotif.builder(app, CHANNEL, android.R.drawable.ic_dialog_info, PrivateNotif.TEXT_BACKUP)
                .setContentTitle("Make a backup")
                .setContentText(BackupNudge.message(lastBackup?.let { day - it }))
                .setStyle(NotificationCompat.BigTextStyle().bigText(BackupNudge.message(lastBackup?.let { day - it })))
                .setAutoCancel(true).setContentIntent(open).build(),
        )
        BackupInfo.setLastNudgeDay(app, day)
        return true
    }
}
