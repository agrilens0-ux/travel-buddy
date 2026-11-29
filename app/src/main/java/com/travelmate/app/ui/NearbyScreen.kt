package com.travelmate.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Atm
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.AppDb
import com.travelmate.app.logic.Geo
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Nav
import com.travelmate.app.nearby.Nearby
import com.travelmate.app.nearby.NearbyException
import com.travelmate.app.ui.theme.AppCard
import kotlinx.coroutines.launch

/** Lets the Assistant open Nearby on the right category ("find a pharmacy"). */
object NearbyBus {
    var category by androidx.compose.runtime.mutableStateOf<String?>(null)
    /** A saved place to open straight away (from "Around you now" on Home). */
    var openId by androidx.compose.runtime.mutableStateOf<Long?>(null)
}

/** Useful places near you or near your hotel. The list is saved on the phone, so it still works with no internet. */
@Composable
fun NearbyScreen(db: AppDb, onOpen: (String, String) -> Unit = { _, _ -> }) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val listPlaces by db.places().all().collectAsState(initial = emptyList())
    val pins by db.pins().all().collectAsState(initial = emptyList())
    val loc = rememberFix(active = true)
    val fix by loc.fix
    // places saved with an offline map area: used too when the spot is inside such an area
    val areaSets = remember { com.travelmate.app.nearby.AreaPlacesStore(ctx).all() }
    val areaSpot = fix?.point ?: pins.firstOrNull { it.home }?.let { LatLon(it.lat, it.lon) }
    val areaPlaces = remember(areaSpot) { areaSpot?.let { com.travelmate.app.nearby.AreaPlaces.placesAt(areaSets, it.lat, it.lon) }.orEmpty() }
    val places = if (areaPlaces.isEmpty()) listPlaces else Nearby.merge(areaPlaces, listPlaces)
    val online by rememberOnline()
    var category by remember { mutableStateOf(NearbyBus.category?.takeIf { it in Nearby.labels } ?: Nearby.FOOD) }
    androidx.compose.runtime.LaunchedEffect(Unit) { NearbyBus.category = null }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf(1000) }
    var failed by remember { mutableStateOf(false) }
    var showCount by remember { mutableStateOf(30) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val meta = remember { NearbyMeta(ctx) }
    var savedAt by remember { mutableStateOf(meta.at) }

    val hotel = pins.firstOrNull { it.home }
    // measure from where you are; if the phone has no position, from the hotel
    val ref: LatLon? = fix?.point ?: hotel?.let { LatLon(it.lat, it.lon) }
    val refName = if (fix != null) "you" else hotel?.name ?: ""
    fun byDistance(l: List<com.travelmate.app.data.Place>) = l.map { it to (ref?.let { r -> Nav.distanceM(r, LatLon(it.lat, it.lon)) } ?: 0.0) }.sortedBy { it.second }
    // "Vegetarian" is a view of the food places: those the map marks first, then those with nothing marked (shown honestly as unknown)
    val vegView = if (category == Nearby.VEG) Nearby.vegetarianView(places) else null
    val shownAll = if (vegView != null) byDistance(vegView.first) else byDistance(places.filter { it.category == category })
    val shown = shownAll.take(showCount)
    val unknownVeg = if (vegView != null) byDistance(vegView.second).take(showCount) else emptyList()
    val notesStore = remember { com.travelmate.app.nearby.PlaceNotesStore(ctx) }
    var notes by remember { mutableStateOf(notesStore.load()) }
    var selected by remember { mutableStateOf<com.travelmate.app.data.Place?>(null) }
    androidx.compose.runtime.LaunchedEffect(places) { NearbyBus.openId?.let { id -> places.firstOrNull { it.id == id }?.let { selected = it; NearbyBus.openId = null } } }
    selected?.let { sel ->
        PlaceSheet(sel, ref?.let { Nav.distanceM(it, LatLon(sel.lat, sel.lon)) }, refName, notes[sel.id], pins.any { it.name == sel.name && Nav.distanceM(LatLon(it.lat, it.lon), LatLon(sel.lat, sel.lon)) < 30 },
            onClose = { selected = null }, onDirections = { RouteBus.request = RouteRequest(sel.name, sel.lat, sel.lon); selected = null; onOpen("Trip", "Maps") },
            onSaveNote = { stars, text -> notes = notesStore.save(sel.id, sel.name, stars, text) },
            onSavePin = { scope.launch { db.pins().insert(com.travelmate.app.data.Pin(name = sel.name, lat = sel.lat, lon = sel.lon, note = Nearby.describe(sel.name, sel.category, Nearby.info(sel.extra)))) } },
            onMessage = { message = it })
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Nearby", "Food, clubs, bars, hospitals, ATMs, transport and police", com.travelmate.app.ui.theme.PageIcons.Nearby)
            com.travelmate.app.ui.theme.HintText("From OpenStreetMap. Only your coordinates are sent when you press update; the list is then saved for offline use.")
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(500 to "500 m", 1000 to "1 km", 2000 to "2 km", 5000 to "5 km")) { (m, l) -> FilterChip(selected = radius == m, onClick = { radius = m }, label = { Text(l) }) }
            }
            fun update(force: Boolean) {
                val r = ref ?: return
                if (!force && Nearby.isFresh(meta.lat, meta.lon, meta.at, meta.radius, r.lat, r.lon, radius)) {
                    message = "Your saved list already covers this spot and is under 6 hours old, so nothing was downloaded."; return
                }
                busy = true; message = ""; failed = false
                job = scope.launch {
                    message = try {
                        val quick = minOf(500, radius)
                        var used = quick
                        var wideError: String? = null
                        // 1) a small, fast search first, so something useful shows quickly
                        var found = Nearby.fetch(r.lat, r.lon, quick)
                        if (found.isNotEmpty()) {
                            db.places().deleteAll(); db.places().putAll(found)
                            meta.save(r.lat, r.lon, used); savedAt = meta.at
                            message = "Saved ${found.size} places within $quick m. Looking wider…"
                        }
                        // 2) then the distance you chose, or a wider one if nothing was close
                        val wide = if (radius > quick) radius else if (found.isEmpty() && quick < 2000) 2000 else 0
                        if (wide > 0) {
                            Nearby.resetThrottle()
                            try {
                                val more = Nearby.fetch(r.lat, r.lon, wide)
                                if (more.isNotEmpty()) {
                                    // the quick search found the closest places for sure; the wide one may have been cut off, so keep both
                                    val all = Nearby.capNearest(Nearby.merge(found, more), r.lat, r.lon)
                                    db.places().deleteAll(); db.places().putAll(all)        // replaced only after a good answer, never wiped by an empty one
                                    found = all; used = wide
                                    meta.save(r.lat, r.lon, used); savedAt = meta.at
                                }
                            } catch (e: NearbyException) { if (found.isEmpty()) throw e else wideError = e.message }
                        }
                        val dist = Nearby.radiusText(used)
                        failed = wideError != null
                        when {
                            found.isEmpty() -> "No places were found here. Your saved list was kept."
                            wideError != null -> "Found ${found.size} places within $dist of $refName (you asked for ${Nearby.radiusText(radius)}). The wider search did not finish: $wideError"
                            else -> "Found ${found.size} places within $dist of $refName (${Nearby.countsText(found)}). Saved for offline use."
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) { "Cancelled. Your saved list was kept."
                    } catch (e: NearbyException) { failed = true; (e.message ?: "Could not update.") + if (places.isNotEmpty()) " Your saved list is still here." else "" }
                    busy = false; job = null
                }
            }
            Button(enabled = ref != null && online, onClick = { if (busy) job?.cancel() else update(false) }) { Text(if (busy) "Updating… tap to cancel" else "Update places around $refName") }
            Text(
                if (areaPlaces.isNotEmpty()) "You are inside a saved map area: ${areaPlaces.size} places there work offline."
                else if (areaSets.isNotEmpty()) "Places work offline in saved map areas (you are not inside one now)."
                else "Tip: places are saved with each offline map area you save on the Maps screen, so they work offline there.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (savedAt > 0) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Saved list: ${places.size} places, ${((System.currentTimeMillis() - savedAt) / 3_600_000L).let { if (it < 1) "under an hour" else if (it < 48) "$it h" else "${it / 24} days" }} old", style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.TextButton(enabled = !busy && ref != null && online, onClick = { update(true) }) { Text("Refresh anyway") }
            }
            if (ref == null) {
                if (!loc.granted.value) Button(onClick = loc.request) { Text("Allow location") }
                Text("Waiting for your position, or pin your hotel on the map.", style = MaterialTheme.typography.bodySmall)
            } else if (!online) Text("You are offline. The saved list below is still available.", style = MaterialTheme.typography.bodySmall)
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
            if (failed && !busy) {
                Text("The free public places servers are often overloaded. This is not a problem with your phone.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(enabled = ref != null && online, onClick = { update(true) }) { Text("Retry") }
            }
        }
        item {
            var wiki by remember { mutableStateOf(com.travelmate.app.nearby.Wiki.decode(meta.wiki)) }
            var wikiBusy by remember { mutableStateOf(false) }
            var wikiMsg by remember { mutableStateOf("") }
            var wikiOpen by remember { mutableStateOf(false) }
            val sorted = remember(wiki, ref) { ref?.let { r -> com.travelmate.app.nearby.Wiki.sortByDistance(wiki, r.lat, r.lon) } ?: wiki.map { it to 0.0 } }
            AppCard(title = "Worth knowing nearby") {
                Text("Short Wikipedia notes about sights and landmarks close to you. Saved on the phone once loaded.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Button(enabled = ref != null && online && !wikiBusy, onClick = {
                        val r = ref ?: return@Button
                        wikiBusy = true; wikiMsg = ""
                        scope.launch {
                            wikiMsg = try {
                                val found = com.travelmate.app.nearby.Wiki.fetch(r.lat, r.lon)
                                if (found.isEmpty()) "Nothing on Wikipedia within 1.5 km of here." else { wiki = found; meta.wiki = com.travelmate.app.nearby.Wiki.encode(found); wikiOpen = true; "Saved ${found.size} notes." }
                            } catch (e: NearbyException) { e.message ?: "Could not load." }
                            wikiBusy = false
                        }
                    }) { Text(if (wikiBusy) "Loading…" else "Learn about this area") }
                    if (wiki.isNotEmpty()) androidx.compose.material3.TextButton(onClick = { wikiOpen = !wikiOpen }) { Text(if (wikiOpen) "Hide" else "Show ${wiki.size}") }
                }
                if (wikiMsg.isNotEmpty()) Text(wikiMsg, style = MaterialTheme.typography.bodySmall)
                if (wikiOpen) sorted.take(12).forEach { (w, d) ->
                    Column(Modifier.fillMaxWidth().clickable { com.travelmate.app.ui.Launch.start(ctx, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(com.travelmate.app.nearby.Wiki.pageUrl(w))), "No browser is installed.") }.padding(vertical = 4.dp)) {
                        Text(w.title + if (ref != null) "  ·  ${if (d < 1000) "${d.toInt()} m" else Geo.format(d / 1000)}" else "", style = MaterialTheme.typography.titleSmall)
                        Text(w.summary, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (wiki.isNotEmpty()) Text("Source: Wikipedia (CC BY-SA). Tap a note to read the full article.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Nearby.labels.entries.toList()) { (k, v) ->
                    FilterChip(selected = category == k, onClick = { category = k; showCount = 30 }, label = { Text(v) },
                        leadingIcon = { androidx.compose.material3.Icon(categoryIcon(k), contentDescription = null, Modifier.size(18.dp)) })
                }
            }
        }
        if (category == Nearby.VEG) item {
            Text("This shows only what people have written on the OpenStreetMap map (diet tags or a vegetarian/vegan cuisine). A place with nothing written may still serve vegetarian food: it is listed lower down as not marked. Always check with the staff.", style = MaterialTheme.typography.bodySmall)
        }
        if (shown.isEmpty() && unknownVeg.isEmpty()) item {
            AppCard(title = "Nothing saved") { Text(if (places.isEmpty()) "Press update while online to save places in this category." else if (category == Nearby.VEG) "No food place nearby is marked vegetarian or vegan on the map, and no other food places are saved. Try a wider distance." else "No place of this kind in the saved list. Try a wider distance.", style = MaterialTheme.typography.bodyMedium) }
        } else if (shown.isEmpty() && category == Nearby.VEG) item {
            AppCard(title = "None marked vegetarian") { Text("No food place nearby is marked vegetarian or vegan on the map. The places below have nothing marked; ask the staff.", style = MaterialTheme.typography.bodyMedium) }
        }
        if (shownAll.isNotEmpty()) item {
            Text("${shownAll.size} found in this list" + (if (savedAt > 0) ", within ${Nearby.radiusText(meta.radius)} of where the list was made" else "") + ", nearest first." + (if (shownAll.size > shown.size) " Showing ${shown.size}." else ""), style = MaterialTheme.typography.bodySmall)
        }
        items(shown, key = { it.first.id }) { (p, d) -> PlaceRow(p, d, if (ref != null) refName else null, notes[p.id]) { selected = p } }
        if (shownAll.size > shown.size) item { androidx.compose.material3.OutlinedButton(onClick = { showCount += 30 }) { Text("Show 30 more") } }
        if (unknownVeg.isNotEmpty()) {
            item { Text("Food places with nothing marked about vegetarian food", style = MaterialTheme.typography.titleSmall) }
            items(unknownVeg, key = { "u" + it.first.id }) { (p, d) -> PlaceRow(p, d, if (ref != null) refName else null, notes[p.id]) { selected = p } }
        }
    }
}

private fun categoryIcon(key: String) = when (key) {
    Nearby.FOOD -> Icons.Filled.Restaurant
    Nearby.VEG -> Icons.Filled.Eco
    Nearby.CLUB -> Icons.Filled.Celebration
    Nearby.BAR -> Icons.Filled.LocalBar
    Nearby.HOSPITAL -> Icons.Filled.LocalHospital
    Nearby.PHARMACY -> Icons.Filled.LocalPharmacy
    Nearby.ATM -> Icons.Filled.Atm
    Nearby.TRANSPORT -> Icons.Filled.DirectionsBus
    else -> Icons.Filled.LocalPolice
}

private fun distanceText(d: Double) = if (d < 1000) "${d.toInt()} m" else Geo.format(d / 1000)

/** One short row: name, distance, what the map says about diet, open now, and the user's own stars. Tap for details. */
@Composable
private fun PlaceRow(p: com.travelmate.app.data.Place, d: Double, from: String?, note: com.travelmate.app.nearby.PlaceNote?, onClick: () -> Unit) {
    val info = remember(p.extra) { Nearby.info(p.extra) }
    val open = remember(info.openingHours) { Nearby.openNow(info.openingHours, java.time.LocalDateTime.now()) }
    AppCard(title = p.name) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp)) {
            val line = listOfNotNull(
                if (from != null) "${distanceText(d)} · ${Nearby.walkMinutes(d)} min walk" else null,
                info.cuisine.takeIf { it.isNotBlank() && p.category == Nearby.FOOD },
                info.veg.takeIf { p.category == Nearby.FOOD && it.marked }?.label,
                when (open) { true -> "Open now (by phone clock)"; false -> "Closed now (by phone clock)"; null -> null },
                if (p.category == Nearby.ATM) (if (info.kind == "bank") "bank" else "cash machine") else null,
                if (p.category == Nearby.HOSPITAL && info.kind == "emergency") "emergency" else null,
            ).joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall)
            if (p.category == Nearby.FOOD && info.veg == Nearby.Veg.UNKNOWN) Text(Nearby.Veg.UNKNOWN.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (info.veg == Nearby.Veg.NO) Text(Nearby.Veg.NO.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (note != null) Text(listOfNotNull(if (note.stars > 0) "My rating " + com.travelmate.app.nearby.PlaceNotes.stars(note.stars) else null, note.note.takeIf { it.isNotBlank() }?.let { "“${it.take(60)}${if (it.length > 60) "…" else ""}”" }).joinToString("  "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Text("Details, call, website, reviews", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The details of one place: everything free that OpenStreetMap says, buttons, and the user's own private stars and note. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PlaceSheet(
    p: com.travelmate.app.data.Place, distance: Double?, refName: String, note: com.travelmate.app.nearby.PlaceNote?, alreadyPinned: Boolean,
    onClose: () -> Unit, onDirections: () -> Unit, onSaveNote: (Int, String) -> Unit, onSavePin: () -> Unit, onMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = remember(p.extra) { Nearby.info(p.extra) }
    val open = Nearby.openNow(info.openingHours, java.time.LocalDateTime.now())
    var stars by remember(p.id) { mutableStateOf(note?.stars ?: 0) }
    var text by remember(p.id) { mutableStateOf(note?.note ?: "") }
    var saved by remember(p.id) { mutableStateOf(false) }
    var pinned by remember(p.id) { mutableStateOf(alreadyPinned) }
    var wikiText by remember(p.id) { mutableStateOf<String?>(null) }
    var wikiBusy by remember(p.id) { mutableStateOf(false) }
    var wikiMsg by remember(p.id) { mutableStateOf("") }
    var fail by remember(p.id) { mutableStateOf("") }
    fun open(url: String, missing: String) { fail = Launch.start(ctx, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)), missing) ?: "" }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(p.name, style = MaterialTheme.typography.titleLarge)
            Text(Nearby.describe(p.name, p.category, info), style = MaterialTheme.typography.bodyMedium)
            if (distance != null) Text("${distanceText(distance)} from $refName, about ${Nearby.walkMinutes(distance)} min on foot", style = MaterialTheme.typography.bodyMedium)
            if (p.category == Nearby.FOOD) Text(info.veg.label, style = MaterialTheme.typography.bodyMedium)
            if (info.openingHours.isNotBlank()) Text("Opening hours: ${info.openingHours}" + when (open) { true -> "\nOpen now by your phone's clock."; false -> "\nClosed now by your phone's clock."; null -> "\nCould not work out if it is open now." }, style = MaterialTheme.typography.bodyMedium)
            else Text("Opening hours: not on the map.", style = MaterialTheme.typography.bodyMedium)
            if (info.address.isNotBlank()) Text("Address: ${info.address}", style = MaterialTheme.typography.bodyMedium)
            if (info.phone.isNotBlank()) Text("Phone: ${info.phone}", style = MaterialTheme.typography.bodyMedium)
            if (info.website.isNotBlank()) Text("Website: ${info.website}", style = MaterialTheme.typography.bodyMedium)
            Text("Facts come from OpenStreetMap, written by volunteers, so they can be out of date or missing.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            val ref = Nearby.wikipediaRef(info.wikipedia)
            if (ref != null) {
                if (wikiText != null) Text(wikiText!!, style = MaterialTheme.typography.bodyMedium)
                else androidx.compose.material3.TextButton(enabled = !wikiBusy, onClick = {
                    wikiBusy = true; wikiMsg = ""
                    scope.launch {
                        try { wikiText = com.travelmate.app.nearby.Wiki.fetchSummary(ref.first, ref.second); if (wikiText == null) wikiMsg = "No Wikipedia text found." }
                        catch (e: NearbyException) { wikiMsg = e.message ?: "Could not load." }
                        wikiBusy = false
                    }
                }) { Text(if (wikiBusy) "Loading…" else "Read the Wikipedia summary") }
                if (wikiMsg.isNotEmpty()) Text(wikiMsg, style = MaterialTheme.typography.bodySmall)
                if (wikiText != null) Text("Source: Wikipedia (CC BY-SA).", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onDirections) { Text("Directions") }
                if (info.phone.isNotBlank()) androidx.compose.material3.OutlinedButton(onClick = { fail = Launch.dial(ctx, info.phone) ?: "" }) { Text("Call") }
                if (info.website.startsWith("http")) androidx.compose.material3.OutlinedButton(onClick = { open(info.website, "No browser is installed.") }) { Text("Website") }
            }
            androidx.compose.material3.OutlinedButton(onClick = { open(Nearby.googleMapsUrl(p.name, p.lat, p.lon), "No browser or maps app is installed.") }) { Text("See reviews on Google Maps") }
            Text("Travel Buddy has no Google reviews of its own and sends nothing to Google. This button opens Google Maps in your browser or Maps app, and only then Google sees the place name and spot.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.material3.OutlinedButton(enabled = !pinned, onClick = { onSavePin(); pinned = true }) { Text(if (pinned) "Saved in My places" else "Save to my places") }
            androidx.compose.material3.TextButton(onClick = { open(com.travelmate.app.nearby.Wiki.transitUrl(p.lat, p.lon), "No app can open public transport directions.") }) { Text("Public transport there") }
            if (fail.isNotEmpty()) Text(fail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

            Text("My rating and note", style = MaterialTheme.typography.titleMedium)
            Text("Only on this phone. Use it to remember how the place was.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                for (n in 1..5) androidx.compose.material3.TextButton(onClick = { stars = if (stars == n) 0 else n; saved = false }) { Text(if (n <= stars) "★" else "☆", style = MaterialTheme.typography.titleLarge) }
            }
            androidx.compose.material3.OutlinedTextField(value = text, onValueChange = { text = it.take(com.travelmate.app.nearby.PlaceNotes.MAX_NOTE); saved = false }, label = { Text("My note") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            Button(onClick = { onSaveNote(stars, text); saved = true }) { Text(if (saved) "Saved" else "Save my note") }
        }
    }
}


/** Where and when the saved list was downloaded, so the app can skip a pointless re-download. */
private class NearbyMeta(ctx: android.content.Context) {
    private val p = ctx.applicationContext.getSharedPreferences("tm_nearby", android.content.Context.MODE_PRIVATE)
    val lat get() = p.getFloat("lat", 0f).toDouble()
    val lon get() = p.getFloat("lon", 0f).toDouble()
    val at get() = p.getLong("at", 0L)
    val radius get() = p.getInt("radius", 0)
    var wiki: String
        get() = p.getString("wiki", "") ?: ""
        set(v) { p.edit().putString("wiki", v).putLong("wiki_at", System.currentTimeMillis()).apply() }
    val wikiAt get() = p.getLong("wiki_at", 0L)
    fun save(lat: Double, lon: Double, radius: Int) { p.edit().putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).putLong("at", System.currentTimeMillis()).putInt("radius", radius).apply() }
}
