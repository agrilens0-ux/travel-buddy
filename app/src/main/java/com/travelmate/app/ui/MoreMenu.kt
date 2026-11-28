package com.travelmate.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader

data class MoreItem(val sub: String, val title: String, val hint: String, val icon: ImageVector)

/** What is under the More tab, grouped by what you want to do, so nothing has to be hunted for in a long row of tabs. */
object MoreMenuData {
    val sections: List<Pair<String, List<MoreItem>>> get() = listOf(
        "Places and trips" to listOf(
            MoreItem("Destinations", "Destinations", "Places to browse, with a wishlist you can share", Icons.Filled.TravelExplore),
            MoreItem("Seasons", "Where to go this month", "The best places for every month", Icons.Filled.EventAvailable),
            MoreItem("Trips", "My trips", "A trip sent to you by a travel agent, friend or family, day by day", Icons.Filled.Luggage),
        ),
        "Papers and travel info" to listOf(
            MoreItem("Docs", "Documents", "Passport, visa, tickets, insurance and cards", PageIcons.Docs),
            MoreItem("Notes", "Notes", "Saved conversations, camera translations and your own notes", PageIcons.Chat),
            MoreItem("Languages", "Language packs", "Download languages so translation works offline", PageIcons.Languages),
            MoreItem("Essentials", "Country essentials", "Plugs, driving side, tipping, dialling", PageIcons.Essentials),
            MoreItem("Time", "Time and calls", "Home time, other cities, jet lag", PageIcons.Time),
            MoreItem("Intel", "Destination facts", "Holidays and local facts, with their source", PageIcons.Intel),
            MoreItem("Travels", "My travels", "Days abroad and Schengen days", PageIcons.Travels),
            MoreItem("PickupCard", "Pickup name card", "A big card to hold up at the airport", Icons.Filled.Badge),
        ),
        "Safety" to listOf(
            MoreItem("SOS", "SOS", "Emergency numbers, medical card, tell someone", PageIcons.Sos),
            MoreItem("Safety", "Backup and security", "Backup, safety copies, PIN, emergency contacts", PageIcons.Safety),
            MoreItem("Vault", "Passwords", "Saved passwords, encrypted", PageIcons.Vault),
            MoreItem("Privacy", "Privacy and storage", "What is protected and what takes space", PageIcons.Privacy),
        ),
        "App" to listOf(
            MoreItem("Settings", "AI settings", "Your own AI key, if you want the AI guide", PageIcons.Settings),
        ),
    )

    /** Every page that lives under More. */
    /** Pages reached from somewhere else (your name on Home, the Group page), not listed in the menu. */
    private val unlisted = mapOf("MyDetails" to "My details")
    val subs: Set<String> get() = sections.flatMap { it.second }.map { it.sub }.toSet() + unlisted.keys

    fun title(sub: String): String = sections.flatMap { it.second }.firstOrNull { it.sub == sub }?.title ?: unlisted[sub] ?: sub
}

@Composable
fun MoreMenuScreen(onOpen: (String, String) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("More", "Money, papers, safety and settings", Icons.Filled.Apps) }
        MoreMenuData.sections.forEach { (title, items) ->
            item(key = "more-$title") {
                AppCard(title = title) {
                    items.forEach { it ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpen("More", it.sub) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(it.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                            Column(Modifier.weight(1f)) {
                                Text(it.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(it.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}
