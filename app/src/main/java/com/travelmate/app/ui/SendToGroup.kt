package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Expense
import com.travelmate.app.data.TravelGroup
import com.travelmate.app.group.GroupRepo
import com.travelmate.app.logic.GMember
import com.travelmate.app.logic.GroupBridge
import com.travelmate.app.logic.GroupState
import com.travelmate.app.logic.Splitter
import com.travelmate.app.money.PeopleStore
import com.travelmate.app.group.toLogic
import kotlinx.coroutines.launch

/** Used to jump between the Expenses and Group tabs and land on the right group or heading. Read once, then cleared. */
object CrossTab {
    @Volatile var group: String? = null
    @Volatile var heading: String? = null
}

/**
 * "Send to group": turns a personal expense into a group expense with the same amount, payer and split.
 * Names are matched to group members; any name that does not match is shown so you choose who it is (or leave them out).
 */
@Composable
fun SendToGroupDialog(db: AppDb, e: Expense, groups: List<TravelGroup>, firstGroup: String?, onClose: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    val repo = remember(db) { GroupRepo(db) }
    val store = androidx.compose.ui.platform.LocalContext.current.let { remember { PeopleStore(it) } }
    val participants = remember(e) { Splitter.names(e.participants) }
    var group by remember { mutableStateOf(groups.firstOrNull { it.groupId == firstGroup } ?: groups.singleOrNull()) }
    var members by remember { mutableStateOf<List<GMember>>(emptyList()) }
    var meId by remember { mutableStateOf("") }
    var overrides by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    var problem by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(group?.groupId) {
        val g = group ?: return@LaunchedEffect
        val st: GroupState = repo.state(g.groupId)
        members = st.members.values.filter { !it.removed }.sortedBy { it.name.lowercase() }
        meId = repo.profile()?.userId ?: ""
        overrides = emptyMap(); problem = ""
    }
    val already = group?.let { GroupBridge.alreadySent(store.links, e.id, it.groupId) } == true
    val r = if (group != null && meId.isNotEmpty()) GroupBridge.resolve(e.paidBy, participants, members, meId, overrides) else null

    AlertDialog(
        onDismissRequest = { onClose(null) },
        title = { Text("Send to a group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("\"${e.title}\": ${Splitter.format(e.amountMinor)} ${e.currency}, paid by ${e.paidBy}, shared by ${e.participants}.", style = MaterialTheme.typography.bodyMedium)
                if (groups.isEmpty()) Text("You have no group yet. Start one in the Group tab first.", style = MaterialTheme.typography.bodyMedium)
                else if (groups.size > 1 || group == null) {
                    Text("Which group?", style = MaterialTheme.typography.bodySmall)
                    groups.forEach { g -> if (g.groupId == group?.groupId) Button(onClick = { group = g }, modifier = Modifier.fillMaxWidth()) { Text(g.name) } else OutlinedButton(onClick = { group = g }, modifier = Modifier.fillMaxWidth()) { Text(g.name) } }
                } else Text("Group: ${group!!.name}", style = MaterialTheme.typography.titleSmall)
                if (already) Text("This expense was already sent to this group. Sending again adds a second copy.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (r != null && r.unmatched.isNotEmpty()) {
                    Text("These names are not in the group. Choose who each one is:", style = MaterialTheme.typography.bodySmall)
                    r.unmatched.forEach { n ->
                        var open by remember(n) { mutableStateOf(false) }
                        val isPayer = n.equals(e.paidBy.trim(), true)
                        androidx.compose.foundation.layout.Box {
                            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("$n  ▾") }
                            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                members.forEach { m -> DropdownMenuItem(text = { Text(if (m.userId == meId) "${m.name} (me)" else m.name) }, onClick = { overrides = overrides + (n.lowercase() to m.userId); open = false }) }
                                if (!isPayer) DropdownMenuItem(text = { Text("Leave out") }, onClick = { overrides = overrides + (n.lowercase() to null); open = false })
                            }
                        }
                    }
                }
                if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Text("The expense is added to the group with the same amount. Then send your update so friends see it.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(enabled = !busy && group != null && r != null && r.unmatched.isEmpty() && r.payerId != null, onClick = {
                val g = group ?: return@Button; val res = r ?: return@Button
                if (res.sharedIds.isEmpty()) { problem = "Nobody in the group shares this expense."; return@Button }
                busy = true
                scope.launch {
                    try {
                        val gx = repo.addExpense(g.groupId, e.title, e.amountMinor, e.currency, e.category, res.payerId!!, res.sharedIds, e.dateMillis)
                        store.links = GroupBridge.add(store.links, GroupBridge.Link(e.id, g.groupId, gx.id))
                        onClose("Sent to \"${g.name}\". Open the group and send your update so friends see it.")
                    } catch (x: Exception) { problem = explain(x); busy = false }
                }
            }) { Text("Send to group") }
        },
        dismissButton = { TextButton(onClick = { onClose(null) }) { Text("Cancel") } },
    )
}
