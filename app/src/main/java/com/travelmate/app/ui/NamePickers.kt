package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travelmate.app.logic.People

/** A small box to type a new name, used by the "Add a new name" choice of the drop-downs. */
@Composable
fun AddNameDialog(onAdd: (String) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Add a new name") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(text, { text = it.take(People.MAX_LEN) }, label = { Text("Name, e.g. Raj") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("It is saved, so you can pick it next time.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = People.clean(text) != null, onClick = { onAdd(text); onClose() }) { Text("Save name") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** Pick one name from the saved ones, or choose "Add a new name". */
@Composable
fun NameDropdown(label: String, value: String, options: List<String>, onPick: (String) -> Unit, onAddNew: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(value.ifBlank { "Choose a name" }, modifier = Modifier.weight(1f))
            Text("▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { n -> DropdownMenuItem(text = { Text(n) }, onClick = { onPick(n); open = false }) }
            DropdownMenuItem(text = { Text("+ Add a new name", color = MaterialTheme.colorScheme.primary) }, onClick = { open = false; adding = true })
        }
    }
    if (adding) AddNameDialog(onAdd = onAddNew, onClose = { adding = false })
}

/** Tick several names (stays open while you tick), or choose "Add a new name". */
@Composable
fun NameMultiDropdown(label: String, selected: List<String>, options: List<String>, onToggle: (String) -> Unit, onAddNew: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (selected.isEmpty()) "Choose names" else selected.joinToString(", "), modifier = Modifier.weight(1f))
            Text("▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { n ->
                val on = selected.any { it.equals(n, true) }
                DropdownMenuItem(
                    text = { Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Checkbox(checked = on, onCheckedChange = null); Text(n, modifier = Modifier.padding(start = 8.dp)) } },
                    onClick = { onToggle(n) },
                )
            }
            DropdownMenuItem(text = { Text("+ Add a new name", color = MaterialTheme.colorScheme.primary) }, onClick = { open = false; adding = true })
            DropdownMenuItem(text = { Text("Done", color = MaterialTheme.colorScheme.primary) }, onClick = { open = false })
        }
    }
    if (adding) AddNameDialog(onAdd = onAddNew, onClose = { adding = false })
}
