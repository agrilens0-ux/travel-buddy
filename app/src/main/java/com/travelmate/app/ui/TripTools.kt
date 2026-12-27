package com.travelmate.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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

/** A button that opens a country list with a search box. Countries used lately, then the common ones, come first. */
@Composable
fun CountryPicker(selected: String, label: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val list = remember { Essentials.byCountry.keys.sortedBy { LangData.countryName(it) } }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(if (selected.isBlank()) label else "$label: ${ArrivalFlag.of(selected)} ${LangData.countryName(selected)}", modifier = Modifier.weight(1f)); Icon(Icons.Filled.ArrowDropDown, null)
    }
    if (open) {
        val prefs = remember { ctx.getSharedPreferences("tm_country_pick", android.content.Context.MODE_PRIVATE) }
        var query by remember { mutableStateOf("") }
        val recent = remember { com.travelmate.app.logic.CountryChoices.parse(prefs.getString("recent", "")) }
        val shown = remember(query) { com.travelmate.app.logic.CountryChoices.shown(list, { LangData.countryName(it) }, query, recent) }
        fun pick(c: String) {
            prefs.edit().putString("recent", com.travelmate.app.logic.CountryChoices.encode(com.travelmate.app.logic.CountryChoices.pushRecent(recent, c))).apply()
            open = false; onSelect(c)
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                Column {
                    OutlinedTextField(query, { query = it }, label = { Text("Type a country") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    // shorter while typing (the keyboard is up) and no taller than the matches, so Cancel stays visible at large text sizes
                    LazyColumn(Modifier.heightIn(max = if (query.isBlank()) 320.dp else 200.dp)) {
                        items(shown.first, key = { "f-$it" }) { c -> CountryRow(c) { pick(c) } }
                        if (shown.first.isNotEmpty()) item(key = "sep") { androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp)) }
                        items(shown.rest, key = { "r-$it" }) { c -> CountryRow(c) { pick(c) } }
                        if (shown.first.isEmpty() && shown.rest.isEmpty()) item { Text("No country with that name.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp)) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CountryRow(c: String, onClick: () -> Unit) {
    Text("${ArrivalFlag.of(c)} ${LangData.countryName(c)}", style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp))
}

private object ArrivalFlag { fun of(iso: String) = com.travelmate.app.logic.ArrivalLogic.flag(iso) }

// Trip readiness (Ready to go?) moved to ReadyToGoScreen.kt

// ============================================================================================
//  Country essentials: plugs, voltage, driving side, tipping, dialling code. All offline.
// ============================================================================================

@Composable
fun EssentialsScreen(country: String?) {
    val ctx = LocalContext.current
    val trip = remember { TripState(ctx) }
    var dest by remember { mutableStateOf(country?.lowercase().orEmpty().takeIf { Essentials.byCountry.containsKey(it) } ?: "") }
    var home by remember { mutableStateOf(trip.homeCountry) }
    var showHome by remember { mutableStateOf(false) }
    val e = Essentials.forCountry(dest)
    val homeE = Essentials.forCountry(home)

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Country essentials", "Plugs, driving, tipping and dialling. On the phone, no internet needed", com.travelmate.app.ui.theme.PageIcons.Essentials)
            com.travelmate.app.ui.theme.HintText("General guidance only: always check device labels and local rules.")
            CountryPicker(dest, "Country") { dest = it }
            if (showHome || home.isNotBlank()) CountryPicker(home, "My home country") { home = it; trip.homeCountry = it }
            else androidx.compose.material3.TextButton(onClick = { showHome = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Set my home country (to check my plugs)") }
        }
        if (e == null) item { AppCard { Text(if (dest.isBlank()) "Choose a country above." else "No information saved for this country yet.", style = MaterialTheme.typography.bodyMedium) } }
        else {
            item {
                AppCard(title = "Power and plugs") {
                    Text("Plug types: ${e.plugs}", style = MaterialTheme.typography.titleMedium)
                    Text("${e.volts} V, ${e.hz} Hz", style = MaterialTheme.typography.bodyMedium)
                    if (homeE != null && home != dest) Text(Essentials.powerAdvice(homeE, e), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    else if (home.isBlank()) Text("Set your home country above to see whether your plugs will fit.", style = MaterialTheme.typography.bodySmall)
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
    var moreOpen by remember { mutableStateOf(false) }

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
            androidx.compose.material3.TextButton(onClick = { moreOpen = !moreOpen }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (moreOpen) "Fewer options" else "More: other cities, jet lag") }
        }
        if (moreOpen) item {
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
        if (moreOpen) item {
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
