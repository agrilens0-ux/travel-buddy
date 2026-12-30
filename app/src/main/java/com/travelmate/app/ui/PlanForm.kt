package com.travelmate.app.ui

import android.app.DatePickerDialog
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.DocumentItem
import com.travelmate.app.logic.PlanFile
import com.travelmate.app.logic.PlanLogic
import com.travelmate.app.logic.PlanType
import com.travelmate.app.logic.RepeatKind
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** A place that can be picked for an item: a saved pin or a saved nearby place. [tag] is a short word for what it is. */
data class PlacePick(val name: String, val lat: Double?, val lon: Double?, val tag: String = "")

/** What the traveller is typing into the Add / Edit form. Held in memory only until Save. */
class PlanDraft(val editingId: Long?, val zone: ZoneId) {
    var type by mutableStateOf(PlanType.MEETING)
    var typeChosen by mutableStateOf(false)
    var title by mutableStateOf("")
    var day by mutableStateOf(LocalDate.now())
    var start by mutableStateOf("")
    var end by mutableStateOf("")
    var zoneId by mutableStateOf(zone.id)
    var repeat by mutableStateOf(RepeatKind.NONE)
    var until by mutableStateOf(LocalDate.now().plusDays(28))
    var leads by mutableStateOf(listOf(PlanLogic.DEFAULT_LEAD))
    var place by mutableStateOf<PlacePick?>(null)
    var placeQuery by mutableStateOf("")
    var confirmation by mutableStateOf("")
    var docIds by mutableStateOf(emptyList<Long>())
    var files by mutableStateOf(emptyList<PlanFile>())
    var notes by mutableStateOf("")
    var leaveAlert by mutableStateOf(false)
    var error by mutableStateOf("")
    var oldStatusKeep by mutableStateOf(false)
}

/** A time box that selects what is in it when tapped, so typing replaces the suggested time instead of being added to it; "1430" becomes 14:30. */
@Composable
private fun TimeField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier) {
    // the text always comes from the form's own state (a copy kept here lost fast keystrokes); only the cursor is kept here
    var sel by remember { mutableStateOf(TextRange(value.length)) }
    var fresh by remember { mutableStateOf(false) }      // just tapped: the first typed characters replace the suggested time
    OutlinedTextField(
        TextFieldValue(value, sel.let { TextRange(it.start.coerceAtMost(value.length), it.end.coerceAtMost(value.length)) }), { n ->
            val typed = PlanLogic.typedOverSuggestion(value, n.text, fresh)
            if (n.text != value) fresh = false           // a tap only moves the cursor: it is not typing yet
            val t = PlanLogic.autoColon(typed)
            sel = if (t == n.text) n.selection else TextRange(t.length)
            onChange(t)
        },
        label = { Text(label) }, singleLine = true,
        modifier = modifier.onFocusChanged { if (it.isFocused) { fresh = true; sel = TextRange(0, value.length) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanForm(
    d: PlanDraft, chipDays: List<LocalDate>, phone: ZoneId, dest: ZoneId, places: List<PlacePick>, hotel: PlacePick?, docs: List<DocumentItem>,
    remind: Boolean, onSave: () -> Unit, onCancel: () -> Unit, onSavePlace: () -> Unit,
) {
    val ctx = LocalContext.current
    var customAmount by remember { mutableStateOf("") }
    var customUnit by remember { mutableStateOf("min") }
    var docsOpen by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            // keep read access so the link still works later; the file itself is never copied or uploaded
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = runCatching {
                ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment ?: "File"
            if (d.files.none { it.uri == uri.toString() }) d.files = d.files + PlanFile(uri.toString(), name)
        }
    }
    val zones = listOf(dest, phone).distinctBy { it.id }
    val q = d.placeQuery.trim()
    val matches = remember(q, places) { (if (q.isEmpty()) places else places.filter { it.name.contains(q, true) }).take(10) }

    AppCard(title = if (d.editingId == null) "New activity" else "Edit activity") {
        OutlinedTextField(d.title, { d.title = it; if (!d.typeChosen && d.editingId == null) d.type = PlanType.guess(it) }, label = { Text("What") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        // paste a booking confirmation (text only, read on the phone, nothing sent): fills the title, reference, day and notes you can still edit
        if (d.editingId == null) {
            var pasteOpen by remember { mutableStateOf(false) }
            var pasted by remember { mutableStateOf("") }
            TextButton(onClick = { pasteOpen = !pasteOpen }, modifier = Modifier.touchTarget()) { Text(if (pasteOpen) "Hide" else "Paste a booking confirmation to fill this in") }
            if (pasteOpen) {
                OutlinedTextField(pasted, { pasted = it.take(4000) }, label = { Text("Paste the confirmation text here") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Button(enabled = pasted.isNotBlank(), onClick = {
                    val r = com.travelmate.app.logic.DocParser.parse(listOf(pasted))
                    r.title?.let { if (d.title.isBlank()) d.title = it }
                    r.reference?.let { d.confirmation = it }
                    r.dateIso?.let { iso -> runCatching { d.day = LocalDate.parse(iso) } }
                    if (r.notes.isNotBlank() && d.notes.isBlank()) d.notes = r.notes.take(300)
                    if (!d.typeChosen) d.type = PlanType.guess(d.title)
                    pasteOpen = false; pasted = ""
                }, modifier = Modifier.touchTarget()) { Text("Fill the form") }
            }
        }

        Text("Day", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            // the next four days are one tap; any other day is "Other date" (14 chips used to fill the screen)
            val quickDays = chipDays.take(4)
            val shown = if (d.day in quickDays) quickDays else (quickDays + d.day).sorted()
            shown.forEach { day ->
                FilterChip(selected = d.day == day, onClick = { d.day = day }, modifier = Modifier.touchTarget(),
                    label = { Text("${day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${day.dayOfMonth}") })
            }
            OutlinedButton(onClick = {
                DatePickerDialog(ctx, { _, y, m, dd -> d.day = LocalDate.of(y, m + 1, dd) }, d.day.year, d.day.monthValue - 1, d.day.dayOfMonth).show()
            }, modifier = Modifier.touchTarget()) { Text("Other date") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.S), modifier = Modifier.fillMaxWidth()) {
            TimeField(d.start, { d.start = it }, "Starts, e.g. 14:30", Modifier.weight(1f))
            TimeField(d.end, { d.end = it }, "Ends (optional)", Modifier.weight(1f))
        }
        val shownZone = zones.firstOrNull { it.id == d.zoneId } ?: zones.first()
        HintText("Times are on the clock of ${if (shownZone.id == dest.id && zones.size > 1) "your destination" else "your phone"} (${shownZone.id.substringAfter('/').replace('_', ' ')}).")
        // the rest is folded away: repeat, reminders, leave alert, booking, files, notes (nothing removed)
        val hasMore = PlanLogic.hasMoreOptions(d.repeat != RepeatKind.NONE, d.leads, d.confirmation, d.docIds.isNotEmpty() || d.files.isNotEmpty(), d.notes, d.leaveAlert)
        var moreOpen by remember(d) { mutableStateOf(d.editingId != null && (hasMore || d.place != null)) }
        OutlinedButton(onClick = { moreOpen = !moreOpen }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text(if (moreOpen) "Hide more details" else "More details: place, length, repeat, reminders, notes") }
        if (!moreOpen && (hasMore || d.place != null)) HintText("Set in More details: " + listOfNotNull(
            "place".takeIf { d.place != null },
            "repeats".takeIf { d.repeat != RepeatKind.NONE }, "reminders".takeIf { d.leads.sorted() != listOf(PlanLogic.DEFAULT_LEAD) },
            "leave alert".takeIf { d.leaveAlert }, "booking".takeIf { d.confirmation.isNotBlank() || d.docIds.isNotEmpty() || d.files.isNotEmpty() }, "notes".takeIf { d.notes.isNotBlank() },
        ).joinToString(", "))
        if (moreOpen) {
        // which clock the times are on is rarely changed, so it lives here (the line above the time fields still names the clock in use)
        if (zones.size > 1) {
            Text("These times are in", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                zones.forEach { z ->
                    FilterChip(selected = d.zoneId == z.id, onClick = { d.zoneId = z.id }, modifier = Modifier.touchTarget(),
                        label = { Text((if (z.id == dest.id) "Destination: " else "Phone: ") + z.id.substringAfter('/').replace('_', ' ') + " (" + PlanLogic.offsetText(z, java.time.Instant.now()) + ")") })
                }
            }
            HintText("Reminders fire at the right moment whichever clock you pick.")
        }
        Text("Type", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            PlanType.entries.forEach { t ->
                FilterChip(selected = d.type == t, onClick = { d.type = t; d.typeChosen = true }, modifier = Modifier.touchTarget(),
                    leadingIcon = { Icon(planIcon(t), null, Modifier.size(18.dp)) }, label = { Text(t.label) })
            }
        }
        Text("Length", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            PlanLogic.DURATIONS.forEach { m ->
                OutlinedButton(onClick = {
                    val s = com.travelmate.app.ai.PlanTime.parse(d.start)
                    if (s != null) d.end = s.plusMinutes(m.toLong()).toString().take(5) else d.error = "Set the start time first."
                }, modifier = Modifier.touchTarget()) { Text(PlanLogic.durationLabel(m.toLong())) }
            }
        }
        Text("Place (optional)", style = MaterialTheme.typography.labelLarge)
        d.place?.let { p ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(p.name + if (p.lat == null) "  (name only)" else "", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { d.place = null; d.leaveAlert = false }, modifier = Modifier.touchTarget()) { Icon(Icons.Filled.Close, null); Text(" Remove") }
            }
        }
        OutlinedTextField(d.placeQuery, { d.placeQuery = it }, label = { Text("Search saved places or type a name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            hotel?.takeIf { q.isEmpty() || it.name.contains(q, true) }?.let { h ->
                FilterChip(selected = d.place?.name == h.name, onClick = { d.place = h }, modifier = Modifier.touchTarget(), label = { Text("My hotel: ${h.name}") })
            }
            matches.filter { it.name != hotel?.name }.forEach { p ->
                FilterChip(selected = d.place?.name == p.name, onClick = { d.place = if (d.place?.name == p.name) null else p }, modifier = Modifier.touchTarget(),
                    label = { Text(p.name + if (p.tag.isNotEmpty()) " (${p.tag})" else "") })
            }
            if (q.isNotEmpty() && places.none { it.name.equals(q, true) })
                FilterChip(selected = false, onClick = { d.place = PlacePick(q, null, null); d.placeQuery = "" }, modifier = Modifier.touchTarget(), label = { Text("Use \"$q\" as the place") })
        }
        if (places.isEmpty()) HintText("No saved places yet. Pin a place on the map and it shows here.")
        TextButton(onClick = onSavePlace, modifier = Modifier.touchTarget()) { Text("Pin a place on the map") }
        Text("Repeat", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            RepeatKind.entries.forEach { k ->
                FilterChip(selected = d.repeat == k, onClick = {
                    d.repeat = k
                    if (k != RepeatKind.NONE) d.until = d.day.plusDays(if (k == RepeatKind.DAILY) 6 else 28)
                }, modifier = Modifier.touchTarget(), label = { Text(k.label) })
            }
        }
        if (d.repeat != RepeatKind.NONE) {
            OutlinedButton(onClick = {
                DatePickerDialog(ctx, { _, y, m, dd -> d.until = LocalDate.of(y, m + 1, dd) }, d.until.year, d.until.monthValue - 1, d.until.dayOfMonth).show()
            }, modifier = Modifier.touchTarget()) {
                Text("Until ${d.until.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${d.until.dayOfMonth} ${d.until.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${d.until.year}")
            }
            HintText("Kept as one rule, not many rows. At most one year.")
        }

        if (remind) {
            Text("Reminders", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                (PlanLogic.LEAD_CHOICES + d.leads).distinct().sorted().forEach { m ->
                    FilterChip(selected = m in d.leads, onClick = { d.leads = PlanLogic.toggleLead(d.leads, m) }, modifier = Modifier.touchTarget(), label = { Text(PlanLogic.leadLabel(m)) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(customAmount, { customAmount = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Custom") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number), modifier = Modifier.weight(1f))
                listOf("min", "hours", "days").forEach { u -> FilterChip(selected = customUnit == u, onClick = { customUnit = u }, modifier = Modifier.touchTarget(), label = { Text(u) }) }
            }
            OutlinedButton(onClick = {
                val m = PlanLogic.customLead(customAmount, customUnit)
                if (m == null) d.error = "A custom reminder is 1 minute to 30 days."
                else { d.error = ""; if (m !in d.leads) d.leads = PlanLogic.toggleLead(d.leads, m); customAmount = "" }
            }, modifier = Modifier.touchTarget()) { Icon(Icons.Filled.Add, null); Text("  Add this reminder") }
            HintText(if (d.leads.isEmpty()) "No reminder will be set." else "You will be reminded: " + d.leads.sortedDescending().joinToString(", ") { PlanLogic.leadLabel(it).lowercase() } + ". Up to ${PlanLogic.MAX_LEADS}.")
        } else HintText("Reminders are off in this mode.")

        if (remind) {
            val can = d.place?.lat != null && hotel != null && hotel.lat != null
            com.travelmate.app.ui.SwitchRow(d.leaveAlert && can, { d.leaveAlert = it }, Modifier.touchTarget(), enabled = can) {
                Text("Remind me when to leave (an estimate)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            HintText(if (can) "Worked out from your hotel to this place, using your saved route when it fits. No live traffic." else "Needs a hotel place and a saved place with a position.")
        }

        Text("Booking", style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(d.confirmation, { d.confirmation = it.take(40) }, label = { Text("Confirmation number (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            d.docIds.forEach { id ->
                FilterChip(selected = true, onClick = { d.docIds = d.docIds - id }, modifier = Modifier.touchTarget(), trailingIcon = { Icon(Icons.Filled.Close, "Remove", Modifier.size(16.dp)) },
                    label = { Text(docs.firstOrNull { it.id == id }?.title ?: "Document") })
            }
            d.files.forEach { f ->
                FilterChip(selected = true, onClick = { d.files = d.files - f }, modifier = Modifier.touchTarget(), trailingIcon = { Icon(Icons.Filled.Close, "Remove", Modifier.size(16.dp)) }, label = { Text(f.name) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            if (docs.isNotEmpty()) OutlinedButton(onClick = { docsOpen = !docsOpen }, modifier = Modifier.touchTarget()) { Text("Link a document") }
            OutlinedButton(onClick = { pick.launch(arrayOf("image/*", "application/pdf")) }, modifier = Modifier.touchTarget()) { Icon(Icons.Filled.AttachFile, null); Text(" Attach a file") }
        }
        if (docsOpen) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            docs.filter { it.id !in d.docIds }.forEach { doc -> FilterChip(selected = false, onClick = { d.docIds = d.docIds + doc.id; docsOpen = false }, modifier = Modifier.touchTarget(), label = { Text(doc.title) }) }
        }
        HintText("A link only: the document or file stays where it is. Nothing is uploaded.")

        OutlinedTextField(d.notes, { d.notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
        }
        if (d.error.isNotEmpty()) Text(d.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        PlanGoldButton(if (d.editingId == null) "Save activity" else "Save changes", onClick = onSave)
        TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Cancel") }
    }
}
