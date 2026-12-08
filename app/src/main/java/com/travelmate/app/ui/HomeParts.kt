package com.travelmate.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Atm
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.logic.HomePlan
import com.travelmate.app.logic.Shortcut
import com.travelmate.app.logic.Shortcuts
import com.travelmate.app.logic.TravelMode
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.NavRow
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget

/** Set by the "Add expense" tile: Expenses opens on the Add form with the cursor in the first box, so you can type straight away. */
object ExpenseBus { var focusAdd by mutableStateOf(false) }

/** A heading for a block of the dashboard, with an optional small action on the right. */
@Composable
fun HomeSection(title: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = Space.Xs, bottom = Space.S), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        if (actionLabel != null) TextButton(onClick = onAction, modifier = Modifier.defaultMinSize(minHeight = Space.MinTouch)) { Text(actionLabel) }
    }
}

fun shortcutIcon(key: String): ImageVector = when (key) {
    "speak" -> PageIcons.Speak; "talk" -> PageIcons.Talk; "chat" -> PageIcons.Chat; "camera" -> Icons.Filled.CameraAlt; "phrases" -> Icons.Filled.Forum
    "taxi" -> Icons.Filled.LocalTaxi; "back" -> Icons.Filled.Navigation; "expense" -> Icons.Filled.Payments; "currency" -> Icons.Filled.CurrencyExchange
    "group" -> Icons.Filled.Groups; "maps" -> Icons.Filled.Map; "food" -> Icons.Filled.Restaurant; "atm" -> Icons.Filled.Atm
    "pharmacy" -> Icons.Filled.LocalPharmacy; "hospital" -> Icons.Filled.LocalHospital; "transport" -> Icons.Filled.DirectionsBus
    "nearby" -> Icons.Filled.Place; "places" -> PageIcons.Travels; "guide" -> PageIcons.Guide; "planner" -> Icons.Filled.CalendarMonth
    "ask" -> Icons.Filled.Psychology; "plan" -> PageIcons.Plan; "docs" -> Icons.Filled.Description; "ready" -> PageIcons.Ready
    "packing" -> PageIcons.Packing; "pickup" -> PageIcons.Profile; "meetings" -> PageIcons.Meetings; "clients" -> Icons.Filled.Business
    "sos" -> Icons.Filled.Warning; "notes" -> PageIcons.Chat; "time" -> PageIcons.Time; "essentials" -> PageIcons.Essentials
    "compare" -> Icons.Filled.Flight; "weather" -> Icons.Filled.WbSunny; "trips", "newtrip" -> Icons.Filled.Luggage
    "languages" -> PageIcons.Languages; "backup" -> Icons.Filled.Backup; "expenses" -> Icons.Filled.Payments
    else -> Icons.Filled.Map
}

/** The "Do it now" tiles: four to a row (two with big text), each at least 48 dp, icon above a short name. */
@Composable
fun ShortcutGrid(items: List<Shortcut>, onTap: (Shortcut) -> Unit) {
    val cols = if (LocalDensity.current.fontScale > 1.15f) 2 else 4
    Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
        items.chunked(cols).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                row.forEach { s -> ShortcutTile(s, Modifier.weight(1f)) { onTap(s) } }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ShortcutTile(s: Shortcut, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick, modifier = modifier.defaultMinSize(minHeight = Space.MinTouch), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        CapFontScale(1.15f) {
            Column(Modifier.fillMaxWidth().padding(vertical = Space.M, horizontal = Space.Xs), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.S)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Brand.Gold.copy(alpha = 0.22f), Brand.Gold.copy(alpha = 0.08f)))), contentAlignment = Alignment.Center) {
                    Icon(shortcutIcon(s.icon), null, tint = Brand.Gold, modifier = Modifier.size(22.dp))
                }
                Text(s.label, style = MaterialTheme.typography.labelMedium, fontSize = 12.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 2, minLines = 2, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Choose, remove and reorder up to eight shortcuts. Changes apply when you press Save. */
@Composable
fun EditShortcutsDialog(start: List<String>, mostUsed: Boolean, mode: TravelMode, suggested: List<String> = Shortcuts.defaults(mode), onSave: (List<String>, Boolean) -> Unit, onDismiss: () -> Unit) {
    var keys by remember { mutableStateOf(start) }
    var byUse by remember { mutableStateOf(mostUsed) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit shortcuts") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                Text("Your shortcuts (${keys.size} of ${Shortcuts.MAX})", style = MaterialTheme.typography.titleSmall)
                keys.forEachIndexed { i, k ->
                    val s = Shortcuts.find(k) ?: return@forEachIndexed
                    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch), verticalAlignment = Alignment.CenterVertically) {
                        Icon(shortcutIcon(s.icon), null, tint = Brand.Gold, modifier = Modifier.size(22.dp))
                        Text(s.label, Modifier.weight(1f).padding(start = Space.S), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        IconButton(onClick = { keys = Shortcuts.move(keys, i, -1) }, enabled = i > 0, modifier = Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.ArrowUpward, "Move ${s.label} up") }
                        IconButton(onClick = { keys = Shortcuts.move(keys, i, 1) }, enabled = i < keys.lastIndex, modifier = Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.ArrowDownward, "Move ${s.label} down") }
                        IconButton(onClick = { keys = Shortcuts.remove(keys, k) }, modifier = Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.Close, "Remove ${s.label}") }
                    }
                }
                LabeledCheck(byUse, { byUse = it }, "Most used first")
                Text(if (keys.size >= Shortcuts.MAX) "The grid is full. Remove one to add another." else "Add more", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Space.S))
                Shortcuts.all.filter { it.key !in keys }.forEach { s ->
                    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch).clickable(enabled = keys.size < Shortcuts.MAX, role = Role.Button) { keys = Shortcuts.add(keys, s.key) }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(shortcutIcon(s.icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                        Text(s.label, Modifier.weight(1f).padding(start = Space.S), style = MaterialTheme.typography.bodyMedium, color = if (keys.size < Shortcuts.MAX) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Add", color = if (keys.size < Shortcuts.MAX) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Space.M))
                    }
                }
                TextButton(onClick = { keys = suggested }, modifier = Modifier.defaultMinSize(minHeight = Space.MinTouch)) { Text("Use the suggested set for ${mode.label.lowercase()}") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(keys, byUse) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** One line of the "Ready to go" list: a tick or a warning, the sentence, and a one-tap fix when something is missing. */
@Composable
fun ReadyRow(item: HomePlan.ReadyItem, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        Icon(if (item.ok) Icons.Filled.Check else Icons.Filled.Warning, if (item.ok) "Done" else "Needs attention", tint = if (item.ok) Brand.Gold else MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
        Text(item.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = if (item.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        if (!item.ok && item.fixLabel != null) OutlinedButton(onClick = onFix, modifier = Modifier.defaultMinSize(minHeight = Space.MinTouch), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.M)) {
            CapFontScale(1.15f) { Text(item.fixLabel, style = MaterialTheme.typography.labelMedium, maxLines = 2, textAlign = TextAlign.Center) }
        }
    }
}

/** A card that can be opened and closed, for the things most people use rarely. */
@Composable
fun CollapsibleCard(title: String, openLabel: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    AppCard {
        Row(Modifier.fillMaxWidth().touchTarget().clickable(role = Role.Button) { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text(if (open) title else openLabel, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Close" else "Open", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) content()
    }
}

/** A slim clock block for the compact Home header. */
@Composable
fun MiniClock(label: String, time: String, note: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Surface(
        shape = MaterialTheme.shapes.medium, color = Color(0x26FFFFFF),
        modifier = if (onClick != null) modifier.clickable(role = Role.Button, onClick = onClick) else modifier,
    ) {
        Column(Modifier.padding(horizontal = Space.M, vertical = Space.S)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xCCFFFFFF), maxLines = 1)
            // time and note on one line: one text line less than before, so the trip card and tiles sit higher
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                Text(time, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                Text(note, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall, color = Color(0xCCFFFFFF), maxLines = 1)
            }
        }
    }
}

/** A row in "Around you now": the place, what kind, and how far. */
@Composable
fun AroundRow(name: String, kind: String, distance: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().touchTarget().clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M)) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Text(distance, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
