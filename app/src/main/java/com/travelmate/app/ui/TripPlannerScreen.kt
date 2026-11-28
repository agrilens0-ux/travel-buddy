package com.travelmate.app.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.travelmate.app.logic.PlanText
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
 * The Trip Planner tab for the AI section.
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
    val file = remember { PlannerFile(java.io.File(ctx.filesDir, "trip_plans.json")) }
    var saved by remember { mutableStateOf(file.load()) }
    val provider = settings.provider
    val aiReady = settings.enabled && settings.hasKey(provider)

    val visited = remember(stays, currentCountry) {
        (listOfNotNull(currentCountry?.lowercase()) + stays.map { it.country.lowercase() }).filter { it.length == 2 }.distinct()
    }
    var country by remember(visited) { mutableStateOf(visited.firstOrNull { TripPlanner.has(it) } ?: visited.firstOrNull() ?: "vn") }
    var days by remember { mutableStateOf(5) }
    var travellers by remember { mutableStateOf(1) }
    var tripType by remember { mutableStateOf(TripPlanner.TRIP_TYPES.first()) }
    var budget by remember { mutableStateOf("Medium") }
    var menu by remember { mutableStateOf(false) }
    val open = remember { mutableStateMapOf<Int, Boolean>() }
    var status by remember { mutableStateOf("") }
    var viewing by remember { mutableStateOf<SavedPlan?>(null) }
    var addDayFor by remember { mutableStateOf<Int?>(null) }
    var aiPending by remember { mutableStateOf<AiPending?>(null) }
    var working by remember { mutableStateOf(false) }

    val plan = remember(country, days) { TripPlanner.forCountry(country, days) }
    val name = LangData.countryName(country.uppercase())
    val rateMap = rates()
    val home = homeCurrency?.uppercase()?.takeIf { it != "USD" && CurrencyLogic.isCode(it) }
    fun usd(v: Double) = "$" + CurrencyLogic.format(v, "USD").substringBefore(".00")
    fun both(v: Double): String {
        val conv = if (home != null) TripPlanner.convert(v, home, rateMap) else null
        return usd(v) + if (conv != null) " (about ${CurrencyLogic.format(conv, home!!)} $home)" else ""
    }
    fun persist(l: List<SavedPlan>) { saved = l; runCatching { file.save(l) }.onFailure { status = "Could not save on this phone." } }

    fun prepareAi() {
        status = ""
        val text = TripPlanner.aiRequest(country, name, days, travellers, tripType, budget)
        val scrubbed = Scrubber.scrub(text)
        scope.launch {
            val isSaved = gateway.cachedAnswer(Kind.PLAN, PLANNER_SYSTEM, scrubbed.text) != null
            val eff = gateway.effectiveMax(Kind.PLAN, 3000L)
            val worst = if (isSaved) 0.0 else settings.cost(provider, Pricing.estimateTokens(PLANNER_SYSTEM + scrubbed.text), eff)
            when {
                !isSaved && !online -> status = "You are offline. The built-in plan above still works. Try the AI again when you have a connection."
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
                        val sp = SavedPlan(0, country, "$name, $days days (AI, $tripType)", days, travellers, true,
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

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("Trip Planner", "A ready day-by-day plan, things to do and rough costs", PageIcons.Plan) }
        item {
            Text(TripPlanner.HONEST_NOTE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // ---- choose country, days, travellers
        item {
            AppCard(title = "Where to?") {
                if (visited.isNotEmpty()) {
                    Text("Places you have been or are in now", style = MaterialTheme.typography.bodySmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visited, key = { it }) { c ->
                            FilterChip(selected = c == country, onClick = { country = c; open.clear() }, label = { Text(LangData.countryName(c.uppercase())) })
                        }
                    }
                }
                Row {
                    OutlinedButton(onClick = { menu = true }) { Text("Choose another country") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        TripPlanner.countries().sortedBy { LangData.countryName(it.uppercase()) }.forEach { c ->
                            DropdownMenuItem(text = { Text(LangData.countryName(c.uppercase())) }, onClick = { country = c; menu = false; open.clear() })
                        }
                    }
                }
                Text("Selected: $name", style = MaterialTheme.typography.titleMedium)
                Stepper("Days", days, 1, TripPlanner.MAX_DAYS) { days = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 5, 7).forEach { n -> FilterChip(selected = days == n, onClick = { days = n }, label = { Text("$n days") }) }
                }
                Stepper("Travellers", travellers, 1, 20) { travellers = it }
            }
        }

        if (plan == null) {
            item {
                AppCard(title = "No built-in plan for $name yet") {
                    Text("There is no ready plan for this country in the app yet. ${if (aiReady) "You can ask the AI below to make one." else "Pick another country, or turn on AI in Settings to make one."}")
                }
            }
        } else {
            item {
                AppCard(title = plan.title) {
                    Text("Best for: ${plan.bestFor}", style = MaterialTheme.typography.bodyMedium)
                    Text(plan.source + " Last checked ${plan.lastChecked}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { SectionTitle("Day by day") }
            items(plan.days.size, key = { "d$country$it" }) { i ->
                val d = plan.days[i]
                val isOpen = open[i] ?: (i == 0)
                AppCard(Modifier.clickable { open[i] = !isOpen }) {
                    Text("Day ${i + 1}: ${d.title}", style = MaterialTheme.typography.titleMedium)
                    Text("About ${usd(d.cost.total)} per person", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (isOpen) {
                        Text("Morning: ${d.morning}"); Text("Afternoon: ${d.afternoon}"); Text("Evening: ${d.evening}")
                        Text("Stay ${usd(d.cost.stay)}, food ${usd(d.cost.food)}, transport ${usd(d.cost.transport)}, activities ${usd(d.cost.activities)}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { addDayFor = i }) { Text("Add this day to my Plan") }
                    } else Text("Tap to open", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }

            item { SectionTitle("Things to do here") }
            val things = TripPlanner.thingsToDo(country)
            item {
                AppCard {
                    things.forEach { t ->
                        Column(Modifier.padding(vertical = 2.dp)) {
                            Text(t.name, style = MaterialTheme.typography.titleSmall)
                            Text("${t.category.label} · " + (if (t.costUsd <= 0.0) "free or very cheap" else "about ${usd(t.costUsd)}") + " · ${t.note}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item {
                val e = TripPlanner.totalEstimate(plan, travellers)
                AppCard(title = "Estimated spending") {
                    Text("${plan.days.size} days, $travellers traveller${if (travellers > 1) "s" else ""}", style = MaterialTheme.typography.bodySmall)
                    Text("Per day: ${both(e.perDayUsd)}")
                    Text("Total: ${both(e.totalUsd)}", style = MaterialTheme.typography.titleMedium)
                    Text("Stay ${usd(e.byGroup.stay)} · Food ${usd(e.byGroup.food)} · Transport ${usd(e.byGroup.transport)} · Activities ${usd(e.byGroup.activities)}", style = MaterialTheme.typography.bodySmall)
                    if (home != null && TripPlanner.convert(1.0, home, rateMap) == null) Text("No exchange rate for $home yet, so only US dollars are shown. Open Currency while online to load rates.", style = MaterialTheme.typography.bodySmall)
                    Text("Mid-range prices. Two or more people share rooms. Flights are not included. These are rough estimates.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val text = PlanText.render(plan, travellers) { both(it) }
                        persist(PlannerStore.add(saved, SavedPlan(0, country, "$name, ${plan.days.size} days", plan.days.size, travellers, false, text, System.currentTimeMillis())))
                        status = "Saved. Find it under Saved plans below."
                    }) { Text("Save this plan") }
                }
            }
        }

        // ---- AI
        item {
            AppCard(title = "Make it fit me with AI") {
                if (!aiReady) {
                    Text("Optional. With your own AI key, the AI can make a plan for your trip type and budget. The built-in plan works without it.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onOpenSettings) { Text("Open Settings") }
                } else {
                    Text("Trip type", style = MaterialTheme.typography.bodySmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TripPlanner.TRIP_TYPES, key = { it }) { t -> FilterChip(selected = tripType == t, onClick = { tripType = t }, label = { Text(t) }) }
                    }
                    Text("Budget", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TripPlanner.BUDGETS.forEach { b -> FilterChip(selected = budget == b, onClick = { budget = b }, label = { Text(b) }) }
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
                    TextButton(onClick = { persist(PlannerStore.delete(saved, s.id)) }) { Text("Delete") }
                }
            }
        }
    }

    viewing?.let { s ->
        AlertDialog(onDismissRequest = { viewing = null }, title = { Text(s.title) },
            text = { LazyColumn { item { Text(s.text, style = MaterialTheme.typography.bodyMedium) } } },
            confirmButton = { TextButton(onClick = { viewing = null }) { Text("Close") } })
    }

    addDayFor?.let { idx ->
        val d = plan?.days?.getOrNull(idx)
        var dateText by remember { mutableStateOf(LocalDate.now().plusDays(idx.toLong()).toString()) }
        if (d != null) AlertDialog(
            onDismissRequest = { addDayFor = null }, title = { Text("Add day ${idx + 1} to my Plan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This adds one Plan item at 09:00 with the day's morning, afternoon and evening in the notes.", style = MaterialTheme.typography.bodySmall)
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
                                notes = "Morning: ${d.morning}\nAfternoon: ${d.afternoon}\nEvening: ${d.evening}"))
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

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text("$label: $value", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(end = 8.dp))
        OutlinedButton(enabled = value > min, onClick = { onChange(value - 1) }) { Text("-") }
        OutlinedButton(enabled = value < max, onClick = { onChange(value + 1) }) { Text("+") }
    }
}
