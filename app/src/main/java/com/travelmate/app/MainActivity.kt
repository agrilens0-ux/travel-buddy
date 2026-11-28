package com.travelmate.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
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
import com.travelmate.app.security.PinResult
import com.travelmate.app.security.PinStore
import com.travelmate.app.talk.SessionChat
import com.travelmate.app.ui.CameraScreen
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
private enum class Mode { LOCKED, REAL, DECOY }

/** One bottom-bar group and the sub-screens inside it. */
private class Group(val name: String, val icon: ImageVector, val subs: List<String>)

class MainActivity : FragmentActivity() {

    private var mode by mutableStateOf(Mode.LOCKED)
    private var message by mutableStateOf("")
    private lateinit var pins: PinStore

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        pins = PinStore(this)
        // Blocks screenshots and hides the app preview in the recent-apps list (installed versions only).
        if (!BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        // Debug builds only (never in the APK you install): lets automated tests open the app without the lock screen.
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("tm_skip_lock", false) == true) mode = Mode.REAL
        com.travelmate.app.ui.SharedIn.take(intent)
        com.travelmate.app.ui.OpenRequest.take(intent)
        com.travelmate.app.ui.TripLink.take(this, intent)

        setContent {
            TravelTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (mode == Mode.LOCKED) LockScreen() else Shell(decoy = mode == Mode.DECOY)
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
    private var stoppedAt = 0L

    /** Remembers when the app left the screen. It locks when you come back after the grace period (see LockGrace), not before. */
    override fun onStop() {
        super.onStop()
        stoppedAt = android.os.SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        val now = android.os.SystemClock.elapsedRealtime()
        if (mode != Mode.LOCKED && stoppedAt > 0 &&
            com.travelmate.app.security.LockGrace.shouldLock(now - stoppedAt, com.travelmate.app.security.LockGrace.externalActive(stoppedAt))) {
            mode = Mode.LOCKED
            SessionChat.clear()
        }
        if (mode == Mode.LOCKED && !pins.hasMain()) authenticate()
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
                } else message = "Wrong PIN."
            }
        }
    }

    @Composable
    private fun LockScreen() {
        var pin by remember { mutableStateOf("") }
        Column(
            Modifier.fillMaxSize().padding(32.dp),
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
                    modifier = Modifier.padding(top = 20.dp),
                )
                Button(onClick = { val p = pin; pin = ""; submitPin(p) }, Modifier.padding(top = 12.dp)) { Text("Unlock") }
            } else {
                Button(onClick = { authenticate() }, Modifier.padding(top = 20.dp)) { Text("Unlock") }
            }
            if (message.isNotEmpty()) Text(message, Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error)
        }
    }

    /** Shown instead of a crash when the saved data cannot be opened. Nothing is erased unless the traveller confirms. */
    @Composable
    private fun RecoveryScreen(reason: String, retry: () -> Unit) {
        var confirm by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("Your data could not be opened", style = MaterialTheme.typography.headlineSmall)
            Text(reason, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
            Text("This can happen after restoring the phone or resetting its security. Nothing has been deleted. If you have a backup file, you can restore it afterwards in More > Backup and security.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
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
        var problem by remember(decoy) {
            var p = AppDb.probe(this, decoy)
            if (p != null && decoy) { AppDb.recover(this, true); p = AppDb.probe(this, true) }          // the decoy holds nothing real, so it may rebuild itself
            mutableStateOf(p)
        }
        if (problem != null) { RecoveryScreen(problem!!) { problem = AppDb.probe(this, decoy) }; return }
        val db = remember(decoy) { AppDb.get(this, decoy) }
        // First run: ask who the traveller is once, on the front page, instead of burying it in settings. Never shown in the decoy.
        var showWelcome by remember(decoy) { mutableStateOf<Boolean?>(if (decoy || com.travelmate.app.ui.Welcome.done(this)) false else null) }
        if (showWelcome == null) LaunchedEffect(Unit) { showWelcome = db.groups().profileNow() == null }
        if (showWelcome == null) return
        if (showWelcome == true) { com.travelmate.app.ui.WelcomeScreen(db) { showWelcome = false }; return }
        val lang = remember { LangManager(this) }
        val maps = remember { MapOffline(this) }
        val rateStore = remember { RateStore(this) }
        val docStore = remember(decoy) { DocStore(this, decoy) }
        val aiSettings = remember { AiSettings(this) }
        val gateway = remember { AiGateway(this, aiSettings) }
        var destinationId by rememberSaveable { mutableStateOf<String?>(null) }         // a destination to open straight away in Destinations
        var pickupName by rememberSaveable { mutableStateOf<String?>(null) }            // the traveller name from an imported trip, for the Pickup name card
        var plannerIso by rememberSaveable { mutableStateOf<String?>(null) }            // a country to show first in the Trip planner

        // The decoy offers only features that cannot touch real data.
        val groups = remember(decoy) {
            if (decoy) listOf(
                Group("Home", Icons.Filled.Home, listOf("Home")),
                Group("Money", Icons.Filled.AccountBalanceWallet, listOf("Expenses", "Currency")),
                Group("Trip", Icons.Filled.Explore, listOf("Plan", "Docs")),
                Group("More", Icons.Filled.MoreHoriz, listOf("Safety", "Vault")),
            ) else listOf(
                Group("Home", Icons.Filled.Home, listOf("Home")),
                // Phrases now live inside Chat, the taxi card inside Back, Search is the icon on the dashboard, and More is a menu page.
                Group("Money", Icons.Filled.AccountBalanceWallet, listOf("Expenses", "Group", "Currency", "Insights")),
                Group("Translate", Icons.Filled.Translate, listOf("Speak", "Talk", "Chat", "Camera")),
                Group("AI", Icons.Filled.Psychology, com.travelmate.app.ui.NavData.aiSubs),
                Group("Trip", Icons.Filled.Explore, com.travelmate.app.ui.NavData.tripSubs),
                Group("More", Icons.Filled.MoreHoriz, listOf("Menu")),
            )
        }
        val modeNow by com.travelmate.app.ui.ModeBus.mode
        val tripMode = modeNow ?: com.travelmate.app.ui.TripState(this).mode
        // Meetings and Clients are business tools: they only show as tabs in Business mode (other buttons can still open them)
        // a hidden business page that something asked for (search, a widget) is shown as a tab until another page is opened
        var forcedTab by rememberSaveable(decoy) { mutableStateOf<String?>(null) }
        fun shownOf(gr: Group): List<String> =
            if (!decoy && gr.name == "Trip" && tripMode != com.travelmate.app.logic.TravelMode.BUSINESS) gr.subs.filter { (it != "Meetings" && it != "Clients") || it == forcedTab } else gr.subs
        var g by rememberSaveable(decoy) { mutableIntStateOf(0) }
        var s by rememberSaveable(decoy) { mutableIntStateOf(0) }
        // the page open under More (null = the menu) and whether the search page is showing over everything
        var moreDetail by rememberSaveable(decoy) { mutableStateOf<String?>(null) }
        var searchOpen by rememberSaveable(decoy) { mutableStateOf(false) }
        fun open(requested: String, sub: String) {
            searchOpen = false
            if (sub == "Search" && !decoy) { searchOpen = true; return }
            // pages that moved keep working from every old button: Phrases is inside Chat, the taxi card is inside Back
            val target = when (sub) {
                "Phrases" -> { com.travelmate.app.ui.ChatView.tab = com.travelmate.app.ui.ChatTab.PHRASES; "Chat" }
                "Taxi" -> "Back"
                else -> sub
            }
            if (!decoy && target in com.travelmate.app.ui.MoreMenuData.subs) {
                g = groups.indexOfFirst { it.name == "More" }; s = 0; moreDetail = target; return
            }
            // find the page by its own name first, so old group names (Money, Trip>Guide, Trip>Docs...) still land in the right place
            val gi = groups.indexOfFirst { it.subs.contains(target) }.takeIf { it >= 0 } ?: groups.indexOfFirst { it.name == requested }
            forcedTab = if (target == "Meetings" || target == "Clients") target else null
            if (gi >= 0) { g = gi; s = shownOf(groups[gi]).indexOf(target).coerceAtLeast(0); moreDetail = null }
        }

        if (!decoy) LaunchedEffect(Unit) {
            purgeOldTranscripts(applicationContext, db.transcripts())
            gateway.tidy()
            runCatching { com.travelmate.app.logic.Travels.autoLog(db.stays(), lang.currentCountry(), java.time.LocalDate.now().toEpochDay()) }
            if (com.travelmate.app.backup.Snapshots.due(applicationContext)) com.travelmate.app.backup.Snapshots.take(applicationContext, db)
            ExpiryNotifier.schedule(applicationContext)
            com.travelmate.app.docs.Sync.schedule(applicationContext)
            // make sure every upcoming plan still has its reminder (e.g. after a restart or a restored backup)
            com.travelmate.app.docs.EventReminders.rescheduleAll(applicationContext, db.events(), db.events().all().first())
        }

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

        val group = groups[g]
        val shownSubs = shownOf(group)
        val tab = shownSubs[s.coerceIn(0, shownSubs.lastIndex)]
        val inMore = !decoy && group.name == "More"
        // the page to show: under More it is the chosen detail page (or the menu)
        val page = if (inMore) (moreDetail ?: "Menu") else tab
        // Back steps out one level at a time: search, then a page under More, then any other tab goes Home; only Home closes the app
        androidx.activity.compose.BackHandler(enabled = searchOpen || (inMore && moreDetail != null) || g != 0 || s != 0) {
            if (searchOpen) searchOpen = false else if (inMore && moreDetail != null) moreDetail = null else { g = 0; s = 0; moreDetail = null }
        }

        // Senior mode makes all text larger. Other modes leave the phone's own setting alone.
        val baseDensity = androidx.compose.ui.platform.LocalDensity.current
        val scale = if (decoy) 1f else tripMode.textScale
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(baseDensity.density, baseDensity.fontScale * scale),
        ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                // One tab bar per group (key), and an indicator that checks its index: the stock indicator reads a list as long as the
                // tabs on screen using the index of the PREVIOUS group's tabs while you switch, which crashed on quick taps.
                if (shownSubs.size > 1) androidx.compose.runtime.key(g, shownSubs.size) {
                    val sel = s.coerceIn(0, shownSubs.lastIndex)
                    val indicator: @Composable (List<androidx.compose.material3.TabPosition>) -> Unit = { positions ->
                        if (sel in positions.indices) androidx.compose.material3.TabRowDefaults.SecondaryIndicator(
                            with(androidx.compose.material3.TabRowDefaults) { Modifier.tabIndicatorOffset(positions[sel]) },
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    // a few tabs share the full width; many tabs scroll
                    if (shownSubs.size <= 3) androidx.compose.material3.TabRow(
                        selectedTabIndex = sel, containerColor = MaterialTheme.colorScheme.background, indicator = indicator,
                    ) {
                        shownSubs.forEachIndexed { i, label -> Tab(selected = s == i, onClick = { s = i }, text = { Text(com.travelmate.app.ui.NavData.tabLabel(label), maxLines = 1, softWrap = false) }) }
                    } else ScrollableTabRow(
                        selectedTabIndex = sel, edgePadding = 12.dp,
                        containerColor = MaterialTheme.colorScheme.background, indicator = indicator,
                    ) {
                        shownSubs.forEachIndexed { i, label -> Tab(selected = s == i, onClick = { s = i }, text = { Text(com.travelmate.app.ui.NavData.tabLabel(label), maxLines = 1, softWrap = false) }) }
                    }
                }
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
                    onDispose { rootView.viewTreeObserver.removeOnGlobalLayoutListener(l) }
                }
                if (!keyboardOpen) com.travelmate.app.ui.CapFontScale(1.2f) { NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    groups.forEachIndexed { i, gr ->
                        NavigationBarItem(selected = g == i, onClick = { g = i; s = 0; moreDetail = null; searchOpen = false }, icon = { Icon(gr.icon, gr.name) }, label = { Text(gr.name, maxLines = 1, softWrap = false) })
                    }
                } }
            },
        ) { pad ->
            Column(Modifier.padding(pad).padding(horizontal = 16.dp, vertical = 8.dp).fillMaxSize()) {
                val online by com.travelmate.app.ui.rememberOnline()
                if (!online) androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    Text(
                        "Offline. Your data, saved languages, maps, phrases, answers and reminders all still work.",
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                if (searchOpen) {
                    TextButton(onClick = { searchOpen = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null); Text("  Back") }
                    com.travelmate.app.ui.SearchScreen(db, ::open)
                } else {
                    if (inMore && moreDetail != null) TextButton(onClick = { moreDetail = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null); Text("  More") }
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
                    if (tripNote != null) LaunchedEffect(tripNote) { open("AI", "Trips") }
                    tripNote?.let { msg ->
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { com.travelmate.app.ui.TripLink.note = null }, title = { Text("Your trip") }, text = { Text(msg) },
                            confirmButton = { TextButton(onClick = { com.travelmate.app.ui.TripLink.note = null }) { Text("OK") } },
                        )
                    }
                    // the country shown first in the Trip planner after "See a sample itinerary" on a destination
                    androidx.compose.runtime.LaunchedEffect(page) { if (page != "Planner") plannerIso = null; if (page != "Destinations") destinationId = null; if (page != "PickupCard" && page != "Trips") pickupName = null }
                    when (page) {
                        "Home" -> HomeScreen(db, lang, rateStore, decoy, country, ::open, maps, aiSettings)
                        "Speak" -> com.travelmate.app.ui.LiveListenScreen(lang, db.transcripts()) { open("More", "Languages") }
                        "Talk" -> ConversationScreen(lang, db.transcripts(), { open("More", "Languages") }, aiSettings, gateway, country,
                            section = com.travelmate.app.ui.ChatSection.TALK, onGoOther = { com.travelmate.app.ui.ChatView.tab = com.travelmate.app.ui.ChatTab.HISTORY; open("Translate", "Chat") })
                        "Chat" -> com.travelmate.app.ui.ChatHub(lang, db.transcripts(), { open("Translate", "Languages") }, aiSettings, gateway, country) { open("Translate", "Talk") }
                        "Camera" -> CameraScreen(lang, { open("More", "Languages") }, rateStore, country)
                        "Languages" -> TranslateScreen(lang)
                        "Assistant" -> com.travelmate.app.ui.AssistantScreen(db, rateStore, country, ::open, lang, maps, aiSettings)
                        "Guide" -> GuideScreen(aiSettings, gateway, country, db.events()) { open("More", "Settings") }
                        "Planner" -> com.travelmate.app.ui.TripPlannerScreen(db, aiSettings, gateway, plannerIso ?: country, rateStore.homeCurrency, { rateStore.rates() }, { open("More", "Settings") })
                        "Notes" -> com.travelmate.app.ui.NotesScreen()
                        "Maps" -> MapScreen(maps, country, db.pins())
                        "Nearby" -> com.travelmate.app.ui.NearbyScreen(db, ::open)
                        "Back" -> com.travelmate.app.ui.TakeMeBackScreen(db, lang, country, ::open)
                        "Plan" -> com.travelmate.app.ui.PlanScreen(db.events(), remind = !decoy, onOpen = ::open)
                        "Meetings" -> com.travelmate.app.ui.MeetingsScreen(db, ::open)
                        "Clients" -> com.travelmate.app.ui.ClientsScreen(db)
                        "Ready" -> com.travelmate.app.ui.ReadinessScreen(lang, maps, rateStore, country, ::open)
                        "Packing" -> com.travelmate.app.ui.PackingScreen(db)
                        "Menu" -> com.travelmate.app.ui.MoreMenuScreen(::open)
                        // under More (or the decoy's own tabs)
                        "Expenses" -> ExpensesScreen(db.expenses(), approx, CurrencyLogic.currencyOf(country) ?: homeCur, rateMap, homeCur, groupDb = if (decoy) null else db, onOpen = ::open)
                        "Insights" -> com.travelmate.app.ui.InsightsScreen(db.expenses(), rateStore)
                        "Currency" -> CurrencyScreen(rateStore, country)
                        "Docs" -> DocumentsScreen(db, docStore)
                        "Essentials" -> com.travelmate.app.ui.EssentialsScreen(country)
                        "Time" -> com.travelmate.app.ui.TimeScreen()
                        "Intel" -> com.travelmate.app.ui.IntelScreen(db, country)
                        "Travels" -> com.travelmate.app.ui.TravelsScreen(db, country)
                        "SOS" -> com.travelmate.app.ui.SosScreen(db, country, ::open)
                        "Safety" -> SafetyScreen(db, lang, pins, country, decoy)
                        "Vault" -> VaultScreen(db.vault())
                        "Privacy" -> com.travelmate.app.ui.StorageScreen(pins, aiSettings)
                        "Settings" -> SettingsScreen(aiSettings, gateway)
                        "Group" -> com.travelmate.app.ui.GroupScreen(db, ::open)
                        "Destinations" -> com.travelmate.app.ui.DestinationsScreen(onOpenPlanner = { iso -> plannerIso = iso; open("AI", "Planner") }, initialId = destinationId)
                        "Seasons" -> com.travelmate.app.ui.BestPlacesByMonthScreen { id -> destinationId = id; open("AI", "Destinations") }
                        "Trips" -> com.travelmate.app.ui.MyTripsScreen(db) { name -> pickupName = name; open("More", "PickupCard") }
                        "PickupCard" -> {
                            val me by db.groups().profile().collectAsState(initial = null)
                            com.travelmate.app.ui.PickupCardScreen(pickupName ?: me?.name)
                        }
                        "MyDetails" -> com.travelmate.app.ui.MyDetailsScreen(db)
                    }
                }
            }
        }
        }
    }
}
