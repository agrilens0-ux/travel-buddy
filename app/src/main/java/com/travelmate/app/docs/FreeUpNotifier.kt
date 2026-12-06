package com.travelmate.app.docs

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.travelmate.app.MainActivity
import com.travelmate.app.data.FreeUpStore
import com.travelmate.app.data.PackageStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.logic.FreeUp
import com.travelmate.app.ui.FreeUpLoader
import com.travelmate.app.ui.TripState
import java.time.LocalDate

/**
 * Posts the ONE generic "storage suggestion" notification per finished trip, from the existing daily background job (no extra job, no maps or GPS
 * touched: it only reads two small settings files). Lock screen shows only "Travel Buddy / A storage suggestion". Never deletes anything.
 */
object FreeUpNotifier {
    private const val CHANNEL = "freeup_p"
    const val NOTIF_ID = 4430

    fun run(ctx: Context, today: LocalDate = LocalDate.now()): Boolean {
        val app = ctx.applicationContext
        val packages = PackageStore(app).all()
        if (packages.isEmpty()) return false
        val trips = TripStore(app).list()
        val home = TripState(app).homeCountry
        val plans = FreeUp.plans(packages, trips, today, home, FreeUpLoader.networkSaysHome(app, home))
        val store = FreeUpStore(app)
        val day = today.toEpochDay()
        val plan = plans.firstOrNull { FreeUp.shouldNotify(store.state(it.trip.id), day) } ?: return false
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return false
        PrivateNotif.ensureChannel(app, CHANNEL, "Storage suggestion", NotificationManager.IMPORTANCE_LOW)
        val open = PendingIntent.getActivity(app, 43, Intent(app, MainActivity::class.java).setAction("com.travelmate.app.OPEN").putExtra("tm_group", "Home").putExtra("tm_sub", "Home")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        NotificationManagerCompat.from(app).notify(
            NOTIF_ID,
            PrivateNotif.builder(app, CHANNEL, android.R.drawable.ic_dialog_info, PrivateNotif.TEXT_FREEUP)
                .setContentTitle(FreeUp.title(plan)).setContentText("Open Travel Buddy to see what can go.").setAutoCancel(true).setContentIntent(open).build(),
        )
        store.notified(plan.trip.id)
        return true
    }
}
