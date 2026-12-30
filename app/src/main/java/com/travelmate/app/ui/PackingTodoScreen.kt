package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.PackingItem
import com.travelmate.app.data.TripReadyStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.docs.TaskReminders
import com.travelmate.app.logic.Bag
import com.travelmate.app.logic.LinkKind
import com.travelmate.app.logic.Packing
import com.travelmate.app.logic.PackMeta
import com.travelmate.app.logic.PackPlan
import com.travelmate.app.logic.PackTemplate
import com.travelmate.app.logic.TemplateItem
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripMath
import com.travelmate.app.logic.TripPurpose
import com.travelmate.app.logic.WeatherLogic
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Packing and To-do for the active trip. The items stay in the existing packing table and are tied to the trip by a link (no copies).
 * Quantity, weight, bag and reminder are kept beside them (TripReadyStore), so there is no database change.
 */
@Composable
fun PackingScreen(db: AppDb) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = db.packing()
    val all by dao.all().collectAsState(initial = emptyList())
    val store = remember { TripStore(ctx) }
    val ready = remember { TripReadyStore(ctx) }
    val today = rememberToday()
    var tick by remember { mutableIntStateOf(0) }
    val active = remember(tick) { store.active(today) }
    val trip = active ?: Trip(id = "none", name = "")
    val links = remember(tick, all) { store.links() }
    val metas = remember(tick, all) { ready.packMeta() }
    var kind by remember { mutableStateOf(Packing.PACK) }
    var newText by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PackingItem?>(null) }
    var tplName by remember { mutableStateOf("") }
    val askNotify = rememberNotifyAsker()
    val tpls = remember(tick) { ready.templates() }
    val limits = remember(tick, trip.id) { ready.limits(trip.id) }
    var cabinLimit by remember(trip.id) { mutableStateOf(limits.first?.toString()?.removeSuffix(".0").orEmpty()) }
    var checkedLimit by remember(trip.id) { mutableStateOf(limits.second?.toString()?.removeSuffix(".0").orEmpty()) }
    val cached = remember { WeatherStore.cached(ctx)?.first.orEmpty() }

    // this trip's items: linked to it, or linked to none while it is the active trip (TripMath rules)
    val mine = remember(all, links, trip.id, kind) {
        if (active == null) all.filter { it.kind == kind }
        else all.filter { it.kind == kind && links.tripOf(LinkKind.PACKING, it.id).let { o -> o == trip.id || (o == null) } }
    }
    val (done, total) = TripMath.packingProgress(mine)
    fun metaOf(p: PackingItem) = metas[PackPlan.metaKey(trip.id, p.kind, p.text)] ?: PackMeta()

    suspend fun addItem(group: String, text: String, m: PackMeta, k: String) {
        val id = dao.insert(PackingItem(kind = k, category = group, text = text))
        if (active != null) store.link(LinkKind.PACKING, id, trip.id)
        if (m != PackMeta()) ready.putMeta(PackPlan.metaKey(trip.id, k, text), m)
    }

    editing?.let { p -> EditItemDialog(p, metaOf(p), isTask = kind == Packing.HOME, onDismiss = { editing = null }, onSave = { text, m ->
        scope.launch {
            if (text != p.text) { TaskReminders.cancel(ctx, p.id); dao.delete(p); val id = dao.insert(p.copy(id = 0, text = text)); if (active != null) store.link(LinkKind.PACKING, id, trip.id); m.remindAt?.let { TaskReminders.schedule(ctx, id, it) }; ready.putMeta(PackPlan.metaKey(trip.id, p.kind, p.text), null); ready.putMeta(PackPlan.metaKey(trip.id, p.kind, text), m) }
            else ready.putMeta(PackPlan.metaKey(trip.id, p.kind, p.text), m)
            editing = null; tick++
        }
    }) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Packing and to-do", (if (active != null) active.name + ": " else "") + if (kind == Packing.PACK) "what to take" else "things to do before you go", com.travelmate.app.ui.theme.PageIcons.Packing)
        }
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == Packing.PACK, onClick = { kind = Packing.PACK; msg = "" }, label = { Text("Packing list") }, modifier = Modifier.touchTarget())
                    FilterChip(selected = kind == Packing.HOME, onClick = { kind = Packing.HOME; msg = "" }, label = { Text("Before you leave") }, modifier = Modifier.touchTarget())
                }
                Text(if (total == 0) (if (kind == Packing.PACK) "No list yet" else "No tasks yet") else "$done of $total ticked", style = MaterialTheme.typography.titleSmall)
                if (total > 0) LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth(), color = BrandNow.gold)
                if (kind == Packing.PACK) {
                    val days = trip.dayCount
                    HintText("Suggested from " + listOfNotNull(
                        trip.country.takeIf { it.isNotBlank() }?.let { com.travelmate.app.lang.LangData.countryName(it) },
                        if (days > 0) "$days days" else "a week (no dates yet)", trip.purpose.label.lowercase(),
                        if (cached.isNotEmpty()) "the saved forecast" else "no saved forecast (open Weather once online to add it)",
                    ).joinToString(", ") + ".")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            scope.launch {
                                val missing = PackPlan.missing(PackPlan.suggest(trip.country, days, trip.purpose, trip.adults, trip.children, cached), mine.map { it.text })
                                missing.forEach { addItem(it.group, it.text, PackMeta(it.qty, it.weightG, it.bag), Packing.PACK) }
                                msg = if (missing.isEmpty()) "Everything suggested is already on your list." else "Added ${missing.size} suggested items. Quantities and weights are typical: edit them."
                                tick++
                            }
                        }, modifier = Modifier.touchTarget()) { Text(if (mine.isEmpty()) "Suggest my list" else "Add missing suggestions") }
                        if (mine.isNotEmpty() && more) OutlinedButton(onClick = { scope.launch { dao.uncheckAll(kind); tick++ } }, modifier = Modifier.touchTarget()) { Text("Untick all") }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            scope.launch {
                                val std = PackPlan.beforeYouLeave(trip.purpose)
                                val extra = Packing.homeTemplate(com.travelmate.app.logic.TravelMode.BUSINESS.takeIf { trip.purpose == TripPurpose.BUSINESS } ?: com.travelmate.app.logic.TravelMode.HOLIDAY)
                                    .filterKeys { it == "Home" || it == "People" }.mapValues { e -> e.value.filter { !it.contains("6 months") } }
                                val have = mine.map { it.text }
                                val now = System.currentTimeMillis()
                                PackPlan.missing(std.map { com.travelmate.app.logic.PackSuggestion(it.group, it.text) }, have).forEach { s ->
                                    val d = std.first { it.text == s.text }.daysBefore
                                    addItem(s.group, s.text, PackMeta(remindAt = null), Packing.HOME)
                                }
                                extra.forEach { (g, l) -> l.filter { it.trim().lowercase() !in have.map { h -> h.trim().lowercase() } }.forEach { addItem(g, it, PackMeta(), Packing.HOME) } }
                                msg = "Added the standard tasks. Tap Remind me on a task to get a notification."
                                tick++
                            }
                        }, modifier = Modifier.touchTarget()) { Text(if (mine.isEmpty()) "Add the standard tasks" else "Add missing tasks") }
                        if (mine.isNotEmpty() && more) OutlinedButton(onClick = { scope.launch { dao.uncheckAll(kind); tick++ } }, modifier = Modifier.touchTarget()) { Text("Untick all") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newText, { newText = it.take(80) }, label = { Text(if (kind == Packing.PACK) "Add your own item" else "Add your own task") }, modifier = Modifier.weight(1f), singleLine = true)
                    TextButton(enabled = newText.isNotBlank(), onClick = { val k0 = kind; scope.launch { addItem(PackPlan.G_MINE, newText.trim(), PackMeta(), k0); newText = ""; msg = ""; tick++ } }, modifier = Modifier.touchTarget()) { Text("Add") }
                }
                if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
            }
        }
        item { TextButton(onClick = { more = !more }, modifier = Modifier.touchTarget()) { Text(if (more) "Fewer options" else "More: luggage weight, templates, clear list") } }
        if (kind == Packing.PACK && mine.isNotEmpty() && more) item {
            val t = PackPlan.totals(mine.map { metaOf(it) })
            AppCard(title = "Luggage weight") {
                Text("Cabin ${PackPlan.kg(t.cabinG)}  |  Checked ${PackPlan.kg(t.checkedG)}  |  Total ${PackPlan.kg(t.totalG)}", style = MaterialTheme.typography.titleSmall)
                if (t.unweighed > 0) HintText("${t.unweighed} of ${mine.size} items have no weight yet, so the totals are low. Tap Edit on an item to set quantity, weight and bag.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(cabinLimit, { cabinLimit = it.take(5) }, label = { Text("Cabin limit (kg)") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(checkedLimit, { checkedLimit = it.take(5) }, label = { Text("Checked limit (kg)") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                val cl = cabinLimit.replace(',', '.').toDoubleOrNull(); val kl = checkedLimit.replace(',', '.').toDoubleOrNull()
                PackPlan.limitText(t.cabinG, cl)?.let { Text("Cabin: $it", style = MaterialTheme.typography.bodyMedium, color = if (it.contains("OVER")) MaterialTheme.colorScheme.error else BrandNow.gold) }
                PackPlan.limitText(t.checkedG, kl)?.let { Text("Checked: $it", style = MaterialTheme.typography.bodyMedium, color = if (it.contains("OVER")) MaterialTheme.colorScheme.error else BrandNow.gold) }
                TextButton(onClick = { ready.setLimits(trip.id, cl, kl); msg = "Limits saved." }, modifier = Modifier.touchTarget()) { Text("Save limits") }
                HintText("Type the allowance on YOUR ticket: it differs by airline and fare, so the app does not assume one.")
            }
        }
        if (kind == Packing.PACK && more) item {
            AppCard(title = "Templates") {
                HintText("Save this list to use on another trip, or load one you saved.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(tplName, { tplName = it.take(40) }, label = { Text("Template name") }, modifier = Modifier.weight(1f), singleLine = true)
                    TextButton(enabled = tplName.isNotBlank() && mine.isNotEmpty(), onClick = {
                        val t = PackTemplate(tplName, mine.map { p -> metaOf(p).let { m -> TemplateItem(p.category, p.text, m.qty, m.weightG, m.bag) } })
                        val saved = PackPlan.saveTemplate(tpls, t)
                        if (saved != null) { ready.saveTemplates(saved); msg = "Saved template \"${tplName.trim()}\" with ${mine.size} items."; tplName = ""; tick++ }
                    }, modifier = Modifier.touchTarget()) { Text("Save") }
                }
                if (tpls.isEmpty()) HintText("No templates yet.")
                else LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tpls) { t ->
                        FilterChip(selected = false, onClick = {
                            scope.launch {
                                val adds = PackPlan.templateAdds(t, mine.map { it.text })
                                adds.forEach { addItem(it.group, it.text, PackMeta(it.qty, it.weightG, it.bag), Packing.PACK) }
                                msg = "Loaded \"${t.name}\": ${adds.size} new items."; tick++
                            }
                        }, label = { Text("Load ${t.name}") }, modifier = Modifier.touchTarget())
                    }
                }
                tpls.forEach { t -> TextButton(onClick = { ready.saveTemplates(tpls.filter { it.name != t.name }); tick++ }, modifier = Modifier.touchTarget()) { Text("Delete template ${t.name}") } }
            }
        }
        mine.groupBy { it.category }.forEach { (cat, rows) ->
            item(key = "cat$cat$kind") {
                AppCard(title = cat) {
                    rows.forEach { p ->
                        val m = metaOf(p)
                        Column(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(p.done, { scope.launch { dao.setDone(p.id, it); if (it) TaskReminders.cancel(ctx, p.id); tick++ } })
                                Column(Modifier.weight(1f)) {
                                    Text(p.text)
                                    val bits = buildList {
                                        if (kind == Packing.PACK) { if (m.qty > 1) add("x${m.qty}"); if (m.weightG > 0) add(PackPlan.kg(m.weightG.toLong()) + (if (m.qty > 1) " each" else "")); add(m.bag.label) }
                                        else m.remindAt?.let { add("Reminder " + DateTimeFormatter.ofPattern("d MMM HH:mm").format(java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))) }
                                    }
                                    if (bits.isNotEmpty()) Text(bits.joinToString(" | "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                if (kind == Packing.HOME) TextButton(onClick = {
                                    scope.launch {
                                        val key = PackPlan.metaKey(trip.id, p.kind, p.text)
                                        if (m.remindAt != null) { TaskReminders.cancel(ctx, p.id); ready.putMeta(key, m.copy(remindAt = null)); msg = "Reminder removed." }
                                        else {
                                            val d = PackPlan.beforeYouLeave(trip.purpose).firstOrNull { it.text == p.text }?.daysBefore ?: 1
                                            val at = PackPlan.reminderAt(trip, d, System.currentTimeMillis())
                                            if (at == null) msg = "Set the trip's start date (in My trips) to get reminders: I remind you the right number of days before it."
                                            else { askNotify(); TaskReminders.schedule(ctx, p.id, at); ready.putMeta(key, m.copy(remindAt = at)); msg = "I will remind you on " + DateTimeFormatter.ofPattern("d MMM 'at' HH:mm").format(java.time.Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())) + "." }
                                        }
                                        tick++
                                    }
                                }, modifier = Modifier.touchTarget()) { Text(if (m.remindAt != null) "Cancel reminder" else "Remind me") }
                                TextButton(onClick = { editing = p }, modifier = Modifier.touchTarget()) { Text("Edit") }
                                TextButton(onClick = {
                                    scope.launch { TaskReminders.cancel(ctx, p.id); ready.putMeta(PackPlan.metaKey(trip.id, p.kind, p.text), null); store.unlink(LinkKind.PACKING, p.id); dao.delete(p); tick++ }
                                }, modifier = Modifier.touchTarget()) { Text("Remove") }
                            }
                        }
                    }
                }
            }
        }
        if (mine.isNotEmpty() && more) item {
            TextButton(onClick = { scope.launch { mine.forEach { TaskReminders.cancel(ctx, it.id); store.unlink(LinkKind.PACKING, it.id); ready.putMeta(PackPlan.metaKey(trip.id, it.kind, it.text), null); dao.delete(it) }; tick++ } }, modifier = Modifier.touchTarget()) { Text("Clear this list") }
        }
    }
}

@Composable
private fun EditItemDialog(p: PackingItem, m: PackMeta, isTask: Boolean, onDismiss: () -> Unit, onSave: (String, PackMeta) -> Unit) {
    var text by remember { mutableStateOf(p.text) }
    var qty by remember { mutableStateOf(m.qty.toString()) }
    var grams by remember { mutableStateOf(if (m.weightG > 0) m.weightG.toString() else "") }
    var bag by remember { mutableStateOf(m.bag) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isTask) "Edit task" else "Edit item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it.take(80) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (!isTask) {
                    OutlinedTextField(qty, { qty = it.filter(Char::isDigit).take(2) }, label = { Text("Quantity") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(grams, { grams = it.filter(Char::isDigit).take(5) }, label = { Text("Weight of one piece (grams)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Bag.entries.forEach { b -> FilterChip(selected = bag == b, onClick = { bag = b }, label = { Text(b.label + " bag") }, modifier = Modifier.touchTarget()) } }
                }
            }
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSave(text.trim(), m.copy(qty = (qty.toIntOrNull() ?: 1).coerceIn(1, 99), weightG = grams.toIntOrNull() ?: 0, bag = bag)) }, modifier = Modifier.touchTarget()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.touchTarget()) { Text("Cancel") } },
    )
}
