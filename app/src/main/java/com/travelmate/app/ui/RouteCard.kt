package com.travelmate.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import com.travelmate.app.ui.theme.touchTarget
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.ai.Http
import com.travelmate.app.data.Pin
import com.travelmate.app.logic.Geo
import com.travelmate.app.logic.Guidance
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Route
import com.travelmate.app.logic.RouteLibrary
import com.travelmate.app.logic.Routing
import com.travelmate.app.logic.RoutingException
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A place somebody asked directions to, from any screen (Nearby, a saved place, the Assistant). The Maps page picks it up. */
data class RouteRequest(val name: String, val lat: Double, val lon: Double)

object RouteBus { var request by mutableStateOf<RouteRequest?>(null) }

/** The current route, kept on the phone so it can be followed with no internet. */
object RouteStore {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("tm_route", Context.MODE_PRIVATE)
    fun load(c: Context): Route? = Routing.decode(prefs(c).getString("route", null))
    fun save(c: Context, r: Route?) { prefs(c).edit().apply { if (r == null) remove("route") else putString("route", Routing.encode(r)) }.apply() }
}

/** Routes asked for ahead of time (see [RouteLibrary]): kept on the phone and wiped by "erase all data" (tm_routes). */
object RouteLibraryStore {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("tm_routes", Context.MODE_PRIVATE)
    fun load(c: Context): List<RouteLibrary.Entry> = RouteLibrary.decode(prefs(c).getString("lib", null))
    fun save(c: Context, e: List<RouteLibrary.Entry>) { prefs(c).edit().putString("lib", RouteLibrary.encode(e)).apply() }
}

/**
 * Directions on the Maps page: pick where to go, get a route (once, online), see it on the map, and let the phone's GPS follow you along it
 * with the next turn and the distance to it, optionally spoken. After the route is saved it works with no internet.
 */
@Composable
fun DirectionsCard(pins: List<Pin>, route: Route?, onRoute: (Route?) -> Unit, onFollow: (LatLon) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val online by rememberOnline()
    var dest by remember { mutableStateOf<RouteRequest?>(null) }
    var mode by remember { mutableStateOf(Routing.WALK) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var following by remember { mutableStateOf(com.travelmate.app.track.GuidanceService.running) }          // coming back while the phone is guiding in the background
    var voice by remember { mutableStateOf(true) }
    var showSteps by remember { mutableStateOf(false) }
    var moreDir by remember { mutableStateOf(false) }
    val speak = rememberSpeaker()
    var libNote by remember { mutableStateOf("") }
    var libCount by remember { mutableStateOf(RouteLibraryStore.load(ctx).size) }
    var aheadBusy by remember { mutableStateOf(false) }

    /** True when a route for this trip was saved ahead of time, so it works with no internet. */
    fun hasSaved(to: RouteRequest, m: String): Boolean =
        Where.lastKnown(ctx)?.point?.let { RouteLibrary.find(RouteLibraryStore.load(ctx), it, LatLon(to.lat, to.lon), m) != null } == true

    fun fetch(to: RouteRequest, m: String) {
        val from = Where.lastKnown(ctx)?.point
        if (from == null) { error = "Your position is not known yet. Allow location, then wait a moment outdoors."; return }
        // a route saved ahead of time answers at once, with or without internet
        RouteLibrary.find(RouteLibraryStore.load(ctx), from, LatLon(to.lat, to.lon), m)?.let { saved ->
            RouteStore.save(ctx, saved); onRoute(saved); following = false; error = ""; libNote = "This route was saved ahead of time, so it needs no internet."; return
        }
        if (!online) { error = "No internet right now, and no route to ${to.name} was saved ahead. Use \"Save routes between my places\" when you have signal."; return }
        libNote = ""
        busy = true; error = ""
        scope.launch {
            try {
                val r = withContext(Dispatchers.IO) {
                    val resp = Http.call("GET", Routing.url(m, from, LatLon(to.lat, to.lon)), mapOf("User-Agent" to "TravelMate/0.8 (Android; directions)"), null, 20_000)
                    if (resp.status == 429 || resp.status >= 500) throw RoutingException("The routing service is busy. Try again in a minute.")
                    Routing.parse(resp.body, to.name, m, System.currentTimeMillis())
                }
                RouteStore.save(ctx, r); onRoute(r); following = false
                RouteLibraryStore.save(ctx, RouteLibrary.add(RouteLibraryStore.load(ctx), RouteLibrary.Entry(r, from))); libCount = RouteLibraryStore.load(ctx).size
            } catch (e: RoutingException) { error = e.message ?: "No route found." }
            catch (e: com.travelmate.app.ai.AiException) { error = "No internet right now. A route can only be asked for when you are online; a saved one still works." }
            busy = false
        }
    }

    // a request from another screen starts a route straight away
    val incoming = RouteBus.request
    LaunchedEffect(incoming) {
        val req = incoming ?: return@LaunchedEffect
        RouteBus.request = null
        dest = req
        val here = Where.lastKnown(ctx)?.point
        mode = if (here != null) Routing.defaultMode(Geo.distanceKm(here.lat, here.lon, req.lat, req.lon) * 1000.0) else Routing.WALK
        fetch(req, mode)
    }

    // while following: live position, screen kept on, map follows you
    val live = rememberFix(active = following && route != null)
    val fix by live.fix
    val view = androidx.compose.ui.platform.LocalView.current
    // two guards against draining the battery for nothing: stop when you have stood still for 10 minutes, and watch the charge
    // (a debug build can shorten the 10 minutes through a test setting, so this can be checked without waiting; the shipped app always uses 10)
    val watch = remember {
        val ms = if (com.travelmate.app.BuildConfig.DEBUG) ctx.getSharedPreferences("tm_debug", Context.MODE_PRIVATE).getLong("still_ms", com.travelmate.app.logic.StillWatch.STILL_AFTER_MS) else com.travelmate.app.logic.StillWatch.STILL_AFTER_MS
        com.travelmate.app.logic.StillWatch(stillAfterMs = ms)
    }
    var saving by remember { mutableStateOf(false) }          // battery low: the screen may turn off
    var note by remember { mutableStateOf("") }
    LaunchedEffect(fix, following) { if (following) fix?.let { watch.update(it.point, System.currentTimeMillis()) } }
    LaunchedEffect(following) {
        if (!following) { watch.reset(); saving = false; com.travelmate.app.track.GuidanceService.stop(ctx); return@LaunchedEffect }
        note = ""
        // start the stillness clock from where you are right now (the position from before, if no new one arrives while you stand still)
        watch.reset(); fix?.let { watch.update(it.point, System.currentTimeMillis()) }
        while (true) {
            kotlinx.coroutines.delay(30_000)
            if (watch.isStill(System.currentTimeMillis())) { following = false; note = "Stopped following: you have not moved for 10 minutes. Tap Follow me when you set off again."; break }
            val b = readBattery(ctx)
            when (com.travelmate.app.logic.FollowGuard.battery(b.first, b.second)) {
                com.travelmate.app.logic.FollowGuard.Battery.STOP -> { following = false; note = "Stopped following because the battery is almost empty. Directions are still saved on the phone."; break }
                com.travelmate.app.logic.FollowGuard.Battery.SAVE -> { saving = true }
                com.travelmate.app.logic.FollowGuard.Battery.OK -> { saving = false }
            }
        }
    }
    DisposableEffect(following, saving) { view.keepScreenOn = following && !saving; onDispose { view.keepScreenOn = false } }
    val progress = remember(fix, route, following) { if (following && route != null) fix?.let { Guidance.progress(route, it.point) } else null }
    LaunchedEffect(fix, following) { if (following) fix?.let { onFollow(it.point) } }

    var spokenStep by remember { mutableStateOf(-1) }
    var spokenNear by remember { mutableStateOf(-1) }
    LaunchedEffect(progress?.stepIndex, progress?.toNextM?.let { it < 40 }) {
        val p = progress ?: return@LaunchedEffect
        if (!voice || route == null || com.travelmate.app.track.GuidanceService.running) return@LaunchedEffect          // the background guide is speaking: do not say it twice
        val text = route.steps.getOrNull(p.stepIndex)?.text ?: return@LaunchedEffect
        if (p.arrived) { speak("You have arrived", "en"); return@LaunchedEffect }
        if (p.toNextM < 40 && spokenNear != p.stepIndex) { spokenNear = p.stepIndex; speak(text, "en") }
        else if (spokenStep != p.stepIndex) { spokenStep = p.stepIndex; speak("In ${Routing.distanceText(p.toNextM)}, $text", "en") }
    }

    // nothing to preview yet (no route, no saved place, no destination): show nothing instead of a card that only explains itself
    if (route == null && pins.isEmpty() && dest == null) return
    AppCard(title = "Route preview") {
        if (route == null) {
            if (pins.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pins.sortedByDescending { it.home }, key = { "route-pin${it.id}" }) { p ->
                    FilterChip(selected = dest?.name == p.name, onClick = { dest = RouteRequest(p.name, p.lat, p.lon) }, label = { Text((if (p.home) "★ " else "") + p.name, maxLines = 1) })
                }
            }
            if (pins.isNotEmpty()) {
                OutlinedButton(enabled = !aheadBusy && !busy && online, modifier = Modifier.fillMaxWidth().touchTarget(), onClick = {
                    val hotel = pins.firstOrNull { it.home } ?: pins.firstOrNull { it.kind == "hotel" }
                    val here = Where.lastKnown(ctx)?.point
                    val jobs = RouteLibrary.plan(pins.map { it.name to LatLon(it.lat, it.lon) }, hotel?.let { it.name to LatLon(it.lat, it.lon) }, here)
                    if (jobs.isEmpty()) { libNote = RouteLibrary.doneText(0, 0); return@OutlinedButton }
                    aheadBusy = true; error = ""; libNote = RouteLibrary.progressText(0, jobs.size)
                    scope.launch {
                        var saved = 0
                        for ((i, j) in jobs.withIndex()) {
                            val m = Routing.defaultMode(Geo.distanceKm(j.from.lat, j.from.lon, j.to.lat, j.to.lon) * 1000.0)
                            try {
                                val r = withContext(Dispatchers.IO) {
                                    val resp = Http.call("GET", Routing.url(m, j.from, j.to), mapOf("User-Agent" to "TravelMate/0.8 (Android; directions)"), null, 20_000)
                                    if (resp.status == 429 || resp.status >= 500) throw RoutingException("busy")
                                    Routing.parse(resp.body, j.toName, m, System.currentTimeMillis())
                                }
                                RouteLibraryStore.save(ctx, RouteLibrary.add(RouteLibraryStore.load(ctx), RouteLibrary.Entry(r, j.from))); saved++
                            } catch (e: RoutingException) { if (e.message == "busy") break }
                            catch (e: com.travelmate.app.ai.AiException) { break }
                            libNote = RouteLibrary.progressText(i + 1, jobs.size); libCount = RouteLibraryStore.load(ctx).size
                            kotlinx.coroutines.delay(1_000)          // the free routing service is shared: one request a second
                        }
                        libNote = RouteLibrary.doneText(saved, jobs.size); libCount = RouteLibraryStore.load(ctx).size; aheadBusy = false
                    }
                }) { Icon(Icons.Filled.Directions, null); Text(if (aheadBusy) "  Saving routes…" else "  Save routes between my places (for no signal)") }
                if (libCount > 0) HintText("$libCount saved route${if (libCount == 1) "" else "s"} on this phone. They work with no internet when you set off from near where they start.")
            }
            dest?.let { d ->
                Text("To: ${d.name}", style = MaterialTheme.typography.titleSmall)
                ModeChips(mode) { mode = it }
                val saved = hasSaved(d, mode)
                Button(enabled = !busy && (online || saved), modifier = Modifier.fillMaxWidth().touchTarget(), onClick = { fetch(d, mode) }) {
                    Icon(Icons.Filled.Directions, null); Text(if (busy) "  Finding the route…" else "  Directions")
                }
                if (!online && !saved) Text("Offline: a new route needs internet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (saved) Text("A route to here is saved on the phone, so it works with no internet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                HintText("Distance and time are an estimate. Only your start and end points go to the free OpenStreetMap router.")
            }
        } else {
            Text("To ${route.name}", style = MaterialTheme.typography.titleMedium)
            Text("${Routing.distanceText(route.distanceM)} · about ${Routing.durationText(route.durationS)} ${if (route.mode == Routing.WALK) "on foot" else "by car"} (estimate)", style = MaterialTheme.typography.bodyMedium)
            ModeChips(route.mode) { m ->
                if (m != route.mode && online && !busy) { val end = route.points.last(); fetch(RouteRequest(route.name, end.lat, end.lon), m) }
                else if (m != route.mode) error = "Offline: a route for ${if (m == Routing.WALK) "walking" else "driving"} needs internet."
            }
            val p = progress
            if (following) {
                if (p == null) Text("Waiting for your position…", style = MaterialTheme.typography.bodyMedium)
                else if (p.arrived) Text("You have arrived.", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                else if (p.offRoute) {
                    Text("You are off the route (${Routing.distanceText(p.offRouteM)} away).", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    val end = route.points.last()
                    Button(enabled = !busy && online, onClick = { fetch(RouteRequest(route.name, end.lat, end.lon), route.mode) }) { Text("Get a new route from here") }
                    if (!online) Text("Offline: go back to the line on the map, or ask again when you have signal.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(route.steps.getOrNull(p.stepIndex)?.text ?: "", style = MaterialTheme.typography.headlineSmall)
                    Text("in ${Routing.distanceText(p.toNextM)}  ·  ${Routing.distanceText(p.remainingM)} left", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (!following && route.steps.isNotEmpty()) Text("First: ${route.steps.first().text}", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (following) Button(onClick = { following = false; com.travelmate.app.track.GuidanceService.stop(ctx) }, modifier = Modifier.touchTarget()) { Text("Stop following") }
                else Button(onClick = { if (Where.hasPermission(ctx)) { following = true; spokenStep = -1; spokenNear = -1; if (voice) com.travelmate.app.track.GuidanceService.start(ctx) } else live.request() }, modifier = Modifier.touchTarget()) { Text("Start following me") }
                TextButton(onClick = { RouteStore.save(ctx, null); onRoute(null); following = false; dest = null; com.travelmate.app.track.GuidanceService.stop(ctx) }, modifier = Modifier.touchTarget()) { Text("Clear route") }
            }
            TextButton(onClick = { moreDir = !moreDir }) { Text(if (moreDir) "Hide voice and steps" else "Voice and all steps") }
            if (moreDir) {
                LabeledCheck(voice, { voice = it }, "Speak the directions")
                TextButton(onClick = { showSteps = !showSteps }) { Text(if (showSteps) "Hide steps" else "Show all steps") }
            }
            if (moreDir && showSteps) route.steps.forEachIndexed { i, s ->
                Column(Modifier.fillMaxWidth()) {
                    Text("${i + 1}. ${s.text}", style = MaterialTheme.typography.bodyMedium)
                    if (s.distanceM > 0) Text(Routing.distanceText(s.distanceM), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HintText("Saved on this phone, so it keeps working with no signal. New routes need internet.")
        }
        if (libNote.isNotEmpty()) Text(libNote, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        if (following && saving) Text("Battery is low, so the screen is allowed to turn off. Directions are still spoken.", style = MaterialTheme.typography.bodySmall)
        if (error.isNotEmpty()) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ModeChips(mode: String, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = mode == Routing.WALK, onClick = { onPick(Routing.WALK) }, label = { Text("Walking") }, leadingIcon = { Icon(Icons.Filled.DirectionsWalk, null, Modifier.size(18.dp)) })
        FilterChip(selected = mode == Routing.DRIVE, onClick = { onPick(Routing.DRIVE) }, label = { Text("Driving") }, leadingIcon = { Icon(Icons.Filled.DirectionsCar, null, Modifier.size(18.dp)) })
    }
}

/** The battery level (percent, or null if unknown) and whether the phone is charging. */
private fun readBattery(ctx: Context): Pair<Int?, Boolean> {
    val bat = ctx.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
    val level = bat?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = bat?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = bat?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL
    return (if (level < 0) null else level * 100 / scale.coerceAtLeast(1)) to charging
}
