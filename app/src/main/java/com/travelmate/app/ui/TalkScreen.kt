package com.travelmate.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.data.TranscriptDao
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.talk.ChatLive
import com.travelmate.app.talk.SessionChat
import com.travelmate.app.ui.theme.AppCard
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

const val NOTICE_EN = "I am using a translation app to follow our conversation. Is that okay with you?"

private const val PREFS = "tm_prefs"
private const val KEY_DAYS = "transcript_days"

fun retentionDays(ctx: Context): Int = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_DAYS, 7)

/** Deletes saved conversation text older than the chosen number of days. */
suspend fun purgeOldTranscripts(ctx: Context, dao: TranscriptDao) {
    val days = retentionDays(ctx)
    val before = System.currentTimeMillis() - days * 86_400_000L
    dao.deleteOlderThan(before)
    com.travelmate.app.data.ConversationStore(ctx).purgeOlderThan(before)          // finished Speak and Talk conversations follow the same rule (Notes you saved yourself stay)
}

private data class ChatItem(val key: String, val mine: Boolean, val big: String, val small: String, val time: Long, val dbId: Long?, val lang: String)

/**
 * The Talk page (section TALK), the Chat page (section SPEAK, the name is from before the tabs were renamed) and the Chat history
 * (section LOG). Each page lives in its own file: [TalkPage], [ChatPage] and [ChatLogPage] below.
 */
@Composable
fun ConversationScreen(
    lang: LangManager, dao: TranscriptDao, onNeedPack: () -> Unit = {},
    ai: com.travelmate.app.ai.AiSettings? = null, gateway: com.travelmate.app.ai.AiGateway? = null, country: String? = null,
    section: ChatSection = ChatSection.SPEAK, onGoOther: () -> Unit = {}, onOpenPhrases: () -> Unit = {}, onOpenTalk: () -> Unit = {},
    showHeader: Boolean = true,
) {
    when (section) {
        ChatSection.SPEAK -> ChatPage(lang, onNeedPack, ai, gateway, onGoHistory = onGoOther)
        ChatSection.TALK -> TalkPage(lang, onNeedPack, ai, gateway, onGoHistory = onGoOther)
        ChatSection.LOG -> ChatLogPage(lang, dao, ai, gateway, country, onGoOther)
    }
}

/** The history view of Chat: the conversation on screen, the finished chats, search, export, and the delete choices. */
@Composable
private fun ChatLogPage(
    lang: LangManager, dao: TranscriptDao, ai: com.travelmate.app.ai.AiSettings?, gateway: com.travelmate.app.ai.AiGateway?, country: String?,
    onGoOther: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by dao.all().collectAsState(initial = emptyList())
    val chatLines by ChatLive.lines.collectAsState()
    var message by remember { mutableStateOf("") }
    var days by remember { mutableIntStateOf(retentionDays(ctx)) }
    val speak = rememberSpeaker()
    val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    val pair = rememberLangPair("chat")
    val foreign = if (pair.from != LangData.BASE) pair.from else pair.to
    val items = chatLines.mapIndexed { i, l -> ChatItem("c$i", l.mine, l.translated, l.spoken, l.timeMillis, null, foreign) }.sortedByDescending { it.time }
    var showBig by remember { mutableStateOf<String?>(null) }
    var insightFor by remember { mutableStateOf<ChatItem?>(null) }
    val aiReady = ai != null && gateway != null && ai.enabled && ai.hasKey()
    // When they say a price, show it in your home currency (from the rates saved on this phone).
    val rateStore = remember { com.travelmate.app.money.RateStore(ctx) }
    val rateMap = remember { rateStore.rates() }
    val localCur = remember(country) { com.travelmate.app.logic.CurrencyLogic.currencyOf(country) }
    val homeCur = rateStore.homeCurrency
    fun saveNote(c: ChatItem) {
        scope.launch {
            val db = com.travelmate.app.data.AppDb.get(ctx)
            val ev = com.travelmate.app.logic.MeetingNotes.pick(db.events().all().first(), System.currentTimeMillis())
            message = if (ev == null) "No meeting is on now. Plan one in Trip > Meetings, then you can save lines into its notes."
            else {
                val notes = com.travelmate.app.logic.MeetingNotes.append(ev.notes, "Them: ${c.big}")
                if (notes == null) "Nothing to save." else { db.events().update(ev.copy(notes = notes)); "Saved to the notes of \"${ev.title.removePrefix("Meeting: ")}\"." }
            }
        }
    }
    fun priceLines(c: ChatItem): List<String> =
        if (c.mine || localCur == null) emptyList()
        else com.travelmate.app.logic.Prices.convertAll(c.small, localCur, homeCur, rateMap).ifEmpty { com.travelmate.app.logic.Prices.convertAll(c.big, localCur, homeCur, rateMap) }
            .map { "≈ ${com.travelmate.app.logic.CurrencyLogic.format(it.inHome, homeCur)} $homeCur (${com.travelmate.app.logic.CurrencyLogic.format(it.original, localCur)} $localCur)" }

    if (showBig != null) AlertDialog(
        onDismissRequest = { showBig = null },
        confirmButton = { TextButton(onClick = { showBig = null }) { Text("Close") } },
        text = { Text(showBig!!, fontSize = 40.sp, lineHeight = 48.sp) },
    )
    insightFor?.let { c ->
        if (ai != null && gateway != null) InsightDialog(c.small, c.big, c.lang, country, ai, gateway) { insightFor = null }
    }

    var pastRefresh by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            com.travelmate.app.ui.theme.SectionTitle("Chat history")
        }
        var query by remember { mutableStateOf("") }
        val shownItems = if (query.isBlank()) items else items.filter { com.travelmate.app.logic.ChatLog.matches(query, com.travelmate.app.logic.ChatLog.Line(it.mine, it.big, it.small, it.time)) }
        if (items.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it.take(60) }, label = { Text("Search the conversation") }, modifier = Modifier.weight(1f), singleLine = true)
            TextButton(onClick = {
                message = ShareFile.text(ctx, "conversation.txt", "text/plain",
                    com.travelmate.app.logic.ChatLog.export(items.map { com.travelmate.app.logic.ChatLog.Line(it.mine, it.big, it.small, it.time) }, java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM), java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)),
                    "Travel Buddy conversation") ?: ""
            }) { Text("Export") }
        }
        val todayDate = rememberToday()
        val dayFmt = remember { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "past") { PastConversationsCard(com.travelmate.app.data.ConvKind.CHAT, pastRefresh, ai, gateway, onMessage = { message = it }, onSpeak = { t, code -> speak(t, code)?.let { message = it } }) }
            if (items.isEmpty()) item {
                Text("The Chat you are in now is empty. Go back to Chat to write or talk. Speak and Talk keep their own history on their own tabs.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
            } else if (shownItems.isEmpty()) item { Text("Nothing matches.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)) }
            shownItems.forEachIndexed { i, c ->
                item(key = c.key) {
                    Column {
                        Bubble(
                            mine = c.mine, big = c.big, small = c.small, time = fmt.format(Date(c.time)),
                            onSpeak = if (c.mine) ({ speak(c.big, foreign)?.let { message = it } }) else null,
                            onDelete = c.dbId?.let { id -> { scope.launch { saved.firstOrNull { it.id == id }?.let { dao.delete(it) } } } },
                            onFull = if (c.mine) ({ showBig = c.big }) else null,
                            onInsight = if (!c.mine && aiReady) ({ insightFor = c }) else null,
                            priceLines = priceLines(c), onNote = if (!c.mine) ({ saveNote(c) }) else null,
                        )
                    }
                }
                if (i == shownItems.lastIndex || com.travelmate.app.logic.ChatLog.day(c.time) != com.travelmate.app.logic.ChatLog.day(shownItems[i + 1].time)) {
                    item(key = "d${c.key}") {
                        Text(com.travelmate.app.logic.ChatLog.dayLabel(com.travelmate.app.logic.ChatLog.day(c.time), todayDate, dayFmt), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
            }
        }
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
        AppCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Saved on this phone: ${saved.size}", style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(enabled = saved.isNotEmpty() || chatLines.isNotEmpty(), onClick = { confirmClear = true }) { Text("Clear all (live text and the history of Speak, Talk and Chat)") }
            if (confirmClear) AlertDialog(
                onDismissRequest = { confirmClear = false }, title = { Text("Clear all history?") },
                text = { Text("The conversation on screen and the saved history of Speak, Talk and Chat are deleted from this phone. This cannot be undone.") },
                confirmButton = { TextButton(onClick = {
                    confirmClear = false
                    SessionChat.clear()
                    com.travelmate.app.data.ConversationStore(ctx).also { it.clear(com.travelmate.app.data.ConvKind.SPEAK); it.clear(com.travelmate.app.data.ConvKind.TALK); it.clear(com.travelmate.app.data.ConvKind.CHAT) }
                    scope.launch { dao.deleteAll() }
                    pastRefresh++
                }) { Text("Delete everything") } },
                dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Keep it") } },
            )
            Text("Delete saved text after", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "1 day", 7 to "7 days", 30 to "30 days").forEach { (d, label) ->
                    FilterChip(selected = d == days, onClick = {
                        days = d
                        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_DAYS, d).apply()
                        scope.launch { purgeOldTranscripts(ctx, dao) }
                    }, label = { Text(label) })
                }
            }
        }
    }
}

/** Which half of the conversation tools a tab shows. */
enum class ChatSection { SPEAK, TALK, LOG }

/** Whether replies are spoken, shared by the pages so they never disagree. */
object ChatUi {
    var chosen by androidx.compose.runtime.mutableStateOf("")
    var autoSpeak by androidx.compose.runtime.mutableStateOf(true)
    /** Speak replies slowly (helps people who are not used to your accent). */
    var slow by androidx.compose.runtime.mutableStateOf(false)
    /** Also show the translated reply in big letters, for noisy places. */
    var showReplyBig by androidx.compose.runtime.mutableStateOf(false)
}

@Composable
private fun Bubble(
    mine: Boolean, big: String, small: String, time: String, onSpeak: (() -> Unit)?, onDelete: (() -> Unit)?,
    onFull: (() -> Unit)? = null, onInsight: (() -> Unit)? = null, onCopy: (() -> Unit)? = null, priceLines: List<String> = emptyList(), onNote: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (mine) 20.dp else 4.dp, bottomEnd = if (mine) 4.dp else 20.dp),
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(big, style = MaterialTheme.typography.titleMedium)
                if (small.isNotBlank()) Text(small, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                priceLines.forEach { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (mine) "You · $time" else "Them · $time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (onSpeak != null) IconButton(onClick = onSpeak, modifier = Modifier.padding(0.dp)) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Speak again") }
                    if (onFull != null) IconButton(onClick = onFull) { Icon(Icons.Filled.Fullscreen, "Show them full screen") }
                    if (onInsight != null) IconButton(onClick = onInsight) { Icon(Icons.Filled.AutoAwesome, "What might they mean?") }
                    if (onNote != null) TextButton(onClick = onNote, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)) { Text("Note", style = MaterialTheme.typography.labelMedium) }
                    if (onCopy != null) IconButton(onClick = onCopy) { Icon(Icons.Filled.ContentCopy, "Copy") }
                    if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete") }
                }
            }
        }
    }
}
