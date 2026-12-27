package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.AiGateway
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.ai.ModelPicker
import com.travelmate.app.ai.Pricing
import com.travelmate.app.ai.Provider
import com.travelmate.app.ui.theme.AppCard
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(settings: AiSettings, gateway: AiGateway) {
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }            // re-reads saved values after a change
    var enabled by remember { mutableStateOf(settings.enabled) }
    var provider by remember { mutableStateOf(settings.provider) }
    var keyInput by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(listOf<String>()) }
    var customBase by remember { mutableStateOf(settings.customBase) }
    var manualModel by remember { mutableStateOf(settings.chosenModel(provider).orEmpty()) }
    var priceIn by remember { mutableStateOf(settings.priceIn(provider).takeIf { it > 0 }?.toString() ?: "") }
    var priceOut by remember { mutableStateOf(settings.priceOut(provider).takeIf { it > 0 }?.toString() ?: "") }
    var providerMenu by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }

    val hasKey = remember(tick, provider) { settings.hasKey(provider) }
    val hint = remember(tick, provider) { settings.keyHint(provider) }
    val model = remember(tick, provider) { settings.model(provider) }

    fun switchTo(p: Provider) {
        provider = p; settings.provider = p; models = emptyList(); keyInput = ""; msg = ""
        manualModel = settings.chosenModel(p).orEmpty()
        priceIn = settings.priceIn(p).takeIf { it > 0 }?.toString() ?: ""
        priceOut = settings.priceOut(p).takeIf { it > 0 }?.toString() ?: ""
        tick++
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("AI settings", "Optional. Your own key, your own account", com.travelmate.app.ui.theme.PageIcons.Settings)
            com.travelmate.app.ui.theme.HintText("Pick the AI service you already use and paste your own key. You pay that service directly; Travel Buddy has no account or server. Everything else in the app stays on the phone.")
        }

        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Turn on the AI assistant", style = MaterialTheme.typography.titleSmall)
                    Switch(enabled, { enabled = it; settings.enabled = it })
                }
            }
        }

        // ---------------- service dropdown ----------------
        item {
            AppCard(title = "AI service") {
                androidx.compose.foundation.layout.Box {
                    OutlinedButton(onClick = { providerMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(provider.label, modifier = Modifier.weight(1f)); Icon(Icons.Filled.ArrowDropDown, null)
                    }
                    DropdownMenu(expanded = providerMenu, onDismissRequest = { providerMenu = false }) {
                        Provider.entries.forEach { p ->
                            DropdownMenuItem(
                                text = { Column { Text(p.label); Text(p.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                                trailingIcon = { if (settings.hasKey(p)) Text("key saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) },
                                onClick = { providerMenu = false; switchTo(p) },
                            )
                        }
                    }
                }
                Text(provider.note, style = MaterialTheme.typography.bodySmall)
            }
        }

        // ---------------- key ----------------
        item {
            AppCard(title = "${provider.label} key") {
                Text(provider.keyHelp + ". Paste it once. It is stored encrypted by the phone's secure hardware, never shown again, never put in backups, and sent only to that service when you ask something.", style = MaterialTheme.typography.bodySmall)
                if (provider == Provider.CUSTOM) OutlinedTextField(customBase, { customBase = it; settings.customBase = it }, label = { Text("Service web address, e.g. https://api.groq.com/openai/v1") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                if (hasKey) Text("Key saved ($hint)" + if (remember(tick, provider) { settings.keyIsPlain(provider) }) ". This phone's secure hardware would not take it, so it is kept in the app's private storage." else "", color = MaterialTheme.colorScheme.primary)
                else if (remember(tick, provider) { settings.keyUnreadable(provider) }) Text("A key is stored but this phone can no longer read it. Paste it again.", color = MaterialTheme.colorScheme.error)
                OutlinedTextField(keyInput, { keyInput = it.trim() }, label = { Text(if (hasKey) "Paste a new key to replace it" else "Paste API key") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        msg = when {
                            keyInput.isBlank() -> "Paste your key first."
                            keyInput.any { it.isWhitespace() } -> "The key has a space or line break in it. Paste only the key."
                            else -> {
                                // Always store what was pasted. A key that looks unusual is saved too, with a note.
                                val odd = !provider.looksLikeKey(keyInput)
                                val err = settings.saveAndVerify(provider, keyInput); tick++
                                if (err == null) {
                                    keyInput = ""
                                    "Key saved." + (if (odd) " It does not look like a usual ${provider.label} key" + (provider.keyPrefix?.let { " (they start with $it)" } ?: "") + ", so use Test to check it." else " Tap Test to check it.")
                                } else "The key could NOT be saved: $err. Restart the phone and try again."
                            }
                        }
                    }) { Text("Save key") }
                    if (hasKey) TextButton(onClick = { settings.clearKey(provider); models = emptyList(); tick++; msg = "Key removed from this phone." }) { Text("Remove key") }
                }
            }
        }

        // ---------------- model ----------------
        item {
            AppCard(title = "Model") {
                Text(
                    if (provider == Provider.CLAUDE) Pricing.find(model).let { "${it.label}: about $${"%.2f".format(it.inPerM)} in / $${"%.2f".format(it.outPerM)} out per million tokens" }
                    else if (model.isBlank()) "No model chosen yet." else "Using: $model",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(enabled = hasKey && !busy, onClick = {
                        busy = true; msg = "Checking your key…"
                        scope.launch {
                            msg = try {
                                val list = gateway.listModels(provider)
                                models = list
                                if (settings.chosenModel(provider) == null) ModelPicker.pickCheap(provider, list)?.let { settings.setModel(provider, it); manualModel = it }
                                tick++
                                "Key works. ${list.size} models available. This check is free."
                            } catch (e: AiException) { e.message ?: "Check failed." } catch (e: Exception) { "Check failed: ${e.javaClass.simpleName}" }
                            busy = false
                        }
                    }) { Text(if (busy) "Checking…" else "Load my models") }
                    androidx.compose.material3.OutlinedButton(enabled = hasKey && !busy, onClick = {          // a blank model is reported by the test itself instead of silently greying the button
                        busy = true; msg = "Sending a test message…"
                        scope.launch {
                            msg = try {
                                val r = gateway.ask(com.travelmate.app.ai.Kind.TEST, "Reply with the single word OK.", "Say OK.", 16, com.travelmate.app.ai.Effort.LOW)
                                if (r.refused) "The service answered but declined the test." else "It works: ${provider.label} replied \"${r.text.trim().take(40)}\" using ${r.inputTokens + r.outputTokens} tokens (a tiny cost)."
                            } catch (e: AiException) { e.message ?: "Test failed." } catch (e: Exception) { "Test failed: ${e.javaClass.simpleName}" }
                            busy = false
                        }
                    }) { Text("Test") }
                    if (models.isNotEmpty()) androidx.compose.foundation.layout.Box {
                        OutlinedButton(onClick = { modelMenu = true }) { Text("Choose"); Icon(Icons.Filled.ArrowDropDown, null) }
                        DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                            models.take(40).forEach { m ->
                                DropdownMenuItem(text = { Text(m) }, onClick = { modelMenu = false; settings.setModel(provider, m); manualModel = m; tick++ })
                            }
                        }
                    }
                }
                OutlinedTextField(manualModel, { manualModel = it; settings.setModel(provider, it); tick++ }, label = { Text("Model name (you can type one)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                if (provider != Provider.CLAUDE) {
                    Text("Optional: enter the service's prices (US dollars per million tokens) so spending can be estimated.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(priceIn, { priceIn = it.filter { c -> c.isDigit() || c == '.' }; settings.setPrices(provider, priceIn.toDoubleOrNull() ?: 0.0, priceOut.toDoubleOrNull() ?: 0.0) },
                            label = { Text("Input price") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(priceOut, { priceOut = it.filter { c -> c.isDigit() || c == '.' }; settings.setPrices(provider, priceIn.toDoubleOrNull() ?: 0.0, priceOut.toDoubleOrNull() ?: 0.0) },
                            label = { Text("Output price") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    }
                }
                if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
            }
        }

        // ---------------- economy ----------------
        if (!more) item { TextButton(onClick = { more = true }, modifier = Modifier.fillMaxWidth()) { Text("More: economy mode and monthly limits") } }
        if (more) item {
            var economy by remember { mutableStateOf(settings.economy) }
            AppCard(title = "Use as little as possible") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Economy mode", style = MaterialTheme.typography.titleSmall)
                        Text("Short answers, the lowest thinking effort, the cheapest model until you pick another, and every answer remembered so asking again is free and works offline.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(economy, { economy = it; settings.economy = it; tick++ })
                }
            }
        }

        // ---------------- limits and usage ----------------
        if (more) item {
            var cap by remember { mutableStateOf(settings.tokenCap) }
            var usd by remember { mutableStateOf(settings.capUsd) }
            var used by remember(tick) { mutableStateOf(settings.usedTokens()) }
            AppCard(title = "Monthly limits") {
                Text("The app refuses to send a request that could pass these limits.", style = MaterialTheme.typography.bodySmall)
                Text("Tokens (all services together)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(100_000L to "100K", 300_000L to "300K", 1_000_000L to "1M", 3_000_000L to "3M").forEach { (v, label) ->
                        TextButton(onClick = { cap = v; settings.tokenCap = v }) { Text(if (cap == v) "● $label" else label) }
                    }
                }
                if (settings.pricesKnown(provider)) {
                    Text("Spending", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1.0, 2.0, 5.0, 10.0, 25.0).forEach { v -> TextButton(onClick = { usd = v; settings.capUsd = v }) { Text(if (usd == v) "● $${v.toInt()}" else "$${v.toInt()}") } }
                    }
                }
                Text("This month: ${used.first + used.second} of $cap tokens" + (if (settings.usedUsd() > 0) ", about $${"%.3f".format(settings.usedUsd())}" else "") +
                    ". ${settings.cacheHits()} answers came from saved answers at no cost.")
                TextButton(onClick = { settings.resetUsage(); tick++ }) { Text("Reset this month's counter") }
            }
        }

        item {
            var country by remember { mutableStateOf(settings.includeCountry) }
            AppCard(title = "Privacy") {
                Text(
                    "Only the text you approve is sent, with card numbers, emails, phone and passport numbers, passwords and PINs removed. You see exactly what will be sent before each request. " +
                        "Your passwords, documents, expenses, plans, recordings and exact location are never sent. The chosen service's own data policy applies to what you send.",
                    style = MaterialTheme.typography.bodySmall,
                )
                LabeledCheck(country, { country = it; settings.includeCountry = it }, "Include my country in requests")
            }
        }
    }
}
