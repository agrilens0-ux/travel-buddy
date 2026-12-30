package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.ReadyGather
import com.travelmate.app.data.TripReadyStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.EmergencyData
import com.travelmate.app.logic.Essentials
import com.travelmate.app.logic.ReadyCheck
import com.travelmate.app.logic.ReadinessContext
import com.travelmate.app.logic.ReadyGo
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripMath
import com.travelmate.app.logic.TripReadiness
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.money.RateStore
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * "Ready to go?": the trip's checklist in four groups (Documents, Offline preparation, Money and connectivity, Safety). It runs the SAME
 * [TripReadiness] list as the Trip dashboard, so the percentage here is the number on the dashboard. What the phone can see is checked by
 * itself; only what it cannot see (visa, insurance, forex or cash, roaming or eSIM) is a tick you set, kept per trip.
 */
@Composable
fun ReadinessScreen(lang: LangManager, maps: MapOffline, rates: RateStore, country: String?, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { AppDb.get(ctx) }
    val store = remember { TripStore(ctx) }
    val ready = remember { TripReadyStore(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    val today = rememberToday()
    val active = remember(tick) { store.active(today) }
    var dest by remember { mutableStateOf(country?.lowercase().orEmpty().takeIf { Essentials.byCountry.containsKey(it) } ?: "") }
    // with a trip, the trip is the destination; without one the traveller can still pick a country and get the same checklist
    val trip: Trip = active ?: Trip(id = "none", name = "", country = dest.ifBlank { country.orEmpty() }.lowercase())
    var checks by remember { mutableStateOf<List<ReadyCheck>?>(null) }
    var manual by remember { mutableStateOf<Set<String>>(emptySet()) }

    // coming back from the phone's Settings (notifications, for one) must re-read the automatic checks
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(trip.id, trip.country, tick) {
        ReadyGather.install(ctx, maps)
        withContext(Dispatchers.IO) {
            manual = ready.manual(trip.id)
            checks = runCatching { TripReadiness.run(ReadinessContext(trip, LocalDate.now(), null)) }.getOrDefault(emptyList())
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Ready to go?", if (active != null) active.name else "Check that everything works even with no signal", com.travelmate.app.ui.theme.PageIcons.Ready)
            if (active == null) CountryPicker(dest, "Destination") { dest = it }
        }
        val list = checks
        if (list == null) item { Text("Checking...") } else {
            item {
                val s = TripReadiness.summary(list)
                val where = trip.country.takeIf { it.isNotBlank() }?.let { LangData.countryName(it) } ?: "your trip"
                AppCard(title = "Ready for $where") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${s.percent}%", style = MaterialTheme.typography.displaySmall, color = BrandNow.gold)
                        Text(ReadyGo.checksText(s) + " done", style = MaterialTheme.typography.titleSmall)
                    }
                    LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth().height(10.dp), color = BrandNow.gold)
                    HintText("The same number is on the Trip page. Checks marked Automatic are read from this phone. The others are ticks you set yourself.")
                }
            }
            // the one place for "am I ready?": the percent above, the one download part (button, progress, optional packs, Wi-Fi only), then the checklist
            if (active != null) item { GetReadyPanel(maps, onOpen) }
            ReadyGo.GROUPS.forEach { g ->
                val inGroup = list.filter { it.group == g }
                if (inGroup.isEmpty()) return@forEach
                item(key = "g$g") {
                    val gs = ReadyGo.groupSummary(list, g)
                    AppCard(title = g) {
                        Text(ReadyGo.checksText(gs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LinearProgressIndicator(progress = { if (gs.total == 0) 0f else gs.done / gs.total.toFloat() }, modifier = Modifier.fillMaxWidth().height(6.dp), color = BrandNow.gold)
                        inGroup.forEach { c -> CheckRow(c, c.key in manual, onTick = { on -> scope.launch { withContext(Dispatchers.IO) { ready.setTick(trip.id, c.key, on) }; tick++ } }, onFix = {
                            val fix = ReadyGo.fixFor(c.key)
                            if (fix != null) {
                                if (fix.first == "System") runCatching {
                                    com.travelmate.app.security.LockGrace.expectExternal()
                                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                } else onOpen(fix.first, fix.second)
                            }
                        })
                        }
                    }
                }
            }
            item { Button(onClick = { tick++ }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Check again") } }
        }
        item { WeatherCard() }
        item { TripSheetCard(db, trip) }
    }
}

@Composable
private fun CheckRow(c: ReadyCheck, ticked: Boolean, onTick: (Boolean) -> Unit, onFix: () -> Unit) {
    val manual = ReadyGo.isManual(c.key)
    // a visa or insurance document makes the check pass by itself; then no tick is needed
    val byDocument = manual && c.ok && !ticked
    Row(Modifier.fillMaxWidth().padding(top = Space.S), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(if (c.ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline, if (c.ok) "Done" else "Not done",
            tint = if (c.ok) BrandNow.gold else MaterialTheme.colorScheme.error, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(c.title, style = MaterialTheme.typography.titleSmall)
            Text(c.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (manual && !byDocument) "You tick this" else "Automatic", style = MaterialTheme.typography.labelSmall, color = BrandNow.gold)
            if (!c.ok && !manual && ReadyGo.fixFor(c.key) != null) FilledTonalButton(onClick = onFix, modifier = Modifier.padding(top = 6.dp).touchTarget()) { Text("Fix this") }
            if (!c.ok && manual && ReadyGo.fixFor(c.key) != null) androidx.compose.material3.TextButton(onClick = onFix, modifier = Modifier.touchTarget()) { Text("Open Documents") }
        }
        if (manual && !byDocument) Switch(checked = ticked, onCheckedChange = onTick, modifier = Modifier.semantics { contentDescription = "Tick: ${c.title}" })
    }
}

/** The printable one-page trip sheet, as it was on the old Ready page (kept: nothing removed). */
@Composable
private fun TripSheetCard(db: AppDb, trip: Trip) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sheetMsg by remember { mutableStateOf("") }
    AppCard(title = "Trip sheet (PDF)") {
        Text("One printable page with where you stay, your plans, emergency numbers and your document list (numbers are not printed). Handy if your phone dies.", style = MaterialTheme.typography.bodySmall)
        FilledTonalButton(onClick = {
            scope.launch {
                sheetMsg = runCatching {
                    val state = TripState(ctx)
                    val code = trip.country
                    val sections = com.travelmate.app.logic.TripSheet.sections(
                        code.takeIf { it.isNotBlank() }?.let { LangData.countryName(it) },
                        com.travelmate.app.logic.TripSheet.Hotel(state.hotelName, state.hotelAddress, state.hotelPhone),
                        db.events().all().first(), db.documents().all().first(), db.contacts().all().first(),
                        EmergencyData.forCountry(code), System.currentTimeMillis(),
                    )
                    val f = java.io.File(java.io.File(ctx.cacheDir, "reports").apply { mkdirs() }, "travelmate-trip-sheet.pdf")
                    withContext(Dispatchers.IO) { TripPdf.write(f, "Travel Buddy trip sheet", sections) }
                    ShareFile.file(ctx, f, "application/pdf", "Travel Buddy trip sheet") ?: ""
                }.getOrElse { "Could not make the PDF: ${it.message ?: it.javaClass.simpleName}" }
            }
        }, modifier = Modifier.touchTarget()) { Text("Make trip sheet") }
        if (sheetMsg.isNotEmpty()) Text(sheetMsg, style = MaterialTheme.typography.bodySmall)
    }
}
