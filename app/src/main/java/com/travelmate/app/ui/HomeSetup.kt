package com.travelmate.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Elderly
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.HomeClock
import com.travelmate.app.logic.TravelMode
import com.travelmate.app.money.RateStore
import com.travelmate.app.ui.theme.AppCard

/** One of the two clocks in the dashboard header: a small label, the time, and a line under it. */
@Composable
fun ClockBlock(label: String, time: String, note: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Surface(
        shape = MaterialTheme.shapes.medium, color = Color(0x26FFFFFF),
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xCCFFFFFF), maxLines = 1)
            Text(time, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1)
            Text(note, style = MaterialTheme.typography.bodySmall, color = Color(0xCCFFFFFF), maxLines = 2)
        }
    }
}

/**
 * Saves where home is: the country gives the time zone (you can pick the city if the country has several) and the currency. The dashboard then
 * shows home time next to the time where you are, and money totals use the home currency.
 */
@Composable
fun HomeSetupDialog(trip: TripState, rates: RateStore, onDismiss: () -> Unit, onSaved: () -> Unit) {
    var iso by remember { mutableStateOf(trip.homeCountry) }
    val zones = remember(iso) {
        if (iso.isBlank()) emptyList() else HomeClock.cleanZones(runCatching { android.icu.util.TimeZone.getAvailableIDs(iso.uppercase()).toList() }.getOrDefault(emptyList()))
    }
    var zone by remember(zones) { mutableStateOf(trip.homeZone.takeIf { it in zones } ?: zones.firstOrNull().orEmpty()) }
    val currency = remember(iso) { if (iso.isBlank()) null else CurrencyLogic.currencyOf(iso) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save your home") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Home is where you live. The dashboard shows its time next to the time where you are, and your money totals use its currency.", style = MaterialTheme.typography.bodySmall)
                CountryPicker(iso, "Home country") { iso = it }
                if (zones.size > 1) {
                    Text("Which city's time?", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(zones) { z -> FilterChip(selected = z == zone, onClick = { zone = z }, label = { Text(HomeClock.city(z)) }) }
                    }
                }
                if (iso.isNotBlank()) Text(
                    buildString {
                        append(if (zone.isBlank()) "No time zone found for ${LangData.countryName(iso)}." else "Time: ${HomeClock.city(zone)}")
                        currency?.let { append("   Currency: $it") }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = iso.isNotBlank() && zone.isNotBlank(), onClick = {
                trip.homeCountry = iso; trip.homeZone = zone; trip.homeSaved = true
                currency?.let { rates.homeCurrency = it }
                onSaved()
            }) { Text("Save home") }
        },
        dismissButton = {
            Row {
                if (trip.homeSaved) TextButton(onClick = { trip.homeCountry = ""; trip.homeZone = ""; trip.homeSaved = false; onSaved() }) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private fun modeIcon(m: TravelMode): ImageVector = when (m) {
    TravelMode.BUSINESS -> Icons.Filled.BusinessCenter
    TravelMode.HOLIDAY -> Icons.Filled.BeachAccess
    TravelMode.FAMILY -> Icons.Filled.FamilyRestroom
    TravelMode.SOLO -> Icons.Filled.Person
    TravelMode.SENIOR -> Icons.Filled.Elderly
}

private fun shortLabel(m: TravelMode): String = when (m) {
    TravelMode.BUSINESS -> "Business"; TravelMode.HOLIDAY -> "Holiday"; TravelMode.FAMILY -> "Family"; TravelMode.SOLO -> "Solo"; TravelMode.SENIOR -> "Senior"
}

/** The five kinds of trip as round icons, right under the header. Tapping one changes the shortcuts and tips (and text size for Senior). */
@Composable
fun TravelModeRow(mode: TravelMode, onPick: (TravelMode) -> Unit) {
    // (labels in rows with a fixed number of slots, like this one and the bottom tabs, stop growing at 120% so a word never breaks in the middle)
    AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TravelMode.entries.forEach { m ->
                val selected = m == mode
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { onPick(m) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(shape = CircleShape, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant) {
                        Icon(modeIcon(m), shortLabel(m), tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(11.dp).size(24.dp))
                    }
                    CapFontScale(1.2f) {
                        Text(
                            shortLabel(m), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Text(mode.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Text inside this block grows with the phone's "font size" setting, but only up to [max] times. For labels that sit in a row of a fixed number of slots
 * (the travel modes, the bottom tabs): at 160% a word like "Translate" would otherwise break in the middle ("Transl / ate").
 */
@androidx.compose.runtime.Composable
fun CapFontScale(max: Float, content: @androidx.compose.runtime.Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale.coerceAtMost(max)),
        content = content,
    )
}

/**
 * A settings row with a switch: the whole row is ONE switch for the screen reader ("Remind me to back up, switch, on") and the whole row is the
 * tap target, not just the small switch. Put the texts in [content]; the switch is added at the end. (Audit UX-039.)
 */
@androidx.compose.runtime.Composable
fun SwitchRow(
    checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().toggleable(value = checked, enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        content()
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** A tick box with its sentence: tapping anywhere on the line toggles it (the box alone is a small target, hard for big fingers and for Senior mode). */
@androidx.compose.runtime.Composable
fun LabeledCheck(checked: Boolean, onChange: (Boolean) -> Unit, label: String, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().toggleable(value = checked, role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Checkbox(checked = checked, onCheckedChange = null)
        Text(label, style = style, modifier = Modifier.weight(1f).padding(start = 8.dp, top = 6.dp, bottom = 6.dp))
    }
}
