package com.travelmate.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    // with "remove animations" on, the ripple stands still (the orb still swells with the voice level)
    val phase = if (rememberReduceMotion()) 0.5f else {
        val t = rememberInfiniteTransition(label = "orb")
        val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "phase")
        p
    }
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

/**
 * The big round microphone button of the Speak page: a gold ring on obsidian, with live waveform bars on both sides while it listens
 * (the bars follow the real microphone level; when it is not listening they lie flat).
 */
@Composable
fun MicOrb(
    levels: List<Float>, listening: Boolean, level: Float, onClick: () -> Unit, description: String,
    modifier: Modifier = Modifier, diameter: Dp = 112.dp,
) {
    val gold = com.travelmate.app.ui.theme.BrandNow.gold
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val recent = if (listening) levels.takeLast(14) else emptyList()
        val padded = List(14 - recent.size) { 0f } + recent                 // newest last = nearest the orb on the left side
        WaveBars(padded, Modifier.weight(1f).height(56.dp), bars = 14)
        Box(Modifier.size(diameter * 1.5f), contentAlignment = Alignment.Center) {
            if (listening) ListeningOrb(level, diameter = diameter * 1.5f)
            androidx.compose.material3.Surface(
                onClick = onClick, shape = androidx.compose.foundation.shape.CircleShape, color = com.travelmate.app.ui.theme.BrandNow.obsidian,
                border = androidx.compose.foundation.BorderStroke(3.dp, gold),
                modifier = Modifier.size(diameter).semantics { contentDescription = description },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(Icons.Filled.Mic, null, tint = gold, modifier = Modifier.size(diameter * 0.42f))
                }
            }
        }
        WaveBars(padded.reversed(), Modifier.weight(1f).height(56.dp), bars = 14)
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
