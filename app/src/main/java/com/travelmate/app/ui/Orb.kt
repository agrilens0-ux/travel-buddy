package com.travelmate.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A glowing orb that ripples outward while the app is listening and swells with the voice level. */
@Composable
fun ListeningOrb(level: Float, modifier: Modifier = Modifier, diameter: Dp = 76.dp) {
    val color = MaterialTheme.colorScheme.primary
    val t = rememberInfiniteTransition(label = "orb")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val smooth by animateFloatAsState(level, tween(140), label = "level")
    Canvas(modifier.size(diameter)) {
        val c = Offset(size.width / 2, size.height / 2)
        val core = size.minDimension * 0.22f
        val reach = size.minDimension / 2 - core
        repeat(3) { i ->
            val p = (phase + i / 3f) % 1f
            drawCircle(color.copy(alpha = (1f - p) * 0.40f), radius = core + p * reach * (0.55f + smooth * 0.9f).coerceAtMost(1f), center = c)
        }
        drawCircle(color, radius = core * (1f + smooth * 0.45f), center = c)
    }
}

/** The recent voice levels as a row of rounded bars. */
@Composable
fun WaveBars(levels: List<Float>, modifier: Modifier = Modifier, bars: Int = 28) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (bars - 1)) / bars
        val pad = bars - levels.size
        for (i in 0 until bars) {
            val l = if (i < pad) 0f else levels[i - pad]
            val h = (4.dp.toPx() + l * (size.height - 4.dp.toPx())).coerceAtMost(size.height)
            drawRoundRect(color.copy(alpha = 0.35f + 0.65f * l), Offset(i * (w + gap), (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
    }
}
