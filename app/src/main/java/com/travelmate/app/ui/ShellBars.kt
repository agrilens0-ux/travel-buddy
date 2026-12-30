package com.travelmate.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.speech.WhisperModels
import com.travelmate.app.speech.WhisperPrefs
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.Space

/**
 * The bar at the top of every main page: the page name (or a Back arrow when a page is open on top), then the always-there
 * helpers: Search, SOS (small and calm, never a red banner) and the Menu. Every target is at least 48 dp.
 */
@Composable
fun AppTopBar(
    title: String, backLabel: String?, onBack: () -> Unit,
    showAsk: Boolean, onAsk: () -> Unit,
    onSearch: () -> Unit, showSos: Boolean, onSos: () -> Unit, onMenu: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    CapFontScale(1.2f) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.S).defaultMinSize(minHeight = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (backLabel != null) {
                Row(
                    Modifier.defaultMinSize(minHeight = Space.MinTouch).clickable(role = Role.Button, onClick = onBack).padding(horizontal = Space.S),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, if (backLabel == "Back") "Back" else "Back to $backLabel", tint = MaterialTheme.colorScheme.primary)
                    Text("  $backLabel", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
            } else {
                Text(title, Modifier.padding(start = Space.S), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
                if (showAsk) {
                    Row(
                        Modifier.padding(start = Space.S).defaultMinSize(minHeight = Space.MinTouch).clickable(role = Role.Button, onClick = onAsk).padding(horizontal = Space.S),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Psychology, null, tint = BrandNow.gold, modifier = Modifier.size(22.dp))
                        Text(" Ask", style = MaterialTheme.typography.titleSmall, color = BrandNow.gold)
                    }
                }
            }
            Box(Modifier.weight(1f))
            extra?.invoke()
            IconButton(onClick = onSearch, Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.Search, "Search everything on this phone", tint = MaterialTheme.colorScheme.onSurface) }
            if (showSos) Surface(
                onClick = onSos, shape = RoundedCornerShape(50), color = Color.Transparent,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                modifier = Modifier.defaultMinSize(minHeight = 40.dp, minWidth = Space.MinTouch).padding(horizontal = 2.dp).semantics { contentDescription = "SOS, emergency help" },
            ) {
                Box(Modifier.padding(horizontal = Space.M, vertical = Space.S), contentAlignment = Alignment.Center) {
                    Text("SOS", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                }
            }
            IconButton(onClick = onMenu, Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.Menu, "Menu", tint = MaterialTheme.colorScheme.onSurface) }
        }
    }
}

/**
 * The clearer-listening (Whisper) control in the Translate bar. A mic with a small HQ badge: gold when ON, muted when OFF, a
 * progress ring while the model downloads. Tapping opens the same settings block that is in Language packs.
 */
@Composable
fun WhisperTopIcon() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(false) }
    val progress by WhisperModels.progress.collectAsState()
    val state = remember(tick, progress) {
        val ready = WhisperModels.entry(WhisperPrefs.model(ctx))?.let { WhisperModels.isInstalled(ctx, it.id) } == true
        when {
            progress.isNotEmpty() -> "DOWNLOADING"
            WhisperPrefs.enabled(ctx) && ready -> "ON"
            else -> "OFF"
        }
    }
    val pct = progress.values.firstOrNull()?.takeIf { it >= 0 }
    val label = when (state) { "ON" -> "Clearer listening is on"; "DOWNLOADING" -> "Clearer listening is downloading${pct?.let { " $it percent" } ?: ""}"; else -> "Clearer listening is off" }
    val tint = if (state == "ON") BrandNow.gold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    Box(Modifier.size(Space.MinTouch).clickable(role = Role.Button) { open = true }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Mic, null, tint = tint, modifier = Modifier.padding(end = 8.dp, bottom = 4.dp).size(26.dp))
        if (state == "DOWNLOADING") {
            if (pct != null) CircularProgressIndicator(progress = { pct / 100f }, Modifier.size(38.dp), color = BrandNow.gold, strokeWidth = 2.dp)
            else CircularProgressIndicator(Modifier.size(38.dp), color = BrandNow.gold, strokeWidth = 2.dp)
        }
        Surface(
            shape = RoundedCornerShape(6.dp), color = if (state == "ON") BrandNow.gold else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp, bottom = 8.dp),
        ) {
            Text(
                if (state == "DOWNLOADING" && pct != null) "$pct%" else "HQ", fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                color = if (state == "ON") Color(0xFF1A1405) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
            )
        }
    }
    if (open) {
        var status by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { open = false; tick++ },
            title = { Text("Listening") },
            text = {
                androidx.compose.foundation.layout.Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                    ListeningQuality(onChange = { tick++ })
                    androidx.compose.material3.HorizontalDivider()
                    WhisperSettings(mobileData = false, inCard = false, onChange = { tick++ }) { status = it }
                    if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            },
            confirmButton = { TextButton(onClick = { open = false; tick++ }) { Text("Done") } },
        )
    }
}
