package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.travelmate.app.ui.theme.AppCard

/**
 * One calm line at the top of Home when something needs attention now (low battery, a plan about to start, offline with no saved map).
 * It reads only what is on the phone. "Hide" keeps that line away until it changes. Shows nothing most of the time.
 */
@Composable
fun HomeSuggestion(tc: TravelContext, onOpen: (String, String) -> Unit) {
    val line = remember(tc.online, tc.offline, tc.batteryPercent, tc.charging, tc.nextPlanMillis, tc.nextPlanTitle) { Capabilities.homeLine(tc) } ?: return
    var hidden by rememberSaveable { mutableStateOf("") }
    if (line.text == hidden) return
    AppCard {
        Text(line.text, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { hidden = line.text }) { Text("Hide") }
            TextButton(onClick = { onOpen(line.group, line.sub) }) { Text("Open") }
        }
    }
}
