package com.travelmate.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Attractions
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.travelmate.app.ai.PlanTime
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Event
import com.travelmate.app.data.PlanExtraStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.logic.HomeClock
import com.travelmate.app.logic.LeaveBy
import com.travelmate.app.logic.LinkKind
import com.travelmate.app.logic.PlanExtra
import com.travelmate.app.logic.PlanLogic
import com.travelmate.app.logic.PlanOcc
import com.travelmate.app.logic.PlanStatus
import com.travelmate.app.logic.PlanType
import com.travelmate.app.logic.Repeat
import com.travelmate.app.logic.RepeatKind
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripMath
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.SegmentedTabs
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

internal fun planIcon(t: PlanType): ImageVector = when (t) {
    PlanType.FLIGHT -> Icons.Filled.Flight
    PlanType.HOTEL -> Icons.Filled.Hotel
    PlanType.MEETING -> Icons.Filled.BusinessCenter
    PlanType.SIGHTSEEING -> Icons.Filled.Attractions
    PlanType.RESTAURANT -> Icons.Filled.Restaurant
    PlanType.TRANSPORT -> Icons.Filled.DirectionsCar
    PlanType.OTHER -> Icons.Filled.Event
}

/** The one gold primary button of the Plan page (same look as the Trip page's). */
@Composable
internal fun PlanGoldButton(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clip(shape).background(Brush.horizontalGradient(Brand.GoldGradient)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.L, vertical = Space.M),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(icon, null, tint = Color(0xFF1A1405))
        Text((if (icon != null) "  " else "") + text, color = Color(0xFF1A1405), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** The time zones of a country, current names, from the phone's own zone data. Empty when unknown. */
internal fun countryZones(iso: String): List<String> =
    if (iso.length != 2) emptyList() else runCatching { HomeClock.cleanZones(android.icu.util.TimeZone.getAvailableIDs(iso.uppercase()).toList()) }.getOrDefault(emptyList())

private val VIEWS = listOf("Day", "Week", "Agenda")

/**
 * My plan: the smart itinerary. Items of the ACTIVE trip by default (a switch shows all of them), in three views (Day, Week, Agenda), each with a type
 * icon, start and end time, any number of reminders, a place, a leave-by estimate, a booking number and linked documents or files, a repeat rule and
 * a status. Times are shown in the destination's time zone (the trip's), with a switch to the phone's. The data is the existing Plan table
 * plus a small side record per item (PlanExtraStore); nothing is copied from the Trip, Documents or Maps.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanScreen(db: AppDb, remind: Boolean, onOpen: (String, String) -> Unit = { _, _ -> }) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = db.events()
    val loaded by dao.all().collectAsState(initial = null)
    val events = loaded ?: emptyList()
    val phone = remember { ZoneId.systemDefault() }
    val today = rememberToday()
    val h24 = remember { android.text.format.DateFormat.is24HourFormat(ctx) }
    val store = remember(remind) { TripStore(ctx, decoy = !remind) }
    val extraStore = remember(remind) { PlanExtraStore(ctx, decoy = !remind) }
    var tick by remember { mutableIntStateOf(0) }
    val extras = remember(tick, events) { extraStore.all() }
    val active: Trip? = remember(tick) { store.active(today) }
    val links = remember(tick) { store.links() }
    val savedRoute = remember { RouteStore.load(ctx) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(loaded) { loaded?.let { l -> if (remind) extraStore.prune(l.map { it.id }.toSet()) } }

    // saved places: pins (hotel first) and the nearby places saved on the phone. Real session only, never the decoy.
    val realDb = if (remind) db else null
    val pins by (realDb?.pins()?.all() ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsState(initial = emptyList())
    val nearby by (realDb?.places()?.all() ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsState(initial = emptyList())
    val docs by (realDb?.documents()?.all() ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsState(initial = emptyList())
    val hotelPin = pins.firstOrNull { it.home }
    val hotel = hotelPin?.let { PlacePick(it.name, it.lat, it.lon, "hotel") }
    val places = remember(pins, nearby) {
        (pins.sortedByDescending { it.home }.map { PlacePick(it.name, it.lat, it.lon, if (it.home) "hotel" else "saved") } + nearby.take(20).map { PlacePick(it.name, it.lat, it.lon, "nearby") })
            .distinctBy { it.name }
    }

    // scope: the active trip's items by default
    var allMine by remember { mutableStateOf(false) }
    val showAll = allMine || active == null
    val scoped = remember(events, active, links, showAll) { if (showAll || active == null) events else TripMath.eventsFor(active, events, links) }

    // time zone: the destination's (trip's own, else the country's single zone), else the phone's
    val cz = remember(active?.country) { countryZones(active?.country.orEmpty()) }
    val dest = remember(active?.tz, cz) { if (active == null) phone else PlanLogic.destinationZone(active.tz, cz, phone) }
    var showPhone by remember { mutableStateOf(false) }
    val viewZone = if (showPhone) phone else dest
    val zonesDiffer = !PlanLogic.sameClock(dest, phone, Instant.now())

    var view by remember { mutableIntStateOf(2) }   // Agenda first: upcoming items grouped by day, the next one at the top
    var selDay by remember(active?.id) {
        mutableStateOf(
            if (active != null && active.hasDates && (today.isBefore(active.startDay) || today.isAfter(active.endDay))) active.startDay!! else today,
        )
    }
    var showPast by remember { mutableStateOf(false) }
    var planMore by remember { mutableStateOf(false) }
    var openKey by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<PlanDraft?>(null) }
    var confirmDelete by remember { mutableStateOf<PlanOcc?>(null) }
    var msg by remember { mutableStateOf("") }
    val now = System.currentTimeMillis()

    val tripDays = remember(active, showAll) { if (!showAll && active != null && active.hasDates) TripMath.dayList(active).mapNotNull { it.date } else emptyList() }
    val extraOf: (Long) -> PlanExtra = { extras[it] ?: PlanExtra() }
    val dayOccs = remember(scoped, extras, selDay, viewZone) { val (a, b) = PlanLogic.dayBounds(selDay, viewZone); PlanLogic.expand(scoped, extraOf, a, b) }
    val week = remember(selDay) { PlanLogic.weekDays(selDay) }
    val weekOccs = remember(scoped, extras, week, viewZone) { PlanLogic.expand(scoped, extraOf, PlanLogic.dayBounds(week.first(), viewZone).first, PlanLogic.dayBounds(week.last(), viewZone).second) }
    val agendaFrom = if (showPast) now - 365L * 86_400_000L else PlanLogic.dayBounds(today, viewZone).first
    val agendaOccs = remember(scoped, extras, showPast, viewZone, today) { PlanLogic.expand(scoped, extraOf, agendaFrom, now + 180L * 86_400_000L) }
    val itemDays = remember(scoped, viewZone) { scoped.map { Instant.ofEpochMilli(it.timeMillis).atZone(viewZone).toLocalDate() } }
    val chipDays = remember(tripDays, itemDays, today) { PlanLogic.chipDays(tripDays, itemDays, today) }

    val timeFmt = remember(viewZone, h24) { DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "hh:mm a", Locale.getDefault()).withZone(viewZone) }
    fun range(o: PlanOcc): String = timeFmt.format(Instant.ofEpochMilli(o.startMillis)) + if (o.endMillis > o.startMillis) " - " + timeFmt.format(Instant.ofEpochMilli(o.endMillis)) else ""
    fun dayTitle(d: LocalDate): String = (when (d) { today -> "Today · "; today.plusDays(1) -> "Tomorrow · "; else -> "" }) +
        "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}"

    // ---- actions ----
    fun openAdd(day: LocalDate = selDay) {
        val d = PlanDraft(null, viewZone)
        // the next full hour on the clock the form shows (destination or phone), not always the phone's
        val (dd, tt) = PlanLogic.defaultStart(Instant.now(), viewZone, day.takeIf { !it.isBefore(today) })
        d.day = dd
        d.start = tt.toString().take(5)
        draft = d; openKey = null
    }
    fun openEdit(o: PlanOcc) {
        val x = o.extra; val e = o.event; val z = x.zone
        val d = PlanDraft(e.id, z)
        val first = Instant.ofEpochMilli(e.timeMillis).atZone(z)
        d.type = x.typeFor(e); d.typeChosen = true; d.title = e.title; d.day = first.toLocalDate(); d.start = first.toLocalTime().toString().take(5)
        d.end = if (x.endMillis > e.timeMillis) Instant.ofEpochMilli(x.endMillis).atZone(z).toLocalTime().toString().take(5) else ""
        d.zoneId = z.id; d.repeat = x.repeat.kind
        if (x.repeat.active) d.until = LocalDate.ofEpochDay(x.repeat.untilDay)
        d.leads = x.effectiveLeads; d.notes = e.notes; d.confirmation = x.confirmation; d.docIds = x.docIds; d.files = x.files; d.leaveAlert = x.leaveAlert
        d.place = e.placeName?.takeIf { it.isNotBlank() }?.let { PlacePick(it, e.lat, e.lon) }
        draft = d; openKey = null
    }
    fun save(d: PlanDraft) {
        val entry = runCatching { ZoneId.of(d.zoneId) }.getOrDefault(viewZone)
        val start = PlanTime.toMillis(d.day, d.start, entry)
        val end = if (d.end.isBlank()) null else PlanTime.toMillis(d.day, d.end, entry)
        val rep = if (d.repeat == RepeatKind.NONE) Repeat() else Repeat(d.repeat, d.until.toEpochDay())
        val problem = when {
            d.end.isNotBlank() && end == null -> "Use an end time like 15:30 or 3:30 pm."
            else -> PlanLogic.problem(d.title, start, end, rep, now, d.day)
        }
        if (problem != null) { d.error = problem; return }
        if (d.editingId == null && start!! <= now && !rep.active) { d.error = "That time has already passed."; return }
        if (rep.active && rep.untilDay < today.toEpochDay()) { d.error = "The repeat has already ended."; return }
        val old = d.editingId?.let { id -> events.firstOrNull { it.id == id } }
        val oldX = d.editingId?.let { extras[it] } ?: PlanExtra()
        val pl = d.place
        val leaveAt = if (remind && d.leaveAlert && pl?.lat != null && pl.lon != null && hotelPin != null && pl.name != hotelPin.name)
            LeaveBy.best(hotelPin.lat, hotelPin.lon, pl.lat, pl.lon, start!!, savedRoute).result.leaveAtMillis else 0L
        val ev = Event(id = old?.id ?: 0, title = d.title.trim(), timeMillis = start!!, notes = d.notes.trim(), clientId = old?.clientId, placeName = pl?.name, lat = pl?.lat, lon = pl?.lon)
        val x = PlanExtra(
            type = d.type, endMillis = end ?: 0L, leads = if (remind) d.leads else oldX.leads, confirmation = d.confirmation.trim(), docIds = d.docIds, files = d.files,
            status = if (rep.active && oldX.status == PlanStatus.COMPLETED) null else oldX.status, repeat = rep, skipDays = if (rep.active) oldX.skipDays else emptySet(),
            tz = entry.id, leaveAlert = leaveAt > 0, leaveAtMillis = leaveAt,
        )
        scope.launch {
            val id = if (old == null) dao.insert(ev) else { dao.update(ev); old.id }
            extraStore.put(id, x)
            if (remind) EventReminders.scheduleItem(ctx, ev.copy(id = id), x)
            if (old == null && remind && active != null && !showAll) store.link(LinkKind.EVENT, id, active.id)
            selDay = Instant.ofEpochMilli(start).atZone(viewZone).toLocalDate()
            tick++; draft = null
            if (remind && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    fun setX(o: PlanOcc, x: PlanExtra) {
        scope.launch { extraStore.put(o.id, x); if (remind) EventReminders.scheduleItem(ctx, o.event, x); tick++ }
    }
    fun delete(o: PlanOcc) {
        scope.launch {
            if (remind) { EventReminders.delete(ctx, dao, o.event); store.unlink(LinkKind.EVENT, o.id) } else { extraStore.remove(o.id); dao.delete(o.event) }
            tick++
        }
    }

    val form = draft
    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader(
                "My plan",
                if (showAll) "${scoped.size} item${if (scoped.size == 1) "" else "s"}, all trips" else "${scoped.size} activit${if (scoped.size == 1) "y" else "ies"} in ${active?.name}",
                com.travelmate.app.ui.theme.PageIcons.Plan,
            )
        }

        if (form != null) {
            item {
                PlanForm(
                    form, chipDays, phone, dest, places, hotel, docs, remind, onSave = { save(form) }, onCancel = { draft = null },
                    onSavePlace = { onOpen("Trip", "Maps") },
                )
            }
        } else {
            if (active != null) item {
                Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("All my plan", style = MaterialTheme.typography.titleSmall)
                        HintText(if (showAll) "Showing every item, whatever trip it belongs to." else "Showing only ${active.name}. Switch on to see everything.")
                    }
                    Switch(checked = allMine, onCheckedChange = { allMine = it })
                }
            }
            if (zonesDiffer) item {
                val inst = Instant.now()
                Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                    HintText(
                        "Times are shown in ${viewZone.id.substringAfter('/').replace('_', ' ')} time (${PlanLogic.offsetText(viewZone, inst)}). " +
                            (if (showPhone) "Destination: ${PlanLogic.offsetText(dest, inst)}." else "Your phone: ${PlanLogic.offsetText(phone, inst)}."),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                        androidx.compose.material3.FilterChip(selected = !showPhone, onClick = { showPhone = false }, modifier = Modifier.touchTarget(), label = { Text("Destination time") })
                        androidx.compose.material3.FilterChip(selected = showPhone, onClick = { showPhone = true }, modifier = Modifier.touchTarget(), label = { Text("Phone time") })
                    }
                }
            }
            if (active != null && active.tz.isBlank() && cz.size > 1) item {
                var menu by remember { mutableStateOf(false) }
                Column {
                    TextButton(onClick = { menu = true }, modifier = Modifier.touchTarget()) { Text("Set the trip's time zone (${active.country.uppercase()} has ${cz.size})") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        cz.forEach { z -> DropdownMenuItem(text = { Text(z.substringAfter('/').replace('_', ' ') + "  (" + PlanLogic.offsetText(ZoneId.of(z), Instant.now()) + ")") }, onClick = { menu = false; store.put(active.copy(tz = z, updatedAt = System.currentTimeMillis())); tick++ }) }
                    }
                }
            }
            item { SegmentedTabs(VIEWS, view) { view = it } }
            if (msg.isNotEmpty()) item { Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }

            when (view) {
                0 -> {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                            items(chipDays, key = { it.toEpochDay() }) { day ->
                                val on = day == selDay
                                val n = tripDays.indexOf(day).let { if (it >= 0) it + 1 else 0 }
                                Column(
                                    Modifier.defaultMinSize(minWidth = 64.dp, minHeight = Space.MinTouch).clip(RoundedCornerShape(18.dp))
                                        .background(if (on) BrandNow.gold else Color.Transparent).border(1.dp, if (on) BrandNow.gold else BrandNow.gold.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                                        .clickable(role = Role.Tab) { selDay = day; openKey = null }.padding(horizontal = Space.M, vertical = Space.S),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(if (n > 0) "Day $n" else day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), color = if (on) Color(0xFF1A1405) else BrandNow.goldBright, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                    Text(if (n > 0) "${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}" else "${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}", color = if (on) Color(0xFF1A1405) else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    item {
                        val n = tripDays.indexOf(selDay)
                        Text(
                            (if (n >= 0) "Day ${n + 1} - " else "") + "${selDay.dayOfMonth} ${selDay.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${selDay.year} (${selDay.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())})",
                            style = MaterialTheme.typography.titleMedium, color = BrandNow.gold, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (dayOccs.isEmpty()) item { AppCard { HintText(if (scoped.isEmpty()) "Nothing planned yet. Add a flight, a hotel check-in, a meeting or a dinner." else "Nothing planned for this day.") } }
                    itemsIndexed(dayOccs, numbered = true) { i, o -> PlanRow(o, i + 1, openKey == o.key, now, range(o), viewZone, phone, hotelPin, savedRoute, docs, remind, onToggle = { openKey = if (openKey == o.key) null else o.key }, onOpen = onOpen, onEdit = { openEdit(o) }, onStatus = { s -> setX(o, o.extra.copy(status = s)) }, onSkip = { setX(o, o.extra.copy(skipDays = o.extra.skipDays + Instant.ofEpochMilli(o.startMillis).atZone(o.extra.zone).toLocalDate().toEpochDay())) }, onDelete = { confirmDelete = o }, onMsg = { msg = it }) }
                }
                1 -> {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            IconButton(onClick = { selDay = selDay.minusDays(7) }, Modifier.size(Space.MinTouch)) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous week", tint = BrandNow.gold) }
                            Text("${week.first().dayOfMonth} ${week.first().month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} - ${week.last().dayOfMonth} ${week.last().month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${week.last().year}", style = MaterialTheme.typography.titleSmall, color = BrandNow.gold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            IconButton(onClick = { selDay = selDay.plusDays(7) }, Modifier.size(Space.MinTouch)) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next week", tint = BrandNow.gold) }
                        }
                    }
                    val byDay = PlanLogic.groupByDay(weekOccs, viewZone)
                    items(week, key = { "w" + it.toEpochDay() }) { day ->
                        val list = byDay[day].orEmpty()
                        AppCard(accent = if (day == today) Color(0xFF17140D) else null) {
                            Row(Modifier.fillMaxWidth().touchTarget().clickable(role = Role.Button) { selDay = day; view = 0 }, verticalAlignment = Alignment.CenterVertically) {
                                Text(dayTitle(day), style = MaterialTheme.typography.titleSmall, color = BrandNow.gold, modifier = Modifier.weight(1f))
                                Text(if (list.isEmpty()) "Free" else "${list.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            list.forEach { o ->
                                val st = PlanLogic.statusOf(o, now)
                                Row(Modifier.fillMaxWidth().touchTarget().alpha(if (st == PlanStatus.UPCOMING) 1f else 0.5f).clickable(role = Role.Button) { selDay = day; view = 0; openKey = o.key }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                                    Icon(planIcon(o.extra.typeFor(o.event)), null, tint = BrandNow.gold, modifier = Modifier.size(20.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(o.event.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, textDecoration = if (st == PlanStatus.CANCELLED) TextDecoration.LineThrough else null)
                                        Text(range(o), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    val grouped = PlanLogic.groupByDay(agendaOccs, viewZone)
                    if (grouped.isEmpty()) item { AppCard { HintText(if (scoped.isEmpty()) "Nothing planned yet." else "Nothing coming up. Turn on earlier items to look back.") } }
                    grouped.forEach { (day, list) ->
                        item(key = "ah$day") { Text(dayTitle(day), style = MaterialTheme.typography.titleSmall, color = BrandNow.gold, modifier = Modifier.padding(top = Space.S)) }
                        itemsIndexed(list, numbered = false) { i, o -> PlanRow(o, i + 1, openKey == o.key, now, range(o), viewZone, phone, hotelPin, savedRoute, docs, remind, onToggle = { openKey = if (openKey == o.key) null else o.key }, onOpen = onOpen, onEdit = { openEdit(o) }, onStatus = { s -> setX(o, o.extra.copy(status = s)) }, onSkip = { setX(o, o.extra.copy(skipDays = o.extra.skipDays + Instant.ofEpochMilli(o.startMillis).atZone(o.extra.zone).toLocalDate().toEpochDay())) }, onDelete = { confirmDelete = o }, onMsg = { msg = it }) }
                    }
                    item { TextButton(onClick = { showPast = !showPast }, modifier = Modifier.touchTarget()) { Text(if (showPast) "Hide earlier items" else "Show earlier items") } }
                }
            }

            item { PlanGoldButton("Add activity", Icons.Filled.Add) { openAdd() } }

            if (scoped.isNotEmpty()) item {
                TextButton(onClick = { planMore = !planMore }, modifier = Modifier.touchTarget()) { Text(if (planMore) "Hide options" else "More: calendar export, clear past") }
            }
            if (planMore && scoped.isNotEmpty()) item {
                var exportMsg by remember { mutableStateOf("") }
                Column {
                    TextButton(onClick = {
                        val occs = PlanLogic.expand(scoped, extraOf, now - 86_400_000L, now + 366L * 86_400_000L)
                        exportMsg = ShareFile.text(ctx, "travelmate-plan.ics", "text/calendar", com.travelmate.app.logic.Ics.buildPlan(occs), "Travel Buddy plan") ?: ""
                    }, modifier = Modifier.touchTarget()) { Text("Export to calendar (.ics)") }
                    if (exportMsg.isNotEmpty()) Text(exportMsg, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (planMore && scoped.any { it.timeMillis < now && !(extras[it.id]?.repeat?.active ?: false) }) item {
                TextButton(onClick = {
                    scope.launch {
                        scoped.filter { it.timeMillis < now && !(extras[it.id]?.repeat?.active ?: false) }.forEach { e ->
                            if (remind) { EventReminders.delete(ctx, dao, e); store.unlink(LinkKind.EVENT, e.id) } else { extraStore.remove(e.id); dao.delete(e) }
                        }
                        tick++
                    }
                }, modifier = Modifier.touchTarget()) { Text("Clear past items") }
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }

    confirmDelete?.let { o ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null }, title = { Text("Delete this activity?") },
            text = { Text(if (o.repeats) "\"${o.event.title}\" repeats. This deletes the whole series and its reminders." else "\"${o.event.title}\" and its reminders will be deleted.") },
            confirmButton = { TextButton(onClick = { delete(o); confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Keep") } },
        )
    }
}

private inline fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexed(list: List<PlanOcc>, numbered: Boolean, crossinline row: @Composable (Int, PlanOcc) -> Unit) {
    items(list.size, key = { list[it].key }) { i -> row(i, list[i]) }
}

/** One item on the timeline: a numbered type icon on the line, and a card that opens to show everything and the actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanRow(
    o: PlanOcc, number: Int, open: Boolean, now: Long, rangeText: String, viewZone: ZoneId, phone: ZoneId, hotelPin: com.travelmate.app.data.Pin?,
    route: com.travelmate.app.logic.Route?, docs: List<com.travelmate.app.data.DocumentItem>, remind: Boolean,
    onToggle: () -> Unit, onOpen: (String, String) -> Unit, onEdit: () -> Unit, onStatus: (PlanStatus?) -> Unit, onSkip: () -> Unit, onDelete: () -> Unit, onMsg: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val e = o.event; val x = o.extra
    val st = PlanLogic.statusOf(o, now)
    val type = x.typeFor(e)
    val dim = st != PlanStatus.UPCOMING
    val lineColor = MaterialTheme.colorScheme.outline
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).alpha(if (dim) 0.55f else 1f), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        Box(Modifier.width(48.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Canvas(Modifier.width(48.dp).fillMaxHeight()) { drawLine(lineColor, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = 3f) }
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(Color(0xFF17140D)).border(1.5.dp, BrandNow.gold, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                Icon(planIcon(type), type.label, tint = BrandNow.gold, modifier = Modifier.size(22.dp))
            }
            Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(RoundedCornerShape(50)).background(BrandNow.gold), contentAlignment = Alignment.Center) {
                Text("$number", color = Color(0xFF1A1405), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
        AppCard(Modifier.weight(1f).padding(bottom = Space.S)) {
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    Text(rangeText, style = MaterialTheme.typography.labelLarge, color = BrandNow.gold, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (st != PlanStatus.UPCOMING) Text(if (st == PlanStatus.CANCELLED) "Cancelled" else "Done", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(e.title, style = MaterialTheme.typography.titleMedium, textDecoration = if (st == PlanStatus.CANCELLED) TextDecoration.LineThrough else null)
                val sub = listOfNotNull(
                    e.placeName?.takeIf { it.isNotBlank() },
                    if (o.endMillis > o.startMillis) PlanLogic.durationLabel((o.endMillis - o.startMillis) / 60_000L) else null,
                ).joinToString("  ·  ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                    if (remind && st == PlanStatus.UPCOMING) Chip(Icons.Filled.Notifications, if (x.effectiveLeads.size == 1) "Reminder " + PlanLogic.leadsSummary(x.effectiveLeads) else PlanLogic.leadsSummary(x.effectiveLeads))
                    if (o.repeats) Chip(Icons.Filled.Repeat, x.repeat.kind.label)
                    if (x.confirmation.isNotBlank() || x.docIds.isNotEmpty() || x.files.isNotEmpty()) Chip(Icons.Filled.Event, "Booking")
                }
            }
            if (open) {
                if (e.notes.isNotBlank()) Text(e.notes, style = MaterialTheme.typography.bodyMedium)
                if (x.confirmation.isNotBlank()) Text("Confirmation: ${x.confirmation}", style = MaterialTheme.typography.bodyMedium)
                if (!PlanLogic.sameClock(x.zone, phone, Instant.ofEpochMilli(o.startMillis)) && x.tz.isNotBlank())
                    HintText("Entered in ${x.zone.id.substringAfter('/').replace('_', ' ')} time (${PlanLogic.offsetText(x.zone, Instant.ofEpochMilli(o.startMillis))}).")
                if (remind && st == PlanStatus.UPCOMING) HintText("Reminders: " + x.effectiveLeads.sortedDescending().joinToString(", ") { PlanLogic.leadLabel(it).lowercase() }.ifEmpty { "none" })
                if (st == PlanStatus.UPCOMING && e.lat != null && e.lon != null && hotelPin != null && e.placeName != hotelPin.name) {
                    val b = LeaveBy.best(hotelPin.lat, hotelPin.lon, e.lat, e.lon, o.startMillis, route)
                    val f = remember(viewZone) { java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).also { it.timeZone = java.util.TimeZone.getTimeZone(viewZone) } }
                    Text("Estimate: " + if (b.fromRoute) LeaveBy.describeRoute(b.result, f) else LeaveBy.describe(b.result, f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    if (x.leaveAlert && remind) HintText("A leave-by alert is set for this one.")
                }
                if (x.docIds.isNotEmpty() || x.files.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    x.docIds.forEach { id -> OutlinedButton(onClick = { onOpen("Trip", "Docs") }, modifier = Modifier.touchTarget()) { Text(docs.firstOrNull { it.id == id }?.title ?: "Document (not found)") } }
                    x.files.forEach { f ->
                        OutlinedButton(onClick = {
                            val ok = runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW).setData(android.net.Uri.parse(f.uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.isSuccess
                            if (!ok) onMsg("Could not open ${f.name}. It may have been moved or deleted.")
                        }, modifier = Modifier.touchTarget()) { Text(f.name) }
                    }
                }
                if (st != PlanStatus.CANCELLED && e.lat != null && e.lon != null)
                    TextButton(onClick = { RouteBus.request = RouteRequest(e.placeName ?: e.title, e.lat, e.lon); onOpen("Trip", "Maps") }, modifier = Modifier.touchTarget()) { Text("Directions to ${e.placeName ?: "this place"}") }
                Column {
                  Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    TextButton(onClick = onEdit, modifier = Modifier.touchTarget()) { Text(if (o.repeats) "Edit series" else "Edit") }
                    if (st == PlanStatus.CANCELLED) TextButton(onClick = { onStatus(null) }, modifier = Modifier.touchTarget()) { Text("Restore") }
                    else {
                        if (!o.repeats) TextButton(onClick = { onStatus(if (x.status == PlanStatus.COMPLETED) null else PlanStatus.COMPLETED) }, modifier = Modifier.touchTarget()) { Text(if (st == PlanStatus.COMPLETED && x.status == PlanStatus.COMPLETED) "Mark upcoming" else "Mark done") }
                        if (o.repeats) TextButton(onClick = onSkip, modifier = Modifier.touchTarget()) { Text("Skip this day") }
                        TextButton(onClick = { onStatus(PlanStatus.CANCELLED) }, modifier = Modifier.touchTarget()) { Text(if (o.repeats) "Cancel series" else "Cancel") }
                    }
                  }
                  TextButton(onClick = onDelete, modifier = Modifier.touchTarget()) { Text("Delete", color = Color(0xFFFF8A80)) }
                }
                if (st == PlanStatus.CANCELLED) HintText("Cancelled: its reminders are off.")
            }
        }
    }
}

@Composable
private fun Chip(icon: ImageVector, text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).border(BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.5f)), RoundedCornerShape(50)).padding(horizontal = Space.M, vertical = Space.Xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Xs),
    ) {
        Icon(icon, null, tint = BrandNow.gold, modifier = Modifier.size(14.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = BrandNow.goldBright)
    }
}
