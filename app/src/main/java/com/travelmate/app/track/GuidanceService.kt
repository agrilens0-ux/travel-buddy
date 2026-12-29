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
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.travelmate.app.MainActivity
import com.travelmate.app.docs.PrivateNotif
import com.travelmate.app.logic.Guidance
import com.travelmate.app.logic.GuidanceVoice
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Route
import com.travelmate.app.logic.StillWatch
import com.travelmate.app.ui.RouteStore
import java.util.Locale

/**
 * Keeps guiding along the saved route with the screen off or the app in the background: speaks each turn, buzzes at it, and shows the next turn
 * in a notification with a Stop button. Started only by the Follow me tap while the app is on screen. It needs no internet (the route is saved on
 * the phone) and sends nothing anywhere. It stops by itself on arrival, after 10 minutes standing still, or after 3 minutes off the route.
 */
class GuidanceService : Service(), TextToSpeech.OnInitListener {
    private val handler = Handler(Looper.getMainLooper())
    private var lm: LocationManager? = null
    private var listener: LocationListener? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: String? = null
    private var route: Route? = null
    private var voice: GuidanceVoice? = null
    private val still = StillWatch()
    private var offSince = 0L

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { endNow(); return START_NOT_STICKY }
        val r = RouteStore.load(this)
        try {
            // Android requires startForeground after startForegroundService, even when we stop again straight away
            val n = notification(this, r?.steps?.firstOrNull()?.text ?: "Directions", "Starting")
            if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(ID, n)
        } catch (e: Exception) { running = false; stopSelf(); return START_NOT_STICKY }
        if (r == null || r.steps.isEmpty() || ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) { endNow(); return START_NOT_STICKY }
        route = r; voice = GuidanceVoice(r); running = true
        if (tts == null) tts = TextToSpeech(this, this)
        listen()
        handler.removeCallbacks(tick); handler.postDelayed(tick, 30_000)
        return START_NOT_STICKY
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) { tts?.language = Locale.ENGLISH; pending?.let { say(it) }; pending = null }
    }

    private fun say(text: String) {
        if (text.isBlank()) return
        if (!ttsReady) { pending = text; return }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tm-guide")
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        if (listener != null) return
        val m = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = object : LocationListener {
            override fun onLocationChanged(location: Location) { onFix(location) }
            @Deprecated("old callback") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        lm = m; listener = l
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            runCatching { if (m.isProviderEnabled(p)) m.requestLocationUpdates(p, 3_000L, 5f, l, Looper.getMainLooper()) }
        }
    }

    private fun onFix(loc: Location) {
        val r = route ?: return; val v = voice ?: return
        if (loc.hasAccuracy() && loc.accuracy > 60f) return          // a poor reading would give a wrong turn
        val here = LatLon(loc.latitude, loc.longitude)
        val now = System.currentTimeMillis()
        still.update(here, now)
        val p = Guidance.progress(r, here)
        val s = v.next(p)
        when (s.kind) {
            GuidanceVoice.Kind.NONE -> {}
            GuidanceVoice.Kind.NEAR -> { say(s.text); buzz(1) }
            GuidanceVoice.Kind.ARRIVED -> { say(s.text); buzz(3); handler.postDelayed({ endNow() }, 8_000) }
            GuidanceVoice.Kind.OFF_ROUTE -> { say(s.text); buzz(2) }
            else -> say(s.text)
        }
        offSince = if (p.offRoute && !p.arrived) (if (offSince == 0L) now else offSince) else 0L
        val (title, text) = GuidanceVoice.notificationLine(r, p)
        runCatching { getSystemService(NotificationManager::class.java).notify(ID, notification(this, title, text)) }
    }

    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (still.isStill(now)) { say("Directions stopped: you have not moved for ten minutes"); handler.postDelayed({ endNow() }, 5_000); return }
            if (offSince != 0L && now - offSince > 180_000L) { say("Directions stopped: you are still off the route"); handler.postDelayed({ endNow() }, 5_000); return }
            handler.postDelayed(this, 30_000)
        }
    }

    private fun buzz(times: Int) {
        runCatching {
            val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            // a waveform alternates pause, buzz, pause, buzz...
            v.vibrate(VibrationEffect.createWaveform(LongArray(times * 2) { if (it % 2 == 0) 150L else 250L }, -1))
        }
    }

    private fun endNow() {
        running = false
        handler.removeCallbacksAndMessages(null)
        listener?.let { l -> runCatching { lm?.removeUpdates(l) } }; listener = null
        runCatching { tts?.stop(); tts?.shutdown() }; tts = null
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        listener?.let { l -> runCatching { lm?.removeUpdates(l) } }; listener = null
        runCatching { tts?.stop(); tts?.shutdown() }; tts = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "guidance_p"
        private const val ID = 4431
        private const val ACTION_STOP = "com.travelmate.app.GUIDANCE_STOP"

        /** True while the service is guiding: the screen then leaves the speaking to it, so nothing is said twice. */
        @Volatile var running = false
            private set

        /** Starts guiding along the saved route. Call only from a tap while the app is visible. Returns false when Android would not allow it. */
        fun start(ctx: Context): Boolean {
            if (ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return false
            return try { ContextCompat.startForegroundService(ctx, Intent(ctx, GuidanceService::class.java)); true } catch (e: Exception) { false }
        }

        fun stop(ctx: Context) {
            if (!running) return
            runCatching { ctx.startService(Intent(ctx, GuidanceService::class.java).setAction(ACTION_STOP)) }
        }

        private fun notification(ctx: Context, title: String, text: String): android.app.Notification {
            PrivateNotif.ensureChannel(ctx, CHANNEL, "Directions running", NotificationManager.IMPORTANCE_LOW)
            val open = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
            val stop = PendingIntent.getService(ctx, 3, Intent(ctx, GuidanceService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
            return PrivateNotif.builder(ctx, CHANNEL, android.R.drawable.ic_menu_directions, PrivateNotif.TEXT_DIRECTIONS)
                .setContentTitle(title).setContentText(text).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop).build()
        }
    }
}
