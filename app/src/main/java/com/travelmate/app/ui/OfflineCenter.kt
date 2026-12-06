package com.travelmate.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.TripReadyStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.OfflineLogic
import com.travelmate.app.logic.OfflineLogic.Kind
import com.travelmate.app.logic.StorageLogic
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.maps.SavedArea
import com.travelmate.app.nearby.AreaPlaces
import com.travelmate.app.nearby.AreaPlacesStore
import com.travelmate.app.speech.VoskModels
import com.travelmate.app.speech.WhisperModels
import com.travelmate.app.speech.WhisperNative
import com.travelmate.app.speech.WhisperPrefs
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The one "Wi-Fi only" choice for every download started from the Offline Center. On by default; travels in the encrypted backup. */
object OfflinePrefs {
    const val FILE = "tm_offline"
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun wifiOnly(ctx: Context): Boolean = p(ctx).getBoolean("wifi_only", true)
    fun setWifiOnly(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("wifi_only", on).apply() }
}

/** What the Offline Center read from the phone: the items with their real sizes, plus what it needs to delete or suggest. */
private class OfflineSnapshot(
    val items: List<OfflineLogic.Item>,
    val areas: Map<String, SavedArea>,
    val languages: Set<String>,
    val placeRows: Int,
    val pinRows: Int,
    val freeBytes: Long,
)

private fun dirBytes(f: File): Long = if (!f.exists()) 0L else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

private suspend fun readSnapshot(ctx: Context, db: AppDb, lang: LangManager, maps: MapOffline): OfflineSnapshot {
    val items = mutableListOf<OfflineLogic.Item>()
    val areas = runCatching { maps.list() }.getOrDefault(emptyList())
    val areaMap = LinkedHashMap<String, SavedArea>()
    areas.forEachIndexed { i, a ->
        val key = "$i:${a.name}"; areaMap[key] = a
        val state = if (a.complete) "Saved" else "Not finished (${a.percent}%)"
        items += OfflineLogic.Item(Kind.MAP, key, a.name, "$state${if (a.country.isNotBlank()) " · ${LangData.countryName(a.country)}" else ""}", a.bytes)
    }
    val langs = runCatching { lang.downloaded() }.getOrDefault(emptySet())
    return withContext(Dispatchers.IO) {
        // ML Kit does not say how big each language is, so the pack folders are measured together and shared out ("about")
        var packBytes = 0L
        listOf(ctx.filesDir, ctx.noBackupFilesDir).forEach { root ->
            root.walkTopDown().filter { it.isFile }.forEach { f -> if (StorageLogic.classify(f.absolutePath) == StorageLogic.Bucket.TRANSLATION) packBytes += f.length() }
        }
        val each = OfflineLogic.share(packBytes, langs.size)
        langs.sorted().forEach { code -> items += OfflineLogic.Item(Kind.LANGUAGE, code, LangData.name(code), "About ${OfflineLogic.size(each)} (shared with English)", each) }

        VoskModels.installed(ctx).sorted().forEach { code ->
            items += OfflineLogic.Item(Kind.SPEECH, code, LangData.name(code), "Offline speech", VoskModels.sizeOnDisk(ctx, code))
        }

        val engineBytes = dirBytes(File(ctx.filesDir, "whisper-engine"))
        if (engineBytes > 0) items += OfflineLogic.Item(Kind.WHISPER_ENGINE, "engine", "Clearer listening engine", "Runs the models below", engineBytes)
        WhisperModels.catalog.filter { WhisperModels.filesPresent(ctx, it.id) }.forEach { e ->
            items += OfflineLogic.Item(Kind.WHISPER_MODEL, e.id, "${e.label} model", "Speech model", WhisperModels.sizeOnDisk(ctx, e.id))
        }

        val store = AreaPlacesStore(ctx)
        store.all().forEach { s ->
            val bytes = File(File(ctx.filesDir, "area_places"), AreaPlaces.fileName(s.name)).length()
            items += OfflineLogic.Item(Kind.PLACES, s.name, s.name, "${s.places.size} places saved for this area", bytes)
        }
        val tripBytes = dirBytes(File(ctx.filesDir, "trips"))
        if (tripBytes > 0) items += OfflineLogic.Item(Kind.TRIP_FILES, "trips", "Imported trip files", "Manage them in Trip, My trips", tripBytes, deletable = false)
        val logoBytes = dirBytes(File(ctx.filesDir, "pickup"))
        if (logoBytes > 0) items += OfflineLogic.Item(Kind.LOGOS, "logos", "Pickup card logos", "Pictures on your pickup cards", logoBytes)

        val places = runCatching { db.places().count() }.getOrDefault(0)
        val pins = runCatching { db.pins().all().first().size }.getOrDefault(0)
        OfflineSnapshot(items.sortedBy { OfflineLogic.order(it.kind) }, areaMap, langs, places, pins, ctx.filesDir.usableSpace)
    }
}

private val groupTitles = listOf(
    Kind.MAP to "Offline maps", Kind.LANGUAGE to "Language packs", Kind.SPEECH to "Offline speech models",
    Kind.WHISPER_MODEL to "Clearer listening", Kind.PLACES to "Saved places lists", Kind.TRIP_FILES to "Trip files and logos",
)

@Composable
fun OfflineCenterScreen(db: AppDb, lang: LangManager, maps: MapOffline, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf<OfflineSnapshot?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var wifiOnly by remember { mutableStateOf(OfflinePrefs.wifiOnly(ctx)) }
    var status by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<OfflineLogic.Item?>(null) }
    var busy by remember { mutableStateOf(setOf<String>()) }
    val jobs = remember { mutableMapOf<String, Job>() }
    val whisperProgress: Map<String, Int> by WhisperModels.progress.collectAsState()
    val trip = remember(tick) { TripStore(ctx).active() }

    LaunchedEffect(tick) { snap = runCatching { readSnapshot(ctx, db, lang, maps) }.getOrNull() ?: snap }

    fun start(key: String, doing: String, done: String, job: suspend () -> Unit) {
        val why = OfflineLogic.blockedReason(wifiOnly, Net.online(ctx), Net.unmetered(ctx))
        if (why != null) { status = why; return }
        busy = busy + key; status = doing
        jobs[key] = scope.launch {
            status = try { job(); done } catch (e: CancellationException) { "Download cancelled." } catch (e: Exception) { "Could not download. " + com.travelmate.app.logic.Friendly.why(e, "the download") }
            busy = busy - key; jobs.remove(key); tick++
        }
    }

    fun delete(item: OfflineLogic.Item) {
        scope.launch {
            status = try {
                when (item.kind) {
                    Kind.MAP -> snap?.areas?.get(item.key)?.let { maps.delete(it) }
                    Kind.LANGUAGE -> lang.delete(item.key)
                    Kind.SPEECH -> withContext(Dispatchers.IO) { VoskModels.delete(ctx, item.key) }
                    Kind.WHISPER_MODEL -> withContext(Dispatchers.IO) { WhisperModels.delete(ctx, item.key) }
                    Kind.WHISPER_ENGINE -> withContext(Dispatchers.IO) { WhisperNative.delete(ctx) }
                    Kind.PLACES -> withContext(Dispatchers.IO) { AreaPlacesStore(ctx).delete(item.key) }
                    Kind.LOGOS -> withContext(Dispatchers.IO) { TripReadyStore.deleteLogos(ctx) }
                    Kind.TRIP_FILES -> Unit
                }
                "Deleted ${item.title}. ${OfflineLogic.size(item.bytes)} freed."
            } catch (e: Exception) { "Could not delete: ${e.message}" }
            tick++
        }
    }

    fun download(s: OfflineLogic.Suggestion) {
        when (s.action) {
            OfflineLogic.Action.OPEN_MAPS -> onOpen("Explore", "Maps")
            OfflineLogic.Action.DOWNLOAD_LANGUAGE -> start(s.id, "Downloading ${LangData.name(s.code)}…", "${LangData.name(s.code)} is ready offline.") { lang.download(s.code, !wifiOnly) }
            OfflineLogic.Action.DOWNLOAD_WHISPER -> start(s.id, "Downloading clearer listening…", "Clearer listening is downloaded. Turn it on in All settings, Listening.") {
                WhisperModels.download(ctx, s.code, onlyUnmetered = wifiOnly)
                if (WhisperModels.installed(ctx).size == 1) WhisperPrefs.setModel(ctx, s.code)
            }
        }
    }

    val s = snap
    val used = s?.let { OfflineLogic.total(it.items) } ?: 0L
    val free = s?.freeBytes ?: ctx.filesDir.usableSpace

    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item { ScreenHeader("Offline Center", "What is saved on this phone, and what to get before you travel", com.travelmate.app.ui.theme.PageIcons.Languages) }

        item {
            AppCard(title = "Storage") {
                if (s == null) Text("Measuring…", style = MaterialTheme.typography.bodyMedium)
                else {
                    Text(OfflineLogic.summary(used, free), style = MaterialTheme.typography.titleSmall)
                    LinearProgressIndicator(progress = { OfflineLogic.usedFraction(used, free) }, modifier = Modifier.fillMaxWidth())
                    HintText("Sizes are read from the phone's storage. Your trips, documents and expenses are not counted here.")
                }
                Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M)) {
                    Column(Modifier.weight(1f)) {
                        Text("Wi-Fi only", style = MaterialTheme.typography.titleSmall)
                        Text("Download only on Wi-Fi, never on mobile data", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = wifiOnly, onCheckedChange = { wifiOnly = it; OfflinePrefs.setWifiOnly(ctx, it) })
                }
                if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        item {
            val suggestions = if (s == null || trip == null || trip.country.isBlank()) emptyList() else OfflineLogic.suggestions(
                trip.country, s.languages, s.areas.values.map { it.country }, WhisperModels.installed(ctx).isNotEmpty(),
                WhisperNative.lib()?.let { WhisperNative.downloadMb(it) + (WhisperModels.entry("base")?.mb ?: 0) } ?: 0,
            )
            AppCard(title = "Suggested for my trip") {
                when {
                    trip == null || trip.country.isBlank() -> HintText("Add a trip with a country (Trip tab, My trips) and I will suggest what to download. Nothing downloads by itself.")
                    s == null -> Text("Looking…", style = MaterialTheme.typography.bodyMedium)
                    suggestions.isEmpty() -> Text("You are ready for ${trip.name}. Nothing more to suggest.", style = MaterialTheme.typography.bodyMedium)
                    else -> {
                        HintText("For ${trip.name}. These are only suggestions: a download starts when you tap its button.")
                        suggestions.forEachIndexed { i, sg ->
                            val running = sg.id in busy
                            val pct = whisperProgress[sg.code]
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                                Text("${sg.title}  (about ${sg.approxMb} MB)", style = MaterialTheme.typography.titleSmall)
                                Text(sg.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val label = when {
                                    running && pct != null && sg.action == OfflineLogic.Action.DOWNLOAD_WHISPER -> "Downloading ${pct.coerceAtLeast(0)}%. Tap to cancel"
                                    running -> "Downloading… tap to cancel"
                                    sg.action == OfflineLogic.Action.OPEN_MAPS -> "Open Maps"
                                    else -> "Download"
                                }
                                val click: () -> Unit = { if (running) { jobs[sg.id]?.cancel() } else download(sg) }
                                if (i == 0) Button(onClick = click, modifier = Modifier.touchTarget()) { Text(label) }
                                else OutlinedButton(onClick = click, modifier = Modifier.touchTarget()) { Text(label) }
                            }
                        }
                    }
                }
            }
        }

        item { OutlinedButton(onClick = { onOpen("Trip", "GetReady") }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Get ready for this trip (one button)") } }
        item { FreeUpCard(lang, maps, manual = true, onChanged = { tick++ }) }

        groupTitles.forEach { (kind, title) ->
            val rows = s?.items?.filter { it.kind == kind || (kind == Kind.WHISPER_MODEL && it.kind == Kind.WHISPER_ENGINE) || (kind == Kind.TRIP_FILES && it.kind == Kind.LOGOS) }.orEmpty()
            item(key = "grp-$title") {
                AppCard(title = if (rows.isEmpty()) title else "$title  ·  ${OfflineLogic.size(OfflineLogic.total(rows))}") {
                    if (s != null && rows.isEmpty()) Text("Nothing saved yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    rows.forEach { it -> ItemRow(it) { confirm = it } }
                    if (kind == Kind.PLACES && s != null) Text("Nearby places kept for offline use: ${s.placeRows}. Saved pins: ${s.pinRows} (yours, never deleted here).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when (kind) {
                        Kind.MAP -> OutlinedButton(onClick = { onOpen("Explore", "Maps") }, modifier = Modifier.touchTarget()) { Text("Save another area in Maps") }
                        Kind.LANGUAGE, Kind.SPEECH -> OutlinedButton(onClick = { onOpen("More", "Languages") }, modifier = Modifier.touchTarget()) { Text(if (kind == Kind.LANGUAGE) "Get more languages" else "Get speech models") }
                        Kind.WHISPER_MODEL -> WhisperModels.catalog.filter { e -> rows.none { it.key == e.id } }.forEach { e ->
                            val running = e.id in busy; val pct = whisperProgress[e.id]
                            OutlinedButton(onClick = {
                                if (running) jobs[e.id]?.cancel()
                                else start(e.id, "Downloading ${e.label}…", "${e.label} model is ready.") { WhisperModels.download(ctx, e.id, onlyUnmetered = wifiOnly) }
                            }, modifier = Modifier.touchTarget()) { Text(if (running) "Downloading ${(pct ?: 0).coerceAtLeast(0)}%. Tap to cancel" else "Download ${e.label} (${e.mb} MB)") }
                        }
                        else -> {}
                    }
                }
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }

    confirm?.let { item ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Delete ${item.title}?") },
            text = { Text(OfflineLogic.deleteWarning(item.kind, item.title) + "\n\nThis frees ${OfflineLogic.size(item.bytes)}.") },
            confirmButton = { TextButton(onClick = { val i = item; confirm = null; delete(i) }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Keep it") } },
        )
    }
}

@Composable
private fun ItemRow(item: OfflineLogic.Item, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall)
            Text("${OfflineLogic.size(item.bytes)} · ${item.detail}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (item.deletable) TextButton(onClick = onDelete, modifier = Modifier.touchTarget()) { Text("Delete", color = MaterialTheme.colorScheme.error) }
    }
}
