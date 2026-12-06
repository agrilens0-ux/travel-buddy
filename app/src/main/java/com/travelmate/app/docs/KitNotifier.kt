package com.travelmate.app.docs

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.travelmate.app.data.KitStore
import com.travelmate.app.logic.EmergencyKit
import com.travelmate.app.ui.EmergencyInfoActivity

/**
 * The quiet notification that opens the lock-screen emergency card. It only says "Tap for emergency information": the personal text is shown
 * by [EmergencyInfoActivity] after the tap, so nothing private is in the notification itself. Only exists while the traveller has switched the card on.
 * Never used for the decoy (it has no card).
 */
object KitNotifier {
    private const val CHANNEL = "ekit_p"
    private const val ID = 4711

    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        if (KitStore(app).cardOn) post(app) else cancel(app)
    }

    fun cancel(ctx: Context) { runCatching { NotificationManagerCompat.from(ctx.applicationContext).cancel(ID) } }

    private fun post(app: Context) {
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return
        PrivateNotif.ensureChannel(app, CHANNEL, "Emergency information", NotificationManager.IMPORTANCE_LOW)
        val open = PendingIntent.getActivity(
            app, ID, Intent(app, EmergencyInfoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = PrivateNotif.builder(app, CHANNEL, android.R.drawable.ic_dialog_alert, EmergencyKit.NOTIF_TEXT)
            .setContentTitle(EmergencyKit.GENERIC_TITLE).setContentText(EmergencyKit.NOTIF_TEXT)
            .setOngoing(true).setOnlyAlertOnce(true).setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open).build()
        runCatching { NotificationManagerCompat.from(app).notify(ID, n) }
    }
}
