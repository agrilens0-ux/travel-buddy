package com.travelmate.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.travelmate.app.data.Pin
import com.travelmate.app.data.ReadyGather
import com.travelmate.app.data.TripReadyStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.HotelBack
import com.travelmate.app.logic.HotelLocal
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.LocalSource
import com.travelmate.app.logic.Nav
import com.travelmate.app.logic.PickupLayout
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * "Take me back to my hotel": the hotel's name, address in English and in the local language, directions, a distance ESTIMATE, a call button,
 * the offline location pin and a full-screen taxi card, with an honest line on what works offline (the saved map, but NOT turn-by-turn).
 */
@Composable
fun HotelBackSection(lang: LangManager, country: String?, pins: List<Pin>, fix: Fix?, onOpen: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val state = remember { TripState(ctx) }
    val store = remember { TripStore(ctx) }
    val ready = remember { TripReadyStore(ctx) }
    val trip = remember { store.active(LocalDate.now()) }
    val tripId = trip?.id ?: "none"
    val pin = trip?.hotelPinId?.let { id -> pins.firstOrNull { it.id == id } } ?: pins.firstOrNull { it.home && it.kind == "hotel" } ?: pins.firstOrNull { it.kind == "hotel" } ?: pins.firstOrNull { it.home }
    var name by remember(pin?.id) { mutableStateOf(state.hotelName.ifBlank { pin?.name.orEmpty() }) }
    var address by remember { mutableStateOf(state.hotelAddress) }
    var phone by remember { mutableStateOf(state.hotelPhone) }
    var local by remember { mutableStateOf(ready.hotelLocal(tripId)) }
    var editing by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var taxi by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf("Please take me to this address.") }
    var mapSaved by remember { mutableStateOf(false) }
    var placesOnly by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }       // secondary tools stay folded: the page leads with the address, the distance and one big button
    val code = remember(trip?.country, country) { HotelBack.localLanguage(trip?.country?.ifBlank { null } ?: country.orEmpty()) }

    LaunchedEffect(pin?.id) {
        if (trip != null) withContext(Dispatchers.IO) { runCatching { ReadyGather.gather(ctx, trip) }.getOrNull()?.let { mapSaved = it.mapSaved; placesOnly = it.mapPlacesOnly } }
    }
    LaunchedEffect(code) {
        if (code != null) request = runCatching { lang.translate("Please take me to this address.", "en", code) }.getOrDefault("").ifBlank { "Please take me to this address." }
    }
    fun save() { state.hotelName = name.trim(); state.hotelAddress = address.trim(); state.hotelPhone = phone.trim(); ready.setHotelLocal(tripId, local) }

    if (taxi) TaxiFullScreen(HotelBack.taxiLines(request, name, local.text, address, phone)) { taxi = false }

    AppCard(title = "My hotel") {
        if (pin == null && name.isBlank() && address.isBlank()) HintText("No hotel saved yet. Add the name and address below, and save the place on the map, so this page can bring you back.")
        if (name.isNotBlank()) Text(name, style = MaterialTheme.typography.titleLarge, color = BrandNow.gold)
        Text(if (address.isBlank()) "Address in English: not added yet" else "Address (English): $address", style = MaterialTheme.typography.bodyMedium)
        if (local.text.isNotBlank()) {
            Text("Address (local language): ${local.text}", style = MaterialTheme.typography.bodyMedium)
            HintText(local.source.label)
        } else Text("Address (local language): not added yet", style = MaterialTheme.typography.bodyMedium)
        if (phone.isNotBlank()) Text("Phone: $phone", style = MaterialTheme.typography.bodyMedium)

        // distance: an estimate from the last known position
        val here = fix?.let { LatLon(it.lat, it.lon) }
        if (pin != null) {
            if (here != null) {
                val ageMin = ((System.currentTimeMillis() - fix.timeMillis) / 60_000L).coerceAtLeast(0)
                Text(HotelBack.distanceText(Nav.distanceM(here, LatLon(pin.lat, pin.lon)), ageMin), style = MaterialTheme.typography.titleSmall)
            } else Text("Distance: no position yet. It appears when the phone finds where you are.", style = MaterialTheme.typography.bodySmall)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pin != null) FilledTonalButton(onClick = { msg = Directions.open(ctx, LatLon(pin.lat, pin.lon), name.ifBlank { pin.name }) ?: "" }, modifier = Modifier.touchTarget()) { Icon(Icons.Filled.Navigation, null); Text("  Directions") }
            if (phone.isNotBlank()) FilledTonalButton(onClick = { msg = Launch.dial(ctx, HotelBack.dialable(phone)) ?: "" }, modifier = Modifier.touchTarget()) { Icon(Icons.Filled.Call, null); Text("  Call hotel") }
        }
        Button(enabled = name.isNotBlank() || address.isNotBlank() || local.text.isNotBlank(), onClick = { save(); taxi = true }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Show to taxi driver (full screen)") }

        // the offline location pin: coordinates are text, so they work with no signal
        if (pin != null && more) {
            val at = LatLon(pin.lat, pin.lon)
            Text("Offline location pin: ${Nav.decimal(at)}", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { clip.setText(AnnotatedString(HotelBack.shareText(name, local.text, address, phone, at))); msg = "Hotel details copied." }, modifier = Modifier.touchTarget()) { Icon(Icons.Filled.ContentCopy, null); Text("  Copy") }
                TextButton(onClick = { msg = Launch.start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, HotelBack.shareText(name, local.text, address, phone, at)), "Share hotel"), "No app is available to share with. Use Copy.") ?: "" }, modifier = Modifier.touchTarget()) { Icon(Icons.Filled.Share, null); Text("  Share") }
            }
        }

        // honest status: map pictures versus turn-by-turn
        Text(HotelBack.mapStatus(mapSaved, placesOnly), style = MaterialTheme.typography.bodySmall, color = if (mapSaved) BrandNow.gold else MaterialTheme.colorScheme.error)
        if (!mapSaved) OutlinedButton(onClick = { onOpen("Trip", "Maps") }, modifier = Modifier.touchTarget()) { Text("Save map area") }
        if (more) {
            Text(HotelBack.NAV_STATUS, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { msg = Directions.getOfflineApp(ctx) ?: "" }, modifier = Modifier.touchTarget()) { Text("Get Organic Maps") }
        }
        TextButton(onClick = { more = !more }, modifier = Modifier.touchTarget()) { Text(if (more) "Show less" else "More: offline pin, sharing, offline navigation app") }

        OutlinedButton(onClick = { editing = !editing }, modifier = Modifier.touchTarget()) { Text(if (editing) "Close editing" else "Edit hotel details") }
        if (editing) {
            OutlinedTextField(name, { name = it.take(100) }, label = { Text("Hotel name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(address, { address = it.take(300) }, label = { Text("Address in English") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(local.text, { local = HotelLocal(it.take(300), LocalSource.TYPED) }, label = { Text("Address in the local language (type or paste it)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(phone, { phone = it.take(30) }, label = { Text("Hotel phone") }, modifier = Modifier.fillMaxWidth())
            if (local.text.isBlank() && address.isNotBlank()) {
                if (code == null) HintText("English is used in this country, so there may be no local-language line to add.")
                else OutlinedButton(onClick = {
                    scope.launch {
                        val t = runCatching { lang.translate(address, "en", code) }.getOrDefault("")
                        if (t.isBlank()) msg = "Download the ${LangData.name(code)} language pack first (Translate > Languages)."
                        else { local = HotelLocal(t, LocalSource.TRANSLATED); msg = "Translated on the phone. Machine translation of an address can be wrong: ask the hotel for the exact local text." }
                    }
                }, modifier = Modifier.touchTarget()) { Text("Translate the address to ${LangData.name(code)} (offline translator)") }
            }
            Button(onClick = { save(); editing = false; msg = "Saved." }, modifier = Modifier.touchTarget()) { Text("Save") }
        }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
    }
}

/** The full-screen card for a taxi driver: the request in the local language, the name, the local address as big as it fits, then English and the phone. */
@Composable
private fun TaxiFullScreen(l: HotelBack.TaxiLines, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.White).padding(20.dp)) {
            val w = maxWidth.value - 8; val h = maxHeight.value
            val big = PickupLayout.fitSp(l.local.ifBlank { l.english }, w, h * 0.34f, 54, 20)
            val mid = PickupLayout.fitSp(l.english, w, h * 0.16f, 30, 14)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                if (l.request.isNotBlank()) Text(l.request, color = Color.Black, fontSize = PickupLayout.fitSp(l.request, w, h * 0.12f, 34, 16).sp, lineHeight = (PickupLayout.fitSp(l.request, w, h * 0.12f, 34, 16) * 1.2f).sp, textAlign = TextAlign.Center)
                if (l.name.isNotBlank()) Text(l.name, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = PickupLayout.fitSp(l.name, w, h * 0.12f, 40, 16).sp, lineHeight = (PickupLayout.fitSp(l.name, w, h * 0.12f, 40, 16) * 1.2f).sp, textAlign = TextAlign.Center)
                if (l.local.isNotBlank()) Text(l.local, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = big.sp, lineHeight = (big * 1.15f).sp, textAlign = TextAlign.Center)
                if (l.english.isNotBlank()) Text(l.english, color = Color(0xFF333333), fontSize = (if (l.local.isBlank()) big else mid).sp, lineHeight = ((if (l.local.isBlank()) big else mid) * 1.2f).sp, textAlign = TextAlign.Center)
                if (l.phone.isNotBlank()) Text(l.phone, color = Color.Black, fontSize = 26.sp, lineHeight = 32.sp, textAlign = TextAlign.Center)
                Button(onClick = onClose, modifier = Modifier.touchTarget()) { Text("Close") }
            }
        }
    }
}
