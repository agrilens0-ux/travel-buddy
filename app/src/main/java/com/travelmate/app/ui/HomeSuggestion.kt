package com.travelmate.app.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.travelmate.app.logic.Capabilities
import com.travelmate.app.logic.TravelContext
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import com.travelmate.app.ui.theme.Space

/**
 * One calm line at the top of Home when something needs attention now (low battery, a plan about to start, offline with no saved map).
 * It reads only what is on the phone. "Hide" keeps that line away until it changes. Shows nothing most of the time.
 */
@Composable
fun HomeSuggestion(tc: TravelContext, onOpen: (String, String) -> Unit) {
    val line = remember(tc.online, tc.offline, tc.batteryPercent, tc.charging, tc.nextPlanMillis, tc.nextPlanTitle) { Capabilities.homeLine(tc) } ?: return
    var hidden by rememberSaveable { mutableStateOf("") }
    if (line.text == hidden) return
    // one slim row (text, Open, close) instead of a tall card, so the trip card and shortcuts stay above the fold
    androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = Space.M), verticalAlignment = Alignment.CenterVertically) {
            Text(line.text, Modifier.weight(1f).padding(vertical = Space.S), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { onOpen(line.group, line.sub) }) { Text("Open") }
            androidx.compose.material3.IconButton(onClick = { hidden = line.text }, Modifier.size(Space.MinTouch)) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Close, "Hide this note") }
        }
    }
}
