package com.travelmate.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.AiGateway
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.ai.Effort
import com.travelmate.app.ai.Kind
import com.travelmate.app.ai.Pricing
import com.travelmate.app.ai.Prompts
import com.travelmate.app.ai.Scrubber
import com.travelmate.app.lang.LangData
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * "What might they mean?" for one line someone said. Like every AI request it shows exactly what will be sent,
 * with personal details removed, and waits for the user to approve it.
 */
@Composable
fun InsightDialog(
    original: String, english: String, langCode: String, country: String?,
    ai: AiSettings, gateway: AiGateway, onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val p = ai.provider
    val where = if (ai.includeCountry && !country.isNullOrBlank()) " in ${LangData.countryName(country)}" else ""
    val raw = buildString {
        append("The person spoke ${LangData.name(langCode)}$where. Today is ${LocalDate.now()}.\n")
        if (original.isNotBlank()) append("Their words: $original\n")
        append("Machine translation: $english")
    }
    val scrubbed = remember(raw) { Scrubber.scrub(raw) }
    val effMax = remember(scrubbed) { gateway.effectiveMax(Kind.INSIGHT, Prompts.INSIGHT_MAX_TOKENS) }
    val worst = remember(scrubbed, p) { ai.cost(p, Pricing.estimateTokens(Prompts.INSIGHT_SYSTEM + scrubbed.text), effMax) }
    var saved by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    LaunchedEffect(scrubbed) { saved = gateway.cachedAnswer(Kind.INSIGHT, Prompts.INSIGHT_SYSTEM, scrubbed.text) != null }

    AlertDialog(
        onDismissRequest = { if (!sending) onClose() },
        title = { Text("What might they mean?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (result.isEmpty()) {
                    Text(if (saved) "Saved answer found for this line:" else "This will be sent to ${p.label}:", style = MaterialTheme.typography.titleSmall)
                    Text(scrubbed.text, Modifier.padding(vertical = 6.dp))
                    if (saved) Text("Showing it uses no tokens and no internet.", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    else {
                        if (scrubbed.removed.isNotEmpty()) Text("Removed automatically: ${scrubbed.removed.joinToString(", ")}", color = MaterialTheme.colorScheme.error)
                        Text("${ai.model(p)}. Up to $effMax tokens of answer" + (if (ai.pricesKnown(p)) ", highest cost about $${"%.3f".format(worst)}" else "") + ".", style = MaterialTheme.typography.bodySmall)
                        Text("Only this one line is sent. Nothing else from the conversation, and never any audio.", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text(result)
                    Text("This is an AI's careful reading, not a fact. Translations can be wrong and customs vary.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
                if (status.isNotEmpty()) Text(status, color = if (sending) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            if (result.isEmpty()) TextButton(enabled = !sending, onClick = {
                sending = true; status = if (saved) "" else "Asking ${p.label}…"
                scope.launch {
                    try {
                        val r = gateway.ask(Kind.INSIGHT, Prompts.INSIGHT_SYSTEM, scrubbed.text, Prompts.INSIGHT_MAX_TOKENS, Effort.MEDIUM)
                        if (r.refused || r.text.isBlank()) status = "The service declined to answer that." else { result = r.text.trim(); status = "" }
                    } catch (e: AiException) { status = e.message ?: "Something went wrong." }
                    catch (e: Exception) { status = "Something went wrong (${e.javaClass.simpleName})." }
                    sending = false
                }
            }) { Text(if (sending) "Working…" else if (saved) "Show" else "Send") }
            else TextButton(onClick = onClose) { Text("Done") }
        },
        dismissButton = { if (result.isEmpty()) TextButton(enabled = !sending, onClick = onClose) { Text("Cancel") } },
    )
}
