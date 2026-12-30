package com.travelmate.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

/**
 * The Places page: every place, with ONE "This month" control (the chip in the list; the Filters sheet picks any other month).
 * Old links to Destinations and Seasons both land here; Seasons opens it with the "This month" chip already on ([thisMonth]).
 */
@Composable
fun PlacesPage(thisMonth: Boolean, onMode: (Boolean) -> Unit, onOpenPlanner: (String) -> Unit, onOpenDestination: (String) -> Unit, initialId: String?) {
    // the request is used once, so the chip can be switched off afterwards
    LaunchedEffect(thisMonth) { if (thisMonth) onMode(false) }
    Box(Modifier.fillMaxSize()) {
        com.travelmate.app.ui.theme.DarkScope { DestinationsScreen(onOpenPlanner = onOpenPlanner, initialId = initialId, startThisMonth = thisMonth) }   // photo-led page with its own dark look, also in the light look
    }
}
