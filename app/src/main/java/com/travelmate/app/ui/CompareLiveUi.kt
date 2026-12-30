package com.travelmate.app.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.travelmate.app.compare.LiveSettings
import com.travelmate.app.compare.LiveSource
import com.travelmate.app.compare.LiveSources
import com.travelmate.app.compare.LiveState
import com.travelmate.app.compare.Phase
import com.travelmate.app.compare.SearchManager
import com.travelmate.app.compare.SiteState
import com.travelmate.app.compare.SiteStatus
import com.travelmate.app.compare.UnlockSites
import com.travelmate.app.compare.UnlockStore
import com.travelmate.app.compare.parsers.FlightMerged
import com.travelmate.app.compare.parsers.HotelMerged
import com.travelmate.app.compare.parsers.Merge
import com.travelmate.app.data.CompareStore
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareLink
import com.travelmate.app.logic.compare.CompareLinks
import com.travelmate.app.logic.compare.CompareQuery
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

private val GoldInk = Color(0xFF1A1405)
private const val PAGE = 12

/** Layer 2 of the Flights and hotels page: read prices from a few websites inside the app, on this phone. Plugged in through CompareLiveSlot. */
@Composable
fun CompareLiveCard(q: CompareQuery) {
    val ctx = LocalContext.current
    val mgr = remember { SearchManager.ensure(ctx) }
    val state by mgr.state.collectAsState()
    var consent by remember { mutableStateOf(false) }
    var sources by remember { mutableStateOf(false) }
    var unlocking by remember { mutableStateOf<String?>(null) }          // id of the site whose visible unlock browser is open
    var refused by remember { mutableStateOf<String?>(null) }
    val today = remember { LocalDate.now() }
    val data by produceState<com.travelmate.app.logic.compare.CompareData?>(null) { value = withContext(Dispatchers.IO) { runCatching { CompareStore.data(ctx) }.getOrNull() } }
    val siteLinks by produceState<List<CompareLink>>(emptyList(), q) {
        value = withContext(Dispatchers.IO) { runCatching { CompareLinks.buildLinks(q.kind, q, CompareStore.sites(ctx)[q.kind].orEmpty(), today) }.getOrDefault(emptyList()) }
    }
    val planIds = remember(q, sources) { mgr.plan(q).first.map { it.id } }
    val sameSearch = state.key.isNotEmpty() && state.key == LiveSources.cacheKey(q, planIds)
    val runningOther = state.running && !sameSearch

    fun startNow(force: Boolean) {
        refused = null
        when (val r = mgr.start(ctx, q, decoy = false, force = force, cities = data)) {
            is SearchManager.Start.Refused -> refused = r.reason
            else -> {}
        }
    }
    // Android 13+: ask once for permission to show the "Comparing prices" notification before the first search. The search runs either way.
    var pendingForce by remember { mutableStateOf<Boolean?>(null) }
    val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        val f = pendingForce; pendingForce = null
        if (f != null) startNow(f)
    }
    fun go(force: Boolean) {
        val prefs = ctx.getSharedPreferences("tm_compare", Context.MODE_PRIVATE)
        val needAsk = android.os.Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked_notif", false) &&
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        if (needAsk) {
            prefs.edit().putBoolean("asked_notif", true).apply()
            pendingForce = force
            notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else startNow(force)
    }

    // The app starts the check by itself as soon as the search is filled in (never disturbs a search that is already running).
    var autoTried by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(q, data, planIds) {
        if (data == null || state.running || sameSearch || autoTried) return@LaunchedEffect
        kotlinx.coroutines.delay(900)
        autoTried = true
        if (!mgr.settings.consented()) consent = true else go(force = false)
    }
    if (runningOther) {
        Text("A search for ${state.query?.summary().orEmpty()} is still running.", style = MaterialTheme.typography.bodyMedium)
        GoldPill("Show it", onClick = { CompareHolder.get(false).set(state.query!!) })
    } else if (state.running) {
        RunningBlock(state, onCancel = { mgr.cancel() })
    } else if (!sameSearch) {
        if (state.query != null && state.hasResults) HintText("Your last results were for ${state.query!!.summary()}.")
        GoldPill("Check prices now", onClick = { if (!mgr.settings.consented()) consent = true else go(force = false) })
    }
    refused?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
    if (!sameSearch || state.running) TextButton(onClick = { sources = true }, modifier = Modifier.touchTarget()) { Text("Sites and Wi-Fi") }

    if (sameSearch && !state.running) {
        ResultBlock(state, q, siteLinks, onAgain = { if (!mgr.settings.consented()) consent = true else go(force = true) }, onSources = { sources = true }, onUnlock = { unlocking = it })
    } else if (sameSearch && state.running) {
        SitesBlock(state, q, siteLinks, onUnlock = { unlocking = it })
        if (state.hasResults) { BestLine(state); ResultList(state, q, siteLinks) }
    }

    if (consent) ConsentDialog(mgr.settings, onDismiss = { consent = false }) { consent = false; go(force = false) }
    if (sources) SourcesDialog(mgr, q, siteLinks, onClose = { sources = false }, onUnlock = { sources = false; unlocking = it })
    unlocking?.let { UnlockHost(it, q, siteLinks, data) { unlocking = null } }
}

@Composable
private fun GoldPill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clip(RoundedCornerShape(28.dp)).background(Brush.horizontalGradient(Brand.GoldGradient)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.L, vertical = Space.M),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = GoldInk, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
}

@Composable
private fun ConsentDialog(settings: LiveSettings, onDismiss: () -> Unit, onAccept: () -> Unit) {
    var mobile by remember { mutableStateOf(settings.mobileDataAllowed()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Compare prices here") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.S), modifier = Modifier.verticalScroll(rememberScrollState())) {
            Text("The app opens these websites inside the app on this phone and reads the prices you would see. Nothing is sent to us.")
            Text("Some sites may refuse; then open their link.")
            Text("Uses about 15 to 30 MB: Wi-Fi recommended.")
            Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically) {
                Text("Use mobile data", Modifier.weight(1f))
                Switch(mobile, { mobile = it })
            }
            HintText(if (mobile) "Mobile data is allowed." else "Wi-Fi only (default). A search waits for Wi-Fi.")
        }
    }, confirmButton = {
        TextButton(onClick = { settings.setMobileDataAllowed(mobile); settings.setConsented(true); onAccept() }, modifier = Modifier.touchTarget()) { Text("OK, compare") }
    }, dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.touchTarget()) { Text("Not now") } })
}

@Composable
private fun RunningBlock(s: LiveState, onCancel: () -> Unit) {
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    Text("Reading prices, ${s.finishedCount} of ${s.total} sites, ${((now - s.startedAtMs) / 1000).coerceAtLeast(0)} s", style = MaterialTheme.typography.titleSmall)
    LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
    HintText("You can leave this page: the search keeps going.")
    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Cancel") }
}

@Composable
private fun BestLine(s: LiveState) {
    val f = s.flights.minByOrNull { it.priceNum }
    val h = s.hotels.minByOrNull { it.priceNum }
    val line = when { f != null -> "Cheapest found: ${inr(f.priceNum)} (${f.airline})"; h != null -> "Cheapest found: ${inr(h.priceNum)} per night (${h.name})"; else -> null }
    if (line != null) AppCard(accent = MaterialTheme.colorScheme.primaryContainer) { Text(line, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
}

private fun linkFor(links: List<CompareLink>, site: String): CompareLink? =
    links.firstOrNull { it.name == site } ?: links.firstOrNull { site.startsWith(it.name) || it.name.startsWith(site) }

@Composable
private fun SitesBlock(s: LiveState, q: CompareQuery, links: List<CompareLink>, onUnlock: (String) -> Unit) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
        s.sites.forEach { site ->
            Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                val (glyph, col) = when (site.status) { SiteStatus.OK -> "✓" to Color(0xFF4CAF50); SiteStatus.RUNNING -> "…" to BrandNow.gold; SiteStatus.QUEUED -> "·" to Color(0xFF8A8A8A); SiteStatus.BLOCKED, SiteStatus.FAILED -> "✗" to Color(0xFFE5484D); else -> "–" to Color(0xFFB0893A) }
                Text(glyph, color = col, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.defaultMinSize(minWidth = 20.dp))
                Column(Modifier.weight(1f)) {
                    Text(site.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(statusText(site), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val showLink = site.status in setOf(SiteStatus.BLOCKED, SiteStatus.PAUSED, SiteStatus.EMPTY, SiteStatus.FAILED, SiteStatus.STOPPED)
                val l = if (showLink) linkFor(links, site.linkName) else null
                // a site a person can unlock once (robot check): "Unlock" opens the visible browser; the app reads it by itself afterwards
                val unlockable = UnlockSites.byId(site.id) != null && site.status in setOf(SiteStatus.BLOCKED, SiteStatus.PAUSED, SiteStatus.EMPTY, SiteStatus.FAILED)
                if (unlockable) androidx.compose.material3.Button(onClick = { onUnlock(site.id) }, modifier = Modifier.touchTarget()) { Text(if (UnlockStore.get(ctx).needsUnlockAgain(site.id)) "Unlock again" else "Unlock") }
                if (l != null) OutlinedButton(onClick = { openCompareLink(ctx, l.url) }, modifier = Modifier.touchTarget()) { Text("Open link") }
            }
        }
        if (s.sites.any { UnlockSites.byId(it.id) != null && it.status == SiteStatus.BLOCKED && !UnlockStore.get(ctx).hasPass(it.id) })
            HintText("A site shows a robot check? Tap Unlock, pass the check yourself once, tap Done. The app then reads that site by itself.")
    }
}

internal fun statusText(site: SiteState): String = when (site.status) {
    SiteStatus.QUEUED -> "waiting"
    SiteStatus.RUNNING -> "reading..." + if (site.note.isNotBlank()) " (${site.note})" else ""
    SiteStatus.OK -> "ok, ${site.rows} ${if (site.rows == 1) "row" else "rows"}" + if (site.note.isNotBlank()) " (${site.note})" else ""
    SiteStatus.EMPTY -> "no prices: ${site.note.ifBlank { "nothing read" }}"
    SiteStatus.BLOCKED -> "blocked: ${site.note.ifBlank { "open the link instead" }}"
    SiteStatus.SKIPPED -> "skipped (${site.note})"
    SiteStatus.PAUSED -> "paused: ${site.note}"
    SiteStatus.FAILED -> "failed: ${site.note}"
    SiteStatus.STOPPED -> "stopped: ${site.note}"
}

private fun timeText(ms: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ms))

private fun ageText(ms: Long): String {
    val m = ((System.currentTimeMillis() - ms) / 60_000).coerceAtLeast(0)
    return if (m < 1) "a moment ago" else if (m == 1L) "1 minute ago" else "$m minutes ago"
}

@Composable
private fun ResultBlock(s: LiveState, q: CompareQuery, links: List<CompareLink>, onAgain: () -> Unit, onSources: () -> Unit, onUnlock: (String) -> Unit) {
    if (s.hasResults || s.sites.isNotEmpty()) {
        val stamp = if (s.readAtMs > 0) "Prices read at ${timeText(s.readAtMs)} (${ageText(s.readAtMs)})${if (s.fromCache) ", saved from the last search" else ""}" else "No prices could be read."
        Text(stamp, style = MaterialTheme.typography.titleSmall)
        HintText("Prices may differ at checkout.")
        if (s.cancelled) HintText("The search was cancelled. What was read before is shown.")
    }
    if (s.incomplete) {
        AppCard(accent = MaterialTheme.colorScheme.primaryContainer) {
            Text("Incomplete results: only ${s.answered} ${if (s.answered == 1) "site" else "sites"} answered. Some sites refused or showed nothing, so other prices may exist. Use the links below to check.", style = MaterialTheme.typography.bodyMedium)
        }
    }
    SitesBlock(s, q, links, onUnlock)
    if (s.hasResults) BestLine(s)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        OutlinedButton(onClick = onAgain, modifier = Modifier.weight(1f).touchTarget()) { Text("Check again") }
        TextButton(onClick = onSources, modifier = Modifier.touchTarget()) { Text("Sites and Wi-Fi") }
    }
    if (!s.hasResults && s.phase == Phase.DONE) Text("No prices could be read this time. Open the sites below with your search filled in.", style = MaterialTheme.typography.bodyMedium)
    if (s.hasResults) ResultList(s, q, links)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultList(s: LiveState, q: CompareQuery, links: List<CompareLink>) {
    var shown by rememberSaveable(s.key) { mutableIntStateOf(PAGE) }
    if (q.kind == CompareKind.FLIGHTS) {
        var sort by rememberSaveable { mutableStateOf(Merge.FlightSort.CHEAPEST.name) }
        var nonStop by rememberSaveable { mutableStateOf(false) }
        var noSelf by rememberSaveable { mutableStateOf(false) }
        var band by rememberSaveable { mutableStateOf("") }
        var airline by rememberSaveable { mutableStateOf("") }
        val all = s.flights
        val rows = remember(all, sort, nonStop, noSelf, band, airline) {
            Merge.sortFlights(Merge.filterFlights(all, Merge.FlightFilter(nonStop, noSelf, Merge.Band.values().firstOrNull { it.name == band }, airline)), Merge.FlightSort.valueOf(sort))
        }
        Text(LiveSources.flightNote(q), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            listOf(Merge.FlightSort.CHEAPEST to "Cheapest", Merge.FlightSort.FASTEST to "Fastest", Merge.FlightSort.BEST to "Best mix").forEach { (v, l) ->
                FilterChip(sort == v.name, { sort = v.name }, { Text(l) }, modifier = Modifier.touchTarget())
            }
            FilterChip(nonStop, { nonStop = !nonStop }, { Text("Non-stop") }, modifier = Modifier.touchTarget())
            FilterChip(noSelf, { noSelf = !noSelf }, { Text("Hide separate tickets") }, modifier = Modifier.touchTarget())
            Merge.Band.values().forEach { b -> FilterChip(band == b.name, { band = if (band == b.name) "" else b.name }, { Text(b.label) }, modifier = Modifier.touchTarget()) }
            all.map { it.airline }.distinct().take(8).forEach { a -> FilterChip(airline == a, { airline = if (airline == a) "" else a }, { Text(a) }, modifier = Modifier.touchTarget()) }
        }
        if (rows.isEmpty()) Text("No flight matches these filters.", style = MaterialTheme.typography.bodyMedium)
        rows.take(shown).forEach { FlightCard(it, links) }
        if (rows.size > shown) OutlinedButton(onClick = { shown += PAGE }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Show more (${rows.size - shown} more)") }
    } else {
        var sort by rememberSaveable { mutableStateOf(Merge.HotelSort.CHEAPEST.name) }
        var only by rememberSaveable { mutableStateOf(false) }
        var two by rememberSaveable { mutableStateOf(false) }
        var stars by rememberSaveable { mutableIntStateOf(0) }
        val all = s.hotels
        val rows = remember(all, sort, only, two, stars) { Merge.sortHotels(Merge.filterHotels(all, Merge.HotelFilter(only, stars, two)), Merge.HotelSort.valueOf(sort)) }
        HintText("Prices are per night for the room, taxes included where the site shows them.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            FilterChip(sort == Merge.HotelSort.CHEAPEST.name, { sort = Merge.HotelSort.CHEAPEST.name }, { Text("Cheapest") }, modifier = Modifier.touchTarget())
            FilterChip(sort == Merge.HotelSort.TOP_RATED.name, { sort = Merge.HotelSort.TOP_RATED.name }, { Text("Top rated") }, modifier = Modifier.touchTarget())
            FilterChip(only, { only = !only }, { Text("Hotels only") }, modifier = Modifier.touchTarget())
            FilterChip(two, { two = !two }, { Text("Found on 2+ sites") }, modifier = Modifier.touchTarget())
            if (all.any { it.stars > 0 }) listOf(3, 4, 5).forEach { n -> FilterChip(stars == n, { stars = if (stars == n) 0 else n }, { Text("$n+ stars") }, modifier = Modifier.touchTarget()) }
        }
        if (rows.isEmpty()) Text("No stay matches these filters.", style = MaterialTheme.typography.bodyMedium)
        rows.take(shown).forEach { HotelCard(it, links) }
        if (rows.size > shown) OutlinedButton(onClick = { shown += PAGE }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Show more (${rows.size - shown} more)") }
    }
}

private fun inr(n: Int) = com.travelmate.app.compare.parsers.Txt.rupees(n)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenButtons(sites: List<String>, links: List<CompareLink>) {
    val ctx = LocalContext.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
        sites.distinct().forEach { name ->
            val l = linkFor(links, name)
            if (l != null) OutlinedButton(onClick = { openCompareLink(ctx, l.url) }, modifier = Modifier.touchTarget()) { Text("Open $name", maxLines = 1) }
        }
    }
}

@Composable
private fun FlightCard(f: FlightMerged, links: List<CompareLink>) {
    Column(Modifier.fillMaxWidth().border(BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.25f)), RoundedCornerShape(16.dp)).padding(Space.M), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(f.airline, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(inr(f.priceNum), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        val times = listOf(f.depart, f.arrive).filter { it.isNotBlank() }.joinToString(" to ")
        val line = listOf(times, f.duration, f.stops).filter { it.isNotBlank() }.joinToString(", ")
        Text(line.ifBlank { "times not shown by the site" }, style = MaterialTheme.typography.bodyMedium)
        Text("Cheapest on: " + f.sites.take(4).joinToString(", ") { "${it.site} ${inr(it.priceNum)}" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (f.selfTransfer) Text("Several airlines on one trip: usually separate tickets.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        if (f.check.level == "low") Text(f.check.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        OpenButtons(f.sites.map { it.site }, links)
    }
}

@Composable
private fun HotelCard(h: HotelMerged, links: List<CompareLink>) {
    Column(Modifier.fillMaxWidth().border(BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.25f)), RoundedCornerShape(16.dp)).padding(Space.M), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(h.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val sub = listOf(h.area, if (h.type == "home") "Home, not a hotel" else "", if (h.rating.isNotBlank()) "Rating ${h.rating} of 10" else "", if (h.stars > 0) "${h.stars} stars" else "").filter { it.isNotBlank() }.joinToString(" - ")
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(inr(h.priceNum), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("per night", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("On: " + h.sites.joinToString(", ") { "${it.site} ${inr(it.priceNum)}" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (h.pricesDiffer) Text("Prices differ a lot between sites: check the room type.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        OpenButtons(h.sites.map { it.site }, links)
    }
}

@Composable
private fun SourcesDialog(mgr: SearchManager, q: CompareQuery, links: List<CompareLink>, onClose: () -> Unit, onUnlock: (String) -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var mobile by remember { mutableStateOf(mgr.settings.mobileDataAllowed()) }
    var notify by remember { mutableStateOf(mgr.settings.notifyWhenDone()) }
    AlertDialog(onDismissRequest = onClose, title = { Text("Sources") }, text = {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Use mobile data"); HintText(if (mobile) "Allowed. A search uses about 15 to 30 MB." else "Off: searches wait for Wi-Fi.") }
                Switch(mobile, { mobile = it; mgr.settings.setMobileDataAllowed(it) })
            }
            Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Tell me when a search is done"); HintText("A plain note, only when the app is in the background. No route or price in it.") }
                Switch(notify, { notify = it; mgr.settings.setNotifyWhenDone(it) })
            }
            Text(if (q.kind == CompareKind.FLIGHTS) "Flight sites" else "Hotel sites", style = MaterialTheme.typography.titleSmall)
            LiveSources.of(q.kind).forEach { src ->
                androidx.compose.runtime.key(tick, src.id) { SourceRow(mgr, src, q, links, ctx, onUnlock) { tick++ } }
            }
            HintText("Switching a site off only stops the app from reading it; its link below stays. Every site is asked at most 3 times an hour and left alone for 30 minutes if it refuses.")
        }
    }, confirmButton = { TextButton(onClick = onClose, modifier = Modifier.touchTarget()) { Text("Done") } })
}

@Composable
private fun SourceRow(mgr: SearchManager, src: LiveSource, q: CompareQuery, links: List<CompareLink>, ctx: Context, onUnlock: (String) -> Unit, changed: () -> Unit) {
    val on = mgr.settings.enabled(src)
    val skip = LiveSources.skip(src, q)
    val mins = mgr.polite.minutesUntilOpen(src.name)
    val used = mgr.polite.requestsInLastHour(src.name)
    val state = when {
        skip != null -> "does not apply: ${skip.reason}"
        mins > 0 -> "paused for about $mins min (blocked, or 3 searches an hour reached)"
        else -> "ready, asked $used of 3 times this hour"
    }
    Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        Column(Modifier.weight(1f)) {
            Text(src.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(src.about + ", about ${"%.1f".format(src.mb)} MB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(state, style = MaterialTheme.typography.bodySmall, color = if (mins > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            if (mins > 0) linkFor(links, src.linkName)?.let { l -> TextButton(onClick = { openCompareLink(ctx, l.url) }, modifier = Modifier.touchTarget()) { Text("Open the link instead") } }
            UnlockSites.byId(src.id)?.let { u ->
                val us = UnlockStore.get(ctx)
                Text(us.label(u.id), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = if (us.isUnlocked(u.id)) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    TextButton(onClick = { onUnlock(u.id) }, modifier = Modifier.touchTarget()) { Text(if (us.isUnlocked(u.id)) "Unlock again" else if (us.needsUnlockAgain(u.id)) "Unlock again" else "Unlock") }
                    if (us.hasPass(u.id) || us.needsUnlockAgain(u.id)) TextButton(onClick = { us.forget(u.id); mgr.settings.setEnabled(src, false); changed() }, modifier = Modifier.touchTarget()) { Text("Forget unlock") }
                }
            }
        }
        Switch(on, { mgr.settings.setEnabled(src, it); changed() })
    }
}

/** True while a live price search runs (so Home and the Trip page add the chip row only then). */
@Composable
fun rememberLiveRunning(): Boolean {
    val ctx = LocalContext.current
    val state by remember { SearchManager.ensure(ctx).state }.collectAsState()
    return state.running
}

/**
 * "Comparing prices, 3 of 5": a small gold-edged chip on Home and the Trip page while a search runs. Tapping it opens the Flights and hotels page,
 * where the live progress is. Shows nothing when no search is running.
 */
@Composable
fun LiveProgressChip(onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val state by remember { SearchManager.ensure(ctx).state }.collectAsState()
    if (!state.running) return
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(24.dp)).border(BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.6f)), RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onOpen).padding(horizontal = Space.L, vertical = Space.S),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M),
    ) {
        androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
        Text("Comparing prices, ${state.finishedCount} of ${state.total}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text("Open", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
