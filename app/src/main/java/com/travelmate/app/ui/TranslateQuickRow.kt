package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.ConvKind
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.ui.theme.Space

/**
 * What the one fixed row under the Translate tabs has opened. Held here (not in a page) so any button elsewhere can open
 * the phrasebook or the history, and so the row looks and works the same on Speak, Talk, Type and Camera.
 */
object QuickView {
    var phrases by mutableStateOf(false)
    var history by mutableStateOf(false)
    var emergency by mutableStateOf(false)
}

/** The three tools every Translate page shares, in one row: Phrases, Emergency and a History icon. Nothing else lives here (keep it short). */
@Composable
fun TranslateQuickRow(
    lang: LangManager, ai: com.travelmate.app.ai.AiSettings?, gateway: com.travelmate.app.ai.AiGateway?,
    current: String, tripCountry: String?, onNeedPack: () -> Unit,
) {
    FirstPairPrompt(lang, tripCountry)
    val choices = rememberLangChoices(lang)
    val pair = rememberLangPair("speak")
    val foreign = if (pair.from != LangData.BASE) pair.from else pair.to
    val speak = rememberSpeaker()
    var message by remember { mutableStateOf("") }
    val pad = PaddingValues(horizontal = 6.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        OutlinedButton(onClick = { QuickView.phrases = true }, Modifier.weight(1f).defaultMinSize(minHeight = 44.dp), contentPadding = pad) {
            Icon(Icons.Filled.BookmarkBorder, null, Modifier.size(18.dp)); Text(" Phrases", maxLines = 1)
        }
        OutlinedButton(onClick = { QuickView.emergency = true }, Modifier.weight(1f).defaultMinSize(minHeight = 44.dp), contentPadding = pad) {
            Icon(Icons.Filled.Warning, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error); Text(" Emergency", maxLines = 1)
        }
        // History is a small icon: it is used less than the two words next to it
        OutlinedButton(onClick = { QuickView.history = true }, Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp), contentPadding = PaddingValues(0.dp)) {
            Icon(Icons.Filled.History, "History of past translations", Modifier.size(22.dp))
        }
    }
    if (QuickView.phrases) PhrasesSheet(lang, onNeedPack) { QuickView.phrases = false }
    if (QuickView.emergency) SosSheet(lang, choices, foreign, onNeedPack) { QuickView.emergency = false }
    if (QuickView.history) {
        val kinds = TranslateQuick.historyOrder(current)
        AlertDialog(
            onDismissRequest = { QuickView.history = false },
            confirmButton = { TextButton(onClick = { QuickView.history = false }) { Text("Close") } },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                    if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    kinds.forEach { k ->
                        PastConversationsCard(k, 0, ai, gateway, { message = it }) { t, code -> speak(t, code)?.let { message = it } }
                    }
                }
            },
        )
    }
}

/**
 * Asked once, the first time Translate opens on a new install: "Which language will you hear most?" (short, skippable).
 * With a trip that has a country, the trip language is used without asking. People who already use the app are not asked.
 */
@Composable
private fun FirstPairPrompt(lang: LangManager, tripCountry: String?) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.applicationContext.getSharedPreferences("tm_pairs", android.content.Context.MODE_PRIVATE) }
    var asking by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf("hi") }
    fun finish() { prefs.edit().putBoolean("first.done", true).apply(); asking = false }
    fun apply(code: String) {
        val e = prefs.edit()
        com.travelmate.app.logic.FirstPair.keys.forEach { e.putString("$it.from", LangData.BASE).putString("$it.to", code) }
        e.putString("recent", code).apply()
        finish()
        PairEpoch.n++
    }
    LaunchedEffect(tripCountry) {
        val info = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
        val existing = info != null && com.travelmate.app.logic.FirstPair.isExistingInstall(info.firstInstallTime, info.lastUpdateTime)
        val stored = com.travelmate.app.logic.FirstPair.keys.any { prefs.contains("$it.from") || prefs.contains("$it.to") }
        val answered = prefs.getBoolean("first.done", false)
        when (com.travelmate.app.logic.FirstPair.decide(answered, stored, existing, tripCountry)) {
            com.travelmate.app.logic.FirstPair.Action.USE_TRIP_LANGUAGE -> apply(com.travelmate.app.logic.FirstPair.tripLanguage(tripCountry)!!)
            com.travelmate.app.logic.FirstPair.Action.ASK -> {
                pick = com.travelmate.app.logic.FirstPair.suggestion(tripCountry, runCatching { lang.currentCountry() }.getOrNull())
                asking = true
            }
            com.travelmate.app.logic.FirstPair.Action.NOTHING -> if (!answered && (existing || stored)) finish()
        }
    }
    if (asking) {
        val choices = rememberLangChoices(lang)
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text("Which language will you hear most?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                    LangDropdown(pick, LangChoices(choices.all.filter { it != LangData.BASE }, choices.packs), { pick = it }, Modifier.fillMaxWidth())
                    Text("You can change it any time on each page.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { apply(pick) }) { Text("Use it") } },
            dismissButton = { TextButton(onClick = { finish() }) { Text("Skip") } },
        )
    }
}

/** Pure rules for the shared row (unit tested). */
object TranslateQuick {
    /** The three kinds of history, with the one for the page you are on first. Camera keeps its own history inside the page. */
    fun historyOrder(current: String): List<ConvKind> {
        val first = when (current) { "Speak" -> ConvKind.SPEAK; "Talk" -> ConvKind.TALK; "Type", "Chat" -> ConvKind.CHAT; else -> ConvKind.SPEAK }
        return listOf(first) + ConvKind.entries.filter { it != first }
    }
    /** The row is on the four Translate tabs (and on nothing else). */
    fun shownOn(page: String) = page in NavData.translateSubs
}
