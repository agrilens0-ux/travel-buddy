package com.travelmate.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.travelmate.app.ai.PlanTime
import com.travelmate.app.data.Event
import com.travelmate.app.data.EventDao
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.logic.Reminders
import com.travelmate.app.ui.theme.AppCard
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

/** A day-by-day timeline of your plans, with a reminder 15 minutes before each one. */
@Composable
fun PlanScreen(dao: EventDao, remind: Boolean, onOpen: (String, String) -> Unit = { _, _ -> }) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val events by dao.all().collectAsState(initial = emptyList())
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val timeFmt = remember { java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT) }
    val savedRoute = remember { RouteStore.load(ctx) }

    var showForm by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var dayOffset by remember { mutableIntStateOf(0) }
    var time by remember { mutableStateOf(LocalTime.now().plusHours(1).withMinute(0).toString().take(5)) }
    var error by remember { mutableStateOf("") }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // Places you can pick for a plan: your saved pins (hotel first) and the nearby places saved on the phone. Real session only, never the decoy.
    val realDb = remember(remind) { if (remind) com.travelmate.app.data.AppDb.get(ctx) else null }
    val pins by (realDb?.pins()?.all() ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsState(initial = emptyList())
    val nearby by (realDb?.places()?.all() ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsState(initial = emptyList())
    val hotel = pins.firstOrNull { it.home }
    val choices = remember(pins, nearby) {
        (pins.sortedByDescending { it.home }.map { Triple(it.name, it.lat, it.lon) } + nearby.take(12).map { Triple(it.name, it.lat, it.lon) }).distinctBy { it.first }
    }
    var place by remember { mutableStateOf<Triple<String, Double, Double>?>(null) }
    val leaveFmt = remember { java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT) }

    val now = System.currentTimeMillis()
    val grouped = events.groupBy { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() }.toSortedMap()
    val open = showForm || events.isEmpty()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Your plan", "Day by day, with a reminder before each", com.travelmate.app.ui.theme.PageIcons.Plan, trailing = {
                if (events.isNotEmpty()) FilledTonalButton(onClick = { showForm = !showForm }) {
                    Icon(if (showForm) Icons.Filled.Close else Icons.Filled.Add, null); Text(if (showForm) "  Close" else "  Add")
                }
            })
        }

        if (open) item {
            AppCard(title = "New plan") {
                OutlinedTextField(title, { title = it }, label = { Text("What") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Day", style = MaterialTheme.typography.bodySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((0..6).toList()) { i ->
                        val d = today.plusDays(i.toLong())
                        FilterChip(selected = dayOffset == i, onClick = { dayOffset = i }, label = {
                            Text(when (i) { 0 -> "Today"; 1 -> "Tomorrow"; else -> "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${d.dayOfMonth}" })
                        })
                    }
                }
                OutlinedTextField(time, { time = it }, label = { Text("Time, e.g. 14:30 or 2:30 pm") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                if (choices.isNotEmpty()) {
                    Text("Place (optional): pick one to see when to leave", style = MaterialTheme.typography.bodySmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(choices) { c -> FilterChip(selected = place?.first == c.first, onClick = { place = if (place?.first == c.first) null else c }, label = { Text(c.first) }) }
                    }
                }
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (remind) Text("You will get a reminder 15 minutes before.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = {
                    val ms = PlanTime.toMillis(today.plusDays(dayOffset.toLong()), time, zone)
                    when {
                        title.isBlank() -> error = "Say what the plan is."
                        ms == null -> error = "Use a time like 14:30 or 2:30 pm."
                        ms <= System.currentTimeMillis() -> error = "That time has already passed."
                        else -> {
                            error = ""
                            scope.launch {
                                val e = Event(title = title.trim(), timeMillis = ms, notes = notes.trim(), placeName = place?.first, lat = place?.second, lon = place?.third)
                                if (remind) EventReminders.add(ctx, dao, e) else dao.insert(e)
                                title = ""; notes = ""; place = null; showForm = false
                                if (remind && Build.VERSION.SDK_INT >= 33 &&
                                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                ) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }
                }) { Text("Save plan") }
            }
        }

        grouped.forEach { (day, list) ->
            item(key = "h$day") {
                Text(
                    when (day) { today -> "Today"; today.plusDays(1) -> "Tomorrow"; else -> "" } .let { if (it.isEmpty()) "" else "$it · " } +
                        "${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}",
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(list, key = { it.id }) { e ->
                val past = e.timeMillis < now
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).alpha(if (past) 0.5f else 1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(timeFmt.format(java.util.Date(e.timeMillis)), Modifier.width(64.dp).padding(top = 14.dp), style = MaterialTheme.typography.labelLarge)
                    val line = MaterialTheme.colorScheme.outline; val dot = MaterialTheme.colorScheme.primary
                    Canvas(Modifier.width(16.dp).fillMaxHeight()) {
                        drawLine(line, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = 3f)
                        drawCircle(dot, radius = 7f, center = Offset(size.width / 2, 24.dp.toPx()))
                    }
                    AppCard(Modifier.weight(1f).padding(bottom = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                androidx.compose.foundation.layout.Column {
                                    Text(e.title, style = MaterialTheme.typography.titleMedium)
                                    if (e.notes.isNotBlank()) Text(e.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (!e.placeName.isNullOrBlank()) Text("At ${e.placeName}", style = MaterialTheme.typography.labelMedium)
                                    if (!past && e.lat != null && e.lon != null && hotel != null && !(e.placeName == hotel.name)) {
                                        val d = com.travelmate.app.logic.Geo.distanceKm(hotel.lat, hotel.lon, e.lat, e.lon) * 1000.0
                                        // a saved real route from the hotel to this place beats the straight-line guess
                                        val route = savedRoute?.takeIf { com.travelmate.app.logic.LeaveBy.routeFits(it, hotel.lat, hotel.lon, e.lat, e.lon) }
                                        Text(
                                            if (route != null) com.travelmate.app.logic.LeaveBy.describeRoute(com.travelmate.app.logic.LeaveBy.fromRoute(route.durationS, route.mode == com.travelmate.app.logic.Routing.WALK, e.timeMillis), leaveFmt)
                                            else com.travelmate.app.logic.LeaveBy.describe(com.travelmate.app.logic.LeaveBy.estimate(d, e.timeMillis), leaveFmt),
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (!past && e.lat != null && e.lon != null)
                                        TextButton(onClick = { RouteBus.request = RouteRequest(e.placeName ?: e.title, e.lat, e.lon); onOpen("Trip", "Maps") }) { Text("Directions to ${e.placeName ?: "this place"}") }
                                    if (!past && e.timeMillis - now < 24 * 3_600_000L)
                                        Text(Reminders.describeLead(e.timeMillis, now), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            IconButton(onClick = { scope.launch { if (remind) EventReminders.delete(ctx, dao, e) else dao.delete(e) } }) { Icon(Icons.Filled.Delete, "Delete") }
                        }
                    }
                }
            }
        }

        if (events.isNotEmpty()) item {
            var exportMsg by remember { mutableStateOf("") }
            TextButton(onClick = {
                exportMsg = ShareFile.text(ctx, "travelmate-plan.ics", "text/calendar", com.travelmate.app.logic.Ics.build(events.filter { it.timeMillis >= now - 86_400_000L }), "Travel Buddy plan") ?: ""
            }) { Text("Export to calendar (.ics)") }
            if (exportMsg.isNotEmpty()) Text(exportMsg, style = MaterialTheme.typography.bodySmall)
        }
        if (events.any { it.timeMillis < now }) item {
            TextButton(onClick = { scope.launch { dao.deleteOlderThan(System.currentTimeMillis()) } }) { Text("Clear past items") }
        }
    }
}
