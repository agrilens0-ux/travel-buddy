package com.travelmate.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import com.travelmate.app.logic.Geo
import com.travelmate.app.logic.LatLon
import kotlin.math.abs

/** One position reading. GPS works with no internet and no mobile signal, and the position never leaves the phone. */
data class Fix(val lat: Double, val lon: Double, val accuracyM: Float?, val timeMillis: Long, val altitudeM: Double = 0.0) {
    val point get() = LatLon(lat, lon)
}

object Where {
    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun toFix(l: Location) = Fix(l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else null, l.time, if (l.hasAltitude()) l.altitude else 0.0)

    /** The most recent position the phone knows, even if it is old. Null if there is none or permission is missing. */
    @SuppressLint("MissingPermission")
    fun lastKnown(ctx: Context): Fix? {
        if (!hasPermission(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }?.let(::toFix)
    }

    /** Asks the phone for one new position (up to ~20 s) when it has none remembered. Calls [onFix] on the main thread with the fix, or null if none came. */
    @SuppressLint("MissingPermission")
    fun fresh(ctx: Context, onFix: (Fix?) -> Unit) {
        if (!hasPermission(ctx)) { onFix(null); return }
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (provider == null) { onFix(null); return }
        val handler = android.os.Handler(Looper.getMainLooper())
        var done = false
        val l = object : LocationListener {
            override fun onLocationChanged(location: Location) { if (!done) { done = true; runCatching { lm.removeUpdates(this) }; onFix(toFix(location)) } }
            @Deprecated("old callback") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        runCatching { lm.requestLocationUpdates(provider, 0L, 0f, l, Looper.getMainLooper()) }.onFailure { onFix(null); return }
        handler.postDelayed({ if (!done) { done = true; runCatching { lm.removeUpdates(l) }; onFix(null) } }, 20_000L)
    }

    fun gpsEnabled(ctx: Context): Boolean = runCatching { (ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager).isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)

    internal fun toFixPublic(l: Location) = toFix(l)
}

/** [denied]: the user said no to the question; [blocked]: Android will not ask again, so only the phone's settings can grant it. */
class LocationState(val fix: State<Fix?>, val granted: State<Boolean>, val request: () -> Unit, val denied: State<Boolean> = mutableStateOf(false), val blocked: State<Boolean> = mutableStateOf(false))

/** The words shown right under the "Allow location" button after a no, with the way forward when Android will not ask again. */
@Composable
fun LocationDeniedNote(loc: LocationState, what: String = "This needs your position") {
    if (!loc.denied.value || loc.granted.value) return
    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        androidx.compose.material3.Text(
            "Location is off for Travel Buddy. $what.${if (loc.blocked.value) " Turn it on in the phone's settings." else " Tap Allow location to try again."}",
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.error,
        )
        if (loc.blocked.value) OpenPhoneSettingsButton()
    }
}

/** Live position while [active]. Asks for permission when the user actually needs it. Starts from the last known position. */
@Composable
fun rememberFix(active: Boolean, intervalMs: Long = 2000L, stopAfterFix: Boolean = false): LocationState {
    val ctx = LocalContext.current
    val granted = remember { mutableStateOf(Where.hasPermission(ctx)) }
    val fix = remember { mutableStateOf(Where.lastKnown(ctx)) }
    val denied = remember { mutableStateOf(false) }
    val blocked = remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        granted.value = r[Manifest.permission.ACCESS_FINE_LOCATION] == true || r[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        denied.value = !granted.value
        blocked.value = !granted.value && PermHelp.blocked(ctx, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    DisposableEffect(active, granted.value) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val f = Where.toFixPublic(location); fix.value = f
                // one good fix is enough for SOS and Nearby: stop both listeners instead of asking every 2 seconds while the page is open
                if (stopAfterFix && com.travelmate.app.logic.FixPolicy.settled(f.accuracyM)) runCatching { lm.removeUpdates(this) }
            }
            @Deprecated("old callback") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        var started = false
        if (active && granted.value) {
            @SuppressLint("MissingPermission")
            fun start(p: String) { if (runCatching { lm.isProviderEnabled(p) }.getOrDefault(false)) { runCatching { lm.requestLocationUpdates(p, intervalMs, 0f, l, Looper.getMainLooper()); started = true } } }
            start(LocationManager.GPS_PROVIDER); start(LocationManager.NETWORK_PROVIDER)
            Where.lastKnown(ctx)?.let { if (fix.value == null || it.timeMillis > (fix.value?.timeMillis ?: 0)) fix.value = it }
        }
        onDispose { if (started) runCatching { lm.removeUpdates(l) } }
    }
    return remember { LocationState(fix, granted, { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }, denied, blocked) }
}

/** The direction the phone is facing, in degrees from true north, or null if the phone has no compass. */
@Composable
fun rememberHeading(active: Boolean, around: Fix?): State<Float?> {
    val ctx = LocalContext.current
    val heading = remember { mutableStateOf<Float?>(null) }
    val position = androidx.compose.runtime.rememberUpdatedState(around)      // the listener must see the NEWEST position, not the one at start
    DisposableEffect(active) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val l = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            override fun onSensorChanged(e: SensorEvent) {
                val r = FloatArray(9); SensorManager.getRotationMatrixFromVector(r, e.values)
                val o = FloatArray(3); SensorManager.getOrientation(r, o)
                // held upright while walking (not flat on a table): measure from the back of the phone
                val upright = abs(Math.toDegrees(o[1].toDouble())) > 45 || abs(Math.toDegrees(o[2].toDouble())) > 60
                val az = if (upright) { val r2 = FloatArray(9); SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, r2); val o2 = FloatArray(3); SensorManager.getOrientation(r2, o2); o2[0] } else o[0]
                var deg = (Math.toDegrees(az.toDouble()) + 360.0) % 360.0
                position.value?.let { deg = (deg + GeomagneticField(it.lat.toFloat(), it.lon.toFloat(), it.altitudeM.toFloat(), System.currentTimeMillis()).declination + 360.0) % 360.0 }
                val prev = heading.value
                heading.value = if (prev == null) deg.toFloat() else {      // smooth the jitter
                    var d = deg - prev; if (d > 180) d -= 360; if (d < -180) d += 360
                    ((prev + 0.2 * d + 360.0) % 360.0).toFloat()
                }
            }
        }
        if (active && sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { runCatching { sm.unregisterListener(l) } }
    }
    return heading
}

/** Starts a picker or camera and keeps the app unlocked while you are away, so the result has somewhere to land. */
fun <I> androidx.activity.result.ActivityResultLauncher<I>.launchExternal(input: I) {
    com.travelmate.app.security.LockGrace.expectExternal()
    launch(input)
}

/** Starts another app (dialer, messages, email, maps) without ever crashing if the phone has none. Returns a plain message on failure, or null. */
object Launch {
    fun start(ctx: Context, intent: Intent, missing: String): String? = try {
        com.travelmate.app.security.LockGrace.expectExternal()
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); null
    } catch (e: ActivityNotFoundException) { missing } catch (e: SecurityException) { missing }

    fun dial(ctx: Context, number: String): String? =
        start(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.filter { it.isDigit() || it == '+' })), "This phone has no app to place calls. Dial ${number.trim()} on another phone.")

    fun hasTelephony(ctx: Context) = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
}

/** Opens directions in whichever maps app is installed. An offline one such as Organic Maps gives turn-by-turn with no internet. */
object Directions {
    /** Returns a message if it could not open anything, or null on success. */
    fun open(ctx: Context, p: LatLon, name: String): String? = try {
        com.travelmate.app.security.LockGrace.expectExternal()
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Geo.geoUri(p.lat, p.lon, name))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); null
    } catch (e: ActivityNotFoundException) { "No maps app is installed to give directions. Install an offline one, such as Organic Maps." }

    /** Opens the store page of an offline navigation app (Organic Maps, which is free and open source). */
    fun getOfflineApp(ctx: Context): String? = try {
        com.travelmate.app.security.LockGrace.expectExternal()
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=app.organicmaps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); null
    } catch (e: ActivityNotFoundException) {
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://organicmaps.app")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); null }
        catch (e2: ActivityNotFoundException) { "Open organicmaps.app in a browser to get it." }
    }
}

/** After a permission was denied: true when Android will not show the question again, so only the phone's settings can grant it. */
object PermHelp {
    fun blocked(ctx: Context, vararg permissions: String): Boolean {
        var c = ctx
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        val a = c as? android.app.Activity ?: return false
        return permissions.none { androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(a, it) }
    }

    fun openAppSettings(ctx: Context): String? =
        Launch.start(ctx, Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")), "Open Settings > Apps > Travel Buddy > Permissions.")
}

/** "Open phone settings" for a permission that was denied for good. Shown right under the message, inside the visible card. */
@Composable
fun OpenPhoneSettingsButton(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val ctx = LocalContext.current
    androidx.compose.material3.FilledTonalButton(onClick = { PermHelp.openAppSettings(ctx) }, modifier = modifier) {
        androidx.compose.material3.Text("Open phone settings")
    }
}
