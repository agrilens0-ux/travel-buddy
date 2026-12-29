package com.travelmate.app.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.drawText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.travelmate.app.logic.CompassLogic
import kotlin.math.abs

/**
 * A small working compass for the Explore tab: a ring and a needle whose red tip points to north as you turn the phone.
 * The sensor runs only while the app is on screen (it is stopped in the background) and the needle moves in whole degrees, so it costs almost nothing.
 * On a phone with no compass sensor it stays pointing up. The Compass page has the numbers (degrees, position).
 */
@Composable
fun LiveCompassIcon(tint: Color, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var heading by remember { mutableFloatStateOf(0f) }
    val manager = remember { ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val sensor = remember { manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }

    DisposableEffect(owner, sensor) {
        var smooth: Double? = null
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            override fun onSensorChanged(e: SensorEvent) {
                val r = FloatArray(9); SensorManager.getRotationMatrixFromVector(r, e.values)
                val o = FloatArray(3); SensorManager.getOrientation(r, o)
                val upright = abs(Math.toDegrees(o[1].toDouble())) > 45 || abs(Math.toDegrees(o[2].toDouble())) > 60
                val az = if (upright) {
                    val r2 = FloatArray(9); SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, r2)
                    val o2 = FloatArray(3); SensorManager.getOrientation(r2, o2); o2[0]
                } else o[0]
                val deg = CompassLogic.smooth(smooth, Math.toDegrees(az.toDouble()))
                smooth = deg
                val whole = CompassLogic.wholeDegrees(deg).toFloat()
                if (abs(CompassLogic.shortestTurn(heading.toDouble(), whole.toDouble())) >= 3.0) heading = whole          // small wobbles are ignored
            }
        }
        var on = false
        fun start() { if (!on && sensor != null) { manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI); on = true } }
        fun stop() { if (on) { runCatching { manager?.unregisterListener(listener) }; on = false } }
        val obs = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_RESUME) start() else if (ev == Lifecycle.Event.ON_PAUSE) stop() }
        owner.lifecycle.addObserver(obs)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start()
        onDispose { owner.lifecycle.removeObserver(obs); stop() }
    }

    // the dial turns the opposite way to the phone, so the red tip keeps pointing at north; a tiny N and S ride on the ring and stay upright
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val nStyle = androidx.compose.ui.text.TextStyle(fontSize = 7.sp, color = Color(0xFFE53935), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    val sStyle = androidx.compose.ui.text.TextStyle(fontSize = 7.sp, color = tint, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    Canvas(modifier.size(28.dp).semantics { contentDescription = "Explore" }) {
        val c = Offset(size.width / 2, size.height / 2)
        val rad = size.minDimension / 2 - 5.5.dp.toPx()          // the ring is a little smaller so the letters fit around it
        drawCircle(tint, radius = rad, center = c, style = Stroke(width = 1.6.dp.toPx()))
        val len = rad * 0.85f; val half = rad * 0.3f
        val north = Path().apply { moveTo(c.x, c.y - len); lineTo(c.x - half, c.y); lineTo(c.x + half, c.y); close() }
        val south = Path().apply { moveTo(c.x, c.y + len); lineTo(c.x - half, c.y); lineTo(c.x + half, c.y); close() }
        rotate(-heading, pivot = c) {
            drawPath(south, tint.copy(alpha = 0.55f))
            drawPath(north, Color(0xFFE53935))
        }
        // letters: placed where north and south are now, drawn upright
        val a = Math.toRadians((-heading).toDouble())
        val lr = rad + 3.6.dp.toPx()
        fun letter(text: String, style: androidx.compose.ui.text.TextStyle, sign: Float) {
            val m = measurer.measure(text, style)
            val x = c.x + sign * (lr * Math.sin(a)).toFloat() - m.size.width / 2f
            val y = c.y - sign * (lr * Math.cos(a)).toFloat() - m.size.height / 2f
            drawText(m, topLeft = Offset(x, y))
        }
        letter("N", nStyle, 1f)
        letter("S", sStyle, -1f)
    }
}
