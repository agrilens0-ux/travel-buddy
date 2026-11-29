package com.travelmate.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.ai.Http
import com.travelmate.app.data.AppDb
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.Packing
import com.travelmate.app.logic.Travels
import com.travelmate.app.logic.WeatherDay
import com.travelmate.app.logic.WeatherLogic
import com.travelmate.app.ui.theme.AppCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

// ============================================================================================
//  Weather: forecast for where you are (or last were). Only a rounded position is sent. Cached for offline use.
// ============================================================================================

object WeatherStore {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("tm_weather", Context.MODE_PRIVATE)

    fun cached(c: Context): Pair<List<WeatherDay>, Long>? {
        val p = prefs(c)
        val days = WeatherLogic.parse(p.getString("json", "") ?: "")
        return if (days.isEmpty()) null else days to p.getLong("at", 0)
    }

    /** Downloads a fresh forecast and keeps it. Returns null if there is no connection or the answer was unusable. */
    suspend fun refresh(c: Context, lat: Double, lon: Double): List<WeatherDay>? = withContext(Dispatchers.IO) {
        runCatching {
            val r = Http.call("GET", WeatherLogic.url(lat, lon), emptyMap(), null, 20_000)
            val days = if (r.status in 200..299) WeatherLogic.parse(r.body) else emptyList()
            if (days.isEmpty()) null else { prefs(c).edit().putString("json", r.body).putLong("at", System.currentTimeMillis()).apply(); days }
        }.getOrNull()
    }

    fun clear(c: Context) { prefs(c).edit().clear().apply() }
}

@Composable
fun WeatherCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var days by remember { mutableStateOf(WeatherStore.cached(ctx)?.first.orEmpty()) }
    var at by remember { mutableStateOf(WeatherStore.cached(ctx)?.second ?: 0L) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val loc = rememberFix(false)

    fun load() {
        val f = loc.fix.value ?: Where.lastKnown(ctx)
        if (f == null) { msg = if (loc.granted.value) "No position yet. Open Nearby or Maps once so the phone finds where you are." else "Allow location so the forecast matches where you are."; return }
        busy = true; msg = ""
        scope.launch {
            val d = WeatherStore.refresh(ctx, f.lat, f.lon)
            busy = false
            if (d == null) msg = "Could not get the forecast. ${if (days.isEmpty()) "Try again with a connection." else "Showing the last saved one."}"
            else { days = d; at = System.currentTimeMillis() }
        }
    }
    LaunchedEffect(Unit) { if (WeatherLogic.isStale(at, System.currentTimeMillis()) && Where.hasPermission(ctx)) load() }

    AppCard(title = "Weather") {
        if (days.isEmpty()) Text("No forecast saved yet.", style = MaterialTheme.typography.bodySmall)
        else {
            Text(WeatherLogic.summary(days), style = MaterialTheme.typography.titleSmall)
            days.take(5).forEach { d ->
                Text("${WeatherLogic.dayLabel(d.date)}: ${WeatherLogic.describe(d.code)}, ${Math.round(d.minC)} to ${Math.round(d.maxC)} °C, rain ${d.rainChance}%", style = MaterialTheme.typography.bodySmall)
            }
            Text("Saved " + android.text.format.DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS) + ". Source: Open-Meteo.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(enabled = !busy, onClick = { if (loc.granted.value) load() else loc.request() }) { Text(if (busy) "Getting…" else if (loc.granted.value) "Update forecast" else "Allow location") }
        }
    }
}

// ============================================================================================
//  Packing lists and the "before you leave" checklist
// ============================================================================================

@Composable
fun PackingScreen(db: AppDb) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = db.packing()
    val all by dao.all().collectAsState(initial = emptyList())
    val trip = remember { TripState(ctx) }
    var kind by remember { mutableStateOf(Packing.PACK) }
    var newText by remember { mutableStateOf("") }
    var withWeather by remember { mutableStateOf(true) }
    val list = all.filter { it.kind == kind }
    val (done, total) = Packing.progress(list)
    val mode = trip.mode
    val cached = remember { WeatherStore.cached(ctx)?.first.orEmpty() }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Packing", if (kind == Packing.PACK) "What to take, for a ${mode.name.lowercase()} trip" else "Things to do before you go", com.travelmate.app.ui.theme.PageIcons.Packing)
        }
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == Packing.PACK, onClick = { kind = Packing.PACK }, label = { Text("Packing list") })
                    FilterChip(selected = kind == Packing.HOME, onClick = { kind = Packing.HOME }, label = { Text("Before you leave") })
                }
                if (total > 0) {
                    Text("$done of $total ticked", style = MaterialTheme.typography.titleSmall)
                    LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
                if (kind == Packing.PACK && cached.isNotEmpty()) LabeledCheck(withWeather, { withWeather = it }, "Add things the saved forecast suggests")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            val t = if (kind == Packing.PACK) Packing.packingTemplate(mode) else Packing.homeTemplate(mode)
                            if (kind == Packing.PACK && withWeather) WeatherLogic.packingExtras(cached).takeIf { it.isNotEmpty() }?.let { t["Weather"] = it }
                            dao.insertAll(Packing.items(kind, t, list.map { it.text }))
                        }
                    }) { Text(if (list.isEmpty()) "Make my list" else "Add missing items") }
                    if (list.isNotEmpty()) OutlinedButton(onClick = { scope.launch { dao.uncheckAll(kind) } }) { Text("Untick all") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newText, { newText = it.take(80) }, label = { Text("Add your own") }, modifier = Modifier.weight(1f), singleLine = true)
                    TextButton(enabled = newText.isNotBlank(), onClick = {
                        scope.launch { dao.insert(com.travelmate.app.data.PackingItem(kind = kind, category = "My items", text = newText.trim())); newText = "" }
                    }) { Text("Add") }
                }
            }
        }
        list.groupBy { it.category }.forEach { (cat, rows) ->
            item(key = "cat$cat$kind") {
                AppCard(title = cat) {
                    rows.forEach { p ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(p.done, { scope.launch { dao.setDone(p.id, it) } })
                            Text(p.text, Modifier.weight(1f))
                            TextButton(onClick = { scope.launch { dao.delete(p) } }) { Text("Remove") }
                        }
                    }
                }
            }
        }
        if (list.isNotEmpty()) item {
            TextButton(onClick = { scope.launch { dao.deleteKind(kind) } }) { Text("Clear this list") }
        }
    }
}

// ============================================================================================
//  Taxi card: show the driver where to go, in the local language
// ============================================================================================

@Composable
fun TaxiCard(lang: LangManager, country: String?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip = remember { TripState(ctx) }
    var name by remember { mutableStateOf(trip.hotelName) }
    var address by remember { mutableStateOf(trip.hotelAddress) }
    var phone by remember { mutableStateOf(trip.hotelPhone) }
    var sentence by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var big by remember { mutableStateOf(false) }
    val code = remember(country) { LangData.suggest(country).firstOrNull() }

    LaunchedEffect(code) {
        if (code != null && code != "en") {
            sentence = runCatching { lang.translate("Please take me to this address.", "en", code) }.getOrDefault("")
            if (sentence.isEmpty()) note = "Download the ${LangData.name(code)} language pack in Menu > Language packs to see this in the local language."
        } else sentence = "Please take me to this address."
    }

    // the big card for the driver is a full-width pop-up, so it can sit on top of the Back page it now lives in
    if (big) androidx.compose.ui.window.Dialog(
        onDismissRequest = { big = false },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.material3.Surface(Modifier.fillMaxWidth().padding(16.dp), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(sentence.ifEmpty { "Please take me to this address." }, fontSize = 28.sp, style = MaterialTheme.typography.headlineMedium)
                Text(name, fontSize = 30.sp, style = MaterialTheme.typography.headlineMedium)
                Text(address, fontSize = 26.sp)
                if (phone.isNotBlank()) Text(phone, fontSize = 24.sp)
                Button(onClick = { big = false }) { Text("Close") }
            }
        }
    }
    AppCard(title = "Taxi card: show the driver where to go") {
        com.travelmate.app.ui.theme.HintText("Write the name and address as they appear on your booking (in the local script if you can copy it). The driver sees it big, in the local language.")
        OutlinedTextField(name, { name = it.take(100) }, label = { Text("Hotel or place name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(address, { address = it.take(300) }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(phone, { phone = it.take(30) }, label = { Text("Phone (optional)") }, modifier = Modifier.fillMaxWidth())
        Text(sentence.ifEmpty { "…" }, style = MaterialTheme.typography.bodyMedium)
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { trip.hotelName = name.trim(); trip.hotelAddress = address.trim(); trip.hotelPhone = phone.trim() }) { Text("Save") }
            Button(enabled = address.isNotBlank() || name.isNotBlank(), onClick = { trip.hotelName = name.trim(); trip.hotelAddress = address.trim(); trip.hotelPhone = phone.trim(); big = true }) { Text("Show to driver") }
        }
        if (phone.isNotBlank()) TextButton(onClick = { Launch.dial(ctx, phone) }) { Text("Call the hotel") }
    }
}

// ============================================================================================
//  My travels: days abroad, Schengen days, countries visited. Written automatically from where the phone is.
// ============================================================================================

@Composable
fun TravelsScreen(db: AppDb, country: String?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip = remember { TripState(ctx) }
    val stays by db.stays().all().collectAsState(initial = emptyList())
    val today = remember { LocalDate.now().toEpochDay() }
    val year = remember { LocalDate.now().year }
    var home by remember { mutableStateOf(trip.homeCountry) }
    var newCountry by remember { mutableStateOf("") }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    val used = Travels.schengenUsed(stays, today)

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("My travels", "Days abroad, Schengen days and countries visited", com.travelmate.app.ui.theme.PageIcons.Travels)
            com.travelmate.app.ui.theme.HintText("The app notes the country your phone is in, once a day, only on this phone. Rules differ, so check official sources before relying on a count.")
            CountryPicker(home, "Home country") { home = it; trip.homeCountry = it }
            AppCard(title = "$year") {
                val abroad = Travels.daysAbroad(stays, home, LocalDate.of(year, 1, 1).toEpochDay(), LocalDate.of(year, 12, 31).toEpochDay())
                Text("$abroad ${if (abroad == 1) "day" else "days"} outside ${if (home.isBlank()) "home (set your home country)" else LangData.countryName(home)}", style = MaterialTheme.typography.titleSmall)
            }
            AppCard(title = "Schengen area, 90 days in any 180") {
                Text("$used used, ${Travels.schengenLeft(stays, today)} left", style = MaterialTheme.typography.titleSmall,
                    color = if (used >= 80) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                LinearProgressIndicator(progress = { (used / 90f).coerceAtMost(1f) }, modifier = Modifier.fillMaxWidth())
                Travels.schengenNextRelief(stays, today)?.let { Text("The oldest counted day drops out on ${LocalDate.ofEpochDay(it)}.", style = MaterialTheme.typography.bodySmall) }
            }
        }
        item {
            AppCard(title = "Countries") {
                if (stays.isEmpty()) com.travelmate.app.ui.theme.HintText("Nothing yet. It fills in as you travel.")
                Travels.history(stays).forEach { h ->
                    Text("${com.travelmate.app.logic.ArrivalLogic.flag(h.country)} ${LangData.countryName(h.country)}: ${h.days} ${if (h.days == 1) "day" else "days"}, ${h.visits} ${if (h.visits == 1) "stay" else "stays"}, last ${LocalDate.ofEpochDay(h.lastDay)}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
          AppCard(title = "Add a past trip") {
            CountryPicker(newCountry, "Country") { newCountry = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(from, { from = it.take(10) }, label = { Text("From (2026-03-01)") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(to, { to = it.take(10) }, label = { Text("To") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                val a = runCatching { LocalDate.parse(from.trim()) }.getOrNull(); val b = runCatching { LocalDate.parse(to.trim()) }.getOrNull()
                when {
                    newCountry.isBlank() -> err = "Pick a country"
                    a == null || b == null -> err = "Type dates like 2026-03-01"
                    b.isBefore(a) -> err = "The end date is before the start"
                    else -> { err = ""; scope.launch { db.stays().insert(com.travelmate.app.data.Stay(country = newCountry.lowercase(), startDay = a.toEpochDay(), endDay = b.toEpochDay())) }; from = ""; to = "" }
                }
            }) { Text("Add") }
          }
        }
        if (stays.isNotEmpty()) item {
            AppCard(title = "Stays") {
                stays.forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${com.travelmate.app.logic.ArrivalLogic.flag(s.country)} ${LocalDate.ofEpochDay(s.startDay)} to ${LocalDate.ofEpochDay(s.endDay)}${if (s.auto) "  (automatic)" else ""}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { scope.launch { db.stays().delete(s) } }) { Text("Delete") }
                    }
                }
            }
        }
    }
}
