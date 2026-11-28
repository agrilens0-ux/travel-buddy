package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.travelmate.app.ai.ParsedPlan
import com.travelmate.app.ai.PlanTime
import com.travelmate.app.ai.Pricing
import com.travelmate.app.ai.Prompts
import com.travelmate.app.ai.Scrubber
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Event
import com.travelmate.app.data.EventDao
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.lang.LangData
import com.travelmate.app.ui.theme.AppCard
import java.time.LocalDate
import kotlinx.coroutines.launch

/** What is about to be sent, shown to the user for approval. Nothing leaves the phone before they tap Send. */
private data class Pending(
    val kind: Kind, val system: String, val text: String, val removed: List<String>,
    val requestedMax: Long, val effMax: Long, val effort: Effort, val worstUsd: Double, val saved: Boolean,
)

private data class Spec(val kind: Kind, val system: String, val text: String, val maxTokens: Long, val effort: Effort)

@Composable
fun GuideScreen(settings: AiSettings, gateway: AiGateway, country: String?, events: EventDao, onOpenSettings: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val online by rememberOnline()
    val savedAnswers by AppDb.get(ctx).aiCache().guideAnswers().collectAsState(initial = emptyList())
    var planMode by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    // planner fields
    var start by remember { mutableStateOf("09:00") }
    var end by remember { mutableStateOf("18:00") }
    var interests by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("") }
    var pace by remember { mutableStateOf("Balanced") }
    var group by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    var pending by remember { mutableStateOf<Pending?>(null) }
    var working by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf<ParsedPlan?>(null) }
    var planDate by remember { mutableStateOf(LocalDate.now()) }
    var status by remember { mutableStateOf("") }
    var usageLine by remember { mutableStateOf("") }

    val voice = rememberVoiceInput(prompt = "Ask your question", onResult = { question = it }, onError = { status = it })
    val provider = settings.provider
    val ready = settings.enabled && settings.hasKey(provider)
    val countryName = if (settings.includeCountry && !country.isNullOrBlank()) LangData.countryName(country) else ""
    val where = listOf(city.trim(), countryName).filter { it.isNotEmpty() }.joinToString(", ")

    fun prepare() {
        status = ""; answer = ""; plan = null
        val spec: Spec = if (!planMode) {
            if (question.isBlank()) { status = "Type a question first."; return }
            val ctxLine = buildString { if (where.isNotEmpty()) append("I am in $where. "); append("Today is ${LocalDate.now()}.") }
            Spec(Kind.GUIDE, Prompts.GUIDE_SYSTEM, "$ctxLine\n\nQuestion: ${question.trim()}", Prompts.GUIDE_MAX_TOKENS, Effort.LOW)
        } else {
            planDate = LocalDate.now()
            if (!PlanTime.valid(start) || !PlanTime.valid(end)) { status = "Use times like 09:00 and 18:00."; return }
            val req = Prompts.PlanRequest(where, planDate.toString(), start.trim(), end.trim(), interests.trim(), budget.trim(), pace, group.trim(), busy.trim(), notes.trim())
            Spec(Kind.PLAN, Prompts.PLAN_SYSTEM, req.toText(), Prompts.PLAN_MAX_TOKENS, Effort.MEDIUM)
        }
        val scrubbed = Scrubber.scrub(spec.text)
        scope.launch {
            val saved = gateway.cachedAnswer(spec.kind, spec.system, scrubbed.text) != null
            val eff = gateway.effectiveMax(spec.kind, spec.maxTokens)
            val worst = if (saved) 0.0 else settings.cost(provider, Pricing.estimateTokens(spec.system + scrubbed.text), eff)
            when {
                !saved && !online -> status = "You are offline. Only answers you saved earlier work right now. Try again when you have a connection."
                !saved && settings.pricesKnown(provider) && !Budget.allowed(settings.usedUsd(), settings.capUsd, worst) ->
                    status = "This could take this month past your $${"%.2f".format(settings.capUsd)} limit. Raise it in Settings."
                else -> pending = Pending(spec.kind, spec.system, scrubbed.text, scrubbed.removed, spec.maxTokens, eff, spec.effort, worst, saved)
            }
        }
    }

    fun send(p: Pending) {
        pending = null; working = true; status = if (p.saved) "" else "Asking ${provider.label}…"
        scope.launch {
            try {
                val r = gateway.ask(p.kind, p.system, p.text, p.requestedMax, p.effort)
                usageLine = if (r.cached) "Saved answer. No tokens used."
                else "Used ${r.inputTokens + r.outputTokens} tokens" + (if (settings.pricesKnown(provider)) " (about $${"%.4f".format(settings.cost(provider, r.inputTokens, r.outputTokens))})" else "") +
                    ". This month: ${settings.usedTokensTotal()} of ${settings.tokenCap} tokens."
                status = ""
                when {
                    r.refused -> status = "The service declined to answer that."
                    r.text.isBlank() -> status = "The service sent an empty answer. Try a shorter question, or turn off economy mode in Settings."
                    p.kind == Kind.PLAN -> { plan = Prompts.parsePlan(r.text); if (plan == null) answer = r.text }
                    else -> answer = r.text.trim()
                }
            } catch (e: AiException) { status = e.message ?: "Something went wrong." }
            catch (e: Exception) { status = "Something went wrong (${e.javaClass.simpleName})." }
            working = false
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { com.travelmate.app.ui.theme.ScreenHeader("Pocket Guide", "Ask about where you are, or plan your day (your own AI key)", com.travelmate.app.ui.theme.PageIcons.Guide) }
        item {
            if (!ready) {
                AppCard(title = "Pocket Guide and Day Planner") {
                    Text("Ask about customs, food, transport and safety wherever you are, or have a full day planned for you.", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (!settings.enabled) "It is switched off. To use it, turn it on in Settings and paste your own key for ChatGPT, Gemini, Claude or another service. You pay that service directly, and you see exactly what is sent before every request."
                        else "Paste your ${provider.label} key in Settings to start.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = onOpenSettings) { Text("Open Settings") }
                }
            } else {
              AppCard(title = if (planMode) "Plan my day" else "Ask a question") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { planMode = false; pending = null }) { Text(if (!planMode) "● Ask a question" else "Ask a question") }
                        TextButton(onClick = { planMode = true; pending = null }) { Text(if (planMode) "● Plan my day" else "Plan my day") }
                    }
                }
                Text("${provider.label} · ${settings.model(provider)}" + if (settings.economy) " · economy" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!online) Text("You are offline. Answers you saved before still work, and are listed below.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

                OutlinedTextField(city, { city = it }, label = { Text("City or area (optional)") }, modifier = Modifier.fillMaxWidth())
                if (countryName.isNotEmpty()) Text("Country that will be included: $countryName", style = MaterialTheme.typography.bodySmall)

                if (!planMode) {
                    OutlinedTextField(question, { question = it }, label = { Text("Ask anything about where you are") }, modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { IconButton(onClick = voice) { Icon(Icons.Filled.Mic, "Speak your question") } })
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(start, { start = it }, label = { Text("Start") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(end, { end = it }, label = { Text("End") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(interests, { interests = it }, label = { Text("Interests, e.g. food, old buildings") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(budget, { budget = it }, label = { Text("Budget for the day (optional)") }, modifier = Modifier.fillMaxWidth())
                    Row { listOf("Relaxed", "Balanced", "Packed").forEach { p -> TextButton(onClick = { pace = p }) { Text(if (pace == p) "● $p" else p) } } }
                    OutlinedTextField(group, { group = it }, label = { Text("Who is with you (optional)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(busy, { busy = it }, label = { Text("Busy times, e.g. meeting 15:00-17:00") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(notes, { notes = it }, label = { Text("Anything else (optional)") }, modifier = Modifier.fillMaxWidth())
                }
                Button(enabled = !working && pending == null, onClick = { prepare() }) { Text("Review before sending") }
              }
            }
            if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
        }

        pending?.let { p ->
            item {
                AppCard(title = if (p.saved) "Saved answer found" else "This will be sent to ${provider.label}") {
                    Text(p.text)
                    if (p.saved) Text("You asked this before. Showing the saved answer uses no tokens and no internet.", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    else {
                        if (p.removed.isNotEmpty()) Text("Removed automatically: ${p.removed.joinToString(", ")}", color = MaterialTheme.colorScheme.error)
                        Text("Not sent: your passwords, documents, expenses, plans, recordings, exact location.", style = MaterialTheme.typography.bodySmall)
                        Text("Up to ${p.effMax} tokens of answer" + (if (settings.pricesKnown(provider)) ", highest cost about $${"%.3f".format(p.worstUsd)}" else "") + ".", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { send(p) }) { Text(if (p.saved) "Show saved answer" else "Send") }
                        TextButton(onClick = { pending = null }) { Text("Cancel") }
                    }
                }
            }
        }

        if (answer.isNotEmpty()) item {
            AppCard {
                Text(answer)
                Text("Information can be out of date. Confirm hours, prices and rules locally.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        plan?.let { pl ->
            item {
                AppCard(title = "Your plan for $planDate") {
                    if (pl.summary.isNotEmpty()) Text(pl.summary)
                    pl.stops.forEach { s ->
                        Column(Modifier.padding(top = 4.dp)) {
                            Text("${s.time}  ${s.title}", style = MaterialTheme.typography.titleSmall)
                            if (s.note.isNotEmpty()) Text(s.note, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (pl.tips.isNotEmpty()) {
                        Text("Tips", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        pl.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    Text("Opening hours may have changed. Check important stops before you go.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        scope.launch {
                            var n = 0
                            pl.stops.forEach { s -> PlanTime.toMillis(planDate, s.time)?.let { ms -> EventReminders.add(ctx, events, Event(title = s.title, timeMillis = ms, notes = s.note)); n++ } }
                            status = "Added $n stops to your Plan, with reminders."
                        }
                    }) { Text("Add all to Plan") }
                }
            }
        }

        if (usageLine.isNotEmpty()) item { Text(usageLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

        // ---------------- saved answers: free and available offline ----------------
        if (savedAnswers.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Saved answers (${savedAnswers.size})", style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { scope.launch { AppDb.get(ctx).aiCache().deleteAll() } }) { Text("Clear all") }
                }
                Text("Work offline and cost nothing. Kept for 30 days.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(savedAnswers, key = { it.hash }) { a ->
                AppCard {
                    Text(a.prompt.substringAfter("Question: ", a.prompt).take(160), style = MaterialTheme.typography.titleSmall)
                    Text(a.answer, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { scope.launch { AppDb.get(ctx).aiCache().delete(a) } }) { Text("Delete") }
                }
            }
        }
    }
}
