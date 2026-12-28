package com.travelmate.app.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.travelmate.app.logic.CompassLogic
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.touchTarget
import kotlin.math.abs

/**
 * A big, clear compass. It needs only the phone's own sensors and GPS, so it works with no internet. The sensors and the GPS run only
 * while this screen is open. Nothing is sent anywhere.
 */
@Composable
fun CompassScreen() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val loc = rememberFix(active = true)
    val fix by loc.fix
    val granted by loc.granted
    val fixNow = rememberUpdatedState(fix)

    var heading by remember { mutableStateOf<Float?>(null) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
    val sensorManager = remember { ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember { sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    var message by remember { mutableStateOf("") }

    // keep the screen awake while this page is open
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    // the compass sensor: started here, stopped as soon as the screen leaves
    DisposableEffect(sensor) {
        val l = object : SensorEventListener {
            override fun onAccuracyChanged(s: Sensor?, a: Int) { accuracy = a }
            override fun onSensorChanged(e: SensorEvent) {
                val r = FloatArray(9); SensorManager.getRotationMatrixFromVector(r, e.values)
                val o = FloatArray(3); SensorManager.getOrientation(r, o)
                // held upright (not flat on a table): measure from the back of the phone
                val upright = abs(Math.toDegrees(o[1].toDouble())) > 45 || abs(Math.toDegrees(o[2].toDouble())) > 60
                val az = if (upright) {
                    val r2 = FloatArray(9); SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, r2)
                    val o2 = FloatArray(3); SensorManager.getOrientation(r2, o2); o2[0]
                } else o[0]
                var deg = Math.toDegrees(az.toDouble())
                // turn magnetic north into true north once the position is known
                fixNow.value?.let { deg += GeomagneticField(it.lat.toFloat(), it.lon.toFloat(), it.altitudeM.toFloat(), System.currentTimeMillis()).declination }
                heading = CompassLogic.smooth(heading?.toDouble(), deg).toFloat()
            }
        }
        if (sensor != null) sensorManager.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { runCatching { sensorManager.unregisterListener(l) } }
    }

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Compass", "Works with no internet", com.travelmate.app.ui.theme.PageIcons.Back)
        HintText("Your position never leaves the phone.")

        val h = heading
        if (sensor == null) {
            AppCard(title = "Compass") {
                Text("The compass is not available on this phone", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            AppCard {
                Text(
                    if (h == null) "Looking for north…" else CompassLogic.headingText(h.toDouble()),
                    style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Dial(h ?: 0f) }
                if (CompassLogic.needsCalibration(accuracy)) {
                    Text("Calibrate: move the phone in a figure 8", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                HintText("Keep the phone flat or upright, and away from magnets and metal.")
            }
        }

        AppCard(title = "My position") {
            if (!granted) {
                Text("To show where you are, the phone needs to know its position. This stays on the phone.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = loc.request, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Allow location") }
                LocationDeniedNote(loc, "The compass still works, but your position is not shown")
            } else {
                val f = fix
                if (f == null) {
                    Text(if (Where.gpsEnabled(ctx)) "Looking for your position… Go outside or near a window." else "Location is switched off on this phone.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Latitude: %.6f".format(java.util.Locale.US, f.lat), style = MaterialTheme.typography.titleMedium)
                    Text("Longitude: %.6f".format(java.util.Locale.US, f.lon), style = MaterialTheme.typography.titleMedium)
                    Text("Altitude: " + CompassLogic.altitudeText(if (f.altitudeM != 0.0) f.altitudeM else null), style = MaterialTheme.typography.titleMedium)
                    f.accuracyM?.let { HintText("Accurate to about ${it.toInt()} m") }
                    Button(onClick = {
                        clip.setText(AnnotatedString(CompassLogic.positionText(f.lat, f.lon)))
                        message = "Position copied."
                    }, modifier = Modifier.fillMaxWidth().touchTarget()) { Icon(Icons.Filled.ContentCopy, null); Text("  Copy my position") }
                }
            }
            if (message.isNotEmpty()) HintText(message)
        }
    }
}

/** The dial: turns the opposite way to the phone, so the N stays pointing to north. The red mark at the top is where the phone points. */
@Composable
private fun Dial(heading: Float) {
    val ring = MaterialTheme.colorScheme.outline
    val text = MaterialTheme.colorScheme.onSurface
    val north = Color(0xFFD32F2F)
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(280.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2 - 32f
        drawCircle(ring, radius = r, style = Stroke(4f))
        rotate(-heading, c) {
            val big = android.graphics.Paint().apply { isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; textSize = 44f; isFakeBoldText = true }
            val small = android.graphics.Paint().apply { isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; textSize = 26f }
            for (i in 0 until 72) {
                val a = i * 5
                val len = if (a % 90 == 0) 0f else if (a % 45 == 0) 26f else if (a % 10 == 0) 16f else 9f
                if (len > 0f) drawLine(ring, Offset(c.x, c.y - r), Offset(c.x, c.y - r + len), strokeWidth = if (a % 45 == 0) 4f else 2f)
                val name = when (a) { 0 -> "N"; 90 -> "E"; 180 -> "S"; 270 -> "W"; 45 -> "NE"; 135 -> "SE"; 225 -> "SW"; 315 -> "NW"; else -> null }
                if (name != null) {
                    val main = a % 90 == 0
                    val p = if (main) big else small
                    p.color = (if (a == 0) north else text).toArgb()
                    rotate(a.toFloat(), c) {
                        drawContext.canvas.nativeCanvas.drawText(name, c.x, c.y - r + (if (main) 68f else 62f), p)
                    }
                }
            }
            // north needle (red) and south tail
            drawPath(Path().apply { moveTo(c.x, c.y - r * 0.55f); lineTo(c.x + 16f, c.y); lineTo(c.x - 16f, c.y); close() }, north)
            drawPath(Path().apply { moveTo(c.x, c.y + r * 0.55f); lineTo(c.x + 16f, c.y); lineTo(c.x - 16f, c.y); close() }, ring)
        }
        // fixed marker at the top: the direction the phone points
        drawPath(Path().apply { moveTo(c.x, c.y - r - 2f); lineTo(c.x + 14f, c.y - r - 24f); lineTo(c.x - 14f, c.y - r - 24f); close() }, accent)
        drawCircle(accent, radius = 8f, center = c)
    }
}

