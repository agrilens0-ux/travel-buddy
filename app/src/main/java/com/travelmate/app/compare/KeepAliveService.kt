package com.travelmate.app.compare

import android.app.Application
import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.travelmate.app.MainActivity
import com.travelmate.app.docs.PrivateNotif

/** Is any screen of the app visible right now? Counted from the activity lifecycle (installed once by the Application). */
object AppVisibility {
    @Volatile private var started = 0
    val visible: Boolean get() = started > 0
    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) { started++ }
            override fun onActivityStopped(a: Activity) { started = maxOf(0, started - 1) }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }
}

/**
 * Foreground service (type dataSync) with an ongoing notification "Comparing prices...". It does no work: it tells Android the app is busy, so the
 * search is not frozen when the user leaves the app (measured in the spike: without it the page is frozen about 75 seconds after leaving, with it
 * the search ran for the whole 8 minutes tested). Started only while the app is visible (Android 12+ refuses a start from the background) and
 * stopped when the search ends. The notification text is generic: no route or date on a locked screen.
 */
class KeepAliveService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = notification(this, "Checking a few websites")
        try {
            if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, n)
        } catch (e: Exception) {
            // Android refused (a start from the background, or the foreground permission is missing): the search still runs while the app is open
            started = false; stopRequested = false; stopSelf(); return START_NOT_STICKY
        }
        started = true
        // the search ended before Android delivered the start (nothing to read, everything paused): enter the foreground first (Android requires it), then stop
        if (stopRequested) { stopRequested = false; started = false; stopSelf() }
        return START_NOT_STICKY
    }

    override fun onDestroy() { started = false; super.onDestroy() }

    companion object {
        const val CHANNEL = "compare_live_p"
        const val DONE_CHANNEL = "compare_done_p"
        private const val ID = 4417
        private const val DONE_ID = 4418

        private fun open(ctx: Context) = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)

        fun notification(ctx: Context, text: String): Notification {
            PrivateNotif.ensureChannel(ctx, CHANNEL, "Comparing prices", NotificationManager.IMPORTANCE_LOW)
            return PrivateNotif.builder(ctx, CHANNEL, android.R.drawable.stat_notify_sync, PrivateNotif.TEXT_COMPARE)
                .setContentTitle("Comparing prices...").setContentText(text).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open(ctx)).build()
        }

        /** Starts the service (call while the app is visible). Never throws: without it the search still runs while the app is open. */
        fun start(ctx: Context) {
            stopRequested = false
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, KeepAliveService::class.java)) } catch (e: Exception) { /* not allowed now */ }
        }

        /** True once the service has entered the foreground; a stop asked for before that is carried out by the service itself right after it starts. */
        @Volatile private var started = false
        @Volatile private var stopRequested = false

        /** Stops the service. Calling stopService before onStartCommand ran crashes the app ("did not call startForeground"), so an early stop is deferred. */
        fun stop(ctx: Context) {
            if (started) { started = false; runCatching { ctx.stopService(Intent(ctx, KeepAliveService::class.java)) } } else stopRequested = true
        }

        /** "Checking a few websites (3 of 5)": still no route or date. Only when notifications are allowed. */
        fun update(ctx: Context, done: Int, total: Int) {
            if (!started || !canNotify(ctx)) return          // never re-post the ongoing note once the service stopped (it would stay on screen)
            runCatching { ctx.getSystemService(NotificationManager::class.java).notify(ID, notification(ctx, "Checking websites: $done of $total")) }
        }

        /** A finished search while the app was in the background (opt-in): generic text only. */
        fun notifyDone(ctx: Context) {
            if (!canNotify(ctx)) return
            PrivateNotif.ensureChannel(ctx, DONE_CHANNEL, "Price comparison finished", NotificationManager.IMPORTANCE_DEFAULT)
            runCatching {
                val n = PrivateNotif.builder(ctx, DONE_CHANNEL, android.R.drawable.stat_notify_sync_noanim, PrivateNotif.TEXT_COMPARE_DONE)
                    .setContentTitle("Prices are ready").setContentText("Open Travel Buddy to see them.").setAutoCancel(true).setContentIntent(open(ctx)).build()
                ctx.getSystemService(NotificationManager::class.java).notify(DONE_ID, n)
            }
        }

        private fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
}
