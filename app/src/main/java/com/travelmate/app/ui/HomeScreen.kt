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
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.travelmate.app.logic.Shortcuts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.defaultMinSize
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

    /** The Home shortcut tiles the traveller chose (comma separated keys, see Shortcuts). Empty = the suggestion for the kind of trip. */
    var shortcuts: String
        get() = prefs.getString("shortcuts", "") ?: ""
        set(v) { prefs.edit().putString("shortcuts", v).apply() }

    /** True when the most tapped shortcut tiles should come first. */
    var shortcutsUse: Boolean
        get() = prefs.getBoolean("shortcuts_use", false)
        set(v) { prefs.edit().putBoolean("shortcuts_use", v).apply() }

    /** Which Home cards show and in which order (see HomeCards.encode). Empty = the default order, all shown. */
    var homeCards: String
        get() = prefs.getString("home_cards", "") ?: ""
        set(v) { prefs.edit().putString("home_cards", v).apply() }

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
    if (decoy) { DecoyHome(db, rates, country, onOpen); return }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val liveRunning = rememberLiveRunning()
    val trip = remember { TripState(ctx) }
    // null = still loading (the encrypted database takes a moment to open the first time). The shortcut tiles never wait for it.
    val eventsN by db.events().all().collectAsState(initial = null)
    val expensesN by db.expenses().all().collectAsState(initial = null)
    val docsN by db.documents().all().collectAsState(initial = null)
    val pins by db.pins().all().collectAsState(initial = emptyList())
    val loaded = eventsN != null && expensesN != null && docsN != null
    val events = eventsN.orEmpty()
    val expenses = expensesN.orEmpty()
    val docs = docsN.orEmpty()
    var mode by remember { mutableStateOf(trip.mode) }
    var lpMode by remember { mutableStateOf(trip.lowPower) }
    val today = rememberToday()
    val timeFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val shortFmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }

    // Only offer a setup when there is something to set up (a language to download or a different currency).
    val homeCurrency = rates.homeCurrency
    val somethingToSetUp = LangData.suggest(country).isNotEmpty() ||
        (CurrencyLogic.currencyOf(country)?.let { it != homeCurrency } ?: false)
    var showArrival by remember { mutableStateOf(somethingToSetUp && ArrivalLogic.needsSetup(trip.lastCountry, country)) }
    androidx.compose.runtime.LaunchedEffect(country) {
        if (!somethingToSetUp && ArrivalLogic.needsSetup(trip.lastCountry, country)) trip.lastCountry = country
    }
    var setupLog by remember { mutableStateOf(listOf<String>()) }
    var setupRunning by remember { mutableStateOf(false) }

    val countryName = country?.takeIf { it.isNotBlank() }?.let { LangData.countryName(it) }
    val flag = ArrivalLogic.flag(country)
    val nowMs = System.currentTimeMillis()
    val nextEvent = events.filter { it.timeMillis >= nowMs - 30 * 60_000L }.minByOrNull { it.timeMillis }
    val soonest = docs.filter { it.expiryDay != null }.minByOrNull { it.expiryDay!! }
    val hotel = pins.firstOrNull { it.home }

    val home = rates.homeCurrency
    val rateMap = remember(expenses) { rates.rates() }
    val zone = java.time.ZoneId.systemDefault()

    // the active trip (a few bytes of settings, read once; the hero and Today never wait for the database)
    val tripStore = remember { com.travelmate.app.data.TripStore(ctx) }
    var tripTick by remember { mutableStateOf(0) }
    val activeTrip = remember(tripTick) { runCatching { tripStore.active(today) }.getOrNull() }
    val tripLinks = remember(tripTick) { runCatching { tripStore.links() }.getOrDefault(com.travelmate.app.logic.TripLinks()) }
    val tripZone = activeTrip?.zone ?: zone

    // money: everything (for the Ready checklist) and what belongs to the trip's expense heading (for the Money line)
    val spend = remember(expenses, rateMap, home, activeTrip?.ledger, today) {
        var total = 0.0; var todaySum = 0.0; var tripTotal = 0.0; var tripToday = 0.0; var tripCount = 0
        val ledger = activeTrip?.ledger?.takeIf { it.isNotBlank() }
        expenses.filter { it.category != com.travelmate.app.logic.Insights.SETTLEMENT }.forEach { e ->
            val v = com.travelmate.app.logic.Insights.homeValue(e, home, rateMap) ?: return@forEach
            val isToday = java.time.Instant.ofEpochMilli(e.dateMillis).atZone(zone).toLocalDate() == today
            total += v; if (isToday) todaySum += v
            if (ledger == null || com.travelmate.app.logic.Ledgers.of(e).equals(ledger, ignoreCase = true)) { tripTotal += v; tripCount++; if (isToday) tripToday += v }
        }
        doubleArrayOf(total, todaySum, tripTotal, tripToday, tripCount.toDouble())
    }
    val spentTotal = spend[0]; val spentToday = spend[1]
    // the SAME budget the Money overview shows: the heading's own budget (Money > Set a budget), else the old trip-wide one
    val ledgerStore = remember { com.travelmate.app.money.LedgerStore(ctx) }
    val tripBudget = remember(tripTick, activeTrip?.ledger, rateMap, home) {
        com.travelmate.app.logic.HomeCards.effectiveBudget(
            activeTrip?.ledger?.takeIf { it.isNotBlank() }?.let { h -> ledgerStore.budgetFor(h)?.let { com.travelmate.app.logic.Budgets.inHome(it, home, rateMap) } },
            trip.budget,
        )
    }

    var homeTick by remember { mutableStateOf(0) }
    var showHomeSetup by remember { mutableStateOf(false) }
    val homeSavedNow = remember(homeTick) { trip.homeSaved }
    val homeZoneNow = remember(homeTick) { com.travelmate.app.logic.HomeClock.parse(trip.homeZone) }
    if (showHomeSetup) HomeSetupDialog(trip, rates, { showHomeSetup = false }) { showHomeSetup = false; homeTick++ }

    // the shortcut tiles: the saved choice (or the suggestion for this kind of trip), most used first if asked
    var shortcutTick by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    val phase = remember(activeTrip, today) { com.travelmate.app.logic.TripPhase.of(activeTrip, today) }
    val shown = remember(shortcutTick, mode, phase, activeTrip != null) { Shortcuts.shown(trip.shortcuts, mode, trip.shortcutsUse, UseCounts.read(ctx), phase, hasTrip = activeTrip != null) }
    if (editing) EditShortcutsDialog(
        start = remember { Shortcuts.current(trip.shortcuts, mode, phase, hasTrip = activeTrip != null) }, mostUsed = trip.shortcutsUse, mode = mode, suggested = Shortcuts.defaults(mode, phase, hasTrip = activeTrip != null),
        onSave = { keys, byUse -> trip.shortcuts = Shortcuts.encode(keys); trip.shortcutsUse = byUse; shortcutTick++; editing = false },
        onDismiss = { editing = false },
    )
    fun tap(s: com.travelmate.app.logic.Shortcut) {
        UseCounts.bump(ctx, s.key)
        if (s.sub == "Nearby" && s.arg != null) NearbyBus.category = s.arg
        if (s.key == "expense") ExpenseBus.focusAdd = true
        if (s.key == "newtrip") TripUi.startForm = true
        onOpen(s.group, s.sub)
    }

    // which cards show and in which order ("Edit home")
    var cardsTick by remember { mutableStateOf(0) }
    var editingHome by remember { mutableStateOf(false) }
    val order = remember(cardsTick) { com.travelmate.app.logic.HomeCards.visible(trip.homeCards) }
    val moreCards = remember(cardsTick) { com.travelmate.app.logic.HomeCards.more(trip.homeCards) }
    var moreOpen by remember { mutableStateOf(false) }
    if (editingHome) EditHomeDialog(
        start = remember { com.travelmate.app.logic.HomeCards.decode(trip.homeCards) },
        onSave = { entries -> trip.homeCards = com.travelmate.app.logic.HomeCards.encode(entries); cardsTick++; editingHome = false },
        onReset = { trip.homeCards = ""; cardsTick++; editingHome = false },
        onDismiss = { editingHome = false },
    )

    // the readiness number of the active trip (the same checks as the Trip page), computed off the main thread after the first frame
    val readyChecks by androidx.compose.runtime.produceState<List<com.travelmate.app.logic.ReadyCheck>?>(null, activeTrip?.id, maps) {
        val t = activeTrip ?: return@produceState
        if (maps == null || com.travelmate.app.logic.HomeCards.Card.TRIP !in order) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                com.travelmate.app.data.ReadyGather.install(ctx, maps)
                val code = t.country.ifBlank { country.orEmpty() }
                val first = LangData.suggest(code).firstOrNull()
                val have = runCatching { lang.downloaded() }.getOrDefault(emptySet())
                val areas = runCatching { maps.list() }.getOrDefault(emptyList())
                val passport = db.documents().all().first().filter { it.type == "Passport" && it.expiryDay != null }.maxOfOrNull { it.expiryDay!! }
                val cur = CurrencyLogic.currencyOf(code)
                val input = com.travelmate.app.logic.ReadinessInput(
                    needsLanguage = first != null, languageReady = first != null && first in have,
                    speechApplicable = first != null && com.travelmate.app.speech.VoskModels.entry(first) != null, speechReady = first != null && com.travelmate.app.speech.VoskModels.isInstalled(ctx, first),
                    mapSaved = areas.any { it.complete && it.country.equals(code, true) },
                    currencyNeeded = cur != null && cur != rates.homeCurrency, ratesAgeDays = rates.ageDays(),
                    passportDaysLeft = passport?.let { ExpiryLogic.daysLeft(it, LocalDate.now()) },
                    contacts = db.contacts().all().first().size, backupDaysAgo = com.travelmate.app.backup.BackupInfo.daysAgo(ctx),
                    notificationsOn = androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
                )
                com.travelmate.app.logic.TripReadiness.run(com.travelmate.app.logic.ReadinessContext(t, LocalDate.now(), input))
            }.getOrNull()
        }
    }

    // the Today agenda and the saved weather, also off the main thread
    val agendaPair by androidx.compose.runtime.produceState<Pair<List<com.travelmate.app.logic.HomeCards.AgendaItem>, String>?>(null, eventsN, activeTrip?.id, tripLinks) {
        val evs = eventsN ?: return@produceState
        if (com.travelmate.app.logic.HomeCards.Card.TODAY !in order) return@produceState
        value = withContext(Dispatchers.IO) {
            val mine = activeTrip?.let { com.travelmate.app.logic.TripMath.eventsFor(it, evs, tripLinks) } ?: evs
            val extras = runCatching { com.travelmate.app.data.PlanExtraStore(ctx).all() }.getOrDefault(emptyMap())
            val items = com.travelmate.app.logic.HomeCards.agenda(mine, { extras[it] ?: com.travelmate.app.logic.PlanExtra() }, System.currentTimeMillis(), tripZone, android.text.format.DateFormat.is24HourFormat(ctx))
            val w = com.travelmate.app.ui.WeatherStore.cached(ctx)
            val line = if (w == null) "" else com.travelmate.app.logic.HomeCards.weatherLine(w.first, java.time.LocalDate.now(), ((System.currentTimeMillis() - w.second) / 3_600_000L).coerceAtLeast(0))
            items to line
        }
    }

    // read once, off the main thread (a file and a system call), instead of on every redraw of Home
    val crashNote by produceStateOnce { com.travelmate.app.diag.CrashLog.read(ctx) != null || com.travelmate.app.diag.ExitReasons.report(ctx).isNotBlank() }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(com.travelmate.app.ui.theme.Space.Between)) {
        // a price search started on the Flights and hotels page keeps running; this chip shows it and opens the page (nothing when none runs)
        if (liveRunning) item { LiveProgressChip { onOpen("Trip", "Compare") } }
        // ---- 1. greeting: who, when, where, and the two clocks (compact, so the tiles are above the fold) ----
        item {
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
                start = androidx.compose.ui.geometry.Offset(0f, 0f), end = androidx.compose.ui.geometry.Offset(900f, 450f),
            )
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxWidth().androidx_clip(MaterialTheme.shapes.large).androidx_background(brush).padding(com.travelmate.app.ui.theme.Space.L),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(com.travelmate.app.ui.theme.Space.S)) {
                    val me by db.groups().profile().collectAsState(initial = null)
                    val first = com.travelmate.app.ui.Welcome.firstName(me?.name)
                    Row(Modifier.fillMaxWidth().androidx_clickable { onOpen("More", "MyDetails") }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(com.travelmate.app.ui.theme.Space.M)) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(40.dp).androidx_clip(androidx.compose.foundation.shape.CircleShape).androidx_background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0x55FFFFFF), androidx.compose.ui.graphics.Color(0x22FFFFFF)))),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (first.isNotEmpty()) Text(first.take(1).uppercase(), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleLarge)
                            else Icon(Icons.Filled.Person, null, tint = androidx.compose.ui.graphics.Color.White)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(if (first.isNotEmpty()) "$greeting, $first" else greeting, style = MaterialTheme.typography.headlineSmall, color = androidx.compose.ui.graphics.Color.White, maxLines = 2)
                            Text(
                                java.time.ZonedDateTime.ofInstant(nowI, here).format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM")) + (countryName?.let { " · $flag $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color(0xCCFFFFFF), maxLines = 2,
                            )
                        }
                    }
                    // the two clocks as one quiet line (was two tiles): where you are, and home if saved
                    val hz = homeZoneNow
                    val clockParts: @Composable () -> Unit = {
                        Text(com.travelmate.app.logic.HomeClock.city(here.id) + " " + com.travelmate.app.logic.HomeClock.time(nowI, here, h24), style = MaterialTheme.typography.titleMedium, color = androidx.compose.ui.graphics.Color.White)
                        if (homeSavedNow && hz != null) Text("Home " + com.travelmate.app.logic.HomeClock.time(nowI, hz, h24), style = MaterialTheme.typography.bodyMedium, color = androidx.compose.ui.graphics.Color(0xCCFFFFFF))
                        else Text("+ Add home time", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    // with very large text the two parts stack instead of breaking mid-phrase
                    if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f)
                        Column(Modifier.fillMaxWidth().androidx_clickable { showHomeSetup = true }.defaultMinSize(minHeight = 48.dp), verticalArrangement = Arrangement.spacedBy(com.travelmate.app.ui.theme.Space.Xs)) { clockParts() }
                    else Row(Modifier.fillMaxWidth().androidx_clickable { showHomeSetup = true }.defaultMinSize(minHeight = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(com.travelmate.app.ui.theme.Space.M)) { clockParts() }
                }
            }
        }

        // ---- the app closed unexpectedly last time ----
        if (crashNote == true) item {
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
                                    runCatching { lang.download(first, allowMobileData = !OfflinePrefs.wifiOnly(ctx)) }
                                        .onSuccess { say("✓ ${LangData.name(first)} pack ready") }
                                        .onFailure { say("Could not download ${LangData.name(first)}. " + com.travelmate.app.logic.Friendly.why(it, "the download")) }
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

        // ---- the cards, in the order the traveller chose (Edit home). Cards below the fold are only built when scrolled to. ----
        // (the separate "Get ready" download card is gone from Home: the trip hero below leads to the Ready page, which holds the download button)
        val renderCard: androidx.compose.foundation.lazy.LazyListScope.(com.travelmate.app.logic.HomeCards.Card) -> Unit = { card -> when (card) {

        // ---- the trip hero ----
        com.travelmate.app.logic.HomeCards.Card.TRIP -> item {
          Column(verticalArrangement = Arrangement.spacedBy(com.travelmate.app.ui.theme.Space.Between)) {
            HomeTripHero(
                trip = activeTrip, today = today, summary = readyChecks?.let { com.travelmate.app.logic.TripReadiness.summary(it) }, flag = activeTrip?.let { ArrivalLogic.flag(it.country) }.orEmpty(),
                onOpenTrip = { onOpen("Trip", "TripHub") }, onStart = { TripUi.startForm = true; onOpen("Trip", "Trips") },
                onPrimary = when (phase) {
                    com.travelmate.app.logic.TripPhase.BEFORE -> ({ onOpen("Trip", "Ready") })
                    com.travelmate.app.logic.TripPhase.ON -> ({ onOpen("Trip", "Back") })
                    com.travelmate.app.logic.TripPhase.AFTER -> ({ TripUi.startForm = true; onOpen("Trip", "Trips") })
                },
            )
            // what can be deleted from the phone after a past trip (the card only appears when there is something)
            // one line of money under the hero on the trip (the full Money card sits under "More on Home")
            if (com.travelmate.app.logic.HomeCards.showMoneyLine(phase, activeTrip != null, com.travelmate.app.logic.HomeCards.Card.MONEY in order)) {
                val hasExp = loaded && spend[4] > 0.0
                HomeMoneyLine(com.travelmate.app.logic.HomeCards.moneyLineText(hasExp, com.travelmate.app.logic.HomeCards.moneyLine(spend[3], spend[2], tripBudget, home))) { onOpen("Money", "Expenses") }
            }
            if (maps != null) FreeUpCard(lang, maps)
          }
        }

        // ---- 2. Do it now: one-tap shortcuts (never waits for the database) ----
        com.travelmate.app.logic.HomeCards.Card.SHORTCUTS -> item {
            HomeSection("Do it now", "Edit shortcuts") { editing = true }
            ShortcutGrid(shown) { tap(it) }
        }

        // ---- Today: the next three things of the trip, plus the saved weather ----
        com.travelmate.app.logic.HomeCards.Card.TODAY -> if (activeTrip != null && phase != com.travelmate.app.logic.TripPhase.AFTER) { item {
            val zoneNote = if (activeTrip != null && !com.travelmate.app.logic.PlanLogic.sameClock(tripZone, zone, java.time.Instant.now()))
                "Times are in ${com.travelmate.app.logic.HomeClock.city(tripZone.id)} time (${com.travelmate.app.logic.PlanLogic.offsetText(tripZone, java.time.Instant.now())})" else ""
            HomeTodayCard(
                items = agendaPair?.first, weather = agendaPair?.second.orEmpty(), hasTrip = activeTrip != null, zoneNote = zoneNote,
                onOpenPlan = { onOpen("Trip", "Plan") }, onStart = { TripUi.startForm = true; onOpen("Trip", "Trips") },
            )
        }
        item { PhraseOfTheDay(lang, activeTrip?.country, today) }
        }

        // ---- 3. Next up ----
        com.travelmate.app.logic.HomeCards.Card.NEXT -> item {
            val minutes = nextEvent?.let { (it.timeMillis - nowMs) / 60_000L }
            val daysTo = nextEvent?.let { java.time.temporal.ChronoUnit.DAYS.between(today, java.time.Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate()) }
            AppCard(title = "Next up", accent = MaterialTheme.colorScheme.secondaryContainer) {
                if (!loaded) Text("Loading your plan…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else if (nextEvent == null || minutes == null || daysTo == null) {
                    Text("Nothing planned yet.", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { onOpen("Trip", "Plan") }, Modifier.defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) { Text("Plan something") }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(nextEvent.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 2)
                        Text(com.travelmate.app.logic.HomePlan.countdown(minutes, daysTo), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(timeFmt.format(Date(nextEvent.timeMillis)) + (nextEvent.placeName?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium)
                    // when to leave: from where the phone last saw you (or the hotel) to the place; no network, no live traffic
                    val refPoint = produceStateOnce { Where.lastKnown(ctx)?.point }.value ?: hotel?.let { com.travelmate.app.logic.LatLon(it.lat, it.lon) }
                    val lat = nextEvent.lat; val lon = nextEvent.lon
                    if (lat != null && lon != null && refPoint != null && minutes > -30) {
                        val d = com.travelmate.app.logic.Geo.distanceKm(refPoint.lat, refPoint.lon, lat, lon) * 1000.0
                        Text(com.travelmate.app.logic.LeaveBy.describe(com.travelmate.app.logic.LeaveBy.estimate(d, nextEvent.timeMillis), shortFmt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (lat != null && lon != null) {
                        OutlinedButton(onClick = { RouteBus.request = RouteRequest(nextEvent.placeName ?: nextEvent.title, lat, lon); onOpen("Explore", "Maps") }, Modifier.fillMaxWidth().defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) { Icon(Icons.Filled.Navigation, null); Text("  Directions") }
                        TextButton(onClick = { onOpen("Trip", "Plan") }) { Text("Open my plan") }
                    } else OutlinedButton(onClick = { onOpen("Trip", "Plan") }, Modifier.fillMaxWidth().defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) { Text("Open my plan") }
                }
            }
        }

        // ---- money today against the budget (read only, from the trip's expense heading) ----
        com.travelmate.app.logic.HomeCards.Card.MONEY -> item {
            val budget = tripBudget
            HomeMoneyCard(
                line = com.travelmate.app.logic.HomeCards.moneyLine(spend[3], spend[2], budget, home), fraction = com.travelmate.app.logic.HomeCards.budgetFraction(spend[2], budget),
                hasExpenses = loaded && spend[4] > 0.0, onOpenMoney = { onOpen("Money", "Expenses") }, onAdd = { ExpenseBus.focusAdd = true; onOpen("Money", "Expenses") },
            )
        }

        // ---- offline readiness chips: maps, language, contacts, each with its one-tap fix ----
        com.travelmate.app.logic.HomeCards.Card.OFFLINE -> item {
            if (maps != null && ai != null) {
                val tc = rememberTravelContext(db, lang, maps, rates, ai, country)
                val contactsN by db.contacts().all().collectAsState(initial = null)
                val missing = tc.missingLanguage
                HomeOfflineChips(listOf(
                    OfflineChip("Offline map", tc.offline.mapAreas > 0) { onOpen("Explore", "Maps") },
                    OfflineChip(if (missing != null) "${LangData.name(missing)} pack" else "Language pack", missing == null) { onOpen("More", "Languages") },
                    OfflineChip("Contact",(contactsN?.size ?: 1) > 0) { onOpen("More", "Safety") },
                ))
            }
        }

        // ---- 4. Around you now: from the places already saved on the phone. Nothing is fetched here. ----
        com.travelmate.app.logic.HomeCards.Card.AROUND -> item {
            val placesSaved by db.places().all().collectAsState(initial = emptyList())
            val picks by androidx.compose.runtime.produceState<Pair<List<com.travelmate.app.logic.HomePlan.Near>, Boolean>?>(null, placesSaved, hotel) {
                value = withContext(Dispatchers.IO) {
                    val fix = Where.lastKnown(ctx)?.point
                    val ref = fix ?: hotel?.let { com.travelmate.app.logic.LatLon(it.lat, it.lon) }
                    if (ref == null) emptyList<com.travelmate.app.logic.HomePlan.Near>() to false
                    else {
                        val area = com.travelmate.app.nearby.AreaPlaces.placesAt(com.travelmate.app.nearby.AreaPlacesStore(ctx).all(), ref.lat, ref.lon)
                        val all = if (area.isEmpty()) placesSaved else com.travelmate.app.nearby.Nearby.merge(area, placesSaved)
                        com.travelmate.app.logic.HomePlan.around(all, { com.travelmate.app.logic.Nav.distanceM(ref, com.travelmate.app.logic.LatLon(it.lat, it.lon)) }) to true
                    }
                }
            }
            HomeSection("Near me")
            AppCard {
                val p = picks
                if (p == null) Text("Looking at the places saved on this phone…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else if (p.first.isEmpty()) {
                    Text(if (p.second) "No saved places here yet." else "Allow location or save your hotel, and saved places will show here.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { NearbyBus.category = "FOOD"; onOpen("Explore", "Nearby") }, Modifier.fillMaxWidth().defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) { Text("Find places near me") }
                    com.travelmate.app.ui.theme.HintText("Opens Nearby. Nothing is looked up until you press Update there.")
                } else {
                    p.first.forEach { n ->
                        AroundRow(n.place.name.ifBlank { com.travelmate.app.nearby.Nearby.labels[n.place.category] ?: "Place" }, com.travelmate.app.nearby.Nearby.labels[n.place.category] ?: "", com.travelmate.app.logic.HomePlan.distance(n.meters)) {
                            NearbyBus.category = n.place.category; NearbyBus.openId = n.place.id; onOpen("Explore", "Nearby")
                        }
                    }
                    TextButton(onClick = { onOpen("Explore", "Nearby") }) { Text("See all nearby places") }
                }
            }
        }

        // ---- 5. Ready to go: what is missing, each with a one-tap fix ----
        com.travelmate.app.logic.HomeCards.Card.READY -> item {
            val tc = if (maps != null && ai != null) rememberTravelContext(db, lang, maps, rates, ai, country) else null
            val contacts by db.contacts().all().collectAsState(initial = null)
            val daysLeft = soonest?.expiryDay?.let { com.travelmate.app.logic.ExpiryLogic.daysLeft(it, today) }
            val items = com.travelmate.app.logic.HomePlan.sorted(com.travelmate.app.logic.HomePlan.ready(com.travelmate.app.logic.HomePlan.ReadyInput(
                mapAreas = tc?.offline?.mapAreas ?: 1, hotelSaved = hotel != null,
                missingLanguageName = tc?.missingLanguage?.let { LangData.name(it) },
                contacts = contacts?.size ?: 1, soonestDocTitle = soonest?.title, soonestDocDaysLeft = daysLeft,
                spentToday = spentToday, dailyLimit = com.travelmate.app.logic.Allowance.decode(trip.allowance).dailyHome, budget = tripBudget, spentTotal = spentTotal, home = home,
            )))
            HomeSection("Ready to go")
            AppCard {
                val todo = items.count { !it.ok }
                Text(if (todo == 0) "All set. Everything important is ready." else "Next step  ·  ${items.count { it.ok }} of ${items.size} ready", style = MaterialTheme.typography.titleSmall, color = if (todo == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                // one thing to fix at a time (a new phone is not a wall of warnings), what is fine in one quiet line
                val problems = items.filter { !it.ok }
                problems.take(1).forEach { it0 -> ReadyRow(it0) { onOpen(it0.fixGroup ?: "Home", it0.fixSub ?: "Home") } }
                if (problems.size > 1) TextButton(onClick = { onOpen("Trip", "Ready") }, Modifier.defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) { Text("${problems.size - 1} more to check") }
                val fine = items.filter { it.ok }
                if (fine.isNotEmpty()) Text((if (problems.isEmpty()) "" else "Fine: ") + fine.joinToString(". ") { it.text }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // ---- 6. Safety row ----
        com.travelmate.app.logic.HomeCards.Card.SAFETY -> item {
            // while the trip is on, the trip country's numbers (a roaming SIM can report the home country); before and after it, the phone's own region
            val safetyCountry = if (phase == com.travelmate.app.logic.TripPhase.ON) activeTrip?.country?.takeIf { it.isNotBlank() } ?: country else country
            val safetyName = safetyCountry?.takeIf { it.isNotBlank() }?.let { LangData.countryName(it) }
            val numbers = EmergencyData.forCountry(safetyCountry).take(2)
            val contacts by db.contacts().all().collectAsState(initial = emptyList())
            val me by db.groups().profile().collectAsState(initial = null)
            HomeSection("Safety${safetyName?.let { " · $it" } ?: ""}")
            AppCard {
                numbers.forEach { n ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${n.label}: ${n.number}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = { Launch.dial(ctx, n.number) }, Modifier.defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) { Icon(Icons.Filled.Call, null); Text("  Call") }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(com.travelmate.app.ui.theme.Space.S)) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            val c = contacts.firstOrNull(); val f = Where.lastKnown(ctx)
                            if (c == null || f == null) onOpen("More", "SOS")
                            else {
                                val age = (System.currentTimeMillis() - f.timeMillis) / 60_000L
                                val body = com.travelmate.app.logic.SosLogic.smsBody(f.lat, f.lon, f.accuracyM, age, me?.name.orEmpty())
                                if (Launch.start(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse(com.travelmate.app.logic.SosLogic.smsTarget(c.phone))).putExtra("sms_body", body), "no sms app") != null) onOpen("More", "SOS")
                            }
                        },
                        Modifier.weight(1f).defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch),
                    ) { Text("Share my location", maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    androidx.compose.material3.OutlinedButton(onClick = { onOpen("More", "SOS") }, Modifier.weight(1f).defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) { Text("Medical card", maxLines = 2) }
                }
                TextButton(onClick = { onOpen("More", "Safety") }) { Text("More numbers and help card") }
            }
        }

        // ---- kind of trip: changes the suggested shortcuts, tips and text size ----
        com.travelmate.app.logic.HomeCards.Card.MODE -> item { TravelModeRow(mode) { m -> mode = m; trip.mode = m } }

        // ---- 7. This month: a short idea for the next trip ----
        com.travelmate.app.logic.HomeCards.Card.MONTH -> item {
            val ideas by androidx.compose.runtime.produceState<List<String>>(emptyList()) {
                value = withContext(Dispatchers.Default) {
                    val m = LocalDate.now().monthValue
                    com.travelmate.app.logic.Destinations.bestIn(DestinationData.get(ctx), m).take(3).map { it.name }
                }
            }
            HomeSection("This month", "See all") { onOpen("Explore", "Seasons") }
            AppCard {
                if (ideas.isEmpty()) Text("Ideas for ${com.travelmate.app.logic.Destinations.monthName(LocalDate.now().monthValue)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Text("Best in ${com.travelmate.app.logic.Destinations.monthName(LocalDate.now().monthValue)}: " + ideas.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
            }
        }

        // ---- rarely used: what works now, tips, battery saver ----
        com.travelmate.app.logic.HomeCards.Card.TIPS -> if (maps != null && ai != null) item {
            CollapsibleCard("Tips and battery saver", "More options: tips, battery saver, what works now") {
                val tc = rememberTravelContext(db, lang, maps, rates, ai, country)
                val caps = remember(tc.online, tc.offline, tc.notificationsOn, tc.keyForAiSaved) { com.travelmate.app.logic.Capabilities.evaluate(tc) }
                mode.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                caps.forEach { c ->
                    val mark = when (c.status) { com.travelmate.app.logic.Status.READY -> "✓"; com.travelmate.app.logic.Status.LIMITED -> "~"; else -> "✗" }
                    Text("$mark ${c.name}: ${c.detail}", style = MaterialTheme.typography.bodySmall)
                }
                Text("Battery saver", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(com.travelmate.app.logic.LowPowerLogic.AUTO, com.travelmate.app.logic.LowPowerLogic.ON, com.travelmate.app.logic.LowPowerLogic.OFF)) { m ->
                        androidx.compose.material3.FilterChip(selected = lpMode == m, onClick = { lpMode = m; trip.lowPower = m }, label = { Text(com.travelmate.app.logic.LowPowerLogic.label(m)) })
                    }
                }
                Text("Auto turns on at 20% battery or less, when not charging.", style = MaterialTheme.typography.bodySmall)
            }
        }

        } }
        // one line when something needs attention now (low battery, a plan about to start, offline with no map); nothing most of the time
        if (maps != null && ai != null) item(key = "home-suggestion") { HomeSuggestion(rememberTravelContext(db, lang, maps, rates, ai, country), onOpen) }
        order.forEach { renderCard(it) }
        // the cards most travellers do not need every day wait here, one tap away; nothing is removed
        if (moreCards.isNotEmpty()) {
            item {
                TextButton(onClick = { moreOpen = !moreOpen }, Modifier.fillMaxWidth().defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) {
                    Text(if (moreOpen) "Hide the extra cards" else "More on Home")
                }
            }
            if (moreOpen) moreCards.forEach { renderCard(it) }
        }

        item {
            TextButton(onClick = { editingHome = true }, Modifier.fillMaxWidth().defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch)) { Text("Edit home: reorder or hide cards") }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}

/** What the harmless look-alike (decoy) Home shows: the same plain cards as before, nothing from the real trip. */
@Composable
private fun DecoyHome(db: AppDb, rates: RateStore, country: String?, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val eventsN by db.events().all().collectAsState(initial = null)
    val expensesN by db.expenses().all().collectAsState(initial = null)
    val docsN by db.documents().all().collectAsState(initial = null)
    val loaded = eventsN != null && expensesN != null && docsN != null
    val events = eventsN.orEmpty(); val expenses = expensesN.orEmpty(); val docs = docsN.orEmpty()
    val today = rememberToday()
    val timeFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val countryName = country?.takeIf { it.isNotBlank() }?.let { LangData.countryName(it) }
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
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            val brush = androidx.compose.ui.graphics.Brush.linearGradient(com.travelmate.app.ui.theme.Brand.HeroGradient, start = androidx.compose.ui.geometry.Offset(0f, 0f), end = androidx.compose.ui.geometry.Offset(900f, 450f))
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(top = 4.dp).androidx_clip(MaterialTheme.shapes.large).androidx_background(brush).padding(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Your trip", style = MaterialTheme.typography.headlineSmall, color = androidx.compose.ui.graphics.Color.White)
                    Text(timeFmt.format(Date()), style = MaterialTheme.typography.bodyMedium, color = androidx.compose.ui.graphics.Color(0xCCFFFFFF))
                    if (countryName != null) Pill("${ArrivalLogic.flag(country)} $countryName", color = androidx.compose.ui.graphics.Color(0x33FFFFFF), onColor = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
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
        item { QuickAction("Add expense", Icons.Filled.Mic, Modifier.fillMaxWidth()) { onOpen("Money", "Expenses") } }
        if (!loaded) item { Text("Loading your trip…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (loaded) {
            item {
                AppCard(title = "Trip spending") {
                    if (expenses.isEmpty()) Text("No expenses yet. Tap Add expense and just say what you spent.", style = MaterialTheme.typography.bodyMedium)
                    else {
                        Text("${CurrencyLogic.format(converted, home)} $home", style = MaterialTheme.typography.headlineSmall)
                        Text("${expenses.size} expense${if (expenses.size == 1) "" else "s"}" + if (unconverted > 0) " · $unconverted need exchange rates (Money tab)" else "", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                AppCard(title = "Documents") {
                    if (soonest == null) Text(if (docs.isEmpty()) "Store your passport and tickets, and get a reminder before they expire." else "No expiry dates set.", style = MaterialTheme.typography.bodyMedium)
                    else {
                        val status = ExpiryLogic.status(soonest.expiryDay, today)
                        Text(soonest.title, style = MaterialTheme.typography.titleMedium)
                        Text(ExpiryLogic.describe(soonest.expiryDay, today), color = if (status == ExpiryLogic.Status.URGENT || status == ExpiryLogic.Status.EXPIRED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }
                    TextButton(onClick = { onOpen("Trip", "Docs") }) { Text("Open documents") }
                }
            }
        }
        item {
            val numbers = EmergencyData.forCountry(country).take(2)
            AppCard(title = "Emergency${countryName?.let { " · $it" } ?: ""}") {
                numbers.forEach { n ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${n.label}: ${n.number}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = { Launch.dial(ctx, n.number) }) { Icon(Icons.Filled.Call, null); Text("  Call") }
                    }
                }
                TextButton(onClick = { onOpen("More", "Safety") }) { Text("More numbers and help card") }
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}

/** Runs [block] once, off the main thread, so the first frame never waits for it. */
@Composable
private fun <T> produceStateOnce(block: () -> T): androidx.compose.runtime.State<T?> =
    androidx.compose.runtime.produceState<T?>(null) { value = withContext(Dispatchers.IO) { block() } }

/** How often each shortcut was tapped, for "most used first". Kept on the phone only (not in the backup). */
private object UseCounts {
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences("tm_shortcut_use", Context.MODE_PRIVATE)
    fun read(ctx: Context): Map<String, Int> = Shortcuts.parseCounts(p(ctx).getString("counts", ""))
    fun bump(ctx: Context, key: String) { p(ctx).edit().putString("counts", Shortcuts.encodeCounts(Shortcuts.bump(read(ctx), key))).apply() }
}

/** A tile on the decoy dashboard: a round coloured icon above the name, on a soft card. */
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
