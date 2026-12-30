package com.travelmate.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Client
import com.travelmate.app.data.Event
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.logic.CardParser
import com.travelmate.app.ocr.Ocr
import com.travelmate.app.ui.theme.AppCard
import java.io.File
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun at(daysFromNow: Int, hour: Int): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, daysFromNow); set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private val followUps = listOf("Tomorrow 9:00" to (1 to 9), "In 3 days" to (3 to 9), "Next week" to (7 to 9))

/** Plan a meeting quickly, keep notes against it, and set a follow-up reminder. Reminders fire on the phone, with no internet. */
@Composable
fun MeetingsScreen(db: AppDb, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val events by db.events().all().collectAsState(initial = emptyList())
    val clients by db.clients().all().collectAsState(initial = emptyList())
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    var title by remember { mutableStateOf("") }
    var who by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val now = System.currentTimeMillis()
    val upcoming = events.filter { it.timeMillis >= now - 3_600_000L }.sortedBy { it.timeMillis }
    var editing by remember { mutableStateOf<Long?>(null) }
    var notes by remember { mutableStateOf("") }
    var linkedId by remember { mutableStateOf<Long?>(null) }
    var prepFor by remember { mutableStateOf<Long?>(null) }
    var showTips by remember { mutableStateOf(false) }
    val askNotify = rememberNotifyAsker()

    fun add(millis: Long) {
        askNotify()
        val t = title.trim()
        if (t.isEmpty()) { msg = "Give the meeting a title first."; return }
        if (millis < System.currentTimeMillis()) { msg = "That time has already passed. Pick a later one."; return }
        val label = "Meeting: " + t + if (who.isNotBlank()) " with ${who.trim()}" else ""
        val cid = linkedId?.takeIf { id -> clients.any { it.id == id && it.name == who.trim() } }
        scope.launch { EventReminders.add(ctx, db.events(), Event(title = label, timeMillis = millis, clientId = cid)); msg = "Added. You will get a reminder."; title = ""; who = ""; linkedId = null }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Meetings", "Plan, take notes and set follow-ups", com.travelmate.app.ui.theme.PageIcons.Meetings)
        }
        item {
            AppCard(title = "New meeting") {
                OutlinedTextField(title, { title = it }, label = { Text("Title, e.g. Supplier price review") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(who, { who = it }, label = { Text("With (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (clients.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(clients.take(12), key = { it.id }) { c -> AssistChip(onClick = { who = c.name; linkedId = c.id }, label = { Text(c.name) }) } }
                if (linkedId != null && clients.any { it.id == linkedId && it.name == who.trim() }) Text("Linked to this client, so the meeting shows a prep card.", style = MaterialTheme.typography.labelSmall)
                Text("When:", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Today 17:00" to (0 to 17), "Tomorrow 9:00" to (1 to 9), "Tomorrow 14:00" to (1 to 14), "In 2 days 10:00" to (2 to 10))) { (l, p) ->
                        AssistChip(onClick = { add(at(p.first, p.second)) }, label = { Text(l) })
                    }
                }
                Text("Need another time? Use Plan for an exact date and time.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onOpen("Trip", "Plan") }) { Text("Open Plan") }
            }
        }
        item { TextButton(onClick = { showTips = !showTips }) { Text(if (showTips) "Hide tips" else "Tips before a meeting") } }
        if (showTips) item {
            AppCard(title = "Before you go in") {
                Text("• Conversation mode tells the other side you are using a translator, which is polite and builds trust.", style = MaterialTheme.typography.bodyMedium)
                Text("• Business phrases are ready to show or speak.", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onOpen("Translate", "Talk") }) { Text("Start conversation") }
                    TextButton(onClick = { onOpen("Translate", "Phrases") }) { Text("Phrases") }
                    TextButton(onClick = { onOpen("Trip", "Time") }) { Text("Call home") }
                }
            }
        }
        if (upcoming.isEmpty()) item { com.travelmate.app.ui.theme.EmptyState(com.travelmate.app.ui.theme.PageIcons.Meetings, "No meetings yet. Type a title above and tap a time.") }
        items(upcoming, key = { it.id }) { e ->
            AppCard(title = e.title) {
                Text(fmt.format(Date(e.timeMillis)), style = MaterialTheme.typography.bodySmall)
                if (editing == e.id) {
                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes, decisions, next steps") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { scope.launch { db.events().update(e.copy(notes = notes.trim())); editing = null } }) { Text("Save notes") }
                        TextButton(onClick = { editing = null }) { Text("Cancel") }
                    }
                } else {
                    if (e.notes.isNotBlank()) Text(e.notes, style = MaterialTheme.typography.bodyMedium)
                    if (prepFor == e.id) com.travelmate.app.logic.ClientTools.prepCard(clients.firstOrNull { it.id == e.clientId }, e, events, now, fmt).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (e.title.startsWith("Meeting")) TextButton(onClick = { prepFor = if (prepFor == e.id) null else e.id }) { Text(if (prepFor == e.id) "Hide prep" else "Prep card") }
                        TextButton(onClick = { notes = e.notes; editing = e.id }) { Text(if (e.notes.isBlank()) "Add notes" else "Edit notes") }
                        TextButton(onClick = { scope.launch { EventReminders.delete(ctx, db.events(), e) } }) { Text("Delete") }
                    }
                    Text("Follow-up reminder:", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(followUps) { (l, p) ->
                            AssistChip(onClick = {
                                askNotify()
                                scope.launch { EventReminders.add(ctx, db.events(), Event(title = "Follow up: " + e.title.removePrefix("Meeting: "), timeMillis = at(p.first, p.second))); msg = "Follow-up set ($l)." }
                            }, label = { Text(l) })
                        }
                    }
                }
            }
        }
        if (msg.isNotEmpty()) item { Text(msg, style = MaterialTheme.typography.bodySmall) }
    }
}

/** People you meet. Scan a business card with the camera (read on the phone, the photo is deleted at once) or type the details. */
@Composable
fun ClientsScreen(db: AppDb) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clients by db.clients().all().collectAsState(initial = emptyList())
    var form by remember { mutableStateOf<Client?>(null) }
    var msg by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<File?>(null) }
    val askNotify = rememberNotifyAsker()
    var query by remember { mutableStateOf("") }
    var tagFilter by remember { mutableStateOf<String?>(null) }
    val shown = remember(clients, query, tagFilter) { com.travelmate.app.logic.ClientTools.filter(clients, query, tagFilter) }
    DisposableEffect(Unit) { onDispose { File(ctx.cacheDir, "camera").deleteRecursively() } }

    fun read(uri: Uri, cleanup: File?) {
        working = true; msg = "Reading the card…"
        scope.launch {
            try {
                val lines = withContext(Dispatchers.IO) { Ocr.read(ctx, uri, Ocr.Script.LATIN) }
                val p = CardParser.parse(lines)
                if (lines.isEmpty()) msg = "No text found. Try a steadier photo with good light, or type it."
                else { form = Client(name = p.name, company = p.company, role = p.role, phone = p.phone, email = p.email, metMillis = System.currentTimeMillis()); msg = "Check the details below, then save." }
            } catch (e: Exception) { msg = "Could not read the card. Try a steadier photo, or tap Type it." }
            finally { cleanup?.delete(); working = false }
        }
    }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pending; pending = null
        if (ok && f != null) read(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f), f) else f?.delete()
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) read(uri, null) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Clients", "Business contacts. Stored encrypted and kept in your backup", com.travelmate.app.ui.theme.PageIcons.Clients)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !working, onClick = {
                    val f = File.createTempFile("card", ".jpg", File(ctx.cacheDir, "camera").apply { mkdirs() }); pending = f
                    take.launchExternal(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f))
                }) { Text("Scan a card") }
                TextButton(enabled = !working, onClick = { pick.launchExternal(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("From a photo") }
                TextButton(onClick = { form = Client(name = "", metMillis = System.currentTimeMillis()) }) { Text("Type it") }
            }
            if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
            if (clients.isNotEmpty()) {
                OutlinedTextField(query, { query = it.take(60) }, label = { Text("Search clients") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                val tagList = com.travelmate.app.logic.ClientTools.allTags(clients)
                if (tagList.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tagList) { t -> androidx.compose.material3.FilterChip(selected = tagFilter.equals(t, true), onClick = { tagFilter = if (tagFilter.equals(t, true)) null else t }, label = { Text(t) }) }
                }
                TextButton(onClick = { showMore = !showMore }) { Text(if (showMore) "Hide options" else "More: export contacts") }
                if (showMore) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { msg = ShareFile.text(ctx, "clients.vcf", "text/x-vcard", com.travelmate.app.logic.ClientTools.vCard(shown), "Travel Buddy clients") ?: "" }) { Text("Export contacts (vCard)") }
                    TextButton(onClick = { msg = ShareFile.text(ctx, "clients.csv", "text/csv", com.travelmate.app.logic.ClientTools.csv(shown), "Travel Buddy clients") ?: "" }) { Text("Export CSV") }
                }
            }
        }
        form?.let { f ->
            item {
                AppCard(title = if (f.id == 0L) "New client" else "Edit client") {
                    listOf<Triple<String, String, (String) -> Unit>>(
                        Triple("Name", f.name) { form = f.copy(name = it) }, Triple("Company", f.company) { form = f.copy(company = it) },
                        Triple("Role", f.role) { form = f.copy(role = it) }, Triple("Phone", f.phone) { form = f.copy(phone = it) },
                        Triple("Email", f.email) { form = f.copy(email = it) },
                    ).forEach { (l, v, s) -> OutlinedTextField(v, s, label = { Text(l) }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                    OutlinedTextField(f.tags, { form = f.copy(tags = it.take(120)) }, label = { Text("Tags, separated by commas (e.g. supplier, hanoi)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(f.notes, { form = f.copy(notes = it) }, label = { Text("Notes (what you discussed, what they want)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = f.name.isNotBlank(), onClick = {
                            val clean = f.copy(tags = com.travelmate.app.logic.ClientTools.encodeTags(com.travelmate.app.logic.ClientTools.tags(f.tags)))
                            scope.launch { if (clean.id == 0L) db.clients().insert(clean) else db.clients().update(clean); form = null; msg = "Saved." }
                        }) { Text("Save") }
                        TextButton(onClick = { form = null }) { Text("Cancel") }
                    }
                }
            }
        }
        if (clients.isEmpty() && form == null) item { com.travelmate.app.ui.theme.EmptyState(com.travelmate.app.ui.theme.PageIcons.Clients, "No clients yet. Tap Scan a card to add the first one.") }
        else if (shown.isEmpty()) item { Text("No client matches.", style = MaterialTheme.typography.bodyMedium) }
        items(shown, key = { it.id }) { c ->
            AppCard(title = c.name) {
                listOf(c.role, c.company).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (c.tags.isNotBlank()) Text("Tags: ${c.tags}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (c.notes.isNotBlank()) Text(c.notes, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (c.phone.isNotBlank()) TextButton(onClick = { msg = Launch.dial(ctx, c.phone) ?: "" }) { Text("Call") }
                    if (c.email.isNotBlank()) TextButton(onClick = { msg = Launch.start(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + c.email)), "No email app is installed.") ?: "" }) { Text("Email") }
                    TextButton(onClick = {
                        msg = Launch.start(ctx, Intent(Intent.ACTION_INSERT, android.provider.ContactsContract.Contacts.CONTENT_URI).setType(android.provider.ContactsContract.RawContacts.CONTENT_TYPE)
                            .putExtra(android.provider.ContactsContract.Intents.Insert.NAME, c.name).putExtra(android.provider.ContactsContract.Intents.Insert.COMPANY, c.company)
                            .putExtra(android.provider.ContactsContract.Intents.Insert.JOB_TITLE, c.role).putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, c.phone)
                            .putExtra(android.provider.ContactsContract.Intents.Insert.EMAIL, c.email).putExtra(android.provider.ContactsContract.Intents.Insert.NOTES, c.notes), "No contacts app is installed.") ?: ""
                    }) { Text("Add to phone") }
                    TextButton(onClick = { form = c }) { Text("Edit") }
                    TextButton(onClick = { askNotify(); scope.launch { EventReminders.add(ctx, db.events(), Event(title = "Follow up: ${c.name}", timeMillis = at(1, 9))); msg = "Reminder set for tomorrow 9:00." } }) { Text("Follow up") }
                    TextButton(onClick = { scope.launch { db.clients().delete(c) } }) { Text("Delete") }
                }
            }
        }
    }
}
