package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travelmate.app.speech.SpeechException
import com.travelmate.app.speech.WhisperModels
import com.travelmate.app.speech.WhisperPrefs
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The "Clearer listening" (Whisper) block: switch, model choice, download with progress, delete. */
@Composable
fun WhisperSettings(mobileData: Boolean, inCard: Boolean = true, onChange: () -> Unit = {}, onStatus: (String) -> Unit) {
    if (!com.travelmate.app.BuildConfig.CLEARER_LISTENING) return          // not in a Google Play build (it would download native code)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(WhisperPrefs.enabled(ctx)) }
    var chosen by remember { mutableStateOf(WhisperPrefs.model(ctx)) }
    var have by remember { mutableStateOf(WhisperModels.installed(ctx)) }
    var job by remember { mutableStateOf<Job?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }
    val progress: Map<String, Int> by WhisperModels.progress.collectAsState()

    val body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        val light = WhisperModels.entry("base")?.mb ?: 153; val standard = WhisperModels.entry("small")?.mb ?: 358
        HintText("Clearer listening. Adds about 25 MB plus a model of $light MB (Light) or $standard MB (Standard) to your phone only when you switch it on. Best on Wi-Fi. Works offline. English works best; Hindi is not reliable yet. The words appear a moment after you stop speaking. Everything stays on this phone.")
        LabeledCheck(on, { on = it; WhisperPrefs.setEnabled(ctx, it); onChange() }, "Use clearer listening in Speak, Talk and Chat")
        if (on && WhisperModels.entry(chosen)?.let { it.id in have } != true)
            Text("Not downloaded yet, so the normal listening is used for now.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        WhisperModels.catalog.forEach { e ->
            val installed = e.id in have
            val pct = progress[e.id]
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TextButton(onClick = { chosen = e.id; WhisperPrefs.setModel(ctx, e.id); onChange() }) { Text((if (chosen == e.id) "● " else "○ ") + "${e.label} (${e.mb} MB)") }
                    Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        when {
                            installed -> "Ready, works offline · ${WhisperModels.sizeOnDisk(ctx, e.id) / 1_048_576} MB on phone"
                            pct != null -> if (pct == -1) "Checking the download…" else "Downloading $pct%"
                            else -> "Download ${e.mb} MB. Needs about that much free space."
                        }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (installed) TextButton(onClick = { WhisperModels.delete(ctx, e.id); have = WhisperModels.installed(ctx); onChange(); onStatus("${e.label} speech model deleted.") }) { Text("Delete") }
                else if (busyId == e.id) TextButton(onClick = { job?.cancel() }) { Text("Stop") }
                else Button(enabled = busyId == null, onClick = {
                    busyId = e.id
                    job = scope.launch {
                        onStatus(try { WhisperModels.download(ctx, e.id, onlyUnmetered = !mobileData); "${e.label} speech model is ready." }
                        catch (ex: SpeechException) { ex.message ?: "Download failed." }
                        catch (ex: kotlinx.coroutines.CancellationException) { "Download stopped. Tap Get to continue it later." })
                        have = WhisperModels.installed(ctx); busyId = null; onChange()
                    }
                }) { Text("Get") }
            }
        }
        HintText("Light is clearly weaker than Standard, especially for Hindi. If high accuracy listening ever fails, the normal listening takes over by itself.")
    }
    if (inCard) AppCard(title = "Clearer listening (on this phone)", content = body)
    else Column(verticalArrangement = Arrangement.spacedBy(6.dp), content = body)
}
