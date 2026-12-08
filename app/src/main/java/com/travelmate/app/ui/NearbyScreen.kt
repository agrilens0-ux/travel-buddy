package com.travelmate.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Atm
import androidx.compose.material.icons.filled.Attractions
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DinnerDining
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Place
import com.travelmate.app.logic.Geo
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Nav
import com.travelmate.app.maps.STYLE_URL
import com.travelmate.app.nearby.Nearby
import com.travelmate.app.nearby.NearbyException
import com.travelmate.app.ui.theme.AppCard
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** Lets the Assistant open Nearby on the right category ("find a pharmacy"). */
object NearbyBus {
    var category by androidx.compose.runtime.mutableStateOf<String?>(null)
    /** A saved place to open straight away (from "Around you now" on Home). */
    var openId by androidx.compose.runtime.mutableStateOf<Long?>(null)
}

/** The big one-tap buttons at the top of Nearby, in reading order. */
private val QUICK = listOf(Nearby.FOOD, Nearby.PHARMACY, Nearby.ATM, Nearby.HOSPITAL, Nearby.TOILET, Nearby.TAXI)

private const val NEAR_GPS = "gps"
private const val NEAR_HOTEL = "hotel"
private const val NEAR_AREA = "area:"

/** Useful places near you, your hotel or a saved area. The list is saved on the phone, so it still works with no internet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NearbyScreen(db: AppDb, onOpen: (String, String) -> Unit = { _, _ -> }) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val listPlaces by db.places().all().collectAsState(initial = emptyList())
    val pins by db.pins().all().collectAsState(initial = emptyList())
    val loc = rememberFix(active = true, stopAfterFix = true)
    val fix by loc.fix
    val online by rememberOnline()
    // places saved with an offline map area: used too when the spot is inside such an area
    val areaSets = remember { com.travelmate.app.nearby.AreaPlacesStore(ctx).all() }
    val hotel = pins.firstOrNull { it.home }

    var nearKey by remember { mutableStateOf(NEAR_GPS) }
    var nearMenu by remember { mutableStateOf(false) }
    val hotelPoint = hotel?.let { LatLon(it.lat, it.lon) }
    val areaChoice = if (nearKey.startsWith(NEAR_AREA)) areaSets.firstOrNull { it.name == nearKey.removePrefix(NEAR_AREA) } else null
    // measure from the chosen spot; with the phone's position unknown, from the hotel
    val ref: LatLon? = when {
        areaChoice != null -> LatLon((areaChoice.south + areaChoice.north) / 2, (areaChoice.west + areaChoice.east) / 2)
        nearKey == NEAR_HOTEL && hotelPoint != null -> hotelPoint
        else -> fix?.point ?: hotelPoint
    }
    val refName = when {
        areaChoice != null -> areaChoice.name
        nearKey == NEAR_HOTEL && hotel != null -> hotel.name
        fix != null -> "you"
        else -> hotel?.name ?: ""
    }
    val nearLabel = when {
        areaChoice != null -> areaChoice.name
        nearKey == NEAR_HOTEL && hotel != null -> hotel.name
        fix != null || hotel == null -> "My location"
        else -> hotel.name
    }
    val areaPlaces = remember(ref) { ref?.let { com.travelmate.app.nearby.AreaPlaces.placesAt(areaSets, it.lat, it.lon) }.orEmpty() }
    val places = if (areaPlaces.isEmpty()) listPlaces else Nearby.merge(areaPlaces, listPlaces)

    var category by remember { mutableStateOf(NearbyBus.category?.takeIf { it in Nearby.allKeys && it != Nearby.MORE } ?: Nearby.FOOD) }
    LaunchedEffect(Unit) { NearbyBus.category = null }
    var transportKind by remember { mutableStateOf("") }
    var moreOpen by remember { mutableStateOf(category in Nearby.moreTiles) }
    var allOpen by remember { mutableStateOf(category !in QUICK) }
    var mapView by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf(1000) }
    var failed by remember { mutableStateOf(false) }
    var showCount by remember { mutableStateOf(30) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val meta = remember { NearbyMeta(ctx) }
    var savedAt by remember { mutableStateOf(meta.at) }
    var metaTick by remember { mutableIntStateOf(0) }

    fun byDistance(l: List<Place>) = l.map { it to (ref?.let { r -> Nav.distanceM(r, LatLon(it.lat, it.lon)) } ?: 0.0) }.sortedBy { it.second }
    // "Veg food" is a view of the food places: those the map marks first, then those with nothing marked (shown honestly as unknown)
    val vegView = if (category == Nearby.VEG) Nearby.vegetarianView(places) else null
    val shownAll = if (vegView != null) byDistance(vegView.first) else byDistance(Nearby.select(category, places, transportKind))
    val shown = shownAll.take(showCount)
    val unknownVeg = if (vegView != null) byDistance(vegView.second).take(showCount) else emptyList()
    val notesStore = remember { com.travelmate.app.nearby.PlaceNotesStore(ctx) }
    var notes by remember { mutableStateOf(notesStore.load()) }
    var selected by remember { mutableStateOf<Place?>(null) }
    LaunchedEffect(places) { NearbyBus.openId?.let { id -> places.firstOrNull { it.id == id }?.let { selected = it; NearbyBus.openId = null } } }

    fun isPinned(p: Place) = pins.any { it.name == p.name && Nav.distanceM(LatLon(it.lat, it.lon), LatLon(p.lat, p.lon)) < 30 }
    fun savePin(p: Place) { scope.launch { db.pins().insert(com.travelmate.app.data.Pin(name = p.name, lat = p.lat, lon = p.lon, note = Nearby.describe(p.name, p.category, Nearby.info(p.extra)))); message = "Saved ${p.name} in My places." } }
    fun directions(p: Place) { RouteBus.request = RouteRequest(p.name, p.lat, p.lon); selected = null; onOpen("Trip", "Maps") }
    fun share(p: Place) {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, Nearby.shareText(p.name, p.lat, p.lon))
        Launch.start(ctx, android.content.Intent.createChooser(send, "Share place"), "No app can share text.")?.let { message = it }
    }

    selected?.let { sel ->
        PlaceSheet(sel, ref?.let { Nav.distanceM(it, LatLon(sel.lat, sel.lon)) }, refName, notes[sel.id], isPinned(sel),
            onClose = { selected = null }, onDirections = { directions(sel) },
            onSaveNote = { stars, text -> notes = notesStore.save(sel.id, sel.name, stars, text) },
            onSavePin = { savePin(sel) }, onMessage = { message = it })
    }

    // the base list (food, hospitals...) in one go: a small quick search first, then the distance chosen
    fun update(force: Boolean) {
        val r = ref ?: return
        if (!force && Nearby.isFresh(meta.lat, meta.lon, meta.at, meta.radius, r.lat, r.lon, radius)) {
            message = "Your saved list already covers this spot and is under 6 hours old."; return
        }
        busy = true; message = ""; failed = false
        val moved = meta.at == 0L || Geo.distanceKm(meta.lat, meta.lon, r.lat, r.lon) * 1000.0 > 150.0
        val replace = if (moved) Nearby.labels.keys.toList() + Nearby.moreLabels.keys else Nearby.labels.keys.toList()
        suspend fun store(list: List<Place>) { db.places().deleteCategories(replace); db.places().putAll(list) }
        job = scope.launch {
            message = try {
                val quick = minOf(500, radius)
                var used = quick
                var wideError: String? = null
                // 1) a small, fast search first, so something useful shows quickly
                var found = Nearby.fetch(r.lat, r.lon, quick)
                if (found.isNotEmpty()) {
                    store(found)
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
                            store(all)        // replaced only after a good answer, never wiped by an empty one
                            found = all; used = wide
                            meta.save(r.lat, r.lon, used); savedAt = meta.at
                        }
                    } catch (e: NearbyException) { if (found.isEmpty()) throw e else wideError = e.message }
                }
                val dist = Nearby.radiusText(used)
                failed = wideError != null
                metaTick++
                when {
                    found.isEmpty() -> "No places were found here. Your saved list was kept."
                    wideError != null -> "Found ${found.size} places within $dist (you asked for ${Nearby.radiusText(radius)}). The wider search did not finish: $wideError"
                    else -> "Found ${found.size} places within $dist. Saved for offline use."
                }
            } catch (e: kotlinx.coroutines.CancellationException) { "Cancelled. Your saved list was kept."
            } catch (e: NearbyException) { failed = true; (e.message ?: "Could not update.") + if (places.isNotEmpty()) " Your saved list is still here." else "" }
            busy = false; job = null
        }
    }
    // one extra kind (hotels, attractions...) when its tile is opened and the user asks for it
    fun loadMore(cat: String) {
        val r = ref ?: return
        busy = true; message = ""; failed = false
        job = scope.launch {
            message = try {
                val found = Nearby.fetchMore(cat, r.lat, r.lon, radius)
                db.places().deleteCategories(listOf(cat)); db.places().putAll(found)
                meta.saveMore(cat, r.lat, r.lon, radius); metaTick++
                if (found.isEmpty()) "None of these were found within ${Nearby.radiusText(radius)}." else "Saved ${found.size} within ${Nearby.radiusText(radius)}."
            } catch (e: kotlinx.coroutines.CancellationException) { "Cancelled."
            } catch (e: NearbyException) { failed = true; e.message ?: "Could not update." }
            busy = false; job = null
        }
    }
    val needMore = remember(category, transportKind, ref, radius, metaTick) {
        Nearby.moreNeeded(category).filter { c -> ref == null || !meta.moreFresh(c, ref.lat, ref.lon, radius) }
            .filter { c -> category != Nearby.TRANSPORT || transportKind.isEmpty() || transportKind == "airport" }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { com.travelmate.app.ui.theme.ScreenHeader("Nearby Places", "Find food, transport, services & more", com.travelmate.app.ui.theme.PageIcons.Nearby) }
        // Near: My Location  Change
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Near:", style = MaterialTheme.typography.bodyMedium)
                Text(nearLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).padding(start = 6.dp))
                Box {
                    TextButton(onClick = { nearMenu = true }) { Text("Change") }
                    DropdownMenu(expanded = nearMenu, onDismissRequest = { nearMenu = false }) {
                        DropdownMenuItem(text = { Text("My location") }, onClick = { nearKey = NEAR_GPS; nearMenu = false; showCount = 30 })
                        if (hotel != null) DropdownMenuItem(text = { Text("Hotel: ${hotel.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) }, onClick = { nearKey = NEAR_HOTEL; nearMenu = false; showCount = 30 })
                        areaSets.forEach { a -> DropdownMenuItem(text = { Text("Saved area: ${a.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) }, onClick = { nearKey = NEAR_AREA + a.name; nearMenu = false; showCount = 30 }) }
                    }
                }
            }
        }
        // category grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // the six things a traveller looks for most: big buttons, one tap. The rest of the categories open under "More places".
                QUICK.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { k -> CategoryTile(Nearby.tiles[k] ?: k, categoryIcon(k), category == k, Modifier.weight(1f), big = true) { category = k; transportKind = ""; showCount = 30 } }
                    }
                }
                TextButton(onClick = { allOpen = !allOpen }, modifier = Modifier.fillMaxWidth()) { Text(if (allOpen) "Fewer places" else "More places: hotels, sights, veg food, bars...") }
                if (allOpen) Nearby.tiles.entries.filter { it.key !in QUICK }.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { (k, v) ->
                            val sel = if (k == Nearby.MORE) moreOpen || category in Nearby.moreTiles else category == k
                            CategoryTile(v, categoryIcon(k), sel, Modifier.weight(1f)) {
                                if (k == Nearby.MORE) moreOpen = !moreOpen else { category = k; transportKind = ""; showCount = 30 }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (allOpen && moreOpen) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Nearby.moreTiles.forEach { (k, v) -> CategoryTile(v, categoryIcon(k), category == k, Modifier.weight(1f)) { category = k; transportKind = ""; showCount = 30 } }
                    repeat(3 - Nearby.moreTiles.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        // distance chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Nearby.radii) { m -> FilterChip(selected = radius == m, onClick = { radius = m }, label = { Text(Nearby.radiusText(m)) }) }
            }
        }
        if (category == Nearby.TRANSPORT) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Nearby.transportKinds.entries.toList()) { (k, v) -> FilterChip(selected = transportKind == k, onClick = { transportKind = k; showCount = 30 }, label = { Text(v) }) }
            }
        }
        // list / map switch
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = !mapView, onClick = { mapView = false }, label = { Text("List view") })
                FilterChip(selected = mapView, onClick = { mapView = true }, label = { Text("Map view") })
            }
        }
        // update + status
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(enabled = ref != null && online, onClick = { if (busy) job?.cancel() else update(false) }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) {
                    Text(if (busy) "Updating… tap to cancel" else "Update places around $refName".trim(), maxLines = 2, textAlign = TextAlign.Center)
                }
                if (needMore.isNotEmpty() && ref != null && online && !busy) needMore.forEach { c ->
                    OutlinedButton(onClick = { loadMore(c) }, modifier = Modifier.fillMaxWidth()) { Text("Download ${(Nearby.moreLabels[c] ?: c).lowercase()} within ${Nearby.radiusText(radius)}", maxLines = 2, textAlign = TextAlign.Center) }
                }
                val offlineLabel = when {
                    areaPlaces.isNotEmpty() -> "Works offline: saved area (${areaPlaces.size} places)"
                    places.isNotEmpty() -> "Works offline: saved list (${places.size} places)"
                    else -> null
                }
                val updated = if (savedAt > 0) "Last updated " + java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(savedAt)) else null
                val status = listOfNotNull(updated, offlineLabel).joinToString("  ·  ")
                if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (ref == null) {
                    if (!loc.granted.value) Button(onClick = loc.request) { Text("Allow location") }
                    LocationDeniedNote(loc, "Nearby needs your position, or pin your hotel on the map instead")
                    Text("Waiting for your position, or pin your hotel on the map.", style = MaterialTheme.typography.bodySmall)
                } else if (!online) Text("You are offline. The saved list below is still available.", style = MaterialTheme.typography.bodySmall)
                if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
                if (failed && !busy) {
                    Text("The free places server is busy right now. This is not a problem with your phone. Wait a minute and try again.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    Button(enabled = ref != null && online, onClick = { if (needMore.isNotEmpty() && savedAt > 0) loadMore(needMore.first()) else update(true) }) { Text("Retry") }
                }
                if (savedAt > 0 && !busy && !failed && ref != null && online) TextButton(onClick = { update(true) }) { Text("Refresh anyway") }
            }
        }
        if (category == Nearby.VEG) item {
            Text("Only what OpenStreetMap volunteers have marked. A place with nothing marked may still serve vegetarian food: ask the staff.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (shown.isEmpty() && unknownVeg.isEmpty()) item {
            val empty = if (needMore.isNotEmpty()) "Press the download button above to look for these near $refName."
            else if (places.isEmpty()) if (online) "Tap \"Update places\" above. The list is then saved on your phone and works with no internet." else "Connect to the internet, then tap \"Update places\". The list is then saved and works offline."
            else if (category == Nearby.VEG) "No food place nearby is marked vegetarian or vegan on the map. Try a wider distance."
            else "None in the saved list. Try a wider distance."
            AppCard(title = "Nothing saved") { Text(empty, style = MaterialTheme.typography.bodyMedium) }
        } else if (shown.isEmpty() && category == Nearby.VEG) item {
            AppCard(title = "None marked vegetarian") { Text("No food place nearby is marked vegetarian or vegan. The places below have nothing marked; ask the staff.", style = MaterialTheme.typography.bodyMedium) }
        }
        if (shownAll.isNotEmpty()) item {
            Text("${shownAll.size} found, nearest first" + (if (shownAll.size > shown.size) ". Showing ${shown.size}." else ""), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (mapView) item {
            NearbyMap(ref, shownAll.take(60).map { it.first }) { selected = it }
        } else {
            items(shown, key = { it.first.id }) { (p, d) -> PlaceRow(p, d, ref != null, notes[p.id], isPinned(p), { selected = p }, { directions(p) }, { fix -> message = Launch.dial(ctx, fix) ?: "" }, { savePin(p) }, { share(p) }, { u -> message = Launch.start(ctx, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)), "No browser is installed.") ?: "" }) }
            if (shownAll.size > shown.size) item { OutlinedButton(onClick = { showCount += 30 }) { Text("Show 30 more") } }
            if (unknownVeg.isNotEmpty()) {
                item { Text("Food places with nothing marked about vegetarian food", style = MaterialTheme.typography.titleSmall) }
                items(unknownVeg, key = { "u" + it.first.id }) { (p, d) -> PlaceRow(p, d, ref != null, notes[p.id], isPinned(p), { selected = p }, { directions(p) }, { fix -> message = Launch.dial(ctx, fix) ?: "" }, { savePin(p) }, { share(p) }, { u -> message = Launch.start(ctx, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)), "No browser is installed.") ?: "" }) }
            }
        }
        item { WikiCard(meta, ref, online) }
    }
}

/** Short Wikipedia notes about sights close by, saved on the phone once loaded. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WikiCard(meta: NearbyMeta, ref: LatLon?, online: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var wiki by remember { mutableStateOf(com.travelmate.app.nearby.Wiki.decode(meta.wiki)) }
    var wikiBusy by remember { mutableStateOf(false) }
    var wikiMsg by remember { mutableStateOf("") }
    var wikiOpen by remember { mutableStateOf(false) }
    val sorted = remember(wiki, ref) { ref?.let { r -> com.travelmate.app.nearby.Wiki.sortByDistance(wiki, r.lat, r.lon) } ?: wiki.map { it to 0.0 } }
    AppCard(title = "Worth knowing nearby") {
        Text("Short Wikipedia notes about sights close to you.", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
            if (wiki.isNotEmpty()) TextButton(onClick = { wikiOpen = !wikiOpen }) { Text(if (wikiOpen) "Hide" else "Show ${wiki.size}") }
        }
        if (wikiMsg.isNotEmpty()) Text(wikiMsg, style = MaterialTheme.typography.bodySmall)
        else if (!online) Text(if (wiki.isEmpty()) "You are offline. Tap this while you have internet and the notes are kept for later." else "You are offline. Notes you saved earlier are still here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else if (ref == null) Text("Needs your location, or a place chosen under Near.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (wikiOpen) sorted.take(12).forEach { (w, d) ->
            Column(Modifier.fillMaxWidth().clickable { Launch.start(ctx, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(com.travelmate.app.nearby.Wiki.pageUrl(w))), "No browser is installed.") }.padding(vertical = 4.dp)) {
                Text(w.title + if (ref != null) "  ·  ${distanceText(d)}" else "", style = MaterialTheme.typography.titleSmall)
                Text(w.summary, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (wiki.isNotEmpty()) Text("Source: Wikipedia (CC BY-SA). Tap a note to read the full article.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CategoryTile(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, big: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        onClick = onClick, modifier = modifier.defaultMinSize(minHeight = if (big) 76.dp else 62.dp), shape = shape,
        color = if (selected) cs.primaryContainer else cs.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) cs.primary else cs.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, Modifier.size(if (big) 28.dp else 22.dp), tint = cs.primary)
            Spacer(Modifier.height(2.dp))
            Text(label, fontSize = if (big) 13.sp else 11.sp, lineHeight = if (big) 16.sp else 14.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (selected) cs.onPrimaryContainer else cs.onSurface)
        }
    }
}

private fun categoryIcon(key: String): ImageVector = when (key) {
    Nearby.FOOD -> Icons.Filled.Restaurant
    Nearby.VEG -> Icons.Filled.Eco
    Nearby.INDIAN -> Icons.Filled.DinnerDining
    Nearby.SUPERMARKET -> Icons.Filled.ShoppingCart
    Nearby.HOTEL -> Icons.Filled.Hotel
    Nearby.ATTRACTION -> Icons.Filled.Attractions
    Nearby.ATM -> Icons.Filled.Atm
    Nearby.EXCHANGE -> Icons.Filled.CurrencyExchange
    Nearby.BANK -> Icons.Filled.AccountBalance
    Nearby.HOSPITAL -> Icons.Filled.LocalHospital
    Nearby.PHARMACY -> Icons.Filled.LocalPharmacy
    Nearby.POLICE -> Icons.Filled.LocalPolice
    Nearby.EMERGENCY -> Icons.Filled.Emergency
    Nearby.TRANSPORT -> Icons.Filled.DirectionsBus
    Nearby.SHOPPING -> Icons.Filled.ShoppingBag
    Nearby.NIGHTLIFE, Nearby.CLUB -> Icons.Filled.Celebration
    Nearby.BAR -> Icons.Filled.LocalBar
    Nearby.FIRE -> Icons.Filled.LocalFireDepartment
    Nearby.TOILET -> Icons.Filled.Wc
    Nearby.TAXI -> Icons.Filled.LocalTaxi
    Nearby.MORE -> Icons.Filled.MoreHoriz
    else -> Icons.Filled.LocalPolice
}

private fun distanceText(d: Double) = if (d < 1000) "${d.toInt()} m" else Geo.format(d / 1000)

/** One row: name, distance, only what the map says (open now, cuisine, diet, wheelchair), and the four actions. Tap for details. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceRow(
    p: Place, d: Double, hasRef: Boolean, note: com.travelmate.app.nearby.PlaceNote?, pinned: Boolean,
    onClick: () -> Unit, onDirections: () -> Unit, onCall: (String) -> Unit, onSave: () -> Unit, onShare: () -> Unit, onWebsite: (String) -> Unit,
) {
    val info = remember(p.extra) { Nearby.info(p.extra) }
    val open = remember(info.openingHours) { Nearby.openNow(info.openingHours, java.time.LocalDateTime.now()) }
    AppCard {
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = listOfNotNull(
                if (hasRef) "${distanceText(d)} · ${Nearby.walkMinutes(d)} min walk" else null,
                when (open) { true -> "Open now"; false -> "Closed now"; null -> null },
                info.cuisine.takeIf { it.isNotBlank() && p.category == Nearby.FOOD },
                info.veg.takeIf { (p.category == Nearby.FOOD || p.category == Nearby.BAR) && it.marked }?.label,
                if (info.wheelchair == "yes") "Wheelchair accessible" else if (info.wheelchair == "limited") "Limited wheelchair access" else null,
                if (p.category == Nearby.HOSPITAL && info.kind == "emergency") "Emergency" else null,
                Nearby.moreLabels[p.category]?.takeIf { p.category == Nearby.AIRPORT || p.category == Nearby.FIRE },
                if (p.category == Nearby.TRANSPORT) when (info.kind) { "bus" -> "Bus stop"; "rail" -> "Station"; "taxi" -> "Taxi"; else -> null } else null,
            ).joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (info.veg == Nearby.Veg.NO) Text(Nearby.Veg.NO.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (note != null) Text(listOfNotNull(if (note.stars > 0) "My rating " + com.travelmate.app.nearby.PlaceNotes.stars(note.stars) else null, note.note.takeIf { it.isNotBlank() }?.let { "“${it.take(60)}${if (it.length > 60) "…" else ""}”" }).joinToString("  "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            RowAction(Icons.Filled.Directions, "Directions to ${p.name}", onDirections)
            if (info.phone.isNotBlank()) RowAction(Icons.Filled.Call, "Call ${p.name}") { onCall(info.phone) }
            if (info.website.startsWith("http")) RowAction(Icons.Filled.Public, "Website of ${p.name}") { onWebsite(info.website) }
            RowAction(if (pinned) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, if (pinned) "${p.name} is saved" else "Save ${p.name}") { if (!pinned) onSave() }
            RowAction(Icons.Filled.Share, "Share ${p.name}", onShare)
        }
    }
}

@Composable
private fun RowAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.primary) }
}

private const val NB_SRC = "tm-nearby-src"
private const val NB_LAYER = "tm-nearby-layer"

/** The places as pins on the same map the Maps page uses. Tap a pin to open the place. Needs internet (or a saved map area) for the map picture; the pins show anyway. */
@Composable
private fun NearbyMap(ref: LatLon?, items: List<Place>, onPick: (Place) -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var ready by remember { mutableStateOf(false) }
    val mapView = remember { MapView(ctx) }
    val current by rememberUpdatedState(items)
    val pick by rememberUpdatedState(onPick)
    DisposableEffect(lifecycle) {
        mapView.onCreate(null)
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        mapView.getMapAsync { m ->
            map = m
            m.setStyle(Style.Builder().fromUri(STYLE_URL)) { style ->
                style.addSource(GeoJsonSource(NB_SRC, FeatureCollection.fromFeatures(emptyList<Feature>())))
                style.addLayer(CircleLayer(NB_LAYER, NB_SRC).withProperties(
                    PropertyFactory.circleRadius(Expression.get("r")), PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                    PropertyFactory.circleStrokeWidth(2f), PropertyFactory.circleStrokeColor("#FFFFFF")))
                ready = true
            }
            m.addOnMapClickListener { ll ->
                val hit = m.queryRenderedFeatures(m.projection.toScreenLocation(ll), NB_LAYER).firstOrNull()?.getNumberProperty("pid")?.toLong()
                val place = current.firstOrNull { it.id == hit }
                if (place != null) { pick(place); true } else false
            }
        }
        onDispose { lifecycle.removeObserver(obs); mapView.onPause(); mapView.onStop(); mapView.onDestroy() }
    }
    LaunchedEffect(items, ref, ready) {
        val m = map ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        val feats = items.map { p -> Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).also { it.addNumberProperty("r", 8); it.addStringProperty("color", "#D8B768"); it.addNumberProperty("pid", p.id) } } +
            listOfNotNull(ref?.let { r -> Feature.fromGeometry(Point.fromLngLat(r.lon, r.lat)).also { it.addNumberProperty("r", 9); it.addStringProperty("color", "#1976D2"); it.addNumberProperty("pid", 0) } })
        m.getStyle { style ->
            style.getSourceAs<GeoJsonSource>(NB_SRC)?.setGeoJson(FeatureCollection.fromFeatures(feats))
            val b = LatLngBounds.Builder(); var n = 0
            items.take(25).forEach { b.include(LatLng(it.lat, it.lon)); n++ }
            ref?.let { b.include(LatLng(it.lat, it.lon)); n++ }
            if (n >= 2) runCatching { m.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 80)) }
            else if (n == 1) ref?.let { m.cameraPosition = org.maplibre.android.camera.CameraPosition.Builder().target(LatLng(it.lat, it.lon)).zoom(14.0).build() }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(12.dp)))
        Text("Gold pins are the places, the blue dot is where you are measuring from. Tap a pin for details.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The details of one place: everything free that OpenStreetMap says, buttons, and the user's own private stars and note. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PlaceSheet(
    p: Place, distance: Double?, refName: String, note: com.travelmate.app.nearby.PlaceNote?, alreadyPinned: Boolean,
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
    val online by rememberOnline()
    val net = if (online) "" else " (needs internet)"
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
            if (info.website.isNotBlank()) Text("Website: ${info.website}", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Facts come from OpenStreetMap, written by volunteers, so they can be out of date or missing.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            val ref = Nearby.wikipediaRef(info.wikipedia)
            if (ref != null) {
                if (wikiText != null) Text(wikiText!!, style = MaterialTheme.typography.bodyMedium)
                else TextButton(enabled = !wikiBusy && online, onClick = {
                    wikiBusy = true; wikiMsg = ""
                    scope.launch {
                        try { wikiText = com.travelmate.app.nearby.Wiki.fetchSummary(ref.first, ref.second); if (wikiText == null) wikiMsg = "No Wikipedia text found." }
                        catch (e: NearbyException) { wikiMsg = e.message ?: "Could not load." }
                        wikiBusy = false
                    }
                }) { Text(if (wikiBusy) "Loading…" else "Read the Wikipedia summary$net") }
                if (wikiMsg.isNotEmpty()) Text(wikiMsg, style = MaterialTheme.typography.bodySmall)
                if (wikiText != null) Text("Source: Wikipedia (CC BY-SA).", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = onDirections) { Text("Directions") }
                if (info.phone.isNotBlank()) OutlinedButton(onClick = { fail = Launch.dial(ctx, info.phone) ?: "" }) { Text("Call") }
                if (info.website.startsWith("http")) OutlinedButton(onClick = { open(info.website, "No browser is installed.") }) { Text("Website") }
            }
            OutlinedButton(enabled = online, onClick = { open(Nearby.googleMapsUrl(p.name, p.lat, p.lon), "No browser or maps app is installed.") }) { Text("See reviews on Google Maps$net") }
            Text("Travel Buddy has no Google reviews of its own and sends nothing to Google. This button opens Google Maps in your browser or Maps app, and only then Google sees the place name and spot.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(enabled = !pinned, onClick = { onSavePin(); pinned = true }) { Text(if (pinned) "Saved in My places" else "Save to my places") }
            TextButton(enabled = online, onClick = { open(com.travelmate.app.nearby.Wiki.transitUrl(p.lat, p.lon), "No app can open public transport directions.") }) { Text("Public transport there$net") }
            if (fail.isNotEmpty()) Text(fail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

            Text("My rating and note", style = MaterialTheme.typography.titleMedium)
            Text("Only on this phone. Use it to remember how the place was.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                for (n in 1..5) TextButton(onClick = { stars = if (stars == n) 0 else n; saved = false }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)) { Text(if (n <= stars) "★" else "☆", style = MaterialTheme.typography.titleLarge) }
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
    /** Extra kinds (hotels, attractions...) each remember their own spot, time and distance. */
    fun saveMore(cat: String, lat: Double, lon: Double, radius: Int) { p.edit().putString("x_$cat", "$lat,$lon,${System.currentTimeMillis()},$radius").apply() }
    fun moreFresh(cat: String, lat: Double, lon: Double, radius: Int): Boolean {
        val v = p.getString("x_$cat", null)?.split(',') ?: return false
        if (v.size != 4) return false
        return Nearby.isFresh(v[0].toDoubleOrNull() ?: return false, v[1].toDoubleOrNull() ?: return false, v[2].toLongOrNull() ?: return false, v[3].toIntOrNull() ?: return false, lat, lon, radius)
    }
}
