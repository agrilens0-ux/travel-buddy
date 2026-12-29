package com.travelmate.app.track

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.travelmate.app.MainActivity
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Crumb
import com.travelmate.app.docs.PrivateNotif
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.LiveShare
import com.travelmate.app.logic.Trail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The "Keep my trail" foreground service (type location). Started only by the user's tap while the app is on screen, always with a visible
 * notification that has a Stop button, and it ends by itself at the chosen time. It only writes positions into the encrypted on-phone trail.
 * It never sends anything. The lock-screen text is generic (no place, no time).
 */
class LiveShareService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lm: LocationManager? = null
    private var listener: LocationListener? = null
    private var last: LatLon? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { endNow(); return START_NOT_STICKY }
        val until = until(this)
        try {
            // Android requires startForeground after startForegroundService, even when we stop again straight away
            val n = notification(this, until)
            if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(ID, n)
        } catch (e: Exception) {
            // Android refused (no location permission, or a start from the background): nothing is recorded
            clear(this); running = false; stopSelf(); return START_NOT_STICKY
        }
        if (!LiveShare.active(until, System.currentTimeMillis())) { endNow(); return START_NOT_STICKY }
        running = true
        listen()
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ endNow() }, (until - System.currentTimeMillis()).coerceAtLeast(1_000L))
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        if (listener != null) return
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) { endNow(); return }
        val m = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = object : LocationListener {
            override fun onLocationChanged(location: Location) { record(location) }
            @Deprecated("old callback") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        lm = m; listener = l
        // GPS first; the network position is a fallback where GPS is not enabled
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            runCatching { if (m.isProviderEnabled(p)) m.requestLocationUpdates(p, LiveShare.INTERVAL_MS, LiveShare.MIN_DISTANCE_M, l, Looper.getMainLooper()) }
        }
    }

    private fun record(loc: Location) {
        val acc = if (loc.hasAccuracy()) loc.accuracy else null
        val p = LatLon(loc.latitude, loc.longitude)
        if (!Trail.shouldRecord(last, p, acc)) return
        last = p
        val ctx = applicationContext
        scope.launch {
            runCatching {
                val db = AppDb.get(ctx)
                db.crumbs().insert(Crumb(lat = p.lat, lon = p.lon, timeMillis = System.currentTimeMillis()))
                db.crumbs().trim(Trail.MAX_POINTS)
            }
        }
    }

    private fun endNow() {
        running = false
        handler.removeCallbacksAndMessages(null)
        listener?.let { l -> runCatching { lm?.removeUpdates(l) } }; listener = null
        clear(this)
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        listener?.let { l -> runCatching { lm?.removeUpdates(l) } }; listener = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "liveshare_p"
        private const val ID = 4430
        private const val ACTION_STOP = "com.travelmate.app.LIVESHARE_STOP"
        private const val PREFS = "tm_liveshare"          // wiped by "erase all data" (WipeList)
        private const val KEY_UNTIL = "until"

        /** When the trail ends (epoch millis), or 0 when it is off. */
        fun until(ctx: Context): Long = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_UNTIL, 0L)
        /** True while the trail is really recording: the end time has not passed AND the service is alive. A saved end time alone is not proof (the service dies with a reboot or a force-stop). */
        @Volatile var running = false
            private set
        fun isOn(ctx: Context, now: Long = System.currentTimeMillis()) = LiveShare.active(until(ctx), now) && running
        private fun clear(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_UNTIL).apply() }

        /** Starts the trail for [minutes]. Call only from a tap while the app is visible. Returns false when Android would not allow it. */
        fun start(ctx: Context, minutes: Int): Boolean {
            if (ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return false
            val until = System.currentTimeMillis() + LiveShare.clampMinutes(minutes) * 60_000L
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_UNTIL, until).apply()
            return try { ContextCompat.startForegroundService(ctx, Intent(ctx, LiveShareService::class.java)); running = true; true }
            catch (e: Exception) { clear(ctx); running = false; false }
        }

        fun stop(ctx: Context) {
            clear(ctx)
            runCatching { ctx.startService(Intent(ctx, LiveShareService::class.java).setAction(ACTION_STOP)) }
        }

        private fun notification(ctx: Context, until: Long): android.app.Notification {
            PrivateNotif.ensureChannel(ctx, CHANNEL, "Trail running", NotificationManager.IMPORTANCE_LOW)
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
            val stop = PendingIntent.getService(ctx, 1, Intent(ctx, LiveShareService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
            val at = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(until))
            return PrivateNotif.builder(ctx, CHANNEL, android.R.drawable.ic_menu_mylocation, PrivateNotif.TEXT_TRAIL)
                .setContentTitle("Keeping your trail").setContentText("Until $at. Tap to open, or Stop.")
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop).build()
        }
    }
}
