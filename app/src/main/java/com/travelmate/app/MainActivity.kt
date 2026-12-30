package com.travelmate.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.ai.AiGateway
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.DocStore
import com.travelmate.app.docs.ExpiryNotifier
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.money.RateStore
import com.travelmate.app.security.PinDelay
import com.travelmate.app.security.PinResult
import com.travelmate.app.security.PinStore
import com.travelmate.app.talk.SessionChat
import com.travelmate.app.ui.CameraScreen
import com.travelmate.app.ui.NavData
import com.travelmate.app.ui.Dest
import com.travelmate.app.ui.theme.Space
import androidx.compose.material.icons.filled.Luggage
import com.travelmate.app.ui.ConversationScreen
import com.travelmate.app.ui.CurrencyScreen
import com.travelmate.app.ui.DocumentsScreen
import com.travelmate.app.ui.ExpensesScreen
import com.travelmate.app.ui.GuideScreen
import com.travelmate.app.ui.HomeScreen
import com.travelmate.app.ui.MapScreen
import com.travelmate.app.ui.SafetyScreen
import com.travelmate.app.ui.ScheduleScreen
import com.travelmate.app.ui.SettingsScreen
import com.travelmate.app.ui.TranslateScreen
import com.travelmate.app.ui.VaultScreen
import com.travelmate.app.ui.purgeOldTranscripts
import com.travelmate.app.ui.theme.TravelTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** LOCKED = nothing shown. REAL = your data. DECOY = harmless look-alike opened by the duress PIN. */
private typealias Mode = com.travelmate.app.security.LockMode

/** One bottom-bar group and the sub-screens inside it. */
private class Group(val name: String, val icon: ImageVector, val subs: List<String>)

class MainActivity : FragmentActivity() {

    // survives turning the phone and similar re-creations (no new PIN prompt), not a process restart
    private val lockSession: com.travelmate.app.security.LockSession by viewModels()
    private var mode: Mode
        get() = lockSession.mode
        set(v) { lockSession.mode = v }
    private var message by mutableStateOf("")
    private lateinit var pins: PinStore

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        pins = PinStore(this)
        com.travelmate.app.security.LockGrace.load(this)
        // Blocks screenshots and hides the app preview in the recent-apps list (installed versions only).
        if (!BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        // Debug builds only (never in the APK you install): lets automated tests open the app without the lock screen.
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("tm_skip_lock", false) == true) mode = Mode.REAL
        com.travelmate.app.ui.SharedIn.take(intent)
        com.travelmate.app.ui.OpenRequest.take(intent)
        com.travelmate.app.ui.TripLink.take(this, intent)

        com.travelmate.app.ui.theme.ThemePrefs.load(this)
        setContent {
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val dark = !(BuildConfig.DEBUG && intent?.getBooleanExtra("debug_light", false) == true) && com.travelmate.app.ui.theme.ThemePrefs.isDark(com.travelmate.app.ui.theme.ThemePrefs.current, systemDark)
            // dark icons in the status and navigation bars when the page is light, so the clock and battery stay readable
            val barView = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect {
                val c = androidx.core.view.WindowCompat.getInsetsController(window, barView)
                c.isAppearanceLightStatusBars = !dark; c.isAppearanceLightNavigationBars = !dark
            }
            TravelTheme(dark = dark) {
                // Target SDK 35 draws apps edge to edge: keep every screen clear of the status bar, the navigation bar, a camera cut-out and the keyboard,
                // while the background colour still fills the space behind the bars.
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = MaterialTheme.colorScheme.background) {
                        if (mode == Mode.LOCKED) LockScreen() else Shell(decoy = mode == Mode.DECOY)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.travelmate.app.ui.SharedIn.take(intent)
        com.travelmate.app.ui.OpenRequest.take(intent)
        com.travelmate.app.ui.TripLink.take(this, intent)
    }

    /** Lock again whenever the app leaves the screen, and forget what you said in the conversation. */
    /** Remembers when the app left the screen. It locks when you come back after the grace period (see LockGrace), not before. */
    override fun onStop() {
        super.onStop()
        val now = android.os.SystemClock.elapsedRealtime()
        lockSession.onStop(now, com.travelmate.app.security.LockGrace.externalActive(now))
        com.travelmate.app.widget.NextPlanWidget.refreshAll(this)          // the home-screen Next plan widget follows the plan you just edited
        // keeps the lock-screen emergency card (only when switched on) in step with the medical card and contacts; real mode only, never the decoy
        if (mode == Mode.REAL && com.travelmate.app.data.KitStore(this).cardOn) {
            val app = applicationContext
            lifecycleScope.launch(Dispatchers.IO) { runCatching { com.travelmate.app.ui.KitSync.resync(app, AppDb.get(app)) } }
        }
    }

    override fun onStart() {
        super.onStart()
        if (lockSession.onStart(android.os.SystemClock.elapsedRealtime())) SessionChat.clear()
        if (mode == Mode.LOCKED && !pins.hasMain()) authenticate()
    }

    override fun onResume() {
        super.onResume()
        lockSession.onResume()
    }

    /** Device fingerprint / face / PIN. Used only when no app PIN is set. */
    private fun authenticate() {
        val allowed = BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            // Refuse to open private data on a phone with no screen lock at all.
            message = "Set a screen lock (PIN, pattern or fingerprint) in phone Settings to use this app."
            return
        }
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    mode = Mode.REAL; message = ""
                }
                override fun onAuthenticationError(code: Int, err: CharSequence) { message = err.toString() }
            })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Travel Buddy")
                .setAllowedAuthenticators(allowed)
                .build()
        )
    }

    private fun submitPin(pin: String) {
        if (pins.delayRemainingMs() > 0L) { message = "Too many wrong PINs. Wait ${PinDelay.describe(pins.delayRemainingMs())}."; return }
        when (pins.check(pin)) {
            PinResult.MAIN -> { pins.resetFailures(); message = ""; mode = Mode.REAL }
            PinResult.DURESS -> {
                // Looks exactly like a normal unlock. The failure counter is reset so nothing seems odd.
                pins.resetFailures(); message = ""; mode = Mode.DECOY
            }
            PinResult.WRONG -> {
                if (pins.recordFailure()) {
                    lifecycleScope.launch {
                        withContext(Dispatchers.IO) { AppDb.wipeReal(applicationContext) }
                        pins.resetFailures()
                        message = "Too many wrong PINs. Data erased."
                    }
                } else {
                    val wait = pins.registerDelayFailure()
                    message = if (wait > 0L) "Too many wrong PINs. Wait ${PinDelay.describe(wait)}." else "Wrong PIN."
                }
            }
        }
    }

    @Composable
    private fun LockScreen() {
        var pin by remember { mutableStateOf("") }
        // the wait after too many wrong PINs, counted down on screen; it is saved, so closing the app does not skip it
        var waitMs by remember { mutableStateOf(if (pins.hasMain()) pins.delayRemainingMs() else 0L) }
        LaunchedEffect(message) {
            waitMs = if (pins.hasMain()) pins.delayRemainingMs() else 0L
            while (waitMs > 0L) {
                kotlinx.coroutines.delay(1000)
                waitMs = pins.delayRemainingMs()
                if (waitMs <= 0L) message = ""
            }
        }
        Column(
            // scrolls and lifts above the keyboard: on a small phone, in landscape or with large text the Unlock button must never be hidden (audit UX-012)
            Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).imePadding().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 16.dp))
            Text("Travel Buddy", style = MaterialTheme.typography.headlineMedium)
            Text("Locked", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (pins.hasMain()) {
                OutlinedTextField(
                    pin, { pin = it.filter(Char::isDigit).take(12) }, label = { Text("PIN") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true,
                    // a number keypad with a Done key that unlocks (audit UX-035), instead of a full text keyboard with no way to submit
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (waitMs <= 0L && pin.isNotEmpty()) { val p = pin; pin = ""; submitPin(p) } }),
                    modifier = Modifier.padding(top = 20.dp), enabled = waitMs <= 0L,
                )
                Button(onClick = { val p = pin; pin = ""; submitPin(p) }, Modifier.padding(top = 12.dp), enabled = waitMs <= 0L) { Text("Unlock") }
                if (waitMs > 0L) Text("Try again in ${PinDelay.describe(waitMs)}", Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error)
            } else {
                Button(onClick = { authenticate() }, Modifier.padding(top = 20.dp)) { Text("Unlock") }
            }
            if (message.isNotEmpty()) Text(message, Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error)
        }
    }

    /** The short wait while the saved data opens: the gold compass on the dark background, like the lock screen. */
    @Composable
    private fun DbLoading() {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Explore, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 16.dp))
            Text("Travel Buddy", style = MaterialTheme.typography.headlineMedium)
            Text("Opening your data…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    /** Shown instead of a crash when the saved data cannot be opened. Nothing is erased unless the traveller confirms. */
    @Composable
    private fun RecoveryScreen(reason: String, retry: () -> Unit) {
        var confirm by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).imePadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("Your data could not be opened", style = MaterialTheme.typography.headlineSmall)
            Text(reason, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
            Text("This can happen after restoring the phone or resetting its security. Nothing has been deleted. If you have a backup file, you can restore it afterwards in Menu > Backup and security.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Button(onClick = retry, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Try again") }
            if (!confirm) androidx.compose.material3.OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Start fresh…") }
            else {
                Text("This permanently erases the unreadable data on this phone and starts an empty, encrypted copy. It cannot be undone.", Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error)
                androidx.compose.material3.Button(onClick = { AppDb.recover(this@MainActivity, false); retry() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Yes, erase and start fresh") }
                androidx.compose.material3.TextButton(onClick = { confirm = false }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
            }
        }
    }

    @Composable
    private fun Shell(decoy: Boolean) {
        // Open the data first. A damaged file or a lost key must never crash the app on every launch.
        // Opening the encrypted file takes a moment, so it happens off the main thread behind a short loading screen. The database is a
        // process-level singleton (AppDb), so turning the phone finds it already open and shows no loading at all.
        var problem by remember(decoy) { mutableStateOf<String?>(null) }
        var ready by remember(decoy) { mutableStateOf(AppDb.isReady(decoy)) }
        var attempt by remember(decoy) { mutableIntStateOf(0) }
        LaunchedEffect(decoy, attempt) {
            if (!ready) {
                problem = withContext(Dispatchers.IO) {
                    var p = AppDb.probe(applicationContext, decoy)
                    if (p != null && decoy) { AppDb.recover(applicationContext, true); p = AppDb.probe(applicationContext, true) }          // the decoy holds nothing real, so it may rebuild itself
                    p
                }
                ready = true
            }
        }
        if (!ready) { DbLoading(); return }
        if (problem != null) { RecoveryScreen(problem!!) { ready = false; attempt++ }; return }
        val db = remember(decoy) { AppDb.get(this, decoy) }
        // First run: ask who the traveller is once, on the front page, instead of burying it in settings. Never shown in the decoy.
        var showWelcome by remember(decoy) { mutableStateOf<Boolean?>(if (decoy || com.travelmate.app.ui.Welcome.done(this)) false else null) }
        if (showWelcome == null) LaunchedEffect(Unit) { showWelcome = db.groups().profileNow() == null }
        if (showWelcome == null) return
        if (showWelcome == true) { com.travelmate.app.ui.WelcomeScreen(db) { showWelcome = false }; return }
        val lang = remember { LangManager(this) }
        val maps = remember { MapOffline(this) }
        val rateStore = remember(decoy) { RateStore(this, decoy) }          // the decoy gets its own in-memory home currency and pairs
        val docStore = remember(decoy) { DocStore(this, decoy) }
        val aiSettings = remember { AiSettings(this) }
        val gateway = remember { AiGateway(this, aiSettings) }
        var destinationId by rememberSaveable { mutableStateOf<String?>(null) }         // a destination to open straight away in Destinations
        var pickupName by rememberSaveable { mutableStateOf<String?>(null) }            // the traveller name from an imported trip, for the Pickup name card
        var plannerIso by rememberSaveable { mutableStateOf<String?>(null) }            // a country to show first in the Trip planner

        // The decoy offers only features that cannot touch real data (it keeps its own small layout).
        val groups = remember(decoy) {
            if (decoy) listOf(
                Group("Home", Icons.Filled.Home, listOf("Home")),
                Group("Money", Icons.Filled.AccountBalanceWallet, listOf("Expenses", "Currency")),
                Group("Trip", Icons.Filled.Explore, listOf("Plan", "Docs")),
                Group("More", Icons.Filled.MoreHoriz, listOf("Safety", "Vault")),
            ) else listOf(
                // Four tabs. Phrases, History and Emergency are one row on every Translate page, Destinations and This month are one Places page, everything about your own trip is on
                // the Trip page, and the rest (notes, packs, safety, settings) is in the Menu in the top bar. See docs/NAVIGATION.md.
                Group(NavData.HOME, Icons.Filled.Home, NavData.subsOf(NavData.HOME)),
                Group(NavData.TRANSLATE, Icons.Filled.Translate, NavData.translateSubs),
                Group(NavData.EXPLORE, Icons.Filled.Explore, NavData.exploreSubs),
                Group(NavData.MONEY, Icons.Filled.AccountBalanceWallet, NavData.moneySubs),
            )
        }
        val modeNow by com.travelmate.app.ui.ModeBus.mode
        val tripMode = modeNow ?: com.travelmate.app.ui.TripState(this).mode
        var g by rememberSaveable(decoy) { mutableIntStateOf(0) }
        var s by rememberSaveable(decoy) { mutableIntStateOf(0) }
        // Pages open on top of the current tab (Menu, Search, Assistant, a page from the Trip list, a Menu page), oldest first, kept as text
        // so they survive rotation. Back removes the last one. Empty = you are looking at the tab itself.
        var stackText by rememberSaveable(decoy) { mutableStateOf("") }
        val stack = if (stackText.isEmpty()) emptyList() else stackText.split(",")
        fun setStack(l: List<String>) { stackText = l.joinToString(",") }
        var placesMonth by rememberSaveable(decoy) { mutableStateOf(false) }       // Places page: false = all places, true = This month
        fun open(requested: String, sub: String) {
            if (decoy) {
                // the decoy: find the page by its own name, else by the group asked for
                val gi = groups.indexOfFirst { it.subs.contains(sub) }.takeIf { it >= 0 } ?: groups.indexOfFirst { it.name == requested }
                if (gi >= 0) { g = gi; s = groups[gi].subs.indexOf(sub).coerceAtLeast(0) }
                return
            }
            // pages that moved keep working from every old button: Phrases opens the phrasebook sheet, the taxi card is inside Take me back,
            // Destinations and This month are the Places page
            if (sub == "Phrases") com.travelmate.app.ui.QuickView.phrases = true
            if (sub == "Destinations") placesMonth = false
            if (sub == "Seasons") placesMonth = true
            when (val d = NavData.resolve(requested, sub)) {
                is Dest.Search -> setStack(listOf("Search"))
                is Dest.Tab -> { g = groups.indexOfFirst { it.name == d.group }.coerceAtLeast(0); s = groups[g].subs.indexOf(d.sub).coerceAtLeast(0); setStack(emptyList()) }
                is Dest.Page -> {
                    if (d.group != null) { g = groups.indexOfFirst { it.name == d.group }.coerceAtLeast(0); s = 0 }
                    setStack(listOf(d.page))
                }
            }
        }
        // one step into a page of the Menu, so Back returns to the Menu
        fun openFromMenu(page: String) = setStack(listOf("Menu", page))
        // one step into a page of the Trip list, so Back returns to the list
        fun openFromTrip(page: String) = setStack(listOf(NavData.TRIP_HUB, page))          // the trip page is under it, so Back returns to the trip page

        if (!decoy) LaunchedEffect(Unit) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            purgeOldTranscripts(applicationContext, db.transcripts())
            gateway.tidy()
            runCatching { com.travelmate.app.logic.Travels.autoLog(db.stays(), lang.currentCountry(), java.time.LocalDate.now().toEpochDay()) }
            if (com.travelmate.app.backup.Snapshots.due(applicationContext)) com.travelmate.app.backup.Snapshots.take(applicationContext, db)
            ExpiryNotifier.schedule(applicationContext)
            com.travelmate.app.docs.Sync.schedule(applicationContext)
            // make sure every upcoming plan still has its reminder (e.g. after a restart or a restored backup)
            com.travelmate.app.docs.EventReminders.rescheduleAll(applicationContext, db.events(), db.events().all().first())
        } }

        val country = lang.currentCountry()
        val homeCur = rateStore.homeCurrency
        // Re-read saved rates whenever the screen changes, so a fresh download shows up in the expense list.
        val rateMap = remember(g, s) { rateStore.rates() }
        val approx: (Long, String) -> String? = { minor, cur ->
            if (cur == homeCur) null
            else CurrencyLogic.convert(minor / 100.0, cur, homeCur, rateMap)?.let { "${CurrencyLogic.format(it, homeCur)} $homeCur" }
        }

        // A picture shared into the app goes to Docs for review (never into the decoy).
        val shared = com.travelmate.app.ui.SharedIn.pending
        LaunchedEffect(shared) {
            if (shared != null) { if (decoy) com.travelmate.app.ui.SharedIn.pending = null else open("Trip", "Docs") }
        }

        // A widget tap asks for a screen; the decoy ignores it.
        val requested = com.travelmate.app.ui.OpenRequest.pending
        LaunchedEffect(requested) {
            if (requested != null) { if (!decoy) open(requested.first, requested.second); com.travelmate.app.ui.OpenRequest.pending = null }
        }

        // "Hotels in ..." / "Flights to ..." on a Place or the Planner ask for the Flights and hotels page (never in the decoy)
        val compareAsk = com.travelmate.app.ui.CompareBus.pending
        LaunchedEffect(compareAsk) {
            if (compareAsk != null) { if (decoy) com.travelmate.app.ui.CompareBus.pending = null else if (stack.lastOrNull() != "Compare") {
                // opened from a Place or the Planner (Explore tab): stay on that tab so Back returns to the Place, not to the Trip tab
                if (groups[g].name == NavData.EXPLORE && stack.isEmpty()) setStack(listOf("Compare")) else open("Trip", "Compare")
            } }
        }

        val group = groups[g]
        val shownSubs = group.subs
        val tab = shownSubs[s.coerceIn(0, shownSubs.lastIndex)]
        // the page to show: a page opened on top of the tab, else the tab's own page
        val page = if (decoy) tab else (stack.lastOrNull() ?: tab)
        // Back steps out one level at a time: a page opened on top goes back to what was under it, a tab goes Home; only Home closes the app
        androidx.activity.compose.BackHandler(enabled = stack.isNotEmpty() || g != 0 || s != 0) {
            if (stack.isNotEmpty()) setStack(stack.dropLast(1)) else { g = 0; s = 0 }
        }

        // Senior mode makes all text larger. Other modes leave the phone's own setting alone.
        val baseDensity = androidx.compose.ui.platform.LocalDensity.current
        val scale = if (decoy) 1f else tripMode.textScale
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(baseDensity.density, baseDensity.fontScale * scale),
        ) {
        // a phone held sideways has little height: the four tabs move to a slim bar on the left instead of eating the bottom
        val cfg = androidx.compose.ui.platform.LocalConfiguration.current
        val sideRail = cfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && cfg.screenHeightDp < 500
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                if (decoy) {
                    // the decoy keeps its own plain tab row
                    if (shownSubs.size > 1) androidx.compose.runtime.key(g, shownSubs.size) {
                        val sel = s.coerceIn(0, shownSubs.lastIndex)
                        val indicator: @Composable (List<androidx.compose.material3.TabPosition>) -> Unit = { positions ->
                            if (sel in positions.indices) androidx.compose.material3.TabRowDefaults.SecondaryIndicator(
                                with(androidx.compose.material3.TabRowDefaults) { Modifier.tabIndicatorOffset(positions[sel]) },
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        androidx.compose.material3.TabRow(
                            selectedTabIndex = sel, containerColor = MaterialTheme.colorScheme.background, indicator = indicator,
                        ) {
                            shownSubs.forEachIndexed { i, label -> Tab(selected = s == i, onClick = { s = i }, text = { Text(label, maxLines = 1, softWrap = false) }) }
                        }
                    }
                } else com.travelmate.app.ui.AppTopBar(
                    title = if (g == 0) "Travel Buddy" else group.name,
                    backLabel = if (stack.isEmpty()) null else if (stack.size > 1) NavData.pageTitle(stack[stack.size - 2]) else if (stack[0] == "Search" || stack[0] == "Menu" || stack[0] == "Assistant") "Back" else NavData.pageTitle(tab),
                    onBack = { setStack(stack.dropLast(1)) },
                    showAsk = group.name == NavData.EXPLORE && stack.isEmpty(),
                    onAsk = { open("Explore", "Assistant") },
                    onSearch = { open("Home", "Search") },
                    extra = if (group.name == NavData.TRANSLATE && stack.isEmpty()) ({ com.travelmate.app.ui.WhisperTopIcon() }) else null,
                    showSos = page != "SOS",
                    onSos = { open("More", "SOS") },
                    onMenu = { if (page == "Menu") setStack(emptyList()) else open("More", "Menu") },
                )
            },
            bottomBar = {
                // the keyboard has its own room: the bar steps aside while typing
                val rootView = androidx.compose.ui.platform.LocalView.current
                var keyboardOpen by remember { mutableStateOf(false) }
                androidx.compose.runtime.DisposableEffect(rootView) {
                    val l = android.view.ViewTreeObserver.OnGlobalLayoutListener {
                        keyboardOpen = androidx.core.view.ViewCompat.getRootWindowInsets(rootView)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
                    }
                    rootView.viewTreeObserver.addOnGlobalLayoutListener(l)
                    onDispose { runCatching { rootView.viewTreeObserver.removeOnGlobalLayoutListener(l) } }      // a dead observer (view already detached) must not crash
                }
                if (!keyboardOpen && !sideRail) com.travelmate.app.ui.CapFontScale(1.1f) { NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    groups.forEachIndexed { i, gr ->
                        NavigationBarItem(selected = g == i, onClick = { g = i; s = 0; setStack(emptyList()) }, icon = { if (!decoy && gr.name == NavData.EXPLORE) com.travelmate.app.ui.LiveCompassIcon(androidx.compose.material3.LocalContentColor.current) else Icon(gr.icon, gr.name) }, label = { Text(gr.name, maxLines = 1, softWrap = false, fontSize = 11.sp) })
                    }
                } }
            },
        ) { pad ->
            androidx.compose.foundation.layout.Row(Modifier.padding(pad).fillMaxSize()) {
            if (sideRail) androidx.compose.material3.NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                groups.forEachIndexed { i, gr ->
                    androidx.compose.material3.NavigationRailItem(selected = g == i, onClick = { g = i; s = 0; setStack(emptyList()) }, icon = { if (!decoy && gr.name == NavData.EXPLORE) com.travelmate.app.ui.LiveCompassIcon(androidx.compose.material3.LocalContentColor.current) else Icon(gr.icon, gr.name) }, label = { Text(gr.name, maxLines = 1, softWrap = false, fontSize = 11.sp) })
                }
            }
            // on a wide screen (tablet, foldable, landscape) the page keeps a readable width, centred
            androidx.compose.foundation.layout.Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).padding(horizontal = Space.Screen).fillMaxSize()) {
                val online by com.travelmate.app.ui.rememberOnline()
                if (!online) androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                    modifier = Modifier.padding(bottom = Space.S),
                ) {
                    // a small chip, not a full-width box: the reassurance stays, the page gets its space back
                    Text(
                        "Offline: saved data and maps still work",
                        Modifier.padding(horizontal = Space.M, vertical = Space.S), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                if (!decoy && page != "WayBack") com.travelmate.app.ui.WayBackBanner(db, online) { open("Trip", "WayBack") }
                if (page == "Search") {
                    com.travelmate.app.ui.SearchScreen(db, ::open, includeTrips = !decoy)
                } else {
                    // the second level of a tab: a few big choices in one block, never a scrolling row
                    if (!decoy && stack.isEmpty() && shownSubs.size > 1) {
                        val sel = s.coerceIn(0, shownSubs.lastIndex)
                        if (groups[g].name == NavData.EXPLORE && shownSubs.size == 5) {
                            // Explore shows three choices; Places, Guide and Planner are one "Discover" choice with its own small strip under it
                            com.travelmate.app.ui.theme.SegmentedTabs(listOf("Maps", "Nearby", "Discover"), minOf(sel, 2), Modifier.padding(bottom = Space.S)) { i -> s = if (i < 2) i else if (sel >= 2) sel else 2 }
                            if (sel >= 2) com.travelmate.app.ui.theme.SegmentedTabs(listOf("Places", "Guide", "Planner"), sel - 2, Modifier.padding(bottom = Space.S)) { i -> s = i + 2 }
                        } else if (groups[g].name == NavData.MONEY && shownSubs.size == 4) {
                            // Money shows Expenses, Split and Currency; Insights is opened from the Expenses More menu (its name appears here only while it is open)
                            val labels = listOf("Expenses", "Split", "Currency") + if (sel == 3) listOf("Insights") else emptyList()
                            com.travelmate.app.ui.theme.SegmentedTabs(labels, sel, Modifier.padding(bottom = Space.S)) { s = it }
                        } else com.travelmate.app.ui.theme.SegmentedTabs(
                            shownSubs.map { NavData.tabLabel(it) }, sel, Modifier.padding(bottom = Space.S),
                        ) { s = it }
                    }
                    // one fixed row on every Translate page: Phrases | History | Emergency
                    if (!decoy && stack.isEmpty() && com.travelmate.app.ui.TranslateQuick.shownOn(tab)) {
                        com.travelmate.app.ui.TranslateQuickRow(lang, aiSettings, gateway, tab, activeTripCountry(decoy), onNeedPack = { open("More", "Languages") })
                        androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = Space.S))
                    }
                    // A trip that arrived as a link or a shared file is imported once, on the activity's scope, so a re-composition (lock check, rotation) cannot cancel it half way.
                    val incomingTrip = com.travelmate.app.ui.TripLink.pending
                    if (!decoy && incomingTrip != null) {
                        LaunchedEffect(incomingTrip) {
                            val text = com.travelmate.app.ui.TripLink.pending ?: return@LaunchedEffect
                            com.travelmate.app.ui.TripLink.pending = null
                            lifecycleScope.launch {
                                com.travelmate.app.ui.TripLink.note = com.travelmate.app.ui.importTripText(this@MainActivity, db, text)
                            }
                        }
                    }
                    val tripNote = com.travelmate.app.ui.TripLink.note
                    if (tripNote != null) LaunchedEffect(tripNote) { open("Trip", "Trips") }
                    tripNote?.let { msg ->
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { com.travelmate.app.ui.TripLink.note = null }, title = { Text("Your trip") }, text = { Text(msg) },
                            confirmButton = { TextButton(onClick = { com.travelmate.app.ui.TripLink.note = null }) { Text("OK") } },
                        )
                    }
                    // the country shown first in the Trip planner after "See a sample itinerary" on a destination
                    androidx.compose.runtime.LaunchedEffect(page) { if (page != "Planner") plannerIso = null; if (page != "Places") destinationId = null; if (page != "PickupCard" && page != "Trips") pickupName = null }
                    when (page) {
                        "Home" -> HomeScreen(db, lang, rateStore, decoy, country, ::open, maps, aiSettings)
                        "Speak" -> com.travelmate.app.ui.LiveListenScreen(lang, db.transcripts()) { open("More", "Languages") }
                        "Talk" -> ConversationScreen(lang, db.transcripts(), { open("More", "Languages") }, aiSettings, gateway, country,
                            section = com.travelmate.app.ui.ChatSection.TALK, onGoOther = { com.travelmate.app.ui.QuickView.history = true })
                        "Type" -> com.travelmate.app.ui.ChatHub(lang, db.transcripts(), { open("Translate", "Languages") }, aiSettings, gateway, country) { open("Translate", "Talk") }
                        "Camera" -> CameraScreen(lang, { open("More", "Languages") }, rateStore, country)
                        "Languages" -> TranslateScreen(lang)
                        "Assistant" -> com.travelmate.app.ui.AssistantScreen(db, rateStore, country, ::open, lang, maps, aiSettings)
                        "Guide" -> GuideScreen(aiSettings, gateway,
                            // with an active trip the guide opens on the trip's country, otherwise on where the phone is
                            activeTripCountry(decoy) ?: country, db.events(), onOpenSettings = { open("More", "Settings") }, onOpenPhrases = { open("Translate", "Phrases") })
                        "Planner" -> com.travelmate.app.ui.TripPlannerScreen(db, aiSettings, gateway, plannerIso ?: activeTripCountry(decoy) ?: country, rateStore.homeCurrency, { rateStore.rates() }, { open("More", "Settings") })
                        "Compare" -> com.travelmate.app.ui.CompareScreen(db, decoy)
                        "Notes" -> com.travelmate.app.ui.NotesScreen()
                        "Maps" -> MapScreen(maps, country, db.pins(), onTakeMeBack = { open("Trip", "Back") })
                        "Nearby" -> com.travelmate.app.ui.NearbyScreen(db, ::open)
                        "Back" -> com.travelmate.app.ui.TakeMeBackScreen(db, lang, country, ::open)
                        "Plan" -> com.travelmate.app.ui.PlanScreen(db, remind = !decoy, onOpen = ::open)
                        "Meetings" -> com.travelmate.app.ui.MeetingsScreen(db, ::open)
                        "Clients" -> com.travelmate.app.ui.ClientsScreen(db)
                        "Ready" -> com.travelmate.app.ui.ReadinessScreen(lang, maps, rateStore, country, ::open)
                        "GetReady" -> com.travelmate.app.ui.ReadinessScreen(lang, maps, rateStore, country, ::open)   // the old Get ready page is now part of Ready to go?
                        "WayBack" -> com.travelmate.app.ui.WayBackScreen(db, maps) { setStack(stack.dropLast(1)) }
                        "Packing" -> com.travelmate.app.ui.PackingScreen(db)
                        "Menu" -> com.travelmate.app.ui.MoreMenuScreen(::openFromMenu)
                        "TripHub" -> com.travelmate.app.ui.TripDashboardScreen(
                            db, lang, maps, rateStore, country, tripMode == com.travelmate.app.logic.TravelMode.BUSINESS,
                            onOpen = ::openFromTrip, onTakeMeBack = { openFromTrip("Back") }, onPickup = { name -> pickupName = name; openFromTrip("PickupCard") },
                        )
                        // the Money tab (and the decoy's own tabs)
                        "Expenses" -> ExpensesScreen(db.expenses(), approx, CurrencyLogic.currencyOf(country) ?: homeCur, rateMap, homeCur, groupDb = if (decoy) null else db, onOpen = ::open)
                        "Insights" -> com.travelmate.app.ui.InsightsScreen(db.expenses(), rateStore)
                        "Currency" -> CurrencyScreen(rateStore, activeTripCountry(decoy) ?: country)
                        "Docs" -> DocumentsScreen(db, docStore, decoy)
                        "Essentials" -> com.travelmate.app.ui.EssentialsScreen(activeTripCountry(decoy) ?: country)
                        "Time" -> com.travelmate.app.ui.TimeScreen()
                        "Intel" -> com.travelmate.app.ui.IntelScreen(db, activeTripCountry(decoy) ?: country)
                        "Travels" -> com.travelmate.app.ui.TravelsScreen(db, country)
                        "SOS" -> com.travelmate.app.ui.SosScreen(db, country, ::open, decoy)
                        "Kit" -> com.travelmate.app.ui.EmergencyKitScreen(db, lang, country, decoy, ::open)
                        "ShowLocal" -> com.travelmate.app.ui.ShowLocalScreen()
                        "Compass" -> com.travelmate.app.ui.CompassScreen()
                        "TravelTools" -> com.travelmate.app.ui.TravelToolsScreen()
                        "Safety" -> SafetyScreen(db, lang, pins, country, decoy)
                        "Vault" -> VaultScreen(db.vault())
                        "Privacy" -> com.travelmate.app.ui.StorageScreen(pins, aiSettings)
                        "Settings" -> SettingsScreen(aiSettings, gateway)
                        // the new Menu pages: Offline Center, All settings, Help and the pages opened from Help (one step deeper, so Back returns)
                        "Offline" -> com.travelmate.app.ui.OfflineCenterScreen(db, lang, maps, ::open)
                        "AllSettings" -> com.travelmate.app.ui.SettingsHubScreen { stackText = (stack + it).joinToString(",") }
                        "Help" -> com.travelmate.app.ui.HelpScreen { stackText = (stack + it).joinToString(",") }
                        "HelpHowTo" -> com.travelmate.app.ui.HelpDocScreen("How to use the app", "Short steps, no internet needed", "howto.md")
                        "HelpPrivacy" -> com.travelmate.app.ui.HelpDocScreen("Privacy policy", "What is stored and what is sent", "privacy.md")
                        "HelpTerms" -> com.travelmate.app.ui.HelpDocScreen("Terms of use", "The rules of using the app", "terms.md")
                        "HelpCredits" -> com.travelmate.app.ui.HelpDocScreen("Credits and licences", "Photos, maps, fonts and open-source parts", "credits.md")
                        "HelpAbout" -> com.travelmate.app.ui.AboutScreen()
                        "HelpReport" -> com.travelmate.app.ui.ReportProblemScreen()
                        "Group" -> com.travelmate.app.ui.GroupScreen(db, ::open)
                        "Places" -> com.travelmate.app.ui.PlacesPage(placesMonth, { placesMonth = it },
                            onOpenPlanner = { iso -> plannerIso = iso; open("Explore", "Planner") },
                            onOpenDestination = { id -> destinationId = id; open("Explore", "Destinations") }, initialId = destinationId)
                        "Trips" -> com.travelmate.app.ui.MyTripsScreen(db) { name -> pickupName = name; open("Trip", "PickupCard") }
                        "PickupCard" -> {
                            val me by db.groups().profile().collectAsState(initial = null)
                            com.travelmate.app.ui.PickupCardScreen(pickupName ?: me?.name)
                        }
                        "MyDetails" -> com.travelmate.app.ui.MyDetailsScreen(db)
                    }
                }
            }
            } }
        }
        }
    }
}

/** The active trip's country (lower-case two letters), or null: Guide and Planner open on it instead of the phone's country. */
@androidx.compose.runtime.Composable
private fun activeTripCountry(decoy: Boolean): String? {
    val c = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(c, decoy) { com.travelmate.app.data.TripStore(c, decoy).active()?.country?.takeIf { it.isNotBlank() } }
}
