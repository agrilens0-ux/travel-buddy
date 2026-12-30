package com.travelmate.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.CompareStore
import com.travelmate.app.data.PlanExtraStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.logic.PlanType
import com.travelmate.app.logic.compare.Airport
import com.travelmate.app.logic.compare.City
import com.travelmate.app.logic.compare.CompareData
import com.travelmate.app.logic.compare.CompareFlags
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareLink
import com.travelmate.app.logic.compare.CompareLinks
import com.travelmate.app.logic.compare.ComparePrefill
import com.travelmate.app.logic.compare.CompareQuery
import com.travelmate.app.logic.compare.CompareSearch
import com.travelmate.app.logic.compare.FlightHint
import com.travelmate.app.security.LockGrace
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.SectionTitle
import com.travelmate.app.ui.theme.SegmentedTabs
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

/** Opens one address in the browser, only because the traveller tapped. One at a time, never automatically. */
internal fun openCompareLink(ctx: android.content.Context, url: String): Boolean {
    if (!CompareLinks.isSafeUrl(url)) return false
    LockGrace.expectExternal()
    return runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}

/**
 * Flights and hotels, Layer 1: fill in a search, then open travel sites one at a time with the search already typed in. No prices are read or
 * shown here and no network call is made by this page. See docs/COMPARE-LINKS.md.
 */
@Composable
fun CompareScreen(db: AppDb, decoy: Boolean) {
    val ctx = LocalContext.current
    val form = remember(decoy) { CompareHolder.get(decoy) }
    val store = remember(decoy) { CompareStore(ctx, decoy) }
    val data by produceState<CompareData?>(null) { value = withContext(Dispatchers.IO) { runCatching { CompareStore.data(ctx) }.getOrNull() } }
    val sites by produceState<Map<CompareKind, List<com.travelmate.app.logic.compare.CompareSite>>?>(null) { value = withContext(Dispatchers.IO) { runCatching { CompareStore.sites(ctx) }.getOrNull() } }
    var recent by remember(decoy) { mutableStateOf(store.recent()) }
    var picker by rememberSaveable { mutableStateOf("") }
    var moreSites by rememberSaveable { mutableStateOf(decoy) }
    val today = remember { LocalDate.now() }

    // starting values: a request from a Place or the Planner wins, else the active trip (only the first time the page opens)
    val request = CompareBus.pending
    LaunchedEffect(request, data) {
        val d = data ?: return@LaunchedEffect
        val r = request
        if (r != null) {
            CompareBus.pending = null
            val last = { k: CompareKind -> recent.firstOrNull { it.kind == k } }
            val q = when (r) {
                is CompareRequest.HotelsInPlace -> ComparePrefill.hotelsInPlace(r.placeId, r.placeName, d, last(CompareKind.HOTELS))
                is CompareRequest.FlightsToPlace -> ComparePrefill.flightsToPlace(r.placeId, d, last(CompareKind.FLIGHTS))
                is CompareRequest.FromPlanner -> {
                    val city = r.cities.firstOrNull { it.isNotBlank() }
                    val start = r.start?.takeIf { !it.isBefore(today) }
                    val end = if (start != null && r.end != null && r.end.isAfter(start)) r.end else null
                    val base = ComparePrefill.flightsToCity(city ?: "", r.cc.uppercase(), d, last(CompareKind.FLIGHTS))
                    val fq = (if (base.to.isBlank()) d.airports.filter { it.cc.equals(r.cc, true) }.maxByOrNull { it.rank }?.let { base.copy(to = it.iata, toCc = it.cc) } ?: base else base)
                        .copy(depart = start, ret = end, adults = r.adults.coerceIn(1, 9))
                    val name = city ?: com.travelmate.app.lang.LangData.countryName(r.cc.uppercase())
                    val c = CompareSearch.cities(name, d.cities, 3).firstOrNull { it.cc.equals(r.cc, true) }
                    val hq = CompareQuery(CompareKind.HOTELS, destination = c?.name ?: name, destinationFull = c?.full ?: name, adults = r.adults.coerceIn(1, 9),
                        checkIn = start, checkOut = end?.takeIf { java.time.temporal.ChronoUnit.DAYS.between(start, it) <= CompareLinks.MAX_NIGHTS })
                    if (r.kind == CompareKind.FLIGHTS) { form.hotels = hq; fq } else { form.flights = fq; hq }
                }
            }
            form.set(q); form.initialised = true
        } else if (!form.initialised) {
            form.initialised = true
            val (trip, hints) = withContext(Dispatchers.IO) {
                val t = TripStore(ctx, decoy).active(today)
                if (decoy) t to emptyList() else {
                    val extras = PlanExtraStore(ctx).all()
                    val zone = ZoneId.systemDefault()
                    t to runCatching { db.events().all().first() }.getOrDefault(emptyList())
                        .filter { (extras[it.id]?.type ?: PlanType.guess(it.title)) == PlanType.FLIGHT }
                        .map { FlightHint(it.title, it.placeName, java.time.Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate()) }
                        .filter { h -> t == null || ((t.startDay == null || !h.date.isBefore(t.startDay.minusDays(1))) && (t.endDay == null || !h.date.isAfter(t.endDay))) }
                }
            }
            val last = { k: CompareKind -> recent.firstOrNull { it.kind == k } }
            form.flights = ComparePrefill.flights(trip, hints, last(CompareKind.FLIGHTS), d, today)
            form.hotels = ComparePrefill.hotels(trip, last(CompareKind.HOTELS), d, today)
            form.opened = emptySet()
        }
    }

    val q = form.query
    val problems = remember(q) { CompareLinks.validate(q, today) }
    val links: List<CompareLink> = remember(q, sites) { sites?.get(q.kind)?.let { CompareLinks.buildLinks(q.kind, q, it, today) } ?: emptyList() }
    fun update(n: CompareQuery) { if (n != q) { form.set(n) } }

    fun open(l: CompareLink) {
        if (openCompareLink(ctx, l.url)) {
            form.opened = form.opened + l.name
            store.add(q); recent = store.recent()
        }
    }

    val online by rememberOnline()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item { ScreenHeader("Flights and hotels", "Open travel sites with your trip filled in", Icons.Filled.Flight) }
        if (!online) item { com.travelmate.app.ui.theme.HintText("You are offline. Prices and the travel sites need internet. Your search is kept, so you can fill it in now and open the sites when you are back online.") }
        item {
            SegmentedTabs(listOf("Flights", "Hotels"), if (form.kind == CompareKind.FLIGHTS) 0 else 1) { form.kind = if (it == 0) CompareKind.FLIGHTS else CompareKind.HOTELS; form.opened = emptySet() }
        }
        item {
            AppCard(title = if (q.kind == CompareKind.FLIGHTS) "Your flight" else "Your stay") {
                if (q.kind == CompareKind.FLIGHTS) {
                    FieldRow("From", data?.airport(q.from)?.label ?: q.from.takeIf { it.isNotBlank() }, "Choose an airport or city") { picker = "from" }
                    FieldRow("To", data?.airport(q.to)?.label ?: q.to.takeIf { it.isNotBlank() }, "Choose an airport or city") { picker = "to" }
                    TextButton(onClick = { update(q.copy(from = q.to, to = q.from, fromCc = q.toCc, toCc = q.fromCc)) }, modifier = Modifier.touchTarget()) {
                        androidx.compose.material3.Icon(Icons.Filled.SwapVert, null); Text("  Swap From and To")
                    }
                    FieldRow("Departure", q.depart?.format(dateFmt), "Choose a date") { pickDate(ctx, q.depart ?: today) { d -> update(q.copy(depart = d, ret = q.ret?.takeIf { !it.isBefore(d) })) } }
                    FieldRow("Return (optional)", q.ret?.format(dateFmt), "One way", onClear = if (q.ret != null) ({ update(q.copy(ret = null)) }) else null) {
                        pickDate(ctx, q.ret ?: q.depart ?: today) { d -> update(q.copy(ret = d)) }
                    }
                    Stepper("Adults", q.adults, 1..CompareLinks.MAX_ADULTS) { update(q.copy(adults = it)) }
                } else {
                    FieldRow("Destination", q.destinationFull.ifBlank { q.destination }.takeIf { it.isNotBlank() }, "Choose a city or place") { picker = "dest" }
                    FieldRow("Check-in", q.checkIn?.format(dateFmt), "Choose a date") {
                        pickDate(ctx, q.checkIn ?: today) { d -> update(q.copy(checkIn = d, checkOut = q.checkOut?.takeIf { it.isAfter(d) } ?: d.plusDays(1))) }
                    }
                    FieldRow("Check-out", q.checkOut?.format(dateFmt), "Choose a date") { pickDate(ctx, q.checkOut ?: q.checkIn?.plusDays(1) ?: today.plusDays(1)) { d -> update(q.copy(checkOut = d)) } }
                    if (q.checkIn != null && q.checkOut != null && q.checkOut.isAfter(q.checkIn)) HintText("${CompareLinks.nights(q)} night${if (CompareLinks.nights(q) == 1) "" else "s"}")
                    Stepper("Guests", q.adults, 1..CompareLinks.MAX_ADULTS) { update(q.copy(adults = it)) }
                }
                // guidance, not an error: nothing is wrong before the boxes are filled, so one calm line instead of red messages
                if (problems.isNotEmpty()) Text("To see the sites: " + problems.joinToString(" ") { it.message }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else HintText("Ready. Tap Open websites yourself to see prices.")
            }
        }
        // never in the decoy: it does not even show the card, so no search can start there. Without the live engine there is no card at all.
        if (CompareFlags.LIVE_PRICES && !decoy && CompareLiveSlot.content != null) item {
            AppCard(title = if (q.kind == CompareKind.FLIGHTS) "Flight prices" else "Hotel prices") {
                val slot = CompareLiveSlot.content
                if (slot != null && problems.isEmpty()) slot(q)
                else HintText("Fill in the boxes above to compare prices here.")
            }
        }
        if (recent.isNotEmpty()) item {
            AppCard(title = "Recent searches") {
                recent.forEach { r ->
                    Row(Modifier.fillMaxWidth().touchTarget().clickable(role = Role.Button) { form.set(r) }.padding(vertical = Space.S), verticalAlignment = Alignment.CenterVertically) {
                        Text((if (r.kind == CompareKind.FLIGHTS) "Flights: " else "Hotels: ") + r.summary(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = { moreSites = !moreSites }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text(if (moreSites) "Hide the websites list" else "Open websites yourself") }
        }
        if (!moreSites) { item { com.travelmate.app.ui.theme.BrandFooter() } } else {
        if (problems.isNotEmpty() || links.isEmpty()) {
            item { HintText(if (problems.isEmpty()) "Loading the list of sites..." else "Fill in the boxes above and the sites appear here.") }
        } else {
            val next = links.firstOrNull { it.name !in form.opened }
            item {
                AppCard {
                    Text("Each site opens in your browser, one at a time, only when you tap. The price on the site is the one that counts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (next != null) Button(onClick = { open(next) }, modifier = Modifier.fillMaxWidth().touchTarget()) {
                        Text("Open the next one: ${next.name}", maxLines = 2)
                    } else Text("You opened every site on this list.", style = MaterialTheme.typography.bodyMedium)
                    HintText("${form.opened.size} of ${links.size} opened")
                }
            }
            val order = listOf("Travel sites", "Airlines", "Hotel chains")
            order.forEach { section ->
                val l = links.filter { it.section == section }
                if (l.isNotEmpty()) {
                    item(key = "h-$section") { SectionTitle(section) }
                    items(l, key = { "${section}-${it.name}-${it.backup}" }) { link -> SiteRow(link, link.name in form.opened) { open(link) } }
                }
            }
            item { HintText("Some sites open on their home page. Type your trip there.") }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
        }
    }

    val d = data
    if (picker.isNotEmpty() && d != null) when (picker) {
        "from", "to" -> AirportPicker(d, if (picker == "from") "From" else "To", onClose = { picker = "" }) { a ->
            val isFrom = picker == "from"
            picker = ""
            update(if (isFrom) q.copy(from = a.iata, fromCc = a.cc) else q.copy(to = a.iata, toCc = a.cc))
        }
        else -> CityPicker(d, onClose = { picker = "" }) { name, full ->
            picker = ""
            update(q.copy(destination = name, destinationFull = full))
        }
    }
}

@Composable
private fun FieldRow(label: String, value: String?, placeholder: String, onClear: (() -> Unit)? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).then(Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)), modifier = Modifier.weight(1f)) {
            Column(Modifier.padding(horizontal = Space.M, vertical = Space.S).heightIn(min = 40.dp), verticalArrangement = Arrangement.Center) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value ?: placeholder, style = MaterialTheme.typography.bodyLarge, fontWeight = if (value != null) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (value != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onClear != null) TextButton(onClick = onClear, modifier = Modifier.touchTarget()) { Text("Clear") }
    }
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        Text("$label: $value", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(enabled = value > range.first, onClick = { onChange(value - 1) }, modifier = Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("-") }
        OutlinedButton(enabled = value < range.last, onClick = { onChange(value + 1) }, modifier = Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("+") }
    }
}

@Composable
private fun SiteRow(link: CompareLink, opened: Boolean, onOpen: () -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M)) {
            Column(Modifier.weight(1f)) {
                Text(link.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(link.note + if (opened) " (opened)" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = onOpen, modifier = Modifier.touchTarget()) { Text(if (opened) "Open again" else "Open") }
        }
    }
}

@Composable
private fun AirportPicker(data: CompareData, title: String, onClose: () -> Unit, onPick: (Airport) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val hits = remember(text) { CompareSearch.airports(text, data.airports, 8) }
    AlertDialog(onDismissRequest = onClose, title = { Text(title) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
            OutlinedTextField(text, { text = it.take(40) }, label = { Text("City, airport or code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (text.trim().length < 2) HintText("Type at least 2 letters, for example Mumbai, Bombay or DXB.")
            else if (hits.isEmpty()) HintText("No airport found. Try the city name or the 3-letter code.")
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(hits, key = { it.iata }) { a ->
                    Column(Modifier.fillMaxWidth().touchTarget().clickable(role = Role.Button) { onPick(a) }.padding(vertical = Space.S)) {
                        Text(a.label, style = MaterialTheme.typography.titleSmall)
                        Text("${a.name}, ${a.country}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

@Composable
private fun CityPicker(data: CompareData, onClose: () -> Unit, onPick: (name: String, full: String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val hits = remember(text) { CompareSearch.cities(text, data.cities, 8) }
    AlertDialog(onDismissRequest = onClose, title = { Text("Destination") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
            OutlinedTextField(text, { text = it.take(60) }, label = { Text("City or place") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (text.trim().length < 2) HintText("Type at least 2 letters, for example Goa, Manali or Lisbon.")
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(hits, key = { "${it.name}-${it.cc}-${it.area}" }) { c: City ->
                    Column(Modifier.fillMaxWidth().touchTarget().clickable(role = Role.Button) { onPick(c.name, c.full) }.padding(vertical = Space.S)) {
                        Text(c.name, style = MaterialTheme.typography.titleSmall)
                        Text(c.where.ifBlank { c.country }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (text.trim().length >= 2) item {
                    Column(Modifier.fillMaxWidth().touchTarget().clickable(role = Role.Button) { onPick(text.trim(), text.trim()) }.padding(vertical = Space.S)) {
                        Text("Use \"${text.trim()}\" as typed", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}
