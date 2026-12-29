package com.travelmate.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.Note
import com.travelmate.app.data.NoteKind
import com.travelmate.app.data.NotesLogic
import com.travelmate.app.data.NotesStore
import com.travelmate.app.logic.ConvSummary
import com.travelmate.app.ui.theme.AppCard
import java.text.DateFormat
import java.util.Date

private fun kindLabel(k: NoteKind) = when (k) { NoteKind.SPEAK -> "Speak"; NoteKind.TALK -> "Talk"; NoteKind.CAMERA -> "Camera"; NoteKind.MANUAL -> "Written by me" }

/** Notes saved from Speak, Talk and Camera (and your own): search, open, share as text, delete. Stored only on this phone. */
@Composable
fun NotesScreen() {
    val ctx = LocalContext.current
    val store = remember { NotesStore(ctx) }
    var bump by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var opened by remember { mutableStateOf<Note?>(null) }
    var confirmDelete by remember { mutableStateOf<Note?>(null) }
    var writing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val all = remember(bump) { store.list() }
    val shown = remember(all, query) { NotesLogic.search(all, query) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    opened?.let { n ->
        AlertDialog(
            onDismissRequest = { opened = null },
            title = { Text(n.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${kindLabel(n.kind)} · ${fmt.format(Date(n.createdAt))}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(n.body)
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { message = ShareFile.text(ctx, "note.txt", "text/plain", NotesLogic.asText(n, fmt.format(Date(n.createdAt))), n.title) ?: "" }) { Text("Share") }
                    TextButton(onClick = { confirmDelete = n; opened = null }) { Text("Delete") }
                    TextButton(onClick = { opened = null }) { Text("Close") }
                }
            },
        )
    }
    confirmDelete?.let { n ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this note?") },
            text = { Text("\"${n.title}\" will be deleted from this phone. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { store.delete(n.id); bump++; confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Keep") } },
        )
    }
    if (writing) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        // dictate the note instead of typing (the phone's own speech window, so the microphone indicator is always visible)
        val dictate = rememberVoiceInput(prompt = "Say your note", onResult = { heard -> body = (if (body.isBlank()) heard else body.trimEnd() + " " + heard).take(NotesLogic.MAX_BODY) }, onError = { message = it })
        AlertDialog(
            onDismissRequest = { writing = false },
            title = { Text("New note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it.take(NotesLogic.MAX_TITLE) }, label = { Text("Title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, { body = it.take(NotesLogic.MAX_BODY) }, label = { Text("Note") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = dictate) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Mic, null); Text("  Speak the note") }
                }
            },
            confirmButton = { TextButton(enabled = body.isNotBlank(), onClick = { store.add(title, body, NoteKind.MANUAL); if (!store.lastWriteOk) message = com.travelmate.app.data.SafeFile.NO_SPACE_MESSAGE; bump++; writing = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { writing = false }) { Text("Cancel") } },
        )
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        com.travelmate.app.ui.theme.ScreenHeader("Notes", "Summaries and camera translations you saved", com.travelmate.app.ui.theme.PageIcons.Chat)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it.take(60) }, label = { Text("Search notes") }, modifier = Modifier.weight(1f), singleLine = true)
            Button(onClick = { writing = true }) { Text("New") }
        }
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (all.isEmpty()) item {
                Text("No notes yet. Press End conversation in Speak or Talk, or Save to Notes in Camera, and they appear here.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp))
            } else if (shown.isEmpty()) item { Text("Nothing matches.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp)) }
            items(shown, key = { it.id }) { n ->
                AppCard(Modifier.clickable { opened = n }) {
                    Text(n.title, style = MaterialTheme.typography.titleMedium)
                    Text("${kindLabel(n.kind)} · ${fmt.format(Date(n.createdAt))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val p = ConvSummary.preview(n)
                    if (p.isNotEmpty()) Text(p, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    Row {
                        TextButton(onClick = { opened = n }) { Text("Open") }
                        TextButton(onClick = { message = ShareFile.text(ctx, "note.txt", "text/plain", NotesLogic.asText(n, fmt.format(Date(n.createdAt))), n.title) ?: "" }) { Text("Share") }
                        TextButton(onClick = { confirmDelete = n }) { Text("Delete") }
                    }
                }
            }
        }
    }
}
