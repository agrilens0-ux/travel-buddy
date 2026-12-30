package com.travelmate.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.backup.BackupInfo
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.TravelMode
import com.travelmate.app.money.RateStore
import com.travelmate.app.security.LockGrace
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.NavRow
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget

/**
 * One page with every setting in a section. A control that already lives on another page is linked, not copied: AI settings and
 * Backup and security open their own pages; listening and translation quality are the same controls used in the Translate tab.
 */
@Composable
fun SettingsHubScreen(onOpenPage: (String) -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val ai = remember { AiSettings(ctx) }
    val trip = remember { TripState(ctx) }
    val rates = remember { RateStore(ctx) }
    var more by remember { mutableStateOf(false) }
    var homeDialog by remember { mutableStateOf(false) }
    var backupRemind by remember { mutableStateOf(BackupInfo.remindersOn(ctx)) }
    var senior by remember(tick) { mutableStateOf(trip.mode == TravelMode.SENIOR) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item { ScreenHeader("All settings", "One place for how the app behaves", PageIcons.Settings) }

        item {
            AppCard(title = "AI") {
                val status = if (ai.enabled && ai.hasKey()) "On, using ${ai.provider.name.lowercase().replaceFirstChar { it.uppercase() }}" else "Off. Nothing is sent to any AI service."
                NavRow(PageIcons.Assistant, "AI settings", status) { onOpenPage("Settings") }
                HintText("Key, provider and the monthly limit are on the AI settings page.")
            }
        }

        item {
            AppCard(title = "Listening and translation quality") {
                ListeningQuality(onChange = { tick++ })
            }
        }

        item {
            AppCard(title = "Appearance") {
                val look = com.travelmate.app.ui.theme.ThemePrefs.current
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(com.travelmate.app.ui.theme.ThemePrefs.Look.DARK to "Dark", com.travelmate.app.ui.theme.ThemePrefs.Look.LIGHT to "Light", com.travelmate.app.ui.theme.ThemePrefs.Look.SYSTEM to "Auto").forEach { (l, name) ->
                        androidx.compose.material3.FilterChip(
                            modifier = Modifier.weight(1f).touchTarget(), selected = look == l,
                            onClick = { com.travelmate.app.ui.theme.ThemePrefs.set(ctx, l) }, label = { Text(name, maxLines = 1) },
                        )
                    }
                }
                HintText("Dark is easiest on the eyes at night and on battery; Light is easier to read in bright sun; Auto follows your phone's own setting.")
            }
        }

        item {
            AppCard(title = "Home country and currency") {
                @Suppress("UNUSED_VARIABLE") val refresh = tick      // read so the card redraws after the dialog saves
                val home = if (trip.homeCountry.isBlank()) "Not set" else LangData.countryName(trip.homeCountry)
                Text("Home: $home", style = MaterialTheme.typography.titleSmall)
                Text("Money totals use ${rates.homeCurrency}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { homeDialog = true }, modifier = Modifier.touchTarget()) { Text(if (trip.homeSaved) "Change home" else "Set my home") }
            }
        }

        if (more) item {
            AppCard(title = "Units") {
                Text("Kilometres, metres and degrees Celsius", style = MaterialTheme.typography.titleSmall)
                HintText("Fixed for now. Money always shows in your home currency, with the local price beside it.")
            }
        }

        item {
            AppCard(title = "Notifications") {
                OutlinedButton(onClick = {
                    Launch.start(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName), "Open Settings, Apps, Travel Buddy, Notifications yourself.")
                }, modifier = Modifier.touchTarget()) { Text("Open the phone's notification settings") }
                SwitchRow(backupRemind, { backupRemind = it; BackupInfo.setRemindersOn(ctx, it) }, Modifier.touchTarget()) {
                    Column(Modifier.weight(1f)) {
                        Text("Remind me to back up", style = MaterialTheme.typography.titleSmall)
                        Text("A quiet nudge when your last backup is old", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HintText("Plan reminders and the safety check-in are set where you create them (Trip, Plan and SOS).")
            }
        }

        item {
            AppCard(title = "Home-screen widget") {
                var showPlan by remember { mutableStateOf(com.travelmate.app.widget.WidgetPrefs.showPlan(ctx)) }
                SwitchRow(showPlan, { showPlan = it; com.travelmate.app.widget.WidgetPrefs.setShowPlan(ctx, it) }, Modifier.touchTarget()) {
                    Column(Modifier.weight(1f)) {
                        Text("Show my next plan on the widget", style = MaterialTheme.typography.titleSmall)
                        Text("Off: the \"Next plan\" widget shows no details", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HintText("When on, anyone who sees your home screen can read the title and time of your next plan item, even with the phone locked. Add the widget from the home screen: long-press, Widgets, Travel Buddy.")
            }
        }

        if (more) item {
            var wayKm by remember { mutableIntStateOf(com.travelmate.app.data.WayBackPrefs.km(ctx)) }
            AppCard(title = "Way back") {
                Text("Offer the way back to my hotel when I am offline and further away than:", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {   // dp
                    com.travelmate.app.logic.WayBack.CHOICES.forEach { km ->
                        androidx.compose.material3.FilterChip(
                            modifier = Modifier.weight(1f), selected = wayKm == km, onClick = { wayKm = km; com.travelmate.app.data.WayBackPrefs.setKm(ctx, km) },
                            label = { Text(com.travelmate.app.logic.WayBack.label(km)) },
                        )
                    }
                }
                HintText("Only while the app is open and the phone has no internet. It uses the phone's last known position, never your position sent anywhere.")
            }
        }

        item {
            AppCard(title = "Text size") {
                SwitchRow(senior, { on ->
                    val prefs = ctx.getSharedPreferences("tm_trip", android.content.Context.MODE_PRIVATE)
                    if (on) { prefs.edit().putString("mode_before_senior", trip.mode.name).apply(); trip.mode = TravelMode.SENIOR }
                    else trip.mode = TravelMode.from(prefs.getString("mode_before_senior", null)).takeIf { it != TravelMode.SENIOR } ?: TravelMode.HOLIDAY
                    senior = on
                }, Modifier.touchTarget()) {
                    Column(Modifier.weight(1f)) {
                        Text("Larger text (Senior and accessible)", style = MaterialTheme.typography.titleSmall)
                        Text("Bigger text everywhere and the simplest shortcuts on Home", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HintText("Other trip kinds follow your phone's own text size (Android Settings, Display).")
            }
        }

        if (more) item {
            AppCard(title = "App language") {
                Text("English", style = MaterialTheme.typography.titleSmall)
                HintText("Travel Buddy is in English only today. Translation between other languages is separate, see Language packs.")
            }
        }

        item {
            AppCard(title = "Lock") {
                val lockCtx = androidx.compose.ui.platform.LocalContext.current
                var graceMs by remember { mutableStateOf(LockGrace.normalMs) }
                Text("Locks ${LockGrace.label(graceMs)} after you leave the app", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LockGrace.CHOICES.forEach { ms ->
                        androidx.compose.material3.FilterChip(selected = graceMs == ms, onClick = { LockGrace.save(lockCtx, ms); graceMs = ms }, label = { Text(if (ms < 60_000L) "30 sec" else "${ms / 60_000} min") })
                    }
                }
                HintText("A longer wait means fewer PIN prompts when you switch to maps or the camera; a shorter one protects your documents better if the phone is lost.")
                HintText("It waits ${LockGrace.EXTERNAL_MS / 60_000} minutes while you use the camera or another app on the app's behalf. Your PIN and the decoy PIN are on the Backup and security page.")
                NavRow(PageIcons.Safety, "Backup and security", "PIN, decoy PIN, wipe limit, backups") { onOpenPage("Safety") }
            }
        }
        if (!more) item { androidx.compose.material3.TextButton(onClick = { more = true }, modifier = Modifier.fillMaxWidth()) { Text("More: way back, units, app language") } }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }

    if (homeDialog) HomeSetupDialog(trip, rates, onDismiss = { homeDialog = false }, onSaved = { homeDialog = false; tick++ })
}
