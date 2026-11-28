package com.travelmate.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.AppDb
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.Action
import com.travelmate.app.logic.Assistant
import com.travelmate.app.logic.AssistantContext
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.EmergencyData
import com.travelmate.app.logic.Geo
import com.travelmate.app.logic.Intent as AskIntent
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Reply
import com.travelmate.app.logic.Target
import com.travelmate.app.money.RateStore
import com.travelmate.app.ui.theme.AppCard
import java.text.DateFormat
import java.util.Date

private data class Turn(val ask: String, val reply: Reply?)

/**
 * One place to ask for anything. It works out what you want on the phone itself (no AI, no internet, no tokens) and takes you to the
 * right screen. Only a question it cannot place is offered to the AI guide, and only if you choose to send it.
 */
@Composable
fun AssistantScreen(db: AppDb, rates: RateStore, country: String?, onOpen: (String, String) -> Unit, lang: com.travelmate.app.lang.LangManager, maps: com.travelmate.app.maps.MapOffline, ai: com.travelmate.app.ai.AiSettings) {
    val tc = rememberTravelContext(db, lang, maps, rates, ai, country)
    val ctx = LocalContext.current
    val pins by db.pins().all().collectAsState(initial = emptyList())
    val events by db.events().all().collectAsState(initial = emptyList())
    val online by rememberOnline()
    var input by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var turns by remember { mutableStateOf(listOf<Turn>()) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    fun context(): AssistantContext {
        val hotel = pins.firstOrNull { it.home }
        val here = Where.lastKnown(ctx)?.point
        val next = events.filter { it.timeMillis >= System.currentTimeMillis() }.minByOrNull { it.timeMillis }
        val rateMap = rates.rates()
        val firstLang = tc.destinationLanguages.firstOrNull { it != "en" }
        return AssistantContext(
            online = online, country = country?.let { LangData.countryName(it) },
            hotelName = hotel?.name,
            hotelKm = if (hotel != null && here != null) Geo.distanceKm(here.lat, here.lon, hotel.lat, hotel.lon) else null,
            nextPlanTitle = next?.title, nextPlanWhen = next?.let { fmt.format(Date(it.timeMillis)) },
            languageName = firstLang?.let { LangData.name(it) },
            languageReady = firstLang == null || firstLang in tc.offline.languagePacks,        // what is REALLY on the phone, not a guess
            mapAreas = tc.offline.mapAreas, savedAnswers = tc.offline.savedAnswers,
            ratesAgeDays = rates.ageDays(),
            emergencyNumber = EmergencyData.forCountry(country).firstOrNull()?.number,
            convert = { a, f, t -> CurrencyLogic.convert(a, f, t, rateMap) },
            homeCurrency = rates.homeCurrency, localCurrency = CurrencyLogic.currencyOf(country),
            notificationsOn = tc.notificationsOn, backupDaysAgo = com.travelmate.app.backup.BackupInfo.daysAgo(ctx), batteryPercent = tc.batteryPercent,
        )
    }

    fun run(a: Action) {
        when (a.target) {
            Target.CAMERA -> onOpen("Translate", "Camera")
            Target.CHAT -> onOpen("Translate", "Speak")
            Target.TALK -> onOpen("Translate", "Talk")
            Target.PHRASES -> onOpen("Translate", "Phrases")
            Target.LANGUAGES -> onOpen("Translate", "Languages")
            Target.HOTEL_DIRECTIONS -> {
                val h = pins.firstOrNull { it.home }
                if (h != null) { RouteBus.request = RouteRequest(h.name, h.lat, h.lon); onOpen("Trip", "Maps") } else onOpen("Trip", "Maps")
            }
            Target.MAPS -> onOpen("Trip", "Maps")
            Target.NEARBY -> { NearbyBus.category = a.arg; onOpen("Trip", "Nearby") }
            Target.CURRENCY -> onOpen("More", "Currency")
            Target.EXPENSES -> onOpen("More", "Expenses")
            Target.SOS, Target.SAFETY -> onOpen("More", "Safety")
            Target.PLAN -> onOpen("Trip", "Plan")
            Target.DOCS -> onOpen("Trip", "Docs")
            Target.READY -> onOpen("Trip", "Ready")
            Target.ESSENTIALS -> onOpen("Trip", "Essentials")
            Target.TIME -> onOpen("Trip", "Time")
            Target.SETTINGS -> onOpen("More", "Settings")
            Target.PLANNER -> onOpen("AI", "Planner")
            Target.CALL_EMERGENCY -> a.arg?.let { note = Launch.dial(ctx, it) ?: "" }
            Target.CLIENTS -> onOpen("Trip", "Clients")
            Target.MEETINGS -> onOpen("Trip", "Meetings")
            Target.INTEL -> onOpen("Trip", "Intel")
            Target.BACKUP -> onOpen("More", "Safety")
            Target.PACKING -> onOpen("Trip", "Packing")
            Target.TAXI -> onOpen("Trip", "Taxi")
            Target.TRAVELS -> onOpen("More", "Travels")
            Target.SEARCH -> {}
        }
    }

    fun ask(q: String) {
        val text = q.trim(); if (text.isEmpty()) return
        val reply = Assistant.reply(Assistant.classify(text), text, context())
        turns = listOf(Turn(text, reply)) + turns
        input = ""
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Ask Travel Buddy", "Instant, private and free: answers come from your phone", com.travelmate.app.ui.theme.PageIcons.Assistant)
            com.travelmate.app.ui.theme.HintText("Type or use your keyboard's microphone. It works offline.")
        }
        item {
            OutlinedTextField(input, { input = it }, modifier = Modifier.fillMaxWidth(), label = { Text("e.g. take me to my hotel") }, singleLine = true)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(enabled = input.isNotBlank(), onClick = { ask(input) }) { Text("Ask") } }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("Take me to my hotel", "Find vegetarian food nearby", "What should I do next?", "I lost my passport", "No internet, what works?", "50000 dong in USD")) { s ->
                    AssistChip(onClick = { ask(s) }, label = { Text(s) })
                }
            }
        }
        if (note.isNotEmpty()) item { Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        items(turns.size) { i ->
            val t = turns[i]
            AppCard(title = t.ask) {
                if (t.reply == null) {
                    Text("I could not place that on the phone. The AI guide can answer it, but that sends your question (with personal details removed) to your own AI service, so I only do it if you choose.", style = MaterialTheme.typography.bodyMedium)
                    FilledTonalButton(onClick = { onOpen("AI", "Guide") }) { Text("Ask the AI guide") }
                } else {
                    Text(t.reply.text, style = MaterialTheme.typography.bodyMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        t.reply.actions.forEach { a -> TextButton(onClick = { run(a) }) { Text(a.label) } }
                    }
                }
            }
        }
    }
}
