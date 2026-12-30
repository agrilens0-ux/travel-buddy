package com.travelmate.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.travelmate.app.data.MedicalCard
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.EmergencyData
import com.travelmate.app.logic.SosLogic
import com.travelmate.app.ui.theme.AppCard
import kotlinx.coroutines.launch

/** Everything for a bad moment on one screen: call, tell someone where you are, show your medical details, know the next steps. */
@Composable
fun SosScreen(db: AppDb, country: String?, onOpen: (String, String) -> Unit, decoy: Boolean = false) {
    val ctx = LocalContext.current
    val askNotify = rememberNotifyAsker()          // Android 13+: the check-in reminder cannot show without this permission
    val scope = rememberCoroutineScope()
    val contacts by db.contacts().all().collectAsState(initial = emptyList())
    val saved by db.medical().card().collectAsState(initial = null)
    val crumbs by db.crumbs().all().collectAsState(initial = emptyList())          // the saved trail: its size goes into the message
    val loc = rememberFix(active = true, stopAfterFix = true)
    val fix by loc.fix
    var editing by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(MedicalCard()) }
    var msg by remember { mutableStateOf("") }
    // with no mobile network the app only knows the phone's home region, so offer the numbers of the active trip's country too
    val tripCountry = remember { runCatching { com.travelmate.app.data.TripStore(ctx).active()?.country }.getOrNull()?.takeIf { it.isNotBlank() }?.lowercase() }
    var useTrip by remember { mutableStateOf(false) }
    val shown = if (useTrip && tripCountry != null) tripCountry else country
    val numbers = EmergencyData.forCountry(shown)
    var checkIn by remember { mutableStateOf(com.travelmate.app.docs.CheckIn.active(ctx)) }
    var pickMin by remember { mutableStateOf(com.travelmate.app.docs.CheckIn.lastMinutes(ctx)) }
    var pickContact by remember { mutableStateOf<Long?>(null) }
    val nowTick by androidx.compose.runtime.produceState(System.currentTimeMillis()) { while (true) { kotlinx.coroutines.delay(20_000); value = System.currentTimeMillis() } }
    val timeFmt = remember { java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT) }
    val prepPrefs = remember { ctx.getSharedPreferences("tm_lostphone", android.content.Context.MODE_PRIVATE) }
    var prepDone by remember { mutableStateOf(prepPrefs.getStringSet("done", emptySet()).orEmpty()) }

    // opens the messages app with the text ready (or another app that can send it); the traveller presses send
    fun sendText(phone: String, body: String) {
        val smsFailed = Launch.start(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse(SosLogic.smsTarget(phone))).putExtra("sms_body", body), "no sms app")
        msg = if (smsFailed == null) "Your messages app is open with the text ready. I cannot see whether it is sent, so check that it says Sent."
        else {
            // no messages app: offer the same text through any other app that can send it (email, chat, ...)
            val shareFailed = Launch.start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body), "Send my location"), "no share app")
            if (shareFailed == null) "This phone cannot send texts, so choose another app to send it. I cannot see whether it is sent."
            else "This phone cannot send messages at all. Read your position aloud to someone, or use Take me back to copy it."
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("SOS", if (shown.isNullOrBlank()) "Country not detected, showing the common number" else "For ${LangData.countryName(shown)}. Confirm numbers with your hotel", com.travelmate.app.ui.theme.PageIcons.Sos)
        }
        if (tripCountry != null && !tripCountry.equals(country, true)) item {
            androidx.compose.material3.TextButton(onClick = { useTrip = !useTrip }, modifier = Modifier.fillMaxWidth()) {
                Text(if (useTrip) "Showing ${LangData.countryName(tripCountry)}. Tap to show ${if (country.isNullOrBlank()) "the common number" else LangData.countryName(country)} instead" else "Numbers are for ${if (country.isNullOrBlank()) "an unknown place" else LangData.countryName(country)}, from the phone's region. In ${LangData.countryName(tripCountry)}? Tap to show its numbers")
            }
        }
        item {
            numbers.forEach { n ->
                Button(
                    onClick = { msg = Launch.dial(ctx, n.number) ?: "" },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).padding(bottom = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = com.travelmate.app.ui.theme.Brand.Emergency, contentColor = androidx.compose.ui.graphics.Color.White),
                ) { Icon(Icons.Filled.Call, null); Text("  Call ${n.label}: ${n.number}", style = MaterialTheme.typography.titleMedium) }
            }
        }

        item {
            // the medical card and the emergency kit are as important as the call button: a full-size filled button, not a quiet outline
            androidx.compose.material3.FilledTonalButton(onClick = { onOpen("More", "Kit") }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)) {
                Icon(androidx.compose.material.icons.Icons.Filled.MedicalServices, null); Text("  Medical card and emergency kit", style = MaterialTheme.typography.titleMedium)
            }
        }
        item { com.travelmate.app.ui.theme.SectionTitle("Safety tools") }

        // ---- tell someone where you are ----
        item {
            AppCard(title = "Tell someone where I am") {
                val f = fix
                if (!loc.granted.value) { Text("Allow location so I can write your position in the message. It stays on the phone until you send it.", style = MaterialTheme.typography.bodyMedium); Button(onClick = loc.request) { Text("Allow location") }; LocationDeniedNote(loc, "I can only add your position with it") }
                // never a dead end: with no GPS fix (indoors, airplane mode, location denied) the message can still be sent, just without a position
                if (loc.granted.value && f == null) Text("Still looking for your position. You can text now without it, or wait a moment.", style = MaterialTheme.typography.bodyMedium)
                if (contacts.isEmpty()) {
                    Text("Add a trusted contact first, in Menu > Backup and security. Then one tap here opens a text message to them with your location.", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onOpen("More", "Safety") }) { Text("Add a contact") }
                } else {
                    val age = f?.let { ((System.currentTimeMillis() - it.timeMillis) / 60_000L).coerceAtLeast(0) } ?: 0L
                    val body = if (f == null) SosLogic.smsBodyNoPosition(saved?.fullName.orEmpty())
                    else if (crumbs.size >= 2 && !decoy) com.travelmate.app.logic.LiveShare.updateBody(f.lat, f.lon, f.accuracyM, age, saved?.fullName.orEmpty(), crumbs.size, emergency = true)
                    else SosLogic.smsBody(f.lat, f.lon, f.accuracyM, age, saved?.fullName.orEmpty())
                    Text(if (Launch.hasTelephony(ctx)) "The message opens in your messages app. You press send. I cannot see whether it was delivered, and it needs a SIM with signal or credit." else "This phone has no SIM or phone function, so it cannot send a text. The button offers other apps (email, chat) instead.", style = MaterialTheme.typography.bodySmall)
                    contacts.forEach { c ->
                        FilledTonalButton(onClick = { sendText(c.phone, body) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Sms, null); Text("  Text ${c.name}") }
                    }
                }
            }
        }

        // ---- keep my trail: a visible, time-limited background trail, started only by this tap; the update message is still sent by the user ----
        if (!decoy) item {
            val trail = crumbs
            // an end time saved in the settings is not proof that the trail is recording: the service must be alive too (a reboot or force-stop ends it)
            var until by remember { mutableStateOf(com.travelmate.app.track.LiveShareService.until(ctx).takeIf { com.travelmate.app.track.LiveShareService.running } ?: 0L) }
            var minutes by remember { mutableStateOf(com.travelmate.app.logic.LiveShare.DEFAULT_MIN) }
            val on = com.travelmate.app.logic.LiveShare.active(until, nowTick)
            AppCard(title = "Keep my trail") {
                if (on) {
                    Text("On. ${com.travelmate.app.logic.LiveShare.remaining(until, nowTick)}. Your phone is saving where you go, on this phone only. A notification stays on screen while it runs.", style = MaterialTheme.typography.bodyMedium)
                    Text("${trail.size} ${if (trail.size == 1) "point" else "points"} saved. To tell someone, use \"Tell someone where I am\" above: it adds your trail to the message.", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { com.travelmate.app.track.LiveShareService.stop(ctx); until = 0L; msg = "Trail stopped." }, modifier = Modifier.fillMaxWidth()) { Text("Stop") }
                } else {
                    Text("For a risky walk or an emergency: the phone saves your route in the background, so you can retrace it or show where you were. Nothing is sent by itself, and it stops on its own.", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.travelmate.app.logic.LiveShare.CHOICES_MIN.forEach { m ->
                            androidx.compose.material3.FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text(com.travelmate.app.logic.LiveShare.label(m)) })
                        }
                    }
                    Button(onClick = {
                        if (!loc.granted.value) loc.request()
                        else { askNotify(); val ok = com.travelmate.app.track.LiveShareService.start(ctx, minutes); until = com.travelmate.app.track.LiveShareService.until(ctx); msg = if (ok) "Trail started." else "Android did not allow it. Check that location is on for Travel Buddy." }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (loc.granted.value) "Start keeping my trail" else "Allow location, then start") }
                    LocationDeniedNote(loc, "The trail needs your position")
                }
            }
        }

        // ---- safety check-in (stays visible while one is running) ----
        if (more || checkIn != null) item {
            val ci = checkIn
            val who = contacts.firstOrNull { it.id == (ci?.contactId ?: pickContact) } ?: contacts.firstOrNull()
            var featureOn by remember { mutableStateOf(com.travelmate.app.docs.CheckIn.enabled(ctx)) }
            var repeatOn by remember { mutableStateOf(com.travelmate.app.docs.CheckIn.repeat(ctx)) }
            AppCard(title = "Safety check-in") {
                SwitchRow(featureOn, { v ->
                    featureOn = v; com.travelmate.app.docs.CheckIn.setEnabled(ctx, v)       // switching off also ends a running check-in
                    if (!v) checkIn = null
                }) {
                    Text(if (featureOn) "Safety check-in: on" else "Safety check-in: off", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                }
                if (!featureOn) {
                    Text("Switched off. No check-in can run and no reminder will show. Switch it on when you go somewhere alone.", style = MaterialTheme.typography.bodyMedium)
                } else if (ci == null) {
                    Text("Going somewhere alone? Choose how long you will be out. If you do not tap \"I'm okay\" by then, you get a notification, and one tap prepares a text to your contact with your last known position.", style = MaterialTheme.typography.bodyMedium)
                    if (contacts.isEmpty()) {
                        Text("Add a trusted contact first.", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { onOpen("More", "Safety") }) { Text("Add a contact") }
                    } else {
                        if (contacts.size > 1) androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(contacts, key = { "ci-c${it.id}" }) { c -> androidx.compose.material3.FilterChip(selected = who?.id == c.id, onClick = { pickContact = c.id }, label = { Text(c.name) }) }
                        }
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(com.travelmate.app.logic.CheckInLogic.choices, key = { "ci-m$it" }) { m -> androidx.compose.material3.FilterChip(selected = pickMin == m, onClick = { pickMin = m }, label = { Text(com.travelmate.app.logic.CheckInLogic.choiceLabel(m)) }) }
                        }
                        // any length you need, from 15 minutes to 24 hours
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            androidx.compose.material3.OutlinedButton(onClick = { pickMin = com.travelmate.app.logic.CheckInLogic.stepDown(pickMin) }) { Text("−") }
                            Text(com.travelmate.app.logic.CheckInLogic.choiceLabel(pickMin), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            androidx.compose.material3.OutlinedButton(onClick = { pickMin = com.travelmate.app.logic.CheckInLogic.stepUp(pickMin) }) { Text("+") }
                        }
                        LabeledCheck(repeatOn, { repeatOn = it; com.travelmate.app.docs.CheckIn.setRepeat(ctx, it) },
                            "Repeat: when I tap \"I'm okay\", start the next ${com.travelmate.app.logic.CheckInLogic.choiceLabel(pickMin)} period by itself")
                        Button(onClick = {
                            askNotify()
                            who?.let { com.travelmate.app.docs.CheckIn.start(ctx, pickMin, it.id); checkIn = com.travelmate.app.docs.CheckIn.active(ctx) }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Start check-in for ${com.travelmate.app.logic.CheckInLogic.choiceLabel(pickMin)}") }
                        Text("The reminder can arrive a few minutes late if your phone is saving battery. Do not rely on it as your only safety step.", style = MaterialTheme.typography.bodySmall)
                        if (!androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled())
                            Text("Notifications are off, so the reminder cannot show. Turn them on first (Trip > Ready > Notifications allowed).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    val due = com.travelmate.app.logic.CheckInLogic.isDue(ci.deadlineMillis, nowTick)
                    Text(
                        if (due) "Check-in time has passed (${com.travelmate.app.logic.CheckInLogic.remainingText(ci.deadlineMillis, nowTick)})"
                        else "Checking in at ${timeFmt.format(java.util.Date(ci.deadlineMillis))}: ${com.travelmate.app.logic.CheckInLogic.remainingText(ci.deadlineMillis, nowTick)}",
                        style = MaterialTheme.typography.titleMedium, color = if (due) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    if (due && who == null) {
                        // the contact was deleted while the check-in was running
                        Text("The contact for this check-in was removed, so there is nobody to text. Add one, or tap I'm okay.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { onOpen("More", "Safety") }) { Text("Add a contact") }
                    }
                    if (due && who != null) {
                        val f = fix
                        FilledTonalButton(onClick = {
                            val age = f?.let { ((System.currentTimeMillis() - it.timeMillis) / 60_000L).coerceAtLeast(0) } ?: 0L
                            sendText(who.phone, com.travelmate.app.logic.CheckInLogic.alertText(timeFmt.format(java.util.Date(ci.deadlineMillis)), saved?.fullName.orEmpty(), f?.lat, f?.lon, f?.accuracyM, age))
                        }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Sms, null); Text("  Text ${who.name} now") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val next = com.travelmate.app.docs.CheckIn.confirm(ctx); checkIn = com.travelmate.app.docs.CheckIn.active(ctx)
                            msg = if (next != null) "Glad you are okay. Next check-in at ${timeFmt.format(java.util.Date(next))}." else "Check-in ended. Glad you are okay."
                        }) { Text("I'm okay") }
                        TextButton(onClick = { com.travelmate.app.docs.CheckIn.extend(ctx, 60); checkIn = com.travelmate.app.docs.CheckIn.active(ctx) }) { Text("+1 hour") }
                        TextButton(onClick = { com.travelmate.app.docs.CheckIn.cancel(ctx); checkIn = null; msg = "Check-in stopped." }) { Text("Stop") }
                    }
                    if (repeatOn) Text("Repeating: tapping \"I'm okay\" starts the next period. Tap Stop to end it for good.", style = MaterialTheme.typography.bodySmall)
                }
                com.travelmate.app.ui.theme.HintText("Be aware of the limits: the app cannot send the text by itself, and it cannot do anything if the phone is lost, switched off or without signal. It is a nudge for you, not a rescue service.")
            }
        }

        // ---- medical card ----
        item {
            val card = saved
            AppCard(title = "Medical card") {
                if (editing) {
                    listOf<Triple<String, String, (String) -> Unit>>(
                        Triple("Full name", draft.fullName) { draft = draft.copy(fullName = it) },
                        Triple("Blood group", draft.bloodGroup) { draft = draft.copy(bloodGroup = it) },
                        Triple("Allergies", draft.allergies) { draft = draft.copy(allergies = it) },
                        Triple("Medical conditions", draft.conditions) { draft = draft.copy(conditions = it) },
                        Triple("Medication", draft.medications) { draft = draft.copy(medications = it) },
                        Triple("Travel insurance (company, policy number, phone)", draft.insurance) { draft = draft.copy(insurance = it) },
                        Triple("Embassy (name, phone)", draft.embassy) { draft = draft.copy(embassy = it) },
                    ).forEach { (label, value, set) -> OutlinedTextField(value, set, label = { Text(label) }, modifier = Modifier.fillMaxWidth()) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { scope.launch { db.medical().put(draft.copy(id = 1)); editing = false; if (!decoy) runCatching { KitSync.resync(ctx, db) }; msg = "Saved on this phone, encrypted." } }) { Text("Save") }
                        TextButton(onClick = { editing = false }) { Text("Cancel") }
                    }
                } else {
                    if (card == null || card.isEmpty) Text("Not filled in. A doctor or paramedic can read this for you if you cannot speak.", style = MaterialTheme.typography.bodyMedium)
                    else SosLogic.cardLines(card).forEach { (k, v) -> Text("$k: $v", style = MaterialTheme.typography.bodyLarge) }
                    TextButton(onClick = { draft = card ?: MedicalCard(); editing = true }) { Text(if (card == null || card.isEmpty) "Fill in" else "Edit") }
                }
            }
        }

        // ---- more: lost passport, lost phone ----
        if (!more) item { TextButton(onClick = { more = true }, modifier = Modifier.fillMaxWidth()) { Text("More safety tools: check-in, lost passport, lost phone") } }
        if (more) item {
            AppCard(title = "If you lose your passport") {
                SosLogic.lostPassportSteps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodyMedium) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onOpen("Trip", "Docs") }) { Text("My documents") }
                    TextButton(onClick = { onOpen("Trip", "Nearby") }) { Text("Police nearby") }
                }
            }
        }
        // ---- lost phone ----
        if (more) item {
            var lostOn by remember { mutableStateOf(prepPrefs.getBoolean("show", true)) }
            AppCard(title = "If my phone is lost or stolen") {
                SwitchRow(lostOn, { lostOn = it; prepPrefs.edit().putBoolean("show", it).apply() }) {
                    Text(if (lostOn) "Lost-phone steps: showing" else "Lost-phone steps: hidden", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                }
                if (lostOn) com.travelmate.app.logic.CheckInLogic.lostPhoneSteps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodyMedium) }
                else Text("Hidden to keep this page short. Switch it on to read what to do if the phone is lost.", style = MaterialTheme.typography.bodyMedium)
                if (lostOn) Text("Before the trip (tick what is done)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                if (lostOn) com.travelmate.app.logic.CheckInLogic.prepSteps.forEachIndexed { i, s ->
                    LabeledCheck("$i" in prepDone, { on ->
                        prepDone = if (on) prepDone + "$i" else prepDone - "$i"
                        prepPrefs.edit().putStringSet("done", prepDone).apply()
                    }, s)
                }
                if (lostOn) TextButton(onClick = { onOpen("More", "Safety") }) { Text("Make a backup") }
            }
        }
        if (msg.isNotEmpty()) item { Text(msg, style = MaterialTheme.typography.bodySmall) }
    }
}
