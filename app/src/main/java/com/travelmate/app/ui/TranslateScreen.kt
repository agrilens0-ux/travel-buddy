package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import kotlinx.coroutines.launch

@Composable
fun TranslateScreen(lang: LangManager) {
    val scope = rememberCoroutineScope()
    var country by remember { mutableStateOf<String?>(null) }
    var have by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(setOf<String>()) }
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    var mobileDataState by remember { mutableStateOf(!OfflinePrefs.wifiOnly(ctx0)) }
    val mobileData = mobileDataState
    val onlineNow by rememberOnline()
    var status by remember { mutableStateOf("") }
    var spaceUsed by remember { mutableStateOf<Map<com.travelmate.app.logic.StorageLogic.Bucket, Long>?>(null) }
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }   // the foreign language to translate with
    var outputLang by remember { mutableStateOf(LangData.BASE) }
    var outTrans by remember { mutableStateOf<com.travelmate.app.logic.Translation?>(null) }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    var tts by remember { mutableStateOf<android.speech.tts.TextToSpeech?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val t = android.speech.tts.TextToSpeech(ctx) { }
        tts = t
        onDispose { t.shutdown() }
    }
    fun speak(text: String, code: String) {
        val engine = tts ?: return
        val r = engine.setLanguage(java.util.Locale(code))
        if (r == android.speech.tts.TextToSpeech.LANG_MISSING_DATA || r == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED) {
            status = "No ${LangData.name(code)} voice on this phone. Install one in Settings > Text-to-speech."
        } else engine.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "tm")
    }

    suspend fun refresh() {
        country = lang.currentCountry()
        have = lang.downloaded()
    }
    LaunchedEffect(Unit) { runCatching { refresh() } }

    val suggested = LangData.suggest(country)
    val needed = remember(have) {
        val pp = ctx0.getSharedPreferences("tm_pairs", android.content.Context.MODE_PRIVATE)
        // a page that was never changed uses English to Hindi, so those defaults count too
        com.travelmate.app.logic.LangPick.neededCodes(listOf("speak", "talk", "chat").flatMap { k -> listOf(pp.getString("$k.from", "en").orEmpty(), pp.getString("$k.to", "hi").orEmpty()) }, have)
    }
    val toDownload = suggested.filter { it !in have && it !in needed }
    val unused = LangData.unused(have, country)
    val usable = (suggested + have).distinct().filter { it in have }
    val active = if (target in usable) target else usable.firstOrNull().orEmpty()

    // how much space the packs take, measured again whenever the list of packs changes
    androidx.compose.runtime.LaunchedEffect(have) {
        spaceUsed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val out = mutableMapOf<com.travelmate.app.logic.StorageLogic.Bucket, Long>()
            listOf(ctx.filesDir, ctx.noBackupFilesDir, ctx.cacheDir, ctx.getDatabasePath("x").parentFile).forEach { root ->
                root?.walkTopDown()?.filter { it.isFile }?.forEach { f -> out.merge(com.travelmate.app.logic.StorageLogic.classify(f.absolutePath), f.length(), Long::plus) }
            }
            out
        }
    }
    val jobs = remember { mutableMapOf<String, kotlinx.coroutines.Job>() }
    var progress by remember { mutableStateOf(mapOf<String, Int>()) }          // language -> percent while it downloads
    fun run(code: String, job: suspend () -> Unit, done: String) {
        busy = busy + code
        jobs[code] = scope.launch {
            // the downloader reports no bytes, so the growth of the pack files on disk gives the percent (same watcher as Get ready)
            val watcher = launch(kotlinx.coroutines.Dispatchers.IO) {
                val before = com.travelmate.app.getready.LangProgress.bytes(ctx)
                while (true) {
                    kotlinx.coroutines.delay(1000)
                    val (sb, st) = com.travelmate.app.getready.LangProgress.system(ctx)
                    val grown = maxOf(sb, (com.travelmate.app.getready.LangProgress.bytes(ctx) - before).coerceAtLeast(0L))
                    com.travelmate.app.logic.PackProgress.percent(grown, st)?.let { p -> progress = progress + (code to p) }
                }
            }
            status = try { job(); refresh(); done }
            catch (e: kotlinx.coroutines.CancellationException) { "Download cancelled." }
            catch (e: Exception) { "Could not download. " + com.travelmate.app.logic.Friendly.why(e, "the download") }
            watcher.cancel(); progress = progress - code
            busy = busy - code; jobs.remove(code)
        }
    }
    /** One button for a language: Download, or Cancel while it is downloading (a stalled download can be stopped and retried). */
    fun toggle(code: String) { if (code in busy) jobs[code]?.cancel() else run(code, { lang.download(code, mobileData) }, "${LangData.name(code)} downloaded") }

    var listeningOpen by remember { mutableStateOf(false) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader(
                "Language packs",
                if (country == null) "Country not detected" else "You appear to be in ${LangData.countryName(country!!)}",
                com.travelmate.app.ui.theme.PageIcons.Languages,
            )
        }
        // 1. what is on this phone (with a Delete), so the page starts with what you already have
        val installedRows = com.travelmate.app.logic.LangPackLayout.installedRows(have, unused) { LangData.name(it) }
        if (installedRows.isNotEmpty()) item {
            com.travelmate.app.ui.theme.AppCard(title = "On this phone") {
                installedRows.forEach { r ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${LangData.name(r.code)}  (about 30 MB)")
                            if (r.note.isNotEmpty()) Text(r.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(enabled = r.code !in busy, onClick = { run(r.code, { lang.delete(r.code) }, "${LangData.name(r.code)} deleted") }) { Text("Delete") }
                    }
                }
            }
        }
        item {
          com.travelmate.app.ui.theme.AppCard(title = "Downloads") {
            LabeledCheck(mobileData, { mobileDataState = it; OfflinePrefs.setWifiOnly(ctx, !it) }, "Allow mobile data for downloads")
            spaceUsed?.let { u ->
                val packBytes = u[com.travelmate.app.logic.StorageLogic.Bucket.TRANSLATION] ?: 0L
                val speechBytes = u[com.travelmate.app.logic.StorageLogic.Bucket.SPEECH] ?: 0L
                Text("On this phone: ${have.size} language pack${if (have.size == 1) "" else "s"} ${if (have.size == 1) "uses" else "use"} ${com.travelmate.app.logic.StorageLogic.mb(packBytes)}, " +
                    "offline speech uses ${com.travelmate.app.logic.StorageLogic.mb(speechBytes)}. Delete the ones you do not need below to free space.",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (!onlineNow) Text("No internet right now, so downloads will not start. Languages already on this phone keep working. Connect to Wi-Fi to get more.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            else if (!mobileData && !Net.unmetered(ctx)) Text("This phone is not on an unmetered Wi-Fi right now, so downloads will not start. Connect to Wi-Fi or tick the box above.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            if (busy.isNotEmpty()) Text("Downloading can take a few minutes on a slow connection. You can leave this screen; tap a button to cancel.", style = MaterialTheme.typography.bodySmall)
            if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
          }
        }

        // the languages the Speak, Talk and Type pairs need, first: "Download Hindi" on those pages must land on a page that offers Hindi
        if (needed.isNotEmpty()) item {
            com.travelmate.app.ui.theme.AppCard(title = "Needed for Speak, Talk and Type") {
                needed.forEach { code ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${LangData.name(code)}  (about 30 MB)")
                        Button(onClick = { toggle(code) }) { Text(if (code in busy) com.travelmate.app.logic.PackProgress.label(LangData.name(code), progress[code], onlineNow) else "Download") }
                    }
                }
            }
        }

        if (toDownload.isNotEmpty()) item {
            com.travelmate.app.ui.theme.AppCard(title = "Suggested for this country") {
                toDownload.forEach { code ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("${LangData.name(code)}  (about 30 MB)")
                        Button(onClick = { toggle(code) }) { Text(if (code in busy) com.travelmate.app.logic.PackProgress.label(LangData.name(code), progress[code], onlineNow) else "Download") }
                    }
                }
            }
        } else if (suggested.isEmpty() && country != null) item {
            com.travelmate.app.ui.theme.AppCard(title = "Suggested for this country") { Text("English is widely used here, so no language pack is suggested.", style = MaterialTheme.typography.bodyMedium) }
        }

        // Prepare a trip: pick any language now, e.g. Vietnamese while you are still at home on Wi-Fi.
        item {
            var query by remember { mutableStateOf("") }
            val popular = listOf("vi", "th", "ja", "ko", "zh", "es", "fr", "de", "it", "hi", "ar", "id", "pt", "tr")
            val all = remember { lang.allLanguages() }
            val matches = (if (query.isBlank()) popular.filter { it in all } else all.filter { LangData.name(it).contains(query.trim(), ignoreCase = true) })
                .filter { it !in have && it !in needed }.take(8)
          com.travelmate.app.ui.theme.AppCard(title = "Prepare another language") {
            com.travelmate.app.ui.theme.HintText("Going somewhere new? Download its language now while you are on Wi-Fi.")
            OutlinedTextField(query, { query = it }, label = { Text("Search, e.g. Vietnamese") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (matches.isEmpty()) Text("No other language matches.", style = MaterialTheme.typography.bodySmall)
            matches.forEach { code ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${LangData.name(code)}  (about 30 MB)")
                    Button(onClick = { toggle(code) }) { Text(if (code in busy) com.travelmate.app.logic.PackProgress.label(LangData.name(code), progress[code], onlineNow) else "Download") }
                }
            }
          }
        }

        // 4. listening cards (offline speech, clearer listening) fold away: nothing removed, one tap opens them
        item {
            com.travelmate.app.ui.theme.AppCard(title = "Listening") {
                Row(Modifier.fillMaxWidth().then(Modifier.clickable { listeningOpen = !listeningOpen }), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Offline speech and clearer listening", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Icon(if (listeningOpen) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight, if (listeningOpen) "Hide" else "Show")
                }
            }
        }
        if (listeningOpen) {
        // Offline speech: so listening works with no internet and without Google's own offline pack.
        item {
            var speechHave by remember { mutableStateOf(com.travelmate.app.speech.VoskModels.installed(ctx)) }
            var speechBusy by remember { mutableStateOf(setOf<String>()) }
            val downloads: Map<String, Int> by com.travelmate.app.speech.VoskModels.progress.collectAsState()
            val codes = (have + suggested.toSet()).filter { it in have }.sorted()
          com.travelmate.app.ui.theme.AppCard(title = "Offline speech (listening with no internet)") {
            com.travelmate.app.ui.theme.HintText("Download once, then Speak and Talk can listen anywhere. It runs entirely on this phone. Without it, the phone's own speech service is used, which may need internet.")
            if (codes.isEmpty()) Text("Download a language pack first, then its speech model appears here.", style = MaterialTheme.typography.bodySmall)
            codes.forEach { code ->
                val e = com.travelmate.app.speech.VoskModels.entry(code)
                val installed = code in speechHave
                val pct: Int? = downloads[code]
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(LangData.name(code))
                        Text(
                            when {
                                e == null -> "No offline model for this language. Uses the phone's speech service."
                                installed -> "Ready, works offline · ${com.travelmate.app.speech.VoskModels.sizeOnDisk(ctx, code) / 1048576} MB on phone"
                                pct != null -> if (pct == -1) "Unpacking…" else "Downloading $pct%"
                                else -> "Download ${e.zipMb} MB · about ${e.onPhoneMb} MB on phone"
                            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (e != null) {
                        if (installed) TextButton(onClick = { com.travelmate.app.speech.VoskModels.delete(ctx, code); speechHave = com.travelmate.app.speech.VoskModels.installed(ctx); status = "${LangData.name(code)} speech model deleted." }) { Text("Delete") }
                        else Button(enabled = code !in speechBusy, onClick = {
                            speechBusy = speechBusy + code
                            scope.launch {
                                status = try { com.travelmate.app.speech.VoskModels.download(ctx, code, onlyUnmetered = !mobileData); "${LangData.name(code)} offline speech is ready." }
                                catch (ex: com.travelmate.app.speech.SpeechException) { ex.message ?: "Download failed." }
                                speechHave = com.travelmate.app.speech.VoskModels.installed(ctx); speechBusy = speechBusy - code
                            }
                        }) { Text(if (code in speechBusy) "…" else "Get") }
                    }
                }
            }
            ListeningQuality()
          }
        }

        // Optional high accuracy listening (Whisper): a separate download, off by default
        item { WhisperSettings(mobileData) { status = it } }
        }

        item {
          com.travelmate.app.ui.theme.AppCard(title = "Translate") {
            if (usable.isEmpty()) {
                Text("Download a language pack above to start translating. It then works with no internet.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    usable.forEach { code ->
                        TextButton(onClick = { target = code }) {
                            Text(if (code == active) "● ${LangData.name(code)}" else LangData.name(code))
                        }
                    }
                }
                OutlinedTextField(input, { input = it }, label = { Text("Type text") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            outputLang = LangData.BASE
                            output = runCatching { com.travelmate.app.lang.Translations.translate(ctx, input, active, LangData.BASE).also { outTrans = it }.text }
                                .getOrElse { outTrans = null; "Failed: ${it.message}" }
                        }
                    }) { Text("${LangData.name(active)} → English") }
                    Button(onClick = {
                        scope.launch {
                            outputLang = active
                            output = runCatching { com.travelmate.app.lang.Translations.translate(ctx, input, LangData.BASE, active).also { outTrans = it }.text }
                                .getOrElse { outTrans = null; "Failed: ${it.message}" }
                        }
                    }) { Text("English → ${LangData.name(active)}") }
                }
                if (output.isNotEmpty()) {
                    Text(output, style = MaterialTheme.typography.titleMedium)
                    outTrans?.romanized?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    TranslationBadge(outTrans)
                    TextButton(onClick = { speak(output, outputLang) }) { Text("Speak it") }
                    OpenInGoogleTranslate(input, if (outputLang == LangData.BASE) active else LangData.BASE, outputLang) { status = it }
                }
            }
          }
        }
    }
}
