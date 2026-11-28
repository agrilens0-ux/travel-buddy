package com.travelmate.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.travelmate.app.backup.BackupInfo
import com.travelmate.app.data.AppDb
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.EmergencyData
import com.travelmate.app.logic.Essentials
import com.travelmate.app.logic.ExpiryLogic
import com.travelmate.app.logic.Readiness
import com.travelmate.app.logic.ReadinessInput
import com.travelmate.app.logic.TimeLogic
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.money.RateStore
import com.travelmate.app.speech.VoskModels
import com.travelmate.app.ui.theme.AppCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A dropdown of the countries the app has information for. */
@Composable
fun CountryPicker(selected: String, label: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val list = remember { Essentials.byCountry.keys.sortedBy { LangData.countryName(it) } }
    androidx.compose.foundation.layout.Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (selected.isBlank()) label else "$label: ${ArrivalFlag.of(selected)} ${LangData.countryName(selected)}", modifier = Modifier.weight(1f)); Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            list.forEach { c -> DropdownMenuItem(text = { Text("${ArrivalFlag.of(c)} ${LangData.countryName(c)}") }, onClick = { open = false; onSelect(c) }) }
        }
    }
}

private object ArrivalFlag { fun of(iso: String) = com.travelmate.app.logic.ArrivalLogic.flag(iso) }

// ============================================================================================
//  Trip readiness: "before you fly" checklist for everything that must work with no signal
// ============================================================================================

@Composable
fun ReadinessScreen(lang: LangManager, maps: MapOffline, rates: RateStore, country: String?, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val db = remember { AppDb.get(ctx) }
    var dest by remember { mutableStateOf(country?.lowercase().orEmpty().takeIf { Essentials.byCountry.containsKey(it) } ?: "") }
    var tick by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<Readiness.Item>?>(null) }

    LaunchedEffect(dest, tick) {
        val code = dest.ifBlank { country.orEmpty() }
        val suggested = LangData.suggest(code)
        val first = suggested.firstOrNull()
        val have = runCatching { lang.downloaded() }.getOrDefault(emptySet())
        val areas = runCatching { maps.list() }.getOrDefault(emptyList())
        val docs = db.documents().all().first()
        val passport = docs.filter { it.type == "Passport" && it.expiryDay != null }.maxOfOrNull { it.expiryDay!! }
        val cur = CurrencyLogic.currencyOf(code)
        items = Readiness.evaluate(
            ReadinessInput(
                needsLanguage = first != null, languageReady = first != null && first in have,
                speechApplicable = first != null && VoskModels.entry(first) != null, speechReady = first != null && VoskModels.isInstalled(ctx, first),
                mapSaved = areas.any { it.complete && it.country.equals(code, true) },
                currencyNeeded = cur != null && cur != rates.homeCurrency, ratesAgeDays = rates.ageDays(),
                passportDaysLeft = passport?.let { ExpiryLogic.daysLeft(it, LocalDate.now()) },
                contacts = db.contacts().all().first().size, backupDaysAgo = BackupInfo.daysAgo(ctx),
                notificationsOn = NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
            )
        )
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Trip readiness", "Check that everything works even with no signal", com.travelmate.app.ui.theme.PageIcons.Ready)
            CountryPicker(dest, "Destination") { dest = it }
        }
        item { WeatherCard() }
        item {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var sheetMsg by remember { mutableStateOf("") }
            AppCard(title = "Trip sheet (PDF)") {
                Text("One printable page with where you stay, your plans, emergency numbers and your document list (numbers are not printed). Handy if your phone dies.", style = MaterialTheme.typography.bodySmall)
                FilledTonalButton(onClick = {
                    scope.launch {
                        sheetMsg = runCatching {
                            val trip = TripState(ctx)
                            val code = dest.ifBlank { country.orEmpty() }
                            val sections = com.travelmate.app.logic.TripSheet.sections(
                                code.takeIf { it.isNotBlank() }?.let { LangData.countryName(it) },
                                com.travelmate.app.logic.TripSheet.Hotel(trip.hotelName, trip.hotelAddress, trip.hotelPhone),
                                db.events().all().first(), db.documents().all().first(), db.contacts().all().first(),
                                EmergencyData.forCountry(code), System.currentTimeMillis(),
                            )
                            val f = java.io.File(java.io.File(ctx.cacheDir, "reports").apply { mkdirs() }, "travelmate-trip-sheet.pdf")
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { TripPdf.write(f, "Travel Buddy trip sheet", sections) }
                            ShareFile.file(ctx, f, "application/pdf", "Travel Buddy trip sheet") ?: ""
                        }.getOrElse { "Could not make the PDF: ${it.message ?: it.javaClass.simpleName}" }
                    }
                }) { Text("Make trip sheet") }
                if (sheetMsg.isNotEmpty()) Text(sheetMsg, style = MaterialTheme.typography.bodySmall)
            }
        }
        val list = items
        if (list == null) item { Text("Checking…") } else {
            item {
                val pct = Readiness.percent(list)
                AppCard(title = "Ready for ${dest.ifBlank { country.orEmpty() }.let { if (it.isBlank()) "your trip" else LangData.countryName(it) }}") {
                    Text("$pct% ready", style = MaterialTheme.typography.headlineMedium, color = if (pct >= 80) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().height(10.dp))
                    Text("${list.count { it.ok }} of ${list.size} done", style = MaterialTheme.typography.bodySmall)
                }
            }
            items(list) { it ->
                AppCard {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(if (it.ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline, null,
                            tint = if (it.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, modifier = Modifier.size(24.dp))
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(it.title, style = MaterialTheme.typography.titleSmall)
                            Text(it.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!it.ok && it.fixGroup != null && it.fixSub != null) FilledTonalButton(onClick = {
                                if (it.fixGroup == "System") runCatching {
                                    // phone settings for this app's notifications
                                    com.travelmate.app.security.LockGrace.expectExternal()
                                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                } else onOpen(it.fixGroup, it.fixSub)
                            }, modifier = Modifier.padding(top = 6.dp)) { Text("Fix this") }
                        }
                    }
                }
            }
            item { Button(onClick = { tick++ }) { Text("Check again") } }
        }
    }
}

// ============================================================================================
//  Country essentials: plugs, voltage, driving side, tipping, dialling code. All offline.
// ============================================================================================

@Composable
fun EssentialsScreen(country: String?) {
    val ctx = LocalContext.current
    val trip = remember { TripState(ctx) }
    var dest by remember { mutableStateOf(country?.lowercase().orEmpty().takeIf { Essentials.byCountry.containsKey(it) } ?: "") }
    var home by remember { mutableStateOf(trip.homeCountry) }
    val e = Essentials.forCountry(dest)
    val homeE = Essentials.forCountry(home)

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Country essentials", "Plugs, driving, tipping and dialling. On the phone, no internet needed", com.travelmate.app.ui.theme.PageIcons.Essentials)
            com.travelmate.app.ui.theme.HintText("General guidance only: always check device labels and local rules.")
            CountryPicker(dest, "Country") { dest = it }
            CountryPicker(home, "My home country") { home = it; trip.homeCountry = it }
        }
        if (e == null) item { AppCard { Text(if (dest.isBlank()) "Choose a country above." else "No information saved for this country yet.", style = MaterialTheme.typography.bodyMedium) } }
        else {
            item {
                AppCard(title = "Power and plugs") {
                    Text("Plug types: ${e.plugs}", style = MaterialTheme.typography.titleMedium)
                    Text("${e.volts} V, ${e.hz} Hz", style = MaterialTheme.typography.bodyMedium)
                    if (homeE != null && home != dest) Text(Essentials.powerAdvice(homeE, e), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    else if (home.isBlank()) Text("Choose your home country above to see whether your plugs will fit.", style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                AppCard(title = "On the road and in a restaurant") {
                    Text("Traffic drives on the ${e.drive.lowercase()}.", style = MaterialTheme.typography.bodyMedium)
                    Text("Tipping: ${e.tipping}.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                AppCard(title = "Calling and money") {
                    Text("Dialling code: ${e.dial}", style = MaterialTheme.typography.bodyMedium)
                    CurrencyLogic.currencyOf(dest)?.let { Text("Currency: $it", style = MaterialTheme.typography.bodyMedium) }
                    Text("Emergency: " + EmergencyData.forCountry(dest).joinToString(", ") { "${it.label} ${it.number}" }, style = MaterialTheme.typography.bodyMedium)
                    LangData.suggest(dest).firstOrNull()?.let { Text("Main language to download: ${LangData.name(it)}", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}

// ============================================================================================
//  Time: home vs here, the hours that suit a call, and a rough jet-lag guide
// ============================================================================================

@Composable
fun TimeScreen() {
    val ctx = LocalContext.current
    val trip = remember { TripState(ctx) }
    val here = remember { ZoneId.systemDefault() }
    var homeId by remember { mutableStateOf(trip.homeZone.ifBlank { here.id }.also { if (trip.homeZone.isBlank()) trip.homeZone = it }) }
    var query by remember { mutableStateOf("") }
    val home = remember(homeId) { runCatching { ZoneId.of(homeId) }.getOrDefault(here) }
    val now = remember { Instant.now() }
    val fmt = remember { DateTimeFormatter.ofPattern("EEE HH:mm", Locale.getDefault()) }
    val matches = remember(query) {
        if (query.isBlank()) emptyList() else ZoneId.getAvailableZoneIds().filter { it.contains('/') && it.replace('_', ' ').contains(query.trim(), ignoreCase = true) }.sorted().take(6)
    }
    val diff = TimeLogic.diffHours(home, here, now)
    val overlap = remember(home, here) { TimeLogic.overlap(home, here, LocalDate.now(here)) }
    val nowHere = ZonedDateTime.ofInstant(now, here)
    val goodNow = overlap[nowHere.hour]
    val lag = TimeLogic.jetLagDays(diff)

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Time and calls", "Your home time zone: ${com.travelmate.app.logic.HomeClock.city(home.id)}", com.travelmate.app.ui.theme.PageIcons.Time)
            OutlinedTextField(query, { query = it }, label = { Text("Change home city or zone, e.g. Kolkata, London") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (matches.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(matches) { z -> FilterChip(selected = z == homeId, onClick = { homeId = z; trip.homeZone = z; trip.homeSaved = true; query = "" }, label = { Text(z.substringAfter('/').replace('_', ' ')) }) }
            }
        }
        item {
            AppCard(title = "Right now") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    androidx.compose.foundation.layout.Column { Text("Here", style = MaterialTheme.typography.labelMedium); Text(nowHere.format(fmt), style = MaterialTheme.typography.headlineSmall) }
                    androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.End) { Text("Home", style = MaterialTheme.typography.labelMedium); Text(ZonedDateTime.ofInstant(now, home).format(fmt), style = MaterialTheme.typography.headlineSmall) }
                }
                Text(
                    if (diff == 0.0) "Same time as home." else "Here is ${"%.1f".format(Math.abs(diff)).removeSuffix(".0")} hours ${if (diff > 0) "ahead of" else "behind"} home.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(if (goodNow) "Good time to call home: it is working hours in both places." else "Not a good time to call: someone is outside working hours.",
                    color = if (goodNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
            }
        }
        item {
            AppCard(title = "Best hours to call (9 to 18 in both places)") {
                val good = MaterialTheme.colorScheme.primary; val bad = MaterialTheme.colorScheme.surfaceVariant; val markColor = MaterialTheme.colorScheme.error
                Canvas(Modifier.fillMaxWidth().height(34.dp)) {
                    val w = size.width / 24f
                    for (k in 0 until 24) drawRoundRect(if (overlap[k]) good else bad, Offset(k * w + 1f, 0f), Size(w - 2f, size.height), CornerRadius(6f))
                    drawRect(markColor, Offset(nowHere.hour * w + w / 2 - 2f, 0f), Size(4f, size.height))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { listOf("0", "6", "12", "18", "24").forEach { Text(it, style = MaterialTheme.typography.labelSmall) } }
                val hours = overlap.indices.filter { overlap[it] }
                Text(if (hours.isEmpty()) "There is no shared working time. Plan calls for early morning or evening." else "On your clock here: ${hours.first()}:00 to ${hours.last() + 1}:00. The red mark is now.", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            var zones by remember { mutableStateOf(com.travelmate.app.logic.WorldClock.parse(trip.worldZones)) }
            var zq by remember { mutableStateOf("") }
            val zmatches = remember(zq) {
                if (zq.isBlank()) emptyList() else ZoneId.getAvailableZoneIds().filter { it.contains('/') && it.replace('_', ' ').contains(zq.trim(), ignoreCase = true) }.sorted().take(6)
            }
            AppCard(title = "Other cities") {
                zones.forEach { id ->
                    val z = ZoneId.of(id)
                    val working = com.travelmate.app.logic.WorldClock.isWorking(z, now)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(com.travelmate.app.logic.WorldClock.city(id), style = MaterialTheme.typography.titleSmall)
                            Text("${ZonedDateTime.ofInstant(now, z).format(fmt)}, ${com.travelmate.app.logic.WorldClock.dayNote(here, z, now)}" + if (working) ", working hours" else ", outside working hours", style = MaterialTheme.typography.bodySmall)
                        }
                        androidx.compose.material3.TextButton(onClick = { zones = zones - id; trip.worldZones = com.travelmate.app.logic.WorldClock.encode(zones) }) { Text("Remove") }
                    }
                }
                OutlinedTextField(zq, { zq = it }, label = { Text("Add a city, e.g. Tokyo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (zmatches.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(zmatches) { z -> FilterChip(selected = false, onClick = { zones = com.travelmate.app.logic.WorldClock.add(zones, z); trip.worldZones = com.travelmate.app.logic.WorldClock.encode(zones); zq = "" }, label = { Text(com.travelmate.app.logic.WorldClock.city(z)) }) }
                }
            }
        }
        item {
            AppCard(title = "Jet lag") {
                if (lag == 0) Text("The difference is small. You should adjust within a day.", style = MaterialTheme.typography.bodyMedium)
                else {
                    Text("Roughly $lag day${if (lag == 1) "" else "s"} to adjust (a rough guide).", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (diff > 0) "Travelling east is harder. Before you go, sleep a little earlier each night. On arrival get bright light in the morning and avoid it late in the evening."
                        else "Travelling west is easier. Stay up a little later. On arrival get bright light in the late afternoon, and avoid napping long in the day.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text("Drink water, keep the first day light, and schedule important meetings for when it is daytime at home too.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
