package com.travelmate.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.travelmate.app.data.TranscriptDao
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.talk.ConvState
import com.travelmate.app.talk.ConversationService
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** The three views of the Chat tab. */
enum class ChatTab { TYPE, PHRASES, HISTORY }

/** Which view of Chat is open, so other screens can send you straight to the phrasebook or the history. */
object ChatView { var tab by mutableStateOf(ChatTab.TYPE) }

/**
 * Speak: the hands-free translator. One button starts listening and it keeps going in the background (screen off, other apps open)
 * until you stop it. Everything people say is translated into English in the big box, and the original words are kept beside it.
 */
@Composable
fun LiveListenScreen(
    lang: LangManager, dao: TranscriptDao,
    ai: com.travelmate.app.ai.AiSettings? = null, gateway: com.travelmate.app.ai.AiGateway? = null,
    onNeedPack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by dao.all().collectAsState(initial = emptyList())
    val running by ConvState.running.collectAsState()
    val status by ConvState.status.collectAsState()
    val level by ConvState.level.collectAsState()
    var packs by remember { mutableStateOf(listOf<String>()) }
    var message by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }

    LaunchedEffect(Unit) { packs = runCatching { lang.downloaded().sorted() }.getOrDefault(emptyList()) }
    val active = if (ChatUi.chosen in packs) ChatUi.chosen else packs.firstOrNull().orEmpty()
    val langName = if (active.isEmpty()) "" else LangData.name(active)

    fun startListening() {
        ContextCompat.startForegroundService(ctx, Intent(ctx, ConversationService::class.java).putExtra(ConversationService.EXTRA_LANG, active))
    }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] == true) startListening() else message = "Microphone permission is needed to listen."
    }
    fun start() {
        message = ""
        val need = buildList { add(Manifest.permission.RECORD_AUDIO); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening()
        else askPermissions.launch(need.toTypedArray())
    }
    fun stop() { ctx.startService(Intent(ctx, ConversationService::class.java).setAction(ConversationService.ACTION_STOP)) }

    // Speak keeps its own conversation (the saved lines here are only Speak's). "End conversation" stops listening, files the lines
    // under Past Speak conversations and offers a summary for Notes.
    val engine by ConvState.engine.collectAsState()
    var ended by remember { mutableStateOf<com.travelmate.app.data.PastConversation?>(null) }
    var pastRefresh by remember { mutableStateOf(0) }
    fun endConversation() {
        if (running) stop()
        val rows = saved.sortedBy { it.timeMillis }
        val lines = rows.map { com.travelmate.app.data.ConvLine(false, it.original, it.english, it.timeMillis) }
        val c = com.travelmate.app.data.ConversationStore(ctx).add(com.travelmate.app.data.ConvKind.SPEAK, active, lines)
        if (c == null) { message = "Nothing was said yet, so there is nothing to save."; return }
        scope.launch { rows.forEach { dao.delete(it) } }
        pastRefresh++
        ended = c
    }
    var showHistory by remember { mutableStateOf(false) }
    if (showHistory) HistoryDialog(com.travelmate.app.data.ConvKind.SPEAK, pastRefresh, ai, gateway, onMessage = { message = it }, onClose = { showHistory = false })
    // read each new translation aloud (off by default: the speaker can be heard by the microphone, so headphones are best)
    val speakAloud = rememberSpeaker()
    var readAloud by remember { mutableStateOf(false) }
    val newest = saved.maxByOrNull { it.timeMillis }
    var lastSpoken by remember { mutableStateOf(newest?.id) }
    LaunchedEffect(newest?.id) {
        if (newest != null && newest.id != lastSpoken) {
            lastSpoken = newest.id
            if (readAloud && running) speakAloud(newest.english, "en")?.let { message = it }
        }
    }
    ended?.let { c -> SummaryDialog(c, ended = true, ai = ai, gateway = gateway, onMessage = { message = it }, onClose = { ended = null }) }

    if (notice != null) AlertDialog(
        onDismissRequest = { notice = null },
        confirmButton = { TextButton(onClick = { notice = null }) { Text("Close") } },
        text = { Text(notice!!, fontSize = 28.sp, lineHeight = 36.sp) },
    )

    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenHeader("Speak","Listens in the background and translates what people say", PageIcons.Speak)
        TabIntro("Speak: someone speaks, you see and hear the translation. One way only. For two people taking turns, use Talk.")
        TabActions(onHistory = { showHistory = true }, endEnabled = running || saved.isNotEmpty(), onEnd = { endConversation() })
        if (packs.isEmpty()) {
            AppCard {
                Text("Talk to people in their own language", style = MaterialTheme.typography.titleMedium)
                Text("Download the language you need once, then it listens and translates with no internet.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onNeedPack) { Text("Choose a language") }
            }
            return@Column
        }

        AppCard {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(packs) { code -> FilterChip(selected = code == active, enabled = !running, onClick = { ChatUi.chosen = code }, label = { Text(LangData.name(code)) }) }
            }
            val offline = com.travelmate.app.speech.SpeechPrefs.useOffline(ctx, active)
            com.travelmate.app.ui.theme.HintText(
                when {
                    (running && engine == "whisper") || (!running && com.travelmate.app.speech.WhisperPrefs.activeModel(ctx) != null) ->
                        "Understanding $langName with high accuracy listening (Whisper): no internet needed, words appear a moment after you pause."
                    running && engine == "on-device" -> "Understanding $langName with the phone's own speech (works without internet)."
                    running && engine == "system" -> "Understanding $langName with the phone's online speech service (needs internet)."
                    offline -> "Understanding $langName with the downloaded offline model: no internet needed."
                    else -> "Understanding $langName with the phone's speech service. It uses its own offline speech if the phone has it, otherwise the online service (needs internet)."
                },
            )
            Button(
                onClick = { if (running) stop() else start() },
                modifier = Modifier.fillMaxWidth().height(60.dp),
                colors = if (running) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors(),
            ) {
                Icon(if (running) Icons.Filled.Stop else Icons.Filled.Mic, null)
                Text(if (running) "  Listening… tap to stop" else "  Start listening", style = MaterialTheme.typography.titleMedium)
            }
            if (running) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ListeningOrb(level) }
                Text("● Microphone ON, also with the screen off. Tell people you are using a translator.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
            }
            // why listening stopped by itself (for example no speech service on the phone)
            if (!running && status.isNotEmpty() && !status.startsWith("Listening") && !status.startsWith("Loading")) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (status.contains("speech service") || status.contains("speech recognition"))
                    FilledTonalButton(onClick = { com.travelmate.app.speech.SpeechHelp.openSettings(ctx)?.let { message = it } }) { Text("Open speech settings") }
            }
            LabeledCheck(readAloud, { readAloud = it }, "Read each translation aloud (headphones work best)")
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { scope.launch { notice = runCatching { lang.translate(NOTICE_EN, "en", active) }.getOrElse { "Could not translate: ${it.message}" } } }) {
                Text("Tell them I am using a translator")
            }
        }

        // the big box: what people said, in English, newest first
        // (a plain column, not a nested list: the whole Speak page scrolls, so Past conversations are never squeezed into a few lines)
        Card(
            Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            val lines = remember(saved) { saved.sortedByDescending { it.timeMillis }.take(40) }
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("This Speak conversation", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (lines.isEmpty()) Text(
                    if (running) "Listening… what people say will appear here in English." else "Press Start listening. Everything people say near you is translated here, even with the screen off.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                lines.forEach { t ->
                    androidx.compose.runtime.key(t.id) { ConvLineBubble(com.travelmate.app.data.ConvLine(false, t.original, t.english, t.timeMillis), langName) }
                }
            }
        }
    }
}

/** Chat: type or pick a phrase and hear it in their language, plus the phrasebook and the history of what was said, in one place. */
@Composable
fun ChatHub(
    lang: LangManager, dao: TranscriptDao, onNeedPack: () -> Unit,
    ai: com.travelmate.app.ai.AiSettings?, gateway: com.travelmate.app.ai.AiGateway?, country: String?, onOpenTalk: () -> Unit,
) {
    val tab = ChatView.tab
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenHeader("Chat", "Type or talk, both sides translated", PageIcons.Chat)
        TabIntro("Chat: a written conversation. Type or talk for yourself and for the other person; both sides are translated.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = tab == ChatTab.TYPE, onClick = { ChatView.tab = ChatTab.TYPE }, label = { Text("Write or talk") })
            FilterChip(selected = tab == ChatTab.PHRASES, onClick = { ChatView.tab = ChatTab.PHRASES }, label = { Text("Phrases") })
            FilterChip(selected = tab == ChatTab.HISTORY, onClick = { ChatView.tab = ChatTab.HISTORY }, label = { Text("Search and export") })
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                ChatTab.TYPE -> ConversationScreen(lang, dao, onNeedPack, ai, gateway, country, section = ChatSection.SPEAK, showHeader = false,
                    onGoOther = { ChatView.tab = ChatTab.HISTORY }, onOpenPhrases = { ChatView.tab = ChatTab.PHRASES }, onOpenTalk = onOpenTalk)
                ChatTab.PHRASES -> PhrasebookScreen(lang, showHeader = false, onNeedPack = onNeedPack)
                ChatTab.HISTORY -> ConversationScreen(lang, dao, onNeedPack, ai, gateway, country, section = ChatSection.LOG, showHeader = false,
                    onGoOther = { ChatView.tab = ChatTab.TYPE })
            }
        }
    }
}
