package com.travelmate.app.ui

import android.Manifest
import android.content.Context
import androidx.compose.material.icons.filled.ContentCopy
import com.travelmate.app.logic.PhrasebookData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.travelmate.app.talk.ChatLive
import com.travelmate.app.talk.SessionChat
import com.travelmate.app.talk.TalkChat
import com.travelmate.app.ui.theme.AppCard
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

const val NOTICE_EN = "I am using a translation app to follow our conversation. Is that okay with you?"

private const val PREFS = "tm_prefs"
private const val KEY_DAYS = "transcript_days"

fun retentionDays(ctx: Context): Int = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_DAYS, 7)

/** Deletes saved conversation text older than the chosen number of days. */
suspend fun purgeOldTranscripts(ctx: Context, dao: TranscriptDao) {
    val days = retentionDays(ctx)
    val before = System.currentTimeMillis() - days * 86_400_000L
    dao.deleteOlderThan(before)
    com.travelmate.app.data.ConversationStore(ctx).purgeOlderThan(before)          // finished Speak and Talk conversations follow the same rule (Notes you saved yourself stay)
}

private val QUICK = listOf("Thank you", "How much is this?", "Where is the bathroom?", "I don't understand", "Please speak slowly", "Water, please", "I need help")

private data class ChatItem(val key: String, val mine: Boolean, val big: String, val small: String, val time: Long, val dbId: Long?, val lang: String)

@Composable
fun ConversationScreen(
    lang: LangManager, dao: TranscriptDao, onNeedPack: () -> Unit = {},
    ai: com.travelmate.app.ai.AiSettings? = null, gateway: com.travelmate.app.ai.AiGateway? = null, country: String? = null,
    section: ChatSection = ChatSection.SPEAK, onGoOther: () -> Unit = {}, onOpenPhrases: () -> Unit = {}, onOpenTalk: () -> Unit = {},
    showHeader: Boolean = true,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by dao.all().collectAsState(initial = emptyList())
    val chatLines by ChatLive.lines.collectAsState()
    val running by ConvState.running.collectAsState()
    val status by ConvState.status.collectAsState()
    var packs by remember { mutableStateOf(listOf<String>()) }
    var input by remember { mutableStateOf("") }
    var autoSpeak by ChatUi::autoSpeak
    var notice by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var days by remember { mutableIntStateOf(retentionDays(ctx)) }
    val speak = rememberSpeaker()
    val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }

    LaunchedEffect(Unit) { packs = runCatching { lang.downloaded().sorted() }.getOrDefault(emptyList()) }
    val active = if (ChatUi.chosen in packs) ChatUi.chosen else packs.firstOrNull().orEmpty()

    // Chat's own conversation: big = the translation, small = the words as typed or said
    val items = chatLines.mapIndexed { i, l -> ChatItem("c$i", l.mine, l.translated, l.spoken, l.timeMillis, null, active) }.sortedByDescending { it.time }

    val level by ConvState.level.collectAsState()
    val wave = remember { androidx.compose.runtime.mutableStateListOf<Float>() }
    LaunchedEffect(running) {
        wave.clear()
        if (running) ConvState.level.collect { l -> wave.add(l); if (wave.size > 28) wave.removeAt(0) }
    }
    var showBig by remember { mutableStateOf<String?>(null) }
    var insightFor by remember { mutableStateOf<ChatItem?>(null) }
    val aiReady = ai != null && gateway != null && ai.enabled && ai.hasKey()
    // When they say a price, show it in your home currency (from the rates saved on this phone).
    val rateStore = remember { com.travelmate.app.money.RateStore(ctx) }
    val rateMap = remember { rateStore.rates() }
    val localCur = remember(country) { com.travelmate.app.logic.CurrencyLogic.currencyOf(country) }
    val homeCur = rateStore.homeCurrency
    fun saveNote(c: ChatItem) {
        scope.launch {
            val db = com.travelmate.app.data.AppDb.get(ctx)
            val ev = com.travelmate.app.logic.MeetingNotes.pick(db.events().all().first(), System.currentTimeMillis())
            message = if (ev == null) "No meeting is on now. Plan one in Trip > Meetings, then you can save lines into its notes."
            else {
                val notes = com.travelmate.app.logic.MeetingNotes.append(ev.notes, "Them: ${c.big}")
                if (notes == null) "Nothing to save." else { db.events().update(ev.copy(notes = notes)); "Saved to the notes of \"${ev.title.removePrefix("Meeting: ")}\"." }
            }
        }
    }
    fun priceLines(c: ChatItem): List<String> =
        if (c.mine || localCur == null) emptyList()
        else com.travelmate.app.logic.Prices.convertAll(c.small, localCur, homeCur, rateMap).ifEmpty { com.travelmate.app.logic.Prices.convertAll(c.big, localCur, homeCur, rateMap) }
            .map { "≈ ${com.travelmate.app.logic.CurrencyLogic.format(it.inHome, homeCur)} $homeCur (${com.travelmate.app.logic.CurrencyLogic.format(it.original, localCur)} $localCur)" }

    fun startListening() {
        ContextCompat.startForegroundService(ctx, Intent(ctx, ConversationService::class.java).putExtra(ConversationService.EXTRA_LANG, active))
    }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] == true) startListening() else message = "Microphone permission is needed to listen."
    }
    fun onStart() {
        message = ""
        val need = buildList { add(Manifest.permission.RECORD_AUDIO); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening()
        else askPermissions.launch(need.toTypedArray())
    }

    var lastTrans by remember { mutableStateOf<com.travelmate.app.logic.Translation?>(null) }   // which engine made the newest translation
    var chatWho by remember { mutableStateOf(TalkWho.ME) }               // Chat: who is writing the next message
    fun say(text: String, w: TalkWho = chatWho) {
        if (text.isBlank() || active.isEmpty()) return
        scope.launch {
            try {
                val t = text.trim()
                val ctxTurns = chatLines.map { com.travelmate.app.logic.Turn(if (it.mine) "Me" else "Them", it.spoken) }
                if (w == TalkWho.ME) {
                    val tr = com.travelmate.app.lang.Translations.translate(ctx, t, "en", active, ctxTurns); lastTrans = tr
                    val local = tr.text
                    ChatLive.add(com.travelmate.app.data.ConvLine(true, t, local, System.currentTimeMillis()))
                    if (autoSpeak) speak(local, active)?.let { message = it }
                } else {
                    val tr = com.travelmate.app.lang.Translations.translate(ctx, t, active, "en", ctxTurns); lastTrans = tr
                    val english = tr.text
                    ChatLive.add(com.travelmate.app.data.ConvLine(false, t, english, System.currentTimeMillis()))
                }
            } catch (e: Exception) { message = "Could not translate: ${e.message}" }
        }
    }

    // ----- Talk tab: one spoken turn at a time, started and ended by a button -----
    val ptt = remember { com.travelmate.app.speech.PushToTalk(ctx) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { ptt.shutdown() } }
    // get the phone's speech recogniser ready before the first tap (only when the microphone is already allowed), so the first word is not clipped
    androidx.compose.runtime.LaunchedEffect(active) {
        if (active.isNotEmpty() && ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) ptt.prepare(active)
    }
    var who by remember { mutableStateOf<TalkWho?>(null) }
    var caption by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var pendingWho by remember { mutableStateOf<TalkWho?>(null) }
    var speechFix by remember { mutableStateOf(false) }                 // show "Open speech settings" under the error
    var engineNote by remember { mutableStateOf("") }                   // which recogniser is in use, in plain words
    val talkLines by TalkChat.lines.collectAsState()
    var endedTalk by remember { mutableStateOf<com.travelmate.app.data.PastConversation?>(null) }
    var pastRefresh by remember { mutableIntStateOf(0) }
    var showHistory by remember { mutableStateOf(false) }
    var endedChat by remember { mutableStateOf<com.travelmate.app.data.PastConversation?>(null) }
    var dictating by remember { mutableStateOf(false) }
    var readThem by remember { mutableStateOf(false) }                   // Talk: also read what they said (in English) aloud
    fun endChat() {
        if (dictating) { ptt.cancel(); dictating = false }
        val c = com.travelmate.app.data.ConversationStore(ctx).add(com.travelmate.app.data.ConvKind.CHAT, active, chatLines)
        if (c == null) { message = "Nothing was said yet, so there is nothing to save."; return }
        ChatLive.clear(); input = ""; pastRefresh++; endedChat = c
    }
    endedChat?.let { c -> SummaryDialog(c, ended = true, ai = ai, gateway = gateway, onMessage = { message = it }, onClose = { endedChat = null }) }
    if (showHistory) HistoryDialog(
        if (section == ChatSection.TALK) com.travelmate.app.data.ConvKind.TALK else com.travelmate.app.data.ConvKind.CHAT, pastRefresh, ai, gateway,
        onMessage = { message = it }, onSpeak = { t, code -> speak(t, code)?.let { message = it } }, onClose = { showHistory = false },
    )
    fun endTalk() {
        if (who != null) ptt.cancel().also { who = null; caption = "" }
        val c = com.travelmate.app.data.ConversationStore(ctx).add(com.travelmate.app.data.ConvKind.TALK, active, talkLines)
        if (c == null) { message = "Nothing was said yet, so there is nothing to save."; return }
        TalkChat.clear(); pastRefresh++; endedTalk = c
    }
    endedTalk?.let { c -> SummaryDialog(c, ended = true, ai = ai, gateway = gateway, onMessage = { message = it }, onClose = { endedTalk = null }) }
    val ttsReady by rememberTtsReady(active.ifEmpty { "en" })
    // keep the screen awake while someone is speaking, so a long phrase is not cut off by the screen turning off
    val screenView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(who, running) {
        screenView.keepScreenOn = who != null || running
        onDispose { screenView.keepScreenOn = false }
    }

    fun handleHeard(w: TalkWho, heard: String) {
        scope.launch {
            working = true
            try {
                if (w == TalkWho.THEM) {
                    // what they said, in English; the original words are kept too so a local person can check them
                    val tr = com.travelmate.app.lang.Translations.translate(ctx, heard, active, "en", talkLines.map { com.travelmate.app.logic.Turn(if (it.mine) "Me" else "Them", it.spoken) }); lastTrans = tr
                    val english = tr.text
                    TalkChat.add(com.travelmate.app.data.ConvLine(false, heard, english, System.currentTimeMillis()))
                    if (readThem) speak(english, "en")?.let { message = it }
                } else {
                    // what you said, in their language, spoken aloud
                    val tr = com.travelmate.app.lang.Translations.translate(ctx, heard, "en", active, talkLines.map { com.travelmate.app.logic.Turn(if (it.mine) "Me" else "Them", it.spoken) }); lastTrans = tr
                    val local = tr.text
                    TalkChat.add(com.travelmate.app.data.ConvLine(true, heard, local, System.currentTimeMillis()))
                    if (autoSpeak) speak(local, active)?.let { message = it }
                    if (ChatUi.showReplyBig) showBig = local
                }
            } catch (e: Exception) { message = "Could not translate: ${e.message}. Is the ${LangData.name(active)} pack downloaded?" }
            working = false; caption = ""
        }
    }

    fun beginTalk(w: TalkWho) {
        if (active.isEmpty()) return
        message = ""; caption = ""; speechFix = false; engineNote = ""
        who = w
        ptt.start(
            if (w == TalkWho.THEM) active else "en",
            com.travelmate.app.speech.PushToTalk.Listener(
                onPartial = { caption = it },
                onFinal = { heard -> who = null; caption = heard; handleHeard(w, heard) },
                onError = { who = null; caption = ""; message = it; speechFix = ptt.needsSettings },
                onLevel = { ConvState.level.value = it },
                onEngine = { engineNote = it },
                onRetry = { engineNote = it },
            ),
            if (w == TalkWho.THEM) LangData.name(active) else "English",
        )
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val w = pendingWho; pendingWho = null
        if (ok && w != null) beginTalk(w) else if (!ok) message = "Microphone permission is needed to listen."
    }
    fun talk(w: TalkWho) {
        if (who != null) { ptt.stopNow(); return }                        // a second tap finishes the turn now
        if (running) { message = "Stop listening on the Speak tab first."; return }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginTalk(w)
        else { pendingWho = w; askMic.launch(Manifest.permission.RECORD_AUDIO) }
    }

    // Chat: dictate a message instead of typing it (same careful listening as Talk); the words land in the box so you can check them first
    fun startDictation() {
        if (active.isEmpty()) return
        message = ""; engineNote = ""; dictating = true
        val w = chatWho
        ptt.start(
            if (w == TalkWho.THEM) active else "en",
            com.travelmate.app.speech.PushToTalk.Listener(
                onPartial = { input = it },
                onFinal = { heard -> dictating = false; input = heard },
                onError = { dictating = false; message = it; speechFix = ptt.needsSettings },
                onLevel = { ConvState.level.value = it },
                onEngine = { engineNote = it },
                onRetry = { engineNote = it },
            ),
            if (w == TalkWho.THEM) LangData.name(active) else "English",
        )
    }
    val askMicDictate = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startDictation() else message = "Microphone permission is needed to listen."
    }
    fun dictate() {
        if (dictating) { ptt.stopNow(); return }
        if (who != null) return
        if (running) { message = "Stop listening on the Speak tab first."; return }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startDictation()
        else askMicDictate.launch(Manifest.permission.RECORD_AUDIO)
    }

    if (showBig != null) AlertDialog(
        onDismissRequest = { showBig = null },
        confirmButton = { TextButton(onClick = { showBig = null }) { Text("Close") } },
        text = { Text(showBig!!, fontSize = 40.sp, lineHeight = 48.sp) },
    )
    insightFor?.let { c ->
        if (ai != null && gateway != null) InsightDialog(c.small, c.big, c.lang, country, ai, gateway) { insightFor = null }
    }

    if (notice != null) AlertDialog(
        onDismissRequest = { notice = null },
        confirmButton = { TextButton(onClick = { notice = null }) { Text("Close") } },
        text = { Text(notice!!, fontSize = 28.sp, lineHeight = 36.sp) },
    )

    val engine by ConvState.engine.collectAsState()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showHeader) when (section) {
            ChatSection.SPEAK -> com.travelmate.app.ui.theme.ScreenHeader("Chat", "Type or talk, both sides translated", com.travelmate.app.ui.theme.PageIcons.Chat)
            ChatSection.TALK -> com.travelmate.app.ui.theme.ScreenHeader("Talk", "Tap, they speak, tap, you speak", com.travelmate.app.ui.theme.PageIcons.Talk)
            ChatSection.LOG -> com.travelmate.app.ui.theme.ScreenHeader("History", "Everything said, saved on this phone", com.travelmate.app.ui.theme.PageIcons.Chat)
        }
        if (packs.isEmpty()) {
            AppCard {
                Text("Talk to people in their own language", style = MaterialTheme.typography.titleMedium)
                Text("Download the language you need once, then translate speech and type replies. It works with no internet.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onNeedPack) { Text("Choose a language") }
            }
        } else if (section == ChatSection.SPEAK) {
            // ------------- SPEAK: type or dictate in English, hear it in their language -------------
            val langName = LangData.name(active)
            val phrasePrefs = remember { ctx.getSharedPreferences("tm_prefs", Context.MODE_PRIVATE) }
            // your own phrases first, then the ones you starred in Phrases, then everyday ones
            val quick = remember(section) {
                PhrasebookData.quick(PhrasebookData.parseOwn(phrasePrefs.getString("own_phrases", "")), phrasePrefs.getStringSet("fav_phrases", emptySet()).orEmpty())
            }
            val clip = androidx.compose.ui.platform.LocalClipboardManager.current
            TabActions(onHistory = { showHistory = true }, endEnabled = chatLines.isNotEmpty(), onEnd = { endChat() })
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppCard(title = "Write or talk") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(packs) { code -> FilterChip(selected = code == active, enabled = !dictating, onClick = { ChatUi.chosen = code }, label = { Text(LangData.name(code)) }) }
                    }
                    Text("Who is writing?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = chatWho == TalkWho.ME, enabled = !dictating, onClick = { chatWho = TalkWho.ME }, label = { Text("Me (English)") })
                        FilterChip(selected = chatWho == TalkWho.THEM, enabled = !dictating, onClick = { chatWho = TalkWho.THEM }, label = { Text("Them ($langName)") })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(input, { input = it }, placeholder = { Text(if (chatWho == TalkWho.ME) "Type or talk in English…" else "Type or talk in $langName…") }, modifier = Modifier.weight(1f), singleLine = true)
                        IconButton(onClick = { dictate() }) { Icon(if (dictating) Icons.Filled.Stop else Icons.Filled.Mic, if (dictating) "Stop listening" else "Talk instead of typing") }
                        IconButton(onClick = { say(input); input = "" }, enabled = input.isNotBlank() && !dictating) { Icon(Icons.AutoMirrored.Filled.Send, "Translate and send") }
                    }
                    if (dictating) {
                        ListeningOrb(level)
                        Text(if (engineNote.isNotEmpty()) "Listening… tap the red button when done. $engineNote" else "Listening… tap the red button when done.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (message.isNotEmpty() && speechFix) FilledTonalButton(onClick = { com.travelmate.app.speech.SpeechHelp.openSettings(ctx)?.let { message = it; speechFix = false } }) { Text("Open speech settings") }
                    if (ttsReady == false) Text("✗ No $langName voice on this phone, so it can show the translation but not speak it (Settings > Text-to-speech).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TranslationBadge(lastTrans)
                    chatLines.lastOrNull()?.let { l -> OpenInGoogleTranslate(l.spoken, if (l.mine) "en" else active, if (l.mine) active else "en") { message = it } }
                    LabeledCheck(autoSpeak, { autoSpeak = it }, "Speak my messages aloud")
                    LabeledCheck(ChatUi.slow, { ChatUi.slow = it }, "Speak slowly")
                    LabeledCheck(ChatUi.showReplyBig, { ChatUi.showReplyBig = it }, "Show it in big letters")
                }

                AppCard(title = "This Chat conversation") {
                    if (chatLines.isEmpty()) Text("Nothing yet. Write or talk above. Pick \"Them\" to add what the other person writes or says.", style = MaterialTheme.typography.bodySmall)
                    chatLines.forEachIndexed { i, l ->
                        val c = ChatItem("c$i", l.mine, l.translated, l.spoken, l.timeMillis, null, active)
                        Bubble(
                            mine = c.mine, big = c.big, small = c.small, time = fmt.format(Date(c.time)),
                            onSpeak = if (c.mine) ({ speak(c.big, active)?.let { message = it } }) else null,
                            onDelete = null,
                            onFull = if (c.mine) ({ showBig = c.big }) else null,
                            onInsight = if (!c.mine && aiReady) ({ insightFor = c }) else null,
                            onCopy = { clip.setText(androidx.compose.ui.text.AnnotatedString(c.big)); message = "Copied." },
                            priceLines = priceLines(c), onNote = if (!c.mine) ({ saveNote(c) }) else null,
                        )
                    }
                }

                AppCard(title = "Quick phrases") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quick) { q -> AssistChip(onClick = { say(q, TalkWho.ME) }, label = { Text(q) }) }
                    }
                    TextButton(onClick = onOpenPhrases) { Text("All phrases, and add your own") }
                }
                if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onOpenTalk) { Text("Two people talking out loud? Open Talk") }
            }
        } else if (section == ChatSection.TALK) {
            // ------------- TALK: a live two-way conversation, one spoken turn at a time -------------
            val langName = LangData.name(active)
            TabIntro("Talk: two people, each speaking their own language. Tap who speaks; both sides are translated.")
            TabActions(onHistory = { showHistory = true }, endEnabled = !working && talkLines.isNotEmpty(), onEnd = { endTalk() })
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppCard(title = "Live conversation") {
                    Text("Talking to", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(packs) { code ->
                            FilterChip(selected = code == active, enabled = who == null && !running, onClick = { ChatUi.chosen = code }, label = { Text(LangData.name(code)) })
                        }
                    }
                    val offlineSpeech = com.travelmate.app.speech.VoskModels.isInstalled(ctx, active)
                    val prefsTick by com.travelmate.app.speech.ListenPrefs.changed.collectAsState()
                    val engineLine = remember(active, prefsTick, langName, who, dictating) { com.travelmate.app.speech.ListenPlan.idleLabel(ctx, active, langName) }
                    Text(if (com.travelmate.app.lang.TransPrefs.mode(ctx) == com.travelmate.app.logic.TransMode.OFFLINE) "✓ Translation works offline" else "✓ Translation: better with your AI key when online, offline otherwise", style = MaterialTheme.typography.bodySmall)
                    Text(
                        if (engineNote.isNotEmpty() && who != null) "~ $engineNote" else engineLine,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TranslationBadge(lastTrans)
                    talkLines.lastOrNull()?.let { l -> OpenInGoogleTranslate(l.spoken, if (l.mine) "en" else active, if (l.mine) active else "en") { message = it } }
                    if (!offlineSpeech && com.travelmate.app.speech.VoskModels.entry(active) != null) TextButton(onClick = onNeedPack) { Text("Get offline speech for $langName") }
                    Text(
                        when (ttsReady) {
                            true -> "✓ The phone can speak $langName"
                            false -> "✗ No $langName voice on this phone (Settings > Text-to-speech)"
                            null -> "… checking the $langName voice"
                        }, style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TalkButton(
                        title = if (who == TalkWho.THEM) "Listening… tap when done" else "They speak", sub = "$langName → English",
                        icon = Icons.Filled.Mic, active = who == TalkWho.THEM,
                        enabled = !running && !working && (who == null || who == TalkWho.THEM), onClick = { talk(TalkWho.THEM) }, modifier = Modifier.weight(1f),
                    )
                    TalkButton(
                        title = if (who == TalkWho.ME) "Listening… tap when done" else "I speak", sub = "English → $langName",
                        icon = Icons.AutoMirrored.Filled.VolumeUp, active = who == TalkWho.ME,
                        enabled = !running && !working && (who == null || who == TalkWho.ME), onClick = { talk(TalkWho.ME) }, modifier = Modifier.weight(1f),
                    )
                }

                if (who != null || working || caption.isNotEmpty()) AppCard(
                    title = when { who == TalkWho.THEM -> "Listening to them ($langName)…"; who == TalkWho.ME -> "Listening to you (English)…"; working -> "Translating…"; else -> "Heard" },
                ) {
                    if (who != null) ListeningOrb(level)
                    if (caption.isNotBlank()) Text(caption, style = MaterialTheme.typography.headlineSmall)
                    else if (who != null) Text("Speak now…", style = MaterialTheme.typography.bodyMedium)
                    if (who != null) Text("Tap the button again when you are done, or just stop talking.", style = MaterialTheme.typography.bodySmall)
                }
                if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (speechFix && message.isNotEmpty()) FilledTonalButton(onClick = { com.travelmate.app.speech.SpeechHelp.openSettings(ctx)?.let { message = it; speechFix = false } }) {
                    Text("Open speech settings")
                }

                // Talk's own conversation: them on the left, you on the right, each with the original and the translation
                AppCard(title = "This Talk conversation") {
                    if (talkLines.isEmpty()) Text("Nothing yet. Tap \"They speak\" or \"I speak\".", style = MaterialTheme.typography.bodySmall)
                    talkLines.forEachIndexed { i, l ->
                        val c = ChatItem("t$i", l.mine, l.translated, l.spoken, l.timeMillis, null, active)
                        Bubble(
                            mine = c.mine, big = c.big, small = c.small, time = fmt.format(Date(c.time)),
                            onSpeak = if (c.mine) ({ speak(c.big, active)?.let { message = it } }) else null,
                            onDelete = null,
                            onFull = if (c.mine) ({ showBig = c.big }) else null,
                            onInsight = if (!c.mine && aiReady) ({ insightFor = c }) else null,
                            priceLines = priceLines(c), onNote = if (!c.mine) ({ saveNote(c) }) else null,
                        )
                    }
                }

                AppCard(title = "Options") {
                    com.travelmate.app.ui.theme.HintText("For hands-free listening that keeps going in the background, use the Speak tab.")
                    if (running) Text("● The microphone is on from the Speak tab. Stop it there before using the buttons above.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    LabeledCheck(autoSpeak, { autoSpeak = it }, "Speak my replies aloud")
                    LabeledCheck(readThem, { readThem = it }, "Also read what they say aloud, in English")
                    LabeledCheck(ChatUi.slow, { ChatUi.slow = it }, "Speak slowly")
                    LabeledCheck(ChatUi.showReplyBig, { ChatUi.showReplyBig = it }, "Also show my reply in big letters")
                    FilledTonalButton(onClick = {
                        scope.launch { notice = runCatching { lang.translate(NOTICE_EN, "en", active) }.getOrElse { "Could not translate: ${it.message}" } }
                    }) { Icon(Icons.Filled.Info, null); Text("  Tell them I am using a translator") }
                }
            }
        } else {
            // ------------- CHAT: the conversation log, nothing else -------------
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                com.travelmate.app.ui.theme.SectionTitle("Chat history")
                FilledTonalButton(onClick = onGoOther) { Text("Back to Chat") }
            }
            var query by remember { mutableStateOf("") }
            val shownItems = if (query.isBlank()) items else items.filter { com.travelmate.app.logic.ChatLog.matches(query, com.travelmate.app.logic.ChatLog.Line(it.mine, it.big, it.small, it.time)) }
            if (items.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it.take(60) }, label = { Text("Search the conversation") }, modifier = Modifier.weight(1f), singleLine = true)
                TextButton(onClick = {
                    message = ShareFile.text(ctx, "conversation.txt", "text/plain",
                        com.travelmate.app.logic.ChatLog.export(items.map { com.travelmate.app.logic.ChatLog.Line(it.mine, it.big, it.small, it.time) }, java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM), java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)),
                        "Travel Buddy conversation") ?: ""
                }) { Text("Export") }
            }
            val todayDate = remember { java.time.LocalDate.now() }
            val dayFmt = remember { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM) }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "past") { PastConversationsCard(com.travelmate.app.data.ConvKind.CHAT, pastRefresh, ai, gateway, onMessage = { message = it }, onSpeak = { t, code -> speak(t, code)?.let { message = it } }) }
                if (items.isEmpty()) item {
                    Text("The Chat you are in now is empty. Go back to Chat to write or talk. Speak and Talk keep their own history on their own tabs.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                } else if (shownItems.isEmpty()) item { Text("Nothing matches.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)) }
                shownItems.forEachIndexed { i, c ->
                  item(key = c.key) {
                    Column {
                      Bubble(
                        mine = c.mine, big = c.big, small = c.small, time = fmt.format(Date(c.time)),
                        onSpeak = if (c.mine) ({ speak(c.big, active)?.let { message = it } }) else null,
                        onDelete = c.dbId?.let { id -> { scope.launch { saved.firstOrNull { it.id == id }?.let { dao.delete(it) } } } },
                        onFull = if (c.mine) ({ showBig = c.big }) else null,
                        onInsight = if (!c.mine && aiReady) ({ insightFor = c }) else null,
                        priceLines = priceLines(c), onNote = if (!c.mine) ({ saveNote(c) }) else null,
                      )
                    }
                  }
                  if (i == shownItems.lastIndex || com.travelmate.app.logic.ChatLog.day(c.time) != com.travelmate.app.logic.ChatLog.day(shownItems[i + 1].time)) {
                    item(key = "d${c.key}") {
                        Text(com.travelmate.app.logic.ChatLog.dayLabel(com.travelmate.app.logic.ChatLog.day(c.time), todayDate, dayFmt), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                  }
                }
            }
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
            AppCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Saved on this phone: ${saved.size}", style = MaterialTheme.typography.bodyMedium)
                    TextButton(enabled = saved.isNotEmpty() || chatLines.isNotEmpty(), onClick = {
                        SessionChat.clear()
                        com.travelmate.app.data.ConversationStore(ctx).also { it.clear(com.travelmate.app.data.ConvKind.SPEAK); it.clear(com.travelmate.app.data.ConvKind.TALK); it.clear(com.travelmate.app.data.ConvKind.CHAT) }
                        scope.launch { dao.deleteAll() }
                    }) { Text("Clear all (live text and the history of Speak, Talk and Chat)") }
                }
                Text("Delete saved text after", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "1 day", 7 to "7 days", 30 to "30 days").forEach { (d, label) ->
                        FilterChip(selected = d == days, onClick = {
                            days = d
                            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_DAYS, d).apply()
                            scope.launch { purgeOldTranscripts(ctx, dao) }
                        }, label = { Text(label) })
                    }
                }
            }
        }
    }
}

/** Which half of the conversation tools a tab shows. */
enum class ChatSection { SPEAK, TALK, LOG }

/** The language you are talking in, and whether replies are spoken, shared by both tabs so they never disagree. */
object ChatUi {
    var chosen by androidx.compose.runtime.mutableStateOf("")
    var autoSpeak by androidx.compose.runtime.mutableStateOf(true)
    /** Speak replies slowly (helps people who are not used to your accent). */
    var slow by androidx.compose.runtime.mutableStateOf(false)
    /** Also show the translated reply in big letters, for noisy places. */
    var showReplyBig by androidx.compose.runtime.mutableStateOf(false)
}

/** Whose turn it is to speak in the Talk tab. */
private enum class TalkWho { THEM, ME }

/** A big, easy-to-hit button for one spoken turn. It turns red while listening. */
@Composable
private fun TalkButton(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    androidx.compose.material3.Button(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 104.dp), shape = MaterialTheme.shapes.large,
        colors = if (active) androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else androidx.compose.material3.ButtonDefaults.buttonColors(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(34.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.labelSmall)
        }
    }
}


@Composable
private fun Bubble(
    mine: Boolean, big: String, small: String, time: String, onSpeak: (() -> Unit)?, onDelete: (() -> Unit)?,
    onFull: (() -> Unit)? = null, onInsight: (() -> Unit)? = null, onCopy: (() -> Unit)? = null, priceLines: List<String> = emptyList(), onNote: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (mine) 20.dp else 4.dp, bottomEnd = if (mine) 4.dp else 20.dp),
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(big, style = MaterialTheme.typography.titleMedium)
                if (small.isNotBlank()) Text(small, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                priceLines.forEach { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (mine) "You · $time" else "Them · $time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (onSpeak != null) IconButton(onClick = onSpeak, modifier = Modifier.padding(0.dp)) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Speak again") }
                    if (onFull != null) IconButton(onClick = onFull) { Icon(androidx.compose.material.icons.Icons.Filled.Fullscreen, "Show them full screen") }
                    if (onInsight != null) IconButton(onClick = onInsight) { Icon(androidx.compose.material.icons.Icons.Filled.AutoAwesome, "What might they mean?") }
                    if (onNote != null) TextButton(onClick = onNote, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)) { Text("Note", style = MaterialTheme.typography.labelMedium) }
                    if (onCopy != null) IconButton(onClick = onCopy) { Icon(androidx.compose.material.icons.Icons.Filled.ContentCopy, "Copy") }
                    if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete") }
                }
            }
        }
    }
}

