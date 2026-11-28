package com.travelmate.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.travelmate.app.logic.ExpiryLogic
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DocumentsScreen(db: AppDb, store: DocStore) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val docs by db.documents().all().collectAsState(initial = emptyList())
    val trash by db.documents().trashed().collectAsState(initial = emptyList())
    var showTrash by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now() }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            db.documents().trashedBefore(com.travelmate.app.logic.DocTrash.cutoff(System.currentTimeMillis())).forEach { store.delete(it.photoFile); db.documents().delete(it) }
        }
    }

    var type by remember { mutableStateOf(ExpiryLogic.TYPES.first()) }
    var title by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var holder by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var error by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(setOf<Long>()) }
    var viewing by remember { mutableStateOf<Pair<String, ImageBitmap?>?>(null) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo = it }
    var scanMsg by remember { mutableStateOf("") }
    // Reads a booking confirmation or ticket from a photo or screenshot, on the phone, and fills in the form for you to check.
    val scan = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scanMsg = "Reading…"
            scope.launch {
                scanMsg = try {
                    val lines = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.travelmate.app.ocr.Ocr.read(ctx, uri, com.travelmate.app.ocr.Ocr.Script.LATIN) }
                    val r = com.travelmate.app.logic.DocParser.parse(lines)
                    if (lines.isEmpty()) "No text found. Try a clearer image."
                    else {
                        r.type?.let { type = if (it in ExpiryLogic.TYPES) it else "Other" }
                        r.title?.let { title = it }
                        r.reference?.let { number = it }
                        r.dateIso?.let { expiry = it }
                        if (r.notes.isNotBlank()) notes = r.notes
                        photo = uri
                        "Filled in what I could read. Check each field, then save."
                    }
                } catch (e: Exception) { "Could not read it: ${e.message ?: e.javaClass.simpleName}" }
            }
        }
    }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // A picture shared from another app arrives here for you to name and confirm; nothing is saved until you tap Save.
    val incoming = SharedIn.pending
    LaunchedEffect(incoming) {
        if (incoming != null) { photo = incoming; scanMsg = "Received a picture from another app. Pick a type, name it, then tap Save document."; SharedIn.pending = null }
    }

    if (viewing != null) AlertDialog(
        onDismissRequest = { viewing = null },
        confirmButton = { TextButton(onClick = { viewing = null }) { Text("Close") } },
        title = { Text(viewing!!.first) },
        text = {
            val bmp = viewing!!.second
            if (bmp == null) Text("This photo could not be opened.")
            else Image(bitmap = bmp, contentDescription = "Document photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
        },
    )

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Documents", "Passport, visa, tickets and insurance, encrypted on this phone", com.travelmate.app.ui.theme.PageIcons.Docs)
        }
        item {
          com.travelmate.app.ui.theme.AppCard(title = "Add document") {
            com.travelmate.app.ui.theme.HintText("Photos are shrunk to save space. You get a reminder as a document nears its expiry date.")
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                ExpiryLogic.TYPES.take(3).forEach { t -> TextButton(onClick = { type = t }) { Text(if (t == type) "● $t" else t) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                ExpiryLogic.TYPES.drop(3).forEach { t -> TextButton(onClick = { type = t }) { Text(if (t == type) "● $t" else t) } }
            }
            Button(onClick = { scan.launchExternal(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) { Text("Scan a booking or ticket") }
            if (scanMsg.isNotEmpty()) Text(scanMsg, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(title, { title = it }, label = { Text("Name, e.g. India passport") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(holder, { holder = it }, label = { Text("Holder (optional)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(number, { number = it }, label = { Text("Number (optional)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(expiry, { expiry = it }, label = { Text("Expiry date, e.g. 2029-03-15 (optional)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { pick.launchExternal(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(if (photo == null) "Attach photo" else "Change photo")
                }
                if (photo != null) Text("Photo attached", style = MaterialTheme.typography.bodySmall)
            }
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            Button(onClick = {
                val day = if (expiry.isBlank()) null else ExpiryLogic.parseDate(expiry)
                when {
                    title.isBlank() -> error = "Give the document a name."
                    expiry.isNotBlank() && day == null -> error = "Date not understood. Use 2029-03-15 or 15/03/2029."
                    else -> {
                        error = ""
                        val picked = photo
                        scope.launch {
                            val file = if (picked == null) "" else withContext(Dispatchers.IO) {
                                DocStore.compress(ctx, picked)?.let { store.save(it) }
                            } ?: ""
                            if (picked != null && file.isEmpty()) { error = "That photo could not be read."; return@launch }
                            db.documents().insert(DocumentItem(type = type, title = title.trim(), number = number.trim(),
                                holder = holder.trim(), expiryDay = day, notes = notes.trim(), photoFile = file))
                            title = ""; number = ""; holder = ""; expiry = ""; notes = ""; photo = null
                            if (day != null && Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
            }) { Text("Save document") }
          }
        }
        val visas = com.travelmate.app.logic.DocTrash.visas(docs)
        if (visas.isNotEmpty()) item {
            com.travelmate.app.ui.theme.AppCard(title = "Visa wallet") {
                visas.forEach { v ->
                    val st = ExpiryLogic.status(v.expiryDay, today)
                    Text("${v.title}: ${ExpiryLogic.describe(v.expiryDay, today)}", style = MaterialTheme.typography.bodyMedium,
                        color = if (st == ExpiryLogic.Status.URGENT || st == ExpiryLogic.Status.EXPIRED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        item { com.travelmate.app.ui.theme.SectionTitle("Your documents (${docs.size})") }
        if (docs.isEmpty()) item { com.travelmate.app.ui.theme.HintText("Nothing saved yet.") }

        items(docs, key = { it.id }) { d ->
            val status = ExpiryLogic.status(d.expiryDay, today)
            val warn = ExpiryLogic.passportWarning(d.type, d.expiryDay, today)
            com.travelmate.app.ui.theme.AppCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${d.title}  (${d.type})", style = MaterialTheme.typography.titleSmall)
                        Text(
                            ExpiryLogic.describe(d.expiryDay, today) + (d.expiryDay?.let { "  ·  ${ExpiryLogic.format(it)}" } ?: ""),
                            color = if (status == ExpiryLogic.Status.URGENT || status == ExpiryLogic.Status.EXPIRED) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        if (warn != null) Text(warn, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        if (d.holder.isNotEmpty()) Text(d.holder, style = MaterialTheme.typography.bodySmall)
                        if (d.number.isNotEmpty()) Text(if (d.id in shown) d.number else "•••• ${d.number.takeLast(3)}", style = MaterialTheme.typography.bodySmall)
                        if (d.notes.isNotEmpty()) Text(d.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row {
                    if (d.number.isNotEmpty()) TextButton(onClick = { shown = if (d.id in shown) shown - d.id else shown + d.id }) {
                        Text(if (d.id in shown) "Hide number" else "Show number")
                    }
                    if (d.photoFile.isNotEmpty()) TextButton(onClick = {
                        scope.launch {
                            val bmp = withContext(Dispatchers.IO) {
                                store.load(d.photoFile)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                            }
                            viewing = d.title to bmp
                        }
                    }) { Text("View photo") }
                    TextButton(onClick = { scope.launch { db.documents().moveToTrash(d.id, System.currentTimeMillis()) } }) { Text("Move to trash") }
                }
            }
        }

        if (trash.isNotEmpty()) item {
            TextButton(onClick = { showTrash = !showTrash }) { Text(if (showTrash) "Hide trash" else "Trash (${trash.size})") }
        }
        if (showTrash) {
            item { com.travelmate.app.ui.theme.HintText("Items are emptied ${com.travelmate.app.logic.DocTrash.KEEP_DAYS} days after deleting. Restore one to get it back.") }
            items(trash, key = { "t" + it.id }) { d ->
                com.travelmate.app.ui.theme.AppCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${d.title}  (${d.type})", style = MaterialTheme.typography.titleSmall)
                            Text("${com.travelmate.app.logic.DocTrash.daysLeft(d.deletedAt ?: 0L, System.currentTimeMillis())} days left", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { scope.launch { db.documents().restore(d.id) } }) { Text("Restore") }
                        TextButton(onClick = { scope.launch { store.delete(d.photoFile); db.documents().delete(d) } }) { Text("Delete for good") }
                    }
                }
            }
        }
    }
}
