package com.travelmate.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.travelmate.app.ui.theme.SegmentedTabs
import com.travelmate.app.ui.theme.Space

/**
 * Destinations and "This month" as one page. A two-way switch at the top chooses between browsing every place and seeing
 * the best places for a month. Old links to Destinations and Seasons both land here.
 */
@Composable
fun PlacesPage(thisMonth: Boolean, onMode: (Boolean) -> Unit, onOpenPlanner: (String) -> Unit, onOpenDestination: (String) -> Unit, initialId: String?) {
    Column(Modifier.fillMaxSize()) {
        SegmentedTabs(listOf("All places", "This month"), if (thisMonth) 1 else 0, Modifier.padding(bottom = Space.S)) { onMode(it == 1) }
        Box(Modifier.fillMaxSize()) {
            if (thisMonth) BestPlacesByMonthScreen(onOpenDestination)
            else DestinationsScreen(onOpenPlanner = onOpenPlanner, initialId = initialId)
        }
    }
}
