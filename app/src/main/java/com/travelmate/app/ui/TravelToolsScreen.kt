package com.travelmate.app.ui

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.travelmate.app.logic.SunTimes
import com.travelmate.app.logic.TipHelper
import com.travelmate.app.logic.UnitConv
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.touchTarget
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A few small tools that all work with no internet: converter, tip helper, sunrise and sunset, torch. Nothing is sent anywhere. */
@Composable
fun TravelToolsScreen() {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Travel tools", "Small helpers that work with no internet", com.travelmate.app.ui.theme.PageIcons.Ready)
        ToolCard("Unit converter") { ConverterTool() }
        ToolCard("Tip and rounding") { TipTool() }
        ToolCard("Sunrise and sunset") { SunTool() }
        ToolCard("Torch") { TorchTool() }
    }
}

/** A card that starts folded; tap the title to open it. */
@Composable
private fun ToolCard(title: String, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    AppCard {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = !open }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Close" else "Open")
        }
        if (open) content()
    }
}

@Composable
private fun ConverterTool() {
    var pair by remember { mutableIntStateOf(0) }
    var aToB by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    val p = UnitConv.PAIRS[pair]
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            UnitConv.PAIRS.chunked(3).forEachIndexed { row, group ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEachIndexed { i, u ->
                        val idx = row * 3 + i
                        FilterChip(selected = pair == idx, onClick = { pair = idx; text = "" }, label = { Text(u.name) })
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (aToB) "${p.a} to ${p.b}" else "${p.b} to ${p.a}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { aToB = !aToB }) { Text("Swap") }
        }
        OutlinedTextField(
            value = text, onValueChange = { text = it.take(15) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Number in ${if (aToB) p.a else p.b}") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        val v = UnitConv.parse(text)
        if (v != null) Text("${UnitConv.format(v)} ${if (aToB) p.a else p.b} = ${UnitConv.format(UnitConv.convert(pair, v, aToB))} ${if (aToB) p.b else p.a}", style = MaterialTheme.typography.titleLarge)
        else if (text.isNotBlank()) HintText("Type a number, for example 12.5")
    }
}

@Composable
private fun TipTool() {
    var bill by remember { mutableStateOf("") }
    var percent by remember { mutableStateOf("10") }
    var people by remember { mutableStateOf("1") }
    var roundUp by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // what is usual where the trip is, from the bundled country notes (a custom, not a rule: always say so)
    val custom = remember { runCatching { com.travelmate.app.data.TripStore(ctx).active()?.country }.getOrNull()?.lowercase()?.let { com.travelmate.app.logic.Essentials.byCountry[it]?.tipping } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (custom != null) Text("Where your trip is: $custom.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(bill, { bill = it.take(12) }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("Bill") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(percent, { percent = it.take(5) }, singleLine = true, modifier = Modifier.weight(1f), label = { Text("Tip %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(people, { people = it.filter(Char::isDigit).take(3) }, singleLine = true, modifier = Modifier.weight(1f), label = { Text("People") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Round the total up to a whole number", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(roundUp, { roundUp = it })
        }
        val b = UnitConv.parse(bill); val pc = UnitConv.parse(percent); val n = people.toIntOrNull()
        val r = if (b != null && pc != null && n != null) TipHelper.calc(b, pc, n, roundUp) else null
        if (r != null) {
            Text("Tip: ${money(r.tip)}", style = MaterialTheme.typography.titleMedium)
            Text("Total: ${money(r.total)}", style = MaterialTheme.typography.titleMedium)
            if (n != null && n > 1) Text("Each person: ${money(r.perPerson)}", style = MaterialTheme.typography.titleLarge)
        } else if (bill.isNotBlank()) HintText("Check the numbers. The bill and tip must be 0 or more, and at least 1 person.")
        HintText("Tipping customs differ by country. Check Country essentials if you are not sure.")
    }
}

private fun money(v: Double) = String.format(java.util.Locale.US, "%.2f", v)

@Composable
private fun SunTool() {
    val ctx = LocalContext.current
    val loc = rememberFix(active = true, stopAfterFix = true)          // the card is only composed while open: GPS runs just then, and stops at the first position
    val granted by loc.granted
    val fix by loc.fix
    val f = fix
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!granted && f == null) {
            Text("To work out the sun times, the phone needs its last known position. This stays on the phone.", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = loc.request, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Allow location") }
            LocationDeniedNote(loc, "Sun times need your position")
        } else if (f == null) {
            Text("The phone does not know where you are yet. Open Take me back or the Compass outside for a moment, then come back.", style = MaterialTheme.typography.bodyMedium)
        } else {
            val zone = ZoneId.systemDefault()
            val day = SunTimes.compute(f.lat, f.lon, LocalDate.now(zone))
            val fmt = DateTimeFormatter.ofPattern("HH:mm")
            fun at(ms: Long?) = ms?.let { fmt.format(Instant.ofEpochMilli(it).atZone(zone)) } ?: "none"
            if (day.note != null) Text(day.note, style = MaterialTheme.typography.titleMedium)
            else {
                Text("Sunrise: ${at(day.sunriseUtcMillis)}", style = MaterialTheme.typography.titleLarge)
                Text("Sunset: ${at(day.sunsetUtcMillis)}", style = MaterialTheme.typography.titleLarge)
            }
            HintText("For today, at the phone's last known position, in the phone's time zone.")
        }
    }
}

@Composable
private fun TorchTool() {
    val ctx = LocalContext.current
    val cm = remember { ctx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager }
    val camId = remember {
        runCatching {
            cm?.cameraIdList?.firstOrNull { id ->
                val c = cm.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true && c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull()
    }
    var on by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    // follow the real torch state (another app may switch it) and always switch it off when the screen is left
    DisposableEffect(camId) {
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == camId) on = enabled }
            override fun onTorchModeUnavailable(cameraId: String) { if (cameraId == camId) { on = false; message = "The torch is being used by another app." } }
        }
        if (camId != null) runCatching { cm?.registerTorchCallback(cb, null) }
        onDispose {
            if (camId != null) runCatching { cm?.unregisterTorchCallback(cb); cm?.setTorchMode(camId, false) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (camId == null) Text("This phone has no torch.", style = MaterialTheme.typography.bodyMedium)
        else {
            Button(onClick = {
                val want = !on
                message = if (runCatching { cm?.setTorchMode(camId, want) }.isSuccess) "" else "The torch could not be switched. Close the camera app and try again."
            }, modifier = Modifier.fillMaxWidth().touchTarget()) { Text(if (on) "Turn the torch off" else "Turn the torch on") }
            HintText("The torch goes off when you leave this page.")
            if (message.isNotEmpty()) HintText(message)
        }
    }
}
