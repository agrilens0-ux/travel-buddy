package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.lang.Translations
import com.travelmate.app.logic.LangPick
import com.travelmate.app.logic.Sos
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.Space

/**
 * Pieces shared by the redesigned Speak, Talk and Chat pages: the language pair (with swap), the language dropdown, the round
 * action buttons, the Listening dialog, the SOS sheet and the full-screen dialog.
 */

/** A language pair kept in memory and in the phone's settings, so each page opens on the pair you used last. */
class LangPair(private val ctx: Context, private val key: String, defFrom: String, defTo: String) {
    private val prefs = ctx.applicationContext.getSharedPreferences("tm_pairs", Context.MODE_PRIVATE)
    var from by mutableStateOf(prefs.getString("$key.from", defFrom) ?: defFrom)
        private set
    var to by mutableStateOf(prefs.getString("$key.to", defTo) ?: defTo)
        private set

    private fun save() { prefs.edit().putString("$key.from", from).putString("$key.to", to).putString("recent", LangPick.encode(listOf(from, to).filter { it != LangData.BASE }.fold(LangPick.decode(prefs.getString("recent", ""))) { acc, c -> LangPick.rememberUse(acc, c) })).apply() }
    fun pickFrom(c: String) { if (c == to) to = from; from = c; save() }
    fun pickTo(c: String) { if (c == from) from = to; to = c; save() }
    fun swap() { val f = from; from = to; to = f; save() }
}

@Composable
fun rememberLangPair(key: String, defFrom: String = LangData.BASE, defTo: String = "hi"): LangPair {
    val ctx = LocalContext.current
    return remember(key, PairEpoch.n) { LangPair(ctx, key, defFrom, defTo) }
}

/** Goes up when the first-run language question (or the trip language) writes new pairs, so every page re-reads them. */
object PairEpoch { var n by mutableStateOf(0) }

/** Every language the phone can translate (English first) and which of them have a pack on the phone. */
class LangChoices(val all: List<String>, val packs: Set<String>, val loaded: Boolean = true) {
    /** English never needs a pack. */
    fun ready(code: String) = code == LangData.BASE || code in packs
    /** The packs a pair still needs (empty when it can translate now, with no internet). */
    fun missing(vararg codes: String): List<String> = if (!loaded) emptyList() else codes.filter { !ready(it) }.distinct()
}

@Composable
fun rememberLangChoices(lang: LangManager): LangChoices {
    var packs by remember { mutableStateOf(emptySet<String>()) }
    var loaded by remember { mutableStateOf(false) }
    val all = remember { (listOf(LangData.BASE) + lang.allLanguages().sortedBy { LangData.name(it) }) }
    LaunchedEffect(Unit) { packs = runCatching { lang.downloaded() }.getOrDefault(emptySet()); loaded = true }
    return LangChoices(all, packs, loaded)
}

/** A rounded language button. Tap it to search the languages: the ones you used lately come first, each says whether it works offline. */
@Composable
fun LangDropdown(code: String, choices: LangChoices, onPick: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    Box(modifier) {
        Surface(
            onClick = { open = true }, enabled = enabled, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = if (choices.ready(code)) 0.45f else 0.2f)),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch),
        ) {
            Row(Modifier.padding(horizontal = Space.M, vertical = Space.S), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(LangData.name(code), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Filled.KeyboardArrowDown, "Change language", tint = BrandNow.gold)
            }
        }
    }
    if (open) LangPickerDialog(code, choices, ctx, onPick = { open = false; onPick(it) }, onClose = { open = false })
}

/** The language list: a search box, recent languages first, and "Works offline" / "Needs download" on every row. */
@Composable
private fun LangPickerDialog(current: String, choices: LangChoices, ctx: Context, onPick: (String) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val recent = remember { LangPick.decode(ctx.applicationContext.getSharedPreferences("tm_pairs", Context.MODE_PRIVATE).getString("recent", "")) }
    val shown = remember(query, choices.all, choices.packs) { LangPick.order(choices.all, recent, choices.packs, query, LangData.BASE, LangData::name) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Choose a language") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                androidx.compose.material3.OutlinedTextField(query, { query = it.take(30) }, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Search, e.g. Japanese") })
                if (shown.isEmpty()) Text("No language matches.", style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    items(shown, key = { it }) { c ->
                        Row(
                            Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch).clickable { onPick(c) }.padding(vertical = Space.S, horizontal = Space.Xs),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S),
                        ) {
                            Text(LangData.name(c), style = MaterialTheme.typography.titleSmall, color = if (c == current) BrandNow.gold else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            if (query.isBlank() && c in recent) Text("Recent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (choices.ready(c)) "Works offline" else "Needs download", style = MaterialTheme.typography.labelSmall, color = if (choices.ready(c)) BrandNow.gold else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** From, the swap arrows and To, in one row, with one line under it saying whether the pair works with no internet. */
@Composable
fun LangPairRow(pair: LangPair, choices: LangChoices, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            LangDropdown(pair.from, choices, pair::pickFrom, Modifier.weight(1f), enabled)
            IconButton(onClick = pair::swap, enabled = enabled, modifier = Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.SwapHoriz, "Swap the two languages", tint = BrandNow.gold) }
            LangDropdown(pair.to, choices, pair::pickTo, Modifier.weight(1f), enabled)
        }
        val need = choices.missing(pair.from, pair.to)
        // before the packs are read the line stays quiet instead of flashing "needs download"
        if (choices.loaded) Text(
            if (need.isEmpty()) "Works offline" else "Needs download: " + need.joinToString(" and ") { LangData.name(it) },
            style = MaterialTheme.typography.labelSmall, color = if (need.isEmpty()) BrandNow.gold else MaterialTheme.colorScheme.error,
        )
    }
}

/** A round outlined icon button with its name under it (Play, Copy, Share, Save). */
@Composable
fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Column(modifier.defaultMinSize(minHeight = Space.MinTouch), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
        Surface(
            onClick = onClick, enabled = enabled, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = if (enabled) 0.5f else 0.15f)),
            modifier = Modifier.size(52.dp).semantics { contentDescription = label },
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = if (enabled) BrandNow.gold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), modifier = Modifier.size(24.dp)) }
        }
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Opens the phone's share sheet with some text. */
fun shareText(ctx: Context, text: String, subject: String = "Travel Buddy translation") {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, subject)
    runCatching { ctx.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** The same Listening settings as the HQ microphone in the top bar, opened from the page itself (for the Auto Detect link). */
@Composable
fun ListeningDialog(onClose: () -> Unit) {
    var status by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Listening") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                ListeningQuality()
                androidx.compose.material3.HorizontalDivider()
                WhisperSettings(mobileData = false, inCard = false, onChange = {}) { status = it }
                if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
    )
}

/** A dialog that covers the whole screen, including the bars (conversation mode, the phrasebook, the SOS sheet). */
@Composable
fun FullScreenDialog(onClose: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(horizontal = Space.Screen, vertical = Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = onClose, Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.Close, "Close") }
                }
                content()
            }
        }
    }
}

/** The saved phrases and the whole phrasebook, in a full-screen sheet. */
@Composable
fun PhrasesSheet(lang: LangManager, onNeedPack: () -> Unit, onClose: () -> Unit) {
    FullScreenDialog(onClose, "Phrases") {
        Box(Modifier.weight(1f)) { PhrasebookScreen(lang, showHeader = false, onNeedPack = { onClose(); onNeedPack() }, startCategory = com.travelmate.app.logic.PhrasebookData.FAVOURITES) }
    }
}

/**
 * Emergency phrases: big emergency phrases in the other person's language, each with a speaker (and a slow replay). They are made
 * with the same translator as everything else, so with a downloaded pack they work with no internet. Without a pack the English
 * stays on screen and the page says what to download.
 */
@Composable
fun SosSheet(lang: LangManager, choices: LangChoices, initialTo: String, onNeedPack: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var to by remember { mutableStateOf(if (initialTo == LangData.BASE) "" else initialTo) }
    val out = remember { mutableStateMapOf<String, String?>() }
    val speak = rememberSpeaker()
    var message by remember { mutableStateOf("") }
    val ready = to.isNotEmpty() && choices.ready(to)
    LaunchedEffect(to, ready) {
        out.clear()
        if (!ready) return@LaunchedEffect
        Sos.phrases().forEach { p -> out[p] = runCatching { Translations.translate(ctx, p, LangData.BASE, to).text }.getOrNull() }
    }
    FullScreenDialog(onClose, "Emergency phrases") {
        Text("Show this screen to the person helping you. Tap the speaker to say it aloud.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            Text("In", style = MaterialTheme.typography.titleSmall)
            LangDropdown(to.ifEmpty { "hi" }, LangChoices(choices.all.filter { it != LangData.BASE }, choices.packs), { to = it }, Modifier.weight(1f))
        }
        if (to.isEmpty()) Text("Choose the language of the person you need to talk to.", style = MaterialTheme.typography.bodyMedium)
        else if (!ready) {
            Text("${LangData.name(to)} is not on this phone yet, so the phrases are shown in English. Download it once (about 30 MB) and they work with no internet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { onClose(); onNeedPack() }) { Text("Download ${LangData.name(to)}") }
        }
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            items(Sos.rows(out, ready), key = { it.english }) { r ->
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.2f))) {
                    Row(Modifier.fillMaxWidth().padding(Space.M), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Sos.bigText(r), fontSize = 26.sp, lineHeight = 32.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            if (r.translated != null) Text(r.english, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (r.translated != null) {
                            IconButton(onClick = { val was = ChatUi.slow; ChatUi.slow = false; speak(r.translated, to)?.let { message = it }; ChatUi.slow = was }, Modifier.size(Space.MinTouch)) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Say it aloud", tint = BrandNow.gold) }
                            IconButton(onClick = { val was = ChatUi.slow; ChatUi.slow = true; speak(r.translated, to)?.let { message = it }; ChatUi.slow = was }, Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.SlowMotionVideo, "Say it slowly", tint = BrandNow.gold) }
                        }
                    }
                }
            }
        }
    }
}
