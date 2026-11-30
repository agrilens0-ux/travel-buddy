package com.travelmate.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** One compact input row: a label and the current value. Tapping it opens a small picker. */
@Composable
internal fun PlannerRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(0.42f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, maxLines = 3, modifier = Modifier.weight(0.58f))
        Text("›", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SinglePick(title: String, options: List<String>, selected: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) },
        text = {
            LazyColumn {
                items(options, key = { it }) { o ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(o); onClose() }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = o == selected, onClick = { onPick(o); onClose() }); Text(o)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } })
}

@Composable
internal fun MultiPick(title: String, options: List<String>, selected: Set<String>, onChange: (Set<String>) -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) },
        text = {
            Column {
                options.forEach { o ->
                    val on = o in selected
                    Row(Modifier.fillMaxWidth().clickable { onChange(if (on) selected - o else selected + o) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, onCheckedChange = { onChange(if (on) selected - o else selected + o) }); Text(o)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
}

@Composable
internal fun CountPick(title: String, rows: List<Triple<String, Int, IntRange>>, onChange: (Int, Int) -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEachIndexed { idx, (label, v, range) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$label: $v", modifier = Modifier.weight(1f))
                        OutlinedButton(enabled = v > range.first, onClick = { onChange(idx, v - 1) }) { Text("-") }
                        OutlinedButton(enabled = v < range.last, onClick = { onChange(idx, v + 1) }) { Text("+") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
}

/** Opens the system date picker. Android's own dialog, no extra dependency. */
internal fun pickDate(ctx: android.content.Context, initial: LocalDate, onPicked: (LocalDate) -> Unit) {
    android.app.DatePickerDialog(ctx, { _, y, m, d -> onPicked(LocalDate.of(y, m + 1, d)) }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
}

@Composable
internal fun DatesPick(start: LocalDate?, end: LocalDate?, days: Int, onStart: (LocalDate?) -> Unit, onEnd: (LocalDate?) -> Unit, onDays: (Int) -> Unit, maxDays: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(onDismissRequest = onClose, title = { Text("Travel dates") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickDate(ctx, start ?: LocalDate.now()) { s -> onStart(s); if (end != null && end.isBefore(s)) onEnd(s) } }, modifier = Modifier.fillMaxWidth()) { Text("Departure: " + (start?.toString() ?: "choose a date")) }
                OutlinedButton(onClick = { pickDate(ctx, end ?: start ?: LocalDate.now()) { e -> onEnd(e); if (start == null || start.isAfter(e)) onStart(e) } }, modifier = Modifier.fillMaxWidth()) { Text("Return: " + (end?.toString() ?: "choose a date")) }
                if (start != null && end != null) Text("${java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1} days", style = MaterialTheme.typography.bodySmall)
                else {
                    Text("Or just pick the number of days", style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Days: $days", modifier = Modifier.weight(1f))
                        OutlinedButton(enabled = days > 1, onClick = { onDays(days - 1) }) { Text("-") }
                        OutlinedButton(enabled = days < maxDays, onClick = { onDays(days + 1) }) { Text("+") }
                    }
                }
                if (start != null || end != null) TextButton(onClick = { onStart(null); onEnd(null) }) { Text("Clear dates") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
}

@Composable
internal fun BudgetPick(text: String, perPerson: Boolean, unit: String, onText: (String) -> Unit, onPer: (Boolean) -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text("Budget") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { onText(it.filter { c -> c.isDigit() }.take(9)) }, label = { Text("Amount in $unit (optional)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (perPerson) "Per person" else "Total for everyone", modifier = Modifier.weight(1f))
                    Switch(checked = perPerson, onCheckedChange = onPer)
                }
                Text("Used only to compare with the estimate. Leave empty to skip.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
}

@Composable
internal fun DestPick(countries: List<Pair<String, String>>, visited: List<String>, country: String, cities: String, onCountry: (String) -> Unit, onCities: (String) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onClose, title = { Text("Destination and cities") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(cities, onCities, label = { Text("Cities, separated by commas") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(q, { q = it }, label = { Text("Find a country") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.defaultMinSize(minHeight = 160.dp)) {
                    val list = countries.filter { it.second.contains(q, true) }.sortedByDescending { it.first in visited }
                    items(list, key = { it.first }) { (iso, name) ->
                        Row(Modifier.fillMaxWidth().clickable { onCountry(iso) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = iso == country, onClick = { onCountry(iso) })
                            Text(name + if (iso in visited) "  (you were here)" else "")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
}
