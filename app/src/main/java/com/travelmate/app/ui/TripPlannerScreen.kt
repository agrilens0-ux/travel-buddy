package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.travelmate.app.ai.Budget
import com.travelmate.app.ai.Effort
import com.travelmate.app.ai.Kind
import com.travelmate.app.ai.Pricing
import com.travelmate.app.ai.Scrubber
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Event
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.PlanBuilder
import com.travelmate.app.logic.PlannerFile
import com.travelmate.app.logic.PlannerStore
import com.travelmate.app.logic.SavedPlan
import com.travelmate.app.logic.TripPlanner
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.SectionTitle
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.launch

private const val PLANNER_SYSTEM = "You are a careful travel planner. You are given only a country, number of days, number of travellers, trip type and budget level. " +
    "Reply in plain simple English with short sentences. Use headings 'Day 1', 'Day 2' and so on, with morning, afternoon and evening lines. " +
    "Give rough costs in US dollars and clearly say they are estimates that can be wrong. Do not invent exact opening hours or prices."

private data class AiPending(val system: String, val text: String, val removed: List<String>, val effMax: Long, val worstUsd: Double, val saved: Boolean)

/**
 * The Trip Planner tab: compact input rows (each opens a small picker), a gold "Create my trip plan" button, then an editable day-by-day plan.
 * @param currentCountry two-letter code of the country the phone is in now (lang.currentCountry()), or null.
 * @param homeCurrency three-letter code such as "INR", or null when unknown.
 * @param rates returns units per 1 US dollar (RateStore(ctx).rates()); an empty map means no conversion is shown.
 */
@Composable
fun TripPlannerScreen(
    db: AppDb, settings: AiSettings, gateway: AiGateway, currentCountry: String?,
    homeCurrency: String?, rates: () -> Map<String, Double>, onOpenSettings: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val online by rememberOnline()
    val stays by db.stays().all().collectAsState(initial = emptyList())
    val file = remember { PlannerFile(java.io.File(ctx.filesDir, "trip_plans.json")) { com.travelmate.app.data.DbKey.get(ctx.applicationContext, com.travelmate.app.data.TextVault.KEY_ENTRY) } }
    var saved by remember { mutableStateOf(file.load()) }
    val provider = settings.provider
    val aiReady = settings.enabled && settings.hasKey(provider)

    val visited = remember(stays, currentCountry) {
        (listOfNotNull(currentCountry?.lowercase()) + stays.map { it.country.lowercase() }).filter { it.length == 2 }.distinct()
    }
    // ---- inputs
    var country by remember(visited) { mutableStateOf(visited.firstOrNull { TripPlanner.has(it) } ?: visited.firstOrNull() ?: "vn") }
    var cities by remember { mutableStateOf("") }
    var start by remember { mutableStateOf<LocalDate?>(null) }
    var end by remember { mutableStateOf<LocalDate?>(null) }
    var days by remember { mutableStateOf(5) }
    var adults by remember { mutableStateOf(1) }
    var children by remember { mutableStateOf(0) }
    var purpose by remember { mutableStateOf(PlanBuilder.PURPOSES.first()) }
    var budgetText by remember { mutableStateOf("") }
    var budgetPer by remember { mutableStateOf(false) }
    var stay by remember { mutableStateOf(PlanBuilder.STAYS[1]) }
    var food by remember { mutableStateOf(emptySet<String>()) }
    var pace by remember { mutableStateOf(PlanBuilder.Pace.BALANCED) }
    var interests by remember { mutableStateOf(emptySet<String>()) }
    var transport by remember { mutableStateOf(PlanBuilder.Transport.PUBLIC) }
    var picker by remember { mutableStateOf("") }
    var moreOpts by remember { mutableStateOf(false) }

    var tripType by remember { mutableStateOf(TripPlanner.TRIP_TYPES.first()) }
    var budget by remember { mutableStateOf("Medium") }
    var status by remember { mutableStateOf("") }
    var viewing by remember { mutableStateOf<SavedPlan?>(null) }
    var deleting by remember { mutableStateOf<SavedPlan?>(null) }
    var addDayFor by remember { mutableStateOf<Int?>(null) }
    var aiPending by remember { mutableStateOf<AiPending?>(null) }
    var working by remember { mutableStateOf(false) }

    // ---- result (editable)
    var built by remember { mutableStateOf<PlanBuilder.Built?>(null) }
    var noPlan by remember { mutableStateOf(false) }
    var editDays by remember { mutableStateOf<List<PlanBuilder.PlanDay>>(emptyList()) }
    var noteFor by remember { mutableStateOf<Pair<Int, Int>?>(null) }     // day, stop
    var addFor by remember { mutableStateOf<Int?>(null) }

    val name = LangData.countryName(country.uppercase())
    val rateMap = rates()
    val home = homeCurrency?.uppercase()?.takeIf { it != "USD" && CurrencyLogic.isCode(it) }
    val homeRate = if (home != null) TripPlanner.convert(1.0, home, rateMap) else null
    fun usd(v: Double) = "$" + CurrencyLogic.format(v, "USD").substringBefore(".00")
    fun both(v: Double): String {
        val conv = if (home != null) TripPlanner.convert(v, home, rateMap) else null
        return usd(v) + if (conv != null) " (about ${CurrencyLogic.format(conv, home!!)} $home)" else ""
    }
    val budgetUnit = if (home != null && homeRate != null) home else "US dollars"
    fun persist(l: List<SavedPlan>) { saved = l; runCatching { file.save(l) }.onFailure { status = com.travelmate.app.data.SafeFile.NO_SPACE_MESSAGE } }
    fun prefs(): PlanBuilder.Prefs {
        val amount = budgetText.toDoubleOrNull()?.takeIf { it > 0 }
        val inUsd = if (amount == null) null else if (home != null && homeRate != null && homeRate > 0) amount / homeRate else amount
        return PlanBuilder.Prefs(
            country, cities.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(8), start, end, days, adults, children, purpose, inUsd, budgetPer, stay,
            PlanBuilder.Food.values().filter { it.label in food }.toSet(), pace, PlanBuilder.Interest.values().filter { it.label in interests }.toSet(), transport,
        )
    }
    fun create() {
        val b = PlanBuilder.build(prefs())
        built = b; noPlan = b == null; editDays = b?.days.orEmpty(); status = ""
    }
    fun planSections() = PlanBuilder.sections(built!!, editDays, name) { both(it) }

    fun prepareAi() {
        status = ""
        val text = TripPlanner.aiRequest(country, name, prefs().tripDays, prefs().travellers, tripType, budget)
        val scrubbed = Scrubber.scrub(text)
        scope.launch {
            val isSaved = gateway.cachedAnswer(Kind.PLAN, PLANNER_SYSTEM, scrubbed.text) != null
            val eff = gateway.effectiveMax(Kind.PLAN, 3000L)
            val worst = if (isSaved) 0.0 else settings.cost(provider, Pricing.estimateTokens(PLANNER_SYSTEM + scrubbed.text), eff)
            when {
                !isSaved && !online -> status = "You are offline. The built-in plan still works. Try the AI again when you have a connection."
                !isSaved && settings.pricesKnown(provider) && !Budget.allowed(settings.usedUsd(), settings.capUsd, worst) ->
                    status = "This could take this month past your limit. Raise it in Settings."
                else -> aiPending = AiPending(PLANNER_SYSTEM, scrubbed.text, scrubbed.removed, eff, worst, isSaved)
            }
        }
    }

    fun sendAi(p: AiPending) {
        aiPending = null; working = true; status = "Asking ${provider.label}…"
        scope.launch {
            try {
                val r = gateway.ask(Kind.PLAN, p.system, p.text, 3000L, Effort.MEDIUM)
                status = when {
                    r.refused -> "The service declined to answer that."
                    r.text.isBlank() -> "The service sent an empty answer. Try again."
                    else -> {
                        val d = prefs().tripDays
                        val sp = SavedPlan(0, country, "$name, $d days (AI, $tripType)", d, prefs().travellers, true,
                            r.text.trim() + "\n\nMade by AI. Prices are estimates and can be wrong. Confirm before you pay.", System.currentTimeMillis())
                        persist(PlannerStore.add(saved, sp)); viewing = saved.firstOrNull()
                        "Saved as a plan note. You can open it any time, even offline."
                    }
                }
            } catch (e: AiException) { status = e.message ?: "Something went wrong." }
            catch (e: Exception) { status = "Something went wrong (${e.javaClass.simpleName})." }
            working = false
        }
    }

    // "Save as my trip": the plan becomes a trip (and its days become Plan items when there are dates), no re-typing
    var madeTrip by remember { mutableStateOf<com.travelmate.app.logic.Trip?>(null) }
    fun saveAsTrip(b: PlanBuilder.Built) {
        scope.launch {
            val p = b.prefs
            val store = com.travelmate.app.data.TripStore(ctx)
            val now = System.currentTimeMillis()
            val trip = com.travelmate.app.logic.TripMath.fromPlanner("$name trip", country, p.cities, p.start, p.end, p.tripDays, p.adults, p.children, emptyList(), p.purpose, store.newId(), now)
            val plan = if (trip.hasDates) com.travelmate.app.logic.TripMath.plannerEvents(trip.name, editDays, ZoneId.systemDefault()) else emptyList()
            madeTrip = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.travelmate.app.data.TripActions.save(ctx, db, store, trip, plan) } }
                .onFailure { status = "Could not save the trip." }.getOrNull()
        }
    }
    madeTrip?.let { t ->
        AlertDialog(onDismissRequest = { madeTrip = null }, title = { Text("Trip saved") },
            text = { Text("\"${t.name}\" is in My trips" + (if (t.hasDates) ", and its days are in your Plan." else ". It has no dates yet, so nothing was added to your Plan. Add the dates with Edit in My trips.") + " Make it your active trip, so Plan, Documents, Packing and the hotel follow it?") },
            confirmButton = { TextButton(onClick = { com.travelmate.app.data.TripStore(ctx).activeId = t.id; status = "\"${t.name}\" is now your active trip."; madeTrip = null }) { Text("Make active") } },
            dismissButton = { TextButton(onClick = { status = "Saved in My trips."; madeTrip = null }) { Text("Not now") } })
    }

    fun exportPdf(share: Boolean) {
        val b = built ?: return
        scope.launch {
            val f = runCatching {
                val dir = java.io.File(ctx.cacheDir, "reports").apply { mkdirs() }
                java.io.File(dir, "trip-plan.pdf").also { TripPdf.write(it, "Trip plan: $name", planSections()) }
            }.getOrNull()
            if (f == null) { status = "Could not make the PDF."; return@launch }
            if (!share) { status = "PDF ready. Tap Share PDF to send or save it."; return@launch }
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            runCatching {
                com.travelmate.app.security.LockGrace.expectExternal()
                ctx.startActivity(android.content.Intent.createChooser(
                    android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/pdf").putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, "Trip plan: ${b.title}").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    "Share the itinerary").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { status = "No app can take the PDF." }
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("Trip Planner", "Create a day-by-day plan with cost", PageIcons.Plan) }
        item { com.travelmate.app.ui.theme.HintText("Works offline. The AI plan note is the only part that needs internet.") }

        // ---- input rows
        item {
            AppCard {
                val cityText = cities.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                PlannerRow("Destination", name + if (cityText.isNotEmpty()) ": " + cityText.joinToString(", ") else "") { picker = "dest" }
                PlannerRow("Travel dates", if (start != null && end != null) "$start to $end" else "${prefs().tripDays} days, no dates") { picker = "dates" }
                PlannerRow("Purpose", purpose) { picker = "purpose" }
                TextButton(onClick = { moreOpts = !moreOpts }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text(if (moreOpts) "Fewer choices" else "More choices: travellers, budget, stay, food, pace") }
                if (moreOpts) {
                PlannerRow("Travellers", "$adults adult${if (adults != 1) "s" else ""}" + if (children > 0) ", $children child${if (children != 1) "ren" else ""}" else "") { picker = "trav" }
                PlannerRow("Budget", (budgetText.toDoubleOrNull()?.let { "$it $budgetUnit, " + if (budgetPer) "per person" else "total" }) ?: "Not set") { picker = "budget" }
                PlannerRow("Stay", stay) { picker = "stay" }
                PlannerRow("Food", if (food.isEmpty()) "No preference" else food.joinToString(", ")) { picker = "food" }
                PlannerRow("Pace", pace.label) { picker = "pace" }
                PlannerRow("Interests", if (interests.isEmpty()) "Anything" else interests.joinToString(", ")) { picker = "interests" }
                PlannerRow("Transport", transport.label) { picker = "transport" }
                }
            }
        }
        item {
            Button(onClick = { create() }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)) { Text("Create my trip plan") }
            Text(TripPlanner.HONEST_NOTE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }

        // ---- result
        if (noPlan) item {
            AppCard(title = "No built-in plan for $name yet") {
                Text("There is no ready plan for this country in the app yet. ${if (aiReady) "You can ask the AI below to make one." else "Pick another country, or add your key in AI settings to make one."}")
            }
        }
        val b = built
        if (b != null) {
            item {
                AppCard(title = b.title) {
                    Text("Best for: ${b.bestFor}", style = MaterialTheme.typography.bodyMedium)
                    if (b.prefs.cities.isNotEmpty()) Text("Your cities: ${b.prefs.cities.joinToString(", ")}. The built-in route above is what the plan covers.", style = MaterialTheme.typography.bodySmall)
                    Text(b.source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { SectionTitle("Day by day") }
            items(editDays.size, key = { "day$it-${editDays[it].title}" }) { di ->
                val d = editDays[di]
                AppCard {
                    Text("Day ${di + 1}${d.date?.let { "  ($it)" } ?: ""}: ${d.title}", style = MaterialTheme.typography.titleMedium)
                    d.stops.forEachIndexed { si, s ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(s.time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(s.text, style = MaterialTheme.typography.bodyMedium)
                                if (s.note.isNotBlank()) Text("Note: ${s.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(enabled = si > 0, onClick = { editDays = editDays.toMutableList().also { it[di] = PlanBuilder.moveStop(d, si, -1) } }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                            IconButton(enabled = si < d.stops.size - 1, onClick = { editDays = editDays.toMutableList().also { it[di] = PlanBuilder.moveStop(d, si, 1) } }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                            IconButton(onClick = { noteFor = di to si }) { Icon(Icons.Filled.Edit, "Add a note") }
                            IconButton(onClick = { editDays = editDays.toMutableList().also { it[di] = PlanBuilder.removeStop(d, si) } }) { Icon(Icons.Filled.Close, "Remove this stop") }
                        }
                    }
                    Text(d.getAround, style = MaterialTheme.typography.bodySmall)
                    Text("Estimate: about ${usd(d.costPerPersonUsd)} per person", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row {
                        TextButton(onClick = { addFor = di }) { Text("Add a stop") }
                        TextButton(onClick = { addDayFor = di }) { Text("Add to my Plan") }
                    }
                }
            }
            item {
                val e = PlanBuilder.estimate(b)
                if (e != null) AppCard(title = "Estimated expenses") {
                    Text("${editDays.size} days, ${b.prefs.travellers} traveller${if (b.prefs.travellers > 1) "s" else ""}", style = MaterialTheme.typography.bodySmall)
                    Text("Per day: ${both(e.perDayUsd)}")
                    Text("Total: ${both(e.totalUsd)}", style = MaterialTheme.typography.titleMedium)
                    Text("Stay ${usd(e.byGroup.stay)} · Food ${usd(e.byGroup.food)} · Transport ${usd(e.byGroup.transport)} · Activities ${usd(e.byGroup.activities)}", style = MaterialTheme.typography.bodySmall)
                    PlanBuilder.budgetCheck(e.totalUsd, b.prefs)?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    if (home != null && homeRate == null) Text("No exchange rate for $home yet, so only US dollars are shown. Open Currency while online to load rates.", style = MaterialTheme.typography.bodySmall)
                    Text("ESTIMATES from mid-range prices, whatever stay you chose. Two or more people share rooms. Children are counted like adults. Flights are not included. Removing a stop does not change them.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (b.foodNotes.isNotEmpty()) item { AppCard(title = "Food") { b.foodNotes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) } } }
            if (b.extras.isNotEmpty()) item {
                AppCard(title = "More things to do here") { b.extras.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) } }
            }
            item {
                AppCard(title = "Keep it") {
                    Text("Stops have no map positions in the app's data, so there is no route to draw. Open Maps to look places up.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        persist(PlannerStore.add(saved, SavedPlan(0, country, "$name, ${editDays.size} days", editDays.size, b.prefs.travellers, false,
                            PlanBuilder.text(b, editDays, name) { both(it) }, System.currentTimeMillis())))
                        status = "Saved on this phone. Find it under Saved plans below. It works offline."
                    }) { Text("Save the plan offline") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(modifier = Modifier.weight(1f), onClick = { exportPdf(false) }) { Text("Make PDF") }
                        OutlinedButton(modifier = Modifier.weight(1f), onClick = { exportPdf(true) }) { Text("Share PDF") }
                    }
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { saveAsTrip(b) }) { Text("Save as my trip") }
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        CompareBus.pending = CompareRequest.FromPlanner(com.travelmate.app.logic.compare.CompareKind.FLIGHTS, country, b.prefs.cities, b.prefs.start, b.prefs.end, b.prefs.adults)
                    }) { Text("Compare flights and hotels") }
                }
            }
        }

        // ---- AI
        item {
            AppCard(title = "Make it fit me with AI") {
                if (!aiReady) {
                    Text("Optional. Add your key in AI settings and the AI can make a plan for your trip type and budget. The built-in plan works without it.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onOpenSettings) { Text("Open AI settings") }
                } else {
                    Text("Trip type", style = MaterialTheme.typography.bodySmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TripPlanner.TRIP_TYPES, key = { it }) { t -> FilterChip(selected = tripType == t, onClick = { tripType = t }, label = { Text(t) }) }
                    }
                    Text("Budget", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TripPlanner.BUDGETS.forEach { bg -> FilterChip(selected = budget == bg, onClick = { budget = bg }, label = { Text(bg) }) }
                    }
                    Text("Only the country, days, travellers, trip type and budget are sent. No personal data.", style = MaterialTheme.typography.bodySmall)
                    Button(enabled = !working && aiPending == null, onClick = { prepareAi() }) { Text("Review before sending") }
                }
            }
        }
        aiPending?.let { p ->
            item {
                AppCard(title = if (p.saved) "Saved answer found" else "This will be sent to ${provider.label}") {
                    Text(p.text)
                    if (p.saved) Text("You asked this before. Showing it uses no tokens and no internet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    else {
                        if (p.removed.isNotEmpty()) Text("Removed automatically: ${p.removed.joinToString(", ")}", color = MaterialTheme.colorScheme.error)
                        Text("Not sent: your passwords, documents, expenses, plans, recordings, exact location.", style = MaterialTheme.typography.bodySmall)
                        Text("Up to ${p.effMax} tokens of answer" + (if (settings.pricesKnown(provider)) ", highest cost about $${"%.3f".format(p.worstUsd)}" else "") + ".", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { sendAi(p) }) { Text(if (p.saved) "Show saved answer" else "Send") }
                        TextButton(onClick = { aiPending = null }) { Text("Cancel") }
                    }
                }
            }
        }
        if (status.isNotEmpty()) item { Text(status, style = MaterialTheme.typography.bodySmall) }

        // ---- saved
        item { SectionTitle("Saved plans (${saved.size})") }
        if (saved.isEmpty()) item { Text("Nothing saved yet. Saved plans work offline.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(saved, key = { it.id }) { s ->
            AppCard {
                Text(s.title, style = MaterialTheme.typography.titleSmall)
                Text((if (s.ai) "AI plan note" else "Built-in plan") + " · ${s.travellers} traveller${if (s.travellers > 1) "s" else ""} · saved " +
                    java.time.Instant.ofEpochMilli(s.savedAt).atZone(ZoneId.systemDefault()).toLocalDate(), style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(onClick = { viewing = s }) { Text("Open") }
                    TextButton(onClick = { deleting = s }) { Text("Delete") }
                }
            }
        }
    }

    // a saved plan can hold a lot of editing: ask before it is gone
    deleting?.let { s ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleting = null }, title = { Text("Delete this plan?") },
            text = { Text("\"${s.title}\" will be removed from this phone.") },
            confirmButton = { TextButton(onClick = { persist(PlannerStore.delete(saved, s.id)); deleting = null }) { Text("Delete it") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep it") } })
    }

    // ---- pickers
    val close = { picker = "" }
    when (picker) {
        "dest" -> DestPick(TripPlanner.countries().map { it to LangData.countryName(it.uppercase()) }, visited, country, cities, { country = it; built = null; noPlan = false }, { cities = it }, close)
        "dates" -> DatesPick(start, end, days, { start = it }, { end = it }, { days = it }, TripPlanner.MAX_DAYS, close)
        "trav" -> CountPick("Travellers", listOf(Triple("Adults", adults, 1..19), Triple("Children", children, 0..19)), { i, v -> if (i == 0) adults = v else children = v }, close)
        "purpose" -> SinglePick("Purpose", PlanBuilder.PURPOSES, purpose, { purpose = it }, close)
        "budget" -> BudgetPick(budgetText, budgetPer, budgetUnit, { budgetText = it }, { budgetPer = it }, close)
        "stay" -> SinglePick("Stay preference", PlanBuilder.STAYS, stay, { stay = it }, close)
        "food" -> MultiPick("Food preference", PlanBuilder.Food.values().map { it.label }, food, { food = it }, close)
        "pace" -> SinglePick("Travel pace", PlanBuilder.Pace.values().map { it.label }, pace.label, { l -> pace = PlanBuilder.Pace.values().first { it.label == l } }, close)
        "interests" -> MultiPick("Interests", PlanBuilder.Interest.values().map { it.label }, interests, { interests = it }, close)
        "transport" -> SinglePick("Transport", PlanBuilder.Transport.values().map { it.label }, transport.label, { l -> transport = PlanBuilder.Transport.values().first { it.label == l } }, close)
    }

    noteFor?.let { (di, si) ->
        var t by remember { mutableStateOf(editDays.getOrNull(di)?.stops?.getOrNull(si)?.note.orEmpty()) }
        AlertDialog(onDismissRequest = { noteFor = null }, title = { Text("Note for this stop") },
            text = { OutlinedTextField(t, { t = it.take(200) }, label = { Text("Your note") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { editDays.getOrNull(di)?.let { d -> editDays = editDays.toMutableList().also { it[di] = PlanBuilder.setNote(d, si, t) } }; noteFor = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { noteFor = null }) { Text("Cancel") } })
    }
    addFor?.let { di ->
        var t by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { addFor = null }, title = { Text("Add a stop") },
            text = { OutlinedTextField(t, { t = it.take(120) }, label = { Text("Place or activity") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { editDays.getOrNull(di)?.let { d -> editDays = editDays.toMutableList().also { it[di] = PlanBuilder.addStop(d, t) } }; addFor = null }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { addFor = null }) { Text("Cancel") } })
    }

    viewing?.let { s ->
        AlertDialog(onDismissRequest = { viewing = null }, title = { Text(s.title) },
            text = { LazyColumn { item { Text(s.text, style = MaterialTheme.typography.bodyMedium) } } },
            confirmButton = { TextButton(onClick = { viewing = null }) { Text("Close") } })
    }

    addDayFor?.let { idx ->
        val d = editDays.getOrNull(idx)
        var dateText by remember { mutableStateOf((built?.days?.getOrNull(idx)?.date ?: LocalDate.now().plusDays(idx.toLong())).toString()) }
        if (d != null) AlertDialog(
            onDismissRequest = { addDayFor = null }, title = { Text("Add day ${idx + 1} to my Plan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This adds one Plan item at 09:00 with the day's stops in the notes.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(dateText, { dateText = it }, label = { Text("Date (year-month-day)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val date = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                    if (date == null) { status = "Use a date like ${LocalDate.now()}." } else {
                        val ms = date.atTime(LocalTime.of(9, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        scope.launch {
                            EventReminders.add(ctx, db.events(), Event(title = "$name day ${idx + 1}: ${d.title}", timeMillis = ms,
                                notes = d.stops.joinToString("\n") { s -> "${s.time}: ${s.text}" + if (s.note.isNotBlank()) " (${s.note})" else "" }))
                            status = "Added to your Plan for $date."
                        }
                        addDayFor = null
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { addDayFor = null }) { Text("Cancel") } },
        )
    }
}
