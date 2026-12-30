package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.KitStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.docs.KitNotifier
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.EmergencyData
import com.travelmate.app.logic.EmergencyKit
import com.travelmate.app.logic.IndiaMissions
import com.travelmate.app.logic.KitField
import com.travelmate.app.logic.KitSource
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.ScreenHeader
import kotlinx.coroutines.flow.first

/** Builds what the kit shows from the card, contacts and active trip. In decoy mode [db] is the decoy's own and the trip store is empty. */
object KitSync {
    suspend fun source(ctx: Context, db: AppDb, store: KitStore, decoy: Boolean): KitSource {
        val card = runCatching { db.medical().get() }.getOrNull()
        val contacts = runCatching { db.contacts().all().first() }.getOrDefault(emptyList())
        return KitSource(
            name = card?.fullName.orEmpty(), blood = card?.bloodGroup.orEmpty(), allergies = card?.allergies.orEmpty(),
            conditions = card?.conditions.orEmpty(), medicines = card?.medications.orEmpty(),
            contacts = contacts.map { it.name to it.phone }, language = store.language, hotel = hotel(ctx, db, decoy),
        )
    }

    suspend fun hotel(ctx: Context, db: AppDb, decoy: Boolean): String {
        val trip = runCatching { TripStore(ctx, decoy).active() }.getOrNull() ?: return ""
        val pin = trip.hotelPinId?.let { id -> runCatching { db.pins().all().first().firstOrNull { it.id == id } }.getOrNull() } ?: return ""
        return listOf(pin.name, pin.note).filter { it.isNotBlank() }.joinToString(", ")
    }

    /** Re-copies the ticked fields to the lock-screen card. Real mode only; does nothing when the card is off. */
    suspend fun resync(ctx: Context, db: AppDb) {
        val store = KitStore(ctx)
        if (!store.cardOn) return
        store.saveCard(EmergencyKit.visibleLines(source(ctx, db, store, false), store.visible))
    }
}

/** ONE page: four big buttons. Everything on it works with no internet. */
@Composable
fun EmergencyKitScreen(db: AppDb, lang: LangManager, country: String?, decoy: Boolean, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    var view by rememberSaveable { mutableStateOf("home") }
    val store = remember(decoy) { KitStore(ctx, decoy) }
    if (view == "home") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenHeader("Emergency kit", "Four things to use in a bad moment. All work with no internet.", com.travelmate.app.ui.theme.PageIcons.Sos)
            KitBig("My emergency card", "Your medical details, for a doctor. Can show on the lock screen.") { view = "card" }
            KitBig("Send my location", "A text to your trusted contacts with where you are.") { view = "where" }
            KitBig("Say it in local language", "Big words to show: I need a doctor, call the police...") { view = "say" }
            KitBig("If something is lost", "Short steps for a lost passport, phone, wallet and more.") { view = "lost" }
            TextButton(onClick = { onOpen("More", "SOS") }, Modifier.fillMaxWidth()) { Text("Emergency numbers and SOS") }
            com.travelmate.app.ui.theme.BrandFooter()
        }
        return
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = { view = "home" }) { Text("< Emergency kit") }
        when (view) {
            "card" -> KitCardView(db, store, decoy, onOpen)
            "where" -> KitWhereView(db, store, decoy, onOpen)
            "say" -> KitSayView(db, store, lang, country, decoy, onOpen)
            else -> KitLostView(db, country, decoy, onOpen)
        }
    }
}

@Composable
private fun KitBig(title: String, hint: String, onClick: () -> Unit) {
    Button(onClick = onClick, Modifier.fillMaxWidth().defaultMinSize(minHeight = 84.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ============================ 1. my emergency card ============================

@Composable
private fun KitCardView(db: AppDb, store: KitStore, decoy: Boolean, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(store.cardOn) }
    var visible by remember { mutableStateOf(store.visible) }
    var language by remember { mutableStateOf(store.language) }
    var src by remember { mutableStateOf(KitSource()) }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { src = KitSync.source(ctx, db, store, decoy) }
    val askNotif = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    fun save(newVisible: Set<KitField> = visible, newOn: Boolean = on, lang: String = language) {
        store.language = lang; store.visible = newVisible; store.cardOn = newOn
        val s = src.copy(language = lang)
        if (newOn && !decoy) { store.saveCard(EmergencyKit.visibleLines(s, newVisible)); KitNotifier.refresh(ctx) }
        else { store.clearCard(); KitNotifier.cancel(ctx) }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("My emergency card", "What a doctor or helper may need", com.travelmate.app.ui.theme.PageIcons.Sos) }
        item {
            AppCard(title = "Show on the lock screen") {
                com.travelmate.app.ui.SwitchRow(on, enabled = !decoy, onChange = { v ->
                        on = v; save(newOn = v)
                        if (v && android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) askNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        msg = if (v) "A notification now says \"Tap for emergency information\". It appears on the lock screen." else "Switched off. The copy was removed."
                    }) {
                    Text(if (on) "Show my emergency card on the lock screen: on" else "Show my emergency card on the lock screen: off", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                }
                Text("Off by default. When it is on, a quiet notification stays on the lock screen. Anyone holding the phone can tap it and read the fields you tick below, without your PIN. That can save time in an emergency, but a stranger can read it too. Tick only what you are happy for a stranger to read. Nothing leaves the phone. The notification itself shows no details.", style = MaterialTheme.typography.bodyMedium)
                if (decoy) HintText("Not available here.")
            }
        }
        item {
            AppCard(title = "What is shown") {
                KitField.values().forEach { f ->
                    val filled = EmergencyKit.visibleLines(src.copy(language = language), setOf(f)).isNotEmpty()
                    LabeledCheck(f in visible, { c -> visible = if (c) visible + f else visible - f; save(newVisible = visible) },
                        f.label + if (filled) "" else "  (empty)")
                }
                OutlinedTextField(language, { language = it; save(lang = it) }, label = { Text("Language I speak") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                TextButton(onClick = { onOpen("More", "SOS") }) { Text("Edit my medical card and contacts") }
                HintText("Hotel name comes from your active trip's saved hotel. Contacts come from Menu > Backup and security.")
            }
        }
        item {
            AppCard(title = if (on) "On the lock screen now" else "Preview") {
                val lines = EmergencyKit.visibleLines(src.copy(language = language), visible)
                if (lines.isEmpty()) Text(EmergencyKit.GENERIC_TEXT, style = MaterialTheme.typography.bodyMedium)
                else lines.forEach { (k, v) -> Text("$k: $v", style = MaterialTheme.typography.bodyLarge) }
                HintText("If no field has a value, the screen shows only the generic text above.")
            }
        }
        if (msg.isNotEmpty()) item { Text(msg, style = MaterialTheme.typography.bodySmall) }
    }
}

// ============================ 2. send my location ============================

@Composable
private fun KitWhereView(db: AppDb, store: KitStore, decoy: Boolean, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val contacts by db.contacts().all().collectAsState(initial = emptyList())
    val card by db.medical().card().collectAsState(initial = null)
    val loc = rememberFix(active = true)
    val fix by loc.fix
    var remember by remember { mutableStateOf(store.rememberFix) }
    var hotel by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { hotel = KitSync.hotel(ctx, db, decoy) }
    val live = fix?.let { EmergencyKit.Place(it.lat, it.lon, it.accuracyM, it.timeMillis) }
    // the newest of: the position the phone has now, and the one saved here
    LaunchedEffect(live?.timeMillis, remember) { live?.let { store.saveFix(it) } }
    val saved = if (remember) store.lastFix() else null
    val place = listOfNotNull(live, saved).maxByOrNull { it.timeMillis }
    val now = System.currentTimeMillis()
    val timeText = place?.let { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(it.timeMillis)) }.orEmpty()
    val name = card?.fullName.orEmpty()
    val body = if (place != null) EmergencyKit.locationMessage(place, now, timeText, name, hotel) else EmergencyKit.noPositionMessage(name, hotel)
    fun share() {
        val failed = Launch.start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body), "Share where I am"), "no share app")
        msg = failed ?: "Choose an app to send it. I cannot see whether it is sent."
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("Send my location", "Opens your messages app with the text ready", Icons.Filled.Sms) }
        item {
            AppCard(title = "Where I am") {
                if (!loc.granted.value && place == null) {
                    Text("Allow location so I can write your position. It stays on the phone until you send it.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = loc.request) { Text("Allow location") }
                    LocationDeniedNote(loc, "I can only add your position with it")
                } else if (place == null) Text("Looking for your position... If this takes long, go outside or near a window.", style = MaterialTheme.typography.bodyMedium)
                else {
                    val fresh = live != null && place === live && now - place.timeMillis < 2 * 60_000L
                    Text(EmergencyKit.coords(place.lat, place.lon), style = MaterialTheme.typography.headlineSmall)
                    Text(if (fresh) "Found just now." else "Last known place, seen ${EmergencyKit.ageText(now - place.timeMillis)}. The phone could not get a newer position.", style = MaterialTheme.typography.bodyMedium)
                }
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            AppCard(title = "Send") {
                if (contacts.isEmpty()) {
                    Text("No trusted contact yet. Add one so one tap opens a text to them.", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onOpen("More", "Safety") }) { Text("Add a trusted contact") }
                }
                contacts.forEach { c ->
                    FilledTonalButton(onClick = {
                        val failed = Launch.start(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse(com.travelmate.app.logic.SosLogic.smsTarget(c.phone))).putExtra("sms_body", body), "no sms app")
                        msg = if (failed == null) "Your messages app is open with the text ready. Press send, then check that it says Sent." else "No messages app on this phone. Use Share where I am."
                    }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)) { Icon(Icons.Filled.Sms, null); Text("  Send my location to ${c.name}") }
                }
                OutlinedButton(onClick = { share() }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)) { Text("Share where I am (other apps)") }
                HintText("A text needs a SIM with signal. GPS works with no internet. The numbers in the text are right even if the map link cannot open offline. I cannot send it for you or see that it arrived.")
            }
        }
        item {
            AppCard(title = "Remember my last position") {
                com.travelmate.app.ui.SwitchRow(remember, enabled = !decoy, onChange = { remember = it; store.rememberFix = it; if (it) live?.let { p -> store.saveFix(p) } }) {
                    Text(if (remember) "Remember my last position: on" else "Remember my last position: off", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                }
                Text("Off by default. When on, the phone keeps ONE position on this phone, the last good one, saved only while this app has your position open. It lets the text say \"last known place, 2 h ago\" if GPS cannot find you. No history, no tracking in the background. Switching off deletes it.", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (msg.isNotEmpty()) item { Text(msg, style = MaterialTheme.typography.bodySmall) }
    }
}

// ============================ 3. say it in the local language ============================

@Composable
private fun KitSayView(db: AppDb, store: KitStore, lang: LangManager, country: String?, decoy: Boolean, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    var packs by remember { mutableStateOf<List<String>?>(null) }
    var chosen by remember { mutableStateOf("") }
    var src by remember { mutableStateOf(KitSource()) }
    var big by remember { mutableStateOf<Pair<String, String>?>(null) }
    val cache = remember { mutableStateMapOf<String, String>() }
    val tripCountry = remember { runCatching { TripStore(ctx, decoy).active()?.country }.getOrNull()?.takeIf { it.isNotBlank() } }
    LaunchedEffect(Unit) { packs = runCatching { lang.downloaded().sorted() }.getOrDefault(emptyList()); src = KitSync.source(ctx, db, store, decoy) }
    val list = packs?.let { com.travelmate.app.logic.CuratedPhrases.choices(it) }          // downloaded packs first, then the hand-written languages (no download needed)
    val local = (tripCountry ?: country)?.let { LangData.suggest(it).firstOrNull() }
    val active = when { list == null -> ""; chosen in list -> chosen; local != null && local in list -> local; else -> list.firstOrNull().orEmpty() }
    val phone = src.contacts.firstOrNull { it.second.isNotBlank() }?.second.orEmpty()
    val phrases = EmergencyKit.phrases(src.allergies, phone)
    LaunchedEffect(active, phrases.map { it.english }) {
        if (active.isEmpty()) return@LaunchedEffect
        phrases.forEach { p -> val k = "$active|${p.english}"; if (k !in cache) cache[k] = runCatching { lang.translate(p.english, "en", active) }.getOrDefault("") }
    }
    if (big != null) BigPhrase(big!!.first, big!!.second, active) { big = null }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { ScreenHeader("Say it in local language", "Tap one to show it in big text", com.travelmate.app.ui.theme.PageIcons.Phrases) }
        if (list != null && list.size > 1) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(list) { c -> FilterChip(selected = c == active, onClick = { chosen = c }, label = { Text(LangData.name(c)) }) } }
        }
        if (list != null && active.isEmpty()) item {
            AppCard(title = "No language downloaded") {
                Text("The phrases are shown in English. Download the language of ${if (tripCountry != null) LangData.countryName(tripCountry) else "your trip"} once, and they are translated on the phone and work with no internet.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { onOpen("More", "Languages") }) { Text("Download a language") }
            }
        }
        if (list != null) items(phrases, key = { it.english }) { p ->
            val t = cache["$active|${p.english}"]?.takeIf { it.isNotBlank() }
            val shown = t ?: p.english
            AppCard(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { big = (shown + if (p.extra.isNotBlank()) "\n${p.extra}" else "") to p.english }, Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(shown, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                        if (p.extra.isNotBlank()) Text(p.extra, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        if (t != null) Text(p.english, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            HintText(if (active.isEmpty()) "English only until a language is downloaded." else "Translated on this phone by the ${LangData.name(active)} pack. It is a machine translation: it can be imperfect, so show the English too. \"I am allergic to\" uses the allergies from your medical card.")
        }
    }
}

/** Full screen, huge text. "Turn the phone around" flips the text upside down so the person in front of you can read it while you hold the phone toward them. */
@Composable
private fun BigPhrase(text: String, english: String, code: String, onClose: () -> Unit) {
    val speak = rememberSpeaker()
    var flipped by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)) {
        Box(Modifier.fillMaxSize().background(Color.Black).padding(16.dp)) {
            Text(text, fontSize = 44.sp, lineHeight = 54.sp, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth().rotate(if (flipped) 180f else 0f))
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (note.isNotEmpty()) Text(note, color = Color.White, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { note = speak(text.lineSequence().first(), code.ifEmpty { "en" }) ?: "" }, Modifier.weight(1f)) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null); Text(" Speak") }
                    OutlinedButton(onClick = { flipped = !flipped }, Modifier.weight(1f)) { Text("Turn around") }
                }
                OutlinedButton(onClick = onClose, Modifier.fillMaxWidth()) { Text("Close") }
            }
        }
    }
}

// ============================ 4. if something is lost ============================

@Composable
private fun KitLostView(db: AppDb, country: String?, decoy: Boolean, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val docs by db.documents().all().collectAsState(initial = emptyList())
    var open by rememberSaveable { mutableStateOf("") }
    var hotel by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(setOf<Long>()) }
    LaunchedEffect(Unit) { hotel = KitSync.hotel(ctx, db, decoy) }
    val iso = remember { runCatching { TripStore(ctx, decoy).active()?.country }.getOrNull()?.takeIf { it.isNotBlank() } ?: country }
    val mine = docs.filter { it.deletedAt == null }
    val insurance = mine.firstOrNull { it.type.equals("Insurance", true) }
    val insFields = insurance?.let { runCatching { com.travelmate.app.logic.DocFields.fieldsOf(it) }.getOrNull() }
    val cards = mine.filter { EmergencyKit.isCardBlockDoc(it.type, it.title) }
    val c = EmergencyKit.Context(
        countryName = if (iso.isNullOrBlank()) "" else LangData.countryName(iso), numbers = if (iso.isNullOrBlank()) emptyList() else EmergencyData.forCountry(iso),
        insurer = insFields?.get("insurer").orEmpty(), insurancePhone = insFields?.get("phone").orEmpty(), hasPolicy = insurance != null,
        cardNotes = cards.map { it.title }, hotel = hotel, mission = IndiaMissions.forCountry(iso),
    )
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { ScreenHeader("If something is lost", if (c.countryName.isBlank()) "Short steps. No internet needed." else "Short steps for ${c.countryName}. No internet needed.", com.travelmate.app.ui.theme.PageIcons.Sos) }
        EmergencyKit.situations.forEach { s ->
            item(key = s.key) {
                AppCard {
                    TextButton(onClick = { open = if (open == s.key) "" else s.key }, Modifier.fillMaxWidth()) { Text(s.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) }
                    if (open == s.key) EmergencyKit.steps(s.key, c).forEachIndexed { i, t -> Text("${i + 1}. $t", style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
        item {
            AppCard(title = "Numbers for ${c.countryName.ifBlank { "here" }}") {
                (if (c.numbers.isEmpty()) EmergencyData.forCountry(null) else c.numbers).forEach { n ->
                    Button(onClick = { Launch.dial(ctx, n.number) }, Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) { Icon(Icons.Filled.Call, null); Text("  ${n.label}: ${n.number}") }
                }
                HintText("Confirm numbers with your hotel. ${if (c.countryName.isBlank()) "Start a trip, or the phone's region is used." else ""}")
            }
        }
        item {
            AppCard(title = "Embassy or consulate") {
                val m = c.mission
                if (m != null) {
                    Text("${m.name}, ${m.city}", style = MaterialTheme.typography.titleMedium)
                    Text(m.address, style = MaterialTheme.typography.bodyMedium)
                    Text("${m.phone} (${m.phoneNote})", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { Launch.dial(ctx, m.phone) }, Modifier.fillMaxWidth()) { Icon(Icons.Filled.Call, null); Text("  Call ${m.phone}") }
                    HintText("Indian mission. Read on its official page ${IndiaMissions.CHECKED_ON}: ${m.url}. Phone numbers and addresses can change, so check the page before relying on it.")
                    TextButton(onClick = { Launch.start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(m.url)), "No browser") }) { Text("Open the official page (needs internet)") }
                } else {
                    Text("I do not have a checked address for this country. Check your government's official travel advice site.", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { Launch.start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(IndiaMissions.MEA_URL)), "No browser") }) { Text("India: ${IndiaMissions.MEA_URL}") }
                }
                HintText(IndiaMissions.OTHER_NATIONALITY_TEMPLATE)
            }
        }
        item {
            AppCard(title = "My saved details") {
                if (mine.isEmpty()) Text("No documents saved. Save your passport and insurance in Trip > Documents so they are here.", style = MaterialTheme.typography.bodyMedium)
                mine.forEach { d ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("${d.title} (${com.travelmate.app.logic.DocFields.label(d.type)})", style = MaterialTheme.typography.bodyMedium)
                            if (d.id in shown && d.number.isNotBlank()) Text(d.number, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (d.number.isNotBlank()) TextButton(onClick = { shown = if (d.id in shown) shown - d.id else shown + d.id }) { Text(if (d.id in shown) "Hide" else "Show number") }
                    }
                }
                if (insFields != null && c.insurancePhone.isNotBlank()) Text("Insurance helpline you saved: ${c.insurancePhone}", style = MaterialTheme.typography.bodyMedium)
                if (cards.isNotEmpty()) Text("Card numbers you saved: ${cards.joinToString { it.title }}. Tap Show number above.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onOpen("Trip", "Docs") }) { Text("Open documents") }
                HintText("Numbers show only when you tap. The photo of a document stays in Documents.")
            }
        }
    }
}
