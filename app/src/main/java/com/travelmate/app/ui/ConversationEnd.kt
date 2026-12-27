package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.AiGateway
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.ai.Effort
import com.travelmate.app.ai.Kind
import com.travelmate.app.ai.Pricing
import com.travelmate.app.ai.Scrubber
import com.travelmate.app.data.ConvKind
import com.travelmate.app.data.ConvLine
import com.travelmate.app.data.ConversationStore
import com.travelmate.app.data.NoteKind
import com.travelmate.app.data.NotesStore
import com.travelmate.app.data.PastConversation
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.ConvSummary
import com.travelmate.app.ui.theme.AppCard
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** One chat bubble of a conversation line: the translation big, the original words small. Used by the Speak and Talk columns. */
@Composable
fun ConvLineBubble(line: ConvLine, langName: String, onSpeak: (() -> Unit)? = null) {
    val time = remember(line.timeMillis) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(line.timeMillis)) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.mine) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (line.mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (line.mine) 20.dp else 4.dp, bottomEnd = if (line.mine) 4.dp else 20.dp),
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                // the translation big, the words as spoken small: them = English over their words; you = their language over your English
                val big = line.translated.ifBlank { line.spoken }
                Text(big, style = MaterialTheme.typography.titleMedium)
                if (line.spoken.isNotBlank() && line.spoken != big) Text(line.spoken, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (line.mine) "You · $time" else "Them · $time · $langName"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (onSpeak != null) IconButton(onClick = onSpeak) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Speak again") }
                }
            }
        }
    }
}

/**
 * Shown after "End conversation" (and when you open a past one): save a summary to Notes. The plain summary needs no internet and
 * sends nothing anywhere. The AI summary is offered only if an AI key is set up, and first shows exactly what will be sent.
 */
@Composable
fun SummaryDialog(
    c: PastConversation, ended: Boolean, ai: AiSettings?, gateway: AiGateway?, onMessage: (String) -> Unit, onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val langName = LangData.name(c.lang)
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val dateOf: (Long) -> String = { fmt.format(Date(it)) }
    val aiReady = ai != null && gateway != null && ai.enabled && ai.hasKey()
    var stage by remember { mutableIntStateOf(0) }           // 0 choose, 1 confirm AI, 2 AI result
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val sent = remember(c) { Scrubber.scrub(ConvSummary.aiText(c)) }

    fun save(aiSummary: String?) {
        val kind = if (c.kind == ConvKind.SPEAK) NoteKind.SPEAK else NoteKind.TALK         // Chat notes are filed with Talk's (the title says Chat)
        val notes = NotesStore(ctx)
        notes.add(ConvSummary.title(c.kind, langName, c.endedAt, dateOf), ConvSummary.noteBody(c, langName, dateOf, aiSummary), kind)
        if (!notes.lastWriteOk) { status = com.travelmate.app.data.SafeFile.NO_SPACE_MESSAGE; return }       // stay open so nothing is lost
        onMessage("Saved to Notes (Menu > Notes).")
        onClose()
    }

    AlertDialog(
        onDismissRequest = { if (!sending) onClose() },
        title = { Text(if (ended) "Conversation saved" else "Save a summary") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (stage) {
                    0 -> {
                        if (ended) Text("${c.lines.size} line${if (c.lines.size == 1) "" else "s"} kept under Past conversations on this phone.")
                        Text("A plain summary has the date, the languages, the number of lines and the translated lines. It is made on this phone and sends nothing anywhere.", style = MaterialTheme.typography.bodySmall)
                        if (aiReady) Text("Or let your AI service write a short summary. That sends the English text of this conversation to ${ai!!.provider.label}.", style = MaterialTheme.typography.bodySmall)
                    }
                    1 -> {
                        Text("This will be sent to ${ai!!.provider.label} (personal details removed automatically):", style = MaterialTheme.typography.titleSmall)
                        Text(sent.text)
                        if (sent.removed.isNotEmpty()) Text("Removed: ${sent.removed.joinToString(", ")}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Text("Never any audio. Up to ${gateway!!.effectiveMax(Kind.INSIGHT, ConvSummary.AI_MAX_TOKENS)} tokens of answer.", style = MaterialTheme.typography.bodySmall)
                    }
                    else -> {
                        Text(result)
                        Text("An AI wrote this from machine translations. It can be wrong.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (status.isNotEmpty()) Text(status, color = if (sending) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            when (stage) {
                0 -> TextButton(onClick = { save(null) }) { Text("Save summary to Notes") }
                1 -> TextButton(enabled = !sending, onClick = {
                    sending = true; status = "Asking ${ai!!.provider.label}…"
                    scope.launch {
                        try {
                            val r = gateway!!.ask(Kind.INSIGHT, ConvSummary.AI_SYSTEM, sent.text, ConvSummary.AI_MAX_TOKENS, Effort.LOW, keep = false)
                            if (r.refused || r.text.isBlank()) status = "The service declined to answer. You can still save the plain summary."
                            else { result = r.text.trim(); status = ""; stage = 2 }
                        } catch (e: AiException) { status = e.message ?: "Something went wrong." }
                        catch (e: Exception) { status = "Something went wrong (${e.javaClass.simpleName})." }
                        sending = false
                    }
                }) { Text(if (sending) "Working…" else "Send and summarise") }
                else -> TextButton(onClick = { save(result) }) { Text("Save to Notes") }
            }
        },
        dismissButton = {
            Row {
                if (stage == 0 && aiReady && c.lines.isNotEmpty()) TextButton(onClick = { stage = 1 }) { Text("AI summary…") }
                if (stage == 1 || stage == 2) TextButton(enabled = !sending, onClick = { stage = 0; status = "" }) { Text("Back") }
                if (stage == 0) TextButton(onClick = onClose) { Text(if (ended) "No thanks" else "Cancel") }
            }
        },
    )
}

/** The list of finished conversations for one tab (Speak or Talk), each opening into its bubbles, with a delete button and "Save summary". */
@Composable
fun PastConversationsCard(
    kind: ConvKind, refresh: Int, ai: AiSettings?, gateway: AiGateway?, onMessage: (String) -> Unit, onSpeak: ((String, String) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val store = remember { ConversationStore(ctx) }
    var bump by remember { mutableIntStateOf(0) }
    val list = remember(refresh, bump) { store.list(kind) }
    var open by remember { mutableStateOf<Long?>(null) }
    var summarise by remember { mutableStateOf<PastConversation?>(null) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    summarise?.let { c -> SummaryDialog(c, ended = false, ai = ai, gateway = gateway, onMessage = onMessage, onClose = { summarise = null }) }

    var confirmAll by remember { mutableStateOf(false) }
    if (confirmAll) AlertDialog(
        onDismissRequest = { confirmAll = false },
        title = { Text("Delete all ${ConvSummary.kindName(kind)} history?") },
        text = { Text("All ${list.size} saved ${ConvSummary.kindName(kind)} conversation${if (list.size == 1) "" else "s"} will be removed from this phone. Notes you already saved stay.") },
        confirmButton = { TextButton(onClick = { store.clear(kind); open = null; bump++; confirmAll = false; onMessage("${ConvSummary.kindName(kind)} history deleted.") }) { Text("Delete all") } },
        dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Keep them") } },
    )
    AppCard(title = "${ConvSummary.kindName(kind)} history") {
        if (list.isEmpty()) Text("Nothing yet. When you press End and save, the conversation is kept here.", style = MaterialTheme.typography.bodySmall)
        list.forEach { c ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // one main action: tap a past conversation to open it
                Text("${fmt.format(Date(c.endedAt))} · ${LangData.name(c.lang)} · ${c.lines.size} line${if (c.lines.size == 1) "" else "s"}", style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clickable { open = if (open == c.id) null else c.id }.padding(vertical = 12.dp))
                if (open == c.id) {
                    c.lines.forEach { l ->
                        ConvLineBubble(l, LangData.name(c.lang), onSpeak = if (l.mine && onSpeak != null) ({ onSpeak(l.translated, c.lang) }) else null)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { summarise = c }) { Text("Save to Notes") }
                        TextButton(onClick = { store.delete(c.id); if (open == c.id) open = null; bump++ }) { Text("Delete") }
                        TextButton(onClick = { open = null }) { Text("Hide") }
                    }
                }
            }
        }
        if (list.size > 1) TextButton(onClick = { confirmAll = true }) { Text("Delete all ${ConvSummary.kindName(kind)} history") }
    }
}

/** The "End and save" button: files the conversation under History and offers to save the whole thing, with its summary, to Notes. */
@Composable
fun EndConversationButton(enabled: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) { Text("End and save") }
}

/** The one-line "what is this tab for" shown at the top of Speak, Talk and Chat. */
@Composable
fun TabIntro(text: String) {
    AppCard { Text(text, style = MaterialTheme.typography.bodyMedium) }
}

/** The History button and the End and save button, side by side, the same on every tab. */
@Composable
fun TabActions(onHistory: () -> Unit, endEnabled: Boolean, onEnd: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.OutlinedButton(onClick = onHistory, modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)) { Text("History") }
        androidx.compose.material3.Button(onClick = onEnd, enabled = endEnabled, modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)) { Text("End and save") }
    }
}

/** The history of one tab in a pop-up: open, save to Notes, delete one, or delete all. */
@Composable
fun HistoryDialog(
    kind: ConvKind, refresh: Int, ai: AiSettings?, gateway: AiGateway?, onMessage: (String) -> Unit,
    onSpeak: ((String, String) -> Unit)? = null, onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) { PastConversationsCard(kind, refresh, ai, gateway, onMessage, onSpeak) }
        },
    )
}
