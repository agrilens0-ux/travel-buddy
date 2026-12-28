package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.NavRow
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.Space

data class MoreItem(val sub: String, val title: String, val hint: String, val icon: ImageVector)

/** Where a request to open a page ends up. See docs/NAVIGATION.md. */
sealed interface Dest {
    /** A page shown inside a main tab (Translate > Type, Explore > Maps, ...). */
    data class Tab(val group: String, val sub: String) : Dest
    /** A page opened on top of a tab. [group] is the main tab to switch to first, or null to stay where you are. */
    data class Page(val page: String, val group: String?) : Dest
    /** The search page. */
    data object Search : Dest
}

/**
 * The whole structure of the app in one place: four bottom tabs, at most five short pages inside a tab, and everything else
 * opens on top as a page with a Back arrow. Every old name (page names, old group names) still resolves, see [resolve].
 */
object NavData {
    const val HOME = "Home"; const val TRANSLATE = "Translate"; const val EXPLORE = "Explore"; const val TRIP = "Trip"; const val MONEY = "Money"
    /** The four bottom tabs, left to right. Your trip is a page you open from Home (the trip card), not a tab, so [TRIP] below is only a name that old links still use. */
    val tabNames = listOf(HOME, TRANSLATE, EXPLORE, MONEY)
    val translateSubs = listOf("Speak", "Talk", "Type", "Camera")
    val exploreSubs = listOf("Maps", "Nearby", "Places", "Guide", "Planner")
    val moneySubs = listOf("Expenses", "Group", "Currency", "Insights")
    /** The Trip tab is one page that lists everything about your own trip. */
    const val TRIP_HUB = "TripHub"
    val tripSubs = listOf(TRIP_HUB)
    /** Pages that open from the Trip page (Meetings and Clients are listed there only in Business mode, but always open). */
    val tripPages = listOf("Plan", "Docs", "Ready", "Packing", "Trips", "Back", "PickupCard", "Compare", "Meetings", "Clients", "GetReady", "WayBack")

    fun subsOf(group: String): List<String> = when (group) {
        HOME -> listOf(HOME); TRANSLATE -> translateSubs; EXPLORE -> exploreSubs; TRIP -> tripSubs; MONEY -> moneySubs; else -> emptyList()
    }

    /** The short label a second-level tab shows. */
    fun tabLabel(sub: String): String = when (sub) {
        "Destinations" -> "Places"
        "Seasons" -> "This month"
        "Trips" -> "My trips"
        "Docs" -> "Documents"
        "Group" -> "Split"
        "Talk" -> "Two-way"          // Speak = you say a sentence; Two-way = a conversation between two people
        else -> sub
    }

    /** The title of a page, for the Back button and the top bar. */
    fun pageTitle(page: String): String = when (page) {
        "Menu" -> "Menu"; "Search" -> "Search"; "Assistant" -> "Ask"; "TripHub" -> "Trip"
        "Plan" -> "My plan"; "Docs" -> "Documents"; "Ready" -> "Ready to go?"; "Packing" -> "Packing"; "Trips" -> "My trips"
        "Back" -> "Take me back"; "GetReady" -> "Get ready"; "WayBack" -> "Way back"; "PickupCard" -> "Pickup card"; "Compare" -> "Flights and hotels"; "Meetings" -> "Meetings"; "Clients" -> "Clients"
        else -> MoreMenuData.title(page)
    }

    /** Turns any old or new page name (and the old group name it came with) into where it lives now. */
    fun resolve(requestedGroup: String, sub: String): Dest {
        if (sub == "Search") return Dest.Search
        val s = when (sub) { "Phrases", "Chat" -> "Type"; "Taxi" -> "Back"; "Destinations", "Seasons" -> "Places"; else -> sub }
        if (s == HOME) return Dest.Tab(HOME, HOME)
        if (s == TRIP_HUB) return Dest.Page(TRIP_HUB, TRIP)          // the trip page opens over Home
        tabNames.firstOrNull { it != HOME && s in subsOf(it) }?.let { return Dest.Tab(it, s) }
        if (s in tripPages) return Dest.Page(s, TRIP)
        if (s == "Assistant" || s == "Menu" || s in MoreMenuData.subs) return Dest.Page(s, null)
        // an unknown page: go to the tab that was asked for (old names: AI becomes Ask, More becomes the Menu)
        return when (requestedGroup) {
            "AI" -> Dest.Page("Assistant", null)
            "More" -> Dest.Page("Menu", null)
            TRIP -> Dest.Page(TRIP_HUB, TRIP)
            TRANSLATE, EXPLORE, MONEY -> Dest.Tab(requestedGroup, subsOf(requestedGroup).first())
            else -> Dest.Tab(HOME, HOME)
        }
    }
}

/** What is on the Trip page: everything that belongs to your own trip, with one line each. */
object TripHubData {
    val items: List<MoreItem> get() = listOf(
        MoreItem("Plan", "My plan", "Flights, hotels and things booked, with reminders", PageIcons.Plan),
        MoreItem("Docs", "Documents", "Passport, visa, tickets, insurance and cards", PageIcons.Docs),
        MoreItem("Ready", "Ready to go?", "A check of language packs, maps, money and documents", Icons.Filled.CheckCircle),
        MoreItem("Packing", "Packing and to-do", "What to take, and things to do before you go", PageIcons.Packing),
        MoreItem("Trips", "My trips", "Trips saved or shared with you", Icons.Filled.Luggage),
        MoreItem("PickupCard", "Pickup name card", "A big card to hold up at the airport", Icons.Filled.Badge),
        MoreItem("Compare", "Flights and hotels", "Open travel sites with your search filled in", Icons.Filled.Flight),
    )
    val business: List<MoreItem> get() = listOf(
        MoreItem("Meetings", "Meetings", "Who you meet, notes and follow-ups", PageIcons.Meetings),
        MoreItem("Clients", "Clients", "People and companies you work with", PageIcons.Clients),
    )
}

/** What is in the Menu (opened from the top bar), under five plain headings. Nothing here is a bottom tab, and no page is listed twice. */
object MoreMenuData {
    val sections: List<Pair<String, List<MoreItem>>> get() = listOf(
        "Me" to listOf(
            MoreItem("MyDetails", "My details", "Your name and contact, used on cards and groups", PageIcons.Profile),
            MoreItem("Notes", "Notes", "Saved conversations, camera translations and your own notes", PageIcons.Chat),
            MoreItem("Travels", "My travels", "Days abroad and Schengen days", PageIcons.Travels),
        ),
        "Safety and backup" to listOf(
            MoreItem("Kit", "Emergency kit", "Medical card, send where you are, what to do if something is lost", PageIcons.Sos),
            MoreItem("SOS", "Emergency numbers", "Who to call here, and tell someone you are safe", PageIcons.Sos),
            MoreItem("Safety", "Backup and security", "Backup, safety copies, PIN, emergency contacts", PageIcons.Safety),
            MoreItem("Vault", "Passwords", "Saved passwords, encrypted", PageIcons.Vault),
            MoreItem("Privacy", "Privacy and storage", "What is protected and what takes space", PageIcons.Privacy),
        ),
        "Travel tools" to listOf(
            MoreItem("ShowLocal", "Show this to a local", "Big full-screen cards: allergies, address, help, in the local language", Icons.Filled.Translate),
            MoreItem("Compass", "Compass", "North, south, east and west, with no internet", Icons.Filled.Explore),
            MoreItem("TravelTools", "Converter, tip, sun times, torch", "Small tools that work offline", Icons.Filled.Build),
            MoreItem("Offline", "Offline Center", "Everything downloaded, its size, and what to get for your trip", Icons.Filled.CloudDownload),
            MoreItem("Languages", "Language packs", "Download languages so translation works offline", PageIcons.Languages),
            MoreItem("Essentials", "Country essentials", "Plugs, driving side, tipping, dialling", PageIcons.Essentials),
            MoreItem("Time", "Time and calls", "Home time, other cities, jet lag", PageIcons.Time),
            MoreItem("Intel", "Destination facts", "Holidays and local facts, with their source", PageIcons.Intel),
        ),
        "Settings" to listOf(
            MoreItem("AllSettings", "All settings", "Listening, translation, home, notifications, text size, lock", Icons.Filled.Tune),
            MoreItem("Settings", "AI settings", "Optional: add your own key to turn on the AI guide", PageIcons.Settings),
        ),
        "Help and support" to listOf(
            MoreItem("Help", "Help and support", "How-to steps, privacy, terms, about, report a problem", Icons.Filled.SupportAgent),
        ),
    )

    /** Pages that open from the Help page (not listed in the Menu itself). */
    val subPages: List<Pair<String, String>> = listOf(
        "HelpHowTo" to "How to use the app", "HelpPrivacy" to "Privacy policy", "HelpTerms" to "Terms of use",
        "HelpAbout" to "About", "HelpCredits" to "Credits and licences", "HelpReport" to "Report a problem",
    )

    /** Every page that lives in the Menu, including the pages opened from the Help page. */
    val subs: Set<String> get() = sections.flatMap { it.second }.map { it.sub }.toSet() + subPages.map { it.first }

    fun title(sub: String): String = sections.flatMap { it.second }.firstOrNull { it.sub == sub }?.title ?: subPages.firstOrNull { it.first == sub }?.second ?: sub
}

@Composable
fun MoreMenuScreen(onPick: (String) -> Unit) {
    // six rows cover what people open; everything else is one tap away (the full list, in its old sections)
    val main = listOf("MyDetails", "Notes", "ShowLocal", "Compass", "Safety", "Offline", "AllSettings", "Help")
    val all = MoreMenuData.sections.flatMap { it.second }
    val showAll = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item { ScreenHeader("Menu", "Everything else, in one place", Icons.Filled.Menu) }
        item(key = "more-main") {
            AppCard { main.mapNotNull { m -> all.firstOrNull { it.sub == m } }.forEach { NavRow(it.icon, it.title, it.hint) { onPick(it.sub) } } }
        }
        item(key = "more-toggle") {
            androidx.compose.material3.TextButton(onClick = { showAll.value = !showAll.value }, Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
                Text(if (showAll.value) "Show fewer" else "More: emergency card, passwords, privacy, language packs, time and facts")
            }
        }
        if (showAll.value) MoreMenuData.sections.forEach { (title, items) ->
            val rest = items.filter { it.sub !in main }
            if (rest.isNotEmpty()) item(key = "more-$title") {
                AppCard(title = title) { rest.forEach { NavRow(it.icon, it.title, it.hint) { onPick(it.sub) } } }
            }
        }
        item {
            Text("Travel Buddy ${com.travelmate.app.BuildConfig.VERSION_NAME}. Made for travellers. Your data stays on this phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}

@Composable
fun TripHubScreen(business: Boolean, onBack: () -> Unit, onPick: (String) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item {
            androidx.compose.material3.Button(
                onClick = onBack, modifier = Modifier.fillMaxWidthTouch(),
            ) {
                androidx.compose.material3.Icon(PageIcons.Back, null)
                Text("  Take me back to my hotel")
            }
        }
        item {
            AppCard(title = "My trip") {
                (TripHubData.items + if (business) TripHubData.business else emptyList()).forEach { NavRow(it.icon, it.title, it.hint) { onPick(it.sub) } }
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}

private fun Modifier.fillMaxWidthTouch(): Modifier = this.then(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp))
