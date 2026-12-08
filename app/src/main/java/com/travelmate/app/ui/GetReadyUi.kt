package com.travelmate.app.ui

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.travelmate.app.data.FreeUpStore
import com.travelmate.app.data.PackageStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.getready.GetReadyInputs
import com.travelmate.app.getready.GetReadyPlanner
import com.travelmate.app.getready.GetReadyState
import com.travelmate.app.getready.GetReadyWorker
import com.travelmate.app.getready.LangProgress
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.FreeUp
import com.travelmate.app.logic.GetReady
import com.travelmate.app.logic.OfflineLogic
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.speech.VoskModels
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale

private fun Modifier.bigButton() = this.fillMaxWidth().defaultMinSize(minHeight = 56.dp)

/**
 * "Get ready for this trip": ONE button, one progress view, one finished view. The work itself runs in [GetReadyWorker].
 * It is the middle of the "Ready to go?" page (one page: percent, this download part, the checklist), and the old Get ready entry points open that page.
 */
@Composable
fun GetReadyPanel(maps: MapOffline, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var inputs by remember { mutableStateOf<GetReadyInputs?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var wifiOnly by remember { mutableStateOf(OfflinePrefs.wifiOnly(ctx)) }
    var ticked by remember { mutableStateOf(setOf<String>()) }
    var note by remember { mutableStateOf("") }
    val ui by GetReadyState.ui.collectAsState()
    val infos by WorkManager.getInstance(ctx.applicationContext).getWorkInfosForUniqueWorkFlow(GetReadyWorker.UNIQUE).collectAsState(initial = emptyList())
    val queued = infos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }
    val running = ui?.running == true || infos.any { it.state == WorkInfo.State.RUNNING }

    LaunchedEffect(tick, running) { inputs = GetReadyPlanner.load(ctx, null, maps); loaded = true }
    val inp = inputs
    val haveSpeech = remember(tick, running) { VoskModels.installed(ctx) }

    Column(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        val u = ui
        when {
            !loaded -> Block { Text("Looking at what is on the phone…", style = MaterialTheme.typography.bodyMedium) }
            inp == null -> Block {
                AppCard(title = "No trip yet") {
                    Text("Start a trip with a country first. Then one button here saves the languages and maps for it.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { TripUi.startForm = true; onOpen("Trip", "Trips") }, modifier = Modifier.bigButton()) { Text("Start a trip") }
                }
            }
            running || queued -> Block { ProgressView(u, queued && !running, onCancel = { GetReadyWorker.cancel(ctx); note = "Stopped. What was downloaded is kept." }) }
            u != null && u.finished && u.tripId == inp.trip.id -> Block {
                FinishedView(u, onTryAgain = { GetReadyWorker.start(ctx, inp.trip.id, ticked, wifiOnly) }, onDone = { GetReadyState.ui.value = null; tick++ })
            }
            else -> {
                val missing = inp.missing(ticked, haveSpeech)
                Block {
                    if (!GetReady.needsWork(missing) && missing.none { it.kind == GetReady.Kind.SPEECH }) AppCard(title = "Ready") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                            Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Everything for ${inp.trip.name} is saved on this phone.", style = MaterialTheme.typography.titleSmall)
                        }
                        if (inp.hotel == null) Text("No hotel with a position is saved yet, so the street maps and the way back map are not included. Save your hotel in Maps, then come back here.", style = MaterialTheme.typography.bodyMedium)
                        if (inp.hotel == null) OutlinedButton(onClick = { onOpen("Explore", "Maps") }, modifier = Modifier.touchTarget()) { Text("Open Maps") }
                    } else AppCard(title = "What will be saved") {
                        missing.forEach { it ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) { Text(it.title, style = MaterialTheme.typography.titleSmall); Text(it.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Text("about " + OfflineLogic.size(it.estBytes), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Text(GetReady.sizeLine(missing) + ".", style = MaterialTheme.typography.titleSmall)
                        HintText("Sizes are estimates from real downloads. The exact size is shown when it finishes.")
                        if (inp.hotel == null) Text("No hotel with a position is saved yet, so street maps and the way back map are left out. Save your hotel in Maps first for those.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                if (inp.speechOffered.isNotEmpty() && inp.speechOffered.keys.any { it !in haveSpeech }) Block {
                    AppCard(title = "Optional") {
                        inp.speechOffered.filterKeys { it !in haveSpeech }.forEach { (code, bytes) ->
                            Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = code in ticked, onCheckedChange = { ticked = if (it) ticked + code else ticked - code })
                                Text("Also get the ${LangData.name(code)} speech pack (about ${OfflineLogic.size(bytes)})", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                Block {
                    Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M)) {
                        Column(Modifier.weight(1f)) {
                            Text("Wi-Fi only", style = MaterialTheme.typography.titleSmall)
                            Text("Never use mobile data for this", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = wifiOnly, onCheckedChange = { wifiOnly = it; OfflinePrefs.setWifiOnly(ctx, it) })
                    }
                }
                if (GetReady.needsWork(missing) || missing.any { it.kind == GetReady.Kind.SPEECH }) Block {
                    Button(modifier = Modifier.bigButton(), onClick = {
                        val why = GetReady.blocked(wifiOnly, Net.online(ctx), Net.unmetered(ctx), ctx.filesDir.usableSpace, GetReady.totalBytes(missing))
                        if (why != null) note = why else { note = ""; GetReadyState.ui.value = null; GetReadyWorker.start(ctx, inp.trip.id, ticked, wifiOnly) }
                    }) { Text("Get ready for this trip  (${OfflineLogic.size(GetReady.totalBytes(missing))})") }
                }
            }
        }
        if (note.isNotEmpty()) Block { Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
private inline fun Block(content: @Composable () -> Unit) = content()

@Composable
private fun ProgressView(u: com.travelmate.app.getready.GetReadyUi?, waiting: Boolean, onCancel: () -> Unit) {
    AppCard(title = if (waiting) "Waiting for Wi-Fi" else "Downloading") {
        if (u == null || waiting) {
            Text(if (waiting) "The download starts as soon as the phone is on Wi-Fi. You can leave the app." else "Starting…", style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            Text("Saved so far: ${u.percent}%", style = MaterialTheme.typography.titleSmall)
            LinearProgressIndicator(progress = { u.percent / 100f }, modifier = Modifier.fillMaxWidth())
            val packs = u.states.filter { it.item.kind == GetReady.Kind.LANGUAGE }
            u.states.forEach { r -> RowLine(r, packs) }
            HintText("You can turn the screen off or leave the app. It keeps going and tells you when it is done.")
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.touchTarget()) { Text("Cancel") }
    }
}

@Composable
private fun RowLine(r: GetReady.ItemState, packs: List<GetReady.ItemState>) {
    val detail = when (r.status) {
        GetReady.Status.DONE -> if (r.doneBytes > 0) "saved, ${OfflineLogic.size(r.doneBytes)}" else "saved"
        GetReady.Status.SKIPPED -> "already on the phone"
        GetReady.Status.FAILED -> r.reason
        GetReady.Status.WAITING -> if (r.reason.isNotBlank()) r.reason else "waiting"
        GetReady.Status.RUNNING -> when {
            r.item.map != null -> "${OfflineLogic.size(r.doneBytes)} of about ${OfflineLogic.size(r.item.estBytes)}"
            r.doneBytes > 0 && r.totalBytes > 0 -> "${OfflineLogic.size(r.doneBytes)} of ${OfflineLogic.size(r.totalBytes)}"
            r.doneBytes > 0 -> "downloading, ${OfflineLogic.size(r.doneBytes)} so far"
            else -> "downloading, pack ${packs.indexOf(r) + 1} of ${packs.size}"
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S), verticalAlignment = Alignment.Top) {
        Text(r.mark, style = MaterialTheme.typography.titleMedium, color = if (r.status == GetReady.Status.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(r.item.title, style = MaterialTheme.typography.bodyMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = if (r.status == GetReady.Status.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FinishedView(u: com.travelmate.app.getready.GetReadyUi, onTryAgain: () -> Unit, onDone: () -> Unit) {
    AppCard(title = if (u.allGood) "Ready" else "Almost ready") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            if (u.allGood) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            Text(u.message, style = MaterialTheme.typography.titleSmall)
        }
        val packs = u.states.filter { it.item.kind == GetReady.Kind.LANGUAGE }
        u.states.forEach { RowLine(it, packs) }
        val real = u.states.filter { it.item.map != null }.sumOf { it.doneBytes }
        if (real > 0) HintText("Maps took ${OfflineLogic.size(real)} on this phone.")
        if (!u.allGood) Button(onClick = onTryAgain, modifier = Modifier.bigButton()) { Text("Try again") }
        OutlinedButton(onClick = onDone, modifier = Modifier.touchTarget()) { Text("Done") }
    }
}

/**
 * One calm card for Home and the Trip tab: not ready, one button that opens Get ready (a progress line while it runs). When ready the Trip tab shows
 * a short "saved" line; Home shows nothing.
 */
@Composable
fun GetReadyCard(maps: MapOffline, onOpen: (String, String) -> Unit, showWhenReady: Boolean) {
    val ctx = LocalContext.current
    val ui by GetReadyState.ui.collectAsState()
    val haveSpeech = VoskModels.installed(ctx)
    val inp by produceState<GetReadyInputs?>(null, ui?.running, ui?.finished) { kotlinx.coroutines.delay(1200); value = GetReadyPlanner.load(ctx, null, maps) }
    val i = inp ?: return
    val missing = i.missing(emptySet(), haveSpeech)
    val needs = GetReady.needsWork(missing)
    val u = ui
    if (u != null && u.running) {
        AppCard(title = "Getting ${i.trip.name} ready") {
            Text("${u.percent}%", style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator(progress = { u.percent / 100f }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = { onOpen("Trip", "GetReady") }, modifier = Modifier.touchTarget()) { Text("See progress") }
        }
    } else if (needs) {
        AppCard(title = "Get ready for ${i.trip.name}") {
            Text("Save the language and maps for this trip so it works with no internet. About ${OfflineLogic.size(GetReady.totalBytes(missing))}.", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { onOpen("Trip", "GetReady") }, modifier = Modifier.bigButton()) { Text("Get ready for this trip") }
        }
    } else if (showWhenReady) {
        AppCard(title = "Ready for offline") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Text("Languages and maps for ${i.trip.name} are saved on this phone.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ---------------------------------------------------------------- free up storage after the trip

/** Reads the phone for the free-up rules (trips, what Get ready downloaded, home country, what is still on the phone). Off the main thread. */
object FreeUpLoader {
    fun networkSaysHome(ctx: Context, home: String): Boolean {
        if (home.isBlank()) return false
        val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        return tm?.networkCountryIso?.lowercase() == home.lowercase()
    }

    suspend fun plans(ctx: Context, maps: MapOffline, today: LocalDate = LocalDate.now()): List<FreeUp.Plan> = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val trips = TripStore(app).list()
        val packages = PackageStore(app).all()
        if (packages.isEmpty() || trips.isEmpty()) return@withContext emptyList()
        val home = TripState(app).homeCountry
        val langs = runCatching { LangManager(app).downloaded() }.getOrDefault(emptySet())
        val speech = VoskModels.installed(app)
        val areas = runCatching { withContext(Dispatchers.Main) { maps.list() } }.getOrDefault(emptyList()).associate { it.name to it.bytes }
        val perPack = OfflineLogic.share(LangProgress.bytes(app), langs.size)
        FreeUp.plans(
            packages, trips, today, home, networkSaysHome(app, home), setOf("en", Locale.getDefault().language),
            sizeOfLang = { perPack }, sizeOfSpeech = { VoskModels.sizeOnDisk(app, it) },
            langOnPhone = { it in langs }, speechOnPhone = { it in speech }, areaOnPhone = { it in areas },
        ).map { p -> p.copy(items = p.items.map { if (it.kind == FreeUp.Kind.MAP) it.copy(bytes = areas[it.key] ?: it.bytes) else it }) }
    }

    /** Deletes exactly the listed items (only downloaded packages), then forgets them in the record. The trip itself and all your own data stay. */
    suspend fun delete(ctx: Context, lang: LangManager, maps: MapOffline, plan: FreeUp.Plan): Long {
        val app = ctx.applicationContext
        var freed = 0L
        val areas = runCatching { withContext(Dispatchers.Main) { maps.list() } }.getOrDefault(emptyList()).associateBy { it.name }
        plan.items.forEach { it ->
            runCatching {
                when (it.kind) {
                    FreeUp.Kind.LANGUAGE -> lang.delete(it.key)
                    FreeUp.Kind.SPEECH -> withContext(Dispatchers.IO) { VoskModels.delete(app, it.key) }
                    FreeUp.Kind.MAP -> areas[it.key]?.let { a -> maps.delete(a) }
                    FreeUp.Kind.ROUTE -> Unit
                }
                freed += it.bytes
            }
        }
        withContext(Dispatchers.IO) {
            val store = PackageStore(app)
            store.get(plan.trip.id)?.let { p ->
                val gone = plan.items.map { it.key }.toSet()
                val left = p.copy(langs = p.langs.filter { it !in gone }, speech = p.speech.filter { it !in gone }, areas = p.areas.filter { it.name !in gone }, routeBytes = 0L)
                store.remove(p.tripId)
                if (left.langs.isNotEmpty() || left.speech.isNotEmpty() || left.areas.isNotEmpty()) store.record(left)
            }
        }
        return freed
    }
}

/**
 * The ONE calm card: "Welcome home. Free up N MB", what goes (with sizes), one Delete button (after a confirm) and one Later button.
 * Never automatic. [manual] = opened from the Offline Center: every past trip is listed and "Later" is not shown.
 */
@Composable
fun FreeUpCard(lang: LangManager, maps: MapOffline, manual: Boolean = false, onChanged: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val plans by produceState<List<FreeUp.Plan>?>(null, tick) { kotlinx.coroutines.delay(if (manual) 0L else 1500L); value = FreeUpLoader.plans(ctx, maps) }
    val store = remember { FreeUpStore(ctx) }
    var confirm by remember { mutableStateOf<FreeUp.Plan?>(null) }
    var msg by remember { mutableStateOf("") }
    val today = LocalDate.now().toEpochDay()
    val shown = (plans ?: emptyList()).filter { manual || FreeUp.due(store.state(it.trip.id), today) }
    val list = if (manual) shown else shown.take(1)
    if (list.isEmpty()) {
        if (manual) AppCard(title = "Delete the packages of past trips") { Text(if (msg.isNotBlank()) msg else if (plans == null) "Looking…" else "Nothing to free up. Only downloads made by Get ready for trips that are over are ever listed.", style = MaterialTheme.typography.bodyMedium) }
        return
    }
    list.forEach { p ->
        AppCard(title = if (manual) "${p.countryName} (${p.trip.name}): ${OfflineLogic.size(p.bytes)}" else FreeUp.title(p)) {
            Text(FreeUp.question(p), style = MaterialTheme.typography.bodyMedium)
            p.items.forEach { Text("• ${it.title}: ${OfflineLogic.size(it.bytes)}", style = MaterialTheme.typography.bodySmall) }
            if (p.kept.isNotEmpty()) HintText("Kept because you still need them: " + p.kept.joinToString("; ") + ".")
            HintText("Your trip, notes, expenses, documents and plan are not touched. You can download the packs again any time.")
            Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                Button(onClick = { confirm = p }, modifier = Modifier.touchTarget()) { Text("Delete") }
                if (!manual) OutlinedButton(onClick = { store.later(p.trip.id, today); tick++; onChanged() }, modifier = Modifier.touchTarget()) { Text("Later") }
            }
        }
    }
    if (msg.isNotBlank() && !manual) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    confirm?.let { p ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Delete the ${p.countryName} package?") },
            text = { Text("This removes ${p.items.size} downloaded ${if (p.items.size == 1) "item" else "items"} and frees about ${OfflineLogic.size(p.bytes)}. Your trip and your own data stay.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch { val freed = FreeUpLoader.delete(ctx, lang, maps, p); msg = "Freed about ${OfflineLogic.size(freed)}."; tick++; onChanged() }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Keep them") } },
        )
    }
}
