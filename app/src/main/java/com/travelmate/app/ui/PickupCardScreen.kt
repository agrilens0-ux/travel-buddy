package com.travelmate.app.ui

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.data.TripReadyStore
import com.travelmate.app.data.TripStore
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.PickupLayout
import com.travelmate.app.logic.PickupSettings
import com.travelmate.app.logic.PickupSize
import com.travelmate.app.logic.PickupText
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private fun Context.findActivity(): android.app.Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

/** Copies the picked picture into the app's private storage, shrunk so its longest side is at most [maxSide] pixels. Never uploaded. */
private fun saveLogo(ctx: Context, uri: android.net.Uri, out: java.io.File, maxSide: Int = 512): Boolean = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val bmp = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }!!
    val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
    val small = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true) else bmp
    out.outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    true
}.getOrDefault(false)

/**
 * The Pickup name card: a full-screen card to hold up at the airport. Custom lines (welcome, name, company, subtitle), a private company logo,
 * font size, a second language (translated on the phone), portrait or landscape, maximum brightness while open, white or dark card. Works offline.
 */
@Composable
fun PickupCardScreen(guestName: String?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { TripStore(ctx) }
    val ready = remember { TripReadyStore(ctx) }
    val trip = remember { store.active(LocalDate.now()) }
    val tripId = trip?.id ?: "none"
    val defaultName = remember { guestName?.takeIf { it.isNotBlank() } ?: PickupLayout.defaultName(trip?.travellers.orEmpty(), null) }
    var s by remember { mutableStateOf((if (trip != null) ready.pickup(tripId) else null)?.let { if (it.text.name.isBlank()) it.copy(text = it.text.copy(name = defaultName)) else it } ?: PickupSettings(PickupText(name = defaultName))) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var orientation by rememberSaveable { mutableIntStateOf(0) }       // 0 auto, 1 portrait, 2 landscape
    var msg by remember { mutableStateOf("") }
    var logoVersion by remember { mutableIntStateOf(0) }
    var langOpen by remember { mutableStateOf(false) }
    val logoFile = remember { TripReadyStore.logoFile(ctx, tripId) }
    val logo = remember(logoVersion, s.hasLogo) { if (s.hasLogo && logoFile.exists()) runCatching { BitmapFactory.decodeFile(logoFile.path) }.getOrNull() else null }
    fun change(n: PickupSettings) { s = n; if (trip != null) ready.setPickup(tripId, n) }

    // screen on always; brightness to the maximum while the card is open if the traveller wants it; orientation as chosen. All put back after.
    DisposableEffect(s.maxBrightness, orientation) {
        val act = ctx.findActivity()
        val window = act?.window
        val oldBrightness = window?.attributes?.screenBrightness ?: -1f
        val oldOrientation = act?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (s.maxBrightness) window?.attributes = window?.attributes?.also { it.screenBrightness = 1f }
        act?.requestedOrientation = when (orientation) { 1 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT; 2 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE; else -> oldOrientation }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.attributes = window?.attributes?.also { it.screenBrightness = oldBrightness }
            act?.requestedOrientation = oldOrientation
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { saveLogo(ctx, uri, logoFile) }
            if (ok) { change(s.copy(hasLogo = true)); logoVersion++; msg = "Logo saved on this phone only (shrunk to 512 px)." } else msg = "Could not read that picture."
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF053F3C)).padding(12.dp)) {
        val landscape = maxWidth > maxHeight
        val cardBg = if (s.white) Color.White else Color(0xFF0B0B0E)
        val ink = if (s.white) Color(0xFF053F3C) else Color(0xFFE8CC88)
        val card: @Composable (Modifier) -> Unit = { m ->
            BoxWithConstraints(m.clip(RoundedCornerShape(28.dp)).background(cardBg)) {
                val sizes = PickupLayout.sizes(s.text, logo != null, s.size, maxWidth.value, maxHeight.value, landscape)
                val two = PickupLayout.bilingual(s.text)
                val body: @Composable () -> Unit = {
                    if (s.text.welcome.isNotBlank()) Text(s.text.welcome, color = ink, fontSize = sizes.welcome.sp, lineHeight = (sizes.welcome * 1.15f).sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                    if (two) Text(s.text.welcomeT, color = ink.copy(alpha = 0.8f), fontSize = (sizes.welcome * 0.85f).toInt().sp, lineHeight = (sizes.welcome).sp, textAlign = TextAlign.Center)
                    Text(s.text.name.ifBlank { "Your name" }, color = ink, fontWeight = FontWeight.Bold, fontSize = sizes.name.sp, lineHeight = (sizes.name * 1.1f).sp, textAlign = TextAlign.Center)
                    if (s.text.company.isNotBlank()) Text(s.text.company, color = ink, fontSize = sizes.company.sp, lineHeight = (sizes.company * 1.15f).sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                    if (s.text.subtitle.isNotBlank()) Text(s.text.subtitle, color = ink.copy(alpha = 0.85f), fontSize = sizes.subtitle.sp, lineHeight = (sizes.subtitle * 1.15f).sp, textAlign = TextAlign.Center)
                    if (two && s.text.subtitleT.isNotBlank()) Text(s.text.subtitleT, color = ink.copy(alpha = 0.7f), fontSize = (sizes.subtitle * 0.85f).toInt().sp, lineHeight = sizes.subtitle.sp, textAlign = TextAlign.Center)
                }
                val logoView: @Composable () -> Unit = { logo?.let { Image(it.asImageBitmap(), "Company logo", Modifier.size(sizes.logoDp.dp), contentScale = ContentScale.Fit) } }
                if (landscape && logo != null) Row(Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
                    logoView(); Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { body() }
                } else Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { logoView(); body() }
            }
        }
        val controls: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (editing) Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(s.text.welcome, { change(s.copy(text = s.text.copy(welcome = it.take(60), welcomeT = ""))) }, label = { Text("Top line, e.g. WELCOME") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(s.text.name, { change(s.copy(text = s.text.copy(name = it.take(120)))) }, label = { Text("Name on the card") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    val names = trip?.travellers.orEmpty().filter { it.isNotBlank() }
                    names.forEach { n -> FilterChip(selected = s.text.name == n, onClick = { change(s.copy(text = s.text.copy(name = n))) }, label = { Text("Name: $n") }, modifier = Modifier.touchTarget()) }
                    OutlinedTextField(s.text.company, { change(s.copy(text = s.text.copy(company = it.take(80)))) }, label = { Text("Company (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(s.text.subtitle, { change(s.copy(text = s.text.copy(subtitle = it.take(100), subtitleT = ""))) }, label = { Text("Small line (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PickupSize.entries.forEach { z -> FilterChip(selected = s.size == z, onClick = { change(s.copy(size = z)) }, label = { Text(z.label) }, modifier = Modifier.touchTarget()) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.touchTarget()) { Text(if (logo == null) "Add company logo" else "Change logo") }
                        if (logo != null) OutlinedButton(onClick = { logoFile.delete(); change(s.copy(hasLogo = false)); logoVersion++ }, modifier = Modifier.touchTarget()) { Text("Remove logo") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Switch(s.white, { change(s.copy(white = it)) }); Text("White card (off = dark card)", color = Color.White) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Switch(s.maxBrightness, { change(s.copy(maxBrightness = it)) }); Text("Maximum brightness while shown", color = Color.White) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Auto", "Portrait", "Landscape").forEachIndexed { i, l -> FilterChip(selected = orientation == i, onClick = { orientation = i }, label = { Text(l) }, modifier = Modifier.touchTarget()) } }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.foundation.layout.Box {
                            OutlinedButton(onClick = { langOpen = true }, modifier = Modifier.touchTarget()) { Text(if (s.langCode.isBlank()) "Second language: none" else "Second language: ${LangData.name(s.langCode)}") }
                            DropdownMenu(expanded = langOpen, onDismissRequest = { langOpen = false }) {
                                DropdownMenuItem(text = { Text("None") }, onClick = { langOpen = false; change(s.copy(langCode = "", text = s.text.copy(welcomeT = "", subtitleT = ""))) })
                                val codes = remember { runCatching { LangManager(ctx).allLanguages() }.getOrDefault(emptyList()).sortedBy { LangData.name(it) } }
                                codes.forEach { c -> DropdownMenuItem(text = { Text(LangData.name(c)) }, onClick = {
                                    langOpen = false
                                    scope.launch {
                                        msg = "Translating on the phone..."
                                        val lm = LangManager(ctx)
                                        val w = runCatching { lm.translate(s.text.welcome.ifBlank { "Welcome" }, "en", c) }.getOrDefault("")
                                        val sub = if (s.text.subtitle.isBlank()) "" else runCatching { lm.translate(s.text.subtitle, "en", c) }.getOrDefault("")
                                        if (w.isBlank()) msg = "Download the ${LangData.name(c)} language pack first (Translate > Languages). Translation works offline after that."
                                        else { change(s.copy(langCode = c, text = s.text.copy(welcomeT = w, subtitleT = sub))); msg = "Both languages are shown. The name and company are never translated." }
                                    }
                                }) }
                            }
                        }
                    }
                }
                if (msg.isNotEmpty()) Text(msg, color = Color(0xCCFFFFFF), fontSize = 12.sp)
                if (editing) Button(onClick = { editing = false }, modifier = Modifier.touchTarget()) { Text("Done") } else OutlinedButton(onClick = { editing = true }, modifier = Modifier.touchTarget()) { Text("Edit card") }
                Text("Screen stays on" + (if (s.maxBrightness) " and bright" else "") + " while this card is open.", color = Color(0xCCFFFFFF), fontSize = 11.sp)
            }
        }
        if (landscape) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                card(Modifier.weight(1.6f).fillMaxSize())
                controls(Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                card(Modifier.weight(if (editing) 0.9f else 1f).fillMaxWidth())
                controls(if (editing) Modifier.weight(1.1f).fillMaxWidth() else Modifier.fillMaxWidth())
            }
        }
    }
}
