package com.travelmate.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.travelmate.app.data.ConvLine
import com.travelmate.app.data.TranscriptDao
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.lang.Translations
import com.travelmate.app.logic.ChatRules
import com.travelmate.app.logic.ListenChoice
import com.travelmate.app.logic.PhrasebookData
import com.travelmate.app.logic.Translation
import com.travelmate.app.logic.Turn
import com.travelmate.app.speech.ListenPlan
import com.travelmate.app.speech.ListenPrefs
import com.travelmate.app.speech.PushToTalk
import com.travelmate.app.talk.ChatLive
import com.travelmate.app.talk.ConvState
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.Space
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/**
 * Chat: a written conversation with WhatsApp-style bubbles. Each message is two bubbles: the words as written (grey, left) and the
 * translation (gold, right), both with a speaker, the time and the language. Type, or tap Speak. Swap the languages to write
 * the other person's reply.
 */
@Composable
fun ChatPage(
    lang: LangManager, onNeedPack: () -> Unit,
    ai: com.travelmate.app.ai.AiSettings?, gateway: com.travelmate.app.ai.AiGateway?,
    onGoHistory: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val chatLines by ChatLive.lines.collectAsState()
    val running by ConvState.running.collectAsState()
    val prefsTick by ListenPrefs.changed.collectAsState()
    val pair = rememberLangPair("chat")
    val choices = rememberLangChoices(lang)
    val missing = choices.missing(pair.from, pair.to)
    val speak = rememberSpeaker()
    val clip = LocalClipboardManager.current
    val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var lastTrans by remember { mutableStateOf<Translation?>(null) }
    var dictating by remember { mutableStateOf(false) }
    var engineNote by remember { mutableStateOf("") }
    var speechFix by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showPhrases by remember { mutableStateOf(false) }
    var showSos by remember { mutableStateOf(false) }
    var showListening by remember { mutableStateOf(false) }
    var showBig by remember { mutableStateOf<String?>(null) }
    var engineMenu by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf<com.travelmate.app.data.PastConversation?>(null) }
    val dirs = remember { mutableStateMapOf<Long, Pair<String, String>>() }       // which way each message went (this session)
    val roman = remember { mutableStateMapOf<Long, String>() }                    // the Latin-letter reading, when the translator gave one

    val ptt = remember { PushToTalk(ctx) }
    DisposableEffect(Unit) { onDispose { ptt.shutdown() } }
    val foreign = if (pair.from != LangData.BASE) pair.from else pair.to

    fun say(text: String) {
        val t = text.trim()
        if (t.isEmpty() || working) return
        if (missing.isNotEmpty()) { message = ChatRules.needPackMessage(missing.map { LangData.name(it) }); return }
        message = ""
        working = true
        val from = pair.from; val to = pair.to
        scope.launch {
            try {
                val turns = chatLines.takeLast(8).map { Turn(if (it.mine) "Me" else "Them", it.spoken) }
                val tr = Translations.translate(ctx, t, from, to, turns); lastTrans = tr
                val now = System.currentTimeMillis()
                ChatLive.add(ConvLine(from == LangData.BASE, t, tr.text, now))
                dirs[now] = from to to
                tr.romanized?.let { roman[now] = it }
                if (ChatUi.autoSpeak) speak(tr.text, to)?.let { message = it }
                input = ""
            } catch (e: Exception) { message = "Could not translate. " + com.travelmate.app.logic.Friendly.why(e, "translating") + " Is the ${LangData.name(to)} pack downloaded?" }
            working = false
        }
    }

    fun startDictation() {
        message = ""; engineNote = ""; dictating = true; speechFix = false
        ptt.start(
            pair.from,
            PushToTalk.Listener(
                onPartial = { input = it },
                onFinal = { heard -> dictating = false; input = heard },
                onError = { dictating = false; message = it; speechFix = ptt.needsSettings },
                onLevel = { ConvState.level.value = it },
                onEngine = { engineNote = it },
                onRetry = { engineNote = it },
            ),
            LangData.name(pair.from),
        )
    }
    var micBlocked by remember { mutableStateOf(false) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micBlocked = !ok && PermHelp.blocked(ctx, Manifest.permission.RECORD_AUDIO)
        if (ok) startDictation()
        else message = "The microphone is off for Travel Buddy, so dictation cannot listen. " + if (micBlocked) "Turn it on in the phone's settings. You can still type." else "Tap the mic again to allow it, or type."
    }
    fun dictate() {
        if (dictating) { ptt.stopNow(); return }
        if (running) { message = "Pause listening on the Speak tab first, then try again."; return }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startDictation()
        else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }
    fun endChat() {
        if (dictating) { ptt.cancel(); dictating = false }
        val cs = com.travelmate.app.data.ConversationStore(ctx)
        val c = cs.add(com.travelmate.app.data.ConvKind.CHAT, foreign, chatLines)
        if (c != null && !cs.lastWriteOk) { message = com.travelmate.app.data.SafeFile.NO_SPACE_MESSAGE; return }       // keep the live text so nothing is lost
        if (c == null) { message = "Nothing was said yet, so there is nothing to save."; return }
        ChatLive.clear(); input = ""; ended = c
    }

    ended?.let { c -> SummaryDialog(c, ended = true, ai = ai, gateway = gateway, onMessage = { message = it }, onClose = { ended = null }) }
    if (showPhrases) PhrasesSheet(lang, onNeedPack) { showPhrases = false }
    if (showSos) SosSheet(lang, choices, foreign, onNeedPack) { showSos = false }
    if (showListening) ListeningDialog { showListening = false }
    showBig?.let { t -> AlertDialog(onDismissRequest = { showBig = null }, confirmButton = { TextButton(onClick = { showBig = null }) { Text("Close") } }, text = { Text(t, fontSize = 40.sp, lineHeight = 48.sp) }) }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this chat?") },
        text = { Text("The ${chatLines.size} message${if (chatLines.size == 1) "" else "s"} on screen are removed. Nothing is saved. To keep them, use End and save first.") },
        confirmButton = { TextButton(onClick = { ChatLive.clear(); confirmDelete = false }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep it") } },
    )

    val last = chatLines.lastOrNull()
    val lastDir = last?.let { dirs[it.timeMillis] } ?: (pair.from to pair.to)

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.S)) {
        // ----- header: the language pair and the trash -----
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, Brand.Gold.copy(alpha = 0.25f))) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.S, vertical = Space.S), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { LangPairRow(pair, choices, enabled = !dictating) }
                IconButton(enabled = chatLines.isNotEmpty(), onClick = { confirmDelete = true }, modifier = Modifier.size(Space.MinTouch)) {
                    Icon(Icons.Filled.Delete, "Delete this chat", tint = if (chatLines.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                }
            }
        }

        // ----- the bubbles -----
        val listState = rememberLazyListState()
        LaunchedEffect(chatLines.size) { if (chatLines.isNotEmpty()) listState.animateScrollToItem(chatLines.size - 1) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (chatLines.isEmpty()) Column(Modifier.fillMaxSize().padding(Space.L), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Write a message in ${LangData.name(pair.from)}.", style = MaterialTheme.typography.titleMedium)
                Text("You get a grey bubble with your words and a gold bubble with the ${LangData.name(pair.to)} translation. Tap the swap arrows to write the other person's reply.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(Space.S)) {
                itemsIndexed(chatLines, key = { i, l -> "${l.timeMillis}-$i" }) { _, l ->
                    val (f, t) = dirs[l.timeMillis] ?: (if (l.mine) LangData.BASE to foreign else foreign to LangData.BASE)
                    val time = fmt.format(Date(l.timeMillis))
                    Column(verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                        ChatBubble(l.spoken, "${LangData.name(f)} • $time", gold = false, onSpeak = { speak(l.spoken, f)?.let { message = it } })
                        ChatBubble(l.translated, "${LangData.name(t)} • $time", gold = true, extra = roman[l.timeMillis], onSpeak = { speak(l.translated, t)?.let { message = it } }, onFull = { showBig = l.translated })
                    }
                }
            }
        }

        // ----- engine badge and Open in Google Translate -----
        if (last != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TranslationBadge(lastTrans)
            Box(Modifier.weight(1f))
            OpenInGoogleTranslate(last.spoken, lastDir.first, lastDir.second) { message = it }
        }
        if (missing.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            Text("${missing.joinToString(" and ") { LangData.name(it) }} not on this phone yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
            FilledTonalButton(onClick = onNeedPack) { Text("Download") }
        }
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        if (micBlocked && message.isNotEmpty()) OpenPhoneSettingsButton()
        if (speechFix && message.isNotEmpty()) FilledTonalButton(onClick = { com.travelmate.app.speech.SpeechHelp.openSettings(ctx)?.let { message = it; speechFix = false } }) { Text("Open speech settings") }

        // ----- shortcuts: phrases, SOS, history, end and save, and the voice choices -----
        val quick = remember(chatLines.size, showPhrases, pair.from) {
            if (pair.from != LangData.BASE) emptyList() else {
                val p = ctx.getSharedPreferences("tm_prefs", Context.MODE_PRIVATE)
                PhrasebookData.quick(PhrasebookData.parseOwn(p.getString("own_phrases", "")), p.getStringSet("fav_phrases", emptySet()).orEmpty(), limit = 8)
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            item { AssistChip(onClick = { showPhrases = true }, label = { Text("Phrases") }) }
            item { AssistChip(onClick = { showSos = true }, label = { Text("SOS") }, leadingIcon = { Icon(Icons.Filled.Warning, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error) }) }
            item { AssistChip(onClick = onGoHistory, label = { Text("History") }, leadingIcon = { Icon(Icons.Filled.History, null, Modifier.size(18.dp)) }) }
            item { AssistChip(enabled = chatLines.isNotEmpty(), onClick = { endChat() }, label = { Text("End and save") }, leadingIcon = { Icon(Icons.Filled.Save, null, Modifier.size(18.dp)) }) }
            item { FilterChip(selected = ChatUi.autoSpeak, onClick = { ChatUi.autoSpeak = !ChatUi.autoSpeak }, label = { Text("Speak aloud") }) }
            item { FilterChip(selected = ChatUi.slow, onClick = { ChatUi.slow = !ChatUi.slow }, label = { Text("Slow voice") }) }
            if (pair.from == LangData.BASE) {
                items(quick) { q -> AssistChip(enabled = !working, onClick = { say(q) }, label = { Text(q) }) }
            }
        }

        if (dictating) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            val level by ConvState.level.collectAsState(); ListeningOrb(level, diameter = 44.dp)
            Text(if (engineNote.isNotEmpty()) "Listening… tap Voice when done. $engineNote" else "Listening… tap Voice when done.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        }

        // ----- the message box and send -----
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            OutlinedTextField(
                input, { input = it }, modifier = Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(50),
                placeholder = { Text("Type a message…") }, leadingIcon = { Icon(Icons.Filled.Keyboard, null) },
            )
            Surface(
                onClick = { say(input) }, enabled = input.isNotBlank() && !dictating && !working, shape = CircleShape, color = Brand.Gold,
                modifier = Modifier.size(52.dp),
            ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Filled.Send, "Translate and send", tint = Color(0xFF1A1405)) } }
        }

        // ----- Speak / Copy / Share / Clear -----
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            Box(Modifier.weight(1.4f)) {                   // wider: the word Voice and the arrow must fit at large text sizes
                ChatActionBox(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable(onClickLabel = "Talk instead of typing") { dictate() }.padding(vertical = Space.S), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(if (dictating) Icons.Filled.Stop else Icons.Filled.Mic, if (dictating) "Stop listening" else "Talk instead of typing", tint = if (dictating) MaterialTheme.colorScheme.error else Brand.Gold)
                            Text(if (dictating) "Stop" else "Voice", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        Box(Modifier.size(Space.MinTouch).clickable(onClickLabel = "Choose how the phone listens") { engineMenu = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.KeyboardArrowDown, "Listening choices", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                DropdownMenu(engineMenu, { engineMenu = false }) {
                    val mode = remember(prefsTick) { ListenPrefs.mode(ctx) }
                    listOf(ListenChoice.Mode.AUTO to "Listening: Automatic", ListenChoice.Mode.ONLINE to "Listening: Online", ListenChoice.Mode.OFFLINE to "Listening: On this phone").forEach { (m, label) ->
                        DropdownMenuItem(text = { Text((if (m == mode) "✓ " else "   ") + label) }, onClick = { ListenPrefs.setMode(ctx, m); engineMenu = false })
                    }
                    DropdownMenuItem(text = { Text("More listening choices…") }, onClick = { engineMenu = false; showListening = true })
                    DropdownMenuItem(enabled = false, text = { Text(ListenPlan.idleLabel(ctx, pair.from, LangData.name(pair.from)), style = MaterialTheme.typography.labelSmall) }, onClick = {})
                }
            }
            ChatActionBox(Modifier.weight(1f).clickable(enabled = last != null, onClickLabel = "Copy the last translation") { clip.setText(AnnotatedString(last!!.translated)); message = "Copied." }) {
                ChatActionLabel(Icons.Filled.ContentCopy, "Copy", last != null)
            }
            ChatActionBox(Modifier.weight(1f).clickable(enabled = last != null, onClickLabel = "Share the last message") { shareText(ctx, "${last!!.spoken}\n${last.translated}") }) {
                ChatActionLabel(Icons.Filled.Share, "Share", last != null)
            }
            ChatActionBox(Modifier.weight(1f).clickable(enabled = input.isNotEmpty(), onClickLabel = "Clear the text box") { if (dictating) { ptt.cancel(); dictating = false }; input = "" }) {
                ChatActionLabel(Icons.Filled.Backspace, "Clear", input.isNotEmpty())
            }
        }
    }
}

@Composable
private fun ChatActionBox(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, Brand.Gold.copy(alpha = 0.25f)), modifier = modifier) { content() }
}

@Composable
private fun ChatActionLabel(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean) {
    Column(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).padding(vertical = Space.S), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = if (enabled) Brand.Gold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
    }
}

/** One bubble: grey on the left for the original words, gold on the right for the translation. */
@Composable
fun ChatBubble(text: String, caption: String, gold: Boolean, onSpeak: () -> Unit, extra: String? = null, onFull: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (gold) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (gold) Brand.Gold else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (gold) 20.dp else 4.dp, bottomEnd = if (gold) 4.dp else 20.dp),
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            val ink = if (gold) Color(0xFF1A1405) else MaterialTheme.colorScheme.onSurface
            val soft = if (gold) Color(0xFF3A2F12) else MaterialTheme.colorScheme.onSurfaceVariant
            Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f, fill = false)) {
                    Text(text, style = MaterialTheme.typography.titleMedium, color = ink)
                    if (!extra.isNullOrBlank()) Text(extra, style = MaterialTheme.typography.bodySmall, color = soft)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(caption, style = MaterialTheme.typography.labelSmall, color = soft, modifier = Modifier.weight(1f, fill = false))
                        if (onFull != null) IconButton(onClick = onFull, Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.Fullscreen, "Show full screen", tint = ink) }
                    }
                }
                IconButton(onClick = onSpeak, Modifier.size(Space.MinTouch)) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Play", tint = ink) }
            }
        }
    }
}
