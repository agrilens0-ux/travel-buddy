package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.data.AppDb
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.OfflineResources
import com.travelmate.app.logic.TravelContext
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.money.RateStore

/**
 * Collects the traveller's situation (destination, mode, time zone, connection, battery, what is saved offline, next plan) into one
 * [TravelContext]. Everything is read on the phone; nothing is sent anywhere. Saved-resource counts are re-read when the connection changes.
 */
@Composable
fun rememberTravelContext(db: AppDb, lang: LangManager, maps: MapOffline, rates: RateStore, ai: AiSettings, country: String?): TravelContext {
    val ctx = LocalContext.current
    val online by rememberOnline()
    val pins by db.pins().all().collectAsState(initial = emptyList())
    val events by db.events().all().collectAsState(initial = emptyList())
    val places by db.places().all().collectAsState(initial = emptyList())
    var packs by remember { mutableStateOf(emptySet<String>()) }
    var areas by remember { mutableStateOf(0) }
    var answers by remember { mutableStateOf(0) }
    LaunchedEffect(online) {
        packs = runCatching { lang.downloaded() }.getOrDefault(packs)
        areas = runCatching { maps.list().size }.getOrDefault(areas)
        answers = runCatching { db.aiCache().count() }.getOrDefault(answers)
    }

    val now = System.currentTimeMillis()
    val next = events.filter { it.timeMillis >= now - 30 * 60_000L }.minByOrNull { it.timeMillis }
    val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val mode = ModeBus.mode.value ?: TripState(ctx).mode

    return TravelContext(
        countryIso = country, mode = mode, nowMillis = now, online = online, unmetered = Net.unmetered(ctx),
        batteryPercent = if (level < 0) null else level * 100 / scale.coerceAtLeast(1), charging = charging,
        lowPower = false,
        offline = OfflineResources(languagePacks = packs, mapAreas = areas, savedPlaces = places.size, ratesAgeDays = rates.ageDays(), savedAnswers = answers, hotelSaved = pins.any { it.home }),
        nextPlanTitle = next?.title, nextPlanMillis = next?.timeMillis,
        destinationLanguages = LangData.suggest(country),
        homeCurrency = rates.homeCurrency, localCurrency = CurrencyLogic.currencyOf(country),
        keyForAiSaved = ai.enabled && ai.hasKey(), notificationsOn = NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
        hasTelephony = Launch.hasTelephony(ctx),
    )
}
