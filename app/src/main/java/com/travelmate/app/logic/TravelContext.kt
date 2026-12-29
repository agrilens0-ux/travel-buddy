package com.travelmate.app.logic

import java.time.Instant
import java.time.ZoneId

/** What is saved on the phone for use with no internet. */
data class OfflineResources(
    val languagePacks: Set<String> = emptySet(), val speechModels: Int = 0, val mapAreas: Int = 0,
    val savedPlaces: Int = 0, val ratesAgeDays: Long? = null, val savedAnswers: Int = 0, val hotelSaved: Boolean = false,
)

/** Everything the app knows about the traveller's situation right now. It is read on the phone and never sent anywhere. */
data class TravelContext(
    val countryIso: String? = null,
    val mode: TravelMode = TravelMode.HOLIDAY,
    val zoneId: String = ZoneId.systemDefault().id,
    val nowMillis: Long = System.currentTimeMillis(),
    val online: Boolean = true,
    val unmetered: Boolean = true,
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val lowPower: Boolean = false,
    val offline: OfflineResources = OfflineResources(),
    val nextPlanTitle: String? = null,
    val nextPlanMillis: Long? = null,
    val destinationLanguages: List<String> = emptyList(),      // language codes people there speak, best first
    val homeCurrency: String = "USD",
    val localCurrency: String? = null,
    val keyForAiSaved: Boolean = false,
    val notificationsOn: Boolean = true,
    val hasTelephony: Boolean = true,
) {
    val localHour: Int get() = Instant.ofEpochMilli(nowMillis).atZone(runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.systemDefault())).hour
    val minutesToNextPlan: Long? get() = nextPlanMillis?.let { (it - nowMillis) / 60_000L }?.takeIf { it >= -30 }
    /** The destination language the traveller has NOT prepared yet, if any. */
    val missingLanguage: String? get() =
        // a country can have many languages (India has a dozen): only nudge when NONE of them is on the phone yet
        if (destinationLanguages.any { it != "en" && it in offline.languagePacks }) null else destinationLanguages.firstOrNull { it != "en" }
}

enum class Status { READY, LIMITED, UNAVAILABLE }

data class Capability(val name: String, val status: Status, val detail: String, val fixGroup: String? = null, val fixSub: String? = null)

data class Suggestion(val text: String, val group: String, val sub: String, val priority: Int)

/** Turns the situation into honest statements about what works now, and a few well-timed suggestions. Pure logic: easy to test. */
object Capabilities {
    private fun age(d: Long?) = when { d == null -> null; d == 0L -> "today"; d == 1L -> "1 day ago"; else -> "$d days ago" }

    fun evaluate(c: TravelContext): List<Capability> = buildList {
        val ready = c.destinationLanguages.isEmpty() || c.destinationLanguages.all { it == "en" } || c.missingLanguage == null
        add(
            when {
                ready && c.destinationLanguages.any { it != "en" } -> Capability("Translation", Status.READY, "The local language pack is on the phone, so it works offline.")
                ready -> Capability("Translation", Status.READY, "English is widely used here; no pack needed.")
                c.online -> Capability("Translation", Status.LIMITED, "The local language pack is not downloaded yet. Download it while you have internet.", "Translate", "Languages")
                else -> Capability("Translation", Status.UNAVAILABLE, "No local language pack and no internet, so only saved phrases work.", "Translate", "Phrases")
            }
        )
        add(
            when {
                c.offline.mapAreas > 0 -> Capability("Maps", Status.READY, "${c.offline.mapAreas} saved map area${if (c.offline.mapAreas == 1) "" else "s"} work offline.")
                c.online -> Capability("Maps", Status.LIMITED, "Works online only. Save your city while you have internet.", "Trip", "Maps")
                else -> Capability("Maps", Status.LIMITED, "No saved area. Only places you already looked at may show. Take me back still works with GPS.", "Trip", "Back")
            }
        )
        add(
            when {
                c.offline.hotelSaved -> Capability("Take me back", Status.READY, "Your hotel is saved. It needs only GPS, not internet.")
                else -> Capability("Take me back", Status.LIMITED, "Save your hotel so it can bring you back.", "Trip", "Back")
            }
        )
        add(
            when {
                c.offline.savedPlaces > 0 -> Capability("Nearby", Status.READY, "${c.offline.savedPlaces} places saved for offline use.")
                c.online -> Capability("Nearby", Status.LIMITED, "Nothing saved yet. Press update while online.", "Trip", "Nearby")
                else -> Capability("Nearby", Status.UNAVAILABLE, "Nothing saved and no internet.", "Trip", "Nearby")
            }
        )
        add(
            when {
                c.homeCurrency == c.localCurrency || c.localCurrency == null -> Capability("Currency", Status.READY, "No conversion needed.")
                c.offline.ratesAgeDays == null -> Capability("Currency", (if (c.online) Status.LIMITED else Status.UNAVAILABLE), "No rates saved yet." + if (c.online) " Update once." else "", "More", "Currency")
                c.offline.ratesAgeDays > 7 -> Capability("Currency", Status.LIMITED, "Rates are ${age(c.offline.ratesAgeDays)}; they may be out of date.", "More", "Currency")
                else -> Capability("Currency", Status.READY, "Rates saved ${age(c.offline.ratesAgeDays)}.")
            }
        )
        add(
            when {
                !c.keyForAiSaved -> Capability("AI guide", Status.UNAVAILABLE, "Switched off. Add your own key in Settings to use it.", "More", "Settings")
                !c.online -> Capability("AI guide", Status.LIMITED, "Needs internet. ${if (c.offline.savedAnswers > 0) "${c.offline.savedAnswers} saved answers are still available." else ""}".trim())
                else -> Capability("AI guide", Status.READY, "Ready, using your own key.")
            }
        )
        add(
            if (c.notificationsOn) Capability("Reminders", Status.READY, "Allowed.")
            else Capability("Reminders", Status.UNAVAILABLE, "Notifications are off, so reminders cannot show.", "More", "Safety")
        )
        add(
            if (c.hasTelephony) Capability("Emergency text", Status.READY, "Opens your messages app. It needs a SIM; the app cannot see whether it was delivered.")
            else Capability("Emergency text", Status.LIMITED, "This phone has no SIM, so it can only share through other apps.", "More", "SOS")
        )
    }

    /** The lowest priority that earns a place on Home. Lower ones (save your hotel, download a language) are already shown by the readiness chips and "Ready to go". */
    const val HOME_MIN_PRIORITY = 75

    /** The one line Home may show right now, or null: low battery, a plan about to start, or being offline with no saved map. */
    fun homeLine(c: TravelContext): Suggestion? = suggestions(c, 10).firstOrNull { it.priority >= HOME_MIN_PRIORITY }

    /** The few things worth telling the traveller right now, most important first (at most [limit]). */
    fun suggestions(c: TravelContext, limit: Int = 3): List<Suggestion> {
        val out = ArrayList<Suggestion>()
        val bat = c.batteryPercent
        if (bat != null && bat <= 20 && !c.charging) out += Suggestion("Battery is at $bat%. Battery saver is on; screenshots of your hotel and booking help if the phone dies.", "Trip", "Back", 100)
        c.minutesToNextPlan?.let { m ->
            if (m in -30..120) out += Suggestion("${c.nextPlanTitle ?: "Your next plan"} ${if (m <= 0) "is starting now" else "starts in ${if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"}"}.", "Trip", "Plan", 90)
        }
        val lang = c.missingLanguage
        if (lang != null && c.online) out += Suggestion("You have internet${if (c.unmetered) " on Wi-Fi" else ""}. Download the local language now, so translation works when you do not.", "Translate", "Languages", if (c.unmetered) 80 else 55)
        if (!c.offline.hotelSaved) out += Suggestion("Save your hotel so Take me back can get you home with no signal.", "Trip", "Back", 70)
        if (c.offline.mapAreas == 0 && c.online && c.unmetered) out += Suggestion("Save an offline map of this area while you are on Wi-Fi.", "Trip", "Maps", 60)
        if (!c.online && c.offline.mapAreas == 0) out += Suggestion("You are offline with no saved map. Take me back still works with GPS.", "Trip", "Back", 75)
        if (!c.notificationsOn) out += Suggestion("Notifications are off, so reminders will not show.", "More", "Safety", 65)
        val h = c.localHour
        if (c.offline.hotelSaved && (h >= 22 || h < 5)) out += Suggestion("It is late. Take me back is one tap away.", "Trip", "Back", 50)
        if (c.mode == TravelMode.BUSINESS && c.minutesToNextPlan?.let { it in 0..180 } == true) out += Suggestion("Meeting soon: your phrases and conversation mode are ready.", "Translate", "Phrases", 45)
        return out.sortedByDescending { it.priority }.distinctBy { it.sub + it.group }.take(limit)
    }
}
