package com.travelmate.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.travelmate.app.lang.LangData
import androidx.compose.foundation.layout.fillMaxWidth
import com.travelmate.app.lang.LangManager
import com.travelmate.app.ocr.Ocr
import com.travelmate.app.ui.theme.AppCard
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Found(val original: String, val english: String, val lines: List<String> = emptyList())

/** Point the camera at a menu, sign or document and read it in English. Everything happens on the phone. */
@Composable
fun CameraScreen(lang: LangManager, onNeedPack: () -> Unit = {}, rates: com.travelmate.app.money.RateStore? = null, country: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var packs by remember { mutableStateOf(listOf<String>()) }
    var chosen by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<Found>()) }
    var pendingFile by remember { mutableStateOf<File?>(null) }
    var typed by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    var savedKeys by remember { mutableStateOf(setOf<String>()) }
    var showLines by remember { mutableStateOf(false) }
    // menu mode: prices in the sign's currency are shown in your home currency, using the rates saved on the phone
    val rateMap = remember(rates) { rates?.rates().orEmpty() }
    val localCur = com.travelmate.app.logic.CurrencyLogic.currencyOf(country)
    val homeCur = rates?.homeCurrency

    LaunchedEffect(Unit) { packs = runCatching { lang.downloaded().sorted() }.getOrDefault(emptyList()) }
    // start on a language the phone can actually read in a photo, so the buttons work straight away
    val readable = packs.filter { Ocr.scriptFor(it) != null }
    val active = if (chosen in packs) chosen else (readable.firstOrNull() ?: packs.firstOrNull().orEmpty())
    val script = Ocr.scriptFor(active)

    // Photos live in the cache only until they are read, then they are deleted.
    DisposableEffect(Unit) { onDispose { File(ctx.cacheDir, "camera").deleteRecursively() } }

    fun process(uri: Uri, cleanup: File?) {
        val sc = script
        if (sc == null) { message = "Reading text in ${LangData.name(active)} is not supported on the phone yet."; cleanup?.delete(); return }
        working = true; message = "Reading the text…"; results = emptyList()
        scope.launch {
            try {
                val blocks = withContext(Dispatchers.IO) { Ocr.read(ctx, uri, sc) }
                if (blocks.isEmpty()) { message = "No text found. Try a closer, steadier photo with good light." }
                else {
                    message = "Translating…"
                    // One summary: all the text read together and translated as one piece (long text in a few big pieces).
                    val parts = com.travelmate.app.logic.CameraSummary.chunks(blocks).map { c ->
                        runCatching { com.travelmate.app.lang.Translations.translate(ctx, c, active, "en").text }.getOrDefault("(could not translate)")
                    }
                    results = listOf(Found(com.travelmate.app.logic.CameraSummary.joinOriginal(blocks),
                        com.travelmate.app.logic.CameraSummary.joinTranslated(parts), blocks))
                    showLines = false
                    message = ""
                }
            } catch (e: Exception) {
                message = "Could not read the photo: ${e.message ?: e.javaClass.simpleName}. " +
                    if (sc != Ocr.Script.LATIN) "The reader for this script downloads the first time; connect to the internet and try again." else ""
            } finally { cleanup?.delete(); working = false }
        }
    }

    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingFile; pendingFile = null
        if (ok && f != null) process(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f), f) else f?.delete()
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) process(uri, null) }

    fun snap() {
        val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
        val f = File.createTempFile("scan", ".jpg", dir)
        pendingFile = f
        take.launchExternal(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f))
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { com.travelmate.app.ui.theme.ScreenHeader("Camera", "Read menus, signs and documents in English", com.travelmate.app.ui.theme.PageIcons.Camera) }
        item {
            AppCard(title = "Camera translate") {
                if (packs.isEmpty()) {
                    Text("Read menus, signs and documents in English", style = MaterialTheme.typography.titleMedium)
                    Text("Download the language of the sign once, then point your camera at it. It works with no internet.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onNeedPack) { Text("Choose a language") }
                } else {
                    Text("Language on the sign", style = MaterialTheme.typography.bodySmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(packs.sortedBy { Ocr.scriptFor(it) == null }) { code ->
                            FilterChip(selected = code == active, onClick = { chosen = code },
                                label = { Text(LangData.name(code) + if (Ocr.scriptFor(code) == null) " (no photo reading)" else "") })
                        }
                    }
                    if (script == null) Text(
                        "This phone cannot read ${LangData.name(active)} writing from a photo yet. Photo reading works for English-style letters (Spanish, Vietnamese, …), Chinese, Japanese, Korean, and Hindi, Marathi and Nepali. For ${LangData.name(active)}, use the Speak tab to translate what people say or type.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !working && script != null, onClick = { snap() }) { Icon(Icons.Filled.CameraAlt, null); Text("  Take photo") }
                        FilledTonalButton(enabled = !working && script != null, onClick = { pick.launchExternal(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Icon(Icons.Filled.PhotoLibrary, null); Text("  Choose photo")
                        }
                    }
                    Text("The photo is read on this phone and deleted straight away. Nothing is uploaded.", style = MaterialTheme.typography.bodySmall)
                    Text(if (script == null) "Or type or paste the text you see:" else "Can't take a photo? Type or paste the text instead:", style = MaterialTheme.typography.labelMedium)
                    androidx.compose.material3.OutlinedTextField(typed, { typed = it }, label = { Text("Text in ${LangData.name(active)}") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Button(enabled = typed.isNotBlank() && !working, onClick = {
                        val src = typed.trim()
                        scope.launch {
                            val english = runCatching { com.travelmate.app.lang.Translations.translate(ctx, src, active, "en").text }.getOrNull()
                            if (english == null) message = "Could not translate. Is the ${LangData.name(active)} pack downloaded?"
                            else { results = listOf(Found(src, english)) + results; message = ""; typed = "" }
                        }
                    }) { Text("Translate typed text") }
                }
                if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (results.isNotEmpty()) {
            item {
                Row {
                    TextButton(onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("translation", results.joinToString("\n\n") { it.english }))
                        message = "English text copied."
                    }) { Icon(Icons.Filled.ContentCopy, null); Text("  Copy all in English") }
                }
            }
            item {
                androidx.compose.material3.OutlinedTextField(place, { place = it.take(80) }, label = { Text("Place for notes (optional), e.g. Hotel Sol restaurant") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
            items(results) { r ->
                AppCard {
                    if (r.lines.size > 1) Text("Summary of the whole photo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(r.english, style = MaterialTheme.typography.titleMedium)
                    if (r.lines.size > 1) {
                        TextButton(onClick = { showLines = !showLines }) { Text(if (showLines) "Hide the original lines" else "Show the original line by line") }
                        if (showLines) r.lines.forEach { l ->
                            Text(l, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                        }
                    } else Text(r.original, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp))
                    val key = r.original + "\u0000" + r.english
                    TextButton(enabled = key !in savedKeys, onClick = {
                        val whenText = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date())
                        val (title, body) = com.travelmate.app.logic.ConvSummary.cameraNote(r.original, r.english, LangData.name(active), whenText, place)
                        com.travelmate.app.data.NotesStore(ctx).add(title, body, com.travelmate.app.data.NoteKind.CAMERA)
                        savedKeys = savedKeys + key
                    }) { Text(if (key in savedKeys) "Saved to Notes (Menu > Notes)" else "Save to Notes") }
                    if (homeCur != null) {
                        val conv = com.travelmate.app.logic.Prices.convertAll(r.original, localCur, homeCur, rateMap)
                            .ifEmpty { com.travelmate.app.logic.Prices.convertAll(r.english, localCur, homeCur, rateMap) }
                        conv.forEach {
                            Text("≈ ${com.travelmate.app.logic.CurrencyLogic.format(it.inHome, homeCur)} $homeCur  (${com.travelmate.app.logic.CurrencyLogic.format(it.original, localCur ?: "")} $localCur)",
                                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
