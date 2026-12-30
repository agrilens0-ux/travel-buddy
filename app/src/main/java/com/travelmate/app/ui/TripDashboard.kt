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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.travelmate.app.backup.BackupInfo
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.TripActions
import com.travelmate.app.data.TripStore
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.ArrivalLogic
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.Essentials
import com.travelmate.app.logic.ExpiryLogic
import com.travelmate.app.logic.ReadinessContext
import com.travelmate.app.logic.ReadinessInput
import com.travelmate.app.logic.ReadyCheck
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripMath
import com.travelmate.app.logic.TripPhase
import androidx.compose.ui.text.style.TextAlign
import com.travelmate.app.logic.TripReadiness
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.money.RateStore
import com.travelmate.app.speech.VoskModels
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.NavRow
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Small hand-offs from the Trip dashboard to My trips (open the new-trip form, or edit one trip). Held in memory only. */
object TripUi {
    var startForm by mutableStateOf(false)
    var editId by mutableStateOf<String?>(null)
}

private val dayFmt = DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())
private val longFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

/**
 * The Trip tab: the active trip at a glance. A trip switcher, a hero card with the readiness number, the gold "Take me back to my hotel" button,
 * six tiles with real counts that open the existing pages, the next planned activity, and the days of the trip with each day's plan (read only).
 */
@Composable
fun TripDashboardScreen(
    db: AppDb, lang: LangManager, maps: MapOffline, rates: RateStore, country: String?, business: Boolean,
    onOpen: (page: String) -> Unit, onTakeMeBack: () -> Unit, onPickup: (name: String?) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val liveRunning = rememberLiveRunning()
    val store = remember { TripStore(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { TripActions.adoptImports(ctx, store) } }; tick++ }

    val today = rememberToday()
    val trips = remember(tick) { store.list() }
    val links = remember(tick) { store.links() }
    // a trip without its own time zone uses the zone of its country, like My plan does, so both pages put an activity on the same day and hour
    val active = remember(tick) {
        TripMath.effectiveActive(trips, store.activeId, today)?.let { t ->
            if (t.tz.isNotBlank()) t else t.copy(tz = com.travelmate.app.logic.PlanLogic.destinationZone("", countryZones(t.country), java.time.ZoneId.systemDefault()).id)
        }
    }
    // null = the first read from the database is still on its way; the tiles then say "Checking..." instead of a wrong "Nothing yet"
    val eventsN by db.events().all().collectAsState(initial = null)
    val docsN by db.documents().all().collectAsState(initial = null)
    val packingN by db.packing().all().collectAsState(initial = null)
    val expensesN by db.expenses().all().collectAsState(initial = null)
    val events = eventsN ?: emptyList(); val docs = docsN ?: emptyList(); val packing = packingN ?: emptyList()
    val rateMap = remember(rates) { runCatching { rates.rates() }.getOrDefault(emptyMap()) }
    val planExtras = remember(events) { runCatching { com.travelmate.app.data.PlanExtraStore(ctx).all() }.getOrDefault(emptyMap()) }

    // readiness: the existing checks (language pack, offline map, passport, backup...) plus any registered by other tools
    var ready by remember { mutableStateOf<List<ReadyCheck>?>(null) }
    LaunchedEffect(active?.id, tick) {
        val t = active ?: run { ready = null; return@LaunchedEffect }
        com.travelmate.app.data.ReadyGather.install(ctx, maps)      // the Ready-to-go checks: the hero, the tile and the Ready page share them
        ready = withContext(Dispatchers.IO) {
            // the Ready page's own checks (installed above) are the whole list, so nothing else needs gathering here
            runCatching { TripReadiness.run(ReadinessContext(t, LocalDate.now(), null)) }.getOrNull()
        }
    }

    val big = LocalDensity.current.fontScale > 1.15f
    val live = trips.filter { !it.archived }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        if (liveRunning) item { LiveProgressChip { onOpen("Compare") } }
        if (active != null) {
            val myEvents = TripMath.eventsFor(active, events, links)
            val myDocs = TripMath.documentsFor(active, docs, links)
            val myPack = TripMath.packingFor(active, packing, links, active.id)
            val summary = ready?.let { TripReadiness.summary(it) }
            val packP = TripMath.packingProgress(myPack)
            val next = TripMath.nextActivity(myEvents, System.currentTimeMillis(), active.zone) { planExtras[it] ?: com.travelmate.app.logic.PlanExtra() }

            item { Switcher(active, live, today, onPick = { t ->
                store.activeId = t.id; tick++
                scope.launch { runCatching { TripActions.applyHotel(db, t) } }
            }, onAll = { onOpen("Trips") }, onNew = { TripUi.startForm = true; onOpen("Trips") }) }
            item { Hero(active, today, summary, onEdit = { TripUi.editId = active.id; onOpen("Trips") }, onChecklist = { onOpen("Ready") }) }
            val phase = TripPhase.of(active, today)
            val takeBack = { scope.launch { runCatching { TripActions.applyHotel(db, active) }; onTakeMeBack() }; Unit }
            // ONE obvious next action for where the traveller is in the trip
            when (phase) {
                TripPhase.ON -> {
                    item { GoldButton("Take me back to my hotel", Icons.Filled.Navigation, takeBack) }
                    item { OutlinedButton(onClick = { onOpen("WayBack") }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch)) { Text("Way back on the map") } }
                    // the day card below already says "Nothing planned", so the Next card only shows when there is something to say
                    if (next != null) item { NextCard(next, onOpen = { onOpen("Plan") }, title = "Next up", zone = active.zone) }
                    item { DaysBlock(active, myEvents, today, onAdd = { onOpen("Plan") }, title = "Today's plan") }
                }
                TripPhase.AFTER -> {
                    item { FreeUpCard(lang, maps) }
                    item { GoldButton("Start a new trip", Icons.Filled.Luggage) { TripUi.startForm = true; onOpen("Trips") } }
                    item { BackRow(takeBack) { onOpen("WayBack") } }
                }
                else -> {
                    item { GoldButton("Get ready for this trip", Icons.Filled.Luggage) { onOpen("Ready") } }
                    item { BackRow(takeBack) { onOpen("WayBack") } }
                }
            }
            item {
                val tiles = listOf(
                    Tile(Icons.Filled.CalendarMonth, "My plan", if (eventsN == null) "Checking..." else count(myEvents.size, "activity", "activities", "Nothing yet")) { onOpen("Plan") },
                    Tile(com.travelmate.app.ui.theme.PageIcons.Docs, "Documents", if (docsN == null) "Checking..." else if (myDocs.isEmpty()) "None saved" else "${myDocs.size} saved") { onOpen("Docs") },
                    Tile(com.travelmate.app.ui.theme.PageIcons.Ready, "Ready to go?", summary?.let { "${it.done} of ${it.total} ready" } ?: "Checking...") { onOpen("Ready") },
                    Tile(Icons.Filled.Luggage, "Packing", if (packingN == null) "Checking..." else if (packP.second == 0) "No list yet" else "${packP.first} of ${packP.second} items") { onOpen("Packing") },
                    Tile(com.travelmate.app.ui.theme.PageIcons.Currency, "Expenses",
                        expensesN?.let { com.travelmate.app.logic.MoneyOverview.tripLine(it, active.ledger.takeIf { l -> l.isNotBlank() }, rates.homeCurrency, rateMap) } ?: "Checking...") {
                        CrossTab.heading = active.ledger.takeIf { it.isNotBlank() }; onOpen("Expenses")
                    },
                    Tile(Icons.Filled.Place, "My trips", count(live.size, "trip", "trips", "None")) { onOpen("Trips") },
                    Tile(Icons.Filled.Badge, "Pickup card", active.travellers.firstOrNull()?.let { "For $it" } ?: "Show your name") { onPickup(active.travellers.firstOrNull()) },
                    Tile(Icons.Filled.Flight, "Flights and hotels", "Open sites with your trip filled in") { onOpen("Compare") },
                    Tile(Icons.Filled.WbSunny, "Weather", "Forecast, on the Ready to go? page") { onOpen("Ready") },
                )
                // before and during the trip the hero ("View checklist") and the gold button already open Ready to go?, so no third copy as a tile
                val shown = tiles.filter { phase == TripPhase.AFTER || it.title != "Ready to go?" }
                val perRow = if (big) 2 else 3
                Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                    shown.chunked(perRow).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.S), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { TileBox(it, Modifier.weight(1f)) }
                        }
                    }
                }
            }
            if (phase != TripPhase.ON) {
                item { NextCard(next, onOpen = { onOpen("Plan") }, zone = active.zone) }
                item { DaysBlock(active, myEvents, today, onAdd = { onOpen("Plan") }) }
            }
        } else {
            item { EmptyState(hasTrips = trips.isNotEmpty(), onStart = { TripUi.startForm = true; onOpen("Trips") }, onImport = { onOpen("Trips") }) }
            item { OutlinedButton(onClick = onTakeMeBack, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch)) { Icon(Icons.Filled.Navigation, null); Text("  Take me back to my hotel") } }
            item {
                AppCard(title = "My trip tools") {
                    TripHubData.items.filter { it.sub != "PickupCard" }.forEach { NavRow(it.icon, it.title, it.hint) { onOpen(it.sub) } }
                    NavRow(Icons.Filled.Badge, "Pickup name card", "A big card to hold up at the airport") { onPickup(null) }
                }
            }
        }
        if (business) item {
            AppCard(title = "Business") { TripHubData.business.forEach { NavRow(it.icon, it.title, it.hint) { onOpen(it.sub) } } }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}

private fun count(n: Int, one: String, many: String, none: String) = if (n == 0) none else if (n == 1) "1 $one" else "$n $many"

@Composable
private fun Switcher(active: Trip, live: List<Trip>, today: LocalDate, onPick: (Trip) -> Unit, onAll: () -> Unit, onNew: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.touchTarget().clip(RoundedCornerShape(50)).border(1.dp, BrandNow.gold.copy(alpha = 0.5f), RoundedCornerShape(50))
                .clickable(role = Role.Button) { open = true }.padding(horizontal = Space.L, vertical = Space.S),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S),
        ) {
            Icon(Icons.Filled.Luggage, null, tint = BrandNow.gold, modifier = Modifier.size(20.dp))
            Text(active.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Filled.ArrowDropDown, "Switch trip", tint = BrandNow.gold)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            TripMath.sorted(live, today).forEach { t ->
                DropdownMenuItem(
                    text = { Column { Text(t.name, fontWeight = if (t.id == active.id) FontWeight.Bold else FontWeight.Normal); Text(TripMath.statusText(t, today), style = MaterialTheme.typography.bodySmall) } },
                    trailingIcon = { if (t.id == active.id) Icon(Icons.Filled.Check, null, tint = BrandNow.gold) },
                    onClick = { open = false; onPick(t) },
                )
            }
            DropdownMenuItem(text = { Text("Start a new trip") }, onClick = { open = false; onNew() })
            DropdownMenuItem(text = { Text("All my trips") }, onClick = { open = false; onAll() })
        }
    }
}

@Composable
private fun Hero(t: Trip, today: LocalDate, summary: com.travelmate.app.logic.ReadySummary?, onEdit: () -> Unit, onChecklist: () -> Unit) = com.travelmate.app.ui.theme.DarkScope { HeroInner(t, today, summary, onEdit, onChecklist) }

@Composable
private fun HeroInner(t: Trip, today: LocalDate, summary: com.travelmate.app.logic.ReadySummary?, onEdit: () -> Unit, onChecklist: () -> Unit) {
    val shape = RoundedCornerShape(Space.Corner)
    Box(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(Brand.HeroGradient)).border(1.dp, BrandNow.gold.copy(alpha = 0.5f), shape).padding(Space.L)) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
            Text(if (t.hasDates) "${if (com.travelmate.app.logic.TripPhase.of(t, today) == com.travelmate.app.logic.TripPhase.AFTER) "FINISHED TRIP" else "ACTIVE TRIP"}  ·  ${TripMath.statusText(t, today).uppercase()}" else "ACTIVE TRIP", color = BrandNow.gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.padding(end = 48.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S), modifier = Modifier.padding(end = 40.dp)) {
                ArrivalLogic.flag(t.country).takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 28.sp) }
                Text(t.name, color = BrandNow.goldBright, fontFamily = Brand.Display, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            }
            HeroLine(Icons.Filled.CalendarMonth, "${TripMath.rangeText(t)}${if (t.hasDates) " · ${t.dayCount} day${if (t.dayCount == 1) "" else "s"}" else ""}")
            if (t.cities.isNotEmpty()) HeroLine(Icons.Filled.Place, TripMath.citiesLine(t))
            HeroLine(Icons.Filled.Group, if (t.travellers.isNotEmpty()) t.travellers.joinToString(", ") else "${t.adults} adult${if (t.adults == 1) "" else "s"}" + if (t.children > 0) ", ${t.children} child${if (t.children == 1) "" else "ren"}" else "")
            if (com.travelmate.app.logic.TripPhase.of(t, today) != com.travelmate.app.logic.TripPhase.AFTER) Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0x66000000)).border(1.dp, BrandNow.gold.copy(alpha = 0.25f), RoundedCornerShape(20.dp)).padding(Space.M),
                verticalArrangement = Arrangement.spacedBy(Space.S),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Trip readiness", color = BrandNow.gold, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(summary?.let { "${it.percent}%" } ?: "...", color = BrandNow.gold, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { (summary?.percent ?: 0) / 100f }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                    color = BrandNow.gold, trackColor = Color(0x33FFFFFF),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    Text(summary?.let { "${it.done} of ${it.total} checks ready" } ?: "Checking...", color = BrandNow.ivory, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onChecklist, border = BorderStroke(1.dp, BrandNow.gold), modifier = Modifier.defaultMinSize(minHeight = Space.MinTouch)) {
                        Text("View checklist", color = BrandNow.goldBright, maxLines = 1)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = BrandNow.goldBright)
                    }
                }
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(Space.MinTouch).clip(RoundedCornerShape(50)).background(Color(0x55000000)).clickable(role = Role.Button, onClick = onEdit),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Edit, "Edit this trip", tint = BrandNow.goldBright, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
private fun HeroLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        Icon(icon, null, tint = BrandNow.gold, modifier = Modifier.size(20.dp).padding(top = 2.dp))
        Text(text, color = BrandNow.ivory, style = MaterialTheme.typography.bodyMedium)
    }
}

/** The one gold primary action of the page. */
@Composable
private fun GoldButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clip(shape).background(Brush.horizontalGradient(Brand.GoldGradient)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.L, vertical = Space.M),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Color(0xFF1A1405))
        Text("  $text", color = Color(0xFF1A1405), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

private class Tile(val icon: ImageVector, val title: String, val sub: String, val onClick: () -> Unit)

@Composable
private fun TileBox(t: Tile, modifier: Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.defaultMinSize(minHeight = 96.dp).clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, BrandNow.gold.copy(alpha = 0.4f), shape)
            .clickable(role = Role.Button, onClick = t.onClick).padding(Space.M),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(t.icon, null, tint = BrandNow.gold, modifier = Modifier.size(28.dp))
        Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2)
        Text(t.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

@Composable
private fun BackRow(onBack: () -> Unit, onWayBack: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.S), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch)) { Text("Take me back", textAlign = TextAlign.Center) }
        OutlinedButton(onClick = onWayBack, modifier = Modifier.weight(1f).defaultMinSize(minHeight = Space.MinTouch)) { Text("Way back (map)", textAlign = TextAlign.Center) }
    }
}

@Composable
private fun NextCard(next: com.travelmate.app.logic.NextActivity?, onOpen: () -> Unit, title: String = "Next scheduled activity", zone: java.time.ZoneId = java.time.ZoneId.systemDefault()) {
    AppCard(accent = Color(0xFF17140D)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            Icon(Icons.Filled.CalendarMonth, null, tint = BrandNow.gold)
            Text(title, style = MaterialTheme.typography.titleSmall, color = BrandNow.gold, modifier = Modifier.weight(1f))
            if (next != null) Text(next.whenText, style = MaterialTheme.typography.labelLarge, color = BrandNow.goldBright, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x33D8B768)).padding(horizontal = Space.M, vertical = Space.Xs))
        }
        if (next == null) {
            HintText("Nothing is planned yet. Add flights, hotel check-in and meetings to My plan and the next one shows here.")
            OutlinedButton(onClick = onOpen, modifier = Modifier.touchTarget()) { Text("Open my plan") }
        } else {
            val at = Instant.ofEpochMilli(next.event.timeMillis).atZone(zone)
            val away = !com.travelmate.app.logic.PlanLogic.sameClock(zone, java.time.ZoneId.systemDefault(), Instant.ofEpochMilli(next.event.timeMillis))
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).touchTarget(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(next.event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(at.format(longFmt), style = MaterialTheme.typography.bodyMedium)
                    Text(at.format(timeFmt) + (if (away) " (" + zone.id.substringAfter('/').replace('_', ' ') + " time)" else "") + (next.event.placeName?.takeIf { it.isNotBlank() }?.let { "  ·  $it" } ?: ""), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Open", tint = BrandNow.gold)
            }
        }
    }
}

@Composable
private fun DaysBlock(t: Trip, events: List<com.travelmate.app.data.Event>, today: LocalDate, onAdd: () -> Unit, title: String = "Day by day") {
    val days = remember(t.id, t.startDay, t.endDay, t.plannedDays) { TripMath.dayList(t) }
    if (days.isEmpty()) return
    var sel by remember(t.id) { mutableIntStateOf((TripMath.currentDay(t, today) ?: 1) - 1) }
    val d = days[sel.coerceIn(0, days.lastIndex)]
    AppCard(title = title) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            items(days, key = { it.number }) { day ->
                val on = day.number - 1 == sel
                val isToday = day.date == today
                Column(
                    Modifier.defaultMinSize(minWidth = 64.dp, minHeight = Space.MinTouch).clip(RoundedCornerShape(18.dp))
                        .background(if (on) BrandNow.gold else Color.Transparent).border(1.dp, if (on) BrandNow.gold else BrandNow.gold.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                        .clickable(role = Role.Tab) { sel = day.number - 1 }.padding(horizontal = Space.M, vertical = Space.S),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Day ${day.number}", color = if (on) Color(0xFF1A1405) else BrandNow.goldBright, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    day.date?.let { Text(it.format(dayFmt) + if (isToday) " *" else "", color = if (on) Color(0xFF1A1405) else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        if (d.date == null) {
            HintText("This trip has no dates yet, so Plan items cannot be placed on a day. Add the dates with the pencil on the trip card.")
        } else {
            Text(d.date.format(longFmt) + if (d.date == today) "  ·  Today" else "", style = MaterialTheme.typography.titleSmall, color = BrandNow.gold)
            val list = TripMath.eventsOnDay(events, d.date, t.zone)
            if (list.isEmpty()) {
                HintText("Nothing planned for this day.")
                OutlinedButton(onClick = onAdd, modifier = Modifier.touchTarget()) { Text("Add to my plan") }
            } else list.forEachIndexed { i, e ->
                Row(Modifier.fillMaxWidth().padding(top = Space.Xs), horizontalArrangement = Arrangement.spacedBy(Space.M), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(50)).border(1.dp, BrandNow.gold, RoundedCornerShape(50)), contentAlignment = Alignment.Center) { Text("${i + 1}", color = BrandNow.gold, fontSize = 13.sp) }
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Schedule, null, tint = BrandNow.gold, modifier = Modifier.size(16.dp))
                            Text(Instant.ofEpochMilli(e.timeMillis).atZone(t.zone).format(timeFmt), color = BrandNow.gold, fontWeight = FontWeight.SemiBold)
                        }
                        Text(e.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        (e.placeName?.takeIf { it.isNotBlank() } ?: e.notes.lineSequence().firstOrNull { it.isNotBlank() })?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(hasTrips: Boolean, onStart: () -> Unit, onImport: () -> Unit) {
    AppCard(title = if (hasTrips) "No active trip" else "Your trip, in one place") {
        Icon(Icons.Filled.Luggage, null, tint = BrandNow.gold, modifier = Modifier.size(40.dp))
        Text(
            if (hasTrips) "All your trips are archived. Start a new one, or open My trips and bring one back."
            else "Start a trip and your plan, documents, packing list, hotel and expenses all follow it. Or import a trip somebody sent you.",
            style = MaterialTheme.typography.bodyMedium,
        )
        GoldButton("Start a trip", Icons.Filled.Luggage, onStart)
        OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth().touchTarget()) { Text(if (hasTrips) "Open my trips" else "Import a trip") }
    }
}
