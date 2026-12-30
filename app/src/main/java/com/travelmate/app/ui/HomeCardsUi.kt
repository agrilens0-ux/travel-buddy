package com.travelmate.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.logic.HomeCards
import com.travelmate.app.logic.ReadySummary
import com.travelmate.app.logic.Trip
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.Space
import java.time.LocalDate

/** The trip hero on Home: the active trip (name, "Day N of M" or a countdown, readiness) or a friendly "Start a trip" invitation. */
@Composable
fun HomeTripHero(trip: Trip?, today: LocalDate, summary: ReadySummary?, flag: String, onOpenTrip: () -> Unit, onStart: () -> Unit, onPrimary: () -> Unit = onOpenTrip) = com.travelmate.app.ui.theme.DarkScope { HomeTripHeroInner(trip, today, summary, flag, onOpenTrip, onStart, onPrimary) }

@Composable
fun HomeTripHeroInner(trip: Trip?, today: LocalDate, summary: ReadySummary?, flag: String, onOpenTrip: () -> Unit, onStart: () -> Unit, onPrimary: () -> Unit) {
    val shape = RoundedCornerShape(Space.Corner)
    val base = Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(Brand.HeroGradient)).border(1.dp, BrandNow.gold.copy(alpha = 0.5f), shape)
    if (trip == null) {
        Column(base.padding(Space.L), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            Text("NO TRIP YET", color = BrandNow.gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
            Text("Where to next?", color = BrandNow.goldBright, fontFamily = Brand.Display, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Text("Add where you are going and when. Home then shows your day and your plan.", color = BrandNow.ivory, style = MaterialTheme.typography.bodyMedium)
            GoldAction("Start a trip", onStart)
        }
        return
    }
    Column(base.clickable(role = Role.Button, onClick = onOpenTrip).padding(Space.L), verticalArrangement = Arrangement.spacedBy(Space.S)) {
        Text("MY TRIP", color = BrandNow.gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            if (flag.isNotEmpty()) Text(flag, fontSize = 26.sp)
            Text(trip.name, Modifier.weight(1f), color = BrandNow.goldBright, fontFamily = Brand.Display, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
        }
        Text(HomeCards.tripLine(trip, today), color = BrandNow.ivory, style = MaterialTheme.typography.titleMedium)
        val phase = com.travelmate.app.logic.TripPhase.of(trip, today)
        // once the trip is over the readiness bar means nothing
        if (phase != com.travelmate.app.logic.TripPhase.AFTER) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M)) {
            LinearProgressIndicator(
                progress = { (summary?.percent ?: 0) / 100f }, modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = BrandNow.gold, trackColor = androidx.compose.ui.graphics.Color(0x33FFFFFF),
            )
            Text(summary?.takeIf { it.total > 0 }?.let { "Ready ${it.percent}%" } ?: "Checking…", color = BrandNow.gold, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        // the ONE gold button of Home: what to do now. Same rule as the Trip tab.
        val label = HomeCards.primaryLabel(phase, summary)
        if (label != null) GoldAction(label, onPrimary)
        // the Trip tab is now this page: say so, so nobody has to guess that the card opens it
        Text("Open my trip: plan, documents, packing  ›", color = BrandNow.gold, style = MaterialTheme.typography.labelLarge)
    }
}

/** The one gold primary button. */
@Composable
fun GoldAction(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).clip(shape).background(Brush.horizontalGradient(Brand.GoldGradient)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.L, vertical = Space.M),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = androidx.compose.ui.graphics.Color(0xFF1A1405), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
}

/** "Today": the weather saved on the phone and the next three things of the trip, with times in the trip's time zone. */
@Composable
fun HomeTodayCard(
    items: List<HomeCards.AgendaItem>?, weather: String, hasTrip: Boolean, zoneNote: String,
    onOpenPlan: () -> Unit, onStart: () -> Unit,
) {
    AppCard(title = "Today") {
        if (weather.isNotBlank()) Text(weather, style = MaterialTheme.typography.bodyMedium, color = BrandNow.gold)
        if (zoneNote.isNotBlank()) Text(zoneNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            items == null -> Text("Loading your plan…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            items.isEmpty() -> {
                Text(if (hasTrip) "Nothing planned yet." else "Start a trip and your day shows here.", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = if (hasTrip) onOpenPlan else onStart, Modifier.defaultMinSize(minHeight = Space.MinTouch)) { Text(if (hasTrip) "Add to my plan" else "Start a trip") }
            }
            else -> {
                items.forEach { a ->
                    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch).clickable(role = Role.Button, onClick = onOpenPlan), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M)) {
                        Column(Modifier.width64()) {
                            Text(a.time, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                            if (a.day != "Today") Text(a.day, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(a.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                            if (a.place.isNotBlank()) Text(a.place, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        if (a.now) Text("Now", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                TextButton(onClick = onOpenPlan) { Text("Open my plan") }
            }
        }
    }
}

private fun Modifier.width64(): Modifier = this.then(Modifier.defaultMinSize(minWidth = 72.dp))

/** "Money today": what was spent today (and the budget left, when one is set) from the trip's expense heading. Read only. */
@Composable
fun HomeMoneyCard(line: String, fraction: Float?, hasExpenses: Boolean, onOpenMoney: () -> Unit, onAdd: () -> Unit) {
    AppCard(title = "Money today") {
        if (!hasExpenses) {
            Text("Nothing spent yet.", style = MaterialTheme.typography.titleMedium)
            Text("Say what you spent and it is saved here, in your home currency.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onAdd, Modifier.defaultMinSize(minHeight = Space.MinTouch)) { Text("Add an expense") }
        } else {
            Text(line, style = MaterialTheme.typography.titleSmall)
            if (fraction != null) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = if (fraction >= 1f) MaterialTheme.colorScheme.error else BrandNow.gold, trackColor = androidx.compose.ui.graphics.Color(0x33FFFFFF))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                OutlinedButton(onClick = onAdd, Modifier.defaultMinSize(minHeight = Space.MinTouch)) { Text("Add an expense") }
                TextButton(onClick = onOpenMoney, Modifier.defaultMinSize(minHeight = Space.MinTouch)) { Text("Open Money") }
            }
        }
    }
}

/** "Money today" as one quiet line under the trip hero; tapping it opens Money. */
@Composable
fun HomeMoneyLine(text: String, onOpen: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onOpen, Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
    }
}

/** One offline readiness chip: a tick when ready, a warning when not (then tapping it opens the fix). */
data class OfflineChip(val label: String, val ok: Boolean, val onFix: () -> Unit)

@Composable
fun HomeOfflineChips(chips: List<OfflineChip>) {
    AppCard(title = "Works without signal?") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            chips.forEach { c ->
                AssistChip(
                    onClick = c.onFix, modifier = Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch),
                    label = { CapFontScale(1.15f) { Text(c.label, maxLines = 2, style = MaterialTheme.typography.labelMedium) } },
                    leadingIcon = { Icon(if (c.ok) Icons.Filled.Check else Icons.Filled.Warning, null, tint = if (c.ok) BrandNow.gold else MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                    border = BorderStroke(1.dp, if (c.ok) BrandNow.gold.copy(alpha = 0.5f) else MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                )
            }
        }
        val todo = chips.filter { !it.ok }
        Text(if (todo.isEmpty()) "Maps, language and contacts are on this phone." else "Tap a warning to fix it: " + todo.joinToString(", ") { it.label.lowercase() } + ".", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "Edit home": move cards up or down and hide the ones you do not use. Shortcuts and Safety are always shown. */
@Composable
fun EditHomeDialog(start: List<HomeCards.Entry>, onSave: (List<HomeCards.Entry>) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
    var entries by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit home") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                Text("Move cards up or down, or switch off the ones you do not use. Shortcuts and Safety always stay.", style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.height(340.dp)) {
                    itemsIndexed(entries, key = { _, e -> e.card.key }) { i, e ->
                        Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.card.title, style = MaterialTheme.typography.bodyMedium, color = if (e.visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                if (e.card.locked) Text("Always shown", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { entries = HomeCards.move(entries, i, -1) }, enabled = i > 0, modifier = Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.ArrowUpward, "Move ${e.card.title} up") }
                            IconButton(onClick = { entries = HomeCards.move(entries, i, 1) }, enabled = i < entries.lastIndex, modifier = Modifier.size(Space.MinTouch)) { Icon(Icons.Filled.ArrowDownward, "Move ${e.card.title} down") }
                            if (e.card.locked) androidx.compose.foundation.layout.Spacer(Modifier.size(width = 60.dp, height = Space.MinTouch)) else Switch(checked = e.visible, onCheckedChange = { entries = HomeCards.setVisible(entries, e.card, it) }, modifier = Modifier.padding(start = Space.Xs))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(entries) }) { Text("Save") } },
        dismissButton = { Row { TextButton(onClick = onReset) { Text("Reset") }; TextButton(onClick = onDismiss) { Text("Cancel") } } },
    )
}
