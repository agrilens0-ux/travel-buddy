package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.lang.TransPrefs
import com.travelmate.app.lang.Translations
import com.travelmate.app.logic.TransMode
import com.travelmate.app.logic.Translation
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText

/**
 * "Translation quality": Offline / Better / Auto. Sits under "Listening quality" in the Listening dialog and on the Languages page.
 * Better and Auto need AI turned on with a saved key, and a one-time plain notice about where the text goes.
 */
@Composable
fun TranslationQuality(onChange: () -> Unit = {}) {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(TransPrefs.mode(ctx)) }
    var hindi by remember { mutableStateOf(TransPrefs.hindiRoman(ctx)) }
    var ask by remember { mutableStateOf<TransMode?>(null) }
    var needKey by remember { mutableStateOf(false) }
    val ai = remember { AiSettings(ctx) }
    val ready = ai.enabled && ai.hasKey()
    val gold = SegmentedButtonDefaults.colors(activeContainerColor = BrandNow.gold, activeContentColor = Color(0xFF1A1405))
    fun choose(m: TransMode) {
        when {
            m == TransMode.OFFLINE -> { mode = m; TransPrefs.setMode(ctx, m); onChange() }
            !ready -> needKey = true
            !TransPrefs.consent(ctx) -> ask = m
            else -> { mode = m; TransPrefs.setMode(ctx, m); onChange() }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Translation", style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val items = listOf(TransMode.OFFLINE to "On this phone", TransMode.BETTER to "Better (AI)", TransMode.AUTO to "Automatic")
            items.forEachIndexed { i, (m, label) ->
                SegmentedButton(selected = mode == m, onClick = { choose(m) }, shape = SegmentedButtonDefaults.itemShape(i, items.size), colors = gold) { Text(label) }
            }
        }
        HintText(
            when (mode) {
                TransMode.OFFLINE -> "Translates on the phone with downloaded packs. Nothing is sent anywhere. Plain wording, weaker for idioms and Hindi."
                TransMode.BETTER -> "Uses your own AI key for more natural translations. Text is sent to your AI service. If it is slow or fails, the phone translates by itself."
                TransMode.AUTO -> "Better when you are online and have a key, otherwise on this phone. Text is sent to your AI service only when it uses Better."
            }
        )
        if (mode != TransMode.OFFLINE) {
            LabeledCheck(hindi, { hindi = it; TransPrefs.setHindiRoman(ctx, it) }, "Write Hindi in Roman letters (Hinglish) instead of Devanagari")
        }
    }
    if (needKey) AlertDialog(
        onDismissRequest = { needKey = false },
        title = { Text("Better translation needs your AI key") },
        text = { Text("It uses your own AI service (for example a free Gemini key). Turn on AI and save a key in Menu > AI settings, then come back and choose Better or Auto.") },
        confirmButton = { TextButton(onClick = { needKey = false }) { Text("OK") } },
    )
    ask?.let { m ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text("Better translation and privacy") },
            text = { Text(TransPrefs.notice(ai.provider.label)) },
            confirmButton = { TextButton(onClick = { TransPrefs.setConsent(ctx); TransPrefs.setMode(ctx, m); mode = m; ask = null; onChange() }) { Text("I understand, use it") } },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Not now") } },
        )
    }
}

/** A small line under a result: which engine made it. Shows nothing for a normal offline result. */
@Composable
fun TranslationBadge(t: Translation?) {
    val ctx = LocalContext.current
    val label = t?.let { Translations.badge(it, remember { AiSettings(ctx).provider.label }) }.orEmpty()
    if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelSmall, color = if (t?.isAi == true) BrandNow.gold else MaterialTheme.colorScheme.onSurfaceVariant)
}

/** "Open in Google Translate": the user's own tap. Opens the app, or the web page, or says nothing can. */
@Composable
fun OpenInGoogleTranslate(text: String, from: String, to: String, onMessage: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val online by rememberOnline()
    if (!online) return                          // it opens a web page, so it cannot work offline: hidden instead of a dead button
    TextButton(enabled = text.isNotBlank(), onClick = { Translations.openInGoogleTranslate(ctx, text, from, to)?.let(onMessage) }) {
        Text("Open in Google Translate")
    }
}
