package com.travelmate.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.travelmate.app.data.Pin
import com.travelmate.app.data.TripActions
import com.travelmate.app.data.TripStore
import com.travelmate.app.logic.ShareField
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripExport
import com.travelmate.app.logic.TripMath
import com.travelmate.app.logic.TripPurpose
import com.travelmate.app.logic.TripSection
import com.travelmate.app.logic.TripSource
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.TripImporter
import com.travelmate.app.data.TripFileStore
import com.travelmate.app.data.TripEntry
import com.travelmate.app.logic.TripFile
import com.travelmate.app.logic.TripImportResult
import com.travelmate.app.logic.TripCheck
import com.travelmate.app.logic.SharedContact
import com.travelmate.app.logic.SharedItem
import com.travelmate.app.logic.SharedKind
import com.travelmate.app.logic.SharedTrip
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Reads text that arrived from outside the app (a shared trip file, or a message with the trip in it).
 * MainActivity calls this when the app is opened with a shared trip file or link,
 * then calls importTripText(...) or TripImporter.import(ctx, db, trip).
 * Never throws.
 */
fun handleIncomingTripText(text: String): TripImportResult = TripFile.readFromText(text)

/** Reads [text] and imports it everywhere (Plan, hotel place, contacts). Returns a plain-English message to show. */
suspend fun importTripText(ctx: Context, db: AppDb, text: String): String {
    return when (val r = handleIncomingTripText(text)) {
        is TripCheck.Valid -> try {
            withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
                val counts = TripImporter.import(ctx, db, r.trip)
                // the imported trip becomes a Trip too (same id when it is imported again), so it can be made active
                TripFileStore(ctx).get(r.trip.id)?.let { runCatching { TripActions.adopt(ctx, TripStore(ctx), it) } }
                counts
            }.sentence()
        } catch (e: Exception) { "Sorry, the trip could not be saved. Please try again." }
        else -> r.message
    }
}

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
private val fullFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

private fun iconFor(k: SharedKind): ImageVector = when (k) {
    SharedKind.FLIGHT -> Icons.Filled.Flight
    SharedKind.STAY -> Icons.Filled.Hotel
    SharedKind.TRANSFER -> Icons.Filled.LocalTaxi
    SharedKind.DINING -> Icons.Filled.Restaurant
    SharedKind.ACTIVITY -> Icons.Filled.Explore
    SharedKind.NOTE -> Icons.Filled.StickyNote2
}

private fun copyText(ctx: Context, label: String, text: String) {
    runCatching {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(ctx, "Copied: $text", Toast.LENGTH_SHORT).show()
    }
}

private fun openIntent(ctx: Context, intent: Intent, fail: String) {
    try { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (e: Exception) { Toast.makeText(ctx, fail, Toast.LENGTH_LONG).show() }
}
private fun dial(ctx: Context, phone: String) = openIntent(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone.trim()))), "No phone app found.")
private fun whatsApp(ctx: Context, phone: String) =
    openIntent(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + TripFile.whatsAppDigits(phone))), "WhatsApp could not be opened.")
private fun directions(ctx: Context, lat: Double, lon: Double, label: String) =
    openIntent(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(TripFile.geoUri(lat, lon, label))), "No maps app found.")

internal fun readTextFrom(ctx: Context, uri: Uri): String? = try {
    ctx.contentResolver.openInputStream(uri)?.use { s ->
        val bytes = s.readNBytesCapped(TripFile.MAX_PACKAGE_CHARS * 2)
        String(bytes, Charsets.UTF_8)
    }
} catch (e: Exception) { null }

private fun java.io.InputStream.readNBytesCapped(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() <= max) { val n = read(buf); if (n < 0) break; out.write(buf, 0, n) }
    return out.toByteArray()
}

@Composable
fun MyTripsScreen(
    db: AppDb,
    onOpenPickupCard: (name: String?) -> Unit = { _ -> },
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { TripStore(ctx) }
    val files = remember { TripFileStore(ctx) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { TripActions.adoptImports(ctx, store, files) } }; refresh++ }
    val trips = remember(refresh) { store.list() }
    val links = remember(refresh) { store.links() }
    val activeId = remember(refresh) { TripMath.effectiveActive(store.list(), store.activeId, LocalDate.now())?.id }
    val events by db.events().all().collectAsState(initial = emptyList())
    val pins by db.pins().all().collectAsState(initial = emptyList())
    var pasted by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Trip?>(null) }
    var sharing by remember { mutableStateOf<Trip?>(null) }
    var form by remember { mutableStateOf<TripFormState?>(null) }
    var showImport by remember { mutableStateOf(false) }
    val today = rememberToday()

    // "Start a trip" / the pencil on the Trip page send us here with a request
    LaunchedEffect(TripUi.startForm, TripUi.editId, trips.size) {
        if (TripUi.startForm) { form = TripFormState(null); TripUi.startForm = false }
        TripUi.editId?.let { id -> store.get(id)?.let { form = TripFormState(it) }; TripUi.editId = null }
    }

    fun doImport(text: String) {
        if (text.isBlank()) { message = "Paste your trip text first, or choose the file."; return }
        busy = true
        scope.launch {
            message = importTripText(ctx, db, text)
            busy = false
            refresh++
            if (message?.startsWith("Trip ") == true) pasted = ""
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val t = readTextFrom(ctx, uri)
            if (t == null) message = "That file could not be read." else doImport(t)
        }
    }

    fun eventsOf(t: Trip) = TripMath.eventsFor(t, events, links)
    fun hotelOf(t: Trip) = t.hotelPinId?.let { id -> pins.firstOrNull { it.id == id } }
    fun export(t: Trip, kind: String) {
        val ev = eventsOf(t); val stem = TripExport.fileStem(t)
        message = when (kind) {
            "ics" -> if (ev.isEmpty()) "This trip has no Plan items to put in a calendar yet." else ShareFile.text(ctx, "$stem.ics", "text/calendar", TripExport.ics(ev), t.name)
            "file" -> TripExport.tripFileJson(t, ev, hotelOf(t))?.let { ShareFile.text(ctx, "$stem.json", "application/json", it, t.name) }
                ?: "The trip file needs first and last dates, and at most ${TripFile.MAX_DAYS} days. Add the dates with Edit."
            else -> runCatching {
                val f = java.io.File(java.io.File(ctx.cacheDir, "reports").apply { mkdirs() }, "$stem.pdf")
                TripPdf.write(f, t.name, TripExport.pdfSections(t, ev, hotelOf(t)))
                ShareFile.file(ctx, f, "application/pdf", t.name)
            }.getOrElse { "Could not make the PDF: ${it.message ?: it.javaClass.simpleName}" }
        }
    }

    LazyColumn(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Space.L), verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item { ScreenHeader("My trips", "Make, import and manage your trips", Icons.Filled.Flight) }

        val f = form
        if (f != null) item(key = "form") {
            TripForm(f, pins, onCancel = { form = null }) { saved, makeActive ->
                form = null
                scope.launch {
                    withContext(Dispatchers.IO) { runCatching { TripActions.save(ctx, db, store, saved, makeActive = makeActive) } }
                    refresh++
                    message = if (f.trip == null) "Trip saved." else "Trip updated."
                }
            }
        } else item(key = "start") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                Button(onClick = { form = TripFormState(null) }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)) { Text("Start a trip") }
                OutlinedButton(onClick = { showImport = !showImport }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch)) { Text(if (showImport) "Hide import" else "Import a trip") }
            }
        }

        if (showImport && f == null) item(key = "import") {
            AppCard(title = "Import a trip") {
                HintText("Paste the trip text or code, or choose a trip file. It becomes a trip here and fills your plan, hotel and contacts. It works offline.")
                OutlinedTextField(
                    pasted, { pasted = it }, label = { Text("Paste the trip text or code") }, minLines = 2, maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    OutlinedButton(onClick = {
                        runCatching {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            pasted = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                        }
                    }) { Text("Paste") }
                    OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text("Choose file") }
                }
                Button(onClick = { doImport(pasted) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Importing..." else "Import my trip") }
            }
        }
        message?.let { m -> item(key = "msg") { Text(m, style = MaterialTheme.typography.bodyMedium, color = BrandNow.gold) } }

        if (trips.isEmpty() && f == null) item(key = "none") {
            AppCard(title = "No trip yet") {
                HintText("Tap Start a trip to keep your plan, documents, packing, hotel and expenses together. Or tap Import a trip if someone sent you one.")
            }
        }

        val bySection = trips.groupBy { TripMath.section(it, today) }
        for (sec in listOf(TripSection.ACTIVE, TripSection.UPCOMING, TripSection.PAST, TripSection.ARCHIVED)) {
            val list = TripMath.sorted(bySection[sec].orEmpty(), today)
            if (list.isEmpty()) continue
            item(key = "sec_${sec.name}") { SectionTitle("${sec.label} (${list.size})") }
            for (t in list) {
                item(key = "trip_${t.id}") {
                    TripCard(
                        t, today, following = t.id == activeId, eventCount = eventsOf(t).size, entry = t.fileId?.let { files.get(it) }, ctx = ctx,
                        onFollow = { store.activeId = t.id; scope.launch { runCatching { TripActions.applyHotel(db, t) } }; refresh++; message = "\"${t.name}\" is now your active trip." },
                        onEdit = { form = TripFormState(t) },
                        onShare = { sharing = t },
                        onDuplicate = {
                            scope.launch {
                                withContext(Dispatchers.IO) { runCatching { TripActions.save(ctx, db, store, TripMath.duplicate(t, store.newId(), System.currentTimeMillis())) } }
                                refresh++; message = "Copy made. It has no Plan items yet and its own expense folder."
                            }
                        },
                        onArchive = { TripActions.archive(store, t.id, !t.archived); refresh++; message = if (t.archived) "Brought back." else "Archived. Nothing was deleted." },
                        onExport = { export(t, it) },
                        onDelete = { confirmDelete = t },
                        onPickup = onOpenPickupCard,
                    )
                }
            }
        }
    }

    confirmDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this trip?") },
            text = { Text("This removes \"${t.name}\" and the Plan items and hotel place it added itself. Your expenses (the folder stays in Money), documents, packing and anything you added yourself stay.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { TripActions.delete(ctx, db, store, t.id) } }
                        refresh++
                        message = "Trip deleted."
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Keep it") } },
        )
    }

    sharing?.let { t ->
        var chosen by remember(t.id) { mutableStateOf(setOf(ShareField.SUMMARY, ShareField.PLAN)) }
        AlertDialog(
            onDismissRequest = { sharing = null },
            title = { Text("Share what?") },
            text = {
                Column {
                    ShareField.entries.forEach { fld ->
                        Row(Modifier.fillMaxWidth().touchTarget().clickable { chosen = if (fld in chosen) chosen - fld else chosen + fld }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = fld in chosen, onCheckedChange = null)
                            Text("  " + fld.label)
                        }
                    }
                    HintText("Document numbers and expenses are never included.")
                }
            },
            confirmButton = {
                TextButton(enabled = chosen.isNotEmpty(), onClick = {
                    val text = TripExport.shareText(t, eventsOf(t), hotelOf(t), chosen)
                    sharing = null
                    openIntent(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, t.name), "Share trip"), "No app can take the text.")
                }) { Text("Share") }
            },
            dismissButton = { TextButton(onClick = { sharing = null }) { Text("Cancel") } },
        )
    }
}

/** What the form starts from: a trip to edit, or null for a new one. */
class TripFormState(val trip: Trip?)

@Composable
private fun TripForm(state: TripFormState, pins: List<Pin>, onCancel: () -> Unit, onSave: (Trip, makeActive: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val t0 = state.trip
    var name by remember { mutableStateOf(t0?.name.orEmpty()) }
    var country by remember { mutableStateOf(t0?.country.orEmpty()) }
    var cities by remember { mutableStateOf(t0?.cities?.joinToString(", ").orEmpty()) }
    var start by remember { mutableStateOf(t0?.startDay) }
    var end by remember { mutableStateOf(t0?.endDay) }
    var days by remember { mutableStateOf((t0?.plannedDays ?: 0).toString().takeIf { it != "0" } ?: "") }
    var people by remember { mutableStateOf(t0?.travellers?.joinToString(", ").orEmpty()) }
    var adults by remember { mutableIntStateOf(t0?.adults ?: 1) }
    var children by remember { mutableIntStateOf(t0?.children ?: 0) }
    var purpose by remember { mutableStateOf(t0?.purpose ?: TripPurpose.LEISURE) }
    var hotel by remember { mutableStateOf(t0?.hotelPinId) }
    var notes by remember { mutableStateOf(t0?.notes.orEmpty()) }
    var makeActive by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var hotelMenu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }          // a new trip asks only where and when; the rest is one tap away
    val showMore = t0 != null || more
    val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

    AppCard(title = if (t0 == null) "New trip" else "Edit trip") {
        CountryPicker(country, if (t0 == null) "Where are you going?" else "Country") { country = it.lowercase() }
        if (showMore) {
            OutlinedTextField(name, { name = it.take(80) }, label = { Text(if (t0 == null) "Trip name (optional)" else "Trip name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(cities, { cities = it.take(200) }, label = { Text("Cities, separated by commas") }, modifier = Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.S), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { pickDate(ctx, start ?: LocalDate.now()) { start = it; if (end == null || end!!.isBefore(it)) end = it } }, modifier = Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch)) {
                Text(start?.format(fmt)?.let { "From $it" } ?: "First day", maxLines = 1)
            }
            OutlinedButton(onClick = { pickDate(ctx, end ?: start ?: LocalDate.now()) { end = it; if (start == null) start = it } }, modifier = Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch)) {
                Text(end?.format(fmt)?.let { "To $it" } ?: "Last day", maxLines = 1)
            }
        }
        if (start != null || end != null) TextButton(onClick = { start = null; end = null }) { Text("Clear the dates") }
        else OutlinedTextField(days, { days = it.filter(Char::isDigit).take(3) }, label = { Text("Or just the number of days") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (!showMore) TextButton(onClick = { more = true }) { Text("More details: name, cities, who is going, hotel") }
        if (showMore) {
            OutlinedTextField(people, { people = it.take(300) }, label = { Text("Who is travelling (names, separated by commas)") }, modifier = Modifier.fillMaxWidth())
            Stepper("Adults", adults, 0..19) { adults = it }
            Stepper("Children", children, 0..19) { children = it }
            Text("Trip style", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                TripPurpose.entries.forEach { p -> FilterChip(selected = purpose == p, onClick = { purpose = p }, label = { Text(p.label) }) }
            }
            Box {
                OutlinedButton(onClick = { hotelMenu = true }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch)) {
                    Text("Hotel: " + (pins.firstOrNull { it.id == hotel }?.name ?: "none chosen"), maxLines = 1, modifier = Modifier.weight(1f))
                }
                DropdownMenu(expanded = hotelMenu, onDismissRequest = { hotelMenu = false }) {
                    DropdownMenuItem(text = { Text("None") }, onClick = { hotel = null; hotelMenu = false })
                    pins.forEach { p -> DropdownMenuItem(text = { Text(p.name + if (p.kind == "hotel") "  (hotel)" else "") }, onClick = { hotel = p.id; hotelMenu = false }) }
                }
            }
            if (pins.isEmpty()) HintText("Save your hotel in Explore, Maps (Save Place) and it can be chosen here.")
            OutlinedTextField(notes, { notes = it.take(2000) }, label = { Text("Notes (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            if (t0 == null) Row(Modifier.fillMaxWidth().touchTarget().clickable { makeActive = !makeActive }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = makeActive, onCheckedChange = null); Text("  Make this my active trip")
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.S), modifier = Modifier.fillMaxWidth()) {
            Button(modifier = Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch), onClick = {
                // a new trip needs only a country; its name is made from it ("Trip to Japan") unless the person typed one
                val tripName = name.trim().ifBlank { if (country.isNotBlank()) "Trip to " + com.travelmate.app.lang.LangData.countryName(country) else "" }
                val problem = if (tripName.isBlank()) "Pick where you are going." else TripMath.problem(tripName, start, end)
                if (problem != null) { error = problem; return@Button }
                val now = System.currentTimeMillis()
                val base = t0 ?: Trip(id = TripStore(ctx).newId(), name = tripName, createdAt = now)
                val names = TripMath.namesFromText(people)
                onSave(
                    base.copy(
                        name = tripName, country = country, cities = TripMath.namesFromText(cities), startDay = start, endDay = end,
                        plannedDays = if (start == null) days.toIntOrNull()?.coerceIn(0, 365) ?: 0 else 0, travellers = names, adults = adults, children = children,
                        purpose = purpose, hotelPinId = hotel, notes = notes.trim(), updatedAt = now,
                    ),
                    makeActive,
                )
            }) { Text("Save trip") }
            OutlinedButton(modifier = Modifier.defaultMinSize(minHeight = Space.MinTouch), onClick = onCancel) { Text("Cancel") }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        OutlinedButton(onClick = { if (value > range.first) onChange(value - 1) }, modifier = Modifier.defaultMinSize(minWidth = Space.MinTouch, minHeight = Space.MinTouch)) { Text("-") }
        Text("$value", Modifier.padding(horizontal = Space.M), style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { if (value < range.last) onChange(value + 1) }, modifier = Modifier.defaultMinSize(minWidth = Space.MinTouch, minHeight = Space.MinTouch)) { Text("+") }
    }
}

@Composable
private fun TripCard(
    t: Trip, today: LocalDate, following: Boolean, eventCount: Int, entry: TripEntry?, ctx: Context,
    onFollow: () -> Unit, onEdit: () -> Unit, onShare: () -> Unit, onDuplicate: () -> Unit, onArchive: () -> Unit, onExport: (String) -> Unit, onDelete: () -> Unit,
    onPickup: (String?) -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    var details by remember(t.id) { mutableStateOf(false) }
    AppCard(accent = if (following) Color(0xFF1E1A10) else null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            com.travelmate.app.logic.ArrivalLogic.flag(t.country).takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 24.sp) }
            Text(t.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (following) Text("Active", color = BrandNow.gold, style = MaterialTheme.typography.labelLarge)
        }
        Text("${TripMath.rangeText(t)}  ·  ${TripMath.statusText(t, today)}", style = MaterialTheme.typography.bodyMedium, color = BrandNow.gold)
        val sub = listOfNotNull(
            TripMath.citiesLine(t).ifEmpty { null },
            t.travellers.joinToString(", ").ifEmpty { null },
            "${eventCount} plan item${if (eventCount == 1) "" else "s"}",
            if (t.source == TripSource.IMPORTED) "Imported" else if (t.source == TripSource.PLANNER) "From the planner" else null,
        )
        Text(sub.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.S), modifier = Modifier.fillMaxWidth()) {
            if (!t.archived) {
                if (following) OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch)) { Text("Following") }
                else Button(onClick = onFollow, modifier = Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch)) { Text("Make active", maxLines = 1) }
            }
            OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch)) { Text("Edit") }
            Box {
                OutlinedButton(onClick = { more = true }, modifier = Modifier.defaultMinSize(minHeight = Space.MinTouch)) { Text("More") }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    DropdownMenuItem(text = { Text("Share details") }, onClick = { more = false; onShare() })
                    DropdownMenuItem(text = { Text("Export PDF") }, onClick = { more = false; onExport("pdf") })
                    DropdownMenuItem(text = { Text("Export calendar (.ics)") }, onClick = { more = false; onExport("ics") })
                    DropdownMenuItem(text = { Text("Export trip file") }, onClick = { more = false; onExport("file") })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { more = false; onDuplicate() })
                    DropdownMenuItem(text = { Text(if (t.archived) "Bring back" else "Archive") }, onClick = { more = false; onArchive() })
                    DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { more = false; onDelete() })
                }
            }
        }
        if (entry != null) {
            TextButton(onClick = { details = !details }, modifier = Modifier.touchTarget()) { Text(if (details) "Hide days and contacts" else "Show days and contacts") }
            if (details) ImportedDetails(entry.trip, today, ctx, onPickup)
        }
    }
}

/** The day-by-day view, contacts and notes of an imported trip file (as before). */
@Composable
private fun ImportedDetails(trip: SharedTrip, today: LocalDate, ctx: Context, onPickup: (String?) -> Unit) {
    val focus = TripFile.focusDay(trip, today)
    trip.days.forEachIndexed { idx, day -> DayCard(trip, idx, day.date == today, idx == focus, ctx) }
    ContactsCard(trip, ctx)
    if (trip.notes.isNotEmpty()) Text(trip.notes, style = MaterialTheme.typography.bodyMedium)
    FilledTonalButton(onClick = { onPickup((trip.travellers.firstOrNull() ?: trip.client).ifEmpty { null }) }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Show Pickup name card") }
}

@Composable
private fun TripHeader(trip: SharedTrip, today: LocalDate) {
    val st = TripFile.status(trip, today)
    com.travelmate.app.ui.theme.DarkScope { Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(Brand.HeroGradient)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.Flight, null, tint = BrandNow.gold)
            Text("My trip", color = BrandNow.gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
        }
        Text(trip.title, color = BrandNow.goldBright, fontFamily = Brand.Display, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text("${trip.startDay.format(fullFmt)} to ${trip.endDay.format(fullFmt)}", color = BrandNow.ivory)
        if (trip.client.isNotEmpty()) Text("Prepared for ${trip.client}", color = Color(0xCCFFFFFF), style = MaterialTheme.typography.bodySmall)
        if (trip.travellers.isNotEmpty()) Text(trip.travellers.joinToString(", "), color = Color(0xAAFFFFFF), style = MaterialTheme.typography.bodySmall)
        Text(st.text, color = BrandNow.gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        trip.hotel?.let { h ->
            Text("Hotel: ${h.name}${if (h.address.isNotEmpty()) ", " + h.address else ""}", color = BrandNow.ivory, style = MaterialTheme.typography.bodySmall)
        }
    } }
}

@Composable
private fun DayCard(trip: SharedTrip, index: Int, isToday: Boolean, startOpen: Boolean, ctx: Context) {
    var open by remember(trip.id, index) { mutableStateOf(startOpen) }
    val day = trip.days[index]
    AppCard(
        title = null,
        accent = if (isToday) BrandNow.gold else null,
        modifier = Modifier.clickable { open = !open },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Day ${index + 1} · ${day.date.format(dayFmt)}${if (isToday) " · Today" else ""}", fontWeight = FontWeight.SemiBold, color = if (isToday) BrandNow.gold else MaterialTheme.colorScheme.onSurface)
                if (day.title.isNotEmpty()) Text(day.title, style = MaterialTheme.typography.bodyMedium)
            }
            Text(if (open) "Hide" else "${day.items.size} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) {
            if (day.items.isEmpty()) HintText("Nothing planned. A free day.")
            day.items.forEach { ItemRow(trip, it, ctx) }
        }
    }
}

@Composable
private fun ItemRow(trip: SharedTrip, item: SharedItem, ctx: Context) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(iconFor(item.kind), item.kind.label, tint = BrandNow.gold, modifier = Modifier.padding(top = 2.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${item.time?.toString() ?: "Any time"}  ${item.title}", fontWeight = FontWeight.Medium)
            if (item.place.isNotEmpty()) Text(item.place, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (item.confirmation.isNotEmpty()) {
                Text("Confirmation: ${item.confirmation} (tap to copy)", style = MaterialTheme.typography.bodySmall, color = BrandNow.gold,
                    modifier = Modifier.clickable { copyText(ctx, "Confirmation", item.confirmation) })
            }
            if (item.notes.isNotEmpty()) Text(item.notes, style = MaterialTheme.typography.bodySmall)
            val c = trip.contactFor(item)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.lat != null && item.lon != null) {
                    OutlinedButton(onClick = { directions(ctx, item.lat, item.lon, item.place.ifEmpty { item.title }) }) {
                        Icon(Icons.Filled.Directions, null); Text("  Directions")
                    }
                }
                if (c != null && c.phone.isNotEmpty()) {
                    OutlinedButton(onClick = { dial(ctx, c.phone) }) { Icon(Icons.Filled.Call, null); Text("  Call ${c.name.ifEmpty { c.role }.substringBefore(' ')}", maxLines = 1) }
                }
            }
        }
    }
}

@Composable
private fun ContactsCard(trip: SharedTrip, ctx: Context) {
    val list = trip.contacts.filter { it.phone.isNotEmpty() || it.name.isNotEmpty() }
    val hotel = trip.hotel
    if (list.isEmpty() && hotel?.phone.isNullOrEmpty()) return
    AppCard(title = "Contacts") {
        hotel?.takeIf { it.phone.isNotEmpty() }?.let { h -> ContactRow(ctx, SharedContact("Hotel", h.name, h.phone)) }
        list.forEach { ContactRow(ctx, it) }
    }
}

@Composable
private fun ContactRow(ctx: Context, c: SharedContact) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(c.role.ifEmpty { "Contact" }, style = MaterialTheme.typography.labelMedium, color = BrandNow.gold)
        Text(c.name.ifEmpty { c.phone }, fontWeight = FontWeight.Medium)
        if (c.phone.isNotEmpty()) {
            Text(c.phone, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                OutlinedButton(onClick = { dial(ctx, c.phone) }) { Icon(Icons.Filled.Call, null); Text("  Call") }
                OutlinedButton(onClick = { whatsApp(ctx, c.phone) }) { Icon(Icons.Filled.Chat, null); Text("  WhatsApp") }
            }
        }
    }
}
