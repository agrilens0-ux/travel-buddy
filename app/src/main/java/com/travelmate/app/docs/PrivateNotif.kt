package com.travelmate.app.docs

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat

/**
 * The one place every notification of the app is built, so none can show details on a locked screen
 * (owner decision: hide details). Channels are private on the lock screen, each notification is private and carries
 * a public version with only "Travel Buddy" and a generic line (no titles, names, places or times).
 */
object PrivateNotif {
    const val PUBLIC_TITLE = "Travel Buddy"
    const val TEXT_REMINDER = "A reminder"
    const val TEXT_DOCUMENT = "A document alert"
    const val TEXT_SAFETY = "A safety check-in"
    const val TEXT_BACKUP = "A backup reminder"
    const val TEXT_CONVERSATION = "Conversation mode is on"
    const val TEXT_COMPARE = "Comparing prices"
    const val TEXT_COMPARE_DONE = "Prices are ready"
    const val TEXT_GETREADY = "Downloading for a trip"
    const val TEXT_GETREADY_DONE = "Downloads finished"
    const val TEXT_WAYBACK = "A location alert"
    const val TEXT_FREEUP = "A storage suggestion"
    const val TEXT_TRAIL = "Your trail is on"
    const val TEXT_DIRECTIONS = "Directions are on"

    /** Channel ids made before this change keep their old lock-screen setting on Android 8+, so they are replaced by new ids. */
    const val SUFFIX = "_p"
    fun newId(base: String) = base + SUFFIX
    val LEGACY_IDS = listOf("reminders", "documents", "checkin", "backup", "conversation")

    /** Creates (or updates) the private channel [id] and removes the old channel of the same kind created by earlier versions. */
    fun ensureChannel(ctx: Context, id: String, name: String, importance: Int) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val legacy = id.removeSuffix(SUFFIX)
        if (legacy != id && legacy in LEGACY_IDS) runCatching { nm.deleteNotificationChannel(legacy) }
        val ch = NotificationChannel(id, name, importance)
        ch.lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        nm.createNotificationChannel(ch)
    }

    /** The version shown on a locked screen. */
    fun publicVersion(ctx: Context, channel: String, icon: Int, genericText: String) =
        NotificationCompat.Builder(ctx, channel).setSmallIcon(icon)
            .setContentTitle(PUBLIC_TITLE).setContentText(genericText)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()

    /** A builder that is already private with its public version. Callers add title, text, intent and build. */
    fun builder(ctx: Context, channel: String, icon: Int, genericText: String): NotificationCompat.Builder =
        NotificationCompat.Builder(ctx, channel).setSmallIcon(icon)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion(ctx, channel, icon, genericText))
}
