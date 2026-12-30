package com.travelmate.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.travelmate.app.data.TranscriptDao
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.AutoDetect
import com.travelmate.app.logic.Favourites
import com.travelmate.app.logic.ListenChoice
import com.travelmate.app.logic.LiveText
import com.travelmate.app.logic.PhrasebookData
import com.travelmate.app.speech.ListenPlan
import com.travelmate.app.speech.ListenPrefs
import com.travelmate.app.talk.ConvState
import com.travelmate.app.talk.ConversationService
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The three views of the Chat tab. */
enum class ChatTab { TYPE, PHRASES, HISTORY }

/** Which view of Chat is open, so other screens can send you straight to the phrasebook or the history. */
object ChatView { var tab by mutableStateOf(ChatTab.TYPE) }

private const val SPEAK_PREFS = "tm_pairs"

/**
 * Speak: the hands-free translator. One tap starts listening and it keeps going turn after turn (also in the background) until you
 * pause it. Each sentence is translated as the words come in; the finished sentence replaces the live one. English stays one of
 * the two languages only when you pick it: any pair of languages works.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val engine by ConvState.engine.collectAsState()
    val partial by ConvState.partial.collectAsState()
    val detected by ConvState.detected.collectAsState()
    val prefsTick by ListenPrefs.changed.collectAsState()
    val pair = rememberLangPair("speak")
    val choices = rememberLangChoices(lang)
    val missing = choices.missing(pair.from, pair.to)
    val prefs = remember { ctx.getSharedPreferences(SPEAK_PREFS, Context.MODE_PRIVATE) }
    var autoOn by remember { mutableStateOf(prefs.getBoolean("speak.auto", false)) }
    var message by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var showListening by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showPhrases by remember { mutableStateOf(false) }
    var showSos by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf<com.travelmate.app.data.PastConversation?>(null) }
    var pastRefresh by remember { mutableStateOf(0) }
    var readAloud by remember { mutableStateOf(false) }
    var savedPhrase by remember { mutableStateOf(false) }
    val speak = rememberSpeaker()
    val clip = LocalClipboardManager.current
    val foreign = if (pair.from != LangData.BASE) pair.from else pair.to              // the other person's language (for notes and history)
    val foreignName = LangData.name(foreign)

    // the real microphone level, kept as a short history for the waveform
    val wave = remember { mutableStateListOf<Float>() }
    LaunchedEffect(running) {
        wave.clear()
        if (running) ConvState.level.collect { l -> wave.add(l); if (wave.size > 28) wave.removeAt(0) }
    }

    // Auto Detect is honest: it only works when Gemini or Whisper would listen first
    val plan = remember(running, prefsTick, pair.from, engine) { ListenChoice.steps(ListenPlan.facts(ctx, pair.from)) }
    val autoState = if (running && ListenChoice.fromKey(engine) != null) AutoDetect.state(autoOn, listOf(ListenChoice.fromKey(engine)!!)) else AutoDetect.state(autoOn, plan)

    fun startListening() {
        ContextCompat.startForegroundService(
            ctx,
            Intent(ctx, ConversationService::class.java).putExtra(ConversationService.EXTRA_LANG, pair.from)
                .putExtra(ConversationService.EXTRA_TO, pair.to).putExtra(ConversationService.EXTRA_AUTO, autoOn),
        )
    }
    var micDenied by remember { mutableStateOf(false) }
    var micBlocked by remember { mutableStateOf(false) }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] == true) { micDenied = false; startListening() }
        else { micDenied = true; micBlocked = PermHelp.blocked(ctx, Manifest.permission.RECORD_AUDIO) }
    }
    fun start() {
        message = ""
        // one permission moment: the microphone only. Notifications are asked later, when listening goes on in the background.
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { micDenied = false; startListening() }
        else askPermissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
    }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val runningNow by androidx.compose.runtime.rememberUpdatedState(running)
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        var left = false
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP && runningNow) left = true
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START && left) {
                left = false
                val p = ctx.getSharedPreferences(SPEAK_PREFS, Context.MODE_PRIVATE)
                val granted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (com.travelmate.app.logic.ListenPermissions.askNotificationsNow(Build.VERSION.SDK_INT, granted, true, p.getBoolean("notif.asked", false))) {
                    p.edit().putBoolean("notif.asked", true).apply()
                    askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    fun stop() { ctx.startService(Intent(ctx, ConversationService::class.java).setAction(ConversationService.ACTION_STOP)) }

    // The newest finished sentence and which way it was translated
    val newest = saved.maxByOrNull { it.timeMillis }
    var dir by remember { mutableStateOf(pair.from to pair.to) }
    LaunchedEffect(newest?.id) { if (newest != null) dir = AutoDetect.direction(detected.ifEmpty { null }, pair.from, pair.to) }
    var lastSpoken by remember { mutableStateOf(newest?.id) }
    LaunchedEffect(newest?.id) {
        if (newest != null && newest.id != lastSpoken) {
            lastSpoken = newest.id
            savedPhrase = false
            if (readAloud && running) speak(newest.english, dir.second)?.let { message = it }
        }
    }

    // live translation of the words so far: after a short pause, only when they changed. Always on the phone (free), the finished line then
    // uses your chosen translation quality.
    var liveTr by remember { mutableStateOf("") }
    var liveFor by remember { mutableStateOf("") }
    LaunchedEffect(partial) {
        if (partial.isBlank()) { liveTr = ""; liveFor = ""; return@LaunchedEffect }
        delay(LiveText.DEBOUNCE_MS)
        if (LiveText.shouldTranslate(partial, liveFor) && pair.from != pair.to) {
            runCatching { lang.translate(partial, pair.from, pair.to) }.onSuccess { liveTr = it; liveFor = partial }
        }
    }
    val shown = LiveText.merge(newest?.original, newest?.english, partial, liveTr)

    fun endConversation() {
        if (running) stop()
        val rows = saved.sortedBy { it.timeMillis }
        val lines = rows.map { com.travelmate.app.data.ConvLine(false, it.original, it.english, it.timeMillis) }
        val cs = com.travelmate.app.data.ConversationStore(ctx)
        val c = cs.add(com.travelmate.app.data.ConvKind.SPEAK, foreign, lines)
        if (c != null && !cs.lastWriteOk) { message = com.travelmate.app.data.SafeFile.NO_SPACE_MESSAGE; return }       // keep the saved lines so nothing is lost
        if (c == null) { message = "Nothing was said yet, so there is nothing to save."; return }
        scope.launch { rows.forEach { dao.delete(it) } }
        pastRefresh++
        ended = c
    }

    ended?.let { c -> SummaryDialog(c, ended = true, ai = ai, gateway = gateway, onMessage = { message = it }, onClose = { ended = null }) }
    if (showListening) ListeningDialog { showListening = false }
    if (notice != null) AlertDialog(
        onDismissRequest = { notice = null },
        confirmButton = { TextButton(onClick = { notice = null }) { Text("Close") } },
        text = { Text(notice!!, fontSize = 28.sp, lineHeight = 36.sp) },
    )

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        // a missing language comes first, so the button is never hidden under the fold
        if (missing.isNotEmpty()) com.travelmate.app.ui.theme.AppCard(title = "Download a language first") {
            Text("${missing.joinToString(" and ") { LangData.name(it) }} ${if (missing.size == 1) "is" else "are"} not on this phone yet. Download once, then Speak translates with no internet.", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onNeedPack) { Text("Download " + missing.joinToString(" and ") { LangData.name(it) }) }
        }
        // ---------- the hero card: mic orb, languages, result, actions, auto detect ----------
        Surface(
            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            com.travelmate.app.ui.theme.DarkScope { Column(
                Modifier.background(Brush.verticalGradient(Brand.HeroGradient)).padding(Space.L),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.M),
            ) {
                val stateText = when {
                    running -> "Listening…"
                    saved.isNotEmpty() -> "Paused"
                    else -> "Ready"
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    Box(Modifier.size(10.dp).background(if (running) androidx.compose.ui.graphics.Color(0xFF4CD964) else MaterialTheme.colorScheme.onSurfaceVariant, androidx.compose.foundation.shape.CircleShape))
                    Text(stateText, style = MaterialTheme.typography.titleSmall, color = if (running) androidx.compose.ui.graphics.Color(0xFF4CD964) else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                MicOrb(
                    levels = wave, listening = running, level = level,
                    onClick = { if (running) stop() else if (missing.isEmpty()) start() else message = "Download ${missing.joinToString(" and ") { LangData.name(it) }} first (button below)." },
                    description = if (running) "Pause listening" else if (saved.isNotEmpty()) "Resume listening" else "Tap to speak",
                )
                Text(
                    if (running) "Tap to pause" else if (saved.isNotEmpty()) "Tap to resume" else "Tap to Speak",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    if (running) "Keeps listening, turn after turn, until you pause" else "Speak in ${LangData.name(pair.from)}, hear it in ${LangData.name(pair.to)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // every message about the orb (download a language first, no microphone, ...) shows right under it, not at the bottom of the page
                if (message.isNotEmpty() && !micDenied) Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (micDenied) {
                    Text(
                        if (micBlocked) "The microphone is off for Travel Buddy, so Speak cannot listen. Turn it on in the phone's settings." else "The microphone is off for Travel Buddy, so Speak cannot listen. Tap the orb to allow it.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    if (micBlocked) OpenPhoneSettingsButton()
                }
                val engineLine = remember(pair.from, running, engine, prefsTick) {
                    ListenChoice.fromKey(engine)?.takeIf { running }?.let { ListenChoice.label(it, LangData.name(pair.from)) }
                        ?: ListenPlan.idleLabel(ctx, pair.from, LangData.name(pair.from))
                }
                com.travelmate.app.ui.theme.HintText(engineLine)

                LangPairRow(pair, choices, enabled = !running)
                if (running) Text("Pause to change the languages.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                // ----- the result card -----
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(Space.M), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                        IconButton(enabled = shown != null && shown.translated.isNotBlank(), onClick = { speak(shown!!.translated, dir.second)?.let { message = it } }, modifier = Modifier.size(Space.MinTouch)) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, "Play the translation", tint = if (shown != null) BrandNow.gold else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                            if (shown == null) Text("Your translation will appear here", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else {
                                if (shown.live) Text("Live, still listening…", style = MaterialTheme.typography.labelSmall, color = BrandNow.gold)
                                Text(shown.translated.ifBlank { "…" }, style = MaterialTheme.typography.titleLarge, color = if (shown.live) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurface)
                                if (shown.original.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(shown.original, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f, fill = false))
                                    if (!shown.live) IconButton(onClick = { speak(shown.original, dir.first)?.let { message = it } }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, "Play the original words", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                if (detected.isNotEmpty() && autoState == AutoDetect.State.ACTIVE) Text("Detected: ${LangData.name(detected)}", style = MaterialTheme.typography.labelMedium, color = BrandNow.gold)

                // ----- Play / Copy / Share / Save -----
                val result = if (shown?.live == false) shown else newest?.let { LiveText.Shown(it.original, it.english, false) }
                val has = result != null && result.translated.isNotBlank()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundAction(Icons.AutoMirrored.Filled.VolumeUp, "Play", { speak(result!!.translated, dir.second)?.let { message = it } }, Modifier.weight(1f), enabled = has)
                    RoundAction(Icons.Filled.ContentCopy, "Copy", { clip.setText(AnnotatedString(result!!.translated)); message = "Copied." }, Modifier.weight(1f), enabled = has)
                    RoundAction(Icons.Filled.Share, "Share", { shareText(ctx, "${result!!.original}\n${result.translated}") }, Modifier.weight(1f), enabled = has)
                    RoundAction(Icons.Filled.Fullscreen, "Big", { notice = result!!.translated }, Modifier.weight(1f), enabled = has)
                    RoundAction(if (savedPhrase) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, if (savedPhrase) "Saved" else "Save", {
                        val p = ctx.getSharedPreferences("tm_prefs", Context.MODE_PRIVATE)
                        val r = Favourites.save(
                            p.getStringSet("fav_phrases", emptySet()).orEmpty(), PhrasebookData.parseOwn(p.getString("own_phrases", "")),
                            Favourites.englishSide(result!!.original, result.translated, dir.first, dir.second),
                        )
                        p.edit().putStringSet("fav_phrases", r.favs).putString("own_phrases", PhrasebookData.encodeOwn(r.own)).apply()
                        savedPhrase = r.message.startsWith("Saved") || r.message.startsWith("Already"); message = r.message
                    }, Modifier.weight(1f), enabled = has)
                }
                // the three less-used settings are one tap away; the page is the mic and the result
                var showOptions by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
                TextButton(onClick = { showOptions = !showOptions }) { Text(if (showOptions) "Hide options" else "Options: slow voice, read aloud, auto detect") }
                if (showOptions) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                        FilterChip(selected = ChatUi.slow, onClick = { ChatUi.slow = !ChatUi.slow }, label = { Text("Slow voice") }, leadingIcon = { Icon(Icons.Filled.SlowMotionVideo, null, Modifier.size(18.dp)) })
                        FilterChip(selected = readAloud, onClick = { readAloud = !readAloud }, label = { Text("Read aloud") })
                    }
                    if (readAloud) Text("Reads each translation aloud while listening. Headphones work best, so the microphone does not hear it.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    // ----- Auto Detect Language -----
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50), color = BrandNow.obsidian.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.3f)), modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(horizontal = Space.L, vertical = Space.S), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                            Icon(Icons.Filled.Bolt, null, tint = BrandNow.gold)
                            Text("Auto Detect Language", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Switch(
                                checked = autoOn, enabled = !running,
                                onCheckedChange = { autoOn = it; prefs.edit().putBoolean("speak.auto", it).apply() },
                                colors = SwitchDefaults.colors(checkedTrackColor = BrandNow.gold, checkedThumbColor = BrandNow.obsidian),
                            )
                        }
                    }
                    val hint = AutoDetect.hint(autoState, detected.takeIf { it.isNotEmpty() }?.let { LangData.name(it) })
                    if (autoOn) {
                        Text(hint, style = MaterialTheme.typography.bodySmall, color = if (autoState == AutoDetect.State.NEEDS_ENGINE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (autoState == AutoDetect.State.NEEDS_ENGINE) TextButton(onClick = { showListening = true }) { Text("Choose clearer listening") }
                    }
                }
            } }
        }

        // ---------- plain messages ----------
        if (running) Text("● Microphone ON, also with the screen off. Tell people you are using a translator.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (running && status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
        // why listening stopped by itself (for example no speech service on the phone)
        if (!running && status.isNotEmpty() && !status.startsWith("Listening") && !status.startsWith("Loading")) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            if (status.contains("speech service") || status.contains("speech recognition"))
                FilledTonalButton(onClick = { com.travelmate.app.speech.SpeechHelp.openSettings(ctx)?.let { message = it } }) { Text("Open speech settings") }
        }

        // ---------- the tools: history, saved phrases, SOS, end and save, the notice ----------
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            AssistChip(enabled = running || saved.isNotEmpty(), onClick = { endConversation() }, label = { Text("End and save") }, leadingIcon = { Icon(Icons.Filled.Save, null, Modifier.size(18.dp)) })
            AssistChip(
                onClick = { scope.launch { notice = runCatching { lang.translate(NOTICE_EN, "en", foreign) }.getOrElse { "Could not translate: ${it.message}" } } },
                label = { Text("Say I am using a translator") },
            )
        }

        // ---------- earlier in this conversation ----------
        val earlier = remember(saved) { saved.sortedByDescending { it.timeMillis }.drop(1).take(30) }
        if (earlier.isNotEmpty()) com.travelmate.app.ui.theme.AppCard(title = "Earlier in this conversation") {
            earlier.forEach { t ->
                androidx.compose.runtime.key(t.id) {
                    ConvLineBubble(com.travelmate.app.data.ConvLine(false, t.original, t.english, t.timeMillis), LangData.name(t.lang), onSpeak = { speak(t.english, pair.to)?.let { message = it } })
                }
            }
        }
        com.travelmate.app.ui.theme.BrandFooter()
    }
}

/** Chat: a written conversation. Both sides are translated as bubbles. The phrasebook and the history are one tap away. */
@Composable
fun ChatHub(
    lang: LangManager, dao: TranscriptDao, onNeedPack: () -> Unit,
    ai: com.travelmate.app.ai.AiSettings?, gateway: com.travelmate.app.ai.AiGateway?, country: String?, onOpenTalk: () -> Unit,
) {
    val tab = ChatView.tab
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.S)) {
        if (tab != ChatTab.TYPE) TextButton(onClick = { ChatView.tab = ChatTab.TYPE }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null); Text("  Back to Chat")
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
