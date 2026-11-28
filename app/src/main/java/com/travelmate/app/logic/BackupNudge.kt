package com.travelmate.app.logic

/**
 * When to remind the traveller to make an encrypted backup. A lost phone is the worst case for an app that keeps everything on the phone,
 * so the app nudges, but gently: only when there is something worth saving, never in the first week, and at most once a week.
 * All numbers are whole days (epoch days), so time zones and clock changes cannot move a reminder.
 */
object BackupNudge {
    /** A new install is left alone for this many days before the first reminder about "no backup yet". */
    const val FIRST_AFTER_DAYS = 7L
    /** A backup older than this is "stale". */
    const val STALE_AFTER_DAYS = 14L
    /** Never more often than this. */
    const val REPEAT_EVERY_DAYS = 7L

    fun due(hasData: Boolean, installDay: Long, lastBackupDay: Long?, lastNudgeDay: Long?, today: Long): Boolean {
        if (!hasData) return false
        if (lastNudgeDay != null && today - lastNudgeDay < REPEAT_EVERY_DAYS) return false
        return if (lastBackupDay == null) today - installDay >= FIRST_AFTER_DAYS else today - lastBackupDay >= STALE_AFTER_DAYS
    }

    /** The sentence in the notification. It never mentions what is stored. */
    fun message(daysSinceBackup: Long?): String =
        if (daysSinceBackup == null) "You have not made a backup yet. If this phone is lost, your trip data is lost with it. It takes a minute."
        else "Your last backup was $daysSinceBackup days ago. A fresh one takes a minute and protects you if the phone is lost."
}
