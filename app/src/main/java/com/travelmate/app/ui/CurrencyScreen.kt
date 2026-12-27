package com.travelmate.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.platform.LocalContext
import com.travelmate.app.logic.PriceCheck
import com.travelmate.app.logic.RateAge
import com.travelmate.app.logic.TipMath
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.money.RateStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CurrencyScreen(store: RateStore, country: String?) {
    var moreTools by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }          // convert first; the rest is one tap away
    val scope = rememberCoroutineScope()
    var rates by remember { mutableStateOf(store.rates()) }
    // the choices survive turning the phone
    var home by rememberSaveable { mutableStateOf(store.homeCurrency) }
    var recent by remember { mutableStateOf(store.recentPairs) }
    // starts as the trip's currency to home; without a trip, the pair used last; never the same currency twice
    var local by rememberSaveable { mutableStateOf(CurrencyLogic.currencyOf(country)?.takeIf { it != store.homeCurrency } ?: store.recentPairs.firstOrNull()?.from ?: (if (store.homeCurrency == "USD") "EUR" else "USD")) }
    var homeMsg by remember { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }          // empty: a prefilled number looks like dummy data
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var favs by remember { mutableStateOf(store.favourites) }
    var pairMsg by remember { mutableStateOf("") }
    val codes = remember(rates) { com.travelmate.app.logic.CurrencyPairs.codes(rates) }
    val ctx = LocalContext.current
    var camMsg by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var tipPct by rememberSaveable { mutableStateOf(10.0) }
    var tipPeople by rememberSaveable { mutableStateOf(1) }
    var tipRound by rememberSaveable { mutableStateOf(false) }

    // read a price from a photo of a tag or menu with the on-phone reader (the photo is deleted straight away)
    fun readPrice(uri: android.net.Uri, cleanup: java.io.File?) {
        scanning = true; camMsg = "Reading the price..."
        scope.launch {
            try {
                val blocks = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.travelmate.app.ocr.Ocr.read(ctx, uri, com.travelmate.app.ocr.Ocr.Script.LATIN) }
                val v = PriceCheck.fromText(blocks.joinToString("\n"))
                if (v == null) camMsg = "Could not find a price on that photo. Try again closer, or type it."
                else { amount = if (v == Math.floor(v)) v.toLong().toString() else String.format(java.util.Locale.US, "%.2f", v); camMsg = "Read $amount. Check it matches the tag." }
            } catch (e: Exception) { camMsg = "Could not read that photo (${e.javaClass.simpleName})." }
            finally { cleanup?.delete(); scanning = false }
        }
    }
    var pendingShot by remember { mutableStateOf<java.io.File?>(null) }
    val takeShot = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingShot; pendingShot = null
        if (ok && f != null) readPrice(androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f), f) else f?.delete()
    }
    val pickShot = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) readPrice(uri, null) }

    fun updateRates() { busy = true; scope.launch { status = store.refresh(); rates = store.rates(); busy = false } }
    // opening the page when online and the saved rates are over a day old: one quiet download (the keypad is never blocked; failures stay silent)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (RateAge.shouldAutoUpdate(store.fetchedAtMillis(), System.currentTimeMillis(), Net.online(ctx))) {
            runCatching { store.refresh() }
            rates = store.rates()
        }
    }
    val value = CurrencyLogic.parseAmount(amount)
    // the pair is remembered once a number has been typed for it (not on every key)
    val hasNumber = value != null && value > 0
    androidx.compose.runtime.LaunchedEffect(local, home, hasNumber) {
        if (hasNumber && local != home) { store.recentPairs = com.travelmate.app.logic.RecentPairs.push(store.recentPairs, com.travelmate.app.logic.RateTrend.Pair(local, home)); recent = store.recentPairs }
    }
    val forward = value?.let { CurrencyLogic.convert(it, local, home, rates) }
    val back = value?.let { CurrencyLogic.convert(it, home, local, rates) }
    val age = store.ageDays()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            val fresh = com.travelmate.app.logic.RateTrend.freshness(age, true)
            com.travelmate.app.ui.theme.ScreenHeader(
                "Currency",
                if (rates.isEmpty()) "No rates saved yet" else RateAge.text(age) + " (" + RateAge.dateLabel(store.fetchedAtMillis()) + ")",
                com.travelmate.app.ui.theme.PageIcons.Currency,
            )
        }
        RateAge.warning(if (rates.isEmpty()) null else age)?.let { w ->
            item {
                val stale = RateAge.level(age) == RateAge.Level.STALE
                com.travelmate.app.ui.theme.AppCard(accent = if (stale) MaterialTheme.colorScheme.error else null) {
                    Text(w, style = MaterialTheme.typography.bodyMedium, color = if (stale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        item {
            com.travelmate.app.ui.theme.AppCard(title = "Convert or check a price") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    CurrencyPicker("From", local, codes, listOf(local, home), Modifier.weight(1f)) { local = it }
                    TextButton(onClick = { val t = local; local = home; home = t }) { Text("Swap") }
                    CurrencyPicker("To", home, codes, listOf(local, home), Modifier.weight(1f)) { home = it }
                }
                // the pairs used last: one tap to use again
                val recentShown = remember(recent, local, home) { recent.filter { !(it.from == local && it.to == home) } }
                if (recentShown.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recentShown, key = { "recent-${it.key}" }) { p ->
                        androidx.compose.material3.FilterChip(selected = false, onClick = { local = p.from; home = p.to }, label = { Text("${p.from} to ${p.to}") })
                    }
                }
                Text("Amount in $local", style = MaterialTheme.typography.labelMedium)
                Text(amount.ifEmpty { "0" }, style = MaterialTheme.typography.displaySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif), maxLines = 1,
                    color = if (amount.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                // the answer sits right under the number, above the pad, so it is seen while typing
                // a fixed-height answer area, so the number pad does not jump while you type
                Column(Modifier.heightIn(min = 112.dp)) { when {
                    rates.isEmpty() -> {
                        Text("No exchange rates are saved on this phone yet. Tap Update rates once while online. After that it works offline.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        androidx.compose.material3.OutlinedButton(enabled = !busy, onClick = { updateRates() }) { Text(if (busy) "Updating…" else "Update rates") }
                        if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
                    }
                    value == null -> Text("Type a number to convert.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    forward == null || back == null -> Text("Currency code not found. Use 3 letters like USD, INR, VND.")
                    else -> {
                        Text("${CurrencyLogic.format(value, local)} $local = ${CurrencyLogic.format(forward, home)} $home", style = MaterialTheme.typography.titleLarge)
                        Text("${CurrencyLogic.format(value, home)} $home = ${CurrencyLogic.format(back, local)} $local", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val one = CurrencyLogic.convert(1.0, local, home, rates)
                        if (one != null) {
                            val unit = com.travelmate.app.logic.RateTrend.unitFor(one)
                            Text("Rate: ${CurrencyLogic.format(unit, local)} $local = ${CurrencyLogic.format(one * unit, home)} $home. ${RateAge.text(age)}.", style = MaterialTheme.typography.bodySmall,
                                color = if (RateAge.level(age) == RateAge.Level.FRESH) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                        }
                        if (RateAge.level(age) != RateAge.Level.FRESH) androidx.compose.material3.OutlinedButton(enabled = !busy, onClick = { updateRates() }) { Text(if (busy) "Updating…" else "Update rates (needs internet)") }
                        if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
                    }
                } }
                com.travelmate.app.ui.AmountKeypad(amount, { amount = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    val already = com.travelmate.app.logic.RateTrend.Pair(local, home) in favs
                    OutlinedButton(enabled = !already && local != home, onClick = {
                        val r = com.travelmate.app.logic.CurrencyPairs.save(favs, local, home)
                        if (r.saved) { favs = r.list; store.favourites = r.list }
                        pairMsg = r.message
                    }) { Text(if (already) "Pair saved" else "Save pair") }
                    if (pairMsg.isNotEmpty()) Text(pairMsg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                }
                if (home != store.homeCurrency && CurrencyLogic.isCode(home)) {
                    TextButton(modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = { store.homeCurrency = home; homeMsg = "Your home currency is now $home. Totals in Money use it." }) { Text("Make $home my home currency") }
                }
                if (homeMsg.isNotEmpty()) Text(homeMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = !scanning, modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = {
                        val dir = java.io.File(ctx.cacheDir, "camera").apply { mkdirs() }
                        val f = java.io.File.createTempFile("price", ".jpg", dir); pendingShot = f
                        takeShot.launchExternal(androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f))
                    }) { Text("Read a price with the camera") }
                    TextButton(enabled = !scanning, modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = { pickShot.launchExternal(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("From a photo") }
                }
                if (camMsg.isNotEmpty()) Text(camMsg, style = MaterialTheme.typography.bodySmall)
            }
        }

        item {
            androidx.compose.material3.TextButton(onClick = { moreTools = !moreTools }, androidx.compose.ui.Modifier.fillMaxWidth()) {
                androidx.compose.material3.Text(if (moreTools) "Show fewer tools" else "More: rates, saved pairs, quick prices, tip, card or cash")
            }
        }
        if (moreTools) {
            item {
                com.travelmate.app.ui.theme.AppCard(title = "Rates") {
                    if (rates.isEmpty()) Text("Tap Update rates once while online. After that it works offline.", style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.OutlinedButton(enabled = !busy, onClick = {
                        busy = true
                        scope.launch { status = store.refresh(); rates = store.rates(); busy = false }
                    }) { Text(if (busy) "Updating…" else "Update rates") }
                    if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
                }
            }

            item {
                val hist = remember(favs, rates) { store.history() }
                com.travelmate.app.ui.theme.AppCard(title = "Saved pairs") {
                    if (favs.isEmpty()) Text("No pairs saved yet. Choose From and To above, then tap Save pair.", style = MaterialTheme.typography.bodySmall)
                    else Text("Tap a pair to use it. Press and hold, or tap Remove, to delete it.", style = MaterialTheme.typography.bodySmall)
                    if (favs.isNotEmpty() && rates.isEmpty()) Text("No rates are saved on this phone yet, so there is no rate to show. Tap Update rates once while online.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    favs.forEach { p ->
                        val one = CurrencyLogic.convert(1.0, p.from, p.to, rates)
                        // tiny values (like dong to dollars) are shown for 10, 100, 1,000... units so they stay readable
                        val unit = com.travelmate.app.logic.RateTrend.unitFor(one)
                        val now1 = one?.times(unit)
                        val series = com.travelmate.app.logic.RateTrend.series(hist, p.from, p.to)
                        val change = com.travelmate.app.logic.RateTrend.changePercent(series)
                        Row(Modifier.fillMaxWidth().combinedClickable(onClick = { local = p.from; home = p.to }, onLongClick = { favs = favs - p; store.favourites = favs; pairMsg = "Removed ${p.from} to ${p.to}." }),
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                                Text(if (now1 == null) "${p.from} to ${p.to}: no rate yet" else "${CurrencyLogic.format(unit, p.from)} ${p.from} = ${CurrencyLogic.format(now1, p.to)} ${p.to}", style = MaterialTheme.typography.titleSmall)
                                Text(com.travelmate.app.logic.RateTrend.describeChange(change), style = MaterialTheme.typography.bodySmall)
                            }
                            if (series.size >= 2) Sparkline(series, Modifier.width(56.dp).height(24.dp))
                            TextButton(onClick = { local = p.from; home = p.to }) { Text("Use") }
                            TextButton(onClick = { favs = favs - p; store.favourites = favs; pairMsg = "Removed ${p.from} to ${p.to}." }) { Text("Remove") }
                        }
                    }
                }
            }

            if (local == home) item {
                com.travelmate.app.ui.theme.HintText("Both currencies are $home, so nothing is converted. To see prices in your own money, save your home country on the Home screen (tap Set home), or change the To box above.")
            }
            if (rates.isNotEmpty() && CurrencyLogic.isCode(local) && CurrencyLogic.isCode(home)) item {
                com.travelmate.app.ui.theme.AppCard(title = "Quick prices ($local to $home)") {
                    listOf(1.0, 10.0, 100.0, 1_000.0, 10_000.0, 100_000.0).forEach { n ->
                        val v = CurrencyLogic.convert(n, local, home, rates)
                        if (v != null) Text("${CurrencyLogic.format(n, local)} $local  =  ${CurrencyLogic.format(v, home)} $home", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            item {
                val bill = value
                val tip = bill?.let { TipMath.compute(it, tipPct, tipPeople, tipRound) }
                com.travelmate.app.ui.theme.AppCard(title = "Tip calculator") {
                    Text(if (bill == null || bill <= 0) "Type the bill in the amount box above." else "Bill: ${CurrencyLogic.format(bill, local)} $local", style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(0.0, 5.0, 10.0, 15.0, 20.0), key = { "tip-$it" }) { p ->
                            androidx.compose.material3.FilterChip(selected = tipPct == p, onClick = { tipPct = p }, label = { Text("${p.toInt()}%") })
                        }
                    }
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { if (tipPeople > 1) tipPeople-- }, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) { Text("-") }
                        Text("$tipPeople ${if (tipPeople == 1) "person" else "people"}", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(onClick = { if (tipPeople < 50) tipPeople++ }, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) { Text("+") }
                    }
                    LabeledCheck(tipRound, { tipRound = it }, "Round the total up")
                    if (tip != null) {
                        Text("Tip ${CurrencyLogic.format(tip.tip, local)} $local · Total ${CurrencyLogic.format(tip.total, local)} $local", style = MaterialTheme.typography.titleSmall)
                        if (tipPeople > 1) Text("Each person pays ${CurrencyLogic.format(tip.perPerson, local)} $local", style = MaterialTheme.typography.bodyMedium)
                        CurrencyLogic.convert(tip.total, local, home, rates)?.takeIf { local != home }?.let { Text("Total in $home: ${CurrencyLogic.format(it, home)} $home (${RateAge.text(age).lowercase()})", style = MaterialTheme.typography.bodySmall) }
                        com.travelmate.app.ui.theme.HintText("Tipping customs differ by country. This only does the sums.")
                    }
                }
            }

            if (rates.isNotEmpty() && CurrencyLogic.isCode(local) && CurrencyLogic.isCode(home) && local != home) item {
                var cardFx by remember { mutableStateOf("3") }
                var atmFlat by remember { mutableStateOf("0") }
                var atmFx by remember { mutableStateOf("3") }
                var desk by remember { mutableStateOf("6") }
                com.travelmate.app.ui.theme.AppCard(title = "Card, ATM or exchange desk?") {
                    Text("Enter the amount above, then your own fees. The numbers below are examples; check your bank's.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(cardFx, { cardFx = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Card fee %") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(atmFx, { atmFx = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("ATM bank fee %") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(atmFlat, { atmFlat = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("ATM flat fee ($local)") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(desk, { desk = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Desk margin %") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    }
                    val opts = value?.let {
                        com.travelmate.app.logic.PaymentCompare.compare(it, local, home, rates, cardFx.toDoubleOrNull() ?: 0.0, atmFlat.toDoubleOrNull() ?: 0.0, atmFx.toDoubleOrNull() ?: 0.0, desk.toDoubleOrNull() ?: 0.0)
                    }
                    if (opts == null) Text("Type an amount to compare.", style = MaterialTheme.typography.bodyMedium)
                    else opts.forEachIndexed { i, o ->
                        Text("${if (i == 0) "Cheapest: " else ""}${o.name}: ${CurrencyLogic.format(o.totalHome, home)} $home (extra ${CurrencyLogic.format(o.extraHome, home)})", style = MaterialTheme.typography.titleSmall)
                        Text(o.note, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { com.travelmate.app.ui.theme.HintText(RateStore.CREDIT) }
    }
}

/** A small line of the saved rate over the saved days. Just a shape: no axis, the text beside it gives the percentage. */
@Composable
private fun Sparkline(values: List<Double>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val lo = values.min(); val hi = values.max(); val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        val step = size.width / (values.size - 1)
        val pts = values.mapIndexed { i, v -> Offset(i * step, (size.height - ((v - lo) / span * size.height)).toFloat()) }
        pts.zipWithNext().forEach { (a, b) -> drawLine(color, a, b, strokeWidth = 3f) }
    }
}

/** A box showing the chosen currency; tapping opens a searchable list of codes and names. */
@Composable
private fun CurrencyPicker(label: String, code: String, codes: List<String>, prefer: List<String>, modifier: Modifier, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(code, style = MaterialTheme.typography.titleMedium)
        }
    }
    if (open) {
        var q by remember { mutableStateOf("") }
        val shown = remember(q, codes) { com.travelmate.app.logic.CurrencyPairs.search(codes, q, prefer) }
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
            title = { Text("Choose $label currency") },
            text = {
                Column {
                    OutlinedTextField(q, { q = it.take(30) }, label = { Text("Search by code or name, e.g. dong") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (shown.isEmpty()) Text("No currency matches.", style = MaterialTheme.typography.bodySmall)
                    LazyColumn(Modifier.height(280.dp)) {
                        items(shown, key = { it }) { c ->
                            TextButton(onClick = { onPick(c); open = false }, modifier = Modifier.fillMaxWidth()) {
                                Text("$c  ${com.travelmate.app.logic.CurrencyPairs.name(c)}", modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
        )
    }
}
