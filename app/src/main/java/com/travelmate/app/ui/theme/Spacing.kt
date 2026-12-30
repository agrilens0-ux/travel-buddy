package com.travelmate.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The one set of distances used on every screen. Use these instead of loose numbers, so the app has one rhythm:
 * tiny gaps 4, between related things 8, between rows 12, around content 16, between sections 24.
 */
object Space {
    val Xs: Dp = 4.dp
    val S: Dp = 8.dp
    val M: Dp = 12.dp
    val L: Dp = 16.dp
    val Xl: Dp = 24.dp

    /** Padding at the left and right edge of every screen. */
    val Screen: Dp = L
    /** Gap between the blocks (cards, rows) in a screen's list. */
    val Between: Dp = M
    /** Padding inside a card. */
    val Card: Dp = L
    /** Corner radius of cards and panels (the large shape in the theme). */
    val Corner: Dp = 24.dp
    /** The smallest size of anything you tap: 48 dp, the Android accessibility minimum. */
    val MinTouch: Dp = 48.dp
}

/** Makes sure whatever this is applied to is at least 48 dp tall, so it is easy to hit with one thumb. */
fun Modifier.touchTarget(): Modifier = this.defaultMinSize(minHeight = Space.MinTouch)

/**
 * The second level of a main tab: a few big, short choices in one block (never a scrolling row).
 * With big text and more than three choices it wraps onto two lines instead of squeezing the words.
 */
@Composable
fun SegmentedTabs(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val big = LocalDensity.current.fontScale > 1.15f
    val perRow = if (big && labels.size > 3) (labels.size + 1) / 2 else labels.size
    val shape = RoundedCornerShape(50)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(Space.Xs),
        verticalArrangement = Arrangement.spacedBy(Space.Xs),
    ) {
        labels.withIndex().chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Xs)) {
                row.forEach { (i, label) ->
                    val on = i == selected
                    Box(
                        Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch).clip(shape)
                            .background(if (on) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                            .selectable(selected = on, role = Role.Tab, onClick = { onSelect(i) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** One tappable line: icon, a short title, one line saying what it is for. Used by the Menu and the Trip page. */
@Composable
fun NavRow(icon: ImageVector, title: String, hint: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().touchTarget().clickable(role = Role.Button, onClick = onClick).padding(vertical = Space.S),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A friendly empty page: an icon, one plain sentence, and (optionally) the one button that fills it. */
@Composable
fun EmptyState(icon: ImageVector, text: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = Space.L), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.S)) {
        Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) androidx.compose.material3.OutlinedButton(onClick = onAction, modifier = Modifier.touchTarget()) { Text(actionLabel) }
    }
}
