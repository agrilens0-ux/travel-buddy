package com.travelmate.app.data

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.travelmate.app.backup.BackupInfo
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.ReadinessCheck
import com.travelmate.app.logic.ReadyFacts
import com.travelmate.app.logic.ReadyGo
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripMath
import com.travelmate.app.logic.TripReadiness
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.money.RateStore
import com.travelmate.app.nearby.AreaPlacesStore
import com.travelmate.app.speech.VoskModels
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/**
 * Looks at the phone for the Ready-to-go checks (language pack, saved map, rates, documents, contacts, medical card, backup, notifications...),
 * read only. [install] registers the checks with [TripReadiness] once, so the dashboard hero, its tile and the Ready page run the same list and
 * show the same number. It blocks, so call it from a background thread (the dashboard and the Ready page do).
 */
object ReadyGather {
    @Volatile private var installed = false
    @Volatile private var maps: MapOffline? = null

    /** Safe to call often. [mapOffline] lets the caller share its own instance. */
    fun install(ctx: Context, mapOffline: MapOffline? = null) {
        if (mapOffline != null && maps == null) maps = mapOffline
        if (installed) return
        synchronized(this) {
            if (installed) return
            val app = ctx.applicationContext
            TripReadiness.register(ReadinessCheck { c -> ReadyGo.evaluate(gather(app, c.trip, c.today), c.trip, c.today) })
            TripReadiness.useLegacy = false          // these checks cover the old eight (language, speech, map, rates, passport, contact, backup, notifications)
            installed = true
        }
    }

    fun gather(ctx: Context, trip: Trip, today: LocalDate = LocalDate.now()): ReadyFacts {
        val app = ctx.applicationContext
        val db = AppDb.get(app)
        val store = TripStore(app)
        val code = trip.country.ifBlank { com.travelmate.app.ui.TripState(app).lastCountry.orEmpty() }.lowercase()
        val first = LangData.suggest(code).firstOrNull()
        val have = runCatching { runBlocking { LangManager(app).downloaded() } }.getOrDefault(emptySet())
        val pins = runCatching { runBlocking { db.pins().all().first() } }.getOrDefault(emptyList())
        val hotelPin = trip.hotelPinId?.let { id -> pins.firstOrNull { it.id == id } }
        val docs = runCatching { runBlocking { db.documents().all().first() } }.getOrDefault(emptyList())
        val mine = TripMath.documentsFor(trip, docs, store.links())
        val events = runCatching { runBlocking { db.events().all().first() } }.getOrDefault(emptyList())
        val myEvents = TripMath.eventsFor(trip, events, store.links())
        fun has(type: String) = mine.any { it.type.equals(type, true) }
        fun titled(vararg words: String) = mine.any { d -> words.any { d.title.contains(it, true) } }
        val areas = runCatching { runBlocking { (maps ?: MapOffline(app).also { maps = it }).list() } }.getOrDefault(emptyList())
        // a map saved while at home (so tagged with the home country) still counts when it covers the hotel
        val tilesSaved = areas.any { it.complete && (code.isBlank() || it.country.isBlank() || it.country.equals(code, true) || (hotelPin != null && it.box()?.let { b -> com.travelmate.app.logic.OfflineCoverage.inside(b, hotelPin.lat, hotelPin.lon) } == true)) }
        val placesSaved = hotelPin?.let { p -> AreaPlacesStore(app).all().any { it.contains(p.lat, p.lon) } } ?: false
        val rates = RateStore(app)
        val cur = CurrencyLogic.currencyOf(code)
        val medical = runCatching { runBlocking { db.medical().get() } }.getOrNull()
        return ReadyFacts(
            country = code, countryName = if (code.isBlank()) "" else LangData.countryName(code),
            languageNeeded = first != null, languageReady = first != null && first in have, languageName = first?.let { LangData.name(it) }.orEmpty(),
            speechApplicable = first != null && VoskModels.entry(first) != null, speechReady = first != null && VoskModels.isInstalled(app, first),
            mapSaved = tilesSaved, mapPlacesOnly = !tilesSaved && placesSaved,
            planCount = myEvents.size,
            currencyNeeded = cur != null && cur != rates.homeCurrency, ratesAgeDays = rates.ageDays(),
            passportExpiry = mine.filter { it.type.equals("Passport", true) && it.expiryDay != null }.maxOfOrNull { it.expiryDay!! }?.let { LocalDate.ofEpochDay(it) },
            hasPassportDoc = has("Passport"),
            hasVisaDoc = has("Visa"),
            hasInsuranceDoc = has("Insurance") || titled("insurance"),
            hasFlightBooking = has("Ticket") || titled("flight", "boarding") || myEvents.any { it.title.contains("flight", true) || it.title.contains("fly ", true) },
            hasHotelDoc = titled("hotel", "booking.com", "reservation", "accommodation") || myEvents.any { it.title.contains("hotel", true) && it.title.contains("check", true) },
            hasHotelPin = hotelPin != null,
            contacts = runCatching { runBlocking { db.contacts().all().first().size } }.getOrDefault(0),
            medicalFilled = medical != null && !medical.isEmpty,
            backupDaysAgo = BackupInfo.daysAgo(app),
            notificationsOn = NotificationManagerCompat.from(app).areNotificationsEnabled(),
            manual = TripReadyStore(app).manual(trip.id),
        )
    }
}
