package com.travelmate.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.backup.BackupInfo
import com.travelmate.app.logic.PrivacyScore
import com.travelmate.app.logic.StorageLogic
import com.travelmate.app.security.PinStore
import com.travelmate.app.ui.theme.AppCard
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun bucketColor(b: StorageLogic.Bucket) = when (b) {
    StorageLogic.Bucket.DATA -> Color(0xFF0B9A8F); StorageLogic.Bucket.TRANSLATION -> Color(0xFF2F6FDE); StorageLogic.Bucket.SPEECH -> Color(0xFFD6477F)
    StorageLogic.Bucket.MAPS -> Color(0xFFE0A030); StorageLogic.Bucket.DOCUMENTS -> Color(0xFF7E57C2); StorageLogic.Bucket.SNAPSHOTS -> Color(0xFF2E7D32); StorageLogic.Bucket.OTHER -> Color(0xFF8A9A98)
}

/** Shows how well the phone side is protected and where the app's storage goes. */
@Composable
fun StorageScreen(pins: PinStore, ai: AiSettings) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sizes by remember { mutableStateOf<Map<StorageLogic.Bucket, Long>?>(null) }
    var note by remember { mutableStateOf("") }
    var refresh by remember { mutableStateOf(0) }
    var more by remember { mutableStateOf(false) }          // the storage scan and the details below only start when asked for

    LaunchedEffect(refresh, more) {
        if (!more) return@LaunchedEffect
        sizes = withContext(Dispatchers.IO) {
            val roots = listOf(ctx.filesDir, ctx.noBackupFilesDir, ctx.cacheDir, ctx.getDatabasePath("x").parentFile)
            val out = HashMap<StorageLogic.Bucket, Long>()
            roots.filterNotNull().filter { it.exists() }.forEach { r ->
                r.walkTopDown().filter { it.isFile }.forEach { f -> out.merge(StorageLogic.classify(f.absolutePath), f.length(), Long::plus) }
            }
            out
        }
    }

    val items = PrivacyScore.items(pins.hasMain(), pins.hasDuress(), BackupInfo.daysAgo(ctx), ai.enabled && ai.hasKey())
    val score = PrivacyScore.score(items)
    val total = sizes?.values?.sum() ?: 0L

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { com.travelmate.app.ui.theme.ScreenHeader("Privacy and storage", "What is protected, and what takes space", com.travelmate.app.ui.theme.PageIcons.Privacy) }

        item {
            AppCard(title = "How safe is my data?") {
                Text("A score out of 100 for the safety steps you have taken on this phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val ring = if (score >= 80) MaterialTheme.colorScheme.primary else if (score >= 55) Color(0xFFE0A030) else MaterialTheme.colorScheme.error
                    val track = MaterialTheme.colorScheme.surfaceVariant
                    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(96.dp)) {
                            val w = 12.dp.toPx()
                            drawArc(track, 0f, 360f, false, topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w))
                            drawArc(ring, -90f, 360f * score / 100f, false, topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                        }
                        Text("$score", style = MaterialTheme.typography.headlineSmall)
                    }
                    Text(
                        when { score >= 90 -> "Excellent. Your data is well protected."; score >= 70 -> "Good. A couple of easy improvements below."; else -> "Needs attention. Fix the items marked below." },
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    )
                }
                items.forEach { it ->
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Icon(if (it.ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline, null,
                            tint = if (it.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                        androidx.compose.foundation.layout.Column {
                            Text(it.title, style = MaterialTheme.typography.titleSmall)
                            Text(it.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (!more) item { androidx.compose.material3.TextButton(onClick = { more = true }, modifier = Modifier.fillMaxWidth()) { Text("More: storage used, internet use, what the app can access") } }
        if (more) item {
            AppCard(title = "Storage used by Travel Buddy") {
                val s = sizes
                if (s == null) Text("Measuring…", style = MaterialTheme.typography.bodyMedium)
                else {
                    Text(StorageLogic.mb(total), style = MaterialTheme.typography.headlineMedium)
                    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
                        var x = 0f
                        StorageLogic.Bucket.entries.forEach { b ->
                            val frac = if (total == 0L) 0f else (s[b] ?: 0L).toFloat() / total
                            if (frac > 0f) { drawRoundRect(bucketColor(b), Offset(x, 0f), Size((size.width * frac - 2f).coerceAtLeast(2f), size.height), CornerRadius(6f)); x += size.width * frac }
                        }
                    }
                    StorageLogic.Bucket.entries.filter { (s[it] ?: 0L) > 0 }.forEach { b ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Canvas(Modifier.size(12.dp)) { drawCircle(bucketColor(b)) }
                                Text(b.label, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(StorageLogic.mb(s[b] ?: 0L), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text("Language packs can be deleted in Menu > Language packs and map areas in Explore > Maps.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton(onClick = {
                        scope.launch {
                            val freed = withContext(Dispatchers.IO) {
                                var n = 0L
                                listOf("camera", "reports").forEach { d -> File(ctx.cacheDir, d).let { dir -> n += dir.walkTopDown().filter { f -> f.isFile }.sumOf { f -> f.length() }; dir.deleteRecursively() } }
                                n
                            }
                            note = "Cleared ${StorageLogic.mb(freed)} of temporary files."; refresh++
                        }
                    }) { Text("Clear temporary files") }
                    androidx.compose.material3.OutlinedButton(onClick = { WeatherStore.clear(ctx); note = "Saved weather forecast cleared." }) { Text("Clear saved weather") }
                    if ((s[StorageLogic.Bucket.SNAPSHOTS] ?: 0L) > 0) androidx.compose.material3.OutlinedButton(onClick = {
                        scope.launch { withContext(Dispatchers.IO) { com.travelmate.app.backup.Snapshots.deleteAll(ctx) }; note = "Safety copies deleted. A new one is made next week, or tap Save a copy now in Safety."; refresh++ }
                    }) { Text("Delete safety copies") }
                    if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (more) item {
            var saver by remember { mutableStateOf(com.travelmate.app.docs.DataSaver.on(ctx)) }
            val used = remember(refresh) { com.travelmate.app.docs.DataSaver.bytesSinceBoot(ctx) }
            AppCard(title = "Internet use") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text("Data saver", style = MaterialTheme.typography.titleSmall)
                        Text("Downloads and background updates wait for Wi-Fi. The app also remembers what it learns (rates, answers, maps) so it needs the internet less.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(saver, { saver = it; com.travelmate.app.docs.DataSaver.set(ctx, it) })
                }
                Text(if (used < 0) "Internet use is not reported by this phone." else "Used since the phone last restarted: ${StorageLogic.mb(used)} (all of this app's traffic).", style = MaterialTheme.typography.bodyMedium)
                Text("Nothing is sent in the background except a small daily exchange-rate update.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (more) item {
            AppCard(title = "What this app can access") {
                Text("• Microphone: only while Speak or Talk is listening, always with a notification.", style = MaterialTheme.typography.bodyMedium)
                Text("• Location: only when you use it (Go to my area, Nearby, Take me back, Directions, SOS). It stays on the phone, except that a route request sends its start and end points, and the weather forecast sends your position rounded to about 1 km.", style = MaterialTheme.typography.bodyMedium)
                Text("• Bluetooth and Wi-Fi (\"Nearby devices\"): only while \"Sync nearby\" is open in a group, to swap the group's encrypted update with friends' phones close by. It does not use the internet, and it stops by itself after five minutes.", style = MaterialTheme.typography.bodyMedium)
                Text("• Camera: not requested. Photos come from your camera app and are deleted after reading.", style = MaterialTheme.typography.bodyMedium)
                Text("• Internet: language packs, map areas, exchange rates, the weather forecast (Open-Meteo, no account), directions (OpenStreetMap's free routing service, only when you ask for a route) and the optional AI with your own key.", style = MaterialTheme.typography.bodyMedium)
                Text("• No ads, no analytics, no accounts, no tracking.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
