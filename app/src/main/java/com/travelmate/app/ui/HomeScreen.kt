package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.AppDb
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.ArrivalLogic
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.EmergencyData
import com.travelmate.app.logic.ExpiryLogic
import com.travelmate.app.money.RateStore
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Pill
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
import kotlinx.coroutines.launch

private fun Modifier.androidx_clip(shape: androidx.compose.ui.graphics.Shape) = this.then(Modifier.clip(shape))
private fun Modifier.androidx_background(brush: androidx.compose.ui.graphics.Brush) = this.then(Modifier.background(brush))
private fun Modifier.androidx_clickable(onClick: () -> Unit) = this.then(Modifier.clickable(onClick = onClick))

/** The current travel mode, shared so the whole app (e.g. text size) can react when it changes. */
object ModeBus { val mode = mutableStateOf<com.travelmate.app.logic.TravelMode?>(null) }

/** True when the app should save battery: no moving backgrounds, no keep-awake, gentler updates. */
@Composable
fun rememberLowPower(mode: String): Boolean {
    val ctx = LocalContext.current
    var on by remember(mode) { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(mode) {
        fun update(i: Intent?) {
            val level = i?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = i?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = i?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL
            on = com.travelmate.app.logic.LowPowerLogic.effective(mode, if (level < 0) 100 else level * 100 / scale.coerceAtLeast(1), charging)
        }
        val r = object : android.content.BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = update(i) }
        update(ctx.registerReceiver(r, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        onDispose { runCatching { ctx.unregisterReceiver(r) } }
    }
    return on
}

/** Remembers which country the trip was last set up for, so the app can offer a fresh setup on arrival. */
class TripState(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tm_trip", Context.MODE_PRIVATE)
    var lastCountry: String?
        get() = prefs.getString("last_country", null)
        set(v) { prefs.edit().putString("last_country", v).apply() }

    /** Where the user lives (two-letter code), used to judge plugs and voltage. Empty = not set. */
    var homeCountry: String
        get() = prefs.getString("home_country", "") ?: ""
        set(v) { prefs.edit().putString("home_country", v).apply() }

    /** The user's home time zone id, e.g. "Asia/Kolkata". */
    var homeZone: String
        get() = prefs.getString("home_zone", "") ?: ""
        set(v) { prefs.edit().putString("home_zone", v).apply() }

    /** The kind of trip (see TravelMode). Changes Home shortcuts, tips and text size. */
    var mode: com.travelmate.app.logic.TravelMode
        get() = com.travelmate.app.logic.TravelMode.from(prefs.getString("mode", null))
        set(v) { prefs.edit().putString("mode", v.name).apply(); ModeBus.mode.value = v }

    /** Battery saver for the app: "auto" (on at 20% or less), "on" or "off". */
    var lowPower: String
        get() = prefs.getString("low_power", com.travelmate.app.logic.LowPowerLogic.AUTO) ?: com.travelmate.app.logic.LowPowerLogic.AUTO
        set(v) { prefs.edit().putString("low_power", v).apply() }

    /** True once home has been saved on the dashboard (or a home country was set elsewhere). */
    var homeSaved: Boolean
        get() = prefs.getBoolean("home_saved", false) || homeCountry.isNotBlank()
        set(v) { prefs.edit().putBoolean("home_saved", v).apply() }

    /** Extra cities shown on the Time screen (zone ids, comma separated). */
    var worldZones: String
        get() = prefs.getString("world_zones", "") ?: ""
        set(v) { prefs.edit().putString("world_zones", v).apply() }

    /** Company daily allowance, see Allowance.encode. Empty = none. */
    var allowance: String
        get() = prefs.getString("allowance", "") ?: ""
        set(v) { prefs.edit().putString("allowance", v).apply() }

    /** Where you are staying, for the taxi card and the weather. */
    var hotelName: String
        get() = prefs.getString("hotel_name", "") ?: ""
        set(v) { prefs.edit().putString("hotel_name", v).apply() }
    var hotelAddress: String
        get() = prefs.getString("hotel_address", "") ?: ""
        set(v) { prefs.edit().putString("hotel_address", v).apply() }
    var hotelPhone: String
        get() = prefs.getString("hotel_phone", "") ?: ""
        set(v) { prefs.edit().putString("hotel_phone", v).apply() }

    /** Trip budget in the home currency. 0 = none set. */
    var budget: Double
        get() = prefs.getFloat("budget", 0f).toDouble()
        set(v) { prefs.edit().putFloat("budget", v.toFloat()).apply() }
}

@Composable
fun HomeScreen(
    db: AppDb,
    lang: LangManager,
    rates: RateStore,
    decoy: Boolean,
    country: String?,
    onOpen: (group: String, sub: String) -> Unit,
    maps: com.travelmate.app.maps.MapOffline? = null,
    ai: com.travelmate.app.ai.AiSettings? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip = remember { TripState(ctx) }
    // null = still loading (the encrypted database takes a moment to open the first time)
    val eventsN by db.events().all().collectAsState(initial = null)
    val expensesN by db.expenses().all().collectAsState(initial = null)
    val docsN by db.documents().all().collectAsState(initial = null)
    val loaded = eventsN != null && expensesN != null && docsN != null
    val events = eventsN.orEmpty()
    val expenses = expensesN.orEmpty()
    val docs = docsN.orEmpty()
    var mode by remember { mutableStateOf(trip.mode) }
    var lpMode by remember { mutableStateOf(trip.lowPower) }
    val lowPower = rememberLowPower(lpMode)
    val today = remember { LocalDate.now() }
    val timeFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    // Only offer a setup when there is something to set up (a language to download or a different currency).
    val homeCurrency = rates.homeCurrency
    val somethingToSetUp = LangData.suggest(country).isNotEmpty() ||
        (CurrencyLogic.currencyOf(country)?.let { it != homeCurrency } ?: false)
    var showArrival by remember { mutableStateOf(!decoy && somethingToSetUp && ArrivalLogic.needsSetup(trip.lastCountry, country)) }
    androidx.compose.runtime.LaunchedEffect(country) {
        if (!decoy && !somethingToSetUp && ArrivalLogic.needsSetup(trip.lastCountry, country)) trip.lastCountry = country
    }
    var setupLog by remember { mutableStateOf(listOf<String>()) }
    var setupRunning by remember { mutableStateOf(false) }

    val countryName = country?.takeIf { it.isNotBlank() }?.let { LangData.countryName(it) }
    val flag = ArrivalLogic.flag(country)
    val nextEvent = events.filter { it.timeMillis >= System.currentTimeMillis() }.minByOrNull { it.timeMillis }
    val soonest = docs.filter { it.expiryDay != null }.minByOrNull { it.expiryDay!! }

    val home = rates.homeCurrency
    val rateMap = remember(expenses) { rates.rates() }
    var converted = 0.0; var unconverted = 0
    expenses.filter { it.category != com.travelmate.app.logic.Insights.SETTLEMENT }.forEach { e ->
        val v = e.amountMinor / 100.0
        if (e.currency == home) converted += v
        else CurrencyLogic.convert(v, e.currency, home, rateMap)?.let { converted += it } ?: run { unconverted++ }
    }

    var homeTick by remember { mutableStateOf(0) }
    var showHomeSetup by remember { mutableStateOf(false) }
    val homeSavedNow = remember(homeTick) { trip.homeSaved }
    val homeZoneNow = remember(homeTick) { com.travelmate.app.logic.HomeClock.parse(trip.homeZone) }
    if (showHomeSetup) HomeSetupDialog(trip, rates, { showHomeSetup = false }) { showHomeSetup = false; homeTick++ }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(com.travelmate.app.ui.theme.Space.Between)) {
        item {
            // A slowly moving gradient makes the header feel alive.
            val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "hero")
            val shift by t.animateFloat(
                0f, 1f,
                androidx.compose.animation.core.infiniteRepeatable(
                    androidx.compose.animation.core.tween(9000, easing = androidx.compose.animation.core.LinearEasing),
                    androidx.compose.animation.core.RepeatMode.Reverse,
                ), label = "shift",
            )
            // the clocks tick once in a while, so the time on the dashboard is never stale
            val nowI by androidx.compose.runtime.produceState(java.time.Instant.now()) { while (true) { kotlinx.coroutines.delay(15_000); value = java.time.Instant.now() } }
            val phoneZone = java.time.ZoneId.systemDefault()
            val here = remember(country, phoneZone) {
                val iso = country.orEmpty()
                val zones = if (iso.isBlank()) emptyList() else com.travelmate.app.logic.HomeClock.cleanZones(runCatching { android.icu.util.TimeZone.getAvailableIDs(iso.uppercase()).toList() }.getOrDefault(emptyList()))
                com.travelmate.app.logic.HomeClock.hereZone(phoneZone, zones, java.time.Instant.now())
            }
            val h24 = android.text.format.DateFormat.is24HourFormat(ctx)
            val hour = java.time.ZonedDateTime.ofInstant(nowI, here).hour
            val greeting = when { hour < 5 -> "Good night"; hour < 12 -> "Good morning"; hour < 18 -> "Good afternoon"; else -> "Good evening" }
            val brush = androidx.compose.ui.graphics.Brush.linearGradient(
                com.travelmate.app.ui.theme.Brand.HeroGradient,
                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                end = androidx.compose.ui.geometry.Offset(500f + (if (lowPower) 0.5f else shift) * 900f, 350f + (if (lowPower) 0.5f else shift) * 300f),
            )
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxWidth().padding(top = 4.dp)
                    .androidx_clip(MaterialTheme.shapes.large).androidx_background(brush).padding(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        val me by db.groups().profile().collectAsState(initial = null)
                        val first = com.travelmate.app.ui.Welcome.firstName(me?.name)
                        Row(Modifier.weight(1f).then(if (decoy) Modifier else Modifier.androidx_clickable { onOpen("More", "MyDetails") }), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (!decoy) androidx.compose.foundation.layout.Box(
                                Modifier.size(46.dp).androidx_clip(androidx.compose.foundation.shape.CircleShape).androidx_background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0x55FFFFFF), androidx.compose.ui.graphics.Color(0x22FFFFFF)))),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (first.isNotEmpty()) Text(first.take(1).uppercase(), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleLarge)
                                else Icon(Icons.Filled.Person, null, tint = androidx.compose.ui.graphics.Color.White)
                            }
                            Column {
                                Text(if (decoy) "Your trip" else if (first.isNotEmpty()) "$greeting, $first" else greeting, style = MaterialTheme.typography.headlineSmall, color = androidx.compose.ui.graphics.Color.White)
                                if (!decoy) Text(java.time.ZonedDateTime.ofInstant(nowI, here).format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color(0xCCFFFFFF))
                            }
                        }
                    }
                    if (decoy) Text(timeFmt.format(Date()), style = MaterialTheme.typography.bodyMedium, color = androidx.compose.ui.graphics.Color(0xCCFFFFFF))
                    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClockBlock("HERE · ${com.travelmate.app.logic.HomeClock.city(here.id)}", com.travelmate.app.logic.HomeClock.time(nowI, here, h24), com.travelmate.app.logic.HomeClock.day(nowI, here), Modifier.weight(1f))
                        val hz = homeZoneNow
                        if (homeSavedNow && hz != null) ClockBlock(
                            "HOME · ${com.travelmate.app.logic.HomeClock.city(hz.id)}", com.travelmate.app.logic.HomeClock.time(nowI, hz, h24),
                            "${com.travelmate.app.logic.HomeClock.dayNote(nowI, here, hz)}, ${com.travelmate.app.logic.HomeClock.difference(nowI, here, hz)}", Modifier.weight(1f),
                        ) { showHomeSetup = true }
                        else ClockBlock("HOME", "Set home", "Tap to save where you live", Modifier.weight(1f)) { showHomeSetup = true }
                    }
                    if (countryName != null) Pill("$flag $countryName", color = androidx.compose.ui.graphics.Color(0x33FFFFFF), onColor = androidx.compose.ui.graphics.Color.White)
                }
            }
        }

        // ---- the kind of trip, as icons right under the header ----
        if (!decoy) item { TravelModeRow(mode) { m -> mode = m; trip.mode = m } }

        // ---- the app closed unexpectedly last time ----
        if (!decoy && (com.travelmate.app.diag.CrashLog.read(ctx) != null || com.travelmate.app.diag.ExitReasons.report(ctx).isNotBlank())) item {
            AppCard(title = "The app closed unexpectedly last time", accent = MaterialTheme.colorScheme.errorContainer) {
                Text("The details were saved on this phone. Open them, copy them, and send them to whoever is fixing the app.", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { onOpen("More", "Safety") }) { Text("Open the crash report") }
            }
        }

        // ---- arrival: set up language, money and safety info for the country you are in ----
        if (showArrival && countryName != null) item {
            val langs = LangData.suggest(country)
            val cur = CurrencyLogic.currencyOf(country)
            AppCard(title = "You are in $countryName", accent = MaterialTheme.colorScheme.primaryContainer) {
                Text("I can get everything ready for $countryName:", style = MaterialTheme.typography.bodyMedium)
                Text("• Language pack: ${langs.firstOrNull()?.let { LangData.name(it) } ?: "English is widely used here"}", style = MaterialTheme.typography.bodyMedium)
                Text("• Money: ${cur ?: "local"} exchange rates", style = MaterialTheme.typography.bodyMedium)
                Text("• Emergency numbers and help card: already on this phone", style = MaterialTheme.typography.bodyMedium)
                Text("• Offline map: open Explore > Maps and save your area", style = MaterialTheme.typography.bodyMedium)
                setupLog.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !setupRunning, onClick = {
                        setupRunning = true; setupLog = emptyList()
                        scope.launch {
                            val log = mutableListOf<String>()
                            fun say(s: String) { log += s; setupLog = log.toList() }
                            val first = langs.firstOrNull()
                            if (first != null) {
                                val have = runCatching { lang.downloaded() }.getOrDefault(emptySet())
                                if (first in have) say("✓ ${LangData.name(first)} pack already on the phone")
                                else {
                                    say("Downloading ${LangData.name(first)} (waits for Wi-Fi)…")
                                    runCatching { lang.download(first, allowMobileData = false) }
                                        .onSuccess { say("✓ ${LangData.name(first)} pack ready") }
                                        .onFailure { say("Could not download ${LangData.name(first)}: ${it.message}") }
                                }
                            }
                            say("Updating exchange rates…")
                            say("✓ " + rates.refresh())
                            trip.lastCountry = country
                            setupRunning = false
                            showArrival = false
                        }
                    }) { Text(if (setupRunning) "Setting up…" else "Set up for $countryName") }
                    TextButton(enabled = !setupRunning, onClick = { trip.lastCountry = country; showArrival = false }) { Text("Not now") }
                }
            }
        }

        // ---- hero: the next thing on your trip, with the place you are in ----
        if (loaded) item {
            val daysTo = nextEvent?.let { java.time.temporal.ChronoUnit.DAYS.between(today, java.time.Instant.ofEpochMilli(it.timeMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()) }
            AppCard(title = "Next up", accent = MaterialTheme.colorScheme.secondaryContainer) {
                if (nextEvent == null) {
                    Text("Nothing planned yet.", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { onOpen("Trip", "Plan") }) { Text("Plan something") }
                } else {
                    Text(nextEvent.title, style = MaterialTheme.typography.titleLarge)
                    Text(timeFmt.format(Date(nextEvent.timeMillis)), style = MaterialTheme.typography.bodyMedium)
                    if (daysTo != null) Text(when { daysTo <= 0L -> "Today"; daysTo == 1L -> "Tomorrow"; else -> "In $daysTo days" }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = { onOpen("Trip", "Plan") }) { Text("Open my plan") }
                }
            }
        }

        item { Text("Quick actions", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp)) }
        // ---- quick actions ----
        item {
            if (!decoy) {
                FilledTonalButton(onClick = { onOpen("Trip", "Back") }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).padding(top = 4.dp)) {
                    Icon(Icons.Filled.Navigation, null); Text("  Take me back to my hotel")
                }
                if (lowPower) Text("Battery saver is on: animations and background work are reduced.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                Text("${mode.label} trip", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                mode.tiles.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { t -> QuickAction(t.label, tileIcon(t.key), Modifier.weight(1f), tileColor(t.key)) { onOpen(t.group, t.sub) } }
                        repeat(3 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }     // keep every tile the same width on a short last row
                    }
                }
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp).androidx_clip(MaterialTheme.shapes.large)
                        .androidx_background(androidx.compose.ui.graphics.Brush.horizontalGradient(com.travelmate.app.ui.theme.Brand.GoldGradient))
                        .androidx_clickable { onOpen("Explore", "Assistant") }.padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.Filled.Psychology, null, tint = androidx.compose.ui.graphics.Color(0xFF1A1405), modifier = Modifier.size(30.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Ask Travel Buddy anything", style = MaterialTheme.typography.titleMedium, color = androidx.compose.ui.graphics.Color(0xFF1A1405))
                        Text("Say it or type it: it works with no internet", style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color(0xCC2B2108))
                    }
                }
            } else QuickAction("Add expense", Icons.Filled.Mic, Modifier.fillMaxWidth()) { onOpen("Money", "Expenses") }
        }

        item { Text("Today", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp)) }
        // ---- smart suggestions and an honest "what works now" ----
        if (!decoy && maps != null && ai != null) item {
            val tc = rememberTravelContext(db, lang, maps, rates, ai, country)
            val tips = remember(tc.online, tc.offline, tc.batteryPercent, tc.nextPlanMillis, tc.mode, tc.notificationsOn) { com.travelmate.app.logic.Capabilities.suggestions(tc) }
            val caps = remember(tc.online, tc.offline, tc.notificationsOn, tc.keyForAiSaved) { com.travelmate.app.logic.Capabilities.evaluate(tc) }
            var showAll by remember { mutableStateOf(false) }
            AppCard(title = if (tc.online) "Right now" else "Right now (offline)") {
                if (tips.isEmpty()) Text("Everything important is ready.", style = MaterialTheme.typography.bodyMedium)
                tips.forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(s.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { onOpen(s.group, s.sub) }) { Text("Open") }
                    }
                }
                TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Hide what works now" else "What works right now?") }
                if (showAll) caps.forEach { c ->
                    val mark = when (c.status) { com.travelmate.app.logic.Status.READY -> "✓"; com.travelmate.app.logic.Status.LIMITED -> "~"; else -> "✗" }
                    Text("$mark ${c.name}: ${c.detail}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (!loaded) item { Text("Loading your trip…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }

        if (loaded) {
        // ---- spending ----
        item {
            AppCard(title = "Trip spending") {
                if (expenses.isEmpty()) Text("No expenses yet. Tap Add expense and just say what you spent.", style = MaterialTheme.typography.bodyMedium)
                else {
                    Text("${CurrencyLogic.format(converted, home)} $home", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${expenses.size} expense${if (expenses.size == 1) "" else "s"}" +
                            if (unconverted > 0) " · $unconverted need exchange rates (Money tab)" else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        // ---- documents ----
        item {
            AppCard(title = "Documents") {
                if (soonest == null) Text(if (docs.isEmpty()) "Store your passport and tickets, and get a reminder before they expire." else "No expiry dates set.", style = MaterialTheme.typography.bodyMedium)
                else {
                    val status = ExpiryLogic.status(soonest.expiryDay, today)
                    Text(soonest.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        ExpiryLogic.describe(soonest.expiryDay, today),
                        color = if (status == ExpiryLogic.Status.URGENT || status == ExpiryLogic.Status.EXPIRED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
                TextButton(onClick = { onOpen("Trip", "Docs") }) { Text("Open documents") }
            }
        }

        }

        // ---- emergency ----
        item {
            val numbers = EmergencyData.forCountry(country).take(2)
            AppCard(title = "Emergency${countryName?.let { " · $it" } ?: ""}") {
                numbers.forEach { n ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${n.label}: ${n.number}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = {
                            Launch.dial(ctx, n.number)
                        }) { Icon(Icons.Filled.Call, null); Text("  Call") }
                    }
                }
                if (!decoy) Button(onClick = { onOpen("More", "SOS") }, modifier = Modifier.fillMaxWidth()) { Text("SOS: send my location, medical card") }
                TextButton(onClick = { onOpen("More", "Safety") }) { Text("More numbers and help card") }
            }
        }
        item { Text("More for your trip", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp)) }
        // ---- one quiet invitation to browse places ----
        if (!decoy) item {
            com.travelmate.app.ui.theme.AppCard(title = "Dreaming of your next trip?") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.travelmate.app.R.drawable.ic_buddy_mark), null, Modifier.size(40.dp))
                    Text("Browse places, see the best months to go, and keep a wishlist.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onOpen("Explore", "Destinations") }, modifier = Modifier.weight(1f)) { Text("Places") }
                    androidx.compose.material3.OutlinedButton(onClick = { onOpen("Explore", "Seasons") }, modifier = Modifier.weight(1f)) { Text("This month") }
                }
            }
        }

        // ---- travel mode and battery ----
        if (!decoy) item {
            var tipsOpen by remember { mutableStateOf(false) }
            AppCard(title = "Tips for a ${mode.label.lowercase()} trip") {
              TextButton(onClick = { tipsOpen = !tipsOpen }) { Text(if (tipsOpen) "Hide tips and battery saver" else "More options: tips and battery saver") }
              if (tipsOpen) {
                mode.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                Text("Battery saver", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(com.travelmate.app.logic.LowPowerLogic.AUTO, com.travelmate.app.logic.LowPowerLogic.ON, com.travelmate.app.logic.LowPowerLogic.OFF)) { m ->
                        androidx.compose.material3.FilterChip(selected = lpMode == m, onClick = { lpMode = m; trip.lowPower = m }, label = { Text(com.travelmate.app.logic.LowPowerLogic.label(m)) })
                    }
                }
                Text("Auto turns on at 20% battery or less, when not charging.", style = MaterialTheme.typography.bodySmall)
              }
            }
        }

        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}

private fun tileIcon(key: String): androidx.compose.ui.graphics.vector.ImageVector = when (key) {
    "chat" -> Icons.Filled.Chat; "camera" -> Icons.Filled.CameraAlt; "maps" -> Icons.Filled.Map; "nearby" -> Icons.Filled.Place
    "expenses" -> Icons.Filled.Payments; "docs" -> Icons.Filled.Description; "back" -> Icons.Filled.Navigation; "sos" -> Icons.Filled.Call
    "ask" -> Icons.Filled.Psychology; "meet" -> Icons.Filled.Groups; "clients" -> Icons.Filled.Business
    "plan" -> Icons.Filled.CalendarMonth; "phrases" -> Icons.Filled.Forum; "currency" -> Icons.Filled.CurrencyExchange
    else -> Icons.Filled.Map
}

private fun tileColor(@Suppress("UNUSED_PARAMETER") key: String): androidx.compose.ui.graphics.Color = com.travelmate.app.ui.theme.Brand.Gold      // one brand colour for every tile, so the dashboard stays calm

/** A tile on the dashboard: a round coloured icon above the name, on a soft card, so each action is easy to spot. */
@Composable
private fun QuickAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    androidx.compose.material3.Card(
        onClick = onClick, modifier = modifier, shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.foundation.layout.Box(
                Modifier.size(46.dp).clip(androidx.compose.foundation.shape.CircleShape).androidx_background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(tint.copy(alpha = 0.22f), tint.copy(alpha = 0.08f)))),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = tint, modifier = Modifier.size(25.dp)) }
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 2, minLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
