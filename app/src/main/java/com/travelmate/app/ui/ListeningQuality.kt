package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.ai.GeminiListen
import com.travelmate.app.logic.ListenChoice
import com.travelmate.app.speech.ListenPrefs
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText

/**
 * "Listening quality": Auto / Online / Offline, then (when online is possible) which online engine: Google speech or Gemini with
 * the user's own key. The first time Gemini is chosen, a plain notice says the recording goes to that key.
 */
@Composable
fun ListeningQuality(onChange: () -> Unit = {}) {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(ListenPrefs.mode(ctx)) }
    var engine by remember { mutableStateOf(ListenPrefs.onlineEngine(ctx)) }
    var help by remember { mutableStateOf(ListenPrefs.helpWithGemini(ctx)) }
    var ask by remember { mutableStateOf<String?>(null) }           // which choice is waiting for the notice: "engine" or "help"
    val geminiReady = remember(mode, engine, help) { ListenPrefs.geminiReady(ctx) }
    val gold = SegmentedButtonDefaults.colors(activeContainerColor = BrandNow.gold, activeContentColor = Color(0xFF1A1405))

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Listening", style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val items = listOf(ListenChoice.Mode.AUTO to "Automatic", ListenChoice.Mode.ONLINE to "Online", ListenChoice.Mode.OFFLINE to "On this phone")
            items.forEachIndexed { i, (m, label) ->
                SegmentedButton(
                    selected = mode == m, onClick = { mode = m; ListenPrefs.setMode(ctx, m); onChange() },
                    shape = SegmentedButtonDefaults.itemShape(i, items.size), colors = gold,
                ) { Text(label) }
            }
        }
        HintText(ListenChoice.modeHelp(mode))
        if (mode != ListenChoice.Mode.OFFLINE) {
            Text("Online listening by", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val items = listOf(ListenChoice.OnlineEngine.GOOGLE to "Google speech", ListenChoice.OnlineEngine.GEMINI to "Gemini (your key)")
                items.forEachIndexed { i, (e, label) ->
                    SegmentedButton(
                        selected = engine == e,
                        onClick = {
                            if (e == ListenChoice.OnlineEngine.GEMINI && !geminiReady) return@SegmentedButton
                            if (e == ListenChoice.OnlineEngine.GEMINI && ListenChoice.noticeNeeded(ListenPrefs.geminiConsent(ctx))) ask = "engine"
                            else { engine = e; ListenPrefs.setOnlineEngine(ctx, e); onChange() }
                        },
                        enabled = e == ListenChoice.OnlineEngine.GOOGLE || geminiReady,
                        shape = SegmentedButtonDefaults.itemShape(i, items.size), colors = gold,
                    ) { Text(label) }
                }
            }
            HintText(
                if (!geminiReady) "Gemini listening needs AI turned on with Gemini chosen and a Gemini key saved (Menu > AI settings). Google speech needs no key."
                else if (engine == ListenChoice.OnlineEngine.GEMINI) "Gemini writes down what you said using your own key, so it uses some of your monthly limit. It is often better for quiet, accented or Hindi speech. If it fails, the other listening takes over."
                else "Google speech is free and fast. It is what Google Translate uses."
            )
            if (geminiReady && engine == ListenChoice.OnlineEngine.GOOGLE) {
                LabeledCheck(help, {
                    if (it && ListenChoice.noticeNeeded(ListenPrefs.geminiConsent(ctx))) ask = "help"
                    else { help = it; ListenPrefs.setHelpWithGemini(ctx, it); onChange() }
                }, "If Google hears nothing twice in a row, let Gemini try (uses your key)")
            }
        }
    }

    androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 6.dp))
    TranslationQuality(onChange)

    if (ask != null) AlertDialog(
        onDismissRequest = { ask = null },
        title = { Text("Gemini listening and privacy") },
        text = { Text(GeminiListen.notice()) },
        confirmButton = {
            TextButton(onClick = {
                ListenPrefs.setGeminiConsent(ctx)
                if (ask == "engine") { engine = ListenChoice.OnlineEngine.GEMINI; ListenPrefs.setOnlineEngine(ctx, engine) }
                else { help = true; ListenPrefs.setHelpWithGemini(ctx, true) }
                ask = null; onChange()
            }) { Text("I understand, use it") }
        },
        dismissButton = { TextButton(onClick = { ask = null }) { Text("Not now") } },
    )
}
