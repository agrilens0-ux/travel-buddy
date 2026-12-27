package com.travelmate.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.DocStore
import com.travelmate.app.data.DocumentItem
import com.travelmate.app.data.TripStore
import com.travelmate.app.logic.DocFields
import com.travelmate.app.logic.ExpiryLogic
import com.travelmate.app.logic.LinkKind
import com.travelmate.app.security.DocLock
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Copies a document number so it is flagged as sensitive (no preview in the keyboard or clipboard pop-up) and clears it after 30 seconds. */
private val clipHandler = Handler(Looper.getMainLooper())

private fun copySecret(ctx: Context, number: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Document number", number)
    clip.description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    cm.setPrimaryClip(clip)
    clipHandler.removeCallbacksAndMessages(null)      // a second copy gets its own full time, the first timer must not clear it early
    clipHandler.postDelayed({
        runCatching {
            if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    }, DocFields.CLIPBOARD_MS)
}

private sealed interface Viewing {
    data class Pages(val title: String, val pages: List<ImageBitmap>) : Viewing
    data class Failed(val title: String) : Viewing
}

@Composable
fun DocumentsScreen(db: AppDb, store: DocStore, decoy: Boolean = false) {
    val ctx = LocalContext.current
    val lock = remember { DocLock(ctx) }
    val canAuth = remember { DocLock.canAuthenticate(ctx) }
    var opened by remember { mutableStateOf(decoy || !DocLock.needsWallet(lock, canAuth)) }
    // coming back to the app after the unlock window has run out closes the wallet again (otherwise it stays open for as long as the app is alive)
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME && !decoy && opened && DocLock.needsWallet(lock, canAuth)) opened = false
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    if (opened) WalletBody(db, store, decoy, lock, canAuth) { opened = false }
    else LockedWallet { opened = true }
}

/** Shown instead of the wallet until you unlock it; nothing from the wallet is composed here. */
@Composable
private fun LockedWallet(onUnlocked: () -> Unit) {
    val ctx = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val ask = { DocLock.prompt(ctx, "Open your documents") { ok -> if (ok) onUnlocked() else denied = true } }
    LaunchedEffect(Unit) { ask() }
    Column(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        com.travelmate.app.ui.theme.ScreenHeader("Documents", "Locked", com.travelmate.app.ui.theme.PageIcons.Docs)
        AppCard(title = "Your wallet is locked") {
            HintText("Use your fingerprint, face or phone screen lock to open it. Nothing is sent anywhere.")
            if (denied) Text("Not unlocked. Try again.", color = MaterialTheme.colorScheme.error)
            Button(onClick = { ask() }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Unlock wallet") }
        }
    }
}

@Composable
private fun WalletBody(db: AppDb, store: DocStore, decoy: Boolean, lock: DocLock, canAuth: Boolean, onLockNow: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val docs by db.documents().all().collectAsState(initial = emptyList())
    val trash by db.documents().trashed().collectAsState(initial = emptyList())
    var showTrash by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    val today = rememberToday()
    val tripStore = remember(decoy) { TripStore(ctx, decoy) }
    var linkTick by remember { mutableIntStateOf(0) }
    val links = remember(linkTick, docs) { tripStore.links() }
    val trip = remember(linkTick) { tripStore.active(today) }
    var lockWallet by remember { mutableStateOf(lock.lockWallet) }
    var lockReveal by remember { mutableStateOf(lock.lockReveal) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            db.documents().trashedBefore(com.travelmate.app.logic.DocTrash.cutoff(System.currentTimeMillis())).forEach { store.delete(it.photoFile); db.documents().delete(it) }
        }
    }

    // ---- form state ----
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<DocumentItem?>(null) }
    var type by remember { mutableStateOf(DocFields.TYPES.first()) }
    var title by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var holder by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val extra: SnapshotStateMap<String, String> = remember { mutableStateMapOf() }
    var forThisTrip by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var errors by remember { mutableStateOf(listOf<String>()) }
    var viewing by remember { mutableStateOf<Viewing?>(null) }
    var scanMsg by remember { mutableStateOf("") }
    var copyMsg by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(setOf<Long>()) }
    var query by remember { mutableStateOf("") }
    var scopeAll by remember { mutableStateOf(trip == null) }
    var who by remember { mutableStateOf<String?>(null) }

    fun clearForm() {
        editing = null; title = ""; number = ""; holder = ""; expiry = ""; notes = ""; extra.clear(); photo = null; errors = emptyList(); scanMsg = ""
        forThisTrip = trip != null && !DocFields.defaultEveryTrip(type)
    }

    fun pickType(t: String) { type = t; if (editing == null) forThisTrip = trip != null && !DocFields.defaultEveryTrip(t) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) photo = uri }
    // Reads a booking confirmation or ticket from a photo or screenshot, on the phone, and fills in the form for you to check.
    val scan = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scanMsg = "Reading…"
            scope.launch {
                scanMsg = try {
                    val lines = withContext(Dispatchers.IO) { com.travelmate.app.ocr.Ocr.read(ctx, uri, com.travelmate.app.ocr.Ocr.Script.LATIN) }
                    val r = com.travelmate.app.logic.DocParser.parse(lines)
                    if (lines.isEmpty()) "No text found. Try a clearer image."
                    else {
                        r.type?.let { pickType(DocFields.normalType(it)) }
                        r.title?.let { title = it }
                        r.reference?.let { number = it }
                        r.dateIso?.let { when (type) { "Ticket" -> extra["depDate"] = it; "Hotel booking" -> extra["checkIn"] = it; else -> expiry = it } }
                        if (r.notes.isNotBlank()) notes = r.notes
                        photo = uri
                        showForm = true
                        "Filled in what I could read, on this phone. Check each field, then save."
                    }
                } catch (e: Exception) { "Could not read that picture. Type the details instead, or try a clearer photo." }
            }
        }
    }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // A picture shared from another app arrives here for you to name and confirm; nothing is saved until you tap Save.
    val incoming = SharedIn.pending
    LaunchedEffect(incoming) {
        if (incoming != null) { photo = incoming; showForm = true; scanMsg = "Received a picture from another app. Pick a type, name it, then tap Save document."; SharedIn.pending = null }
    }

    /** Runs [then] right away, or after a fingerprint / face / screen-lock check when "Ask before showing a number" is on. */
    fun guarded(then: () -> Unit) {
        if (!decoy && DocLock.needsReveal(lock, canAuth)) DocLock.prompt(ctx, "Show document number") { ok -> if (ok) then() } else then()
    }

    fun startEdit(d: DocumentItem) {
        guarded {
            val p = DocFields.decode(d.notes)
            editing = d; type = DocFields.normalType(d.type); title = d.title; number = d.number; holder = d.holder
            expiry = d.expiryDay?.let { ExpiryLogic.format(it) } ?: ""; notes = p.notes; extra.clear(); extra.putAll(p.fields)
            forThisTrip = links.tripOf(LinkKind.DOC, d.id) != null; photo = null; errors = emptyList(); scanMsg = ""; showForm = true
        }
    }

    viewing?.let { v ->
        AlertDialog(
            onDismissRequest = { viewing = null },
            confirmButton = { TextButton(onClick = { viewing = null }, modifier = Modifier.touchTarget()) { Text("Close") } },
            title = { Text(when (v) { is Viewing.Pages -> v.title; is Viewing.Failed -> v.title }) },
            text = {
                when (v) {
                    is Viewing.Failed -> Text("This file could not be opened.")
                    is Viewing.Pages -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                        v.pages.forEach { Image(bitmap = it, contentDescription = "Document page", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
        )
    }

    val inTripView = trip != null && !scopeAll
    val base = remember(docs, links, trip, scopeAll) { if (inTripView) DocFields.forTrip(trip, docs, links) else docs }
    val names = remember(docs, trip) { DocFields.travellerNames(docs, trip) }
    val shownDocs = remember(base, who, query) { DocFields.search(DocFields.byTraveller(base, who), query) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Documents", "Passport, visa, tickets and insurance, encrypted on this phone", com.travelmate.app.ui.theme.PageIcons.Docs)
        }

        if (docs.size > 3) item {
            OutlinedTextField(query, { query = it }, label = { Text("Search title, traveller, type or last digits") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        if (trip != null || names.isNotEmpty()) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                if (trip != null) {
                    item { FilterChip(selected = !scopeAll, onClick = { scopeAll = false }, label = { Text("This trip: ${trip.name}") }) }
                    item { FilterChip(selected = scopeAll, onClick = { scopeAll = true }, label = { Text("All documents") }) }
                }
                if (names.isNotEmpty()) {
                    item { FilterChip(selected = who == null, onClick = { who = null }, label = { Text("Everyone") }) }
                    items(names, key = { "w$it" }) { n -> FilterChip(selected = who.equals(n, true), onClick = { who = n }, label = { Text(n) }) }
                }
            }
        }

        // the passport against the trip dates (only dates, never a made-up rule)
        val tripPassports = if (trip != null) DocFields.forTrip(trip, docs, links).filter { it.type == "Passport" && it.expiryDay != null } else emptyList()
        if (trip != null && tripPassports.isNotEmpty()) item {
            AppCard(title = "Passport and this trip") {
                tripPassports.forEach { p ->
                    val c = DocFields.passportVsTrip(p.expiryDay, trip.startDay, trip.endDay)
                    val bad = c.level == DocFields.Level.EXPIRES_IN_TRIP || c.level == DocFields.Level.CHECK
                    Text(buildString { append(p.title); if (p.holder.isNotEmpty()) append(" (${p.holder})") }, style = MaterialTheme.typography.titleSmall)
                    Text(c.text, style = MaterialTheme.typography.bodyMedium, color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
                HintText("The app does not know each country's entry rules. Check the destination's own rule with its official source.")
            }
        }

        // a passport is saved but has no expiry date: say what is missing (the Ready page says the same)
        val noExpiry = if (trip != null) DocFields.forTrip(trip, docs, links).filter { it.type == "Passport" && it.expiryDay == null } else emptyList()
        if (noExpiry.isNotEmpty() && tripPassports.isEmpty()) item {
            AppCard(title = "Passport needs its expiry date") {
                Text("${noExpiry.first().title} is saved, but without an expiry date, so the app cannot tell whether it is valid for this trip.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { startEdit(noExpiry.first()) }, modifier = Modifier.touchTarget()) { Text("Add the date") }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.S), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { if (showForm) { showForm = false; clearForm() } else { clearForm(); showForm = true } }, modifier = Modifier.weight(1f).touchTarget()) {
                    Text(if (showForm) "Close form" else "Add a document")
                }
                OutlinedButton(onClick = { scan.launchExternal(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f).touchTarget()) { Text("Scan a ticket") }
            }
        }
        if (scanMsg.isNotEmpty() && !showForm) item { HintText(scanMsg) }

        if (showForm) item {
            val sp = DocFields.spec(type)
            AppCard(title = if (editing != null) "Edit document" else "Add document") {
                HintText("Photos are shrunk to save space. Reading a ticket happens on this phone; nothing is uploaded.")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    items(DocFields.SPECS, key = { it.type }) { s -> FilterChip(selected = type == s.type, onClick = { pickType(s.type) }, label = { Text(s.label) }) }
                }
                if (scanMsg.isNotEmpty()) Text(scanMsg, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(title, { title = it }, label = { Text("Name, e.g. India passport") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(holder, { holder = it }, label = { Text("Traveller (optional)") }, modifier = Modifier.fillMaxWidth())
                val suggest = names.filter { !it.equals(holder.trim(), true) }
                if (suggest.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    items(suggest, key = { "s$it" }) { n -> FilterChip(selected = false, onClick = { holder = n }, label = { Text(n) }) }
                }
                sp.numberLabel?.let { OutlinedTextField(number, { number = it }, label = { Text(it) }, modifier = Modifier.fillMaxWidth()) }
                sp.expiryLabel?.let {
                    OutlinedTextField(expiry, { expiry = it }, label = { Text("$it, year-month-day, e.g. 2029-03-15") }, modifier = Modifier.fillMaxWidth())
                    HintText("You get a reminder before it runs out. Leave it empty if there is no date.")
                }
                sp.fields.forEach { f ->
                    OutlinedTextField(extra[f.key].orEmpty(), { extra[f.key] = it },
                        label = { Text(if (f.hint.isNotEmpty() && f.kind != DocFields.Kind.TEXT) "${f.label}, e.g. ${f.hint}" else f.label) },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                if (trip != null) {
                    Text("Use it for", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                        FilterChip(selected = forThisTrip, onClick = { forThisTrip = true }, label = { Text("This trip: ${trip.name}") })
                        FilterChip(selected = !forThisTrip, onClick = { forThisTrip = false }, label = { Text("Every trip") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pick.launchExternal(arrayOf("image/*", "application/pdf")) }, modifier = Modifier.touchTarget()) {
                        Text(if (photo == null) "Attach photo or PDF" else "Change file")
                    }
                    if (photo != null) Text("File attached", style = MaterialTheme.typography.bodySmall)
                    else if (editing?.photoFile?.isNotEmpty() == true) Text("Keeps its saved file", style = MaterialTheme.typography.bodySmall)
                }
                errors.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(onClick = {
                    val problems = DocFields.validate(type, title, extra.toMap(), if (sp.expiryLabel == null) "" else expiry)
                    if (problems.isNotEmpty()) { errors = problems; return@Button }
                    errors = emptyList()
                    val picked = photo
                    val old = editing
                    scope.launch {
                        var file = old?.photoFile ?: ""
                        if (picked != null) {
                            var full = false
                            val made = withContext(Dispatchers.IO) {
                                (DocStore.readPdf(ctx, picked) ?: DocStore.compress(ctx, picked))?.let {
                                    try { store.save(it) } catch (e: java.io.IOException) { full = true; null }
                                }
                            }
                            if (full) { errors = listOf(com.travelmate.app.data.SafeFile.NO_SPACE_MESSAGE); return@launch }
                            if (made == null) { errors = listOf("That file could not be read (photos, or PDFs up to 8 MB)."); return@launch }
                            old?.photoFile?.let { if (it.isNotEmpty()) store.delete(it) }
                            file = made
                        }
                        val day = if (sp.expiryLabel == null || expiry.isBlank()) null else ExpiryLogic.parseDate(expiry)
                        val keep = extra.filterKeys { k -> sp.fields.any { it.key == k } }
                        val item = DocumentItem(
                            id = old?.id ?: 0, type = type, title = title.trim(), number = if (sp.numberLabel == null) "" else number.trim(),
                            holder = holder.trim(), expiryDay = day, notes = DocFields.encode(keep, notes.trim()), photoFile = file, deletedAt = null,
                        )
                        val id = if (old != null) { db.documents().update(item); old.id } else db.documents().insert(item)
                        if (forThisTrip && trip != null) tripStore.link(LinkKind.DOC, id, trip.id) else tripStore.unlink(LinkKind.DOC, id)
                        linkTick++
                        showForm = false; clearForm()
                        if (day != null && Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text(if (editing != null) "Save changes" else "Save document") }
            }
        }

        val visas = com.travelmate.app.logic.DocTrash.visas(shownDocs)
        if (visas.isNotEmpty()) item {
            AppCard(title = "Visa wallet") {
                visas.forEach { v ->
                    val st = ExpiryLogic.status(v.expiryDay, today)
                    val f = DocFields.fieldsOf(v)
                    Text("${v.title}${f["country"]?.let { " ($it)" } ?: ""}: ${ExpiryLogic.describe(v.expiryDay, today)}", style = MaterialTheme.typography.bodyMedium,
                        color = if (st == ExpiryLogic.Status.URGENT || st == ExpiryLogic.Status.EXPIRED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        item { com.travelmate.app.ui.theme.SectionTitle("Your documents (${shownDocs.size}${if (shownDocs.size != docs.size) " of ${docs.size}" else ""})") }
        if (copyMsg.isNotEmpty()) item { HintText(copyMsg) }
        if (shownDocs.isEmpty()) item {
            HintText(when {
                docs.isEmpty() -> "No documents yet. Tap Add a document to keep your passport, visa or tickets here."
                query.isNotBlank() -> "No document matches \"$query\"."
                else -> "No documents for this view. Tap \"All documents\" or \"Everyone\" to see the rest."
            })
        }

        items(shownDocs, key = { it.id }) { d ->
            val status = ExpiryLogic.status(d.expiryDay, today)
            val parsed = remember(d.notes) { DocFields.decode(d.notes) }
            val sp = DocFields.spec(d.type)
            val thisOnly = links.tripOf(LinkKind.DOC, d.id) != null
            val reveal = d.id in shown
            LaunchedEffect(reveal) { if (reveal) { delay(DocFields.REVEAL_MS); shown = shown - d.id } }
            AppCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${d.title}  (${DocFields.label(d.type)})", style = MaterialTheme.typography.titleSmall)
                        if (d.holder.isNotEmpty()) Text(d.holder, style = MaterialTheme.typography.bodySmall)
                        if (d.expiryDay != null) Text(
                            "${sp.expiryLabel?.substringBefore(" (") ?: "Expiry"}: ${ExpiryLogic.format(d.expiryDay)}  ·  ${ExpiryLogic.describe(d.expiryDay, today)}",
                            color = if (status == ExpiryLogic.Status.URGENT || status == ExpiryLogic.Status.EXPIRED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                        sp.fields.forEach { f -> parsed.fields[f.key]?.let { Text("${f.label}: $it", style = MaterialTheme.typography.bodySmall) } }
                        if (d.number.isNotEmpty()) Text("${sp.numberLabel?.removeSuffix(" (optional)") ?: "Number"}: ${if (reveal) d.number else DocFields.mask(d.number)}",
                            style = MaterialTheme.typography.bodyMedium)
                        if (parsed.notes.isNotEmpty()) Text(parsed.notes, style = MaterialTheme.typography.bodySmall)
                        Text(if (thisOnly) "For this trip only" else "For every trip", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (d.number.isNotEmpty()) {
                        TextButton(onClick = {
                            if (reveal) shown = shown - d.id else guarded { shown = shown + d.id }
                        }, modifier = Modifier.touchTarget()) { Text(if (reveal) "Hide" else "Show number") }
                        TextButton(onClick = {
                            guarded { copySecret(ctx, d.number); copyMsg = "Copied. The app clears the clipboard after 30 seconds; paste it soon and do not share it." }
                        }, modifier = Modifier.touchTarget()) { Text("Copy") }
                    }
                    if (d.photoFile.isNotEmpty()) TextButton(onClick = {
                        scope.launch {
                            val bytes = withContext(Dispatchers.IO) { store.load(d.photoFile) }
                            viewing = if (bytes == null) Viewing.Failed(d.title) else {
                                val pages: List<Bitmap> = withContext(Dispatchers.IO) {
                                    if (DocStore.isPdf(bytes)) DocStore.renderPdf(ctx, bytes)
                                    else listOfNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                                }
                                if (pages.isEmpty()) Viewing.Failed(d.title) else Viewing.Pages(d.title, pages.map { it.asImageBitmap() })
                            }
                        }
                    }, modifier = Modifier.touchTarget()) { Text("View file") }
                    TextButton(onClick = { startEdit(d) }, modifier = Modifier.touchTarget()) { Text("Edit") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (trip != null) TextButton(onClick = {
                        if (thisOnly) tripStore.unlink(LinkKind.DOC, d.id) else tripStore.link(LinkKind.DOC, d.id, trip.id)
                        linkTick++
                    }, modifier = Modifier.touchTarget()) { Text(if (thisOnly) "Use for every trip" else "Use for this trip only") }
                    TextButton(onClick = { scope.launch { db.documents().moveToTrash(d.id, System.currentTimeMillis()) } }, modifier = Modifier.touchTarget()) { Text("Move to trash") }
                }
            }
        }

        item { TextButton(onClick = { showOptions = !showOptions }, modifier = Modifier.touchTarget()) { Text(if (showOptions) "Hide options" else "Options: privacy and lock") } }
        if (showOptions) item {
            AppCard(title = "Privacy and lock") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Ask before opening the wallet", Modifier.weight(1f))
                    Switch(lockWallet, { lockWallet = it; lock.lockWallet = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Ask before showing, copying or editing a number", Modifier.weight(1f))
                    Switch(lockReveal, { lockReveal = it; lock.lockReveal = it })
                }
                HintText(
                    (if (canAuth) "Uses your fingerprint, face or phone screen lock." else "This phone has no fingerprint, face or screen lock set up, so the app cannot ask. Set one in phone Settings.") +
                        " Numbers show only the last 4 characters and hide again after ${DocFields.REVEAL_MS / 1000} seconds. Documents and numbers are never sent to any online service or AI; they are in your encrypted backup and stay available offline.",
                )
                TextButton(onClick = { DocLock.relock(); if (DocLock.needsWallet(lock, canAuth)) onLockNow() }, modifier = Modifier.touchTarget()) { Text("Lock the wallet now") }
            }
        }

        if (trash.isNotEmpty()) item {
            TextButton(onClick = { showTrash = !showTrash }, modifier = Modifier.touchTarget()) { Text(if (showTrash) "Hide trash" else "Trash (${trash.size})") }
        }
        if (showTrash) {
            item { HintText("Items are emptied ${com.travelmate.app.logic.DocTrash.KEEP_DAYS} days after deleting. Restore one to get it back.") }
            items(trash, key = { "t" + it.id }) { d ->
                AppCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${d.title}  (${DocFields.label(d.type)})", style = MaterialTheme.typography.titleSmall)
                            Text("${com.travelmate.app.logic.DocTrash.daysLeft(d.deletedAt ?: 0L, System.currentTimeMillis())} days left", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { scope.launch { db.documents().restore(d.id) } }, modifier = Modifier.touchTarget()) { Text("Restore") }
                        TextButton(onClick = { scope.launch { store.delete(d.photoFile); db.documents().delete(d); tripStore.unlink(LinkKind.DOC, d.id) } }, modifier = Modifier.touchTarget()) { Text("Delete for good") }
                    }
                }
            }
        }
    }
}
