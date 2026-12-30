package com.travelmate.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.travelmate.app.data.ConvLine
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.lang.Translations
import com.travelmate.app.logic.LanguageCount
import com.travelmate.app.logic.LiveText
import com.travelmate.app.logic.Translation
import com.travelmate.app.logic.Turn
import com.travelmate.app.speech.ListenPlan
import com.travelmate.app.speech.ListenPrefs
import com.travelmate.app.speech.PushToTalk
import com.travelmate.app.talk.ConvState
import com.travelmate.app.talk.TalkChat
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Who { YOU, OTHER }

private val OtherGrey = Color(0xFFC9C9D1)

/**
 * Talk: two people, each with a microphone. Tap yours to speak your language, tap theirs for theirs. The translation is shown and
 * spoken. "Start Conversation" opens a full-screen view with big text for the other person to read.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TalkPage(
    lang: LangManager, onNeedPack: () -> Unit,
    ai: com.travelmate.app.ai.AiSettings?, gateway: com.travelmate.app.ai.AiGateway?,
    onGoHistory: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val talkLines by TalkChat.lines.collectAsState()
    val running by ConvState.running.collectAsState()
    val prefsTick by ListenPrefs.changed.collectAsState()
    val pair = rememberLangPair("talk")                    // from = You, to = the other person
    val choices = rememberLangChoices(lang)
    val missing = choices.missing(pair.from, pair.to)
    val speak = rememberSpeaker()
    var who by remember { mutableStateOf<Who?>(null) }
    var pendingWho by remember { mutableStateOf<Who?>(null) }
    var caption by remember { mutableStateOf("") }
    var liveTr by remember { mutableStateOf("") }
    var liveFor by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var speechFix by remember { mutableStateOf(false) }
    var engineNote by remember { mutableStateOf("") }
    var lastTrans by remember { mutableStateOf<Translation?>(null) }
    var fullScreen by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showPhrases by remember { mutableStateOf(false) }
    var showSos by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var showChecks by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf<com.travelmate.app.data.PastConversation?>(null) }
    var pastRefresh by remember { mutableStateOf(0) }

    val ptt = remember { PushToTalk(ctx) }
    DisposableEffect(Unit) { onDispose { ptt.shutdown() } }
    LaunchedEffect(pair.from) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED && choices.ready(pair.from)) ptt.prepare(pair.from)
    }
    val foreign = if (pair.from != LangData.BASE) pair.from else pair.to
    val fromReady by rememberTtsReady(pair.from)
    val toReady by rememberTtsReady(pair.to)

    // keep the screen awake while someone speaks and while the conversation is full screen
    val screenView = LocalView.current
    DisposableEffect(who, fullScreen) {
        screenView.keepScreenOn = who != null || fullScreen
        onDispose { screenView.keepScreenOn = false }
    }

    // the live line: the words so far, translated on the phone after a short pause
    LaunchedEffect(caption, who) {
        if (who == null || caption.isBlank()) { liveTr = ""; liveFor = ""; return@LaunchedEffect }
        delay(LiveText.DEBOUNCE_MS)
        val (s, d) = if (who == Who.YOU) pair.from to pair.to else pair.to to pair.from
        if (LiveText.shouldTranslate(caption, liveFor)) runCatching { lang.translate(caption, s, d) }.onSuccess { liveTr = it; liveFor = caption }
    }

    fun handleHeard(w: Who, heard: String) {
        scope.launch {
            working = true
            val (s, d) = if (w == Who.YOU) pair.from to pair.to else pair.to to pair.from
            try {
                val turns = talkLines.takeLast(8).map { Turn(if (it.mine) "Me" else "Them", it.spoken) }
                val tr = Translations.translate(ctx, heard, s, d, turns); lastTrans = tr
                TalkChat.add(ConvLine(w == Who.YOU, heard, tr.text, System.currentTimeMillis()))
                if (ChatUi.autoSpeak) speak(tr.text, d)?.let { message = it }
            } catch (e: Exception) { message = "Could not translate: ${e.message}. Is the ${LangData.name(d)} pack downloaded?" }
            working = false; caption = ""
        }
    }

    fun begin(w: Who) {
        message = ""; caption = ""; speechFix = false; engineNote = ""
        who = w
        val code = if (w == Who.YOU) pair.from else pair.to
        ptt.start(
            code,
            PushToTalk.Listener(
                onPartial = { caption = it },
                onFinal = { heard -> who = null; caption = heard; handleHeard(w, heard) },
                onError = { who = null; caption = ""; message = it; speechFix = ptt.needsSettings },
                onLevel = { ConvState.level.value = it },
                onEngine = { engineNote = it },
                onRetry = { engineNote = it },
            ),
            LangData.name(code),
        )
    }
    var micBlocked by remember { mutableStateOf(false) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val w = pendingWho; pendingWho = null
        micBlocked = !ok && PermHelp.blocked(ctx, Manifest.permission.RECORD_AUDIO)
        if (ok && w != null) begin(w)
        else if (!ok) message = "The microphone is off for Travel Buddy, so Talk cannot listen. " + if (micBlocked) "Turn it on in the phone's settings." else "Tap the mic again to allow it."
    }
    fun tap(w: Who) {
        if (who != null) { ptt.stopNow(); return }                               // a second tap finishes the turn now
        if (working) return
        if (running) { message = "Pause listening on the Speak tab first."; return }
        if (missing.isNotEmpty()) { message = "Download ${missing.joinToString(" and ") { LangData.name(it) }} first."; return }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin(w)
        else { pendingWho = w; askMic.launch(Manifest.permission.RECORD_AUDIO) }
    }
    fun endTalk() {
        if (who != null) { ptt.cancel(); who = null; caption = "" }
        val cs = com.travelmate.app.data.ConversationStore(ctx)
        val c = cs.add(com.travelmate.app.data.ConvKind.TALK, foreign, talkLines)
        if (c != null && !cs.lastWriteOk) { message = com.travelmate.app.data.SafeFile.NO_SPACE_MESSAGE; return }       // keep the live text so nothing is lost
        if (c == null) { message = "Nothing was said yet, so there is nothing to save."; return }
        TalkChat.clear(); pastRefresh++; ended = c
    }

    ended?.let { c -> SummaryDialog(c, ended = true, ai = ai, gateway = gateway, onMessage = { message = it }, onClose = { ended = null }) }
    if (notice != null) AlertDialog(
        onDismissRequest = { notice = null },
        confirmButton = { TextButton(onClick = { notice = null }) { Text("Close") } },
        text = { Text(notice!!, fontSize = 28.sp, lineHeight = 36.sp) },
    )
    if (fullScreen) ConversationMode(
        pair = pair, lines = talkLines, who = who, working = working, caption = caption, liveTr = liveTr, message = message, micBlocked = micBlocked,
        onTap = ::tap, onSpeak = { t, code -> speak(t, code)?.let { message = it } },
        onEnd = { fullScreen = false; endTalk() }, onClose = { fullScreen = false },
    )

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        // a missing language comes first, so the button is never hidden under the fold
        if (missing.isNotEmpty()) com.travelmate.app.ui.theme.AppCard(title = "Download a language first") {
            Text("${missing.joinToString(" and ") { LangData.name(it) }} ${if (missing.size == 1) "is" else "are"} not on this phone yet. Download once, then Talk translates with no internet.", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onNeedPack) { Text("Download " + missing.joinToString(" and ") { LangData.name(it) }) }
        }
        // ---------- Talk to someone ----------
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.3f)), modifier = Modifier.fillMaxWidth()) {
            com.travelmate.app.ui.theme.DarkScope { Column(
                Modifier.background(Brush.verticalGradient(Brand.HeroGradient)).padding(Space.L),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.M),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    Icon(Icons.Filled.Groups, null, tint = BrandNow.gold)
                    Text("Talk to someone", style = MaterialTheme.typography.titleLarge)
                }
                Text("Tap a mic and speak, the translation is shown and spoken", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.S)) {
                        TalkMic("Talk as You", gold = true, active = who == Who.YOU, enabled = who == null || who == Who.YOU, onClick = { tap(Who.YOU) })
                        LangDropdown(pair.from, choices, pair::pickFrom, Modifier.fillMaxWidth(), enabled = who == null)
                        Text("(You)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = pair::swap, enabled = who == null, modifier = Modifier.padding(top = 40.dp).size(Space.MinTouch)) {
                        Icon(Icons.Filled.SwapHoriz, "Swap the two languages", tint = BrandNow.gold)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.S)) {
                        TalkMic("Talk as the other person", gold = false, active = who == Who.OTHER, enabled = who == null || who == Who.OTHER, onClick = { tap(Who.OTHER) })
                        LangDropdown(pair.to, choices, pair::pickTo, Modifier.fillMaxWidth(), enabled = who == null)
                        Text("(Them)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // the live caption and its translation
                if (who != null || working || caption.isNotBlank()) Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Space.M), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                        Text(
                            when { who == Who.YOU -> "Listening to you (${LangData.name(pair.from)})… tap again when done"; who == Who.OTHER -> "Listening to the other person (${LangData.name(pair.to)})… tap again when done"; working -> "Translating…"; else -> "Heard" },
                            style = MaterialTheme.typography.labelMedium, color = BrandNow.gold,
                        )
                        if (caption.isNotBlank()) Text(caption, style = MaterialTheme.typography.titleMedium)
                        else if (who != null) Text("Speak now…", style = MaterialTheme.typography.bodyMedium)
                        if (liveTr.isNotBlank() && who != null) Text(liveTr, style = MaterialTheme.typography.titleMedium, color = BrandNow.gold)
                        if (engineNote.isNotEmpty() && who != null) Text(engineNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Button(
                    onClick = { if (missing.isEmpty()) fullScreen = true else message = "Download ${missing.joinToString(" and ") { LangData.name(it) }} first." },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandNow.gold, contentColor = Color(0xFF1A1405)),
                ) { Icon(Icons.Filled.PlayArrow, null); Text("  Start Conversation", style = MaterialTheme.typography.titleMedium) }

                // only a problem is shown up front; the full checklist is one tap away
                val voiceProblem = fromReady == false || toReady == false
                if (voiceProblem) Text("No ${listOfNotNull(pair.from.takeIf { fromReady == false }, pair.to.takeIf { toReady == false }).joinToString(" or ") { LangData.name(it) }} voice on this phone, so translations are shown but not spoken.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                TextButton(onClick = { showChecks = !showChecks }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text(if (showChecks) "Hide checks" else "Check voices and offline use") }
                if (showChecks) Surface(shape = MaterialTheme.shapes.medium, color = BrandNow.obsidian.copy(alpha = 0.45f), border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.2f)), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Space.M), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                        CheckRow(true, "Translation as you speak", "The words appear and are translated while you talk, then the finished translation replaces them.")
                        val voiceOk = fromReady == true && toReady == true
                        CheckRow(voiceOk, "Spoken translation",
                            when {
                                fromReady == null || toReady == null -> "Checking the voices on this phone…"
                                voiceOk -> "This phone can speak ${LangData.name(pair.from)} and ${LangData.name(pair.to)}."
                                else -> "No ${listOfNotNull(pair.from.takeIf { fromReady == false }, pair.to.takeIf { toReady == false }).joinToString(" or ") { LangData.name(it) }} voice on this phone (Settings > Text-to-speech). The translation is shown but not spoken."
                            })
                        CheckRow(true, LanguageCount.line(LanguageCount.total(choices.all.count { it != LangData.BASE })), "Translating works offline for the languages you downloaded.")
                    }
                }

            } }
        }

        // ---------- plain messages ----------
        val engineLine = remember(pair.from, pair.to, who, prefsTick) {
            val code = if (who == Who.OTHER || who == null) pair.to else pair.from
            ListenPlan.idleLabel(ctx, code, LangData.name(code))
        }
        com.travelmate.app.ui.theme.HintText(engineLine)
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        if (micBlocked && message.isNotEmpty()) OpenPhoneSettingsButton()
        if (speechFix && message.isNotEmpty()) FilledTonalButton(onClick = { com.travelmate.app.speech.SpeechHelp.openSettings(ctx)?.let { message = it; speechFix = false } }) { Text("Open speech settings") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TranslationBadge(lastTrans)
            talkLines.lastOrNull()?.let { l -> OpenInGoogleTranslate(l.spoken, if (l.mine) pair.from else pair.to, if (l.mine) pair.to else pair.from) { message = it } }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            AssistChip(enabled = !working && talkLines.isNotEmpty(), onClick = { endTalk() }, label = { Text("End and save") }, leadingIcon = { Icon(Icons.Filled.Save, null, Modifier.size(18.dp)) })
            AssistChip(onClick = { showMore = !showMore }, label = { Text(if (showMore) "Fewer options" else "More options") })
        }
        if (showMore) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            FilterChip(selected = ChatUi.autoSpeak, onClick = { ChatUi.autoSpeak = !ChatUi.autoSpeak }, label = { Text("Speak aloud") })
            FilterChip(selected = ChatUi.slow, onClick = { ChatUi.slow = !ChatUi.slow }, label = { Text("Slow voice") })
            AssistChip(
                onClick = { scope.launch { notice = runCatching { lang.translate(NOTICE_EN, "en", foreign) }.getOrElse { "Could not translate: ${it.message}" } } },
                label = { Text("Say I am using a translator") }, leadingIcon = { Icon(Icons.Filled.Info, null, Modifier.size(18.dp)) },
            )
        }

        if (talkLines.isNotEmpty()) com.travelmate.app.ui.theme.AppCard(title = "This conversation") {
            talkLines.forEachIndexed { i, l ->
                androidx.compose.runtime.key("$i-${l.timeMillis}") {
                    ConvLineBubble(l, LangData.name(foreign), onSpeak = { speak(l.translated, if (l.mine) pair.to else pair.from)?.let { message = it } })
                }
            }
        }
        com.travelmate.app.ui.theme.BrandFooter()
    }
}

/** A big round microphone for one person: gold for You, grey for the other person. */
@Composable
private fun TalkMic(description: String, gold: Boolean, active: Boolean, enabled: Boolean, onClick: () -> Unit, size: Dp = 110.dp) {
    val tone = if (gold) BrandNow.gold else OtherGrey
    Box(Modifier.size(size * 1.3f), contentAlignment = Alignment.Center) {
        if (active) { val level by ConvState.level.collectAsState(); ListeningOrb(level, diameter = size * 1.3f) }   // read here, so only the orb redraws with the sound level
        Surface(
            onClick = onClick, enabled = enabled, shape = CircleShape, color = if (active) tone.copy(alpha = 0.25f) else BrandNow.obsidian,
            border = BorderStroke(3.dp, if (enabled) tone else tone.copy(alpha = 0.35f)),
            modifier = Modifier.size(size).semantics { contentDescription = if (active) "$description, listening, tap to finish" else description },
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Mic, null, tint = if (enabled) tone else tone.copy(alpha = 0.35f), modifier = Modifier.size(size * 0.42f)) }
        }
    }
}

@Composable
private fun CheckRow(ok: Boolean, title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Cancel, null, tint = if (ok) BrandNow.gold else MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Full-screen conversation mode: the newest translation in very big letters for the other person to read, both microphones at the
 * bottom, and an End button. The screen stays on.
 */
@Composable
private fun ConversationMode(
    pair: LangPair, lines: List<ConvLine>, who: Who?, working: Boolean, caption: String, liveTr: String, message: String, micBlocked: Boolean,
    onTap: (Who) -> Unit, onSpeak: (String, String) -> Unit, onEnd: () -> Unit, onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = BrandNow.obsidian) {
            Column(Modifier.fillMaxSize().padding(horizontal = Space.Screen, vertical = Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    Text("${LangData.name(pair.from)} ⇄ ${LangData.name(pair.to)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
                    TextButton(onClick = onClose) { Text("Back") }
                    Button(onClick = onEnd, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color(0xFF2B0A07))) { Text("End") }
                }
                // the live line while someone speaks, otherwise the newest lines, big
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(Space.M)) {
                    val shown = lines.asReversed()
                    itemsIndexed(shown, key = { i, l -> "${l.timeMillis}-$i" }) { i, l ->
                        val toCode = if (l.mine) pair.to else pair.from
                        Column(Modifier.fillMaxWidth().clickableSpeak { onSpeak(l.translated, toCode) }, verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                            Text(l.translated, fontSize = if (i == 0) 40.sp else 26.sp, lineHeight = if (i == 0) 48.sp else 32.sp,
                                color = if (l.mine) BrandNow.gold else BrandNow.ivory, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text("${if (l.mine) "You" else "Other person"}: ${l.spoken}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (who != null || working || caption.isNotBlank()) item(key = "live") {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                            Text(if (who != null) "Listening… tap the mic again when done" else if (working) "Translating…" else "", style = MaterialTheme.typography.labelMedium, color = BrandNow.gold)
                            if (caption.isNotBlank()) Text(caption, style = MaterialTheme.typography.titleMedium)
                            if (liveTr.isNotBlank()) Text(liveTr, fontSize = 30.sp, lineHeight = 36.sp, color = BrandNow.gold)
                        }
                    }
                    if (lines.isEmpty() && who == null && !working) item(key = "hint") {
                        Text("Tap your mic and speak. The translation appears here in big letters. Tap the other mic when they speak.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                if (micBlocked && message.isNotEmpty()) OpenPhoneSettingsButton()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TalkMic("Talk as You", true, who == Who.YOU, who == null || who == Who.YOU, { onTap(Who.YOU) }, size = 84.dp)
                        Text("You · ${LangData.name(pair.from)}", style = MaterialTheme.typography.labelMedium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TalkMic("Talk as the other person", false, who == Who.OTHER, who == null || who == Who.OTHER, { onTap(Who.OTHER) }, size = 84.dp)
                        Text("Other · ${LangData.name(pair.to)}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

private fun Modifier.clickableSpeak(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClickLabel = "Say it aloud", onClick = onClick))
