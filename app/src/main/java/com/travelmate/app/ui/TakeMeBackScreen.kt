package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Crumb
import com.travelmate.app.data.Pin
import com.travelmate.app.logic.BackState
import com.travelmate.app.logic.Geo
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Nav
import com.travelmate.app.logic.SafePlace
import com.travelmate.app.logic.SafePlaces
import com.travelmate.app.logic.Trail
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.launch

/**
 * "Take me back": points you to your hotel, the airport or another safe place with a live compass arrow, the distance and plain
 * spoken-style hints. It needs only GPS and the compass, so it works with no internet and no map. It can also retrace your own steps.
 */
@Composable
fun TakeMeBackScreen(db: AppDb, lang: com.travelmate.app.lang.LangManager, country: String?, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val pins by db.pins().all().collectAsState(initial = emptyList())
    val crumbsDb by db.crumbs().all().collectAsState(initial = emptyList())
    // the on/off switch is remembered on the phone; when it is off, no GPS, compass, breadcrumbs or screen lock run at all
    val backPrefs = remember { ctx.applicationContext.getSharedPreferences("tm_back", Context.MODE_PRIVATE) }
    var st by remember { mutableStateOf(BackState(enabled = backPrefs.getBoolean("enabled", true))) }
    fun setState(n: BackState) { st = n; backPrefs.edit().putBoolean("enabled", n.enabled).apply() }
    val loc = rememberFix(active = st.liveGps)
    val fix by loc.fix
    val granted by loc.granted
    val heading by rememberHeading(active = st.liveGps, around = fix)

    var chosenId by remember { mutableLongStateOf(-1L) }
    val retrace = st.retrace
    val recording = st.recording
    var message by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }

    // keep the screen awake while this is open and on, so the arrow keeps working while you walk
    val view = LocalView.current
    DisposableEffect(st.enabled) { view.keepScreenOn = st.enabled; onDispose { view.keepScreenOn = false } }

    val places = pins.map { SafePlace(it.name, it.kind, LatLon(it.lat, it.lon), it.home) }
    val picked = pins.firstOrNull { it.id == chosenId }?.let { SafePlace(it.name, it.kind, LatLon(it.lat, it.lon), it.home) }
    val here = fix?.point
    val trail = crumbsDb.map { LatLon(it.lat, it.lon) }
    val destination: Pair<String, LatLon>? = when {
        retrace && here != null && trail.isNotEmpty() -> "your trail" to Trail.retraceTarget(trail, here)!!
        picked != null -> picked.name to picked.at
        else -> SafePlaces.choose(places, here)?.let { it.name to it.at }
    }

    // leave breadcrumbs: a new crumb only when you have really moved, and never more than 3,000
    LaunchedEffect(fix, st.mayRecord) {
        val f = fix ?: return@LaunchedEffect
        if (st.mayRecord && Trail.shouldRecord(trail.lastOrNull(), f.point, f.accuracyM)) {
            db.crumbs().insert(Crumb(lat = f.lat, lon = f.lon, timeMillis = System.currentTimeMillis()))
            db.crumbs().trim(Trail.MAX_POINTS)
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Take me back", "GPS only: no internet, map or signal needed", com.travelmate.app.ui.theme.PageIcons.Back)
            com.travelmate.app.ui.theme.HintText("Your position never leaves the phone.")
        }
        // when it is off, say so first; the on/off switch itself is under "More" at the bottom
        if (!st.enabled) item {
            AppCard(title = "Take me back is OFF") {
                Text("Nothing is running: no GPS, no compass, no breadcrumbs, and the screen can turn off as usual. It stays off until you turn it on again.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { setState(st.turnedOn()); message = "" }) { Text("Turn on") }
            }
        }

        // the hotel card: name, both addresses, directions, distance, call, taxi card and the honest offline status. It comes right after the arrow
        // (arrow and distance first, then the map, call and taxi); while the arrow is not showing it comes first
        val hotelItem: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = { item { HotelBackSection(lang, country, pins, if (st.enabled) fix else null, onOpen) } }
        if (!(granted && st.enabled && pins.isNotEmpty())) hotelItem()

        if (!granted && st.enabled) item {
            AppCard(title = "Location needed") {
                Text("To point you the right way, the phone needs to know where you are. This stays on the phone.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = loc.request) { Text("Allow location") }
                LocationDeniedNote(loc, "Take me back needs it to point you the way")
                if (!loc.blocked.value) TextButton(onClick = { message = PermHelp.openAppSettings(ctx) ?: "" }) { Text("If nothing happens, open app settings") }
            }
        }
        if (granted && st.enabled && pins.isEmpty()) item {
            AppCard(title = "Save your hotel first") {
                Text("Save your hotel, the airport or another safe place once, and this button can always bring you back, even with no signal.", style = MaterialTheme.typography.bodyMedium)
                val f = fix
                if (f != null) Button(onClick = { scope.launch { db.pins().insert(Pin(name = "My hotel", lat = f.lat, lon = f.lon, home = true, kind = "hotel")); message = "Saved your current position as your hotel." } }) { Text("I am at my hotel now: save it") }
                TextButton(onClick = { onOpen("Trip", "Maps") }) { Text("Or pick it on the map") }
            }
        }
        if (granted && st.enabled) {
            // destination chips
            if (pins.isNotEmpty()) item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(pins.filter { it.kind != "other" || it.home }.ifEmpty { pins }, key = { it.id }) { p ->
                        FilterChip(selected = !retrace && destination?.first == p.name, onClick = { chosenId = p.id; st = st.copy(retrace = false) },
                            label = { Text((if (p.home) "★ " else "") + SafePlaces.kindLabel(p.kind) + ": " + p.name) })
                    }
                }
            }

            item {
                val dest = destination
                AppCard(title = if (dest == null) "Where to?" else "Heading to ${dest.first}") {
                    if (dest == null) Text("Choose a place above.", style = MaterialTheme.typography.bodyMedium)
                    else if (here == null) {
                        Text(if (Where.gpsEnabled(ctx)) "Looking for your position… Go outside or near a window; indoors it can take a few minutes." else "Location is switched off on this phone, so there is no position yet.", style = MaterialTheme.typography.bodyMedium)
                        if (!Where.gpsEnabled(ctx)) TextButton(onClick = { message = Launch.start(ctx, Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS), "Open the phone's Settings and turn Location on.") ?: "" }) { Text("Turn location on") }
                    }
                    else {
                        val bearing = Nav.bearing(here, dest.second)
                        val turn = heading?.let { Nav.turnAngle(it.toDouble(), bearing) }
                        val meters = Nav.distanceM(here, dest.second)
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            val arrow = MaterialTheme.colorScheme.primary; val ring = MaterialTheme.colorScheme.outline
                            Canvas(Modifier.size(180.dp).rotate((turn ?: bearing).toFloat())) {
                                drawCircle(ring, radius = size.minDimension / 2 - 4f, style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
                                val c = Offset(size.width / 2, size.height / 2); val r = size.minDimension / 2 - 24f
                                drawPath(Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r * 0.42f, c.y + r * 0.55f); lineTo(c.x, c.y + r * 0.28f); lineTo(c.x - r * 0.42f, c.y + r * 0.55f); close() }, arrow)
                            }
                        }
                        Text(if (meters < 1000) "${meters.toInt()} m" else Geo.format(meters / 1000), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.fillMaxWidth())
                        Text(
                            if (meters < 20) "You have arrived." else if (turn != null) "${Nav.hint(turn)}. ${Nav.cardinal(bearing)} (${bearing.toInt()}°)"
                            else "The compass is not available on this phone. The arrow shows the direction on a map with north at the top: ${Nav.cardinal(bearing)}.",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text("In a straight line. Roads may differ, so take care and follow the actual streets.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val acc = fix?.accuracyM; val ageMin = fix?.let { (System.currentTimeMillis() - it.timeMillis) / 60_000L } ?: 0L
                        if (acc != null && acc > 100f) Text("The position is rough (about ${acc.toInt()} m). The arrow and distance may be off.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        if (ageMin >= 10) Text("This position is $ageMin minutes old, so it may not be where you are now.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        FilledTonalButton(onClick = { message = Directions.open(ctx, dest.second, dest.first) ?: "" }) { Icon(Icons.Filled.Navigation, null); Text("  Turn-by-turn in my maps app") }
                        TextButton(onClick = { message = Directions.getOfflineApp(ctx) ?: "" }) { Text("Get Organic Maps (free offline navigation)") }
                    }
                }
            }

            if (pins.isNotEmpty()) hotelItem()

            item {
                androidx.compose.material3.OutlinedButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth().touchTarget()) {
                    Text(if (more) "Hide more" else "More: steps I walked, where I am, turn off")
                }
            }
            if (more) item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Take me back is ON. It only runs while this screen is open.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    androidx.compose.material3.OutlinedButton(onClick = { setState(st.turnedOff()); message = "Turned off. The GPS, compass and breadcrumbs are stopped." }) { Text("Turn off") }
                }
            }
            // breadcrumb trail
            if (more) item {
                AppCard(title = "Steps I walked") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Leave breadcrumbs while I walk", style = MaterialTheme.typography.titleSmall)
                            Text("Records points only while this screen is open and only when you have moved. Stays on the phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(recording, { st = st.copy(recording = it) })
                    }
                    Text(if (trail.isEmpty()) "No trail yet." else "${trail.size} points, about ${Geo.format(Trail.length(trail) / 1000)} walked.", style = MaterialTheme.typography.bodyMedium)
                    if (trail.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = retrace, onClick = { st = st.copy(retrace = !st.retrace) }, label = { Text("Retrace my steps") })
                        TextButton(onClick = { scope.launch { db.crumbs().deleteAll() }; st = st.copy(retrace = false) }) { Text("Clear trail") }
                        TextButton(onClick = {
                            val home = pins.firstOrNull { it.home }
                            val gpx = com.travelmate.app.logic.Gpx.build(crumbsDb, "Travel Buddy walk", home?.let { it.name to LatLon(it.lat, it.lon) })
                            message = if (gpx == null) "No trail to export." else ShareFile.text(ctx, "travelmate-walk.gpx", "application/gpx+xml", gpx, "Travel Buddy walk") ?: ""
                        }) { Text("Export GPX") }
                    }
                }
            }

            // where am I
            if (more) item {
                AppCard(title = "Where I am") {
                    val f = fix
                    if (f == null) Text("No position yet.", style = MaterialTheme.typography.bodyMedium)
                    else {
                        Text(Nav.decimal(f.point), style = MaterialTheme.typography.titleMedium)
                        Text(Nav.dms(f.point), style = MaterialTheme.typography.bodyMedium)
                        val ageMin = ((System.currentTimeMillis() - f.timeMillis) / 60_000L).coerceAtLeast(0)
                        Text("Accurate to about ${f.accuracyM?.toInt() ?: "?"} m · ${if (ageMin < 1) "just now" else if (ageMin < 120) "$ageMin min ago (last known)" else "${ageMin / 60} h ago (last known)"}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { clip.setText(AnnotatedString(Nav.decimal(f.point))); message = "Coordinates copied." }) { Icon(Icons.Filled.ContentCopy, null); Text("  Copy") }
                            TextButton(onClick = {
                                message = Launch.start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Nav.shareText("My location", f.point)), "Share my location"), "No app is available to share with. Use Copy instead.") ?: ""
                            }) { Icon(Icons.Filled.Share, null); Text("  Share") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { scope.launch { db.pins().insert(Pin(name = "My car", lat = f.lat, lon = f.lon, kind = "parking")); message = "Saved \"My car\" here. Find it later in the list above." } }) { Text("Save my car here") }
                            FilledTonalButton(onClick = { scope.launch { db.pins().insert(Pin(name = "Safe place", lat = f.lat, lon = f.lon, kind = "safe")); message = "Saved this spot as a safe place." } }) { Text("Save as safe place") }
                        }
                    }
                }
            }
        }
        if (message.isNotEmpty()) item { Text(message, style = MaterialTheme.typography.bodySmall) }
        // the taxi card now lives in the hotel section above (same saved hotel, full screen)
    }
}
