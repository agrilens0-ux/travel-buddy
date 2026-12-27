package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.Http
import com.travelmate.app.data.AppDb
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.Intel
import com.travelmate.app.logic.IntelRecord
import com.travelmate.app.ui.theme.AppCard
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves downloaded holidays on the phone so they work offline, with the day they were fetched. */
private class HolidayCache(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("tm_intel", Context.MODE_PRIVATE)
    fun get(cc: String): Pair<String, Long>? = p.getString("h_$cc", null)?.let { it to p.getLong("t_$cc", 0L) }
    fun put(cc: String, json: String) { p.edit().putString("h_$cc", json).putLong("t_$cc", System.currentTimeMillis()).apply() }
}

/**
 * What to know about where you are. Every item shows where it came from, when it was last verified, how long it stays valid and
 * whether it is live or saved. Items nobody has checked say so. Categories with no data yet are listed, not guessed.
 */
@Composable
fun IntelScreen(db: AppDb, country: String?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = remember { HolidayCache(ctx) }
    val fmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    var holidayJson by remember { mutableStateOf(country?.let { cache.get(it.lowercase())?.first }) }
    var holidayAt by remember { mutableStateOf(country?.let { cache.get(it.lowercase())?.second }) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val online by rememberOnline()

    fun fetch() {
        val cc = country?.takeIf { it.length == 2 }?.uppercase() ?: return
        busy = true; msg = ""
        scope.launch {
            msg = try {
                val year = LocalDate.now().year
                suspend fun get(y: Int) = withContext(Dispatchers.IO) { Http.call("GET", "https://date.nager.at/api/v3/PublicHolidays/$y/$cc", mapOf("User-Agent" to "TravelMate/0.1 (Android)"), null, 20_000) }
                val r = get(year)
                val ok = r.status in 200..299 && Intel.parseHolidays(r.body).isNotEmpty()
                // late in the year the list for this year runs out, so also fetch next year's
                val next = if (ok && LocalDate.now().monthValue >= 11) runCatching { get(year + 1) }.getOrNull()?.takeIf { it.status in 200..299 }?.body?.takeIf { Intel.parseHolidays(it).isNotEmpty() } else null     // an empty or damaged next-year reply must not spoil the saved list
                if (ok) {
                    val merged = if (next != null) "[" + r.body.trim().removeSurrounding("[", "]") + "," + next.trim().removeSurrounding("[", "]") + "]" else r.body
                    cache.put(cc.lowercase(), merged); holidayJson = merged; holidayAt = System.currentTimeMillis(); "Holidays updated."
                } else "The free public-holiday service has no list for this country (it does not cover every country), or it could not be reached. Ask your hotel about local holidays."
            } catch (e: AiException) { "No internet, or the holiday service could not be reached." }
            busy = false
        }
    }
    // Nothing is downloaded on open: the holiday list is fetched only when the person presses the button.

    val langs = LangData.suggest(country).map { LangData.name(it) }
    val records = remember(country, holidayJson) {
        val list = Intel.bundled(country, langs, CurrencyLogic.currencyOf(country)).toMutableList()
        holidayJson?.let { j ->
            val up = Intel.upcoming(Intel.parseHolidays(j), LocalDate.now().toString())
            if (up.isNotEmpty()) list += IntelRecord(Intel.HOLIDAYS, "Next public holidays", up.joinToString("\n") { "${it.date}  ${it.name}" },
                "Nager.Date public holiday service", null, "Refresh each year; local and regional holidays may differ", live = false, fetchedAtMillis = holidayAt)
        }
        list.toList()
    }
    val covered = records.map { it.category }.toSet()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Destination facts", if (country.isNullOrBlank()) "Country not detected yet" else LangData.countryName(country), com.travelmate.app.ui.theme.PageIcons.Intel)
            com.travelmate.app.ui.theme.HintText("Every item shows its source, when it was last verified, how long it stays valid and whether it is saved or live. \"Not verified\" means nobody has checked it against an official source, so confirm anything important.")
            Button(enabled = !busy && online && !country.isNullOrBlank(), onClick = { fetch() }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Updating…" else if (holidayJson == null) "Get public holidays" else "Update holidays") }
            if (!online) Text("Offline: showing what is saved on the phone.", style = MaterialTheme.typography.bodySmall)
            if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
        }
        items(records) { r ->
            AppCard(title = "${r.category}: ${r.title}") {
                Text(r.body, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Source: ${r.source}\n" +
                        "Last verified: ${r.lastVerified ?: "Not verified"}\n" +
                        "Valid: ${r.validity}\n" +
                        (if (r.live) "Live" else "Saved" + (r.fetchedAtMillis?.let { ", downloaded ${fmt.format(Date(it))}" } ?: ", bundled in the app")),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            AppCard(title = "Official travel advice") {
                Text("For visas, health and safety warnings, use the official source. I do not summarise them, because they change and a wrong summary can hurt you.", style = MaterialTheme.typography.bodyMedium)
                Intel.officialLinks.forEach { (label, url) ->
                    TextButton(onClick = { runCatching { com.travelmate.app.security.LockGrace.expectExternal(); ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) { Text(label) }
                }
            }
        }
        item {
            val missing = Intel.all.filter { it !in covered && it != Intel.ADVISORY }
            AppCard(title = "Not available yet") {
                Text(missing.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                Text("These need a checked source before I will show them. They are not guessed.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
