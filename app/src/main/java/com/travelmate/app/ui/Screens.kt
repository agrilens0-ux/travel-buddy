package com.travelmate.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.Event
import com.travelmate.app.data.EventDao
import com.travelmate.app.data.Expense
import com.travelmate.app.data.ExpenseDao
import com.travelmate.app.data.VaultDao
import com.travelmate.app.data.VaultItem
import com.travelmate.app.logic.Splitter
import java.text.DateFormat
import java.util.Date
import androidx.compose.material.icons.filled.Mic
import kotlinx.coroutines.launch

@Composable
fun ExpensesScreen(
    dao: ExpenseDao,
    approx: (Long, String) -> String? = { _, _ -> null },
    defaultCurrency: String = "USD",
    rates: Map<String, Double> = emptyMap(),
    home: String = "USD",
    /** The groups database. Left out (null) in the decoy, where groups must never show; then the "send to group" parts are hidden. */
    groupDb: com.travelmate.app.data.AppDb? = null,
    /** Opens another tab, for example ("Money", "Group"). */
    onOpen: (String, String) -> Unit = { _, _ -> },
) {
    val allItems by dao.all().collectAsState(initial = emptyList())
    val groupList by (groupDb?.groups()?.groups() ?: kotlinx.coroutines.flow.flowOf(emptyList<com.travelmate.app.data.TravelGroup>())).collectAsState(initial = emptyList())
    val peopleCtx = androidx.compose.ui.platform.LocalContext.current
    val decoy = groupDb == null          // the decoy must never read or write the real names, headings, budgets, allowance or receipt photos
    val peopleStore = remember { com.travelmate.app.money.PeopleStore(peopleCtx, decoy) }
    var savedNames by remember { mutableStateOf(peopleStore.names) }
    var links by remember { mutableStateOf(peopleStore.links) }
    var sendTarget by remember { mutableStateOf<Pair<Expense, String?>?>(null) }
    var sendNote by remember { mutableStateOf("") }
    var alsoGroup by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var payment by rememberSaveable { mutableStateOf("") }
    val tripCtx = androidx.compose.ui.platform.LocalContext.current
    // headings ("ledgers"): which one is shown (null = all), which one a new expense goes under, and the ones created but still empty
    val ledgerStore = remember { com.travelmate.app.money.LedgerStore(tripCtx, decoy) }
    var created by remember { mutableStateOf(ledgerStore.created) }
    val headings = remember(allItems, created) { com.travelmate.app.logic.Ledgers.names(allItems, created) }
    // the active trip's expense folder is what Money opens on, so it shows the same ledger as the Trip dashboard (the decoy has no trips)
    val tripStore = remember { com.travelmate.app.data.TripStore(tripCtx, decoy = groupDb == null) }
    val activeTrip = remember { tripStore.active() }
    val tripHeading = activeTrip?.ledger?.takeIf { it.isNotBlank() }
    val tripCur = remember { activeTrip?.country?.let { com.travelmate.app.logic.CurrencyLogic.currencyOf(it) } }
    var selected by rememberSaveable { mutableStateOf<String?>(tripHeading) }
    var formLedger by remember { mutableStateOf(tripHeading ?: ledgerStore.last) }
    var newHeading by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf("Add") }
    // arriving from the Group tab ("see where it came from"): show that heading's history
    androidx.compose.runtime.LaunchedEffect(Unit) {
        CrossTab.heading?.let { h -> CrossTab.heading = null; selected = h; mode = "History" }
    }
    val items = remember(allItems, selected) { com.travelmate.app.logic.Ledgers.filter(allItems, selected) }
    val tripState = remember { TripState(tripCtx) }
    // the "all folders" budget and the allowance live in the trip settings; the decoy keeps its own copy in its own headings file
    fun allBudget(): Double = if (decoy) (ledgerStore.budgetFor("All headings")?.amount ?: 0.0) else tripState.budget
    fun setAllBudget(v: Double) { if (decoy) ledgerStore.setBudget("All headings", home, v.takeIf { it > 0 }) else tripState.budget = v }
    var allowText by remember { mutableStateOf(if (decoy) "" else tripState.allowance) }
    var showAllow by remember { mutableStateOf(false) }
    var dailyIn by remember { mutableStateOf(com.travelmate.app.logic.Allowance.decode(allowText).dailyHome.takeIf { it > 0 }?.let { Splitter.format(Math.round(it * 100)) } ?: "") }
    var foodIn by remember { mutableStateOf(com.travelmate.app.logic.Allowance.decode(allowText).caps[com.travelmate.app.logic.Cat.FOOD]?.let { Splitter.format(Math.round(it * 100)) } ?: "") }
    var transIn by remember { mutableStateOf(com.travelmate.app.logic.Allowance.decode(allowText).caps[com.travelmate.app.logic.Cat.TRANSPORT]?.let { Splitter.format(Math.round(it * 100)) } ?: "") }
    val scope = rememberCoroutineScope()
    // the form survives a rotation or the app being restarted by the phone
    var title by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    // a new expense starts in the trip's currency, else the one used last, else the phone's country, else home
    var currency by rememberSaveable { mutableStateOf(com.travelmate.app.logic.CurrencyPick.initial(tripCur, ledgerStore.lastCurrency, defaultCurrency, home)) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var yesterday by rememberSaveable { mutableStateOf(false) }
    var savedMsg by remember { mutableStateOf("") }
    var deleteAsk by remember { mutableStateOf<Expense?>(null) }
    // editing a saved expense: the Add form, prefilled (only the id is kept across a rotation)
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editing = remember(allItems, editingId) { editingId?.let { id -> allItems.firstOrNull { it.id == id } } }
    var paidBy by rememberSaveable { mutableStateOf("Me") }
    var people by rememberSaveable { mutableStateOf("Me") }
    var business by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var scanning by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf<com.travelmate.app.logic.Cat?>(null) }
    var fee by rememberSaveable { mutableStateOf("") }
    var hasReceipt by remember { mutableStateOf(false) }
    var keepPhoto by remember { mutableStateOf(true) }
    var viewReceipt by remember { mutableStateOf<Long?>(null) }
    var budgetDialog by remember { mutableStateOf(false) }
    var budgetTick by remember { mutableStateOf(0) }
    val rateStore = remember { com.travelmate.app.money.RateStore(ctx) }
    androidx.compose.runtime.LaunchedEffect(Unit) { com.travelmate.app.money.ReceiptStore.discardPending(ctx) }   // a photo left over from an unfinished add

    // Scan a receipt: the total, shop name and currency are read on the phone, and the photo is deleted straight away.
    fun scan(uri: android.net.Uri, cleanup: java.io.File?) {
        scanning = true; heard = "Reading the receipt…"; error = ""
        scope.launch {
            try {
                val blocks = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.travelmate.app.ocr.Ocr.read(ctx, uri, com.travelmate.app.ocr.Ocr.Script.LATIN) }
                val r = com.travelmate.app.logic.ReceiptParser.parse(blocks)
                if (r.total == null) heard = "Could not find a total on that photo. Try again, or type it in."
                else {
                    amount = r.total
                    if (title.isBlank()) r.merchant?.let { title = it }
                    r.currency?.let { currency = it }
                    if (!decoy && keepPhoto) hasReceipt = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.travelmate.app.money.ReceiptStore.stashPending(ctx, uri) }
                    heard = "Receipt read: total ${r.total}${r.currency?.let { " $it" } ?: ""}. Check it, then tap Save expense."
                }
            } catch (e: Exception) { heard = "Could not read that photo (${e.javaClass.simpleName})." }
            finally { cleanup?.delete(); scanning = false }
        }
    }
    var pendingShot by remember { mutableStateOf<java.io.File?>(null) }
    val takeShot = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingShot; pendingShot = null
        if (ok && f != null) scan(androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f), f) else f?.delete()
    }
    val pickShot = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) scan(uri, null) }

    // Say it instead of typing it: "lunch 500 dong split with Raj". The form is filled in and you check it.
    val voice = rememberVoiceInput(
        prompt = "Say what you spent",
        onResult = { text ->
            val d = com.travelmate.app.logic.VoiceParser.parse(text, currency)
            if (d == null) { heard = "Heard: \"$text\". Say an amount too, like \"lunch 500 dong\"."; error = "" }
            else {
                title = d.title; amount = Splitter.format(d.amountMinor); currency = d.currency
                paidBy = d.paidBy; people = d.people.joinToString(", ")
                heard = "Heard: \"$text\". Check the details, then tap Save expense."; error = ""
            }
        },
        onError = { error = it },
    )

    // ---- rename / delete a heading, and send an expense to a group ----
    if (renaming && selected != null) {
        val from = selected!!
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { renaming = false }, title = { Text("Rename \"$from\"") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(renameText, { renameText = it.take(com.travelmate.app.logic.Ledgers.MAX_LEN) }, label = { Text("New name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("All expenses under \"$from\" move to the new name. If the new name already exists, the two folders become one.", style = MaterialTheme.typography.bodySmall)
                    if (renameError.isNotEmpty()) Text(renameError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val problem = com.travelmate.app.logic.Ledgers.renameProblem(from, renameText)
                    if (problem != null) renameError = problem
                    else {
                        val changed = com.travelmate.app.logic.Ledgers.renamed(allItems, from, renameText, headings)
                        val target = com.travelmate.app.logic.Ledgers.canonical(renameText, headings.filterNot { it.equals(from, true) }) ?: from
                        scope.launch { dao.updateAll(changed) }
                        ledgerStore.renamed(from, target); created = ledgerStore.created
                        if (!decoy) com.travelmate.app.logic.Ledgers.retargetTrips(tripStore.list(), from, target).forEach { tripStore.put(it) }      // a trip keeps pointing at its heading
                        if (formLedger.equals(from, true)) formLedger = target
                        selected = target; renaming = false
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    if (deleting && selected != null) {
        val name = selected!!
        val n = com.travelmate.app.logic.Ledgers.filter(allItems, name).size
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleting = false }, title = { Text("Delete the folder \"$name\"?") },
            text = { Text(if (n == 0) "It has no expenses." else "Its $n expense${if (n == 1) "" else "s"} will move to Personal. Nothing is lost.") },
            confirmButton = {
                TextButton(onClick = {
                    val moved = com.travelmate.app.logic.Ledgers.movedToPersonal(allItems, name)
                    scope.launch { dao.updateAll(moved) }
                    ledgerStore.removed(name); created = ledgerStore.created
                    if (!decoy) com.travelmate.app.logic.Ledgers.retargetTrips(tripStore.list(), name, "").forEach { tripStore.put(it) }
                    if (formLedger.equals(name, true)) formLedger = com.travelmate.app.logic.Ledgers.DEFAULT
                    selected = null; deleting = false
                }) { Text(if (n == 0) "Delete" else "Move to Personal and delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Keep it") } },
        )
    }
    if (budgetDialog) {
        val sc = selected
        val cur = if (sc == null) allBudget().takeIf { it > 0 } else ledgerStore.budgetFor(sc)?.let { com.travelmate.app.logic.Budgets.inHome(it, home, rates) }
        com.travelmate.app.ui.BudgetDialog(sc ?: "all folders", home, cur, onSave = { v ->
            if (sc == null) setAllBudget(v ?: 0.0) else ledgerStore.setBudget(sc, home, v)
            budgetTick++
        }, onClose = { budgetDialog = false })
    }
    viewReceipt?.let { id ->
        val bmp = remember(id) { com.travelmate.app.money.ReceiptStore.load(ctx, id) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewReceipt = null }, title = { Text("Receipt photo") },
            text = {
                if (bmp == null) Text("The photo could not be opened.")
                else androidx.compose.foundation.Image(bmp.asImageBitmap(), "Receipt photo", Modifier.fillMaxWidth().heightIn(max = 420.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            },
            confirmButton = { TextButton(onClick = { viewReceipt = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { com.travelmate.app.money.ReceiptStore.delete(ctx, id); viewReceipt = null }) { Text("Remove photo", color = MaterialTheme.colorScheme.error) } },
        )
    }
    deleteAsk?.let { e ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteAsk = null }, title = { Text("Delete \"${e.title}\"?") },
            text = { Text("${Splitter.format(e.amountMinor)} ${e.currency}. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { dao.delete(e) }; if (!decoy) com.travelmate.app.money.ReceiptStore.delete(ctx, e.id)
                    peopleStore.links = com.travelmate.app.logic.GroupBridge.forget(peopleStore.links, e.id); links = peopleStore.links
                    if (editingId == e.id) { editingId = null; title = ""; amount = ""; category = null; people = "Me"; paidBy = "Me"; payment = ""; business = false; mode = "History" }
                    deleteAsk = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteAsk = null }) { Text("Keep it") } },
        )
    }
    val gdb = groupDb
    sendTarget?.let { (ex, first) ->
        if (gdb != null) SendToGroupDialog(gdb, ex, groupList, first) { note -> sendTarget = null; if (note != null) { sendNote = note; links = peopleStore.links } }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(com.travelmate.app.ui.theme.Space.Between)) {
        item {
            // The tabs above (Expenses, Split, Currency) are the only row of tabs. Here is just a light line: the page you are on, History, and More.
            var moreMenu by remember { mutableStateOf(false) }
            val labels = mapOf("Add" to "Add an expense", "History" to "History", "Settle" to "Who pays whom", "Summary" to "Summary", "Report" to "Report")
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                if (mode == "Add") Text("Add an expense", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium)
                else TextButton(onClick = { mode = "Add" }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("\u2039 Add an expense") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (mode != "History") TextButton(onClick = { mode = "History" }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("History", maxLines = 1, softWrap = false) }
                    if (mode != "Report") TextButton(onClick = { mode = "Report" }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Report", maxLines = 1, softWrap = false) }
                    androidx.compose.foundation.layout.Box {
                        TextButton(onClick = { moreMenu = true }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("More \u25BE", maxLines = 1, softWrap = false) }
                        androidx.compose.material3.DropdownMenu(moreMenu, { moreMenu = false }) {
                            listOf("Settle", "Summary").filter { it != mode }.forEach { key ->
                                androidx.compose.material3.DropdownMenuItem(text = { Text(labels.getValue(key)) }, onClick = { mode = key; moreMenu = false })
                            }
                            if (groupDb != null) androidx.compose.material3.DropdownMenuItem(text = { Text("Insights: charts by category") }, onClick = { moreMenu = false; onOpen("Money", "Insights") })
                        }
                    }
                }
            }
            if (mode != "Add") Text(labels[mode] ?: mode, style = MaterialTheme.typography.titleMedium)
            // who owes whom, in one line (before: Expenses, More, Who pays whom): tap to see the full list
            if (mode == "Add") {
                val owing = remember(items) { Splitter.settle(items) }
                if (owing.isNotEmpty()) {
                    val first = owing.first()
                    TextButton(onClick = { mode = "Settle" }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
                        Text("Who owes: ${first.from} pays ${first.to} ${Splitter.format(first.amountMinor)} ${first.currency}" + (if (owing.size > 1) " and ${owing.size - 1} more" else "") + "  ›", maxLines = 2)
                    }
                }
            }
        }
        item {
            val sc = selected
            val budgetHome = remember(sc, budgetTick, rates, home, created) {
                if (sc == null) allBudget().takeIf { it > 0 } else ledgerStore.budgetFor(sc)?.let { com.travelmate.app.logic.Budgets.inHome(it, home, rates) }
            }
            val ov = remember(allItems, sc, home, rates, budgetHome) { com.travelmate.app.logic.MoneyOverview.build(allItems, sc, home, rates, budgetHome) }
            val age = rateStore.ageDays()
            if (mode != "Summary") {
                // today and the trip total, always in view where you add; tap for the full overview
                val stripLabel = when { sc == null -> "All folders"; activeTrip != null && sc.equals(tripHeading, true) -> "This trip"; else -> sc }
                com.travelmate.app.ui.MoneyTotalsStrip(ov, home, stripLabel, onClick = { mode = "Summary" })
            } else {
                val scopeLabel = when { sc == null -> "All folders"; activeTrip != null && sc.equals(tripHeading, true) -> (if (sc.equals(activeTrip.name, true)) "$sc (your trip)" else "$sc (your trip: ${activeTrip.name})"); else -> sc }
                val ratesNote = if (rates.isEmpty()) "No exchange rates saved yet, so amounts in other currencies are listed separately."
                    else com.travelmate.app.logic.RateAge.text(age) + " (" + com.travelmate.app.logic.RateAge.dateLabel(rateStore.fetchedAtMillis()) + "). Each expense keeps the rate saved when it was added."
                com.travelmate.app.ui.MoneyOverviewCard(ov, home, scopeLabel, ratesNote, onBudget = { budgetDialog = true })
            }
        }
        if (mode != "Add") item {
            val sums = com.travelmate.app.logic.Ledgers.totals(allItems, home, rates, created)
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "led-all") {
                    androidx.compose.material3.FilterChip(selected = selected == null, onClick = { selected = null }, label = { Text("All (${com.travelmate.app.logic.CurrencyLogic.format(sums.sumOf { it.total }, home)} $home)") })
                }
                items(sums, key = { "led-${it.name}" }) { l ->
                    androidx.compose.material3.FilterChip(selected = selected.equals(l.name, true), onClick = { selected = l.name; formLedger = l.name },
                        label = { Text("${l.name} (${com.travelmate.app.logic.CurrencyLogic.format(l.total, home)} $home)") })
                }
            }
            if (selected != null) {
                Text("Showing only \"$selected\". Totals, allowance and who pays whom use this folder only.", style = MaterialTheme.typography.bodySmall)
                if (!com.travelmate.app.logic.Ledgers.isFixed(selected!!)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { renameText = selected!!; renameError = ""; renaming = true }) { Text("Rename this folder") }
                    TextButton(onClick = { deleting = true }) { Text("Delete this folder", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        if (sendNote.isNotEmpty()) item { Text(sendNote, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        if (mode == "Summary") item {
            val sm = remember(items, home, rates) { com.travelmate.app.logic.ExpenseSummary.build(items, home, rates) }
            fun money(v: Double) = com.travelmate.app.logic.CurrencyLogic.format(v, home) + " " + home
            com.travelmate.app.ui.theme.AppCard(title = "Summary" + (selected?.let { ": $it" } ?: ": all folders")) {
                com.travelmate.app.ui.theme.HintText("In $home, at the rate saved with each expense (or today's saved rates for older ones). Paying a friend back is not counted.")
                if (sm.count == 0) Text("Nothing spent yet.")
                else {
                    Text("${sm.count} expense${if (sm.count == 1) "" else "s"}, total ${money(sm.total)}", style = MaterialTheme.typography.titleMedium)
                    if (sm.notConverted.isNotEmpty()) Text("Not added in (no $home rate known): " + sm.notConverted.entries.joinToString(", ") { "${Splitter.format(it.value)} ${it.key}" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Text("Business ${money(sm.business)}  |  Personal ${money(sm.personal)}", style = MaterialTheme.typography.bodyMedium)
                    Text("By folder", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    sm.byLedger.forEach { (n, v) -> Text("$n: ${money(v)}", style = MaterialTheme.typography.bodySmall) }
                    Text("By category", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    sm.byCategory.forEach { (n, v) -> Text("$n: ${money(v)}", style = MaterialTheme.typography.bodySmall) }
                    Text("By payment method", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    sm.byPayment.forEach { (n, v) -> Text("$n: ${money(v)}", style = MaterialTheme.typography.bodySmall) }
                    Text("By day", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    sm.byDay.take(14).forEach { (d, v) -> Text("${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())} ${d.year}: ${money(v)}", style = MaterialTheme.typography.bodySmall) }
                    if (sm.byDay.size > 14) Text("Showing the latest 14 days.", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (mode == "Add") item {
          com.travelmate.app.ui.theme.AppCard {
            val whatFor = remember { androidx.compose.ui.focus.FocusRequester() }
            if (heard.isNotEmpty()) Text(heard, style = MaterialTheme.typography.bodySmall)
            if (editing != null) Text("Changing a saved expense", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            // 1. the amount: the big number, the pad under it, the currency it is in right beside it
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Amount", style = MaterialTheme.typography.labelMedium)
                    Text(amount.ifEmpty { "0" }, style = MaterialTheme.typography.headlineLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif), maxLines = 1,
                        color = if (amount.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                }
                androidx.compose.material3.FilledTonalButton(onClick = voice) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Mic, null)
                    Text("  Speak it")
                }
            }
            val curChips = remember(defaultCurrency, home, tripCur, currency) {
                (listOf(tripCur, ledgerStore.lastCurrency, defaultCurrency, home, currency).filterNotNull().filter { com.travelmate.app.logic.CurrencyLogic.isCode(it) }.map { it.uppercase() }).distinct().take(5)
            }
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(curChips, key = { "cur-$it" }) { c -> androidx.compose.material3.FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c) }) }
            }
            // what the typed amount is worth at home, as you type, so the Currency tab is rarely needed
            val typedMinor = Splitter.parseMinor(amount)
            if (typedMinor != null && typedMinor > 0 && !currency.equals(home, true)) {
                val worth = com.travelmate.app.logic.CurrencyLogic.convert(typedMinor / 100.0, currency, home, rates)
                if (worth != null) Text("\u2248 ${com.travelmate.app.logic.CurrencyLogic.format(worth, home)} $home", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            com.travelmate.app.ui.AmountKeypad(amount, { amount = it })
            // Save is also the keyboard's Done key, so amount, what for, Done is the whole job
            val doSave: () -> Unit = doSave@{
                val minor = Splitter.parseMinor(amount)
                val feeMinor = if (fee.isBlank()) null else Splitter.parseMinor(fee)
                when {
                    Splitter.noCentsMessage(amount, currency) != null -> error = Splitter.noCentsMessage(amount, currency)!!
                    minor == null -> error = Splitter.tooManyDecimals(amount) ?: "Enter a valid amount, like 12.50"
                    !com.travelmate.app.logic.CurrencyLogic.isCode(currency) -> error = "Currency is 3 letters, like USD. Pick one above, or type it under More details."
                    editing == null && fee.isNotBlank() && feeMinor == null -> { error = "The fee must be a number like 2.50, or leave it empty"; moreOpen = true }
                    Splitter.names(people).isEmpty() -> { error = "Add at least one person"; moreOpen = true }
                    else -> {
                        error = ""
                        // a typed new folder counts even if "Add folder" was not tapped; the Business folder always means a business expense
                        val heading = com.travelmate.app.logic.Ledgers.canonical(newHeading.ifBlank { formLedger }, headings) ?: com.travelmate.app.logic.Ledgers.DEFAULT
                        if (newHeading.isNotBlank()) { ledgerStore.create(heading, headings); created = ledgerStore.created; formLedger = heading; newHeading = "" }
                        val isBusiness = business || heading.equals(com.travelmate.app.logic.Ledgers.BUSINESS, true)
                        // copy the form now: it is cleared right below, before the saving coroutine runs
                        val saved = Expense(title = title.trim().ifEmpty { "Expense" }, amountMinor = minor, currency = currency,
                            category = (category ?: com.travelmate.app.logic.Insights.categorize(title)).label, paidBy = paidBy.trim().ifEmpty { "Me" },
                            participants = people, dateMillis = System.currentTimeMillis() - (if (yesterday) 86_400_000L else 0L), business = isBusiness, payment = payment,
                            homeMinor = com.travelmate.app.logic.Insights.freeze(minor, currency, home, rates), homeCurrency = home,
                            ledger = com.travelmate.app.logic.Ledgers.stored(heading))
                        if (editing != null) {
                            val upd = com.travelmate.app.logic.ExpenseEdit.updated(editing, title, minor, currency,
                                com.travelmate.app.logic.ExpenseEdit.keepCategory(editing, category), paidBy, people, isBusiness, payment,
                                com.travelmate.app.logic.Ledgers.stored(heading), home, rates)
                            scope.launch { dao.updateAll(listOf(upd)) }
                            (listOf(upd.paidBy) + Splitter.names(upd.participants)).forEach { peopleStore.add(it) }
                            savedNames = peopleStore.names
                            savedMsg = "Changed: ${upd.title}, ${Splitter.format(minor)} $currency."
                            editingId = null; title = ""; amount = ""; heard = ""; fee = ""; category = null; people = "Me"; paidBy = "Me"; payment = ""; business = false
                            mode = "History"
                            return@doSave
                        }
                        ledgerStore.last = heading
                        ledgerStore.lastCurrency = currency
                        // remember the names used, so they are in the drop-downs next time
                        (listOf(saved.paidBy) + Splitter.names(saved.participants)).forEach { peopleStore.add(it) }
                        savedNames = peopleStore.names
                        val sendTo = alsoGroup
                        val keepReceipt = hasReceipt
                        scope.launch {
                            val newId = dao.insert(saved)
                            if (keepReceipt) com.travelmate.app.money.ReceiptStore.attach(ctx, newId)
                            if (feeMinor != null) dao.insert(com.travelmate.app.logic.Fees.expenseFor(saved, feeMinor, home, rates))
                            if (sendTo != null && groupDb != null) sendTarget = saved.copy(id = newId) to sendTo
                        }
                        savedMsg = "Saved: ${saved.title}, ${Splitter.format(minor)} $currency" + (if (heading != com.travelmate.app.logic.Ledgers.DEFAULT) " in $heading" else "") + (if (yesterday) " (yesterday)" else "") + "."
                        alsoGroup = null; hasReceipt = false; yesterday = false
                        title = ""; amount = ""; heard = ""; fee = ""; category = null
                    }
                }
            }
            // 2. what it was for (the category is guessed from the words)
            OutlinedTextField(title, { title = it }, label = { Text("What for (optional)") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { doSave() }), modifier = Modifier.fillMaxWidth().focusRequester(whatFor))
            androidx.compose.runtime.LaunchedEffect(Unit) { if (ExpenseBus.focusAdd) { ExpenseBus.focusAdd = false; runCatching { whatFor.requestFocus() } } }
            androidx.compose.runtime.LaunchedEffect(title, amount) { if (title.isNotEmpty() || amount.isNotEmpty()) savedMsg = "" }
            val ideas = remember(allItems, title) { if (title.isBlank()) com.travelmate.app.logic.QuickAdd.recent(allItems).ifEmpty { com.travelmate.app.logic.QuickAdd.STARTERS } else com.travelmate.app.logic.QuickAdd.matching(allItems, title) }
            if (ideas.isNotEmpty()) {
                if (title.isNotBlank()) Text("Did you mean", style = MaterialTheme.typography.labelMedium)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ideas, key = { "idea-${it.title}" }) { s ->
                        androidx.compose.material3.FilterChip(selected = false, onClick = {
                            title = s.title; category = com.travelmate.app.logic.Cat.fromLabel(s.category)
                            if (payment.isEmpty() && s.payment.isNotEmpty()) payment = s.payment
                        }, label = { Text(s.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) })
                    }
                }
            }
            if (title.isNotBlank()) Text("Category: " + (category ?: com.travelmate.app.logic.Insights.categorize(title)).label + (if (category == null) " (picked from the words)" else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val nameOptions = remember(savedNames, allItems, paidBy, people) { com.travelmate.app.logic.People.known(savedNames, allItems, listOf(paidBy) + com.travelmate.app.logic.People.parse(people)) }
            fun saveName(raw: String): String? = peopleStore.add(raw)?.also { savedNames = peopleStore.names }
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            // 3. save
            Button(modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp), onClick = doSave) { Text(if (editing != null) "Save changes" else "Save expense") }
            if (editing != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { deleteAsk = editing }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { editingId = null; title = ""; amount = ""; fee = ""; category = null; people = "Me"; paidBy = "Me"; payment = ""; business = false; error = "" }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Cancel") }
            }
            if (savedMsg.isNotEmpty()) Text(savedMsg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            // 4. everything else, folded: sensible defaults are already set (paid by me, shared by just me, today, the trip's folder)
            val shared = com.travelmate.app.logic.People.parse(people)
            val summary = remember(paidBy, people, formLedger, payment, yesterday, business, hasReceipt, fee, category, title.isBlank()) {
                listOfNotNull(
                    "Paid by $paidBy".takeIf { !paidBy.equals("Me", true) },
                    "Shared by ${shared.joinToString(", ")}".takeIf { shared.size != 1 || !shared[0].equals("Me", true) },
                    "Folder: $formLedger".takeIf { !formLedger.equals(com.travelmate.app.logic.Ledgers.DEFAULT, true) },
                    payment.takeIf { it.isNotEmpty() },
                    "Yesterday".takeIf { yesterday },
                    "Business".takeIf { business },
                    "Receipt photo".takeIf { hasReceipt },
                    "Fee".takeIf { fee.isNotBlank() },
                    category?.takeIf { title.isBlank() }?.let { "Category: ${it.label}" },   // with a title the line above already says it
                ).joinToString(" · ")
            }
            androidx.compose.material3.OutlinedButton(modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp), onClick = { moreOpen = !moreOpen }) { Text(if (moreOpen) "Hide details" else "More details: who paid, folder, receipt, date") }
            if (!moreOpen && summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (moreOpen) {
                Text("Receipt", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(enabled = !scanning, modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = {
                        val dir = java.io.File(ctx.cacheDir, "camera").apply { mkdirs() }
                        val f = java.io.File.createTempFile("receipt", ".jpg", dir); pendingShot = f
                        takeShot.launchExternal(androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f))
                    }) { Text("Scan receipt") }
                    TextButton(enabled = !scanning, modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = { pickShot.launchExternal(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("From a photo") }
                }
                if (groupDb != null) {
                    if (hasReceipt) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("The photo will stay with this expense, private on this phone.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { com.travelmate.app.money.ReceiptStore.discardPending(ctx); hasReceipt = false }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Do not keep") }
                    } else LabeledCheck(keepPhoto, { keepPhoto = it }, "Keep a scanned receipt photo with the expense")
                }
                if (editing == null) {
                    Text("When", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.FilterChip(selected = !yesterday, onClick = { yesterday = false }, label = { Text("Today") })
                        androidx.compose.material3.FilterChip(selected = yesterday, onClick = { yesterday = true }, label = { Text("Yesterday") })
                    }
                }
                OutlinedTextField(currency, { currency = it.uppercase().filter { c -> c.isLetter() }.take(3) }, label = { Text("Another currency (3 letters)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Category", style = MaterialTheme.typography.labelMedium)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "cat-auto") { androidx.compose.material3.FilterChip(selected = category == null, onClick = { category = null }, label = { Text(if (category == null && title.isNotBlank()) "Auto: ${com.travelmate.app.logic.Insights.categorize(title).label}" else "Auto") }) }
                    items(com.travelmate.app.logic.Cat.entries.toList(), key = { "cat-${it.name}" }) { c ->
                        androidx.compose.material3.FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.label) })
                    }
                }
                Text("Paid with", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("Cash", "Card", "Other").forEach { p ->
                        androidx.compose.material3.FilterChip(selected = payment == p, onClick = { payment = if (payment == p) "" else p }, label = { Text(p) })
                    }
                }
                if (editing == null) OutlinedTextField(fee, { fee = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(12) }, label = { Text("ATM or exchange fee, in $currency (optional)") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                if (editing == null && fee.isNotBlank()) com.travelmate.app.ui.theme.HintText("Saved as a separate \"Fees\" expense, so your true trip cost shows.")
                NameDropdown("Paid by", paidBy, nameOptions, onPick = { paidBy = it }, onAddNew = { raw -> saveName(raw)?.let { paidBy = it } })
                NameMultiDropdown("Shared by", shared, nameOptions,
                    onToggle = { n -> people = com.travelmate.app.logic.People.join(com.travelmate.app.logic.People.toggle(com.travelmate.app.logic.People.parse(people), n)) },
                    onAddNew = { raw -> saveName(raw)?.let { n -> people = com.travelmate.app.logic.People.join(com.travelmate.app.logic.People.toggle(com.travelmate.app.logic.People.parse(people).filterNot { it.equals(n, true) }, n)) } })
                if (shared.size > 1 || !paidBy.equals("Me", true)) com.travelmate.app.ui.theme.HintText("Splitting with people who do not have the app? Use the Split tab: it needs no setup.")
                Text("Which folder?", style = MaterialTheme.typography.labelMedium)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(headings, key = { "form-led-$it" }) { h ->
                        androidx.compose.material3.FilterChip(selected = formLedger.equals(h, true), onClick = { formLedger = h }, label = { Text(h) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newHeading, { newHeading = it.take(com.travelmate.app.logic.Ledgers.MAX_LEN) }, label = { Text("New folder, e.g. Group: Goa trip") }, singleLine = true, modifier = Modifier.weight(1f))
                    TextButton(enabled = newHeading.isNotBlank(), modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = {
                        ledgerStore.create(newHeading, headings)?.let { n -> created = ledgerStore.created; formLedger = n; selected = n }
                        newHeading = ""
                    }) { Text("Add folder") }
                }
                LabeledCheck(business, { business = it }, "Business expense")
                if (editing == null && groupDb != null && groupList.isNotEmpty()) {
                    Text("Also send it to a group?", style = MaterialTheme.typography.labelMedium)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item(key = "ag-none") { androidx.compose.material3.FilterChip(selected = alsoGroup == null, onClick = { alsoGroup = null }, label = { Text("No") }) }
                        items(groupList, key = { "ag-${it.groupId}" }) { g -> androidx.compose.material3.FilterChip(selected = alsoGroup == g.groupId, onClick = { alsoGroup = g.groupId }, label = { Text(g.name) }) }
                    }
                }
            }
          }
        }
        if (mode == "Settle") item {
          val transfers = Splitter.settle(items)
          com.travelmate.app.ui.theme.AppCard(title = "Who pays whom") {
            com.travelmate.app.ui.theme.HintText(com.travelmate.app.logic.SettleText.SHORT_LIST)
            if (transfers.isEmpty()) Text("Everyone is even.")
            transfers.forEach { t ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${t.from} pays ${t.to}  ${Splitter.format(t.amountMinor)} ${t.currency}", Modifier.weight(1f))
                    // Records the repayment, so the debt is cleared and the list stays accurate. It is not counted as spending.
                    TextButton(onClick = {
                        scope.launch {
                            dao.insert(Expense(title = "${t.from} paid ${t.to} back", amountMinor = t.amountMinor, currency = t.currency,
                                category = com.travelmate.app.logic.Insights.SETTLEMENT, paidBy = t.from, participants = t.to,
                                dateMillis = System.currentTimeMillis(), business = false,
                                // the repayment goes under the folder being settled, so it clears that heading's debts and no other
                                ledger = com.travelmate.app.logic.Ledgers.stored(selected ?: formLedger)))
                        }
                    }) { Text("Mark paid") }
                }
            }
            if (groupDb != null) TextButton(modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = { onOpen("Money", "Group") }) { Text("Friends without the app? Split a bill") }
            if (transfers.isNotEmpty()) androidx.compose.material3.FilledTonalButton(modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp), onClick = {
                sendNote = com.travelmate.app.ui.shareMessage(ctx, com.travelmate.app.logic.SettleMessage.build(selected ?: "all folders", com.travelmate.app.logic.SettleMessage.lines(transfers)), "Settling up") ?: ""
            }) { Text("Send a reminder message") }
          }
        }
        if (mode == "Settle") item {
            val ins = com.travelmate.app.logic.Insights
            val settings = com.travelmate.app.logic.Allowance.decode(allowText)
            val today = java.time.LocalDate.now()
            val days = ins.byDay(items, home, rates).take(7)
            val people = ins.perPerson(items, home, rates)
            fun money(v: Double) = com.travelmate.app.logic.CurrencyLogic.format(v, home) + " " + home
          com.travelmate.app.ui.theme.AppCard(title = "Spending") {
            if (settings.enabled) {
                val st = com.travelmate.app.logic.Allowance.status(settings, items, today, home, rates)
                Text(
                    if (settings.dailyHome > 0) (if (st.overDaily) "Today: ${money(st.spent)}, over the daily allowance by ${money(-st.left)}" else "Today: ${money(st.spent)}, ${money(st.left)} left of ${money(settings.dailyHome)}")
                    else "Today: ${money(st.spent)}",
                    color = if (st.over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                st.overCaps.forEach { (c, v, cap) -> Text("${c.label} is over its limit: ${money(v)} of ${money(cap)}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
            TextButton(onClick = { showAllow = !showAllow }) { Text(if (showAllow) "Hide daily allowance" else "More: daily allowance") }
            if (showAllow) {
                Text("In $home. Leave a box empty for no limit.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(dailyIn, { dailyIn = it }, label = { Text("Per day") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(foodIn, { foodIn = it }, label = { Text("Food per day") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(transIn, { transIn = it }, label = { Text("Transport per day") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                Button(onClick = {
                    fun d(s: String) = Splitter.parseMinor(s)?.let { it / 100.0 } ?: 0.0
                    val caps = linkedMapOf<com.travelmate.app.logic.Cat, Double>()
                    d(foodIn).takeIf { it > 0 }?.let { caps[com.travelmate.app.logic.Cat.FOOD] = it }
                    d(transIn).takeIf { it > 0 }?.let { caps[com.travelmate.app.logic.Cat.TRANSPORT] = it }
                    allowText = com.travelmate.app.logic.Allowance.encode(com.travelmate.app.logic.AllowanceSettings(d(dailyIn), caps))
                    if (!decoy) tripState.allowance = allowText; showAllow = false
                }) { Text("Save allowance") }
            }
            if (days.isNotEmpty()) {
                Text("By day", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                days.forEach { (d, v) -> Text("${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())}: ${money(v)}", style = MaterialTheme.typography.bodySmall) }
            }
            if (people.size > 1) {
                Text("Each person's share", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                people.forEach { (n, v) -> Text("$n: ${money(v)}", style = MaterialTheme.typography.bodySmall) }
            }
          }
        }
        // ---- expense report for whoever reimburses you ----
        if (mode == "Report") item {
            var period by remember { mutableStateOf(com.travelmate.app.logic.ExpenseReport.Period.MONTH) }
            var repLedger by remember { mutableStateOf(selected) }
            var businessOnly by remember { mutableStateOf(true) }
            var reportMsg by remember { mutableStateOf("") }
            val nowMs = System.currentTimeMillis()
            val rep = remember(allItems, period, businessOnly, home, repLedger) {
                com.travelmate.app.logic.ExpenseReport.build(allItems, com.travelmate.app.logic.ExpenseReport.start(period, nowMs), nowMs + 86_400_000L, businessOnly, home, repLedger)
            }
            // how many expenses the period holds in all, so an empty "business only" report can say why it is empty
            val everyKind = remember(allItems, period, home, repLedger) {
                com.travelmate.app.logic.ExpenseReport.build(allItems, com.travelmate.app.logic.ExpenseReport.start(period, nowMs), nowMs + 86_400_000L, false, home, repLedger).lines.size
            }
            com.travelmate.app.ui.theme.AppCard(title = "Build report") {
                com.travelmate.app.ui.theme.HintText("Choose the folder and the period, then save the report as a PDF or spreadsheet. Totals are in $home.")
                Text("Folder", style = MaterialTheme.typography.labelMedium)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "rl-all") { androidx.compose.material3.FilterChip(selected = repLedger == null, onClick = { repLedger = null }, label = { Text("All folders") }) }
                    items(headings, key = { "rl-$it" }) { h -> androidx.compose.material3.FilterChip(selected = repLedger.equals(h, true), onClick = { repLedger = h }, label = { Text(h) }) }
                }
                Text("Period", style = MaterialTheme.typography.labelMedium)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(com.travelmate.app.logic.ExpenseReport.Period.entries.toList(), key = { "rp-${it.name}" }) { p ->
                        androidx.compose.material3.FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
                    }
                }
                LabeledCheck(businessOnly, { businessOnly = it }, "Business expenses only")
                Text(
                    "${rep.lines.size} expense${if (rep.lines.size == 1) "" else "s"} · total ${Splitter.format(rep.totalHomeMinor)} $home" +
                        if (rep.notConverted.isNotEmpty()) " (plus ${rep.notConverted.entries.joinToString(", ") { "${Splitter.format(it.value)} ${it.key}" }} not converted)" else "",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (rep.lines.isNotEmpty()) {
                    if (!businessOnly) Text("Business ${Splitter.format(rep.businessHomeMinor)} $home  |  Personal ${Splitter.format(rep.totalHomeMinor - rep.businessHomeMinor)} $home", style = MaterialTheme.typography.bodyMedium)
                    Text("By category", style = MaterialTheme.typography.labelMedium)
                    rep.byCategory.forEach { (c, v) -> Text("$c: ${Splitter.format(v)} $home", style = MaterialTheme.typography.bodySmall) }
                }
                if (rep.lines.isEmpty() && businessOnly && everyKind > 0)
                    Text("No expense in this period is marked \"Business expense\". Untick \"Business expenses only\" to include the $everyKind other${if (everyKind == 1) "" else "s"}, or tick \"Business expense\" when you add one.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                else if (rep.lines.isEmpty() && everyKind == 0) Text("Nothing was spent in this period.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = rep.lines.isNotEmpty(), onClick = {
                        scope.launch {
                            reportMsg = runCatching {
                                val f = java.io.File(java.io.File(ctx.cacheDir, "reports").apply { mkdirs() }, "travelmate-expense-report.pdf")
                                val secs = com.travelmate.app.logic.ExpenseReport.sections(rep, period.label, businessOnly)
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { TripPdf.write(f, "Expense report", secs) }
                                ShareFile.file(ctx, f, "application/pdf", "Travel Buddy expense report") ?: ""
                            }.getOrElse { "Could not make the report: ${it.message ?: it.javaClass.simpleName}" }
                        }
                    }) { Text("Save / share PDF") }
                    androidx.compose.material3.FilledTonalButton(enabled = rep.lines.isNotEmpty(), onClick = {
                        reportMsg = ShareFile.text(ctx, "travelmate-expenses.csv", "text/csv", com.travelmate.app.logic.ExpenseReport.csv(rep, withHeading = true), "Travel Buddy expenses") ?: ""
                    }) { Text("Save / share CSV") }
                }
                if (reportMsg.isNotEmpty()) Text(reportMsg, style = MaterialTheme.typography.bodySmall)
                com.travelmate.app.ui.theme.HintText("Pick Files, Drive or email to keep it. Receipt photos stay private on this phone and are not in the report.")
            }
        }
        if (mode == "History") item {
            com.travelmate.app.ui.theme.SectionTitle("History")
            com.travelmate.app.ui.theme.HintText("Expenses made inside a group stay in that group. To put one of these into a group, tap Send to group.")
            if (groupDb != null) TextButton(onClick = { onOpen("Money", "Group") }) { Text("Open Split and groups") }
        }
        if (mode == "History" && items.isEmpty()) item { com.travelmate.app.ui.theme.HintText(if (selected == null) "Nothing spent yet." else "Nothing under \"$selected\" yet.") }
        if (mode == "History") items(items, key = { it.id }) { e ->
            com.travelmate.app.ui.theme.AppCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable {
                        editingId = e.id; title = e.title; amount = Splitter.format(e.amountMinor); currency = e.currency
                        category = com.travelmate.app.logic.Cat.fromLabel(e.category); paidBy = e.paidBy; people = e.participants
                        payment = e.payment; business = e.business; formLedger = com.travelmate.app.logic.Ledgers.of(e)
                        fee = ""; yesterday = false; error = ""; savedMsg = ""; mode = "Add"
                    }) {
                        Text("${e.title}${if (e.business) " · business" else ""}${if (e.payment.isNotEmpty()) " · ${e.payment.lowercase()}" else ""}${if (selected == null) " · ${com.travelmate.app.logic.Ledgers.of(e)}" else ""}", style = MaterialTheme.typography.titleSmall)
                        Text("${Splitter.format(e.amountMinor)} ${e.currency}" +
                            (approx(e.amountMinor, e.currency)?.let { "  (about $it)" } ?: "") + ", paid by ${e.paidBy}",
                            style = MaterialTheme.typography.bodySmall)
                        Text("Shared by ${e.participants}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        // which group(s) this expense was sent to, with a way to jump there
                        if (!decoy && com.travelmate.app.money.ReceiptStore.exists(ctx, e.id)) TextButton(onClick = { viewReceipt = e.id }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("View receipt photo") }
                        com.travelmate.app.logic.GroupBridge.forExpense(links, e.id).forEach { l ->
                            val gname = groupList.firstOrNull { it.groupId == l.groupId }?.name
                            if (gname != null) TextButton(onClick = { CrossTab.group = l.groupId; onOpen("Money", "Group") }) { Text("Sent to group: $gname  (open)") }
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (groupDb != null && groupList.isNotEmpty() && e.category != com.travelmate.app.logic.Insights.SETTLEMENT)
                            TextButton(onClick = { sendTarget = e to null }, modifier = Modifier.defaultMinSize(minHeight = 40.dp)) { Text("Send to group") }
                        TextButton(onClick = { deleteAsk = e }, modifier = Modifier.defaultMinSize(minHeight = 40.dp)) { Text("Delete") }
                    }
                }
            }
        }
    }
}

@Composable
fun ScheduleScreen(dao: EventDao) {
    val items by dao.all().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var hoursFromNow by remember { mutableStateOf("1") }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Add to schedule", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(title, { title = it }, label = { Text("What") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(hoursFromNow, { hoursFromNow = it }, label = { Text("In how many hours") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                val h = hoursFromNow.toDoubleOrNull()
                if (title.isNotBlank() && h != null && h >= 0) {
                    scope.launch { dao.insert(Event(title = title.trim(), timeMillis = System.currentTimeMillis() + (h * 3_600_000).toLong())) }
                    title = ""
                }
            }) { Text("Save") }
            TextButton(onClick = { scope.launch { dao.deleteOlderThan(System.currentTimeMillis()) } }) { Text("Clear past items") }
        }
        items(items, key = { it.id }) { e ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.title)
                    Text(fmt.format(Date(e.timeMillis)), style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { scope.launch { dao.delete(e) } }) { Text("Delete") }
            }
        }
    }
}

@Composable
fun VaultScreen(dao: VaultDao) {
    val items by dao.all().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(setOf<Long>()) }
    var adding by remember { mutableStateOf(false) }
    var deleteAsk by remember { mutableStateOf<com.travelmate.app.data.VaultItem?>(null) }          // one tap must never erase a saved password

    deleteAsk?.let { v ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteAsk = null }, title = { Text("Delete \"${v.title}\"?") },
            text = { Text("The saved password is removed from this phone. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { scope.launch { dao.delete(v) }; deleteAsk = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteAsk = null }) { Text("Keep it") } },
        )
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Passwords", "Saved passwords, encrypted on this phone", com.travelmate.app.ui.theme.PageIcons.Vault)
        }
        if (!adding) item { Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Add a password") } }
        else item {
            com.travelmate.app.ui.theme.AppCard(title = "Save a password") {
                OutlinedTextField(title, { title = it }, label = { Text("Site / app") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(user, { user = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(secret, { secret = it }, label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    if (title.isNotBlank() && secret.isNotEmpty()) {
                        scope.launch { dao.insert(VaultItem(title = title.trim(), username = user.trim(), secret = secret)) }
                        title = ""; user = ""; secret = ""; adding = false
                    }
                }) { Text("Save") }
                TextButton(onClick = { adding = false; title = ""; user = ""; secret = "" }) { Text("Cancel") }
            }
        }
        if (items.isEmpty()) item { com.travelmate.app.ui.theme.EmptyState(com.travelmate.app.ui.theme.PageIcons.Vault, "No passwords yet. Tap Add a password to keep one here, encrypted on this phone.") }
        items(items, key = { it.id }) { v ->
            com.travelmate.app.ui.theme.AppCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(v.title, style = MaterialTheme.typography.titleSmall)
                        Text(v.username, style = MaterialTheme.typography.bodySmall)
                        Text(if (v.id in shown) v.secret else "••••••••")
                    }
                    TextButton(onClick = { shown = if (v.id in shown) shown - v.id else shown + v.id }) {
                        Text(if (v.id in shown) "Hide" else "Show")
                    }
                    val vctx = androidx.compose.ui.platform.LocalContext.current
                    TextButton(onClick = { ClipboardGuard.copySecret(vctx, v.title, v.secret) }) { Text("Copy") }
                    TextButton(onClick = { deleteAsk = v }) { Text("Delete") }
                }
            }
        }
    }
}
