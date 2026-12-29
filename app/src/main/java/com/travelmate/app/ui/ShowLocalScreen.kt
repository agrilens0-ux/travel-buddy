package com.travelmate.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.travelmate.app.data.TripReadyStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.PhrasebookData
import com.travelmate.app.logic.ShowCards
import com.travelmate.app.ui.theme.AppCard

/** Shown when there is neither hand-written text nor a downloaded language pack. */
private const val NEED_PACK = "Download the language pack in Translate for the local text"

private fun Context.findActivity(): android.app.Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

/** The local text with its English meaning. [local] is empty when it is not available (English is shown, with a note). */
private data class Shown(val local: String, val english: String, val extra: String = "")

/**
 * Full-screen, huge text for a stranger to read. Screen stays on and brightness goes up while shown; both are put back on close.
 * Tap anywhere or press Back to close. [langCode] is the language of [local]; it is only needed for the "Speak it" button.
 * If [local] is blank, the English is shown big with a note to download the language pack.
 */
@Composable
fun ShowLocalFullScreen(local: String, english: String, onClose: () -> Unit, langCode: String = "") {
    val ctx = LocalContext.current
    val speak = rememberSpeaker()
    var message by remember { mutableStateOf("") }
    val missing = local.isBlank()

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        // screen on and bright while shown, on the dialog's own window; put back after
        DisposableEffect(Unit) {
            val windows = listOfNotNull((view.parent as? DialogWindowProvider)?.window)          // only the dialog's own window: changing the activity's window attributes left the emulator display garbled
            val old = windows.map { it.attributes.screenBrightness }
            windows.forEach { w ->
                w.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                w.attributes = w.attributes.also { it.screenBrightness = 1f }
            }
            onDispose {
                windows.forEachIndexed { i, w ->
                    w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    w.attributes = w.attributes.also { it.screenBrightness = old[i] }
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onClose).padding(20.dp)) {
            val text = if (missing) english else local
            // biggest size that should still fit, from the free area and the number of characters, within sane limits
            val size = (Math.sqrt((maxWidth.value * maxHeight.value * 0.45) / text.length.coerceAtLeast(6)) * 1.0).coerceIn(28.0, 110.0).toFloat()
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(text, color = Color.White, fontSize = size.sp, lineHeight = (size * 1.2f).sp, textAlign = TextAlign.Center)
                if (!missing && english.isNotBlank()) Text(english, color = Color(0xFFBBBBBB), fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
                if (missing) Text(NEED_PACK, color = Color(0xFFFFD54F), fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
                if (!missing && langCode.isNotBlank()) {
                    OutlinedButton(onClick = { message = speak(local, langCode).orEmpty() }, modifier = Modifier.padding(top = 20.dp)) { Text("Speak it", color = Color.White) }
                }
                if (message.isNotBlank()) Text(message, color = Color(0xFFFFD54F), fontSize = 14.sp, textAlign = TextAlign.Center)
                Text("Tap anywhere to close", color = Color(0xFF888888), fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp))
            }
        }
    }
}

/** "Show this to a local": ready cards (allergy, medical, address, emergency, money) and a box for your own short text. */
@Composable
fun ShowLocalScreen() {
    val ctx = LocalContext.current
    val lang = remember { LangManager(ctx) }
    val trip = remember { runCatching { TripStore(ctx).active() }.getOrNull() }
    var packs by remember { mutableStateOf<List<String>?>(null) }
    var chosen by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf("") }
    // the lost-child card: kept on the phone so it is ready when needed (wiped by "Erase all data": tm_childcard)
    val childPrefs = remember { ctx.getSharedPreferences("tm_childcard", android.content.Context.MODE_PRIVATE) }
    var childName by remember { mutableStateOf(childPrefs.getString("name", "").orEmpty()) }
    var parentPhone by remember { mutableStateOf(childPrefs.getString("phone", "").orEmpty()) }
    var shown by remember { mutableStateOf<Shown?>(null) }
    val machine = remember { mutableStateMapOf<String, String>() }
    val hotel = remember { trip?.let { runCatching { TripReadyStore(ctx).hotelLocal(it.id).text }.getOrDefault("") }.orEmpty() }

    LaunchedEffect(Unit) { packs = runCatching { lang.downloaded() }.getOrDefault(emptySet()).sorted() }
    val have = packs.orEmpty()
    // languages that work: a downloaded pack, or hand-written text that needs no pack
    val choices = (have + ShowCards.languages).distinct().filter { it != "en" }
    val tripLang = trip?.country?.takeIf { it.isNotBlank() }?.let { LangData.suggest(it) }.orEmpty().firstOrNull { it in choices }
    val active = when { chosen in choices -> chosen; tripLang != null -> tripLang; else -> choices.firstOrNull().orEmpty() }

    // the sentence to show next: english, and an extra line (the address) to put under the local text
    var pending by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(pending, active) {
        val (english, extra) = pending ?: return@LaunchedEffect
        // hand-written text first, then the offline translator, then nothing (English with a note)
        var local = ShowCards.local(active, english).orEmpty()
        if (local.isBlank() && active in have) {
            val r = runCatching { lang.translate(english, "en", active) }.getOrDefault("")
            if (r.isNotBlank() && !PhrasebookData.looksUntranslated(english, r)) local = r
        }
        if (local.isNotBlank()) machine["$active|$english"] = local
        shown = Shown(local, english, extra)
        pending = null
    }

    shown?.let { s ->
        // an address sits under the local sentence in the same huge text
        val text = if (s.local.isBlank()) "" else if (s.extra.isNotBlank()) s.local + "\n\n" + s.extra else s.local
        ShowLocalFullScreen(text, s.english, onClose = { shown = null }, langCode = active)
    }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { com.travelmate.app.ui.theme.ScreenHeader("Show this to a local", "Tap a card. It fills the screen in big text", com.travelmate.app.ui.theme.PageIcons.Phrases) }
        if (packs != null) {
            item { LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(choices) { c -> FilterChip(selected = c == active, onClick = { chosen = c }, label = { Text(LangData.name(c)) }) } } }
            if (active.isEmpty() || (!ShowCards.hasText(active) && active !in have)) item { Text(NEED_PACK, style = MaterialTheme.typography.bodyMedium) }
        }
        fun section(title: String, category: String) {
            item { Text(title, style = MaterialTheme.typography.titleMedium) }
            items(ShowCards.inCategory(category), key = { it.english }) { c ->
                val local = ShowCards.local(active, c.english)
                AppCard(Modifier.clickable { pending = c.english to "" }) {
                    Text(c.english, style = MaterialTheme.typography.titleMedium)
                    Text(local ?: "Tap to show", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        section("Allergy", ShowCards.ALLERGY)
        section("Medical", ShowCards.MEDICAL)
        item {
            Text("Address", style = MaterialTheme.typography.titleMedium)
            AppCard {
                Text(ShowCards.ADDRESS_ENGLISH, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(address, { address = it }, label = { Text("Paste or type the address") }, modifier = Modifier.fillMaxWidth())
                if (hotel.isNotBlank()) OutlinedButton(onClick = { address = hotel }) { Text("Use my hotel address") }
                Button(enabled = address.isNotBlank(), onClick = { pending = ShowCards.ADDRESS_ENGLISH to address.trim() }) { Text("Show") }
            }
        }
        section("Airport and immigration", ShowCards.IMMIGRATION)
        item {
            Text("If a child is lost", style = MaterialTheme.typography.titleMedium)
            AppCard {
                Text("A card to show to helpers: your child's name, your phone and where you stay, in big text.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(childName, { childName = it.take(40) }, label = { Text("Child's name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(parentPhone, { parentPhone = it.take(30) }, label = { Text("Parent's phone (with country code)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(enabled = childName.isNotBlank() && parentPhone.isNotBlank(), onClick = {
                    childPrefs.edit().putString("name", childName.trim()).putString("phone", parentPhone.trim()).apply()
                    pending = ShowCards.CHILD_ENGLISH to ("Name: ${childName.trim()}\nParent: ${parentPhone.trim()}" + if (hotel.isNotBlank()) "\nHotel: $hotel" else "")
                }) { Text("Show") }
            }
        }
        section("Emergency", ShowCards.EMERGENCY)
        section("Money", ShowCards.MONEY)
        item {
            Text("Your own words", style = MaterialTheme.typography.titleMedium)
            AppCard {
                OutlinedTextField(typed, { typed = it }, label = { Text("Type a short sentence in English") }, modifier = Modifier.fillMaxWidth())
                Button(enabled = typed.isNotBlank(), onClick = { pending = typed.trim() to "" }) { Text("Show") }
            }
        }
    }
}
