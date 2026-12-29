package com.travelmate.app.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.PhrasebookData
import com.travelmate.app.ui.theme.AppCard

private const val PREFS = "tm_prefs"
private const val FAV = "fav_phrases"
private const val OWN_KEY = "own_phrases"

/** 70 everyday phrases, translated on the phone into the language you pick. Tap one to show it or speak it. */
@Composable
fun PhrasebookScreen(lang: LangManager, showHeader: Boolean = true, onNeedPack: () -> Unit = {}, startCategory: String? = null) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var packs by remember { mutableStateOf(listOf<String>()) }
    var loaded by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf("") }
    var favs by remember { mutableStateOf(prefs.getStringSet(FAV, emptySet()).orEmpty()) }
    var own by remember { mutableStateOf(PhrasebookData.parseOwn(prefs.getString(OWN_KEY, ""))) }
    // open on a tab that has something in it: Saved only when a phrase is saved
    var category by remember { mutableStateOf(com.travelmate.app.logic.PhrasebookStart.category(startCategory, favs.size, own.size, PhrasebookData.categories.keys.first())) }
    var draft by remember { mutableStateOf("") }
    var big by remember { mutableStateOf<Pair<String, String>?>(null) }   // local text, English
    var message by remember { mutableStateOf("") }
    val cache = remember { mutableStateMapOf<String, String>() }
    val speak = rememberSpeaker()

    LaunchedEffect(Unit) { packs = runCatching { lang.downloaded().sorted() }.getOrDefault(emptyList()); loaded = true }
    // downloaded packs first, then the languages with hand-written phrases, which need no download (audit OFF-008)
    val choices = if (loaded) com.travelmate.app.logic.CuratedPhrases.choices(packs) else emptyList()
    val active = if (chosen in choices) chosen else choices.firstOrNull().orEmpty()

    val phrases = when (category) {
        PhrasebookData.FAVOURITES -> (PhrasebookData.all() + own).distinct().filter { it in favs }
        PhrasebookData.OWN -> own
        else -> PhrasebookData.categories[category].orEmpty()
    }

    // translate the visible phrases once, on the phone
    LaunchedEffect(active, category, favs, own) {
        if (active.isEmpty()) return@LaunchedEffect
        phrases.forEach { p ->
            val key = "$active|$p"
            if (key !in cache) cache[key] = runCatching { lang.translate(p, "en", active) }
                .map { r -> if (active != "en" && PhrasebookData.looksUntranslated(p, r)) "(no offline translation for this phrase yet)" else r }
                .getOrDefault(if (active !in packs) "(download this language to translate your own phrases)" else "(could not translate)")
        }
    }

    big?.let { b -> ShowLocalFullScreen(b.first, b.second, onClose = { big = null }, langCode = active) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showHeader) com.travelmate.app.ui.theme.ScreenHeader("Phrases", "Ready-made phrases and your own, in their language", com.travelmate.app.ui.theme.PageIcons.Phrases)
        if (!loaded) return@Column
        if (choices.isEmpty()) {
            AppCard(title = "Phrasebook") {
                Text("80 travel phrases, ready in the language you choose", style = MaterialTheme.typography.titleMedium)
                Text("Greetings, food, transport, hotel, shopping, health, emergency and business, plus phrases of your own. Download a language once and it all works with no internet.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onNeedPack) { Text("Download a language") }
            }
            return@Column
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(choices) { code -> FilterChip(selected = code == active, onClick = { chosen = code }, label = { Text(LangData.name(code)) }) }
        }
        if (active.isNotEmpty() && active !in packs) Text("Hand-written phrases that work with no download. They have not been checked by a native speaker yet. Download the language to translate your own phrases too.", style = MaterialTheme.typography.bodySmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(PhrasebookData.FAVOURITES, PhrasebookData.OWN) + PhrasebookData.categories.keys.toList()) { c ->
                FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
            }
        }
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (category == PhrasebookData.OWN) item {
                AppCard(title = "Add your own phrase") {
                    Text("Type it in English. It is translated on the phone, and appears as a one-tap button on Speak.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(draft, { draft = it }, label = { Text("e.g. Please take me to Hotel Sunrise") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(enabled = draft.isNotBlank(), onClick = {
                        val (list, error) = PhrasebookData.addOwn(own, draft)
                        if (error != null) message = error else { own = list; prefs.edit().putString(OWN_KEY, PhrasebookData.encodeOwn(list)).apply(); draft = ""; message = "Saved." }
                    }) { Text("Add") }
                }
            }
            if (phrases.isEmpty() && category == PhrasebookData.FAVOURITES) item { Text("Tap the star on a phrase to keep it here for quick access.", style = MaterialTheme.typography.bodyMedium) }
            if (phrases.isEmpty() && category == PhrasebookData.OWN) item { Text("You have not added any phrases yet.", style = MaterialTheme.typography.bodyMedium) }
            items(phrases, key = { it }) { p ->
                val local = cache["$active|$p"]
                // tapping the phrase itself says it out loud: the one main action
                AppCard(Modifier.clickable(enabled = local != null) { speak(local!!, active)?.let { message = it } }) {
                    Text(local ?: "…", style = MaterialTheme.typography.titleLarge)
                    Text(p, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(enabled = local != null, onClick = { speak(local!!, active)?.let { message = it } }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Speak") }
                        TextButton(enabled = local != null, onClick = { big = local!! to p }) { Icon(Icons.Filled.Fullscreen, null); Text("Show") }
                        IconButton(onClick = {
                            favs = if (p in favs) favs - p else favs + p
                            prefs.edit().putStringSet(FAV, favs).apply()
                        }) { Icon(if (p in favs) Icons.Filled.Star else Icons.Filled.StarBorder, "Save") }
                        if (p in own) IconButton(onClick = {
                            own = own - p; favs = favs - p
                            prefs.edit().putString(OWN_KEY, PhrasebookData.encodeOwn(own)).putStringSet(FAV, favs).apply()
                        }) { Icon(Icons.Filled.Delete, "Delete my phrase") }
                    }
                }
            }
        }
    }
}
